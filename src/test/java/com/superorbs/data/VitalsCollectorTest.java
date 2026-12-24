package com.superorbs.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.render.OrbState;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GameState;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Prayer;
import net.runelite.api.Skill;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Before;
import org.junit.Test;

public class VitalsCollectorTest
{
	private Client client;
	private Player me;
	private final Map<Integer, Integer> varps = new HashMap<>();
	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Skill, Integer> boosted = new HashMap<>();
	private final Map<Skill, Integer> real = new HashMap<>();
	private final Set<Prayer> active = EnumSet.noneOf(Prayer.class);
	private int energy = 10000;
	/** Enum 906 as the game has it: cost in tenths of a percent; 7 = Weapon of Sol style (own resource). */
	private final Map<Integer, Integer> specValues = new HashMap<>();
	private VitalsCollector c;

	@Before
	public void setUp()
	{
		client = mock(Client.class);
		me = mock(Player.class);
		when(client.getLocalPlayer()).thenReturn(me);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getVarpValue(anyInt())).thenAnswer(i -> varps.getOrDefault(i.<Integer>getArgument(0), 0));
		when(client.getVarbitValue(anyInt())).thenAnswer(i -> varbits.getOrDefault(i.<Integer>getArgument(0), 0));
		when(client.getBoostedSkillLevel(any(Skill.class))).thenAnswer(i -> boosted.getOrDefault(i.<Skill>getArgument(0), 99));
		when(client.getRealSkillLevel(any(Skill.class))).thenAnswer(i -> real.getOrDefault(i.<Skill>getArgument(0), 99));
		when(client.isPrayerActive(any(Prayer.class))).thenAnswer(i -> active.contains(i.<Prayer>getArgument(0)));
		when(client.getEnergy()).thenAnswer(i -> energy);
		EnumComposition e = mock(EnumComposition.class);
		when(e.getIntValue(anyInt())).thenAnswer(i -> specValues.getOrDefault(i.<Integer>getArgument(0), -1));
		specValues.put(ItemID.DRAGON_DAGGER, 250);
		specValues.put(ItemID.ACB, 500);
		specValues.put(77777, 7);
		specValues.put(ItemID.SOULREAPER, 1);
		specValues.put(ItemID.SOULREAPER_AXE_ORN, 1);
		specValues.put(ItemID.RONDACHE, 10);
		when(client.getEnum(906)).thenReturn(e);
		varps.put(VarPlayerID.SA_ENERGY, 1000);
		c = new VitalsCollector(client, id -> id == ItemID.DRAGON_DAGGER ? 0 : 5);
	}

	private Vitals tick()
	{
		c.onGameTick();
		c.refresh();
		return c.snapshot();
	}

	private Vitals now()
	{
		c.refresh();
		return c.snapshot();
	}

	private void wear(int weapon, int shield, int... others)
	{
		ItemContainer worn = mock(ItemContainer.class);
		Item[] items = new Item[14];
		items[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(weapon, 1);
		items[EquipmentInventorySlot.SHIELD.getSlotIdx()] = new Item(shield, 1);
		for (int k = 0; k < others.length; k++)
		{
			items[EquipmentInventorySlot.RING.getSlotIdx() - k] = new Item(others[k], 1);
		}
		when(worn.getItems()).thenReturn(items);
		when(worn.getItem(anyInt())).thenAnswer(i ->
		{
			int s = i.getArgument(0);
			return s >= 0 && s < items.length ? items[s] : null;
		});
		when(worn.contains(anyInt())).thenAnswer(i ->
		{
			for (Item it : items)
			{
				if (it != null && it.getId() == i.<Integer>getArgument(0))
				{
					return true;
				}
			}
			return false;
		});
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
		c.onItemContainerChanged(new ItemContainerChanged(InventoryID.WORN, worn));
	}

	@Test
	public void readsTheGame()
	{
		boosted.put(Skill.HITPOINTS, 115);
		boosted.put(Skill.PRAYER, 43);
		energy = 1599;
		varps.put(VarPlayerID.OPTION_RUN, 1);
		varps.put(VarPlayerID.SA_ENERGY, 405);
		varps.put(VarPlayerID.SA_ATTACK, 1);
		varps.put(VarPlayerID.POISON, 6);
		varps.put(VarPlayerID.DISEASE, 3);
		varbits.put(VarbitID.STAMINA_ACTIVE, 1);
		active.add(Prayer.PIETY);
		Vitals v = now();
		assertTrue(v.loggedIn);
		assertEquals(115, v.hp);
		assertEquals(99, v.hpMax);
		assertEquals(43, v.prayer);
		assertEquals(15, v.runEnergy);
		assertTrue(v.running);
		assertTrue(v.stamina);
		assertEquals(40, v.specEnergy);
		assertTrue(v.specArmed);
		assertEquals(6, v.poisonVarp);
		assertEquals(3, v.diseaseVarp);
		assertTrue(v.anyPrayerOn);
	}

	@Test
	public void loggedOutPublishesNothing()
	{
		assertTrue(now().loggedIn);
		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
		assertSame("the last reading is not kept", Vitals.LOGGED_OUT, now());
	}

	@Test
	public void weaponFacts()
	{
		wear(ItemID.DRAGON_DAGGER, -1);
		Vitals v = now();
		assertTrue(v.weaponHasSpecial);
		assertEquals(25, v.weaponCost.getAsInt());

		wear(ItemID.ACB, -1);
		assertEquals("the game's own cost", 50, now().weaponCost.getAsInt());

		wear(77777, -1);
		v = now();
		assertTrue("listed by the game", v.weaponHasSpecial);
		assertFalse("but its special uses something else: no energy cost", v.weaponCost.isPresent());

		wear(ItemID.DRAGON_SCIMITAR, -1);
		assertFalse("not in the game's list", now().weaponHasSpecial);

		wear(ItemID.SOULREAPER_AXE_ORN, -1);
		varps.put(VarPlayerID.SOULREAPER_STACKS, 4);
		v = now();
		assertTrue(v.soulreaperWielded);
		assertEquals(4, v.soulStacks);
		assertTrue(v.weaponHasSpecial);
		assertFalse("Behead never has an energy cost", v.weaponCost.isPresent());

		wear(ItemID.DRAGON_DAGGER, ItemID.RONDACHE);
		varbits.put(VarbitID.RONDACHE_CHARGES, 13);
		v = now();
		assertFalse(v.soulreaperWielded);
		assertTrue(v.rondacheWorn);
		assertEquals(13, v.rondacheCharges);

		wear(ItemID.DRAGON_DAGGER, -1);
		v = now();
		assertFalse("shield off: back to the weapon", v.rondacheWorn);
		assertTrue(v.weaponHasSpecial);
		assertEquals(25, v.weaponCost.getAsInt());
	}

	@Test
	public void unknownWeaponNoNotch()
	{
		// enum 906 says special, but not an energy one: no notch, not dimmed, no exception
		wear(77777, -1);
		varps.put(VarPlayerID.SA_ENERGY, 100);
		OrbState s = new StateBuilder(Cfg.preset(com.superorbs.Preset.PVM), this::now).state(Orb.SPEC, 0).get();
		assertFalse(s.costNotch.isPresent());
		assertFalse(s.dimmed);
	}

	@Test
	public void noSpecialWeaponEmptyTrack()
	{
		wear(ItemID.DRAGON_SCIMITAR, -1);
		OrbState s = new StateBuilder(Cfg.with(), this::now).state(Orb.SPEC, 0).get();
		assertTrue(s.dimmed);
		assertEquals("the energy number is shown", "100", s.text);
	}

	@Test
	public void startingMidSessionReadsTheEquipment()
	{
		ItemContainer worn = mock(ItemContainer.class);
		Item[] items = new Item[14];
		items[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(ItemID.DRAGON_DAGGER, 1);
		when(worn.getItems()).thenReturn(items);
		when(worn.getItem(anyInt())).thenAnswer(i -> items[i.<Integer>getArgument(0)]);
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
		assertTrue("read on the first refresh, no event needed", now().weaponHasSpecial);
		// just after a hop the container is not there yet: keep what we knew (no empty-track flash)
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(null);
		c.onGameStateChanged(GameState.HOPPING);
		c.onGameStateChanged(GameState.LOGGED_IN);
		Vitals v = tick();
		assertTrue("kept while the container is missing", v.weaponHasSpecial);
		assertEquals(25, v.weaponCost.getAsInt());
		// the login screen (maybe another account next) forgets the worn items
		c.onGameStateChanged(GameState.LOGIN_SCREEN);
		c.onGameStateChanged(GameState.LOGGED_IN);
		assertFalse("nothing known after a logout", tick().weaponHasSpecial);
	}

	@Test
	public void missingContainerDoesNotShiftTheSpecClockTwice()
	{
		varps.put(VarPlayerID.SA_ENERGY, 500);
		wear(ItemID.DRAGON_DAGGER, -1, ItemID.LIGHTBEARER);
		for (int i = 0; i < 20; i++)
		{
			tick();
		}
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(null);
		c.onGameStateChanged(GameState.LOGGED_IN);
		assertEquals("no rebase while the container is missing", 21 / 25.0, tick().specRegenProgress, 1e-9);
	}

	@Test
	public void noContainerYetMeansTryAgain()
	{
		assertFalse(now().weaponHasSpecial);
		ItemContainer worn = mock(ItemContainer.class);
		Item[] items = new Item[14];
		items[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(ItemID.DRAGON_DAGGER, 1);
		when(worn.getItems()).thenReturn(items);
		when(worn.getItem(anyInt())).thenAnswer(i -> items[i.<Integer>getArgument(0)]);
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
		assertTrue(now().weaponHasSpecial);
		items[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(ItemID.DRAGON_SCIMITAR, 1);
		assertTrue("read once found: changes come by event", now().weaponHasSpecial);
	}

	@Test
	public void otherContainersAreNotEquipment()
	{
		wear(ItemID.DRAGON_DAGGER, -1);
		assertTrue("first read done", now().weaponHasSpecial);
		ItemContainer pack = mock(ItemContainer.class);
		Item[] items = new Item[28];
		java.util.Arrays.fill(items, new Item(ItemID.DRAGON_SCIMITAR, 1));
		when(pack.getItems()).thenReturn(items);
		when(pack.getItem(anyInt())).thenAnswer(i -> items[i.<Integer>getArgument(0)]);
		c.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, pack));
		assertTrue("the pack is not the worn items", now().weaponHasSpecial);
		assertEquals(25, now().weaponCost.getAsInt());
	}

	@Test
	public void loginReadsTheEquipmentOnTheNextTick()
	{
		wear(ItemID.DRAGON_SCIMITAR, -1);
		assertFalse("first read done", now().weaponHasSpecial);
		c.onGameStateChanged(GameState.LOGGING_IN);
		c.onGameStateChanged(GameState.LOGGED_IN);
		ItemContainer worn = mock(ItemContainer.class);
		Item[] items = new Item[14];
		items[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(ItemID.DRAGON_DAGGER, 1);
		when(worn.getItems()).thenReturn(items);
		when(worn.getItem(anyInt())).thenAnswer(i -> items[i.<Integer>getArgument(0)]);
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
		assertTrue(tick().weaponHasSpecial);
	}

	@Test
	public void hundredBetweenTickFlicksHoldTheRail()
	{
		StateBuilder states = new StateBuilder(Cfg.with("drainLine", true), this::now);
		active.add(Prayer.PROTECT_FROM_MELEE);
		tick();
		for (int i = 0; i < 100; i++)
		{
			active.clear();
			tick();
			assertEquals(0.2, states.state(Orb.PRAYER, i * 600L).get().fraction, 1e-9);
			active.add(Prayer.PROTECT_FROM_MELEE);
			assertEquals(0.2, states.state(Orb.PRAYER, i * 600L + 300).get().fraction, 1e-9);
		}
	}

	@Test
	public void oneMissedQuickFlickCountsBothPrayersOnce()
	{
		tick();
		varbits.put(VarbitID.QUICKPRAYER_ACTIVE, 1);
		active.add(Prayer.PROTECT_FROM_MELEE);
		active.add(Prayer.PIETY);
		assertEquals(0, now().drainProgress, 0);
		assertEquals(36 / 60.0, tick().drainProgress, 1e-9);
		active.clear();
		varbits.put(VarbitID.QUICKPRAYER_ACTIVE, 0);
		assertEquals(36 / 60.0, tick().drainProgress, 1e-9);
		wear(ItemID.ACB, -1);
		assertEquals(36 / 70.0, tick().drainProgress, 1e-9);
	}

	@Test
	public void continuousPrayerFillsThenCarriesTheExcess()
	{
		active.add(Prayer.PROTECT_FROM_MELEE);
		for (int i = 1; i <= 5; i++)
		{
			assertEquals(i / 5.0, tick().drainProgress, 1e-9);
		}
		boosted.put(Skill.PRAYER, 98);
		assertEquals(0.2, tick().drainProgress, 1e-9);
	}

	@Test
	public void unexpectedPointLossWhileOffResyncsProgress()
	{
		tick();
		active.add(Prayer.PIETY);
		tick();
		assertEquals(0.8, tick().drainProgress, 1e-9);
		active.clear();
		boosted.put(Skill.PRAYER, 98);
		assertEquals(0, tick().drainProgress, 0);
	}

	@Test
	public void drainCountsTheCurrentTickIncludingNewPrayers()
	{
		tick();
		active.add(Prayer.PIETY);
		assertEquals(24 / 60.0, tick().drainProgress, 1e-9);
		assertEquals(48 / 60.0, tick().drainProgress, 1e-9);
		active.add(Prayer.PROTECT_FROM_MELEE);
		boosted.put(Skill.PRAYER, 98);
		assertEquals((48 + 36 - 60) / 60.0, tick().drainProgress, 1e-9);
		active.clear();
		assertEquals(24 / 60.0, tick().drainProgress, 1e-9);
	}

	private void calibrateDrain()
	{
		wear(ItemID.DRAGON_DAGGER, -1); // prayer bonus 0: resistance 60
		boosted.put(Skill.PRAYER, 50);
		active.add(Prayer.PROTECT_FROM_MELEE); // 12 per tick: a point every 5 ticks
		tick();
		for (int i = 0; i < 6; i++)
		{
			tick();
		}
		boosted.put(Skill.PRAYER, 49);
		tick();
	}

	@Test
	public void drainCalibratesThenResetOnHop()
	{
		calibrateDrain();
		Vitals v = now();
		assertTrue(v.prayerTicks.isPresent());
		assertTrue(v.prayerSeconds.isPresent());
		c.onGameStateChanged(GameState.HOPPING);
		v = now();
		assertFalse("? again after a hop", v.prayerTicks.isPresent());
		assertFalse(v.prayerSeconds.isPresent());
	}

	/** Known HP phase, observed spec recharge and poison hit. */
	private Vitals makeExact()
	{
		boosted.put(Skill.HITPOINTS, 50);
		varps.put(VarPlayerID.POISON, 6);
		varps.put(VarPlayerID.SA_ENERGY, 500);
		tick();
		boosted.put(Skill.HITPOINTS, 51);
		varps.put(VarPlayerID.SA_ENERGY, 600);
		hitsplat(HitsplatID.POISON, me);
		Vitals v = tick();
		c.onVarbitChanged(rapidHealChanged());
		assertTrue(now().hpRegenExact);
		assertTrue(v.specRegenExact);
		assertTrue(v.poisonExact);
		for (int i = 0; i < 10; i++)
		{
			v = tick();
		}
		assertEquals(10 / 100.0, v.hpRegenProgress, 1e-9);
		return v;
	}

	@Test
	public void resetOnHop()
	{
		for (GameState gs : new GameState[]{GameState.HOPPING, GameState.LOGIN_SCREEN, GameState.CONNECTION_LOST})
		{
			setUp();
			makeExact();
			c.onGameStateChanged(gs);
			Vitals v = now();
			assertTrue(gs + " starts at the core timer offset (a lost connection keeps the clock, final review M4)", v.hpRegenExact);
			assertFalse(gs + " spec", v.specRegenExact);
			assertFalse(gs + " poison", v.poisonExact);
			// final review M4: core's Regeneration Meter keeps its HP clock through a lost connection
			assertEquals(gs + "", gs == GameState.CONNECTION_LOST ? 10 / 100.0 : 0.0, v.hpRegenProgress, 1e-9);
		}
		// a scene load is not a reset
		setUp();
		makeExact();
		c.onGameStateChanged(GameState.LOADING);
		Vitals v = now();
		assertTrue(v.hpRegenExact);
		assertEquals(10 / 100.0, v.hpRegenProgress, 1e-9);
	}

	@Test
	public void deathResetsTimersAndRestoresTheDrainCounter()
	{
		calibrateDrain();
		boosted.put(Skill.HITPOINTS, 40);
		tick();
		c.onVarbitChanged(rapidHealChanged());
		assertTrue(tick().hpRegenExact);
		c.onActorDeath(new ActorDeath(mock(Player.class)));
		assertTrue("someone else's death changes nothing", now().hpRegenExact);
		c.onActorDeath(new ActorDeath(me));
		Vitals v = now();
		// final review M4: core's Regeneration Meter keeps its HP clock through a death
		assertTrue(v.hpRegenExact);
		// prayer comes back full after the death: the counter is exactly 0, so the countdown is known at once
		active.clear();
		boosted.put(Skill.PRAYER, 99);
		tick();
		active.add(Prayer.PROTECT_FROM_MELEE);
		tick();
		v = tick();
		assertTrue("known straight after the restore", v.prayerTicks.isPresent());
	}

	@Test
	public void deathRestoreWaitsForFullPrayer()
	{
		c.onActorDeath(new ActorDeath(me));
		boosted.put(Skill.PRAYER, 50);
		tick();
		active.add(Prayer.PROTECT_FROM_MELEE);
		assertFalse("not full yet: still unknown", now().prayerTicks.isPresent());
		active.clear();
		boosted.put(Skill.PRAYER, 99);
		tick();
		active.add(Prayer.PROTECT_FROM_MELEE);
		assertTrue("full again: the counter is 0", now().prayerTicks.isPresent());
	}

	@Test
	public void aHopForgetsTheDeath()
	{
		c.onActorDeath(new ActorDeath(me));
		c.onGameStateChanged(GameState.HOPPING);
		tick();
		active.add(Prayer.PROTECT_FROM_MELEE);
		assertFalse("no restore credited after the hop", now().prayerTicks.isPresent());
	}

	/** Resistance 60 + 2 x the summed prayer bonus of everything worn sets the time shown. */
	@Test
	public void prayerBonusSlowsTheDrain()
	{
		// dagger 0 + two items of 5: bonus 10, resistance 80; melee protect drains 12 a tick
		wear(ItemID.DRAGON_DAGGER, ItemID.RUNE_KITESHIELD, ItemID.RING_OF_WEALTH);
		c.onActorDeath(new ActorDeath(me));
		tick(); // prayer full: counter exactly 0
		active.add(Prayer.PROTECT_FROM_MELEE);
		Vitals v = now();
		assertEquals("80 / 12 + 1", OptionalInt.of(7), v.prayerTicks);
		// The 99th loss is on tick 661, when the counter exceeds 99 × 80.
		assertEquals(OptionalInt.of(397), v.prayerSeconds);
	}

	/** Spec section 4: "?" only until the first drain; afterwards a time even on the tick a prayer comes on. */
	@Test
	public void prayerCentreKnownOnTheFirstTickAfterCalibration()
	{
		calibrateDrain();
		active.clear();
		assertFalse("off: no time", tick().prayerTicks.isPresent());
		active.add(Prayer.PROTECT_FROM_MELEE);
		Vitals on = tick();
		assertTrue("on, first tick", on.prayerTicks.isPresent());
		assertTrue(on.prayerSeconds.isPresent());
		// swap overheads inside one tick
		active.clear();
		active.add(Prayer.PROTECT_FROM_MISSILES);
		Vitals swapped = tick();
		assertTrue("swapped, that tick", swapped.prayerTicks.isPresent());
		assertTrue(swapped.prayerSeconds.isPresent());
		// and before the tick, on the frame the prayer comes on
		active.clear();
		tick();
		active.add(Prayer.PIETY);
		assertTrue("on, same frame", now().prayerTicks.isPresent());
	}

	@Test
	public void rapidHealFlickedInsideOneTickRestartsTheClock()
	{
		boosted.put(Skill.HITPOINTS, 50);
		for (int i = 0; i < 10; i++)
		{
			tick();
		}
		VarbitChanged e = new VarbitChanged();
		e.setVarbitId(VarbitID.PRAYER_RAPIDHEAL);
		c.onVarbitChanged(e);
		c.onVarbitChanged(e);
		assertEquals("on and off again: restarted", 1 / 100.0, tick().hpRegenProgress, 1e-9);
		VarbitChanged other = new VarbitChanged();
		other.setVarbitId(VarbitID.STAMINA_ACTIVE);
		c.onVarbitChanged(other);
		assertEquals("other varbits change nothing", 2 / 100.0, tick().hpRegenProgress, 1e-9);
	}

	private void hitsplat(int type, Player on)
	{
		Hitsplat h = mock(Hitsplat.class);
		when(h.getHitsplatType()).thenReturn(type);
		HitsplatApplied e = new HitsplatApplied();
		e.setActor(on);
		e.setHitsplat(h);
		c.onHitsplatApplied(e);
	}

	@Test
	public void poisonHitResyncsAfterTheTick()
	{
		varps.put(VarPlayerID.POISON, 6);
		for (int i = 0; i < 7; i++)
		{
			tick();
		}
		assertFalse(now().poisonExact);
		hitsplat(HitsplatID.POISON, me);
		Vitals v = tick();
		assertTrue(v.poisonExact);
		assertTrue(v.poisonActive);
		assertEquals("hit tick = start of the cycle", 0.0, v.poisonHitProgress, 1e-9);
		v = tick();
		assertEquals(1 / 30.0, v.poisonHitProgress, 1e-9);
		hitsplat(HitsplatID.VENOM, mock(Player.class));
		hitsplat(HitsplatID.DAMAGE_ME, me);
		assertEquals("other hits do not resync", 2 / 30.0, tick().poisonHitProgress, 1e-9);
		hitsplat(HitsplatID.VENOM, me);
		assertEquals(0.0, tick().poisonHitProgress, 1e-9);
	}

	@Test
	public void hpClockKeepsItsPhaseAcrossFoodDamageAndOnePointChanges()
	{
		boosted.put(Skill.HITPOINTS, 50);
		assertEquals(1 / 100.0, tick().hpRegenProgress, 1e-9);
		boosted.put(Skill.HITPOINTS, 51);
		assertEquals(2 / 100.0, tick().hpRegenProgress, 1e-9);
		assertFalse(now().hpRegenExact);
		boosted.put(Skill.HITPOINTS, 121);
		assertEquals(3 / 100.0, tick().hpRegenProgress, 1e-9);
		boosted.put(Skill.HITPOINTS, 120);
		assertEquals(4 / 100.0, tick().hpRegenProgress, 1e-9);
	}

	private static VarbitChanged rapidHealChanged()
	{
		VarbitChanged event = new VarbitChanged();
		event.setVarbitId(VarbitID.PRAYER_RAPIDHEAL);
		return event;
	}

	@Test
	public void rapidHealFlickBetweenTicksStillResetsTheHpClock()
	{
		tick();
		tick();
		active.add(Prayer.RAPID_HEAL);
		c.onVarbitChanged(rapidHealChanged());
		active.clear();
		c.onVarbitChanged(rapidHealChanged());
		assertEquals(0.0, now().hpRegenProgress, 1e-9);
		assertEquals(1 / 100.0, tick().hpRegenProgress, 1e-9);
	}

	@Test
	public void rapidHealHalvesAndRestartsTheHpClock()
	{
		boosted.put(Skill.HITPOINTS, 50);
		for (int i = 0; i < 10; i++)
		{
			tick();
		}
		active.add(Prayer.RAPID_HEAL);
		// as core RuneLite: the switch restarts the clock, then this tick counts (1 of 50)
		Vitals v = tick();
		assertEquals("switched: restarted, 50-tick period", 1 / 50.0, v.hpRegenProgress, 1e-9);
		v = tick();
		assertEquals(2 / 50.0, v.hpRegenProgress, 1e-9);
		active.remove(Prayer.RAPID_HEAL);
		assertEquals("switched off: restarted, 100-tick period", 1 / 100.0, tick().hpRegenProgress, 1e-9);
	}

	@Test
	public void specRegenClock()
	{
		varps.put(VarPlayerID.SA_ENERGY, 1000);
		tick();
		tick();
		assertEquals("held at 0 while full", 0.0, now().specRegenProgress, 1e-9);
		varps.put(VarPlayerID.SA_ENERGY, 500);
		tick();
		tick();
		assertEquals(2 / 50.0, now().specRegenProgress, 1e-9);
		assertTrue("the game holds the clock at 0 while full, so it is known from there", now().specRegenExact);
		varps.put(VarPlayerID.SA_ENERGY, 600);
		Vitals v = tick();
		assertTrue(v.specRegenExact);
		assertEquals(0.0, v.specRegenProgress, 1e-9);
		varps.put(VarPlayerID.SA_ENERGY, 850);
		tick();
		assertEquals("a restore potion is not regen", 1 / 50.0, now().specRegenProgress, 1e-9);
	}

	@Test
	public void lightbearerHalvesAndShiftsTheSpecClock()
	{
		varps.put(VarPlayerID.SA_ENERGY, 500);
		for (int i = 0; i < 30; i++)
		{
			tick();
		}
		assertEquals(30 / 50.0, now().specRegenProgress, 1e-9);
		wear(ItemID.DRAGON_DAGGER, -1, ItemID.LIGHTBEARER);
		// switched: 30 - 25 = 5 ticks kept, then this tick: 6 of 25
		assertEquals(6 / 25.0, tick().specRegenProgress, 1e-9);
		wear(ItemID.DRAGON_DAGGER, -1);
		assertEquals("taking it off: max(0, 6 - 25)", 1 / 50.0, tick().specRegenProgress, 1e-9);
	}

	@Test
	public void staminaTimeLeft()
	{
		varbits.put(VarbitID.STAMINA_ACTIVE, 1);
		varbits.put(VarbitID.STAMINA_DURATION, 20); // 200 ticks
		Vitals v = tick();
		assertTrue(v.stamina);
		assertEquals(1.0, v.staminaProgress, 1e-9);
		for (int i = 0; i < 5; i++)
		{
			v = tick();
		}
		assertEquals(195 / 200.0, v.staminaProgress, 1e-9);
		varbits.put(VarbitID.STAMINA_DURATION, 19);
		assertEquals(190 / 200.0, tick().staminaProgress, 1e-9);
		varbits.put(VarbitID.STAMINA_DURATION, 39); // another dose: a new longest time
		assertEquals(1.0, tick().staminaProgress, 1e-9);
		varbits.put(VarbitID.STAMINA_DURATION, 38);
		assertEquals("counts down from the new longest time", 380 / 390.0, tick().staminaProgress, 1e-9);
		varbits.put(VarbitID.STAMINA_ACTIVE, 0);
		varbits.put(VarbitID.STAMINA_DURATION, 0);
		v = tick();
		assertFalse(v.stamina);
		assertEquals(0.0, v.staminaProgress, 1e-9);
		// a fresh, shorter dose starts full again: the longest time is per stamina, not ever
		varbits.put(VarbitID.STAMINA_ACTIVE, 1);
		varbits.put(VarbitID.STAMINA_DURATION, 10);
		assertEquals(1.0, tick().staminaProgress, 1e-9);
		varbits.put(VarbitID.STAMINA_DURATION, 9);
		assertEquals(90 / 100.0, tick().staminaProgress, 1e-9);
	}

	@Test
	public void staminaSurvivesAHop()
	{
		varbits.put(VarbitID.STAMINA_ACTIVE, 1);
		varbits.put(VarbitID.STAMINA_DURATION, 0);
		tick();
		varbits.put(VarbitID.STAMINA_DURATION, 30); // drunk while watched: 300 ticks is the longest
		tick();
		varbits.put(VarbitID.STAMINA_DURATION, 6);
		assertEquals(60 / 300.0, tick().staminaProgress, 1e-9);
		c.onGameStateChanged(GameState.HOPPING);
		c.onGameStateChanged(GameState.LOGGED_IN);
		varbits.put(VarbitID.STAMINA_DURATION, 5);
		assertEquals("the game's own timer: same scale after a hop", 50 / 300.0, tick().staminaProgress, 1e-9);
		c.onGameStateChanged(GameState.CONNECTION_LOST);
		varbits.put(VarbitID.STAMINA_DURATION, 4);
		assertEquals(40 / 300.0, tick().staminaProgress, 1e-9);
	}

	@Test
	public void staminaFirstSeenMidDoseAssumesWholeDoses()
	{
		varbits.put(VarbitID.STAMINA_ACTIVE, 1);
		varbits.put(VarbitID.STAMINA_DURATION, 13);
		assertEquals("plugin started mid-dose: 13 of 20", 130 / 200.0, tick().staminaProgress, 1e-9);
		c.onGameStateChanged(GameState.LOGIN_SCREEN);
		varbits.put(VarbitID.STAMINA_DURATION, 25);
		c.onGameStateChanged(GameState.LOGGED_IN);
		assertEquals("after the login screen: seen fresh, two doses", 250 / 400.0, tick().staminaProgress, 1e-9);
		varbits.put(VarbitID.STAMINA_DURATION, 40);
		assertEquals("a dose drunk while watched counts exactly", 1.0, tick().staminaProgress, 1e-9);
	}

	@Test
	public void regenPotionCountdownRestartsOnAHop()
	{
		varbits.put(VarbitID.PRAYER_REGENERATION_POTION_TIMER, 30);
		for (int i = 0; i < 7; i++)
		{
			tick();
		}
		assertEquals(6 / 12.0, now().regenPotionProgress, 1e-9);
		c.onGameStateChanged(GameState.HOPPING);
		assertEquals("estimate again, even before the next tick", 0.0, now().regenPotionProgress, 1e-9);
	}

	@Test
	public void regenPotionInterval()
	{
		varbits.put(VarbitID.PRAYER_REGENERATION_POTION_TIMER, 30);
		Vitals v = tick();
		assertTrue(v.regenPotionActive);
		assertEquals(0.0, v.regenPotionProgress, 1e-9);
		for (int i = 0; i < 6; i++)
		{
			v = tick();
		}
		assertEquals(6 / 12.0, v.regenPotionProgress, 1e-9);
		varbits.put(VarbitID.PRAYER_REGENERATION_POTION_TIMER, 29);
		assertEquals("each step of the potion = a point: restart", 0.0, tick().regenPotionProgress, 1e-9);
		varbits.put(VarbitID.PRAYER_REGENERATION_POTION_TIMER, 0);
		assertFalse(tick().regenPotionActive);
	}

	@Test
	public void stateBuilderSeesTheCollector()
	{
		boosted.put(Skill.HITPOINTS, 30);
		varps.put(VarPlayerID.POISON, 6);
		tick();
		OrbState s = new StateBuilder(Cfg.with(), this::now).state(Orb.HP, 0).get();
		assertEquals("30", s.text);
		assertEquals(com.superorbs.model.Palette.POISON, s.discColour);
		assertEquals(OptionalInt.empty(), now().prayerTicks);
	}

	// ---- final review I1: the two halves of an upgraded prayer count once, gated as core RuneLite's PrayerType ----

	/** Runs the drain script with these prayers on and returns (ticks to next point, progress) after it. */
	private double[] drainWith(Prayer... on)
	{
		active.clear();
		c = new VitalsCollector(client, id -> id == ItemID.DRAGON_DAGGER ? 0 : 5);
		wear(ItemID.DRAGON_DAGGER, -1);
		boosted.put(Skill.PRAYER, 50);
		for (Prayer p : on)
		{
			active.add(p);
		}
		tick();
		for (int i = 0; i < 6; i++)
		{
			tick();
		}
		boosted.put(Skill.PRAYER, 49);
		tick();
		tick();
		Vitals v = now();
		assertTrue("calibrated", v.prayerTicks.isPresent());
		return new double[] {v.prayerTicks.getAsInt(), v.drainProgress};
	}

	private void assertCountsOnce(Prayer older, Prayer newer, int unlockedVarbit, int unlocked, int inLms, Prayer counted)
	{
		varbits.put(unlockedVarbit, unlocked);
		varbits.put(VarbitID.BR_INGAME, inLms);
		String what = older + "+" + newer + " unlocked=" + unlocked + " lms=" + inLms;
		active.clear();
		active.add(older);
		active.add(newer);
		assertEquals(what, EnumSet.of(counted), c.activePrayers());
		// both bits read active: drains exactly as one 12-effect prayer (Protect from Melee alone)
		double[] pair = drainWith(older, newer);
		double[] single = drainWith(Prayer.PROTECT_FROM_MELEE);
		assertEquals(what, single[0], pair[0], 0);
		assertEquals(what, single[1], pair[1], 1e-9);
		varbits.clear();
	}

	@Test
	public void eagleEyeAndDeadeyeCountOnce()
	{
		assertCountsOnce(Prayer.EAGLE_EYE, Prayer.DEADEYE, VarbitID.PRAYER_DEADEYE_UNLOCKED, 0, 0, Prayer.EAGLE_EYE);
		assertCountsOnce(Prayer.EAGLE_EYE, Prayer.DEADEYE, VarbitID.PRAYER_DEADEYE_UNLOCKED, 1, 0, Prayer.DEADEYE);
		assertCountsOnce(Prayer.EAGLE_EYE, Prayer.DEADEYE, VarbitID.PRAYER_DEADEYE_UNLOCKED, 1, 1, Prayer.EAGLE_EYE);
		assertCountsOnce(Prayer.EAGLE_EYE, Prayer.DEADEYE, VarbitID.PRAYER_DEADEYE_UNLOCKED, 0, 1, Prayer.EAGLE_EYE);
	}

	@Test
	public void mysticMightAndVigourCountOnce()
	{
		assertCountsOnce(Prayer.MYSTIC_MIGHT, Prayer.MYSTIC_VIGOUR, VarbitID.PRAYER_MYSTIC_VIGOUR_UNLOCKED, 0, 0, Prayer.MYSTIC_MIGHT);
		assertCountsOnce(Prayer.MYSTIC_MIGHT, Prayer.MYSTIC_VIGOUR, VarbitID.PRAYER_MYSTIC_VIGOUR_UNLOCKED, 1, 0, Prayer.MYSTIC_VIGOUR);
		assertCountsOnce(Prayer.MYSTIC_MIGHT, Prayer.MYSTIC_VIGOUR, VarbitID.PRAYER_MYSTIC_VIGOUR_UNLOCKED, 1, 1, Prayer.MYSTIC_MIGHT);
		assertCountsOnce(Prayer.MYSTIC_MIGHT, Prayer.MYSTIC_VIGOUR, VarbitID.PRAYER_MYSTIC_VIGOUR_UNLOCKED, 0, 1, Prayer.MYSTIC_MIGHT);
	}

	@Test
	public void otherPrayersAreNotGated()
	{
		active.add(Prayer.PROTECT_FROM_MELEE);
		active.add(Prayer.CHIVALRY);
		active.add(Prayer.RIGOUR);
		assertEquals(EnumSet.of(Prayer.PROTECT_FROM_MELEE, Prayer.CHIVALRY, Prayer.RIGOUR), c.activePrayers());
	}

	/** Piety / Zeal as core PrayerType: Zeal is enabled when unlocked OR in LMS; Piety counts only when Zeal is not. */
	@Test
	public void pietyAndZealCountOnce()
	{
		int[][] cases = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};
		for (int[] k : cases)
		{
			varbits.put(VarbitID.PRAYER_ZEAL_UNLOCKED, k[0]);
			varbits.put(VarbitID.BR_INGAME, k[1]);
			Prayer counted = k[0] != 0 || k[1] != 0 ? Prayer.ZEAL : Prayer.PIETY;
			String what = "zeal unlocked=" + k[0] + " lms=" + k[1];
			active.clear();
			active.add(Prayer.PIETY);
			active.add(Prayer.ZEAL);
			assertEquals(what, EnumSet.of(counted), c.activePrayers());
			// both bits read active: drains as one 24-effect prayer (Piety alone, Zeal locked)
			double[] pair = drainWith(Prayer.PIETY, Prayer.ZEAL);
			varbits.put(VarbitID.PRAYER_ZEAL_UNLOCKED, 0);
			varbits.put(VarbitID.BR_INGAME, 0);
			double[] single = drainWith(Prayer.PIETY);
			assertEquals(what, single[0], pair[0], 0);
			assertEquals(what, single[1], pair[1], 1e-9);
			varbits.clear();
		}
	}

	@Test
	public void zealAloneDrains24()
	{
		varbits.put(VarbitID.PRAYER_ZEAL_UNLOCKED, 1);
		double[] zeal = drainWith(Prayer.ZEAL);
		varbits.clear();
		double[] piety = drainWith(Prayer.PIETY);
		assertEquals(piety[0], zeal[0], 0);
		assertEquals(piety[1], zeal[1], 1e-9);
		assertEquals(24, com.superorbs.timer.PrayerDrainTable.sum(EnumSet.of(Prayer.ZEAL)));
	}

	/**
	 * Review 2, item 8: with the varbit definitions known, the prayer switches are read only when the varps behind
	 * them change; a change of those varps is seen at once.
	 */
	@Test
	public void prayersAreReadAgainOnlyWhenTheirVarpsChange()
	{
		net.runelite.api.VarbitComposition bit = mock(net.runelite.api.VarbitComposition.class);
		when(bit.getIndex()).thenReturn(VarPlayerID.PRAYER0);
		when(client.getVarbit(anyInt())).thenReturn(bit);
		active.add(Prayer.PIETY);
		varps.put(VarPlayerID.PRAYER0, 1);
		assertEquals(EnumSet.of(Prayer.PIETY), c.activePrayers());
		org.mockito.Mockito.clearInvocations(client);
		assertEquals(EnumSet.of(Prayer.PIETY), c.activePrayers());
		org.mockito.Mockito.verify(client, org.mockito.Mockito.never()).isPrayerActive(any(Prayer.class));
		active.clear();
		active.add(Prayer.RIGOUR);
		varps.put(VarPlayerID.PRAYER0, 2);
		assertEquals(EnumSet.of(Prayer.RIGOUR), c.activePrayers());
		active.clear();
		varps.put(VarPlayerID.PRAYER0, 0);
		assertTrue(c.activePrayers().isEmpty());
	}

	private void change(int id, int value)
	{
		VarbitChanged e = new VarbitChanged();
		e.setVarbitId(id);
		e.setValue(value);
		c.onVarbitChanged(e);
	}

	@Test public void onlyUninterruptedPrayerTicksDrain()
	{
		tick();
		Prayer p = Prayer.PROTECT_FROM_MELEE;
		active.add(p);
		change(p.getVarbit(), 1);
		assertEquals(0, tick().drainProgress, 0);
		for (int i = 0; i < 8; i++)
		{
			change(p.getVarbit(), 0);
			change(p.getVarbit(), 1);
			assertEquals(0, tick().drainProgress, 0);
		}
		assertEquals(.2, tick().drainProgress, 0);
		change(p.getVarbit(), 0);
		change(p.getVarbit(), 1);
		assertEquals(.2, tick().drainProgress, 0);
		assertEquals(.4, tick().drainProgress, 0);
	}

	@Test public void loginWaitsForTwoValidTicks()
	{
		c.onGameStateChanged(GameState.LOGIN_SCREEN);
		c.onGameStateChanged(GameState.LOGGED_IN);
		var clock = new com.superorbs.prayer.FlickClock();
		var states = new StateBuilder(Cfg.with("flickLine", true, "flickLineAlways", true, "lowPrayerFlash", true), this::now, clock);
		for (int i = 0; i < 3; i++)
		{
			real.put(Skill.PRAYER, i == 0 ? 0 : 99);
			boosted.put(Skill.PRAYER, i == 0 ? 0 : 5);
			clock.onTick(i * 600);
			tick();
			for (int j = 0; j < 4; j++)
			{
				if (j % 2 == 0) active.add(Prayer.PIETY); else active.clear();
				var s = states.state(Orb.PRAYER, i * 600 + j * 100).get();
				assertEquals(i == 2 && j % 2 == 0, s.lit);
				assertEquals(i < 2, Double.isNaN(s.flickLineProgress));
				if (i < 2) assertFalse(s.flashBright);
			}
		}
	}

	@Test public void quickPrayerPulseWithNoIndividualEvents()
	{
		active.add(Prayer.PIETY);
		varbits.put(VarbitID.QUICKPRAYER_ACTIVE, 1);
		for (int i = 0; i < 5; i++)
		{
			change(VarbitID.QUICKPRAYER_ACTIVE, 0);
			change(VarbitID.QUICKPRAYER_ACTIVE, 1);
			assertEquals(0, tick().drainProgress, 0);
		}
		assertEquals(.4, tick().drainProgress, 0);
	}
}
