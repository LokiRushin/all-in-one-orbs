package com.superorbs.prayer;

/** When the prayer orb's flick line shows, and where it is in the 600 ms game tick. Pure; no game or config access. */
public final class FlickLineRule
{
	private static final long TICK_MS = 600;

	private FlickLineRule()
	{
	}

	/** Finish the current sweep after the last prayer turns off, then stop at the next tick. */
	public static boolean visible(boolean anyPrayerOn, int ticksSinceLastPrayerOff, boolean always)
	{
		return always || anyPrayerOn || ticksSinceLastPrayerOff < 0;
	}

	/** Tick progress in [0,1): time since the last game tick, wrapped to the tick length, never negative. */
	public static double progress(long nowMs, long lastTickMs)
	{
		return Math.floorMod(nowMs - lastTickMs, TICK_MS) / (double) TICK_MS;
	}
}
