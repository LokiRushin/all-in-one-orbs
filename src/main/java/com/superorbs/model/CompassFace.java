package com.superorbs.model;

/**
 * How the compass orb is drawn in the square looks (Rings and Classic keep the game's art); Game image shows the game's
 * art there too. Game's own, in every look, moves the game's compass itself into the orb: the only way to show a
 * resource pack's compass, whose picture RuneLite gives to the client and to nobody else (Client.setCompass).
 */
public enum CompassFace
{
	NEEDLE("Needle"),
	LETTERS("Letters ring"),
	GAME("Game image"),
	OWN("Game's own");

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
