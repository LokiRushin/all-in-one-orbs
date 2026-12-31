package com.superorbs;

import static com.superorbs.SuperOrbsConfig.GROUP;
import static com.superorbs.Failsafe.*;
import com.google.inject.Provides;
import com.superorbs.data.*;
import com.superorbs.layout.*;
import com.superorbs.model.*;
import com.superorbs.nativeorbs.*;
import com.superorbs.overhead.OverheadIcons;
import com.superorbs.overlay.*;
import com.superorbs.prayer.*;
import com.superorbs.render.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.*;
import javax.inject.Inject;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.*;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.*;
import net.runelite.client.game.ItemManager;
import net.runelite.client.input.KeyManager;
import net.runelite.client.plugins.*;
import net.runelite.client.plugins.prayer.PrayerPlugin;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.overlay.*;
import java.util.Collection;
import net.runelite.api.gameval.InterfaceID.*;
import java.awt.Point;
import static com.superorbs.model.Orb.*;
import static com.superorbs.render.OrbPainter.*;
import static java.lang.Math.*;
import static java.util.Collections.*;
import static net.runelite.api.MenuAction.*;
import static net.runelite.api.gameval.VarbitID.*;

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
	OverlayManager overlayManager;

	@Inject
	DrawManager drawManager;
	private final Runnable drawComplete = this::onDrawComplete;
	private final Overlay ringPresentation = presenter(false), tipPresentation = presenter(true);
	/**
	 * Draws the rings the normal pass left (moved single orbs: above later widgets) on top of everything; owner
	 * 2026-12-13: while RuneLite has a tooltip they are drawn just before it instead (the last dynamic overlay).
	 */
	private Overlay presenter(boolean tips)
	{
		return new Overlay() {
			{
				setPosition(OverlayPosition.DYNAMIC);
				setLayer(tips ? OverlayLayer.ABOVE_WIDGETS : OverlayLayer.ALWAYS_ON_TOP);
				if (tips)
					setPriority(Float.MAX_VALUE);
			}

			@Override
			public String getName()
			{
				return tips ? "SuperOrbsTipPresentation" : "SuperOrbsPresentation";
			}

			@Override
			public Dimension render(java.awt.Graphics2D graphics)
			{
				// C1: never paint above the game's open menu; the normal pass presented the rings under it
				if (tips ? tooltipManager == null || tooltipManager.getTooltips().isEmpty() : menuOpenNow())
					return null;
				for (Overlay overlay : overlayView)
				{
					if (overlay != previewOverlay)
						((OrbBounds) overlay).presentMissed(graphics);
				}
				if (!tips && previewOverlay != null)
					previewOverlay.presentMissed(graphics);
				return null;
			}
		};
	}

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
	private RuneLiteConfig runeLiteConfig()
	{
		return configManager == null ? null : configManager.getConfig(RuneLiteConfig.class);
	}

	private Keybind dragHotkey()
	{
		var core = configManager == null ? null
										 : configManager.getConfig(RuneLiteConfig.class);
		return core == null ? Keybind.ALT : core.dragHotkey();
	}

	/** Lies over RuneLite's own minimap overlay while we have grown it (see {@link CoreMinimapShield}). */
	private final CoreMinimapShield coreShield = new CoreMinimapShield();
	private boolean coreShieldAdded;
	/** The visible minimap's bounds (client thread writes), for the Detached minimap hint on an Alt-press there. */
	private volatile List<Rectangle> visibleMinimap = emptyList();
	/** Client thread, each frame (no allocation while nothing changed). */
	private void keepGuardView()
	{
		var real = client.getRealDimensions();
		shieldGrownCoreMinimap(real != null ? real : new Dimension(client.getCanvasWidth(), client.getCanvasHeight()));
		var g = gameParts;
		List<Rectangle> now = null;
		if (g != null)
		{
			for (Widget w : g.minimaps())
			{
				if (w != null && !w.isHidden())
				{
					if (now == null)
						now = new ArrayList<>(2);
					now.add(w.getBounds());
				}
			}
		}
		var was = visibleMinimap;
		if (now == null ? !was.isEmpty() : !now.equals(was))
			visibleMinimap = now == null ? emptyList() : now;
	}

	/** A grown container: a quarter of the canvas or more (the minimap block itself is far smaller). */
	static boolean grownByUs(Rectangle b, Dimension canvas)
	{
		return b != null && canvas != null && (long) b.width * b.height >= (long) canvas.width * canvas.height / 4;
	}

	private static final List<String> CORE_MINIMAP = Arrays.asList(DetachedMinimap.CORE_OVERLAYS);
	private void shieldGrownCoreMinimap(Dimension canvas)
	{
		var om = overlayManager;
		if (om == null)
			return;
		Rectangle[] cover = {null};
		om.anyMatch(o -> {
			if (o.isMovable() && CORE_MINIMAP.contains(o.getName()) && grownByUs(o.getBounds(), canvas))
			{
				var r = CoreMinimapShield.cover(o.getBounds(), canvas);
				cover[0] = cover[0] == null ? r : r == null ? cover[0]
															: cover[0].union(r);
			}
			return false;
		});
		coreShield.cover(started ? cover[0] : null);
	}

	/** Test view. */
	CoreMinimapShield coreShield()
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
	private boolean altPressNotOurs(Point p, boolean right)
	{
		var c = config;
		var om = overlayManager;
		if (c == null || om == null || coreShield.area() == null || !onVisibleMinimap(p))
			return false;
		Overlay[] core = {null};
		boolean[] smaller = {false};
		om.anyMatch(o -> {
			var b = o.getBounds();
			if (o == coreShield || b == null || b.isEmpty() || !b.contains(p))
				return false;
			if (CORE_MINIMAP.contains(o.getName()) && grownByUs(b, guardCanvas()))
			{
				core[0] = o;
			}
			else if (o.isMovable() && !CORNER_HANDLE.equals(o.getName()))
				smaller[0] = true;
			return false;
		});
		if (smaller[0] || core[0] == null)
			return false;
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
			var ct = clientThread;
			if (ct != null)
			{
				ct.invokeLater(() -> client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", MINIMAP_MOVE_NOTE, null));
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

	// OverlayRenderer sets the returned size immediately before drawing each movable
	// overlay. WidgetOverlay returns the expanded MAP_CONTAINER dimensions. Keep
	// that layout result separately for the next frame's placement and shield.
	private static final class MapOutline extends Rectangle
	{
		final Rectangle layout;
		final Rectangle visible;

		MapOutline(Rectangle layout, Rectangle visible)
		{
			super(layout);
			this.layout = layout;
			this.visible = visible;
		}

		@Override
		public void setSize(Dimension size)
		{
			super.setSize(size);
			layout.setBounds(this);
			if (!isEmpty())
				setBounds(visible);
		}
	}

	private final List<Overlay> outlined = new ArrayList<>();
	private void restoreMapOutlines()
	{
		for (var o : outlined)
			if (o.getBounds() instanceof MapOutline)
				o.setBounds(((MapOutline) o.getBounds()).layout);
		outlined.clear();
	}

	private void outline(Overlay o, Rectangle r)
	{
		outlined.add(o);
		o.setBounds(new MapOutline(o.getBounds(), r));
	}

	private void outlineMap(MapHit hit)
	{
		// RuneLite calls onMouseOver on every overlapping snap corner, even if the eye wins.
		if (singleDrag.eyeDrag())
			overlayManager.anyMatch(o -> {
				if (o.getName().startsWith("CornerOverlay_"))
					outline(o, new Rectangle());
				return false;
			});
		boolean hidden = config.hideMinimap();
		if (minimapHandle == null || overlayManager == null || !hidden && (!minimapMovable || hit.mask == null || hit.block == null))
			return;
		if (!hidden && !singleDrag.modifierHeld() && !client.isKeyPressed(net.runelite.api.KeyCode.KC_ALT))
			return;
		var visible = hidden ? new Rectangle() : new Rectangle(hit.mask);
		if (!hidden && DetachedMinimap.CORE_OVERLAYS[0].equals(hit.coreName))
		{
			var logout = client.getWidget(InterfaceID.ToplevelPreEoc.STONE10);
			if (logout != null && !logout.isHidden())
			{
				var x = logout.getBounds();
				if (x != null && x.width <= 64 && x.height <= 64 && hit.block.intersects(x))
					visible.add(x);
			}
		}
		outline(minimapHandle, visible);
		if (hidden)
			outline(coreShield, visible);
		overlayManager.anyMatch(o -> {
			if (!o.isMovable() || !o.getName().equals(hit.coreName))
				return false;
			outline(o, visible);
			return true;
		});
	}

	private volatile MapHit mapHit;
	/** Last successful pick, retained across widget rebuilds until the next pick or shutdown. */
	private volatile MapHit capturedMap;
	private boolean onVisibleMinimap(Point p)
	{
		for (Rectangle r : visibleMinimap)
		{
			if (r.contains(p))
				return true;
		}
		return false;
	}

	private Dimension guardCanvas()
	{
		var cl = client;
		var real = cl == null ? null : cl.getRealDimensions();
		return real != null ? real : cl == null ? null
												: new Dimension(cl.getCanvasWidth(), cl.getCanvasHeight());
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
	Point pickMinimap(Point at)
	{
		var c = config;
		var b = minimapBlock;
		var cl = client;
		if (!started || c == null || b == null || cl == null || conflicting != null || !minimapMovable || c.hideMinimap() || cl.getGameState() != GameState.LOGGED_IN || cl.isMenuOpen() || !c.detachedMinimap())
		{
			return null;
		}
		var hit = mapHit;
		if (hit == null || hit.block == null)
			return null;
		var shown = hit.block;
		var start = shown.getLocation();
		boolean on = shown.contains(at);
		for (Rectangle r : hit.parts)
			on |= r.contains(at);
		// Prefer the visible draw area even when it partially overlaps the prediction.
		for (Rectangle rendered : visibleMinimap)
		{
			if (rendered.contains(at) && hit.mask != null)
			{
				start.translate(rendered.x - hit.mask.x, rendered.y - hit.mask.y);
				on = true;
				break;
			}
		}
		if (!on)
			return null;
		// another plugin's smaller movable overlay there stays RuneLite's to move (RuneLite picks the smallest)
		var om = overlayManager;
		long area = (long) shown.width * shown.height;
		Overlay handle = minimapHandle;
		if (om != null && om.anyMatch(o -> {
				var ob = o.getBounds();
				// 117 HD's hidden brightness box always answers a spot in the middle of the canvas
				boolean placed = o.getPosition() != OverlayPosition.DYNAMIC || o.getPreferredLocation() != null || o.getPreferredPosition() != null;
				return placed && o != handle && o != coreShield && o.isMovable() && !CORE_MINIMAP.contains(o.getName()) && !CORNER_HANDLE.equals(o.getName()) && ob != null && !ob.isEmpty() && ob.contains(at) && (long) ob.width * ob.height < area;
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
		var m = singleDrag.minimapMotion();
		if (m == null || !movable)
		{
			block.setLiveTarget(null);
			if (m != null && m.dropped)
				singleDrag.completeMinimap(m);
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
		var layout = block.shownAt() == null ? capturedMap : new MapHit(block);
		var shown = layout == null ? null : layout.block;
		var real = client.getRealDimensions();
		var canvas = real != null ? real : new Dimension(client.getCanvasWidth(), client.getCanvasHeight());
		var at = new Point(m.topLeft);
		if (shown != null)
		{
			at = snapMinimap(layout, at, canvas);
			var spot = MinimapSpot.of(at, shown.getSize(), canvas);
			// Serialize the final write with a reset press. A frame can still hold an obsolete drop.
			synchronized (singleDrag)
			{
				if (!singleDrag.completeMinimap(m))
					return;
				block.setSpot(spot);
				if (configManager != null)
					configManager.setConfiguration(GROUP, MAP_KEY, spot.encode());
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
	private Point snapMinimap(MapHit layout, Point topLeft, Dimension canvas)
	{
		var shown = layout.block;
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
			visible = new Rectangle(shown);
		var dropped = new Rectangle(topLeft.x + visible.x - shown.x, topLeft.y + visible.y - shown.y,
									visible.width, visible.height);
		// each face with its painted bands (rim, halo): a ring whose bands reach the minimap is given back to the game,
		// so "flush" is flush with what is painted
		List<Rectangle> faces = new ArrayList<>();
		for (Rectangle face : plannedFaces.values())
		{
			var painted = new Rectangle(face);
			int margin = outerMargin(face);
			painted.grow(margin, margin);
			faces.add(painted);
		}
		var panel = sidePanel();
		if (panel != null)
			faces.add(panel);
		updateSnapScale();
		var snapped = singleSettle.snapBox(dropped, faces, canvas.width, canvas.height);
		return new Point(topLeft.x + snapped.x - dropped.x, topLeft.y + snapped.y - dropped.y);
	}

	/** Alt + right-click on the minimap: back to the game's own place, every saved spot of it forgotten. */
	private void resetMinimapSpot(DetachedMinimap block, String coreName)
	{
		block.setSpot(null);
		block.setLiveTarget(null);
		if (configManager != null)
			configManager.unsetConfiguration(GROUP, MAP_KEY);
		var h = minimapHandle;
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
		var om = overlayManager;
		if (name == null)
			return;
		clearOverlaySpot(name);
		if (om == null)
		{
			readRuneLiteMinimapSpots();
			return;
		}
		Overlay[] core = {null};
		om.anyMatch(o -> {
			if (name.equals(o.getName()))
				core[0] = o;
			return false;
		});
		if (core[0] != null)
			om.resetOverlay(core[0]);
		readRuneLiteMinimapSpots();
		invalidateLayout();
	}
	static final String MINIMAP_MOVE_NOTE = "All-in-One Orbs: turn on Detached minimap (Layout) to move the minimap with Alt.";
	/** RuneLite's logical canvas point of a mouse event this listener sees ahead of Stretched Mode's translator. */
	Point canvasPoint(Point p)
	{
		var c = client;
		if (c == null || !c.isStretchedEnabled())
			return p;
		var stretched = c.getStretchedDimensions();
		var real = c.getRealDimensions();
		if (stretched == null || real == null || stretched.width <= 0 || stretched.height <= 0)
			return p;
		// the same arithmetic as TranslateMouseListener
		return new Point((int) (p.x / (stretched.width / real.getWidth())),
						 (int) (p.y / (stretched.height / real.getHeight())));
	}

	private void registerSingleDrag()
	{
		singleDrag.notOurs(this::altPressNotOurs);
		singleDrag.minimapPick(this::pickMinimap);
		singleDrag.onMinimapReset(() -> {
			var block = minimapBlock;
			var hit = capturedMap;
			if (block != null && hit != null)
				resetMinimapSpot(block, hit.coreName);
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
		}
	}

	/** RuneLite's resize band: an Alt-press this close inside a resizable overlay's edge resizes it (OverlayRenderer). */
	static final int RESIZE_EDGE = 5;
	/**
	 * A bar's resize band, left to RuneLite (Alt-drag there resizes it, OverlayRenderer's 5 px). RuneLite's box is the
	 * face (owner live 2026-12-12), so only a side long enough keeps a band: a bar's ends resize its length, and its
	 * long sides only when it is thick enough to leave a wide strip for moving (so a thin bar always moves).
	 */
	static boolean inResizeBand(Rectangle face, Point at)
	{
		int min = 4 * RESIZE_EDGE + 4;
		int dx = face.width >= min ? RESIZE_EDGE : 0;
		int dy = face.height >= min ? RESIZE_EDGE : 0;
		return at.x < face.x + dx || at.x >= face.x + face.width - dx || at.y < face.y + dy || at.y >= face.y + face.height - dy;
	}

	SingleOrbOverlay pickSingleOrb(Point at)
	{
		if (!started || client == null || client.getGameState() != GameState.LOGGED_IN || client.isMenuOpen())
			return null;
		var visible = appliedRings;
		for (Overlay overlay : overlayView)
		{
			if (overlay instanceof SingleOrbOverlay && overlay.isMovable())
			{
				var single = (SingleOrbOverlay) overlay;
				var ring = single.lastBounds().get(single.anchorOrb());
				if (ring != null && ring.equals(visible.get(single.anchorOrb())) && appliedShape.containsPixel(ring, at.x, at.y, ring.width / 2.0))
				{
					if (single.isResizable() && inResizeBand(ring, at))
						continue;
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
	private final Set<String> warnedConflicts = new HashSet<>();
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

	/** RuneLite's food and potion table: a plain class of its own, so its Item Stats plugin may be on or off. */
	@Inject
	com.google.inject.Provider<net.runelite.client.plugins.itemstats.ItemStatChanges> itemStats;
	private com.superorbs.data.RestorePreview restores;

	/** The hover menu is rebuilt after every client tick; its inventory entries name the item under the pointer. */
	@Subscribe
	public void onMenuEntryAdded(net.runelite.api.events.MenuEntryAdded e)
	{
		if (e.getActionParam1() != net.runelite.api.gameval.InterfaceID.Inventory.ITEMS || restores == null || !config.restorePreview())
			return;
		var w = e.getMenuEntry().getWidget();
		if (w != null)
			restores.hover(w.getItemId());
	}

	/** RuneLite's notifier: the low-prayer notification goes through it. */
	@Inject
	Notifier notifier;

	/** Task 11: the game's sprites (the quick-prayer icons); null outside RuneLite. */
	@Inject
	net.runelite.client.game.SpriteManager spriteManager;
	/** Every game sprite we draw, a resource pack's override first (owner live play: the pack's compass). */
	private volatile GameSprites gameSprites;
	/** Task 11: the rings' hover boxes; null until startUp has a client. */
	private volatile OrbTooltips tooltips;
	/** Remembers whether prayer was low at the last frame, so the notification fires once per crossing. */
	private final LowPrayerNotice lowPrayerNotice = new LowPrayerNotice();
	/** Task 9: the prayer orb's "Remind me here" entry (the quick-prayers reminder's regions). */
	private volatile ReminderMenu reminderMenu;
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
																"Regeneration Meter", " draws behind All-in-One Orbs; the orbs already show HP and spec regen - turn its circles off",
																"Overheal Save", RING_NOTE, COMPASS_QUADRANTS,
																" also handles compass clicks and draws over the compass ring. Switch it off: All-in-One Orbs has the same"
																	+ " wedges in its Compass settings.",
																QUICK_PRAYER_PREVIEW, QUICK_PRAYER_PREVIEW_NOTE);
	private static final Set<String> MIX_PLUGINS = MIX_NOTES.keySet();
	private final Set<String> warnedMixPlugins = new HashSet<>();
	private boolean checkMixPlugins;
	/** layout scripts currently running (client thread only) */
	private int layoutDepth;
	private int xpDropsEnabled = -1;
	private long xpRetriesThrough;
	private final Set<Orb> pendingXpRecovery = EnumSet.noneOf(Orb.class);
	private final Map<Overlay, DefaultKey> defaultKeys = new IdentityHashMap<>();
	private final Map<String, CanvasPlacement> canvasPositions = new ConcurrentHashMap<>();
	private final Map<Overlay, Point> defaults = new IdentityHashMap<>();
	/** Single rings ("Move orbs as a group" off) never drawn on each other (owner round 1, A1). */
	private final SingleSettle singleSettle = new SingleSettle();
	/** Counts BeforeRender frames; the overlays stamp the frame in which each ring painted without an error. */
	private volatile long frameNo;
	/** The game's own orbs are kept (handed back) up to this frame after an error in our widget work. */
	private volatile long holdOffUntil;
	private volatile StateBuilder builder;
	private volatile MinimapToggle minimapToggle;
	/** True while "Hide orbs with the side panel" has the orbs away (set on the client thread, read by the overlays). */
	private volatile boolean hiddenWithSidePanel;
	/** The status orbs with nothing to tell in this frame ("Hide orbs when idle"): placed as ever, not painted. */
	private volatile Set<Orb> idle = emptySet();
	/** The frame {@link #idle} was decided in: a pass that ends early hides nothing. */
	private volatile long idleFrame = -1;
	private volatile boolean vanillaFixed;
	private boolean settlingLayout;
	private Set<GameParts.Part> lastHiddenParts;
	/** True while this plugin flips "Hide minimap" itself (hotkey / menu): that is not an edit of the preset. */
	private boolean quickToggle;

	/** The game-tick clock behind the flick line; fed by onGameTick, read by the state builder each frame. */
	private final FlickClock flickClock = new FlickClock();
	/** The time source of that clock: the same milliseconds the overlays pass to the state source. */
	private LongSupplier clock = OrbPainter::monotonicMillis;
	/** Test seam: the milliseconds the tick clock, the overlays and the states see as "now". */
	void useClock(LongSupplier c)
	{
		clock = c;
	}

	private static final OrbStateSource NOTHING = (o, nowMs) -> Optional.empty();

	/** Reads the game on the client thread and runs the timers; null until startUp has a client. */
	private volatile VitalsCollector vitals;

	/** The live orb states (built from the collector's snapshot); nothing until startUp has a client. */
	private volatile OrbStateSource stateSource = NOTHING;
	/**
	 * Orbs whose ring must not be drawn (the game's box could not be placed under it, no room, another interface over
	 * it). The game's orb shows at home instead; never both, never a display-only ring.
	 */
	private volatile Set<Orb> ringBlocked = EnumSet.noneOf(Orb.class);
	/** Review 2, item 4: the rings an open interface covers this pass. */
	private Set<Orb> coveredNow = EnumSet.noneOf(Orb.class);
	/**
	 * Review 2, item 5: whether the overlays were built as one group, set with the overlay list. RuneLite writes a
	 * setting before it posts the change, so a frame between the two must follow the overlays it has, not the setting.
	 */
	private volatile boolean builtGrouped;
	private Set<Orb> mapControls = EnumSet.noneOf(Orb.class);

	/** What the overlays ask: the live source, but nothing while the side panel has the orbs away. */
	private final OrbStateSource overlaySource = (o, nowMs) ->
	{
		if (vanillaFixed || hiddenWithSidePanel || conflicting != null || frameNo < holdOffUntil || ringBlocked.contains(o))
		{
			return Optional.empty();
		}
		var state = stateSource.state(o, nowMs);
		showIfTold(o, state);
		return idleFrame == frameNo && idle.contains(o) ? state.map(s -> s.toBuilder().hidden(true).build()) : state;
	};

	private java.awt.image.BufferedImage mapControlIcon(Orb orb)
	{
		var widgets = nativeOrbs;
		int sprite = widgets == null ? -1 : widgets.mapSprite(orb);
		var sprites = gameSprites;
		if (sprites == null || sprite < 0)
			return null;
		try
		{
			return sprites.get(sprite);
		}
		catch (RuntimeException | LinkageError ex)
		{
			reportAlone(log, "the " + orb + " sprite", ex);
			return null;
		}
	}

	private Optional<OrbState> mapControlState(Orb orb)
	{
		if (orb != COMPASS)
		{
			// A transparent overlay still participates in placement, dragging and the frame ledger.
			return Optional.of(OrbState.builder().orb(orb).look(frameLook).build());
		}
		var face = config.compassFace();
		double angle = compassAngle();
		var wedges = compassWedges(angle);
		if (nativeOrbs.gameCompass(face == CompassFace.OWN))
		{
			// the game's own compass shows here, at its size and with its (or a resource pack's) letters: only our rim
			// and wedges round and over it
			var own = OrbState.builder().orb(orb).rim(config.rim()).compassWedges(wedges == null ? null : wedges.withoutLetters()).iconRotation(angle).compassDiameter(nativeOrbs.compassDiameter());
			return Optional.of(OrbColours.apply(config, orb, own, null).build());
		}
		var art = mapControlIcon(orb);
		if (art == null)
			return Optional.empty();
		boolean gameImage = face == CompassFace.GAME;
		boolean gameArt = OrbShape.forLook(frameLook) == OrbShape.CIRCLE || gameImage;
		if (wedges != null && gameArt && gameSprites.overridden(net.runelite.api.gameval.SpriteID.COMPASS))
		{
			// live (pack-lite-ui): a pack's compass has its own letters; it is drawn untouched, the wedges still work
			wedges = wedges.withoutLetters();
		}
		if (wedges != null && wedges.allLetters && gameArt)
		{
			// the game's art keeps its needle; its lone N and its ticks give way to the four letters
			art = CompassWedges.withoutNorthLetter(art);
		}
		var state = OrbState.builder().orb(orb).look(frameLook).rim(config.rim()).compassWedges(wedges).mapBackground(frameLook == OrbLook.CLASSIC ? gameSprites.get(net.runelite.api.SpriteID.MINIMAP_ORB_EMPTY) : null).icon(art).iconRotation(angle).compassDiameter(nativeOrbs.compassDiameter()).solidBorder(true).compassLetters(face == CompassFace.LETTERS).compassGameImage(gameImage);
		return Optional.of(OrbColours.apply(config, orb, state, null).build());
	}

	/** Match Perspective.localToMinimap: north rotates toward screen right as the minimap yaw increases (radians). */
	private double compassAngle()
	{
		return (client.getCameraYawTarget() & 0x3fff) * net.runelite.api.Perspective.UNIT14;
	}

	private static final Color DEFAULT_NORTH_LETTER = new Color(0xFF640000, true);
	private static final Color DEFAULT_LETTER = new Color(0xFF000000, true);
	/** What the compass ring draws for its wedges and letters this frame; null when none of it is on. */
	private CompassWedges compassWedges(double angle)
	{
		boolean click = config.compassWedges();
		boolean letters = config.compassAllLetters();
		if (!click && !letters)
			return null;
		int hovered = click ? wedgeHover : -1;
		var mode = config.compassWedgeGuides();
		boolean guides = click && (mode == WedgeGuides.ALWAYS || mode == WedgeGuides.ON_HOVER && hovered >= 0);
		var north = config.compassNorthLetterColour();
		var other = config.compassLetterColour();
		boolean custom = !DEFAULT_NORTH_LETTER.equals(north) || !DEFAULT_LETTER.equals(other);
		return new CompassWedges(hovered, guides, click && config.compassWedgeShade(),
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
		var n = nativeOrbs;
		if (n == null || client.isMenuOpen())
			return;
		var m = client.getMouseCanvasPosition();
		if (m == null)
			return;
		Orb off = null;
		for (Orb o : STATUS_ORBS)
		{
			var face = appliedRings.get(o);
			if (face != null && face.contains(m.getX(), m.getY()) && n.coversWholeFace(o) && !appliedShape.containsPixel(face, m.getX(), m.getY(), face.width / 2.0))
			{
				off = o;
				break;
			}
		}
		if (off == null)
			return;
		var menu = client.getMenu();
		var entries = menu == null ? null : menu.getMenuEntries();
		if (entries == null || entries.length == 0)
			return;
		var own = ownButton(off);
		List<MenuEntry> kept = new ArrayList<>(entries.length);
		for (MenuEntry e : entries)
		{
			var t = e.getType();
			if (!((t == CC_OP || t == CC_OP_LOW_PRIORITY) && own.test(e.getParam1())))
			{
				kept.add(e);
			}
		}
		if (kept.size() != entries.length)
			menu.setMenuEntries(kept.toArray(new MenuEntry[0]));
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
			var ring = appliedRings.get(COMPASS);
			if (ring == null || !config.compassWedges() || client.isMenuOpen())
				return;
			var m = client.getMouseCanvasPosition();
			var menu = client.getMenu();
			if (m == null || menu == null || !appliedShape.containsPixel(ring, m.getX(), m.getY(), ring.width / 2.0))
				return;
			var entries = menu.getMenuEntries();
			var own = ownButton(COMPASS);
			if (!hasGameOrbOption(entries, own))
			{
				return; // the left click here is not the compass's (another interface, or the dead rim)
			}
			double rotation = config.compassWedgesFollow() ? compassAngle() : 0;
			hovered = CompassWedges.quadrant(m.getX() - ring.getCenterX(), m.getY() - ring.getCenterY(),
											 rotation);
			var wanted = CompassWedges.LOOK_OPTIONS[hovered];
			int last = entries.length - 1;
			for (int i = last; i >= 0; i--)
			{
				var e = entries[i];
				var type = e.getType();
				if (wanted.equals(net.runelite.client.util.Text.removeTags(e.getOption())) && own.test(e.getParam1())
					// only the game's own compass entries, never another plugin's entry with the same text (review 2)
					&& (type == CC_OP || type == CC_OP_LOW_PRIORITY))
				{
					if (i != last)
					{
						entries[i] = entries[last];
						entries[last] = e;
						for (MenuEntry moved : new MenuEntry[] {entries[i], e})
						{
							if (moved.getType() == CC_OP_LOW_PRIORITY)
								moved.setType(CC_OP);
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
	private volatile List<Overlay> overlayView = emptyList();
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
		hpDirty = runDirty = true;
		seeProfileStamp();
		migratePrayerTimeLine();
		migrateShowIcons();
		cornerCanvas = null;
		cornerChecked = false;
		migrateMinimapOption();
		if (config != null && config.resetColours())
			resetColours();
		pendingProfile.set(null);
		faceBoxChecked.clear();
		vanillaFixed = false;
		settlingLayout = false;
		started = true;
		hoverGlow = config == null || config.hoverGlow();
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
		settingChangeThrough = Long.MIN_VALUE;
		holdOffUntil = 0;
		resetLog();
		watchdog.reset();
		distrusted.clear();
		forgetFaults();
		failedSig.clear();
		dryOk.clear();
		retryWait.clear();
		failedAt.clear();
		doubtLogged.clear();
		DetachedMinimap block = null;
		gameSprites = client == null ? null : new GameSprites(client, () -> spriteManager);
		if (client != null)
		{
			var n = new NativeOrbs(client, spriteManager);
			block = new DetachedMinimap(client);
			n.setDetachedMinimap(block);
			nativeOrbs = n;
			gameParts = new GameParts(client);
			gameParts.hiddenByOurOrbs(n::hidesForReal);
			// review 2: while the game restricts the minimap (Barrows and the like) it is never given back from a frame pass
			gameParts.gameMayHideMinimap(() -> client.getVarbitValue(MINIMAP_STATE) != 0);
		}
		minimapBlock = block;
		if (client != null)
		{
			// reads the worn items itself on its first refresh on the client thread (started mid-session: no event)
			VitalsCollector v = new VitalsCollector(client, this::prayerBonus);
			v.useFrames(() -> frameNo);
			v.enduranceCharges = this::enduranceCharges;
			vitals = v;
			var icons = new OrbIcons(client, gameSprites);
			restores = itemStats == null ? null : new com.superorbs.data.RestorePreview(client, itemStats::get);
			StateBuilder sb = new StateBuilder(config, v::snapshot, flickClock).frames(() -> frameNo).trainer(flickTrainer).useFrameLook(() -> frameLook).restores(restores).icons(icons::icon).classicSprites(new ClassicOrbSprites(icons, gameSprites, config));
			builder = sb;
			stateSource = (orb, now) -> orb.isMapControl() ? mapControlState(orb) : sb.state(orb, now);
		}
		tooltips = client == null ? null : new OrbTooltips(config, client, this::hoverLevel, this::ringDrawnNow, this::tooltipObstacles, this::dangerous, () -> clock.getAsLong(), () -> vitals == null ? null : vitals.snapshot(), new QuickPrayerIcons(gameSprites), this::enduranceCharges, () -> force("tooltip"), () -> appliedShape);
		if (tooltips != null)
		{
			tooltips.usePreview(() -> {
				var core=runeLiteConfig();
				return core==null || core.tooltipPosition()==net.runelite.client.config.TooltipPositionType.UNDER_CURSOR; }, () -> {
				var core=runeLiteConfig();
				var c=core==null ? null : core.overlayBackgroundColor();
				return c==null ? net.runelite.client.ui.overlay.components.ComponentConstants.STANDARD_BACKGROUND_COLOR : c; }, panel -> {
				var t=tooltipManager;
				if(t==null) return false;
				t.add(new net.runelite.client.ui.overlay.tooltip.Tooltip(panel));
				return true;
			});
			overlayManager.add(tooltips);
			overlayManager.add(coreShield);
			coreShieldAdded = true;
			if (mouseManager != null)
				mouseManager.registerMouseListener(tooltips.presses());
		}
		var b = block;
		minimapHandle = new MinimapBlockOverlay(() -> b == null ? null : b.size());
		minimapHandle.useCanvasPlacement(trackCanvasPosition(minimapHandle));
		if (b != null)
			b.setHandle(minimapHandle);
		handleRegistered = false;
		syncMinimapHandle();
		readRuneLiteMinimapSpots();
		readMinimapSpot();
		hiddenWithSidePanel = false;
		graceTicks = 0;
		needGrace = false;
		clickGuard = client == null ? null : new ClickGuard(client);
		if (clickGuard != null)
			clickGuard.onCoveredClick(this::coveredClick);
		if (mouseManager != null && clickGuard != null)
			mouseManager.registerMouseListener(clickGuard);
		registerSingleDrag();
		if (keyManager != null)
			keyManager.registerKeyListener(singleDrag.hotkey());
		reminderMenu = client == null ? null : new ReminderMenu(client, () -> conflicting == null && config.quickPrayerReminder(), config::reminderRegions, v -> configManager.setConfiguration(GROUP, "reminderRegions", v));
		minimapToggle = new MinimapToggle(client, clientThread,
										  () -> conflicting == null ? config.minimapToggleKey() : Keybind.NOT_SET, () -> config.minimapToggleMenu(), () -> drawnOrbs(false), this::flipMinimap, () -> appliedShape);
		// owner 2026-12-12 ("easily unhidable for others"): the entries say what they do, on every ring and control
		minimapToggle.minimapHidden(() -> config.hideMinimap());
		minimapToggle.worldMapOrb(() -> config.hideWorldMap(), this::showWorldMapOrb);
		minimapToggle.hideWorldMap(() -> setHidden("hideWorldMap", true), () -> partAreas(WORLD_MAP, GameParts.Part.WORLD_MAP));
		minimapToggle.xpOrb(() -> config.hideXpOrb(), hide -> setHidden("hideXpOrb", hide), () -> partAreas(XP_ORB, GameParts.Part.XP_ORB));
		hiddenPartNotes.clear();
		hiddenNoteCheck = true;
		if (keyManager != null)
			keyManager.registerKeyListener(minimapToggle.hotkey());
		registerOverlays();
		if (client != null)
		{
			overlayManager.add(ringPresentation);
			overlayManager.add(tipPresentation);
		}
		if (drawManager != null)
			drawManager.registerEveryFrameListener(drawComplete);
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
			report(log, "the screen cues", ex);
		}
	}

	private synchronized void syncScreenCues()
	{
		boolean tint = config.reminderTint() && client != null;
		boolean text = config.regenPotionBanner();
		for (Overlay o : screenCues)
			quietly(() -> overlayManager.remove(o));
		screenCues.clear();
		force("screenCues");
		if (tint)
		{
			screenCues.add(new ReminderTintOverlay(client, () -> {
				var sb = builder;
				return sb != null && sb.reminderTintDue();
			}));
		}
		if (text)
		{
			screenCues.add(new RegenPotionBanner(() -> {
				var sb = builder;
				return sb != null && sb.regenPotionBannerDue();
			}));
		}
		for (Overlay o : screenCues)
			overlayManager.add(o);
	}

	@Override
	protected synchronized void shutDown()
	{
		hpReady = runReady = resting = false;
		started = false;
		// the game's own orbs first (spec R2): nothing below may stand between the player and them. The events are
		// already unregistered, so this and the queued copy are the last chance.
		var n = nativeOrbs;
		var g = gameParts;
		nativeOrbs = null;
		gameParts = null;
		if (n != null || g != null)
		{
			Runnable undo = () ->
			{
				if (n != null)
					quietly(n::reset);
				if (g != null)
					quietly(g::restoreAll);
			};
			// best effort twice: now when this is the client thread, and queued (a half-failed first try is finished there)
			if (clientThread == null || client == null || client.isClientThread())
				quietly(undo);
			if (clientThread != null)
				quietly(() -> clientThread.invokeLater(undo));
		}
		reminderMenu = null;
		var tips = tooltips;
		tooltips = null;
		if (tips != null)
		{
			quietly(() -> overlayManager.remove(tips));
			if (mouseManager != null)
				quietly(() -> mouseManager.unregisterMouseListener(tips.presses()));
		}
		quietly(this::syncMinimapEye);
		quietly(this::syncOverheads);
		var t = minimapToggle;
		minimapToggle = null;
		if (t != null && keyManager != null)
			quietly(() -> keyManager.unregisterKeyListener(t.hotkey()));
		if (mouseManager != null)
			quietly(() -> mouseManager.unregisterMouseListener(singleDrag));
		if (keyManager != null)
			quietly(() -> keyManager.unregisterKeyListener(singleDrag.hotkey()));
		singleDrag.hotkey().focusLost();
		singleDrag.cancel();
		restoreMapOutlines();
		coreShield.cover(null);
		shownMinimapCover = null;
		if (coreShieldAdded)
		{
			coreShieldAdded = false;
			quietly(() -> overlayManager.remove(coreShield));
		}
		var guard = clickGuard;
		clickGuard = null;
		if (guard != null)
		{
			quietly(guard::clear);
			if (mouseManager != null)
				quietly(() -> mouseManager.unregisterMouseListener(guard));
		}
		hiddenWithSidePanel = false;
		clearGuard();
		vitals = null;
		stateSource = NOTHING;
		quietly(this::removeOverlays);
		if (client != null)
			for (var o : new Overlay[] {ringPresentation, tipPresentation})
				quietly(() -> overlayManager.remove(o));
		if (drawManager != null)
			quietly(() -> drawManager.unregisterEveryFrameListener(drawComplete));
		for (Overlay o : screenCues)
			quietly(() -> overlayManager.remove(o));
		screenCues.clear();
		quietly(this::stopFlickTools);
		quietly(this::syncMinimapHandle);
		mapHit = null;
		capturedMap = null;
		minimapBlock = null;
		quietly(OrbPainter::clearCaches);
		// the option can be switched off while the plugin is off, where no event tells us
		if (config != null && config.detachedMinimap())
			quietly(this::markMinimapOption);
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
			checkConflicts();
		var v = vitals;
		if (v != null)
		{
			// a fresh reading each frame: run on/off, prayers and the spec switch show at once, not a tick later
			try
			{
				force("refresh");
				v.refresh();
				notifyLowLevels(v.snapshot());
			}
			catch (RuntimeException | LinkageError ex)
			{
				report(log, "the per-frame read", ex);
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
			clientThread.invokeLater(() -> verifyPresentation(frame));
	}

	/** If an entire presentation pass was missed, clear the invisible widgets before another pass can run. */
	synchronized void verifyPresentation(long frame)
	{
		if (!started || frame != frameNo || appliedRings.isEmpty())
			return;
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
			return null;
		for (Overlay ov : overlayView)
		{
			if (ov instanceof OrbBounds && ((OrbBounds) ov).drawnFrame(o) == frameNo)
			{
				var r = ((OrbBounds) ov).lastBounds().get(o);
				if (r != null)
					return r;
			}
		}
		return null;
	}

	/** Ring of endurance charges as core Run Energy keeps them in the RuneScape profile; null when unknown. */
	private Integer enduranceCharges()
	{
		var m = configManager;
		return m == null ? null : m.getRSProfileConfiguration("runenergy", "ringOfEnduranceCharges", Integer.class);
	}

	private boolean hpReady, runReady, resting;
	private volatile boolean hpDirty = true, runDirty = true;
	private Notification hpAlert, runAlert;
	private int hpLevel, runLevel;
	private void notifyHpAndRun(Vitals v)
	{
		if (v == null || !v.loggedIn || v.warming)
		{
			hpReady = runReady = resting = false;
			return;
		}
		if (hpDirty)
		{
			hpDirty = false;
			hpReady = false;
			hpAlert = config.lowHpNotify();
			hpLevel = config.lowHpPercent();
		}
		if (runDirty)
		{
			runDirty = false;
			runReady = resting = false;
			runAlert = config.lowRunNotify();
			runLevel = config.lowRunAt();
		}
		var hp = hpAlert;
		if (!hp.isEnabled() || v.hpMax <= 0 || v.hp < 0)
			hpReady = false;
		else if (!StateBuilder.lowHp(v.hp, v.hpMax, hpLevel))
			hpReady = true;
		else if (hpReady)
		{
			hpReady = false;
			if (notifier != null)
				notifier.notify(hp, "Low hitpoints (" + v.hp + ").");
		}
		var run = runAlert;
		int at = runLevel;
		if (!run.isEnabled() || v.runEnergyRaw < 0)
			runReady = false;
		else if (v.runEnergy <= at)
		{
			boolean fire = runReady;
			runReady = false;
			resting = true;
			if (fire && notifier != null)
				notifier.notify(run, "Low run energy (" + v.runEnergy + "%).");
		}
		else if (!resting || v.runEnergy >= Math.min(100, at + 10))
		{
			runReady = true;
			resting = false;
		}
	}

	/** Each alert has its own recovery rule. */
	private void notifyLowLevels(Vitals v)
	{
		notifyHpAndRun(v);
		if (v == null || !v.loggedIn || v.warming)
		{
			// no reading during a hop or login: that is no recovery, so a prayer still low is not told again; after the
			// login screen it can be another character's
			if (client.getGameState() == GameState.LOGIN_SCREEN)
				lowPrayerNotice.crossed(false, false);
			return;
		}
		if (lowPrayerNotice.crossed(config.lowPrayerNotify(), StateBuilder.lowPrayer(v.prayer, v.prayerMax, config.lowPrayerAt())) && notifier != null)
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
		var m = itemManager;
		var st = m == null ? null : m.getItemStats(itemId);
		return st == null || st.getEquipment() == null ? VitalsCollector.UNKNOWN_BONUS : st.getEquipment().getPrayer();
	}

	/** Second review m12: poison, venom, disease and heal splats do not hide the hover boxes (they are no attack). */
	static boolean isAttackSplat(int type)
	{
		return type != HitsplatID.POISON && type != HitsplatID.VENOM && type != HitsplatID.DISEASE && type != HitsplatID.DISEASE_BLOCKED && type != HitsplatID.HEAL;
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied e)
	{
		if (e.getActor() != null && e.getHitsplat() != null && isAttackSplat(e.getHitsplat().getHitsplatType()))
		{
			boolean me = e.getActor() == client.getLocalPlayer();
			if (me)
				lastPlayerHitTick = tickNo;
			if (me || e.getHitsplat().isMine())
				lastFightTick = tickNo;
		}
		var v = vitals;
		if (v != null)
			v.onHitsplatApplied(e);
	}

	@Subscribe
	public void onActorDeath(ActorDeath e)
	{
		var v = vitals;
		if (v != null)
			v.onActorDeath(e);
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged e)
	{
		var v = vitals;
		if (v != null)
			v.onItemContainerChanged(e);
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged e)
	{
		var v = vitals;
		if (v != null)
			v.onVarbitChanged(e);
	}

	/** Like Interface Layout: take our changes back before the game lays the interface out. */
	@Subscribe(priority = 2)
	public void onScriptPreFired(ScriptPreFired e)
	{
		if (checkConflictsSoon)
			checkConflicts();
		if (conflicting != null)
			return;
		var n = nativeOrbs;
		var g = gameParts;
		if (n != null && g != null && OrbScripts.isLayout(e.getScriptId()) && layoutDepth++ == 0)
		{
			try
			{
				n.restoreLayout();
				g.restoreBeforeLayout();
			}
			catch (RuntimeException | LinkageError ex)
			{
				report(log, "the layout restore", ex);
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
			var n = nativeOrbs;
			if (n != null)
				n.forgetWidgetTrees();
		}
		if (OrbScripts.isLayout(e.getScriptId()))
		{
			layoutDepth = max(0, layoutDepth - 1);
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
		if (restores != null)
			restores.clientTick(client.isMenuOpen());
		var t = minimapToggle;
		if (t != null)
		{
			t.sample();
			try
			{
				force("tick");
				var guard = clickGuard;
				if (guard != null)
					guard.agePress();
				if (client.isMenuOpen())
				{
					// an open menu ends the cue and the covered faces now; PostMenuSort recomputes them once it closes
					hover = new EnumMap<>(Orb.class);
					if (guard != null)
						guard.covered(null, appliedShape);
				}
			}
			catch (RuntimeException | LinkageError ex)
			{
				// the menu entry only; the orbs themselves are not involved
				report(log, "the client tick", ex);
			}
		}
	}

	/**
	 * The client builds the hover entries (MenuEntryAdded), then posts ClientTick, then sorts them immediately before
	 * processing input. The hover cue and the covered faces are worked out here, from the finished menu. Same frame,
	 * before render: the cue shows no lag.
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
				report(log, "the compass wedges", ex);
			}
			try
			{
				updateHover();
			}
			catch (RuntimeException | LinkageError ex)
			{
				report(log, "the hover cue", ex);
			}
			try
			{
				dropOffFaceOrbEntries();
			}
			catch (RuntimeException | LinkageError ex)
			{
				report(log, "the off-face menu", ex);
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
				reportAlone(log, "the bug report menu entry", ex);
			}
		}
	}

	@Subscribe
	public void onCommandExecuted(net.runelite.api.events.CommandExecuted e)
	{
		if (BugReport.COMMAND.equalsIgnoreCase(e.getCommand()))
			quietly(this::copyBugReport);
	}

	/** Builds the report on the client thread, copies it on the Swing thread, then says so in chat. */
	private void copyBugReport()
	{
		List<String> details = new ArrayList<>();
		details.add(overheadStatus());
		details.add("Plugin version=" + BugReport.PLUGIN_VERSION + " | RuneLite=" + net.runelite.client.RuneLiteProperties.getVersion());
		details.add("OS=" + System.getProperty("os.name") + " " + System.getProperty("os.version") + " | Java=" + System.getProperty("java.version"));
		var mode = !client.isResized()										 ? "fixed"
				   : client.getVarbitValue(RESIZABLE_STONE_ARRANGEMENT) == 0 ? "resizable classic"
																			 : "resizable modern";
		details.add("Client mode=" + mode + " | Stretched=" + (client.isStretchedEnabled() ? "on" : "off") + " | Canvas=" + client.getCanvasWidth() + "x" + client.getCanvasHeight() + " | Game state=" + client.getGameState());
		List<String> plugins = new ArrayList<>();
		for (Plugin plugin : pluginManager.getPlugins())
		{
			var name = plugin.getName();
			if (plugin != this && pluginManager.isPluginEnabled(plugin) && (BugReport.relevantPlugin(name) || MIX_PLUGINS.contains(name) || "Prayer".equals(name) || "GPU".equals(name) || name.toLowerCase(java.util.Locale.ROOT).contains("117") || Arrays.asList(CONFLICTS).contains(name)))
			{
				plugins.add(name.replaceAll("[\\p{Cntrl}]", " "));
			}
		}
		sort(plugins);
		details.add("Relevant enabled plugins=" + (plugins.isEmpty() ? "none" : String.join(", ", plugins)));
		details.add("Rings drawn=" + drawnNow().size() + " | Orbs waiting to retry=" + (lastDryFail.isEmpty() ? "none" : lastDryFail) + " | Conflicting plugin=" + (conflicting == null ? "none" : conflicting));
		var report = BugReport.build(details, BugReport.settings(config, configManager), recentWarnings());
		javax.swing.SwingUtilities.invokeLater(() -> {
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
			var said = msg;
			clientThread.invokeLater(() -> client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", said, null));
		});
	}

	/** "Copy bug report" at the bottom of the right-click menu over a ring (never the left-click action). */
	private void addReportEntry(boolean opening)
	{
		var m = client.getMouseCanvasPosition();
		if (m == null)
			return;
		boolean over = false;
		for (Rectangle r : drawnStatusOrbs())
			over |= appliedShape.containsPixel(r, m.getX(), m.getY(), r.width / 2.0);
		if (!over)
			return;
		var menu = client.getMenu();
		var entries = menu.getMenuEntries();
		// Seed sparse menus so the game can open them. Add to populated menus only once they open, preserving the
		// game's single-button mode, which treats menus with more than two entries differently.
		if (!opening && entries.length > 1)
			return;
		for (MenuEntry entry : entries)
		{
			if (BugReport.MENU_OPTION.equals(entry.getOption()))
			{
				entry.onClick(c -> quietly(this::copyBugReport));
				return;
			}
		}
		boolean cancelAtBottom = entries.length > 1 && entries[0].getType() == CANCEL;
		menu.createMenuEntry(cancelAtBottom ? 1 : 0)
			.setOption(BugReport.MENU_OPTION)
			.setTarget("")
			.setType(RUNELITE)
			.onClick(c -> quietly(this::copyBugReport));
		if (entries.length == 0)
		{
			// Leave Cancel as the default when the minimap suppresses all game options at the pointer.
			menu.createMenuEntry(1).setOption("Cancel").setTarget("").setType(CANCEL);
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
			reportAlone(log, "the bug report menu entry", ex);
		}
		var t = minimapToggle;
		if (t != null)
		{
			try
			{
				t.onMenuOpened();
			}
			catch (RuntimeException | LinkageError ex)
			{
				report(log, "the menu entry", ex);
			}
		}
		var m = reminderMenu;
		if (m != null)
		{
			try
			{
				m.onMenuOpened();
			}
			catch (RuntimeException | LinkageError ex)
			{
				report(log, "the reminder menu entry", ex);
			}
		}
	}

	private OverheadIcons overheads;
	synchronized String overheadStatus()
	{
		return "Overheads=" + (overheads == null ? "Game" : overheads.status());
	}

	private synchronized void syncOverheads()
	{
		boolean want = started && conflicting == null && client != null && config.overheadIcons() == OverheadStyle.CLEAN;
		if (want && overheads == null)
		{
			overheads = new OverheadIcons(client, () -> frameNo);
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
		var eye = singleDrag.eye;
		boolean want = started && conflicting == null && client != null && config.minimapToggleButton();
		if (want && eye == null)
		{
			eye = new MinimapEyeOverlay(client, config, this::drawnNow, () -> {
				var toggle = minimapToggle;
				if (toggle != null)
					toggle.onHotkey();
			}, gameSprites, () -> appliedShape);
			eye.save = overlayManager::saveOverlay;
			singleDrag.eye = eye;
			overlayManager.add(eye);
			if (mouseManager != null)
				mouseManager.registerMouseListener(eye.mouse());
		}
		else if (!want && eye != null)
		{
			eye.invalidateHit();
			if (mouseManager != null)
				mouseManager.unregisterMouseListener(eye.mouse());
			overlayManager.remove(eye);
			singleDrag.eye = null;
		}
	}

	/** Hotkey and menu entry: the same as ticking "Hide minimap" (remembered, synced). */
	/** "Show world map orb": switches Hide world map orb off (client thread, from our own menu entry). */
	private void showWorldMapOrb()
	{
		if (!started || conflicting != null)
			return;
		configManager.setConfiguration(GROUP, "hideWorldMap", false);
	}

	/** Our Hide / Show entries on the XP and world map orbs: the same as ticking the setting (remembered, synced). */
	private void setHidden(String key, boolean hidden)
	{
		if (!started || conflicting != null)
			return;
		configManager.setConfiguration(GROUP, key, hidden);
		invalidateLayout();
	}

	/** Where a right-click reaches this control: our face where drawn, and the game's own widget where visible. */
	private Collection<Rectangle> partAreas(Orb o, GameParts.Part part)
	{
		List<Rectangle> areas = new ArrayList<>(GameParts.visibleBoundsOf(client, part));
		var face = appliedRings.get(o);
		if (face != null)
			areas.add(face);
		return areas;
	}

	static final String MINIMAP_HIDDEN_NOTE = "All-in-One Orbs: minimap hidden. Right-click the compass or an orb and"
		+ " pick Show minimap, or turn off Hide minimap in the plugin settings.";
	static final String WORLD_MAP_HIDDEN_NOTE = "All-in-One Orbs: world map orb hidden. Right-click the compass or an"
		+ " orb and pick Show world map orb, or turn off Hide world map orb in the plugin settings.";
	private volatile boolean hiddenNoteCheck = true;
	/** The hidden-part notes already posted this session (once each until the plugin starts again). */
	private final Set<String> hiddenPartNotes = ConcurrentHashMap.newKeySet();
	/**
	 * Owner 2026-12-12: while this plugin hides the minimap or the world map orb, one chat line per session says how to
	 * get it back (client thread, logged in). With the menu entry off, only the setting is named.
	 */
	private void noteHiddenParts()
	{
		// no config reads on a steady frame: looked at after a start, a login and a change of these settings
		if (!hiddenNoteCheck || client == null || client.getGameState() != GameState.LOGGED_IN)
			return;
		hiddenNoteCheck = false;
		boolean menu = config.minimapToggleMenu();
		if (config.hideMinimap() && hiddenPartNotes.add("minimap"))
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", menu ? MINIMAP_HIDDEN_NOTE : "All-in-One Orbs: minimap hidden. Turn off Hide minimap in the plugin settings to get it back.", null);
		}
		if (config.hideWorldMap() && hiddenPartNotes.add("worldmap"))
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", menu ? WORLD_MAP_HIDDEN_NOTE : "All-in-One Orbs: world map orb hidden. Turn off Hide world map orb in the plugin settings to get it back.",
								  null);
		}
	}

	private void flipMinimap()
	{
		// Astra review 8: a press queued just before the plugin was switched off has no say any more
		if (!started || conflicting != null)
			return;
		quickToggle = true;
		try
		{
			configManager.setConfiguration(GROUP, "hideMinimap", !config.hideMinimap());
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
		return graceTicks <= 0 && config.hideWithSidePanel() && client.isResized() && !dangerous() && !prayerAtStake() && client.getVarbitValue(RESIZABLE_STONE_ARRANGEMENT) != 0 && client.getVarbitValue(CUTSCENE_STATUS) != 1 && client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL) == -1;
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
			return true;
		int max = client.getRealSkillLevel(Skill.HITPOINTS);
		int hp = client.getBoostedSkillLevel(Skill.HITPOINTS);
		return max > 0 && hp * 100 <= config.lowHpPercent() * max;
	}

	/** The last hit the player gave or took, a blocked one too. */
	private long lastFightTick = Long.MIN_VALUE / 2;
	private net.runelite.api.Point idleMouse;

	private long lostTick = Long.MIN_VALUE / 2;
	private int lastHp;

	/** a reminder or a warning on its rim, or a restore preview, is something to tell: this orb shows and can be clicked */
	private void showIfTold(Orb o, Optional<OrbState> state)
	{
		if (state.isPresent() && (state.get().breathing != OrbState.Breathing.NONE || state.get().restoreFrom >= 0))
			idle.remove(o);
	}

	/** The rules that keep an orb in sight are those of "Hide orbs with the side panel", asked for each orb alone. */
	private Set<Orb> idleOrbs(Map<Orb, Rectangle> faces)
	{
		var mode = config.hideWhenIdle();
		var v = vitals == null || mode == null || mode == HideIdle.NEVER ? null : vitals.snapshot();
		if (v == null || !v.loggedIn || v.warming)
		{
			lastHp = 0; // perhaps another character next
			return emptySet();
		}
		// hitpoints lost without a hitsplat count like a hit (a boost wearing off does not)
		if (v.hp < lastHp && v.hp < v.hpMax)
			lostTick = tickNo;
		lastHp = v.hp;
		if (singleDrag.modifierHeld()
			|| mode != HideIdle.FULL && tickNo - lastFightTick < config.hideIdleDelay())
			return emptySet();
		// while a menu is open the pointer is on the menu: the orb it was opened on stays
		if (!client.isMenuOpen())
			idleMouse = client.getMouseCanvasPosition();
		boolean any = mode == HideIdle.OUT_OF_COMBAT;
		Set<Orb> out = EnumSet.noneOf(Orb.class);
		if ((any || v.hp >= v.hpMax) && v.poisonVarp <= 0 && v.diseaseVarp <= 0 && tickNo - lostTick >= 10 && !dangerous())
			out.add(HP);
		// a prayer flicked off for a moment is still in use
		if ((any || v.prayer >= v.prayerMax) && v.prayerOffTicks >= 10 && !prayerAtStake())
			out.add(PRAYER);
		if ((any || v.runEnergy >= 100) && !StateBuilder.lowRun(v.runEnergy, config.lowRunAt()))
			out.add(RUN);
		if ((any || v.specEnergy >= 100) && !v.specArmed)
			out.add(SPEC);
		var m = idleMouse;
		out.removeIf(o -> {
			if (m == null || !faces.containsKey(o))
				return false;
			var near = new Rectangle(faces.get(o));
			near.grow(outerMargin(near), outerMargin(near));
			return near.contains(m.getX(), m.getY());
		});
		return out;
	}

	/** One copy of the prayer list (values() clones the array on every call). */
	private static final Prayer[] PRAYERS = Prayer.values();
	/** M2: low prayer, or any prayer switched on, also keeps the orbs out while the side panel is closed. */
	private boolean prayerAtStake()
	{
		if (StateBuilder.lowPrayer(client.getBoostedSkillLevel(Skill.PRAYER),
								   client.getRealSkillLevel(Skill.PRAYER), config.lowPrayerAt()))
		{
			return true;
		}
		var v = vitals;
		if (v != null)
			return v.anyPrayerActive();
		for (Prayer prayer : PRAYERS)
		{
			if (client.isPrayerActive(prayer))
				return true;
		}
		return false;
	}

	@Subscribe
	public void onGameTick(GameTick e)
	{
		menuReads = 3;
		tickNo++;
		if (graceTicks > 0)
			graceTicks--;
		try
		{
			flickClock.onTick(clock.getAsLong());
			var v = vitals;
			if (v != null)
				v.onGameTick();
		}
		catch (RuntimeException | LinkageError ex)
		{
			// the next frame reads the game afresh; a half-updated timer shows as unknown, never as a wrong number
			report(log, "the game tick", ex);
		}
		flickToolsTick();
		warnAboutMixedOrbOverlays();
	}

	/** Leaving the game world: undo everything and forget every widget (new objects after the next login). */
	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		if (e.getGameState() != GameState.LOADING && e.getGameState() != GameState.LOGGED_IN)
			hpReady = runReady = resting = false;
		cornerCanvas = null;
		invalidateLayout();
		var v = vitals;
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
		var eye = singleDrag.eye;
		if (eye != null)
			eye.invalidateHit();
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
		var n = nativeOrbs;
		var g = gameParts;
		if (n != null && e.getGameState() != GameState.LOADING)
			quietly(n::reset);
		if (g != null && e.getGameState() != GameState.LOADING)
			quietly(g::restoreAll);
		guardCollector(v, e);
		if (e.getGameState() != GameState.LOADING)
		{
			// Task 10 (review I1): no sound on the login screen, no stale combo or marks after a hop; Fable review m1:
			// only here, so a scene load (LOADING) keeps the combo, the armed sounds and the once-per-login notes
			coveredNoted.clear();
			coreFlickNoteDue = true;
			// the minimap note: once per session (Detached minimap is on by default), again only when RuneLite's spot changes
			hiddenNoteCheck = true;
			quietly(flickTrainer::reset);
			quietly(flickClock::reset);
			quietly(metronome::reset);
			// a hop, a logout or a lost connection (not a scene load): forget the away state; the game's flag is not
			// believed for the first ticks after the way back
			hiddenWithSidePanel = false;
			needGrace = true;
			// M12: a drag that was under way never lands after the way back
			quietly(singleDrag::cancel);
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
				report(log, "the game state change", ex);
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
		var previous = conflicting;
		String found = null;
		List<String> enabled = new ArrayList<>();
		try
		{
			if (pluginManager != null)
			{
				for (Plugin p : pluginManager.getPlugins())
				{
					for (String name : CONFLICTS)
					{
						if (name.equalsIgnoreCase(p.getName()) && pluginManager.isPluginEnabled(p))
						{
							found = name;
							enabled.add(name);
						}
					}
				}
			}
		}
		catch (RuntimeException ex)
		{
			report(log, "the conflict check", ex);
			return;
		}
		conflicting = found;
		if (found != null && previous == null)
		{
			clearGuard();
			var block = minimapBlock;
			if (block != null)
				block.setWanted(false);
			var n = nativeOrbs;
			var g = gameParts;
			if (n != null)
				quietly(n::restoreAll);
			if (g != null)
				quietly(g::restoreAll);
			noteFallback("all orbs", found + " is on, game widgets left alone");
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
					quietly(() -> client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "All-in-One Orbs: " + name + " is enabled. This plugin's orb and minimap changes are paused.", null));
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
		if (frame)
			restoreMapOutlines();
		if (checkConflictsSoon)
			checkConflicts();
		if (conflicting != null)
			return;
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
			var map = minimapBlock;
			if (frame && map != null)
			{
				var previous = mapHit;
				if (previous == null || previous.parts != map.shownParts())
					mapHit = new MapHit(map);
				outlineMap(mapHit);
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			report(log, "the widget work", ex);
			handBack();
		}
		finally
		{
			passSizes = null;
			passKeyBase = null;
			var n = nativeOrbs;
			if (n != null)
				n.endPass();
		}
	}

	private synchronized void restoreNativeInterface(boolean preserveDraggedPositions)
	{
		clearGuard();
		var n = nativeOrbs;
		var g = gameParts;
		if (n != null)
			quietly(n::restoreAll);
		if (g != null)
			quietly(g::restoreAll);
		if (n != null && preserveDraggedPositions && client.isResized())
			quietly(() -> n.retainFallbacks(fallbackPositions()));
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
		var welcome = client.getWidget(WelcomeScreen.UNIVERSE);
		return welcome != null && !welcome.isHidden();
	}

	private void releaseOrbInterface()
	{
		var block = minimapBlock;
		if (block != null)
			block.setWanted(false);
		restoreNativeInterface(false);
	}

	private void invalidateLayout()
	{
		var n = nativeOrbs;
		if (n != null)
			n.invalidateLayout();
	}

	private void forgetPlacementFailures()
	{
		failedSig.clear();
		dryOk.clear();
		failedAt.clear();
		retryWait.clear();
		distrusted.clear();
		watchdog.reset();
	}

	private void releaseLayout()
	{
		settlingLayout = true;
		coreShield.cover(null);
		visibleMinimap = emptyList();
		minimapMovable = false;
		hiddenWithSidePanel = false;
		restoreMapOutlines();
		mapHit = null;
		clearGuard();
		forgetPlacementFailures();
		if (minimapBlock != null)
			minimapBlock.setWanted(false);
		if (nativeOrbs != null)
			nativeOrbs.reset();
		if (gameParts != null)
			gameParts.restoreAll();
	}

	@Subscribe
	public synchronized void onResizeableChanged(ResizeableChanged event)
	{
		if (!started)
			return;
		vanillaFixed = !event.isResized();
		releaseLayout();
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
		if (started && (event.getGroupId() == InterfaceID.ORBS || event.getGroupId() == InterfaceID.TOPLEVEL || event.getGroupId() == InterfaceID.TOPLEVEL_PRE_EOC || event.getGroupId() == InterfaceID.TOPLEVEL_OSRS_STRETCH))
		{
			settlingLayout = true;
			forgetPlacementFailures();
			if (nativeOrbs != null)
				nativeOrbs.forgetWidgetTrees();
		}
		if (started && event.getGroupId() == InterfaceID.WELCOME_SCREEN)
			releaseOrbInterface();
	}

	private void clearGuard()
	{
		var g = clickGuard;
		if (g != null)
			g.clear();
		appliedRings = new EnumMap<>(Orb.class);
		hover = new EnumMap<>(Orb.class); // no hover cue or box for a ring that is gone
	}

	/** 0 nothing, 1 mouse on the ring, 2 mouse on the game's live click spot with the game's own option in the menu. */
	private volatile Map<Orb, Integer> hover = new EnumMap<>(Orb.class);

	int hoverLevel(Orb o)
	{
		var l = hover.get(o);
		return l == null ? 0 : l;
	}

	/** True when the left-click entry (the last one) is this orb's own game action: its button widget, a widget option. */
	static boolean hasGameOrbOption(MenuEntry[] entries, Orb orb)
	{
		return hasGameOrbOption(entries, id -> OrbWidgets.isButton(orb, id));
	}

	private static boolean hasGameOrbOption(MenuEntry[] entries, IntPredicate button)
	{
		if (entries == null || entries.length == 0)
			return false;
		var e = entries[entries.length - 1];
		var t = e.getType();
		return (t == CC_OP || t == CC_OP_LOW_PRIORITY) && button.test(e.getParam1());
	}

	/**
	 * Final review I1: true when the left click would go to a widget of another interface (an item, a bank slot, a
	 * chat button) rather than this orb's own button. Plain world entries ("Walk here") and entries other plugins add
	 * are left to the existing guard.
	 */
	static boolean leftClickIsAnotherInterface(MenuEntry[] entries, IntPredicate own)
	{
		if (entries == null || entries.length == 0)
			return false;
		var e = entries[entries.length - 1];
		var t = e.getType();
		if (t == null || t == RUNELITE || t == RUNELITE_OVERLAY || t == WALK || t == CANCEL)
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
		case InterfaceID.TOPLEVEL:
			main = Toplevel.MAINMODAL;
			floater = Toplevel.FLOATER;
			break;
		case InterfaceID.TOPLEVEL_OSRS_STRETCH:
			main = ToplevelOsrsStretch.MAINMODAL;
			floater = ToplevelOsrsStretch.FLOATER;
			break;
		case InterfaceID.TOPLEVEL_PRE_EOC:
			main = ToplevelPreEoc.MAINMODAL;
			floater = ToplevelPreEoc.FLOATER;
			break;
		case InterfaceID.TOPLEVEL_OSM:
			main = ToplevelOsm.MAINMODAL;
			floater = ToplevelOsm.FLOATER;
			break;
		case InterfaceID.TOPLEVEL_DISPLAY:
			main = ToplevelDisplay.MAINMODAL;
			floater = ToplevelDisplay.FLOATER;
			break;
		default:
			return emptyList();
		}
		List<Rectangle> out = null;
		for (int id : new int[]{main, floater})
		{
			var layer = client.getWidget(id);
			var mounted = layer == null || layer.isHidden() ? null : layer.getNestedChildren();
			if (mounted == null)
				continue;
			for (Widget w : mounted)
			{
				var b = w == null || w.isHidden() ? null : openBounds(w);
				if (b != null && b.width > 0 && b.height > 0)
				{
					if (out == null)
						out = new ArrayList<>(2);
					out.add(b);
				}
			}
		}
		return out == null ? emptyList() : out;
	}

	/**
	 * Tester 2026-12-12 (clip F): the world map's root fills the whole floater layer even when the map is a small
	 * floating window, so every ring counted as covered and the game's orbs came back. For the world map only its
	 * window counts (the whole screen when it is not floating).
	 */
	private Rectangle openBounds(Widget mounted)
	{
		if ((mounted.getId() >>> 16) == InterfaceID.WORLDMAP)
		{
			var window = client.getWidget(Worldmap.WINDOW);
			if (window != null && !window.isHidden())
				return window.getBounds();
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
			return null;
		int id;
		switch (client.getTopLevelInterfaceId())
		{
		case InterfaceID.TOPLEVEL_OSRS_STRETCH:
			id = ToplevelOsrsStretch.SIDE_PANELS;
			break;
		case InterfaceID.TOPLEVEL_PRE_EOC:
			id = ToplevelPreEoc.SIDE_PANELS;
			break;
		default:
			return null;
		}
		var w = client.getWidget(id);
		var b = w == null || w.isHidden() ? null : w.getBounds();
		return b == null || b.width <= 0 || b.height <= 0 ? null : b;
	}

	/** The open side panel as you see it: Modern draws its frame 6 pixels outside the panel; a dragged bar snaps to that. */
	private Rectangle panelFrame(Rectangle panel)
	{
		var w = client.getTopLevelInterfaceId() == InterfaceID.TOPLEVEL_PRE_EOC ? client.getWidget(ToplevelPreEoc.SIDE_CONTAINER) : null;
		var b = w == null || w.isHidden() ? null : w.getBounds();
		return b != null && b.contains(panel) ? b : panel;
	}

	/** Review 2, item 3: Walk here, or an action on the scene (its param1 is a scene coordinate, not a widget). */
	static boolean isWorldAction(MenuEntry e)
	{
		var t = e.getType();
		if (t == null || t == RUNELITE || t == RUNELITE_OVERLAY || t == CANCEL)
		{
			return false;
		}
		return t == WALK || (e.getParam1() >>> 16) == 0;
	}

	/**
	 * Fable review I1: the point lies on another applied ring's face, or the left click goes to the click button of
	 * any of the plugin's orbs. A bigger ring's outer band then reaches over a neighbour, not over another interface.
	 */
	private boolean belongsToAnotherOrb(MenuEntry[] entries, Orb self, Point p)
	{
		for (Map.Entry<Orb, Rectangle> e : appliedRings.entrySet())
		{
			var r = e.getValue();
			if (e.getKey() != self && appliedShape.containsPixel(r, p.x, p.y, r.width / 2.0))
				return true;
		}
		if (entries == null || entries.length == 0)
			return false;
		int widget = entries[entries.length - 1].getParam1();
		for (Orb o : STATUS_ORBS)
		{
			if (OrbWidgets.isButton(o, widget))
				return true;
		}
		var n = nativeOrbs;
		for (Orb o : MAP_CONTROLS)
		{
			if (n != null && n.isMapButton(o, widget))
				return true;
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
		Map<Orb, Point> barSpots = new EnumMap<>(Orb.class);
		var m = client.getMouseCanvasPosition();
		var guard = clickGuard;
		try
		{
			if (m != null && guard != null && !client.isMenuOpen())
			{
				var p = new Point(m.getX(), m.getY());
				for (Map.Entry<Orb, Rectangle> e : appliedRings.entrySet())
				{
					var r = e.getValue();
					// second review m3: the covered test also takes the painted outer bands (poison lane, warning rim)
					boolean onFace = appliedShape.containsPixel(r, p.x, p.y, r.width / 2.0);
					if (!onFace && !appliedShape.containsPixel(r, p.x, p.y, outerReach(r.width / 2)))
						continue;
					Orb orb = e.getKey();
					boolean live = false;
					boolean coveredHere = false;
					if (!guard.wouldReachTheWorld(p) && client.getMenu() != null)
					{
						var entries = client.getMenu().getMenuEntries();
						var own = ownButton(orb);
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
						next.put(orb, coveredHere ? 3 : live ? 2
															 : 1);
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
				guard.covered(coveredFaces, appliedShape);
			var n = nativeOrbs;
			if (n != null)
				n.followPointer(barSpots);
		}
	}

	private IntPredicate ownButton(Orb orb)
	{
		return orb.isMapControl()
			? id -> nativeOrbs != null && nativeOrbs.isMapButton(orb, id)
			: id -> OrbWidgets.isButton(orb, id);
	}

	/**
	 * The left click (last entry) at p goes to another interface under this ring. Fable review I1: on the outer band
	 * only, a click that belongs to another of our own orbs (its button, or its ring's face) is not "another
	 * interface"; that orb handles it.
	 */
	private boolean coversRing(MenuEntry[] entries, Orb orb, IntPredicate own,
							   boolean onFace, Point p)
	{
		return leftClickIsAnotherInterface(entries, own) && (onFace || !belongsToAnotherOrb(entries, orb, p));
	}

	/**
	 * Astra review 2: the action a left press on a ring actually ran. Another interface's widget action hidden under
	 * the ring is dropped (as a covered press would have been), whatever the guard saw a frame earlier. The orb's own
	 * action, world entries, choices from an open menu and actions without a fresh press on a ring are left alone.
	 * Returns the ring's orb when the action was dropped.
	 */
	Orb dropHiddenAction(MenuOptionClicked e)
	{
		var guard = clickGuard;
		var p = guard == null ? null : guard.takePress();
		if (p == null || e.isConsumed() || e.getMenuEntry() == null || guard.wouldReachTheWorld(p))
			return null;
		MenuEntry[] clicked = {e.getMenuEntry()};
		boolean world = isWorldAction(e.getMenuEntry());
		for (Map.Entry<Orb, Rectangle> ring : appliedRings.entrySet())
		{
			var r = ring.getValue();
			boolean onFace = appliedShape.containsPixel(r, p.x, p.y, r.width / 2.0);
			if (onFace && world)
			{
				// review 2, item 3: the menu changed between the hover and the press; a left press on a face never
				// walks or acts on the scene behind it (a choice from the open menu has no recorded press)
				e.consume();
				return null;
			}
			if (!onFace && !appliedShape.containsPixel(r, p.x, p.y, outerReach(r.width / 2)))
				continue;
			Orb orb = ring.getKey();
			var own = ownButton(orb);
			if (!(onFace && hasGameOrbOption(clicked, own)) && coversRing(clicked, orb, own, onFace, p))
			{
				e.consume();
				return orb;
			}
		}
		return null;
	}

	/** Orbs already explained in chat this login: one note each is enough. */
	private final Set<Orb> coveredNoted = synchronizedSet(EnumSet.noneOf(Orb.class));
	/** AWT thread: a press on a covered ring did nothing; say why once per orb, so a dead-looking click is never silent. */
	private void coveredClick(Orb orb)
	{
		if (clientThread == null || client == null || !coveredNoted.add(orb))
			return;
		var name = orb == HP ? "hitpoints" : orb == SPEC	? "special attack"
										 : orb == WORLD_MAP ? "world map"
										 : orb == XP_ORB	? "XP"
															: orb.name().toLowerCase();
		quietly(() -> clientThread.invokeLater(() -> client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "All-in-One Orbs: the " + name + " orb is under another interface there, so that click did nothing."
																												+ " Alt-drag it to a clear spot.",
																		   null)));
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
		holdOffFrames = frameNo <= holdOffUntil + 5 && holdOffUntil > 0 ? min(holdOffFrames * 2, MAX_HOLD_OFF_FRAMES) : HOLD_OFF_FRAMES;
		holdOffUntil = frameNo + holdOffFrames;
		restoreNativeInterface(true);
	}

	private void doUpdateNativeWidgets(boolean frame)
	{
		var n = nativeOrbs;
		var g = gameParts;
		if (n == null || g == null || client.getGameState() != GameState.LOGGED_IN)
			return;
		// Fixed mode keeps the game's own orbs and minimap: one pane holds its frame, orb boxes and map controls, and
		// moving any of them would change the frame's clipping.
		if (client.getTopLevelInterfaceId() == InterfaceID.TOPLEVEL || !client.isResized())
		{
			if (!vanillaFixed)
				releaseLayout();
			vanillaFixed = true;
			return;
		}
		if (vanillaFixed)
		{
			releaseLayout();
			vanillaFixed = false;
		}
		if (welcomeScreenVisible())
		{
			releaseOrbInterface();
			return;
		}
		Set<Orb> shown = EnumSet.noneOf(Orb.class);
		for (Orb orb : STATUS_ORBS)
		{
			if (n.gameShowsOrb(orb, g))
				shown.add(orb);
		}
		if (frame)
			frameLook = config.look();
		// Script callbacks reapply the click placement for the artwork already on screen.
		var shape = frame ? OrbShape.forLook(frameLook) : appliedShape;
		n.setShape(shape);
		int xpDrops = client.getVarbitValue(XPDROPS_ENABLED);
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
				pendingXpRecovery.clear();
		}
		var block = minimapBlock;
		if (frame && !cornerChecked && configManager != null && client.isResized())
			quietly(this::rescueCorner);
		boolean optionOn = config.detachedMinimap();
		boolean detach = block != null && DetachedMinimap.wantedFor(client, optionOn) && !block.runeLiteSpotSaved();
		if (log.isDebugEnabled())
		{
			// the gate in front of the detached minimap, logged on change only (live diagnosis)
			int gate = (optionOn ? 1 : 0) | (client.isResized() ? 2 : 0) | (client.getVarbitValue(MINIMAP_TOGGLE) == 1 ? 4 : 0) | (handleRegistered ? 8 : 0) | (detach ? 16 : 0);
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
				minimapDragFrame(block, movable);
		}
		if (block != null && optionOn && block.runeLiteSpotSaved())
			noteCoreMinimap();
		if (frame)
		{
			try
			{
				keepGuardView();
			}
			catch (RuntimeException | LinkageError ex)
			{
				reportAlone(log, "the minimap overlay guard", ex);
			}
			try
			{
				noteHiddenParts();
			}
			catch (RuntimeException | LinkageError ex)
			{
				reportAlone(log, "the hidden minimap note", ex);
			}
		}
		boolean freeSingles = !builtGrouped;
		n.setFreeSingles(freeSingles);
		var logicalSize = client.getRealDimensions();
		int width = logicalSize == null ? client.getCanvasWidth() : logicalSize.width;
		int height = logicalSize == null ? client.getCanvasHeight() : logicalSize.height;
		for (CanvasPlacement position : canvasPositions.values())
			position.refresh(width, height);
		Map<Orb, String> widgetDoubts = new EnumMap<>(Orb.class);
		for (Orb orb : shown)
		{
			var doubt = n.doubt(orb);
			if (doubt != null)
				widgetDoubts.put(orb, doubt);
			// A new pane can still expose the old face-sized widgets. Never snapshot those
			// sizes in the expander. Re-read them on every script pass and frame.
			if (settlingLayout && doubt != null && n.hasStaleBox(orb))
			{
				releaseLayout();
				return;
			}
		}
		if (!shown.isEmpty())
			settlingLayout = false;
		boolean away = !shown.isEmpty() && sidePanelClosed();
		boolean wasAway = hiddenWithSidePanel;
		Map<Orb, Point> statusHomes = new EnumMap<>(Orb.class);
		for (Orb orb : STATUS_ORBS)
			statusHomes.put(orb, n.homeCentre(orb));
		boolean wasActive = n.isActive();
		var hidden = hiddenParts(away);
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
				for (Orb orb : STATUS_ORBS)
					statusHomes.put(orb, n.homeCentre(orb));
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
		for (Orb orb : MAP_CONTROLS)
		{
			if (orbEnabled(orb) && (orb == COMPASS ? mapControlIcon(orb) != null : n.homeCentre(orb) != null))
			{
				visibleControls.add(orb);
			}
		}
		shown.addAll(visibleControls);
		mapControls = visibleControls;
		if (frame && freeSingles)
			syncMapSingles();
		for (Overlay overlay : overlays)
		{
			if (overlay instanceof OrbGroupOverlay)
				((OrbGroupOverlay) overlay).useMapControls(visibleControls);
		}
		// Fable review N1: a switched-off orb, or one whose ring faulted, stays the game's, shown at home; a group's
		// default spot keeps clear of its box (else the check after placing gives the ring on it up, and the hold keeps
		// it the game's). A change of those boxes recomputes the default spots.
		if (frame && playerMoved)
		{
			playerMoved = false;
			failedSig.clear();
			dryOk.clear();
			failedAt.clear();
			retryWait.clear();
			settingChangeThrough = frameNo + RETRY_AFTER_FRAMES; // tried each frame until the new spot is drawn
		}
		var givenBack = givenBack(shown);
		var keepClear = keepClearOf(n, givenBack, shown, !freeSingles, width, height);
		if (frame)
		{
			// Alt+right-click: only this one goes back to its automatic spot, in this same frame (owner, live
			// 2026-12-12: a frame or two with no spot made it vanish and the others jump)
			var reset = singleDrag.resetRequest();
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
				var b = (OrbBounds) o;
				Orb anchor = b.anchorOrb();
				var home = anchor.isMapControl() ? n.homeCentre(anchor) : statusHomes.get(anchor);
				// a single ring moved aside by the layout below still wants its own spot
				var pref = singleSettle.wanted(b.anchorOrb(), o.getPreferredLocation());
				if (home != null && (pref == null || pref.equals(defaults.get(o))))
				{
					// still ours (never dragged): follows the game's orb when the window is resized
					var key = defaultKey(home);
					if (pref != null && key.equals(defaultKeys.get(o)))
						continue;
					defaultKeys.put(o, key);
					var want = b.defaultLocation(home);
					if (want != null && o instanceof OrbGroupOverlay)
					{
						want = clearOfMenu(n, (OrbGroupOverlay) o, want, givenBack, keepClear, shape, width, height);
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
			saveBarResizes(width, height);
		SingleOrbDrag.Motion drag = null;
		if (frame)
		{
			drag = singleDrag.nextFrame();
			if (drag != null && (!overlays.contains(drag.overlay) || !shown.contains(drag.overlay.anchorOrb())))
				drag = null;
			if (previewOverlay != null)
				previewOverlay.dragPreview(false);
			previewOverlay = drag == null || drag.dropped ? null : drag.overlay;
			if (previewOverlay != null)
				previewOverlay.dragPreview(true);
		}
		Orb preview = previewOverlay == null ? null : previewOverlay.anchorOrb();
		Orb release = drag != null && drag.dropped ? drag.overlay.anchorOrb() : null;
		boolean settled = frame && freeSingles && settleSingles(n, shown, givenBack, width, height, drag);
		Map<Orb, Rectangle> planned = new EnumMap<>(Orb.class);
		Map<Orb, OrbBounds> owners = new EnumMap<>(Orb.class);
		{
			for (Overlay o : overlays)
			{
				var bounds = (OrbBounds) o;
				var next = frame ? bounds.nextBounds(width, height) : bounds.plannedBounds();
				for (Map.Entry<Orb, Rectangle> entry : next.entrySet())
				{
					Orb orb = entry.getKey();
					if (!shown.contains(orb))
						continue;
					var at = entry.getValue();
					var move = settled ? singleSettle.moveCentre(orb) : null;
					if (move != null)
						at = new Rectangle(move.x - at.width / 2, move.y - at.height / 2, at.width, at.height);
					// A script can finish in the middle of the frame. Reapply only that frame's verified placement.
					var current = appliedRings.get(orb);
					var destination = !frame && current != null ? current : at;
					// owner, live 2026-12-12: a bar placed by hand may sit flush against the canvas edge (margin cut off)
					// Script posts have no new drag motion, but still own the current preview.
					boolean byHand = bounds instanceof SingleOrbOverlay && (previewOverlay == bounds || orb == release || ((SingleOrbOverlay) bounds).savedLocation(width, height) != null);
					int extra = shape == OrbShape.BAR && !orb.isMapControl() && byHand ? 0 : outerMargin(destination);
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
			plannedFaces = unmodifiableMap(new EnumMap<>(planned));
		}
		{
			Map<Orb, Rectangle> interactive = new EnumMap<>(planned);
			if (preview != null)
				interactive.remove(preview);
			var dryFail = interactive.isEmpty() ? EnumSet.noneOf(Orb.class) : n.overlapFailures(interactive);
			if (frame)
			{
				// an orb the dry run gave back last frame and passes now is taken back this frame: until the game draws
				// it moved, its orb still shows at home, which is no failure of the neighbours (merge with the bars)
				Set<Orb> takenBack = EnumSet.copyOf(lastDryFail.isEmpty() ? EnumSet.noneOf(Orb.class) : lastDryFail);
				takenBack.removeAll(dryFail);
				takenBack.retainAll(interactive.keySet());
				if (!takenBack.isEmpty())
					noHoldThrough = frameNo + 1;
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
						noteFallback(o.name(), "no room for its click box beside the other orbs, game orb used");
					}
					dryOk.put(o, 0);
				}
			}
			if (frame)
				lastDryFail = placed ? EnumSet.noneOf(Orb.class) : dryFail;
			// an orb whose placement really failed stays the game's: it comes back only once the dry run passes for 30
			// frames in a row AND something changed since (rings moved, a resize, a setting, the widgets), never on a timer
			for (var it = failedSig.entrySet().iterator(); it.hasNext();)
			{
				var e = it.next();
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
						dryOk.put(o, 0);
				}
				else if (retryXpLayout || (frame ? dryOk.merge(o, 1, Integer::sum) : dryOk.getOrDefault(o, 0))
					>= retryWait.getOrDefault(o, RETRY_AFTER_FRAMES))
				{
					dryOk.remove(o);
					failedAt.remove(o);
					if (retryXpLayout)
						retryWait.remove(o);
					it.remove();
					continue;
				}
				blocked.add(o);
				rings.remove(o);
			}
		}
		{
			// widgets we do not recognise, or a number that is not the game's: that orb stays the game's own
			var vit = vitals == null ? null : vitals.snapshot();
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
			var open = openInterfaces();
			Set<Orb> covered = EnumSet.noneOf(Orb.class);
			if (!open.isEmpty())
			{
				// every ring planned this pass, also one already given back (its game orb must not go to that spot)
				for (Map.Entry<Orb, Rectangle> ring : planned.entrySet())
				{
					var r = ring.getValue();
					int extra = outerMargin(r);
					var reach = new Rectangle(r.x - extra, r.y - extra, r.width + 2 * extra, r.height + 2 * extra);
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
					faultedNow.add(orb);
			}
			idle = idleOrbs(rings);
			idleFrame = frameNo;
			for (Orb o : coveredNow)
			{
				try
				{
					if (idle.contains(o))
						showIfTold(o, stateSource.state(o, clock.getAsLong()));
				}
				catch (RuntimeException | LinkageError ex)
				{
					idle.remove(o); // only this one is the game's again
					report(log, "the hidden " + o + " orb", ex);
				}
			}
			// Keep each native widget visible until this frame's number and pixels are ready.
			for (var it = rings.keySet().iterator(); it.hasNext();)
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
		var sb = builder;
		boolean hideSpec = shown.contains(SPEC) && sb != null && sb.hiddenOnPurpose(SPEC);
		if (hideSpec)
		{
			// switched off by the player's own setting: the game's box stays invisible too (nothing to click)
			enabled.add(SPEC);
		}
		// an unseen orb under an open interface stays unseen: the game's own is not brought up for it either
		Set<Orb> unseen = EnumSet.noneOf(Orb.class);
		unseen.addAll(coveredNow);
		unseen.retainAll(idleFrame == frameNo ? idle : emptySet());
		unseen.removeAll(distrusted);
		enabled.addAll(unseen);
		n.setBlockClicks(config.noClickThrough());
		Map<Orb, Rectangle> interactive = new EnumMap<>(rings);
		if (preview != null)
		{
			// The drag gesture owns this pointer. The native button returns when the ring settles.
			interactive.remove(preview);
		}
		var fallbackSpots = fallbackPositions();
		fallbackSpots.keySet().retainAll(shown);
		if (hideSpec)
			fallbackSpots.remove(SPEC);
		fallbackSpots.keySet().removeAll(unseen);
		n.applyPrepared(interactive, enabled, fallbackSpots);
		if (!n.unreachable().isEmpty())
		{
			// the box could not be put under its ring (or the check after placing failed): the game orb is at home
			// now, so the ring goes; tried again after a while, never every other frame
			// Fable review N1: a ring refused while a neighbour is newly given back (its ring faulted, or it was
			// switched off) is not a placement failure of its own: the default spots make room for that orb's box, and
			// RuneLite draws them there the next frame. Until then the ring is only skipped, not held back for seconds.
			if (frame && !faulted.containsAll(faultedNow))
				noHoldThrough = frameNo + 1;
			boolean makingRoom = frameNo <= noHoldThrough || frameNo <= settingChangeThrough;
			for (Orb o : n.unreachable())
			{
				if (o == release || o.isMapControl() || n.collidedWithCompass(o) || makingRoom)
					continue;
				failedSig.put(o, layoutSignature(n, planned, shape));
				dryOk.put(o, 0);
				failedAt.put(o, frameNo);
				if (frameNo <= xpRetriesThrough)
					pendingXpRecovery.add(o);
				// M-1: a placement that fails again after the dry run let it back waits twice as long each time
				retryWait.merge(o, 2 * RETRY_AFTER_FRAMES, (a, b) -> min(2 * a, MAX_HOLD_OFF_FRAMES));
				if (doubtLogged.add(o + "placement"))
				{
					log.warn("The click box of the {} orb could not be put under its ring; the game's orb is used", o);
					noteFallback(o.name(), "click box could not be placed, game orb used");
				}
			}
			blocked.addAll(n.unreachable());
			ringBlocked = blocked;
		}
		Map<Orb, Rectangle> verified = new EnumMap<>(Orb.class);
		verified.putAll(rings);
		verified.keySet().removeAll(n.unreachable());
		if (frame)
			noteFaults(faultedNow, verified.keySet(), shown);
		pendingXpRecovery.removeAll(verified.keySet());
		if (release != null)
		{
			var drop = verified.get(release);
			if (drop == null)
			{
				log.debug("Release of {} rejected by {}", release, n.unreachable().contains(release) ? "native widget placement" : blocked.contains(release) ? "layout clearance"
																																							 : "missing ring");
			}
			else if (!profileLoading() && singleDrag.complete(drag))
			{
				drag.overlay.saveDrag(new Point((int) drop.getCenterX(), (int) drop.getCenterY()), width, height);
				singleSettle.placed(release);
			}
		}
		if (frame && freeSingles)
		{
			for (Overlay overlay : overlays)
			{
				var single = (SingleOrbOverlay) overlay;
				Orb orb = single.anchorOrb();
				if (!orb.isMapControl() && orb != preview && verified.containsKey(orb)
					&& single.savedLocation(width, height) != null)
				{
					lastFreePositions.put(orb, verified.get(orb));
				}
			}
		}
		appliedShape = shape;
		appliedRings = unmodifiableMap(verified);
		if (frame && drag == null && coveredNow.isEmpty())
		{
			Set<Orb> missing = EnumSet.noneOf(Orb.class);
			missing.addAll(planned.keySet());
			missing.removeAll(verified.keySet());
			missing.removeAll(faulted);
			missing.removeAll(distrusted);
			if (hideSpec)
				missing.remove(SPEC);
			// a bar we placed across another counts too: its click box can still fit, so the check after placing lets it be
			for (Overlay a : freeSingles && shape == OrbShape.BAR ? overlays : List.<Overlay>of())
			{
				for (Overlay b : overlays)
				{
					Orb o = ((SingleOrbOverlay) a).anchorOrb();
					var face = verified.get(o);
					var other = verified.get(((SingleOrbOverlay) b).anchorOrb());
					if (a != b && face != null && other != null && face.intersects(other) && ((SingleOrbOverlay) a).savedLocation(width, height) == null)
						missing.add(o);
				}
			}
			rescueMissing(n, shown, givenBack, missing, width, height);
		}
		var guard = clickGuard;
		if (guard != null)
		{
			guard.update(verified, n, shape,
						 freeSingles ? n.nativeCompassBounds() : emptyList(), idle);
		}
		noteCoreFlick(verified.containsKey(PRAYER));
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
				continue;
			var single = (SingleOrbOverlay) overlay;
			Orb o = single.anchorOrb();
			single.updateResize(appliedRings.get(o), width, height, singleSettle, appliedRings);
			var asked = single.resizedSettings();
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
			if (!Arrays.equals(asked, resizing.put(o, asked)))
			{
				resizeSteady.put(o, 0);
				continue;
			}
			if (resizeSteady.merge(o, 1, Integer::sum) < RESIZE_SETTLE_FRAMES)
				continue;
			resizing.remove(o);
			resizeSteady.remove(o);
			if (configManager != null)
			{
				if (asked[0] != BarSizes.length(config, o))
				{
					configManager.setConfiguration(GROUP, BarSizes.key(o, true),
												   String.valueOf(asked[0]));
				}
				if (asked[1] != BarSizes.width(config, o))
				{
					configManager.setConfiguration(GROUP, BarSizes.key(o, false),
												   String.valueOf(asked[1]));
				}
			}
			single.finishResize(width, height);
			singleSettle.placed(o);
			single.setPreferredSize(null);
			overlayManager.saveOverlay(single);
		}
	}

	/** What this single overlay's orb takes up this frame: a bar in the Bars look, else an orb at its own size. */
	private Footprint footprint(Orb o)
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
			double scale = BarSizes.scale(config);
			return Footprint.bar(BarSizes.face(config, o, scale), scale);
		}
		return Footprint.orb(scaleOf(sizePercent(o)));
	}

	private static boolean onCanvas(Rectangle disc, int extra, int width, int height)
	{
		return disc.x >= extra && disc.y >= extra
			&& disc.x + disc.width <= width - extra && disc.y + disc.height <= height - extra;
	}

	@Subscribe
	public synchronized void onPluginChanged(PluginChanged event)
	{
		var name = event.getPlugin().getName();
		if (started && event.getPlugin() instanceof net.runelite.client.plugins.stretchedmode.StretchedModePlugin)
		{
			registerSingleDrag();
		}
		for (String conflict : CONFLICTS)
			checkConflictsSoon |= conflict.equalsIgnoreCase(name);
		if (event.getPlugin() instanceof PrayerPlugin)
			coreFlickNoteDue = true;
		if (MIX_PLUGINS.contains(name))
		{
			if (!event.isLoaded())
				warnedMixPlugins.remove(name);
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
				var name = plugin.getName();
				if (MIX_PLUGINS.contains(name) && pluginManager.isPluginActive(plugin) && !warnedMixPlugins.contains(name))
				{
					client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "All-in-One Orbs: " + name + MIX_NOTES.get(name), null);
					warnedMixPlugins.add(name);
				}
			}
			checkMixPlugins = false;
		}
		catch (RuntimeException | LinkageError ex)
		{
			reportAlone(log, "the orb compatibility message", ex);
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
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", CORE_FLICK_NOTE, null);
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			reportAlone(log, "the prayer flick note", ex);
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
			return true;
		for (Plugin plugin : pluginManager.getPlugins())
		{
			if (plugin instanceof PrayerPlugin && pluginManager.isPluginActive(plugin))
				return true;
		}
		return false;
	}

	/** The boxes the default spots last kept clear of, with the orbs and canvas size they were read for. */
	private List<Object> lastKeepClear = emptyList();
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
	/** Up to this frame after any of our settings changed, a refused ring is tried again each frame, not held back. */
	private volatile long settingChangeThrough = Long.MIN_VALUE;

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
		lastKeepClear = emptyList();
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
		for (Orb orb : STATUS_ORBS)
		{
			if (shown.contains(orb) && ((on & (1 << orb.ordinal())) == 0 || faulted.contains(orb)))
				givenBack.add(orb);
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
	/** The minimap is there now: the cover is not a remembered one. */
	private boolean minimapCovers;
	private int shownMinimapCanvasWidth;
	private int shownMinimapMode;
	/**
	 * The round minimap's cover for the bars' default spots. While Hide minimap hides it, the spot it was last shown
	 * at, so hiding or showing it (the eye button, the key, the menu entry) never moves the orbs (tester 2026-12-12:
	 * "clicking the eye moves my orbs"). Hidden since the start of the session: nothing, as before.
	 */
	private List<Rectangle> steadyMinimapCover(GameParts g)
	{
		var now = NativeOrbs.minimapCover(g.minimaps());
		minimapCovers = !now.isEmpty();
		int width = client.getRealDimensions() != null ? client.getRealDimensions().width : client.getCanvasWidth();
		int mode = client.getVarbitValue(RESIZABLE_STONE_ARRANGEMENT) == 0 ? 1 : 2;
		if (!now.isEmpty())
		{
			if (!now.equals(shownMinimapCover))
				shownMinimapCover = now;
			shownMinimapCanvasWidth = width;
			shownMinimapMode = mode;
			return now;
		}
		var was = shownMinimapCover;
		// another window mode or layout: that minimap was never shown here
		if (was == null || mode != shownMinimapMode || config == null || !config.hideMinimap())
			return now;
		if (width != shownMinimapCanvasWidth)
		{
			// the window changed while hidden: the minimap keeps to the right edge (as the eye does, Fable m5)
			List<Rectangle> moved = new ArrayList<>(was.size());
			for (Rectangle r : was)
			{
				var m = new Rectangle(r);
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
		List<Rectangle> keepClear = givenBack.isEmpty() ? emptyList() : n.homeBoxes(givenBack);
		if (group)
		{
			var globe = n.mapObstacles(GameParts.Part.WORLD_MAP, shown);
			// Owner 2026-12-12: the round minimap too (moved with the detached block, or in the game's place): a column
			// from the hitpoints orb's home ran down over it
			List<Rectangle> minimap = gameParts == null ? emptyList()
														: NativeOrbs.minimapCover(gameParts.minimaps());
			// the game's own compass (Show compass orb off): a ring on it is refused, frame after frame
			List<Rectangle> compass = shown.contains(COMPASS) ? emptyList() : n.compassObstacles();
			if (!globe.isEmpty() || !minimap.isEmpty() || !compass.isEmpty())
			{
				keepClear = new ArrayList<>(keepClear);
				keepClear.addAll(compass);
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
					stamp = ((OrbGroupOverlay) overlay).layoutStamp();
			}
		}
		var menu = group ? menu(width, height) : null;
		List<Object> key = keepClear.isEmpty() && menu == null ? emptyList()
											   : Arrays.asList(keepClear, menu, EnumSet.copyOf(givenBack), width, height, frameLook, stamp);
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
	 * @return the overlay's top-left, unchanged when it is already clear, or when no clear spot is near (see {@link #rescueMissing})
	 */
	private Point clearOfGivenBack(NativeOrbs n, OrbGroupOverlay group, Point want, Set<Orb> givenBack,
								   List<Rectangle> keepClear, OrbShape shape, int width, int height, boolean everywhere)
	{
		// the game's button sizes do not depend on where the group goes: read once, not per candidate
		Map<Orb, List<Dimension>> buttons = new EnumMap<>(Orb.class);
		var rings = group.boundsAt(width, height);
		for (Map.Entry<Orb, Rectangle> e : rings.apply(want).entrySet())
		{
			buttons.put(e.getKey(), n.buttonSizes(e.getKey(), e.getValue()));
		}
		if (groupClearAt(rings.apply(want), givenBack, keepClear, buttons, shape, width, height))
			return want;
		var offs = SingleSpots.offsets();
		for (int i = 0; i < offs.length; i += 2)
		{
			var at = new Point(want.x + offs[i], want.y + offs[i + 1]);
			if (groupClearAt(rings.apply(at), givenBack, keepClear, buttons, shape, width, height))
				return at;
		}
		var far = everywhere ? SingleSpots.anywhere(want, width, height, at -> groupClearAt(rings.apply(at), givenBack, keepClear, buttons, shape, width, height)) : null;
		return far == null ? want : far;
	}

	/** Classic's side menu as last read, from the canvas's bottom right corner. */
	private Rectangle menuSeen;
	private List<Integer> menuKey = emptyList();
	/** How often it is still read: a few times after a change, then once per game tick. */
	private int menuReads;

	/** Its place on this canvas, where the game takes every click; null in Modern and while not known. */
	private Rectangle menu(int width, int height)
	{
		int layout = client.getTopLevelInterfaceId();
		if (layout != InterfaceID.TOPLEVEL_OSRS_STRETCH)
		{
			menuSeen = null;
			menuKey = emptyList();
			return null;
		}
		var now = List.of(layout, client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL), width, height);
		if (!now.equals(menuKey))
			menuReads = 5;
		menuKey = now;
		if (menuReads > 0)
		{
			menuReads--;
			var w = client.getWidget(ToplevelOsrsStretch.SIDE_MENU);
			var b = w == null || menuSeen != null && w.isHidden() ? null : w.getBounds();
			if (b != null && !b.isEmpty() && new Rectangle(width, height).contains(b))
				menuSeen = new Rectangle(b.x - width, b.y - height, b.width, b.height);
		}
		return menuSeen == null ? null : new Rectangle(width + menuSeen.x, height + menuSeen.y, menuSeen.width, menuSeen.height);
	}

	/** {@link #clearOfGivenBack}, and where that lies under the menu, the clear spot off it nearest to the game's orb. */
	private Point clearOfMenu(NativeOrbs n, OrbGroupOverlay group, Point want, Set<Orb> givenBack,
							  List<Rectangle> keepClear, OrbShape shape, int width, int height)
	{
		var at = keepClear.isEmpty() ? want : clearOfGivenBack(n, group, want, givenBack, keepClear, shape, width, height, rescue);
		var menu = menu(width, height);
		if (menu == null || group.boundsAt(width, height).apply(at).values().stream().noneMatch(menu::intersects))
			return at;
		List<Rectangle> all = new ArrayList<>(keepClear);
		all.add(menu);
		var off = clearOfGivenBack(n, group, want, givenBack, all, shape, width, height, true);
		return off.equals(want) ? at : off;
	}

	/** Frames an orb is missing, with nothing changing, before the layout is worked out again over the whole canvas
	 * (longer than the second hold of an orb, after which it is back by itself: 120). */
	private static final int MISSING_FRAMES = 130;
	private boolean rescue;
	/** The XP or world map button is one of the missing: the search goes by the size it really has. */
	private boolean exactButtons;
	private int missingFor;
	private List<Object> missingKey;

	/**
	 * An orb the game keeps because no spot near its own is free (big bars, a small window): from now on, until this
	 * layout changes, the searches go on over the whole canvas. A layout with every orb in place never gets here, so it
	 * stays exactly as it was.
	 */
	private void rescueMissing(NativeOrbs n, Set<Orb> shown, Set<Orb> givenBack, Set<Orb> missing, int width, int height)
	{
		if (missing.isEmpty() && !rescue)
		{
			missingFor = 0;
			return;
		}
		List<Object> key = new ArrayList<>(Arrays.asList(EnumSet.copyOf(shown), givenBack, width, height, frameLook, config.gap(), builtGrouped));
		for (Orb o : shown)
			key.add(footprint(o));
		for (Orb o : shown)
			key.add(n.homeCentre(o));
		for (Overlay o : overlays)
			key.add(o instanceof OrbGroupOverlay ? ((OrbGroupOverlay) o).layoutStamp() : null);
		boolean same = key.equals(missingKey);
		missingKey = key;
		missingFor = same && !missing.isEmpty() ? missingFor + 1 : 0;
		boolean mapButton = missing.contains(XP_ORB) || missing.contains(WORLD_MAP);
		if (same && (rescue && (exactButtons || !mapButton) || missingFor < MISSING_FRAMES))
			return;
		if (!same && !rescue)
			return;
		rescue = same;
		exactButtons = same && mapButton;
		missingFor = 0;
		singleSettle.rescue(rescue ? EnumSet.copyOf(missing) : null);
		defaultKeys.clear();
		playerMoved = true; // the refusals so far say nothing about the new spots
	}

	private static boolean groupClearAt(Map<Orb, Rectangle> rings, Set<Orb> givenBack,
										List<Rectangle> keepClear, Map<Orb, List<Dimension>> buttons, OrbShape shape, int width, int height)
	{
		for (Map.Entry<Orb, Rectangle> e : rings.entrySet())
		{
			if (givenBack.contains(e.getKey()))
			{
				continue; // a faulted orb's own slot: its game orb is at home, or back under this ring
			}
			var ring = e.getValue();
			int extra = outerMargin(ring);
			if (!onCanvas(ring, extra, width, height) || !SingleSpots.clearOf(shape, ring, NativeOrbs.clickBoxesAt(ring, buttons.get(e.getKey())), keepClear))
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
									   ? min(2 * need, MAX_HOLD_OFF_FRAMES)
									   : RETRY_AFTER_FRAMES);
			}
			faultFreeFrames.put(o, 0);
		}
		for (var it = faulted.iterator(); it.hasNext();)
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
	private final AtomicReference<Object> pendingProfile =
		new AtomicReference<>();
	private final Set<String> faceBoxChecked = new HashSet<>();
	private Map<Orb, Rectangle> groupSeeds = emptyMap();
	private synchronized void migrateSingles()
	{
		if (pendingProfile.get() != null)
		{
			groupSeeds = emptyMap();
			return;
		}
		for (Overlay overlay : overlayView)
		{
			if (overlay instanceof SingleOrbOverlay && overlay.isMovable())
			{
				quietly(() -> faceBoxOnce((SingleOrbOverlay) overlay));
				if (!groupSeeds.isEmpty() && pendingProfile.get() == null && faceBoxChecked.contains(overlay.getName()))
				{
					startWhereTheGroupHadIt(overlay, groupSeeds);
				}
			}
		}
		groupSeeds = emptyMap();
	}

	/**
	 * Owner live 2026-12-12: a single ring's or bar's RuneLite box is its face now, not its painted box. A spot RuneLite
	 * saved before that was the painted box's corner: it is moved once by the face's inset (the face stays on the same
	 * pixels) and saved, and a marker in the profile says it was done.
	 */
	private void faceBoxOnce(SingleOrbOverlay single)
	{
		var name = single.getName();
		if (faceBoxChecked.contains(name) || configManager == null || profileLoading())
			return;
		var marker = name + "FaceBox";
		if (configManager.getConfiguration(GROUP, marker) != null)
		{
			faceBoxChecked.add(name);
			return;
		}
		var pref = single.getPreferredLocation();
		// only a spot RuneLite loaded from the profile (one we placed this session is already the face's)
		Point stored = configManager.getConfiguration("runelite", name + "_preferredLocation",
													  Point.class);
		if (pendingProfile.get() != null || !Objects.equals(pref, stored))
			return;
		if (pref != null)
		{
			var in = single.footprintNow().inset();
			var moved = new Point(pref.x + in.x, pref.y + in.y);
			var position = canvasPositions.get(name);
			if (position != null)
				position.legacySpotMoved(pref, moved, in);
			single.setPreferredLocation(moved);
			overlayManager.saveOverlay(single);
		}
		configManager.setConfiguration(GROUP, marker, "1");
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
			return false;
		double scale = scaleOf(config.scalePercent());
		var shape = OrbShape.forLook(frameLook);
		double gap = max(0, min(config.gap(), 100)) * scale;
		java.util.function.ToIntFunction<Orb> percent = this::sizePercent;
		// Until RuneLite supplies the globe's first canvas position its native button is still at home.
		// Reserve that space without stalling the placement of every other single for a frame.
		boolean waiting = singles.removeIf(s -> s.anchorOrb() == WORLD_MAP && s.rendered() == null && s.savedLocation(width, height) == null);
		List<Rectangle> controls = new ArrayList<>(n.mapObstacles(GameParts.Part.WORLD_MAP, waiting ? emptySet() : shown));
		controls.addAll(n.mapObstacles(GameParts.Part.XP_ORB, shown));
		controls.addAll(n.mapObstacles(GameParts.Part.LOGOUT_X, shown));
		// Fable review N1: the game's orb of a switched-off or faulted orb, shown at home. A faulted ring that sits on its
		// own home box is left out of the settle instead (it keeps its spot, never pushed off its own
		// home), while the other rings keep clear of that box and of the ring itself (it comes back there): the box is
		// wider than the ring (number plate), and in the modern layout it reaches the neighbours' spots, so keeping
		// clear of the ring alone let the check give them up (live geometry, 2026-12-12).
		Set<Orb> off = EnumSet.copyOf(givenBack);
		for (var it = singles.iterator(); it.hasNext();)
		{
			var single = it.next();
			Orb o = single.anchorOrb();
			if (faulted.contains(o) && off.contains(o)
				&& (drag == null || drag.overlay != single))
			{
				var at = single.getBounds();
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
			return false;
		if (!off.isEmpty())
			controls.addAll(n.homeBoxes(off));
		boolean barsNow = frameLook == OrbLook.BARS;
		// the last shown minimap is kept only while it is toggled in the same Bars layout: re-entering Bars with the map
		// hidden starts from that layout's own defaults
		if (!barsNow)
			shownMinimapCover = null;
		// bars keep off the visible minimap as well (read only in Bars: the rings' frames are unchanged); once it is
		// hidden only the default spots still do, a bar the player placed goes back to its own place
		var cover = barsNow && gameParts != null ? steadyMinimapCover(gameParts) : Collections.<Rectangle>emptyList();
		singleSettle.barsAvoid(cover, minimapCovers ? cover : Collections.emptyList());
		var panel = sidePanel();
		List<Rectangle> panelList = panel == null ? emptyList() : List.of(panel);
		singleSettle.autoAvoid(panelList);
		singleSettle.menu = menu(width, height);
		singleSettle.snapTo(panel == null ? panelList : List.of(panelFrame(panel)));
		updateSnapScale();
		if (!profileLoading())
			singleSettle.join(singles, this::footprint, width, height);
		boolean moved = singleSettle.settleFootprints(singles,
													  o -> n.buttonSizes(o, footprint(o).face(new Point()), exactButtons || drag != null && drag.dropped && drag.overlay.anchorOrb() == o), o -> (!barsNow || o.isMapControl()) && StateBuilder.maySecondLine(config, o) ? labelStrip(scaleOf(percent.applyAsInt(o))) : 0, this::footprint, width, height, shape, gap, n.mapObstacles(GameParts.Part.COMPASS, shown), controls, drag);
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
		singleSettle.snapping(config == null || config.snapWhenDragging());
		if (client == null || !client.isStretchedEnabled())
		{
			singleSettle.screenScale(1);
			return;
		}
		var shown = client.getStretchedDimensions();
		var real = client.getRealDimensions();
		if (shown == null || real == null || real.width <= 0 || shown.width <= 0 || real.height <= 0 || shown.height <= 0)
		{
			singleSettle.screenScale(1);
			return;
		}
		singleSettle.screenScale((double) shown.width / real.width, (double) shown.height / real.height);
	}

	private final OrbWatchdog watchdog = new OrbWatchdog();
	private final Set<String> doubtLogged = ConcurrentHashMap.newKeySet();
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
	private Collection<Rectangle> drawnNow()
	{
		return drawnOrbs(false);
	}

	private Collection<Rectangle> drawnStatusOrbs()
	{
		return drawnOrbs(true);
	}

	private Collection<Rectangle> drawnOrbs(boolean statusOnly)
	{
		var verified = appliedRings;
		if (verified.isEmpty())
			return emptyList();
		List<Rectangle> shown = new ArrayList<>(verified.size());
		for (Overlay overlay : overlayView)
		{
			var bounds = (OrbBounds) overlay;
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

	private Collection<Rectangle> tooltipObstacles()
	{
		List<Rectangle> occupied = new ArrayList<>(appliedRings.size());
		for (Overlay overlay : overlayView)
		{
			var bounds = (OrbBounds) overlay;
			for (Map.Entry<Orb, Rectangle> entry : bounds.lastBounds().entrySet())
			{
				Orb orb = entry.getKey();
				var disc = entry.getValue();
				if (bounds.drawnFrame(orb) == frameNo && disc.equals(appliedRings.get(orb)))
				{
					occupied.add(OrbTooltips.ringReach(disc));
					var label = bounds.labelBounds(orb, frameNo);
					if (label != null)
						occupied.add(label);
				}
			}
		}
		return occupied;
	}

	/** Fable review O3: the orb sizes of the widget pass under way (client thread); null outside a pass. */
	private int[] passSizes;

	private int[] orbSizesNow()
	{
		var sizes = new int[Orb.values().length];
		for (Orb o : Orb.values())
			sizes[o.ordinal()] = OrbSizes.percent(config, o);
		return sizes;
	}

	/** {@link OrbSizes#percent}, from the pass's single read when a widget pass is under way. */
	private int sizePercent(Orb o)
	{
		var sizes = passSizes;
		return sizes != null ? sizes[o.ordinal()] : OrbSizes.percent(config, o);
	}

	/** Changes when the rings, the window, a layout setting, the covered rings or the game's orb widgets change. */
	private int layoutSignature(NativeOrbs n, Map<Orb, Rectangle> planned, OrbShape shape)
	{
		int h = planned.hashCode();
		h = 31 * h + client.getCanvasWidth();
		h = 31 * h + client.getCanvasHeight();
		for (Orb o : Orb.values()) // the scale is part of each size
			h = 31 * h + sizePercent(o);
		h = 31 * h + config.gap();
		h = 31 * h + shape.ordinal();
		h = 31 * h + String.valueOf(config.arrangement()).hashCode();
		h = 31 * h + String.valueOf(config.order()).hashCode();
		h = 31 * h + (config.groupOrbs() ? 1 : 0);
		h = 31 * h + coveredNow.hashCode(); // an interface closing takes the game's boxes it brought home away again
		for (Orb o : Orb.values())
			h = 31 * h + String.valueOf(n.homeCentre(o)).hashCode();
		return h;
	}

	private boolean distrusts(NativeOrbs n, Orb o, Vitals v, boolean frame, String why)
	{
		if (why != null)
		{
			if (doubtLogged.add(o + why))
			{
				log.warn("The game's {} orb is not what All-in-One Orbs expects ({}); it is left alone", o, why);
				noteFallback(o.name(), "game orb not as expected (" + why + "), left alone");
			}
			return true;
		}
		if (v == null || !v.loggedIn)
			return false;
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
			noteFallback(o.name(), "number check failed (ours " + ours + ", game " + n.gameText(o) + "), game orb used");
		}
		return tripped;
	}

	private Set<GameParts.Part> hiddenParts(boolean orbsAway)
	{
		Set<GameParts.Part> s = EnumSet.noneOf(GameParts.Part.class);
		if (config.hideMinimap())
			s.add(GameParts.Part.MINIMAP);
		if (config.hideXpOrb())
			s.add(GameParts.Part.XP_ORB);
		if (config.hideWorldMap())
			s.add(GameParts.Part.WORLD_MAP);
		if (config.hideStore())
			s.add(GameParts.Part.STORE);
		if (config.hideActivityAdviser())
			s.add(GameParts.Part.ACTIVITY_ADVISER);
		if (config.hideWiki())
			s.add(GameParts.Part.WIKI);
		if (config.hideCompass())
			s.add(GameParts.Part.COMPASS);
		if (config.hideLogoutX())
			s.add(GameParts.Part.LOGOUT_X);
		if (orbsAway)
			s.add(GameParts.Part.ORB_BOXES);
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
				groupSpots.putAll(plannedFaces); // also a ring not drawn now (under an open bank)
				groupSpots.putAll(((OrbGroupOverlay) o).lastBounds());
			}
		}
		if (!appliedRings.isEmpty())
		{
			clearGuard();
			var nativeWidgets = nativeOrbs;
			if (nativeWidgets != null)
			{
				if (clientThread == null || client.isClientThread())
				{
					quietly(nativeWidgets::restoreAll);
				}
				else
				{
					clientThread.invokeLater(() ->
					{
						if (nativeOrbs == nativeWidgets && appliedRings.isEmpty())
							quietly(nativeWidgets::restoreAll);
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
		boolean grouped = config.groupOrbs();
		ringBlocked = EnumSet.noneOf(Orb.class);
		if (grouped)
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
			configureOrbOverlay(o);
		groupSeeds = pendingProfile.get() == null && !profileLoading() ? groupSpots : emptyMap();
		overlayView = unmodifiableList(new ArrayList<>(overlays));
		builtGrouped = grouped; // published with the overlay list it was built for
	}

	/** Owner 2026-12-13: the game's tooltip widgets next to the orbs (side panels, orbs, buffs); no orb draws over them. */
	private static final int[] TIPS = {Prayerbook.TOOLTIP, MagicSpellbook.TOOLTIP, Stats.TOOLTIP, Equipment.TOOLTIP,
									   CombatInterface.TOOLTIP, Emote.TOOLTIP, Orbs.TOOLTIP, OrbsNomap.TOOLTIP, BuffBar.TOOLTIP, StatBoostsHud.TOOLTIP,
									   SettingsSide.TOOLTIP, XpDrops.TOOLTIP};
	private long tipsFrame = -1;
	private Rectangle[] tips = {};
	private Rectangle[] gameTips()
	{
		if (tipsFrame != frameNo && client != null)
		{
			tipsFrame = frameNo;
			var open = new ArrayList<Rectangle>();
			for (int id : TIPS)
			{
				// an open tooltip is what is drawn in its layer; the layer itself can stay behind, empty and large
				var w = client.getWidget(id);
				var parts = w == null || w.isHidden() ? null : w.getDynamicChildren();
				Rectangle b = null;
				for (int i = 0; parts != null && i < parts.length; i++)
				{
					if (parts[i] != null && !parts[i].isHidden())
						b = b == null ? parts[i].getBounds() : b.union(parts[i].getBounds());
				}
				if (b != null && !b.isEmpty())
					open.add(b);
			}
			tips = open.toArray(new Rectangle[0]);
		}
		return tips;
	}

	/** The "Hover glow" setting, read on start and on its change (never per frame). */
	private volatile boolean hoverGlow = true;
	private void configureOrbOverlay(Overlay overlay)
	{
		var orb = (OrbBounds) overlay;
		orb.useFrames(() -> frameNo);
		orb.useLook(() -> frameLook);
		orb.useHover(new HoverSource() {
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
			public Rectangle[] keepOut()
			{
				return gameTips();
			}

			@Override
			public boolean marksLiveSpot(Orb o)
			{
				// tester 2026-12-12: the whole face is the game's button, so there is no smaller spot to show
				var n = nativeOrbs;
				return n == null || !n.coversWholeFace(o);
			}
		});
		orb.usePlacement(() -> vanillaFixed ? null : appliedRings);
		if (overlay.isMovable())
		{
			var position = trackCanvasPosition(overlay);
			if (overlay instanceof SingleOrbOverlay)
				position.legacyInset(((SingleOrbOverlay) overlay)::legacyInset);
			orb.useCanvasPlacement(position);
		}
		overlayManager.add(overlay);
	}

	/** A map widget can load or disappear independently of the status orbs. */
	private void syncMapSingles()
	{
		boolean changed = false;
		for (Orb orb : MAP_CONTROLS)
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
			overlayView = unmodifiableList(new ArrayList<>(overlays));
	}

	private CanvasPlacement trackCanvasPosition(Overlay overlay)
	{
		var position = new CanvasPlacement(configManager, overlay);
		canvasPositions.put(overlay.getName(), position);
		return position;
	}

	/** An orb or the group was dropped or reset: refusals at the old spot say nothing about the new one. */
	private volatile boolean playerMoved;
	private void overlayPositionChanged(String key)
	{
		int suffix = key.lastIndexOf('_');
		if (suffix > 0)
		{
			var field = key.substring(suffix + 1);
			var position = canvasPositions.get(key.substring(0, suffix));
			if (position != null && ("preferredLocation".equals(field) || "origin".equals(field) || "originX".equals(field) || "originY".equals(field)))
			{
				position.savedPositionChanged();
				playerMoved = true;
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
			return;
		var ring = groupSpots.get(((SingleOrbOverlay) o).anchorOrb());
		if (ring == null)
			return;
		var single = (SingleOrbOverlay) o;
		var face = single.footprintNow();
		o.setPreferredLocation(face.faceWidth == ring.width && face.faceHeight == ring.height
								   ? ring.getLocation()
								   : single.defaultLocation(new Point(
										 (int) round(ring.getCenterX()), (int) round(ring.getCenterY()))));
		quietly(() -> overlayManager.saveOverlay(o));
	}

	/** The minimap drag handle exists only while "Detached minimap" is on (otherwise nobody gets an Alt box on it). */
	/** RuneLite's config group (its own overlays' saved spots live there). */
	private String rlSetting(String key)
	{
		return configManager.getConfiguration(RUNELITE_GROUP, key);
	}
	static final String RUNELITE_GROUP = "runelite";

	/**
	 * Reads where the player moved RuneLite's own minimap (its movable minimap overlays): the block is left there
	 * while the option is off, and starts there when the option is switched on. Read at start and whenever RuneLite
	 * saves or resets those spots (no config reads per frame).
	 */
	private boolean readRuneLiteMinimapSpots()
	{
		var b = minimapBlock;
		if (b == null || configManager == null)
			return false;
		var classic = savedSpot(DetachedMinimap.CORE_OVERLAYS[1]);
		var modern = savedSpot(DetachedMinimap.CORE_OVERLAYS[0]);
		log.debug("RuneLite's own minimap spots: classic {}, modern {}", classic, modern);
		b.setRuneLiteSpots(classic, modern);
		Point offset = null;
		try
		{
			offset = configManager.getConfiguration(RUNELITE_GROUP, CORNER_KEY, Point.class);
		}
		catch (RuntimeException ex)
		{
			log.debug("Unreadable minimap corner", ex);
			return false;
		}
		if (offset == null && rlSetting(CORNER_KEY) != null)
			return false;
		cornerOffset = offset == null || (offset.x == 0 && offset.y == 0) ? null : offset;
		b.setCorner(cornerOffset);
		return true;
	}

	/**
	 * Review 2 (Plugin Hub: no changes to RuneLite's own overlays): RuneLite's movable minimap overlays stay. Unmoved,
	 * they leave the block alone; with a saved spot they place the same container every frame and win over "Detached
	 * minimap", so a chat note once per login (and after those spots change) says how to reset it.
	 */
	private void noteCoreMinimap()
	{
		if (!coreMinimapNoteDue || client == null || client.getGameState() != GameState.LOGGED_IN)
			return;
		coreMinimapNoteDue = false;
		try
		{
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", CORE_MINIMAP_NOTE, null);
		}
		catch (RuntimeException | LinkageError ex)
		{
			reportAlone(log, "the minimap note", ex);
		}
	}

	/** The player's own minimap spot (this plugin's Alt-drag), read at start, on a profile switch and on its change. */
	private void readMinimapSpot()
	{
		var b = minimapBlock;
		if (b == null || configManager == null)
			return;
		String stored;
		try
		{
			stored = configManager.getConfiguration(GROUP, MAP_KEY);
		}
		catch (RuntimeException e)
		{
			log.debug("Unreadable minimap spot", e);
			stored = null;
		}
		var spot = MinimapSpot.parse(stored);
		b.setSpot(spot);
	}

	private static final String MAP_KEY = MinimapSpot.KEY;
	private static final String CORNER_HANDLE = "CornerOverlay_CANVAS_TOP_RIGHT";
	private static final String CORNER_KEY = "snapcorner_CANVAS_TOP_RIGHT_location";
	private static final String CORNER_CHECKED = "minimapCornerChecked";
	private volatile Point cornerOffset;
	private volatile boolean cornerChecked;
	private volatile Dimension cornerCanvas;

	private void rescueCorner()
	{
		// Wait for consecutive in-game frames at the same logical (unstretched) size.
		var canvas = client.getRealDimensions();
		if (canvas == null || canvas.width < 765 || canvas.height < 503 || overlayManager == null)
		{
			cornerCanvas = null;
			return;
		}
		if (!canvas.equals(cornerCanvas))
		{
			cornerCanvas = new Dimension(canvas);
			return;
		}
		// marked first: a bad saved value or a failed overlay reload must not repeat on every frame
		cornerChecked = true;
		if (!readRuneLiteMinimapSpots())
			return;
		var offset = cornerOffset;
		String checked = configManager.getConfiguration(GROUP, CORNER_CHECKED);
		// "4": the stale-handle cleanup below already ran once for this profile; later manual moves are the player's
		if ("4".equals(checked))
			return;
		String handle = rlSetting(CORNER_HANDLE + "_preferredLocation");
		String origin = rlSetting(CORNER_HANDLE + "_origin");
		String x = rlSetting(CORNER_HANDLE + "_originX");
		String y = rlSetting(CORNER_HANDLE + "_originY");
		boolean manual = "MANUAL".equals(origin) && "RIGHT".equals(x) && "TOP".equals(y);
		if ("3".equals(checked))
		{
			configManager.setConfiguration(GROUP, CORNER_CHECKED, "4");
			if (offset == null && manual && handle != null && handle.matches("-[0-9]+:0") && !"-90:0".equals(handle))
				clearCornerHandle();
			return;
		}
		// The 90px handle stores its left edge. Either saved position can be stale.
		Point location = manual ? configManager.getConfiguration(RUNELITE_GROUP, CORNER_HANDLE + "_preferredLocation", Point.class) : null;
		int middle = -canvas.width / 2;
		// saved before the repair: a reload that throws is never tried again
		configManager.setConfiguration(GROUP, CORNER_CHECKED, "3");
		if ((offset != null && offset.x < middle) || (location != null && location.x < middle - 90))
		{
			resetCorner();
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "",
								  "All-in-One Orbs moved the minimap corner back. Alt+right-click on the minimap to reset it.", null);
		}
	}

	private void resetCorner()
	{
		if (overlayManager == null || configManager == null)
			return;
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
			configManager.setConfiguration(RUNELITE_GROUP, CORNER_KEY, "0:0");
			overlayManager.onProfileChanged(new ProfileChanged());
		}
		configManager.unsetConfiguration(RUNELITE_GROUP, CORNER_KEY);
		clearCornerHandle();
		readRuneLiteMinimapSpots();
		invalidateLayout();
	}

	private void clearCornerHandle()
	{
		for (String suffix : new String[]{"_preferredLocation", "_origin", "_originX", "_originY"})
		{
			configManager.unsetConfiguration(RUNELITE_GROUP, CORNER_HANDLE + suffix);
		}
	}

	private DetachedMinimap.SavedSpot savedSpot(String overlay)
	{
		Point saved;
		try
		{
			saved = configManager.getConfiguration(RUNELITE_GROUP, overlay + "_preferredLocation", Point.class);
		}
		catch (RuntimeException e)
		{
			log.debug("Unreadable spot for {}", overlay, e);
			return null;
		}
		// dropped into one of RuneLite's snap corners: no canvas spot of its own, but RuneLite places it every frame
		if (saved == null && rlSetting(overlay + "_preferredPosition") != null)
			return DetachedMinimap.SavedSpot.of(new Point(), "SNAPPED", "", "");
		return DetachedMinimap.SavedSpot.of(saved,
											rlSetting(overlay + "_origin"),
											rlSetting(overlay + "_originX"),
											rlSetting(overlay + "_originY"));
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged e)
	{
		var change = new Object();
		pendingProfile.set(change);
		singleDrag.cancel();
		invalidateLayout();
		hoverGlow = config == null || config.hoverGlow();
		shownMinimapCover = null;
		seeProfileStamp();
		migratePrayerTimeLine();
		migrateShowIcons();
		cornerCanvas = null;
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
			clientThread.invokeLater(() -> {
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
								quietly(() -> faceBoxOnce((SingleOrbOverlay) o));
							}
						}
					}
				}
			});
		}
	}

	private synchronized void syncMinimapHandle()
	{
		var h = minimapHandle;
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
				continue;
			// second review m5: shutDown and settings changes run on the EDT, where a surface still in use by this
			// frame must not be disposed; there the images are left to the garbage collector (a BufferedImage
			// Graphics2D holds no native resource), so only a client-thread removal releases them at once
			if (now)
				quietly(release);
		}
		overlays.clear();
		overlayView = emptyList();
	}

	/** Everything the default spot is computed from; compared field by field, no string building per frame. */
	static final class DefaultKey
	{
		private final Point home;
		private final int scale;
		private final int gap;
		private final String order;
		private final Object arrangement;
		private final int enabledBits;
		DefaultKey(Point home, int scale, int gap, String order, Object arrangement, int enabledBits)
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
				return false;
			var k = (DefaultKey) o;
			return scale == k.scale && gap == k.gap && enabledBits == k.enabledBits && Objects.equals(home, k.home) && Objects.equals(order, k.order) && Objects.equals(arrangement, k.arrangement);
		}

		@Override
		public int hashCode()
		{
			return Objects.hash(home, scale, gap, order, arrangement, enabledBits);
		}
	}

	DefaultKey defaultKey(Point home)
	{
		var base = keyBase();
		return new DefaultKey(home, base.scale, base.gap, base.order, base.arrangement, base.enabledBits);
	}

	/** Fable review O3: within a widget pass every never-dragged overlay shares the settings part of its key. */
	private DefaultKey keyBase()
	{
		var base = passKeyBase;
		if (base == null)
		{
			base = defaultKeyBase();
			if (passSizes != null)
				passKeyBase = base;
		}
		return base;
	}

	/** The settings part of the default-spot key of the widget pass under way; null outside a pass. */
	private DefaultKey passKeyBase;

	private DefaultKey defaultKeyBase()
	{
		int bits = (orbEnabled(HP) ? 1 : 0) | (orbEnabled(PRAYER) ? 2 : 0) | (orbEnabled(RUN) ? 4 : 0) | (orbEnabled(SPEC) ? 8 : 0);
		for (Orb orb : mapControls)
			bits |= 1 << orb.ordinal();
		int scale = config.scalePercent();
		for (Orb orb : Orb.values())
			scale = 31 * scale + sizePercent(orb);
		// a separate bar sits with its middle on the game's orb: its size moves its corner
		scale = 31 * scale + frameLook.ordinal();
		for (Orb orb : STATUS_ORBS)
		{
			if (frameLook == OrbLook.BARS)
				scale = 31 * (31 * scale + BarSizes.length(config, orb)) + BarSizes.width(config, orb);
		}
		return new DefaultKey(null, scale, config.gap(), config.order(), config.arrangement(), bits);
	}

	/**
	 * Group mode reads the enabled orbs every frame, so only a mode switch or single-orb changes need a rebuild. Takes no
	 * lock: a minimap reset gets here on the AWT thread with the drag's lock held, which every frame takes after ours.
	 */
	private boolean shouldRebuild(String key)
	{
		if (!started)
			return false;
		return "groupOrbs".equals(key) || (key.startsWith("orbEnabled_") && !"orbEnabled_COMPASS".equals(key) && !"orbEnabled_WORLD_MAP".equals(key) && !"orbEnabled_XP_ORB".equals(key) && !config.groupOrbs());
	}

	private boolean orbEnabled(Orb o)
	{
		return SuperOrbsConfig.enabled(config, o);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if (GROUP.equals(e.getGroup()) && "hoverGlow".equals(e.getKey()))
		{
			hoverGlow = !"false".equals(e.getNewValue());
		}
		if (GROUP.equals(e.getGroup()) && ("hideMinimap".equals(e.getKey()) || "hideWorldMap".equals(e.getKey()) || "minimapToggleMenu".equals(e.getKey())))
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
		if (!GROUP.equals(e.getGroup()))
			return;
		invalidateLayout();
		var key = e.getKey();
		if ("lowHpPercent".equals(key) || "lowHpNotify".equals(key))
			hpDirty = true;
		if ("lowRunAt".equals(key) || "lowRunNotify".equals(key))
			runDirty = true;
		// A redraw after a change of any setting can still own the native boxes at script post. Retry each frame for a
		// while (one frame is under a client tick, the game's script step, at high frame rates: live 2026-12-13, 237 fps),
		// even if two changes cancel out before hiddenParts is sampled. Not for the spots the plugin stores itself
		// (SuperOrbs...Anchor): a write of ours must never keep the retry going.
		if (key != null && !key.startsWith("SuperOrbs") && !CORNER_CHECKED.equals(key))
			settingChangeThrough = frameNo + RETRY_AFTER_FRAMES;
		if ("resetColours".equals(key) && Boolean.parseBoolean(e.getNewValue()))
		{
			resetColours();
			return;
		}
		if ("overheadIcons".equals(key))
			syncOverheads();
		if ("minimapToggleButton".equals(key))
			syncMinimapEye();
		if ("detachedMinimap".equals(key))
		{
			syncMinimapHandle();
			// switched off by the player on this build: kept off
			if ("false".equals(e.getNewValue()) && !profileLoading() && started)
				markMinimapOption();
		}
		if (MAP_KEY.equals(key))
			readMinimapSpot();
		if (started && ("reminderTint".equals(key) || "regenPotionBanner".equals(key)))
			syncScreenCuesSafely();
		if (started && ("prayerBar".equals(key) || "flickTrainer".equals(key)))
			flickToolsChanged();
		// also while a preset is being written: presets own the orbEnabled_* boxes
		if (shouldRebuild(key))
			registerOverlays();
		if (writingPreset || quickToggle || profileLoading())
			return;
		if ("preset".equals(key))
		{
			applyPreset(config.preset());
			return;
		}
		var active = config.preset();
		if (active == Preset.CUSTOM)
			return;
		var wanted = Preset.values(active).get(key);
		if (wanted != null && !wanted.equals(e.getNewValue()))
		{
			configManager.setConfiguration(GROUP, "preset", Preset.CUSTOM);
		}
	}

	/** From now on an "off" is the player's choice: migrateMinimapOption leaves a marked profile alone. */
	private void markMinimapOption()
	{
		if (configManager != null && configManager.getConfiguration(GROUP, MINIMAP_OPTION_MIGRATED) == null)
			configManager.setConfiguration(GROUP, MINIMAP_OPTION_MIGRATED, "1");
	}

	private synchronized void resetColours()
	{
		if (configManager == null)
			return;
		var group = GROUP;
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
			return;
		var group = GROUP;
		String old = configManager.getConfiguration(group, "secondLine");
		if (old == null)
			return;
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
			return;
		var group = GROUP;
		if (configManager.getConfiguration(group, MINIMAP_OPTION_MIGRATED) != null)
			return;
		boolean wasWritingPreset = writingPreset;
		writingPreset = true;
		try
		{
			String old = configManager.getConfiguration(group, "detachedMinimap");
			if (old == null || !"false".equalsIgnoreCase(old.trim()))
				return;
			var handle = "SuperOrbsMinimap";
			for (String field : new String[] {"_preferredLocation", "_preferredPosition", "_preferredSize", "_origin",
											  "_originX", "_originY"})
			{
				if (rlSetting(handle + field) != null)
				{
					configManager.unsetConfiguration(RUNELITE_GROUP, handle + field);
				}
			}
			for (String key : new String[] {handle + "CanvasAnchor", handle + "DragAnchor"})
			{
				if (configManager.getConfiguration(group, key) != null)
					configManager.unsetConfiguration(group, key);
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
			return;
		var group = GROUP;
		String old = configManager.getConfiguration(group, "showIcons");
		if (old == null)
			return;
		var t = old.trim();
		IconPlace place;
		if ("true".equalsIgnoreCase(t) || "false".equalsIgnoreCase(t))
		{
			place = IconPlace.fromOldTickBox(t);
		}
		else
		{
			try
			{
				place = IconPlace.valueOf(t);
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
			if (place != null && (now == null || IconPlace.OFF.name().equals(now.trim())))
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
		var p = configManager == null ? null : configManager.getProfile();
		return p == null ? null : p.getId();
	}

	private boolean profileLoading()
	{
		return configManager != null && !Objects.equals(seenProfile, profileId());
	}

	private void seeProfileStamp()
	{
		seenProfile = profileId();
	}

	private void applyPreset(Preset p)
	{
		var values = Preset.values(p);
		if (values.isEmpty())
			return;
		writingPreset = true;
		try
		{
			for (Map.Entry<String, String> en : values.entrySet())
			{
				configManager.setConfiguration(GROUP, en.getKey(), en.getValue());
			}
		}
		finally
		{
			writingPreset = false;
		}
	}

	// ---- Task 10: flick trainer, metronome, prayer bar (all off by default; each fails alone) ----

	/** Task 10: prayer clicks and combo of the flick trainer (fed by GameTick and MenuOptionClicked). */
	private final FlickTrainer flickTrainer = new FlickTrainer(flickClock,
															   () -> config.flickZoneStartMs(), () -> config.flickZoneEndMs(), () -> config.clickLatencyMs());
	/** Task 10: tick / tock sounds, armed on GameTick and played from ClientTick (no timer threads). */
	private final Metronome metronome = new Metronome();
	/** Task 10: "Prayer bar above player", registered only while ticked. */
	private PrayerBarOverlay prayerBar;
	/** Test seam: where the prayer bar goes for the player (the harness has no 3D scene to project). */
	private volatile Function<Player, net.runelite.api.Point> prayerBarAnchor =
		me -> PrayerBarOverlay.overHead(client, me);
	void usePrayerBarAnchor(Function<Player, net.runelite.api.Point> a)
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
			var b = prayerBar;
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
				flickTrainer.reset();
			boolean want = config.prayerBar() && client != null;
			if (want && prayerBar == null)
			{
				force("prayerBarSetup");
				prayerBar = new PrayerBarOverlay(client, me -> prayerBarAnchor.apply(me), clock, now -> {
					var sb = builder;
					return sb == null ? Double.NaN : sb.prayerBarSweep(now);
				}, now -> config.flickTrainer() ? flickTrainer.clickMarks() : null);
				overlayManager.add(prayerBar);
			}
			else if (!want && prayerBar != null)
			{
				var b = prayerBar;
				prayerBar = null;
				overlayManager.remove(b);
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			report(log, "the flick tools", ex);
		}
	}

	/** The prayers on now, one bit per prayer and the top bit for quick prayers (only on a tick or a prayer click). */
	private long activePrayerBits()
	{
		long bits = client.getVarbitValue(QUICKPRAYER_ACTIVE) == 1 ? 1L << 63 : 0;
		for (Prayer prayer : PRAYERS)
		{
			if (prayer.ordinal() < 63 && client.isPrayerActive(prayer))
				bits |= 1L << prayer.ordinal();
		}
		return bits;
	}

	/** GameTick: the trainer scores the tick that ended, the metronome arms its two sounds. */
	private void flickToolsTick()
	{
		try
		{
			force("flickTick");
			if (config.flickTrainer())
				flickTrainer.onTick(activePrayerBits());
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
			report(log, "the flick trainer tick", ex);
		}
	}

	/** ClientTick (every 20 ms, client thread): plays the sounds that are due; volume 0 plays nothing. */
	private void metronomePoll()
	{
		try
		{
			int due = metronome.poll(clock.getAsLong());
			if (due == 0 || client == null)
				return;
			force("metronome");
			if ((due & Metronome.TICK) != 0 && config.metronomeTick())
			{
				int vol = Metronome.volume(config.tickVolume());
				if (vol > 0)
					client.playSoundEffect(Metronome.TICK_SOUND, vol);
			}
			if ((due & Metronome.TOCK) != 0 && config.metronomeTock())
			{
				int vol = Metronome.volume(config.tockVolume());
				if (vol > 0)
					client.playSoundEffect(Metronome.TOCK_SOUND, vol);
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			report(log, "the metronome", ex);
		}
	}

	/**
	 * The flick trainer reads clicks on the quick-prayer orb and on the prayers in the prayer book (One Tick Flick's
	 * widget ids); it never consumes, changes or adds to a click. The only click consumed here is Astra review 2's:
	 * another interface's action hidden under a ring, from a fresh left press on it (see dropHiddenAction). It runs
	 * after the other plugins (priority -100), so a click one of them consumed is seen as consumed.
	 */
	@Subscribe(priority = -100)
	public void onMenuOptionClicked(MenuOptionClicked e)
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
			report(log, "the click check", ex);
		}
		trainerClick(e);
	}

	/**
	 * The flick trainer reads a prayer click after every other plugin has had its say (review 2, item 7): a click
	 * one of them, or our own check above, consumed never reached the game and never counts.
	 */
	private void trainerClick(MenuOptionClicked e)
	{
		try
		{
			if (!config.flickTrainer() || e.isConsumed())
				return;
			if (e.getMenuAction() != CC_OP && e.getMenuAction() != CC_OP_LOW_PRIORITY)
			{
				return;
			}
			int id = e.getParam1();
			boolean quick = OrbWidgets.isButton(PRAYER, id);
			if (quick || isPrayerBookPrayer(id))
			{
				force("trainerClick");
				var option = e.getMenuOption();
				boolean wasOn = option != null && option.regionMatches(true, 0, "Deactivate", 0, 10);
				// both quick-prayer buttons (with and without the minimap) are one target
				flickTrainer.onClick(clock.getAsLong(), quick ? -1 : id, wasOn, activePrayerBits());
			}
		}
		catch (RuntimeException | LinkageError ex)
		{
			report(log, "the flick trainer click", ex);
		}
	}

	static boolean isPrayerBookPrayer(int widgetId)
	{
		return widgetId >= Prayerbook.PRAYER1 && widgetId <= Prayerbook.PRAYER30;
	}
}
