package com.superorbs.model;

import java.awt.Color;

/**
 * Colours from spec section 4. Pure data plus the HP colour ramp.
 */
public final class Palette
{
	public static final Color HP = new Color(0xFF0000);
	public static final Color HP_HIGH = new Color(0x22E35A);
	public static final Color HP_MID = new Color(0xFFC21A);
	public static final Color HP_LOW = new Color(0xFF3030);
	public static final Color PRAYER = new Color(0x12D8FF);
	public static final Color RUN = new Color(0xF4F4F4);
	/** Run switched on: the game's gold (owner, live test 2026-12-06). */
	public static final Color RUN_ON = new Color(0xFFCC00);
	/** A stamina potion is active: orange, so it differs from run-on yellow (lead, 2026-12-06). */
	public static final Color RUN_STAMINA = new Color(0xFF8A1F);
	public static final Color SPEC = new Color(0xA45CFF);
	public static final Color POISON = new Color(0x5EE016);
	public static final Color VENOM = new Color(0x00B386);
	public static final Color DISEASE = new Color(0xE89A1C);
	public static final Color TRACK = new Color(0x45514C);
	public static final Color DISC = new Color(0x10, 0x16, 0x14, Math.round(255 * 0.90f));

	private static final float DIM_FACTOR = 0.55f;

	private Palette()
	{
	}

	/**
	 * HP ring colour: pure red {@link #HP} unless the "Colour by health" ramp is on.
	 */
	public static Color hp(double fraction, boolean ramp)
	{
		return ramp ? hp(fraction) : HP;
	}

	/**
	 * HP colour ramp: HP_HIGH at or above 0.80, HP_MID at 0.50, HP_LOW at or below 0.25,
	 * linear RGB between the stops and clamped outside 0..1.
	 */
	public static Color hp(double fraction)
	{
		double f = Math.max(0.0, Math.min(1.0, fraction));
		if (f >= 0.80)
		{
			return HP_HIGH;
		}
		if (f >= 0.50)
		{
			return lerp(HP_MID, HP_HIGH, (f - 0.50) / 0.30);
		}
		if (f > 0.25)
		{
			return lerp(HP_LOW, HP_MID, (f - 0.25) / 0.25);
		}
		return HP_LOW;
	}

	/** Run orb colour: orange with a stamina potion, yellow while running, white (dimmed by the painter) walking. */
	public static Color run(boolean running, boolean staminaActive)
	{
		return staminaActive ? RUN_STAMINA : running ? RUN_ON : RUN;
	}

	/** Same RGB with alpha multiplied by 0.55 (rounded). */
	public static Color dim(Color c)
	{
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(c.getAlpha() * DIM_FACTOR));
	}

	private static Color lerp(Color a, Color b, double t)
	{
		return new Color(
			channel(a.getRed(), b.getRed(), t),
			channel(a.getGreen(), b.getGreen(), t),
			channel(a.getBlue(), b.getBlue(), t));
	}

	private static int channel(int from, int to, double t)
	{
		return (int) Math.round(from + (to - from) * t);
	}
}
