/*
 * Copyright (c) 2018, Tomas Slusny <slusnucky@gmail.com>
 * Copyright (c) 2025, its-cue
 * Copyright (c) 2025, Richardant
 * Copyright (c) 2016-2017, Adam <Adam@sigterm.info>
 * Copyright (c) 2026, Frederick Campbell
 * Copyright (c) 2026, wukuna
 * Copyright (c) 2025, cue <https://github.com/its-cue>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 * Adapted for All-in-One Orbs from:
 * - RuneLite's WidgetOverlay (Tomas Slusny; as copied into Compact Orbs' DetachedMinimap): the resizable minimap
 *   container (MAP_CONTAINER) is moved with a forced position relative to its parent, the same widget RuneLite's own
 *   "RESIZABLE_MINIMAP_WIDGET" / "RESIZABLE_MINIMAP_STONES_WIDGET" overlays move;
 * - Interface Layout (BSD-2): FreePositionController.moveWidget (expander + forced position + no click-through on
 *   each moved part) and MinimapClickProtection (no click-through on the minimap itself);
 * - Compact Orbs (BSD-2, cue): DetachedHandler removes RuneLite's own minimap overlays while its floating minimap is
 *   active (done in SuperOrbsPlugin) and the minimised-minimap test (VarbitID.MINIMAP_TOGGLE == 1).
 */
package com.superorbs.nativeorbs;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * "Detached minimap": the game's minimap block (minimap, compass, world map, XP, store, activity adviser and wiki
 * buttons, Logout-X) follows a movable handle (an invisible overlay the player Alt-drags). The game's own widgets are
 * moved, nothing is redrawn and no click area is rebuilt: the game works out walk-here clicks from where the minimap
 * widget is, as it does when RuneLite's own minimap overlay moves the same container.
 *
 * <p>Runs inside {@link NativeOrbs}' cycle: {@link #restore()} right after the orbs' layout is put back,
 * {@link #apply()} after the orb homes are read and before the orbs are placed. The orbs' expander may grow the
 * container (it is an ancestor of the orb boxes); its children keep their moved canvas spots, and its restore runs
 * before ours, so ours always has the last word. Client thread only (except {@link #size()} and the wanted flag).
 */
public class DetachedMinimap
{
	private static final Logger log = LoggerFactory.getLogger(DetachedMinimap.class);

	/** The movable thing the block follows (the drag-handle overlay). */
	public interface Handle
	{
		/** RuneLite's saved location: absolute only while the origin is the top-left (our own default spot). */
		Point getPreferredLocation();

		void setPreferredLocation(Point p);

		/**
		 * Canvas spot where RuneLite last drew the handle, or null before the first draw. After a drag RuneLite saves the
		 * location relative to an origin it picks (right / centre / bottom), so the drawn spot is the one to follow,
		 * as the rings do.
		 */
		Point drawnLocation();

		default Point savedCanvasLocation(Dimension canvas)
		{
			return null;
		}

		default void setDisplayLocation(Point location)
		{
		}
	}

	/** Names of RuneLite's own minimap overlays (they force the same container when the player moved them). */
	public static final String[] CORE_OVERLAYS = {"RESIZABLE_MINIMAP_WIDGET", "RESIZABLE_MINIMAP_STONES_WIDGET"};

	/** The parts of the block, per layout: minimap, compass picture + click area, Logout-X (modern only). */
	private static final int[] CLASSIC_PARTS = {InterfaceID.ToplevelOsrsStretch.MINIMAP,
		InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6, InterfaceID.ToplevelOsrsStretch.COMPASSCLICK,
		InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC9};
	private static final int[] MODERN_PARTS = {InterfaceID.ToplevelPreEoc.MINIMAP,
		InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, InterfaceID.ToplevelPreEoc.COMPASSCLICK,
		InterfaceID.ToplevelPreEoc.STONE10, InterfaceID.ToplevelPreEoc.ICON10, InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC9};
	/** Buttons of the orbs interface (group 160) that sit in the block. The four status orbs are not: rings own them. */
	private static final int[] BUTTONS = {InterfaceID.Orbs.XP_DROPS, InterfaceID.Orbs.ORB_STORE,
		InterfaceID.Orbs.ORB_CONTENTRECOM, InterfaceID.Orbs.WIKI};

	private final Client client;
	private final WidgetBoundsExpander expander;
	private volatile boolean wanted;
	/** RuneLite's own movable minimap overlays' saved spots (classic, modern layout); null = never moved */
	private volatile SavedSpot classicSpot;
	private volatile SavedSpot modernSpot;
	/** last decision written to the debug log (only changes are logged) */
	private String lastWhy;
	private volatile Handle handle;
	private volatile Dimension size;
	/** the container this class moved (restored even after a layout switch replaced it) */
	private Widget moved;
	/** parts outside the container that were moved by the same amount */
	private final List<Widget> extras = new ArrayList<>();
	/** parts given no click-through, with their own value */
	private final Map<Widget, Boolean> blocking = new IdentityHashMap<>();
	private boolean applied;
	/** the handle position this class set itself (= not dragged by the player) */
	private Point lastDefault;

	void remember(LayoutState state)
	{
		expander.remember(state);
		state.remember(moved);
		extras.forEach(state::remember);
		blocking.keySet().forEach(state::remember);
	}

	private volatile Point corner;

	public void setCorner(Point offset)
	{
		corner = offset;
	}

	Object[] layoutInputs()
	{
		Handle h = wanted ? handle : null;
		Point pref = h == null ? null : h.getPreferredLocation();
		Point target = null;
		if (pref != null && !pref.equals(lastDefault))
		{
			Point saved = h.savedCanvasLocation(canvas());
			target = saved == null ? h.drawnLocation() : saved;
		}
		Widget c = wanted || corner != null || classicSpot != null || modernSpot != null ? container() : null;
		return new Object[] {wanted, classicSpot, modernSpot, corner, h, pref == null ? null : new Point(pref),
			target == null ? null : new Point(target), c, c != null && c.isHidden()};
	}

	public DetachedMinimap(Client client)
	{
		this.client = client;
		this.expander = new WidgetBoundsExpander(client);
	}

	/** The movable overlay the block follows. */
	public void setHandle(Handle handle)
	{
		this.handle = handle;
	}

	/** Whether the block should be detached now (option on, resizable layout, minimap not minimised). */
	public void setWanted(boolean wanted)
	{
		this.wanted = wanted;
	}

	public boolean isWanted()
	{
		return wanted;
	}

	/**
	 * Where RuneLite's own movable minimap (Alt-drag of RuneLite's minimap box) has put the block in the classic and in
	 * the modern layout, or null when the player never moved it there. While the option is off the block is kept there
	 * (the orbs' expander would otherwise pin it in the game's corner); when the option is switched on it starts there.
	 */
	public void setRuneLiteSpots(SavedSpot classic, SavedSpot modern)
	{
		this.classicSpot = classic;
		this.modernSpot = modern;
	}

	/**
	 * RuneLite's own movable minimap has a saved spot: it then places the same container every frame, so the detached
	 * block stands down (review 2: RuneLite's overlays are no longer taken out) until that spot is reset.
	 */
	public boolean runeLiteSpotSaved()
	{
		// review 3: only the spot of the layout shown now places this container (as apply() picks it)
		Widget c = container();
		if (c == null)
		{
			return false;
		}
		return (c == client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER) ? modernSpot : classicSpot) != null;
	}

	/** A location RuneLite saved for one of its overlays (config group runelite: _preferredLocation, _origin*). */
	public static final class SavedSpot
	{
		private final Point saved;
		private final String origin;
		private final String originX;
		private final String originY;

		/** @return null when nothing is saved (the overlay was never moved, or was reset) */
		public static SavedSpot of(Point saved, String origin, String originX, String originY)
		{
			return saved == null ? null : new SavedSpot(saved, origin, originX, originY);
		}

		private SavedSpot(Point saved, String origin, String originX, String originY)
		{
			this.saved = new Point(saved);
			this.origin = origin;
			this.originX = originX;
			this.originY = originY;
		}

		@Override
		public String toString()
		{
			return saved.x + ":" + saved.y + " " + origin + "/" + originX + "/" + originY;
		}

		/**
		 * The canvas spot, with RuneLite's own origin maths for the origins a drag produces
		 * (OverlayManager.convertOriginToAbsolute: left / centre / right of the window, top / centre / bottom). Null
		 * for anything else (an origin tied to a widget, the side panel or the chat box): those are left alone.
		 *
		 * @param real the canvas size RuneLite uses for it (client.getRealDimensions())
		 */
		public Point at(Dimension real)
		{
			if (real == null)
			{
				return null;
			}
			String o = origin;
			String ox = originX;
			String oy = originY;
			if (o == null || ox == null || oy == null)
			{
				// RuneLite keeps its defaults (AUTO, LEFT, TOP) unless all three are saved
				o = "AUTO";
				ox = "LEFT";
				oy = "TOP";
			}
			if (!"AUTO".equals(o) && !"MANUAL".equals(o))
			{
				return null;
			}
			Integer x = axis(ox, "LEFT", "RIGHT", real.width, saved.x);
			Integer y = axis(oy, "TOP", "BOTTOM", real.height, saved.y);
			return x == null || y == null ? null : new Point(x, y);
		}
	}

	private static Integer axis(String origin, String start, String end, int size, int value)
	{
		if (start.equals(origin))
		{
			return value;
		}
		if (end.equals(origin))
		{
			return size + value;
		}
		if ("CENTER".equals(origin))
		{
			return size / 2 + value;
		}
		return null;
	}

	private void why(String s)
	{
		if (!s.equals(lastWhy))
		{
			lastWhy = s;
			log.debug("Detached minimap: {}", s);
		}
	}

	/** True between an {@link #apply()} that took hold of the block and the next {@link #restore()}. */
	public boolean isApplied()
	{
		return applied;
	}

	/** The detached widgets that paint and intercept input, in their current canvas positions. */
	List<Rectangle> visiblePartBounds()
	{
		List<Rectangle> bounds = new ArrayList<>();
		for (Widget part : blocking.keySet())
		{
			if (!part.isHidden())
			{
				bounds.add(WidgetGeometry.bounds(part));
			}
		}
		return bounds;
	}

	/** Size of the block in its own place, for the handle; null while not detached. */
	public Dimension size()
	{
		return size;
	}

	/** The wanted flag for the current game state: option on, resizable layout, minimap not minimised. */
	public static boolean wantedFor(Client client, boolean optionOn)
	{
		return optionOn && client.isResized() && client.getVarbitValue(VarbitID.MINIMAP_TOGGLE) != 1;
	}

	private boolean modern()
	{
		return client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) != 0;
	}

	/**
	 * The current layout's container; the other layout's when the first is not there or hidden (the layout varbit and
	 * the loaded interface could disagree for a moment; logged when it happens).
	 */
	private Widget container()
	{
		boolean modern = modern();
		Widget c = client.getWidget(modern ? InterfaceID.ToplevelPreEoc.MAP_CONTAINER : InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER);
		if (c == null || c.isHidden())
		{
			Widget other = client.getWidget(modern ? InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER : InterfaceID.ToplevelPreEoc.MAP_CONTAINER);
			if (other != null && !other.isHidden())
			{
				why("layout varbit says " + (modern ? "modern" : "classic") + " but only the other layout's minimap is shown");
				return other;
			}
		}
		return c;
	}

	/** RuneLite's canvas size for overlays (before stretching); the game's canvas size when unknown. */
	private Dimension canvas()
	{
		Dimension d = client.getRealDimensions();
		return d != null ? d : new Dimension(client.getCanvasWidth(), client.getCanvasHeight());
	}

	/**
	 * True while RuneLite's own minimap overlay (moved by the player) places the container each frame: it forces the
	 * container to the canvas origin when that is as wide as the canvas.
	 */
	public boolean followsRuneLite()
	{
		// WidgetOverlay forces the container for a moved snap corner even without a widget preference.
		if (corner != null && client.isResized())
		{
			return true;
		}
		SavedSpot classic = classicSpot;
		SavedSpot modern = modernSpot;
		if (wanted || (classic == null && modern == null))
		{
			return false;
		}
		// Fable review m10: only the spot of the layout shown now is followed (the same test apply() uses)
		Widget c = container();
		if (c == null || c.isHidden())
		{
			return false;
		}
		SavedSpot saved = c == client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER) ? modern : classic;
		return saved != null && saved.at(canvas()) != null;
	}

	/**
	 * Puts the block back in the game's own place (position, click-through, grown parents). Astra review 4: each step
	 * on its own, so one widget that throws never stops the rest; what failed stays listed and is tried again by the
	 * next restore.
	 */
	public void restore()
	{
		Widget container = moved;
		boolean containerBack = container == null
			|| com.superorbs.Failsafe.attempt(() -> WidgetWrites.write(container).setForcedPosition(-1, -1));
		List<Widget> extrasLeft = new ArrayList<>();
		for (Widget w : extras)
		{
			if (!com.superorbs.Failsafe.attempt(() -> WidgetWrites.write(w).setForcedPosition(-1, -1)))
			{
				extrasLeft.add(w);
			}
		}
		com.superorbs.Failsafe.quietly(expander::restore);
		// after the expander: a grown parent's restore would otherwise put back the value we had set
		Map<Widget, Boolean> flagsLeft = new IdentityHashMap<>();
		for (Map.Entry<Widget, Boolean> e : blocking.entrySet())
		{
			if (!com.superorbs.Failsafe.attempt(() -> WidgetWrites.write(e.getKey()).setNoClickThrough(e.getValue())))
			{
				flagsLeft.put(e.getKey(), e.getValue());
			}
		}
		if (container != null)
		{
			com.superorbs.Failsafe.quietly(() -> WidgetWrites.write(container).revalidate());
		}
		for (Widget w : extras)
		{
			com.superorbs.Failsafe.quietly(() -> WidgetWrites.write(w).revalidate());
		}
		moved = containerBack ? null : container;
		extras.clear();
		extras.addAll(extrasLeft);
		blocking.clear();
		blocking.putAll(flagsLeft);
		applied = false;
	}

	/**
	 * restore plus forgetting the size (logout, hop, loading screen, shutdown). The spot set on the handle is kept: it
	 * belongs to the handle, and a handle never dragged must keep following the game's place after a loading screen.
	 */
	public void reset()
	{
		restore();
		size = null;
	}

	/**
	 * Moves the block to the handle. Call only right after {@link #restore()} (the block must be in the game's own
	 * place, so its home and size are read correctly).
	 */
	public void apply()
	{
		Point offset = client.isResized() ? corner : null;
		if (!wanted)
		{
			size = null;
			if (offset == null && classicSpot == null && modernSpot == null)
			{
				why("off");
				return;
			}
		}
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			why("not logged in");
			size = null;
			return;
		}
		Widget c = container();
		if (c == null || c.isHidden())
		{
			why(c == null ? "no minimap container" : "minimap container hidden");
			size = null;
			return;
		}
		boolean modernC = c == client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER);
		SavedSpot saved = modernC ? modernSpot : classicSpot;
		Point spot = saved == null ? null : saved.at(canvas());
		boolean follow = !wanted;
		if (follow && spot == null && offset == null)
		{
			why("off");
			return;
		}
		if (moved == null)
		{
			// take hold of the container: a spot forced before (RuneLite's own minimap overlay, now taken out) is not
			// the game's place
			WidgetWrites.write(c).setForcedPosition(-1, -1);
			WidgetWrites.write(c).revalidate();
			moved = c;
		}
		Rectangle home = WidgetGeometry.bounds(c);
		if (home.width <= 0 || home.height <= 0)
		{
			if (log.isDebugEnabled())
			{
				why("minimap container has no size " + home);
			}
			size = null;
			return;
		}
		// CANVAS_TOP_RIGHT subtracts the widget width before clamping. Use its native
		// width here, before the orb expander replaces it with the canvas width.
		if (spot == null && offset != null)
		{
			spot = new Point(canvas().width + offset.x - home.width, offset.y);
		}
		applied = true;
		if (follow)
		{
			// The compass and globe can live outside the container that RuneLite moves.
			Point t = clamp(spot, home);
			if (log.isDebugEnabled())
			{
				why("off, kept on RuneLite's own spot " + t + " (game's place " + home.getLocation() + ")");
			}
			if (!t.equals(home.getLocation()))
			{
				List<Widget> controls = new ArrayList<>();
				for (int id : GameParts.Part.COMPASS.ids)
				{
					add(controls, id);
				}
				addWorldMap(controls);
				if (!moveParts(c, home, t, controls))
				{
					restore();
				}
			}
			return;
		}
		size = new Dimension(home.width, home.height);
		Point target = target(home, spot);
		if (log.isDebugEnabled())
		{
			why("detached: home " + home + ", target " + (target == null ? "own place" : target.toString())
				+ ", RuneLite spot " + spot + ", handle " + (handle == null ? "none" : "set"));
		}
		List<Widget> parts = parts(modernC);
		// note each part's own click flag before anything grows: a grown click-blocking parent hands its flag to its
		// layer children, and that must not be taken for the game's value
		for (Widget w : parts)
		{
			if (!w.isHidden())
			{
				blocking.putIfAbsent(w, w.getNoClickThrough());
			}
		}
		if (home.width > canvas().width || home.height > canvas().height
			|| (target != null && !moveParts(c, home, target, parts)))
		{
			restore();
			size = null;
			return;
		}
		// last, after every parent was grown: nothing on the block clicks through to the world behind it
		for (Widget w : parts)
		{
			if (blocking.containsKey(w))
			{
				WidgetWrites.write(w).setNoClickThrough(true);
			}
		}
	}

	/** Reposition external pieces as a unit and keep the native globe on the canvas at an edge. */
	private boolean moveParts(Widget container, Rectangle home, Point target, List<Widget> parts)
	{
		List<Widget> outside = new ArrayList<>();
		List<Point> outsideHome = new ArrayList<>();
		Rectangle extent = new Rectangle(home);
		for (Widget w : parts)
		{
			if (w.isHidden())
			{
				continue;
			}
			if (!under(w, container) && !underAny(w, parts, container))
			{
				outside.add(w);
				outsideHome.add(WidgetGeometry.location(w));
			}
			Rectangle bounds = WidgetGeometry.bounds(w);
			if (!bounds.isEmpty())
			{
				extent.add(bounds);
			}
		}
		Dimension screen = canvas();
		if (extent.width > screen.width || extent.height > screen.height)
		{
			return false;
		}
		int dx = Math.max(-extent.x, Math.min(target.x - home.x, screen.width - extent.x - extent.width));
		int dy = Math.max(-extent.y, Math.min(target.y - home.y, screen.height - extent.y - extent.height));
		Point location = new Point(home.x + dx, home.y + dy);
		// Grow shared ancestors before forcing any of the final positions.
		expander.allowCanvasPosition(container);
		for (Widget w : outside)
		{
			expander.allowCanvasPosition(w);
		}
		move(container, location);
		if (wanted && handle != null)
		{
			handle.setDisplayLocation(location);
		}
		for (int i = 0; i < outside.size(); i++)
		{
			Point h = outsideHome.get(i);
			// Astra review 4: listed before it is moved, so a move that throws half way is still put back
			extras.add(outside.get(i));
			move(outside.get(i), new Point(h.x + dx, h.y + dy));
		}
		return true;
	}

	private void move(Widget w, Point canvas)
	{
		Widget parent = w.getParent();
		Rectangle pb = WidgetGeometry.bounds(parent);
		// -1 means "no forced position" to the game, so never go negative. For the container the parent sits at the
		// canvas origin after the expander and the target is clamped into the canvas, so the guard does nothing there;
		// it is reached only by parts kept outside the container that would end left of / above their parent
		WidgetWrites.write(w).setForcedPosition(Math.max(0, canvas.x - pb.x + parent.getScrollX()),
			Math.max(0, canvas.y - pb.y + parent.getScrollY()));
		WidgetWrites.write(w).revalidate();
	}

	/**
	 * Where the block goes, or null for "stay in the game's own place". A handle never dragged sits on the block's own
	 * place (and follows it when the window is resized); a dragged one is kept inside the canvas.
	 */
	private Point clamp(Point p, Rectangle home)
	{
		Dimension d = canvas();
		return new Point(Math.max(0, Math.min(p.x, d.width - home.width)),
			Math.max(0, Math.min(p.y, d.height - home.height)));
	}

	private Point target(Rectangle home, Point spot)
	{
		Handle h = handle;
		if (h == null)
		{
			return null;
		}
		h.setDisplayLocation(null);
		Point pref = h.getPreferredLocation();
		Point own = home.getLocation();
		// never dragged: starts where the player sees the minimap now (RuneLite's own spot if it was moved there,
		// else the game's place), and follows that on a resize
		Point start = spot == null ? own : clamp(spot, home);
		if (pref == null || pref.equals(lastDefault))
		{
			// our own default is written while the origin is the top-left, so it is a canvas spot
			if (!start.equals(pref))
			{
				h.setPreferredLocation(new Point(start));
			}
			lastDefault = new Point(start);
			return start.equals(own) ? null : start;
		}
		// Resolve saved drags before the draw. An in-progress drag can use the last position seen from RuneLite.
		Point saved = h.savedCanvasLocation(canvas());
		Point drawn = saved == null ? h.drawnLocation() : saved;
		if (drawn == null)
		{
			return null;
		}
		Point t = clamp(drawn, home);
		return saved == null && t.equals(own) ? null : t;
	}

	private List<Widget> parts(boolean modern)
	{
		List<Widget> out = new ArrayList<>();
		for (int id : modern ? MODERN_PARTS : CLASSIC_PARTS)
		{
			add(out, id);
		}
		for (int id : BUTTONS)
		{
			add(out, id);
		}
		addWorldMap(out);
		return out;
	}

	private void addWorldMap(List<Widget> out)
	{
		for (int id : GameParts.Part.WORLD_MAP.ids)
		{
			add(out, id);
		}
	}

	private void add(List<Widget> out, int id)
	{
		Widget w = client.getWidget(id);
		if (w != null && w.getParent() != null)
		{
			out.add(w);
		}
	}

	/** True when {@code ancestor} is one of {@code w}'s parents. */
	private static boolean under(Widget w, Widget ancestor)
	{
		int depth = 0;
		for (Widget p = w.getParent(); p != null && depth < 32; p = p.getParent(), depth++)
		{
			if (p == ancestor)
			{
				return true;
			}
		}
		return false;
	}

	/** True when another part outside the container is one of {@code w}'s parents (it moves {@code w} along). */
	private static boolean underAny(Widget w, List<Widget> parts, Widget container)
	{
		for (Widget p : parts)
		{
			if (p != w && !under(p, container) && under(w, p))
			{
				return true;
			}
		}
		return false;
	}
}
