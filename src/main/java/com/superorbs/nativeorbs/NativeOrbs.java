package com.superorbs.nativeorbs;

import com.superorbs.Failsafe;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.widgets.Widget;

/**
 * Keeps the game's own orbs invisible (opacity 255, never hidden) and clickable exactly under the rings.
 *
 * <p>The click area is the native orb box, not the ring: the box is moved so the orb circle (its button) is centred
 * on the ring centre. Box and button are never resized (growing them made clicks stop working in an early live
 * test). Outside the fixed minimap container the box's ancestors are first grown to the canvas ({@link WidgetBoundsExpander}), otherwise
 * the moved box would be clipped and unclickable.
 *
 * <p>Keep the verified layout until the game or our placement changes. Restore before layout scripts.
 */
public class NativeOrbs
{
	private final Client client;
	private final WidgetBoundsExpander expander;
	private final MapOrbWidgets mapOrbs;
	private final Map<Widget, Integer> originalOpacity = new IdentityHashMap<>();
	private final Map<Widget, Boolean> originalNoClickThrough = new IdentityHashMap<>();
	private final Map<Widget, Boolean> layoutClickThrough = new IdentityHashMap<>();
	/** "Stop clicks passing through the orbs": on = the orb boxes block clicks, off = they keep the game's own flag. */
	private boolean blockClicks = true;
	private OrbShape shape = OrbShape.CIRCLE;
	/**
	 * Bars (owner 2026-12-12, "keep the entire prayer bar clickable"): the pointer's spot on each hovered bar, from the
	 * plugin's hover pass. The game's button follows it inside the bar, so the whole bar clicks; without one the button
	 * sits in the middle.
	 */
	private volatile Map<Orb, Point> pointerSpots = java.util.Collections.emptyMap();

	public void setBlockClicks(boolean on)
	{
		blockClicks = on;
	}

	private boolean freeSingles;

	public void setFreeSingles(boolean freeSingles)
	{
		this.freeSingles = freeSingles;
	}

	public void setShape(OrbShape shape)
	{
		this.shape = shape;
	}
	/** boxes this class made invisible / moved, per orb, so restore can undo exactly those */
	private final Map<Orb, Map<Widget, Boolean>> moved = new EnumMap<>(Orb.class);
	private final Map<Orb, Point> homes = new EnumMap<>(Orb.class);
	/** last sighting per native orb box (both minimap groups can be loaded) */
	private final Map<Widget, Point> pendingHomes = new IdentityHashMap<>();
	private boolean sightedThisCall;
	private boolean confirmHome;
	/** orbs the last {@link #apply} could not put under their ring (fixed mode): their game orb was given back */
	private final Set<Orb> unreachable = EnumSet.noneOf(Orb.class);
	/** Compass collisions are retried with the next frame's layout, without the placement-failure hold. */
	private final Set<Orb> compassCollisions = EnumSet.noneOf(Orb.class);
	/** the detached minimap block, laid out in the same cycle (null = none) */
	private DetachedMinimap block;

	public NativeOrbs(Client client)
	{
		this(client, null);
	}

	public NativeOrbs(Client client, net.runelite.client.game.SpriteManager sprites)
	{
		this.client = client;
		this.expander = new WidgetBoundsExpander(client);
		this.mapOrbs = new MapOrbWidgets(client, expander, sprites);
	}

	/**
	 * The detached minimap shares this cycle: it is put back with the orbs' layout and moved after the orb homes are
	 * read (so rings never follow it) and before the orbs are placed (so they are placed against the moved block).
	 */
	public void setDetachedMinimap(DetachedMinimap block)
	{
		this.block = block;
	}

	/** Orbs the last {@link #apply} gave back because their ring could not be reached (fixed mode). */
	public Set<Orb> unreachable()
	{
		return unreachable;
	}

	public boolean collidedWithCompass(Orb orb)
	{
		return compassCollisions.contains(orb);
	}

	/**
	 * Fixed mode: can this orb's box sit with its circle exactly on the game's own spot, inside the minimap container?
	 * Pure geometry (box size, circle offset, parent), the same test {@link #apply} makes for a ring placed there; false
	 * when the spot or the widgets are unknown.
	 */
	public boolean fitsAtHome(Orb o)
	{
		if (o.isMapControl())
		{
			return mapOrbs.home(o) != null;
		}
		Point home = homes.get(o);
		Widget[][] pairs = pairs(o);
		if (home == null || pairs.length == 0)
		{
			return false;
		}
		for (Widget[] pair : pairs)
		{
			Widget box = pair[0];
			Rectangle pb = WidgetGeometry.bounds(box.getParent());
			Rectangle bb = WidgetGeometry.bounds(box);
			Rectangle btn = WidgetGeometry.bounds(pair[1]);
			int[] grown = grownBoxes.get(box);
			int offX = grown != null ? grown[6] : btn.x - bb.x + btn.width / 2;
			int offY = grown != null ? grown[7] : btn.y - bb.y + btn.height / 2;
			int boxW = grown != null ? grown[4] : box.getWidth();
			int boxH = grown != null ? grown[5] : box.getHeight();
			int x = home.x - pb.x - offX;
			int y = home.y - pb.y - offY;
			if (x < 0 || y < 0 || x > box.getParent().getWidth() - boxW
				|| y > box.getParent().getHeight() - boxH)
			{
				return false;
			}
		}
		return true;
	}

	/** Game's own orb box size (measured live), with room for a different skin. */
	private static final int BOX_W = 57;
	private static final int BOX_H = 34;
	private static final int BOX_SLACK = 8;

	private static boolean inside(Widget child, Widget ancestor)
	{
		int depth = 0;
		for (Widget p = child == null ? null : child.getParent(); p != null && depth < 12; p = p.getParent(), depth++)
		{
			if (p == ancestor)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * The widgets of this orb are what we think they are (spec R2, "a layout we do not recognise"): the button is a
	 * descendant of the box, the box is about 57 x 34, the button lies inside it, and the number text is inside it.
	 *
	 * @return null when all is well, otherwise what is wrong (the caller leaves the game's orb alone)
	 */
	public String doubt(Orb o)
	{
		Widget[][] pairs = pairs(o);
		if (pairs.length == 0)
		{
			return null;
		}
		for (Widget[] pair : pairs)
		{
			Widget box = pair[0];
			Widget button = pair[1];
			if (!inside(button, box))
			{
				return "the button is not inside the box";
			}
			int[] grownFrom = grownBoxes.get(box);
			// a box we made face-sized counts at the game's size; one the game sized again counts as it is
			boolean ours = grownFrom != null && box.getWidth() == grownFrom[8] && box.getHeight() == grownFrom[9];
			int boxW = ours ? grownFrom[4] : box.getWidth();
			int boxH = ours ? grownFrom[5] : box.getHeight();
			if (Math.abs(boxW - BOX_W) > BOX_SLACK || Math.abs(boxH - BOX_H) > BOX_SLACK)
			{
				return "the box is " + boxW + " x " + boxH;
			}
			if (!WidgetGeometry.bounds(box).contains(WidgetGeometry.bounds(button)))
			{
				return "the button lies outside the box";
			}
			for (int id : OrbWidgets.text(o))
			{
				Widget t = client.getWidget(id);
				if (t != null && !t.isHidden() && !inside(t, box) && !inside(t, box.getParent()))
				{
					return "the number text is not part of the orb";
				}
			}
		}
		return null;
	}

	/** The game's own number for this orb when it is plain digits (what the orb shows), otherwise null. */
	public String gameText(Orb o)
	{
		for (int id : OrbWidgets.text(o))
		{
			Widget t = client.getWidget(id);
			if (t == null || t.isHidden())
			{
				continue;
			}
			String text = t.getText();
			if (isOrbNumber(text))
			{
				return text;
			}
		}
		return null;
	}

	private static boolean isOrbNumber(String text)
	{
		if (text == null || text.isEmpty() || text.length() > 5)
		{
			return false;
		}
		for (int i = 0; i < text.length(); i++)
		{
			char digit = text.charAt(i);
			if (digit < '0' || digit > '9')
			{
				return false;
			}
		}
		return true;
	}

	/** True while orbs are moved or the minimap block is detached: {@link #apply} must run to keep them in step. */
	public boolean isActive()
	{
		return !moved.isEmpty() || !mapOrbs.placed().isEmpty() || (block != null && block.isApplied());
	}

	/** Every orb that has a ring is enabled; every other orb goes back to the game's own place. */
	public void apply(Map<Orb, Rectangle> ringBounds)
	{
		apply(ringBounds, ringBounds.keySet());
	}

	/**
	 * @param ringBounds canvas rectangle of each drawn ring this frame
	 * @param enabled orbs the player has switched on; an enabled orb without a ring this frame (for example the spec
	 *                orb while it is hidden) stays invisible at its home place, a disabled one is restored
	 */
	public void apply(Map<Orb, Rectangle> ringBounds, Set<Orb> enabled)
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		beginLayout();
		applyPrepared(ringBounds, enabled);
	}

	private LayoutState layout = new LayoutState();
	private Object[] inputs;
	private Widget[][][] previousPairs;
	private Map<Orb, Rectangle> previousRings;
	private Map<Orb, Rectangle> previousFallbacks;
	private Set<Orb> previousEnabled;
	private final Map<Widget, Boolean> expandedBlocking = new IdentityHashMap<>();
	private volatile boolean invalidated;

	public void invalidateLayout()
	{
		invalidated = true;
	}

	private Object[] layoutInputs()
	{
		return new Object[] {client.isResized(), client.getCanvasWidth(), client.getCanvasHeight(), client.getRealDimensions(),
			client.getVarbitValue(net.runelite.api.gameval.VarbitID.RESIZABLE_STONE_ARRANGEMENT),
			client.getVarbitValue(net.runelite.api.gameval.VarbitID.MINIMAP_TOGGLE),
			freeSingles, shape, block == null ? null : block.layoutInputs()};
	}

	private boolean reusable()
	{
		if (inputs == null || invalidated || confirmHome || !java.util.Arrays.deepEquals(inputs, layoutInputs())
			|| !layout.intact() || !mapOrbs.intact())
		{
			return false;
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!java.util.Arrays.deepEquals(previousPairs[o.ordinal()], pairs(o)))
			{
				return false;
			}
		}
		return true;
	}

	private static Map<Orb, Rectangle> copyBounds(Map<Orb, Rectangle> bounds)
	{
		Map<Orb, Rectangle> copy = new EnumMap<>(Orb.class);
		bounds.forEach((orb, r) -> copy.put(orb, new Rectangle(r)));
		return copy;
	}

	/** Move the minimap before planning, keeping native homes separate from forced positions. */
	public void beginLayout()
	{
		beginLayout(() -> { });
	}

	public void beginLayout(Runnable applyVisibility)
	{
		Failsafe.force("apply");
		pairMemo = new Widget[Orb.values().length][][];
		if (reusable())
		{
			applyVisibility.run();
			sightedThisCall = false;
			unreachable.clear();
			compassCollisions.clear();
			planningGlobe.clear();
			planning = true;
			return;
		}
		invalidated = false;
		restoreLayout();
		applyVisibility.run();
		// Fable review O9: from here to endPass() the orb widgets are looked up once per orb
		pairMemo = new Widget[Orb.values().length][][];
		unreachable.clear();
		compassCollisions.clear();
		if (!sightedThisCall)
		{
			captureHomes(true);
		}
		sightedThisCall = false;
		expander.setMargin(block != null && block.followsRuneLite() ? 0 : WidgetBoundsExpander.MARGIN);
		layoutClickThrough.clear();
		// Capture the native layout before growing any container, which can move boxes and change their click flags.
		for (Orb o : Orb.STATUS_ORBS)
		{
			for (Widget[] pair : pairs(o))
			{
				Widget box = pair[0];
				boxHomes.put(box, WidgetGeometry.location(box));
				layoutClickThrough.put(box, box.getNoClickThrough());
			}
		}
		if (block != null)
		{
			block.apply();
		}
		mapOrbs.readHomes();
		planningGlobe.clear();
		planning = true;
	}

	public int mapSprite(Orb orb)
	{
		return mapOrbs.sprite(orb);
	}

	public boolean isMapButton(Orb orb, int id)
	{
		return mapOrbs.isButton(orb, id);
	}

	public int compassDiameter()
	{
		return mapOrbs.compassDiameter();
	}

	/**
	 * Fable review N1: the game's own boxes of these status orbs as the widgets are now, visible ones only. For an orb
	 * that stays the game's they are at home, and a ring that reaches one is given up by the check after placing.
	 */
	public java.util.List<Rectangle> gameBoxes(Set<Orb> orbs)
	{
		java.util.List<Rectangle> out = new java.util.ArrayList<>();
		for (Orb o : orbs)
		{
			if (o.isMapControl())
			{
				continue;
			}
			for (Widget[] pair : pairs(o))
			{
				if (!pair[0].isHidden())
				{
					Rectangle box = gameBoxBounds(pair[0], pair[1]);
					if (!box.isEmpty())
					{
						out.add(box);
					}
				}
			}
		}
		return out;
	}

	/**
	 * Fable review N1: like {@link #gameBoxes}, but each box where the game draws it at home, even while the widget is
	 * still under a ring (a faulted orb between its fault and the hand-back). Falls back to the box as it is now while the
	 * home is not known yet. Keeps the result steady when a fault comes and goes.
	 */
	public java.util.List<Rectangle> homeBoxes(Set<Orb> orbs)
	{
		java.util.List<Rectangle> out = new java.util.ArrayList<>();
		for (Orb o : orbs)
		{
			if (o.isMapControl())
			{
				continue;
			}
			Point home = homes.get(o);
			for (Widget[] pair : pairs(o))
			{
				if (pair[0].isHidden())
				{
					continue;
				}
				Rectangle box = gameBoxBounds(pair[0], pair[1]);
				if (box.isEmpty())
				{
					continue;
				}
				Rectangle circle = WidgetGeometry.bounds(pair[1]);
				if (home != null && circle.width > 0 && circle.height > 0)
				{
					box.translate(home.x - (circle.x + circle.width / 2), home.y - (circle.y + circle.height / 2));
				}
				out.add(box);
			}
		}
		return out;
	}

	public java.util.List<Rectangle> mapObstacles(GameParts.Part part, Set<Orb> replacing)
	{
		Set<Integer> excluded = mapOrbs.replacedIds(replacing);
		if (part != GameParts.Part.WORLD_MAP || !planning)
		{
			return GameParts.visibleBounds(client, part, excluded);
		}
		// Planning (between beginLayout and the placing): nothing moves the globe, so the group's default spot and the
		// dry run share one read of it.
		java.util.List<Rectangle> seen = planningGlobe.get(excluded);
		if (seen == null)
		{
			seen = java.util.Collections.unmodifiableList(GameParts.visibleBounds(client, part, excluded));
			planningGlobe.put(excluded, seen);
		}
		return seen;
	}

	/** True from {@link #beginLayout} until the orbs are placed: the map controls' widgets stay where they are. */
	private boolean planning;
	private final Map<Set<Integer>, java.util.List<Rectangle>> planningGlobe = new java.util.HashMap<>();

	/** The minimap's dark rim outside its round map area, in pixels. */
	static final int MINIMAP_RIM = 4;

	/**
	 * The game's round minimap (with its rim) as a few rectangles that together cover the circle and little else, for
	 * the rectangle tests of the default spots. Only the round map: the square widget's corners are left free, so the
	 * game's own orb spots beside the circle stay usable. Wherever it is now (moved with a detached block too).
	 *
	 * @param minimaps the round minimap widgets of the layouts ({@link GameParts#minimaps()}, no lookup here)
	 */
	public static java.util.List<Rectangle> minimapCover(java.util.List<Widget> minimaps)
	{
		java.util.List<Rectangle> out = java.util.Collections.emptyList();
		for (Widget w : minimaps)
		{
			if (w.isHidden())
			{
				continue;
			}
			Rectangle b = WidgetGeometry.bounds(w);
			if (b.isEmpty())
			{
				continue;
			}
			if (out.isEmpty())
			{
				out = new java.util.ArrayList<>();
			}
			out.addAll(circleCover(b.getCenterX(), b.getCenterY(), Math.min(b.width, b.height) / 2.0 + MINIMAP_RIM, 8));
		}
		return out;
	}

	/** n horizontal bands, each as wide as the circle's widest chord inside it: their union covers the circle. */
	static java.util.List<Rectangle> circleCover(double cx, double cy, double r, int n)
	{
		java.util.List<Rectangle> out = new java.util.ArrayList<>(n);
		double h = 2 * r / n;
		for (int i = 0; i < n; i++)
		{
			double y0 = cy - r + i * h;
			double y1 = y0 + h;
			double d = y0 <= cy && cy <= y1 ? 0 : Math.min(Math.abs(y0 - cy), Math.abs(y1 - cy));
			double half = Math.sqrt(Math.max(0, r * r - d * d));
			int x = (int) Math.floor(cx - half);
			int y = (int) Math.floor(y0);
			out.add(new Rectangle(x, y, (int) Math.ceil(cx + half) - x, (int) Math.ceil(y1) - y));
		}
		return out;
	}

	public java.util.List<Rectangle> nativeCompassBounds()
	{
		return mapObstacles(GameParts.Part.COMPASS, mapOrbs.placed());
	}

	/** A status box can move within its grown parent without recapturing its button or any sibling. */
	private boolean canTranslate(Map<Orb, Rectangle> rings)
	{
		if (!previousRings.keySet().equals(rings.keySet()))
		{
			return false;
		}
		for (Map.Entry<Orb, Rectangle> e : rings.entrySet())
		{
			Rectangle old = previousRings.get(e.getKey());
			Rectangle target = e.getValue();
			if (!old.equals(target) && (e.getKey().isMapControl() || !fallbackBoxes.isEmpty()
				|| old.width != target.width || old.height != target.height))
			{
				return false;
			}
		}
		return true;
	}

	/** Place the verified candidate orbs in the layout from {@link #beginLayout()}. */
	public void applyPrepared(Map<Orb, Rectangle> ringBounds, Set<Orb> enabled)
	{
		applyPrepared(ringBounds, enabled, java.util.Collections.emptyMap());
	}

	public void applyPrepared(Map<Orb, Rectangle> ringBounds, Set<Orb> enabled, Map<Orb, Rectangle> fallbackSpots)
	{
		if (inputs != null && (!previousEnabled.equals(enabled) || !previousFallbacks.equals(fallbackSpots)
			|| !canTranslate(ringBounds)))
		{
			invalidateLayout();
			beginLayout();
		}
		planning = false;
		planningGlobe.clear();
		chooseFullFaces(ringBounds, enabled);
		boolean resized = client.isResized() || freeSingles;
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!enabled.contains(o))
			{
				restoreOrb(o);
			}
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!enabled.contains(o))
			{
				continue;
			}
			Rectangle ring = ringBounds.get(o);
			boolean reachable = true;
			for (Widget[] pair : pairs(o))
			{
				noteMoved(o, pair[0]);
				reachable &= place(o, pair[0], pair[1], ring, resized);
			}
			if (!reachable)
			{
				// fixed mode, ring outside the minimap container: the game's own orb stays visible at home
				unreachable.add(o);
				restoreOrb(o);
			}
		}
		for (Orb orb : Orb.MAP_CONTROLS)
		{
			Rectangle disc = ringBounds.get(orb);
			if (disc != null && enabled.contains(orb) && inputs == null && !mapOrbs.place(orb, disc, shape))
			{
				unreachable.add(orb);
			}
		}
		verifyAndBlock(ringBounds, enabled, fallbackSpots);
		if (inputs != null)
		{
			ringBounds.forEach((o, r) -> previousRings.get(o).setBounds(r));
		}
		if (!unreachable.isEmpty())
		{
			invalidateLayout();
		}
		else if (inputs == null)
		{
			expander.remember(layout);
			mapOrbs.remember(layout);
			if (block != null)
			{
				block.remember(layout);
			}
			for (Orb o : Orb.STATUS_ORBS)
			{
				for (Widget[] pair : pairs(o))
				{
					layout.remember(pair[0]);
					layout.remember(pair[1]);
				}
			}
			previousPairs = pairMemo;
			previousEnabled = EnumSet.noneOf(Orb.class);
			previousEnabled.addAll(enabled);
			previousRings = copyBounds(ringBounds);
			previousFallbacks = copyBounds(fallbackSpots);
			inputs = layoutInputs();
		}
	}

	/** Canvas rectangle of every click target (the orb circles) placed and verified in the last {@link #apply}. */
	public java.util.List<Rectangle> clickTargets()
	{
		return clickTargets;
	}

	/** Boxes we hid for real (the spec orb switched off on purpose); shown again as soon as they are given back. */
	private final Set<Widget> hiddenByUs = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

	/** True for a box this class hid for real (the spec orb switched off on purpose). */
	public boolean hidesForReal(Widget w)
	{
		return hiddenByUs.contains(w);
	}

	private final Map<Widget, java.awt.Point> boxHomes = new IdentityHashMap<>();
	private final Set<Widget> fallbackBoxes = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
	/** Buttons made smaller than the game had them (the ring's bounding square): widget -> {w, h, widthMode, heightMode}. */
	private final Map<Widget, int[]> shrunk = new IdentityHashMap<>();
	private final Map<Widget, Widget> shrunkBox = new IdentityHashMap<>();

	private java.util.List<Rectangle> clickTargets = java.util.Collections.emptyList();

	/** What counts as "on the ring": the button's centre within this many pixels of the ring's centre. */
	static final int CENTRE_TOLERANCE = 1;

	/**
	 * The "verified" step of spec R3, run after every placement on the widgets as they are now: each button's centre
	 * must be on its ring's centre, no earlier orb's circle may lie over it, and a box blocks clicks only where it
	 * does not lie over another orb's ring. An orb that fails is given back to the game (visible, at home) and listed
	 * in {@link #unreachable()}.
	 */
	private void verifyAndBlock(Map<Orb, Rectangle> rings, Set<Orb> enabled, Map<Orb, Rectangle> fallbackSpots)
	{
		java.awt.Dimension logicalSize = client.getRealDimensions();
		int width = logicalSize == null ? client.getCanvasWidth() : logicalSize.width;
		int height = logicalSize == null ? client.getCanvasHeight() : logicalSize.height;
		java.util.List<Rectangle> worldMap = mapObstacles(GameParts.Part.WORLD_MAP, mapOrbs.placed());
		java.util.List<Rectangle> compass = nativeCompassBounds();
		checkedGlobe = worldMap;
		checkedCompass = compass;
		java.util.List<Rectangle> accepted = new java.util.ArrayList<>();
		Map<Orb, java.util.List<Rectangle>> visibleTargets = new EnumMap<>(Orb.class);
		Set<Orb> eligibleToBlock = EnumSet.noneOf(Orb.class);
		java.util.List<Rectangle> acceptedRings = new java.util.ArrayList<>();
		for (Orb o : Orb.values())
		{
			Rectangle ring = rings.get(o);
			if (!enabled.contains(o) || ring == null || unreachable.contains(o))
			{
				continue;
			}
			if (o.isMapControl())
			{
				Rectangle target = mapOrbs.target(o);
				if (target != null && !ringHitsCompass(ring, compass) && !hitsCompass(target, compass)
					&& !guardReachesAny(ring, worldMap) && !intersectsAny(target, worldMap)
					&& fitsBeside(shape, ring, java.util.List.of(target), acceptedRings, accepted))
				{
					accepted.add(target);
					visibleTargets.put(o, java.util.List.of(target));
					acceptedRings.add(ring);
				}
				else
				{
					unreachable.add(o);
					mapOrbs.restore(o, true);
				}
				continue;
			}
			if (ringHitsCompass(ring, compass))
			{
				compassCollisions.add(o);
				unreachable.add(o);
				restoreOrb(o);
				continue;
			}
			Widget[][] pairs = pairs(o);
			if (pairs.length == 0)
			{
				if (moved.containsKey(o) || hasVisibleBox(o))
				{
					// a widget we moved is gone (a lookup that fails after good frames): the ring must not stay with no
					// click and the game's orb invisible
					unreachable.add(o);
					restoreOrb(o);
				}
				continue; // no game box at all (data orbs off): nothing to click, nothing to give back
			}
			boolean foreign = false;
			boolean ok = !guardReachesAny(ring, worldMap);
			java.util.List<Rectangle> mine = new java.util.ArrayList<>();
			java.util.List<Rectangle> mineVisible = new java.util.ArrayList<>();
			for (Widget[] pair : pairs)
			{
				Rectangle btn = WidgetGeometry.bounds(pair[1]);
				if (hitsCompass(btn, compass))
				{
					compassCollisions.add(o);
					ok = false;
					break;
				}
				ok &= !intersectsAny(btn, worldMap);
				if ((width > 0 && (btn.x < 0 || btn.getMaxX() > width))
					|| (height > 0 && (btn.y < 0 || btn.getMaxY() > height))
					|| Math.abs(btn.x + btn.width / 2 - buttonCentre(o, ring, btn.width, btn.height).x) > CENTRE_TOLERANCE
					|| Math.abs(btn.y + btn.height / 2 - buttonCentre(o, ring, btn.width, btn.height).y) > CENTRE_TOLERANCE)
				{
					ok = false;
					break;
				}
				mine.add(btn);
				if (!pair[1].isHidden())
				{
					mineVisible.add(btn);
				}
				Rectangle box = WidgetGeometry.bounds(pair[0]);
				expandedBlocking.computeIfAbsent(pair[0], Widget::getNoClickThrough);
				for (Orb p : Orb.values())
				{
					Rectangle r = rings.get(p);
					foreign |= p != o && enabled.contains(p) && r != null && reaches(shape, r, box);
				}
			}
			// no button on another's, no ring over another orb's button, no button under another orb's ring (the same rule
			// as the dry run and the single-ring layout)
			ok = ok && fitsBeside(shape, ring, mine, acceptedRings, accepted);
			if (!ok)
			{
				unreachable.add(o);
				restoreOrb(o);
				continue;
			}
			accepted.addAll(mine);
			visibleTargets.put(o, mineVisible);
			acceptedRings.add(ring);
			if (blockClicks && !foreign && shape == OrbShape.CIRCLE)
			{
				eligibleToBlock.add(o);
			}
		}
		// Every hand-back can expose a native control under an earlier ring. Keep checking until ownership is stable.
		java.util.List<Rectangle> detachedParts = block != null && block.isApplied() && block.isWanted()
			? block.visiblePartBounds() : java.util.Collections.emptyList();
		boolean restored;
		java.util.List<Rectangle> nativeBoxes = new java.util.ArrayList<>();
		java.util.List<Rectangle> nativeButtons = new java.util.ArrayList<>();
		do
		{
			restored = false;
			nativeBoxes.clear();
			nativeButtons.clear();
			// Astra review 1: the game boxes that stay where they are (given back with no last free spot) are reserved
			// first, so a dragged orb's box put at its last free spot never lands on one of them, whatever the order
			java.util.List<Rectangle> stationary = stationaryBoxes(enabled, fallbackSpots);
			for (Orb orb : Orb.STATUS_ORBS)
			{
				if (!enabled.contains(orb) || unreachable.contains(orb))
				{
					// Fable review N1 (live 2026-12-12): the room each ring still ours needs. A game box this pass moves away
					// from its home (off the moved minimap, or to a switched-off orb's last free spot) is put outside it,
					// so the check below never refuses a ring because of where we put a given-back box. Before, the
					// switched-off spec orb's box, moved up off the minimap, landed under the run ring: run was handed
					// back, its box at home reached the prayer ring, and so on up to hitpoints.
					java.util.List<Rectangle> ringRoom = new java.util.ArrayList<>();
					for (Map.Entry<Orb, Rectangle> entry : rings.entrySet())
					{
						Orb other = entry.getKey();
						if (other != orb && entry.getValue() != null && enabled.contains(other) && !unreachable.contains(other))
						{
							ringRoom.add(ringRoom(entry.getValue()));
						}
					}
					Rectangle previous = fallbackSpots.get(orb);
					if (previous != null || !detachedParts.isEmpty())
					{
						for (Widget[] pair : pairs(orb))
						{
							if (previous != null)
							{
								java.util.List<Rectangle> obstacles = new java.util.ArrayList<>(detachedParts);
								obstacles.addAll(nativeBoxes);
								obstacles.addAll(stationary);
								positionFallback(pair[0], pair[1], previous, width, height, obstacles, ringRoom);
							}
							else
							{
								keepFallbackVisible(pair[0], pair[1], width, height, detachedParts, nativeBoxes, ringRoom);
							}
						}
					}
					addHomeControls(OrbWidgets.normal(orb), nativeBoxes, nativeButtons);
					addHomeControls(OrbWidgets.minimised(orb), nativeBoxes, nativeButtons);
				}
			}
			worldMap = mapObstacles(GameParts.Part.WORLD_MAP, mapOrbs.placed());
			compass = nativeCompassBounds();
			for (Orb orb : Orb.values())
			{
				Rectangle ring = rings.get(orb);
				if (ring == null || !enabled.contains(orb) || unreachable.contains(orb))
				{
					continue;
				}
				java.util.List<Rectangle> targets = visibleTargets.getOrDefault(orb, java.util.Collections.emptyList());
				if (reachesAny(shape, ring, nativeBoxes) || guardReachesAny(ring, nativeButtons)
					|| ringHitsCompass(ring, compass) || guardReachesAny(ring, worldMap)
					|| !fitsBeside(shape, ring, targets, java.util.Collections.emptyList(), nativeButtons))
				{
					unreachable.add(orb);
					restoreOrb(orb);
					mapOrbs.restore(orb, true);
					visibleTargets.remove(orb);
					restored = true;
				}
			}
		}
		while (restored);
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!visibleTargets.containsKey(o))
			{
				continue;
			}
			for (Widget[] pair : pairs(o))
			{
				Widget box = pair[0];
				Rectangle bounds = WidgetGeometry.bounds(box);
				// Preserve the game's flag unless the transparent parent would cover the compass.
				boolean addBlock = eligibleToBlock.contains(o) && !intersectsAny(bounds, nativeButtons)
					&& !intersectsAny(bounds, worldMap);
				layout.block(box, !intersectsAny(bounds, compass) && (expandedBlocking.get(box) || addBlock));
			}
		}
		java.util.List<Rectangle> targets = new java.util.ArrayList<>();
		for (java.util.List<Rectangle> visible : visibleTargets.values())
		{
			targets.addAll(visible);
		}
		clickTargets = targets;
	}

	private boolean ringHitsCompass(Rectangle ring, java.util.List<Rectangle> compass)
	{
		if (!freeSingles)
		{
			return guardReachesAny(ring, compass);
		}
		for (Rectangle control : compass)
		{
			if (shape.overlapsCompass(ring, ring.width / 2.0, control))
			{
				return true;
			}
		}
		return false;
	}

	private boolean hitsCompass(Rectangle button, java.util.List<Rectangle> compass)
	{
		if (!freeSingles)
		{
			return intersectsAny(button, compass);
		}
		for (Rectangle control : compass)
		{
			if (OrbShape.coversCompass(button, control))
			{
				return true;
			}
		}
		return false;
	}

	private static boolean intersectsAny(Rectangle box, java.util.List<Rectangle> controls)
	{
		for (Rectangle control : controls)
		{
			if (box.intersects(control))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * A native orb can still be behind the moved minimap, or clipped by one of its moved parents. Only then is it
	 * moved, to the nearest spot clear of the minimap, the other given-back boxes and the room of the rings still ours
	 * ({@link #ringRoom}); a box at home is never moved because of a ring.
	 */
	private void keepFallbackVisible(Widget box, Widget button, int width, int height, java.util.List<Rectangle> parts,
		java.util.List<Rectangle> orbs, java.util.List<Rectangle> ringRoom)
	{
		Rectangle at = WidgetGeometry.bounds(box);
		Rectangle canvas = new Rectangle(width, height);
		boolean clipped = !canvas.contains(at);
		for (Widget p = box.getParent(); p != null && !clipped; p = p.getParent())
		{
			clipped = !WidgetGeometry.bounds(p).contains(at);
		}
		// Native boxes can have a transparent edge over the minimap even in the game's layout.
		if (!clipped && !intersectsAny(WidgetGeometry.bounds(button), parts))
		{
			return;
		}
		Point home = boxHomes.getOrDefault(box, at.getLocation());
		java.util.List<Rectangle> obstacles = new java.util.ArrayList<>(parts);
		obstacles.addAll(orbs);
		Point clear = clearNativeSpot(home, at.width, at.height, canvas, obstacles, ringRoom);
		if (clear != null)
		{
			expander.allowCanvasPosition(box);
			fallbackBoxes.add(box);
			Rectangle parent = WidgetGeometry.bounds(box.getParent());
			layout.move(box, clear.x - parent.x, clear.y - parent.y);
		}
	}

	/** The square a ring's painted outer band can reach: a native box outside it is clear of the ring by every rule. */
	private static Rectangle ringRoom(Rectangle ring)
	{
		Rectangle room = new Rectangle(ring);
		int margin = OrbPainter.outerMargin(ring);
		room.grow(margin, margin);
		return room;
	}

	private void positionFallback(Widget box, Widget button, Rectangle ring, int width, int height,
		java.util.List<Rectangle> obstacles)
	{
		positionFallback(box, button, ring, width, height, obstacles, java.util.Collections.emptyList());
	}

	private void positionFallback(Widget box, Widget button, Rectangle ring, int width, int height,
		java.util.List<Rectangle> obstacles, java.util.List<Rectangle> ringRoom)
	{
		Rectangle bounds = WidgetGeometry.bounds(box);
		Rectangle target = WidgetGeometry.bounds(button);
		Point desired = new Point(bounds.x + (int) ring.getCenterX() - (target.x + target.width / 2),
			bounds.y + (int) ring.getCenterY() - (target.y + target.height / 2));
		Point clear = clearNativeSpot(desired, bounds.width, bounds.height, new Rectangle(width, height), obstacles,
			ringRoom);
		if (clear != null)
		{
			expander.allowCanvasPosition(box);
			fallbackBoxes.add(box);
			Rectangle parent = WidgetGeometry.bounds(box.getParent());
			layout.move(box, clear.x - parent.x, clear.y - parent.y);
		}
	}

	/** The visible game boxes of given-back orbs with no last free spot: they stay where they are this pass. */
	private java.util.List<Rectangle> stationaryBoxes(Set<Orb> enabled, Map<Orb, Rectangle> fallbackSpots)
	{
		java.util.List<Rectangle> out = java.util.Collections.emptyList();
		if (fallbackSpots.isEmpty())
		{
			return out; // nothing is put at a last free spot: nothing to keep clear of
		}
		for (Orb orb : Orb.STATUS_ORBS)
		{
			if ((!enabled.contains(orb) || unreachable.contains(orb)) && !fallbackSpots.containsKey(orb))
			{
				for (Widget[] pair : pairs(orb))
				{
					if (!pair[0].isHidden())
					{
						if (out.isEmpty())
						{
							out = new java.util.ArrayList<>();
						}
						out.add(WidgetGeometry.bounds(pair[0]));
					}
				}
			}
		}
		return out;
	}

	/** Restore game artwork at the last usable free positions when the whole overlay pass fails. */
	public void retainFallbacks(Map<Orb, Rectangle> spots)
	{
		java.awt.Dimension logicalSize = client.getRealDimensions();
		int width = logicalSize == null ? client.getCanvasWidth() : logicalSize.width;
		int height = logicalSize == null ? client.getCanvasHeight() : logicalSize.height;
		// Astra review 1: the game orbs back at home (no last free spot) first, so no moved one lands on them
		java.util.List<Rectangle> occupied = new java.util.ArrayList<>();
		if (!spots.isEmpty())
		{
			for (Orb orb : Orb.STATUS_ORBS)
			{
				if (!spots.containsKey(orb))
				{
					for (Widget[] pair : pairs(orb))
					{
						if (!pair[0].isHidden())
						{
							occupied.add(WidgetGeometry.bounds(pair[0]));
						}
					}
				}
			}
		}
		for (Map.Entry<Orb, Rectangle> entry : spots.entrySet())
		{
			for (Widget[] pair : pairs(entry.getKey()))
			{
				positionFallback(pair[0], pair[1], entry.getValue(), width, height, occupied);
				occupied.add(WidgetGeometry.bounds(pair[0]));
			}
		}
	}

	/**
	 * The nearest spot clear of the obstacles and the rings' room; when the rings leave no room (a small canvas, a large
	 * scale), clear of the obstacles alone: a visible game orb beats keeping a ring, which the check then gives up.
	 */
	private static Point clearNativeSpot(Point home, int width, int height, Rectangle canvas,
		java.util.List<Rectangle> obstacles, java.util.List<Rectangle> ringRoom)
	{
		if (!ringRoom.isEmpty())
		{
			java.util.List<Rectangle> all = new java.util.ArrayList<>(obstacles);
			all.addAll(ringRoom);
			Point clear = clearNativeSpot(home, width, height, canvas, all);
			if (clear != null)
			{
				return clear;
			}
		}
		return clearNativeSpot(home, width, height, canvas, obstacles);
	}

	private static Point clearNativeSpot(Point home, int width, int height, Rectangle canvas,
		java.util.List<Rectangle> obstacles)
	{
		// The closest free rectangle touches an obstacle edge or the canvas edge, or keeps the home coordinate.
		java.util.List<Integer> xs = new java.util.ArrayList<>();
		java.util.List<Integer> ys = new java.util.ArrayList<>();
		xs.add(Math.max(0, Math.min(home.x, canvas.width - width)));
		ys.add(Math.max(0, Math.min(home.y, canvas.height - height)));
		for (Rectangle r : obstacles)
		{
			xs.add(r.x - width);
			xs.add(r.x + r.width);
			ys.add(r.y - height);
			ys.add(r.y + r.height);
		}
		xs.sort(Integer::compareTo);
		ys.sort(Integer::compareTo);
		Point best = null;
		double distance = Double.POSITIVE_INFINITY;
		for (int y : ys)
		{
			for (int x : xs)
			{
				Rectangle candidate = new Rectangle(x, y, width, height);
				double d = home.distanceSq(x, y);
				if (d < distance && canvas.contains(candidate) && !intersectsAny(candidate, obstacles))
				{
					best = candidate.getLocation();
					distance = d;
				}
			}
		}
		return best;
	}

	private boolean hasVisibleBox(Orb orb)
	{
		Widget normal = client.getWidget(OrbWidgets.normal(orb)[0]);
		Widget minimised = client.getWidget(OrbWidgets.minimised(orb)[0]);
		return normal != null && !normal.isHidden() || minimised != null && !minimised.isHidden();
	}

	/** The game's visibility, including boxes this plugin temporarily hides itself. */
	public boolean gameShowsOrb(Orb orb, GameParts parts)
	{
		return gameShowsBox(OrbWidgets.normal(orb)[0], parts)
			|| gameShowsBox(OrbWidgets.minimised(orb)[0], parts);
	}

	private boolean gameShowsBox(int id, GameParts parts)
	{
		Widget box = client.getWidget(id);
		if (box == null)
		{
			return false;
		}
		Widget parent = box.getParent();
		return parent != null && (!box.isHidden()
			|| (!parent.isHidden() && (hiddenByUs.contains(box) || parts.hidesVisibleWidget(box))));
	}

	private void addHomeControls(int[] ids, java.util.List<Rectangle> boxes, java.util.List<Rectangle> buttons)
	{
		addVisibleControl(boxes, ids[0]);
		addVisibleControl(buttons, ids[1]);
	}

	private void addVisibleControl(java.util.List<Rectangle> controls, int id)
	{
		Widget widget = client.getWidget(id);
		if (widget != null && !widget.isHidden())
		{
			Rectangle box = WidgetGeometry.bounds(widget);
			if (!box.isEmpty())
			{
				controls.add(box);
			}
		}
	}

	/** True when the ring's base, present even without a warning or timer, reaches the rectangle. */
	private static boolean reaches(OrbShape shape, Rectangle ring, Rectangle r)
	{
		return shape.intersects(ring, r, ring.width / 2.0);
	}

	/** Reserve room for the outer painted bands around controls that keep their own click areas. */
	private boolean guardReachesAny(Rectangle ring, java.util.List<Rectangle> controls)
	{
		return guardReachesAny(shape, ring, controls);
	}

	public static boolean guardReachesAny(OrbShape shape, Rectangle ring, java.util.List<Rectangle> controls)
	{
		int reach = OrbPainter.outerReach(ring.width / 2);
		for (Rectangle control : controls)
		{
			if (shape.intersects(ring, control, reach))
			{
				return true;
			}
		}
		return false;
	}

	private static boolean reachesAny(OrbShape shape, Rectangle ring, java.util.List<Rectangle> rects)
	{
		for (Rectangle r : rects)
		{
			if (reaches(shape, ring, r))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * A dry run of the check after placing: with the game's click buttons centred on these planned rings, which orbs
	 * would have a button on top of an earlier orb's button? Nothing is moved or drawn. Hidden buttons count (the
	 * hitpoints Cure button can appear in a fight). Same order and rule as {@link #verifyAndBlock}.
	 */
	public Set<Orb> overlapFailures(Map<Orb, Rectangle> planned)
	{
		Map<Orb, java.util.List<java.awt.Dimension>> buttons = new EnumMap<>(Orb.class);
		for (Orb o : planned.keySet())
		{
			buttons.put(o, buttonSizes(o, planned.get(o)));
		}
		Set<Orb> failures = overlapFailures(shape, planned, buttons);
		java.util.List<Rectangle> worldMap = mapObstacles(GameParts.Part.WORLD_MAP, planned.keySet());
		for (Map.Entry<Orb, Rectangle> entry : planned.entrySet())
		{
			if (guardReachesAny(entry.getValue(), worldMap))
			{
				failures.add(entry.getKey());
			}
		}
		return failures;
	}

	/** {@link #buttonSizes(Orb, int)} for the orb's planned rectangle (a bar keeps its buttons inside it). */
	public java.util.List<java.awt.Dimension> buttonSizes(Orb o, Rectangle ring)
	{
		if (o.isMapControl() || shape != OrbShape.BAR)
		{
			return buttonSizes(o, ring.width / 2);
		}
		java.util.List<java.awt.Dimension> out = new java.util.ArrayList<>();
		for (Widget[] pair : pairs(o))
		{
			java.awt.Dimension btn = gameSize(pair[1]);
			out.add(buttonSize(btn.width, btn.height, ring));
		}
		return out;
	}

	/** Sizes of this orb's click buttons as the game has them now (one per loaded minimap layout). */
	public java.util.List<java.awt.Dimension> buttonSizes(Orb o, int radius)
	{
		if (o.isMapControl())
		{
			return mapOrbs.buttonSizes(o, radius, shape);
		}
		java.util.List<java.awt.Dimension> out = new java.util.ArrayList<>();
		for (Widget[] pair : pairs(o))
		{
			java.awt.Dimension btn = gameSize(pair[1]);
			out.add(buttonSize(btn.width, btn.height, radius));
		}
		return out;
	}

	/**
	 * The same dry run on plain sizes (no widgets read): each planned ring with its buttons centred on it, in orb
	 * order; an orb whose button lies on an earlier orb's button, whose disc reaches an earlier button, or whose button
	 * lies under an earlier ring fails.
	 */
	public static Set<Orb> overlapFailures(Map<Orb, Rectangle> planned, Map<Orb, java.util.List<java.awt.Dimension>> buttons)
	{
		return overlapFailures(OrbShape.CIRCLE, planned, buttons);
	}

	private static Set<Orb> overlapFailures(OrbShape shape, Map<Orb, Rectangle> planned,
		Map<Orb, java.util.List<java.awt.Dimension>> buttons)
	{
		Set<Orb> failing = java.util.EnumSet.noneOf(Orb.class);
		java.util.List<Rectangle> accepted = new java.util.ArrayList<>();
		java.util.List<Rectangle> acceptedRings = new java.util.ArrayList<>();
		for (Orb o : Orb.values())
		{
			Rectangle ring = planned.get(o);
			if (ring == null)
			{
				continue;
			}
			java.util.List<Rectangle> mine = clickBoxesAt(ring, buttons.get(o));
			if (fitsBeside(shape, ring, mine, acceptedRings, accepted))
			{
				accepted.addAll(mine);
				acceptedRings.add(ring);
			}
			else
			{
				failing.add(o);
			}
		}
		return failing;
	}

	/** Where the buttons of these sizes sit when centred on the ring (made no bigger than its bounding square). */
	public static java.util.List<Rectangle> clickBoxesAt(Rectangle ring, java.util.List<java.awt.Dimension> sizes)
	{
		java.util.List<Rectangle> out = new java.util.ArrayList<>();
		if (sizes == null)
		{
			return out;
		}
		for (java.awt.Dimension d : sizes)
		{
			// the button is made no bigger than the ring's bounding square when it is placed
			int w = Math.min(d.width, ring.width);
			int h = Math.min(d.height, ring.height);
			// centred, kept inside the ring (as the game's button is placed)
			int x = Math.max(ring.x, Math.min(ring.x + ring.width - w, (int) Math.round(ring.getCenterX()) - w / 2));
			int y = Math.max(ring.y, Math.min(ring.y + ring.height - h, (int) Math.round(ring.getCenterY()) - h / 2));
			out.add(new Rectangle(x, y, w, h));
		}
		return out;
	}

	/**
	 * The rule of the check after placing, for one ring and its click boxes against those already accepted: no button
	 * on another's, the ring's disc over no other button, no button under another ring's disc.
	 */
	public static boolean fitsBeside(Rectangle ring, java.util.List<Rectangle> mine, java.util.List<Rectangle> otherRings,
		java.util.List<Rectangle> otherButtons)
	{
		return fitsBeside(OrbShape.CIRCLE, ring, mine, otherRings, otherButtons);
	}

	public static boolean fitsBeside(OrbShape shape, Rectangle ring, java.util.List<Rectangle> mine,
		java.util.List<Rectangle> otherRings, java.util.List<Rectangle> otherButtons)
	{
		for (Rectangle at : mine)
		{
			for (Rectangle other : otherButtons)
			{
				if (other.intersects(at))
				{
					return false;
				}
			}
			for (Rectangle other : otherRings)
			{
				if (reaches(shape, other, at))
				{
					return false;
				}
			}
		}
		return mine.isEmpty() || !reachesAny(shape, ring, otherButtons);
	}

	/**
	 * Puts the game's layout back (forced positions off, grown containers shrunk, click-through as it was), parents
	 * first. Opacity stays. Call before the game's layout scripts run or when rebuilding a changed layout.
	 */
	public void restoreLayout()
	{
		inputs = null;
		expandedBlocking.clear();
		previousPairs = null;
		layout = new LayoutState();
		planning = false;
		planningGlobe.clear();
		// I3: one map orb that throws must never stop the status orbs' layout restore below
		Failsafe.quietly(mapOrbs::restore);
		restoreButtons();
		for (Widget box : fallbackBoxes)
		{
			Failsafe.quietly(() -> WidgetWrites.write(box).setForcedPosition(-1, -1));
		}
		for (Map<Widget, Boolean> boxes : moved.values())
		{
			for (Widget box : boxes.keySet())
			{
				// best effort per widget: one that throws never stops the others
				Failsafe.quietly(() ->
				{
					Failsafe.force("restore");
					WidgetWrites.write(box).setForcedPosition(-1, -1);
				});
				Boolean ncl = originalNoClickThrough.get(box);
				if (ncl != null)
				{
					Failsafe.quietly(() -> WidgetWrites.write(box).setNoClickThrough(ncl));
				}
			}
		}
		Failsafe.quietly(expander::restore);
		for (Widget box : fallbackBoxes)
		{
			Failsafe.quietly(() -> WidgetWrites.write(box).revalidate());
		}
		fallbackBoxes.clear();
		for (Map<Widget, Boolean> boxes : moved.values())
		{
			for (Widget box : boxes.keySet())
			{
				Failsafe.quietly(() -> WidgetWrites.write(box).revalidate());
			}
		}
		// after ours: our expander may have grown the block's container and would put our values back
		if (block != null)
		{
			Failsafe.quietly(block::restore);
		}
	}

	/**
	 * Fable review O9: the orbs' {box, button} pairs of the pass under way (opened after the visibility switch in
	 * beginLayout, closed by endPass); null outside a pass. Within a pass no widget changes identity, and the hidden
	 * flags this class flips itself keep a pair in the list either way (hiddenByUs).
	 */
	private Widget[][][] pairMemo;

	/** The pass is over: the next lookups read the game's widgets again. */
	public void endPass()
	{
		pairMemo = null;
		planning = false;
		planningGlobe.clear();
	}

	private Widget[][] pairs(Orb o)
	{
		Widget[][][] memo = pairMemo;
		if (memo == null)
		{
			return lookUpPairs(o);
		}
		Widget[][] p = memo[o.ordinal()];
		if (p == null)
		{
			p = lookUpPairs(o);
			memo[o.ordinal()] = p;
		}
		return p;
	}

	private Widget[][] lookUpPairs(Orb o)
	{
		int[] n = OrbWidgets.normal(o);
		int[] m = OrbWidgets.minimised(o);
		Widget nb = client.getWidget(n[0]);
		Widget nbt = client.getWidget(n[1]);
		Widget mb = client.getWidget(m[0]);
		Widget mbt = client.getWidget(m[1]);
		boolean a = nb != null && nbt != null && nb.getParent() != null && (!nb.isHidden() || hiddenByUs.contains(nb));
		boolean b = mb != null && mbt != null && mb.getParent() != null && (!mb.isHidden() || hiddenByUs.contains(mb));
		Widget[][] out = new Widget[(a ? 1 : 0) + (b ? 1 : 0)][];
		int i = 0;
		if (a)
		{
			out[i++] = new Widget[] {nb, nbt};
		}
		if (b)
		{
			out[i] = new Widget[] {mb, mbt};
		}
		return out;
	}

	/** @return false when the ring cannot be reached (fixed mode only) */
	/** The bars' pointer spots for the next widget passes (an empty map puts every button back in the middle). */
	public void followPointer(Map<Orb, Point> spots)
	{
		pointerSpots = spots;
	}

	/**
	 * Where the centre of this orb's button goes: the ring's centre, or on a hovered bar the pointer, kept so the
	 * whole button stays inside the bar (no new widget read: the size is the button's own).
	 */
	Point buttonCentre(Orb o, Rectangle ring, int width, int height)
	{
		int cx = (int) Math.round(ring.getCenterX());
		int cy = (int) Math.round(ring.getCenterY());
		Point p = shape == OrbShape.BAR && !o.isMapControl() ? pointerSpots.get(o) : null;
		if (p == null)
		{
			p = new Point(cx, cy);
		}
		// kept inside the ring: an odd-sized face's rounded centre would put the button 1 px past it (owner, live
		// 2026-12-12: a bar flush with the right canvas edge was handed back, its button 1 px off the canvas)
		int x = Math.max(ring.x + width / 2, Math.min(ring.x + ring.width - (width - width / 2), p.x));
		int y = Math.max(ring.y + height / 2, Math.min(ring.y + ring.height - (height - height / 2), p.y));
		return new Point(x, y);
	}

	private boolean place(Orb o, Widget box, Widget button, Rectangle ring, boolean resized)
	{
		Widget parent = box.getParent();
		seeThrough(box);
		if (ring == null)
		{
			// switched off on purpose: hidden for real (a hidden widget takes no clicks), never invisible but clickable
			// M6: only a box this plugin hid is ours to show again; one the game had hidden itself stays the game's
			if (!box.isSelfHidden())
			{
				hiddenByUs.add(box);
				WidgetWrites.write(box).setHidden(true);
			}
			return true;
		}
		if (hiddenByUs.remove(box))
		{
			WidgetWrites.write(box).setHidden(false);
		}
		if (resized)
		{
			expander.allowCanvasPosition(box);
		}
		Rectangle pb = WidgetGeometry.bounds(parent);
		if (fullFace.contains(o))
		{
			// tester 2026-12-12 (clips E, G): the button covers the whole face, so every pixel of it is the game's own
			// orb from the first click; the box grows with it so the button is never clipped
			fitFace(button, box, ring);
			Rectangle bb = WidgetGeometry.bounds(box);
			Rectangle btn = WidgetGeometry.bounds(button);
			int x = ring.x - pb.x - (btn.x - bb.x);
			int y = ring.y - pb.y - (btn.y - bb.y);
			if (resized ? x >= 0 && y >= 0
				: x >= 0 && y >= 0 && x <= parent.getWidth() - box.getWidth() && y <= parent.getHeight() - box.getHeight())
			{
				layout.move(box, x, y);
				return true;
			}
			// no room for the grown box (fixed mode near the container's edge): the game's own size, as before
			restoreButtons(java.util.Collections.singleton(box));
			fullFace.remove(o);
		}
		else if (grownBoxes.containsKey(box))
		{
			restoreButtons(java.util.Collections.singleton(box));
		}
		Rectangle bb = WidgetGeometry.bounds(box);
		Rectangle btn = WidgetGeometry.bounds(button);
		shrinkButton(button, box, bb, btn, ring);
		btn = WidgetGeometry.bounds(button);
		// the orb circle's centre inside the box
		int offX = btn.x - bb.x + btn.width / 2;
		int offY = btn.y - bb.y + btn.height / 2;
		Point centre = buttonCentre(o, ring, btn.width, btn.height);
		int x = centre.x - pb.x - offX;
		int y = centre.y - pb.y - offY;
		if (!resized)
		{
			// fixed mode: the orbs live inside the minimap container and cannot leave it
			int maxX = parent.getWidth() - box.getWidth();
			int maxY = parent.getHeight() - box.getHeight();
			if (x < 0 || y < 0 || x > maxX || y > maxY)
			{
				return false;
			}
		}
		else if (x < 0 || y < 0)
		{
			// the grown container starts above and left of the canvas, so this is out of reach of any ring; never
			// write a position the game reads as "none" (-1) or one that moves the circle off the ring
			return false;
		}
		layout.move(box, x, y);
		return true;
	}

	/**
	 * Boxes grown to hold a face-sized button: box -> {width, height, widthMode, heightMode, game width, game height,
	 * the game button's centre in the box (x, y), the size we gave it (width, height)}.
	 */
	private final Map<Widget, int[]> grownBoxes = new IdentityHashMap<>();
	/** Status orbs whose button covers the whole face this pass (see {@link #chooseFullFaces}). */
	private final Set<Orb> fullFace = EnumSet.noneOf(Orb.class);

	/**
	 * The box as the game sizes it, around its button's centre: a box we grew for a face-sized button counts at its
	 * game size, so nothing planned around the game's boxes moves because of the growth.
	 */
	private Rectangle gameBoxBounds(Widget box, Widget button)
	{
		Rectangle b = WidgetGeometry.bounds(box);
		int[] st = grownBoxes.get(box);
		if (st == null)
		{
			return b;
		}
		Rectangle btn = WidgetGeometry.bounds(button);
		return new Rectangle(btn.x + btn.width / 2 - st[6], btn.y + btn.height / 2 - st[7], st[4], st[5]);
	}

	/** The game's own pixel size of each button we resized, read before our first write. */
	private final Map<Widget, java.awt.Dimension> gameButtonSize = new IdentityHashMap<>();

	/** The button as the game sizes it (planning keeps using that size, whatever we made of it). */
	private java.awt.Dimension gameSize(Widget button)
	{
		java.awt.Dimension d = gameButtonSize.get(button);
		if (d != null)
		{
			return d;
		}
		Rectangle b = WidgetGeometry.bounds(button);
		return new java.awt.Dimension(b.width, b.height);
	}

	/** True when this orb's game button covers its whole face (every face pixel clicks it). */
	public boolean coversWholeFace(Orb o)
	{
		return fullFace.contains(o);
	}

	/**
	 * Which faces get a face-sized button: those that lie on the canvas, touch no other face and keep clear of the
	 * game's compass and world map. The planning and the check after placing keep using the game's own button size,
	 * so no spot or placement changes; a face that is not clear keeps today's button.
	 */
	/** The globe and compass bounds the last check read (see {@link #chooseFullFaces}). */
	private java.util.List<Rectangle> checkedGlobe;
	private java.util.List<Rectangle> checkedCompass;

	private void chooseFullFaces(Map<Orb, Rectangle> rings, Set<Orb> enabled)
	{
		fullFace.clear();
		java.awt.Dimension logicalSize = client.getRealDimensions();
		int width = logicalSize == null ? client.getCanvasWidth() : logicalSize.width;
		int height = logicalSize == null ? client.getCanvasHeight() : logicalSize.height;
		// the controls this pass gives a ring of ours are no obstacle (in a full pass they are still at home here)
		Set<Orb> replacing = EnumSet.noneOf(Orb.class);
		replacing.addAll(mapOrbs.placed());
		for (Orb o : Orb.MAP_CONTROLS)
		{
			if (rings.get(o) != null && enabled.contains(o))
			{
				replacing.add(o);
			}
		}
		// the last check's reads of the globe and compass (one frame old at most: the check after this placing reads them
		// again and hands back anything they now cover); read here only before the first check
		java.util.List<Rectangle> blocked = new java.util.ArrayList<>();
		if (checkedGlobe != null && checkedCompass != null)
		{
			blocked.addAll(checkedGlobe);
			blocked.addAll(checkedCompass);
		}
		else
		{
			blocked.addAll(mapObstacles(GameParts.Part.WORLD_MAP, replacing));
			blocked.addAll(mapObstacles(GameParts.Part.COMPASS, replacing));
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			Rectangle face = rings.get(o);
			if (face == null || !enabled.contains(o) || face.isEmpty() || face.x < 0 || face.y < 0
				|| (width > 0 && face.getMaxX() > width) || (height > 0 && face.getMaxY() > height)
				|| intersectsAny(face, blocked))
			{
				continue;
			}
			boolean clear = true;
			for (Map.Entry<Orb, Rectangle> other : rings.entrySet())
			{
				if (other.getKey() != o && other.getValue() != null && enabled.contains(other.getKey())
					&& other.getValue().intersects(face))
				{
					clear = false;
					break;
				}
			}
			if (clear)
			{
				fullFace.add(o);
			}
		}
	}

	/**
	 * The button and its box made exactly the face's size. Writes only
	 * what differs, so a steady frame writes nothing. Taken back by {@link #restoreButtons}.
	 */
	private void fitFace(Widget button, Widget box, Rectangle face)
	{
		int[] was = grownBoxes.get(box);
		// the box is exactly the face: it never reaches past the face onto a neighbour (the game box is 57 x 34)
		int boxW = face.width;
		int boxH = face.height;
		if (was != null && (box.getWidth() != was[8] || box.getHeight() != was[9]))
		{
			// the game sized the box again behind our back: what it made of it is the game size now
			was[4] = box.getWidth();
			was[5] = box.getHeight();
		}
		if (was == null)
		{
			Rectangle bb0 = WidgetGeometry.bounds(box);
			Rectangle btn0 = WidgetGeometry.bounds(button);
			was = new int[] {box.getOriginalWidth(), box.getOriginalHeight(), box.getWidthMode(), box.getHeightMode(),
				box.getWidth(), box.getHeight(), btn0.x - bb0.x + btn0.width / 2, btn0.y - bb0.y + btn0.height / 2, boxW, boxH};
			grownBoxes.put(box, was);
		}
		was[8] = boxW;
		was[9] = boxH;
		if (box.getWidth() != boxW || box.getHeight() != boxH || box.getWidthMode() != net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE
			|| box.getHeightMode() != net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE)
		{
			WidgetWrites.write(box).setWidthMode(net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE);
			WidgetWrites.write(box).setHeightMode(net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE);
			WidgetWrites.write(box).setOriginalWidth(boxW);
			WidgetWrites.write(box).setOriginalHeight(boxH);
			WidgetWrites.write(box).revalidate();
		}
		int relX = (boxW - face.width) / 2;
		int relY = (boxH - face.height) / 2;
		Rectangle bb = WidgetGeometry.bounds(box);
		Rectangle btn = WidgetGeometry.bounds(button);
		if (btn.width == face.width && btn.height == face.height && btn.x - bb.x == relX && btn.y - bb.y == relY
			&& button.getWidthMode() == net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE
			&& button.getHeightMode() == net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE)
		{
			return;
		}
		if (!shrunk.containsKey(button))
		{
			Rectangle game = WidgetGeometry.bounds(button);
			gameButtonSize.put(button, new java.awt.Dimension(game.width, game.height));
		}
		shrunk.putIfAbsent(button, new int[] {button.getOriginalWidth(), button.getOriginalHeight(), button.getWidthMode(), button.getHeightMode()});
		shrunkBox.put(button, box);
		WidgetWrites.write(button).setWidthMode(net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE);
		WidgetWrites.write(button).setHeightMode(net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE);
		WidgetWrites.write(button).setOriginalWidth(face.width);
		WidgetWrites.write(button).setOriginalHeight(face.height);
		WidgetWrites.write(button).setForcedPosition(relX, relY);
		WidgetWrites.write(button).revalidate();
	}

	/**
	 * The game's click button is wider than our ring at small sizes (50 x 26 whatever the size): it is made no bigger
	 * than the ring's bounding square, keeping its centre, so nothing beside the ring acts as the orb. Taken back by
	 * {@link #restoreLayout}.
	 */
	private void shrinkButton(Widget button, Widget box, Rectangle bb, Rectangle btn, Rectangle ring)
	{
		java.awt.Dimension size = buttonSize(btn.width, btn.height, ring);
		int w = size.width;
		int h = size.height;
		if (w == btn.width && h == btn.height)
		{
			return;
		}
		if (!shrunk.containsKey(button))
		{
			gameButtonSize.put(button, new java.awt.Dimension(btn.width, btn.height));
		}
		shrunk.putIfAbsent(button, new int[] {button.getOriginalWidth(), button.getOriginalHeight(), button.getWidthMode(), button.getHeightMode()});
		shrunkBox.put(button, box);
		WidgetWrites.write(button).setWidthMode(net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE);
		WidgetWrites.write(button).setHeightMode(net.runelite.api.widgets.WidgetSizeMode.ABSOLUTE);
		WidgetWrites.write(button).setOriginalWidth(w);
		WidgetWrites.write(button).setOriginalHeight(h);
		WidgetWrites.write(button).setForcedPosition(btn.x - bb.x + (btn.width - w) / 2, btn.y - bb.y + (btn.height - h) / 2);
		WidgetWrites.write(button).revalidate();
	}

	/** The button kept on the orb's own rectangle: a bar keeps it inside the bar (the Bars look). */
	private java.awt.Dimension buttonSize(int width, int height, Rectangle ring)
	{
		if (shape == OrbShape.BAR)
		{
			return shape.inscribedTarget(width, height, ring);
		}
		return buttonSize(width, height, ring.width / 2);
	}

	private java.awt.Dimension buttonSize(int width, int height, int radius)
	{
		// Astra review 3: the square looks' guard follows the painted face, so a grouped Rounded Square's button must
		// lie on it too (a button cut to the bounding square had live corners outside the face). Rings and Classic
		// keep the bounding square: their guard keeps the game's rectangular live spot.
		return freeSingles || shape != OrbShape.CIRCLE ? shape.inscribedTarget(width, height, radius)
			: new java.awt.Dimension(Math.min(width, 2 * radius), Math.min(height, 2 * radius));
	}

	/** Gives the shrunk buttons their size, mode and place back. */
	private void restoreButtons()
	{
		restoreButtons(null);
	}

	/** @param only the boxes whose buttons to give back (null: every shrunk button) */
	private void restoreButtons(java.util.Collection<Widget> only)
	{
		// boxes first: a button sized relative to its box (mode MINUS) is computed against the box's own size
		for (Map.Entry<Widget, int[]> e : new java.util.ArrayList<>(grownBoxes.entrySet()))
		{
			Widget box = e.getKey();
			if (only != null && !only.contains(box))
			{
				continue;
			}
			int[] st = e.getValue();
			grownBoxes.remove(box);
			if (box.getWidth() != st[8] || box.getHeight() != st[9])
			{
				continue; // the game sized it again itself: that is the game's size, never masked by an old one
			}
			Failsafe.quietly(() -> WidgetWrites.write(box).setWidthMode(st[2]));
			Failsafe.quietly(() -> WidgetWrites.write(box).setHeightMode(st[3]));
			Failsafe.quietly(() -> WidgetWrites.write(box).setOriginalWidth(st[0]));
			Failsafe.quietly(() -> WidgetWrites.write(box).setOriginalHeight(st[1]));
			Failsafe.quietly(() -> WidgetWrites.write(box).revalidate());
		}
		for (Map.Entry<Widget, int[]> e : new java.util.ArrayList<>(shrunk.entrySet()))
		{
			Widget b = e.getKey();
			if (only != null && !only.contains(shrunkBox.get(b)))
			{
				continue;
			}
			int[] st = e.getValue();
			// the ORIGINAL size setting and the modes the game had, never the computed pixel size
			Failsafe.quietly(() -> WidgetWrites.write(b).setForcedPosition(-1, -1));
			Failsafe.quietly(() -> WidgetWrites.write(b).setWidthMode(st[2]));
			Failsafe.quietly(() -> WidgetWrites.write(b).setHeightMode(st[3]));
			Failsafe.quietly(() -> WidgetWrites.write(b).setOriginalWidth(st[0]));
			Failsafe.quietly(() -> WidgetWrites.write(b).setOriginalHeight(st[1]));
			Failsafe.quietly(() -> WidgetWrites.write(b).revalidate());
			shrunk.remove(b);
			shrunkBox.remove(b);
			gameButtonSize.remove(b);
		}
	}

	private void noteMoved(Orb o, Widget box)
	{
		originalNoClickThrough.putIfAbsent(box, layoutClickThrough.getOrDefault(box, box.getNoClickThrough()));
		moved.computeIfAbsent(o, k -> new IdentityHashMap<>()).put(box, Boolean.TRUE);
	}

	private void pinToHome(Widget box, java.awt.Point home)
	{
		Widget parent = box.getParent();
		if (parent == null || !expander.isGrown(parent))
		{
			return;
		}
		Rectangle pb = WidgetGeometry.bounds(parent);
		WidgetWrites.write(box).setForcedPosition(home.x - pb.x, home.y - pb.y);
		WidgetWrites.write(box).revalidate();
	}

	/**
	 * Fable review O2: each box with all its descendants, walked once. The walk allocates and scans the interface group
	 * in the client, so it is redone only for a new box, after an orb or layout script ran (it may have made new
	 * children), or after the box was given back. Each pass checks opacity using the cached list.
	 */
	private final Map<Widget, Widget[]> seeThroughTree = new IdentityHashMap<>();

	/** The game's scripts may have rebuilt the orbs' children: the next pass walks every box again. */
	public void forgetWidgetTrees()
	{
		seeThroughTree.clear();
	}

	/** Opacity 255 = fully see-through; the box and every descendant stay shown and clickable. */
	private void seeThrough(Widget box)
	{
		if (box == null)
		{
			return;
		}
		Widget[] all = seeThroughTree.get(box);
		if (all == null)
		{
			java.util.List<Widget> found = new java.util.ArrayList<>();
			collect(box, found);
			all = found.toArray(new Widget[0]);
			seeThroughTree.put(box, all);
		}
		for (Widget w : all)
		{
			int was = w.getOpacity();
			if (!originalOpacity.containsKey(w))
			{
				originalOpacity.put(w, was);
			}
			if (was != 255)
			{
				WidgetWrites.write(w).setOpacity(255);
			}
		}
	}

	private static void collect(Widget w, java.util.List<Widget> out)
	{
		if (w == null)
		{
			return;
		}
		out.add(w);
		collectAll(w.getStaticChildren(), out);
		collectAll(w.getDynamicChildren(), out);
		collectAll(w.getNestedChildren(), out);
	}

	private static void collectAll(Widget[] kids, java.util.List<Widget> out)
	{
		if (kids != null)
		{
			for (Widget k : kids)
			{
				collect(k, out);
			}
		}
	}

	private void restoreOpacity(Widget w)
	{
		if (w == null)
		{
			return;
		}
		Integer o = originalOpacity.get(w);
		try
		{
			WidgetWrites.write(w).setOpacity(o == null ? 0 : o);
			originalOpacity.remove(w); // kept when the write failed: a later restore tries again
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(org.slf4j.LoggerFactory.getLogger(NativeOrbs.class), "restoring an opacity", e);
		}
		restoreOpacityAll(w.getStaticChildren());
		restoreOpacityAll(w.getDynamicChildren());
		restoreOpacityAll(w.getNestedChildren());
	}

	private void restoreOpacityAll(Widget[] kids)
	{
		if (kids != null)
		{
			for (Widget k : kids)
			{
				restoreOpacity(k);
			}
		}
	}

	/** Gives one orb back to the game completely (position, opacity, click-through). */
	private void restoreOrb(Orb o)
	{
		Map<Widget, Boolean> boxes = moved.remove(o);
		if (boxes == null)
		{
			return;
		}
		Failsafe.quietly(() -> restoreButtons(boxes.keySet()));
		for (Widget box : boxes.keySet())
		{
			seeThroughTree.remove(box);
			// opacity first: seeing the orb matters more than where it is
			if (originalOpacity.containsKey(box))
			{
				Failsafe.quietly(() -> restoreOpacity(box));
			}
			if (hiddenByUs.remove(box))
			{
				Failsafe.quietly(() -> WidgetWrites.write(box).setHidden(false));
			}
			Failsafe.quietly(() -> WidgetWrites.write(box).setForcedPosition(-1, -1));
			// a box given back while its container is still grown (another orb is placed) would sit at its home offset
			// inside the moved container, up and left of its home: pin it to its home on the canvas instead
			java.awt.Point home = boxHomes.get(box);
			if (home != null)
			{
				Failsafe.quietly(() -> pinToHome(box, home));
			}
			Boolean ncl = originalNoClickThrough.remove(box);
			Failsafe.quietly(() -> WidgetWrites.write(box).setNoClickThrough(ncl != null && ncl));
			Failsafe.quietly(() -> WidgetWrites.write(box).revalidate());
		}
	}

	/** Puts every orb back where and how the game had it, and forgets every widget. */
	public void restoreAll()
	{
		pairMemo = null;
		planning = false;
		planningGlobe.clear();
		Failsafe.quietly(this::restoreLayout);
		for (Orb o : EnumSet.allOf(Orb.class))
		{
			Failsafe.quietly(() -> restoreOrb(o));
		}
		// opacities whose restore failed (the record was kept): once more, then forget
		for (Map.Entry<Widget, Integer> e : new java.util.ArrayList<>(originalOpacity.entrySet()))
		{
			Failsafe.quietly(() -> WidgetWrites.write(e.getKey()).setOpacity(e.getValue()));
		}
		originalOpacity.clear();
		seeThroughTree.clear();
		boxHomes.clear();
		layoutClickThrough.clear();
		originalNoClickThrough.clear();
		shrunk.clear();
		shrunkBox.clear();
		grownBoxes.clear();
		gameButtonSize.clear();
		fullFace.clear();
		checkedGlobe = null;
		checkedCompass = null;
	}

	/** restoreAll plus forgetting the remembered home places (logout, hop, shutdown). */
	public void reset()
	{
		restoreAll();
		if (block != null)
		{
			Failsafe.quietly(block::reset);
		}
		homes.clear();
		pendingHomes.clear();
	}

	/**
	 * Records where each native orb circle sits in the game's own place. A place counts once it is inside the
	 * canvas and has been seen twice in a row (so an undrawn widget's garbage position is never used). Moved orbs are
	 * skipped here; {@link #apply} captures all of them right after the layout was put back.
	 */
	public void captureHomes()
	{
		captureHomes(false);
	}

	private void captureHomes(boolean includeMoved)
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		sightedThisCall = true;
		confirmHome = false;
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!includeMoved && moved.containsKey(o))
			{
				continue;
			}
			boolean first = true;
			for (Widget[] pair : pairs(o))
			{
				Rectangle b = WidgetGeometry.bounds(pair[1]);
				Point c = new Point(b.x + b.width / 2, b.y + b.height / 2);
				if (b.width <= 0 || b.height <= 0 || c.x < 0 || c.y < 0
					|| c.x > client.getCanvasWidth() || c.y > client.getCanvasHeight())
				{
					continue;
				}
				if (c.equals(pendingHomes.get(pair[1])) && first)
				{
					homes.put(o, c);
				}
				else if (first)
				{
					confirmHome = true;
				}
				first = false;
				pendingHomes.put(pair[1], c);
			}
		}
	}

	/** Canvas centre of the native orb circle in the game's own place, or null if not seen (twice) yet. */
	public Point homeCentre(Orb o)
	{
		if (o.isMapControl())
		{
			return mapOrbs.home(o);
		}
		return homes.get(o);
	}
}
