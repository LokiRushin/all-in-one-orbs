package com.superorbs.data;

import com.superorbs.Failsafe;
import com.superorbs.prayer.*;
import com.superorbs.timer.*;
import java.util.*;
import java.util.function.IntUnaryOperator;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import static net.runelite.api.Prayer.*;
import static net.runelite.api.gameval.VarbitID.*;

/**
 * Reads the game for the orbs and runs the timers. Everything here runs on the client thread (game events and
 * BeforeRender); the overlays only read the immutable {@link #snapshot()}.
 *
 * Timers move on each game tick from values read at that tick (spec energy, hitpoints, Rapid Heal, stamina, the
 * prayer regeneration potion), so the order in which the game's change events arrive within a tick never matters.
 * What only an event can tell (a poison hit, a death, an equipment change, a hop) is remembered and applied in the
 * tick. Regeneration rules follow core RuneLite's RegenMeterPlugin; the drain counter follows the OSRS Wiki Prayer drain mechanics.
 * Spec costs come from the game's own enum 906 ({@link SpecCosts}).
 */
public final class VitalsCollector
{
	private static final int SPEC_FULL = 1000;
	private static final int SPEC_STEP = 100;
	private int prayerOffTicks = 999;
	private int validTicks, loginMax;
	private boolean loginEmpty;
	private final Set<Prayer> switched = EnumSet.noneOf(Prayer.class);
	private boolean quickPulse, quickOff;
	private static final int STAMINA_TICKS_PER_UNIT = 10;
	private static final int LIGHTBEARER_SHIFT = 25;
	/** One stamina dose: 20 steps of 10 ticks (2 minutes). */
	private static final int STAMINA_DOSE_UNITS = 20;
	private static final Prayer[] PRAYERS = Prayer.values();

	private final Client client;
	private final IntUnaryOperator prayerBonusOf;

	private final RegenTimer hpRegen = new RegenTimer(100);
	private final RegenTimer specRegen = new RegenTimer(50);
	private final PoisonTimer poison = new PoisonTimer();
	private final PrayerDrain drain = new PrayerDrain();
	private final Countdown regenPotion = new Countdown(12);
	private final SpecCosts specCosts = new SpecCosts();

	private volatile Vitals snapshot = Vitals.LOGGED_OUT;

	// equipment
	private int weaponId = -1;
	private boolean weaponHasSpecial;
	private OptionalInt weaponCost = OptionalInt.empty();
	private boolean soulreaper;
	private boolean rondache;
	private boolean lightbearer;
	private boolean healingCape;
	private int prayerBonus;
	private boolean prayerBonusKnown = true;
	/** What the prayer-bonus lookup answers for an item RuneLite has no stats for (counted as 0). */
	public static final int UNKNOWN_BONUS = Integer.MIN_VALUE;
	/** A holy wrench bonus item is worn (the dose ghost's restore). */
	private boolean wrenchWorn;
	/** What the inventory holds for prayer ({@link DoseGhost} flags). */
	private int inventoryFlags;
	/** Game ticks in a row the quick prayers were off (the reminder's delay), and the player's region at the last tick. */
	private int quickPrayerOffTicks;
	private int quickPrayerTick;
	/** The last tick at which the game reported quick prayers on (the state the server left after its tick). */
	private int lastQuickPrayerOnAtTick = -3;
	private int lastQuickPrayerActive = -3;
	private int lastQuickPrayerStart = -3;
	private boolean quickPrayerActive;
	private boolean steadyQuickPrayer;
	private int region = -1;
	/** Read the inventory on the next refresh (start-up mid-session, login): no change event may come. */
	private boolean inventoryDue = true;
	/** Read the worn items on the next refresh or tick (start-up mid-session, login): no change event may come. */
	private boolean equipmentDue = true;
	/** Consecutive frames the game's own spec button (the click target of the spec orb) has been hidden: no special. */
	private int specButtonHiddenFrames;
	/** About a third of a second: the game hides that button for a weapon without a special and shows it for the rest. */
	static final int BUTTON_HIDDEN_FRAMES = 20;

	// last tick
	private int lastSpec = -1;
	private int lastRegenPotion;
	private Boolean lastRapidHeal;
	private boolean poisonHitSeen;
	private boolean justDied;
	/** -1 = not seen yet (plugin start, login): the first reading may be mid-stamina. */
	private int staminaLastUnits = -1;
	private int staminaMaxTicks;
	private int staminaTicksSinceChange;

	public VitalsCollector(Client client, IntUnaryOperator prayerBonusOf)
	{
		this.client = client;
		// Enabling the plugin mid-session is not a login.
		if (client.getGameState() == GameState.LOGGED_IN)
			validTicks = 2;
		this.prayerBonusOf = prayerBonusOf;
	}

	/** The latest reading; {@link Vitals#LOGGED_OUT} until the first one while logged in. Any thread. */
	public Vitals snapshot()
	{
		return snapshot;
	}

	/**
	 * The prayers on now. Eagle Eye / Deadeye, Mystic Might / Mystic Vigour and Piety / Zeal share a prayer-book slot, and
	 * {@code isPrayerActive} can report both halves of a pair; only the one the player really has counts. The gate is
	 * core RuneLite's {@code PrayerType.isEnabled} (prayer plugin, Copyright (c) 2018, Raqes; BSD 2-Clause, licence
	 * text in this project's LICENSE): Deadeye / Vigour only when unlocked and not in Last Man Standing, Zeal when
	 * unlocked or in Last Man Standing; Eagle Eye / Mystic Might / Piety only when their upgrade is not.
	 */
	Set<Prayer> activePrayers()
	{
		boolean inLms = client.getVarbitValue(BR_INGAME) != 0;
		boolean deadeye = client.getVarbitValue(PRAYER_DEADEYE_UNLOCKED) != 0 && !inLms;
		boolean vigour = client.getVarbitValue(PRAYER_MYSTIC_VIGOUR_UNLOCKED) != 0 && !inLms;
		boolean zeal = client.getVarbitValue(PRAYER_ZEAL_UNLOCKED) != 0 || inLms;
		// review 2, item 8: the prayers' switches live in a few varps; while those and the unlocks are unchanged the
		// set is too, so a steady frame reads those varps instead of 30 prayer switches
		var varps = prayerVarps();
		long[] key = null;
		if (varps.length > 0)
		{
			key = new long[varps.length + 1];
			for (int i = 0; i < varps.length; i++)
				key[i] = client.getVarpValue(varps[i]);
			key[varps.length] = (inLms ? 1 : 0) | (deadeye ? 2 : 0) | (vigour ? 4 : 0) | (zeal ? 8 : 0);
			if (activeMemo != null && java.util.Arrays.equals(key, activeKey))
				return activeMemo;
		}
		Set<Prayer> s = EnumSet.noneOf(Prayer.class);
		for (Prayer p : PRAYERS)
		{
			if (!client.isPrayerActive(p))
				continue;
			if ((p == DEADEYE && !deadeye) || (p == EAGLE_EYE && deadeye) || (p == MYSTIC_VIGOUR && !vigour) || (p == MYSTIC_MIGHT && vigour) || (p == ZEAL && !zeal) || (p == PIETY && zeal))
			{
				continue;
			}
			s.add(p);
		}
		var out = java.util.Collections.unmodifiableSet(s);
		activeKey = key;
		activeMemo = key == null ? null : out;
		return out;
	}

	/** Any prayer on now (the same cheap read as {@link #activePrayers()}). */
	public boolean anyPrayerActive()
	{
		return !activePrayers().isEmpty();
	}

	/** The varps behind every prayer's switch (from the game's varbit definitions, read once); empty if unknown. */
	private int[] prayerVarps()
	{
		var v = prayerVarps;
		if (v != null)
			return v;
		java.util.TreeSet<Integer> found = new java.util.TreeSet<>();
		for (Prayer p : PRAYERS)
		{
			var c = client.getVarbit(p.getVarbit());
			if (c == null)
			{
				// definitions not loaded (or not offered): read every switch, and ask again later
				return new int[0];
			}
			found.add(c.getIndex());
		}
		v = found.stream().mapToInt(Integer::intValue).toArray();
		prayerVarps = v;
		return v;
	}

	private volatile int[] prayerVarps;
	private long[] activeKey;
	private Set<Prayer> activeMemo;

	public void onGameTick()
	{
		quickPrayerTick++;
		guard("the quick-prayer flick state", () -> {
			boolean onAtTick = client.getVarbitValue(QUICKPRAYER_ACTIVE) == 1;
			if (onAtTick)
			{
				// live test 2026-12-08: "on, then off" in one tick leaves the prayer off at every tick (no drain, no
				// protection); only a flick that leaves it on at a tick keeps the steady highlight
				lastQuickPrayerOnAtTick = quickPrayerTick;
			}
			observeQuickPrayer(onAtTick);
		});
		guard("the run time", this::runTick);
		// The first game tick with every prayer off ends the sweep.
		prayerOffTicks = activePrayers().isEmpty() ? Math.min(999, prayerOffTicks + 1) : -1;
		if (equipmentDue)
			sampleEquipment();
		// Core Regeneration Meter counts every tick, independent of changes to the hitpoints level.
		boolean rapidHeal = client.isPrayerActive(RAPID_HEAL);
		if (lastRapidHeal != null && rapidHeal != lastRapidHeal)
			hpRegen.restart(0, rapidHeal);
		lastRapidHeal = rapidHeal;
		hpRegen.tick(rapidHeal, true);

		// special attack: the clock holds at 0 while full
		int spec = client.getVarpValue(VarPlayerID.SA_ENERGY);
		if (spec >= SPEC_FULL)
		{
			specRegen.zero(lightbearer);
		}
		else
		{
			specRegen.tick(lightbearer, true);
		}
		if (lastSpec >= 0 && spec - lastSpec == SPEC_STEP)
		{
			specRegen.observedRegen();
			if (spec >= SPEC_FULL)
				specRegen.zero(lightbearer);
		}
		lastSpec = spec;

		// poison: tick first, then the hit seen this tick resyncs it
		poison.tick(client.getVarpValue(VarPlayerID.POISON));
		if (poisonHitSeen)
		{
			poison.observedPoisonHit();
			poisonHitSeen = false;
		}

		// the quick-prayers reminder: ticks with the switch and every prayer off, and where the player is (each read alone)
		guard("the quick-prayers switch", () ->
			  // a prayer on by hand counts as protected too (review I1): the count starts again when all are off
			  quickPrayerOffTicks = client.getVarbitValue(QUICKPRAYER_ACTIVE) == 1 || !activePrayers().isEmpty() ? 0 : Math.min(999, quickPrayerOffTicks + 1));
		guard("the player's region", () -> region = ReminderRegions.currentRegion(client));

		// prayer drain
		var active = activePrayers();
		int points = client.getBoostedSkillLevel(Skill.PRAYER);
		if (validTicks < 2)
		{
			int max = client.getRealSkillLevel(Skill.PRAYER);
			if (max != loginMax || loginEmpty != (points == 0))
				validTicks = 0;
			loginMax = max;
			loginEmpty = points == 0;
			validTicks = points >= 0 && max > 0 ? validTicks + 1 : 0;
			steadyQuickPrayer = false;
			lastQuickPrayerStart = -3;
		}
		// GameTick sees the final switches. Preserve edges delivered before it.
		int effect = 0;
		for (var p : active)
			if (!switched.contains(p))
				effect += PrayerDrainTable.drainEffect(p);
		// prayer regeneration potion: each step of its timer is a point given; restart the 12-tick interval then
		int potion = client.getVarbitValue(PRAYER_REGENERATION_POTION_TIMER);
		if (potion < lastRegenPotion)
			drain.potionPoint();
		drain.tick(quickPulse && switched.isEmpty() ? 0 : effect, prayerBonus, points);
		switched.clear();
		quickPulse = quickOff = false;
		if (justDied && points >= client.getRealSkillLevel(Skill.PRAYER))
		{
			// prayer restored after a death: the hidden counter is exactly 0 (Prayer Drain Timer)
			drain.deathRestored();
			justDied = false;
		}

		if (potion > 0)
		{
			regenPotion.tick();
			if (potion != lastRegenPotion)
				regenPotion.restart();
		}
		lastRegenPotion = potion;

		// stamina: the duration counts down in steps of 10 ticks; a bigger value = a new dose, a new longest time.
		// Seen first mid-stamina (plugin start, login): assume whole doses, so a half-used one shows half.
		int units = client.getVarbitValue(STAMINA_ACTIVE) == 1 ? client.getVarbitValue(STAMINA_DURATION) : 0;
		if (units != staminaLastUnits)
		{
			if (staminaLastUnits < 0)
			{
				int doses = (units + STAMINA_DOSE_UNITS - 1) / STAMINA_DOSE_UNITS;
				staminaMaxTicks = doses * STAMINA_DOSE_UNITS * STAMINA_TICKS_PER_UNIT;
			}
			else if (units > staminaLastUnits)
			{
				staminaMaxTicks = units * STAMINA_TICKS_PER_UNIT;
			}
			staminaTicksSinceChange = 0;
			staminaLastUnits = units;
		}
		else
		{
			staminaTicksSinceChange++;
		}
		if (units == 0)
			staminaMaxTicks = 0;
		refresh();
	}

	public void onHitsplatApplied(HitsplatApplied e)
	{
		if (e.getActor() == null || e.getActor() != client.getLocalPlayer() || e.getHitsplat() == null)
			return;
		int type = e.getHitsplat().getHitsplatType();
		if (type == HitsplatID.POISON || type == HitsplatID.VENOM)
			poisonHitSeen = true;
	}

	public void onActorDeath(ActorDeath e)
	{
		if (e.getActor() == null || e.getActor() != client.getLocalPlayer())
			return;
		// M4: core's Regeneration Meter keeps its HP clock through a death; so does this one
		resetTimers(true);
		justDied = true;
	}

	/**
	 * Capture quick-prayer pulses between frames and ticks. A Rapid Heal switch also restarts the HP clock.
	 */
	public void onVarbitChanged(VarbitChanged e)
	{
		for (var p : PRAYERS)
			if (p.getVarbit() == e.getVarbitId())
				switched.add(p);
		if (e.getVarbitId() == QUICKPRAYER_ACTIVE && client.getGameState() == GameState.LOGGED_IN)
		{
			quickPulse |= e.getValue() == 1;
			observeQuickPrayer(e.getValue() == 1);
		}
		else if (e.getVarbitId() == PRAYER_RAPIDHEAL)
		{
			boolean rapidHeal = client.isPrayerActive(RAPID_HEAL);
			hpRegen.restart(0, rapidHeal);
			lastRapidHeal = rapidHeal;
		}
	}

	private void observeQuickPrayer(boolean active)
	{
		if (!active && quickPrayerActive)
			quickOff = true;
		if (active)
		{
			quickPulse |= quickOff;
			lastQuickPrayerActive = quickPrayerTick;
			if (!quickPrayerActive && quickPrayerTick != lastQuickPrayerStart)
			{
				// Require separate activations on different ticks. One intervening tick allows lazy flicks.
				steadyQuickPrayer = quickPrayerTick - lastQuickPrayerStart <= 2;
				lastQuickPrayerStart = quickPrayerTick;
			}
		}
		quickPrayerActive = active;
	}

	private boolean steadyQuickPrayer()
	{
		return steadyQuickPrayer && quickPrayerTick - lastQuickPrayerActive < 2
			&& quickPrayerTick - lastQuickPrayerStart <= 2 && quickPrayerTick - lastQuickPrayerOnAtTick < 2;
	}

	public void onItemContainerChanged(ItemContainerChanged e)
	{
		if (e.getContainerId() == InventoryID.WORN)
		{
			var worn = e.getItemContainer();
			equipmentDue = worn == null;
			if (worn != null)
				readEquipment(worn);
		}
		else if (e.getContainerId() == InventoryID.INV)
		{
			readInventory(e.getItemContainer());
		}
	}

	/** Reads the inventory now when the game has it; tried again on the next refresh while it does not. */
	private void sampleInventory()
	{
		var inv = client.getItemContainer(InventoryID.INV);
		inventoryDue = inv == null;
		if (inv != null)
			readInventory(inv);
	}

	private void readInventory(ItemContainer inv)
	{
		int f = 0;
		var items = inv == null ? null : inv.getItems();
		if (items != null)
		{
			for (Item it : items)
			{
				if (it != null)
					f |= DoseGhost.inventoryKind(it.getId());
			}
		}
		inventoryFlags = f;
	}

	/**
	 * Login, hop or a lost connection: timers are estimates again ("?" for prayer); scene loads change nothing. The
	 * stamina time and the worn items are the game's own values and survive a hop; the login screen (maybe another
	 * account next) forgets them too.
	 */
	public void onGameStateChanged(GameState s)
	{
		if (s == null)
			return;
		switch (s)
		{
		case LOGGING_IN:
			validTicks = 0;
			break;
		case LOGIN_SCREEN:
			validTicks = 0;
			quickPrayerOffTicks = 0;
			region = -1;
			resetTimers();
			hpRegen.restart(-2, false);
			resetStamina();
			readEquipment(null);
			inventoryFlags = 0;
			inventoryDue = true;
			break;
		case HOPPING:
			validTicks = 0;
			resetTimers();
			hpRegen.restart(-2, false);
			break;
		case CONNECTION_LOST:
			validTicks = 0;
			resetTimers(true);
			break;
		case LOGGED_IN:
			if (quickPrayerTick == 0)
				validTicks = 0;
			// the worn items may not be there yet: read them on the next tick (and on their change event)
			equipmentDue = true;
			inventoryDue = true;
			specButtonHiddenFrames = 0;
			break;
		default:
			break;
		}
	}

	/**
	 * Reads the worn items now (plugin started mid-session, or after login). Client thread. While the game has no
	 * worn-items container yet (just after a login or a hop), it keeps what it knew and tries again on the next
	 * refresh (one cheap call).
	 */
	public void sampleEquipment()
	{
		var worn = client.getItemContainer(InventoryID.WORN);
		equipmentDue = worn == null;
		if (worn != null)
			readEquipment(worn);
	}

	private void readEquipment(ItemContainer worn)
	{
		int weapon = idIn(worn, EquipmentInventorySlot.WEAPON);
		int shield = idIn(worn, EquipmentInventorySlot.SHIELD);
		boolean changed = weapon != weaponId;
		boolean hasRondache = SpecCosts.isRondache(shield);
		if (changed || hasRondache != rondache)
		{
			// The game may refresh the button after this equipment event. Its old hidden time applies to the old gear.
			specButtonHiddenFrames = 0;
		}
		weaponId = weapon;
		int specValue = specCosts.value(client, weapon);
		weaponHasSpecial = SpecCosts.hasSpecial(specValue);
		weaponCost = SpecCosts.cost(specValue);
		soulreaper = SpecCosts.isSoulreaper(weapon);
		rondache = hasRondache;
		if (changed)
		{
			log.debug("weapon changed: item {}, enum 906 value {}, has special {}, worn container read {}, game spec button hidden for {} frames",
				weapon, specValue, weaponHasSpecial, worn != null, specButtonHiddenFrames);
		}
		boolean bearer = false;
		boolean wrench = false;
		healingCape = false;
		int bonus = 0;
		boolean known = true;
		var items = worn == null ? null : worn.getItems();
		if (items != null)
		{
			for (Item it : items)
			{
				if (it == null || it.getId() <= 0)
					continue;
				bearer |= it.getId() == ItemID.LIGHTBEARER;
				healingCape |= it.getId() == ItemID.SKILLCAPE_HITPOINTS || it.getId() == ItemID.SKILLCAPE_HITPOINTS_TRIMMED || it.getId() == ItemID.SKILLCAPE_MAX_WORN;
				wrench |= DoseGhost.kind(it.getId()) == DoseGhost.WRENCH;
				int one = prayerBonusOf.applyAsInt(it.getId());
				if (one == UNKNOWN_BONUS)
				{
					known = false; // counted as 0, as before; the hover box says so
				}
				else
				{
					bonus += one;
				}
			}
		}
		if (bearer != lightbearer)
		{
			// switching keeps the time to the next +10 % if fewer than 25 ticks remain (core RegenMeterPlugin)
			specRegen.rebase(LIGHTBEARER_SHIFT, bearer);
			lightbearer = bearer;
		}
		prayerBonus = bonus;
		prayerBonusKnown = known;
		wrenchWorn = wrench;
		if (!specCosts.known(weapon))
		{
			// M5: the special-attack list was not loaded: the weapon stays unknown (the game's spec box is never
			// hidden on a guess) and is read again on the next tick
			equipmentDue = true;
		}
	}

	private void readSpecButton()
	{
		// the group in use: the one whose container is shown (as the orb boxes are picked); an unused group may stay
		// loaded with a stale hidden flag. Hidden only when every group in use says so; missing = unknown, never hidden.
		boolean any = false;
		boolean allHidden = true;
		int[][] groups = {
			{InterfaceID.Orbs.ORB_SPECENERGY, InterfaceID.Orbs.SPECBUTTON},
			{InterfaceID.OrbsNomap.ORB_SPECENERGY, InterfaceID.OrbsNomap.SPECBUTTON}};
		for (int[] g : groups)
		{
			var box = client.getWidget(g[0]);
			var button = client.getWidget(g[1]);
			if (box == null || button == null || box.getParent() == null || button.getParent() == null || box.getParent().isHidden())
			{
				continue;
			}
			any = true;
			allHidden &= button.isSelfHidden();
		}
		specButtonHiddenFrames = any && allHidden ? Math.min(1000, specButtonHiddenFrames + 1) : 0;
	}

	private static int idIn(ItemContainer c, EquipmentInventorySlot slot)
	{
		if (c == null)
			return -1;
		Item it = c.getItem(slot.getSlotIdx());
		return it == null ? -1 : it.getId();
	}

	private void resetTimers()
	{
		resetTimers(false);
	}

	private void resetTimers(boolean keepHpClock)
	{
		prayerOffTicks = 999;
		switched.clear();
		quickPulse = quickOff = false;
		quickPrayerTick = 0;
		lastQuickPrayerOnAtTick = -3;
		lastQuickPrayerActive = -3;
		lastQuickPrayerStart = -3;
		quickPrayerActive = false;
		steadyQuickPrayer = false;
		if (!keepHpClock)
		{
			hpRegen.reset();
			lastRapidHeal = null;
		}
		specRegen.reset();
		poison.reset();
		drain.reset();
		regenPotion.restart();
		lastSpec = -1;
		lastRegenPotion = 0;
		poisonHitSeen = false;
		justDied = false;
	}

	/** The ring of endurance's charges as core Run Energy keeps them; null = unknown. */
	public volatile java.util.function.Supplier<Integer> enduranceCharges = () -> null;
	private int lastEnergy = -1;
	/** Ticks the run time stays up after the last loss: a single step costs nothing. */
	private int losing;
	private int runTicksLeft;

	private void runTick()
	{
		int energy = client.getEnergy();
		losing = energy < lastEnergy ? 2 : energy > lastEnergy ? 0 : Math.max(0, losing - 1);
		lastEnergy = energy;
		runTicksLeft = 0;
		if (losing == 0)
			return;
		var worn = client.getItemContainer(InventoryID.WORN);
		boolean ring = worn != null && worn.count(ItemID.RING_OF_ENDURANCE) == 1;
		runTicksLeft = runTicks(energy, client.getWeight(), client.getBoostedSkillLevel(Skill.AGILITY),
			client.getVarbitValue(STAMINA_ACTIVE) != 0, ring, ring ? enduranceCharges.get() : null);
	}

	/** Ticks until run energy is empty, with core Run Energy's drain; -1 = a ring of endurance with unknown charges. */
	public static int runTicks(int energy, int weight, int agility, boolean stamina, boolean enduranceRing, Integer charges)
	{
		int loss = (int) ((60 + (67 * Math.min(Math.max(weight, 0), 64) / 64)) * (1 - agility / 300.0));
		if (stamina)
			loss *= 0.3;
		else if (enduranceRing && charges == null)
			return energy > 0 ? -1 : 0; // the passive needs 500 charges: no number rather than a wrong one
		else if (enduranceRing && charges >= 500)
			loss *= 0.85; // the ring's passive (not with a stamina)
		return (int) Math.ceil(energy / (double) Math.max(1, loss));
	}

	private void resetStamina()
	{
		staminaLastUnits = -1;
		staminaMaxTicks = 0;
		staminaTicksSinceChange = 0;
		lastEnergy = -1;
		losing = runTicksLeft = 0;
	}

	/** Where the frame number stamped on each reading comes from (the plugin's BeforeRender counter). */
	private volatile java.util.function.LongSupplier frames = () -> -1L;

	public void useFrames(java.util.function.LongSupplier f)
	{
		frames = f;
	}

	/**
	 * Reads the game now and publishes a new snapshot. Client thread (BeforeRender, after each tick).
	 *
	 * <p>The four numbers the orbs are for (hitpoints, prayer, run energy, spec energy) are read first and alone: if
	 * that fails nothing is published, the old reading goes stale and is never drawn as current. Every other group is
	 * read on its own, so one failing source cannot freeze the others; it falls back to a neutral value (no cosmetic).
	 */
	public void refresh()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			snapshot = Vitals.LOGGED_OUT;
			return;
		}
		Failsafe.force("refresh");
		long frame = frames.getAsLong();
		int hp = client.getBoostedSkillLevel(Skill.HITPOINTS);
		int hpMax = client.getRealSkillLevel(Skill.HITPOINTS);
		int points = client.getBoostedSkillLevel(Skill.PRAYER);
		int pointsMax = client.getRealSkillLevel(Skill.PRAYER);
		int energy = client.getEnergy();
		int spec = client.getVarpValue(VarPlayerID.SA_ENERGY) / 10;
		var b = Vitals.builder().frame(frame).hp(hp, hpMax).prayer(points, pointsMax).run(energy / 100, false).runRaw(energy).spec(spec, false);
		b.warming = validTicks < 2;
		b.capeHeals(healingCape && !Boolean.TRUE.equals(lastRapidHeal));
		guard("the equipment read", () -> {
			if (equipmentDue)
				sampleEquipment();
		});
		guard("the run switch", () -> b.run(energy / 100, client.getVarpValue(VarPlayerID.OPTION_RUN) == 1));
		guard("the spec switch", () -> b.spec(spec, client.getVarpValue(VarPlayerID.SA_ATTACK) == 1));
		guard("the spec button", this::readSpecButton);
		// what the player sees decides when it differs: the game hides the spec button of a weapon without a special
		// (Tumeken's shadow) even where the item list has a value; the axe and the Rondache keep their button
		boolean gameSaysNone = specButtonHiddenFrames >= BUTTON_HIDDEN_FRAMES && !equipmentDue && !soulreaper && !rondache;
		guard("the weapon", () -> b.weapon(weaponId, weaponHasSpecial && !gameSaysNone, gameSaysNone ? OptionalInt.empty() : weaponCost));
		b.weaponKnown(!equipmentDue);
		guard("the active prayers", () ->
		{
			// the time shown uses the prayers on now: no "?" on the tick a prayer comes on or an overhead is swapped
			var active = activePrayers();
			if (!active.isEmpty())
				prayerOffTicks = -1;
			int effectNow = PrayerDrainTable.sum(active);
			b.anyPrayerOn(!active.isEmpty()).prayerOffTicks(prayerOffTicks);
			b.drain(drain.progress(), drain.secondsLeft(points, effectNow), drain.ticksToNextPoint(effectNow));
		});
		guard("the stamina", () -> {
			boolean stamina = client.getVarbitValue(STAMINA_ACTIVE) == 1;
			b.stamina(stamina, stamina ? staminaProgress() : 0);
			b.runTicksLeft = runTicksLeft;
		});
		guard("the soulreaper stacks", () -> b.soulreaper(soulreaper, client.getVarpValue(VarPlayerID.SOULREAPER_STACKS)));
		guard("the rondache charges", () -> b.rondache(rondache, client.getVarbitValue(RONDACHE_CHARGES)));
		guard("the conditions", () -> {
			int poisonVarp = client.getVarpValue(VarPlayerID.POISON);
			b.conditions(poisonVarp, client.getVarpValue(VarPlayerID.DISEASE))
				.poisonTimer(poisonVarp > 0, poison.progress(), poison.timedFor(poisonVarp));
		});
		guard("the hitpoint regeneration timer", () -> b.hpRegen(hpRegen.progress(), hpRegen.exact()));
		guard("the spec regeneration timer", () -> b.specRegen(specRegen.progress(), specRegen.exact()));
		guard("the clocks for the hover boxes", () -> b.ticksLeft(hpRegen.ticksLeft(), specRegen.ticksLeft(), specRegen.period(), poison.ticksLeft()).prayerBonus(prayerBonus, prayerBonusKnown));
		guard("the regeneration potion", () -> {
			int potion = client.getVarbitValue(PRAYER_REGENERATION_POTION_TIMER);
			b.regenPotion(potion > 0, potion > 0 ? (12 - regenPotion.remaining()) / 12.0 : 0);
		});
		guard("the quick prayers", () -> {
			boolean quickOn = client.getVarbitValue(QUICKPRAYER_ACTIVE) == 1;
			observeQuickPrayer(quickOn);
			b.quickPrayers(quickOn, quickPrayerOffTicks).steadyQuickPrayer(steadyQuickPrayer()).region(region);
		});
		guard("the carried potions", () ->
		{
			if (inventoryDue)
				sampleInventory();
			int dose = DoseGhost.restorePerDose(pointsMax, inventoryFlags, wrenchWorn);
			if (dose > 0)
			{
				boolean w = wrenchWorn || (inventoryFlags & DoseGhost.WRENCH) != 0;
				b.doseName = dose == DoseGhost.restorePerDose(pointsMax, inventoryFlags & DoseGhost.SANFEW, w) ? "Sanfew serum" : (inventoryFlags & DoseGhost.HAS_BLIGHTED) != 0 ? "Blighted super restore"
																															  : (inventoryFlags & DoseGhost.SUPER_RESTORE) != 0	 ? "Super restore"
																															  : (inventoryFlags & DoseGhost.HAS_EGNIOL) != 0	 ? "Egniol potion"
																																												 : "Prayer potion";
			}
			b.carried(dose,
					  (inventoryFlags & DoseGhost.REGEN_POTION) != 0);
		});
		snapshot = b.build();
	}

	/** One optional group of the reading: a failure is logged once and leaves that group at its neutral value. */
	private static void guard(String what, Runnable read)
	{
		try
		{
			read.run();
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(log, what, e);
		}
	}

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(VitalsCollector.class);

	private double staminaProgress()
	{
		if (staminaMaxTicks <= 0)
			return 0;
		int left = Math.max(0, staminaLastUnits * STAMINA_TICKS_PER_UNIT - Math.min(staminaTicksSinceChange, STAMINA_TICKS_PER_UNIT - 1));
		return Math.min(1.0, (double) left / staminaMaxTicks);
	}
}
