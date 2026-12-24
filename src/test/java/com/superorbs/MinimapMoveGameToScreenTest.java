package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.overlay.OrbGroupOverlay;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;
import org.junit.Test;

/**
 * Moving the minimap, game to screen (owner 2026-12-13: "a lot of people have complained about issues with moving the
 * minimap"). Player Lubyx, Plugin Hub build, Resizable - Modern, default settings: "when I click on it [Alt on the
 * minimap] it automatically goes to the left side and I can't move it".
 *
 * <p>RuneLite is modelled from its own source (client 1.13.10, OverlayRenderer / WidgetOverlays / OverlayManager): each
 * frame our BeforeRender work runs, then the overlays render layer by layer; a movable overlay's preferred location is
 * turned into a canvas spot from its origins and clamped into its parent (the minimap container's parent for RuneLite's
 * own minimap overlay, the canvas for ours) with the size it had last frame; RuneLite's minimap overlay then forces the
 * container to that spot (or takes the container's bounds while it has none). An Alt-press goes first to our drag
 * listener (it sits first in RuneLite's mouse listeners), then to RuneLite, which picks the smallest overlay under the
 * mouse (the later one on a tie) and drags it only when it is movable; a drag clamps with that overlay's last size and
 * picks origins with RuneLite's 45 % / 55 % rule; the release saves the spot and posts a ConfigChanged.
 */
public class MinimapMoveGameToScreenTest
{
	@Test
	public void modernFixedModernReload() throws Exception { switchLayouts(false); }

	@Test
	public void modernFixedClassicModernReload() throws Exception { switchLayouts(true); }

	private void resizeEvent(boolean resized)
	{
		when(client.isResized()).thenReturn(resized);
		var event = new net.runelite.api.events.ResizeableChanged();
		event.setResized(resized);
		p.onResizeableChanged(event);
	}

	private void switchLayouts(boolean classic) throws Exception
	{
		start(true);
		frames();
		dragVisibleTo(100, 500);
		Point moved = minimapAt();
		Rectangle movedCompass = compass.w.getBounds();
		assertEquals(255, hpBox.opacity);
		resizeEvent(false);
		assertEquals(57, hpBox.width);
		p.onScriptPostFired(new net.runelite.api.events.ScriptPostFired(907));
		frame();
		var load = new net.runelite.api.events.WidgetLoaded();
		load.setGroupId(InterfaceID.ORBS);
		p.onWidgetLoaded(load);
		frames();
		assertEquals(0, hpBox.opacity);
		assertEquals(0, hpBox.children[0].getOpacity());
		assertEquals(30, hpBox.children[0].getWidth());
		assertEquals(new Rectangle(W - 211, 0, 211, 207), map.w.getBounds());
		assertEquals(new Rectangle(W - 160, 10, 152, 152), mask.w.getBounds());
		assertEquals(new Rectangle(W - 200, 5, 35, 35), compass.w.getBounds());
		resizeEvent(true);
		if (classic) layout(false);
		hpBox.width = hpBox.height = 32;
		p.onWidgetLoaded(load);
		for (int i = 0; i < 5; i++) frame();
		assertEquals(0, hpBox.opacity);
		assertEquals(211, map.width);
		hpBox.width = 57;
		hpBox.height = 34;
		frames();
		assertEquals(255, hpBox.opacity);
		assertEquals(moved, minimapAt());
		assertEquals(movedCompass, compass.w.getBounds());
		if (classic)
		{
			layout(true);
			p.onWidgetLoaded(load);
			frames();
			assertEquals(moved, minimapAt());
			assertEquals(movedCompass, compass.w.getBounds());
			assertEquals(255, hpBox.opacity);
		}
	}

	private void layout(boolean modern)
	{
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(modern ? 1 : 0);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.COMPASSCLICK)).thenReturn(modern ? compass.w : null);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.COMPASSCLICK)).thenReturn(modern ? null : compass.w);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(modern ? null : map.w);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP)).thenReturn(modern ? null : mask.w);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(modern ? map.w : null);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(modern ? mask.w : null);
	}

	@Test
	public void movedModernMapReleasesFixedFrameAndResumesAcrossClassic() throws Exception
	{
		start(true);
		Fake globe = new Fake(map, W - 40, 130, 24, 24);
		when(globe.w.getActions()).thenReturn(new String[]{"World Map"});
		when(client.getWidget(InterfaceID.Orbs.WORLDMAP)).thenReturn(globe.w);
		map.children = new Widget[]{mask.w, compass.w, hpBox.w, globe.w};
		frames();
		dragVisibleTo(300, 300);
		Point moved = minimapAt();
		when(cfg.hideWorldMap()).thenReturn(true);
		frames();
		assertTrue(globe.hidden);
		when(client.isResized()).thenReturn(false);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(null);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(null);
		when(client.getWidget(InterfaceID.Toplevel.MINIMAP)).thenReturn(mask.w);
		when(client.getWidget(InterfaceID.Toplevel.MAPCONTAINER)).thenReturn(map.w);
		frames();
		assertEquals(new Rectangle(W - 211, 0, 211, 207), map.w.getBounds());
		assertEquals(new Rectangle(W - 40, 130, 24, 24), globe.w.getBounds());
		assertFalse(globe.hidden);
		assertEquals(0, hpBox.opacity);
		assertFalse(hpBox.hidden);
		when(client.getWidget(InterfaceID.Toplevel.MINIMAP)).thenReturn(null);
		when(client.getWidget(InterfaceID.Toplevel.MAPCONTAINER)).thenReturn(null);
		when(client.isResized()).thenReturn(true);
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(0);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(map.w);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP)).thenReturn(mask.w);
		frames();
		assertEquals(moved, minimapAt());
		assertTrue(globe.hidden);
		when(cfg.hideWorldMap()).thenReturn(false);
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(null);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP)).thenReturn(null);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(map.w);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(mask.w);
		frames();
		assertEquals(moved, minimapAt());
		assertFalse(globe.hidden);
	}

	/** the canvas (RuneLite's real dimensions) */
	private int W = 1000;
	private int H = 800;
	/** RuneLite's Stretched Mode: the window's size, null = off */
	private Dimension stretched;

	private Client client;
	private SuperOrbsConfig cfg;
	private ConfigManager cm;
	/** the profile: group.key -> value */
	private final Map<String, String> store = new HashMap<>();
	private Fake root;
	private Fake map;
	private Fake mask;
	private Fake compass;
	private Fake hpBox;
	private SuperOrbsPlugin p;
	private final List<Overlay> managed = new ArrayList<>();
	private CoreMinimap core;
	private boolean modern;
	/** null = the plugin's own default */
	private Boolean detached;
	private Point mouse = new Point(-1, -1);
	private Overlay hovered;
	private Overlay dragging;
	private Point dragOffset;
	private final List<String> chat = new ArrayList<>();
	/** RuneLite's origins of each overlay (package-private in RuneLite): {x, y} of LEFT / CENTER / RIGHT, TOP / ... */
	private final Map<Overlay, String[]> origins = new java.util.IdentityHashMap<>();

	private String[] origin(Overlay o)
	{
		return origins.getOrDefault(o, new String[] {"LEFT", "TOP"});
	}

	/** RuneLite's WidgetOverlay for the resizable minimap container (WidgetOverlays.WidgetOverlay). */
	private final class CoreMinimap extends Overlay
	{
		private final String name;
		private boolean revalidate;

		CoreMinimap(String name)
		{
			this.name = name;
			setPosition(OverlayPosition.CANVAS_TOP_RIGHT);
			setLayer(OverlayLayer.UNDER_WIDGETS);
			setMovable(true);
			setSnappable(true);
		}

		@Override
		public String getName()
		{
			return name;
		}

		@Override
		public Rectangle getParentBounds()
		{
			return map.w.isHidden() ? new Rectangle() : root.w.getBounds();
		}

		@Override
		public void revalidate()
		{
			revalidate = true;
		}

		@Override
		public Dimension render(Graphics2D graphics)
		{
			if (map.w.isHidden())
			{
				return null;
			}
			Rectangle parent = root.w.getBounds();
			Rectangle bounds = getBounds();
			if (getPreferredLocation() != null || getPreferredPosition() != null || !corner.equals(new Point()))
			{
				map.w.setForcedPosition(bounds.x - parent.x, bounds.y - parent.y);
			}
			else
			{
				if (revalidate)
				{
					revalidate = false;
					map.w.setForcedPosition(-1, -1);
				}
				bounds.setBounds(map.w.getBounds());
			}
			return new Dimension(map.w.getWidth(), map.w.getHeight());
		}
	}

	private static void set(Object o, String name, Object v) throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, v);
	}

	private String get(String group, String key)
	{
		return store.get(group + "." + key);
	}

	private void fire(String group, String key)
	{
		ConfigChanged e = new ConfigChanged();
		e.setGroup(group);
		e.setKey(key);
		e.setNewValue(get(group, key));
		p.onConfigChanged(e);
	}

	private void put(String group, String key, String value)
	{
		if (value == null)
		{
			store.remove(group + "." + key);
		}
		else
		{
			store.put(group + "." + key, value);
		}
		if (p != null)
		{
			fire(group, key);
		}
	}

	private static Point parsePoint(String s)
	{
		if (s == null)
		{
			return null;
		}
		String[] f = s.split(":");
		return new Point(Integer.parseInt(f[0]), Integer.parseInt(f[1]));
	}

	/** The plugin started with this layout and these saved keys (a restart). */
	@SuppressWarnings("unchecked")
	private void start(boolean modernLayout) throws Exception
	{
		modern = modernLayout;
		cfg = mock(SuperOrbsConfig.class, org.mockito.Mockito.CALLS_REAL_METHODS);
		when(cfg.groupOrbs()).thenReturn(true);
		when(cfg.scalePercent()).thenReturn(100);
		when(cfg.gap()).thenReturn(8);
		when(cfg.orbEnabled_HP()).thenReturn(true);
		when(cfg.order()).thenReturn("HP,PRAYER,RUN,SPEC");
		// the option as RuneLite reads it: a test's override, else the profile (RuneLite writes the default, on, when
		// nothing is stored: ConfigManager.setDefaultConfiguration)
		if (get(SuperOrbsConfig.GROUP, "detachedMinimap") == null)
		{
			store.put(SuperOrbsConfig.GROUP + ".detachedMinimap", "true");
		}
		when(cfg.detachedMinimap()).thenAnswer(i -> detached != null ? detached
			: !"false".equals(get(SuperOrbsConfig.GROUP, "detachedMinimap")));
		client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getCanvasWidth()).thenAnswer(i -> W);
		when(client.getCanvasHeight()).thenAnswer(i -> H);
		when(client.getRealDimensions()).thenAnswer(i -> new Dimension(W, H));
		when(client.isStretchedEnabled()).thenAnswer(i -> stretched != null);
		when(client.getStretchedDimensions()).thenAnswer(i -> stretched);
		when(client.isResized()).thenReturn(true);
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(modern ? 1 : 0);
		root = new Fake(null, 0, 0, W, H);
		map = new Fake(root, W - 211, 0, 211, 207);
		mask = new Fake(map, W - 160, 10, 152, 152);
		compass = new Fake(map, W - 200, 5, 35, 35);
		hpBox = new Fake(map, W - 200, 40, 57, 34);
		Fake hpButton = new Fake(hpBox, W - 198, 42, 30, 30);
		hpBox.children = new Widget[] {hpButton.w};
		root.children = new Widget[] {map.w};
		map.children = new Widget[] {mask.w, compass.w, hpBox.w};
		when(client.getWidget(InterfaceID.Orbs.HEALTHBUTTON)).thenReturn(hpButton.w);
		when(client.getWidget(InterfaceID.Orbs.ORB_HEALTH)).thenReturn(hpBox.w);
		if (modern)
		{
			when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(map.w);
			when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(mask.w);
			when(client.getWidget(InterfaceID.ToplevelPreEoc.COMPASSCLICK)).thenReturn(compass.w);
		}
		else
		{
			when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(map.w);
			when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP)).thenReturn(mask.w);
			when(client.getWidget(InterfaceID.ToplevelOsrsStretch.COMPASSCLICK)).thenReturn(compass.w);
		}
		org.mockito.Mockito.doAnswer(i ->
		{
			chat.add(i.getArgument(2));
			return null;
		}).when(client).addChatMessage(any(), anyString(), anyString(), any());
		cm = mock(ConfigManager.class);
		when(cm.getConfiguration(anyString(), anyString())).thenAnswer(i -> get(i.getArgument(0), i.getArgument(1)));
		when(cm.getConfiguration(anyString(), anyString(), eq(Point.class)))
			.thenAnswer(i -> parsePoint(get(i.getArgument(0), i.getArgument(1))));
		org.mockito.Mockito.doAnswer(i ->
		{
			put(i.getArgument(0), i.getArgument(1), String.valueOf((Object) i.getArgument(2)));
			return null;
		}).when(cm).setConfiguration(anyString(), anyString(), any(Object.class));
		org.mockito.Mockito.doAnswer(i ->
		{
			put(i.getArgument(0), i.getArgument(1), i.getArgument(2));
			return null;
		}).when(cm).setConfiguration(anyString(), anyString(), anyString());
		org.mockito.Mockito.doAnswer(i ->
		{
			put(i.getArgument(0), i.getArgument(1), null);
			return null;
		}).when(cm).unsetConfiguration(anyString(), anyString());
		OverlayManager om = mock(OverlayManager.class);
		managed.clear();
		core = new CoreMinimap(modern ? "RESIZABLE_MINIMAP_WIDGET" : "RESIZABLE_MINIMAP_STONES_WIDGET");
		load(core);
		managed.add(core);
		when(om.removeIf(any(Predicate.class))).thenAnswer(i -> managed.removeIf(i.getArgument(0)));
		when(om.add(any(Overlay.class))).thenAnswer(i ->
		{
			Overlay o = i.getArgument(0);
			load(o);
			return managed.add(o);
		});
		when(om.remove(any(Overlay.class))).thenAnswer(i -> managed.remove((Overlay) i.getArgument(0)));
		when(om.anyMatch(any(Predicate.class))).thenAnswer(i ->
		{
			Predicate<Overlay> f = i.getArgument(0);
			return new ArrayList<>(managed).stream().anyMatch(f);
		});
		org.mockito.Mockito.doAnswer(i ->
		{
			Overlay o = i.getArgument(0);
			if ("CornerOverlay_CANVAS_TOP_RIGHT".equals(o.getName()))
			{
				corner = new Point();
			}
			o.setPreferredLocation(null);
			o.setPreferredPosition(null);
			o.setPreferredSize(null);
			origins.remove(o);
			save(o);
			managed.forEach(Overlay::revalidate);
			return null;
		}).when(om).resetOverlay(any(Overlay.class));
		org.mockito.Mockito.doAnswer(i ->
		{
			save(i.getArgument(0));
			return null;
		}).when(om).saveOverlay(any(Overlay.class));
		loadCorner();
		org.mockito.Mockito.doAnswer(i ->
		{
			loadCorner();
			managed.forEach(Overlay::revalidate);
			return null;
		}).when(om).onProfileChanged(any(ProfileChanged.class));
		p = new SuperOrbsPlugin();
		set(p, "config", cfg);
		set(p, "overlayManager", om);
		set(p, "configManager", cm);
		set(p, "client", client);
		ClientThread ct = mock(ClientThread.class);
		org.mockito.Mockito.doAnswer(i ->
		{
			((Runnable) i.getArgument(0)).run();
			return null;
		}).when(ct).invokeLater(any(Runnable.class));
		set(p, "clientThread", ct);
		Injected.rest(p).startUp();
		// the rings sit away from the minimap (Lubyx: the orb row above the inventory), so the orb code grows the
		// minimap container (an ancestor of the game's orb boxes) to the whole canvas
		OrbGroupOverlay rings = rings();
		rings.setPreferredLocation(new Point(300, 400));
		rings.setBounds(new Rectangle(300, 400, 0, 0));
		set(p, "stateSource", (com.superorbs.overlay.OrbStateSource) (orb, time) -> orb == Orb.HP
			? java.util.Optional.of(com.superorbs.render.OrbState.builder().orb(orb).text("1").build())
			: java.util.Optional.empty());
	}

	/** OverlayManager.loadOverlay for a movable overlay: its saved spot and origins. */
	private void load(Overlay o)
	{
		Point at = parsePoint(get("runelite", o.getName() + "_preferredLocation"));
		String origin = get("runelite", o.getName() + "_origin");
		String ox = get("runelite", o.getName() + "_originX");
		String oy = get("runelite", o.getName() + "_originY");
		if (at != null && origin != null && ox != null && oy != null)
		{
			origins.put(o, new String[] {ox, oy});
		}
		if (o.isMovable())
		{
			o.setPreferredLocation(at);
		}
	}

	/** OverlayManager.saveOverlay: location and origins (unset when null), each a ConfigChanged. */
	private void save(Overlay o)
	{
		String n = o.getName();
		Point at = o.getPreferredLocation();
		put("runelite", n + "_preferredLocation", at == null ? null : at.x + ":" + at.y);
		put("runelite", n + "_origin", at == null ? null : "AUTO");
		put("runelite", n + "_originX", at == null ? null : origin(o)[0]);
		put("runelite", n + "_originY", at == null ? null : origin(o)[1]);
	}

	private OrbGroupOverlay rings()
	{
		for (Overlay o : managed)
		{
			if (o instanceof OrbGroupOverlay)
			{
				return (OrbGroupOverlay) o;
			}
		}
		throw new AssertionError("no rings");
	}

	/** OverlayManager.computeAbsolutePosition for the window origins. */
	private Point absolute(Overlay o)
	{
		Point pref = o.getPreferredLocation();
		String[] or = origin(o);
		int x = "RIGHT".equals(or[0]) ? W + pref.x : "CENTER".equals(or[0]) ? W / 2 + pref.x : pref.x;
		int y = "BOTTOM".equals(or[1]) ? H + pref.y : "CENTER".equals(or[1]) ? H / 2 + pref.y : pref.y;
		return new Point(x, y);
	}

	/** OverlayRenderer.clampOverlayLocation. */
	private Point clamp(Point at, Dimension size, Rectangle parent)
	{
		Rectangle pb = parent == null || parent.isEmpty() ? new Rectangle(0, 0, W, H) : parent;
		return new Point(Math.max(pb.x, Math.min(at.x, Math.max(pb.x, pb.x + pb.width - size.width))),
			Math.max(pb.y, Math.min(at.y, Math.max(pb.y, pb.y + pb.height - size.height))));
	}

	/** One client frame: our BeforeRender work, then every overlay renders, layer by layer (hover picked as RuneLite does). */
	private void frame()
	{
		p.onBeforeRender(new net.runelite.api.events.BeforeRender());
		hovered = null;
		Graphics2D g = new java.awt.image.BufferedImage(W, H, java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			for (OverlayLayer layer : new OverlayLayer[] {OverlayLayer.UNDER_WIDGETS, OverlayLayer.ABOVE_WIDGETS,
				OverlayLayer.ALWAYS_ON_TOP})
			{
				for (Overlay o : new ArrayList<>(managed))
				{
					if (o.getLayer() != layer || (o != core && !(o instanceof com.superorbs.overlay.MinimapEyeOverlay) && !(o instanceof com.superorbs.overlay.MinimapBlockOverlay)
						&& !o.getName().startsWith("CornerOverlay_") && !"SuperOrbsCoreMinimapShield".equals(o.getName()) && !o.getName().startsWith("FOREIGN")))
					{
						continue;
					}
					Rectangle b = o.getBounds();
					Point at = o.getPreferredLocation() != null ? absolute(o) : new Point(b.x, b.y);
					if (o == core && o.getPreferredLocation() == null && !corner.equals(new Point()))
					{
						at = new Point(W + corner.x - b.width, corner.y);
					}
					at = clamp(at, b.getSize(), o.getParentBounds());
					b.setLocation(at);
					Dimension d = o.render(g);
					b.setSize(d == null ? new Dimension() : d);
					if (!b.isEmpty() && b.contains(mouse)
						&& (hovered == null || (long) b.width * b.height <= (long) hovered.getBounds().width * hovered.getBounds().height))
					{
						hovered = o;
					}
				}
			}
			for (Overlay o : new ArrayList<>(managed))
			{
				if (o instanceof OrbGroupOverlay)
				{
					Graphics2D rg = (Graphics2D) g.create();
					rg.translate(300, 400);
					o.getBounds().setLocation(300, 400);
					o.render(rg);
					rg.dispose();
				}
			}
		}
		finally
		{
			g.dispose();
		}
	}

	private void frames()
	{
		for (int i = 0; i < 4; i++)
		{
			frame();
		}
	}

	private MouseEvent event(int id, Point at, int button)
	{
		int mask = button == MouseEvent.BUTTON3 ? MouseEvent.BUTTON3_DOWN_MASK : MouseEvent.BUTTON1_DOWN_MASK;
		// our listener sits ahead of Stretched Mode's translator: it gets the window's pixels
		int x = stretched == null ? at.x : (int) Math.round(at.x * stretched.width / (double) W);
		int y = stretched == null ? at.y : (int) Math.round(at.y * stretched.height / (double) H);
		return new MouseEvent(new java.awt.Canvas(), id, 0, (id == MouseEvent.MOUSE_RELEASED ? 0 : mask)
			| MouseEvent.ALT_DOWN_MASK, x, y, 1, false, button);
	}

	/** Alt + press: our listener first, then RuneLite's overlay handling. */
	private void altPress(Point at, int button)
	{
		mouse = new Point(at);
		frame();
		p.singleDrag().hotkey().hotkeyPressed();
		MouseEvent e = event(MouseEvent.MOUSE_PRESSED, at, button);
		p.singleDrag().mousePressed(e);
		if (e.isConsumed() || hovered == null || !hovered.isMovable())
		{
			return;
		}
		if (button == MouseEvent.BUTTON3)
		{
			if (hovered.isResettable())
			{
				p.overlayManager.resetOverlay(hovered);
			}
			return;
		}
		dragging = hovered;
		dragOffset = new Point(at.x - hovered.getBounds().x, at.y - hovered.getBounds().y);
	}

	private void dragTo(Point at)
	{
		mouse = new Point(at);
		MouseEvent e = event(MouseEvent.MOUSE_DRAGGED, at, MouseEvent.BUTTON1);
		p.singleDrag().mouseDragged(e);
		if (!e.isConsumed() && dragging != null)
		{
			Rectangle b = dragging.getBounds();
			Point loc = clamp(new Point(at.x - dragOffset.x, at.y - dragOffset.y), b.getSize(), dragging.getParentBounds());
			// OverlayManager.computeOverlayOrigins (AUTO) and computeOriginPosition
			String ox = loc.x + b.width / 2 > W * .55f ? "RIGHT" : loc.x + b.width / 2 >= W * .45f ? "CENTER" : "LEFT";
			String oy = loc.y + b.height / 2 > H * .55f ? "BOTTOM" : loc.y + b.height / 2 > H * .45f ? "CENTER" : "TOP";
			origins.put(dragging, new String[] {ox, oy});
			dragging.setPreferredPosition(null);
			dragging.setPreferredLocation(new Point("RIGHT".equals(ox) ? loc.x - W : "CENTER".equals(ox) ? loc.x - W / 2 : loc.x,
				"BOTTOM".equals(oy) ? loc.y - H : "CENTER".equals(oy) ? loc.y - H / 2 : loc.y));
		}
		frame();
	}

	private void release(Point at)
	{
		mouse = new Point(at);
		MouseEvent e = event(MouseEvent.MOUSE_RELEASED, at, MouseEvent.BUTTON1);
		p.singleDrag().mouseReleased(e);
		if (!e.isConsumed() && dragging != null)
		{
			save(dragging);
		}
		dragging = null;
		p.singleDrag().hotkey().hotkeyReleased();
		frames();
	}

	/** Alt-drag from one canvas point to another in a few steps. */
	private void altDrag(Point from, Point to)
	{
		altPress(from, MouseEvent.BUTTON1);
		for (int i = 1; i <= 4; i++)
		{
			dragTo(new Point(from.x + (to.x - from.x) * i / 4, from.y + (to.y - from.y) * i / 4));
		}
		release(to);
	}

	/** The window is resized: the game lays its minimap container out at the new right edge (unless it is forced). */
	private void resize(int w, int h)
	{
		boolean home = map.relX == map.homeRelX && map.relY == map.homeRelY;
		W = w;
		H = h;
		root.width = w;
		root.height = h;
		map.homeRelX = w - 211;
		if (home)
		{
			map.relX = map.homeRelX;
		}
		frames();
	}

	/** RuneLite restarted (or the plugin switched off and on): the profile's keys are read again. */
	private void restart() throws Exception
	{
		p.shutDown();
		start(modern);
		frames();
	}

	private Point minimapAt()
	{
		return new Point(mask.canvasX(), mask.canvasY());
	}

	private Point minimapCentre()
	{
		return new Point(mask.canvasX() + 76, mask.canvasY() + 76);
	}

	/**
	 * Lubyx's report, default settings, both resizable layouts: an Alt-click on the minimap leaves it where it is, an
	 * Alt-drag puts it where it is dropped, and it can be dragged again (the Hub build sent it to the top-left corner,
	 * for good: RuneLite dragged its own minimap overlay, which we had grown to the whole canvas).
	 */
	@Test
	public void lubyxDefaultSettingsAltClickAndDragTheMinimap() throws Exception
	{
		for (boolean layout : new boolean[] {true, false})
		{
			store.clear();
			start(layout);
			frames();
			String l = layout ? "modern: " : "classic: ";
			assertTrue(l + "the orb code grew the minimap container (the bug's precondition) " + map.width, map.width > 211);
			Point home = minimapAt();
			assertEquals(l + "the game's place", new Point(840, 10), home);
			// Alt-click (press and release without moving)
			altPress(minimapCentre(), MouseEvent.BUTTON1);
			release(mouse);
			assertEquals(l + "an Alt-click leaves the minimap where it is", home, minimapAt());
			assertNull(l + "nothing of RuneLite's own minimap saved", get("runelite", core.getName() + "_preferredLocation"));
			// Alt-drag 300 px left and 250 down
			altDrag(minimapCentre(), new Point(minimapCentre().x - 300, minimapCentre().y + 250));
			assertEquals(l + "dropped where it was dragged", new Point(540, 260), minimapAt());
			// and again: never stuck
			altDrag(minimapCentre(), new Point(minimapCentre().x - 200, minimapCentre().y + 100));
			assertEquals(l + "moved again", new Point(340, 360), minimapAt());
			assertNull(l + "RuneLite's own minimap overlay was never dragged",
				get("runelite", core.getName() + "_preferredLocation"));
			p.shutDown();
			assertEquals(l + "plugin off: the game's own minimap", new Point(840, 10), minimapAt());
		}
	}

	/** States saved before this change, as {name, keys...}: key=value pairs in the profile. */
	static final String[][] LEGACY = {
		{"handle RIGHT/TOP -372:154 (owner)", "runelite.SuperOrbsMinimap_preferredLocation=-372:154",
			"runelite.SuperOrbsMinimap_origin=AUTO", "runelite.SuperOrbsMinimap_originX=RIGHT", "runelite.SuperOrbsMinimap_originY=TOP"},
		{"handle LEFT/TOP 100:300", "runelite.SuperOrbsMinimap_preferredLocation=100:300",
			"runelite.SuperOrbsMinimap_origin=AUTO", "runelite.SuperOrbsMinimap_originX=LEFT", "runelite.SuperOrbsMinimap_originY=TOP"},
		{"handle CENTER/BOTTOM -100:-300", "runelite.SuperOrbsMinimap_preferredLocation=-100:-300",
			"runelite.SuperOrbsMinimap_origin=AUTO", "runelite.SuperOrbsMinimap_originX=CENTER", "runelite.SuperOrbsMinimap_originY=BOTTOM"},
		{"handle + anchor", "runelite.SuperOrbsMinimap_preferredLocation=-372:154",
			"runelite.SuperOrbsMinimap_origin=AUTO", "runelite.SuperOrbsMinimap_originX=RIGHT", "runelite.SuperOrbsMinimap_originY=TOP",
			"superorbs.SuperOrbsMinimapCanvasAnchor=-372,154,AUTO,RIGHT,TOP/END,START,-372,154"},
		{"core RIGHT/TOP -358:146", "runelite.CORE_preferredLocation=-358:146", "runelite.CORE_origin=AUTO",
			"runelite.CORE_originX=RIGHT", "runelite.CORE_originY=TOP"},
		{"core from the Hub bug -1000:-800 RIGHT/BOTTOM", "runelite.CORE_preferredLocation=-1000:-800", "runelite.CORE_origin=AUTO",
			"runelite.CORE_originX=RIGHT", "runelite.CORE_originY=BOTTOM"},
		{"core CENTER/CENTER -549:-339 + handle (owner file)", "runelite.CORE_preferredLocation=-549:-339",
			"runelite.CORE_origin=AUTO", "runelite.CORE_originX=CENTER", "runelite.CORE_originY=CENTER",
			"runelite.SuperOrbsMinimap_preferredLocation=-372:154", "runelite.SuperOrbsMinimap_origin=AUTO",
			"runelite.SuperOrbsMinimap_originX=RIGHT", "runelite.SuperOrbsMinimap_originY=TOP"},
	};

	private void loadLegacy(String[] state, boolean modernLayout)
	{
		store.clear();
		String coreName = modernLayout ? "RESIZABLE_MINIMAP_WIDGET" : "RESIZABLE_MINIMAP_STONES_WIDGET";
		for (int i = 1; i < state.length; i++)
		{
			String[] kv = state[i].split("=", 2);
			store.put(kv[0].replace("CORE", coreName), kv[1]);
		}
	}

	/**
	 * Recorded on 51a649a (before this change) with this same harness: where the round minimap is drawn for each saved
	 * state, option on / off, both layouts, at 1000x800, then 1200x900, then 800x600. Players whose minimap was already
	 * placed must see it at the same pixels after the update.
	 */
	static final String[] BEFORE = {
		"handle RIGHT/TOP -372:154 (owner) | on true | modern | 679,164 879,164 479,164",
		"handle RIGHT/TOP -372:154 (owner) | on true | classic | 679,164 879,164 479,164",
		"handle RIGHT/TOP -372:154 (owner) | on false | modern | 840,10 1040,10 640,10",
		"handle RIGHT/TOP -372:154 (owner) | on false | classic | 840,10 1040,10 640,10",
		"handle LEFT/TOP 100:300 | on true | modern | 151,310 151,310 151,310",
		"handle LEFT/TOP 100:300 | on true | classic | 151,310 151,310 151,310",
		"handle LEFT/TOP 100:300 | on false | modern | 840,10 1040,10 640,10",
		"handle LEFT/TOP 100:300 | on false | classic | 840,10 1040,10 640,10",
		"handle CENTER/BOTTOM -100:-300 | on true | modern | 451,510 551,610 351,310",
		"handle CENTER/BOTTOM -100:-300 | on true | classic | 451,510 551,610 351,310",
		"handle CENTER/BOTTOM -100:-300 | on false | modern | 840,10 1040,10 640,10",
		"handle CENTER/BOTTOM -100:-300 | on false | classic | 840,10 1040,10 640,10",
		"handle + anchor | on true | modern | 679,164 879,164 479,164",
		"handle + anchor | on true | classic | 679,164 879,164 479,164",
		"handle + anchor | on false | modern | 840,10 1040,10 640,10",
		"handle + anchor | on false | classic | 840,10 1040,10 640,10",
		"core RIGHT/TOP -358:146 | on true | modern | 693,156 893,156 493,156",
		"core RIGHT/TOP -358:146 | on true | classic | 693,156 893,156 493,156",
		"core RIGHT/TOP -358:146 | on false | modern | 693,156 893,156 493,156",
		"core RIGHT/TOP -358:146 | on false | classic | 693,156 893,156 493,156",
		"core from the Hub bug -1000:-800 RIGHT/BOTTOM | on true | modern | 51,10 251,110 51,10",
		"core from the Hub bug -1000:-800 RIGHT/BOTTOM | on true | classic | 51,10 251,110 51,10",
		"core from the Hub bug -1000:-800 RIGHT/BOTTOM | on false | modern | 51,10 251,110 51,10",
		"core from the Hub bug -1000:-800 RIGHT/BOTTOM | on false | classic | 51,10 251,110 51,10",
		"core CENTER/CENTER -549:-339 + handle (owner file) | on true | modern | 51,71 102,121 51,10",
		"core CENTER/CENTER -549:-339 + handle (owner file) | on true | classic | 51,71 102,121 51,10",
		"core CENTER/CENTER -549:-339 + handle (owner file) | on false | modern | 51,71 102,121 51,10",
		"core CENTER/CENTER -549:-339 + handle (owner file) | on false | classic | 51,71 102,121 51,10",
	};

	@Test
	public void everySpotSavedBeforeTheUpdateIsDrawnAtTheSamePixels() throws Exception
	{
		List<String> now = new ArrayList<>();
		for (String[] state : LEGACY)
		{
			for (boolean on : new boolean[] {true, false})
			{
				for (boolean layout : new boolean[] {true, false})
				{
					W = 1000;
					H = 800;
					loadLegacy(state, layout);
					// the option as an older build left it in the profile (RuneLite wrote its default, off)
					store.put(SuperOrbsConfig.GROUP + ".detachedMinimap", String.valueOf(on));
					start(layout);
					frames();
					Point a = minimapAt();
					resize(1200, 900);
					Point b = minimapAt();
					resize(800, 600);
					Point c = minimapAt();
					now.add(state[0] + " | on " + on + " | " + (layout ? "modern" : "classic") + " | "
						+ a.x + "," + a.y + " " + b.x + "," + b.y + " " + c.x + "," + c.y);
					p.shutDown();
				}
			}
		}
		assertEquals(java.util.Arrays.asList(BEFORE), now);
	}

	@SuppressWarnings("unchecked")
	private Map<Orb, Rectangle> faces() throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField("appliedRings");
		f.setAccessible(true);
		return (Map<Orb, Rectangle>) f.get(p);
	}

	/** The visible block: compass and round map (the parts this harness has). */
	private Rectangle visible()
	{
		Rectangle r = mask.w.getBounds();
		r.add(compass.w.getBounds());
		return r;
	}

	/** Alt-drag so that the visible block's top-left lands at this canvas point. */
	private void dragVisibleTo(int x, int y)
	{
		Rectangle v = visible();
		Point from = minimapCentre();
		altDrag(from, new Point(from.x + x - v.x, from.y + y - v.y));
	}

	private String ourSpot()
	{
		return get(SuperOrbsConfig.GROUP, com.superorbs.layout.MinimapSpot.KEY);
	}

	@Test
	public void rightPressPersistsBeforeAnotherFrameAndSurvivesReload() throws Exception
	{
		put(SuperOrbsConfig.GROUP, com.superorbs.layout.MinimapSpot.KEY, "CENTRE,CENTRE,-46,-29");
		start(true);
		frames();
		assertFalse(new Point(840, 10).equals(minimapAt()));
		// Old profile entries can outlive the overlay state loaded at startup.
		String handleKey = "SuperOrbsMinimap_preferredLocation";
		String widgetKey = core.getName() + "_preferredLocation";
		store.put("runelite." + handleKey, "120:230");
		store.put("runelite." + widgetKey, "340:450");
		Point at = minimapCentre();
		altPress(at, MouseEvent.BUTTON3);
		p.singleDrag().mouseReleased(event(MouseEvent.MOUSE_RELEASED, at, MouseEvent.BUTTON3));
		p.singleDrag().hotkey().hotkeyReleased();
		assertNull("reset persisted before a profile reload can cancel the gesture", ourSpot());
		assertNull(get("runelite", handleKey));
		assertNull(get("runelite", widgetKey));
		p.onProfileChanged(new ProfileChanged());
		frames();
		assertNull(ourSpot());
		assertEquals(new Point(840, 10), minimapAt());
		restart();
		assertNull(ourSpot());
		assertEquals(new Point(840, 10), minimapAt());
	}

	/**
	 * Players caught by the Hub build (RuneLite saved its minimap overlay at -1000:-800 from the bottom-right, the
	 * minimap stuck in the top-left corner): after the update it is still where they saw it, an Alt-drag moves it (and
	 * clears RuneLite's spot, as RuneLite's own Alt + right-click would), it stays there after a restart, and Alt +
	 * right-click puts it back in the game's place with nothing saved.
	 */
	@Test
	public void caughtByTheHubBugTheMinimapCanBeDraggedOutOfTheCorner() throws Exception
	{
		for (boolean layout : new boolean[] {true, false})
		{
			String l = layout ? "modern: " : "classic: ";
			W = 1000;
			H = 800;
			loadLegacy(LEGACY[5], layout);
			start(layout);
			frames();
			assertEquals(l + "the same place as before the update", new Point(51, 10), minimapAt());
			altDrag(minimapCentre(), new Point(minimapCentre().x + 400, minimapCentre().y + 300));
			assertEquals(l + "dragged out of the corner", new Point(451, 310), minimapAt());
			assertNull(l + "RuneLite's spot reset", get("runelite", core.getName() + "_preferredLocation"));
			assertNotNull(l + "our spot saved", ourSpot());
			altDrag(minimapCentre(), new Point(minimapCentre().x - 100, minimapCentre().y + 50));
			assertEquals(l + "and again", new Point(351, 360), minimapAt());
			restart();
			assertEquals(l + "after a restart", new Point(351, 360), minimapAt());
			altPress(minimapCentre(), MouseEvent.BUTTON3);
			release(mouse);
			assertEquals(l + "Alt + right-click: the game's place", new Point(840, 10), minimapAt());
			assertNull(l + "nothing saved", ourSpot());
			restart();
			assertEquals(l + "still the game's place after a restart", new Point(840, 10), minimapAt());
			p.shutDown();
		}
	}

	/** While the mouse moves the minimap follows it; the faces' homes do not move; the compass comes along. */
	@Test
	public void theMinimapFollowsTheMouseDuringTheDrag() throws Exception
	{
		start(true);
		frames();
		Point from = minimapCentre();
		Point compassFrom = new Point(compass.canvasX(), compass.canvasY());
		altPress(from, MouseEvent.BUTTON1);
		dragTo(new Point(from.x - 100, from.y + 40));
		frame();
		assertEquals(new Point(740, 50), minimapAt());
		assertEquals("the compass comes along", new Point(compassFrom.x - 100, compassFrom.y + 40),
			new Point(compass.canvasX(), compass.canvasY()));
		dragTo(new Point(from.x - 300, from.y + 140));
		frame();
		assertEquals(new Point(540, 150), minimapAt());
		assertNull("nothing saved before the drop", ourSpot());
		release(mouse);
		assertEquals(new Point(540, 150), minimapAt());
		assertNotNull(ourSpot());
	}

	/**
	 * Snapping as our faces do: within 12 px of a canvas edge the visible block goes flush to it (0 px), within reach of
	 * one of our faces it goes flush beside it; elsewhere it stays exactly where it was dropped.
	 */
	@Test
	public void aDropSnapsFlushToCanvasEdgesAndToOurFaces() throws Exception
	{
		start(true);
		frames();
		// left and top: the container's empty margin goes past the canvas edge, the visible minimap is flush
		dragVisibleTo(8, 300);
		assertEquals("flush with the left edge", 0, visible().x);
		assertEquals(300, visible().y);
		assertTrue("the container reaches past the edge", map.canvasX() < 0);
		dragVisibleTo(400, 7);
		assertEquals("flush with the top edge", 0, visible().y);
		assertEquals(400, visible().x);
		assertTrue(map.canvasY() < 0);
		dragVisibleTo(W - visible().width - 10, H - visible().height - 9);
		assertEquals("flush with the right edge", W, visible().x + visible().width);
		assertEquals("flush with the bottom edge", H, visible().y + visible().height);
		Rectangle ring = faces().get(Orb.HP);
		assertNotNull("the HP ring is drawn", ring);
		// flush with what is painted: the ring's bands (rim, halo) reach this far past its face
		int bands = com.superorbs.render.OrbPainter.outerMargin(ring);
		dragVisibleTo(ring.x + ring.width + bands + 6, ring.y - 20);
		assertEquals("flush beside the ring's painted bands, 0 px", ring.x + ring.width + bands, visible().x);
		for (int i = 0; i < 40; i++)
		{
			frame();
		}
		assertEquals("the ring stays ours beside the minimap", ring, faces().get(Orb.HP));
		dragVisibleTo(500, 300);
		assertEquals("no edge or face in reach: exactly where dropped", new Point(500, 300), visible().getLocation());
	}

	/**
	 * The saved spot keeps to the nearest canvas edge or the centre: kept after a restart, a window resize, a profile
	 * switch and a layout switch, and inside the window when it shrinks.
	 */
	@Test
	public void theSpotIsKeptThroughRestartResizeProfileAndLayoutSwitch() throws Exception
	{
		start(true);
		frames();
		dragVisibleTo(100, 320);
		Point at = minimapAt();
		restart();
		assertEquals("restart", at, minimapAt());
		resize(1200, 900);
		assertEquals("left third, middle third: x kept, y follows the centre", new Point(at.x, at.y + 50), minimapAt());
		resize(1000, 800);
		assertEquals(at, minimapAt());
		// right edge: stays flush with the right edge on a resize
		dragVisibleTo(W - visible().width, 500);
		Point right = minimapAt();
		resize(1200, 800);
		assertEquals("follows the right edge", new Point(right.x + 200, right.y), minimapAt());
		assertEquals(W, visible().x + visible().width);
		resize(1000, 800);
		resize(420, 330);
		assertTrue("kept inside a small window " + visible(), new Rectangle(0, 0, W, H).contains(visible()));
		resize(1000, 800);
		assertEquals(right, minimapAt());
		// a profile with another spot, then back
		String mine = ourSpot();
		store.put(SuperOrbsConfig.GROUP + "." + com.superorbs.layout.MinimapSpot.KEY, "START,START,40,30");
		p.onProfileChanged(new ProfileChanged());
		frames();
		assertEquals("the other profile's spot (container at 40,30)", new Point(91, 40), minimapAt());
		store.put(SuperOrbsConfig.GROUP + "." + com.superorbs.layout.MinimapSpot.KEY, mine);
		p.onProfileChanged(new ProfileChanged());
		frames();
		assertEquals("back", right, minimapAt());
		// the other resizable layout (the same block size here): the same spot
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(0);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(null);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(null);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(map.w);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP)).thenReturn(mask.w);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.COMPASSCLICK)).thenReturn(compass.w);
		frames();
		assertEquals("layout switch", right, minimapAt());
	}

	/** Fixed mode, a minimised minimap and the login screen give the game's place for a while; the spot comes back. */
	@Test
	public void fixedModeMinimisedMapAndTheLoginScreenKeepTheSpot() throws Exception
	{
		start(true);
		frames();
		dragVisibleTo(300, 300);
		Point at = minimapAt();
		String spot = ourSpot();
		// fixed mode: the resizable interface (and its minimap container) is not shown
		when(client.isResized()).thenReturn(false);
		map.hidden = true;
		frames();
		altDrag(new Point(at.x + 76, at.y + 76), new Point(100, 100));
		assertEquals("no minimap drag in fixed mode", spot, ourSpot());
		assertNull(get("runelite", core.getName() + "_preferredLocation"));
		when(client.isResized()).thenReturn(true);
		map.hidden = false;
		frames();
		assertEquals("resizable again", at, minimapAt());
		when(client.getVarbitValue(VarbitID.MINIMAP_TOGGLE)).thenReturn(1);
		frames();
		assertEquals("minimised: the game's place", new Point(840, 10), minimapAt());
		when(client.getVarbitValue(VarbitID.MINIMAP_TOGGLE)).thenReturn(0);
		frames();
		assertEquals(at, minimapAt());
		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
		p.onGameStateChanged(gameState(GameState.LOGIN_SCREEN));
		frames();
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		p.onGameStateChanged(gameState(GameState.LOGGED_IN));
		frames();
		assertEquals("after logging in again", at, minimapAt());
		assertEquals(spot, ourSpot());
	}

	private static net.runelite.api.events.GameStateChanged gameState(GameState s)
	{
		net.runelite.api.events.GameStateChanged e = new net.runelite.api.events.GameStateChanged();
		e.setGameState(s);
		return e;
	}

	/** Switching the plugin off gives the game's own minimap back exactly: place, size, click flags. */
	@Test
	public void pluginOffGivesTheGamesOwnMinimapBackExactly() throws Exception
	{
		start(true);
		frames();
		dragVisibleTo(300, 300);
		assertTrue("moved: nothing clicks through", mask.noClickThrough);
		p.shutDown();
		assertEquals(map.homeRelX, map.relX);
		assertEquals(map.homeRelY, map.relY);
		assertEquals(211, map.width);
		assertEquals(207, map.height);
		assertFalse("the game's own click flag", mask.noClickThrough);
		assertFalse(compass.noClickThrough);
		assertEquals(new Point(840, 10), minimapAt());
		assertNull("RuneLite's own minimap overlay never moved", get("runelite", core.getName() + "_preferredLocation"));
	}

	/** RuneLite's Stretched Mode: the drag lands in canvas pixels, the same as unstretched. */
	@Test
	public void stretchedModeDragsInCanvasPixels() throws Exception
	{
		stretched = new Dimension(1500, 1200);
		start(true);
		frames();
		altDrag(minimapCentre(), new Point(minimapCentre().x - 300, minimapCentre().y + 250));
		assertEquals(new Point(540, 260), minimapAt());
	}

	/** Another plugin's smaller movable overlay lying on the minimap stays RuneLite's to move (RuneLite picks it). */
	@Test
	public void anotherPluginsOverlayOnTheMinimapIsLeftToRuneLite() throws Exception
	{
		start(true);
		Overlay foreign = new Overlay()
		{
			{
				setMovable(true);
				setPosition(OverlayPosition.DETACHED);
				setLayer(OverlayLayer.ABOVE_WIDGETS);
				setPreferredLocation(new Point(880, 40));
			}

			@Override
			public String getName()
			{
				return "FOREIGN_TIMER";
			}

			@Override
			public Dimension render(Graphics2D g)
			{
				return new Dimension(40, 40);
			}
		};
		managed.add(foreign);
		frames();
		altDrag(new Point(900, 60), new Point(500, 300));
		assertEquals("the minimap stays", new Point(840, 10), minimapAt());
		assertEquals("RuneLite moved the other overlay", new Point(480, 280), absolute(foreign));
		assertNull(ourSpot());
	}

	/** With Detached minimap off the minimap stays in the game's place; RuneLite's grown overlay is never dragged. */
	@Test
	public void optionOffTheMinimapStaysAndANoteSaysHow() throws Exception
	{
		detached = false;
		start(true);
		frames();
		altDrag(minimapCentre(), new Point(minimapCentre().x - 300, minimapCentre().y + 250));
		assertEquals(new Point(840, 10), minimapAt());
		assertNull(get("runelite", core.getName() + "_preferredLocation"));
		assertNull(ourSpot());
		assertTrue(chat.toString(), chat.contains(SuperOrbsPlugin.MINIMAP_MOVE_NOTE));
		detached = null;
	}

	/** An older drag of the handle (RuneLite's drag, before this change) is kept, and an Alt-drag now takes over. */
	@Test
	public void anOlderHandleDragIsKeptAndANewDragTakesOver() throws Exception
	{
		loadLegacy(LEGACY[0], true);
		start(true);
		frames();
		assertEquals(new Point(679, 164), minimapAt());
		altDrag(minimapCentre(), new Point(minimapCentre().x - 200, minimapCentre().y + 100));
		assertEquals(new Point(479, 264), minimapAt());
		restart();
		assertEquals(new Point(479, 264), minimapAt());
		altPress(minimapCentre(), MouseEvent.BUTTON3);
		release(mouse);
		assertEquals("Alt + right-click: the game's place", new Point(840, 10), minimapAt());
		assertNull("the older handle spot is reset too", get("runelite", "SuperOrbsMinimap_preferredLocation"));
		restart();
		assertEquals(new Point(840, 10), minimapAt());
	}

	/** Dragging the minimap across a ring: the ring is skipped while covered and is back as soon as it is clear. */
	@Test
	public void aRingTheMinimapPassesOverComesBackAtOnce() throws Exception
	{
		start(true);
		frames();
		Rectangle ring = faces().get(Orb.HP);
		assertNotNull(ring);
		Point from = minimapCentre();
		altPress(from, MouseEvent.BUTTON1);
		// the compass held right beside the ring for a while (a ring whose bands reach the compass is skipped)
		Rectangle v = visible();
		Point over = new Point(from.x + ring.x + ring.width + 3 - v.x, from.y + ring.y - 10 - v.y);
		for (int i = 0; i < 30; i++)
		{
			dragTo(over);
		}
		assertNull("skipped while the compass is beside it", faces().get(Orb.HP));
		Point away = new Point(600, 150);
		dragTo(away);
		release(away);
		for (int i = 0; i < 3; i++)
		{
			frame();
		}
		assertEquals("the ring is back where it was", ring, faces().get(Orb.HP));
	}

	/**
	 * Players who ran an older build have "detachedMinimap=false" in their profile (RuneLite wrote the old default), so
	 * Lubyx with nothing changed, after the update: once per profile it becomes on, the minimap is where it was (also
	 * stuck by the Hub bug), it can be dragged, and a player who then switches it off keeps it off.
	 */
	@Test
	public void anUpgradedProfileWithTheOldDefaultCanDragTheMinimap() throws Exception
	{
		for (boolean layout : new boolean[] {true, false})
		{
			String l = layout ? "modern: " : "classic: ";
			for (boolean caught : new boolean[] {false, true})
			{
				W = 1000;
				H = 800;
				if (caught)
				{
					loadLegacy(LEGACY[5], layout);
				}
				else
				{
					store.clear();
				}
				store.put("superorbs.detachedMinimap", "false");
				start(layout);
				frames();
				Point before = caught ? new Point(51, 10) : new Point(840, 10);
				assertEquals(l + "where it was before the update", before, minimapAt());
				assertEquals(l + "the option is on", "true", get(SuperOrbsConfig.GROUP, "detachedMinimap"));
				int dx = caught ? 100 : -100;
				altDrag(minimapCentre(), new Point(minimapCentre().x + dx, minimapCentre().y + 200));
				assertEquals(l + "dragged", new Point(before.x + dx, before.y + 200), minimapAt());
				assertNull(l + "RuneLite's own spot reset", get("runelite", core.getName() + "_preferredLocation"));
				restart();
				assertEquals(l + "after a restart", new Point(before.x + dx, before.y + 200), minimapAt());
				// switched off on purpose: stays off after a restart
				put(SuperOrbsConfig.GROUP, "detachedMinimap", "false");
				assertEquals(l + "the profile is marked", "1", get(SuperOrbsConfig.GROUP, "minimapMoveMigrated"));
				restart();
				assertEquals(l + "kept off", "false", get(SuperOrbsConfig.GROUP, "detachedMinimap"));
				Point off = minimapAt();
				String saved = ourSpot();
				altDrag(minimapCentre(), new Point(minimapCentre().x + 50, minimapCentre().y + 50));
				assertEquals(l + "off: the Alt-drag does not move it", off, minimapAt());
				assertEquals(l + "off: nothing saved", saved, ourSpot());
				p.shutDown();
			}
		}
	}

	/** A handle spot saved while the option was off was never shown: after the update the minimap is still home. */
	@Test
	public void anOldHandleSpotThatWasNeverShownIsForgotten() throws Exception
	{
		for (boolean layout : new boolean[] {true, false})
		{
			loadLegacy(LEGACY[0], layout);
			store.put("superorbs.detachedMinimap", "false");
			start(layout);
			frames();
			assertEquals(new Point(840, 10), minimapAt());
			assertNull(get("runelite", "SuperOrbsMinimap_preferredLocation"));
			assertEquals("true", get(SuperOrbsConfig.GROUP, "detachedMinimap"));
			p.shutDown();
		}
	}

	/** A profile that never had the old "off" stored is not written to; switching the option off marks it, and it stays off. */
	@Test
	public void aNewProfileIsNotWrittenToAndAnOffChoiceIsKept() throws Exception
	{
		start(true);
		frames();
		assertNull("nothing to migrate: no marker written", get(SuperOrbsConfig.GROUP, "minimapMoveMigrated"));
		put(SuperOrbsConfig.GROUP, "detachedMinimap", "false");
		assertEquals("1", get(SuperOrbsConfig.GROUP, "minimapMoveMigrated"));
		restart();
		assertEquals("kept off after a restart", "false", get(SuperOrbsConfig.GROUP, "detachedMinimap"));
		assertEquals(new Point(840, 10), minimapAt());
	}

	/** Switched off in the settings while the plugin itself is off: that is a choice too, and it stays. */
	@Test
	public void switchedOffWhileThePluginIsOffStaysOff() throws Exception
	{
		start(true);
		frames();
		p.shutDown();
		store.put(SuperOrbsConfig.GROUP + ".detachedMinimap", "false");
		start(true);
		frames();
		assertEquals("false", get(SuperOrbsConfig.GROUP, "detachedMinimap"));
		p.shutDown();
	}

	private static final String SNAP = "snapcorner_CANVAS_TOP_RIGHT_location";
	private Point corner = new Point();

	@Test
	public void firstDragAfterRescueIgnoresCanvasWideDecoration() throws Exception
	{
		W = 1280;
		H = 679;
		stretched = new Dimension(1920, 1019);
		put("runelite", SNAP, "-1053:0");
		String key = "CornerOverlay_CANVAS_TOP_RIGHT_";
		put("runelite", key + "preferredLocation", "-1143:0");
		put("runelite", key + "origin", "MANUAL");
		put("runelite", key + "originX", "RIGHT");
		put("runelite", key + "originY", "TOP");
		start(true);
		mask.homeRelX = mask.relX = 53;
		mask.homeRelY = mask.relY = 8;
		// A layer exactly as wide as the canvas passes the old "fits" check.
		Fake layer = new Fake(map, W - 211, 0, W, 207);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6)).thenReturn(layer.w);
		frames();
		assertNull(get("runelite", SNAP));
		assertEquals(new Point(1122, 8), minimapAt());
		java.awt.Canvas source = new java.awt.Canvas();
		int down = MouseEvent.ALT_DOWN_MASK | MouseEvent.BUTTON1_DOWN_MASK;
		p.singleDrag().hotkey().hotkeyPressed();
		assertTrue(p.singleDrag().mousePressed(new MouseEvent(source, MouseEvent.MOUSE_PRESSED,
			1000, down, 1790, 127, 1, false, MouseEvent.BUTTON1)).isConsumed());
		when(map.w.getWidth()).thenReturn(1408);
		when(map.w.getHeight()).thenReturn(807);
		assertTrue(p.singleDrag().mouseDragged(new MouseEvent(source, MouseEvent.MOUSE_DRAGGED,
			7000, down, 920, 437, 0, false, MouseEvent.NOBUTTON)).isConsumed());
		frame();
		assertEquals(new Point(542, 215), minimapAt());
		p.singleDrag().hotkey().hotkeyReleased();
		assertTrue(p.singleDrag().mouseReleased(new MouseEvent(source, MouseEvent.MOUSE_RELEASED,
			7100, 0, 920, 437, 1, false, MouseEvent.BUTTON1)).isConsumed());
		frames();
		assertNotNull(ourSpot());
		assertEquals(new Point(542, 215), minimapAt());
		assertEquals(new Point(489, 207), com.superorbs.layout.MinimapSpot.parse(ourSpot())
			.at(new Dimension(211, 207), new Dimension(W, H)));
		restart();
		mask.homeRelX = mask.relX = 53;
		mask.homeRelY = mask.relY = 8;
		frames();
		assertEquals(new Point(542, 215), minimapAt());
		dragVisibleTo(9, 300);
		assertEquals("13.5 screen pixels is beyond reach", 9, visible().x);
		dragVisibleTo(8, 340);
		assertEquals("12 screen pixels snaps flush", 0, visible().x);
	}

	private void loadCorner()
	{
		Point saved = parsePoint(get("runelite", SNAP));
		if (saved != null)
		{
			corner = saved;
		}
	}

	private void m4() throws Exception
	{
		cornerProfile(-1053, "RIGHT");
	}

	private void cornerProfile(int offset, String originX) throws Exception
	{
		W = 1272;
		H = 672;
		stretched = new Dimension(1909, 1009);
		put("runelite", SNAP, offset + ":0");
		String key = "CornerOverlay_CANVAS_TOP_RIGHT_";
		put("runelite", key + "preferredLocation", (offset - 90) + ":0");
		put("runelite", key + "origin", "MANUAL");
		put("runelite", key + "originX", originX);
		put("runelite", key + "originY", "TOP");
		start(true);
		frames();
	}

	private void liveCorner() throws Exception
	{
		W = 1273;
		H = 673;
		put("runelite", SNAP, "-1053:0");
		String key = "CornerOverlay_CANVAS_TOP_RIGHT_";
		put("runelite", key + "preferredLocation", "-1143:0");
		put("runelite", key + "origin", "MANUAL");
		put("runelite", key + "originX", "RIGHT");
		put("runelite", key + "originY", "TOP");
		start(true);
	}

	@Test
	public void liveCornerWaitsForSuccessfulRead() throws Exception
	{
		liveCorner();
		org.mockito.Mockito.doReturn(null).when(cm).getConfiguration("runelite", SNAP, Point.class);
		frames();
		assertNull(get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		org.mockito.Mockito.doAnswer(i -> parsePoint(get("runelite", SNAP))).when(cm).getConfiguration("runelite", SNAP, Point.class);
		// review fix 2026-12-16: an unreadable corner stops the frame checks for the session (no config reads per
		// frame); nothing is marked, so the next session or profile load checks again
		frames();
		assertEquals("-1053:0", get("runelite", SNAP));
		p.onProfileChanged(new net.runelite.client.events.ProfileChanged());
		frames();
		assertNull(get("runelite", SNAP));
		assertEquals(new Point(), corner);
		assertEquals("3", get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		p.shutDown();
	}

	@Test
	public void liveCornerWaitsForLoginAndStableLogicalCanvas() throws Exception
	{
		liveCorner();
		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
		p.onGameStateChanged(gameState(GameState.LOGIN_SCREEN));
		frames();
		assertNull(get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		p.onGameStateChanged(gameState(GameState.LOGGED_IN));
		W = 2546;
		frame();
		assertNull(get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		W = 1273;
		stretched = new Dimension(2546, 1346);
		frames();
		assertNull(get("runelite", SNAP));
		assertNull(get("runelite", "CornerOverlay_CANVAS_TOP_RIGHT_preferredLocation"));
		assertEquals("3", get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		p.shutDown();
	}

	@Test
	public void manualHandleRescuesDespiteSmallSnapOffset() throws Exception
	{
		liveCorner();
		put("runelite", SNAP, "-25:0");
		frames();
		assertNull(get("runelite", SNAP));
		assertEquals(1, chat.stream().filter(m -> m.contains("moved the minimap corner back")).count());
		p.shutDown();
	}

	@Test
	public void rightHalfIncludesPixelJustRightOfMiddle() throws Exception
	{
		liveCorner();
		put("runelite", SNAP, "-636:0");
		String key = "CornerOverlay_CANVAS_TOP_RIGHT_preferredLocation";
		put("runelite", key, "-726:0");
		frames();
		assertEquals("-636:0", get("runelite", SNAP));
		assertEquals("-726:0", get("runelite", key));
		assertEquals("3", get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		p.shutDown();
	}

	@Test
	public void checkedProfileWithoutSnapOffsetClearsStrandedHandle() throws Exception
	{
		W = 1280;
		H = 679;
		put(SuperOrbsConfig.GROUP, "minimapCornerChecked", "3");
		String key = "CornerOverlay_CANVAS_TOP_RIGHT_";
		put("runelite", key + "preferredLocation", "-1418:0");
		put("runelite", key + "origin", "MANUAL");
		put("runelite", key + "originX", "RIGHT");
		put("runelite", key + "originY", "TOP");
		start(true);
		frames();
		assertNull(get("runelite", SNAP));
		for (String suffix : new String[] {"preferredLocation", "origin", "originX", "originY"})
		{
			assertNull(get("runelite", key + suffix));
		}
		p.shutDown();
	}

	@Test
	public void arbitraryWidthRescueRetriesVersionTwoAndAnnouncesOnce() throws Exception
	{
		put(SuperOrbsConfig.GROUP, "minimapCornerChecked", "2");
		cornerProfile(-971, "RIGHT");
		assertNull(get("runelite", SNAP));
		assertEquals("3", get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		org.mockito.Mockito.verify(client).addChatMessage(eq(net.runelite.api.ChatMessageType.GAMEMESSAGE),
			eq(""), org.mockito.Mockito.contains("Alt+right-click on the minimap"), org.mockito.Mockito.isNull());
		p.shutDown();
	}

	@Test
	public void snapAloneOverridesUnrelatedHandle() throws Exception
	{
		cornerProfile(-971, "LEFT");
		assertNull(get("runelite", SNAP));
		p.shutDown();
	}

	@Test
	public void betweenQuarterAndHalfRescues() throws Exception
	{
		cornerProfile(-953, "RIGHT");
		assertNull(get("runelite", SNAP));
		p.shutDown();
	}

	@Test
	public void m6AltOnMouseOnlyAndPartiallyDisplacedDrawArea() throws Exception
	{
		m4();
		org.mockito.Mockito.doAnswer(i -> new Rectangle(W - 150, 15, 150, 150)).when(mask.w).getBounds();
		frames();
		net.runelite.client.config.RuneLiteConfig coreConfig = mock(net.runelite.client.config.RuneLiteConfig.class);
		when(cm.getConfig(net.runelite.client.config.RuneLiteConfig.class)).thenReturn(coreConfig);
		when(coreConfig.dragHotkey()).thenReturn(net.runelite.client.config.Keybind.CTRL);
		java.awt.Canvas source = new java.awt.Canvas();
		MouseEvent press = new MouseEvent(source, MouseEvent.MOUSE_PRESSED, 2500,
			MouseEvent.ALT_DOWN_MASK | MouseEvent.BUTTON1_DOWN_MASK, 1784, 122, 1, false, MouseEvent.BUTTON1);
		assertFalse(p.singleDrag().mousePressed(press).isConsumed());
		when(coreConfig.dragHotkey()).thenReturn(net.runelite.client.config.Keybind.ALT);
		assertTrue(p.singleDrag().mousePressed(press).isConsumed());
		assertEquals(new Point(W - 211 + 10, 5), p.singleDrag().minimapMotion().topLeft);
		dragTo(new Point(609, 287));
		release(new Point(609, 287));
		frames();
		assertNotNull(ourSpot());
		p.shutDown();
	}

	@Test
	public void m4RescueAfterWidthChanged() throws Exception
	{
		m4();
		assertNull(get("runelite", SNAP));
		assertEquals(new Point(), corner);
		assertNull(get("runelite", "CornerOverlay_CANVAS_TOP_RIGHT_preferredLocation"));
		p.shutDown();
	}

	@Test
	public void liveLongDragSurvivesExpandedContainerAndEarlyAltRelease() throws Exception
	{
		W = 1273;
		H = 672;
		stretched = new Dimension(1910, 1009);
		start(true);
		mask.homeRelX = mask.relX = 53;
		mask.homeRelY = mask.relY = 8;
		frames();
		assertEquals(new Point(1115, 8), minimapAt());
		java.awt.Canvas source = new java.awt.Canvas();
		int down = MouseEvent.ALT_DOWN_MASK | MouseEvent.BUTTON1_DOWN_MASK;
		p.singleDrag().hotkey().hotkeyPressed();
		assertTrue(p.singleDrag().mousePressed(new MouseEvent(source, MouseEvent.MOUSE_PRESSED,
			1000, down, 1785, 122, 1, false, MouseEvent.BUTTON1)).isConsumed());
		// The client can still report the expanded size after restoring the original settings.
		when(map.w.getWidth()).thenReturn(1401);
		when(map.w.getHeight()).thenReturn(800);
		for (int i = 1; i <= 993; i++)
		{
			if (i == 812)
			{
				p.singleDrag().hotkey().hotkeyReleased();
				down = MouseEvent.BUTTON1_DOWN_MASK;
			}
			Point raw = new Point(1785 - 870 * i / 993, 122 + 310 * i / 993);
			assertTrue(p.singleDrag().mouseDragged(new MouseEvent(source, MouseEvent.MOUSE_DRAGGED,
				1000 + 6000L * i / 993, down, raw.x, raw.y, 0, false, MouseEvent.NOBUTTON)).isConsumed());
			if (i % 8 == 0)
			{
				frame();
				Point expected = p.canvasPoint(raw);
				expected.translate(-74, -73);
				assertEquals("preview at event " + i, expected, minimapAt());
				assertEquals(i < 812 ? mask.w.getBounds().getSize() : new Dimension(211, 207), managed.stream()
					.filter(o -> "SuperOrbsMinimap".equals(o.getName())).findFirst().get().getBounds().getSize());
				assertNull(ourSpot());
			}
		}
		assertTrue(p.singleDrag().mouseReleased(new MouseEvent(source, MouseEvent.MOUSE_RELEASED,
			7100, 0, 915, 432, 1, false, MouseEvent.BUTTON1)).isConsumed());
		frames();
		assertNotNull(ourSpot());
		assertEquals(new Point(535, 214), minimapAt());
		restart();
		assertEquals(new Point(533, 216), minimapAt());
	}

	@Test
	public void altOutlinesFollowModernMapAndLogout() throws Exception
	{
		checkOutlines(true);
	}

	@Test
	public void altOutlinesFollowClassicMap() throws Exception
	{
		checkOutlines(false);
	}

	private void checkOutlines(boolean modernLayout) throws Exception
	{
		start(modernLayout);
		Fake logout = new Fake(map, W - 20, 0, 20, 20);
		map.children = new Widget[] {mask.w, compass.w, hpBox.w, logout.w};
		if (modernLayout) when(client.getWidget(InterfaceID.ToplevelPreEoc.STONE10)).thenReturn(logout.w);
		frames();
		dragVisibleTo(100, 450);
		when(client.isKeyPressed(net.runelite.api.KeyCode.KC_ALT)).thenReturn(true);
		frame();
		Rectangle outline = mask.w.getBounds();
		if (modernLayout) outline.add(logout.w.getBounds());
		assertEquals(outline, core.getBounds());
		when(client.isKeyPressed(net.runelite.api.KeyCode.KC_ALT)).thenReturn(false);
		altPress(minimapCentre(), MouseEvent.BUTTON1);
		when(map.w.getWidth()).thenReturn(W + 128);
		when(map.w.getHeight()).thenReturn(H + 128);
		for (Point target : List.of(new Point(600, 250), new Point(400, 300)))
		{
			dragTo(target);
			assertEquals(target, minimapCentre());
			Rectangle expected = mask.w.getBounds();
			if (modernLayout) expected.add(logout.w.getBounds());
			assertEquals(expected, core.getBounds());
			assertEquals(expected, managed.stream().filter(o -> "SuperOrbsMinimap".equals(o.getName()))
				.findFirst().get().getBounds());
		}
		release(mouse);
		assertEquals(new Dimension(W + 128, H + 128), core.getBounds().getSize());
	}

	@Test
	public void expandedDecorationDoesNotEnlargeTheDragOrSnapArea() throws Exception
	{
		start(true);
		Fake graphic = new Fake(map, -128, 0, W + 128, H + 128);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6)).thenReturn(graphic.w);
		frames();
		altPress(minimapCentre(), MouseEvent.BUTTON1);
		dragTo(new Point(600, 250));
		assertEquals(new Point(600, 250), minimapCentre());
		release(mouse);
		assertNotNull(ourSpot());
		assertEquals(new Point(600, 250), minimapCentre());
	}

	@Test
	public void releaseBetweenWidgetLayoutsUsesCapturedGeometry() throws Exception
	{
		start(true);
		frames();
		altPress(minimapCentre(), MouseEvent.BUTTON1);
		dragTo(new Point(600, 250));
		map.hidden = true;
		frame();
		map.hidden = false;
		when(map.w.getWidth()).thenReturn(W + 128);
		when(map.w.getHeight()).thenReturn(H + 128);
		release(mouse);
		assertNotNull(ourSpot());
		assertEquals(new Point(600, 250), minimapCentre());
	}

	private void m4Drag() throws Exception
	{
		p.mouseManager = GameToScreen.mouseManager();
		p.mouseManager.registerMouseListener(0,
			new net.runelite.client.plugins.stretchedmode.TranslateMouseListener(client));
		net.runelite.api.events.GameStateChanged login = new net.runelite.api.events.GameStateChanged();
		login.setGameState(GameState.LOGGED_IN);
		p.onGameStateChanged(login);
		frames();
		// A listener installed after login must not swallow the raw press.
		p.mouseManager.registerMouseListener(0, new net.runelite.client.input.MouseAdapter()
		{
			@Override
			public MouseEvent mousePressed(MouseEvent event)
			{
				event.consume();
				return event;
			}
		});
		p.singleDrag().hotkey().hotkeyPressed();
		java.awt.Canvas source = new java.awt.Canvas();
		int down = MouseEvent.ALT_DOWN_MASK | MouseEvent.BUTTON1_DOWN_MASK;
		// Desktop (2900,960) -> (2000,1300), relative to the canvas at (1086,868).
		assertTrue(p.mouseManager.processMousePressed(new MouseEvent(source, MouseEvent.MOUSE_PRESSED,
			2500, down, 1814, 92, 1, false, MouseEvent.BUTTON1)).isConsumed());
		assertNotNull(p.singleDrag().minimapMotion());
		frame();
		assertTrue(p.mouseManager.processMouseDragged(new MouseEvent(source, MouseEvent.MOUSE_DRAGGED,
			2900, down, 914, 432, 0, false, MouseEvent.NOBUTTON)).isConsumed());
		frame();
		assertTrue(p.mouseManager.processMouseReleased(new MouseEvent(source, MouseEvent.MOUSE_RELEASED,
			3400, MouseEvent.ALT_DOWN_MASK, 914, 432, 1, false, MouseEvent.BUTTON1)).isConsumed());
		p.singleDrag().hotkey().hotkeyReleased();
		frames();
		assertNotNull(ourSpot());
		assertEquals(new Point(513, 236), minimapAt());
	}

	@Test
	public void m4RetriesOldCheckAndCapturesFirstDrag() throws Exception
	{
		put(SuperOrbsConfig.GROUP, "minimapCornerChecked", "1");
		m4();
		assertNull(get("runelite", SNAP));
		m4Drag();
		p.shutDown();
	}

	@Test
	public void m4PressOnRenderedCircleAfterCornerCheck() throws Exception
	{
		put(SuperOrbsConfig.GROUP, "minimapCornerChecked", "3");
		m4();
		// Last draw at the right edge even though relative widget geometry predicts the left.
		org.mockito.Mockito.doAnswer(i -> new Rectangle(W - 160, 10, 152, 152)).when(mask.w).getBounds();
		frames();
		m4Drag();
		p.shutDown();
	}

	@Test
	public void movedCornerForcesGrownMapEvenWithoutWidgetPreference() throws Exception
	{
		stretched = new Dimension(1500, 1200);
		put("runelite", SNAP, "-250:60");
		start(true);
		frames();
		assertEquals(new Point(590, 70), minimapAt());
		Overlay cornerHandle = mock(Overlay.class);
		when(cornerHandle.getName()).thenReturn("CornerOverlay_CANVAS_TOP_RIGHT");
		when(cornerHandle.isMovable()).thenReturn(true);
		when(cornerHandle.getBounds()).thenReturn(new Rectangle(620, 100, 90, 90));
		managed.add(cornerHandle);
		dragVisibleTo(200, 200);
		assertEquals(new Point(200, 200), visible().getLocation());
		assertEquals("-250:60", get("runelite", SNAP));
		altPress(minimapCentre(), MouseEvent.BUTTON3);
		frame();
		managed.remove(cornerHandle);
		release(mouse);
		assertNull(get("runelite", SNAP));
		assertEquals(new Point(), corner);
		assertEquals(new Point(840, 10), minimapAt());
		p.shutDown();
	}

	@Test
	public void leftClampedCornerWithoutHandleKeysRescuedOnce() throws Exception
	{
		W = 1143;
		put("runelite", SNAP, "-1053:0");
		start(true);
		frames();
		assertEquals(new Point(), corner);
		assertNull(get("runelite", SNAP));
		assertEquals(new Point(W - 160, 10), minimapAt());
		p.shutDown();
		p = null;
		put("runelite", SNAP, "-1053:0");
		start(true);
		frames();
		assertEquals("-1053:0", get("runelite", SNAP));
		assertEquals(new Point(51, 10), minimapAt());
		p.shutDown();
	}

	@Test
	public void deliberateCornerMoveAfterMigrationIsKept() throws Exception
	{
		start(false);
		frames();
		corner = new Point(-910, 0);
		put("runelite", SNAP, "-910:0");
		frames();
		assertEquals("-910:0", get("runelite", SNAP));
		assertEquals(new Point(51, 10), minimapAt());
		p.shutDown();
	}

	@Test public void hiddenEyeDragNeverStartsRuneLiteCornerDrag() throws Exception
	{
		checkEyeDrag(-40);
	}

	@Test public void savedEyeMovesRightWithoutMovingItsSnapCorner() throws Exception
	{
		String key = "MinimapEyeOverlay_";
		put("runelite", key + "preferredLocation", (153 - W) + ":36");
		put("runelite", key + "origin", "AUTO");
		put("runelite", key + "originX", "RIGHT");
		put("runelite", key + "originY", "TOP");
		checkEyeDrag(40);
	}

	private void checkEyeDrag(int dx) throws Exception
	{
		start(true);
		when(cfg.hideMinimap()).thenReturn(true);
		when(cfg.minimapToggleButton()).thenReturn(true);
		fire(SuperOrbsConfig.GROUP, "minimapToggleButton");
		when(client.isKeyPressed(net.runelite.api.KeyCode.KC_ALT)).thenReturn(true);
		frames();
		Overlay eye = managed.stream().filter(com.superorbs.overlay.MinimapEyeOverlay.class::isInstance).findFirst().get();
		Rectangle expected = new Rectangle(eye.getBounds());
		assertEquals(new Dimension(24, 24), expected.getSize());
		Point at = new Point(expected.x + 12, expected.y + 12);
		Point home = minimapAt();
		Overlay snap = new Overlay()
		{
			@Override public String getName() { return "CornerOverlay_TOP_LEFT"; }
			@Override public Dimension render(Graphics2D g) { return new Dimension(90, 90); }
		};
		snap.setLayer(OverlayLayer.UNDER_WIDGETS);
		snap.getBounds().setBounds(at.x - 45, at.y - 20, 90, 90);
		managed.add(snap);
		altPress(at, MouseEvent.BUTTON1);
		assertTrue(snap.getBounds().contains(at));
		at.translate(dx / 2, 0);
		dragTo(at);
		at.translate(dx / 2, 0);
		expected.translate(dx, 0);
		dragTo(at);
		for (Overlay o : managed)
		{
			if (o == eye) assertEquals(expected, o.getBounds());
			else assertTrue(o.getName() + o.getBounds(), o.getBounds().isEmpty());
		}
		assertTrue(dragging == null);
		release(at);
		assertEquals(home, minimapAt());
		assertTrue(snap.getBounds().contains(at));
		assertEquals(expected, eye.getBounds());
		assertEquals(eye.getPreferredLocation(), parsePoint(get("runelite", eye.getName() + "_preferredLocation")));
		if (dx > 0) assertEquals(new Point(193 - W, 36), eye.getPreferredLocation());
		p.shutDown();
	}

	@Test public void hiddenMapHasNoCanvasOutline() throws Exception
	{
		start(true);
		frames();
		when(cfg.hideMinimap()).thenReturn(true);
		when(client.isKeyPressed(net.runelite.api.KeyCode.KC_ALT)).thenReturn(true);
		when(map.w.getWidth()).thenReturn(W + 128);
		when(map.w.getHeight()).thenReturn(H + 128);
		frame();
		assertTrue(core.getBounds().isEmpty());
		when(client.isKeyPressed(net.runelite.api.KeyCode.KC_ALT)).thenReturn(false);
		frame();
		assertTrue(core.getBounds().isEmpty());
		when(cfg.hideMinimap()).thenReturn(false);
		frame();
		assertEquals(new Dimension(W + 128, H + 128), core.getBounds().getSize());
	}

	/** Review fix 2026-12-16: the stranded-handle cleanup runs once ("4"); a later manual move is the player's. */
	@Test
	public void staleHandleCleanupRunsOnceAndLeavesLaterManualMovesAlone() throws Exception
	{
		W = 1280;
		H = 679;
		put(SuperOrbsConfig.GROUP, "minimapCornerChecked", "3");
		String key = "CornerOverlay_CANVAS_TOP_RIGHT_";
		put("runelite", key + "preferredLocation", "-200:0");
		put("runelite", key + "origin", "MANUAL");
		put("runelite", key + "originX", "RIGHT");
		put("runelite", key + "originY", "TOP");
		start(true);
		frames();
		assertEquals("4", get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		assertNull(get("runelite", key + "preferredLocation"));
		put("runelite", key + "preferredLocation", "-300:0");
		put("runelite", key + "origin", "MANUAL");
		put("runelite", key + "originX", "RIGHT");
		put("runelite", key + "originY", "TOP");
		p.onProfileChanged(new net.runelite.client.events.ProfileChanged());
		frames();
		assertEquals("-300:0", get("runelite", key + "preferredLocation"));
		assertEquals("4", get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		p.shutDown();
	}

	/** Review fix 2026-12-16: a profile already checked by the released version ("4") is never rescued again. */
	@Test
	public void aProfileCheckedByTheReleasedVersionIsLeftAlone() throws Exception
	{
		put(SuperOrbsConfig.GROUP, "minimapCornerChecked", "4");
		cornerProfile(-971, "RIGHT");
		assertEquals("-971:0", get("runelite", SNAP));
		assertEquals("4", get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		assertEquals(0, chat.stream().filter(m -> m.contains("moved the minimap corner back")).count());
		p.shutDown();
	}

	/** Review fix 2026-12-16: the check is saved before the repair, so a reload that throws is never retried. */
	@Test
	public void aFailedCornerReloadIsMarkedFirstAndNeverRetried() throws Exception
	{
		liveCorner();
		Field f = SuperOrbsPlugin.class.getDeclaredField("overlayManager");
		f.setAccessible(true);
		var om = (net.runelite.client.ui.overlay.OverlayManager) f.get(p);
		org.mockito.Mockito.doThrow(new IllegalStateException()).when(om).onProfileChanged(any(ProfileChanged.class));
		org.mockito.Mockito.clearInvocations(om);
		frames();
		frames();
		assertEquals("3", get(SuperOrbsConfig.GROUP, "minimapCornerChecked"));
		org.mockito.Mockito.verify(om, org.mockito.Mockito.times(1)).onProfileChanged(any(ProfileChanged.class));
		p.shutDown();
	}

	/**
	 * Alt + right-click on a moved minimap. The press holds the drag listener's lock while the saved spot
	 * is unset; RuneLite posts that ConfigChanged on the same thread, and our handler then waits for the plugin's lock.
	 * A frame that started meanwhile holds the plugin's lock and waits for the drag listener's: both threads stop for
	 * good (the whole client freezes). The frame is started here at the moment RuneLite unsets the spot.
	 */
	@Test(timeout = 60_000)
	public void resettingTheMovedMinimapNeverDeadlocksWithAFrame() throws Exception
	{
		start(true);
		frames();
		altDrag(minimapCentre(), new Point(minimapCentre().x - 300, minimapCentre().y + 250));
		assertNotNull("the minimap was moved", ourSpot());
		Thread frame = new Thread(() -> p.onBeforeRender(new net.runelite.api.events.BeforeRender()), "client");
		frame.setDaemon(true);
		org.mockito.Mockito.doAnswer(i ->
		{
			String key = i.getArgument(1);
			if (com.superorbs.layout.MinimapSpot.KEY.equals(key) && frame.getState() == Thread.State.NEW)
			{
				frame.start();
				// the frame either finishes or gets stuck behind the press
				while (frame.getState() != Thread.State.TERMINATED && frame.getState() != Thread.State.BLOCKED)
				{
					Thread.sleep(1);
				}
			}
			put(i.getArgument(0), key, null);
			return null;
		}).when(cm).unsetConfiguration(anyString(), anyString());
		Point at = minimapCentre();
		p.singleDrag().hotkey().hotkeyPressed();
		Thread press = new Thread(() -> p.singleDrag().mousePressed(event(MouseEvent.MOUSE_PRESSED, at, MouseEvent.BUTTON3)), "AWT");
		press.setDaemon(true);
		press.start();
		press.join(5_000);
		long[] stuck = java.lang.management.ManagementFactory.getThreadMXBean().findDeadlockedThreads();
		StringBuilder who = new StringBuilder();
		if (stuck != null)
		{
			for (var t : java.lang.management.ManagementFactory.getThreadMXBean().getThreadInfo(stuck, 12))
			{
				who.append(t);
			}
		}
		assertNull("the client froze: " + who, stuck);
		assertNull("the spot is forgotten", ourSpot());
	}
}
