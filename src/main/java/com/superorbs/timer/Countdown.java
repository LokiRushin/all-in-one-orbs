package com.superorbs.timer;

/**
 * A repeating tick countdown, e.g. the 12-tick prayer-regeneration potion interval.
 * Counts down from {@code ticks} to 1 and wraps back to {@code ticks}.
 */
public final class Countdown
{
	private final int ticks;
	private int remaining;

	public Countdown(int ticks)
	{
		this.ticks = ticks;
		this.remaining = ticks;
	}

	public void tick()
	{
		remaining--;
		if (remaining <= 0)
		{
			remaining = ticks;
		}
	}

	public int remaining()
	{
		return remaining;
	}

	public void restart()
	{
		remaining = ticks;
	}
}
