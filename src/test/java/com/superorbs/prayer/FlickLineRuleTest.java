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
}
