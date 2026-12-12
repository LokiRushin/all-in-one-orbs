package com.superorbs.prayer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FlickLineRuleTest
{
	@Test
	public void visibleWhilePrayerOn()
	{
		assertTrue(FlickLineRule.visible(true, 999, false));
		assertTrue(FlickLineRule.visible(true, 0, false));
	}

	@Test
	public void graceEndsAtFirstOffTick()
	{
		assertTrue(FlickLineRule.visible(false, -1, false));
		assertFalse(FlickLineRule.visible(false, 0, false));
		assertFalse(FlickLineRule.visible(false, 1000, false));
	}

	@Test
	public void alwaysOverrides()
	{
		assertTrue(FlickLineRule.visible(false, 1000, true));
	}

	@Test
	public void progressWrapsAndIsNonNegative()
	{
		assertEquals(0.0, FlickLineRule.progress(1000, 1000), 1e-12);
		assertEquals(0.5, FlickLineRule.progress(1300, 1000), 1e-12);
		assertEquals(0.5, FlickLineRule.progress(1300 + 600 * 7, 1000), 1e-12);
		double back = FlickLineRule.progress(1000, 1300); // now before the last tick
		assertEquals(0.5, back, 1e-12);
		for (long now = -2000; now < 2000; now += 37)
		{
			double p = FlickLineRule.progress(now, 500);
			assertTrue(p >= 0 && p < 1);
		}
	}
}
