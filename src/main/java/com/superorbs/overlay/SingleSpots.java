package com.superorbs.overlay;

import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.NativeOrbs;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Single rings ("Move orbs as a group" off) never lie on each other: laid out in order, a ring whose disc or click
 * box would overlap one already placed is drawn at the nearest free spot instead. Pure geometry, deterministic.
 */
public final class SingleSpots
{
	/** How far (pixels) the search for a free spot looks; past that the ring keeps its spot (and is handed back). */
	static final int SEARCH_RADIUS = 160;

	private SingleSpots()
	{
	}

	/**
	 * @param order   who is placed first (earlier rings keep their spot, later ones give way)
	 * @param want    wanted canvas centre per orb
	 * @param buttons the game's click button sizes per orb (centred on the ring when placed)
	 * @param radius  ring radius in pixels (the disc that is always painted)
	 * @param pad     half the overlay's box: the whole box must stay inside the canvas
	 * @param cw      canvas width (0 or less: no canvas limit)
	 * @param ch      canvas height
	 * @return the canvas centre to draw each orb at (its wanted one when that is free, or no free spot was found)
	 */
	public static Map<Orb, Point> settle(List<Orb> order, Map<Orb, Point> want, Map<Orb, List<Dimension>> buttons,
		int radius, int pad, int cw, int ch)
	{
		return settle(order, want, buttons, radius, pad, Collections.emptyMap(), cw, ch, OrbShape.CIRCLE,
			1, Collections.emptyList(), Collections.emptyList());
	}

	/**
	 * @param below per orb, pixels its overlay box reaches below the pad box (the reserved label strip): the whole box,
	 *              strip included, stays inside the canvas, so RuneLite's edge clamp never moves a settled ring
	 */
	public static Map<Orb, Point> settle(List<Orb> order, Map<Orb, Point> want, Map<Orb, List<Dimension>> buttons,
		int radius, int pad, Map<Orb, Integer> below, int cw, int ch, OrbShape shape,
		double gap, List<Rectangle> compass, List<Rectangle> controls)
	{
		Map<Orb, Integer> radii = new EnumMap<>(Orb.class);
		Map<Orb, Integer> pads = new EnumMap<>(Orb.class);
		for (Orb o : order)
		{
			radii.put(o, radius);
			pads.put(o, pad);
		}
		return settle(order, want, buttons, radii, pads, below, cw, ch, shape, gap, compass, controls);
	}

	/** Each orb with its own radius and pad (each orb's own size, owner request 2026-12-08). */
	public static Map<Orb, Point> settle(List<Orb> order, Map<Orb, Point> want, Map<Orb, List<Dimension>> buttons,
		Map<Orb, Integer> radii, Map<Orb, Integer> pads, Map<Orb, Integer> below, int cw, int ch, OrbShape shape,
		double gap, List<Rectangle> compass, List<Rectangle> controls)
	{
		Map<Orb, Point> out = new EnumMap<>(Orb.class);
		List<Rectangle> rings = new ArrayList<>();
		List<Rectangle> clicks = new ArrayList<>();
		for (Orb o : order)
		{
			Point w = want.get(o);
			if (w == null || out.containsKey(o))
			{
				continue;
			}
			List<Dimension> sizes = buttons.getOrDefault(o, Collections.emptyList());
			int extra = below.getOrDefault(o, 0);
			int radius = radii.get(o);
			int pad = pads.get(o);
			w = clamp(w, pad, extra, cw, ch);
			Point at = free(w, sizes, radius, pad, extra, cw, ch, rings, clicks, shape, gap, compass, controls)
				? w : null;
			if (at == null)
			{
				int[] offs = Offsets.ALL;
				for (int i = 0; i < offs.length && at == null; i += 2)
				{
					Point c = new Point(w.x + offs[i], w.y + offs[i + 1]);
					if (free(c, sizes, radius, pad, extra, cw, ch, rings, clicks, shape, gap, compass, controls))
					{
						at = c;
					}
				}
			}
			if (at == null)
			{
				at = w; // nowhere free nearby: it keeps its spot, the check after placing gives the game's orb back
			}
			out.put(o, at);
			Rectangle ring = ring(at, radius);
			rings.add(ring);
			clicks.addAll(NativeOrbs.clickBoxesAt(ring, sizes));
		}
		return out;
	}

	static Point clamp(Point centre, int pad, int below, int width, int height)
	{
		return new Point(width <= 0 ? centre.x : pad + com.superorbs.layout.CanvasPlacement.clamp(centre.x - pad, width, 2 * pad),
			height <= 0 ? centre.y : pad + com.superorbs.layout.CanvasPlacement.clamp(centre.y - pad, height, 2 * pad + below));
	}

	static Rectangle ring(Point c, int radius)
	{
		return new Rectangle(c.x - radius, c.y - radius, 2 * radius, 2 * radius);
	}

	/**
	 * Free: the overlay box (label strip included) inside the canvas, the discs apart, and the click boxes clear (the
	 * check after placing).
	 */
	private static boolean free(Point c, List<Dimension> sizes, int radius, int pad, int below, int cw, int ch,
		List<Rectangle> rings, List<Rectangle> clicks, OrbShape shape,
		double gap, List<Rectangle> compass, List<Rectangle> controls)
	{
		if (cw > 0 && ch > 0 && (c.x - pad < 0 || c.y - pad < 0 || c.x + pad > cw || c.y + pad + below > ch))
		{
			return false;
		}
		for (int i = 0; i < rings.size(); i++)
		{
			Rectangle other = rings.get(i);
			double dx = c.x - other.getCenterX();
			double dy = c.y - other.getCenterY();
			int otherRadius = other.width / 2;
			if (shape.overlaps(dx, dy, radius, radius, shape, otherRadius, otherRadius, gap))
			{
				return false;
			}
		}
		Rectangle ring = ring(c, radius);
		List<Rectangle> buttons = NativeOrbs.clickBoxesAt(ring, sizes);
		for (Rectangle control : compass)
		{
			if (shape.overlapsCompass(ring, radius, control))
			{
				return false;
			}
			for (Rectangle button : buttons)
			{
				if (OrbShape.coversCompass(button, control))
				{
					return false;
				}
			}
		}
		return clearOf(shape, ring, buttons, controls) && NativeOrbs.fitsBeside(shape, ring, buttons, rings, clicks);
	}

	/**
	 * True when neither the ring with its painted outer band nor its click boxes reach any of these controls (game
	 * parts that keep their own clicks, such as the world map orb or a status orb that stays the game's).
	 */
	public static boolean clearOf(OrbShape shape, Rectangle ring, List<Rectangle> buttons, List<Rectangle> controls)
	{
		int outer = OrbPainter.outerReach(ring.width / 2);
		for (Rectangle control : controls)
		{
			if (shape.intersects(ring, control, outer))
			{
				return false;
			}
			for (Rectangle button : buttons)
			{
				if (button.intersects(control))
				{
					return false;
				}
			}
		}
		return true;
	}

	/** Every offset within {@link #SEARCH_RADIUS} as {dx0, dy0, dx1, dy1, ...}, nearest first (shared, do not change). */
	public static int[] offsets()
	{
		return Offsets.ALL;
	}

	/** Every offset within {@link #SEARCH_RADIUS}, nearest first (ties: up before down, left before right). */
	private static final class Offsets
	{
		static final int[] ALL = build();

		private static int[] build()
		{
			int r = SEARCH_RADIUS;
			long[] keys = new long[(2 * r + 1) * (2 * r + 1)];
			int n = 0;
			for (int dy = -r; dy <= r; dy++)
			{
				for (int dx = -r; dx <= r; dx++)
				{
					int d2 = dx * dx + dy * dy;
					if (d2 == 0 || d2 > r * r)
					{
						continue;
					}
					keys[n++] = ((long) d2 << 24) | ((long) (dy + 2048) << 12) | (dx + 2048);
				}
			}
			keys = Arrays.copyOf(keys, n);
			Arrays.sort(keys);
			int[] out = new int[2 * n];
			for (int i = 0; i < n; i++)
			{
				out[2 * i] = (int) (keys[i] & 0xFFF) - 2048;
				out[2 * i + 1] = (int) ((keys[i] >> 12) & 0xFFF) - 2048;
			}
			return out;
		}
	}
}
