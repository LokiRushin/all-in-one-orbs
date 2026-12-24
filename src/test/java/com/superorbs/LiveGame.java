package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.LiveWidget;
import com.superorbs.overlay.OrbGroupOverlay;
import com.superorbs.overlay.OrbStateSource;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * The whole plugin over widgets that follow the real client's layout rules ({@link LiveWidget}), with the numbers of the
 * running game (Resizable - Modern, canvas 955 x 504), and RuneLite's own minimap overlay as WidgetOverlay renders it.
 */
class LiveGame
{
	static final int W = 955;
	static final int H = 504;
	static final Rectangle GLOBE = new Rectangle(921, 125, 30, 30);
	static final Rectangle WIKI = new Rectangle(910, 173, 40, 34);
	static final Point MAP_HOME = new Point(795, 10);

	final Client client = mock(Client.class, withSettings().stubOnly());
	final Map<String, String> store = new HashMap<>();
	final List<Overlay> managed = new ArrayList<>();
	final Map<Integer, LiveWidget> byId = new HashMap<>();
	final Map<Orb, LiveWidget> boxes = new EnumMap<>(Orb.class);
	final SuperOrbsConfig cfg = mock(SuperOrbsConfig.class, withSettings().stubOnly().defaultAnswer(org.mockito.Mockito.CALLS_REAL_METHODS));
	SuperOrbsPlugin p;
	Core core;
	/** The canvas now (W x H unless a test resizes the window). */
	int cw = W, ch = H;
	/** False while the plugin is switched off: RuneLite then posts it no events. */
	boolean on = true;
	LiveWidget container, mask, compass, universe, globe, wiki;
	/** RuneLite's "canvas top right" snap corner as the player moved it (0, 0 = not moved). */
	Point corner = new Point();
	/** False: the client cannot make the minimap frame without its compass cut-out, so the compass cannot be ours. */
	boolean frameReady = true;

	LiveWidget add(int id, LiveWidget parent, String align, int x, int y, int w, int h)
	{
		var made = new LiveWidget(() -> new Dimension(cw, ch), parent, align, x, y, w, h);
		made.id = id;
		byId.put(id, made);
		return made;
	}

	void box(Orb o, int id, int button, int text, int x, int y, int bx, int by, int bw, int bh)
	{
		var b = add(id, universe, "", x, y, 57, 34);
		add(button, b, "", bx, by, bw, bh);
		add(text, b, "", 4, 16, 23, 13);
		boxes.put(o, b);
	}

	void set(String name, Object v) throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(p, v);
	}

	Object field(String name) throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(p);
	}

	void start() throws Exception
	{
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.isClientThread()).thenReturn(true);
		when(client.getCanvasWidth()).thenAnswer(i -> cw);
		when(client.getCanvasHeight()).thenAnswer(i -> ch);
		when(client.getRealDimensions()).thenAnswer(i -> new Dimension(cw, ch));
		when(client.isResized()).thenReturn(true);
		when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_PRE_EOC);
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		when(client.getWidget(anyInt())).thenAnswer(i ->
		{
			var found = byId.get(i.<Integer>getArgument(0));
			return found == null ? null : found.w;
		});
		widgets();
		assertEquals("the model starts where the game has it", GLOBE, globe.bounds());
		assertEquals(WIKI, wiki.bounds());
		assertEquals(new Rectangle(744, 10, 207, 197), universe.bounds());
		plugin();
	}

	void widgets(int width, int height)
	{
		cw = width;
		ch = height;
		widgets();
	}

	/** The game's widgets (Resizable - Modern), laid out. */
	void widgets()
	{
		var root = add(InterfaceID.ToplevelPreEoc.HUD_CONTAINER_FRONT, null, "f", 0, 0, 0, 0);
		container = add(InterfaceID.ToplevelPreEoc.MAP_CONTAINER, root, "r", 0, 0, 211, 207);
		var map = add(InterfaceID.ToplevelPreEoc.MAP_MINIMAP, container, "f", 0, 0, 0, 0);
		mask = add(InterfaceID.ToplevelPreEoc.MINIMAP, map, "", 51, 10, 152, 152);
		compass = add(InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, map, "", 32, 5, 35, 35);
		compass.contentType = 1339;
		add(InterfaceID.ToplevelPreEoc.COMPASSCLICK, map, "", 32, 5, 35, 35);
		var surround = add(InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC9, map, "", 29, 0, 182, 166);
		surround.spriteId = net.runelite.api.gameval.SpriteID.OSRS_STRETCH_MAPSURROUND;
		when(client.getWidgetSpriteOverrides()).thenReturn(new HashMap<>());
		when(client.createSpritePixels(any(), anyInt(), anyInt())).thenAnswer(i -> frameReady ? mock(net.runelite.api.SpritePixels.class) : null);
		var layer = add(InterfaceID.ToplevelPreEoc.ORBS, container, "f", 0, 10, 4, 10);
		universe = add(InterfaceID.Orbs.UNIVERSE, layer, "m", 0, 0, 0, 0);
		box(Orb.HP, InterfaceID.Orbs.ORB_HEALTH, InterfaceID.Orbs.HEALTHBUTTON, InterfaceID.Orbs.HEALTH_TEXT, 0, 37, 3, 5, 50, 26);
		box(Orb.PRAYER, InterfaceID.Orbs.ORB_PRAYER, InterfaceID.Orbs.PRAYERBUTTON, InterfaceID.Orbs.PRAYER_TEXT, 0, 71, 3, 5, 49, 26);
		box(Orb.RUN, InterfaceID.Orbs.ORB_RUNENERGY, InterfaceID.Orbs.RUNBUTTON, InterfaceID.Orbs.RUNENERGY_TEXT, 10, 103, 3, 5, 50, 26);
		box(Orb.SPEC, InterfaceID.Orbs.ORB_SPECENERGY, InterfaceID.Orbs.SPECBUTTON, InterfaceID.Orbs.SPECENERGY_TEXT, 32, 128, 3, 5, 50, 25);
		globe = add(InterfaceID.Orbs.ORB_WORLDMAP, universe, "r", 0, 115, 30, 30);
		wiki = add(InterfaceID.Orbs.WIKI, universe, "rb", 1, 0, 40, 34);
		add(InterfaceID.Orbs.WORLDMAP_BACKING, globe, "", 0, 0, 30, 30);
		var art = add(InterfaceID.Orbs.WORLDMAP, globe, "", 4, 4, 22, 22);
		art.actions = new String[] {"Floating World Map"};
		root.gameLayout();
	}

	Client client()
	{
		return client;
	}

	/** Settings read from the profile (the stored texts), as RuneLite's config does; where nothing is stored, a test's or the default. */
	SuperOrbsConfig config()
	{
		Map<String, Object> parsed = new HashMap<>();
		return (SuperOrbsConfig) Proxy.newProxyInstance(LiveGame.class.getClassLoader(), new Class<?>[] {SuperOrbsConfig.class}, (o, m, a) ->
		{
			var raw = store.get("superorbs." + m.getName());
			var type = m.getReturnType();
			var key = m.getName() + raw;
			if (a == null && !parsed.containsKey(key))
				parsed.put(key, raw == null ? m.invoke(cfg) : type == boolean.class ? (Object) Boolean.valueOf(raw) : type == int.class ? Integer.valueOf(raw)
					: type.isEnum() ? Enum.valueOf(type.asSubclass(Enum.class), raw) : raw);
			return a == null ? parsed.get(key) : (Object) (o == a[0]);
		});
	}

	/** RuneLite's own minimap overlays and its overlay manager. */
	OverlayManager overlayManager()
	{
		core = new Core();
		managed.add(core);
		var om = mock(OverlayManager.class, withSettings().stubOnly());
		when(om.add(any(Overlay.class))).thenAnswer(i -> managed.add(i.getArgument(0)));
		when(om.remove(any(Overlay.class))).thenAnswer(i -> managed.remove(i.<Overlay>getArgument(0)));
		when(om.removeIf(any(Predicate.class))).thenAnswer(i -> managed.removeIf(i.getArgument(0)));
		when(om.anyMatch(any(Predicate.class))).thenAnswer(i -> new ArrayList<>(managed).stream().anyMatch(i.<Predicate<Overlay>>getArgument(0)));
		org.mockito.Mockito.doAnswer(i ->
		{
			Overlay o = i.getArgument(0);
			o.setPreferredLocation(null);
			o.setPreferredPosition(null);
			o.revalidate();
			om.saveOverlay(o);
			return null;
		}).when(om).resetOverlay(any(Overlay.class));
		org.mockito.Mockito.doAnswer(i ->
		{
			Overlay o = i.getArgument(0);
			var at = o.getPreferredLocation();
			String[] saved = at == null ? new String[4] : new String[] {at.x + ":" + at.y, "AUTO", "LEFT", "TOP"};
			for (int n = 0; n < 4; n++)
				put("runelite", o.getName() + new String[] {"_preferredLocation", "_origin", "_originX", "_originY"}[n], saved[n]);
			return null;
		}).when(om).saveOverlay(any(Overlay.class));
		return om;
	}

	/** The plugin with RuneLite's services, switched on. */
	void plugin() throws Exception
	{
		var cm = mock(ConfigManager.class, withSettings().stubOnly());
		when(cm.getConfiguration(anyString(), anyString())).thenAnswer(i -> store.get(i.getArgument(0) + "." + i.getArgument(1)));
		when(cm.getConfiguration(anyString(), anyString(), eq(Point.class))).thenAnswer(i -> point(store.get(i.getArgument(0) + "." + i.getArgument(1))));
		org.mockito.Mockito.doAnswer(i -> put(i.getArgument(0), i.getArgument(1), i.getArgument(2))).when(cm).setConfiguration(anyString(), anyString(), anyString());
		org.mockito.Mockito.doAnswer(i -> put(i.getArgument(0), i.getArgument(1), null)).when(cm).unsetConfiguration(anyString(), anyString());
		var om = overlayManager();
		p = new SuperOrbsPlugin();
		set("config", config());
		set("overlayManager", om);
		set("configManager", cm);
		set("client", client());
		var ct = mock(ClientThread.class, withSettings().stubOnly());
		org.mockito.Mockito.doAnswer(i ->
		{
			i.<Runnable>getArgument(0).run();
			return null;
		}).when(ct).invokeLater(any(Runnable.class));
		set("clientThread", ct);
		var sprites = mock(net.runelite.client.game.SpriteManager.class, withSettings().stubOnly());
		when(sprites.getSprite(anyInt(), anyInt())).thenReturn(new BufferedImage(35, 35, BufferedImage.TYPE_INT_ARGB));
		set("spriteManager", sprites);
		startUp();
	}

	void startUp() throws Exception
	{
		Injected.rest(p).startUp();
		on = true;
		Field f = SuperOrbsPlugin.class.getDeclaredField("stateSource");
		f.setAccessible(true);
		var inner = (OrbStateSource) f.get(p);
		set("stateSource", (OrbStateSource) (orb, time) -> orb.isMapControl() ? inner.state(orb, time)
			: java.util.Optional.of(com.superorbs.render.OrbState.builder().orb(orb).text("1").build()));
	}

	static Point point(String s)
	{
		if (s == null)
			return null;
		var f = s.split(":");
		return new Point(Integer.parseInt(f[0]), Integer.parseInt(f[1]));
	}

	Object put(String group, String key, String value)
	{
		if (value == null)
			store.remove(group + "." + key);
		else
			store.put(group + "." + key, value);
		if (p != null && on)
		{
			var e = new ConfigChanged();
			e.setGroup(group);
			e.setKey(key);
			e.setNewValue(value);
			p.onConfigChanged(e);
		}
		return null;
	}

	/** RuneLite's WidgetOverlay of the minimap container, with the snap corners a player can drop it in. */
	final class Core extends Overlay
	{
		private boolean revalidate;

		Core()
		{
			setPosition(OverlayPosition.CANVAS_TOP_RIGHT);
			setLayer(OverlayLayer.UNDER_WIDGETS);
			setMovable(true);
			setSnappable(true);
		}

		@Override
		public String getName()
		{
			return "RESIZABLE_MINIMAP_WIDGET";
		}

		@Override
		public Rectangle getParentBounds()
		{
			return new Rectangle(0, 0, cw, ch);
		}

		@Override
		public void revalidate()
		{
			revalidate = true;
		}

		@Override
		public Dimension render(Graphics2D graphics)
		{
			var b = getBounds();
			if (getPreferredLocation() != null || getPreferredPosition() != null || !corner.equals(new Point()))
			{
				container.w.setForcedPosition(b.x, b.y);
			}
			else
			{
				if (revalidate)
				{
					revalidate = false;
					container.w.setForcedPosition(-1, -1);
					container.w.revalidate();
				}
				b.setBounds(container.bounds());
			}
			return new Dimension(container.bounds().width, container.bounds().height);
		}
	}

	/** OverlayRenderer: the spot of an overlay before it is drawn, clamped with the size it had last frame. */
	Point spot(Overlay o)
	{
		var b = o.getBounds();
		var at = o.getPreferredLocation() != null ? o.getPreferredLocation() : b.getLocation();
		if (o.getPreferredPosition() == OverlayPosition.TOP_RIGHT)
			at = new Point(cw - 5 - b.width, 5);
		else if (o.getPreferredPosition() == OverlayPosition.TOP_LEFT)
			at = new Point(5, 20);
		else if (o == core && o.getPreferredLocation() == null && !corner.equals(new Point()))
			at = new Point(cw + corner.x - b.width, corner.y);
		return new Point(Math.max(0, Math.min(at.x, Math.max(0, cw - b.width))), Math.max(0, Math.min(at.y, Math.max(0, ch - b.height))));
	}

	void frame()
	{
		if (on)
			p.onBeforeRender(new BeforeRender());
		var g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
		for (Overlay o : new ArrayList<>(managed))
		{
			boolean ring = o instanceof com.superorbs.overlay.OrbBounds;
			if (o != core && !ring && !(o instanceof com.superorbs.overlay.MinimapBlockOverlay))
				continue;
			var at = spot(o);
			o.getBounds().setLocation(at);
			var at2 = (Graphics2D) g.create();
			at2.translate(at.x, at.y);
			var d = o.render(at2);
			at2.dispose();
			o.getBounds().setSize(d == null ? new Dimension() : d);
		}
		for (Overlay o : new ArrayList<>(managed))
			if ("SuperOrbsPresentation".equals(o.getName()))
				o.render(g);
		g.dispose();
	}

	void frames()
	{
		for (int i = 0; i < 5; i++)
			frame();
	}

	/** Any interface closes (a bank, a shop): the plugin lays its widgets out again. */
	void closeAnInterface()
	{
		p.onWidgetClosed(new WidgetClosed(InterfaceID.BANKMAIN, 0, true));
		frames();
	}

	void state(GameState s)
	{
		when(client.getGameState()).thenReturn(s);
		var e = new net.runelite.api.events.GameStateChanged();
		e.setGameState(s);
		if (on)
			p.onGameStateChanged(e);
	}

	/** The game lays the interface out again (toplevel_redraw), our hooks around it. */
	void gameLayout()
	{
		if (!on)
		{
			container.parent.gameLayout();
			return;
		}
		var pre = mock(ScriptPreFired.class, withSettings().stubOnly());
		when(pre.getScriptId()).thenReturn(907);
		p.onScriptPreFired(pre);
		container.parent.gameLayout();
		p.onScriptPostFired(new ScriptPostFired(907));
	}

	/** One of the game's orb scripts runs between two frames (here the special attack orb's, as on an equipment change). */
	void orbScript()
	{
		p.onScriptPostFired(new ScriptPostFired(2069));
	}

	OrbGroupOverlay group()
	{
		for (Overlay o : managed)
			if (o instanceof OrbGroupOverlay)
				return (OrbGroupOverlay) o;
		throw new AssertionError("no group");
	}

	/** Alt + press at from, moved to to in steps and let go; button 3 is the reset click (not moved). */
	void altMouse(Point from, Point to, int button)
	{
		var canvas = new java.awt.Canvas();
		int held = MouseEvent.ALT_DOWN_MASK | (button == 3 ? MouseEvent.BUTTON3_DOWN_MASK : MouseEvent.BUTTON1_DOWN_MASK);
		p.singleDrag().hotkey().hotkeyPressed();
		p.singleDrag().mousePressed(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 0, held, from.x, from.y, 1, false, button));
		frame();
		for (int i = 1; i <= 4 && button == 1; i++)
		{
			p.singleDrag().mouseDragged(new MouseEvent(canvas, MouseEvent.MOUSE_DRAGGED, 0, held, from.x + (to.x - from.x) * i / 4, from.y + (to.y - from.y) * i / 4, 1, false, 1));
			frame();
		}
		p.singleDrag().mouseReleased(new MouseEvent(canvas, MouseEvent.MOUSE_RELEASED, 0, MouseEvent.ALT_DOWN_MASK, to.x, to.y, 1, false, button));
		p.singleDrag().hotkey().hotkeyReleased();
		frames();
	}

	/** Alt-drag of the minimap (our own drag) so its round map's top-left corner is asked to go to x, y. */
	void dragMinimapTo(int x, int y)
	{
		var from = new Point((int) mask.bounds().getCenterX(), (int) mask.bounds().getCenterY());
		altMouse(from, new Point(from.x + x - mask.bounds().x, from.y + y - mask.bounds().y), 1);
	}
}
