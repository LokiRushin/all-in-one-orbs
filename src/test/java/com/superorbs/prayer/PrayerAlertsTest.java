package com.superorbs.prayer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.StateBuilder;
import com.superorbs.render.OrbState.Breathing;
import org.junit.Test;

public class PrayerAlertsTest
{
	@Test
	public void lowPrayerBreathes()
	{
		boolean low = StateBuilder.lowPrayer(10, 99, 10);
		assertTrue("10 points with the threshold at 10 is low", low);
		assertEquals(Breathing.RED, PrayerAlerts.rim(low, false, false));
		assertEquals(Breathing.NONE, PrayerAlerts.rim(StateBuilder.lowPrayer(11, 99, 10), false, false));
	}

	@Test
	public void reminderAfterDelay()
	{
		boolean saved = true;
		assertFalse("2 of 3 ticks", PrayerAlerts.quickPrayerReminderDue(true, false, false, 50, 2, 3, saved));
		assertTrue("3 ticks off in a saved region", PrayerAlerts.quickPrayerReminderDue(true, false, false, 50, 3, 3, saved));
		assertEquals(Breathing.AMBER, PrayerAlerts.rim(false, PrayerAlerts.quickPrayerReminderDue(true, false, false, 50, 3, 3, saved), false));
		assertEquals("unsaved region", Breathing.NONE,
			PrayerAlerts.rim(false, PrayerAlerts.quickPrayerReminderDue(true, false, false, 50, 3, 3, false), false));
		assertFalse("quick prayers back on: at once", PrayerAlerts.quickPrayerReminderDue(true, true, false, 50, 30, 3, saved));
		assertFalse("switched off", PrayerAlerts.quickPrayerReminderDue(false, false, false, 50, 30, 3, saved));
		assertTrue("no delay", PrayerAlerts.quickPrayerReminderDue(true, false, false, 50, 0, 0, saved));
		assertFalse("praying by hand is protected: never nagged", PrayerAlerts.quickPrayerReminderDue(true, false, true, 50, 30, 3, saved));
		assertFalse("0 points: nothing to switch on", PrayerAlerts.quickPrayerReminderDue(true, false, false, 0, 30, 3, saved));
	}

	@Test
	public void regenPotionReminder()
	{
		assertTrue(PrayerAlerts.regenPotionReminderDue(true, true, false));
		assertFalse("one is active", PrayerAlerts.regenPotionReminderDue(true, true, true));
		assertFalse("none carried", PrayerAlerts.regenPotionReminderDue(true, false, false));
		assertFalse("off", PrayerAlerts.regenPotionReminderDue(false, true, false));
	}

	@Test
	public void lowPrayerOutranksTheRemindersAndTheQuickPrayerReminderOutranksThePotion()
	{
		assertEquals(Breathing.RED, PrayerAlerts.rim(true, true, true));
		assertEquals(Breathing.AMBER, PrayerAlerts.rim(false, true, true));
		assertEquals(Breathing.SOFT, PrayerAlerts.rim(false, false, true));
		assertEquals(Breathing.NONE, PrayerAlerts.rim(false, false, false));
	}
}
