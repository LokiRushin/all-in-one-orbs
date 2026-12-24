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
	public void lowPrayerIsAtTheThresholdOrBelow()
	{
		boolean low = StateBuilder.lowPrayer(10, 99, 10);
		assertTrue("10 points with the threshold at 10 is low", low);
		assertFalse(StateBuilder.lowPrayer(11, 99, 10));
	}

	@Test
	public void reminderAfterDelay()
	{
		boolean saved = true;
		assertFalse("2 of 3 ticks", PrayerAlerts.quickPrayerReminderDue(false, false, 50, 2, 3, saved));
		assertTrue("3 ticks off in a saved region", PrayerAlerts.quickPrayerReminderDue(false, false, 50, 3, 3, saved));
		assertEquals(Breathing.AMBER, PrayerAlerts.rim(PrayerAlerts.quickPrayerReminderDue(false, false, 50, 3, 3, saved), false));
		assertEquals("unsaved region", Breathing.NONE,
			PrayerAlerts.rim(PrayerAlerts.quickPrayerReminderDue(false, false, 50, 3, 3, false), false));
		assertFalse("quick prayers back on: at once", PrayerAlerts.quickPrayerReminderDue(true, false, 50, 30, 3, saved));
		assertTrue("no delay", PrayerAlerts.quickPrayerReminderDue(false, false, 50, 0, 0, saved));
		assertFalse("praying by hand is protected: never nagged", PrayerAlerts.quickPrayerReminderDue(false, true, 50, 30, 3, saved));
		assertFalse("0 points: nothing to switch on", PrayerAlerts.quickPrayerReminderDue(false, false, 0, 30, 3, saved));
	}

	@Test
	public void theQuickPrayerReminderOutranksThePotion()
	{
		assertEquals(Breathing.AMBER, PrayerAlerts.rim(true, true));
		assertEquals(Breathing.SOFT, PrayerAlerts.rim(false, true));
		assertEquals(Breathing.NONE, PrayerAlerts.rim(false, false));
	}
}
