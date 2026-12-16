package com.superorbs.model;

/** What the run orb's ring displays. */
public enum RunRingMode
{
	NEXT_PERCENT("Next percent timer"),
	ENERGY_LEVEL("Run energy level"),
	NONE("None");

	private final String label;

	RunRingMode(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
