package com.superorbs.model;

/** Artwork for an orb. */
public enum OrbLook
{
	RINGS("Rings"), CLASSIC("Classic"), SQUARE("Square"), ROUNDED_SQUARE("Rounded Square");

	private final String label;

	OrbLook(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
