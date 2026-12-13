package com.superorbs.layout;

import java.awt.Dimension;
import java.awt.Point;

/**
 * Where the player Alt-dragged the minimap block (owner 2026-12-13, "move the minimap anywhere"): each axis keeps to
 * the nearest canvas edge or the centre, measured from the block's own matching edge. So a block dropped flush with the
 * right edge stays flush with it after a window resize, and a layout whose minimap block is wider or narrower (classic
 * or modern) keeps the same edge in the same place. Saved as text in this plugin's own config group; immutable.
 */
public final class MinimapSpot
{
	/** Config key (group superorbs). */
	public static final String KEY = "minimapSpot";

	private enum Edge
	{
		START, CENTRE, END;

		static Edge nearest(int low, int extent, int span)
		{
			int centre = low + extent / 2;
			int third = span / 3;
			if (centre < third)
			{
				return START;
			}
			return centre > span - third ? END : CENTRE;
		}

		/** Offset of the block's matching edge from the canvas's. */
		int offset(int low, int extent, int span)
		{
			return this == START ? low : this == END ? low + extent - span : low + extent / 2 - span / 2;
		}

		int low(int offset, int extent, int span)
		{
			return this == START ? offset : this == END ? span + offset - extent : span / 2 + offset - extent / 2;
		}
	}

	private final Edge x;
	private final Edge y;
	private final int dx;
	private final int dy;

	private MinimapSpot(Edge x, Edge y, int dx, int dy)
	{
		this.x = x;
		this.y = y;
		this.dx = dx;
		this.dy = dy;
	}

	/** The spot of a block whose container's top-left is {@code at}, of this size, on a canvas of this size. */
	public static MinimapSpot of(Point at, Dimension block, Dimension canvas)
	{
		Edge ex = Edge.nearest(at.x, block.width, canvas.width);
		Edge ey = Edge.nearest(at.y, block.height, canvas.height);
		return new MinimapSpot(ex, ey, ex.offset(at.x, block.width, canvas.width), ey.offset(at.y, block.height, canvas.height));
	}

	/** The container's top-left for a block of this size on a canvas of this size (not clamped). */
	public Point at(Dimension block, Dimension canvas)
	{
		return new Point(x.low(dx, block.width, canvas.width), y.low(dy, block.height, canvas.height));
	}

	public String encode()
	{
		return x + "," + y + "," + dx + "," + dy;
	}

	/** @return null for nothing saved or anything unreadable (the block then stays in the game's place) */
	public static MinimapSpot parse(String stored)
	{
		if (stored == null)
		{
			return null;
		}
		String[] f = stored.split(",", -1);
		if (f.length != 4)
		{
			return null;
		}
		try
		{
			return new MinimapSpot(Edge.valueOf(f[0].trim()), Edge.valueOf(f[1].trim()), Integer.parseInt(f[2].trim()),
				Integer.parseInt(f[3].trim()));
		}
		catch (IllegalArgumentException ex)
		{
			return null;
		}
	}

	@Override
	public boolean equals(Object o)
	{
		if (!(o instanceof MinimapSpot))
		{
			return false;
		}
		MinimapSpot s = (MinimapSpot) o;
		return x == s.x && y == s.y && dx == s.dx && dy == s.dy;
	}

	@Override
	public int hashCode()
	{
		return encode().hashCode();
	}

	@Override
	public String toString()
	{
		return encode();
	}
}
