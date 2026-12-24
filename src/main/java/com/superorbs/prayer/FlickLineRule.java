package com.superorbs.prayer;

/** When the prayer orb's flick line shows. Pure; no game or config access. */
public final class FlickLineRule
{
	private FlickLineRule()
	{
	}

	/** Finish the current sweep after the last prayer turns off, then stop at the next tick. */
	public static boolean visible(boolean anyPrayerOn, int ticksSinceLastPrayerOff, boolean always)
	{
		return always || anyPrayerOn || ticksSinceLastPrayerOff < 0;
	}
}
