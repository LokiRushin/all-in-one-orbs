package com.superorbs.prayer;

import com.superorbs.render.OrbState.Breathing;

/**
 * When the prayer orb's rim cues show (spec section 4, "How states show without symbols"). Pure decisions; the
 * values come from the game reading. One rim, one cue at a time, in order of importance: the low-prayer pulse (red,
 * R4: nothing may hide it), then the quick-prayers-off reminder (amber), then the regen-potion reminder (soft cyan).
 *
 * <p>The quick-prayers reminder (quick prayers off for a number of ticks in a place you chose) follows Prayer Reminder
 * by 1Defence (BSD 2-Clause, copyright (c) 2026 1Defence); the regen-potion reminder (one carried, none active) follows
 * Prayer Regeneration Helper by Supalosa (BSD 2-Clause, copyright (c) 2021 Supalosa). Ideas only, no code.
 */
public final class PrayerAlerts
{
	private PrayerAlerts()
	{
	}

	/**
	 * Quick prayers have been off, with no prayer on by hand either, for at least {@code delayTicks} game ticks in a
	 * saved region (review I1: a player praying by hand is protected and is never nagged). Turning quick prayers or any
	 * prayer on ends it at once (both are read every frame). Not at 0 points: nothing can be switched on then, and the
	 * low-prayer flash already speaks (review M2).
	 */
	public static boolean quickPrayerReminderDue(boolean enabled, boolean quickPrayersOn, boolean anyPrayerOn, int points,
		int ticksOff, int delayTicks, boolean inSavedRegion)
	{
		return enabled && !quickPrayersOn && !anyPrayerOn && points > 0 && inSavedRegion && ticksOff >= Math.max(0, delayTicks);
	}

	/** A prayer regeneration potion is carried and none is active. */
	public static boolean regenPotionReminderDue(boolean enabled, boolean carried, boolean active)
	{
		return enabled && carried && !active;
	}

	/** The one rim cue that shows. */
	public static Breathing rim(boolean lowPrayerRim, boolean quickPrayerReminder, boolean regenPotionReminder)
	{
		if (lowPrayerRim)
		{
			return Breathing.RED;
		}
		if (quickPrayerReminder)
		{
			return Breathing.AMBER;
		}
		return regenPotionReminder ? Breathing.SOFT : Breathing.NONE;
	}
}
