package com.superorbs.timer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.OptionalInt;
import org.junit.Test;

public class PrayerDrainTest
{
	/** The true server rule: counter += e; if counter > r, lose a point and counter -= r. */
	private static final class Sim
	{
		int counter;
		int points;
		final int e;
		final int r;

		Sim(int e, int r, int counter, int points)
		{
			this.e = e;
			this.r = r;
			this.counter = counter;
			this.points = points;
		}

		void tick()
		{
			counter += e;
			if (counter > r)
			{
				points--;
				counter -= r;
			}
		}

		int trueTicks()
		{
			return (r - counter) / e + 1;
		}
	}

	private static final int[][] PAIRS = {{24, 60}, {24, 62}, {12, 60}, {36, 100}, {6, 66}};

	@Test
	public void unknownUntilFirstDrain()
	{
		PrayerDrain d = new PrayerDrain();
		d.tick(24, 0, 50);
		assertFalse(d.ticksToNextPoint().isPresent());
		d.tick(24, 0, 50);
		assertFalse(d.calibrated());
		assertFalse(d.ticksToNextPoint().isPresent());
		assertFalse(d.secondsLeft(50).isPresent());
	}

	@Test
	public void neverLateAndMostlyExact()
	{
		StringBuilder report = new StringBuilder();
		for (int[] pair : PAIRS)
		{
			int e = pair[0];
			int r = pair[1];
			int bonus = (r - 60) / 2;
			int total = 0;
			int exact = 0;
			for (int start = 0; start < e; start++)
			{
				Sim sim = new Sim(e, r, start, 1000);
				PrayerDrain d = new PrayerDrain();
				d.tick(e, bonus, sim.points);
				boolean drained = false;
				int counted = 0;
				for (int t = 0; t < 2000 && counted < 300; t++)
				{
					int before = sim.points;
					sim.tick();
					d.tick(e, bonus, sim.points);
					if (sim.points < before)
					{
						drained = true;
					}
					if (!drained)
					{
						continue;
					}
					counted++;
					OptionalInt shown = d.ticksToNextPoint();
					assertTrue("calibrated e=" + e + " r=" + r + " start=" + start, shown.isPresent());
					int truth = sim.trueTicks();
					assertTrue("late: e=" + e + " r=" + r + " start=" + start + " shown=" + shown.getAsInt() + " true=" + truth,
						shown.getAsInt() <= truth);
					total++;
					if (shown.getAsInt() == truth)
					{
						exact++;
					}
				}
			}
			double pct = 100.0 * exact / total;
			report.append(String.format("(%d,%d)=%.1f%% ", e, r, pct));
			assertTrue("exact share too low for e=" + e + " r=" + r + ": " + pct, pct >= 90.0);
		}
		System.out.println("exactness: " + report);
	}

	@Test
	public void externalDrainIgnored()
	{
		PrayerDrain d = new PrayerDrain();
		d.tick(24, 0, 50);
		d.tick(24, 0, 50);
		d.tick(24, 0, 50);
		d.tick(24, 0, 49); // normal drain; calibrates
		d.tick(24, 0, 49);
		OptionalInt before = d.ticksToNextPoint();
		double p = d.progress();
		d.tick(0, 0, 47); // external drain of 2 with no drain effect: nothing counted
		d.tick(24, 0, 45); // external drop of 2 while draining
		// counter advanced by one tick of 24 only; compare to a twin without the drop
		PrayerDrain twin = new PrayerDrain();
		twin.tick(24, 0, 50);
		twin.tick(24, 0, 50);
		twin.tick(24, 0, 50);
		twin.tick(24, 0, 49);
		twin.tick(24, 0, 49);
		twin.tick(0, 0, 49);
		twin.tick(24, 0, 49);
		assertTrue(before.isPresent());
		assertEquals(twin.ticksToNextPoint(), d.ticksToNextPoint());
		assertEquals(twin.progress(), d.progress(), 1e-9);
	}

	@Test
	public void bonusChangeRecomputes()
	{
		int e = 24;
		Sim sim = new Sim(e, 60, 5, 1000);
		PrayerDrain d = new PrayerDrain();
		d.tick(e, 0, sim.points);
		for (int i = 0; i < 12; i++)
		{
			sim.tick();
			d.tick(e, 0, sim.points);
		}
		assertTrue(d.calibrated());
		int before = d.ticksToNextPoint().getAsInt();
		// the bonus rises from 0 to 30 (resistance 60 -> 120); the server counter carries over
		Sim after = new Sim(e, 120, sim.counter, sim.points);
		after.tick();
		d.tick(e, 30, after.points);
		int shown = d.ticksToNextPoint().getAsInt();
		assertEquals(after.trueTicks(), shown);
		assertTrue(shown > before);
	}

	@Test
	public void noPrayerNoDrain()
	{
		PrayerDrain d = new PrayerDrain();
		d.tick(24, 0, 50);
		d.tick(24, 0, 49);
		double p = d.progress();
		OptionalInt before = d.ticksToNextPoint();
		d.tick(0, 0, 49);
		d.tick(0, 0, 49);
		assertEquals(p, d.progress(), 1e-9);
		assertTrue(before.isPresent());
		assertFalse(d.ticksToNextPoint().isPresent());
		PrayerDrain fresh = new PrayerDrain();
		fresh.tick(0, 0, 49);
		assertFalse(fresh.ticksToNextPoint().isPresent());
	}

	@Test
	public void deathRestoredCalibratesAtZero()
	{
		PrayerDrain d = new PrayerDrain();
		d.tick(24, 0, 50);
		d.deathRestored();
		assertTrue(d.calibrated());
		// counter 0, e=24, r=60: drains when counter > 60 -> 3 ticks
		assertEquals(OptionalInt.of(3), d.ticksToNextPoint());
	}

	@Test
	public void zeroPointsResets()
	{
		PrayerDrain d = new PrayerDrain();
		d.tick(24, 0, 1);
		d.tick(24, 0, 1);
		d.tick(24, 0, 0);
		assertTrue(d.calibrated());
		assertEquals(OptionalInt.of(3), d.ticksToNextPoint());
	}

	@Test
	public void secondsLeftFormula()
	{
		PrayerDrain d = new PrayerDrain();
		d.deathRestored();
		d.tick(24, 0, 10); // points 10, counter stays [0,0]? first tick only records points
		// The tenth loss is on tick 26, when the counter first exceeds 600.
		assertEquals(OptionalInt.of(16), d.secondsLeft(10));
		PrayerDrain none = new PrayerDrain();
		none.deathRestored();
		none.tick(0, 0, 10);
		assertFalse(none.secondsLeft(10).isPresent());
	}

	@Test
	public void shownRateIsThePrayersOnNow()
	{
		PrayerDrain d = new PrayerDrain();
		d.deathRestored();
		d.tick(0, 0, 10); // switched on this tick: flick rule counts nothing
		assertFalse("last tick's effect was 0", d.ticksToNextPoint().isPresent());
		// counter 0, r 60: at 12 per tick 6 ticks, at 24 per tick 3
		assertEquals(OptionalInt.of(6), d.ticksToNextPoint(12));
		assertEquals(OptionalInt.of(3), d.ticksToNextPoint(24));
		assertFalse("nothing on", d.ticksToNextPoint(0).isPresent());
		// seconds = round(0.6 * (6 + 9 * 60 / 12)) = round(0.6 * 51) = 31
		assertEquals(OptionalInt.of(31), d.secondsLeft(10, 12));
		assertFalse(d.secondsLeft(10, 0).isPresent());
		assertFalse("still ? before calibration", new PrayerDrain().ticksToNextPoint(12).isPresent());
	}

	@Test
	public void resetUncalibrates()
	{
		PrayerDrain d = new PrayerDrain();
		d.deathRestored();
		d.reset();
		assertFalse(d.calibrated());
	}
}
