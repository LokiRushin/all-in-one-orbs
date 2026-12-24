package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import net.runelite.api.GameState;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.stretchedmode.TranslateMouseListener;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

/**
 * Owner live check 2026-12-12: with ALL his saved keys (Main profile: plugin settings, our drag and canvas anchors,
 * RuneLite's spots and origins of every overlay of ours and of its own minimap), every control's face lands where
 * the published build (8183087) drew it. The expected rectangles come from running this same test on 8183087.
 */
public class OwnerMainGoldenTest
{
	static final int[][] CANVASES = {{822, 508}, {1260, 700}};

	/** Each control's face per canvas, from 8183087 ("orb x y w h", or "orb -" when not drawn). */
	static final String[] GOLDEN = {
		"822x508 COMPASS 532 298 32 32",
		"822x508 HP 591 316 29 136",
		"822x508 HP.game false",
		"822x508 PRAYER 561 366 29 136",
		"822x508 PRAYER.game false",
		"822x508 RUN 720 308 100 16",
		"822x508 RUN.game false",
		"822x508 SPEC 620 308 100 16",
		"822x508 SPEC.game false",
		"822x508 WORLD_MAP -",
		"822x508 XP_ORB 268 197 32 32",
		"1260x700 COMPASS 751 394 32 32",
		"1260x700 HP 1029 412 29 136",
		"1260x700 HP.game false",
		"1260x700 PRAYER 1029 558 29 136",
		"1260x700 PRAYER.game false",
		"1260x700 RUN 1158 404 100 16",
		"1260x700 RUN.game false",
		"1260x700 SPEC 1058 404 100 16",
		"1260x700 SPEC.game false",
		"1260x700 WORLD_MAP -",
		"1260x700 XP_ORB 487 293 32 32"
	};

	static Properties keys() throws Exception
	{
		return keys("owner-main-layout.properties");
	}

	static Properties keys(String file) throws Exception
	{
		Properties p = new Properties();
		try (InputStream in = OwnerMainGoldenTest.class.getResourceAsStream(file))
		{
			p.load(in);
		}
		return p;
	}

	static Object typed(Class<?> t, String v)
	{
		if (t == boolean.class)
		{
			return Boolean.valueOf(v);
		}
		if (t == int.class)
		{
			return Integer.valueOf(v);
		}
		if (t == double.class)
		{
			return Double.valueOf(v);
		}
		if (t == String.class)
		{
			return v;
		}
		if (t == Color.class)
		{
			return new Color(Integer.parseInt(v), true);
		}
		if (t.isEnum())
		{
			for (Object c : t.getEnumConstants())
			{
				if (((Enum<?>) c).name().equals(v))
				{
					return c;
				}
			}
		}
		return null;
	}

	static GameToScreen game(Properties keys, int w, int h) throws ReflectiveOperationException
	{
		List<Object> kv = new ArrayList<>();
		for (String k : keys.stringPropertyNames())
		{
			if (!k.startsWith("superorbs."))
			{
				continue;
			}
			String name = k.substring("superorbs.".length());
			for (Method m : SuperOrbsConfig.class.getMethods())
			{
				if (m.getName().equals(name) && m.getParameterCount() == 0)
				{
					Object v = typed(m.getReturnType(), keys.getProperty(k));
					if (v != null)
					{
						kv.add(name);
						kv.add(v);
					}
				}
			}
		}
		MouseManager mouse = GameToScreen.mouseManager();
		GameToScreen game = new GameToScreen(Cfg.with(kv.toArray()), g ->
		{
			g.positionOverlays = true;
			g.plugin.mouseManager = mouse;
		});
		try
		{
			java.lang.reflect.Field f = GameToScreen.class.getField("saveWritesSpots");
			f.setBoolean(game, true);
		}
		catch (ReflectiveOperationException absentInTheOldHarness)
		{
			// 8183087's harness: RuneLite's saveOverlay wrote nothing there, and nothing of ours called it
		}
		game.productionOrder = true;
		game.writesStick = true;
		game.frameImageWidth = w;
		game.frameImageHeight = h;
		game.resizeCanvas(w, h);
		when(game.client.getRealDimensions()).thenReturn(new Dimension(w, h));
		// his profile is from before RuneLite's box became the face: no marker yet (the new harness answers "1")
		when(game.configManager.getConfiguration(org.mockito.ArgumentMatchers.eq("superorbs"),
			org.mockito.ArgumentMatchers.endsWith("FaceBox"))).thenReturn(null);
		for (String k : keys.stringPropertyNames())
		{
			String v = keys.getProperty(k);
			int dot = k.indexOf('.');
			String group = k.substring(0, dot);
			String key = k.substring(dot + 1);
			if ("superorbs".equals(group) && !key.endsWith("Anchor") && !key.endsWith("FaceBox"))
			{
				continue;
			}
			when(game.configManager.getConfiguration(group, key)).thenReturn(v);
			if (key.endsWith("_preferredLocation"))
			{
				String[] xy = v.split(":");
				when(game.configManager.getConfiguration(group, key, Point.class))
					.thenReturn(new Point(Integer.parseInt(xy[0]), Integer.parseInt(xy[1])));
			}
		}
		return game;
	}

	/** RuneLite loads each of our overlays' saved spot and origin (OverlayManager.loadOverlay). */
	static void runeLiteLoads(GameToScreen game, Properties keys)
	{
		for (Overlay ov : game.overlays())
		{
			String name = ov.getName();
			String at = keys.getProperty("runelite." + name + "_preferredLocation");
			if (at == null)
			{
				continue;
			}
			String[] xy = at.split(":");
			ov.setPreferredLocation(new Point(Integer.parseInt(xy[0]), Integer.parseInt(xy[1])));
			String ox = keys.getProperty("runelite." + name + "_originX", "LEFT");
			String oy = keys.getProperty("runelite." + name + "_originY", "TOP");
			game.origin.put(ov, () -> new Point("RIGHT".equals(ox) ? game.canvasW : "CENTER".equals(ox) ? game.canvasW / 2 : 0,
				"BOTTOM".equals(oy) ? game.canvasH : "CENTER".equals(oy) ? game.canvasH / 2 : 0));
		}
	}

	static Map<String, String> faces(int w, int h) throws Exception
	{
		Properties keys = keys();
		GameToScreen game = game(keys, w, h);
		Map<String, String> out = new TreeMap<>();
		try
		{
			new MapControlsGameToScreenTest.Controls(game, false);
			game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			runeLiteLoads(game, keys);
			GameToScreen.Frame f = null;
			for (int i = 0; i < 30; i++)
			{
				f = game.frame();
			}
			for (Orb o : Orb.values())
			{
				Rectangle r = f.canvas.get(o);
				out.put(o.name(), r == null || !f.drawn(o) ? "-" : r.x + " " + r.y + " " + r.width + " " + r.height);
			}
			for (Orb o : Orb.STATUS_ORBS)
			{
				out.put(o.name() + ".game", String.valueOf(f.gameOrbVisible(o)));
			}
		}
		finally
		{
			game.shutDown();
		}
		return out;
	}

	/**
	 * Owner live 2026-12-12: right-clicking our XP control (his keys: "Right-click Show/Hide minimap" off) showed only
	 * the game's entries. Hide XP orb is there anyway (that setting is about the minimap entries).
	 */
	@Test
	public void hideXpOrbIsOnTheXpControlWithHisKeys() throws Exception
	{
		Properties keys = keys();
		GameToScreen game = game(keys, 822, 508);
		try
		{
			new MapControlsGameToScreenTest.Controls(game, false);
			game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			runeLiteLoads(game, keys);
			net.runelite.client.eventbus.EventBus events = new net.runelite.client.eventbus.EventBus();
			events.register(game.plugin);
			GameToScreen.Frame f = null;
			for (int i = 0; i < 30; i++)
			{
				f = game.frame();
			}
			Rectangle xp = f.canvas.get(Orb.XP_ORB);
			assertTrue("XP drawn " + f.canvas, f.drawn(Orb.XP_ORB));
			FakeMenu menu = new FakeMenu(game.client);
			menu.hover(game.client, (int) xp.getCenterX(), (int) xp.getCenterY(), "Show", "Setup");
			events.post(new net.runelite.api.events.ClientTick());
			events.post(new net.runelite.api.events.PostMenuSort());
			menu.open = true;
			events.post(new net.runelite.api.events.MenuOpened());
			List<String> options = menu.topToBottom();
			assertTrue("Hide XP orb on the XP control " + options, options.contains("Hide XP orb"));
			assertTrue("no minimap entry (switched off) " + options, !options.contains("Show minimap"));
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void everyFaceWhereThePublishedBuildDrewIt() throws Exception
	{
		Map<String, String> want = new TreeMap<>();
		for (String g : GOLDEN)
		{
			String[] p = g.split(" ", 3);
			want.put(p[0] + " " + p[1], p[2]);
		}
		StringBuilder got = new StringBuilder();
		List<String> wrong = new ArrayList<>();
		for (int[] c : CANVASES)
		{
			for (Map.Entry<String, String> e : faces(c[0], c[1]).entrySet())
			{
				String key = c[0] + "x" + c[1] + " " + e.getKey();
				got.append("\t\t\"").append(key).append(' ').append(e.getValue()).append("\",\n");
				String w = want.get(key);
				if (w != null && !close(w, e.getValue()))
				{
					wrong.add(key + ": want " + w + ", got " + e.getValue());
				}
			}
		}
		System.err.println("GOLDEN\n" + got);
		assertEquals("faces away from the published build's", new ArrayList<String>(), wrong);
	}

	/** Same, within 1 px per coordinate. */
	static boolean close(String a, String b)
	{
		if (a.equals(b))
		{
			return true;
		}
		String[] x = a.split(" ");
		String[] y = b.split(" ");
		if (x.length != 4 || y.length != 4)
		{
			return false;
		}
		for (int i = 0; i < 4; i++)
		{
			if (Math.abs(Integer.parseInt(x[i]) - Integer.parseInt(y[i])) > 1)
			{
				return false;
			}
		}
		return true;
	}

	private static final java.awt.Canvas MOUSE = new java.awt.Canvas();

	private static java.awt.event.MouseEvent mouse(int type, Point at, int button)
	{
		return new java.awt.event.MouseEvent(MOUSE, type, 0, java.awt.event.InputEvent.ALT_DOWN_MASK,
			(int) Math.ceil(at.x * 1.5), (int) Math.ceil(at.y * 1.5), 1, false, button);
	}

	private static GameToScreen.Frame ready(GameToScreen game)
	{
		GameToScreen.Frame f = game.frame();
		for (int i = 0; i < 4; i++)
		{
			f = game.frame();
		}
		return f;
	}

	/** Press on {@code from}, drag to {@code to}, release there, with the drag key held (as the owner does). */
	private static GameToScreen.Frame drop(GameToScreen game, Point from, Point to)
	{
		com.superorbs.overlay.SingleOrbDrag drag = game.plugin.singleDrag();
		drag.hotkey().hotkeyPressed();
		MouseManager manager = game.plugin.mouseManager;
		assertTrue(manager.processMousePressed(mouse(java.awt.event.MouseEvent.MOUSE_PRESSED, from,
			java.awt.event.MouseEvent.BUTTON1)).isConsumed());
		assertTrue(manager.processMouseDragged(mouse(java.awt.event.MouseEvent.MOUSE_DRAGGED, to,
			java.awt.event.MouseEvent.NOBUTTON)).isConsumed());
		game.frame();
		assertTrue(manager.processMouseReleased(mouse(java.awt.event.MouseEvent.MOUSE_RELEASED, to,
			java.awt.event.MouseEvent.BUTTON1)).isConsumed());
		game.frame();
		ready(game);
		drag.hotkey().hotkeyReleased();
		return ready(game);
	}

	private static Point mid(Rectangle r)
	{
		return new Point((int) r.getCenterX(), (int) r.getCenterY());
	}

	/** His layout on this canvas, settled. */
	private static GameToScreen his(int w, int h) throws Exception
	{
		return his(keys(), w, h);
	}

	private static GameToScreen his(Properties keys, int w, int h) throws Exception
	{
		GameToScreen game = game(keys, w, h);
		stretched(game, w, h);
		// Stretched Mode starts after the orbs, before login, with no intervening plugin notification.
		game.plugin.mouseManager.registerMouseListener(0, new TranslateMouseListener(game.client));
		new MapControlsGameToScreenTest.Controls(game, false);
		game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
		runeLiteLoads(game, keys);
		game.gameState(GameState.LOGGED_IN);
		for (int i = 0; i < 30; i++)
		{
			game.frame();
		}
		return game;
	}

	/** His stretched mode: "Resizable scaling" 50 %, so each game pixel is 1.5 pixels on screen. */
	private static void stretched(GameToScreen game, int w, int h)
	{
		when(game.client.isStretchedEnabled()).thenReturn(true);
		when(game.client.getStretchedDimensions()).thenReturn(new Dimension(w * 3 / 2, h * 3 / 2));
	}

	/**
	 * Owner live 2026-12-12: "doesn't go down all the way to the bottom". With his keys, the prayer bar dragged from
	 * mid-screen to past the canvas bottom ended flush under the HP bar, 4 px above the bottom (the snap to the HP
	 * bar's bottom won). Canvas edges win: past (or near) an edge, the face goes flush to it; same on every side.
	 */
	@Test
	public void prayerDraggedPastAnyCanvasEdgeEndsFlushWithIt() throws Exception
	{
		int w = 1260;
		int h = 676;
		GameToScreen game = his(w, h);
		try
		{
			GameToScreen.Frame f = ready(game);
			Rectangle hp = f.canvas.get(Orb.HP);
			f = drop(game, mid(f.canvas.get(Orb.PRAYER)), new Point(w / 2, h / 2));
			f = drop(game, mid(f.canvas.get(Orb.PRAYER)), new Point(hp.x + hp.width / 2, h + 40));
			Rectangle p = f.canvas.get(Orb.PRAYER);
			assertEquals("past the bottom: face bottom on the canvas bottom " + p + " hp " + hp, h, p.y + p.height);
			f = drop(game, mid(p), new Point(w / 2, -40));
			p = f.canvas.get(Orb.PRAYER);
			assertEquals("past the top " + p, 0, p.y);
			f = drop(game, mid(p), new Point(-40, h / 2));
			p = f.canvas.get(Orb.PRAYER);
			assertEquals("past the left " + p, 0, p.x);
			f = drop(game, mid(p), new Point(w + 40, h - 100));
			p = f.canvas.get(Orb.PRAYER);
			assertEquals("past the right " + p, w, p.x + p.width);
			// near (not past) the bottom, beside the HP bar's bottom: the canvas edge still wins
			f = drop(game, mid(p), new Point(hp.x + hp.width / 2, h - 3 - p.height / 2));
			p = f.canvas.get(Orb.PRAYER);
			assertEquals("3 px above the bottom: flush " + p, h, p.y + p.height);
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Owner live 2026-12-12: the compass dropped near the corner where his spec bar's left end meets his HP bar's top
	 * stayed a few pixels off both. A drop within about 12 on-screen pixels (8 game pixels at his 50 % scaling) of the
	 * pocket lands flush on both axes.
	 */
	@Test
	public void compassDroppedNearTheSpecHpPocketLandsFlushOnBoth() throws Exception
	{
		for (int off : new int[]{0, 3, 8})
		{
			GameToScreen game = his(1260, 700);
			try
			{
				GameToScreen.Frame f = ready(game);
				Rectangle spec = f.canvas.get(Orb.SPEC);
				Rectangle hp = f.canvas.get(Orb.HP);
				Rectangle comp = f.canvas.get(Orb.COMPASS);
				Rectangle want = new Rectangle(spec.x - comp.width, hp.y - comp.height, comp.width, comp.height);
				f = drop(game, mid(comp), new Point(mid(want).x - off, mid(want).y - off));
				assertEquals("off " + off + ": flush on both", want, f.canvas.get(Orb.COMPASS));
				assertEquals("spec never moves", spec, f.canvas.get(Orb.SPEC));
				assertEquals("hp never moves", hp, f.canvas.get(Orb.HP));
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/**
	 * Owner live check of 0c21213 with his CURRENT Main keys: the compass, up and left of the pocket between his HP bar's
	 * top and his spec bar's left end, moved (+16, +16) game px (24 logical at his 50 % scaling) lands flush in the
	 * pocket; a drop overlapping the HP bar goes to a free flush spot, never back where it came from.
	 */
	@Test
	public void compassMovedIntoThePocketWithHisCurrentKeysLandsFlush() throws Exception
	{
		int[][] moves = {{16, 16}, {14, 14}, {18, 18}, {30, 40}};
		for (int[] m : moves)
		{
			GameToScreen game = his(keys("owner-main-now.properties"), 1260, 700);
			try
			{
				GameToScreen.Frame f = ready(game);
				Rectangle comp = f.canvas.get(Orb.COMPASS);
				Rectangle hp = f.canvas.get(Orb.HP);
				Rectangle spec = f.canvas.get(Orb.SPEC);
				Point from = mid(comp);
				f = drop(game, from, new Point(from.x + m[0], from.y + m[1]));
				Rectangle at = f.canvas.get(Orb.COMPASS);
				String move = "move " + m[0] + "," + m[1] + " from " + comp + " to " + at;
				assertTrue(move + " drawn", f.drawn(Orb.COMPASS));
				assertTrue(move + ": never back where it came from", !at.equals(comp));
				assertEquals(move + ": HP never moves", hp, f.canvas.get(Orb.HP));
				assertEquals(move + ": spec never moves", spec, f.canvas.get(Orb.SPEC));
				for (Orb o : Orb.values())
				{
					Rectangle other = f.canvas.get(o);
					assertTrue(move + " clear of " + o, o == Orb.COMPASS || other == null || !other.intersects(at));
				}
				if (m[0] < 20)
				{
					assertEquals(move + ": in the pocket", new Rectangle(spec.x - at.width, hp.y - at.height, at.width,
						at.height), at);
				}
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/** Every control's face with these keys on this canvas, stretched 50 % and logged in (as the owner runs it). */
	static Map<String, String> liveFaces(String file, int w, int h) throws Exception
	{
		GameToScreen game = his(keys(file), w, h);
		Map<String, String> out = new TreeMap<>();
		try
		{
			GameToScreen.Frame f = ready(game);
			for (Orb o : Orb.values())
			{
				Rectangle r = f.canvas.get(o);
				out.put(o.name(), r == null || !f.drawn(o) ? "-" : r.x + " " + r.y + " " + r.width + " " + r.height);
			}
		}
		finally
		{
			game.shutDown();
		}
		return out;
	}

	/**
	 * Owner live 2026-12-13, his Main keys of that night (owner-main-live.properties; bars 36/35 wide, face-format
	 * anchors), stretched 50 % and logged in. 1280x679 is the game area of his maximised client when he placed them
	 * (measured in the live shot of 60d9129: 3840x2038 screen pixels, 3 per game pixel): every face exactly where
	 * 60d9129 (Plugin Hub PR #22344) drew it, from running this same test there.
	 */
	static final String[] GOLDEN_LIVE = {
		"1280x679 COMPASS 1046 375 32 32",
		"1280x679 HP 1043 407 36 136",
		"1280x679 PRAYER 1043 543 35 136",
		"1280x679 RUN 1178 372 102 35",
		"1280x679 SPEC 1078 372 100 35",
		"1280x679 WORLD_MAP -",
		"1280x679 XP_ORB -"
	};

	@Test
	public void everyFaceWhere60d9129DrewItWithHisLiveKeys() throws Exception
	{
		Map<String, String> got = new TreeMap<>();
		for (Map.Entry<String, String> e : liveFaces("owner-main-live.properties", 1280, 679).entrySet())
		{
			got.put("1280x679 " + e.getKey(), e.getValue());
		}
		List<String> wrong = new ArrayList<>();
		for (String g : GOLDEN_LIVE)
		{
			String[] p = g.split(" ", 3);
			String now = got.remove(p[0] + " " + p[1]);
			if (!p[2].equals(now))
			{
				wrong.add(p[0] + " " + p[1] + ": want " + p[2] + ", got " + now);
			}
		}
		assertEquals("faces away from 60d9129's (exact)", new ArrayList<String>(), wrong);
		assertTrue("every face has a golden value " + got, got.isEmpty());
	}

	private static final Orb[] HIS_FACES = {Orb.PRAYER, Orb.HP, Orb.COMPASS, Orb.SPEC, Orb.RUN};
	/** Each of {@link #HIS_FACES} from the prayer bar's corner, as he placed them (1280x679). */
	private static final int[][] FROM_PRAYER = {{0, 0}, {0, -136}, {3, -168}, {35, -171}, {135, -171}};

	/** What is wrong with his five faces on this canvas (empty: all as he placed them, prayer directly under HP). */
	private static List<String> columnFaults(GameToScreen.Frame f, String canvas)
	{
		List<String> wrong = new ArrayList<>();
		Rectangle prayer = f.canvas.get(Orb.PRAYER);
		Rectangle hp = f.canvas.get(Orb.HP);
		if (prayer == null || hp == null || !f.drawn(Orb.PRAYER) || !f.drawn(Orb.HP))
		{
			wrong.add(canvas + ": HP or prayer not drawn");
			return wrong;
		}
		if (prayer.x != hp.x || prayer.y != hp.y + hp.height)
		{
			wrong.add(canvas + ": prayer " + prayer + " not directly under HP " + hp);
		}
		for (int i = 0; i < HIS_FACES.length; i++)
		{
			Rectangle r = f.canvas.get(HIS_FACES[i]);
			if (r == null || !f.drawn(HIS_FACES[i]) || r.x - prayer.x != FROM_PRAYER[i][0] || r.y - prayer.y != FROM_PRAYER[i][1])
			{
				wrong.add(canvas + ": " + HIS_FACES[i] + " " + r + " moved against prayer " + prayer);
			}
			for (int j = 0; r != null && j < i; j++)
			{
				Rectangle other = f.canvas.get(HIS_FACES[j]);
				if (other != null && other.intersects(r))
				{
					wrong.add(canvas + ": " + HIS_FACES[i] + " " + r + " on " + HIS_FACES[j] + " " + other);
				}
			}
		}
		return wrong;
	}

	private static GameToScreen.Frame resize(GameToScreen game, int w, int h)
	{
		game.frames.clear();
		stretched(game, w, h);
		game.frameImageWidth = w;
		game.frameImageHeight = h;
		game.resizeCanvas(w, h);
		when(game.client.getRealDimensions()).thenReturn(new Dimension(w, h));
		return ready(game);
	}

	/**
	 * Owner live 2026-12-13: his window came back 6 game pixels shorter (1273x673) after a system upgrade and the
	 * prayer bar jumped one column left of the HP bar, in 60d9129 too: HP hung on the canvas centre and prayer on its
	 * bottom, so they met only at heights 679-680. Faces placed flush together stay so on every canvas: a login on any
	 * size puts prayer directly under HP, with the other three where he put them against it.
	 */
	@Test
	public void hisFacesStayTogetherAtLoginOnAnyCanvas() throws Exception
	{
		List<String> wrong = new ArrayList<>();
		for (int[] c : new int[][]{{1273, 673}, {1260, 700}, {1920, 1009}, {822, 508}, {800, 600}, {2560, 1100},
			{1280, 678}, {1280, 680}, {1280, 681}})
		{
			GameToScreen game = his(keys("owner-main-live.properties"), c[0], c[1]);
			try
			{
				wrong.addAll(columnFaults(ready(game), c[0] + "x" + c[1]));
			}
			finally
			{
				game.shutDown();
			}
		}
		assertEquals(new ArrayList<String>(), wrong);
	}

	/** The same while the window is resized: widths 800-2560, heights 600-1100 (both parities, every one near his own). */
	@Test
	public void hisFacesStayTogetherWhileTheWindowIsResized() throws Exception
	{
		List<Integer> heights = new ArrayList<>();
		for (int h = 600; h <= 1100; h += 7)
		{
			heights.add(h);
		}
		for (int h = 670; h <= 684; h++)
		{
			heights.add(h);
		}
		heights.add(1100);
		List<String> wrong = new ArrayList<>();
		for (int w : new int[]{800, 1273, 1280, 1920, 2560})
		{
			GameToScreen game = his(keys("owner-main-live.properties"), 1280, 679);
			try
			{
				for (int h : heights)
				{
					wrong.addAll(columnFaults(resize(game, w, h), w + "x" + h));
				}
			}
			finally
			{
				game.shutDown();
			}
		}
		assertEquals(wrong.size() + " canvases wrong, first " + (wrong.isEmpty() ? "" : wrong.get(0)), 0, wrong.size());
	}

	/**
	 * A face resized until it is flush against another joins it like a dropped one. His keys without what proves where
	 * they were saved (so the login joins nothing): the prayer bar's top pulled 10 px down and back up under the HP
	 * bar, and the stack stays together when the window changes height.
	 */
	@Test
	public void aFaceResizedFlushAgainstTheStackStaysWithIt() throws Exception
	{
		Properties profile = keys("owner-main-live.properties");
		for (Orb o : HIS_FACES)
		{
			profile.remove("superorbs.SuperOrbs" + o + "CanvasAnchor");
		}
		GameToScreen game = his(profile, 1280, 679);
		try
		{
			assertEquals(new ArrayList<String>(), columnFaults(ready(game), "1280x679"));
			assertTrue("nothing joined at login " + game.written, !game.written.containsKey("SuperOrbsHPDragAnchor"));
			Overlay bar = BarsGameToScreenTest.single(game, Orb.PRAYER);
			Rectangle start = game.frame().canvas.get(Orb.PRAYER);
			for (int down : new int[]{10, 0})
			{
				int moved = start.y + down - game.frame().canvas.get(Orb.PRAYER).y;
				bar.setPreferredSize(new Dimension(start.width, start.height - down));
				bar.getPreferredLocation().translate(0, moved);
				for (int i = 0; i <= SuperOrbsPlugin.RESIZE_SETTLE_FRAMES + 1; i++)
				{
					game.frame();
				}
				assertEquals(new Rectangle(start.x, start.y + down, start.width, start.height - down),
					game.frame().canvas.get(Orb.PRAYER));
			}
			List<String> wrong = new ArrayList<>();
			for (int h : new int[]{720, 640, 673, 679})
			{
				wrong.addAll(columnFaults(resize(game, 1280, h), "1280x" + h));
			}
			assertEquals(new ArrayList<String>(), wrong);
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * The launches after the one that joined them: the keys that launch wrote (the stack hung on the bottom with
	 * prayer) give his look again at 1280x679 exactly, keep the stack together on any other canvas, and are not
	 * written again.
	 */
	@Test
	public void hisFacesStayTogetherOnTheNextLaunchToo() throws Exception
	{
		List<String> wrong = new ArrayList<>();
		for (int[] first : new int[][]{{1280, 679}, {1273, 673}, {1920, 1009}})
		{
			Properties profile = keys("owner-main-live.properties");
			GameToScreen game = his(profile, first[0], first[1]);
			try
			{
				ready(game);
				assertTrue("joined on the first launch " + game.written.keySet(),
					String.valueOf(game.written.get("SuperOrbsHPDragAnchor")).startsWith("END,END,"));
				game.written.forEach((k, v) -> profile.setProperty("superorbs." + k, v.toString()));
				for (Orb o : HIS_FACES)
				{
					Point at = game.configManager.getConfiguration("runelite", "SuperOrbs" + o + "_preferredLocation", Point.class);
					if (at != null)
					{
						profile.setProperty("runelite.SuperOrbs" + o + "_preferredLocation", at.x + ":" + at.y);
					}
				}
			}
			finally
			{
				game.shutDown();
			}
			for (int[] c : new int[][]{{1280, 679}, {1273, 673}, {1920, 1009}, {800, 600}})
			{
				String canvas = first[0] + "x" + first[1] + " then " + c[0] + "x" + c[1];
				GameToScreen next = his(profile, c[0], c[1]);
				try
				{
					GameToScreen.Frame f = ready(next);
					wrong.addAll(columnFaults(f, canvas));
					for (String g : c[1] == 679 ? GOLDEN_LIVE : new String[0])
					{
						String[] p = g.split(" ", 3);
						Rectangle r = f.canvas.get(Orb.valueOf(p[1]));
						String now = r == null || !f.drawn(Orb.valueOf(p[1])) ? "-" : r.x + " " + r.y + " " + r.width + " " + r.height;
						if (!p[2].equals(now))
						{
							wrong.add(canvas + " " + p[1] + ": want " + p[2] + ", got " + now);
						}
					}
					for (Map.Entry<String, Object> w : next.written.entrySet())
					{
						if (w.getKey().endsWith("DragAnchor"))
						{
							wrong.add(canvas + ": wrote " + w.getKey() + "=" + w.getValue() + " again");
						}
					}
				}
				finally
				{
					next.shutDown();
				}
			}
		}
		assertEquals(new ArrayList<String>(), wrong);
	}

	/**
	 * A face dropped flush against his stack joins it: the compass taken out and put back in the pocket between the
	 * spec bar's end and the HP bar's top is still there after the window changes height.
	 */
	@Test
	public void aFaceDroppedFlushAgainstTheStackStaysWithIt() throws Exception
	{
		GameToScreen game = his(keys("owner-main-live.properties"), 1280, 679);
		try
		{
			GameToScreen.Frame f = ready(game);
			Rectangle pocket = f.canvas.get(Orb.COMPASS);
			f = drop(game, mid(pocket), new Point(640, 340));
			assertTrue("taken out " + f.canvas.get(Orb.COMPASS), !f.canvas.get(Orb.COMPASS).intersects(pocket));
			f = drop(game, mid(f.canvas.get(Orb.COMPASS)), mid(pocket));
			assertEquals("back in the pocket", pocket, f.canvas.get(Orb.COMPASS));
			List<String> wrong = new ArrayList<>();
			for (int h : new int[]{720, 640, 673, 679})
			{
				wrong.addAll(columnFaults(resize(game, 1280, h), "1280x" + h));
			}
			assertEquals(new ArrayList<String>(), wrong);
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void nativeCentres() throws Exception
	{
		for (boolean owner : new boolean[]{false, true})
		{
			Properties p = keys("owner-main-now.properties");
			p.setProperty("superorbs.hideWorldMap", "false");
			p.setProperty("superorbs.hideXpOrb", "false");
			p.setProperty("superorbs.orbEnabled_WORLD_MAP", "true");
			p.setProperty("superorbs.orbEnabled_XP_ORB", "true");
			GameToScreen game = owner ? his(p, 1260, 676) : new GameToScreen(new SuperOrbsConfig() {});
			try
			{
				if (!owner)
				{
					new MapControlsGameToScreenTest.Controls(game, false);
				}
				GameToScreen.Frame frame = ready(game);
				// Captured before removing the faces, with both controls visible.
				for (Orb orb : new Orb[]{Orb.WORLD_MAP, Orb.XP_ORB})
				{
					boolean map = orb == Orb.WORLD_MAP;
					Point expected = owner ? new Point(map ? 950 : 792, map ? 214 : 325) : new Point(map ? 279 : 330, 24);
					Rectangle slot = frame.canvas.get(orb);
					assertEquals(expected, new Point(slot.x + slot.width / 2, slot.y + slot.height / 2));
					Rectangle button = game.client.getWidget(map ? net.runelite.api.gameval.InterfaceID.Orbs.WORLDMAP
						: net.runelite.api.gameval.InterfaceID.Orbs.XP_DROPS).getBounds();
					assertEquals(expected, new Point(button.x + button.width / 2, button.y + button.height / 2));
				}
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	@Test
	public void currentPrayerStaysBelowHpOnLogin() throws Exception
	{
		GameToScreen game = his(keys("owner-main-now.properties"), 1260, 676);
		try
		{
			GameToScreen.Frame f = ready(game);
			Rectangle hp = f.canvas.get(Orb.HP);
			Rectangle prayer = f.canvas.get(Orb.PRAYER);
			assertTrue(f.drawn(Orb.HP) && f.drawn(Orb.PRAYER));
			assertEquals(hp.x, prayer.x);
			assertEquals(hp.y + hp.height, prayer.y);
			assertEquals(676, prayer.y + prayer.height);
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void currentCompassLandsAgainstBothBarsAfterStretchedLogin() throws Exception
	{
		// The reported canvas and the first height where the old anchors already touch vertically.
		checkCompassPocket(676);
		checkCompassPocket(679);
	}

	private static void checkCompassPocket(int height) throws Exception
	{
		GameToScreen game = his(keys("owner-main-now.properties"), 1260, height);
		try
		{
			GameToScreen.Frame f = ready(game);
			Rectangle hp = f.canvas.get(Orb.HP);
			Rectangle spec = f.canvas.get(Orb.SPEC);
			Point from = mid(f.canvas.get(Orb.COMPASS));
			f = drop(game, from, new Point(from.x + 16, from.y + 16));
			Rectangle compass = f.canvas.get(Orb.COMPASS);
			assertTrue(f.drawn(Orb.COMPASS));
			assertEquals(hp, f.canvas.get(Orb.HP));
			assertEquals(spec, f.canvas.get(Orb.SPEC));
			assertEquals(spec.x, compass.x + compass.width);
			assertEquals(hp.x + hp.width, compass.x + compass.width);
			assertEquals(hp.y, compass.y + compass.height);
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void altResizeKeepsTheOppositeEdgeAcrossRestart() throws Exception
	{
		checkResize(Orb.HP, -20, 0, 20, 0);
		checkResize(Orb.HP, 0, -16, 0, 16);
		checkResize(Orb.HP, 0, 0, 20, 0);
		checkResize(Orb.HP, 0, 0, 0, -20);
	}

	@Test
	public void horizontalCornerResizeAcrossRestart() throws Exception
	{
		checkResize(Orb.RUN, -20, -12, 20, 12);
		checkResize(Orb.RUN, 12, 0, -12, 14);
	}

	@Test
	public void onlyTheMovingEdgeSnapsDuringAContinuousResize() throws Exception
	{
		Properties profile = keys("owner-main-now.properties");
		profile.setProperty("superorbs.SuperOrbsRUNDragAnchor", "START,START,36,5,F");
		GameToScreen g = his(profile, 1260, 700);
		try
		{
			Overlay bar = BarsGameToScreenTest.single(g, Orb.RUN);
			Rectangle start = ready(g).canvas.get(Orb.RUN);
			assertEquals(new Point(36, 5), start.getLocation());
			int previous = 0;
			// At 1.5x stretch the snap distance is eight game pixels. Leave the top at y=5.
			for (int delta : new int[] {20, 30, 42, 18, -10})
			{
				bar.setPreferredSize(new Dimension(start.width + delta, start.height));
				bar.getPreferredLocation().translate(previous - delta, 0);
				int x = start.x - delta <= 8 ? 0 : start.x - delta;
				Rectangle expected = new Rectangle(x, start.y, start.x + start.width - x, start.height);
				assertEquals(expected, g.frame().canvas.get(Orb.RUN));
				previous = delta;
			}
		}
		finally
		{
			g.shutDown();
		}
	}

	private static void checkResize(Orb orb, int dx, int dy, int dw, int dh) throws Exception
	{
		Properties profile = keys("owner-main-now.properties");
		if (orb == Orb.RUN)
		{
			// Give the horizontal bar space to grow in both directions.
			profile.setProperty("superorbs.SuperOrbsRUNDragAnchor", "START,START,350,300,F");
		}
		GameToScreen g = his(profile, 1260, 700);
		Rectangle expected;
		try
		{
			Rectangle start = ready(g).canvas.get(orb);
			expected = new Rectangle(start.x + dx, start.y + dy,
				start.width + dw, start.height + dh);
			Overlay bar = BarsGameToScreenTest.single(g, orb);
			bar.setPreferredSize(expected.getSize());
			bar.getPreferredLocation().translate(dx, dy);
			assertEquals("during resize", expected, g.frame().canvas.get(orb));
			for (int i = 0; i <= SuperOrbsPlugin.RESIZE_SETTLE_FRAMES; i++)
			{
				assertEquals("frame " + i, expected, g.frame().canvas.get(orb));
			}
			g.written.forEach((k, v) -> profile.setProperty("superorbs." + k, v.toString()));
			Point saved = g.configManager.getConfiguration("runelite", "SuperOrbs" + orb + "_preferredLocation", Point.class);
			assertEquals(orb == Orb.HP ? new Point(expected.x - 1260, expected.y - 700) : expected.getLocation(), saved);
			profile.setProperty("runelite.SuperOrbs" + orb + "_preferredLocation", saved.x + ":" + saved.y);
		}
		finally
		{
			g.shutDown();
		}
		GameToScreen restarted = his(profile, 1260, 700);
		try
		{
			assertEquals("restart", expected, ready(restarted).canvas.get(orb));
		}
		finally
		{
			restarted.shutDown();
		}
	}
}
