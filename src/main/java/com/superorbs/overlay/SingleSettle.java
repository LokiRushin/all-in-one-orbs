package com.superorbs.overlay;

import com.superorbs.*;
import com.superorbs.model.Orb;
import com.superorbs.render.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import static com.superorbs.model.Orb.*;
import static java.lang.Math.*;
import static java.util.Collections.*;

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
		unstick(o);
	}

	private void unstick(Orb o)
	{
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
		placed = null;
	}

	/** The same memory once more, for the other set of places to go on from. */
	public SingleSettle copy()
	{
		var c = new SingleSettle();
		c.want.putAll(want);
		c.mine.putAll(mine);
		c.expect.putAll(expect);
		c.stuck.putAll(stuck);
		c.stuckAt.putAll(stuckAt);
		c.corrected.putAll(corrected);
		c.order.clear();
		c.order.addAll(order);
		c.expectCanvas = expectCanvas;
		c.rescue = rescue;
		c.joined = joined;
		return c;
	}

	/** In use again: the spots loaded meanwhile were the other set's, nothing of this one changed. */
	public void resume()
	{
		joined = com.superorbs.layout.CanvasPlacement.loads;
	}

	/** Who gives way last (for tests and the log). */
	public List<Orb> order()
	{
		return new ArrayList<>(order);
	}

	/** @param footprint per orb, what it takes up: a round orb at its own size, or a bar (the Bars look) */
	private List<Rectangle> barsAvoid = emptyList();
	private List<Rectangle> placedAvoid = emptyList();
	/** What bars (not orbs) also keep clear of in the next settles: the minimap, for one the player placed only while it is shown. */
	public void barsAvoid(List<Rectangle> parts, List<Rectangle> shown)
	{
		barsAvoid = parts;
		placedAvoid = shown;
	}

	/** What the orbs we place (not the player) keep clear of: the open side panel (owner, live 2026-12-12). */
	private List<Rectangle> autoAvoid = emptyList();
	/** The inventory's place, open or closed, or Classic's side menu: none of their faces lies on it. */
	private Rectangle menu;
	public void autoAvoid(List<Rectangle> parts, Rectangle menu)
	{
		this.menu = menu;
		autoAvoid = parts == null ? Collections.<Rectangle>emptyList() : parts;
	}

	/**
	 * These orbs of this layout are missing: look for a free spot on the whole canvas (for one the player placed only if
	 * it is one of them), and correct a move that did not land. Null = all are in place.
	 */
	private Set<Orb> rescue;
	private final Map<Orb, Integer> corrected = new EnumMap<>(Orb.class);
	public void rescue(Set<Orb> missing)
	{
		if (missing != null && rescue != null)
			missing.addAll(rescue); // a second search: the ones found first keep their right to any spot
		rescue = missing;
		corrected.clear();
		stuck.clear();
		stuckAt.clear();
	}

	/** Edges a dragged bar also snaps to: the open side panel (owner, live 2026-12-12). */
	private List<Rectangle> snapTo = emptyList();
	public void snapTo(List<Rectangle> edges)
	{
		snapTo = edges == null ? Collections.<Rectangle>emptyList() : edges;
	}

	/** How far a drop snaps, in on-screen pixels (owner, live 2026-12-12: about 12 at any stretched scaling). */
	public static final int SNAP_ON_SCREEN = 12;
	/** {@link #SNAP_ON_SCREEN} in game pixels for the current stretched scaling. */
	private int snapX = SNAP_ON_SCREEN;
	private int snapY = SNAP_ON_SCREEN;
	/** On-screen pixels per game pixel: 1 unstretched, 1.5 at RuneLite's "Resizable scaling" 50 %. */
	public void screenScale(double screenPerGame)
	{
		screenScale(screenPerGame, screenPerGame);
	}

	public void screenScale(double x, double y)
	{
		snapX = snapping ? (int) (SNAP_ON_SCREEN / (x > 0 ? x : 1)) : 0;
		snapY = snapping ? (int) (SNAP_ON_SCREEN / (y > 0 ? y : 1)) : 0;
	}

	/** "Snap when dragging" (owner 2026-12-15): off = a drop stays where it was let go (reach 0; still kept on the canvas). */
	private boolean snapping = true;
	public void snapping(boolean on)
	{
		snapping = on;
	}

	/**
	 * Owner 2026-12-13: the dropped minimap block snaps as a dragged face does ({@link #snap}): flush to a canvas edge
	 * within reach (edges win), else flush beside or lined up with a face within reach, at 0 px.
	 *
	 * @param box the visible block where it was dropped
	 * @param faces this plugin's faces shown now
	 * @return the box's new top-left (kept on the canvas)
	 */
	public Point snapBox(Rectangle box, List<Rectangle> faces, int cw, int ch)
	{
		var f = Footprint.box(box.width, box.height);
		var centre = new Point(box.x + f.centreX, box.y + f.centreY);
		var c = snap(centre, f, faces, snapX, snapY, cw, ch);
		return new Point(c.x - f.centreX, c.y - f.centreY);
	}

	// Automatic neighbours can make room. Only manually placed faces constrain a resize.
	private Set<Orb> placedFaces = emptySet();
	/** Snap only the moving end, keeping the other end fixed even at the canvas boundary. */
	int resizeSpan(Orb orb, Rectangle face, Map<Orb, Rectangle> faces, boolean horizontal,
				   boolean start, int requested, int extent, SuperOrbsConfig lengthwise)
	{
		int low = horizontal ? face.x : face.y;
		int fixed = start ? low + (horizontal ? face.width : face.height) : low;
		int available = start ? fixed : extent - fixed;
		int reach = horizontal ? snapX : snapY;
		List<Rectangle> targets = new ArrayList<>(snapTo);
		// lengthwise (then with the settings) it also takes the length of another bar, or a side of the inventory, wherever that is
		List<Integer> spans = new ArrayList<>();
		snapTo.forEach(r -> Collections.addAll(spans, r.width, r.height));
		for (Map.Entry<Orb, Rectangle> entry : faces.entrySet())
		{
			if (entry.getKey() == orb || !placedFaces.contains(entry.getKey()))
				continue;
			targets.add(entry.getValue());
			int length = lengthwise == null ? 0 : (int) round(BarSizes.length(lengthwise, entry.getKey()) * BarSizes.scale(lengthwise));
			if (length == entry.getValue().width || length == entry.getValue().height)
				spans.add(length); // no orb, nor a bar beside the inventory, which has another length there
		}
		int result = requested;
		int best = reach + 1;
		int limit = available;
		for (Rectangle r : targets)
		{
			int gap = horizontal ? max(r.y - face.y - face.height, face.y - r.y - r.height)
								 : max(r.x - face.x - face.width, face.x - r.x - r.width);
			if (gap > (horizontal ? snapY : snapX))
				continue;
			int near = horizontal ? r.x : r.y;
			int far = near + (horizontal ? r.width : r.height);
			// Stop before an overlapping neighbour would force the whole face to move.
			int clearance = start ? fixed - far : near - fixed;
			if (gap < 0 && clearance >= (horizontal ? face.width : face.height))
				limit = min(limit, clearance);
			for (int edge : new int[] {near, far})
			{
				int span = start ? fixed - edge : edge - fixed;
				int distance = abs(span - requested);
				if (span > 0 && span <= available && distance < best)
				{
					best = distance;
					result = span;
				}
			}
		}
		for (int span : spans)
		{
			int distance = abs(span - requested);
			if (lengthwise != null && span <= available && distance <= reach * 5 / 12 && distance < best)
			{
				best = distance;
				result = span;
			}
		}
		return requested >= available - reach ? limit : min(limit, result);
	}

	/**
	 * Owner, live 2026-12-12: a dragged bar or map control within {@code within} pixels of another face (or a side
	 * panel edge) snaps flush beside it, and matching edges line up (tops, bottoms, sides).
	 * <ul>
	 * <li>A canvas edge wins ("doesn't go down all the way to the bottom"): a face past or within reach of a canvas
	 * edge goes flush to it on that axis; the faces only decide the other axis. Only a drop already lined up exactly
	 * with a near face on that axis stays lined up.</li>
	 * <li>Both axes are picked together ("not flush in the pocket"): a spot that overlaps no face comes first, then
	 * the one touching the most faces, then the most lined-up edges, then the shortest move. So a drop near the
	 * corner between two faces lands flush against both.</li>
	 * </ul>
	 */
	static Point snap(Point centre, Footprint f, List<Rectangle> targets, int withinX, int withinY, int cw, int ch)
	{
		var c = SingleSpots.clamp(centre, f, 0, cw, ch, true);
		var d = f.face(c);
		int far = 1 << 20;
		int left = cw <= 0 ? -far : f.clampFaceX(-far, cw, true) - d.x;
		int right = cw <= 0 ? far : f.clampFaceX(far, cw, true) - d.x;
		int top = ch <= 0 ? -far : f.clampFaceY(-far, ch, 0, true) - d.y;
		int bottom = ch <= 0 ? far : f.clampFaceY(far, ch, 0, true) - d.y;
		List<Integer> fx = new ArrayList<>();
		List<Integer> fy = new ArrayList<>();
		for (Rectangle t : targets)
		{
			int gapY = max(0, max(t.y - (d.y + d.height), d.y - (t.y + t.height)));
			int gapX = max(0, max(t.x - (d.x + d.width), d.x - (t.x + t.width)));
			if (gapY <= withinY)
				offer(fx, d.x, d.width, t.x, t.width, withinX, left, right);
			if (gapX <= withinX)
				offer(fy, d.y, d.height, t.y, t.height, withinY, top, bottom);
		}
		var xs = axis(left, right, withinX, fx);
		var ys = axis(top, bottom, withinY, fy);
		int bx = xs.get(0);
		int by = ys.get(0);
		long best = Long.MIN_VALUE;
		for (int dx : xs)
		{
			for (int dy : ys)
			{
				long score = score(new Rectangle(d.x + dx, d.y + dy, d.width, d.height), targets, withinX, withinY) - abs(dx) - abs(dy);
				if (score > best)
				{
					best = score;
					bx = dx;
					by = dy;
				}
			}
		}
		return new Point(c.x + bx, c.y + by);
	}

	/** The moves within reach on one axis that put the face flush beside the target or line up one of their edges. */
	private static void offer(List<Integer> out, int at, int size, int target, int targetSize, int within, int low, int high)
	{
		for (int move : new int[] {target + targetSize - at, target - at - size, target - at, target + targetSize - at - size})
		{
			if (abs(move) <= within && move >= low && move <= high)
				out.add(move);
		}
	}

	/**
	 * The moves tried on one axis: the canvas edge alone when it is within reach, unless the drop already lines up
	 * exactly with a near face on this axis (it stays lined up); otherwise staying put and every face snap.
	 */
	private static List<Integer> axis(int low, int high, int within, List<Integer> faces)
	{
		List<Integer> out = new ArrayList<>();
		if ((-low <= within || high <= within) && !faces.contains(0))
		{
			out.add(-low <= high ? low : high);
			return out;
		}
		out.add(0);
		out.addAll(faces);
		return out;
	}

	/** Overlapping no face first, then faces touched, then edges lined up with near faces (each worth more than any move). */
	private static long score(Rectangle r, List<Rectangle> targets, int withinX, int withinY)
	{
		int overlaps = 0;
		int touches = 0;
		int lined = 0;
		for (Rectangle t : targets)
		{
			int ox = min(r.x + r.width, t.x + t.width) - max(r.x, t.x);
			int oy = min(r.y + r.height, t.y + t.height) - max(r.y, t.y);
			if (ox > 0 && oy > 0)
			{
				overlaps++;
				continue;
			}
			if ((ox == 0 && oy > 0) || (oy == 0 && ox > 0))
				touches++;
			if (ox >= -withinX && oy >= -withinY)
			{
				lined += (r.x == t.x ? 1 : 0) + (r.x + r.width == t.x + t.width ? 1 : 0) + (r.y == t.y ? 1 : 0) + (r.y + r.height == t.y + t.height ? 1 : 0);
			}
		}
		long step = 4L * max(withinX, withinY) + 1;
		return ((-overlaps * 64L + touches) * 64L + lined) * step;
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
		var pointer = drag == null ? null : SingleSpots.clamp(drag.centre, feet.containsKey(dragged) ? feet.get(dragged) : footprint.apply(dragged), below.applyAsInt(dragged), cw, ch, true);
		Orb lastDropped = drag != null && drag.dropped ? dragged : null;
		if (lastDropped != null)
			forget(lastDropped);
		Map<Orb, Point> wantCentre = new EnumMap<>(Orb.class);
		Map<Orb, Point> nowCentre = new EnumMap<>(Orb.class);
		Map<Orb, Point> prefs = new EnumMap<>(Orb.class);
		Set<Orb> anchored = EnumSet.noneOf(Orb.class);
		Set<Orb> legacyBars = EnumSet.noneOf(Orb.class);
		Set<Orb> beside = EnumSet.noneOf(Orb.class); // flush to the inventory: the others make room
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
			if (o == lastDropped)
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
					unstick(o);
			}
			var saved = s.savedLocation(cw, ch);
			if (saved != null)
			{
				if (s.beside())
					beside.add(o);
				if (f.bar() && s.hasLegacyDrag())
					legacyBars.add(o);
				int x = f.clampFaceX(saved.x, cw, true);
				int y = f.clampFaceY(saved.y, ch, below.applyAsInt(o), true);
				anchored.add(o);
				wantCentre.put(o, new Point(x + f.faceWidth / 2, y + f.faceHeight / 2));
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
				var at = stuckAt.putIfAbsent(o, new Point(r[1]));
				if (at != null && !at.equals(r[1]))
					unstick(o);
			}
			var w = want.get(o);
			var e = expect.get(o);
			if (e != null && m != null && m.equals(pref) && !e.equals(r[1]))
			{
				if (rescue != null && corrected.merge(o, 1, Integer::sum) <= 30)
				{
					// its own spot lay past the canvas edge, so RuneLite's clamp was counted into the move: take it out (a clamped spot shows only part of it)
					var next = new Point(pref.x + e.x - r[1].x, pref.y + e.y - r[1].y);
					mine.put(o, next);
					s.setPreferredLocation(next);
					moves.put(o, new Point(e.x + f.faceWidth / 2, e.y + f.faceHeight / 2));
					ready = false;
					continue;
				}
				// our move did not land where it should: give the ring its own spot back and leave it there
				stuck.put(o, new Point(w));
				stuckAt.remove(o);
				mine.remove(o);
				expect.remove(o);
				s.setPreferredLocation(new Point(w));
				moves.put(o, new Point(r[1].x + w.x - pref.x + f.faceWidth / 2, r[1].y + w.y - pref.y + f.faceHeight / 2));
				ready = false;
				continue;
			}
			prefs.put(o, pref);
			nowCentre.put(o, new Point(r[1].x + f.faceWidth / 2, r[1].y + f.faceHeight / 2));
			wantCentre.put(o, new Point(r[1].x + (w.x - pref.x) + f.faceWidth / 2, r[1].y + (w.y - pref.y) + f.faceHeight / 2));
		}
		if ((!ready && drag == null) || wantCentre.isEmpty())
			return !moves.isEmpty();
		placedFaces = anchored;
		fitLegacyColumn(wantCentre, feet, legacyBars, ch);
		Map<Orb, List<Dimension>> sizes = new EnumMap<>(Orb.class);
		Map<Orb, Integer> strips = new EnumMap<>(Orb.class);
		for (Orb o : wantCentre.keySet())
		{
			sizes.put(o, buttons.apply(o));
			strips.put(o, below.applyAsInt(o));
		}
		List<Object> key = Arrays.asList(new ArrayList<>(order), new EnumMap<>(stuck), wantCentre, sizes, strips,
										 feet, cw, ch, shape, gap, compass, controls, barsAvoid, placedAvoid, EnumSet.copyOf(anchored.isEmpty() ? EnumSet.noneOf(Orb.class) : anchored), autoAvoid, rescue, legacyBars, lastDropped, snapTo, snapX, snapY, menu);
		Map<Orb, Point> settled;
		if (key.equals(lastKey))
		{
			settled = lastResult;
		}
		else
		{
			// a ring whose move did not take keeps its spot: placed first, then the ones the player placed (owner, live
			// 2026-12-12: never moved to make room for another), then ours, which make room round them
			// the latest drop gives way to everything (it settles beside what it was dropped on)
			List<Orb> first = new ArrayList<>(order);
			first.sort(Comparator.comparingInt(o -> beside.contains(o) ? -1 : stuck.containsKey(o) ? 0 : o == lastDropped ? 3 : anchored.contains(o) ? 1 : 2));
			settled = SingleSpots.settleFootprints(first, wantCentre, sizes, feet, strips, cw, ch, shape, gap, compass,
												   controls, barsAvoid, placedAvoid, anchored, autoAvoid, menu, rescue, legacyBars, lastDropped,
												   rings -> snapDragged(dragged, pointer, feet.get(dragged), rings, cw, ch));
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
				expect.put(o, new Point(at.x - f.faceWidth / 2, at.y - f.faceHeight / 2));
			}
			if (!next.equals(pref))
			{
				s.setPreferredLocation(next);
				moves.put(o, at);
			}
		}
		if (drag != null && !drag.dropped)
		{
			List<Rectangle> visible = new ArrayList<>();
			for (Map.Entry<Orb, Point> entry : settled.entrySet())
			{
				if (entry.getKey() != dragged)
					visible.add(feet.get(entry.getKey()).face(entry.getValue()));
			}
			moves.put(dragged, snapDragged(dragged, pointer, feet.get(dragged), visible, cw, ch));
		}
		return !moves.isEmpty();
	}

	/**
	 * Old drags saved the painted box. On a shorter canvas the centre-anchored HP bar can run a few
	 * pixels into bottom-anchored prayer. Reserve that space before the nearest-free search would
	 * push prayer a whole column sideways. Leave larger conflicts and fresh drops to normal settling.
	 */
	private static void fitLegacyColumn(Map<Orb, Point> centres, Map<Orb, Footprint> feet,
										Set<Orb> legacy, int height)
	{
		if (!legacy.contains(HP) || !legacy.contains(PRAYER))
			return;
		var top = feet.get(HP);
		var hp = top.face(centres.get(HP));
		var prayer = feet.get(PRAYER).face(centres.get(PRAYER));
		int overlap = hp.y + hp.height - prayer.y;
		if (hp.x != prayer.x || hp.width != prayer.width || prayer.y + prayer.height != height || overlap < 0 || overlap > top.inset().y || hp.y < overlap)
		{
			return;
		}
		// An odd legacy button was centred one pixel to the right of its face.
		if (legacy.contains(SPEC))
		{
			var spec = feet.get(SPEC).face(centres.get(SPEC));
			if (spec.x == hp.x + hp.width + 1 && spec.y + spec.height == hp.y && hp.width % 2 == 1)
			{
				centres.get(HP).translate(1, 0);
				centres.get(PRAYER).translate(1, 0);
			}
		}
		centres.get(HP).translate(0, -overlap);
	}

	private int joined = -1;
	private Orb placed;
	/** The player just dropped or resized this face: its new spot is saved. */
	public void placed(Orb o)
	{
		placed = o;
	}

	/**
	 * Owner live 2026-12-13: his window came back 6 pixels shorter and the prayer bar jumped a column left of the HP
	 * bar it was placed under. Each saved spot hangs on the canvas edge (or centre) nearest to its own middle, so HP
	 * hung on the centre and prayer on the bottom: flush on the canvas they were placed on, into each other on a
	 * shorter one (where only a sideways spot is free at the edge) and apart on a taller one.
	 *
	 * <p>Faces placed flush stay together: when a face hanging on the centre along an axis lies flush against one
	 * hanging on an edge, it is hung on that edge too, with every centre-hung face touching it (his compass, spec
	 * and run bars against HP), each keeping its spot. Only where the player put them flush: a face just dropped or
	 * resized, on this canvas; saved spots of a loaded profile, on a canvas size RuneLite's saved spot of either face
	 * shows it was saved on. Faces that merely touch at some size in passing are left alone.
	 */
	public void join(List<SingleOrbOverlay> singles, Function<Orb, Footprint> feet, int cw, int ch)
	{
		Orb now = placed;
		placed = null;
		boolean loaded = joined != com.superorbs.layout.CanvasPlacement.loads;
		joined = com.superorbs.layout.CanvasPlacement.loads;
		if (now == null && !loaded)
			return;
		List<SingleOrbOverlay> tied = new ArrayList<>(singles);
		tied.removeIf(s -> s.anchorOrb() != now || !onInventory(s, singles, feet, cw, ch));
		for (int i = 0; i < tied.size(); i++)
		{
			var a = tied.get(i);
			for (boolean v : new boolean[] {false, true})
			{
				if (edge(a, feet, v) != 2)
					a.reanchor(v, 2, cw, ch);
			}
			// with those that stood flush on it before; one at the top or the left stays there
			for (SingleOrbOverlay s : singles)
			{
				if (!tied.contains(s) && edge(s, feet, true) > 0 && edge(s, feet, false) > 0 && flush(face(a, feet, cw, ch), face(s, feet, cw, ch)))
					tied.add(s);
			}
		}
		for (int axis = 0; axis < 2; axis++)
		{
			boolean v = axis == 1;
			for (SingleOrbOverlay b : singles)
			{
				int edge = edge(b, feet, v);
				if (edge != 0 && edge != 2)
					continue;
				for (SingleOrbOverlay f : singles)
				{
					if (edge(f, feet, v) != 1)
						continue;
					if ((b.anchorOrb() == now || f.anchorOrb() == now) && joins(b, f, feet, cw, ch, v))
					{
						hang(singles, feet, f, v, edge, cw, ch);
						continue;
					}
					for (int s = 300; loaded && s < 4400; s++)
					{
						int w = v ? cw : s;
						int h = v ? s : ch;
						if ((f.savedAt(s, v) || b.savedAt(s, v)) && joins(b, f, feet, w, h, v))
						{
							hang(singles, feet, f, v, edge, w, h);
							break;
						}
					}
				}
			}
		}
	}

	/** Flush on the open inventory or on a bar kept beside it, or on a face that is and hangs where the inventory does: bottom right. */
	private boolean onInventory(SingleOrbOverlay dropped, List<SingleOrbOverlay> singles, Function<Orb, Footprint> feet, int cw, int ch)
	{
		if (edge(dropped, feet, true) < 0)
			return false;
		List<SingleOrbOverlay> group = new ArrayList<>(List.of(dropped));
		for (int i = 0; i < group.size(); i++)
		{
			var a = face(group.get(i), feet, cw, ch);
			if (snapTo.stream().anyMatch(r -> flush(a, r)) || singles.stream().anyMatch(s -> s.beside() && flush(a, face(s, feet, cw, ch))))
				return true;
			for (SingleOrbOverlay s : singles)
			{
				if (group.contains(s) || edge(s, feet, true) != 2 || edge(s, feet, false) != 2)
					continue;
				if (flush(a, face(s, feet, cw, ch)))
					group.add(s);
			}
		}
		return false;
	}

	/** {@link SingleOrbOverlay#dragEdge} of a face that snaps flush (a bar or a map control); -1 for a ring. */
	private static int edge(SingleOrbOverlay s, Function<Orb, Footprint> feet, boolean v)
	{
		Orb o = s.anchorOrb();
		return feet.apply(o).bar() || o.isMapControl() ? s.dragEdge(v) : -1;
	}

	private static Rectangle face(SingleOrbOverlay s, Function<Orb, Footprint> feet, int w, int h)
	{
		var at = s.savedLocation(w, h);
		var f = feet.apply(s.anchorOrb());
		// kept on the canvas as it is drawn (his run bar, made longer since, is saved 5 pixels past the right edge)
		return f.faceAt(f.clampFaceX(at.x, w, true), f.clampFaceY(at.y, h, 0, true));
	}

	// Touching bars also share the other anchor when both edges of their row or column match.
	private static boolean joins(SingleOrbOverlay b, SingleOrbOverlay f, Function<Orb, Footprint> feet, int w, int h, boolean v)
	{
		var a = face(b, feet, w, h);
		var r = face(f, feet, w, h);
		return flush(a, r, v) || (feet.apply(b.anchorOrb()).bar() && feet.apply(f.anchorOrb()).bar() && flush(a, r, !v) && (v ? a.y == r.y && a.height == r.height : a.x == r.x && a.width == r.width));
	}

	private static boolean flush(Rectangle a, Rectangle b)
	{
		return flush(a, b, true) || flush(a, b, false);
	}

	/** Edge to edge along the axis, side by side for at least a pixel across it. */
	private static boolean flush(Rectangle a, Rectangle b, boolean v)
	{
		return v ? (a.y + a.height == b.y || b.y + b.height == a.y) && min(a.x + a.width, b.x + b.width) > max(a.x, b.x)
				 : (a.x + a.width == b.x || b.x + b.width == a.x) && min(a.y + a.height, b.y + b.height) > max(a.y, b.y);
	}

	private static void hang(List<SingleOrbOverlay> singles, Function<Orb, Footprint> feet, SingleOrbOverlay first,
							 boolean v, int edge, int w, int h)
	{
		List<SingleOrbOverlay> group = new ArrayList<>(List.of(first));
		for (int i = 0; i < group.size(); i++)
		{
			var a = face(group.get(i), feet, w, h);
			for (SingleOrbOverlay s : singles)
			{
				if (group.contains(s) || edge(s, feet, v) != 1)
					continue;
				var r = face(s, feet, w, h);
				if (flush(a, r, true) || flush(a, r, false))
					group.add(s);
			}
		}
		for (SingleOrbOverlay s : group)
			s.reanchor(v, edge, w, h);
	}

	private Point snapDragged(Orb orb, Point pointer, Footprint f, List<Rectangle> faces, int cw, int ch)
	{
		if (f == null || (!f.bar() && !orb.isMapControl()))
			return pointer;
		List<Rectangle> targets = new ArrayList<>(snapTo);
		targets.addAll(faces);
		return snap(pointer, f, targets, snapX, snapY, cw, ch);
	}
}
