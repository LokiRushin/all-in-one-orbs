package com.superorbs;

import com.google.inject.Provides;
import com.superorbs.data.OrbColours;
import com.superorbs.data.StateBuilder;
import com.superorbs.render.OrbPainter;
import com.superorbs.data.Vitals;
import com.superorbs.data.VitalsCollector;
import com.superorbs.layout.CanvasPlacement;
import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.DetachedMinimap;
import com.superorbs.nativeorbs.ClickGuard;
import com.superorbs.model.OrbLook;
import com.superorbs.model.PrayerTextMode;
import com.superorbs.render.OrbShape;
import com.superorbs.render.OrbState;
import com.superorbs.nativeorbs.GameParts;
import com.superorbs.nativeorbs.NativeOrbs;
import com.superorbs.nativeorbs.OrbScripts;
import com.superorbs.nativeorbs.WidgetWrites;
import com.superorbs.nativeorbs.OrbWatchdog;
import com.superorbs.overlay.MinimapBlockOverlay;
import com.superorbs.overlay.OrbBounds;
import com.superorbs.overlay.OrbGroupOverlay;
import com.superorbs.overlay.OrbStateSource;
import com.superorbs.overlay.SingleOrbOverlay;
import com.superorbs.overlay.SingleOrbDrag;
import com.superorbs.overlay.SingleSpots;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import com.superorbs.prayer.FlickClock;
import net.runelite.api.Skill;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.Notifier;
import net.runelite.client.config.ConfigManager;
import com.superorbs.prayer.LowPrayerNotice;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStats;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.input.KeyManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
	name = "All-in-One Orbs",
	description = "Movable hitpoints, prayer, run, special, compass and world map orbs with ring timers, flick help, warnings and custom colours",
	tags = {"orbs", "hitpoints", "prayer", "run", "special", "compass", "minimap", "timer", "flick", "interface", "overhead"},
	conflicts = {SuperOrbsPlugin.COMPACT_ORBS, SuperOrbsPlugin.INTERFACE_LAYOUT, SuperOrbsPlugin.ORB_HIDER,
		SuperOrbsPlugin.MOVABLE_ORBS, SuperOrbsPlugin.ORB_ONLY, SuperOrbsPlugin.ORB_MOVER,
		SuperOrbsPlugin.CLICK_MINIMAP_ORBS}
)
public class SuperOrbsPlugin extends Plugin
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SuperOrbsPlugin.class);

	@Inject
	SuperOrbsConfig config;

	@Inject
	ConfigManager configManager;

	@Inject
	com.superorbs.panel.Sidebar sidebar;

	@Inject
	OverlayManager overlayManager;

	@Inject
	DrawManager drawManager;

	private final Runnable drawComplete = this::onDrawComplete;
	private final Overlay ringPresentation = new Overlay()
	{
		{
			setPosition(OverlayPosition.DYNAMIC);
			setLayer(OverlayLayer.ALWAYS_ON_TOP);
		}

		@Override
		public String getName()
		{
			return "SuperOrbsPresentation";
		}

		@Override
		public java.awt.Dimension render(java.awt.Graphics2D graphics)
		{
			if (menuOpenNow())
			{
				// C1: never paint above the game's open menu; the normal pass presented the rings under it
				return null;
			}
			for (Overlay overlay : overlayView)
			{
				if (overlay != previewOverlay)
				{
					((OrbBounds) overlay).presentMissed(graphics);
				}
			}
			if (previewOverlay != null)
			{
				previewOverlay.presentMissed(graphics);
			}
			return null;
		}
	};

	private boolean menuOpenNow()
	{
		try
		{
			return client != null && client.isMenuOpen();
		}
		catch (RuntimeException e)
		{
			return false;
		}
	}

	private final SingleOrbDrag singleDrag = new SingleOrbDrag(this::pickSingleOrb, this::dragHotkey);
	private SingleOrbOverlay previewOverlay;
	private final Map<Orb, Rectangle> lastFreePositions = new EnumMap<>(Orb.class);

	@Inject
	net.runelite.client.ui.overlay.tooltip.TooltipManager tooltipManager;

	private net.runelite.client.config.RuneLiteConfig runeLiteConfig()
	{
		return configManager == null ? null : configManager.getConfig(net.runelite.client.config.RuneLiteConfig.class);
	}

	private net.runelite.client.config.Keybind dragHotkey()
	{
		net.runelite.client.config.RuneLiteConfig core = configManager == null ? null
			: configManager.getConfig(net.runelite.client.config.RuneLiteConfig.class);
		return core == null ? net.runelite.client.config.Keybind.ALT : core.dragHotkey();
	}

	/** Lies over RuneLite's own minimap overlay while we have grown it (see {@link CoreMinimapShield}). */
	private final com.superorbs.overlay.CoreMinimapShield coreShield = new com.superorbs.overlay.CoreMinimapShield();
	private boolean coreShieldAdded;
	/** The visible minimap's bounds (client thread writes), for the Detached minimap hint on an Alt-press there. */
	private volatile List<Rectangle> visibleMinimap = java.util.Collections.emptyList();

	/** Client thread, each frame (no allocation while nothing changed). */
	private void keepGuardView()
	{
		java.awt.Dimension real = client.getRealDimensions();
		shieldGrownCoreMinimap(real != null ? real : new java.awt.Dimension(client.getCanvasWidth(), client.getCanvasHeight()));
		GameParts g = gameParts;
		List<Rectangle> now = null;
		if (g != null)
		{
			for (net.runelite.api.widgets.Widget w : g.minimaps())
			{
				if (w != null && !w.isHidden())
				{
					if (now == null)
					{
						now = new ArrayList<>(2);
					}
					now.add(w.getBounds());
				}
			}
		}
		List<Rectangle> was = visibleMinimap;
		if (now == null ? !was.isEmpty() : !now.equals(was))
		{
			visibleMinimap = now == null ? java.util.Collections.emptyList() : now;
		}
	}

	/** A grown container: a quarter of the canvas or more (the minimap block itself is far smaller). */
	static boolean grownByUs(Rectangle b, java.awt.Dimension canvas)
	{
		return b != null && canvas != null && (long) b.width * b.height >= (long) canvas.width * canvas.height / 4;
	}

	private static final List<String> CORE_MINIMAP = java.util.Arrays.asList(DetachedMinimap.CORE_OVERLAYS);

	private void shieldGrownCoreMinimap(java.awt.Dimension canvas)
	{
		OverlayManager om = overlayManager;
		if (om == null)
		{
			return;
		}
		Rectangle[] cover = {null};
		om.anyMatch(o ->
		{
			if (o.isMovable() && CORE_MINIMAP.contains(o.getName()) && grownByUs(o.getBounds(), canvas))
			{
				Rectangle r = com.superorbs.overlay.CoreMinimapShield.cover(o.getBounds(), canvas);
				cover[0] = cover[0] == null ? r : r == null ? cover[0] : cover[0].union(r);
			}
			return false;
		});
		coreShield.cover(started ? cover[0] : null);
	}

	/** Test view. */
	com.superorbs.overlay.CoreMinimapShield coreShield()
	{
		return coreShield;
	}

	/**
	 * An Alt-press that is none of ours (AWT thread). On the visible minimap while our shield lies over RuneLite's grown
	 * minimap overlay (so RuneLite itself would not act there):
	 * <ul>
	 * <li>Alt + right-click resets RuneLite's own minimap spot, as RuneLite would (the way our chat note and the README
	 * give to let Detached minimap work again);</li>
	 * <li>Alt-press with Detached minimap off: once per session, a note on how to move the minimap.</li>
	 * </ul>
	 * Anything smaller of another overlay there (the detached block, another plugin's) is left to RuneLite.
	 *
	 * @return true when the press was handled here (consumed)
	 */
	private boolean altPressNotOurs(java.awt.Point p, boolean right)
	{
		SuperOrbsConfig c = config;
		OverlayManager om = overlayManager;
		if (c == null || om == null || coreShield.area() == null || !onVisibleMinimap(p))
		{
			return false;
		}
		Overlay[] core = {null};
		boolean[] smaller = {false};
		om.anyMatch(o ->
		{
			Rectangle b = o.getBounds();
			if (o == coreShield || b == null || b.isEmpty() || !b.contains(p))
			{
				return false;
			}
			if (CORE_MINIMAP.contains(o.getName()) && grownByUs(b, guardCanvas()))
			{
				core[0] = o;
			}
			else if (o.isMovable() && !CORNER_HANDLE.equals(o.getName()))
			{
				smaller[0] = true;
			}
			return false;
		});
		if (smaller[0] || core[0] == null)
		{
			return false;
		}
		if (right)
		{
			if (c.detachedMinimap() && minimapBlock != null)
			{
				resetMinimapSpot(minimapBlock, core[0].getName());
			}
			else
			{
				om.resetOverlay(core[0]);
				resetCorner();
			}
			return true;
		}
		if (!c.detachedMinimap() && !minimapMoveNoted)
		{
			minimapMoveNoted = true;
			ClientThread ct = clientThread;
			if (ct != null)
			{
				ct.invokeLater(() -> client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE, "",
					MINIMAP_MOVE_NOTE, null));
			}
		}
		return false;
	}

	// Publish only completed layouts. apply() temporarily clears all three fields
	// and may run multiple times between frames while AWT is handling a press.
	private static final class MapHit
	{
		final String coreName;
		final Rectangle block;
		final Rectangle mask;
		final List<Rectangle> parts;

		MapHit(DetachedMinimap map)
		{
			coreName = map.coreOverlayNow();
			block = map.shownAt();
			mask = map.plannedMask();
			parts = map.shownParts();
		}
	}

	private volatile MapHit mapHit;
	/** Last successful pick, retained across widget rebuilds until the next pick or shutdown. */
	private volatile MapHit capturedMap;
	private volatile Rectangle debugContainer;
	private static final boolean DEBUG_MAP = Boolean.getBoolean("superorbs.debugMinimap");
	private String pickReason; // AWT thread only

	private void traceMouse(java.awt.event.MouseEvent e, String decision)
	{
		MapHit hit = mapHit;
		log.info("[SuperOrbsMinimap] {} raw={} canvas={} handle={} registered={} hit={} plannedMask={} MAP_CONTAINER={} MINIMAP={} alt={} decision={} {} order=SingleOrbDrag@index0 requested before TranslateMouseListener/OverlayRenderer",
			e.getID() == java.awt.event.MouseEvent.MOUSE_PRESSED ? "press" : e.getID() == java.awt.event.MouseEvent.MOUSE_DRAGGED ? "drag" : "release",
			e.getPoint(), canvasPoint(e.getPoint()), minimapHandle == null ? null : minimapHandle.getBounds(),
			handleRegistered, hit == null ? null : hit.block, hit == null ? null : hit.mask, debugContainer,
			visibleMinimap, e.isAltDown(), decision, e.getID() == java.awt.event.MouseEvent.MOUSE_PRESSED && pickReason != null ? pickReason : "");
		pickReason = null;
	}

	private boolean onVisibleMinimap(java.awt.Point p)
	{
		for (Rectangle r : visibleMinimap)
		{
			if (r.contains(p))
			{
				return true;
			}
		}
		return false;
	}

	private java.awt.Dimension guardCanvas()
	{
		Client cl = client;
		java.awt.Dimension real = cl == null ? null : cl.getRealDimensions();
		return real != null ? real : cl == null ? null : new java.awt.Dimension(cl.getCanvasWidth(), cl.getCanvasHeight());
	}

	private volatile boolean minimapMoveNoted;
	/** The minimap block may be Alt-dragged now (option on, resizable, map not minimised); client thread writes. */
	private volatile boolean minimapMovable;

	/**
	 * Owner 2026-12-13 (player reports: the minimap jumped to the top-left corner on an Alt-click and could not be
	 * moved): an Alt-press on the minimap block is this plugin's own drag, ahead of RuneLite's overlay handling, so
	 * RuneLite never drags its own minimap overlay while we have grown it to the whole canvas. AWT thread.
	 *
	 * @return the block's container top-left (the drag's start), or null to leave the press alone
	 */
	java.awt.Point pickMinimap(java.awt.Point at)
	{
		SuperOrbsConfig c = config;
		DetachedMinimap b = minimapBlock;
		Client cl = client;
		if (!started || c == null || b == null || cl == null || conflicting != null || !minimapMovable
			|| cl.getGameState() != GameState.LOGGED_IN || cl.isMenuOpen() || !c.detachedMinimap())
		{
			if (DEBUG_MAP)
			{
				pickReason = "started=" + started + " ready=" + (b != null && c != null && cl != null)
					+ " conflict=" + conflicting + " movable=" + minimapMovable + " enabled=" + (c != null && c.detachedMinimap())
					+ " state=" + (cl == null ? null : cl.getGameState()) + " menu=" + (cl != null && cl.isMenuOpen());
			}
			return null;
		}
		MapHit hit = mapHit;
		if (hit == null || hit.block == null)
		{
			pickReason = "no completed layout";
			return null;
		}
		Rectangle shown = hit.block;
		java.awt.Point start = shown.getLocation();
		boolean on = shown.contains(at);
		for (Rectangle r : hit.parts)
		{
			on |= r.contains(at);
		}
		pickReason = "planned block or part";
		// Prefer the visible draw area even when it partially overlaps the prediction.
		for (Rectangle rendered : visibleMinimap)
		{
			if (rendered.contains(at) && hit.mask != null)
			{
				start.translate(rendered.x - hit.mask.x, rendered.y - hit.mask.y);
				on = true;
				pickReason = "rendered mask";
				break;
			}
		}
		if (!on)
		{
			pickReason = "outside block and draw area";
			return null;
		}
		// another plugin's smaller movable overlay there stays RuneLite's to move (RuneLite picks the smallest)
		OverlayManager om = overlayManager;
		long area = (long) shown.width * shown.height;
		Overlay handle = minimapHandle;
		if (om != null && om.anyMatch(o ->
		{
			Rectangle ob = o.getBounds();
			boolean smaller = o != handle && o != coreShield && o.isMovable() && !CORE_MINIMAP.contains(o.getName())
				&& !CORNER_HANDLE.equals(o.getName()) && ob != null && !ob.isEmpty() && ob.contains(at)
				&& (long) ob.width * ob.height < area;
			if (smaller && DEBUG_MAP)
			{
				pickReason = "smaller overlay=" + o.getName() + " bounds=" + ob;
			}
			return smaller;
		}))
		{
			return null;
		}
		capturedMap = hit;
		return start;
	}

	/**
	 * The minimap drag on the client thread, before the block is laid out: a drag in progress moves the block live, a
	 * drop snaps it (canvas edges win, then our faces, 0 px) and saves its spot. A right press resets it immediately to the
	 * game's place. Owner 2026-12-13.
	 */
	private void minimapDragFrame(DetachedMinimap block, boolean movable)
	{
		SingleOrbDrag.MinimapMotion m = singleDrag.minimapMotion();
		if (m == null || !movable)
		{
			block.setLiveTarget(null);
			if (m != null && m.dropped)
			{
				singleDrag.completeMinimap(m);
			}
			return;
		}
		if (block.runeLiteSpotSaved())
		{
			// RuneLite's own minimap overlay has a spot for this layout (moved before, or caught in the old bug at the
			// top-left corner): it would force the container back every frame. The player is moving the minimap now, so
			// that spot is reset, as RuneLite's own Alt + right-click does, and the block takes over from where it is.
			resetCoreMinimapSpot(block.coreOverlayNow());
			block.setWanted(!block.runeLiteSpotSaved());
		}
		if (!m.dropped)
		{
			// a press that has not moved yet changes nothing (no jump on an Alt-click)
			block.setLiveTarget(m.click() ? null : m.topLeft);
			return;
		}
		if (m.click())
		{
			block.setLiveTarget(null);
			singleDrag.completeMinimap(m);
			return;
		}
		MapHit layout = block.shownAt() == null ? capturedMap : new MapHit(block);
		Rectangle shown = layout == null ? null : layout.block;
		java.awt.Dimension real = client.getRealDimensions();
		java.awt.Dimension canvas = real != null ? real : new java.awt.Dimension(client.getCanvasWidth(), client.getCanvasHeight());
		java.awt.Point at = new java.awt.Point(m.topLeft);
		if (DEBUG_MAP)
		{
			log.info("[SuperOrbsMinimap] drop target={} block={} decision={}", at, shown, shown == null ? "missing layout" : "save");
		}
		if (shown != null)
		{
			at = snapMinimap(layout, at, canvas);
			com.superorbs.layout.MinimapSpot spot = com.superorbs.layout.MinimapSpot.of(at, shown.getSize(), canvas);
			// Serialize the final write with a reset press. A frame can still hold an obsolete drop.
			synchronized (singleDrag)
			{
				if (!singleDrag.completeMinimap(m))
				{
					return;
				}
				block.setSpot(spot);
				if (configManager != null)
				{
					setMapConfig(SuperOrbsConfig.GROUP, MAP_KEY, spot.encode());
				}
			}
			log.debug("Minimap dropped at {} (spot {})", at, spot);
		}
		else
		{
			singleDrag.completeMinimap(m);
		}
		block.setLiveTarget(null);
		invalidateLayout();
	}

	/** Where the dropped block's container goes: its visible parts snapped as a dragged face is. */
	private java.awt.Point snapMinimap(MapHit layout, java.awt.Point topLeft, java.awt.Dimension canvas)
	{
		Rectangle shown = layout.block;
		Rectangle visible = null;
		for (Rectangle r : layout.parts)
		{
			if (visible == null)
			{
				visible = new Rectangle(r);
			}
			else
			{
				visible.add(r);
			}
		}
		if (visible == null)
		{
			visible = new Rectangle(shown);
		}
		Rectangle dropped = new Rectangle(topLeft.x + visible.x - shown.x, topLeft.y + visible.y - shown.y,
			visible.width, visible.height);
		// each face with its painted bands (rim, halo): a ring whose bands reach the minimap is given back to the game,
		// so "flush" is flush with what is painted
		List<Rectangle> faces = new ArrayList<>();
		for (Rectangle face : plannedFaces.values())
		{
			Rectangle painted = new Rectangle(face);
			int margin = OrbPainter.outerMargin(face);
			painted.grow(margin, margin);
			faces.add(painted);
		}
		Rectangle panel = sidePanel();
		if (panel != null)
		{
			faces.add(panel);
		}
		updateSnapScale();
		java.awt.Point snapped = singleSettle.snapBox(dropped, faces, canvas.width, canvas.height);
		return new java.awt.Point(topLeft.x + snapped.x - dropped.x, topLeft.y + snapped.y - dropped.y);
	}

	/** Alt + right-click on the minimap: back to the game's own place, every saved spot of it forgotten. */
	private void resetMinimapSpot(DetachedMinimap block, String coreName)
	{
		block.setSpot(null);
		block.setLiveTarget(null);
		if (configManager != null)
		{
			unsetMapConfig(SuperOrbsConfig.GROUP, MAP_KEY);
		}
		MinimapBlockOverlay h = minimapHandle;
		if (h != null && overlayManager != null && (h.getPreferredLocation() != null || h.getPreferredPosition() != null))
		{
			// an older drag of the handle (RuneLite's own drag before this plugin took the minimap drag over)
			overlayManager.resetOverlay(h);
			h.setPreferredLocation(null);
		}
		clearOverlaySpot("SuperOrbsMinimap");
		resetCoreMinimapSpot(coreName);
		resetCorner();
		log.debug("Minimap put back in the game's place");
		invalidateLayout();
	}

	/** Clear stale profile entries even if the overlay no longer has a preferred location. */
	private void clearOverlaySpot(String name)
	{
		if (configManager != null)
		{
			for (String suffix : new String[] {"_preferredLocation", "_preferredPosition", "_origin", "_originX", "_originY"})
			{
				configManager.unsetConfiguration(RUNELITE_GROUP, name + suffix);
			}
		}
	}

	private void resetCoreMinimapSpot(String name)
	{
		OverlayManager om = overlayManager;
		if (name == null)
		{
			return;
		}
		clearOverlaySpot(name);
		if (om == null)
		{
			readRuneLiteMinimapSpots();
			return;
		}
		Overlay[] core = {null};
		om.anyMatch(o ->
		{
			if (name.equals(o.getName()))
			{
				core[0] = o;
			}
			return false;
		});
		if (core[0] != null)
		{
			om.resetOverlay(core[0]);
		}
		readRuneLiteMinimapSpots();
		invalidateLayout();
	}
	static final String MINIMAP_MOVE_NOTE = "All-in-One Orbs: turn on Detached minimap (Layout) to move the minimap with Alt.";

	/** RuneLite's logical canvas point of a mouse event this listener sees ahead of Stretched Mode's translator. */
	java.awt.Point canvasPoint(java.awt.Point p)
	{
		Client c = client;
		if (c == null || !c.isStretchedEnabled())
		{
			return p;
		}
		java.awt.Dimension stretched = c.getStretchedDimensions();
		java.awt.Dimension real = c.getRealDimensions();
		if (stretched == null || real == null || stretched.width <= 0 || stretched.height <= 0)
		{
			return p;
		}
		// the same arithmetic as TranslateMouseListener
		return new java.awt.Point((int) (p.x / (stretched.width / real.getWidth())),
			(int) (p.y / (stretched.height / real.getHeight())));
	}

	private void registerSingleDrag()
	{
		if (DEBUG_MAP)
		{
			singleDrag.trace(this::traceMouse);
		}
		singleDrag.notOurs(this::altPressNotOurs);
		singleDrag.minimapPick(this::pickMinimap);
		singleDrag.onMinimapReset(() ->
		{
			DetachedMinimap block = minimapBlock;
			MapHit hit = capturedMap;
			if (block != null && hit != null)
			{
				resetMinimapSpot(block, hit.coreName);
			}
		});
		singleDrag.canvasPoint(this::canvasPoint);
		singleDrag.onHotkey(this::prioritizeDrag);
		prioritizeDrag();
	}

	// A plugin can insert a listener at zero after login. Restore raw input
	// order on the key event, before MouseManager starts dispatching the press.
	private synchronized void prioritizeDrag()
	{
		if (started && mouseManager != null)
		{
			mouseManager.unregisterMouseListener(singleDrag);
			// first of all, ahead of OverlayRenderer and of Stretched Mode's translator (we translate ourselves): a fixed
			// index behind the translator lands in front of it once another listener is put at the front
			mouseManager.registerMouseListener(0, singleDrag);
			if (DEBUG_MAP)
			{
				log.info("[SuperOrbsMinimap] registered SingleOrbDrag index=0");
			}
		}
	}

	/** RuneLite's resize band: an Alt-press this close inside a resizable overlay's edge resizes it (OverlayRenderer). */
	static final int RESIZE_EDGE = 5;

	/**
	 * A bar's resize band, left to RuneLite (Alt-drag there resizes it, OverlayRenderer's 5 px). RuneLite's box is the
	 * face (owner live 2026-12-12), so only a side long enough keeps a band: a bar's ends resize its length, and its
	 * long sides only when it is thick enough to leave a wide strip for moving (so a thin bar always moves).
	 */
	static boolean inResizeBand(Rectangle face, java.awt.Point at)
	{
		int min = 4 * RESIZE_EDGE + 4;
		int dx = face.width >= min ? RESIZE_EDGE : 0;
		int dy = face.height >= min ? RESIZE_EDGE : 0;
		return at.x < face.x + dx || at.x >= face.x + face.width - dx || at.y < face.y + dy
			|| at.y >= face.y + face.height - dy;
	}

	SingleOrbOverlay pickSingleOrb(java.awt.Point at)
	{
		if (!started || client == null || client.getGameState() != GameState.LOGGED_IN || client.isMenuOpen())
		{
			return null;
		}
		Map<Orb, Rectangle> visible = appliedRings;
		for (Overlay overlay : overlayView)
		{
			if (overlay instanceof SingleOrbOverlay && overlay.isMovable())
			{
				SingleOrbOverlay single = (SingleOrbOverlay) overlay;
				Rectangle ring = single.lastBounds().get(single.anchorOrb());
				if (ring != null && ring.equals(visible.get(single.anchorOrb()))
					&& appliedShape.containsPixel(ring, at.x, at.y, ring.width / 2.0))
				{
					if (single.isResizable() && inResizeBand(ring, at))
					{
						continue;
					}
					return single;
				}
			}
		}
		return null;
	}

	@Subscribe
	public void onFocusChanged(net.runelite.api.events.FocusChanged event)
	{
		if (!event.isFocused())
		{
			singleDrag.hotkey().focusLost();
			singleDrag.cancel();
		}
	}

	@Inject
	Client client;

	@Inject
	ClientThread clientThread;

	@Inject
	KeyManager keyManager;

	@Inject
	net.runelite.client.input.MouseManager mouseManager;

	@Inject
	net.runelite.client.plugins.PluginManager pluginManager;

	/** Plugins that move or hide the same orb widgets; two of them at once undo each other (spec R2). */
	static final String COMPACT_ORBS = "Compact Orbs";
	static final String INTERFACE_LAYOUT = "Interface Layout";
	static final String ORB_HIDER = "Orb Hider";
	static final String MOVABLE_ORBS = "Movable Orbs";
	static final String ORB_ONLY = "Orb Only";
	static final String ORB_MOVER = "Orb Mover";
	static final String CLICK_MINIMAP_ORBS = "Click Minimap Orbs";
	static final String MINIMAP_CUSTOMIZER = "Minimap Customizer";
	static final String[] CONFLICTS = {COMPACT_ORBS, INTERFACE_LAYOUT, ORB_HIDER, MOVABLE_ORBS, ORB_ONLY,
		ORB_MOVER, CLICK_MINIMAP_ORBS, MINIMAP_CUSTOMIZER};
	/** The enabled conflicting plugin, or null; checked about once a second. */
	private volatile String conflicting;
	private volatile boolean checkConflictsSoon;
	private final Set<String> warnedConflicts = new java.util.HashSet<>();

	/** A left click on a ring that would reach the game world is consumed (spec R3). */
	private volatile ClickGuard clickGuard;
	/** The rings applied (verified) in the last widget pass: the hover cue and the tooltips read them. */
	private volatile Map<Orb, Rectangle> appliedRings = new EnumMap<>(Orb.class);
	/** Every face planned in the last frame, also one skipped for a moment (the minimap drag snaps to these). */
	private volatile Map<Orb, Rectangle> plannedFaces = new EnumMap<>(Orb.class);
	private volatile OrbShape appliedShape = OrbShape.CIRCLE;
	private OrbLook frameLook = OrbLook.RINGS;

	@Inject
	ItemManager itemManager;

	/** RuneLite's notifier: the low-prayer notification goes through it. */
	@Inject
	Notifier notifier;

	/** Task 11: the game's sprites (the quick-prayer icons); null outside RuneLite. */
	@Inject
	net.runelite.client.game.SpriteManager spriteManager;
	/** Every game sprite we draw, a resource pack's override first (owner live play: the pack's compass). */
	private volatile com.superorbs.render.GameSprites gameSprites;
	/** Task 11: the rings' hover boxes; null until startUp has a client. */
	private volatile com.superorbs.overlay.OrbTooltips tooltips;

	/** Remembers whether prayer was low at the last frame, so the notification fires once per crossing. */
	private final LowPrayerNotice lowPrayerNotice = new LowPrayerNotice();
	/** Task 9: the prayer orb's "Remind me here" entry (the quick-prayers reminder's regions). */
	private volatile com.superorbs.prayer.ReminderMenu reminderMenu;
	/** Task 9: the optional screen cues (quick-prayers tint, regen-potion text); off unless ticked, under the interface. */
	private final List<Overlay> screenCues = new ArrayList<>();

	/** Keeps the game's own orbs invisible and clickable under the rings; null until startUp has a client. */
	private volatile NativeOrbs nativeOrbs;
	private volatile GameParts gameParts;
	/** "Detached minimap": the game's minimap block, moved inside the native orbs' cycle; null until startUp has a client. */
	private volatile DetachedMinimap minimapBlock;
	/** its drag handle, registered only while the option is on */
	private MinimapBlockOverlay minimapHandle;
	/** last logged state of the detached-minimap gate (debug log only) */
	private int lastMinimapGate = -1;
	private volatile boolean handleRegistered;
	/** RuneLite's own minimap overlays, taken out while the block is detached (Compact Orbs does the same) */
	/**
	 * Plugins that draw their own ring where the game's orb used to be (it floats beside our ring once the orb moved);
	 * All-in-One Orbs shows the same timers. Live check 2026-12-12 added Overheal Save.
	 */
	private static final String RING_NOTE = " draws its ring where the game's orb used to be."
		+ " Switch it off: All-in-One Orbs shows the same timer.";
	/**
	 * Compass Quadrants also promotes the compass's Look options and draws over the compass. While our compass ring is
	 * on, ours wins: our PostMenuSort runs after its (priority -2), so the wedge under our ring decides; the note asks
	 * to switch it off because its drawing lands on our ring. With our compass ring off it works alone.
	 */
	private static final String COMPASS_QUADRANTS = "Compass Quadrants";
	static final String QUICK_PRAYER_PREVIEW = "Quick Prayer Preview";
	/** The plugin "Quick Prayer Preview" is built in now (owner 2026-12-12): both on would show the icons twice. */
	static final String QUICK_PRAYER_PREVIEW_NOTE = " is built in here as Quick prayer preview (same choices)."
		+ " You can switch that plugin off.";
	private static final Map<String, String> MIX_NOTES = Map.of("Prayer Drain Timer", RING_NOTE, "LITE Regen Meter", RING_NOTE,
		"Regeneration Meter", RING_NOTE, "Overheal Save", RING_NOTE, COMPASS_QUADRANTS,
		" also handles compass clicks and draws over the compass ring. Switch it off: All-in-One Orbs has the same"
			+ " wedges in its Compass settings.", QUICK_PRAYER_PREVIEW, QUICK_PRAYER_PREVIEW_NOTE);
	private static final Set<String> MIX_PLUGINS = MIX_NOTES.keySet();
	private final Set<String> warnedMixPlugins = new java.util.HashSet<>();
	private boolean checkMixPlugins;
	/** layout scripts currently running (client thread only) */
	private int layoutDepth;
	private int xpDropsEnabled = -1;
	private long xpRetriesThrough;
	private final Set<Orb> pendingXpRecovery = EnumSet.noneOf(Orb.class);
	private final Map<Overlay, DefaultKey> defaultKeys = new java.util.IdentityHashMap<>();
	private final Map<String, CanvasPlacement> canvasPositions = new java.util.concurrent.ConcurrentHashMap<>();
	private final Map<Overlay, java.awt.Point> defaults = new java.util.IdentityHashMap<>();
	/** Single rings ("Move orbs as a group" off) never drawn on each other (owner round 1, A1). */
	private final com.superorbs.overlay.SingleSettle singleSettle = new com.superorbs.overlay.SingleSettle();
	/** Counts BeforeRender frames; the overlays stamp the frame in which each ring painted without an error. */
	private volatile long frameNo;
	/** The game's own orbs are kept (handed back) up to this frame after an error in our widget work. */
	private volatile long holdOffUntil;
	private volatile StateBuilder builder;
	private volatile MinimapToggle minimapToggle;
	private volatile com.superorbs.overlay.MinimapEyeOverlay minimapEye;
	/** True while "Hide orbs with the side panel" has the orbs away (set on the client thread, read by the overlays). */
	private volatile boolean hiddenWithSidePanel;
	private Set<GameParts.Part> lastHiddenParts;
	/** True while this plugin flips "Hide minimap" itself (hotkey / menu): that is not an edit of the preset. */
	private boolean quickToggle;

	/** The game-tick clock behind the flick line; fed by onGameTick, read by the state builder each frame. */
	private final FlickClock flickClock = new FlickClock();
	/** The time source of that clock: the same milliseconds the overlays pass to the state source. */
	private java.util.function.LongSupplier clock = com.superorbs.render.OrbPainter::monotonicMillis;

	/** Test seam: the milliseconds the tick clock, the overlays and the states see as "now". */
	void useClock(java.util.function.LongSupplier c)
	{
		clock = c;
	}

	private static final OrbStateSource NOTHING = (o, nowMs) -> Optional.empty();

	/** Reads the game on the client thread and runs the timers; null until startUp has a client. */
	private volatile VitalsCollector vitals;

	/** The live orb states (built from the collector's snapshot); nothing until startUp has a client. */
	private volatile OrbStateSource stateSource = NOTHING;
	/**
	 * Fixed mode: orbs whose ring must not be drawn because it cannot sit on the game's own orb (no home seen yet, or
	 * the box could not be placed). The game's orb shows at home instead; never both, never a display-only ring.
	 */
	private volatile Set<Orb> ringBlocked = EnumSet.noneOf(Orb.class);
	/** Review 2, item 4: the rings an open interface covers this pass. */
	private Set<Orb> coveredNow = EnumSet.noneOf(Orb.class);
	/** true while the overlays are built for fixed mode (one ring per game orb, pinned on it) */
	private boolean builtFixed;
	/**
	 * Review 2, item 5: whether the overlays were built as one group, set with the overlay list. RuneLite writes a
	 * setting before it posts the change, so a frame between the two must follow the overlays it has, not the setting.
	 */
	private volatile boolean builtGrouped;
	private Set<Orb> mapControls = EnumSet.noneOf(Orb.class);

	/** What the overlays ask: the live source, but nothing while the side panel has the orbs away. */
	private final OrbStateSource overlaySource = (o, nowMs) ->
	{
		if (hiddenWithSidePanel || conflicting != null || frameNo < holdOffUntil || ringBlocked.contains(o))
		{
			return Optional.empty();
		}
		return stateSource.state(o, nowMs);
	};

	private java.awt.image.BufferedImage mapControlIcon(Orb orb)
	{
		NativeOrbs widgets = nativeOrbs;
		int sprite = widgets == null ? -1 : widgets.mapSprite(orb);
		com.superorbs.render.GameSprites sprites = gameSprites;
		if (sprites == null || sprite < 0)
		{
			return null;
		}
		try
		{
			return sprites.get(sprite);
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.reportAlone(log, "the " + orb + " sprite", ex);
			return null;
		}
	}

	private Optional<OrbState> mapControlState(Orb orb)
	{
		if (orb != Orb.COMPASS)
		{
			// A transparent overlay still participates in placement, dragging and the frame ledger.
			return Optional.of(OrbState.builder().orb(orb).look(frameLook).build());
		}
		java.awt.image.BufferedImage art = mapControlIcon(orb);
		if (art == null)
		{
			return Optional.empty();
		}
		double angle = orb == Orb.COMPASS ? compassAngle() : 0;
		int compassDiameter = orb == Orb.COMPASS ? nativeOrbs.compassDiameter() : 0;
		com.superorbs.render.CompassWedges wedges = orb == Orb.COMPASS ? compassWedges(angle) : null;
		com.superorbs.model.CompassFace face = config.compassFace();
		boolean gameImage = orb == Orb.COMPASS && face == com.superorbs.model.CompassFace.GAME;
		boolean gameArt = orb == Orb.COMPASS && (OrbShape.forLook(frameLook) == OrbShape.CIRCLE || gameImage);
		if (wedges != null && gameArt && gameSprites.overridden(net.runelite.api.gameval.SpriteID.COMPASS))
		{
			// live (pack-lite-ui): a pack's compass has its own letters; it is drawn untouched, the wedges still work
			wedges = wedges.withoutLetters();
		}
		if (wedges != null && wedges.allLetters && gameArt)
		{
			// the game's art keeps its needle and ticks; its lone N gives way to the four letters
			art = com.superorbs.render.CompassWedges.withoutNorthLetter(art);
		}
		OrbState.Builder state = OrbState.builder().orb(orb).look(frameLook).rim(config.rim()).compassWedges(wedges)
			.mapBackground(frameLook == OrbLook.CLASSIC ? gameSprites.get(net.runelite.api.SpriteID.MINIMAP_ORB_EMPTY) : null)
			.icon(art).iconRotation(angle).compassDiameter(compassDiameter).solidBorder(true)
			.compassLetters(orb == Orb.COMPASS && face == com.superorbs.model.CompassFace.LETTERS)
			.compassGameImage(gameImage);
		return Optional.of(OrbColours.apply(config, orb, state, null).build());
	}

	/** Match Perspective.localToMinimap: north rotates toward screen right as the minimap yaw increases (radians). */
	private double compassAngle()
	{
		return (client.getCameraYawTarget() & 0x3fff) * net.runelite.api.Perspective.UNIT14;
	}

	private static final java.awt.Color DEFAULT_NORTH_LETTER = new java.awt.Color(0xFF640000, true);
	private static final java.awt.Color DEFAULT_LETTER = new java.awt.Color(0xFF000000, true);

	/** What the compass ring draws for its wedges and letters this frame; null when none of it is on. */
	private com.superorbs.render.CompassWedges compassWedges(double angle)
	{
		boolean click = config.compassWedges();
		boolean letters = config.compassAllLetters();
		if (!click && !letters)
		{
			return null;
		}
		int hovered = click ? wedgeHover : -1;
		com.superorbs.model.WedgeGuides mode = config.compassWedgeGuides();
		boolean guides = click && (mode == com.superorbs.model.WedgeGuides.ALWAYS
			|| mode == com.superorbs.model.WedgeGuides.ON_HOVER && hovered >= 0);
		java.awt.Color north = config.compassNorthLetterColour();
		java.awt.Color other = config.compassLetterColour();
		boolean custom = !DEFAULT_NORTH_LETTER.equals(north) || !DEFAULT_LETTER.equals(other);
		return new com.superorbs.render.CompassWedges(hovered, guides, click && config.compassWedgeShade(),
			!click || config.compassWedgesFollow(), angle, letters, config.compassWedgeLineColour(),
			config.compassWedgeShadeColour(), north, other, config.compassNorthMarkColour(), custom);
	}

	/**
	 * Tester 2026-12-12 ("nothing outside the face is the orb"): a status orb's button is its face's whole box, so on a
	 * round or rounded face the box corners lie off the face. A left press there is already taken by the click guard;
	 * here the game's own entries of that orb's button leave the menu (no orb option on a right-click there either).
	 * Only while the menu is closed, only the game's widget options of that button; client thread, after the sort.
	 */
	private void dropOffFaceOrbEntries()
	{
		NativeOrbs n = nativeOrbs;
		if (n == null || client.isMenuOpen())
		{
			return;
		}
		net.runelite.api.Point m = client.getMouseCanvasPosition();
		if (m == null)
		{
			return;
		}
		Orb off = null;
		for (Orb o : Orb.STATUS_ORBS)
		{
			Rectangle face = appliedRings.get(o);
			if (face != null && face.contains(m.getX(), m.getY()) && n.coversWholeFace(o)
				&& !appliedShape.containsPixel(face, m.getX(), m.getY(), face.width / 2.0))
			{
				off = o;
				break;
			}
		}
		if (off == null)
		{
			return;
		}
		net.runelite.api.Menu menu = client.getMenu();
		net.runelite.api.MenuEntry[] entries = menu == null ? null : menu.getMenuEntries();
		if (entries == null || entries.length == 0)
		{
			return;
		}
		java.util.function.IntPredicate own = ownButton(off);
		List<net.runelite.api.MenuEntry> kept = new ArrayList<>(entries.length);
		for (net.runelite.api.MenuEntry e : entries)
		{
			net.runelite.api.MenuAction t = e.getType();
			if (!((t == net.runelite.api.MenuAction.CC_OP || t == net.runelite.api.MenuAction.CC_OP_LOW_PRIORITY)
				&& own.test(e.getParam1())))
			{
				kept.add(e);
			}
		}
		if (kept.size() != entries.length)
		{
			menu.setMenuEntries(kept.toArray(new net.runelite.api.MenuEntry[0]));
		}
	}

	/** The compass wedge under the pointer while its left click faces that way (client thread), or -1. */
	private volatile int wedgeHover = -1;

	/**
	 * Compass Quadrants' click (owner 2026-12-12): over our compass ring, where the left click is the game's compass
	 * button moved under it, the game's own "Look X" option of the wedge under the pointer becomes the left click.
	 * Nothing is added; the right-click menu keeps all four. Runs after the menu is sorted.
	 */
	private void promoteWedge()
	{
		int hovered = -1;
		try
		{
			Rectangle ring = appliedRings.get(Orb.COMPASS);
			if (ring == null || !config.compassWedges() || client.isMenuOpen())
			{
				return;
			}
			net.runelite.api.Point m = client.getMouseCanvasPosition();
			net.runelite.api.Menu menu = client.getMenu();
			if (m == null || menu == null || !appliedShape.containsPixel(ring, m.getX(), m.getY(), ring.width / 2.0))
			{
				return;
			}
			net.runelite.api.MenuEntry[] entries = menu.getMenuEntries();
			java.util.function.IntPredicate own = ownButton(Orb.COMPASS);
			if (!hasGameOrbOption(entries, own))
			{
				return; // the left click here is not the compass's (another interface, or the dead rim)
			}
			double rotation = config.compassWedgesFollow() ? compassAngle() : 0;
			hovered = com.superorbs.render.CompassWedges.quadrant(m.getX() - ring.getCenterX(), m.getY() - ring.getCenterY(),
				rotation);
			String wanted = com.superorbs.render.CompassWedges.LOOK_OPTIONS[hovered];
			int last = entries.length - 1;
			for (int i = last; i >= 0; i--)
			{
				net.runelite.api.MenuEntry e = entries[i];
				net.runelite.api.MenuAction type = e.getType();
				if (wanted.equals(net.runelite.client.util.Text.removeTags(e.getOption())) && own.test(e.getParam1())
					// only the game's own compass entries, never another plugin's entry with the same text (review 2)
					&& (type == net.runelite.api.MenuAction.CC_OP || type == net.runelite.api.MenuAction.CC_OP_LOW_PRIORITY))
				{
					if (i != last)
					{
						entries[i] = entries[last];
						entries[last] = e;
						for (net.runelite.api.MenuEntry moved : new net.runelite.api.MenuEntry[] {entries[i], e})
						{
							if (moved.getType() == net.runelite.api.MenuAction.CC_OP_LOW_PRIORITY)
							{
								moved.setType(net.runelite.api.MenuAction.CC_OP);
							}
						}
						menu.setMenuEntries(entries);
					}
					return;
				}
			}
		}
		finally
		{
			wedgeHover = hovered;
		}
	}

	private final List<Overlay> overlays = new ArrayList<>();
	/**
	 * An immutable copy of {@link #overlays}, published after each rebuild. Readers that may run off the client thread
	 * (the click guard's mousePressed on the AWT thread, the tooltips, the minimap menu) iterate this, never the list
	 * being rebuilt, so a rebuild cannot throw inside a click (final review, drawnNow thread clash).
	 */
	private volatile List<Overlay> overlayView = java.util.Collections.emptyList();
	private volatile boolean started;

	/** True while this plugin writes a preset's values, so its own writes never flip the preset to Custom. */
	private boolean writingPreset;

	@Provides
	SuperOrbsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SuperOrbsConfig.class);
	}

	@Override
	protected synchronized void startUp()
	{
		seeProfileStamp();
		migratePrayerTimeLine();
		migrateShowIcons();
		cornerChecked = false;
		migrateMinimapOption();
		if (config != null && config.resetColours())
		{
			resetColours();
		}
		pendingProfile.set(null);
		faceBoxChecked.clear();
		started = true;
		hoverGlow = config == null || config.hoverGlow();
		if (sidebar != null)
		{
			sidebar.start(() -> clientThread.invokeLater(() -> Failsafe.quietly(this::copyBugReport)));
		}
		mapControls = EnumSet.noneOf(Orb.class);
		xpDropsEnabled = -1;
		xpRetriesThrough = 0;
		pendingXpRecovery.clear();
		warnedMixPlugins.clear();
		coveredNoted.clear();
		checkMixPlugins = true;
		layoutDepth = 0;
		conflicting = null;
		checkConflictsSoon = true;
		warnedConflicts.clear();
		canvasPositions.clear();
		frameNo = 0;
		holdOffUntil = 0;
		Failsafe.resetLog();
		watchdog.reset();
		distrusted.clear();
		forgetFaults();
		failedSig.clear();
		dryOk.clear();
		retryWait.clear();
		failedAt.clear();
		doubtLogged.clear();
		DetachedMinimap block = null;
		gameSprites = client == null ? null : new com.superorbs.render.GameSprites(client, () -> spriteManager);
		if (client != null)
		{
			NativeOrbs n = new NativeOrbs(client, spriteManager);
			block = new DetachedMinimap(client);
			n.setDetachedMinimap(block);
			nativeOrbs = n;
			gameParts = new GameParts(client);
			gameParts.hiddenByOurOrbs(n::hidesForReal);
			// review 2: while the game restricts the minimap (Barrows and the like) it is never given back from a frame pass
			gameParts.gameMayHideMinimap(() -> client.getVarbitValue(net.runelite.api.gameval.VarbitID.MINIMAP_STATE) != 0);
		}
		minimapBlock = block;
		if (client != null)
		{
			// reads the worn items itself on its first refresh on the client thread (started mid-session: no event)
			VitalsCollector v = new VitalsCollector(client, this::prayerBonus);
			v.useFrames(() -> frameNo);
			vitals = v;
			com.superorbs.overlay.OrbIcons icons = new com.superorbs.overlay.OrbIcons(client, gameSprites);
			StateBuilder sb = new StateBuilder(config, v::snapshot, flickClock).frames(() -> frameNo).trainer(flickTrainer)
				.useFrameLook(() -> frameLook)
				.icons(icons::icon)
				.classicSprites(new com.superorbs.overlay.ClassicOrbSprites(icons, gameSprites, config));
			builder = sb;
			stateSource = (orb, now) -> orb.isMapControl() ? mapControlState(orb) : sb.state(orb, now);
		}
		tooltips = client == null ? null : new com.superorbs.overlay.OrbTooltips(config, client, this::hoverLevel,
			this::ringDrawnNow, this::tooltipObstacles, this::dangerous, () -> clock.getAsLong(),
			() -> vitals == null ? null : vitals.snapshot(), new com.superorbs.overlay.QuickPrayerIcons(gameSprites),
			this::enduranceCharges, () -> Failsafe.force("tooltip"), () -> appliedShape);
		if (tooltips != null)
		{
			tooltips.usePreview(() ->
			{
				net.runelite.client.config.RuneLiteConfig core = runeLiteConfig();
				return core == null || core.tooltipPosition() == net.runelite.client.config.TooltipPositionType.UNDER_CURSOR;
			}, () ->
			{
				net.runelite.client.config.RuneLiteConfig core = runeLiteConfig();
				java.awt.Color c = core == null ? null : core.overlayBackgroundColor();
				return c == null ? net.runelite.client.ui.overlay.components.ComponentConstants.STANDARD_BACKGROUND_COLOR : c;
			}, panel ->
			{
				net.runelite.client.ui.overlay.tooltip.TooltipManager t = tooltipManager;
				if (t == null)
				{
					return false;
				}
				t.add(new net.runelite.client.ui.overlay.tooltip.Tooltip(panel));
				return true;
			});
			overlayManager.add(tooltips);
			overlayManager.add(coreShield);
			coreShieldAdded = true;
			if (mouseManager != null)
			{
				mouseManager.registerMouseListener(tooltips.presses());
			}
		}
		DetachedMinimap b = block;
		minimapHandle = new MinimapBlockOverlay(() -> b == null ? null : b.size());
		minimapHandle.useCanvasPlacement(trackCanvasPosition(minimapHandle));
		if (b != null)
		{
			b.setHandle(minimapHandle);
		}
		handleRegistered = false;
		syncMinimapHandle();
		readRuneLiteMinimapSpots();
		readMinimapSpot();
		hiddenWithSidePanel = false;
		graceTicks = 0;
		needGrace = false;
		clickGuard = client == null ? null : new ClickGuard(client);
		if (clickGuard != null)
		{
			clickGuard.onCoveredClick(this::coveredClick);
		}
		if (mouseManager != null && clickGuard != null)
		{
			mouseManager.registerMouseListener(clickGuard);
		}
		registerSingleDrag();
		if (keyManager != null)
		{
			keyManager.registerKeyListener(singleDrag.hotkey());
		}
		reminderMenu = client == null ? null : new com.superorbs.prayer.ReminderMenu(client,
			() -> conflicting == null && config.quickPrayerReminder(),
			config::reminderRegions, v -> configManager.setConfiguration(SuperOrbsConfig.GROUP, "reminderRegions", v));
		minimapToggle = new MinimapToggle(client, clientThread,
			() -> conflicting == null ? config.minimapToggleKey() : net.runelite.client.config.Keybind.NOT_SET,
			() -> config.minimapToggleMenu(), () -> drawnOrbs(false), this::flipMinimap, () -> appliedShape);
		// owner 2026-12-12 ("easily unhidable for others"): the entries say what they do, on every ring and control
		minimapToggle.minimapHidden(() -> config.hideMinimap());
		minimapToggle.worldMapOrb(() -> config.hideWorldMap(), this::showWorldMapOrb);
		minimapToggle.hideWorldMap(() -> setHidden("hideWorldMap", true), () -> partAreas(Orb.WORLD_MAP,
			com.superorbs.nativeorbs.GameParts.Part.WORLD_MAP));
		minimapToggle.xpOrb(() -> config.hideXpOrb(), hide -> setHidden("hideXpOrb", hide), () -> partAreas(Orb.XP_ORB,
			com.superorbs.nativeorbs.GameParts.Part.XP_ORB));
		hiddenPartNotes.clear();
		hiddenNoteCheck = true;
		if (keyManager != null)
		{
			keyManager.registerKeyListener(minimapToggle.hotkey());
		}
		registerOverlays();
		if (client != null)
		{
			overlayManager.add(ringPresentation);
		}
		if (drawManager != null)
		{
			drawManager.registerEveryFrameListener(drawComplete);
		}
		syncMinimapEye();
		syncOverheads();
		syncScreenCuesSafely();
		startFlickTools();
	}

	/**
	 * The optional screen cues exist only while their tick box is on (both off by default): nothing is registered,
	 * drawn or checked for a player who never asked for them.
	 */
	/** Fail alone (review M3): a cue that cannot be set up is left out; the orbs, start-up and settings go on. */
	private void syncScreenCuesSafely()
	{
		try
		{
			syncScreenCues();
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.report(log, "the screen cues", ex);
		}
	}

	private synchronized void syncScreenCues()
	{
		boolean tint = config.reminderTint() && client != null;
		boolean text = config.regenPotionBanner();
		for (Overlay o : screenCues)
		{
			Failsafe.quietly(() -> overlayManager.remove(o));
		}
		screenCues.clear();
		Failsafe.force("screenCues");
		if (tint)
		{
			screenCues.add(new com.superorbs.prayer.ReminderTintOverlay(client, () ->
			{
				StateBuilder sb = builder;
				return sb != null && sb.reminderTintDue();
			}));
		}
		if (text)
		{
			screenCues.add(new com.superorbs.prayer.RegenPotionBanner(() ->
			{
				StateBuilder sb = builder;
				return sb != null && sb.regenPotionBannerDue();
			}));
		}
		for (Overlay o : screenCues)
		{
			overlayManager.add(o);
		}
	}

	@Override
	protected synchronized void shutDown()
	{
		started = false;
		if (sidebar != null)
		{
			sidebar.stop();
		}
		// the game's own orbs first (spec R2): nothing below may stand between the player and them. The events are
		// already unregistered, so this and the queued copy are the last chance.
		NativeOrbs n = nativeOrbs;
		GameParts g = gameParts;
		nativeOrbs = null;
		gameParts = null;
		if (n != null || g != null)
		{
			Runnable undo = () ->
			{
				if (n != null)
				{
					Failsafe.quietly(n::reset);
				}
				if (g != null)
				{
					Failsafe.quietly(g::restoreAll);
				}
			};
			// best effort twice: now when this is the client thread, and queued (a half-failed first try is finished there)
			if (clientThread == null || client == null || client.isClientThread())
			{
				Failsafe.quietly(undo);
			}
			if (clientThread != null)
			{
				Failsafe.quietly(() -> clientThread.invokeLater(undo));
			}
		}
		reminderMenu = null;
		com.superorbs.overlay.OrbTooltips tips = tooltips;
		tooltips = null;
		if (tips != null)
		{
			Failsafe.quietly(() -> overlayManager.remove(tips));
			if (mouseManager != null)
			{
				Failsafe.quietly(() -> mouseManager.unregisterMouseListener(tips.presses()));
			}
		}
		Failsafe.quietly(this::syncMinimapEye);
		Failsafe.quietly(this::syncOverheads);
		MinimapToggle t = minimapToggle;
		minimapToggle = null;
		if (t != null && keyManager != null)
		{
			Failsafe.quietly(() -> keyManager.unregisterKeyListener(t.hotkey()));
		}
		if (mouseManager != null)
		{
			Failsafe.quietly(() -> mouseManager.unregisterMouseListener(singleDrag));
		}
		if (keyManager != null)
		{
			Failsafe.quietly(() -> keyManager.unregisterKeyListener(singleDrag.hotkey()));
		}
		singleDrag.hotkey().focusLost();
		singleDrag.cancel();
		coreShield.cover(null);
		shownMinimapCover = null;
		if (coreShieldAdded)
		{
			coreShieldAdded = false;
			Failsafe.quietly(() -> overlayManager.remove(coreShield));
		}
		ClickGuard guard = clickGuard;
		clickGuard = null;
		if (guard != null)
		{
			Failsafe.quietly(guard::clear);
			if (mouseManager != null)
			{
				Failsafe.quietly(() -> mouseManager.unregisterMouseListener(guard));
			}
		}
		hiddenWithSidePanel = false;
		clearGuard();
		vitals = null;
		stateSource = NOTHING;
		Failsafe.quietly(this::removeOverlays);
		if (client != null)
		{
			Failsafe.quietly(() -> overlayManager.remove(ringPresentation));
		}
		if (drawManager != null)
		{
			Failsafe.quietly(() -> drawManager.unregisterEveryFrameListener(drawComplete));
		}
		for (Overlay o : screenCues)
		{
			Failsafe.quietly(() -> overlayManager.remove(o));
		}
		screenCues.clear();
		Failsafe.quietly(this::stopFlickTools);
		Failsafe.quietly(this::syncMinimapHandle);
		mapHit = null;
		capturedMap = null;
		minimapBlock = null;
		Failsafe.quietly(com.superorbs.render.OrbPainter::clearCaches);
	}

	@Subscribe(priority = -2)
	public void onBeforeRender(BeforeRender e)
	{
		frameWrites = 0;
		verifyPresentation(frameNo);
		// a frame never starts inside a script, so a depth above 0 here means a layout script's Post was lost
		layoutDepth = 0;
		frameNo++;
		// The client thread owns migration and seeding, including the first frame after a profile switch.
		migrateSingles();
		if (checkConflictsSoon || frameNo % CONFLICT_CHECK_FRAMES == 1)
		{
			checkConflicts();
		}
		VitalsCollector v = vitals;
		if (v != null)
		{
			// a fresh reading each frame: run on/off, prayers and the spec switch show at once, not a tick later
			try
			{
				Failsafe.force("refresh");
				v.refresh();
				notifyLowPrayer(v.snapshot());
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.report(log, "the per-frame read", ex);
				// nothing is drawn from a read that failed (no fresh numbers): the game's orbs come back now, before the
				// widget work could hide them, so no frame has neither
				restoreNativeInterface(true);
				return;
			}
		}
		boolean timing = config != null && config.debugFrameTiming();
		int before = WidgetWrites.count();
		long start = timing ? System.nanoTime() : 0;
		updateNativeWidgets();
		frameWrites = WidgetWrites.count() - before;
		if (timing)
		{
			layoutNanos += System.nanoTime() - start;
			layoutWrites += frameWrites;
			if (++timedFrames == 600)
			{
				log.info("Orb layout over 600 frames averaged {} ns and {} widget writes per frame",
					layoutNanos / timedFrames, (double) layoutWrites / timedFrames);
				resetTiming();
			}
		}
		else if (timedFrames != 0)
		{
			resetTiming();
		}
	}

	int frameWrites;
	private int timedFrames;
	private long layoutNanos;
	private long layoutWrites;

	private void resetTiming()
	{
		timedFrames = 0;
		layoutNanos = 0;
		layoutWrites = 0;
	}

	private void onDrawComplete()
	{
		long frame = frameNo;
		if (client.isClientThread())
		{
			verifyPresentation(frame);
		}
		else if (clientThread != null)
		{
			clientThread.invokeLater(() -> verifyPresentation(frame));
		}
	}

	/** If an entire presentation pass was missed, clear the invisible widgets before another pass can run. */
	synchronized void verifyPresentation(long frame)
	{
		if (!started || frame != frameNo || appliedRings.isEmpty())
		{
			return;
		}
		for (Orb orb : appliedRings.keySet())
		{
			if (ringDrawnNow(orb) == null)
			{
				handBack();
				return;
			}
		}
	}

	/** Task 11: where the ring was painted in this frame, if it was and it is a verified ring; null otherwise. */
	private Rectangle ringDrawnNow(Orb o)
	{
		if (!appliedRings.containsKey(o))
		{
			return null;
		}
		for (Overlay ov : overlayView)
		{
			if (ov instanceof OrbBounds && ((OrbBounds) ov).drawnFrame(o) == frameNo)
			{
				Rectangle r = ((OrbBounds) ov).lastBounds().get(o);
				if (r != null)
				{
					return r;
				}
			}
		}
		return null;
	}

	/** Ring of endurance charges as core Run Energy keeps them in the RuneScape profile; null when unknown. */
	private Integer enduranceCharges()
	{
		ConfigManager m = configManager;
		return m == null ? null : m.getRSProfileConfiguration("runenergy", "ringOfEnduranceCharges", Integer.class);
	}

	/** The optional "Low prayer notification": once when prayer falls low (the flash's rule), again after a re-arm. */
	private void notifyLowPrayer(Vitals v)
	{
		boolean low = v != null && v.loggedIn && StateBuilder.lowPrayer(v.prayer, v.prayerMax, config.lowPrayerAt());
		if (lowPrayerNotice.crossed(config.lowPrayerNotify(), low) && notifier != null)
		{
			notifier.notify("Your prayer points are low (" + v.prayer + ").");
		}
	}

	/**
	 * Equipment prayer bonus of one item, as core Prayer and Prayer Drain Timer read it; {@link
	 * VitalsCollector#UNKNOWN_BONUS} when RuneLite has no stats for it (the drain counts it as 0, the hover box says so).
	 */
	private int prayerBonus(int itemId)
	{
		ItemManager m = itemManager;
		ItemStats st = m == null ? null : m.getItemStats(itemId);
		return st == null || st.getEquipment() == null ? VitalsCollector.UNKNOWN_BONUS : st.getEquipment().getPrayer();
	}

	/** Second review m12: poison, venom, disease and heal splats do not hide the hover boxes (they are no attack). */
	static boolean isAttackSplat(int type)
	{
		return type != net.runelite.api.HitsplatID.POISON && type != net.runelite.api.HitsplatID.VENOM
			&& type != net.runelite.api.HitsplatID.DISEASE && type != net.runelite.api.HitsplatID.DISEASE_BLOCKED
			&& type != net.runelite.api.HitsplatID.HEAL;
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied e)
	{
		if (e.getActor() != null && e.getActor() == client.getLocalPlayer() && e.getHitsplat() != null
			&& isAttackSplat(e.getHitsplat().getHitsplatType()))
		{
			lastPlayerHitTick = tickNo;
		}
		VitalsCollector v = vitals;
		if (v != null)
		{
			v.onHitsplatApplied(e);
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath e)
	{
		VitalsCollector v = vitals;
		if (v != null)
		{
			v.onActorDeath(e);
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged e)
	{
		VitalsCollector v = vitals;
		if (v != null)
		{
			v.onItemContainerChanged(e);
		}
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged e)
	{
		VitalsCollector v = vitals;
		if (v != null)
		{
			v.onVarbitChanged(e);
		}
	}

	/** Like Interface Layout: take our changes back before the game lays the interface out. */
	@Subscribe(priority = 2)
	public void onScriptPreFired(ScriptPreFired e)
	{
		if (checkConflictsSoon)
		{
			checkConflicts();
		}
		if (conflicting != null)
		{
			return;
		}
		NativeOrbs n = nativeOrbs;
		GameParts g = gameParts;
		if (n != null && g != null && OrbScripts.isLayout(e.getScriptId()) && layoutDepth++ == 0)
		{
			try
			{
				n.restoreLayout();
				g.restoreBeforeLayout();
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.report(log, "the layout restore", ex);
				handBack();
			}
		}
	}

	/** ...and put them back right after (also after the orb update scripts, which rewrite the orb widgets). */
	@Subscribe(priority = -2)
	public void onScriptPostFired(ScriptPostFired e)
	{
		if (OrbScripts.isLayout(e.getScriptId()) || OrbScripts.isOrbUpdate(e.getScriptId()))
		{
			// Fable review O2: a game script may have rebuilt the orbs' children; the next pass walks them again
			NativeOrbs n = nativeOrbs;
			if (n != null)
			{
				n.forgetWidgetTrees();
			}
		}
		if (OrbScripts.isLayout(e.getScriptId()))
		{
			layoutDepth = Math.max(0, layoutDepth - 1);
			// called scripts fire events too: only the outermost layout script's end counts
			if (layoutDepth == 0)
			{
				// Even a post without its pre can follow a rebuild at identical coordinates.
				invalidateLayout();
				updateNativeWidgets(false);
			}
		}
		else if (OrbScripts.isOrbUpdate(e.getScriptId()) && layoutDepth == 0)
		{
			updateNativeWidgets(false);
		}
	}

	@Subscribe
	public void onClientTick(ClientTick e)
	{
		metronomePoll();
		MinimapToggle t = minimapToggle;
		if (t != null)
		{
			t.sample();
			try
			{
				Failsafe.force("tick");
				ClickGuard guard = clickGuard;
				if (guard != null)
				{
					guard.agePress();
				}
				if (client.isMenuOpen())
				{
					// an open menu ends the cue and the covered faces now; PostMenuSort recomputes them once it closes
					hover = new EnumMap<>(Orb.class);
					if (guard != null)
					{
						guard.covered(null, appliedShape);
					}
				}
			}
			catch (RuntimeException | LinkageError ex)
			{
				// the menu entry only; the orbs themselves are not involved
				Failsafe.report(log, "the client tick", ex);
			}
		}
	}

	/**
	 * The client rebuilds hover entries after ClientTick, then sorts them immediately before processing input. Astra
	 * review 2: the hover cue and the covered faces are worked out here, so the pointer is paired with the menu the
	 * game built for it (at ClientTick the menu is still the one for the previous pointer). Same frame, before render:
	 * the cue shows no lag.
	 */
	@Subscribe(priority = -2)
	public void onPostMenuSort(PostMenuSort e)
	{
		if (minimapToggle != null)
		{
			try
			{
				promoteWedge();
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.report(log, "the compass wedges", ex);
			}
			try
			{
				updateHover();
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.report(log, "the hover cue", ex);
			}
			try
			{
				dropOffFaceOrbEntries();
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.report(log, "the off-face menu", ex);
			}
		}
		if (!client.isMenuOpen())
		{
			try
			{
				addReportEntry(false);
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.reportAlone(log, "the bug report menu entry", ex);
			}
		}
	}

	@Subscribe
	public void onCommandExecuted(net.runelite.api.events.CommandExecuted e)
	{
		if (BugReport.COMMAND.equalsIgnoreCase(e.getCommand()))
		{
			Failsafe.quietly(this::copyBugReport);
		}
	}

	/** Builds the report on the client thread, copies it on the Swing thread, then says so in chat. */
	private void copyBugReport()
	{
		java.util.List<String> details = new java.util.ArrayList<>();
		details.add(overheadStatus());
		details.add("Plugin version=" + BugReport.PLUGIN_VERSION + " | RuneLite=" + net.runelite.client.RuneLiteProperties.getVersion());
		details.add("OS=" + System.getProperty("os.name") + " " + System.getProperty("os.version") + " | Java=" + System.getProperty("java.version"));
		String mode = !client.isResized() ? "fixed"
			: client.getVarbitValue(net.runelite.api.gameval.VarbitID.RESIZABLE_STONE_ARRANGEMENT) == 0 ? "resizable classic" : "resizable modern";
		details.add("Client mode=" + mode + " | Stretched=" + (client.isStretchedEnabled() ? "on" : "off")
			+ " | Canvas=" + client.getCanvasWidth() + "x" + client.getCanvasHeight() + " | Game state=" + client.getGameState());
		java.util.List<String> plugins = new java.util.ArrayList<>();
		for (Plugin plugin : pluginManager.getPlugins())
		{
			String name = plugin.getName();
			if (plugin != this && pluginManager.isPluginEnabled(plugin) && (BugReport.relevantPlugin(name) || MIX_PLUGINS.contains(name)
				|| "Prayer".equals(name) || "GPU".equals(name) || name.toLowerCase(java.util.Locale.ROOT).contains("117")
				|| java.util.Arrays.asList(CONFLICTS).contains(name)))
			{
				plugins.add(name.replaceAll("[\\p{Cntrl}]", " "));
			}
		}
		java.util.Collections.sort(plugins);
		details.add("Relevant enabled plugins=" + (plugins.isEmpty() ? "none" : String.join(", ", plugins)));
		details.add("Rings drawn=" + drawnNow().size() + " | Orbs waiting to retry=" + (lastDryFail.isEmpty() ? "none" : lastDryFail)
			+ " | Conflicting plugin=" + (conflicting == null ? "none" : conflicting));
		String report = BugReport.build(details, BugReport.settings(config), Failsafe.recentWarnings());
		javax.swing.SwingUtilities.invokeLater(() ->
		{
			String msg;
			try
			{
				java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(report), null);
				msg = BugReport.PLUGIN_NAME + ": Bug report copied to your clipboard. Paste it into your message to the developer.";
			}
			catch (IllegalStateException | java.awt.HeadlessException | SecurityException ex)
			{
				msg = BugReport.PLUGIN_NAME + ": Could not copy the bug report. Try again when your clipboard is available.";
			}
			String said = msg;
			clientThread.invokeLater(() -> client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE, "", said, null));
		});
	}

	/** "Copy bug report" at the bottom of the right-click menu over a ring (never the left-click action). */
	private void addReportEntry(boolean opening)
	{
		net.runelite.api.Point m = client.getMouseCanvasPosition();
		if (m == null)
		{
			return;
		}
		boolean over = false;
		for (Rectangle r : drawnStatusOrbs())
		{
			over |= appliedShape.containsPixel(r, m.getX(), m.getY(), r.width / 2.0);
		}
		if (!over)
		{
			return;
		}
		net.runelite.api.Menu menu = client.getMenu();
		net.runelite.api.MenuEntry[] entries = menu.getMenuEntries();
		// Seed sparse menus so the game can open them. Add to populated menus only once they open, preserving the
		// game's single-button mode, which treats menus with more than two entries differently.
		if (!opening && entries.length > 1)
		{
			return;
		}
		for (net.runelite.api.MenuEntry entry : entries)
		{
			if (BugReport.MENU_OPTION.equals(entry.getOption()))
			{
				entry.onClick(c -> Failsafe.quietly(this::copyBugReport));
				return;
			}
		}
		boolean cancelAtBottom = entries.length > 1 && entries[0].getType() == net.runelite.api.MenuAction.CANCEL;
		menu.createMenuEntry(cancelAtBottom ? 1 : 0)
			.setOption(BugReport.MENU_OPTION)
			.setTarget("")
			.setType(net.runelite.api.MenuAction.RUNELITE)
			.onClick(c -> Failsafe.quietly(this::copyBugReport));
		if (entries.length == 0)
		{
			// Leave Cancel as the default when the minimap suppresses all game options at the pointer.
			menu.createMenuEntry(1).setOption("Cancel").setTarget("").setType(net.runelite.api.MenuAction.CANCEL);
		}
	}

	@Subscribe
	public void onMenuOpened(MenuOpened e)
	{
		try
		{
			addReportEntry(true);
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.reportAlone(log, "the bug report menu entry", ex);
		}
		MinimapToggle t = minimapToggle;
		if (t != null)
		{
			try
			{
				t.onMenuOpened();
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.report(log, "the menu entry", ex);
			}
		}
		com.superorbs.prayer.ReminderMenu m = reminderMenu;
		if (m != null)
		{
			try
			{
				m.onMenuOpened();
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.report(log, "the reminder menu entry", ex);
			}
		}
	}

	private com.superorbs.overhead.OverheadIcons overheads;

	synchronized String overheadStatus()
	{
		return "Overheads=" + (overheads == null ? "Game" : overheads.status());
	}

	private synchronized void syncOverheads()
	{
		boolean want = started && conflicting == null && client != null
			&& config.overheadIcons() == com.superorbs.model.OverheadStyle.CLEAN;
		if (want && overheads == null)
		{
			overheads = new com.superorbs.overhead.OverheadIcons(client, () -> frameNo);
			overlayManager.add(overheads.capture);
			overlayManager.add(overheads.apply);
		}
		else if (!want && overheads != null)
		{
			overheads.stop(overlayManager);
			overheads = null;
		}
	}

	private synchronized void syncMinimapEye()
	{
		boolean want = started && conflicting == null && client != null && config.minimapToggleButton();
		if (want && minimapEye == null)
		{
			minimapEye = new com.superorbs.overlay.MinimapEyeOverlay(client, config, this::drawnNow, () ->
			{
				MinimapToggle toggle = minimapToggle;
				if (toggle != null)
				{
					toggle.onHotkey();
				}
			}, gameSprites, () -> appliedShape);
			overlayManager.add(minimapEye);
			if (mouseManager != null)
			{
				mouseManager.registerMouseListener(minimapEye.mouse());
			}
		}
		else if (!want && minimapEye != null)
		{
			minimapEye.invalidateHit();
			if (mouseManager != null)
			{
				mouseManager.unregisterMouseListener(minimapEye.mouse());
			}
			overlayManager.remove(minimapEye);
			minimapEye = null;
		}
	}

	/** Hotkey and menu entry: the same as ticking "Hide minimap" (remembered, synced). */
	/** "Show world map orb": switches Hide world map orb off (client thread, from our own menu entry). */
	private void showWorldMapOrb()
	{
		if (!started || conflicting != null)
		{
			return;
		}
		configManager.setConfiguration(SuperOrbsConfig.GROUP, "hideWorldMap", false);
	}

	/** Our Hide / Show entries on the XP and world map orbs: the same as ticking the setting (remembered, synced). */
	private void setHidden(String key, boolean hidden)
	{
		if (!started || conflicting != null)
		{
			return;
		}
		configManager.setConfiguration(SuperOrbsConfig.GROUP, key, hidden);
		invalidateLayout();
	}

	/** Where a right-click reaches this control: our face where drawn, and the game's own widget where visible. */
	private java.util.Collection<Rectangle> partAreas(Orb o, com.superorbs.nativeorbs.GameParts.Part part)
	{
		List<Rectangle> areas = new ArrayList<>(com.superorbs.nativeorbs.GameParts.visibleBoundsOf(client, part));
		Rectangle face = appliedRings.get(o);
		if (face != null)
		{
			areas.add(face);
		}
		return areas;
	}

	static final String MINIMAP_HIDDEN_NOTE = "All-in-One Orbs: minimap hidden. Right-click the compass or an orb and"
		+ " pick Show minimap, or turn off Hide minimap in the plugin settings.";
	static final String WORLD_MAP_HIDDEN_NOTE = "All-in-One Orbs: world map orb hidden. Right-click the compass or an"
		+ " orb and pick Show world map orb, or turn off Hide world map orb in the plugin settings.";
	private volatile boolean hiddenNoteCheck = true;
	/** The hidden-part notes already posted this session (once each until the plugin starts again). */
	private final Set<String> hiddenPartNotes = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/**
	 * Owner 2026-12-12: while this plugin hides the minimap or the world map orb, one chat line per session says how to
	 * get it back (client thread, logged in). With the menu entry off, only the setting is named.
	 */
	private void noteHiddenParts()
	{
		// no config reads on a steady frame: looked at after a start, a login and a change of these settings
		if (!hiddenNoteCheck || client == null || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		hiddenNoteCheck = false;
		boolean menu = config.minimapToggleMenu();
		if (config.hideMinimap() && hiddenPartNotes.add("minimap"))
		{
			client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE, "", menu ? MINIMAP_HIDDEN_NOTE
				: "All-in-One Orbs: minimap hidden. Turn off Hide minimap in the plugin settings to get it back.", null);
		}
		if (config.hideWorldMap() && hiddenPartNotes.add("worldmap"))
		{
			client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE, "", menu ? WORLD_MAP_HIDDEN_NOTE
				: "All-in-One Orbs: world map orb hidden. Turn off Hide world map orb in the plugin settings to get it back.",
				null);
		}
	}

	private void flipMinimap()
	{
		// Astra review 8: a press queued just before the plugin was switched off has no say any more
		if (!started || conflicting != null)
		{
			return;
		}
		quickToggle = true;
		try
		{
			configManager.setConfiguration(SuperOrbsConfig.GROUP, "hideMinimap", !config.hideMinimap());
		}
		finally
		{
			quickToggle = false;
		}
	}

	/** Game ticks after (re)entering the game world in which the closed flag is not believed (the game sets it on a hop). */
	static final int LOGIN_GRACE_TICKS = 2;
	private int graceTicks;
	/** a hop / logout (anything but a scene load) was seen: the next LOGGED_IN starts the grace */
	private boolean needGrace;

	/**
	 * Resizable modern layout with the side panel closed, and the player asked for the orbs to go with it. Not during a
	 * cutscene (Compact Orbs does the same) and not in the first game ticks after logging in or hopping, when the game
	 * flags the panel closed for a moment (Compact Orbs notes this). A real close in normal play counts at once;
	 * unticking, a layout change or fixed mode give the orbs back at once.
	 */
	private boolean sidePanelClosed()
	{
		// Fable review O4: the cheap tests first; the prayer scan runs only when the option is on in resizable mode
		return graceTicks <= 0 && config.hideWithSidePanel() && client.isResized() && !dangerous() && !prayerAtStake()
			&& client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) != 0
			&& client.getVarbitValue(VarbitID.CUTSCENE_STATUS) != 1
			&& client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL) == -1;
	}

	/** Game ticks since the plugin started, and the tick of the last hitsplat on the player (ruling I6). */
	private long tickNo;
	private long lastPlayerHitTick = Long.MIN_VALUE / 2;

	/**
	 * The side panel never takes the orbs away while hitpoints are at or below the low level or within 10 ticks of
	 * a hitsplat on the player: one key press must not leave the player without a hitpoints display in a fight.
	 */
	private boolean dangerous()
	{
		if (tickNo - lastPlayerHitTick < 10)
		{
			return true;
		}
		int max = client.getRealSkillLevel(Skill.HITPOINTS);
		int hp = client.getBoostedSkillLevel(Skill.HITPOINTS);
		return max > 0 && hp * 100 <= config.lowHpPercent() * max;
	}

	/** One copy of the prayer list (values() clones the array on every call). */
	private static final net.runelite.api.Prayer[] PRAYERS = net.runelite.api.Prayer.values();

	/** M2: low prayer, or any prayer switched on, also keeps the orbs out while the side panel is closed. */
	private boolean prayerAtStake()
	{
		if (com.superorbs.data.StateBuilder.lowPrayer(client.getBoostedSkillLevel(Skill.PRAYER),
			client.getRealSkillLevel(Skill.PRAYER), config.lowPrayerAt()))
		{
			return true;
		}
		VitalsCollector v = vitals;
		if (v != null)
		{
			return v.anyPrayerActive();
		}
		for (net.runelite.api.Prayer prayer : PRAYERS)
		{
			if (client.isPrayerActive(prayer))
			{
				return true;
			}
		}
		return false;
	}

	@Subscribe
	public void onGameTick(GameTick e)
	{
		tickNo++;
		if (graceTicks > 0)
		{
			graceTicks--;
		}
		try
		{
			flickClock.onTick(clock.getAsLong());
			VitalsCollector v = vitals;
			if (v != null)
			{
				v.onGameTick();
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			// the next frame reads the game afresh; a half-updated timer shows as unknown, never as a wrong number
			Failsafe.report(log, "the game tick", ex);
		}
		flickToolsTick();
		warnAboutMixedOrbOverlays();
	}

	/** Leaving the game world: undo everything and forget every widget (new objects after the next login). */
	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		invalidateLayout();
		VitalsCollector v = vitals;
		if (e.getGameState() == GameState.LOGGED_IN)
		{
			// Startup order can put Stretched Mode first before we receive plugin events.
			// Restore the raw input order before the first in-game drag.
			registerSingleDrag();
			guardCollector(v, e);
			if (needGrace)
			{
				needGrace = false;
				graceTicks = LOGIN_GRACE_TICKS;
			}
			return;
		}
		com.superorbs.overlay.MinimapEyeOverlay eye = minimapEye;
		if (eye != null)
		{
			eye.invalidateHit();
		}
		layoutDepth = 0;
		xpDropsEnabled = -1;
		xpRetriesThrough = 0;
		pendingXpRecovery.clear();
		watchdog.reset();
		clearGuard();
		distrusted.clear();
		forgetFaults();
		failedSig.clear();
		dryOk.clear();
		if (e.getGameState() != GameState.LOADING)
		{
			// Opus review: a region load is no new session; a placement that keeps failing keeps backing off across it
			retryWait.clear();
		}
		failedAt.clear();
		// the game's orbs first, then the collector: each step on its own. Review 2, item 7: not for a scene load
		// (LOADING): the widgets survive it, and a reset made the game's orbs flash after every region border
		NativeOrbs n = nativeOrbs;
		GameParts g = gameParts;
		if (n != null && e.getGameState() != GameState.LOADING)
		{
			Failsafe.quietly(n::reset);
		}
		if (g != null && e.getGameState() != GameState.LOADING)
		{
			Failsafe.quietly(g::restoreAll);
		}
		guardCollector(v, e);
		if (e.getGameState() != GameState.LOADING)
		{
			// Task 10 (review I1): no sound on the login screen, no stale combo or marks after a hop; Fable review m1:
			// only here, so a scene load (LOADING) keeps the combo, the armed sounds and the once-per-login notes
			coveredNoted.clear();
			coreFlickNoteDue = true;
			// the minimap note: once per session (Detached minimap is on by default), again only when RuneLite's spot changes
			hiddenNoteCheck = true;
			Failsafe.quietly(flickTrainer::reset);
			Failsafe.quietly(flickClock::reset);
			Failsafe.quietly(metronome::reset);
			// a hop, a logout or a lost connection (not a scene load): forget the away state; the game's flag is not
			// believed for the first ticks after the way back
			hiddenWithSidePanel = false;
			needGrace = true;
			// M12: a drag that was under way never lands after the way back
			Failsafe.quietly(singleDrag::cancel);
		}
	}

	private void guardCollector(VitalsCollector v, GameStateChanged e)
	{
		if (v != null)
		{
			try
			{
				v.onGameStateChanged(e.getGameState());
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.report(log, "the game state change", ex);
			}
		}
	}

	synchronized void updateNativeWidgets()
	{
		updateNativeWidgets(true);
	}

	/** The widget work as a script post runs it, between two frames (the harness runs it right after the overlays). */
	synchronized void updateNativeWidgetsBetweenFrames()
	{
		updateNativeWidgets(false);
	}

	static final int CONFLICT_CHECK_FRAMES = 60;

	private synchronized void checkConflicts()
	{
		checkConflictsSoon = false;
		String previous = conflicting;
		String found = null;
		List<String> enabled = new ArrayList<>();
		try
		{
			if (pluginManager != null)
			{
				for (net.runelite.client.plugins.Plugin p : pluginManager.getPlugins())
				{
					if (p == this || !pluginManager.isPluginEnabled(p))
					{
						continue;
					}
					for (String name : CONFLICTS)
					{
						if (name.equalsIgnoreCase(p.getName()))
						{
							found = name;
							enabled.add(name);
							break;
						}
					}
				}
			}
		}
		catch (RuntimeException ex)
		{
			Failsafe.report(log, "the conflict check", ex);
			return;
		}
		conflicting = found;
		if (found != null && previous == null)
		{
			clearGuard();
			DetachedMinimap block = minimapBlock;
			if (block != null)
			{
				block.setWanted(false);
			}
			NativeOrbs n = nativeOrbs;
			GameParts g = gameParts;
			if (n != null)
			{
				Failsafe.quietly(n::restoreAll);
			}
			if (g != null)
			{
				Failsafe.quietly(g::restoreAll);
			}
			Failsafe.noteFallback("all orbs", found + " is on, game widgets left alone");
		}
		if ((found == null) != (previous == null))
		{
			syncMinimapHandle();
			syncMinimapEye();
			syncOverheads();
		}
		if (client != null && client.getGameState() == GameState.LOGGED_IN)
		{
			for (String name : enabled)
			{
				if (warnedConflicts.add(name))
				{
					log.warn("{} is enabled: All-in-One Orbs is leaving the game's orbs and minimap alone", name);
					Failsafe.quietly(() -> client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE, "",
						"All-in-One Orbs: " + name + " is enabled. This plugin's orb and minimap changes are paused.", null));
				}
			}
		}
	}

	/** Frames the widget work stays off after an error (the game's own orbs show meanwhile). */
	static final int HOLD_OFF_FRAMES = 30;
	static final int MAX_HOLD_OFF_FRAMES = 1200;
	private int holdOffFrames = HOLD_OFF_FRAMES;

	/**
	 * Any error in the widget work: the game's own orbs are handed back at once (every widget call best effort) and
	 * the widget work stays off for a short while, so a repeating error shows the game's orbs, not none (spec R2).
	 */
	private synchronized void updateNativeWidgets(boolean frame)
	{
		if (checkConflictsSoon)
		{
			checkConflicts();
		}
		if (conflicting != null)
		{
			return;
		}
		if (frameNo < holdOffUntil)
		{
			clearGuard();
			return;
		}
		try
		{
			// Fable review O3: each orb's size is read from the settings once per pass, not once per use
			passSizes = orbSizesNow();
			doUpdateNativeWidgets(frame);
			DetachedMinimap map = minimapBlock;
			if (frame && map != null)
			{
				MapHit previous = mapHit;
				if (previous == null || previous.parts != map.shownParts())
				{
					mapHit = new MapHit(map);
				}
				if (DEBUG_MAP)
				{
					debugContainer = map.containerBounds();
				}
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.report(log, "the widget work", ex);
			handBack();
		}
		finally
		{
			passSizes = null;
			passKeyBase = null;
			NativeOrbs n = nativeOrbs;
			if (n != null)
			{
				n.endPass();
			}
		}
	}

	private synchronized void restoreNativeInterface(boolean preserveDraggedPositions)
	{
		clearGuard();
		NativeOrbs n = nativeOrbs;
		GameParts g = gameParts;
		if (n != null)
		{
			Failsafe.quietly(n::restoreAll);
		}
		if (g != null)
		{
			Failsafe.quietly(g::restoreAll);
		}
		if (n != null && preserveDraggedPositions)
		{
			Failsafe.quietly(() -> n.retainFallbacks(fallbackPositions()));
		}
	}

	private Map<Orb, Rectangle> fallbackPositions()
	{
		Map<Orb, Rectangle> spots = new EnumMap<>(lastFreePositions);
		spots.keySet().removeIf(orb -> !orbEnabled(orb));
		// review 3: a covered ring's game orb goes home, never to the ring's spot under the open interface
		spots.keySet().removeAll(coveredNow);
		return spots;
	}

	private boolean welcomeScreenVisible()
	{
		net.runelite.api.widgets.Widget welcome = client.getWidget(InterfaceID.WelcomeScreen.UNIVERSE);
		return welcome != null && !welcome.isHidden();
	}

	private void releaseOrbInterface()
	{
		DetachedMinimap block = minimapBlock;
		if (block != null)
		{
			block.setWanted(false);
		}
		restoreNativeInterface(false);
	}

	private void invalidateLayout()
	{
		NativeOrbs n = nativeOrbs;
		if (n != null)
		{
			n.invalidateLayout();
		}
	}

	@Subscribe
	public void onWidgetClosed(WidgetClosed event)
	{
		invalidateLayout();
	}

	/** Drop any prepared placement when the welcome screen opens during a frame. */
	@Subscribe
	public synchronized void onWidgetLoaded(WidgetLoaded event)
	{
		invalidateLayout();
		if (started && event.getGroupId() == InterfaceID.WELCOME_SCREEN)
		{
			releaseOrbInterface();
		}
	}

	private void clearGuard()
	{
		ClickGuard g = clickGuard;
		if (g != null)
		{
			g.clear();
		}
		appliedRings = new EnumMap<>(Orb.class);
		hover = new EnumMap<>(Orb.class); // no hover cue or box for a ring that is gone
	}

	/** 0 nothing, 1 mouse on the ring, 2 mouse on the game's live click spot with the game's own option in the menu. */
	private volatile Map<Orb, Integer> hover = new EnumMap<>(Orb.class);

	int hoverLevel(Orb o)
	{
		Integer l = hover.get(o);
		return l == null ? 0 : l;
	}

	/** True when the left-click entry (the last one) is this orb's own game action: its button widget, a widget option. */
	static boolean hasGameOrbOption(net.runelite.api.MenuEntry[] entries, Orb orb)
	{
		return hasGameOrbOption(entries, id -> com.superorbs.nativeorbs.OrbWidgets.isButton(orb, id));
	}

	private static boolean hasGameOrbOption(net.runelite.api.MenuEntry[] entries, java.util.function.IntPredicate button)
	{
		if (entries == null || entries.length == 0)
		{
			return false;
		}
		net.runelite.api.MenuEntry e = entries[entries.length - 1];
		net.runelite.api.MenuAction t = e.getType();
		return (t == net.runelite.api.MenuAction.CC_OP || t == net.runelite.api.MenuAction.CC_OP_LOW_PRIORITY)
			&& button.test(e.getParam1());
	}

	/**
	 * Final review I1: true when the left click would go to a widget of another interface (an item, a bank slot, a
	 * chat button) rather than this orb's own button. Plain world entries ("Walk here") and entries other plugins add
	 * are left to the existing guard.
	 */
	static boolean leftClickIsAnotherInterface(net.runelite.api.MenuEntry[] entries, java.util.function.IntPredicate own)
	{
		if (entries == null || entries.length == 0)
		{
			return false;
		}
		net.runelite.api.MenuEntry e = entries[entries.length - 1];
		net.runelite.api.MenuAction t = e.getType();
		if (t == null || t == net.runelite.api.MenuAction.RUNELITE || t == net.runelite.api.MenuAction.RUNELITE_OVERLAY
			|| t == net.runelite.api.MenuAction.WALK || t == net.runelite.api.MenuAction.CANCEL)
		{
			return false;
		}
		int widget = e.getParam1();
		return widget > 0 && (widget >>> 16) > 0 && !own.test(widget);
	}

	/**
	 * Review 2, item 4: where an interface is open in the game's main modal layer, or its floater layer (the world map),
	 * of the current top level: the bounds of each interface mounted there. Two lookups a frame. Owner, live
	 * 2026-12-12: the side panel's layers never hide a ring (see sidePanel()).
	 */
	private List<Rectangle> openInterfaces()
	{
		int main;
		int floater;
		switch (client.getTopLevelInterfaceId())
		{
			case net.runelite.api.gameval.InterfaceID.TOPLEVEL:
				main = net.runelite.api.gameval.InterfaceID.Toplevel.MAINMODAL;
				floater = net.runelite.api.gameval.InterfaceID.Toplevel.FLOATER;
				break;
			case net.runelite.api.gameval.InterfaceID.TOPLEVEL_OSRS_STRETCH:
				main = net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch.MAINMODAL;
				floater = net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch.FLOATER;
				break;
			case net.runelite.api.gameval.InterfaceID.TOPLEVEL_PRE_EOC:
				main = net.runelite.api.gameval.InterfaceID.ToplevelPreEoc.MAINMODAL;
				floater = net.runelite.api.gameval.InterfaceID.ToplevelPreEoc.FLOATER;
				break;
			case net.runelite.api.gameval.InterfaceID.TOPLEVEL_OSM:
				main = net.runelite.api.gameval.InterfaceID.ToplevelOsm.MAINMODAL;
				floater = net.runelite.api.gameval.InterfaceID.ToplevelOsm.FLOATER;
				break;
			case net.runelite.api.gameval.InterfaceID.TOPLEVEL_DISPLAY:
				main = net.runelite.api.gameval.InterfaceID.ToplevelDisplay.MAINMODAL;
				floater = net.runelite.api.gameval.InterfaceID.ToplevelDisplay.FLOATER;
				break;
			default:
				return java.util.Collections.emptyList();
		}
		List<Rectangle> out = null;
		for (int id : new int[]{main, floater})
		{
			net.runelite.api.widgets.Widget layer = client.getWidget(id);
			net.runelite.api.widgets.Widget[] mounted = layer == null || layer.isHidden() ? null : layer.getNestedChildren();
			if (mounted == null)
			{
				continue;
			}
			for (net.runelite.api.widgets.Widget w : mounted)
			{
				Rectangle b = w == null || w.isHidden() ? null : openBounds(w);
				if (b != null && b.width > 0 && b.height > 0)
				{
					if (out == null)
					{
						out = new ArrayList<>(2);
					}
					out.add(b);
				}
			}
		}
		return out == null ? java.util.Collections.emptyList() : out;
	}

	/**
	 * Tester 2026-12-12 (clip F): the world map's root fills the whole floater layer even when the map is a small
	 * floating window, so every ring counted as covered and the game's orbs came back. For the world map only its
	 * window counts (the whole screen when it is not floating).
	 */
	private Rectangle openBounds(net.runelite.api.widgets.Widget mounted)
	{
		if ((mounted.getId() >>> 16) == net.runelite.api.gameval.InterfaceID.WORLDMAP)
		{
			net.runelite.api.widgets.Widget window = client.getWidget(net.runelite.api.gameval.InterfaceID.Worldmap.WINDOW);
			if (window != null && !window.isHidden())
			{
				return window.getBounds();
			}
		}
		return mounted.getBounds();
	}

	/**
	 * Owner, live 2026-12-12: the open side panel (inventory and the other tabs) in resizable mode, or null. Never a
	 * reason to hide a ring; the rings we place keep clear of it and a dragged bar snaps to its edges.
	 */
	private Rectangle sidePanel()
	{
		if (!client.isResized() || client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL) == -1)
		{
			return null;
		}
		int id;
		switch (client.getTopLevelInterfaceId())
		{
			case net.runelite.api.gameval.InterfaceID.TOPLEVEL_OSRS_STRETCH:
				id = net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch.SIDE_PANELS;
				break;
			case net.runelite.api.gameval.InterfaceID.TOPLEVEL_PRE_EOC:
				id = net.runelite.api.gameval.InterfaceID.ToplevelPreEoc.SIDE_PANELS;
				break;
			default:
				return null;
		}
		net.runelite.api.widgets.Widget w = client.getWidget(id);
		Rectangle b = w == null || w.isHidden() ? null : w.getBounds();
		return b == null || b.width <= 0 || b.height <= 0 ? null : b;
	}

	/** Review 2, item 3: Walk here, or an action on the scene (its param1 is a scene coordinate, not a widget). */
	static boolean isWorldAction(net.runelite.api.MenuEntry e)
	{
		net.runelite.api.MenuAction t = e.getType();
		if (t == null || t == net.runelite.api.MenuAction.RUNELITE || t == net.runelite.api.MenuAction.RUNELITE_OVERLAY
			|| t == net.runelite.api.MenuAction.CANCEL)
		{
			return false;
		}
		return t == net.runelite.api.MenuAction.WALK || (e.getParam1() >>> 16) == 0;
	}

	/**
	 * Fable review I1: the point lies on another applied ring's face, or the left click goes to the click button of
	 * any of the plugin's orbs. A bigger ring's outer band then reaches over a neighbour, not over another interface.
	 */
	private boolean belongsToAnotherOrb(net.runelite.api.MenuEntry[] entries, Orb self, java.awt.Point p)
	{
		for (Map.Entry<Orb, Rectangle> e : appliedRings.entrySet())
		{
			Rectangle r = e.getValue();
			if (e.getKey() != self && appliedShape.containsPixel(r, p.x, p.y, r.width / 2.0))
			{
				return true;
			}
		}
		if (entries == null || entries.length == 0)
		{
			return false;
		}
		int widget = entries[entries.length - 1].getParam1();
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (com.superorbs.nativeorbs.OrbWidgets.isButton(o, widget))
			{
				return true;
			}
		}
		NativeOrbs n = nativeOrbs;
		for (Orb o : Orb.MAP_CONTROLS)
		{
			if (n != null && n.isMapButton(o, widget))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Client thread, once per frame at PostMenuSort (Astra review 2): where the mouse is relative to the rings and the
	 * game's live spots, read against the menu the game built for this pointer.
	 */
	private void updateHover()
	{
		Map<Orb, Integer> next = new EnumMap<>(Orb.class);
		Map<Orb, Rectangle> coveredFaces = new EnumMap<>(Orb.class);
		Map<Orb, java.awt.Point> barSpots = new EnumMap<>(Orb.class);
		net.runelite.api.Point m = client.getMouseCanvasPosition();
		ClickGuard guard = clickGuard;
		try
		{
		if (m != null && guard != null && !client.isMenuOpen())
		{
			java.awt.Point p = new java.awt.Point(m.getX(), m.getY());
			for (Map.Entry<Orb, Rectangle> e : appliedRings.entrySet())
			{
				Rectangle r = e.getValue();
				// second review m3: the covered test also takes the painted outer bands (poison lane, warning rim)
				boolean onFace = appliedShape.containsPixel(r, p.x, p.y, r.width / 2.0);
				if (!onFace && !appliedShape.containsPixel(r, p.x, p.y, OrbPainter.outerReach(r.width / 2)))
				{
					continue;
				}
				Orb orb = e.getKey();
				boolean live = false;
				boolean coveredHere = false;
				if (!guard.wouldReachTheWorld(p) && client.getMenu() != null)
				{
					net.runelite.api.MenuEntry[] entries = client.getMenu().getMenuEntries();
					java.util.function.IntPredicate own = ownButton(orb);
					live = onFace && hasGameOrbOption(entries, own);
					if (!live && coversRing(entries, orb, own, onFace, p))
					{
						coveredFaces.put(orb, r);
						coveredHere = true;
					}
				}
				if (onFace || coveredHere)
				{
					// 3 = another interface is over this ring: drawn veiled so it does not look live (second review I1)
					next.put(orb, coveredHere ? 3 : live ? 2 : 1);
				}
				if (onFace && !coveredHere && appliedShape == OrbShape.BAR && !orb.isMapControl())
				{
					// the whole bar clicks: the game's button follows the pointer on it (from the next widget pass)
					barSpots.put(orb, p);
				}
			}
		}
		}
		finally
		{
			// second review m4: a failed pass never leaves an old covered list swallowing clicks
			hover = next;
			if (guard != null)
			{
				guard.covered(coveredFaces, appliedShape);
			}
			NativeOrbs n = nativeOrbs;
			if (n != null)
			{
				n.followPointer(barSpots);
			}
		}
	}

	private java.util.function.IntPredicate ownButton(Orb orb)
	{
		return orb.isMapControl()
			? id -> nativeOrbs != null && nativeOrbs.isMapButton(orb, id)
			: id -> com.superorbs.nativeorbs.OrbWidgets.isButton(orb, id);
	}

	/**
	 * The left click (last entry) at p goes to another interface under this ring. Fable review I1: on the outer band
	 * only, a click that belongs to another of our own orbs (its button, or its ring's face) is not "another
	 * interface"; that orb handles it.
	 */
	private boolean coversRing(net.runelite.api.MenuEntry[] entries, Orb orb, java.util.function.IntPredicate own,
		boolean onFace, java.awt.Point p)
	{
		return leftClickIsAnotherInterface(entries, own) && (onFace || !belongsToAnotherOrb(entries, orb, p));
	}

	/**
	 * Astra review 2: the action a left press on a ring actually ran. Another interface's widget action hidden under
	 * the ring is dropped (as a covered press would have been), whatever the guard saw a frame earlier. The orb's own
	 * action, world entries, choices from an open menu and actions without a fresh press on a ring are left alone.
	 * Returns the ring's orb when the action was dropped.
	 */
	Orb dropHiddenAction(net.runelite.api.events.MenuOptionClicked e)
	{
		ClickGuard guard = clickGuard;
		java.awt.Point p = guard == null ? null : guard.takePress();
		if (p == null || e.isConsumed() || e.getMenuEntry() == null || guard.wouldReachTheWorld(p))
		{
			return null;
		}
		net.runelite.api.MenuEntry[] clicked = {e.getMenuEntry()};
		boolean world = isWorldAction(e.getMenuEntry());
		for (Map.Entry<Orb, Rectangle> ring : appliedRings.entrySet())
		{
			Rectangle r = ring.getValue();
			boolean onFace = appliedShape.containsPixel(r, p.x, p.y, r.width / 2.0);
			if (onFace && world)
			{
				// review 2, item 3: the menu changed between the hover and the press; a left press on a face never
				// walks or acts on the scene behind it (a choice from the open menu has no recorded press)
				e.consume();
				return null;
			}
			if (!onFace && !appliedShape.containsPixel(r, p.x, p.y, OrbPainter.outerReach(r.width / 2)))
			{
				continue;
			}
			Orb orb = ring.getKey();
			java.util.function.IntPredicate own = ownButton(orb);
			if (!(onFace && hasGameOrbOption(clicked, own)) && coversRing(clicked, orb, own, onFace, p))
			{
				e.consume();
				return orb;
			}
		}
		return null;
	}

	/** Orbs already explained in chat this login: one note each is enough. */
	private final java.util.Set<Orb> coveredNoted = java.util.Collections.synchronizedSet(EnumSet.noneOf(Orb.class));

	/** AWT thread: a press on a covered ring did nothing; say why once per orb, so a dead-looking click is never silent. */
	private void coveredClick(Orb orb)
	{
		if (clientThread == null || client == null || !coveredNoted.add(orb))
		{
			return;
		}
		String name = orb == Orb.HP ? "hitpoints" : orb == Orb.SPEC ? "special attack"
			: orb == Orb.WORLD_MAP ? "world map" : orb == Orb.XP_ORB ? "XP" : orb.name().toLowerCase();
		Failsafe.quietly(() -> clientThread.invokeLater(() -> client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE,
			"", "All-in-One Orbs: the " + name + " orb is under another interface there, so that click did nothing."
				+ " Alt-drag it to a clear spot.", null)));
	}

	/** Package-private: the click guard (tests send mouse events to it). */
	ClickGuard clickGuard()
	{
		return clickGuard;
	}

	SingleOrbDrag singleDrag()
	{
		return singleDrag;
	}

	/** Gives every game orb (and every hidden game part) back, best effort. Never throws. */
	private synchronized void handBack()
	{
		clearGuard();
		// an error that comes straight back after the hold-off doubles it (up to about 10 s): no ring blinks back every
		// 31 frames while the fault lasts; a clean stretch resets it
		holdOffFrames = frameNo <= holdOffUntil + 5 && holdOffUntil > 0 ? Math.min(holdOffFrames * 2, MAX_HOLD_OFF_FRAMES) : HOLD_OFF_FRAMES;
		holdOffUntil = frameNo + holdOffFrames;
		restoreNativeInterface(true);
	}

	private void doUpdateNativeWidgets(boolean frame)
	{
		NativeOrbs n = nativeOrbs;
		GameParts g = gameParts;
		if (n == null || g == null || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		if (welcomeScreenVisible())
		{
			releaseOrbInterface();
			return;
		}
		Set<Orb> shown = EnumSet.noneOf(Orb.class);
		for (Orb orb : Orb.STATUS_ORBS)
		{
			if (n.gameShowsOrb(orb, g))
			{
				shown.add(orb);
			}
		}
		if (frame)
		{
			frameLook = effectiveLook(config.look(), !client.isResized() && builtGrouped);
		}
		// Script callbacks reapply the click placement for the artwork already on screen.
		OrbShape shape = frame ? OrbShape.forLook(frameLook) : appliedShape;
		n.setShape(shape);
		int xpDrops = client.getVarbitValue(VarbitID.XPDROPS_ENABLED);
		// The XP button can rebuild minimap widgets at the same geometry. Their old placement failures must
		// not carry the 600-frame quiet retry into the rebuilt layout. The current dry run and placement still verify it.
		if (frame)
		{
			if (xpDropsEnabled >= 0 && xpDrops != xpDropsEnabled)
			{
				xpRetriesThrough = frameNo + RETRY_AFTER_FRAMES;
				pendingXpRecovery.addAll(failedAt.keySet());
			}
			xpDropsEnabled = xpDrops;
			if (frameNo > xpRetriesThrough)
			{
				pendingXpRecovery.clear();
			}
		}
		DetachedMinimap block = minimapBlock;
		if (frame && !cornerChecked && configManager != null && client.isResized())
		{
			rescueCorner();
		}
		boolean optionOn = config.detachedMinimap();
		boolean detach = block != null && DetachedMinimap.wantedFor(client, optionOn) && !block.runeLiteSpotSaved();
		if (log.isDebugEnabled())
		{
			// the gate in front of the detached minimap, logged on change only (live diagnosis)
			int gate = (optionOn ? 1 : 0) | (client.isResized() ? 2 : 0)
				| (client.getVarbitValue(VarbitID.MINIMAP_TOGGLE) == 1 ? 4 : 0) | (handleRegistered ? 8 : 0)
				| (detach ? 16 : 0);
			if (gate != lastMinimapGate)
			{
				lastMinimapGate = gate;
				log.debug("Detached minimap gate: option {}, resizable {}, minimised {}, handle registered {}, detach {},"
					+ " canvas {}x{}, real {}", optionOn, client.isResized(), (gate & 4) != 0, handleRegistered, detach,
					client.getCanvasWidth(), client.getCanvasHeight(), client.getRealDimensions());
			}
		}
		if (block != null)
		{
			block.setWanted(detach);
			boolean movable = optionOn && DetachedMinimap.wantedFor(client, true);
			minimapMovable = movable;
			if (frame)
			{
				minimapDragFrame(block, movable);
			}
		}
		if (block != null && optionOn && block.runeLiteSpotSaved())
		{
			noteCoreMinimap();
		}
		if (frame)
		{
			try
			{
				keepGuardView();
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.reportAlone(log, "the minimap overlay guard", ex);
			}
			try
			{
				noteHiddenParts();
			}
			catch (RuntimeException | LinkageError ex)
			{
				Failsafe.reportAlone(log, "the hidden minimap note", ex);
			}
		}
		boolean fixed = !client.isResized();
		boolean freeSingles = !builtGrouped;
		boolean pinned = fixed && !freeSingles;
		n.setFreeSingles(freeSingles);
		java.awt.Dimension logicalSize = client.getRealDimensions();
		int width = logicalSize == null ? client.getCanvasWidth() : logicalSize.width;
		int height = logicalSize == null ? client.getCanvasHeight() : logicalSize.height;
		for (CanvasPlacement position : canvasPositions.values())
		{
			position.refresh(width, height);
		}
		Map<Orb, String> widgetDoubts = new EnumMap<>(Orb.class);
		for (Orb orb : shown)
		{
			String doubt = n.doubt(orb);
			if (doubt != null)
			{
				widgetDoubts.put(orb, doubt);
			}
		}
		boolean away = !shown.isEmpty() && sidePanelClosed();
		boolean wasAway = hiddenWithSidePanel;
		Map<Orb, java.awt.Point> statusHomes = new EnumMap<>(Orb.class);
		for (Orb orb : Orb.STATUS_ORBS)
		{
			statusHomes.put(orb, n.homeCentre(orb));
		}
		boolean wasActive = n.isActive();
		Set<GameParts.Part> hidden = hiddenParts(away);
		if (!hidden.equals(lastHiddenParts))
		{
			lastHiddenParts = hidden;
			n.invalidateLayout();
		}
		n.beginLayout(() ->
		{
			g.apply(hidden);
			if (!away && !wasActive)
			{
				n.captureHomes();
				for (Orb orb : Orb.STATUS_ORBS)
				{
					statusHomes.put(orb, n.homeCentre(orb));
				}
			}
		});
		if (away != wasAway)
		{
			hiddenWithSidePanel = away;
			log.debug("Orbs away with the side panel: {}", away);
		}
		if (away)
		{
			clearGuard();
			// rings gone and the game's own orb boxes hidden; our changes to them are taken back once, then nothing to do
			n.applyPrepared(new EnumMap<>(Orb.class), EnumSet.noneOf(Orb.class));
			return;
		}
		Set<Orb> visibleControls = EnumSet.noneOf(Orb.class);
		for (Orb orb : Orb.MAP_CONTROLS)
		{
			if (orbEnabled(orb) && (orb == Orb.COMPASS ? mapControlIcon(orb) != null : n.homeCentre(orb) != null))
			{
				visibleControls.add(orb);
			}
		}
		shown.addAll(visibleControls);
		mapControls = visibleControls;
		if (fixed != builtFixed)
		{
			// Window modes use separate saved locations.
			registerOverlays();
			n.beginLayout();
		}
		else if (frame && (fixed || freeSingles))
		{
			syncMapSingles();
		}
		for (Overlay overlay : overlays)
		{
			if (overlay instanceof OrbGroupOverlay)
			{
				((OrbGroupOverlay) overlay).useMapControls(visibleControls);
			}
		}
		// Fable review N1: a switched-off orb, or one whose ring faulted, stays the game's, shown at home; a group's
		// default spot keeps clear of its box (else the check after placing gives the ring on it up, and the hold keeps
		// it the game's). A change of those boxes recomputes the default spots.
		Set<Orb> givenBack = givenBack(shown);
		List<Rectangle> keepClear = keepClearOf(n, givenBack, shown, !freeSingles, width, height);
		if (frame)
		{
			// Alt+right-click: only this one goes back to its automatic spot, in this same frame (owner, live
			// 2026-12-12: a frame or two with no spot made it vanish and the others jump)
			SingleOrbOverlay reset = singleDrag.resetRequest();
			if (reset != null && overlays.contains(reset))
			{
				reset.resetDrag();
				lastFreePositions.remove(reset.anchorOrb());
				overlayManager.resetOverlay(reset);
				reset.setPreferredLocation(null);
				defaults.remove(reset);
				defaultKeys.remove(reset);
				singleSettle.forget(reset.anchorOrb());
			}
		}
		// default position: the first ring on the game's own orb, unless the player already moved the overlay
		boolean placed = false;
		Set<Orb> blocked = EnumSet.noneOf(Orb.class);
		Map<Orb, Rectangle> rings = new EnumMap<>(Orb.class);
		for (Overlay o : overlays)
		{
			if (o instanceof OrbBounds)
			{
				OrbBounds b = (OrbBounds) o;
				Orb anchor = b.anchorOrb();
				java.awt.Point home = anchor.isMapControl() ? n.homeCentre(anchor) : statusHomes.get(anchor);
				if (pinned)
				{
					// fixed mode: the ring is pinned on the game orb's own spot, no free placement; without a known
					// spot there is no ring and the game's orb stays visible
					java.awt.Point want = home == null ? null : b.defaultLocation(home);
					if (want == null || !n.fitsAtHome(b.anchorOrb()))
					{
						blocked.add(b.anchorOrb());
						continue;
					}
					if (!want.equals(o.getPreferredLocation()))
					{
						o.setPreferredLocation(want);
						placed = true;
					}
					continue;
				}
				// a single ring moved aside by the layout below still wants its own spot
				java.awt.Point pref = singleSettle.wanted(b.anchorOrb(), o.getPreferredLocation());
				if (home != null && (pref == null || pref.equals(defaults.get(o))))
				{
					// still ours (never dragged): follows the game's orb when the window is resized
					DefaultKey key = defaultKey(home);
					if (pref != null && key.equals(defaultKeys.get(o)))
					{
						continue;
					}
					defaultKeys.put(o, key);
					java.awt.Point want = b.defaultLocation(home);
					if (want != null && !keepClear.isEmpty() && o instanceof OrbGroupOverlay)
					{
						want = clearOfGivenBack(n, (OrbGroupOverlay) o, want, givenBack, keepClear, shape, width, height);
					}
					if (want != null && !want.equals(pref))
					{
						o.setPreferredLocation(want);
						defaults.put(o, want);
						singleSettle.forget(b.anchorOrb());
						placed = true;
					}
				}
			}
		}
		if (frame && freeSingles)
		{
			saveBarResizes(width, height);
		}
		SingleOrbDrag.Motion drag = null;
		if (frame)
		{
			drag = singleDrag.nextFrame();
			if (drag != null && (!overlays.contains(drag.overlay) || !shown.contains(drag.overlay.anchorOrb())))
			{
				drag = null;
			}
			if (previewOverlay != null)
			{
				previewOverlay.dragPreview(false);
			}
			previewOverlay = drag == null || drag.dropped ? null : drag.overlay;
			if (previewOverlay != null)
			{
				previewOverlay.dragPreview(true);
			}
		}
		Orb preview = previewOverlay == null ? null : previewOverlay.anchorOrb();
		Orb release = drag != null && drag.dropped ? drag.overlay.anchorOrb() : null;
		boolean settled = frame && freeSingles && settleSingles(n, shown, givenBack, width, height, drag);
		Map<Orb, Rectangle> planned = new EnumMap<>(Orb.class);
		Map<Orb, OrbBounds> owners = new EnumMap<>(Orb.class);
		{
			for (Overlay o : overlays)
			{
				OrbBounds bounds = (OrbBounds) o;
				Map<Orb, Rectangle> next = frame ? bounds.nextBounds(width, height) : bounds.plannedBounds();
				for (Map.Entry<Orb, Rectangle> entry : next.entrySet())
				{
					Orb orb = entry.getKey();
					if (!shown.contains(orb))
					{
						continue;
					}
					Rectangle at = entry.getValue();
					java.awt.Point move = frame && pinned ? n.homeCentre(orb) : settled ? singleSettle.moveCentre(orb) : null;
					if (move != null)
					{
						if (pinned && orb.isMapControl())
						{
							int pad = OrbPainter.pad(OrbPainter.scaleOf(sizePercent(orb)));
							move.x = pad + CanvasPlacement.clamp(move.x - pad, width, 2 * pad);
							move.y = pad + CanvasPlacement.clamp(move.y - pad, height, 2 * pad);
						}
						at = new Rectangle(move.x - at.width / 2, move.y - at.height / 2, at.width, at.height);
					}
					// A script can finish in the middle of the frame. Reapply only that frame's verified placement.
					Rectangle current = appliedRings.get(orb);
					Rectangle destination = !frame && current != null ? current : at;
					// owner, live 2026-12-12: a bar placed by hand may sit flush against the canvas edge (margin cut off)
					boolean byHand = bounds instanceof SingleOrbOverlay && ((drag != null && drag.overlay == bounds)
						|| ((SingleOrbOverlay) bounds).savedLocation(width, height) != null);
					int extra = shape == OrbShape.BAR && !orb.isMapControl() && byHand ? 0 : OrbPainter.outerMargin(destination);
					if (!onCanvas(destination, extra, width, height))
					{
						blocked.add(orb);
						continue;
					}
					planned.put(orb, destination);
					if (!blocked.contains(orb) && (frame || current != null))
					{
						owners.put(orb, bounds);
						rings.put(orb, destination);
					}
				}
			}
		}
		if (frame)
		{
			plannedFaces = java.util.Collections.unmodifiableMap(new EnumMap<>(planned));
		}
		{
			Map<Orb, Rectangle> interactive = new EnumMap<>(planned);
			if (preview != null)
			{
				interactive.remove(preview);
			}
			Set<Orb> dryFail = interactive.isEmpty() ? EnumSet.noneOf(Orb.class) : n.overlapFailures(interactive);
			if (frame)
			{
				// an orb the dry run gave back last frame and passes now is taken back this frame: until the game draws
				// it moved, its orb still shows at home, which is no failure of the neighbours (merge with the bars)
				Set<Orb> takenBack = EnumSet.copyOf(lastDryFail.isEmpty() ? EnumSet.noneOf(Orb.class) : lastDryFail);
				takenBack.removeAll(dryFail);
				takenBack.retainAll(interactive.keySet());
				if (!takenBack.isEmpty())
				{
					noHoldThrough = frameNo + 1;
				}
			}
			int sig = layoutSignature(n, planned, shape);
			for (Orb o : dryFail)
			{
				blocked.add(o);
				rings.remove(o);
				// Two actual frames are required to start a hold. Script posts can see the same geometry multiple
				// times, and a newly assigned default position has not been resolved by RuneLite yet.
				if (frame && !placed && o != release && lastDryFail.contains(o))
				{
					if (failedSig.putIfAbsent(o, sig) == null)
					{
						// Fable review m9: a ring given up for lack of room is in the bug report too
						Failsafe.noteFallback(o.name(), "no room for its click box beside the other orbs, game orb used");
					}
					dryOk.put(o, 0);
				}
			}
			if (frame)
			{
				lastDryFail = placed ? EnumSet.noneOf(Orb.class) : dryFail;
			}
			// an orb whose placement really failed stays the game's: it comes back only once the dry run passes for 30
			// frames in a row AND something changed since (rings moved, a resize, a setting, the widgets), never on a timer
			for (java.util.Iterator<Map.Entry<Orb, Integer>> it = failedSig.entrySet().iterator(); it.hasNext();)
			{
				Map.Entry<Orb, Integer> e = it.next();
				Orb o = e.getKey();
				// a fault that cleared on its own (nothing changed in the layout) is retried every 10 s, quietly: the dry
				// run must pass 30 frames in a row first and nothing is drawn meanwhile
				boolean retryDue = frameNo - failedAt.getOrDefault(o, frameNo) >= QUIET_RETRY_FRAMES;
				boolean retryXpLayout = frame && pendingXpRecovery.contains(o) && planned.containsKey(o);
				// A dry-run-only hold needs consecutive clean checks. The failing geometry can disappear
				// without changing the ring or orb widget signature (for example when the globe is hidden).
				boolean unchangedPlacementFailure = failedAt.containsKey(o) && e.getValue() == sig;
				if (dryFail.contains(o) || (unchangedPlacementFailure && !retryDue && !retryXpLayout))
				{
					if (frame && !placed)
					{
						dryOk.put(o, 0);
					}
				}
				else if (retryXpLayout || (frame ? dryOk.merge(o, 1, Integer::sum) : dryOk.getOrDefault(o, 0))
					>= retryWait.getOrDefault(o, RETRY_AFTER_FRAMES))
				{
					dryOk.remove(o);
					failedAt.remove(o);
					if (retryXpLayout)
					{
						retryWait.remove(o);
					}
					it.remove();
					continue;
				}
				blocked.add(o);
				rings.remove(o);
			}
		}
		{
			// widgets we do not recognise, or a number that is not the game's: that orb stays the game's own
			Vitals vit = vitals == null ? null : vitals.snapshot();
			Set<Orb> look = EnumSet.copyOf(distrusted.isEmpty() ? EnumSet.noneOf(Orb.class) : distrusted);
			look.addAll(rings.keySet());
			for (Orb o : look)
			{
				if (!o.isMapControl() && distrusts(n, o, vit, frame, widgetDoubts.get(o)))
				{
					distrusted.add(o);
					blocked.add(o);
					rings.remove(o);
				}
				else
				{
					distrusted.remove(o);
				}
			}
		}
		{
			// review 2, item 4: a ring under an open interface (bank, Grand Exchange, world map) is not drawn and lets go
			// of its clicks; the game's orb shows at home meanwhile, as without the plugin
			List<Rectangle> open = openInterfaces();
			Set<Orb> covered = EnumSet.noneOf(Orb.class);
			if (!open.isEmpty())
			{
				// every ring planned this pass, also one already given back (its game orb must not go to that spot)
				for (Map.Entry<Orb, Rectangle> ring : planned.entrySet())
				{
					Rectangle r = ring.getValue();
					int extra = OrbPainter.outerMargin(r);
					Rectangle reach = new Rectangle(r.x - extra, r.y - extra, r.width + 2 * extra, r.height + 2 * extra);
					for (Rectangle o : open)
					{
						if (o.intersects(reach))
						{
							covered.add(ring.getKey());
							break;
						}
					}
				}
				blocked.addAll(covered);
				rings.keySet().removeAll(covered);
			}
			coveredNow = covered;
		}
		ringBlocked = blocked;
		// Fable review N1: orbs that lose their ring this frame for a reason unrelated to where it is (its number or
		// picture could not be made, or its widgets are not trusted); they are shown at home like a switched-off orb
		Set<Orb> faultedNow = EnumSet.noneOf(Orb.class);
		if (frame)
		{
			for (Orb orb : distrusted)
			{
				if (!orb.isMapControl() && shown.contains(orb) && orbEnabled(orb))
				{
					faultedNow.add(orb);
				}
			}
			// Keep each native widget visible until this frame's number and pixels are ready.
			for (java.util.Iterator<Orb> it = rings.keySet().iterator(); it.hasNext(); )
			{
				Orb orb = it.next();
				if (!owners.get(orb).prepare(orb, planned))
				{
					it.remove();
					faultedNow.add(orb);
				}
			}
		}
		Set<Orb> enabled = EnumSet.noneOf(Orb.class);
		enabled.addAll(rings.keySet());
		StateBuilder sb = builder;
		boolean hideSpec = !fixed && shown.contains(Orb.SPEC) && sb != null && sb.hiddenOnPurpose(Orb.SPEC);
		if (hideSpec)
		{
			// switched off by the player's own setting: the game's box stays invisible too (nothing to click)
			enabled.add(Orb.SPEC);
		}
		n.setBlockClicks(config.noClickThrough());
		Map<Orb, Rectangle> interactive = new EnumMap<>(rings);
		if (preview != null)
		{
			// The drag gesture owns this pointer. The native button returns when the ring settles.
			interactive.remove(preview);
		}
		Map<Orb, Rectangle> fallbackSpots = fallbackPositions();
		fallbackSpots.keySet().retainAll(shown);
		if (hideSpec)
		{
			fallbackSpots.remove(Orb.SPEC);
		}
		n.applyPrepared(interactive, enabled, fallbackSpots);
		if (!n.unreachable().isEmpty())
		{
			// the box could not be put under its ring (or the check after placing failed): the game orb is at home
			// now, so the ring goes; tried again after a while, never every other frame
			// Fable review N1: a ring refused while a neighbour is newly given back (its ring faulted, or it was
			// switched off) is not a placement failure of its own: the default spots make room for that orb's box, and
			// RuneLite draws them there the next frame. Until then the ring is only skipped, not held back for seconds.
			if (frame && !faulted.containsAll(faultedNow))
			{
				noHoldThrough = frameNo + 1;
			}
			boolean makingRoom = frameNo <= noHoldThrough;
			for (Orb o : n.unreachable())
			{
				if (o == release || o.isMapControl() || n.collidedWithCompass(o) || makingRoom)
				{
					continue;
				}
				failedSig.put(o, layoutSignature(n, planned, shape));
				dryOk.put(o, 0);
				failedAt.put(o, frameNo);
				if (frameNo <= xpRetriesThrough)
				{
					pendingXpRecovery.add(o);
				}
				// M-1: a placement that fails again after the dry run let it back waits twice as long each time
				retryWait.merge(o, 2 * RETRY_AFTER_FRAMES, (a, b) -> Math.min(2 * a, MAX_HOLD_OFF_FRAMES));
				if (doubtLogged.add(o + "placement"))
				{
					log.warn("The click box of the {} orb could not be put under its ring; the game's orb is used", o);
					Failsafe.noteFallback(o.name(), "click box could not be placed, game orb used");
				}
			}
			blocked.addAll(n.unreachable());
			ringBlocked = blocked;
		}
		Map<Orb, Rectangle> verified = new EnumMap<>(Orb.class);
		verified.putAll(rings);
		verified.keySet().removeAll(n.unreachable());
		if (frame)
		{
			noteFaults(faultedNow, verified.keySet(), shown);
		}
		pendingXpRecovery.removeAll(verified.keySet());
		if (release != null)
		{
			Rectangle drop = verified.get(release);
			if (drop == null)
			{
				log.debug("Release of {} rejected by {}", release, n.unreachable().contains(release)
					? "native widget placement" : blocked.contains(release) ? "layout clearance" : "missing ring");
			}
			else if (!profileLoading() && singleDrag.complete(drag))
			{
				drag.overlay.saveDrag(new java.awt.Point((int) drop.getCenterX(), (int) drop.getCenterY()), width, height);
			}
		}
		if (frame && freeSingles)
		{
			for (Overlay overlay : overlays)
			{
				SingleOrbOverlay single = (SingleOrbOverlay) overlay;
				Orb orb = single.anchorOrb();
				if (!orb.isMapControl() && orb != preview && verified.containsKey(orb)
					&& single.savedLocation(width, height) != null)
				{
					lastFreePositions.put(orb, verified.get(orb));
				}
			}
		}
		appliedShape = shape;
		appliedRings = java.util.Collections.unmodifiableMap(verified);
		ClickGuard guard = clickGuard;
		if (guard != null)
		{
			guard.update(verified.values(), n.clickTargets(), shape,
				freeSingles ? n.nativeCompassBounds() : java.util.Collections.emptyList());
		}
		noteCoreFlick(verified.containsKey(Orb.PRAYER));
	}

	/** Frames a bar's new size must hold (the mouse let go, or resting) before it is saved as the settings. */
	static final int RESIZE_SETTLE_FRAMES = 15;
	private final Map<Orb, int[]> resizing = new EnumMap<>(Orb.class);
	private final Map<Orb, Integer> resizeSteady = new EnumMap<>(Orb.class);

	/**
	 * RuneLite's own resize of a single bar (Alt-drag its edge) becomes the bar's length and width settings once it
	 * holds still; RuneLite's stored box size is then dropped, so the settings stay the one place the size lives and
	 * either way of setting it works.
	 */
	private void saveBarResizes(int width, int height)
	{
		for (Overlay overlay : overlays)
		{
			if (!(overlay instanceof SingleOrbOverlay))
			{
				continue;
			}
			SingleOrbOverlay single = (SingleOrbOverlay) overlay;
			Orb o = single.anchorOrb();
			single.updateResize(appliedRings.get(o), width, height, singleSettle, appliedRings);
			int[] asked = single.resizedSettings();
			if (asked == null)
			{
				resizing.remove(o);
				resizeSteady.remove(o);
				if (single.getPreferredSize() != null && !single.bars())
				{
					// a box size left from the Bars look: an orb's size comes from its settings
					single.setPreferredSize(null);
					overlayManager.saveOverlay(single);
				}
				continue;
			}
			if (!java.util.Arrays.equals(asked, resizing.put(o, asked)))
			{
				resizeSteady.put(o, 0);
				continue;
			}
			if (resizeSteady.merge(o, 1, Integer::sum) < RESIZE_SETTLE_FRAMES)
			{
				continue;
			}
			resizing.remove(o);
			resizeSteady.remove(o);
			if (configManager != null)
			{
				if (asked[0] != com.superorbs.BarSizes.length(config, o))
				{
					configManager.setConfiguration(SuperOrbsConfig.GROUP, com.superorbs.BarSizes.key(o, true),
						String.valueOf(asked[0]));
				}
				if (asked[1] != com.superorbs.BarSizes.width(config, o))
				{
					configManager.setConfiguration(SuperOrbsConfig.GROUP, com.superorbs.BarSizes.key(o, false),
						String.valueOf(asked[1]));
				}
			}
			single.finishResize(width, height);
			single.setPreferredSize(null);
			overlayManager.saveOverlay(single);
		}
	}

	/**
	 * The look drawn this frame. Bars pinned on the game's orb spots (fixed mode with "Move orbs as a group") would lie
	 * over the minimap and each other, so there the orbs are drawn in the Square look instead.
	 */
	static OrbLook effectiveLook(OrbLook chosen, boolean pinned)
	{
		return chosen == OrbLook.BARS && pinned ? OrbLook.SQUARE : chosen;
	}

	/** What this single overlay's orb takes up this frame: a bar in the Bars look, else an orb at its own size. */
	private com.superorbs.overlay.Footprint footprint(Orb o)
	{
		if (frameLook == OrbLook.BARS && !o.isMapControl())
		{
			for (Overlay overlay : overlays)
			{
				if (overlay instanceof SingleOrbOverlay && ((SingleOrbOverlay) overlay).anchorOrb() == o)
				{
					return ((SingleOrbOverlay) overlay).footprintNow();
				}
			}
			double scale = com.superorbs.BarSizes.scale(config);
			return com.superorbs.overlay.Footprint.bar(com.superorbs.BarSizes.face(config, o, scale), scale);
		}
		return com.superorbs.overlay.Footprint.orb(OrbPainter.scaleOf(sizePercent(o)));
	}

	private static boolean onCanvas(Rectangle disc, int extra, int width, int height)
	{
		return disc.x >= extra && disc.y >= extra
			&& disc.x + disc.width <= width - extra && disc.y + disc.height <= height - extra;
	}

	@Subscribe
	public synchronized void onPluginChanged(PluginChanged event)
	{
		String name = event.getPlugin().getName();
		if (started && event.getPlugin() instanceof net.runelite.client.plugins.stretchedmode.StretchedModePlugin)
		{
			registerSingleDrag();
		}
		for (String conflict : CONFLICTS)
		{
			checkConflictsSoon |= conflict.equalsIgnoreCase(name);
		}
		if (event.getPlugin() instanceof net.runelite.client.plugins.prayer.PrayerPlugin)
		{
			coreFlickNoteDue = true;
		}
		if (MIX_PLUGINS.contains(name))
		{
			if (!event.isLoaded())
			{
				warnedMixPlugins.remove(name);
			}
			checkMixPlugins = true;
		}
	}

	private synchronized void warnAboutMixedOrbOverlays()
	{
		if (!started || !checkMixPlugins || pluginManager == null || client == null
			|| client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		try
		{
			for (Plugin plugin : pluginManager.getPlugins())
			{
				String name = plugin.getName();
				if (MIX_PLUGINS.contains(name) && pluginManager.isPluginActive(plugin) && !warnedMixPlugins.contains(name))
				{
					client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE, "", "All-in-One Orbs: "
						+ name + MIX_NOTES.get(name), null);
					warnedMixPlugins.add(name);
				}
			}
			checkMixPlugins = false;
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.reportAlone(log, "the orb compatibility message", ex);
		}
	}

	/**
	 * Review 2 (Plugin Hub: no changes to RuneLite's own overlays): RuneLite's Prayer plugin can draw its flick marker
	 * on the game's prayer orb, which this plugin moved, so it would float beside our ring. It is no longer taken out;
	 * a chat note once per login (and after that plugin or its setting changes) names the setting to change.
	 */
	private void noteCoreFlick(boolean ownsPrayer)
	{
		if (!ownsPrayer || !coreFlickNoteDue || client == null || client.getGameState() != GameState.LOGGED_IN
			|| configManager == null)
		{
			return;
		}
		coreFlickNoteDue = false;
		try
		{
			String where = configManager.getConfiguration("prayer", "prayerFlickLocation");
			if (corePrayerActive() && pluginManager != null && ("PRAYER_ORB".equals(where) || "BOTH".equals(where)))
			{
				client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE, "", CORE_FLICK_NOTE, null);
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.reportAlone(log, "the prayer flick note", ex);
		}
	}

	static final String CORE_FLICK_NOTE = "All-in-One Orbs: RuneLite's Prayer plugin draws its flick marker where the"
		+ " game's prayer orb used to be. Set its \"Pray flick location\" to Prayer bar or None.";
	static final String CORE_MINIMAP_NOTE = "All-in-One Orbs: the minimap stays where RuneLite's own minimap spot puts"
		+ " it. Alt-drag it to move it, or Alt + right-click it for the game's place.";
	private volatile boolean coreFlickNoteDue = true;
	private volatile boolean coreMinimapNoteDue = true;

	private boolean corePrayerActive()
	{
		if (pluginManager == null)
		{
			return true;
		}
		for (Plugin plugin : pluginManager.getPlugins())
		{
			if (plugin instanceof net.runelite.client.plugins.prayer.PrayerPlugin && pluginManager.isPluginActive(plugin))
			{
				return true;
			}
		}
		return false;
	}

	/** The boxes the default spots last kept clear of, with the orbs and canvas size they were read for. */
	private List<Object> lastKeepClear = java.util.Collections.emptyList();

	/**
	 * Fable review N1: status orbs whose ring faulted (see faultedNow in the widget pass). One stays listed until its
	 * ring has been drawn for {@link #RETRY_AFTER_FRAMES} frames in a row (longer when it keeps coming back), so a fault that comes and goes does not move
	 * the default spots back and forth.
	 */
	private final Set<Orb> faulted = EnumSet.noneOf(Orb.class);
	private final Map<Orb, Integer> faultFreeFrames = new EnumMap<>(Orb.class);
	/** Fable review N1: clean frames a faulted orb needs before it leaves {@link #faulted}; doubles when it re-faults soon. */
	private final Map<Orb, Integer> cleanNeeded = new EnumMap<>(Orb.class);
	/** Fable review N1: the frame each orb last left {@link #faulted}. */
	private final Map<Orb, Long> leftFaultsAt = new EnumMap<>(Orb.class);
	/** Fable review N1: up to this frame a ring the check after placing refuses is skipped, not held back. */
	private long noHoldThrough = Long.MIN_VALUE;


	/** Fable review N1: no fault, room or skip window outlives a restart, logout or world hop. */
	private void forgetFaults()
	{
		if (!lastKeepClear.isEmpty())
		{
			// Opus review: the default spots were moved for orbs kept clear of; with the key emptied here the next pass
			// would see no change and leave them moved
			defaultKeys.clear();
		}
		faulted.clear();
		faultFreeFrames.clear();
		cleanNeeded.clear();
		leftFaultsAt.clear();
		lastKeepClear = java.util.Collections.emptyList();
		noHoldThrough = Long.MIN_VALUE;
	}

	/**
	 * Fable review N1: the shown status orbs that stay the game's: switched off, or their ring faulted. A ring held back
	 * after a failed placement has no effect on the layout (the layout keeps clear of the game parts that make the dry
	 * run fail up front instead, see {@link #keepClearOf}). Map lookups only, no widget read.
	 */
	private Set<Orb> givenBack(Set<Orb> shown)
	{
		// the switched-on status orbs from the pass's shared key (bit = ordinal), so no config read is added per pass
		int on = keyBase().enabledBits;
		Set<Orb> givenBack = EnumSet.noneOf(Orb.class);
		for (Orb orb : Orb.STATUS_ORBS)
		{
			if (shown.contains(orb) && ((on & (1 << orb.ordinal())) == 0 || faulted.contains(orb)))
			{
				givenBack.add(orb);
			}
		}
		return givenBack;
	}

	/**
	 * Fable review N1: the game's boxes of these orbs at home (where a faulted one goes once it is handed back, so the key
	 * stays steady), and for the group the game's world map globe (the dry run gives up a ring whose band reaches it, so
	 * the default spot keeps clear of it up front rather than holding that ring back; a hold has no effect on the
	 * layout) and the round minimap (owner 2026-12-12: a column from the hitpoints orb's home ran down over it). When
	 * they differ from the last pass every default spot is computed again. No home box is read while none is given
	 * back; the globe is the same read the dry run makes this pass, the minimap the same lookup that hides game parts.
	 */
	/** The round minimap's cover the last time it was shown, and the canvas width then (see steadyMinimapCover). */
	private List<Rectangle> shownMinimapCover;
	private int shownMinimapCanvasWidth;
	private int shownMinimapMode;

	/**
	 * The round minimap's cover for the bars' default spots. While Hide minimap hides it, the spot it was last shown
	 * at, so hiding or showing it (the eye button, the key, the menu entry) never moves the orbs (tester 2026-12-12:
	 * "clicking the eye moves my orbs"). Hidden since the start of the session: nothing, as before.
	 */
	private List<Rectangle> steadyMinimapCover(GameParts g)
	{
		List<Rectangle> now = NativeOrbs.minimapCover(g.minimaps());
		int width = client.getRealDimensions() != null ? client.getRealDimensions().width : client.getCanvasWidth();
		int mode = !client.isResized() ? 0 : client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) == 0 ? 1 : 2;
		if (!now.isEmpty())
		{
			if (!now.equals(shownMinimapCover))
			{
				shownMinimapCover = now;
			}
			shownMinimapCanvasWidth = width;
			shownMinimapMode = mode;
			return now;
		}
		List<Rectangle> was = shownMinimapCover;
		// another window mode or layout: that minimap was never shown here
		if (was == null || mode != shownMinimapMode || config == null || !config.hideMinimap())
		{
			return now;
		}
		if (width != shownMinimapCanvasWidth)
		{
			// the window changed while hidden: the minimap keeps to the right edge (as the eye does, Fable m5)
			List<Rectangle> moved = new ArrayList<>(was.size());
			for (Rectangle r : was)
			{
				Rectangle m = new Rectangle(r);
				m.translate(width - shownMinimapCanvasWidth, 0);
				moved.add(m);
			}
			shownMinimapCover = moved;
			shownMinimapCanvasWidth = width;
			return moved;
		}
		return was;
	}

	private List<Rectangle> keepClearOf(NativeOrbs n, Set<Orb> givenBack, Set<Orb> shown, boolean group, int width,
		int height)
	{
		List<Rectangle> keepClear = givenBack.isEmpty() ? java.util.Collections.emptyList() : n.homeBoxes(givenBack);
		if (group)
		{
			List<Rectangle> globe = n.mapObstacles(GameParts.Part.WORLD_MAP, shown);
			// Owner 2026-12-12: the round minimap too (moved with the detached block, or in the game's place): a column
			// from the hitpoints orb's home ran down over it
			List<Rectangle> minimap = gameParts == null ? java.util.Collections.emptyList()
				: NativeOrbs.minimapCover(gameParts.minimaps());
			if (!globe.isEmpty() || !minimap.isEmpty())
			{
				keepClear = new ArrayList<>(keepClear);
				keepClear.addAll(globe);
				keepClear.addAll(minimap);
			}
		}
		// Astra review 5: the clear spot also depends on the look and the group's spacing (a new layout object)
		Object stamp = null;
		if (group && !keepClear.isEmpty())
		{
			for (Overlay overlay : overlays)
			{
				if (overlay instanceof OrbGroupOverlay)
				{
					stamp = ((OrbGroupOverlay) overlay).layoutStamp();
				}
			}
		}
		List<Object> key = keepClear.isEmpty() ? java.util.Collections.emptyList()
			: java.util.Arrays.asList(keepClear, EnumSet.copyOf(givenBack), width, height, frameLook, stamp);
		if (!key.equals(lastKeepClear))
		{
			lastKeepClear = key;
			defaultKeys.clear();
			// this pass and the next frame's, the first one RuneLite draws at the new default spots
			noHoldThrough = frameNo + 1;
		}
		return keepClear;
	}

	/**
	 * Fable review N1: the group's default spot moved as little as possible so that no ring it draws, nor its click box,
	 * reaches the game's box of an orb that stays the game's. Before, the first ring sat on the hitpoints orb's home
	 * even with hitpoints off, and a row pushed in from the canvas edge or a column could run over such a box. The same
	 * nearest-first search as single rings.
	 *
	 * @return the overlay's top-left, unchanged when it is already clear or no clear spot is near
	 */
	private java.awt.Point clearOfGivenBack(NativeOrbs n, OrbGroupOverlay group, java.awt.Point want, Set<Orb> givenBack,
		List<Rectangle> keepClear, OrbShape shape, int width, int height)
	{
		// the game's button sizes do not depend on where the group goes: read once, not per candidate
		Map<Orb, List<java.awt.Dimension>> buttons = new EnumMap<>(Orb.class);
		for (Map.Entry<Orb, Rectangle> e : group.boundsAt(want, width, height).entrySet())
		{
			buttons.put(e.getKey(), n.buttonSizes(e.getKey(), e.getValue()));
		}
		if (groupClearAt(group, want, givenBack, keepClear, buttons, shape, width, height))
		{
			return want;
		}
		int[] offs = SingleSpots.offsets();
		for (int i = 0; i < offs.length; i += 2)
		{
			java.awt.Point at = new java.awt.Point(want.x + offs[i], want.y + offs[i + 1]);
			if (groupClearAt(group, at, givenBack, keepClear, buttons, shape, width, height))
			{
				return at;
			}
		}
		return want;
	}

	private static boolean groupClearAt(OrbGroupOverlay group, java.awt.Point at, Set<Orb> givenBack,
		List<Rectangle> keepClear, Map<Orb, List<java.awt.Dimension>> buttons, OrbShape shape, int width, int height)
	{
		for (Map.Entry<Orb, Rectangle> e : group.boundsAt(at, width, height).entrySet())
		{
			if (givenBack.contains(e.getKey()))
			{
				continue; // a faulted orb's own slot: its game orb is at home, or back under this ring
			}
			Rectangle ring = e.getValue();
			int extra = OrbPainter.outerMargin(ring);
			if (!onCanvas(ring, extra, width, height)
				|| !SingleSpots.clearOf(shape, ring, NativeOrbs.clickBoxesAt(ring, buttons.get(e.getKey())), keepClear))
			{
				return false;
			}
		}
		return true;
	}

	private void noteFaults(Set<Orb> faultedNow, Set<Orb> ringed, Set<Orb> shown)
	{
		for (Orb o : faultedNow)
		{
			if (faulted.add(o))
			{
				// a fault that comes back soon after the orb left the list keeps it listed twice as long next time,
				// so one that recurs every few seconds does not move the group aside and back each time
				Long left = leftFaultsAt.get(o);
				int need = cleanNeeded.getOrDefault(o, RETRY_AFTER_FRAMES);
				cleanNeeded.put(o, left != null && frameNo - left <= 4L * need
					? Math.min(2 * need, MAX_HOLD_OFF_FRAMES) : RETRY_AFTER_FRAMES);
			}
			faultFreeFrames.put(o, 0);
		}
		for (java.util.Iterator<Orb> it = faulted.iterator(); it.hasNext();)
		{
			Orb o = it.next();
			if (!shown.contains(o) || !orbEnabled(o))
			{
				it.remove();
				faultFreeFrames.remove(o);
				cleanNeeded.remove(o);
				leftFaultsAt.remove(o);
			}
			else if (ringed.contains(o) && faultFreeFrames.merge(o, 1, Integer::sum)
				>= cleanNeeded.getOrDefault(o, RETRY_AFTER_FRAMES))
			{
				it.remove();
				faultFreeFrames.remove(o);
				leftFaultsAt.put(o, frameNo);
			}
			else if (!ringed.contains(o))
			{
				faultFreeFrames.put(o, 0);
			}
		}
	}

	/** A queued rebuild invalidates the previous profile immediately, even during consecutive switches. */
	private final java.util.concurrent.atomic.AtomicReference<Object> pendingProfile =
		new java.util.concurrent.atomic.AtomicReference<>();
	private final Set<String> faceBoxChecked = new java.util.HashSet<>();
	private Map<Orb, Rectangle> groupSeeds = java.util.Collections.emptyMap();

	private synchronized void migrateSingles()
	{
		if (pendingProfile.get() != null)
		{
			groupSeeds = java.util.Collections.emptyMap();
			return;
		}
		for (Overlay overlay : overlayView)
		{
			if (overlay instanceof SingleOrbOverlay && overlay.isMovable())
			{
				Failsafe.quietly(() -> faceBoxOnce((SingleOrbOverlay) overlay));
				if (!groupSeeds.isEmpty() && pendingProfile.get() == null && faceBoxChecked.contains(overlay.getName()))
				{
					startWhereTheGroupHadIt(overlay, groupSeeds);
				}
			}
		}
		groupSeeds = java.util.Collections.emptyMap();
	}

	/**
	 * Owner live 2026-12-12: a single ring's or bar's RuneLite box is its face now, not its painted box. A spot RuneLite
	 * saved before that was the painted box's corner: it is moved once by the face's inset (the face stays on the same
	 * pixels) and saved, and a marker in the profile says it was done.
	 */
	private void faceBoxOnce(SingleOrbOverlay single)
	{
		String name = single.getName();
		if (faceBoxChecked.contains(name) || configManager == null || profileLoading())
		{
			return;
		}
		String marker = name + "FaceBox";
		if (configManager.getConfiguration(SuperOrbsConfig.GROUP, marker) != null)
		{
			faceBoxChecked.add(name);
			return;
		}
		java.awt.Point pref = single.getPreferredLocation();
		// only a spot RuneLite loaded from the profile (one we placed this session is already the face's)
		java.awt.Point stored = configManager.getConfiguration("runelite", name + "_preferredLocation",
			java.awt.Point.class);
		if (pendingProfile.get() != null || !java.util.Objects.equals(pref, stored))
		{
			return;
		}
		if (pref != null)
		{
			java.awt.Point in = single.footprintNow().inset();
			java.awt.Point moved = new java.awt.Point(pref.x + in.x, pref.y + in.y);
			CanvasPlacement position = canvasPositions.get(name);
			if (position != null)
			{
				position.legacySpotMoved(pref, moved, in);
			}
			single.setPreferredLocation(moved);
			overlayManager.saveOverlay(single);
		}
		configManager.setConfiguration(SuperOrbsConfig.GROUP, marker, "1");
		faceBoxChecked.add(name);
	}

	private boolean settleSingles(NativeOrbs n, Set<Orb> shown, Set<Orb> givenBack, int width, int height,
		SingleOrbDrag.Motion drag)
	{
		List<SingleOrbOverlay> singles = new ArrayList<>();
		for (Overlay o : overlays)
		{
			if (o instanceof SingleOrbOverlay && o.isMovable() && shown.contains(((SingleOrbOverlay) o).anchorOrb()))
			{
				singles.add((SingleOrbOverlay) o);
			}
		}
		if (singles.isEmpty())
		{
			return false;
		}
		double scale = OrbPainter.scaleOf(config.scalePercent());
		OrbShape shape = OrbShape.forLook(frameLook);
		double gap = Math.max(0, Math.min(config.gap(), 100)) * scale;
		java.util.function.ToIntFunction<Orb> percent = this::sizePercent;
		List<Rectangle> controls = new ArrayList<>(n.mapObstacles(GameParts.Part.WORLD_MAP, shown));
		controls.addAll(n.mapObstacles(GameParts.Part.XP_ORB, shown));
		controls.addAll(n.mapObstacles(GameParts.Part.LOGOUT_X, shown));
		// Fable review N1: the game's orb of a switched-off or faulted orb, shown at home. A faulted ring that sits on its
		// own home box is left out of the settle instead (it keeps its spot, never pushed off its own
		// home), while the other rings keep clear of that box and of the ring itself (it comes back there): the box is
		// wider than the ring (number plate), and in the modern layout it reaches the neighbours' spots, so keeping
		// clear of the ring alone let the check give them up (live geometry, 2026-12-12).
		Set<Orb> off = EnumSet.copyOf(givenBack);
		for (java.util.Iterator<SingleOrbOverlay> it = singles.iterator(); it.hasNext();)
		{
			SingleOrbOverlay single = it.next();
			Orb o = single.anchorOrb();
			if (faulted.contains(o) && off.contains(o)
				&& (drag == null || drag.overlay != single))
			{
				Rectangle at = single.getBounds();
				for (Rectangle home : n.homeBoxes(EnumSet.of(o)))
				{
					if (at != null && at.intersects(home))
					{
						it.remove();
						controls.add(footprint(o).faceAt(at.x, at.y));
						break;
					}
				}
			}
		}
		if (singles.isEmpty())
		{
			return false;
		}
		if (!off.isEmpty())
		{
			controls.addAll(n.homeBoxes(off));
		}
		boolean barsNow = frameLook == OrbLook.BARS;
		// bars keep off the visible minimap as well (read only in Bars: the rings' frames are unchanged)
		singleSettle.barsAvoid(barsNow && gameParts != null ? steadyMinimapCover(gameParts)
			: java.util.Collections.emptyList());
		Rectangle panel = sidePanel();
		List<Rectangle> panelList = panel == null ? java.util.Collections.emptyList() : java.util.List.of(panel);
		singleSettle.autoAvoid(panelList);
		singleSettle.snapTo(panelList);
		updateSnapScale();
		boolean moved = singleSettle.settleFootprints(singles,
			o -> n.buttonSizes(o, footprint(o).face(new java.awt.Point())),
			o -> (!barsNow || o.isMapControl()) && StateBuilder.maySecondLine(config, o)
				? OrbPainter.labelStrip(OrbPainter.scaleOf(percent.applyAsInt(o))) : 0,
			this::footprint, width, height, shape,
			gap, n.mapObstacles(GameParts.Part.COMPASS, shown), controls, drag);
		if (moved)
		{
			log.debug("Single rings moved apart (order {})", singleSettle.order());
		}
		return moved;
	}

	/**
	 * On-screen pixels per game pixel: RuneLite's Stretched Mode draws the game larger (owner: "Resizable scaling" 50 %
	 * shows each game pixel as 1.5 on screen); 1 otherwise.
	 */
	private void updateSnapScale()
	{
		if (client == null || !client.isStretchedEnabled())
		{
			singleSettle.screenScale(1);
			return;
		}
		java.awt.Dimension shown = client.getStretchedDimensions();
		java.awt.Dimension real = client.getRealDimensions();
		if (shown == null || real == null || real.width <= 0 || shown.width <= 0 || real.height <= 0 || shown.height <= 0)
		{
			singleSettle.screenScale(1);
			return;
		}
		singleSettle.screenScale((double) shown.width / real.width, (double) shown.height / real.height);
	}

	private final OrbWatchdog watchdog = new OrbWatchdog();
	private final Set<String> doubtLogged = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/** True when this orb must be left to the game: its widgets look wrong, or the game's own number disagrees. */
	private final Set<Orb> distrusted = EnumSet.noneOf(Orb.class);
	/** Orbs whose placement failed: left to the game until this frame. */
	private final Map<Orb, Integer> failedSig = new EnumMap<>(Orb.class);
	private final Map<Orb, Integer> dryOk = new EnumMap<>(Orb.class);
	private final Map<Orb, Integer> retryWait = new EnumMap<>(Orb.class);
	private final Map<Orb, Long> failedAt = new EnumMap<>(Orb.class);
	/** About 10 s of frames: a handed-back orb whose cause went away is tried again after this long (M-1). */
	static final int QUIET_RETRY_FRAMES = 600;
	private Set<Orb> lastDryFail = EnumSet.noneOf(Orb.class);
	/** Frames the dry run must pass in a row before an orb whose placement failed is tried again. */
	static final int RETRY_AFTER_FRAMES = 30;

	/** The verified rings whose pixels were presented. Safe to read from AWT. */
	private java.util.Collection<Rectangle> drawnNow()
	{
		return drawnOrbs(false);
	}

	private java.util.Collection<Rectangle> drawnStatusOrbs()
	{
		return drawnOrbs(true);
	}

	private java.util.Collection<Rectangle> drawnOrbs(boolean statusOnly)
	{
		Map<Orb, Rectangle> verified = appliedRings;
		if (verified.isEmpty())
		{
			return java.util.Collections.emptyList();
		}
		List<Rectangle> shown = new ArrayList<>(verified.size());
		for (Overlay overlay : overlayView)
		{
			OrbBounds bounds = (OrbBounds) overlay;
			for (Map.Entry<Orb, Rectangle> entry : bounds.lastBounds().entrySet())
			{
				if ((!statusOnly || !entry.getKey().isMapControl()) && entry.getValue().equals(verified.get(entry.getKey())))
				{
					shown.add(entry.getValue());
				}
			}
		}
		return shown;
	}

	private java.util.Collection<Rectangle> tooltipObstacles()
	{
		List<Rectangle> occupied = new ArrayList<>(appliedRings.size());
		for (Overlay overlay : overlayView)
		{
			OrbBounds bounds = (OrbBounds) overlay;
			for (Map.Entry<Orb, Rectangle> entry : bounds.lastBounds().entrySet())
			{
				Orb orb = entry.getKey();
				Rectangle disc = entry.getValue();
				if (bounds.drawnFrame(orb) == frameNo && disc.equals(appliedRings.get(orb)))
				{
					occupied.add(com.superorbs.overlay.OrbTooltips.ringReach(disc));
					Rectangle label = bounds.labelBounds(orb, frameNo);
					if (label != null)
					{
						occupied.add(label);
					}
				}
			}
		}
		return occupied;
	}

	/** Fable review O3: the orb sizes of the widget pass under way (client thread); null outside a pass. */
	private int[] passSizes;

	private int[] orbSizesNow()
	{
		int[] sizes = new int[Orb.values().length];
		for (Orb o : Orb.values())
		{
			sizes[o.ordinal()] = OrbSizes.percent(config, o);
		}
		return sizes;
	}

	/** {@link OrbSizes#percent}, from the pass's single read when a widget pass is under way. */
	private int sizePercent(Orb o)
	{
		int[] sizes = passSizes;
		return sizes != null ? sizes[o.ordinal()] : OrbSizes.percent(config, o);
	}

	/** Changes when the rings, the window, a layout setting or the game's orb widgets change. */
	private int layoutSignature(NativeOrbs n, Map<Orb, Rectangle> planned, OrbShape shape)
	{
		int h = planned.hashCode();
		h = 31 * h + client.getCanvasWidth();
		h = 31 * h + client.getCanvasHeight();
		h = 31 * h + config.scalePercent();
		for (Orb o : Orb.values())
		{
			h = 31 * h + sizePercent(o);
		}
		h = 31 * h + config.gap();
		h = 31 * h + shape.ordinal();
		h = 31 * h + String.valueOf(config.arrangement()).hashCode();
		h = 31 * h + String.valueOf(config.order()).hashCode();
		h = 31 * h + (config.groupOrbs() ? 1 : 0);
		for (Orb o : Orb.values())
		{
			h = 31 * h + String.valueOf(n.homeCentre(o)).hashCode();
		}
		return h;
	}

	private boolean distrusts(NativeOrbs n, Orb o, Vitals v, boolean frame, String why)
	{
		if (why != null)
		{
			if (doubtLogged.add(o + why))
			{
				log.warn("The game's {} orb is not what All-in-One Orbs expects ({}); it is left alone", o, why);
				Failsafe.noteFallback(o.name(), "game orb not as expected (" + why + "), left alone");
			}
			return true;
		}
		if (v == null || !v.loggedIn)
		{
			return false;
		}
		int ours;
		switch (o)
		{
			case HP:
				ours = v.hp;
				break;
			case PRAYER:
				ours = v.prayer;
				break;
			case RUN:
				ours = v.runEnergy;
				break;
			default:
				ours = v.specEnergy;
				break;
		}
		boolean was = watchdog.isTripped(o);
		// the comparison counts frames: the script posts between two frames only look
		boolean tripped = frame ? watchdog.check(o, ours, n.gameText(o), clock.getAsLong()) : was;
		if (tripped && !was && doubtLogged.add(o + "watchdog"))
		{
			log.warn("All-in-One Orbs shows {} for the {} orb but the game's own orb says {}; the game's orb is used",
				ours, o, n.gameText(o));
			Failsafe.noteFallback(o.name(), "number check failed (ours " + ours + ", game " + n.gameText(o) + "), game orb used");
		}
		return tripped;
	}

	private Set<GameParts.Part> hiddenParts(boolean orbsAway)
	{
		Set<GameParts.Part> s = EnumSet.noneOf(GameParts.Part.class);
		if (config.hideMinimap())
		{
			s.add(GameParts.Part.MINIMAP);
		}
		if (config.hideXpOrb())
		{
			s.add(GameParts.Part.XP_ORB);
		}
		if (config.hideWorldMap())
		{
			s.add(GameParts.Part.WORLD_MAP);
		}
		if (config.hideStore())
		{
			s.add(GameParts.Part.STORE);
		}
		if (config.hideActivityAdviser())
		{
			s.add(GameParts.Part.ACTIVITY_ADVISER);
		}
		if (config.hideWiki())
		{
			s.add(GameParts.Part.WIKI);
		}
		if (config.hideCompass())
		{
			s.add(GameParts.Part.COMPASS);
		}
		if (config.hideLogoutX())
		{
			s.add(GameParts.Part.LOGOUT_X);
		}
		if (orbsAway)
		{
			s.add(GameParts.Part.ORB_BOXES);
		}
		return s;
	}

	synchronized void registerOverlays()
	{
		// where each ring sits in the group now: single rings with no saved spot start there (owner round 1, A1)
		Map<Orb, Rectangle> groupSpots = new EnumMap<>(Orb.class);
		for (Overlay o : overlays)
		{
			canvasPositions.remove(o.getName());
			if (o instanceof OrbGroupOverlay)
			{
				groupSpots.putAll(((OrbGroupOverlay) o).lastBounds());
			}
		}
		if (!appliedRings.isEmpty())
		{
			clearGuard();
			NativeOrbs nativeWidgets = nativeOrbs;
			if (nativeWidgets != null)
			{
				if (clientThread == null || client.isClientThread())
				{
					Failsafe.quietly(nativeWidgets::restoreAll);
				}
				else
				{
					clientThread.invokeLater(() ->
					{
						if (nativeOrbs == nativeWidgets && appliedRings.isEmpty())
						{
							Failsafe.quietly(nativeWidgets::restoreAll);
						}
					});
				}
			}
		}
		removeOverlays();
		singleDrag.cancel();
		previewOverlay = null;
		lastFreePositions.clear();
		defaults.clear();
		defaultKeys.clear();
		singleSettle.reset();
		builtFixed = client != null && client.getGameState() == GameState.LOGGED_IN && !client.isResized();
		boolean grouped = config.groupOrbs();
		ringBlocked = EnumSet.noneOf(Orb.class);
		if (builtFixed)
		{
			// Fixed mode always uses singles, pinned when grouping is selected.
			for (Orb o : Orb.values())
			{
				if (orbEnabled(o) && (!o.isMapControl() || mapControls.contains(o)))
				{
					overlays.add(new SingleOrbOverlay(o, config, overlaySource, () -> clock.getAsLong()).menuOpen(this::menuOpenNow).fixed(!grouped));
				}
			}
		}
		else if (grouped)
		{
			overlays.add(new OrbGroupOverlay(config, overlaySource, () -> clock.getAsLong()));
		}
		else
		{
			for (Orb o : Orb.values())
			{
				if (orbEnabled(o) && (!o.isMapControl() || mapControls.contains(o)))
				{
					overlays.add(new SingleOrbOverlay(o, config, overlaySource, () -> clock.getAsLong()).menuOpen(this::menuOpenNow));
				}
			}
		}
		for (Overlay o : overlays)
		{
			configureOrbOverlay(o);
		}
		groupSeeds = pendingProfile.get() == null && !profileLoading() ? groupSpots : java.util.Collections.emptyMap();
		overlayView = java.util.Collections.unmodifiableList(new ArrayList<>(overlays));
		builtGrouped = grouped; // published with the overlay list it was built for
	}

	/** The "Hover glow" setting, read on start and on its change (never per frame). */
	private volatile boolean hoverGlow = true;

	private void configureOrbOverlay(Overlay overlay)
	{
		OrbBounds orb = (OrbBounds) overlay;
		orb.useFrames(() -> frameNo);
		orb.useLook(() -> frameLook);
		orb.useHover(new com.superorbs.overlay.HoverSource()
		{
			@Override
			public int level(Orb o)
			{
				return hoverLevel(o);
			}

			@Override
			public boolean glows()
			{
				return hoverGlow;
			}

			@Override
			public boolean marksLiveSpot(Orb o)
			{
				// tester 2026-12-12: the whole face is the game's button, so there is no smaller spot to show
				NativeOrbs n = nativeOrbs;
				return n == null || !n.coversWholeFace(o);
			}
		});
		orb.usePlacement(() -> appliedRings);
		if (overlay.isMovable())
		{
			CanvasPlacement position = trackCanvasPosition(overlay);
			if (overlay instanceof SingleOrbOverlay)
			{
				position.legacyInset(((SingleOrbOverlay) overlay)::legacyInset);
			}
			orb.useCanvasPlacement(position);
		}
		overlayManager.add(overlay);
	}

	/** A map widget can load or disappear independently of the status orbs. */
	private void syncMapSingles()
	{
		boolean changed = false;
		for (Orb orb : Orb.MAP_CONTROLS)
		{
			Overlay existing = null;
			for (Overlay overlay : overlays)
			{
				if (((OrbBounds) overlay).anchorOrb() == orb)
				{
					existing = overlay;
					break;
				}
			}
			boolean wanted = mapControls.contains(orb);
			if (wanted && existing == null)
			{
				SingleOrbOverlay single = new SingleOrbOverlay(orb, config, overlaySource, () -> clock.getAsLong()).menuOpen(this::menuOpenNow);
				if (builtFixed)
				{
					single.fixed(!builtGrouped);
				}
				overlays.add(single);
				configureOrbOverlay(single);
				changed = true;
			}
			else if (!wanted && existing != null)
			{
				canvasPositions.remove(existing.getName());
				defaults.remove(existing);
				defaultKeys.remove(existing);
				singleSettle.forget(orb);
				lastFreePositions.remove(orb);
				overlayManager.remove(existing);
				overlays.remove(existing);
				changed = true;
			}
		}
		if (changed)
		{
			overlayView = java.util.Collections.unmodifiableList(new ArrayList<>(overlays));
		}
	}

	private CanvasPlacement trackCanvasPosition(Overlay overlay)
	{
		CanvasPlacement position = new CanvasPlacement(configManager, overlay);
		canvasPositions.put(overlay.getName(), position);
		return position;
	}

	private void overlayPositionChanged(String key)
	{
		int suffix = key.lastIndexOf('_');
		if (suffix > 0)
		{
			String field = key.substring(suffix + 1);
			CanvasPlacement position = canvasPositions.get(key.substring(0, suffix));
			if (position != null && ("preferredLocation".equals(field) || "origin".equals(field)
				|| "originX".equals(field) || "originY".equals(field)))
			{
				position.savedPositionChanged();
			}
		}
	}

	/**
	 * "Move orbs as a group" switched off: a single ring with no saved spot (RuneLite loaded none when it was added)
	 * starts where its ring sat in the group, and that spot is saved as if the player had dragged it there, so it is
	 * still there after a restart.
	 */
	private void startWhereTheGroupHadIt(Overlay o, Map<Orb, Rectangle> groupSpots)
	{
		if (!(o instanceof SingleOrbOverlay) || !o.isMovable() || o.getPreferredLocation() != null)
		{
			return;
		}
		Rectangle ring = groupSpots.get(((SingleOrbOverlay) o).anchorOrb());
		if (ring == null)
		{
			return;
		}
		SingleOrbOverlay single = (SingleOrbOverlay) o;
		com.superorbs.overlay.Footprint face = single.footprintNow();
		o.setPreferredLocation(face.faceWidth == ring.width && face.faceHeight == ring.height
			? ring.getLocation() : single.defaultLocation(new java.awt.Point(
				(int) Math.round(ring.getCenterX()), (int) Math.round(ring.getCenterY()))));
		Failsafe.quietly(() -> overlayManager.saveOverlay(o));
	}

	/** The minimap drag handle exists only while "Detached minimap" is on (otherwise nobody gets an Alt box on it). */
	/** RuneLite's config group (its own overlays' saved spots live there). */
	static final String RUNELITE_GROUP = "runelite";

	/**
	 * Reads where the player moved RuneLite's own minimap (its movable minimap overlays): the block is left there
	 * while the option is off, and starts there when the option is switched on. Read at start and whenever RuneLite
	 * saves or resets those spots (no config reads per frame).
	 */
	private void readRuneLiteMinimapSpots()
	{
		DetachedMinimap b = minimapBlock;
		if (b == null || configManager == null)
		{
			return;
		}
		DetachedMinimap.SavedSpot classic = savedSpot(DetachedMinimap.CORE_OVERLAYS[1]);
		DetachedMinimap.SavedSpot modern = savedSpot(DetachedMinimap.CORE_OVERLAYS[0]);
		log.debug("RuneLite's own minimap spots: classic {}, modern {}", classic, modern);
		b.setRuneLiteSpots(classic, modern);
		java.awt.Point offset = null;
		try
		{
			offset = configManager.getConfiguration(RUNELITE_GROUP, CORNER_KEY, java.awt.Point.class);
			traceConfig("READ", RUNELITE_GROUP, CORNER_KEY, offset);
		}
		catch (RuntimeException ex)
		{
			log.debug("Unreadable minimap corner", ex);
		}
		cornerOffset = offset == null || (offset.x == 0 && offset.y == 0) ? null : offset;
		b.setCorner(cornerOffset);
	}

	/**
	 * Review 2 (Plugin Hub: no changes to RuneLite's own overlays): RuneLite's movable minimap overlays stay. Unmoved,
	 * they leave the block alone; with a saved spot they place the same container every frame and win over "Detached
	 * minimap", so a chat note once per login (and after those spots change) says how to reset it.
	 */
	private void noteCoreMinimap()
	{
		if (!coreMinimapNoteDue || client == null || client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		coreMinimapNoteDue = false;
		try
		{
			client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE, "", CORE_MINIMAP_NOTE, null);
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.reportAlone(log, "the minimap note", ex);
		}
	}

	/** The player's own minimap spot (this plugin's Alt-drag), read at start, on a profile switch and on its change. */
	private void readMinimapSpot()
	{
		DetachedMinimap b = minimapBlock;
		if (b == null || configManager == null)
		{
			traceConfig("readMinimapSpot", SuperOrbsConfig.GROUP, MAP_KEY, "skipped");
			return;
		}
		String stored;
		try
		{
			stored = getMapConfig(SuperOrbsConfig.GROUP, MAP_KEY);
		}
		catch (RuntimeException e)
		{
			log.debug("Unreadable minimap spot", e);
			stored = null;
		}
		com.superorbs.layout.MinimapSpot spot = com.superorbs.layout.MinimapSpot.parse(stored);
		b.setSpot(spot);
		if (DEBUG_MAP)
		{
			traceConfig("readMinimapSpot", SuperOrbsConfig.GROUP, MAP_KEY, spot == null ? null : spot.encode());
		}
	}

	private static final String MAP_KEY = com.superorbs.layout.MinimapSpot.KEY;

	private static void traceConfig(String action, String group, String key, Object value)
	{
		if (DEBUG_MAP)
		{
			String caller = StackWalker.getInstance().walk(frames -> frames.skip(1)
				.dropWhile(f -> f.getMethodName().endsWith("MapConfig"))
				.limit(4).map(StackWalker.StackFrame::toString).collect(java.util.stream.Collectors.joining(" <- ")));
			log.info("[SuperOrbsMinimap] {} {}.{} value={} thread={} caller={}",
				action, group, key, value, Thread.currentThread().getName(), caller);
		}
	}

	private String getMapConfig(String group, String key)
	{
		String value = configManager.getConfiguration(group, key);
		traceConfig("READ", group, key, value);
		return value;
	}

	private void setMapConfig(String group, String key, String value)
	{
		traceConfig("SET", group, key, value);
		configManager.setConfiguration(group, key, value);
	}

	private void unsetMapConfig(String group, String key)
	{
		traceConfig("UNSET", group, key, null);
		configManager.unsetConfiguration(group, key);
		if (DEBUG_MAP)
		{
			getMapConfig(group, key);
		}
	}

	/** ConfigManager posts this before collecting pending changes for the profile save. */
	@Subscribe
	public void onConfigSync(net.runelite.client.events.ConfigSync event)
	{
		if (DEBUG_MAP && configManager != null)
		{
			getMapConfig(SuperOrbsConfig.GROUP, MAP_KEY);
			getMapConfig(RUNELITE_GROUP, CORNER_KEY);
			getMapConfig(RUNELITE_GROUP, CORNER_HANDLE + "_preferredLocation");
		}
	}

	private static final String CORNER_HANDLE = "CornerOverlay_CANVAS_TOP_RIGHT";
	private static final String CORNER_KEY = "snapcorner_CANVAS_TOP_RIGHT_location";
	private static final String CORNER_CHECKED = "minimapCornerChecked";
	private volatile java.awt.Point cornerOffset;
	private volatile boolean cornerChecked;

	private void rescueCorner()
	{
		java.awt.Dimension canvas = guardCanvas();
		boolean ready = canvas != null && canvas.width >= 765 && canvas.height > 0 && overlayManager != null;
		if (!DEBUG_MAP && !ready)
		{
			return;
		}
		readRuneLiteMinimapSpots();
		java.awt.Point offset = cornerOffset;
		String checked = getMapConfig(SuperOrbsConfig.GROUP, CORNER_CHECKED);
		String handle = getMapConfig(RUNELITE_GROUP, CORNER_HANDLE + "_preferredLocation");
		String origin = getMapConfig(RUNELITE_GROUP, CORNER_HANDLE + "_origin");
		String x = getMapConfig(RUNELITE_GROUP, CORNER_HANDLE + "_originX");
		String y = getMapConfig(RUNELITE_GROUP, CORNER_HANDLE + "_originY");
		// The handle's left edge is relative to the right edge of the canvas.
		// Retain the original exact clamp for fresh profiles without any handle keys.
		boolean top = ready && offset != null && offset.y == 0;
		// A handle can outlive its snap offset even after the version 3 migration.
		boolean orphan = ready && offset == null && "MANUAL".equals(origin) && "RIGHT".equals(x)
			&& "TOP".equals(y) && handle != null && handle.matches("-[0-9]+:0") && !"-90:0".equals(handle);
		boolean clamp = top && checked == null && offset.x == 90 - canvas.width && handle == null
			&& origin == null && x == null && y == null;
		boolean displaced = top && canvas.width + offset.x >= 0 && canvas.width + offset.x <= canvas.width / 4
			&& (offset.x - 90 + ":0").equals(handle) && "MANUAL".equals(origin) && "RIGHT".equals(x) && "TOP".equals(y);
		if (DEBUG_MAP)
		{
			log.info("[SuperOrbsMinimap] rescue canvas={} offset={} preferredLocation={} origin={} originX={} originY={} marker={} decision={}",
				canvas, offset, handle, origin, x, y, checked, !ready ? "defer" : orphan ? "clear orphan handle" : "3".equals(checked) ? "already checked"
					: clamp ? "reset exact clamp" : displaced ? "reset left quarter" : "keep");
		}
		cornerChecked = ready;
		if (orphan)
		{
			clearCornerHandle();
		}
		if (!ready || "3".equals(checked))
		{
			return;
		}
		if (clamp || displaced)
		{
			resetCorner();
			client.addChatMessage(net.runelite.api.ChatMessageType.GAMEMESSAGE, "",
				"All-in-One Orbs moved the minimap corner back. Alt+right-click on the minimap to reset it.", null);
		}
		setMapConfig(SuperOrbsConfig.GROUP, CORNER_CHECKED, "3");
	}

	private void resetCorner()
	{
		if (overlayManager == null || configManager == null)
		{
			return;
		}
		Overlay[] handle = {null};
		overlayManager.anyMatch(o ->
		{
			if (CORNER_HANDLE.equals(o.getName()))
			{
				handle[0] = o;
				return true;
			}
			return false;
		});
		if (handle[0] != null)
		{
			overlayManager.resetOverlay(handle[0]);
		}
		else if (cornerOffset != null)
		{
			// Outside Alt there is no CornerOverlay. loadSnapcorner ignores missing
			// values, so reload an explicit default before removing the saved key.
			setMapConfig(RUNELITE_GROUP, CORNER_KEY, "0:0");
			overlayManager.onProfileChanged(new ProfileChanged());
		}
		unsetMapConfig(RUNELITE_GROUP, CORNER_KEY);
		clearCornerHandle();
		readRuneLiteMinimapSpots();
		invalidateLayout();
	}

	private void clearCornerHandle()
	{
		for (String suffix : new String[] {"_preferredLocation", "_origin", "_originX", "_originY"})
		{
			unsetMapConfig(RUNELITE_GROUP, CORNER_HANDLE + suffix);
		}
	}

	private DetachedMinimap.SavedSpot savedSpot(String overlay)
	{
		java.awt.Point saved;
		try
		{
			saved = configManager.getConfiguration(RUNELITE_GROUP, overlay + "_preferredLocation", java.awt.Point.class);
		}
		catch (RuntimeException e)
		{
			log.debug("Unreadable spot for {}", overlay, e);
			return null;
		}
		return DetachedMinimap.SavedSpot.of(saved,
			configManager.getConfiguration(RUNELITE_GROUP, overlay + "_origin"),
			configManager.getConfiguration(RUNELITE_GROUP, overlay + "_originX"),
			configManager.getConfiguration(RUNELITE_GROUP, overlay + "_originY"));
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged e)
	{
		Object change = new Object();
		pendingProfile.set(change);
		singleDrag.cancel();
		if (sidebar != null)
		{
			sidebar.profileChanged();
		}
		invalidateLayout();
		hoverGlow = config == null || config.hoverGlow();
		shownMinimapCover = null;
		seeProfileStamp();
		migratePrayerTimeLine();
		migrateShowIcons();
		cornerChecked = false;
		migrateMinimapOption();
		canvasPositions.values().forEach(CanvasPlacement::profileChanged);
		readRuneLiteMinimapSpots();
		readMinimapSpot();
		syncMinimapHandle();
		syncMinimapEye();
		syncOverheads();
		// RuneLite also posts a ConfigChanged for every key that differs between the two profiles (ConfigManager.switchProfile,
		// client 1.13.9); this rebuild is a cheap safety net in case the group / single mode or the orb choice changed
		if (started && client != null && clientThread != null)
		{
			clientThread.invokeLater(() ->
			{
				if (started && pendingProfile.get() == change)
				{
					faceBoxChecked.clear();
					registerOverlays();
					if (pendingProfile.compareAndSet(change, null))
					{
						// Migrate loaded spots immediately. Missing spots are checked before the first layout.
						for (Overlay o : overlayView)
						{
							if (o instanceof SingleOrbOverlay && o.isMovable() && o.getPreferredLocation() != null)
							{
								Failsafe.quietly(() -> faceBoxOnce((SingleOrbOverlay) o));
							}
						}
					}
				}
			});
		}
	}

	private synchronized void syncMinimapHandle()
	{
		MinimapBlockOverlay h = minimapHandle;
		boolean want = started && conflicting == null && h != null && config.detachedMinimap();
		if (want && !handleRegistered)
		{
			overlayManager.add(h);
			handleRegistered = true;
			log.debug("Detached minimap handle added (preferred {})", h.getPreferredLocation());
		}
		else if (!want && handleRegistered)
		{
			overlayManager.remove(h);
			handleRegistered = false;
			log.debug("Detached minimap handle removed");
		}
		else
		{
			log.debug("Detached minimap handle unchanged: want {}, started {}, registered {}", want, started, handleRegistered);
		}
	}

	private synchronized void removeOverlays()
	{
		boolean now = client == null || client.isClientThread();
		for (Overlay o : overlays)
		{
			overlayManager.remove(o);
			Runnable release = o instanceof OrbGroupOverlay ? ((OrbGroupOverlay) o)::release
				: o instanceof SingleOrbOverlay ? ((SingleOrbOverlay) o)::release : null;
			if (release == null)
			{
				continue;
			}
			// second review m5: shutDown and settings changes run on the EDT, where a surface still in use by this
			// frame must not be disposed; there the images are left to the garbage collector (a BufferedImage
			// Graphics2D holds no native resource), so only a client-thread removal releases them at once
			if (now)
			{
				Failsafe.quietly(release);
			}
		}
		overlays.clear();
		overlayView = java.util.Collections.emptyList();
	}

	/** Everything the default spot is computed from; compared field by field, no string building per frame. */
	static final class DefaultKey
	{
		private final java.awt.Point home;
		private final int scale;
		private final int gap;
		private final String order;
		private final Object arrangement;
		private final int enabledBits;

		DefaultKey(java.awt.Point home, int scale, int gap, String order, Object arrangement, int enabledBits)
		{
			this.home = home;
			this.scale = scale;
			this.gap = gap;
			this.order = order;
			this.arrangement = arrangement;
			this.enabledBits = enabledBits;
		}

		@Override
		public boolean equals(Object o)
		{
			if (!(o instanceof DefaultKey))
			{
				return false;
			}
			DefaultKey k = (DefaultKey) o;
			return scale == k.scale && gap == k.gap && enabledBits == k.enabledBits
				&& java.util.Objects.equals(home, k.home) && java.util.Objects.equals(order, k.order)
				&& java.util.Objects.equals(arrangement, k.arrangement);
		}

		@Override
		public int hashCode()
		{
			return java.util.Objects.hash(home, scale, gap, order, arrangement, enabledBits);
		}
	}

	DefaultKey defaultKey(java.awt.Point home)
	{
		DefaultKey base = keyBase();
		return new DefaultKey(home, base.scale, base.gap, base.order, base.arrangement, base.enabledBits);
	}

	/** Fable review O3: within a widget pass every never-dragged overlay shares the settings part of its key. */
	private DefaultKey keyBase()
	{
		DefaultKey base = passKeyBase;
		if (base == null)
		{
			base = defaultKeyBase();
			if (passSizes != null)
			{
				passKeyBase = base;
			}
		}
		return base;
	}

	/** The settings part of the default-spot key of the widget pass under way; null outside a pass. */
	private DefaultKey passKeyBase;

	private DefaultKey defaultKeyBase()
	{
		int bits = (orbEnabled(Orb.HP) ? 1 : 0) | (orbEnabled(Orb.PRAYER) ? 2 : 0) | (orbEnabled(Orb.RUN) ? 4 : 0)
			| (orbEnabled(Orb.SPEC) ? 8 : 0);
		for (Orb orb : mapControls)
		{
			bits |= 1 << orb.ordinal();
		}
		int scale = config.scalePercent();
		for (Orb orb : Orb.values())
		{
			scale = 31 * scale + sizePercent(orb);
		}
		return new DefaultKey(null, scale, config.gap(), config.order(), config.arrangement(), bits);
	}

	/** Group mode reads the enabled orbs every frame, so only a mode switch or single-orb changes need a rebuild. */
	private synchronized boolean shouldRebuild(String key)
	{
		if (!started)
		{
			return false;
		}
		return "groupOrbs".equals(key) || (key.startsWith("orbEnabled_") && !"orbEnabled_COMPASS".equals(key)
			&& !"orbEnabled_WORLD_MAP".equals(key) && !"orbEnabled_XP_ORB".equals(key) && (!config.groupOrbs() || builtFixed));
	}

	private boolean orbEnabled(Orb o)
	{
		switch (o)
		{
			case HP:
				return config.orbEnabled_HP();
			case PRAYER:
				return config.orbEnabled_PRAYER();
			case RUN:
				return config.orbEnabled_RUN();
			case SPEC:
				return config.orbEnabled_SPEC();
			case COMPASS:
				return config.orbEnabled_COMPASS();
			case WORLD_MAP:
				return config.orbEnabled_WORLD_MAP();
			case XP_ORB:
				return config.orbEnabled_XP_ORB();
			default:
				return false;
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if (DEBUG_MAP && ((SuperOrbsConfig.GROUP.equals(e.getGroup())
			&& (MAP_KEY.equals(e.getKey()) || CORNER_CHECKED.equals(e.getKey())))
			|| (RUNELITE_GROUP.equals(e.getGroup()) && e.getKey() != null
				&& (CORNER_KEY.equals(e.getKey()) || e.getKey().startsWith(CORNER_HANDLE + "_")))))
		{
			traceConfig("ConfigChanged", e.getGroup(), e.getKey(), e.getNewValue() + " old=" + e.getOldValue());
		}
		if (SuperOrbsConfig.GROUP.equals(e.getGroup()) && "hoverGlow".equals(e.getKey()))
		{
			hoverGlow = !"false".equals(e.getNewValue());
		}
		if (sidebar != null)
		{
			sidebar.onConfigChanged(e);
		}
		if (SuperOrbsConfig.GROUP.equals(e.getGroup()) && ("hideMinimap".equals(e.getKey())
			|| "hideWorldMap".equals(e.getKey()) || "minimapToggleMenu".equals(e.getKey())))
		{
			hiddenNoteCheck = true;
		}
		if ("prayer".equals(e.getGroup()) && "prayerFlickLocation".equals(e.getKey()))
		{
			coreFlickNoteDue = true;
			return;
		}
		if (RUNELITE_GROUP.equals(e.getGroup()) && e.getKey() != null)
		{
			if (CORNER_KEY.equals(e.getKey()) || e.getKey().startsWith("RESIZABLE_MINIMAP_"))
			{
				readRuneLiteMinimapSpots();
				coreMinimapNoteDue = true;
				// RuneLite moved or reset its own minimap overlay (a reset also hands the container back to the game):
				// everything is placed again from the game's own layout, so no part is left hidden or stray
				invalidateLayout();
			}
			else if (e.getKey().startsWith("SuperOrbs"))
			{
				overlayPositionChanged(e.getKey());
			}
			return;
		}
		if (!SuperOrbsConfig.GROUP.equals(e.getGroup()))
		{
			return;
		}
		invalidateLayout();
		String key = e.getKey();
		if ("resetColours".equals(key) && Boolean.parseBoolean(e.getNewValue()))
		{
			resetColours();
			return;
		}
		if ("overheadIcons".equals(key))
		{
			syncOverheads();
		}
		if ("minimapToggleButton".equals(key))
		{
			syncMinimapEye();
		}
		if ("detachedMinimap".equals(key))
		{
			syncMinimapHandle();
			if ("false".equals(e.getNewValue()) && !profileLoading() && configManager != null && started
				&& configManager.getConfiguration(SuperOrbsConfig.GROUP, MINIMAP_OPTION_MIGRATED) == null)
			{
				// switched off by the player on this build: kept off (migrateMinimapOption leaves a marked profile alone)
				configManager.setConfiguration(SuperOrbsConfig.GROUP, MINIMAP_OPTION_MIGRATED, "1");
			}
		}
		if (MAP_KEY.equals(key))
		{
			readMinimapSpot();
		}
		if (started && ("reminderTint".equals(key) || "regenPotionBanner".equals(key)))
		{
			syncScreenCuesSafely();
		}
		if (started && ("prayerBar".equals(key) || "flickTrainer".equals(key)))
		{
			flickToolsChanged();
		}
		// also while a preset is being written: presets own the orbEnabled_* boxes
		if (shouldRebuild(key))
		{
			registerOverlays();
		}
		if (writingPreset || quickToggle || profileLoading())
		{
			return;
		}
		if ("preset".equals(key))
		{
			applyPreset(config.preset());
			return;
		}
		Preset active = config.preset();
		if (active == Preset.CUSTOM)
		{
			return;
		}
		String wanted = Preset.values(active).get(key);
		if (wanted != null && !wanted.equals(e.getNewValue()))
		{
			configManager.setConfiguration(SuperOrbsConfig.GROUP, "preset", Preset.CUSTOM);
		}
	}

	private synchronized void resetColours()
	{
		if (configManager == null)
		{
			return;
		}
		String group = SuperOrbsConfig.GROUP;
		for (OrbColours colours : OrbColours.values())
		{
			configManager.unsetConfiguration(group, colours.ringToggleKey);
			configManager.unsetConfiguration(group, colours.innerToggleKey);
		}
		configManager.unsetConfiguration(group, "resetColours");
	}

	private synchronized void migratePrayerTimeLine()
	{
		if (configManager == null)
		{
			return;
		}
		String group = SuperOrbsConfig.GROUP;
		String old = configManager.getConfiguration(group, "secondLine");
		if (old == null)
		{
			return;
		}
		boolean wasWritingPreset = writingPreset;
		writingPreset = true;
		try
		{
			if (Boolean.parseBoolean(old) && config.prayerTextMode() == PrayerTextMode.POINTS)
			{
				configManager.setConfiguration(group, "prayerTextMode", PrayerTextMode.TIME_LEFT.name());
			}
			configManager.unsetConfiguration(group, "secondLine");
		}
		finally
		{
			writingPreset = wasWritingPreset;
		}
	}

	/**
	 * "Show orb icons" was a tick box saved under "showIcons"; now it is a choice (Off / Inside / Inside at the top,
	 * owner 2026-12-12) saved under "iconPlace" (review 2: under the old key RuneLite parsed a saved true/false as the
	 * choice and warned "Unable to unmarshal" at start). The old value is read once as text: true becomes Inside, false
	 * Off, a choice saved by a test build stays; it goes to the new key unless a choice is there already, and the old
	 * key is removed.
	 */
	/** Set once per profile when {@link #migrateMinimapOption} has run. */
	static final String MINIMAP_OPTION_MIGRATED = "minimapMoveMigrated";

	/**
	 * Lubyx 2026-12-13: "Detached minimap" (Alt-drag the minimap) is on by default now, but RuneLite wrote the old
	 * default (off) into every profile that ran an older build (ConfigManager.setDefaultConfiguration writes each unset
	 * default at plugin start, client 1.13.9), so a new default alone would never reach them. Once per profile the stored
	 * "off" becomes "on". A spot of the old handle saved while the option was off was never shown (the handle was not
	 * there); it is forgotten first, so the minimap stays at the same pixels (characterized in
	 * MinimapMoveGameToScreenTest). The profile is then marked, as it is when a player switches the option off on this
	 * build, so an "off" chosen after the update stays off. Nothing is written when there is nothing to change.
	 */
	private synchronized void migrateMinimapOption()
	{
		if (configManager == null)
		{
			return;
		}
		String group = SuperOrbsConfig.GROUP;
		if (configManager.getConfiguration(group, MINIMAP_OPTION_MIGRATED) != null)
		{
			return;
		}
		boolean wasWritingPreset = writingPreset;
		writingPreset = true;
		try
		{
			String old = configManager.getConfiguration(group, "detachedMinimap");
			if (old == null || !"false".equalsIgnoreCase(old.trim()))
			{
				return;
			}
			String handle = "SuperOrbsMinimap";
			for (String field : new String[] {"_preferredLocation", "_preferredPosition", "_preferredSize", "_origin",
				"_originX", "_originY"})
			{
				if (configManager.getConfiguration(RUNELITE_GROUP, handle + field) != null)
				{
					configManager.unsetConfiguration(RUNELITE_GROUP, handle + field);
				}
			}
			for (String key : new String[] {handle + "CanvasAnchor", handle + "DragAnchor"})
			{
				if (configManager.getConfiguration(group, key) != null)
				{
					configManager.unsetConfiguration(group, key);
				}
			}
			configManager.setConfiguration(group, MINIMAP_OPTION_MIGRATED, "1");
			configManager.setConfiguration(group, "detachedMinimap", true);
		}
		finally
		{
			writingPreset = wasWritingPreset;
		}
	}

	private synchronized void migrateShowIcons()
	{
		if (configManager == null)
		{
			return;
		}
		String group = SuperOrbsConfig.GROUP;
		String old = configManager.getConfiguration(group, "showIcons");
		if (old == null)
		{
			return;
		}
		String t = old.trim();
		com.superorbs.model.IconPlace place;
		if ("true".equalsIgnoreCase(t) || "false".equalsIgnoreCase(t))
		{
			place = com.superorbs.model.IconPlace.fromOldTickBox(t);
		}
		else
		{
			try
			{
				place = com.superorbs.model.IconPlace.valueOf(t);
			}
			catch (IllegalArgumentException ex)
			{
				place = null;
			}
		}
		boolean wasWritingPreset = writingPreset;
		writingPreset = true;
		try
		{
			// review 3: RuneLite writes every default before startUp (loadDefaultPluginConfiguration), so an untouched
			// new key reads its default OFF; only another value is a choice made under the new key
			String now = configManager.getConfiguration(group, "iconPlace");
			if (place != null && (now == null || com.superorbs.model.IconPlace.OFF.name().equals(now.trim())))
			{
				configManager.setConfiguration(group, "iconPlace", place.name());
			}
			configManager.unsetConfiguration(group, "showIcons");
		}
		finally
		{
			writingPreset = wasWritingPreset;
		}
	}

	/**
	 * Review 2, item 6: the profile in use when last seen (startUp, ProfileChanged). RuneLite switches its profile
	 * before it posts a change for every key that differs and then ProfileChanged; while the profile in use is not the
	 * one last seen, those changes are the destination's saved state, never a choice to act on. Review 3: keyed on the
	 * profile's id (a cloned profile copies every saved value, so a value of ours could not tell two apart).
	 */
	private volatile Long seenProfile;

	private Long profileId()
	{
		net.runelite.client.config.ConfigProfile p = configManager == null ? null : configManager.getProfile();
		return p == null ? null : p.getId();
	}

	private boolean profileLoading()
	{
		return configManager != null && !java.util.Objects.equals(seenProfile, profileId());
	}

	private void seeProfileStamp()
	{
		seenProfile = profileId();
	}

	private void applyPreset(Preset p)
	{
		Map<String, String> values = Preset.values(p);
		if (values.isEmpty())
		{
			return;
		}
		writingPreset = true;
		try
		{
			for (Map.Entry<String, String> en : values.entrySet())
			{
				configManager.setConfiguration(SuperOrbsConfig.GROUP, en.getKey(), en.getValue());
			}
		}
		finally
		{
			writingPreset = false;
		}
	}

	// ---- Task 10: flick trainer, metronome, prayer bar (all off by default; each fails alone) ----

	/** Task 10: prayer clicks and combo of the flick trainer (fed by GameTick and MenuOptionClicked). */
	private final com.superorbs.prayer.FlickTrainer flickTrainer = new com.superorbs.prayer.FlickTrainer(flickClock,
		() -> config.flickZoneStartMs(), () -> config.flickZoneEndMs(), () -> config.clickLatencyMs());
	/** Task 10: tick / tock sounds, armed on GameTick and played from ClientTick (no timer threads). */
	private final com.superorbs.prayer.Metronome metronome = new com.superorbs.prayer.Metronome();
	/** Task 10: "Prayer bar above player", registered only while ticked. */
	private com.superorbs.overlay.PrayerBarOverlay prayerBar;
	/** Test seam: where the prayer bar goes for the player (the harness has no 3D scene to project). */
	private volatile java.util.function.Function<net.runelite.api.Player, net.runelite.api.Point> prayerBarAnchor =
		me -> com.superorbs.overlay.PrayerBarOverlay.overHead(client, me);

	void usePrayerBarAnchor(java.util.function.Function<net.runelite.api.Player, net.runelite.api.Point> a)
	{
		prayerBarAnchor = a;
	}

	private void startFlickTools()
	{
		flickTrainer.reset();
		metronome.reset();
		flickToolsChanged();
	}

	private synchronized void stopFlickTools()
	{
		flickTrainer.reset();
		metronome.reset();
		if (prayerBar != null)
		{
			com.superorbs.overlay.PrayerBarOverlay b = prayerBar;
			prayerBar = null;
			overlayManager.remove(b);
		}
	}

	/** The trainer forgets its clicks when switched off; the bar is added or removed with its tick box. */
	private synchronized void flickToolsChanged()
	{
		try
		{
			if (!config.flickTrainer())
			{
				flickTrainer.reset();
			}
			boolean want = config.prayerBar() && client != null;
			if (want && prayerBar == null)
			{
				Failsafe.force("prayerBarSetup");
				prayerBar = new com.superorbs.overlay.PrayerBarOverlay(client, me -> prayerBarAnchor.apply(me), clock,
					now ->
					{
						StateBuilder sb = builder;
						return sb == null ? Double.NaN : sb.prayerBarSweep(now);
					},
					now -> config.flickTrainer() ? flickTrainer.clickMarks() : null);
				overlayManager.add(prayerBar);
			}
			else if (!want && prayerBar != null)
			{
				com.superorbs.overlay.PrayerBarOverlay b = prayerBar;
				prayerBar = null;
				overlayManager.remove(b);
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.report(log, "the flick tools", ex);
		}
	}

	/** The prayers on now, one bit per prayer and the top bit for quick prayers (only on a tick or a prayer click). */
	private long activePrayerBits()
	{
		long bits = client.getVarbitValue(net.runelite.api.gameval.VarbitID.QUICKPRAYER_ACTIVE) == 1 ? 1L << 63 : 0;
		for (net.runelite.api.Prayer prayer : PRAYERS)
		{
			if (prayer.ordinal() < 63 && client.isPrayerActive(prayer))
			{
				bits |= 1L << prayer.ordinal();
			}
		}
		return bits;
	}

	/** GameTick: the trainer scores the tick that ended, the metronome arms its two sounds. */
	private void flickToolsTick()
	{
		try
		{
			Failsafe.force("flickTick");
			if (config.flickTrainer())
			{
				flickTrainer.onTick(activePrayerBits());
			}
			if (config.metronomeTick() || config.metronomeTock())
			{
				metronome.onTick(clock.getAsLong());
			}
			else
			{
				metronome.reset();
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.report(log, "the flick trainer tick", ex);
		}
	}

	/** ClientTick (every 20 ms, client thread): plays the sounds that are due; volume 0 plays nothing. */
	private void metronomePoll()
	{
		try
		{
			int due = metronome.poll(clock.getAsLong());
			if (due == 0 || client == null)
			{
				return;
			}
			Failsafe.force("metronome");
			if ((due & com.superorbs.prayer.Metronome.TICK) != 0 && config.metronomeTick())
			{
				int vol = com.superorbs.prayer.Metronome.volume(config.tickVolume());
				if (vol > 0)
				{
					client.playSoundEffect(com.superorbs.prayer.Metronome.TICK_SOUND, vol);
				}
			}
			if ((due & com.superorbs.prayer.Metronome.TOCK) != 0 && config.metronomeTock())
			{
				int vol = com.superorbs.prayer.Metronome.volume(config.tockVolume());
				if (vol > 0)
				{
					client.playSoundEffect(com.superorbs.prayer.Metronome.TOCK_SOUND, vol);
				}
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.report(log, "the metronome", ex);
		}
	}

	/**
	 * The flick trainer reads clicks on the quick-prayer orb and on the prayers in the prayer book (One Tick Flick's
	 * widget ids); it never consumes, changes or adds to a click. The only click consumed here is Astra review 2's:
	 * another interface's action hidden under a ring, from a fresh left press on it (see dropHiddenAction). It runs
	 * after the other plugins (priority -100), so a click one of them consumed is seen as consumed.
	 */
	@Subscribe(priority = -100)
	public void onMenuOptionClicked(net.runelite.api.events.MenuOptionClicked e)
	{
		try
		{
			Orb dropped = dropHiddenAction(e);
			if (dropped != null)
			{
				coveredClick(dropped);
				return;
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.report(log, "the click check", ex);
		}
		trainerClick(e);
	}

	/**
	 * The flick trainer reads a prayer click after every other plugin has had its say (review 2, item 7): a click
	 * one of them, or our own check above, consumed never reached the game and never counts.
	 */
	private void trainerClick(net.runelite.api.events.MenuOptionClicked e)
	{
		try
		{
			if (!config.flickTrainer() || e.isConsumed())
			{
				return;
			}
			if (e.getMenuAction() != net.runelite.api.MenuAction.CC_OP
				&& e.getMenuAction() != net.runelite.api.MenuAction.CC_OP_LOW_PRIORITY)
			{
				return;
			}
			int id = e.getParam1();
			boolean quick = com.superorbs.nativeorbs.OrbWidgets.isButton(Orb.PRAYER, id);
			if (quick || isPrayerBookPrayer(id))
			{
				Failsafe.force("trainerClick");
				String option = e.getMenuOption();
				boolean wasOn = option != null && option.regionMatches(true, 0, "Deactivate", 0, 10);
				// both quick-prayer buttons (with and without the minimap) are one target
				flickTrainer.onClick(clock.getAsLong(), quick ? -1 : id, wasOn, activePrayerBits());
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			Failsafe.report(log, "the flick trainer click", ex);
		}
	}

	static boolean isPrayerBookPrayer(int widgetId)
	{
		return widgetId >= net.runelite.api.gameval.InterfaceID.Prayerbook.PRAYER1
			&& widgetId <= net.runelite.api.gameval.InterfaceID.Prayerbook.PRAYER30;
	}
}
