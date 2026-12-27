package com.superorbs.overlay;

import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.NativeOrbs;
import com.superorbs.render.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import static java.lang.Math.*;
import static java.util.Collections.*;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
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
		return settle(order, want, buttons, radius, pad, emptyMap(), cw, ch, OrbShape.CIRCLE,
					  1, emptyList(), emptyList());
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
		Map<Orb, Footprint> feet = new EnumMap<>(Orb.class);
		for (Orb o : order)
		{
			if (radii.containsKey(o))
				feet.put(o, Footprint.orb(radii.get(o), pads.get(o)));
		}
		return settleFootprints(order, want, buttons, feet, below, cw, ch, shape, gap, compass, controls);
	}

	/** Each orb with its own footprint: a round or square orb, or a bar of its own length and thickness. */
	public static Map<Orb, Point> settleFootprints(List<Orb> order, Map<Orb, Point> want,
		Map<Orb, List<Dimension>> buttons, Map<Orb, Footprint> feet, Map<Orb, Integer> below, int cw, int ch,
		OrbShape shape, double gap, List<Rectangle> compass, List<Rectangle> controls)
	{
		return settleFootprints(order, want, buttons, feet, below, cw, ch, shape, gap, compass, controls,
								emptyList());
	}

	/** As above; bars also keep their painted reach and clear gap off {@code barsAvoid} (the visible minimap). */
	public static Map<Orb, Point> settleFootprints(List<Orb> order, Map<Orb, Point> want,
		Map<Orb, List<Dimension>> buttons, Map<Orb, Footprint> feet, Map<Orb, Integer> below, int cw, int ch,
		OrbShape shape, double gap, List<Rectangle> compass, List<Rectangle> controls, List<Rectangle> barsAvoid)
	{
		return settleFootprints(order, want, buttons, feet, below, cw, ch, shape, gap, compass, controls, barsAvoid,
								emptySet(), emptyList());
	}

	/**
	 * As above. {@code manual}: the orbs the player placed (a drag). Owner, live 2026-12-12: a bar placed by hand may sit
	 * flush against the canvas edge and touch other faces; only its face keeps off the game's visible parts. The
	 * others (placed by us) keep their clear gap, and also keep off {@code autoAvoid} (the open side panel).
	 */
	public static Map<Orb, Point> settleFootprints(List<Orb> order, Map<Orb, Point> want,
												   Map<Orb, List<Dimension>> buttons, Map<Orb, Footprint> feet, Map<Orb, Integer> below, int cw, int ch,
												   OrbShape shape, double gap, List<Rectangle> compass, List<Rectangle> controls, List<Rectangle> barsAvoid,
												   Set<Orb> manual, List<Rectangle> autoAvoid)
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
			Footprint f = feet.get(o);
			boolean byHand = manual.contains(o);
			List<Rectangle> parts = byHand || autoAvoid.isEmpty() ? controls : join(controls, autoAvoid);
			w = clamp(w, f, extra, cw, ch, byHand);
			Point at = free(w, sizes, f, extra, cw, ch, rings, clicks, shape, gap, compass, parts, barsAvoid, byHand)
				? w : null;
			if (at == null)
			{
				int[] offs = Offsets.ALL;
				for (int i = 0; i < offs.length && at == null; i += 2)
				{
					Point c = new Point(w.x + offs[i], w.y + offs[i + 1]);
					if (free(c, sizes, f, extra, cw, ch, rings, clicks, shape, gap, compass, parts, barsAvoid, byHand))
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
			Rectangle ring = f.face(at);
			rings.add(ring);
			clicks.addAll(NativeOrbs.clickBoxesAt(ring, sizes));
		}
		return out;
	}

	static Map<Orb, Point> settleFootprints(List<Orb> order, Map<Orb, Point> want,
											Map<Orb, List<Dimension>> buttons, Map<Orb, Footprint> feet, Map<Orb, Integer> below, int cw, int ch,
											OrbShape shape, double gap, List<Rectangle> compass, List<Rectangle> controls, List<Rectangle> barsAvoid,
											List<Rectangle> placedAvoid, Set<Orb> manual, List<Rectangle> autoAvoid,
											Set<Orb> legacyBars, Orb dropped,
											java.util.function.Function<List<Rectangle>, Point> snap)
	{
		Map<Orb, Point> out = new EnumMap<>(Orb.class);
		List<Rectangle> rings = new ArrayList<>();
		List<Rectangle> clicks = new ArrayList<>();
		var placed = new Placed(manual);
		for (Orb o : order)
		{
			var w = want.get(o);
			if (w == null || out.containsKey(o))
				continue;
			List<Dimension> sizes = buttons.getOrDefault(o, emptyList());
			int extra = below.getOrDefault(o, 0);
			var f = feet.get(o);
			boolean byHand = manual.contains(o);
			var parts = byHand || autoAvoid.isEmpty() ? controls : join(controls, autoAvoid);
			if (o == dropped)
				w = snap.apply(rings);
			w = clamp(w, f, extra, cw, ch, byHand);
			Near near = placed.near(o, f, byHand, legacyBars);
			var avoid = byHand ? placedAvoid : barsAvoid;
			var at = free(w, sizes, f, extra, cw, ch, rings, clicks, shape, gap, compass, parts, avoid, byHand,
						  near)
						 ? w
						 : null;
			if (at == null)
			{
				var offs = Offsets.ALL;
				for (int i = 0; i < offs.length && at == null; i += 2)
				{
					var c = new Point(w.x + offs[i], w.y + offs[i + 1]);
					if (free(c, sizes, f, extra, cw, ch, rings, clicks, shape, gap, compass, parts, avoid, byHand,
							 near))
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
			var ring = f.face(at);
			var own = NativeOrbs.clickBoxesAt(ring, sizes);
			placed.add(o, f, ring, own);
			rings.add(ring);
			clicks.addAll(own);
		}
		return out;
	}

	static Point clamp(Point centre, int pad, int below, int width, int height)
	{
		return clamp(centre, Footprint.orb(0, pad), below, width, height);
	}

	static Point clamp(Point centre, Footprint f, int below, int width, int height)
	{
		return clamp(centre, f, below, width, height, true);
	}

	static Point clamp(Point centre, Footprint f, int below, int width, int height, boolean manual)
	{
		return new Point(width <= 0 ? centre.x : f.centreX + f.clampBoxX(centre.x - f.centreX, width, manual),
			height <= 0 ? centre.y : f.centreY + f.clampBoxY(centre.y - f.centreY, height, below, manual));
	}

	private static List<Rectangle> join(List<Rectangle> a, List<Rectangle> b)
	{
		List<Rectangle> all = new ArrayList<>(a.size() + b.size());
		all.addAll(a);
		all.addAll(b);
		return all;
	}

	static Rectangle ring(Point c, int radius)
	{
		return new Rectangle(c.x - radius, c.y - radius, 2 * radius, 2 * radius);
	}

	/**
	 * Free: the overlay box (label strip included) inside the canvas, the discs apart, and the click boxes clear (the
	 * check after placing).
	 */
	/**
	 * The faces placed so far, and which of them may only TOUCH the one being placed (owner, live 2026-12-12: "I can't
	 * align the compass next to the spec bar and above the HP bar, it pushes it away"): a pair where one was placed by
	 * hand and one is a bar or a map control (compass, XP, world map) keeps only its faces from overlapping; no gap,
	 * no painted margin. Their game click boxes still never overlap each other.
	 */
	private static final class Placed
	{
		private final Set<Orb> manual;
		private final List<Orb> orbs = new ArrayList<>();
		private final List<Boolean> bars = new ArrayList<>();
		private final List<Rectangle> faces = new ArrayList<>();
		private final List<List<Rectangle>> clicks = new ArrayList<>();
		Placed(Set<Orb> manual)
		{
			this.manual = manual;
		}

		void add(Orb o, Footprint f, Rectangle face, List<Rectangle> own)
		{
			orbs.add(o);
			bars.add(f.bar());
			faces.add(face);
			clicks.add(own);
		}

		/** The ones the orb being placed may touch: their faces, then their click boxes. */
		Near near(Orb o, Footprint f, boolean byHand, Set<Orb> legacyBars)
		{
			Near n = new Near();
			for (int i = 0; i < orbs.size(); i++)
			{
				Orb other = orbs.get(i);
				boolean kind = f.bar() || o.isMapControl() || bars.get(i) || other.isMapControl();
				if (kind && (byHand || manual.contains(other)))
				{
					if (legacyBars.contains(o) && legacyBars.contains(other))
					{
						var face = faces.get(i);
						n.legacy.add(face);
						for (Rectangle button : clicks.get(i))
							n.legacy.add(legacyButton(face, button.width, button.height));
					}
					n.faces.add(faces.get(i));
					n.clicks.addAll(clicks.get(i));
				}
			}
			return n;
		}
	}

	private static final class Near
	{
		final List<Rectangle> legacy = new ArrayList<>();
		final List<Rectangle> faces = new ArrayList<>();
		final List<Rectangle> clicks = new ArrayList<>();
	}

	private static Rectangle legacyButton(Rectangle face, int w, int h)
	{
		return new Rectangle((int) round(face.getCenterX()) - w / 2,
							 (int) round(face.getCenterY()) - h / 2, w, h);
	}

	private static boolean free(Point c, List<Dimension> sizes, Footprint f, int below, int cw, int ch,
								List<Rectangle> allRings, List<Rectangle> allClicks, OrbShape shape,
								double gap, List<Rectangle> compass, List<Rectangle> controls, List<Rectangle> barsAvoid, boolean byHand,
								Near near)
	{
		// the faces this one may touch: only their overlap counts, and click boxes only against click boxes
		var rings = allRings;
		var clicks = allClicks;
		if (!near.faces.isEmpty())
		{
			rings = new ArrayList<>(allRings);
			rings.removeAll(near.faces);
			clicks = new ArrayList<>(allClicks);
			clicks.removeAll(near.clicks);
			var face = f.face(c);
			for (Rectangle other : near.faces)
			{
				if (face.intersects(other))
					return false;
			}
			// 8183087 rounded a full-width odd button one pixel past its bar. Preserve that
			// spacing between old anchors only. A fresh drop can still sit flush on either side.
			if (!near.legacy.isEmpty())
			{
				for (Dimension size : sizes)
				{
					int w = min(size.width, face.width);
					int h = min(size.height, face.height);
					var old = legacyButton(face, w, h);
					for (Rectangle other : near.legacy)
					{
						if (old.intersects(other) || face.intersects(other))
							return false;
					}
				}
			}
			// the same rule as the check after placing (its dry run), so a spot taken here is never given up there
			if (!NativeOrbs.fitsBeside(shape, face, NativeOrbs.clickBoxesAt(face, sizes), near.faces, near.clicks))
			{
				return false;
			}
		}
		int left = c.x - f.centreX;
		int top = c.y - f.centreY;
		var ring = f.face(c);
		boolean faceOnly = f.bar() && byHand;
		if (faceOnly)
		{
			// owner, live 2026-12-12: a bar placed by hand may sit flush against the canvas edge
			if (cw > 0 && ch > 0 && (ring.x < 0 || ring.y < 0 || ring.x + ring.width > cw || ring.y + ring.height > ch))
			{
				return false;
			}
		}
		else if (cw > 0 && ch > 0 && (left < 0 || top < 0 || left + f.boxWidth > cw || top + f.boxHeight + below > ch))
		{
			return false;
		}
		int radius = f.faceWidth / 2;
		boolean bar = f.clear > 0;
		if (bar)
		{
			// a bar's whole painted reach (rail, rim, hover halo) plus its clear gap stays off the game's parts; owner,
			// live 2026-12-12: one placed by hand keeps only its FACE off them (rail and halo may overlap)
			var reach = new Rectangle(ring);
			if (!faceOnly)
				reach.grow(OrbPainter.outerMargin(ring) + f.clear, OrbPainter.outerMargin(ring) + f.clear);
			for (Rectangle part : compass)
			{
				if (reach.intersects(part))
					return false;
			}
			for (Rectangle part : controls)
			{
				if (reach.intersects(part))
					return false;
			}
			for (Rectangle part : clicks)
			{
				if (reach.intersects(part))
					return false;
			}
			for (Rectangle part : barsAvoid)
			{
				if (reach.intersects(part))
					return false;
			}
		}
		for (int i = 0; i < rings.size(); i++)
		{
			var other = rings.get(i);
			if (bar || other.width != other.height)
			{
				// owner, live 2026-12-12: a bar placed by hand may touch another face, never overlap it ("Gap" is the
				// group's); ours keep the two painted margins and a clear gap (at least 2 pixels, or "Gap") apart
				if (faceOnly ? ring.intersects(other) : tooClose(ring, other, OrbPainter.outerMargin(ring) + OrbPainter.outerMargin(other) + max(gap, bar ? f.clear : 2)))
				{
					return false;
				}
			}
			else if (f.round() && other.width == other.height)
			{
				double dx = c.x - other.getCenterX();
				double dy = c.y - other.getCenterY();
				int otherRadius = other.width / 2;
				if (shape.overlaps(dx, dy, radius, radius, shape, otherRadius, otherRadius, gap))
					return false;
			}
			else if (tooClose(ring, other, gap))
			{
				return false;
			}
		}
		var buttons = NativeOrbs.clickBoxesAt(ring, sizes);
		for (Rectangle control : compass)
		{
			if (shape.overlapsCompass(ring, radius, control))
				return false;
			for (Rectangle button : buttons)
			{
				if (OrbShape.coversCompass(button, control))
					return false;
			}
		}
		return clearOf(shape, ring, buttons, controls) && NativeOrbs.fitsBeside(shape, ring, buttons, rings, clicks);
	}

	/**
	 * Free: the overlay box (label strip included) inside the canvas, the discs apart, and the click boxes clear (the
	 * check after placing).
	 */
	private static boolean free(Point c, List<Dimension> sizes, Footprint f, int below, int cw, int ch,
		List<Rectangle> rings, List<Rectangle> clicks, OrbShape shape,
		double gap, List<Rectangle> compass, List<Rectangle> controls, List<Rectangle> barsAvoid, boolean byHand)
	{
		int left = c.x - f.centreX;
		int top = c.y - f.centreY;
		Rectangle ring = f.face(c);
		boolean faceOnly = f.bar() && byHand;
		if (faceOnly)
		{
			// owner, live 2026-12-12: a bar placed by hand may sit flush against the canvas edge
			if (cw > 0 && ch > 0 && (ring.x < 0 || ring.y < 0 || ring.x + ring.width > cw || ring.y + ring.height > ch))
			{
				return false;
			}
		}
		else if (cw > 0 && ch > 0 && (left < 0 || top < 0 || left + f.boxWidth > cw || top + f.boxHeight + below > ch))
		{
			return false;
		}
		int radius = f.faceWidth / 2;
		boolean bar = f.clear > 0;
		if (bar)
		{
			// a bar's whole painted reach (rail, rim, hover halo) plus its clear gap stays off the game's parts; owner,
			// live 2026-12-12: one placed by hand keeps only its FACE off them (rail and halo may overlap)
			Rectangle reach = new Rectangle(ring);
			if (!faceOnly)
			{
				reach.grow(OrbPainter.outerMargin(ring) + f.clear, OrbPainter.outerMargin(ring) + f.clear);
			}
			for (Rectangle part : compass)
			{
				if (reach.intersects(part))
				{
					return false;
				}
			}
			for (Rectangle part : controls)
			{
				if (reach.intersects(part))
				{
					return false;
				}
			}
			for (Rectangle part : clicks)
			{
				if (reach.intersects(part))
				{
					return false;
				}
			}
			for (Rectangle part : barsAvoid)
			{
				if (reach.intersects(part))
				{
					return false;
				}
			}
		}
		for (int i = 0; i < rings.size(); i++)
		{
			Rectangle other = rings.get(i);
			if (bar || other.width != other.height)
			{
				// owner, live 2026-12-12: a bar placed by hand may touch another face, never overlap it ("Gap" is the
				// group's); ours keep the two painted margins and a clear gap (at least 2 pixels, or "Gap") apart
				if (faceOnly ? ring.intersects(other) : tooClose(ring, other, OrbPainter.outerMargin(ring)
					+ OrbPainter.outerMargin(other) + Math.max(gap, bar ? f.clear : 2)))
				{
					return false;
				}
			}
			else if (f.round() && other.width == other.height)
			{
				double dx = c.x - other.getCenterX();
				double dy = c.y - other.getCenterY();
				int otherRadius = other.width / 2;
				if (shape.overlaps(dx, dy, radius, radius, shape, otherRadius, otherRadius, gap))
				{
					return false;
				}
			}
			else if (tooClose(ring, other, gap))
			{
				return false;
			}
		}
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
		if (faceOnly)
		{
			for (Rectangle button : buttons)
			{
				for (Rectangle control : controls)
				{
					if (button.intersects(control))
					{
						return false;
					}
				}
			}
			return NativeOrbs.fitsBeside(shape, ring, buttons, rings, clicks);
		}
		return clearOf(shape, ring, buttons, controls) && NativeOrbs.fitsBeside(shape, ring, buttons, rings, clicks);
	}

	/** Two upright rectangles (bars) closer than the gap, edge to edge (touching is allowed at gap 0); a bar's pair is
	 * asked with its margins and clear gap included. */
	static boolean tooClose(Rectangle a, Rectangle b, double gap)
	{
		double x = max(0, max(a.x - (double) (b.x + b.width), b.x - (double) (a.x + a.width)));
		double y = max(0, max(a.y - (double) (b.y + b.height), b.y - (double) (a.y + a.height)));
		if (gap <= 0)
			return a.intersects(b);
		return x * x + y * y < gap * gap;
	}

	/**
	 * True when neither the ring with its painted outer band nor its click boxes reach any of these controls (game
	 * parts that keep their own clicks, such as the world map orb or a status orb that stays the game's).
	 */
	public static boolean clearOf(OrbShape shape, Rectangle ring, List<Rectangle> buttons, List<Rectangle> controls)
	{
		if (NativeOrbs.guardReachesAny(shape, ring, controls))
			return false;
		for (Rectangle control : controls)
		{
			for (Rectangle button : buttons)
			{
				if (button.intersects(control))
					return false;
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
			var keys = new long[(2 * r + 1) * (2 * r + 1)];
			int n = 0;
			for (int dy = -r; dy <= r; dy++)
			{
				for (int dx = -r; dx <= r; dx++)
				{
					int d2 = dx * dx + dy * dy;
					if (d2 == 0 || d2 > r * r)
						continue;
					keys[n++] = ((long) d2 << 24) | ((long) (dy + 2048) << 12) | (dx + 2048);
				}
			}
			keys = Arrays.copyOf(keys, n);
			Arrays.sort(keys);
			var out = new int[2 * n];
			for (int i = 0; i < n; i++)
			{
				out[2 * i] = (int) (keys[i] & 0xFFF) - 2048;
				out[2 * i + 1] = (int) ((keys[i] >> 12) & 0xFFF) - 2048;
			}
			return out;
		}
	}
}
