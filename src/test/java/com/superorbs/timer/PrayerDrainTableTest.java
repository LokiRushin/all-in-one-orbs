package com.superorbs.timer;

import static org.junit.Assert.assertEquals;
import java.util.Arrays;
import java.util.Collections;
import net.runelite.api.Prayer;
import org.junit.Test;

public class PrayerDrainTableTest
{
	@Test
	public void values()
	{
		assertEquals(24, PrayerDrainTable.drainEffect(Prayer.PIETY));
		assertEquals(24, PrayerDrainTable.drainEffect(Prayer.ZEAL));
		// 1 point per 3 s since the game update of 12 August 2026 (was 24)
		assertEquals(12, PrayerDrainTable.drainEffect(Prayer.CHIVALRY));
		assertEquals(12, PrayerDrainTable.drainEffect(Prayer.PROTECT_FROM_MELEE));
		assertEquals(1, PrayerDrainTable.drainEffect(Prayer.THICK_SKIN));
	}

	@Test
	public void sumOfActive()
	{
		assertEquals(36, PrayerDrainTable.sum(Arrays.asList(Prayer.PIETY, Prayer.PROTECT_FROM_MELEE)));
		assertEquals(0, PrayerDrainTable.sum(Collections.<Prayer>emptyList()));
	}
}
