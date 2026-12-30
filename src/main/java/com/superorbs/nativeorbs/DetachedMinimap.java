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

import static com.superorbs.nativeorbs.WidgetWrites.*;
import static com.superorbs.nativeorbs.WidgetGeometry.*;
import com.superorbs.layout.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InterfaceID.*;
import static com.superorbs.Failsafe.*;
import static java.lang.Math.*;
import static java.util.Collections.*;

/**
 * "Detached minimap": the game's minimap block (minimap, compass, world map, XP, store, activity adviser and wiki
 * buttons, Logout-X) goes where the player Alt-drags it. The game's own widgets are moved, nothing is redrawn and no
 * click area is rebuilt: the game works out walk-here clicks from where the minimap widget is.
 *
 * <p>Runs inside {@link NativeOrbs}' cycle: {@link #restore()} right after the orbs' layout is put back,
 * {@link #apply()} after the orb homes are read and before the orbs are placed. The orbs' expander may grow the
 * container (it is an ancestor of the orb boxes); its children keep their moved canvas spots, and its restore runs
 * before ours, so ours always has the last word. Client thread only (except {@link #size()} and the volatile fields).
 */
public class DetachedMinimap
{
	/** The movable thing an older drag placed the block with (the drag-handle overlay). */
	public interface Handle
	{
		/** RuneLite's saved location: absolute only while the origin is the top-left (our own default spot). */
		Point getPreferredLocation();

		void setPreferredLocation(Point p);

		/**
		 * Canvas spot where RuneLite last drew the handle, or null before the first draw: RuneLite saves a dragged
		 * location relative to an origin it picks, so the drawn spot is the one to follow.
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

	/** The parts of the block, per layout: the round map first, then compass, frame and Logout-X (modern only). */
	private static final int[] CLASSIC_PARTS = {ToplevelOsrsStretch.MINIMAP,
												ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6, ToplevelOsrsStretch.COMPASSCLICK,
												ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC9};
	private static final int[] MODERN_PARTS = {ToplevelPreEoc.MINIMAP,
											   ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, ToplevelPreEoc.COMPASSCLICK,
											   ToplevelPreEoc.STONE10, ToplevelPreEoc.ICON10, ToplevelPreEoc.MAP_MINIMAP_GRAPHIC9};
	/** Buttons of the orbs interface (group 160) that sit in the block. The four status orbs are not: rings own them. */
	private static final int[] BUTTONS = {Orbs.XP_DROPS, Orbs.ORB_STORE,
										  Orbs.ORB_CONTENTRECOM, Orbs.WIKI};
	private final Client client;
	private final WidgetBoundsExpander expander;
	private volatile boolean wanted;
	/** RuneLite's own movable minimap overlays' saved spots (classic, modern layout); null = never moved */
	private volatile SavedSpot classicSpot, modernSpot;
	/** RuneLite's snap corner for the minimap as the player moved it (null = not moved). */
	private volatile Point corner;
	private volatile Handle handle;
	private volatile Dimension size;
	/** The block's size in the game's own place, and the container it was read from: also while the widget is hidden. */
	private Dimension nativeSize;
	private Widget sizedContainer;
	/** The container this class moved (restored even after a layout switch replaced it). */
	private Widget moved;
	private GameValues movedFrom;
	/** Parts outside the container that were moved by the same amount. */
	private final List<Widget> extras = new ArrayList<>();
	/** The visible parts, whose click flag we set. */
	private final Map<Widget, GameValues> blocking = new IdentityHashMap<>();
	private boolean applied;
	/** The handle position this class set itself (= not dragged by the player). */
	private Point lastDefault;
	/** True while the target in use is an older drag of the handle (kept whole on the canvas, as before). */
	private boolean legacyTarget;
	/** Where the player Alt-dragged the block with this plugin's own drag (null = never; saved in our config). */
	private volatile MinimapSpot spot;
	/** The container's top-left while an Alt-drag is in progress (null = none). */
	private volatile Point live;
	/** The container whose leftover forced spot was cleared once while it was never moved. */
	private Widget tookHold;
	/** Where the block is shown now, for the drag: its container, its round map (null = not placeable), its visible parts. */
	private volatile Rectangle shownAt, plannedMask;
	private volatile List<Rectangle> shownParts = emptyList();

	public DetachedMinimap(Client client)
	{
		this.client = client;
		this.expander = new WidgetBoundsExpander(client);
	}

	void remember(LayoutState state)
	{
		expander.remember(state);
		state.remember(moved);
		extras.forEach(state::remember);
		blocking.keySet().forEach(state::remember);
	}

	/** Everything the place of the block depends on: while it stays equal the layout can be reused. */
	Object[] layoutInputs()
	{
		var h = wanted ? handle : null;
		var drag = wanted ? live : null;
		var pref = h == null ? null : h.getPreferredLocation();
		Point target = null;
		if (pref != null && !pref.equals(lastDefault))
		{
			var saved = h.savedCanvasLocation(canvas(client));
			target = saved == null ? h.drawnLocation() : saved;
		}
		var c = wanted || corner != null || classicSpot != null || modernSpot != null ? container() : null;
		return new Object[] {wanted, classicSpot, modernSpot, corner, h, pref == null ? null : new Point(pref),
							 target == null ? null : new Point(target), c, c != null && c.isHidden(), wanted ? spot : null,
							 drag == null ? null : new Point(drag), c == null ? null : bounds(c)};
	}

	public void setCorner(Point offset)
	{
		corner = offset;
	}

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
	public void setSpot(MinimapSpot spot)
	{
		this.spot = spot;
	}

	/** The container's top-left while the player is dragging the block, null when no drag is in progress. */
	public void setLiveTarget(Point topLeft)
	{
		live = topLeft == null ? null : new Point(topLeft);
	}

	/**
	 * Where RuneLite's own movable minimap (Alt-drag of RuneLite's minimap box) has put the block in the classic and in
	 * the modern layout, or null when the player never moved it there. While the option is off the block is kept there
	 * (the orbs' expander would otherwise pin it in the game's corner); when the option is switched on it starts there.
	 */
	public void setRuneLiteSpots(SavedSpot classic, SavedSpot modern)
	{
		classicSpot = classic;
		modernSpot = modern;
	}

	/** The container's bounds where the block is shown now (also in the game's own place), null when not placeable. Any thread. */
	public Rectangle shownAt()
	{
		var r = shownAt;
		return r == null ? null : new Rectangle(r);
	}

	public Rectangle plannedMask()
	{
		return plannedMask;
	}

	/** The visible parts (minimap, compass, buttons, globe) where they are shown now; empty when not shown. Any thread. */
	public List<Rectangle> shownParts()
	{
		return shownParts;
	}

	/** True between an {@link #apply()} that took hold of the block and the next {@link #restore()}. */
	public boolean isApplied()
	{
		return applied;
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

	/**
	 * RuneLite's own movable minimap has a saved spot for the layout shown now: it then places the same container every
	 * frame, so the detached block stands down until that spot is reset.
	 */
	public boolean runeLiteSpotSaved()
	{
		return runeLiteSpot() != null;
	}

	private SavedSpot runeLiteSpot()
	{
		// nothing saved: no widget lookups on a steady frame (the option is on by default)
		var c = classicSpot == null && modernSpot == null ? null : container();
		return c == null ? null : isModern(c) ? modernSpot : classicSpot;
	}

	/** Name of RuneLite's own minimap overlay for the layout shown now, null without a minimap. Client thread. */
	public String coreOverlayNow()
	{
		var c = container();
		return c == null ? null : CORE_OVERLAYS[isModern(c) ? 0 : 1];
	}

	/**
	 * True while RuneLite's own minimap overlay (moved by the player) places the container each frame: it forces the
	 * container to the canvas origin when that is as wide as the canvas.
	 */
	public boolean followsRuneLite()
	{
		// a moved snap corner is forced even during our own drag (resizable only: Fixed has no corner)
		if (corner != null && client.isResized())
			return true;
		return !wanted && runeLiteSpot() != null && !container().isHidden();
	}

	private boolean isModern(Widget container)
	{
		return container == client.getWidget(ToplevelPreEoc.MAP_CONTAINER);
	}

	/**
	 * The current layout's container; the other layout's when the first is not there or hidden (the layout varbit and
	 * the loaded interface can disagree for a moment).
	 */
	private Widget container()
	{
		boolean modern = client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) != 0;
		var c = client.getWidget(modern ? ToplevelPreEoc.MAP_CONTAINER : ToplevelOsrsStretch.MAP_CONTAINER);
		if (c != null && !c.isHidden())
			return c;
		var other = client.getWidget(modern ? ToplevelOsrsStretch.MAP_CONTAINER : ToplevelPreEoc.MAP_CONTAINER);
		return other != null && !other.isHidden() ? other : c;
	}

	/** The detached widgets that paint and intercept input, in their current canvas positions. */
	List<Rectangle> visiblePartBounds()
	{
		List<Rectangle> bounds = new ArrayList<>();
		for (Widget part : blocking.keySet())
		{
			if (!part.isHidden())
				bounds.add(bounds(part));
		}
		return bounds;
	}

	/** The round map where it is now, hidden or not. */
	Rectangle mapBounds()
	{
		return bounds(map(isModern(container())));
	}

	private Widget map(boolean modern)
	{
		return client.getWidget((modern ? MODERN_PARTS : CLASSIC_PARTS)[0]);
	}

	/** A location RuneLite saved for one of its overlays (config group runelite: _preferredLocation, _origin*). */
	public static final class SavedSpot
	{
		private final Point saved;
		private final String origin, originX, originY;

		/** @return null when nothing is saved (the overlay was never moved, or was reset) */
		public static SavedSpot of(Point saved, String origin, String originX, String originY)
		{
			return saved == null ? null : new SavedSpot(saved, origin, originX, originY);
		}

		private SavedSpot(Point saved, String origin, String originX, String originY)
		{
			// RuneLite keeps its defaults (AUTO, LEFT, TOP) unless all three are saved
			boolean all = origin != null && originX != null && originY != null;
			this.saved = new Point(saved);
			this.origin = all ? origin : "AUTO";
			this.originX = all ? originX : "LEFT";
			this.originY = all ? originY : "TOP";
		}

		/**
		 * The canvas spot, with RuneLite's own origin maths for the origins a drag produces
		 * (OverlayManager.convertOriginToAbsolute). Null for an origin tied to a widget, the side panel or the chat box:
		 * those are left alone.
		 *
		 * @param real the canvas size RuneLite uses for it (client.getRealDimensions())
		 */
		public Point at(Dimension real)
		{
			if (real == null || !"AUTO".equals(origin) && !"MANUAL".equals(origin))
				return null;
			var x = axis(originX, "LEFT", "RIGHT", real.width, saved.x);
			var y = axis(originY, "TOP", "BOTTOM", real.height, saved.y);
			return x == null || y == null ? null : new Point(x, y);
		}

		private static Integer axis(String origin, String start, String end, int size, int value)
		{
			return start.equals(origin) ? (Integer) value : end.equals(origin) ? (Integer) (size + value)
				: "CENTER".equals(origin) ? (Integer) (size / 2 + value) : null;
		}
	}

	/**
	 * Puts the block back in the game's own place (position, click-through, grown parents). Each step on its own, so one
	 * widget that throws never stops the rest; what failed stays listed and is tried again by the next restore.
	 */
	public void restore()
	{
		var container = moved;
		if (container != null && attempt(() -> {
			unforce(container);
			movedFrom.restorePlace(container);
		}))
		{
			moved = null;
		}
		List<Widget> movedParts = new ArrayList<>(extras);
		extras.removeIf(w -> attempt(() -> unforce(w)));
		quietly(expander::restore);
		// after the expander: a grown parent's restore would otherwise put back the value we had set
		blocking.entrySet().removeIf(e -> attempt(() -> e.getValue().restoreClicks(e.getKey())));
		if (container != null)
			movedParts.add(0, container);
		for (Widget w : movedParts)
			quietly(() -> write(w).revalidate());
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
		notShown();
	}

	private void notShown()
	{
		plannedMask = null;
		shownAt = null;
		shownParts = emptyList();
	}

	/**
	 * Moves the block. Call only right after {@link #restore()} (the block must be in the game's own place, so its home
	 * and size are read correctly).
	 */
	public void apply()
	{
		notShown();
		// RuneLite's snap corner moves the minimap in resizable mode only: Fixed stays the game's own
		var offset = client.isResized() ? corner : null;
		boolean any = wanted || offset != null || classicSpot != null || modernSpot != null;
		var c = any && client.getGameState() == GameState.LOGGED_IN ? container() : null;
		if (!wanted || c == null || c.isHidden())
			size = null;
		if (c == null || c.isHidden())
			return;
		boolean modern = isModern(c);
		var saved = modern ? modernSpot : classicSpot;
		var core = saved == null ? null : saved.at(canvas(client));
		if (core == null && offset == null && !(wanted && placedByPlayer()))
		{
			if (wanted)
				stayHome(c, modern);
			else if (saved != null)
				noteShown(modern, location(c), bounds(c)); // RuneLite holds it in a snap corner: a drag still finds it
			return;
		}
		if (moved == null)
		{
			// a spot forced before (by RuneLite's own minimap overlay) is not the game's place
			unforce(c);
			write(c).revalidate();
			moved = c;
			movedFrom = new GameValues(c);
		}
		var home = bounds(c);
		if (home.isEmpty())
		{
			size = null;
			return;
		}
		// RuneLite takes the widget's own width off the corner, so before the orbs' expander makes it canvas-wide
		if (core == null && offset != null)
			core = new Point(canvas(client).width + offset.x - home.width, offset.y);
		applied = true;
		if (wanted)
			detach(c, modern, home, core);
		else
			follow(c, modern, home, core);
	}

	/**
	 * Never moved: the game's own minimap, untouched (no forced spot, no click flag, nothing grown). The handle only lies
	 * over it, so Alt shows the box. A forced spot left from RuneLite's own minimap overlay is cleared once per container.
	 */
	private void stayHome(Widget c, boolean modern)
	{
		if (tookHold != c)
		{
			unforce(c);
			write(c).revalidate();
			tookHold = c;
		}
		var home = bounds(c);
		if (home.isEmpty())
		{
			size = null;
			return;
		}
		updateSize(c, home);
		var h = handle;
		if (h != null)
		{
			h.setDisplayLocation(null);
			putHandle(h, home.getLocation());
		}
		noteShown(modern, home.getLocation(), home);
	}

	/** Our own default spot of the handle, written while the origin is the top-left: a canvas spot. */
	private void putHandle(Handle h, Point at)
	{
		if (!at.equals(h.getPreferredLocation()))
			h.setPreferredLocation(new Point(at));
		lastDefault = new Point(at);
	}

	/** The option is off: the block is kept where RuneLite holds it, with the compass and globe that can lie outside it. */
	private void follow(Widget c, boolean modern, Rectangle home, Point core)
	{
		var target = clamp(core, home);
		var shown = home.getLocation();
		if (!target.equals(shown))
		{
			List<Widget> controls = new ArrayList<>();
			add(controls, GameParts.Part.COMPASS.ids);
			add(controls, GameParts.Part.WORLD_MAP.ids);
			shown = moveParts(c, home, target, controls, true);
			if (shown == null)
				restore();
		}
		noteShown(modern, shown, home);
	}

	private void detach(Widget c, boolean modern, Rectangle home, Point core)
	{
		updateSize(c, home);
		var target = target(home, core);
		var parts = parts(modern, home);
		// each part's own click flag before anything grows: a grown click-blocking parent hands its flag to its layer
		// children, and that must not be taken for the game's value
		for (Widget w : parts)
		{
			if (!w.isHidden())
				blocking.computeIfAbsent(w, GameValues::new);
		}
		var shown = home.getLocation();
		var screen = canvas(client);
		if (home.width > screen.width || home.height > screen.height || (target != null && (shown = moveParts(c, home, target, parts, legacyTarget)) == null))
		{
			restore();
			size = null;
			return;
		}
		// last, after every parent was grown: nothing on the block clicks through to the world behind it
		for (Widget w : parts)
		{
			if (blocking.containsKey(w))
				write(w).setNoClickThrough(true);
		}
		noteShown(modern, shown, home);
	}

	/**
	 * True when the player moved the block (this plugin's drag or an older drag of the handle), or is dragging it now.
	 * Without that the block is left completely alone: not one widget write (the option is on by default).
	 */
	private boolean placedByPlayer()
	{
		if (live != null || spot != null)
			return true;
		var pref = handle == null ? null : handle.getPreferredLocation();
		return pref != null && !pref.equals(lastDefault);
	}

	private void noteShown(boolean modern, Point at, Rectangle home)
	{
		if (at == null)
			return;
		shownAt = new Rectangle(at.x, at.y, home.width, home.height);
		List<Rectangle> out = new ArrayList<>();
		var map = map(modern);
		for (Widget w : parts(modern, shownAt))
		{
			var b = w.isHidden() ? new Rectangle() : bounds(w);
			if (b.isEmpty())
				continue;
			if (w == map)
				plannedMask = b;
			out.add(b);
		}
		shownParts = unmodifiableList(out);
	}

	/**
	 * Moves the container, and the parts outside it by the same amount.
	 *
	 * @param byContainer true: the whole container stays on the canvas (RuneLite's spots and older handle drags); false
	 *                    (this plugin's Alt-drag): only what is visible must, so the minimap itself can sit flush against
	 *                    any canvas edge
	 * @return the container's new canvas spot, null when the block does not fit
	 */
	private Point moveParts(Widget container, Rectangle home, Point target, List<Widget> parts, boolean byContainer)
	{
		Map<Widget, Point> outside = new LinkedHashMap<>();
		// a negative size: the first bounds added replace it
		var extent = byContainer ? new Rectangle(home) : new Rectangle(-1, -1);
		for (Widget w : parts)
		{
			if (w.isHidden())
				continue;
			// what lies in another part outside the container moves along with that part
			if (!under(w, container) && parts.stream().noneMatch(p -> p != w && !under(p, container) && under(w, p)))
				outside.put(w, location(w));
			var bounds = bounds(w);
			if (!bounds.isEmpty())
				extent.add(bounds);
		}
		if (extent.width < 0)
			extent.setBounds(home);
		var screen = canvas(client);
		if (extent.width > screen.width || extent.height > screen.height)
			return null;
		// grow shared ancestors before forcing any of the final positions
		expander.allowCanvasPosition(container);
		outside.keySet().forEach(expander::allowCanvasPosition);
		int dx = max(-extent.x, min(target.x - home.x, screen.width - extent.x - extent.width));
		int dy = max(-extent.y, min(target.y - home.y, screen.height - extent.y - extent.height));
		var location = new Point(home.x + dx, home.y + dy);
		var at = move(container, location, !byContainer);
		if (!byContainer)
			location = at;
		if (wanted && handle != null)
			handle.setDisplayLocation(location);
		outside.forEach((w, was) -> {
			extras.add(w); // before it is moved, so a move that throws half way is still put back
			move(w, new Point(was.x + dx, was.y + dy), false);
		});
		return location;
	}

	/**
	 * Not left of or above its parent; with {@code negative} (the container of our own drag, whose empty margin may reach
	 * past the canvas edge) only never at -1: that is "none" to the game.
	 */
	private static Point move(Widget w, Point canvas, boolean negative)
	{
		var parent = w.getParent();
		var origin = location(parent);
		origin.translate(-parent.getScrollX(), -parent.getScrollY());
		int x = canvas.x - origin.x;
		int y = canvas.y - origin.y;
		x = negative && x != -1 ? x : max(0, x);
		y = negative && y != -1 ? y : max(0, y);
		force(w, x, y);
		write(w).revalidate();
		return new Point(x + origin.x, y + origin.y);
	}

	private Point clamp(Point p, Rectangle home)
	{
		var d = canvas(client);
		return new Point(CanvasPlacement.clamp(p.x, d.width, home.width), CanvasPlacement.clamp(p.y, d.height, home.height));
	}

	/**
	 * Where the block goes, or null for "stay in the game's own place".
	 *
	 * @param core where RuneLite's own minimap overlay had it (null = nowhere)
	 */
	private Point target(Rectangle home, Point core)
	{
		var h = handle;
		if (h != null)
			h.setDisplayLocation(null);
		var drag = live;
		var placed = spot;
		legacyTarget = drag == null && placed == null;
		if (!legacyTarget)
			return drag != null ? new Point(drag) : placed.at(home.getSize(), canvas(client));
		if (h == null)
			return null;
		var pref = h.getPreferredLocation();
		var own = home.getLocation();
		if (pref == null || pref.equals(lastDefault))
		{
			// never dragged: starts where the player sees the minimap now, and follows that on a resize
			var start = core == null ? own : clamp(core, home);
			putHandle(h, start);
			return start.equals(own) ? null : start;
		}
		// a drag in progress has no saved spot yet: the last position seen from RuneLite
		var saved = h.savedCanvasLocation(canvas(client));
		var drawn = saved == null ? h.drawnLocation() : saved;
		if (drawn == null)
			return null;
		var t = clamp(drawn, home);
		return saved == null && t.equals(own) ? null : t;
	}

	private void updateSize(Widget container, Rectangle home)
	{
		var screen = canvas(client);
		if (home.width <= screen.width && home.height <= screen.height)
		{
			sizedContainer = container;
			nativeSize = home.getSize();
		}
		else if (container == sizedContainer)
		{
			// a revalidation can leave the expander's computed dimensions in place
			home.setSize(nativeSize);
		}
		size = home.getSize();
	}

	private List<Widget> parts(boolean modern, Rectangle block)
	{
		List<Widget> out = new ArrayList<>();
		add(out, modern ? MODERN_PARTS : CLASSIC_PARTS);
		add(out, BUTTONS);
		add(out, GameParts.Part.WORLD_MAP.ids);
		if (!wanted)
			return out;
		// Starting with the round map: a canvas-wide layer leaves no horizontal travel even though it fits the screen, so
		// only the native block constrains movement, hit testing and drop snapping.
		var screen = canvas(client);
		var extent = new Rectangle(-1, -1);
		out.removeIf(w -> {
			var bounds = w.isHidden() ? new Rectangle() : bounds(w);
			if (bounds.isEmpty())
				return false;
			var union = extent.union(bounds);
			// older handle layouts also move detached controls outside the block; our drag accepts controls straddling its
			// edge, such as the globe
			if (bounds.width > block.width || bounds.height > block.height || (!legacyTarget && !block.intersects(bounds)) || union.width > screen.width || union.height > screen.height)
				return true;
			extent.setBounds(union);
			return false;
		});
		return out;
	}

	private void add(List<Widget> out, int[] ids)
	{
		for (int id : ids)
		{
			var w = client.getWidget(id);
			if (w != null && w.getParent() != null)
				out.add(w);
		}
	}
}
