package com.superorbs.model;

/** The decorative edge in the Rings look. */
public enum RimStyle
{
	DARK("Dark"),
	SILVER("Silver"),
	NONE("None");

	private final String label;

	RimStyle(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
