package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.layout.Arrangement;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.nativeorbs.NativeOrbs;
import com.superorbs.nativeorbs.StubMinimapBlock;
import com.superorbs.render.OrbPainter;
import java.awt.Rectangle;
import java.awt.geom.Ellipse2D;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

/**
 * Owner 2026-12-12: with "Move orbs as a group" and Arrangement = Column the first ring sat on the game's hitpoints
 * orb and the column ran down over the detached minimap (run ring over its top edge, compass ring inside the circle).
 * The group's default spot keeps clear of the round minimap for every arrangement; spots already clear stay put.
 * Live-like geometry: the modern layout's orb boxes ({@link LiveModernSpecOffTest#liveHomes}), a 962 x 540 canvas.
 */
public class GroupClearOfMinimapTest
{
	static final int W = 962;
	static final int H = 540;
	/** the owner's detached minimap, dragged down and left of the orbs (from the live screenshot) */
	static final Rectangle DETACHED = new Rectangle(640, 153, 156, 156);
	/** the minimap in the game's own place, right of the orbs */
	static final Rectangle GAME_PLACE = new Rectangle(804, 9, 152, 152);

	static GameToScreen game(Arrangement arrangement, Rectangle minimap, boolean detached)
	{
		return game(true, arrangement, minimap, detached);
	}

	static GameToScreen game(boolean group, Arrangement arrangement, Rectangle minimap, boolean detached)
	{
		return game(group, arrangement, minimap, detached, OrbLook.ROUNDED_SQUARE, new java.util.HashMap<>());
	}

	/** @param changes settings changed later in the session (answered before the fixed ones) */
	static GameToScreen game(boolean group, Arrangement arrangement, Rectangle minimap, boolean detached, OrbLook look,
		Map<String, Object> changes)
	{
		com.superorbs.SuperOrbsConfig fixed = Cfg.preset(Preset.MINIMAL, "groupOrbs", group, "arrangement", arrangement,
			"look", look, "scalePercent", 100, "gap", 0, "detachedMinimap", detached,
			"orbEnabled_COMPASS", true, "orbEnabled_WORLD_MAP", true);
		com.superorbs.SuperOrbsConfig cfg = (com.superorbs.SuperOrbsConfig) java.lang.reflect.Proxy.newProxyInstance(
			com.superorbs.SuperOrbsConfig.class.getClassLoader(), new Class<?>[]{com.superorbs.SuperOrbsConfig.class},
			(proxy, m, a) ->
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
			game.frameImageWidth = W;
			game.frameImageHeight = H;
			game.resizeCanvas(W, H);
			game.layOutHomes(new Rectangle(700, 0, 262, 210), LiveModernSpecOffTest.liveHomes());
			if (minimap != null)
			{
				game.addWidget(InterfaceID.ToplevelPreEoc.MINIMAP, minimap.x, minimap.y, minimap.width, minimap.height);
			}
			if (detached && minimap != null)
			{
				game.afterStartup = started ->
				{
					try
					{
						java.lang.reflect.Field f = SuperOrbsPlugin.class.getDeclaredField("nativeOrbs");
						f.setAccessible(true);
						StubMinimapBlock.install(started.plugin, (NativeOrbs) f.get(started.plugin),
							new StubMinimapBlock(started.client, List.of(minimap)));
					}
					catch (ReflectiveOperationException e)
					{
						throw new IllegalStateException(e);
					}
				};
			}
		});
		return g;
	}

	static Map<Orb, Rectangle> settled(GameToScreen g)
	{
		GameToScreen.Frame f = null;
		for (int i = 0; i < 12; i++)
		{
			f = g.frame();
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " drawn " + f.canvas, f.drawn(o));
		}
		return new EnumMap<>(f.canvas);
	}

	/** The round minimap with its rim, as the code under test sees it. */
	static Ellipse2D circle(Rectangle mask)
	{
		double r = Math.min(mask.width, mask.height) / 2.0 + 4;
		return new Ellipse2D.Double(mask.getCenterX() - r, mask.getCenterY() - r, 2 * r, 2 * r);
	}

	static void assertClear(String what, Map<Orb, Rectangle> rings, Rectangle mask)
	{
		Ellipse2D c = circle(mask);
		for (Map.Entry<Orb, Rectangle> e : rings.entrySet())
		{
			Rectangle ring = e.getValue();
			int outer = OrbPainter.outerReach(ring.width / 2);
			Rectangle room = new Rectangle((int) Math.round(ring.getCenterX()) - outer,
				(int) Math.round(ring.getCenterY()) - outer, 2 * outer, 2 * outer);
			assertFalse(what + ": " + e.getKey() + " ring " + ring + " reaches the minimap " + mask + " " + rings,
				c.intersects(room));
		}
	}

	@Test
	public void everyArrangementKeepsClearOfTheDetachedMinimap()
	{
		for (Arrangement a : Arrangement.values())
		{
			Map<Orb, Rectangle> rings = settled(game(a, DETACHED, true));
			assertClear("detached, " + a, rings, DETACHED);
		}
	}

	@Test
	public void everyArrangementKeepsClearOfTheMinimapInItsOwnPlace()
	{
		for (Arrangement a : Arrangement.values())
		{
			Map<Orb, Rectangle> rings = settled(game(a, GAME_PLACE, false));
			assertClear("own place, " + a, rings, GAME_PLACE);
		}
	}

	/**
	 * A default spot already clear of the minimap does not move because of it (with the owner's detached minimap, Row
	 * stays on the hitpoints orb). In the game's own place a row from the hitpoints orb runs over the minimap: it moves.
	 */
	@Test
	public void spotsAlreadyClearStayPut()
	{
		for (Arrangement a : Arrangement.values())
		{
			for (Rectangle minimap : new Rectangle[] {DETACHED, GAME_PLACE})
			{
				Map<Orb, Rectangle> without = settled(game(a, null, false));
				boolean clear = true;
				try
				{
					assertClear("", without, minimap);
				}
				catch (AssertionError e)
				{
					clear = false;
				}
				if (a == Arrangement.ROW && minimap == DETACHED)
				{
					// the owner's profile: the row runs right from the hitpoints orb, above the dragged minimap
					assertTrue("Row's default spot is clear of the detached minimap", clear);
				}
				if (clear)
				{
					assertEquals(a + " with the minimap at " + minimap, without, settled(game(a, minimap, minimap == DETACHED)));
				}
			}
		}
	}
	/**
	 * Astra review 5: switching the look (Rings to Square, and back) changes the group's spacing and footprint; the
	 * default spot is worked out again, so it ends where a fresh start with that look puts it.
	 */
	@Test
	public void aLookChangeRecomputesTheDefaultSpot()
	{
		for (Arrangement a : Arrangement.values())
		{
			for (Rectangle minimap : new Rectangle[] {DETACHED, GAME_PLACE})
			{
				for (OrbLook[] pair : new OrbLook[][] {{OrbLook.RINGS, OrbLook.SQUARE}, {OrbLook.SQUARE, OrbLook.RINGS}})
				{
					Map<String, Object> changes = new java.util.HashMap<>();
					GameToScreen g = game(true, a, minimap, minimap == DETACHED, pair[0], changes);
					settled(g);
					changes.put("look", pair[1]);
					g.configChanged("look", pair[1].name());
					Map<Orb, Rectangle> switched = settled(g);
					Map<Orb, Rectangle> fresh = settled(game(true, a, minimap, minimap == DETACHED, pair[1],
						new java.util.HashMap<>()));
					assertEquals(a + ", " + pair[0] + " to " + pair[1] + ", minimap " + minimap, fresh, switched);
				}
			}
		}
	}
}
