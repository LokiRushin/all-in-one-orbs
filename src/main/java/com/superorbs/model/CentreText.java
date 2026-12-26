package com.superorbs.model;

import java.util.OptionalInt;

/**
 * Text drawn in the centre of an orb.
 */
public final class CentreText
{
	private static final String UNKNOWN = "?";

	private CentreText()
	{
	}

	/**
	 * Prayer extra line: the time left or the ticks to the
	 * next point are an extra, shown only while a prayer is on and only when asked for. Empty = nothing to show.
	 */
	public static String prayerExtra(PrayerTextMode mode, boolean praying, OptionalInt seconds,
		OptionalInt ticks)
	{
		if (!praying)
			return "";
		switch (mode)
		{
			case TICKS:
				return tickText(ticks);
			case TIME_LEFT:
			case AUTO:
				return time(seconds);
			case TIME_ONLY:
				return "";
			case POINTS:
			default:
				return "";
		}
	}

	/** Percent of max (rounded, 0% when max is not positive) or the plain current value. */
	public static String value(int current, int max, boolean percent)
	{
		if (!percent)
			return Integer.toString(current);
		if (max <= 0)
			return "0%";
		return Math.round(100.0 * current / max) + "%";
	}

	private static String time(OptionalInt seconds)
	{
		if (!seconds.isPresent())
			return UNKNOWN;
		int s = seconds.getAsInt();
		if (s >= 600)
			return (s / 60) + "m";
		if (s >= 60)
			return minutesSeconds(s);
		return s + "s";
	}

	public static String minutesSeconds(int seconds)
	{
		int remainder = seconds % 60;
		return seconds / 60 + (remainder < 10 ? ":0" : ":") + remainder;
	}

	/** Run ticks as RuneLite's Run Energy shows them: whole seconds, rounded down; a negative number is unknown. */
	public static String runTime(int ticks)
	{
		return ticks < 0 ? UNKNOWN : minutesSeconds(ticks * 6 / 10);
	}

	private static String tickText(OptionalInt ticks)
	{
		return ticks.isPresent() ? ticks.getAsInt() + "t" : UNKNOWN;
	}
}
