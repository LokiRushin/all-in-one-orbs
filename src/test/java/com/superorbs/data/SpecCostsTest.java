package com.superorbs.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/**
 * Enum 906 values as decoded from the game cache of 2026-12-05 (Fable review): dragon dagger 250, Armadyl crossbow
 * 500, granite maul 600, dragon pickaxe 1000, BRUT_DRAGON_SPEAR 50 (the lowest energy value in the enum), Soulreaper axe 1, Lithic sceptre 5, Weapon of Sol 7,
 * Rondache 10, Dragonfire shield 0; default (not listed) -1.
 */
public class SpecCostsTest
{
	static Client clientWithEnum(Map<Integer, Integer> values)
	{
		Client c = mock(Client.class);
		EnumComposition e = mock(EnumComposition.class);
		when(e.getIntValue(anyInt())).thenAnswer(i -> values.getOrDefault(i.<Integer>getArgument(0), -1));
		when(c.getEnum(SpecCosts.SPEC_ITEMS_ENUM)).thenReturn(e);
		return c;
	}

	private static Map<Integer, Integer> gameValues()
	{
		Map<Integer, Integer> m = new HashMap<>();
		m.put(ItemID.DRAGON_DAGGER, 250);
		m.put(ItemID.ACB, 500);
		m.put(ItemID.GRANITE_MAUL, 600);
		m.put(ItemID.DRAGON_PICKAXE, 1000);
		m.put(ItemID.BRUT_DRAGON_SPEAR, 50);
		m.put(ItemID.SOULREAPER, 1);
		m.put(ItemID.SOULREAPER_AXE_ORN, 1);
		m.put(ItemID.RONDACHE, 10);
		m.put(ItemID.DRAGONFIRE_SHIELD, 0);
		return m;
	}

	@Test
	public void costIsTheGamesValueInTenthsOfAPercent()
	{
		assertEquals(906, SpecCosts.SPEC_ITEMS_ENUM);
		SpecCosts s = new SpecCosts();
		Client c = clientWithEnum(gameValues());
		assertEquals(OptionalInt.of(25), SpecCosts.cost(s.value(c, ItemID.DRAGON_DAGGER)));
		assertEquals("the game says 50 where the old table said 40", OptionalInt.of(50), SpecCosts.cost(s.value(c, ItemID.ACB)));
		assertEquals(OptionalInt.of(60), SpecCosts.cost(s.value(c, ItemID.GRANITE_MAUL)));
		assertEquals(OptionalInt.of(100), SpecCosts.cost(s.value(c, ItemID.DRAGON_PICKAXE)));
		assertEquals("lowest energy cost", OptionalInt.of(5), SpecCosts.cost(s.value(c, ItemID.BRUT_DRAGON_SPEAR)));
		assertTrue(SpecCosts.hasSpecial(s.value(c, ItemID.BRUT_DRAGON_SPEAR)));
	}

	@Test
	public void ownResourceSpecialsHaveASpecialButNoEnergyCost()
	{
		SpecCosts s = new SpecCosts();
		Client c = clientWithEnum(gameValues());
		for (int id : new int[]{ItemID.SOULREAPER, ItemID.SOULREAPER_AXE_ORN, ItemID.RONDACHE})
		{
			int v = s.value(c, id);
			assertTrue(id + " has a special", SpecCosts.hasSpecial(v));
			assertFalse(id + " never gets a notch", SpecCosts.cost(v).isPresent());
		}
		assertFalse("Weapon of Sol (7)", SpecCosts.cost(7).isPresent());
		assertFalse("49 is not energy", SpecCosts.cost(49).isPresent());
		assertEquals("rounds up: never a notch below what the game needs", OptionalInt.of(6), SpecCosts.cost(51));
	}

	@Test
	public void notListedOrZeroIsNoSpecial()
	{
		SpecCosts s = new SpecCosts();
		Client c = clientWithEnum(gameValues());
		assertEquals(-1, s.value(c, ItemID.DRAGON_SCIMITAR));
		assertFalse(SpecCosts.hasSpecial(s.value(c, 99999)));
		assertFalse(SpecCosts.cost(s.value(c, 99999)).isPresent());
		assertFalse("value 0: the special costs nothing, not ours", SpecCosts.hasSpecial(s.value(c, ItemID.DRAGONFIRE_SHIELD)));
		assertEquals("unarmed", -1, s.value(c, -1));
		assertEquals(-1, s.value(c, 0));
	}

	@Test
	public void missingEnumMeansNoSpecialAndAsksAgain()
	{
		Client c = mock(Client.class);
		SpecCosts s = new SpecCosts();
		assertEquals(-1, s.value(c, ItemID.DRAGON_DAGGER));
		EnumComposition e = mock(EnumComposition.class);
		when(e.getIntValue(ItemID.DRAGON_DAGGER)).thenReturn(250);
		when(c.getEnum(SpecCosts.SPEC_ITEMS_ENUM)).thenReturn(e);
		assertEquals("not cached while the enum was missing", 250, s.value(c, ItemID.DRAGON_DAGGER));
	}

	@Test
	public void cachedPerItemId()
	{
		Client c = clientWithEnum(gameValues());
		SpecCosts s = new SpecCosts();
		s.value(c, ItemID.DRAGON_DAGGER);
		s.value(c, ItemID.DRAGON_DAGGER);
		s.value(c, 99999);
		s.value(c, 99999);
		verify(c, times(2)).getEnum(SpecCosts.SPEC_ITEMS_ENUM);
		assertEquals(250, s.value(c, ItemID.DRAGON_DAGGER));
		assertEquals(-1, s.value(c, 99999));
	}

	@Test
	public void soulreaperAndRondacheIds()
	{
		assertTrue(SpecCosts.isSoulreaper(ItemID.SOULREAPER));
		assertTrue(SpecCosts.isSoulreaper(ItemID.SOULREAPER_AXE_ORN));
		assertFalse(SpecCosts.isSoulreaper(ItemID.SOULREAPER_AXE_HEAD));
		assertTrue(SpecCosts.isRondache(ItemID.RONDACHE));
		assertFalse(SpecCosts.isRondache(ItemID.DINHS_BULWARK));
	}
}
