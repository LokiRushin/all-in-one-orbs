package com.superorbs;

import com.superorbs.model.Orb;
import com.superorbs.render.BarGeometry;
import com.superorbs.render.OrbPainter;
import java.awt.Dimension;

/**
 * The Bars look's sizes (owner, 2026-12-12): each bar has its own length and thickness in pixels at normal scale,
 * multiplied by "UI scale". Hitpoints and prayer stand upright, run and special attack lie flat.
 */
public final class BarSizes
{
	public static final int MIN_LENGTH = 30;
	public static final int MAX_LENGTH = 400;
	public static final int MIN_WIDTH = 6;
	public static final int MAX_WIDTH = 80;

	private BarSizes()
	{
	}

	/** The length setting of a status orb's bar, kept in range (a hand-edited profile cannot break the layout). */
	public static int length(SuperOrbsConfig config, Orb orb)
	{
		int raw;
		switch (orb)
		{
			case HP:
				raw = config.barLength_HP();
				break;
			case PRAYER:
				raw = config.barLength_PRAYER();
				break;
			case RUN:
				raw = config.barLength_RUN();
				break;
			default:
				raw = config.barLength_SPEC();
				break;
		}
		return Math.max(MIN_LENGTH, Math.min(MAX_LENGTH, raw));
	}

	/** The thickness setting of a status orb's bar, kept in range. */
	public static int width(SuperOrbsConfig config, Orb orb)
	{
		int raw;
		switch (orb)
		{
			case HP:
				raw = config.barWidth_HP();
				break;
			case PRAYER:
				raw = config.barWidth_PRAYER();
				break;
			case RUN:
				raw = config.barWidth_RUN();
				break;
			default:
				raw = config.barWidth_SPEC();
				break;
		}
		return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, raw));
	}

	/** The side of the bar its timer rail sits on (owner 2026-12-12); a missing value is the bar's own side. */
	public static com.superorbs.model.RailSide railSide(SuperOrbsConfig config, Orb orb)
	{
		com.superorbs.model.RailSide side;
		switch (orb)
		{
			case HP:
				side = config.railSide_HP();
				break;
			case PRAYER:
				side = config.railSide_PRAYER();
				break;
			case RUN:
				side = config.railSide_RUN();
				break;
			default:
				side = config.railSide_SPEC();
				break;
		}
		return side == null ? BarGeometry.defaultSide(orb) : side;
	}

	public static final int MAX_RAIL_GAP = 10;

	/** Pixels at normal scale between the rail and the bar, kept in range (0: touching). */
	public static int railGap(SuperOrbsConfig config, Orb orb)
	{
		int raw;
		switch (orb)
		{
			case HP:
				raw = config.railGap_HP();
				break;
			case PRAYER:
				raw = config.railGap_PRAYER();
				break;
			case RUN:
				raw = config.railGap_RUN();
				break;
			default:
				raw = config.railGap_SPEC();
				break;
		}
		return Math.max(0, Math.min(MAX_RAIL_GAP, raw));
	}

	/** The scale the bars are drawn at: "UI scale" (each bar's own size is its length and width). */
	public static double scale(SuperOrbsConfig config)
	{
		return OrbPainter.scaleOf(config.scalePercent());
	}

	/** The bar's face in screen pixels at this scale. */
	public static Dimension face(SuperOrbsConfig config, Orb orb, double scale)
	{
		return BarGeometry.face(orb, length(config, orb), width(config, orb), scale);
	}

	/** The config key of the bar's length or width setting. */
	public static String key(Orb orb, boolean length)
	{
		return (length ? "barLength_" : "barWidth_") + orb.name();
	}
}
