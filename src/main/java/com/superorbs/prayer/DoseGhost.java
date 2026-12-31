package com.superorbs.prayer;

import java.util.OptionalDouble;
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
	private static final int[] PRAYER_POTIONS = {_4DOSEPRAYERRESTORE, _3DOSEPRAYERRESTORE,
												 _2DOSEPRAYERRESTORE, _1DOSEPRAYERRESTORE,
												 BRUTAL_2DOSEPRAYERRESTORE, BRUTAL_1DOSEPRAYERRESTORE};
	private static final int[] EGNIOL = {GAUNTLET_POTION_4, GAUNTLET_POTION_3,
										 GAUNTLET_POTION_2, GAUNTLET_POTION_1};
	private static final int[] SUPER_RESTORES = {_4DOSE2RESTORE, _3DOSE2RESTORE, _2DOSE2RESTORE,
												 _1DOSE2RESTORE, BRUTAL_2DOSE2RESTORE, BRUTAL_1DOSE2RESTORE,
												 BR_4DOSE2RESTORE, BR_3DOSE2RESTORE, BR_2DOSE2RESTORE, BR_1DOSE2RESTORE};
	private static final int[] BLIGHTED = {BLIGHTED_4DOSE2RESTORE, BLIGHTED_3DOSE2RESTORE,
										   BLIGHTED_2DOSE2RESTORE, BLIGHTED_1DOSE2RESTORE};
	private static final int[] SANFEWS = {SANFEW_SALVE_4_DOSE, SANFEW_SALVE_3_DOSE,
										  SANFEW_SALVE_2_DOSE, SANFEW_SALVE_1_DOSE};
	private static final int[] WRENCHES = {SKILLCAPE_PRAYER, SKILLCAPE_PRAYER_TRIMMED, SKILLCAPE_MAX,
										   SKILLCAPE_MAX_WORN, DEAL_WRENCH_BLESSED};
	/** Ring of the gods (i): works as a holy wrench only while worn. */
	private static final int[] RINGS = {NZONE_ROTG, SW_ROTG, PVPA_ROTG};
	private static final int[] REGEN_POTIONS = {_4DOSE1PRAYER_REGENERATION, _3DOSE1PRAYER_REGENERATION,
												_2DOSE1PRAYER_REGENERATION, _1DOSE1PRAYER_REGENERATION};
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
			return OptionalDouble.empty();
		return OptionalDouble.of((double) (points + restorePerDose) / max);
	}

	/** Points one dose of the best carried restore gives at this prayer level (0 = none carried). */
	public static int restorePerDose(int prayerLevel, int carried, boolean wrench)
	{
		boolean w = wrench || (carried & WRENCH) != 0;
		int restored = 0;
		if ((carried & SANFEW) != 0)
			restored = Math.max(restored, 4 + (int) Math.floor(prayerLevel * (w ? .32 : .30)));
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
			return 0;
		if (in(PRAYER_POTIONS, itemId) || in(EGNIOL, itemId))
			return PRAYER_POTION;
		if (in(SUPER_RESTORES, itemId) || in(BLIGHTED, itemId))
			return SUPER_RESTORE;
		if (in(SANFEWS, itemId))
			return SANFEW;
		if (in(WRENCHES, itemId) || in(RINGS, itemId))
			return WRENCH;
		return in(REGEN_POTIONS, itemId) ? REGEN_POTION : 0;
	}

	public static final int HAS_EGNIOL = 32, HAS_BLIGHTED = 64;
	public static int inventoryKind(int id)
	{
		return in(RINGS, id) ? 0 : kind(id) | (in(EGNIOL, id) ? HAS_EGNIOL : in(BLIGHTED, id) ? HAS_BLIGHTED
																		  : 0);
	}

	private static boolean in(int[] ids, int id)
	{
		for (int i : ids)
		{
			if (i == id)
				return true;
		}
		return false;
	}
}
