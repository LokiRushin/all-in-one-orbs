package com.superorbs.model;

/** How the compass orb is drawn in the Square and Rounded Square looks (Rings and Classic keep the game's art); Game image shows the game's (or a resource pack's) compass there too. */
public enum CompassFace
{
	NEEDLE("Needle"),
	LETTERS("Letters ring"),
	GAME("Game image");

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
