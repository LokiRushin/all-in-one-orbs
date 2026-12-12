package com.superorbs.render;

import com.superorbs.model.OrbLook;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/** The geometry shared by orb paint, placement and pointer tests. Radii are half the width. */
public enum OrbShape
{
	CIRCLE, SQUARE, ROUNDED_SQUARE;

	private static final double CORNER_FRACTION = 0.30; // 15% of the side

	public static OrbShape forLook(OrbLook look)
	{
		return look == OrbLook.SQUARE ? SQUARE : look == OrbLook.ROUNDED_SQUARE ? ROUNDED_SQUARE : CIRCLE;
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
		return overlaps(orb.getCenterX() - compass.getCenterX(), orb.getCenterY() - compass.getCenterY(),
			orb.width / 2.0, reach, CIRCLE, radius, radius, 0);
	}

	/** Whether a rectangular click target intersects a compass's round face. */
	public static boolean coversCompass(Rectangle target, Rectangle compass)
	{
		return CIRCLE.intersects(compass, target, Math.min(compass.width, compass.height) / 2.0);
	}

	/** Limit a centred rectangular target to this outline, keeping its height where possible. */
	public java.awt.Dimension inscribedTarget(int width, int height, int radius)
	{
		int diameter = 2 * radius;
		if (this == SQUARE)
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
		return contains(x + 0.5 - orb.getCenterX(), y + 0.5 - orb.getCenterY(), orb.width / 2.0, reach);
	}

	public boolean intersects(Rectangle orb, Rectangle box, double reach)
	{
		return intersects(orb, box.x, box.y, box.width, box.height, reach);
	}

	public boolean intersects(Rectangle orb, int x, int y, int width, int height, double reach)
	{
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
