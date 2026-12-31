package com.superorbs.render;

import com.superorbs.model.*;
import java.awt.*;
import static java.lang.Math.*;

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

	/** A bar's own direction: hitpoints and prayer stand upright, run and special attack lie flat. */
	public static boolean vertical(Orb orb)
	{
		return orb == Orb.HP || orb == Orb.PRAYER;
	}

	/** The bar as it stands or lies now. */
	public static boolean vertical(OrbState s)
	{
		return vertical(s.orb) != s.turned;
	}

	/** The face in screen pixels for a length (the long side) and thickness in pixels at normal scale. */
	public static Dimension face(boolean up, int length, int width, double scale)
	{
		int l = max(1, (int) round(length * scale));
		int w = max(1, (int) round(width * scale));
		return up ? new Dimension(w, l) : new Dimension(l, w);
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
	public static Point inset(Dimension face, double scale)
	{
		var box = box(face, scale);
		return new Point((box.width - face.width) / 2, (box.height - face.height) / 2);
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

	/** The state's rail side; the bar's own side turns with the bar (left of a standing bar is under a lying one). */
	public static RailSide side(OrbState s)
	{
		if (s.railSide != null && s.railSide != defaultSide(s.orb))
			return s.railSide;
		return vertical(s) ? RailSide.LEFT : RailSide.BOTTOM;
	}

	private static boolean hasRail(Rectangle face, double scale, RailSide side, int gap)
	{
		int across = side == RailSide.LEFT || side == RailSide.RIGHT ? face.width : face.height;
		int along = side == RailSide.LEFT || side == RailSide.RIGHT ? face.height : face.width;
		int edges = 2 * OrbPainter.outline(scale);
		return along > edges && across - railWidth(scale) - gap >= max(6, edges + trackWidth(scale) + 1); // never thicker than the fill
	}

	// At zero gap the rail paints over the adjacent body outline.
	private static int separation(OrbState s, double scale)
	{
		return s.railGap == 0 && s.rim != RimStyle.NONE ? -OrbPainter.outline(scale) : railGap(s.railGap, scale);
	}

	/** The body: the face less the rail of this state's side and its gap (the whole face when the state has no rail: "Run ring: None"). */
	public static Rectangle body(OrbState s, Rectangle face, double scale)
	{
		return s.solidBorder ? new Rectangle(face) : body(face, scale, side(s), separation(s, scale));
	}

	private static Rectangle body(Rectangle face, double scale, RailSide side, int gap)
	{
		var b = new Rectangle(face);
		if (hasRail(face, scale, side, gap))
			trim(b, side, railWidth(scale) + gap);
		return b;
	}

	/** Takes this many pixels off one side (a negative number: adds them there). */
	static void trim(Rectangle r, RailSide side, int pixels)
	{
		if (side == RailSide.LEFT)
			r.x += pixels;
		if (side == RailSide.TOP)
			r.y += pixels;
		if (side == RailSide.LEFT || side == RailSide.RIGHT)
			r.width -= pixels;
		else
			r.height -= pixels;
	}

	static RailSide opposite(RailSide side)
	{
		return RailSide.values()[side.ordinal() ^ 1];
	}

	/** The strip {@code width} pixels wide along one side. */
	static Rectangle strip(Rectangle of, RailSide side, int width)
	{
		var r = new Rectangle(of);
		trim(r, opposite(side), (side == RailSide.LEFT || side == RailSide.RIGHT ? of.width : of.height) - width);
		return r;
	}

	/**
	 * The timing rail for this state's side and gap (owner 2026-12-12: "move their regen bars to any side"): inside the
	 * face along the whole of that side, so on a bar's ends it runs across the bar's thickness. Null when the bar is too thin for one.
	 */
	public static Rectangle rail(OrbState s, Rectangle face, double scale)
	{
		return s.solidBorder || !hasRail(face, scale, side(s), separation(s, scale)) ? null : strip(face, side(s), railWidth(scale));
	}

	/** Spread of the hover and prayer glows round rings and bars (the thin halo, 4 px x scale), kept inside the painted margin. */
	public static int glowSpread(Dimension face, double scale)
	{
		return max(1, min(margin(face), max(2, (int) round(4 * scale))));
	}

	/**
	 * Length and width settings (pixels at normal scale, in range) whose FACE is closest to the given size: RuneLite's
	 * own resize (Alt-drag an edge) of a bar whose RuneLite box is its face (owner live 2026-12-12). Among settings that
	 * give the same face the current ones win.
	 */
	public static int[] settingsForFace(boolean up, Dimension asked, double scale, int minLength, int maxLength,
										int minWidth, int maxWidth, int currentLength, int currentWidth)
	{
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
}
