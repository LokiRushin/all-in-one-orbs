package com.superorbs.render;

import com.superorbs.model.Orb;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Rectangle;
import com.superorbs.model.*;
import java.awt.*;
import static java.lang.Math.*;

/**
 * Pure geometry of the Bars look ("Fine rails", owner 2026-12-12): where a bar's face, its body (the fill and the
 * number), its timing rail and the game's live click spot are. A bar's "face" is the rectangle placement, clicks and
 * hover work with; the body and the rail lie inside it, the rail on the left of the vertical bars (hitpoints and prayer, owner), run
 * and special attack below). Its painted margin (warning rim, glow) lies outside the face, within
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
		int l = Math.max(1, (int) Math.round(length * scale));
		int w = Math.max(1, (int) Math.round(width * scale));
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
		return new Dimension(Math.max(face.width + 2 * m, 2 * textHalf(scale, true)),
			Math.max(face.height + 2 * m, 2 * textHalf(scale, false)));
	}

	/** Where the face's top-left corner lies inside its overlay box. */
	public static java.awt.Point inset(Dimension face, double scale)
	{
		Dimension box = box(face, scale);
		return new java.awt.Point((box.width - face.width) / 2, (box.height - face.height) / 2);
	}

	private static int textHalf(double scale, boolean wide)
	{
		Font font = OrbPainter.gameFont(scale);
		Rectangle b = OrbPainter.shapedBounds(font, "8888");
		return ((wide ? b.width : b.height) + 1) / 2 + OrbPainter.outline(scale) + 1;
	}

	/** Width of the timing rail. */
	public static int railWidth(double scale)
	{
		return Math.max(1, (int) Math.round(2 * scale));
	}

	/** Clear pixels between the rail and the body. */
	public static int railGap(double scale)
	{
		return Math.max(1, (int) Math.round(scale));
	}

	/** True when the bar is thick enough for a rail beside a body at least 6 pixels thick. */
	public static boolean hasRail(Orb orb, Rectangle face, double scale)
	{
		int thickness = vertical(orb) ? face.width : face.height;
		return thickness - railWidth(scale) - railGap(scale) >= 6;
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

	/** The timing rail, or null when the bar is too thin for one. */
	public static Rectangle rail(Orb orb, Rectangle face, double scale)
	{
		if (!hasRail(orb, face, scale))
		{
			return null;
		}
		int w = railWidth(scale);
		if (orb == Orb.HP || orb == Orb.PRAYER)
		{
			// both vertical bars carry their rail on the left (owner 2026-12-12: "put it on the left like the hp")
			return new Rectangle(face.x, face.y, w, face.height);
		}
		return new Rectangle(face.x, face.y + face.height - w, face.width, w);
	}

	/** Spread of the hover and prayer glows (the thin halo, 4 px x scale), kept inside the painted margin. */
	public static int glowSpread(Dimension face, double scale)
	{
		return Math.max(1, Math.min(margin(face), Math.max(2, (int) Math.round(4 * scale))));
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
			Dimension f = face(orb, minLength, w, scale);
			Dimension b = box(f, scale);
			int err = Math.abs((up ? b.width : b.height) - boxAcross);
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
			Dimension f = face(orb, l, bestWidth, scale);
			Dimension b = box(f, scale);
			int err = Math.abs((up ? b.height : b.width) - boxAlong);
			if (err < bestErr || err == bestErr && l == currentLength)
			{
				bestErr = err;
				bestLength = l;
			}
		}
		return new int[] {bestLength, bestWidth};
	}
}
