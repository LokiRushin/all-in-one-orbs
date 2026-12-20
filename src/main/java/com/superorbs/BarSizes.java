package com.superorbs;

import com.superorbs.model.*;
import com.superorbs.render.*;
import java.awt.Dimension;
import com.superorbs.model.Orb;
import com.superorbs.render.BarGeometry;
import com.superorbs.render.OrbPainter;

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
