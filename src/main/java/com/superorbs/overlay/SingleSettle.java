package com.superorbs.overlay;

import com.superorbs.model.Orb;
import com.superorbs.render.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import static com.superorbs.model.Orb.*;
import static java.lang.Math.*;
import static java.util.Collections.*;
import com.superorbs.layout.CanvasPlacement;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Keeps the single rings apart, frame by frame ({@link SingleSpots}). A ring that would lie on another one is moved
 * to the nearest free spot by changing its overlay's preferred location in memory only: RuneLite saves a location
 * only when the player drags (or resets) an overlay, so the saved spot stays as it was and a later drag saves as
 * usual. Its Alt-drag box moves with it, so the ring can be picked up where it is drawn.
 *
 * <p>Who gives way: HP, prayer, run, spec, except that a ring the player (or RuneLite) moved goes to the back, so a
 * drag that ends on another ring settles the dragged ring, never the one it was dropped on. Client thread only.
 */
public final class SingleSettle
{
	/** Per orb: the location the player wants (RuneLite's terms), while ours differs from it. */
	private final Map<Orb, Point> want = new EnumMap<>(Orb.class);
	/** Per orb: the location we set (null = none, the overlay is at its wanted spot). */
	private final Map<Orb, Point> mine = new EnumMap<>(Orb.class);
	private final List<Orb> order = new ArrayList<>(Arrays.asList(Orb.values()));
	/** Per orb: the canvas top-left our last move should give it. */
	private final Map<Orb, Point> expect = new EnumMap<>(Orb.class);
	/**
	 * Per orb: the wanted location at which a move of ours did not take (RuneLite drew the overlay somewhere else, for
	 * example clamped at the canvas edge): that ring is left at its own spot until the player moves it.
	 */
	private final Map<Orb, Point> stuck = new EnumMap<>(Orb.class);
	/**
	 * Per stuck orb: where it was drawn at its own spot after giving up. If it is later drawn somewhere else at that
	 * same location (its origin moved: a resize, a hand-set minimap/side panel origin), the cause is gone: try again
	 * (M0).
	 */
	private final Map<Orb, Point> stuckAt = new EnumMap<>(Orb.class);
	/** Canvas size the expected spots belong to (a resize moves overlays tied to the right or bottom edge). */
	private long expectCanvas;
	private final Map<Orb, Point> moves = new EnumMap<>(Orb.class);

	public Point moveCentre(Orb orb)
	{
		return moves.get(orb);
	}

	private List<Object> lastKey;
	private Map<Orb, Point> lastResult;

	/** The location the player wants for this overlay: our own move seen through. */
	public Point wanted(Orb o, Point pref)
	{
		var m = mine.get(o);
		return m != null && m.equals(pref) ? want.get(o) : pref;
	}

	/** Our own code (the default spot) set this overlay's location: it is the wanted one, nobody "moved" it. */
	public void forget(Orb o)
	{
		want.remove(o);
		mine.remove(o);
		expect.remove(o);
		stuck.remove(o);
		stuckAt.remove(o);
	}

	public void reset()
	{
		want.clear();
		mine.clear();
		expect.clear();
		stuck.clear();
		stuckAt.clear();
		order.clear();
		order.addAll(Arrays.asList(Orb.values()));
		moves.clear();
		lastKey = null;
		lastResult = null;
	}

	/** Who gives way last (for tests and the log). */
	public List<Orb> order()
	{
		return new ArrayList<>(order);
	}

	/**
	 * @param singles the single ring overlays
	 * @param buttons the game's click button sizes per orb
	 * @param below   per orb, pixels its overlay box reaches below the pad box (the reserved label strip)
	 * @return true when the planned canvas centre of an orb changed
	 */
	public boolean settle(List<SingleOrbOverlay> singles, Function<Orb, List<Dimension>> buttons,
						  ToIntFunction<Orb> below, int scalePercent, int cw, int ch, OrbShape shape,
						  double gap, List<Rectangle> compass, List<Rectangle> controls,
						  SingleOrbDrag.Motion drag)
	{
		return settle(singles, buttons, below, o -> scalePercent, cw, ch, shape, gap, compass, controls, drag);
	}

	/** @param scalePercent per orb, the scale it is drawn at (each orb's own size, owner request 2026-12-08) */
	public boolean settle(List<SingleOrbOverlay> singles, Function<Orb, List<Dimension>> buttons,
						  ToIntFunction<Orb> below, ToIntFunction<Orb> scalePercent, int cw, int ch,
						  OrbShape shape, double gap, List<Rectangle> compass, List<Rectangle> controls,
						  SingleOrbDrag.Motion drag)
	{
		return settleFootprints(singles, buttons, below,
			o -> Footprint.orb(OrbPainter.scaleOf(scalePercent.applyAsInt(o))), cw, ch, shape, gap, compass, controls, drag);
	}

	/** @param footprint per orb, what it takes up: a round orb at its own size, or a bar (the Bars look) */
	private List<Rectangle> barsAvoid = emptyList();
	/** What bars (not orbs) also keep clear of in the next settles: the visible minimap. */
	public void barsAvoid(List<Rectangle> parts)
	{
		barsAvoid = parts;
	}

	/** What the orbs we place (not the player) keep clear of: the open side panel (owner, live 2026-12-12). */
	private List<Rectangle> autoAvoid = emptyList();
	public void autoAvoid(List<Rectangle> parts)
	{
		autoAvoid = parts == null ? Collections.<Rectangle>emptyList() : parts;
	}

	/** Edges a dragged bar also snaps to: the open side panel (owner, live 2026-12-12). */
	private List<Rectangle> snapTo = emptyList();
	public void snapTo(List<Rectangle> edges)
	{
		snapTo = edges == null ? Collections.<Rectangle>emptyList() : edges;
	}

	/**
	 * Owner, live 2026-12-12: a dragged bar within {@code within} pixels of another face (or a side panel edge) snaps
	 * flush beside it, and the matching edge lines up (tops, bottoms, sides). Each axis snaps on its own, nearest first.
	 */
	static Point snap(Point centre, Footprint f, List<Rectangle> targets, int within, int cw, int ch)
	{
		Rectangle d = f.face(centre);
		int bestX = within + 1;
		int bestY = within + 1;
		for (Rectangle t : targets)
		{
			int gapY = Math.max(0, Math.max(t.y - (d.y + d.height), d.y - (t.y + t.height)));
			int gapX = Math.max(0, Math.max(t.x - (d.x + d.width), d.x - (t.x + t.width)));
			if (gapY <= within)
			{
				for (int dx : new int[] {t.x + t.width - d.x, t.x - (d.x + d.width), t.x - d.x, t.x + t.width - (d.x + d.width)})
				{
					if (Math.abs(dx) < Math.abs(bestX))
					{
						bestX = dx;
					}
				}
			}
			if (gapX <= within)
			{
				for (int dy : new int[] {t.y + t.height - d.y, t.y - (d.y + d.height), t.y - d.y, t.y + t.height - (d.y + d.height)})
				{
					if (Math.abs(dy) < Math.abs(bestY))
					{
						bestY = dy;
					}
				}
			}
		}
		Point out = new Point(centre.x + (Math.abs(bestX) <= within ? bestX : 0), centre.y + (Math.abs(bestY) <= within ? bestY : 0));
		return SingleSpots.clamp(out, f, 0, cw, ch);
	}

	public boolean settleFootprints(List<SingleOrbOverlay> singles, Function<Orb, List<Dimension>> buttons,
									ToIntFunction<Orb> below, Function<Orb, Footprint> footprint, int cw, int ch,
									OrbShape shape, double gap, List<Rectangle> compass, List<Rectangle> controls,
									SingleOrbDrag.Motion drag)
	{
		moves.clear();
		Map<Orb, Footprint> feet = new EnumMap<>(Orb.class);
		for (SingleOrbOverlay s : singles)
		{
			Orb o = s.anchorOrb();
			feet.put(o, footprint.apply(o));
		}
		Orb dragged = drag == null ? null : drag.overlay.anchorOrb();
		Point pointer = drag == null ? null : SingleSpots.clamp(drag.centre,
			feet.containsKey(dragged) ? feet.get(dragged) : footprint.apply(dragged), below.applyAsInt(dragged), cw, ch);
		if (drag != null && drag.dropped)
		{
			forget(dragged);
			order.remove(dragged);
			order.add(dragged);
		}
		Map<Orb, Point> wantCentre = new EnumMap<>(Orb.class);
		Map<Orb, Point> nowCentre = new EnumMap<>(Orb.class);
		Map<Orb, Point> prefs = new EnumMap<>(Orb.class);
		java.util.Set<Orb> anchored = java.util.EnumSet.noneOf(Orb.class);
		boolean ready = true;
		long canvas = ((long) cw << 32) | (ch & 0xFFFFFFFFL);
		if (canvas != expectCanvas)
		{
			expect.clear();
			expectCanvas = canvas;
		}
		for (SingleOrbOverlay s : singles)
		{
			Orb o = s.anchorOrb();
			var f = feet.get(o);
			if (o == dragged && drag.dropped)
			{
				anchored.add(o);
				wantCentre.put(o, pointer);
				continue;
			}
			var pref = s.getPreferredLocation();
			if (pref == null)
			{
				ready = false;
				continue;
			}
			var m = mine.get(o);
			if (m == null || !m.equals(pref))
			{
				var w = want.get(o);
				if (m != null || (w != null && !w.equals(pref)))
				{
					// moved by the player (a drag) or by RuneLite (a reset): this ring gives way from now on
					order.remove(o);
					order.add(o);
				}
				want.put(o, new Point(pref));
				mine.remove(o);
				expect.remove(o);
				if (!pref.equals(stuck.get(o)))
				{
					stuck.remove(o);
					stuckAt.remove(o);
				}
			}
			var saved = s.savedLocation(cw, ch);
			if (saved != null)
			{
				int x = f.clampBoxX(saved.x, cw);
				int y = f.clampBoxY(saved.y, ch, below.applyAsInt(o));
				anchored.add(o);
				wantCentre.put(o, new Point(x + f.centreX, y + f.centreY));
				continue;
			}
			var r = s.rendered();
			if (r == null || !r[0].equals(pref))
			{
				// not drawn at this location yet: its canvas spot is not known
				ready = false;
				continue;
			}
			if (pref.equals(stuck.get(o)))
			{
				var at = stuckAt.get(o);
				if (at == null)
				{
					stuckAt.put(o, new Point(r[1]));
				}
				else if (!at.equals(r[1]))
				{
					stuck.remove(o);
					stuckAt.remove(o);
				}
			}
			var w = want.get(o);
			var e = expect.get(o);
			if (e != null && m != null && m.equals(pref) && !e.equals(r[1]))
			{
				// our move did not land where it should: give the ring its own spot back and leave it there
				stuck.put(o, new Point(w));
				stuckAt.remove(o);
				mine.remove(o);
				expect.remove(o);
				s.setPreferredLocation(new Point(w));
				moves.put(o, new Point(r[1].x + w.x - pref.x + f.centreX, r[1].y + w.y - pref.y + f.centreY));
				ready = false;
				continue;
			}
			prefs.put(o, pref);
			nowCentre.put(o, new Point(r[1].x + f.centreX, r[1].y + f.centreY));
			wantCentre.put(o, new Point(r[1].x + (w.x - pref.x) + f.centreX, r[1].y + (w.y - pref.y) + f.centreY));
		}
		if (drag != null && pointer != null)
		{
			Footprint df = feet.containsKey(dragged) ? feet.get(dragged) : footprint.apply(dragged);
			if (df.bar())
			{
				List<Rectangle> targets = new ArrayList<>(snapTo);
				for (Map.Entry<Orb, Point> e : wantCentre.entrySet())
				{
					if (e.getKey() != dragged && feet.containsKey(e.getKey()))
					{
						targets.add(feet.get(e.getKey()).face(e.getValue()));
					}
				}
				pointer = snap(pointer, df, targets, Math.max(6, 3 * df.clear), cw, ch);
				if (drag.dropped)
				{
					wantCentre.put(dragged, pointer);
				}
			}
		}
		if ((!ready && drag == null) || wantCentre.isEmpty())
		{
			return !moves.isEmpty();
		}
		Map<Orb, List<Dimension>> sizes = new EnumMap<>(Orb.class);
		Map<Orb, Integer> strips = new EnumMap<>(Orb.class);
		for (Orb o : wantCentre.keySet())
		{
			sizes.put(o, buttons.apply(o));
			strips.put(o, below.applyAsInt(o));
		}
		List<Object> key = Arrays.asList(new ArrayList<>(order), new EnumMap<>(stuck), wantCentre, sizes, strips,
			feet, cw, ch, shape, gap, compass, controls, barsAvoid, java.util.EnumSet.copyOf(anchored.isEmpty()
				? java.util.EnumSet.noneOf(Orb.class) : anchored), autoAvoid);
		Map<Orb, Point> settled;
		if (key.equals(lastKey))
		{
			settled = lastResult;
		}
		else
		{
			// a ring whose move did not take keeps its spot: placed first, then the ones the player placed (owner, live
			// 2026-12-12: never moved to make room for another), then ours, which make room round them
			List<Orb> first = new ArrayList<>();
			for (Orb o : order)
			{
				if (stuck.containsKey(o))
					first.add(o);
			}
			for (Orb o : order)
			{
				if (!stuck.containsKey(o))
				{
					first.add(o);
				}
			}
			// the latest drop gives way to everything (it settles beside what it was dropped on)
			settled = SingleSpots.settleFootprints(first, wantCentre, sizes, feet, strips, cw, ch, shape, gap, compass,
				controls, barsAvoid, anchored, autoAvoid);
			lastKey = key;
			lastResult = settled;
		}
		for (SingleOrbOverlay s : singles)
		{
			Orb o = s.anchorOrb();
			var f = feet.get(o);
			var at = settled.get(o);
			if (anchored.contains(o) && at != null)
			{
				moves.put(o, at);
				continue;
			}
			var now = nowCentre.get(o);
			var pref = prefs.get(o);
			if (at == null || now == null)
				continue;
			if (stuck.containsKey(o))
				at = wantCentre.get(o);
			var next = new Point(pref.x + at.x - now.x, pref.y + at.y - now.y);
			if (at.equals(wantCentre.get(o)))
			{
				mine.remove(o);
				expect.remove(o);
			}
			else
			{
				mine.put(o, next);
				expect.put(o, new Point(at.x - f.centreX, at.y - f.centreY));
			}
			if (!next.equals(pref))
			{
				s.setPreferredLocation(next);
				moves.put(o, at);
			}
		}
		if (drag != null && !drag.dropped)
		{
			moves.put(dragged, pointer);
		}
		return !moves.isEmpty();
	}
}
