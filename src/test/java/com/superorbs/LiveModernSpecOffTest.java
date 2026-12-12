package com.superorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.nativeorbs.NativeOrbs;
import com.superorbs.nativeorbs.StubMinimapBlock;
import com.superorbs.render.OrbShape;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/**
 * The owner's live profile of 2026-12-12 (probe run): modern resizable layout, separate rings at their default spots
 * (on the game's orbs), Rounded Square, 100 %, gap 0, detached minimap dragged down beside the orbs. The game's orb
 * boxes are the live 57 x 34 boxes, number plate on the left, stepping down and to the right; the spec orb's home lies
 * over the moved minimap, so its game orb (switched off) is shown beside it.
 */
public class LiveModernSpecOffTest
{
	static final int CANVAS_W = 850;
	static final int CANVAS_H = 450;

	static Map<Orb, Point> liveHomes()
	{
		Map<Orb, Point> homes = new EnumMap<>(Orb.class);
		homes.put(Orb.HP, new Point(749, 47));
		homes.put(Orb.PRAYER, new Point(749, 81));
		homes.put(Orb.RUN, new Point(759, 113));
		homes.put(Orb.SPEC, new Point(781, SPEC_Y));
		return homes;
	}

	static GameToScreen live(boolean group, Object... more)
	{
		return liveWith(group, true, new java.util.HashMap<>(), more);
	}

	/**
	 * @param detached the minimap block is moved down beside the orbs (the owner's profile)
	 * @param changes  settings changed later in the session: answered before the fixed ones
	 */
	static GameToScreen liveWith(boolean group, boolean detached, Map<String, Object> changes, Object... more)
	{
		Object[] base = {"groupOrbs", group, "look", OrbLook.ROUNDED_SQUARE, "scalePercent", 100, "gap", 0,
			"detachedMinimap", true};
		Object[] all = new Object[base.length + more.length];
		System.arraycopy(base, 0, all, 0, base.length);
		System.arraycopy(more, 0, all, base.length, more.length);
		detachedNow = detached;
		SuperOrbsConfig fixed = Cfg.preset(Preset.MINIMAL, all);
		SuperOrbsConfig cfg = (SuperOrbsConfig) java.lang.reflect.Proxy.newProxyInstance(SuperOrbsConfig.class.getClassLoader(),
			new Class<?>[]{SuperOrbsConfig.class}, (proxy, m, a) ->
			{
				if ((a == null || a.length == 0) && changes.containsKey(m.getName()))
				{
					return changes.get(m.getName());
				}
				try
				{
					return m.invoke(fixed, a);
				}
				catch (java.lang.reflect.InvocationTargetException e)
				{
					throw e.getCause();
				}
			});
		GameToScreen g = new GameToScreen(cfg, game ->
		{
			game.positionOverlays = true;
			game.frameImageWidth = CANVAS_W;
			game.frameImageHeight = CANVAS_H;
			game.resizeCanvas(CANVAS_W, CANVAS_H);
			game.layOutHomes(new Rectangle(700, 0, 150, 210), liveHomes());
			game.specButtonShown(true);
			game.spec(100);
			if (detached)
			{
				game.afterStartup = started -> installBlock(started);
			}
		});
		return g;
	}

	static void installBlock(GameToScreen g)
	{
		try
		{
			java.lang.reflect.Field f = SuperOrbsPlugin.class.getDeclaredField("nativeOrbs");
			f.setAccessible(true);
			// the minimap dragged down and left: its block's bounds cover the spec orb's home button
			StubMinimapBlock.install(g.plugin, (NativeOrbs) f.get(g.plugin), new StubMinimapBlock(g.client,
				parts));
		}
		catch (ReflectiveOperationException e)
		{
			throw new IllegalStateException(e);
		}
	}

	/** Top of the moved minimap block, and the spec orb's home: as live, the spec box is moved up to 781,120. */
	static final int PART_Y = 154;
	static final int SPEC_Y = 140;
	static final Rectangle PART = new Rectangle(620, PART_Y, 200, 200);
	/** Whether the game under test has the moved minimap (set per game built). */
	static boolean detachedNow;
	/** The moved minimap's parts in the game under test. */
	static List<Rectangle> parts = List.of(PART);

	static String describe(GameToScreen g, GameToScreen.Frame f)
	{
		StringBuilder b = new StringBuilder();
		for (Orb o : Orb.STATUS_ORBS)
		{
			Fake[] w = g.gameOrb(o);
			b.append(o).append(" ring=").append(f.canvas.get(o)).append(" drawn=").append(f.drawn(o))
				.append(" gameVisible=").append(f.gameOrbVisible(o)).append(" box=").append(w[0].w.getBounds()).append('\n');
		}
		return b.toString();
	}

	/** Every drawn ring is clear of every visible game orb box; no orb is neither ours nor the game's. */
	static void assertClean(GameToScreen g, GameToScreen.Frame f, String what)
	{
		g.assertGameOrbsVisibleWhenOursDidNot(f);
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (f.gameOrbVisible(o))
			{
				// shown for real: on the canvas and not behind the moved minimap
				Rectangle box = g.gameOrb(o)[0].w.getBounds();
				Rectangle button = g.gameOrb(o)[1].w.getBounds();
				assertTrue(what + ": " + o + "'s game orb off the canvas\n" + describe(g, f),
					new Rectangle(CANVAS_W, CANVAS_H).contains(box));
				if (detachedNow)
				{
					for (Rectangle part : parts)
					{
						assertFalse(what + ": " + o + "'s game orb behind the moved minimap\n" + describe(g, f),
							button.intersects(part));
					}
				}
			}
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!f.drawn(o))
			{
				continue;
			}
			Rectangle ring = f.canvas.get(o);
			int outer = com.superorbs.render.OrbPainter.outerReach(ring.width / 2);
			for (Orb other : Orb.STATUS_ORBS)
			{
				if (other != o && f.gameOrbVisible(other))
				{
					// the check's own rules: the ring's base clear of the box, its outer band clear of a shown button
					Rectangle box = g.gameOrb(other)[0].w.getBounds();
					assertFalse(what + ": " + o + "'s ring covers " + other + "'s game orb\n" + describe(g, f),
						OrbShape.ROUNDED_SQUARE.intersects(ring, box, ring.width / 2.0));
					if (g.buttonVisible(other))
					{
						Rectangle button = g.gameOrb(other)[1].w.getBounds();
						assertFalse(what + ": " + o + "'s ring band reaches " + other + "'s game button\n" + describe(g, f),
							OrbShape.ROUNDED_SQUARE.intersects(ring, button, outer));
					}
				}
			}
		}
	}

	@Test
	public void specOffKeepsTheOtherRingsOurs()
	{
		GameToScreen g = live(false, "orbEnabled_SPEC", false);
		for (int i = 0; i < 60; i++)
		{
			GameToScreen.Frame f = g.frame();
			assertClean(g, f, "frame " + i);
			for (Orb o : List.of(Orb.HP, Orb.PRAYER, Orb.RUN))
			{
				assertTrue("frame " + i + ": " + o + " drawn\n" + describe(g, f), f.drawn(o));
			}
			assertTrue(f.gameOrbVisible(Orb.SPEC));
		}
	}

	/** Each orb switched off from login, separate rings and the group, with and without the moved minimap. */
	@Test
	public void anyOrbOffKeepsTheOthersOurs()
	{
		for (boolean group : new boolean[] {false, true})
		{
			for (boolean detached : new boolean[] {true, false})
			{
				for (Orb off : Orb.STATUS_ORBS)
				{
					String what = (group ? "group" : "separate") + (detached ? ", moved minimap" : "") + ", " + off + " off";
					GameToScreen g = liveWith(group, detached, new java.util.HashMap<>(), "orbEnabled_" + off.name(), false);
					runAndCheck(g, what, off, 0);
				}
			}
		}
	}

	/** Switched off in the middle of a session: the others are ours again within a few frames, never neither. */
	@Test
	public void anyOrbSwitchedOffMidSessionKeepsTheOthersOurs()
	{
		for (boolean group : new boolean[] {false, true})
		{
			for (Orb off : Orb.STATUS_ORBS)
			{
				String what = (group ? "group" : "separate") + ", " + off + " switched off";
				Map<String, Object> changes = new java.util.HashMap<>();
				GameToScreen g = liveWith(group, true, changes);
				for (int i = 0; i < 5; i++)
				{
					GameToScreen.Frame f = g.frame();
					assertClean(g, f, what + " (before)");
					for (Orb o : Orb.STATUS_ORBS)
					{
						assertTrue(what + " before: " + o + " drawn\n" + describe(g, f), f.drawn(o));
					}
				}
				changes.put("orbEnabled_" + off.name(), false);
				g.configChanged("orbEnabled_" + off.name(), "false");
				runAndCheck(g, what, off, 4);
			}
		}
	}

	/** A ring that faults (its state cannot be made) is the game's; the other rings stay ours. */
	@Test
	public void aFaultedRingLeavesTheOthersOurs()
	{
		for (boolean group : new boolean[] {false, true})
		{
			for (boolean detached : new boolean[] {true, false})
			{
				for (Orb faulty : Orb.STATUS_ORBS)
				{
					String what = (group ? "group" : "separate") + (detached ? ", moved minimap" : "") + ", " + faulty
						+ " faulted";
					GameToScreen g = liveWith(group, detached, new java.util.HashMap<>());
					g.frame();
					g.failState(faulty);
					runAndCheck(g, what, faulty, 4);
				}
			}
		}
	}

	/** 60 frames: always clean; from frame {@code settle} on, every orb but {@code gone} is drawn by us. */
	private static void runAndCheck(GameToScreen g, String what, Orb gone, int settle)
	{
		Map<Orb, Rectangle> settled = null;
		for (int i = 0; i < 60; i++)
		{
			GameToScreen.Frame f = g.frame();
			assertClean(g, f, what + ", frame " + i);
			if (i < settle)
			{
				continue;
			}
			// once settled, the rings stay put frame after frame (no back and forth)
			if (i == settle + 4)
			{
				settled = new EnumMap<>(f.canvas);
			}
			else if (settled != null)
			{
				for (Orb o : Orb.STATUS_ORBS)
				{
					if (o != gone)
					{
						org.junit.Assert.assertEquals(what + ", frame " + i + ": " + o + " moved", settled.get(o), f.canvas.get(o));
					}
				}
			}
			for (Orb o : Orb.STATUS_ORBS)
			{
				if (o != gone)
				{
					assertTrue(what + ", frame " + i + ": " + o + " drawn\n" + describe(g, f), f.drawn(o));
				}
			}
		}
	}
	/** A faulted ring that recovers comes back on its own spot, and the others are still ours. */
	@Test
	public void aFaultedRingComesBackOnItsOwnSpot()
	{
		for (Orb faulty : Orb.STATUS_ORBS)
		{
			GameToScreen g = liveWith(false, true, new java.util.HashMap<>());
			GameToScreen.Frame f = null;
			for (int i = 0; i < 3; i++)
			{
				f = g.frame();
			}
			Rectangle home = f.canvas.get(faulty);
			g.failState(faulty);
			for (int i = 0; i < 20; i++)
			{
				assertClean(g, g.frame(), faulty + " faulted, frame " + i);
			}
			g.healState(faulty);
			for (int i = 0; i < 60; i++)
			{
				f = g.frame();
				assertClean(g, f, faulty + " healed, frame " + i);
			}
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(faulty + " healed: " + o + " drawn\n" + describe(g, f), f.drawn(o));
			}
			org.junit.Assert.assertEquals(faulty + " back on its own spot", home, f.canvas.get(faulty));
		}
	}

}
