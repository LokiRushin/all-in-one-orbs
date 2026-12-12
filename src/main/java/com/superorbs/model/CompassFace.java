package com.superorbs.model;

/** How the compass orb is drawn in the Square and Rounded Square looks (Rings and Classic keep the game's art). */
public enum CompassFace
{
	NEEDLE("Needle"),
	LETTERS("Letters ring");

	private final String label;

	CompassFace(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
