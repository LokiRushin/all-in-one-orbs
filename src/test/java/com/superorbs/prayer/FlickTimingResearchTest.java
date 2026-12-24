package com.superorbs.prayer;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Prayer flick timing checked against the OSRS Wiki (2026-12-08): ticks are 0.606 to 0.618 s on real worlds, and a
 * 1-tick flick is "off, then on again before the tick is over".
 */
public class FlickTimingResearchTest
{
	@Test
	public void theClockLearnsTheWorldsRealTickLength()
	{
		FlickClock clock = new FlickClock();
		assertEquals(600, clock.tickMs(), 0.001);
		long t = 10_000;
		for (int i = 0; i < 20; i++)
		{
			clock.onTick(t);
			t += 612;
		}
		assertEquals(612, clock.tickMs(), 0.001);
		// a lag spike (a missed tick) is not a tick length
		clock.onTick(t + 1200);
		assertEquals(612, clock.tickMs(), 0.001);
		// the sweep reaches the end of the tick at 612 ms, not 600
		clock.onTick(50_000);
		assertEquals(0.5, clock.phase(50_306), 0.001);
	}

	@Test
	public void aLateClickStaysInItsTickOnASlowWorld()
	{
		FlickClock clock = new FlickClock();
		FlickTrainer trainer = new FlickTrainer(clock, () -> 0, () -> 616, () -> 0);
		long t = 10_000;
		for (int i = 0; i < 10; i++)
		{
			clock.onTick(t);
			trainer.onTick(1L);
			t += 615;
		}
		long tick = t - 615;
		trainer.onClick(tick + 300, 0, true, 1L);
		trainer.onClick(tick + 605, 0, true, 1L); // before this world's next tick (615 ms), so still this tick
		assertEquals(2, trainer.clickMarks().length);
		clock.onTick(t);
		trainer.onTick(1L);
		assertEquals(1, trainer.combo());
	}

	@Test
	public void twoClicksThatLeaveThePrayerOffAreNoFlick()
	{
		FlickClock clock = new FlickClock();
		FlickTrainer trainer = new FlickTrainer(clock, () -> 0, () -> 500, () -> 0);
		clock.onTick(0);
		trainer.onClick(100, 0, true, 1L);
		trainer.onClick(200, 0, true, 1L);
		clock.onTick(600);
		trainer.onTick(0L);
		assertEquals("on then off: nothing protected", 0, trainer.combo());
		trainer.onClick(700, 0, true, 1L);
		trainer.onClick(800, 0, true, 1L);
		clock.onTick(1200);
		trainer.onTick(1L);
		assertEquals("off then on: a flick", 1, trainer.combo());
	}
}
