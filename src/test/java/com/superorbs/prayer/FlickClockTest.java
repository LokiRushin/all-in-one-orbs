package com.superorbs.prayer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FlickClockTest
{
	@Test
	public void noLineBeforeTheFirstTick()
	{
		FlickClock c = new FlickClock();
		assertTrue(Double.isNaN(c.phase(5000)));
		assertFalse(c.lit(5000));
	}

	@Test
	public void phaseRunsFromZeroToOneOverTheTick()
	{
		FlickClock c = new FlickClock();
		c.onTick(1000);
		assertEquals(0.0, c.phase(1000), 1e-12);
		assertEquals(0.5, c.phase(1300), 1e-12);
		assertEquals(1.0, c.phase(1600), 1e-12);
		assertEquals("holds at 1 when the next tick is late", 1.0, c.phase(2500), 1e-12);
	}

	@Test
	public void nextTickRestartsTheSweep()
	{
		FlickClock c = new FlickClock();
		c.onTick(1000);
		c.onTick(1600);
		assertEquals(0.0, c.phase(1600), 1e-12);
		assertEquals(0.25, c.phase(1750), 1e-12);
	}

	@Test
	public void phaseNeverNegative()
	{
		FlickClock c = new FlickClock();
		c.onTick(1000);
		assertEquals(0.0, c.phase(900), 1e-12);
	}

	@Test
	public void litForTheFirst120ms()
	{
		FlickClock c = new FlickClock();
		c.onTick(1000);
		assertTrue(c.lit(1000));
		assertTrue(c.lit(1119));
		assertFalse(c.lit(1120));
		assertFalse(c.lit(1500));
		assertFalse("before the tick", c.lit(999));
	}

	@Test
	public void sinceTickIsUnclampedAndMinusOneBeforeAnyTick()
	{
		FlickClock c = new FlickClock();
		assertEquals(-1, c.sinceTick(500));
		c.onTick(1000);
		assertEquals(250, c.sinceTick(1250));
		assertEquals("past the tick length: not held at 600", 900, c.sinceTick(1900));
	}
}
