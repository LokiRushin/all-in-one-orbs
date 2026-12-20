package com.superorbs.prayer;

import java.util.OptionalDouble;
import net.runelite.api.gameval.ItemID;
import static net.runelite.api.gameval.ItemID.*;

/**
 * The dose ghost (spec section 4, "Prayer dose fits"): where one carried prayer-restoring dose would take the prayer
 * points, shown only while the whole dose fits under the maximum. Pure; the collector gives it the item ids it reads.
 *
 * <p>The item list and the restore formulas follow core RuneLite's Prayer plugin ({@code PrayerRestoreType},
 * {@code PrayerPlugin.updatePotionBonus}, {@code PrayerDoseOverlay}: shown only when the points missing are at least
 * one dose), BSD 2-Clause, copyright (c) 2017 Adam, 2018 Raqes and RuneLite contributors; LITE Regen Meters'
 * {@code updatePotionBonus} is the same. The prayer regeneration potion ids are those Prayer Regeneration Helper
 * watches (BSD 2-Clause, copyright (c) 2021 Supalosa). Only ids and formulas are taken, no code.
 */
public final class DoseGhost
{
	public static final int PRAYER_POTION = 1;
	public static final int SUPER_RESTORE = 2;
	public static final int SANFEW = 4;
	/** Holy wrench and the items that carry its bonus (prayer cape, max cape, ring of the gods (i)). */
	public static final int WRENCH = 8;
	/** A prayer regeneration potion (the regen-potion reminder, not the dose ghost). */
	public static final int REGEN_POTION = 16;

	private static final int[] PRAYER_POTIONS = {ItemID._4DOSEPRAYERRESTORE, ItemID._3DOSEPRAYERRESTORE,
		ItemID._2DOSEPRAYERRESTORE, ItemID._1DOSEPRAYERRESTORE, ItemID.GAUNTLET_POTION_4, ItemID.GAUNTLET_POTION_3,
		ItemID.GAUNTLET_POTION_2, ItemID.GAUNTLET_POTION_1};
	private static final int[] SUPER_RESTORES = {ItemID._4DOSE2RESTORE, ItemID._3DOSE2RESTORE, ItemID._2DOSE2RESTORE,
		ItemID._1DOSE2RESTORE, ItemID.BLIGHTED_4DOSE2RESTORE, ItemID.BLIGHTED_3DOSE2RESTORE,
		ItemID.BLIGHTED_2DOSE2RESTORE, ItemID.BLIGHTED_1DOSE2RESTORE};
	private static final int[] SANFEWS = {ItemID.SANFEW_SALVE_4_DOSE, ItemID.SANFEW_SALVE_3_DOSE,
		ItemID.SANFEW_SALVE_2_DOSE, ItemID.SANFEW_SALVE_1_DOSE};
	private static final int[] WRENCHES = {ItemID.SKILLCAPE_PRAYER, ItemID.SKILLCAPE_PRAYER_TRIMMED, ItemID.SKILLCAPE_MAX,
		ItemID.SKILLCAPE_MAX_WORN, ItemID.DEAL_WRENCH_BLESSED, ItemID.NZONE_ROTG};
	private static final int[] REGEN_POTIONS = {ItemID._4DOSE1PRAYER_REGENERATION, ItemID._3DOSE1PRAYER_REGENERATION,
		ItemID._2DOSE1PRAYER_REGENERATION, ItemID._1DOSE1PRAYER_REGENERATION};

	private DoseGhost()
	{
	}

	/**
	 * The fill level one dose would reach, as a fraction of the maximum; empty unless a dose is carried and all of it
	 * fits (the points missing are at least one dose).
	 */
	public static OptionalDouble level(int points, int max, int restorePerDose)
	{
		if (restorePerDose <= 0 || max <= 0 || points < 0 || max - points < restorePerDose)
		{
			return OptionalDouble.empty();
		}
		return OptionalDouble.of((double) (points + restorePerDose) / max);
	}

	/** Points one dose of the best carried restore gives at this prayer level (0 = none carried). */
	public static int restorePerDose(int prayerLevel, int carried, boolean wrench)
	{
		boolean w = wrench || (carried & WRENCH) != 0;
		int restored = 0;
		if ((carried & SANFEW) != 0)
		{
			restored = Math.max(restored, 4 + (int) Math.floor(prayerLevel * (w ? .32 : .30)));
		}
		if ((carried & SUPER_RESTORE) != 0)
		{
			restored = Math.max(restored, 8 + (int) Math.floor(prayerLevel * (w ? .27 : .25)));
		}
		if ((carried & PRAYER_POTION) != 0)
		{
			restored = Math.max(restored, 7 + (int) Math.floor(prayerLevel * (w ? .27 : .25)));
		}
		return restored;
	}

	/** Which kind of item this is (one of the flags), 0 for anything else. */
	public static int kind(int itemId)
	{
		if (itemId <= 0)
		{
			return 0;
		}
		if (in(PRAYER_POTIONS, itemId))
		{
			return PRAYER_POTION;
		}
		if (in(SUPER_RESTORES, itemId))
		{
			return SUPER_RESTORE;
		}
		if (in(SANFEWS, itemId))
		{
			return SANFEW;
		}
		if (in(WRENCHES, itemId))
		{
			return WRENCH;
		}
		return in(REGEN_POTIONS, itemId) ? REGEN_POTION : 0;
	}

	/** The flags of every item in a container's ids (-1 / 0 = empty slot). */
	public static int carried(int[] itemIds)
	{
		int f = 0;
		if (itemIds != null)
		{
			for (int id : itemIds)
			{
				f |= kind(id);
			}
		}
		return f;
	}

	private static boolean in(int[] ids, int id)
	{
		for (int i : ids)
		{
			if (i == id)
			{
				return true;
			}
		}
		return false;
	}
}
