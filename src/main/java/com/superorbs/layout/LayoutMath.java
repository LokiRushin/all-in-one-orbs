package com.superorbs.layout;

import com.superorbs.model.Orb;
import java.awt.Point;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Pure layout maths: where each orb centre sits, and in which order. */
public final class LayoutMath
{
	/** Widest angular step allowed between neighbours on the arc. */
	private static final double MAX_ARC_STEP = Math.toRadians(40);

	private LayoutMath()
	{
	}

	/**
	 * Centres of {@code count} orbs. {@code spacing} is in 1x pixels (disc size plus gap); {@code scale} multiplies it.
	 * Row, column and grid start at (0,0); the arc is built around {@code arcCentre} with the given (already scaled)
	 * radius, first orb at 9 o'clock, continuing counter-clockwise on screen toward 6 o'clock.
	 */
	public static List<Point> centres(Arrangement a, int count, int spacing, double scale, Point arcCentre, int arcRadius)
	{
		double step = spacing * scale;
		List<Point> out = new ArrayList<>(count);
		for (int i = 0; i < count; i++)
		{
			switch (a)
			{
				case COLUMN:
					out.add(new Point(0, (int) Math.round(i * step)));
					break;
				case GRID_2X2:
					out.add(new Point((int) Math.round((i % 2) * step), (int) Math.round((i / 2) * step)));
					break;
				case ARC:
				{
					double angle = arcRadius <= 0 ? 0 : 2 * Math.asin(Math.min(1.0, step / (2.0 * arcRadius)));
					double phi = i * angle;
					out.add(new Point(
						(int) Math.round(arcCentre.x - arcRadius * Math.cos(phi)),
						(int) Math.round(arcCentre.y + arcRadius * Math.sin(phi))));
					break;
				}
				case ROW:
				default:
					out.add(new Point((int) Math.round(i * step), 0));
					break;
			}
		}
		return out;
	}

	/** Arc radius: {@code base x scale}, or larger so the angular step between neighbours stays within 40 degrees. */
	public static int arcRadius(int base, int spacing, double scale)
	{
		double chord = spacing * scale;
		double needed = chord / (2 * Math.sin(MAX_ARC_STEP / 2));
		return (int) Math.ceil(Math.max(base * scale, needed));
	}

	/**
	 * Parses the order setting: comma separated, case-insensitive, unknown and repeated names ignored, missing orbs
	 * appended in default order, then orbs not in {@code enabled} dropped so the rest close up.
	 */
	public static List<Orb> order(String setting, Set<Orb> enabled)
	{
		Set<Orb> seen = EnumSet.noneOf(Orb.class);
		List<Orb> all = new ArrayList<>();
		if (setting != null)
		{
			for (String tok : setting.split(","))
			{
				Orb o = parse(tok);
				if (o != null && seen.add(o))
				{
					all.add(o);
				}
			}
		}
		for (Orb o : Orb.values())
		{
			if (seen.add(o))
			{
				all.add(o);
			}
		}
		List<Orb> out = new ArrayList<>();
		for (Orb o : all)
		{
			if (enabled.contains(o))
			{
				out.add(o);
			}
		}
		return Collections.unmodifiableList(out);
	}

	private static Orb parse(String tok)
	{
		String t = tok.trim().toUpperCase(Locale.ROOT);
		for (Orb o : Orb.values())
		{
			if (o.name().equals(t))
			{
				return o;
			}
		}
		return null;
	}
}
