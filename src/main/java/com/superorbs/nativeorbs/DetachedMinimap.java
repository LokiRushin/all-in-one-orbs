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
	private Widget sizedContainer;
	/** Unlike the published handle size, survives a temporarily hidden widget. */
	private Dimension nativeSize;
	/** the container this class moved (restored even after a layout switch replaced it) */
	private Widget moved;
	/** parts outside the container that were moved by the same amount */
	private final List<Widget> extras = new ArrayList<>();
	/** parts given no click-through, with their own value */
	private final Map<Widget, Boolean> blocking = new IdentityHashMap<>();
	private boolean applied;
	/** the handle position this class set itself (= not dragged by the player) */
	private Point lastDefault;
	/** Where the player Alt-dragged the block with this plugin's own drag (null = never; saved in our config). */
	private volatile com.superorbs.layout.MinimapSpot spot;
	/** The container's top-left while an Alt-drag is in progress (null = none). */
	private volatile Point live;
	/** The container where it is shown now (client thread writes; read by the drag pick), null while not placeable. */
	private volatile Rectangle shownAt;
	private volatile Rectangle plannedMask;

	public Rectangle plannedMask()
	{
		return plannedMask;
	}

	/** The container whose leftover forced spot was cleared once while it was never moved. */
	private Widget tookHold;
	/** The visible parts where they are shown now, for the drag pick and the snap (never null). */
	private volatile List<Rectangle> shownParts = java.util.Collections.emptyList();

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
		com.superorbs.layout.MinimapSpot own = wanted ? spot : null;
		Point drag = wanted ? live : null;
		Point pref = h == null ? null : h.getPreferredLocation();
		Point target = null;
		if (pref != null && !pref.equals(lastDefault))
		{
			Point saved = h.savedCanvasLocation(canvas());
			target = saved == null ? h.drawnLocation() : saved;
		}
		Widget c = wanted || corner != null || classicSpot != null || modernSpot != null ? container() : null;
		return new Object[] {wanted, classicSpot, modernSpot, corner, h, pref == null ? null : new Point(pref),
			target == null ? null : new Point(target), c, c != null && c.isHidden(), own,
			drag == null ? null : new Point(drag), c == null ? null : WidgetGeometry.bounds(c)};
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

	/** The player's own saved spot (this plugin's Alt-drag), or null to keep the game's place / an older handle drag. */
	public void setSpot(com.superorbs.layout.MinimapSpot spot)
	{
		this.spot = spot;
	}

	public com.superorbs.layout.MinimapSpot spot()
	{
		return spot;
	}

	/** The container's top-left while the player is dragging the block, null when no drag is in progress. */
	public void setLiveTarget(Point topLeft)
	{
		this.live = topLeft == null ? null : new Point(topLeft);
	}

	/**
	 * The container's bounds where the block is shown now (also in the game's own place), null when the block is not
	 * shown or not placeable. Any thread.
	 */
	public Rectangle shownAt()
	{
		Rectangle r = shownAt;
		return r == null ? null : new Rectangle(r);
	}

	/** The visible parts (minimap, compass, buttons, globe) where they are shown now; empty when not shown. Any thread. */
	public List<Rectangle> shownParts()
	{
		return shownParts;
	}

	/**
	 * True when the player moved the block (this plugin's drag or an older drag of the handle), or is dragging it now.
	 * Without that the block is left completely alone: not one widget write (the option is on by default).
	 */
	private boolean placedByPlayer()
	{
		if (live != null || spot != null)
		{
			return true;
		}
		Handle h = handle;
		Point pref = h == null ? null : h.getPreferredLocation();
		return pref != null && !pref.equals(lastDefault);
	}

	private void noteShown(Widget c, boolean modernC, Point at, Rectangle home)
	{
		if (at == null)
		{
			plannedMask = null;
			shownAt = null;
			shownParts = java.util.Collections.emptyList();
			return;
		}
		shownAt = new Rectangle(at.x, at.y, home.width, home.height);
		List<Rectangle> out = new ArrayList<>();
		Widget mask = client.getWidget(modernC ? MODERN_PARTS[0] : CLASSIC_PARTS[0]);
		for (Widget w : parts(modernC, shownAt))
		{
			if (!w.isHidden())
			{
				Rectangle b = WidgetGeometry.bounds(w);
				if (!b.isEmpty())
				{
					if (w == mask)
					{
						plannedMask = b;
					}
					out.add(b);
				}
			}
		}
		shownParts = java.util.Collections.unmodifiableList(out);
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
		if (classicSpot == null && modernSpot == null)
		{
			// nothing saved: no widget lookups on a steady frame (the option is on by default)
			return false;
		}
		// review 3: only the spot of the layout shown now places this container (as apply() picks it)
		Widget c = container();
		if (c == null)
		{
			return false;
		}
		return (c == client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER) ? modernSpot : classicSpot) != null;
	}

	/** Name of RuneLite's own minimap overlay for the layout shown now, null without a minimap. Client thread. */
	public String coreOverlayNow()
	{
		Widget c = container();
		if (c == null)
		{
			return null;
		}
		return c == client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER) ? CORE_OVERLAYS[0] : CORE_OVERLAYS[1];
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
	public Rectangle containerBounds()
	{
		Widget c = container();
		return c == null ? null : c.getBounds();
	}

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
		// WidgetOverlay also forces a repositioned corner, even during our own drag.
		if (corner != null)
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
		sizedContainer = null;
		nativeSize = null;
		size = null;
		plannedMask = null;
		shownAt = null;
		shownParts = java.util.Collections.emptyList();
	}

	/**
	 * Moves the block to the handle. Call only right after {@link #restore()} (the block must be in the game's own
	 * place, so its home and size are read correctly).
	 */
	public void apply()
	{
		plannedMask = null;
		shownAt = null;
		shownParts = java.util.Collections.emptyList();
		if (!wanted)
		{
			size = null;
			if (corner == null && classicSpot == null && modernSpot == null)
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
		Point offset = corner;
		boolean follow = !wanted;
		if (follow && spot == null && offset == null)
		{
			why("off");
			return;
		}
		if (!follow && spot == null && offset == null && !placedByPlayer())
		{
			// owner 2026-12-13: never moved = the game's own minimap, untouched (no forced spot, no click flag, nothing
			// grown; the option is on by default now); the handle only lies over it so Alt shows the box. A forced spot
			// left from before (RuneLite's own minimap overlay, since reset) is cleared once per container, so the game's
			// place is read
			if (tookHold != c)
			{
				WidgetWrites.write(c).setForcedPosition(-1, -1);
				WidgetWrites.write(c).revalidate();
				tookHold = c;
			}
			Rectangle home = WidgetGeometry.bounds(c);
			if (home.width <= 0 || home.height <= 0)
			{
				size = null;
				return;
			}
			why("detached, in the game's place");
			updateSize(c, home);
			Handle h = handle;
			if (h != null)
			{
				// the handle lies on the block (RuneLite's Alt box) and follows the game's place on a resize
				Point own = home.getLocation();
				h.setDisplayLocation(null);
				if (!own.equals(h.getPreferredLocation()))
				{
					h.setPreferredLocation(new Point(own));
				}
				lastDefault = new Point(own);
			}
			noteShown(c, modernC, home.getLocation(), home);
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
			Point shown = home.getLocation();
			if (!t.equals(home.getLocation()))
			{
				List<Widget> controls = new ArrayList<>();
				for (int id : GameParts.Part.COMPASS.ids)
				{
					add(controls, id);
				}
				addWorldMap(controls);
				shown = moveParts(c, home, t, controls, true);
				if (shown == null)
				{
					restore();
				}
			}
			noteShown(c, modernC, shown, home);
			return;
		}
		updateSize(c, home);
		Point target = target(home, spot);
		if (log.isDebugEnabled())
		{
			why("detached: home " + home + ", target " + (target == null ? "own place" : target.toString())
				+ ", RuneLite spot " + spot + ", handle " + (handle == null ? "none" : "set"));
		}
		List<Widget> parts = parts(modernC, home);
		// note each part's own click flag before anything grows: a grown click-blocking parent hands its flag to its
		// layer children, and that must not be taken for the game's value
		for (Widget w : parts)
		{
			if (!w.isHidden())
			{
				blocking.putIfAbsent(w, w.getNoClickThrough());
			}
		}
		Point shown = home.getLocation();
		if (home.width > canvas().width || home.height > canvas().height
			|| (target != null && (shown = moveParts(c, home, target, parts, legacyTarget)) == null))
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
		noteShown(c, modernC, shown, home);
	}

	/**
	 * Reposition external pieces as a unit and keep the native globe on the canvas at an edge.
	 *
	 * @param byContainer true: the whole container stays on the canvas (RuneLite's spots and older handle drags, as
	 *                    before); false (this plugin's Alt-drag, owner 2026-12-13): only what is visible must stay on
	 *                    the canvas, so the minimap itself can sit flush against any canvas edge
	 * @return the container's new canvas spot, null when the block does not fit
	 */
	private Point moveParts(Widget container, Rectangle home, Point target, List<Widget> parts, boolean byContainer)
	{
		List<Widget> outside = new ArrayList<>();
		List<Point> outsideHome = new ArrayList<>();
		Rectangle extent = byContainer ? new Rectangle(home) : null;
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
				if (extent == null)
				{
					extent = new Rectangle(bounds);
				}
				else
				{
					extent.add(bounds);
				}
			}
		}
		if (extent == null)
		{
			extent = new Rectangle(home);
		}
		Dimension screen = canvas();
		if (extent.width > screen.width || extent.height > screen.height)
		{
			return null;
		}
		// Grow shared ancestors before forcing any of the final positions.
		expander.allowCanvasPosition(container);
		for (Widget w : outside)
		{
			expander.allowCanvasPosition(w);
		}
		int dx = Math.max(-extent.x, Math.min(target.x - home.x, screen.width - extent.x - extent.width));
		int dy = Math.max(-extent.y, Math.min(target.y - home.y, screen.height - extent.y - extent.height));
		Point location = new Point(home.x + dx, home.y + dy);
		if (byContainer)
		{
			move(container, location);
		}
		else
		{
			// the container's empty margin may reach past the left / top canvas edge so the visible minimap sits flush
			// there: a negative forced position works (the orb expander forces -64), only exactly -1 means "none"
			Point at = moveAllowingNegative(container, location);
			location = at;
		}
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
		return location;
	}

	/** {@link #move} for the container of this plugin's own drag: may go left of / above its parent, never to -1. */
	private Point moveAllowingNegative(Widget w, Point canvas)
	{
		Widget parent = w.getParent();
		Rectangle pb = WidgetGeometry.bounds(parent);
		int x = canvas.x - pb.x + parent.getScrollX();
		int y = canvas.y - pb.y + parent.getScrollY();
		// -1 is "no forced position" to the game: one pixel further in instead
		x = x == -1 ? 0 : x;
		y = y == -1 ? 0 : y;
		WidgetWrites.write(w).setForcedPosition(x, y);
		WidgetWrites.write(w).revalidate();
		return new Point(x + pb.x - parent.getScrollX(), y + pb.y - parent.getScrollY());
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

	/** True while the target in use is an older drag of the handle (kept whole on the canvas, as before). */
	private boolean legacyTarget;

	private Point target(Rectangle home, Point spot)
	{
		legacyTarget = true;
		Handle h = handle;
		if (h != null)
		{
			h.setDisplayLocation(null);
		}
		// this plugin's own Alt-drag: the drag in progress, else the saved spot (owner 2026-12-13)
		Point drag = live;
		com.superorbs.layout.MinimapSpot placed = this.spot;
		if (drag != null || placed != null)
		{
			legacyTarget = false;
			return drag != null ? new Point(drag) : placed.at(home.getSize(), canvas());
		}
		if (h == null)
		{
			return null;
		}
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

	private void updateSize(Widget container, Rectangle home)
	{
		Dimension screen = canvas();
		if (home.width <= screen.width && home.height <= screen.height)
		{
			sizedContainer = container;
			nativeSize = home.getSize();
		}
		else if (container == sizedContainer)
		{
			// Revalidation can leave the expander's computed dimensions in place.
			home.setSize(nativeSize);
		}
		size = home.getSize();
	}

	private List<Widget> parts(boolean modern, Rectangle block)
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
		// Start with the mask. A canvas-wide layer leaves no horizontal travel
		// even though it fits the screen. Only the native block should constrain
		// movement, hit testing and drop snapping.
		if (wanted && !out.isEmpty())
		{
			Dimension screen = canvas();
			Rectangle extent = new Rectangle(0, 0, -1, -1);
			out.removeIf(w ->
			{
				if (w.isHidden())
				{
					return false;
				}
				Rectangle bounds = WidgetGeometry.bounds(w);
				if (bounds.isEmpty())
				{
					return false;
				}
				Rectangle union = extent.union(bounds);
				// Legacy handle layouts also move detached controls outside the block.
				// Our drag accepts controls straddling the edge, such as the globe.
				if (bounds.width > block.width || bounds.height > block.height
					|| (!legacyTarget && !block.intersects(bounds))
					|| union.width > screen.width || union.height > screen.height)
				{
					return true;
				}
				extent.setBounds(union);
				return false;
			});
		}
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
