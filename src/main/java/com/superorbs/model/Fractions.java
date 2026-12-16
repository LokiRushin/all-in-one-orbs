package com.superorbs.model;

/**
 * Ring fractions for the orbs.
 */
public final class Fractions
{
	private Fractions()
	{
	}

	/** current / max clamped to 0..1; 0 when max is not positive. */
	public static double ring(int current, int max)
	{
		if (max <= 0)
		{
			return 0.0;
		}
		return Math.max(0.0, Math.min(1.0, (double) current / max));
	}

}
