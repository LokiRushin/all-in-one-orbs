package com.superorbs.prayer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.OptionalDouble;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class DoseGhostTest
{
	@Test
	public void doseGhostOnlyWhenFits()
	{
		assertFalse("70/99 + 31 would pass the maximum", DoseGhost.level(70, 99, 31).isPresent());
		OptionalDouble g = DoseGhost.level(60, 99, 31);
		assertTrue(g.isPresent());
		assertEquals(91 / 99.0, g.getAsDouble(), 1e-12);
	}

	@Test
	public void exactlyFittingDoseShowsAndNothingAtFullOrWithoutAPotion()
	{
		assertEquals("68 + 31 = 99 fits exactly (core: missing < restore hides)", 1.0, DoseGhost.level(68, 99, 31).getAsDouble(), 1e-12);
		assertFalse(DoseGhost.level(99, 99, 31).isPresent());
		assertFalse("boosted above the level", DoseGhost.level(105, 99, 31).isPresent());
		assertFalse("no potion carried", DoseGhost.level(10, 99, 0).isPresent());
		assertFalse("no prayer level read", DoseGhost.level(0, 0, 31).isPresent());
	}

	@Test
	public void restorePerDoseFollowsCorePrayer()
	{
		// prayer potion floor(7 + 25 %), super restore floor(8 + 25 %), sanfew floor(4 + 30 %); wrench 27 % / 32 %
		assertEquals(31, DoseGhost.restorePerDose(99, DoseGhost.PRAYER_POTION, false));
		assertEquals(32, DoseGhost.restorePerDose(99, DoseGhost.SUPER_RESTORE, false));
		assertEquals(33, DoseGhost.restorePerDose(99, DoseGhost.SANFEW, false));
		assertEquals(33, DoseGhost.restorePerDose(99, DoseGhost.PRAYER_POTION, true));
		assertEquals(34, DoseGhost.restorePerDose(99, DoseGhost.SUPER_RESTORE, true));
		assertEquals(35, DoseGhost.restorePerDose(99, DoseGhost.SANFEW, true));
		assertEquals("the best carried dose counts", 32, DoseGhost.restorePerDose(99, DoseGhost.PRAYER_POTION | DoseGhost.SUPER_RESTORE, false));
		assertEquals(0, DoseGhost.restorePerDose(99, 0, true));
		assertEquals(17, DoseGhost.restorePerDose(43, DoseGhost.PRAYER_POTION, false));
	}

	@Test
	public void itemKinds()
	{
		assertEquals(DoseGhost.PRAYER_POTION, DoseGhost.kind(ItemID._2DOSEPRAYERRESTORE));
		assertEquals(DoseGhost.PRAYER_POTION, DoseGhost.kind(ItemID.GAUNTLET_POTION_4));
		assertEquals(DoseGhost.SUPER_RESTORE, DoseGhost.kind(ItemID.BLIGHTED_1DOSE2RESTORE));
		assertEquals(DoseGhost.SANFEW, DoseGhost.kind(ItemID.SANFEW_SALVE_3_DOSE));
		assertEquals(DoseGhost.WRENCH, DoseGhost.kind(ItemID.NZONE_ROTG));
		assertEquals(DoseGhost.WRENCH, DoseGhost.kind(ItemID.SKILLCAPE_MAX_WORN));
		assertEquals(DoseGhost.REGEN_POTION, DoseGhost.kind(ItemID._1DOSE1PRAYER_REGENERATION));
		assertEquals(0, DoseGhost.kind(ItemID.ABYSSAL_WHIP));
		assertEquals(0, DoseGhost.kind(-1));
	}

	@Test
	public void carriedFlagsOverAContainer()
	{
		int[] inv = {-1, ItemID.ABYSSAL_WHIP, ItemID._4DOSEPRAYERRESTORE, ItemID._3DOSE1PRAYER_REGENERATION};
		int f = DoseGhost.carried(inv);
		assertEquals(DoseGhost.PRAYER_POTION | DoseGhost.REGEN_POTION, f);
	}
}
