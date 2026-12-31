package com.superorbs.model;

/** What the run orb shows while run energy is going down (the saved value is the constant's name). */
public enum RunTextMode
{
	PERCENTAGE("Percentage"), TIME_LEFT("Time left"), TIME_ONLY("Time only");

	private final String label;

	RunTextMode(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
