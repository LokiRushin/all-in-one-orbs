package com.superorbs.prayer;

/** Fires once when prayer crosses into low and again only after it has been above the level. */
public final class LowPrayerNotice
{
	private boolean wasLow;

	/** @return true on the frame the notification should be sent */
	public boolean crossed(boolean enabled, boolean low)
	{
		boolean fire = enabled && low && !wasLow;
		wasLow = enabled && low;
		return fire;
	}
}
