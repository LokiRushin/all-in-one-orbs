package com.superorbs.render;

import com.superorbs.model.*;
import java.awt.*;
import static java.lang.Math.*;
import com.superorbs.model.Orb;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Rectangle;

/**
 * Pure geometry of the Bars look ("Fine rails", owner 2026-12-12): where a bar's face, its body (the fill and the
 * number), its timing rail and the game's live click spot are. A bar's "face" is the rectangle placement, clicks and
 * hover work with; the body and the rail lie inside it, the rail by default on the left of the vertical bars (hitpoints
 * and prayer, owner) and below run and special attack; "Rail side" and "Rail gap" move it (owner 2026-12-12). Its painted margin (warning rim, glow) lies outside the face, within
 * {@link OrbPainter#outerMargin}.
 */
public final class BarGeometry
{
	private BarGeometry()
	{
	}

	/** Hitpoints and prayer stand upright; run and special attack lie flat. */
	public static boolean vertical(Orb orb)
	{
		return orb == Orb.HP || orb == Orb.PRAYER;
	}

	/** The face in screen pixels for a length and thickness in pixels at normal scale. */
	public static Dimension face(Orb orb, int length, int width, double scale)
	{
		int l = max(1, (int) round(length * scale));
		int w = max(1, (int) round(width * scale));
		return vertical(orb) ? new Dimension(w, l) : new Dimension(l, w);
	}

	/** Pixels the painted bands reach past the face. */
	public static int margin(Dimension face)
	{
		return OrbPainter.outerMargin(new Rectangle(face));
	}

	/**
	 * The overlay box round a bar: the face and its margin on every side, or wider (taller) where the number needs it
	 * (a thin bar). The face sits in its middle, at {@link #inset}.
	 */
	public static Dimension box(Dimension face, double scale)
	{
		int m = margin(face);
		return new Dimension(max(face.width + 2 * m, 2 * textHalf(scale, true)),
							 max(face.height + 2 * m, 2 * textHalf(scale, false)));
	}

	/** Where the face's top-left corner lies inside its overlay box. */
	public static java.awt.Point inset(Dimension face, double scale)
	{
		var box = box(face, scale);
		return new java.awt.Point((box.width - face.width) / 2, (box.height - face.height) / 2);
	}

	private static int textHalf(double scale, boolean wide)
	{
		Font font = OrbPainter.gameFont(scale);
		var b = OrbPainter.shapedBounds(font, "8888");
		return ((wide ? b.width : b.height) + 1) / 2 + OrbPainter.outline(scale) + 1;
	}

	/** Width of the timing rail including both edges. */
	public static int railWidth(double scale)
	{
		return trackWidth(scale) + 2 * OrbPainter.outline(scale);
	}

	static int trackWidth(double scale)
	{
		return max(1, (int) round(2 * scale));
	}

	/** Clear pixels between the rail and the body. */
	public static int railGap(double scale)
	{
		return max(1, (int) round(scale));
	}

	/**
	 * The "Rail gap" setting (pixels at normal scale) on screen: 0 keeps 0 (the rail touches the body); the default 1 is
	 * {@link #railGap(double)}, as before the setting existed.
	 */
	public static int railGap(int setting, double scale)
	{
		return setting < 0 ? railGap(scale) : setting == 0 ? 0
														   : max(1, (int) round(setting * scale));
	}

	/** Each bar's own rail side: left of the upright bars (owner: "put it on the left like the hp"), under the flat ones. */
	public static RailSide defaultSide(Orb orb)
	{
		return vertical(orb) ? RailSide.LEFT : RailSide.BOTTOM;
	}

	/** The state's rail side (its bar's own when not set). */
	public static RailSide side(OrbState s)
	{
		return s.railSide == null ? defaultSide(s.orb) : s.railSide;
	}

	/** True when the bar is thick enough for a rail with room for fill inside both outlines. */
	public static boolean hasRail(Orb orb, Rectangle face, double scale)
	{
		return hasRail(face, scale, defaultSide(orb), railGap(scale));
	}

	private static boolean hasRail(Rectangle face, double scale, RailSide side, int gap)
	{
		int across = side == RailSide.LEFT || side == RailSide.RIGHT ? face.width : face.height;
		int along = side == RailSide.LEFT || side == RailSide.RIGHT ? face.height : face.width;
		int edges = 2 * OrbPainter.outline(scale);
		return along > edges && across - railWidth(scale) - gap >= max(6, edges + 1);
	}

	// At zero gap the rail paints over the adjacent body outline.
	private static int separation(OrbState s, double scale)
	{
		return s.railGap == 0 && s.rim != RimStyle.NONE ? -OrbPainter.outline(scale) : railGap(s.railGap, scale);
	}

	/** The body: the face less the rail and its gap. */
	public static Rectangle body(Orb orb, Rectangle face, double scale)
	{
		Rectangle b = new Rectangle(face);
		if (!hasRail(orb, face, scale))
		{
			return b;
		}
		int cut = railWidth(scale) + railGap(scale);
		if (orb == Orb.HP || orb == Orb.PRAYER)
		{
			b.x += cut;
			b.width -= cut;
		}
		else
		{
			b.height -= cut;
		}
		return b;
	}

	/** The body for this state's rail side and gap. */
	public static Rectangle body(OrbState s, Rectangle face, double scale)
	{
		return body(face, scale, side(s), separation(s, scale));
	}

	private static Rectangle body(Rectangle face, double scale, RailSide side, int gap)
	{
		var b = new Rectangle(face);
		if (!hasRail(face, scale, side, gap))
			return b;
		int cut = railWidth(scale) + gap;
		switch (side)
		{
		case LEFT:
			b.x += cut;
			b.width -= cut;
			break;
		case RIGHT:
			b.width -= cut;
			break;
		case TOP:
			b.y += cut;
			b.height -= cut;
			break;
		default:
			b.height -= cut;
			break;
		}
		return b;
	}

	/** The timing rail, or null when the bar is too thin for one. */
	public static Rectangle rail(Orb orb, Rectangle face, double scale)
	{
		return rail(face, scale, defaultSide(orb), railGap(scale));
	}

	/**
	 * The timing rail for this state's side and gap (owner 2026-12-12: "move their regen bars to any side"): inside the
	 * face along the whole of that side, so on a bar's ends it runs across the bar's thickness.
	 */
	public static Rectangle rail(OrbState s, Rectangle face, double scale)
	{
		return rail(face, scale, side(s), separation(s, scale));
	}

	private static Rectangle rail(Rectangle face, double scale, RailSide side, int gap)
	{
		if (!hasRail(face, scale, side, gap))
			return null;
		int w = railWidth(scale);
		switch (side)
		{
		case LEFT:
			return new Rectangle(face.x, face.y, w, face.height);
		case RIGHT:
			return new Rectangle(face.x + face.width - w, face.y, w, face.height);
		case TOP:
			return new Rectangle(face.x, face.y, face.width, w);
		default:
			return new Rectangle(face.x, face.y + face.height - w, face.width, w);
		}
	}

	/** Spread of the hover and prayer glows (the thin halo, 4 px x scale), kept inside the painted margin. */
	public static int glowSpread(Dimension face, double scale)
	{
		return max(1, min(margin(face), max(2, (int) round(4 * scale))));
	}

	/**
	 * Length and width settings (pixels at normal scale, in range) whose FACE is closest to the given size: RuneLite's
	 * own resize (Alt-drag an edge) of a bar whose RuneLite box is its face (owner live 2026-12-12). Among settings that
	 * give the same face the current ones win.
	 */
	public static int[] settingsForFace(Orb orb, Dimension asked, double scale, int minLength, int maxLength,
										int minWidth, int maxWidth, int currentLength, int currentWidth)
	{
		boolean up = vertical(orb);
		int across = up ? asked.width : asked.height;
		int along = up ? asked.height : asked.width;
		return new int[] {nearest(along, scale, minLength, maxLength, currentLength),
						  nearest(across, scale, minWidth, maxWidth, currentWidth)};
	}

	private static int nearest(int pixels, double scale, int min, int max, int current)
	{
		int best = min;
		int bestErr = Integer.MAX_VALUE;
		for (int v = min; v <= max; v++)
		{
			int err = abs(max(1, (int) round(v * scale)) - pixels);
			if (err < bestErr || err == bestErr && v == current)
			{
				bestErr = err;
				best = v;
			}
		}
		return best;
	}

	/**
	 * Length and width settings (pixels at normal scale, in range) whose overlay box is closest to the given size:
	 * RuneLite's own overlay resize (Alt-drag an edge) turned into the two settings.
	 */
	public static int[] settingsFor(Orb orb, Dimension box, double scale, int minLength, int maxLength, int minWidth,
		int maxWidth)
	{
		return settingsFor(orb, box, scale, minLength, maxLength, minWidth, maxWidth, -1, -1);
	}

	/**
	 * As above; among settings that give the same box the current ones win, so a resize along one side keeps the other
	 * setting (a thin bar's box is as wide as its number, whatever its width setting).
	 */
	public static int[] settingsFor(Orb orb, Dimension box, double scale, int minLength, int maxLength, int minWidth,
		int maxWidth, int currentLength, int currentWidth)
	{
		boolean up = vertical(orb);
		int boxAcross = up ? box.width : box.height;
		int boxAlong = up ? box.height : box.width;
		int bestWidth = minWidth;
		int bestErr = Integer.MAX_VALUE;
		for (int w = minWidth; w <= maxWidth; w++)
		{
			var f = face(orb, minLength, w, scale);
			var b = box(f, scale);
			int err = abs((up ? b.width : b.height) - boxAcross);
			if (err < bestErr || err == bestErr && w == currentWidth)
			{
				bestErr = err;
				bestWidth = w;
			}
		}
		int bestLength = minLength;
		bestErr = Integer.MAX_VALUE;
		for (int l = minLength; l <= maxLength; l++)
		{
			var f = face(orb, l, bestWidth, scale);
			var b = box(f, scale);
			int err = abs((up ? b.height : b.width) - boxAlong);
			if (err < bestErr || err == bestErr && l == currentLength)
			{
				bestErr = err;
				bestLength = l;
			}
		}
		return new int[] {bestLength, bestWidth};
	}
}
