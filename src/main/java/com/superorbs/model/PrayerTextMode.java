package com.superorbs.model;

/** What the prayer orb shows while a prayer is draining (the saved value is the constant's name). */
public enum PrayerTextMode
{
	POINTS("Points"), TIME_LEFT("Time left"), TICKS("Ticks"), AUTO("Auto (time left)"), TIME_ONLY("Time only");

	private final String label;

	PrayerTextMode(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
