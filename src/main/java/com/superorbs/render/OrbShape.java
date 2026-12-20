package com.superorbs.render;

import com.superorbs.model.OrbLook;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.*;
import java.awt.geom.*;
import static java.lang.Math.*;

/**
 * The geometry shared by orb paint, placement and pointer tests. Radii are half the width.
 *
 * <p>{@link #BAR} is an upright rectangle that need not be square (the Bars look): every test that takes the orb's
 * {@code Rectangle} uses its own width and height, and a reach past the face means the painted outer margin of
 * {@link OrbPainter#outerMargin}. On a square (the compass and world map in the Bars look) it is exactly
 * {@link #SQUARE}.
 */
public enum OrbShape
{
	CIRCLE, SQUARE, ROUNDED_SQUARE, BAR;

	private static final double CORNER_FRACTION = 0.30; // 15% of the side

	public static OrbShape forLook(OrbLook look)
	{
		return look == OrbLook.SQUARE ? SQUARE : look == OrbLook.ROUNDED_SQUARE ? ROUNDED_SQUARE
			: look == OrbLook.BARS ? BAR : CIRCLE;
	}

	/** True for the shapes with straight sides and sharp corners (Square, and Bars). */
	public boolean sharpCorners()
	{
		return this == SQUARE || this == BAR;
	}

	/**
	 * How far past a bar's face a test reaches: none for the face (a reach of half its width), else its painted outer
	 * margin, which follows the bar's thickness and not its length.
	 */
	static double barMargin(Rectangle bar, double reach)
	{
		double half = bar.width / 2.0;
		if (reach <= half + 1e-9 || bar.width == bar.height)
		{
			return reach - half;
		}
		return OrbPainter.outerMargin(bar);
	}

	/** The bar's face grown by its margin for this reach, as doubles {left, top, right, bottom}. */
	private static double[] barBox(Rectangle bar, double reach)
	{
		double m = barMargin(bar, reach);
		return new double[] {bar.x - m, bar.y - m, bar.x + bar.width + m, bar.y + bar.height + m};
	}

	/** Rounded bands are offsets of the base shape, with the same corner centres at every inset/outset. */
	double corner(double base, double radius)
	{
		return this == ROUNDED_SQUARE ? Math.max(0, radius - base * (1 - CORNER_FRACTION)) : 0;
	}

	public boolean contains(double x, double y, double base, double radius)
	{
		double dx = Math.abs(x);
		double dy = Math.abs(y);
		if (dx >= radius || dy >= radius)
		{
			return false;
		}
		double corner = corner(base, radius);
		if (this == CIRCLE)
		{
			return dx * dx + dy * dy < radius * radius;
		}
		double side = radius - corner;
		if (dx <= side || dy <= side)
		{
			return true;
		}
		dx -= side;
		dy -= side;
		return dx * dx + dy * dy < corner * corner;
	}

	/** Whether two copies of this shape have less than the requested edge-to-edge clearance. */
	public boolean overlaps(double dx, double dy, double base, double reach, double otherReach, double gap)
	{
		return overlaps(dx, dy, base, reach, this, base, otherReach, gap);
	}

	/** Whether two painted shapes overlap, allowing their outlines to touch. */
	public boolean overlaps(double dx, double dy, double base, double reach,
		OrbShape other, double otherBase, double otherReach, double gap)
	{
		double ownCorner = this == CIRCLE ? reach : corner(base, reach);
		double otherCorner = other == CIRCLE ? otherReach : other.corner(otherBase, otherReach);
		double side = reach - ownCorner + otherReach - otherCorner;
		double x = Math.abs(dx);
		double y = Math.abs(dy);
		double clearance = ownCorner + otherCorner + gap;
		if (clearance == 0)
		{
			return x < side && y < side;
		}
		x = Math.max(0, x - side);
		y = Math.max(0, y - side);
		return x * x + y * y < clearance * clearance;
	}

	/** Whether this outline intersects a compass centred in its widget. */
	public boolean overlapsCompass(Rectangle orb, double reach, Rectangle compass)
	{
		double radius = Math.min(compass.width, compass.height) / 2.0;
		if (this == BAR && orb.width != orb.height)
		{
			double[] b = barBox(orb, reach);
			double cx = compass.getCenterX();
			double cy = compass.getCenterY();
			double dx = cx - Math.max(b[0], Math.min(cx, b[2]));
			double dy = cy - Math.max(b[1], Math.min(cy, b[3]));
			return dx * dx + dy * dy < radius * radius;
		}
		return overlaps(orb.getCenterX() - compass.getCenterX(), orb.getCenterY() - compass.getCenterY(),
			orb.width / 2.0, reach, CIRCLE, radius, radius, 0);
	}

	/** Whether a rectangular click target intersects a compass's round face. */
	public static boolean coversCompass(Rectangle target, Rectangle compass)
	{
		return CIRCLE.intersects(compass, target, Math.min(compass.width, compass.height) / 2.0);
	}

	/** {@link #inscribedTarget(int, int, int)} for an orb's own rectangle: a bar keeps the target inside its face. */
	public java.awt.Dimension inscribedTarget(int width, int height, Rectangle orb)
	{
		if (this == BAR)
		{
			return new java.awt.Dimension(Math.min(width, orb.width), Math.min(height, orb.height));
		}
		return inscribedTarget(width, height, orb.width / 2);
	}

	/** Limit a centred rectangular target to this outline, keeping its height where possible. */
	public java.awt.Dimension inscribedTarget(int width, int height, int radius)
	{
		int diameter = 2 * radius;
		if (sharpCorners())
		{
			return new java.awt.Dimension(Math.min(width, diameter), Math.min(height, diameter));
		}
		double round = this == CIRCLE ? radius : corner(radius, radius);
		double side = radius - round;
		int maxHeight = (int) Math.floor(2 * (side + round / Math.sqrt(2)));
		int h = Math.min(height, maxHeight);
		double dy = Math.max(0, Math.ceil(h / 2.0) - side);
		int halfWidth = (int) Math.floor(side + Math.sqrt(Math.max(0, round * round - dy * dy)));
		return new java.awt.Dimension(Math.min(width, 2 * halfWidth), h);
	}

	/** Canvas coordinates are pixel indices, so use the same pixel centres as the raster. */
	public boolean containsPixel(Rectangle orb, int x, int y, double reach)
	{
		if (this == BAR && orb.width != orb.height)
		{
			double[] b = barBox(orb, reach);
			double px = x + 0.5;
			double py = y + 0.5;
			return px > b[0] && px < b[2] && py > b[1] && py < b[3];
		}
		return contains(x + 0.5 - orb.getCenterX(), y + 0.5 - orb.getCenterY(), orb.width / 2.0, reach);
	}

	public boolean intersects(Rectangle orb, Rectangle box, double reach)
	{
		return intersects(orb, box.x, box.y, box.width, box.height, reach);
	}

	public boolean intersects(Rectangle orb, int x, int y, int width, int height, double reach)
	{
		if (this == BAR && orb.width != orb.height)
		{
			double[] b = barBox(orb, reach);
			return width > 0 && height > 0 && x < b[2] && x + width > b[0] && y < b[3] && y + height > b[1];
		}
		double cx = orb.getCenterX();
		double cy = orb.getCenterY();
		double dx = cx - Math.max(x, Math.min(cx, (double) x + width));
		double dy = cy - Math.max(y, Math.min(cy, (double) y + height));
		return width > 0 && height > 0 && contains(dx, dy, orb.width / 2.0, reach);
	}

	/** Greatest distance to the border, used for conservative spacing along an arc. */
	public double diagonalReach(double base, double radius)
	{
		if (this == CIRCLE)
		{
			return radius;
		}
		double corner = corner(base, radius);
		return Math.sqrt(2) * (radius - corner) + corner;
	}

	double halfWidth(double y, double base, double radius)
	{
		double corner = corner(base, radius);
		double side = radius - corner;
		double dy = Math.max(0, Math.abs(y) - side);
		return side + Math.sqrt(Math.max(0, corner * corner - dy * dy));
	}

	Shape outline(double base, double radius)
	{
		double side = 2 * radius;
		if (this == CIRCLE)
		{
			return new Ellipse2D.Double(-radius, -radius, side, side);
		}
		double corner = 2 * corner(base, radius);
		return corner == 0 ? new Rectangle2D.Double(-radius, -radius, side, side)
			: new RoundRectangle2D.Double(-radius, -radius, side, side, corner, corner);
	}
}
