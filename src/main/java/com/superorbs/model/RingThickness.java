package com.superorbs.model;

/** Width adjustment at 100% scale, applied toward the centre of the orb. */
public enum RingThickness
{
	THIN("Thin", -1), NORMAL("Normal", 0), THICK("Thick", 1);

	private final String label;
	private final int pixels;

	RingThickness(String label, int pixels)
	{
		this.label = label;
		this.pixels = pixels;
	}

	public int pixels()
	{
		return pixels;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
