package com.superorbs.model;

/**
 * Which side of a bar its thin timer rail sits on (owner, 2026-12-12). On the bar's long sides the rail runs its whole
 * length; on its short sides (the ends) it runs across the bar's thickness.
 */
public enum RailSide
{
	LEFT("Left"),
	RIGHT("Right"),
	TOP("Top"),
	BOTTOM("Bottom");

	private final String label;

	RailSide(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
