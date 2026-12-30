package com.superorbs.timer;

import java.util.OptionalInt;
import static java.lang.Math.*;

/**
 * Prayer drain countdown. The server keeps a hidden counter: each tick it adds the drain effect
 * e of the active prayers and, when the counter exceeds the resistance r (60 + 2 * prayer bonus),
 * takes one prayer point and subtracts r. The counter cannot be read, so it is tracked as an
 * interval [lo, hi] that every observed point loss (or non-loss) narrows. The countdown shown is
 * the one for hi, the earlier drain, so a warning is never late.
 */
public final class PrayerDrain
{
	private static final int BASE_RESISTANCE = 60;
	// Keep the displayed estimate separate from the earliest possible warning.
	private int counted;
	private int lo;
	private int hi;
	private int lastPoints = -1;
	private int lastResistance = BASE_RESISTANCE;
	private boolean calibrated;
	private boolean potionPoint;

	public PrayerDrain()
	{
		reset();
	}

	/** Call before {@link #tick}: the regeneration potion gives a point in this tick, which hides one drained with it. */
	public void potionPoint()
	{
		potionPoint = true;
	}

	/** Call once per game tick with the current drain effect, prayer bonus and prayer points. */
	public void tick(int drainEffect, int prayerBonus, int points)
	{
		int r = BASE_RESISTANCE + 2 * prayerBonus;
		boolean hidden = potionPoint && calibrated;
		potionPoint = false;
		lastResistance = r;
		if (!calibrated)
		{
			// M3: before the first point drop the hidden counter can be anywhere up to r, so hi starts there
			// (never at the base 60): the countdown stays early, never late
			hi = max(hi, r);
		}

		if (points <= 0)
		{
			deathRestored();
			lastPoints = points;
			return;
		}

		int drop = lastPoints < 0 ? 0 : lastPoints - points;
		lastPoints = points;
		int total = counted + drainEffect;
		if (hidden && drop == 0 && total > r)
			drop = 1;
		if (drop > 0)
		{
			// Carry a plausible remainder. An unexpected loss invalidates the estimate.
			int remainder = total - drop * r;
			counted = remainder > 0 && remainder <= r ? remainder : 0;
			if (drainEffect == 0 || drop > 1)
			{
				lo = hi = counted;
				calibrated = true;
				return;
			}
		}
		else if (drainEffect > 0)
		{
			counted = min(total, r);
		}
		if (drainEffect <= 0)
			return;
		int e = drainEffect;
		lo += e;
		hi += e;
		if (drop == 1)
		{
			// normal drain: the counter exceeded r this tick
			int newLo = max(lo, r + 1);
			int newHi = min(hi, r + e);
			if (newLo > newHi)
			{
				newLo = r + 1;
				newHi = r + e;
			}
			lo = newLo - r;
			hi = newHi - r;
			calibrated = true;
		}
		else
		{
			// no drain: the counter is still at most r
			hi = min(hi, r);
			if (lo > hi)
				lo = 0;
		}
	}

	/** Prayer was restored after death: the counter is exactly 0. */
	public void deathRestored()
	{
		counted = 0;
		lo = 0;
		hi = 0;
		calibrated = true;
	}

	public void reset()
	{
		counted = 0;
		lo = 0;
		hi = BASE_RESISTANCE;
		lastPoints = -1;
		lastResistance = BASE_RESISTANCE;
		calibrated = false;
	}

	/**
	 * Ticks until the next point is lost if the prayers on now (drain effect {@code effectNow}) stay on; empty until
	 * calibrated or when nothing is on. Only the rate uses live switches, so a prayer switched on or an overhead swapped shows a time on the same tick, never "?" again.
	 */
	public OptionalInt ticksToNextPoint(int effectNow)
	{
		if (!calibrated || effectNow <= 0)
			return OptionalInt.empty();
		return OptionalInt.of(max(0, lastResistance - hi) / effectNow + 1);
	}

	/**
	 * Seconds until all points are gone with the prayers on now; empty when not calibrated or nothing is on. A prayer
	 * regeneration potion still gives {@code coming} points: the next in {@code next} ticks, then one every 12.
	 */
	public OptionalInt secondsLeft(int points, int effectNow, int coming, int next, int most)
	{
		if (!calibrated || effectNow <= 0 || points <= 0)
			return OptionalInt.empty();
		// from one restored point to the next with the drain counter running along; at the maximum a point is lost
		int r = max(1, lastResistance), counter = hi, ticks = 0;
		for (int step = next; coming > 0; coming--, step = 12)
		{
			int total = counter + step * effectNow, lost = max(0, total - 1) / r;
			if (lost >= points)
				break;
			counter = total - lost * r;
			points -= lost;
			if (points < most)
				points++;
			ticks += step;
		}
		return OptionalInt.of((int) round(0.6 * (ticks + max(points, max(0, points * r - counter) / effectNow + 1))));
	}

	/** Fraction toward the next point. Use observed ticks even before countdown calibration. */
	public double progress()
	{
		return max(0.0, min(1.0, (double) counted / lastResistance));
	}
}
