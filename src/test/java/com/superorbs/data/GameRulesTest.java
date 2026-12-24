package com.superorbs.data;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

import com.superorbs.prayer.DoseGhost;
import com.superorbs.timer.PrayerDrainTable;
import java.util.*;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Before;
import org.junit.Test;

/** Rules of the game the readings must follow; each test names the OSRS Wiki page it comes from. */
public class GameRulesTest
{
	private Client client;
	private Player me;
	private final Map<Integer, Integer> varps = new HashMap<>();
	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Skill, Integer> boosted = new HashMap<>();
	private final Set<Prayer> active = EnumSet.noneOf(Prayer.class);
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
		when(client.getRealSkillLevel(any(Skill.class))).thenReturn(99);
		when(client.isPrayerActive(any(Prayer.class))).thenAnswer(i -> active.contains(i.<Prayer>getArgument(0)));
		EnumComposition e = mock(EnumComposition.class);
		when(e.getIntValue(anyInt())).thenReturn(-1);
		when(client.getEnum(906)).thenReturn(e);
		varps.put(VarPlayerID.SA_ENERGY, 1000);
		c = new VitalsCollector(client, id -> 0);
	}

	private Vitals tick()
	{
		c.onGameTick();
		return c.snapshot();
	}

	private void container(int which, int... ids)
	{
		ItemContainer box = mock(ItemContainer.class);
		Item[] items = new Item[ids.length];
		for (int i = 0; i < ids.length; i++)
			items[i] = new Item(ids[i], 1);
		when(box.getItems()).thenReturn(items);
		when(client.getItemContainer(which)).thenReturn(box);
		c.onItemContainerChanged(new ItemContainerChanged(which, box));
	}

	/** Wiki "Chivalry", change of 12 August 2026: 1 point per 3 s (effect 12), was 1.5 s. Core PrayerType: 12. */
	@Test
	public void chivalryDrains12()
	{
		assertEquals(12, PrayerDrainTable.drainEffect(Prayer.CHIVALRY));
	}

	/** Chivalry on the orb: after the first lost point the shown time is right. */
	@Test
	public void chivalryTimeLeftOnTheOrb()
	{
		active.add(Prayer.CHIVALRY);
		int counter = 0;
		int points = 90;
		Vitals v = null;
		for (int i = 0; i < 40; i++)
		{
			counter += 12;
			if (counter > 60)
			{
				counter -= 60;
				points--;
			}
			boosted.put(Skill.PRAYER, points);
			v = tick();
		}
		int real = (int) Math.round(0.6 * ((points * 60 - counter) / 12 + 1));
		assertEquals("seconds of Chivalry left", real, v.prayerSeconds.getAsInt(), 6);
	}

	/** Wiki "Ring of the gods (i)": must be worn, "does not work when in the player's inventory". */
	@Test
	public void ringOfTheGodsInTheInventoryIsNoWrench()
	{
		container(InventoryID.WORN);
		container(InventoryID.INV, ItemID._4DOSEPRAYERRESTORE, ItemID.NZONE_ROTG);
		assertEquals("7 + 25 % of 99", 31, tick().doseRestore);
	}

	/** Wiki infobox of the same page: ids 13202 (Nightmare Zone), 25252 (Soul Wars), 26764 (Emir's Arena). */
	@Test
	public void soulWarsAndEmirsArenaRingsCountWhenWorn()
	{
		for (int ring : new int[] {ItemID.NZONE_ROTG, ItemID.SW_ROTG, ItemID.PVPA_ROTG})
		{
			container(InventoryID.WORN, ring);
			container(InventoryID.INV, ItemID._4DOSEPRAYERRESTORE);
			assertEquals("ring " + ring + ": 7 + 27 % of 99", 33, tick().doseRestore);
		}
	}

	/** Wiki "Prayer mix", "Super restore mix", "Super restore (Last Man Standing)": the potions' own formulas. */
	@Test
	public void mixesAndLastManStandingRestoresCount()
	{
		for (int id : new int[] {ItemID.BRUTAL_2DOSEPRAYERRESTORE, ItemID.BRUTAL_1DOSEPRAYERRESTORE})
			assertEquals(DoseGhost.PRAYER_POTION, DoseGhost.kind(id));
		for (int id : new int[] {ItemID.BRUTAL_2DOSE2RESTORE, ItemID.BRUTAL_1DOSE2RESTORE, ItemID.BR_4DOSE2RESTORE,
			ItemID.BR_3DOSE2RESTORE, ItemID.BR_2DOSE2RESTORE, ItemID.BR_1DOSE2RESTORE})
			assertEquals(DoseGhost.SUPER_RESTORE, DoseGhost.kind(id));
	}

	/**
	 * Wiki "Hitpoints cape": 2 hitpoints a minute, its bar is "functionally independent from your natural
	 * regeneration bar" and hidden by Rapid Heal. The cape's own clock cannot be read: the time is an estimate then.
	 */
	@Test
	public void withAHitpointsOrMaxCapeTheNextHitpointIsAnEstimate()
	{
		c.onGameStateChanged(GameState.HOPPING);
		c.onGameStateChanged(GameState.LOGGED_IN);
		boosted.put(Skill.HITPOINTS, 50);
		for (int cape : new int[] {ItemID.SKILLCAPE_HITPOINTS, ItemID.SKILLCAPE_HITPOINTS_TRIMMED, ItemID.SKILLCAPE_MAX_WORN})
		{
			container(InventoryID.WORN, cape);
			assertTrue(tick().capeHeals);
			active.add(Prayer.RAPID_HEAL);
			assertFalse("Rapid Heal replaces it", tick().capeHeals);
			active.clear();
		}
		container(InventoryID.WORN, ItemID.SKILLCAPE_PRAYER);
		assertFalse(tick().capeHeals);
	}

	/**
	 * Wiki "Poison": one-off poison splats (Xarpus, lizardman shaman, nettles) are not the recurring hit; that one
	 * always lowers the severity (the varp). A splat without a varp change must not restart the 30-tick clock.
	 */
	@org.junit.Ignore("not known yet: do the splat and the poison value change in the same tick?")
	@Test
	public void oneOffPoisonSplatDoesNotMoveTheClock()
	{
		varps.put(VarPlayerID.POISON, 30);
		tick();
		varps.put(VarPlayerID.POISON, 29);
		splat(HitsplatID.POISON);
		tick(); // the real recurring hit
		for (int i = 0; i < 20; i++)
			tick();
		assertEquals(10, c.snapshot().poisonTicks);
		splat(HitsplatID.POISON); // standing in a poison pool: severity unchanged
		assertEquals("the recurring hit still comes in 9 ticks", 9, tick().poisonTicks);
	}

	private void splat(int type)
	{
		Hitsplat h = mock(Hitsplat.class);
		when(h.getHitsplatType()).thenReturn(type);
		HitsplatApplied e = new HitsplatApplied();
		e.setActor(me);
		e.setHitsplat(h);
		c.onHitsplatApplied(e);
	}

	/** The clock is held at 0 while full (core Regeneration Meter), so after a special from 100 % it is known. */
	@Test
	public void specClockIsKnownAfterASpecialFromFull()
	{
		tick();
		varps.put(VarPlayerID.SA_ENERGY, 500);
		assertTrue("first 30 s after a special say '?' instead of the time", tick().specRegenExact);
	}

	/** Potion point (+1 every 12 ticks) and a drained point in the same tick cancel out: the ring must not stick. */
	@Test
	public void drainRingSurvivesARegenPotionPointInTheSameTick()
	{
		active.add(Prayer.PROTECT_FROM_MELEE);
		int counter = 0;
		int points = 80;
		int potion = 60;
		varbits.put(VarbitID.PRAYER_REGENERATION_POTION_TIMER, potion);
		int wrong = 0;
		int stuck = 0;
		String first = null;
		for (int i = 1; i <= 600; i++)
		{
			counter += 12;
			if (counter > 60)
			{
				counter -= 60;
				points--;
			}
			if (i % 12 == 0)
			{
				points++;
				varbits.put(VarbitID.PRAYER_REGENERATION_POTION_TIMER, --potion);
			}
			boosted.put(Skill.PRAYER, points);
			Vitals v = tick();
			if (i < 30)
				continue; // calibrated by now
			double truth = counter / 60.0;
			if (Math.abs(v.drainProgress - truth) > 0.25)
			{
				wrong++;
				if (first == null)
					first = "tick " + i + ": shown " + v.drainProgress + ", real " + truth;
			}
			if (v.drainProgress == 1.0 && truth < 0.75)
				stuck++;
		}
		assertEquals("ticks with a wrong ring of 571, " + stuck + " of them stuck full; first " + first, 0, wrong);
	}

	/**
	 * Wiki "Poison": no hit while an interface (a bank) is open, "It will hit once immediately after the interface is
	 * closed". Once the 30 ticks pass without a hit the clock is no longer known.
	 */
	@Test
	public void aMissedPoisonHitIsNoLongerExact()
	{
		varps.put(VarPlayerID.POISON, 30);
		tick();
		varps.put(VarPlayerID.POISON, 29);
		splat(HitsplatID.POISON);
		tick();
		for (int i = 0; i < 35; i++)
			tick(); // the bank is open: no hit at tick 30
		Vitals v = c.snapshot();
		assertFalse("shown as exact: next hit in " + v.poisonTicks + " ticks; it hits as soon as the bank closes", v.poisonExact);
	}
}
