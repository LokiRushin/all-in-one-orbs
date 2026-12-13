package com.superorbs.overlay;

import com.superorbs.render.BarGeometry;
import com.superorbs.render.OrbPainter;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;

/**
 * What one orb takes up: its face (the rectangle placement, clicks and hover use), its overlay box (the face with its
 * painted margin, without a label strip) and where the face's centre lies in that box. A round or square orb is a
 * square face of side 2R in a 2 pad square box; a bar (the Bars look) is its own rectangle.
 */
public final class Footprint
{
	public final int faceWidth;
	public final int faceHeight;
	/** The face centre, from the box's top-left corner (an orb's "pad"). */
	public final int centreX;
	public final int centreY;
	public final int boxWidth;
	public final int boxHeight;
	/**
	 * A bar's clear gap (owner, live check 2026-12-12): its painted margin (rail, rim, hover halo) keeps at least this
	 * many pixels from every other orb, bar and game part; 0 for an orb (the rings keep their own rule).
	 */
	public final int clear;

	private Footprint(int faceWidth, int faceHeight, int centreX, int centreY, int boxWidth, int boxHeight)
	{
		this(faceWidth, faceHeight, centreX, centreY, boxWidth, boxHeight, 0);
	}

	private Footprint(int faceWidth, int faceHeight, int centreX, int centreY, int boxWidth, int boxHeight, int clear)
	{
		this.clear = clear;
		this.faceWidth = faceWidth;
		this.faceHeight = faceHeight;
		this.centreX = centreX;
		this.centreY = centreY;
		this.boxWidth = boxWidth;
		this.boxHeight = boxHeight;
	}

	/** A round or square orb at this scale. */
	public static Footprint orb(double scale)
	{
		return orb(OrbPainter.radius(scale), OrbPainter.pad(scale));
	}

	public static Footprint orb(int radius, int pad)
	{
		return new Footprint(2 * radius, 2 * radius, pad, pad, 2 * pad, 2 * pad);
	}

	/** A plain box (the minimap block's visible parts): face and box are the same rectangle. */
	public static Footprint box(int width, int height)
	{
		return new Footprint(width, height, width / 2, height / 2, width, height);
	}

		/** A bar with this face at this scale. */
	public static Footprint bar(Dimension face, double scale)
	{
		Dimension box = BarGeometry.box(face, scale);
		Point inset = BarGeometry.inset(face, scale);
		return new Footprint(face.width, face.height, inset.x + face.width / 2, inset.y + face.height / 2, box.width,
			box.height, Math.max(2, (int) Math.round(2 * scale)));
	}

	/** The face when its centre is at this canvas point. */
	public Rectangle face(Point centre)
	{
		return new Rectangle(centre.x - faceWidth / 2, centre.y - faceHeight / 2, faceWidth, faceHeight);
	}

	/** The face when the box's top-left corner is at this point. */
	public Rectangle faceAtBox(int x, int y)
	{
		return face(new Point(x + centreX, y + centreY));
	}

	/**
	 * Where the face's top-left corner lies inside the painted box. Owner live 2026-12-12: RuneLite's overlay box is
	 * the FACE (it clamps and aligns by it); the painted margin (rim, halo) is drawn outside it.
	 */
	public Point inset()
	{
		return new Point(centreX - faceWidth / 2, centreY - faceHeight / 2);
	}

	/** The face at this top-left corner (RuneLite's box). */
	public Rectangle faceAt(int x, int y)
	{
		return new Rectangle(x, y, faceWidth, faceHeight);
	}

	/** Pixels the painted box reaches below the face (above a label strip). */
	public int marginBelow()
	{
		return boxHeight - centreY - (faceHeight - faceHeight / 2);
	}

	/** As {@link #clampBoxX} for the face's own left edge. */
	public int clampFaceX(int x, int span, boolean manual)
	{
		int in = centreX - faceWidth / 2;
		return clampBoxX(x - in, span, manual) + in;
	}

	/** As {@link #clampBoxY} for the face's own top edge. */
	public int clampFaceY(int y, int span, int below, boolean manual)
	{
		int in = centreY - faceHeight / 2;
		return clampBoxY(y - in, span, below, manual) + in;
	}

	/** A bar (the Bars look): placed by its face, which may sit flush against the canvas edges (owner, live 2026-12-12). */
	public boolean bar()
	{
		return clear > 0;
	}

	/**
	 * The box's left edge kept on the canvas: a bar placed by hand keeps its face inside (its margin and halo may be
	 * cut off by the canvas edge); a ring (its game click box may be wider than its face) and anything placed by us
	 * keep the whole painted box inside.
	 */
	public int clampBoxX(int x, int span)
	{
		return clampBoxX(x, span, true);
	}

	/** {@code manual}: placed by the player (a drag); only then may a bar's face sit flush against the edge. */
	public int clampBoxX(int x, int span, boolean manual)
	{
		if (!bar() || !manual)
		{
			return com.superorbs.layout.CanvasPlacement.clamp(x, span, boxWidth);
		}
		int inset = centreX - faceWidth / 2;
		return Math.max(-inset, Math.min(x, span - inset - faceWidth));
	}

	/** As {@link #clampBoxX} for the top edge; {@code below} is an orb's label strip (none for a bar). */
	public int clampBoxY(int y, int span, int below)
	{
		return clampBoxY(y, span, below, true);
	}

	public int clampBoxY(int y, int span, int below, boolean manual)
	{
		if (!bar() || !manual)
		{
			return com.superorbs.layout.CanvasPlacement.clamp(y, span, boxHeight + below);
		}
		int inset = centreY - faceHeight / 2;
		return Math.max(-inset, Math.min(y, span - inset - faceHeight));
	}

	public boolean round()
	{
		return faceWidth == faceHeight;
	}

	@Override
	public boolean equals(Object o)
	{
		if (!(o instanceof Footprint))
		{
			return false;
		}
		Footprint f = (Footprint) o;
		return faceWidth == f.faceWidth && faceHeight == f.faceHeight && centreX == f.centreX && centreY == f.centreY
			&& boxWidth == f.boxWidth && boxHeight == f.boxHeight && clear == f.clear;
	}

	@Override
	public int hashCode()
	{
		return ((((faceWidth * 31 + faceHeight) * 31 + centreX) * 31 + centreY) * 31 + boxWidth) * 31 + boxHeight + 7 * clear;
	}

	@Override
	public String toString()
	{
		return "Footprint[face " + faceWidth + "x" + faceHeight + ", centre " + centreX + "," + centreY + ", box "
			+ boxWidth + "x" + boxHeight + "]";
	}
}
