package com.superorbs.model;

/** Artwork for an orb. */
public enum OrbLook
{
	RINGS("Rings"), CLASSIC("Classic"), SQUARE("Square"), ROUNDED_SQUARE("Rounded Square"),
	/** Hitpoints and prayer as tall bars, run and special attack as long bars (owner pick "Fine rails", 2026-12-12). */
	BARS("Bars");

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
