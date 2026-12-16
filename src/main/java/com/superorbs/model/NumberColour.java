package com.superorbs.model;

import java.awt.Color;

/** Number colour by how full an orb is (spec section 4, "Number colours by level"). */
public final class NumberColour
{
	private NumberColour()
	{
	}

	/**
	 * Two-step fade through mid = per-channel max(full, low): f >= 0.5 gives lerp(mid, full, 2f-1), below that
	 * lerp(low, mid, 2f). With full green and low red, mid is yellow and this is the game's own orb number formula.
	 * Equal colours stay constant. fade=false gives steps: f > 0.5 full, 0.25 < f <= 0.5 mid, f <= 0.25 low. Always
	 * opaque.
	 */
	public static Color of(double fraction, Color full, Color low, boolean fade)
	{
		double f = Double.isNaN(fraction) ? 0 : Math.max(0, Math.min(1, fraction));
		Color mid = new Color(Math.max(full.getRed(), low.getRed()), Math.max(full.getGreen(), low.getGreen()),
			Math.max(full.getBlue(), low.getBlue()));
		if (!fade)
		{
			if (f > 0.5)
			{
				return opaque(full);
			}
			return f <= 0.25 ? opaque(low) : mid;
		}
		return f >= 0.5 ? lerp(mid, full, 2 * f - 1) : lerp(low, mid, 2 * f);
	}

	private static Color opaque(Color c)
	{
		return new Color(c.getRed(), c.getGreen(), c.getBlue());
	}

	private static Color lerp(Color a, Color b, double t)
	{
		return new Color(ch(a.getRed(), b.getRed(), t), ch(a.getGreen(), b.getGreen(), t), ch(a.getBlue(), b.getBlue(), t));
	}

	private static int ch(int a, int b, double t)
	{
		return (int) Math.max(0, Math.min(255, Math.round(a + (b - a) * t)));
	}
}
