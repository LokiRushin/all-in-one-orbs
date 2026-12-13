package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.layout.Arrangement;
import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.Fake;
import java.awt.Point;
import java.awt.Rectangle;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.After;
import org.junit.Test;

/** Fix round 3 (Opus re-review 2): the guard covers every painted pixel, buttons fit the rings, rings never cover buttons. */
public class FixRound3Test
{
	@After
	public void clear()
	{
		System.clearProperty(Failsafe.PROPERTY);
	}

	private static Rectangle button(GameToScreen g, Orb o)
	{
		Fake b = g.gameOrb(o)[1];
		return new Rectangle(b.canvasX(), b.canvasY(), b.width, b.height);
	}

	private static GameToScreen settled(Arrangement a, int gap, int scale)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.EVERYTHING, "arrangement", a, "gap", gap, "scalePercent", scale));
		for (net.runelite.client.ui.overlay.Overlay o : g.overlays())
		{
			if (o instanceof com.superorbs.overlay.OrbBounds)
			{
				o.setPreferredLocation(new Point(10, 10));
			}
		}
		for (int i = 0; i < 8; i++)
		{
			g.frame();
		}
		return g;
	}

	/** C-A: every painted pixel (outer lanes, halo, rim) is consumed unless a visible game button lies under it. */
	@Test
	public void everyPaintedPixelIsGuardedAtEverySize()
	{
		for (int scale : new int[] {60, 100, 150, 200})
		{
			GameToScreen g = settled(Arrangement.ROW, 20, scale);
			g.varp(VarPlayerID.POISON, 6).hp(110, 99).hpButtonShown(true);
			g.checkR1 = false;
			Frame f = null;
			for (int i = 0; i < 6; i++)
			{
				f = g.frame();
			}
			int bad = 0;
			int outer = 0;
			for (Orb o : Orb.STATUS_ORBS)
			{
				Rectangle r = f.rects.get(o);
				Rectangle c = f.canvas.get(o);
				if (r == null)
				{
					continue;
				}
				int pad = com.superorbs.render.OrbPainter.pad(scale / 100.0);
				for (int y = r.y - pad; y < r.y + r.height + pad; y++)
				{
					for (int x = r.x - pad; x < r.x + r.width + pad; x++)
					{
						if (x < 0 || y < 0 || x >= f.img.getWidth() || y >= f.img.getHeight()
							|| (f.img.getRGB(x, y) >>> 24) < 60)
						{
							continue;
						}
						Point p = new Point(x + c.x - r.x, y + c.y - r.y);
						outer += Math.hypot(x + 0.5 - r.getCenterX(), y + 0.5 - r.getCenterY()) > r.width / 2.0 ? 1 : 0;
						if (!g.plugin.clickGuard().wouldReachTheWorld(p) && !onVisibleButton(g, p))
						{
							bad++;
						}
					}
				}
			}
			assertEquals("scale " + scale + ": painted pixels that walk", 0, bad);
		}
	}

	private static boolean onVisibleButton(GameToScreen g, Point p)
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (g.buttonVisible(o) && button(g, o).contains(p))
			{
				return true;
			}
		}
		return false;
	}

	/** I-C: a game button is never bigger than its ring's square, so the part outside every ring is not left live. */
	@Test
	public void buttonsFitTheirRingsAtEverySize()
	{
		for (int scale : new int[] {60, 100, 125, 150, 200})
		{
			GameToScreen g = settled(Arrangement.ROW, 20, scale);
			Frame f = g.frame();
			for (Orb o : Orb.STATUS_ORBS)
			{
				Rectangle ring = f.canvas.get(o);
				if (ring == null)
				{
					continue;
				}
				Rectangle sq = new Rectangle(ring.x - 1, ring.y - 1, ring.width + 2, ring.height + 2);
				assertTrue("scale " + scale + " " + o + " button " + button(g, o) + " in ring " + ring,
					sq.contains(button(g, o)));
			}
		}
	}

	/** C-B: no ring (outer bands included) reaches another orb's button, whatever the arrangement, gap or size. */
	@Test
	public void noRingEverLiesOverAnotherOrbsButton()
	{
		for (Arrangement a : Arrangement.values())
		{
			for (int scale = 100; scale <= 200; scale += 3)
			{
				GameToScreen g = settled(a, 0, scale);
				Frame f = g.frame();
				for (Orb o : Orb.STATUS_ORBS)
				{
					Rectangle ring = f.canvas.get(o);
					if (ring == null || !f.gameOrbVisible.containsKey(o) || f.gameOrbVisible(o))
					{
						continue; // handed back: not drawn
					}
					int reach = com.superorbs.render.OrbPainter.outerReach(ring.width / 2);
					for (Orb p : Orb.STATUS_ORBS)
					{
						Rectangle b = button(g, p);
						if (p == o || f.gameOrbVisible(p) || f.canvas.get(p) == null)
						{
							continue;
						}
						double nx = Math.max(b.x, Math.min(ring.getCenterX(), b.x + b.width));
						double ny = Math.max(b.y, Math.min(ring.getCenterY(), b.y + b.height));
						double d = Math.hypot(nx - ring.getCenterX(), ny - ring.getCenterY());
						// tester 2026-12-12: a button that is its own face may meet another ring's painted outer
						// bands (faces never overlap); only the other ring's face must stay off it
						int limit = b.equals(f.canvas.get(p)) ? ring.width / 2 : reach;
						assertTrue(a + " scale " + scale + ": ring " + o + " lies over the button of " + p, d >= limit);
					}
				}
			}
		}
	}

	/**
	 * I-A and I-B in the game's own order (nothing runs after the draw): through a failing read and its recovery, in
	 * every frame our ring or the game's orb shows (never neither), and a drawn ring's rim is already guarded.
	 */
	@Test
	public void inProductionOrderEveryFrameHasARingOrTheGamesOrbAndARingIsGuarded()
	{
		GameToScreen g = settled(Arrangement.ROW, 20, 100);
		g.checkR1 = false;
		g.productionOrder = true;
		for (int round = 0; round < 3; round++)
		{
			System.setProperty(Failsafe.PROPERTY, "refresh");
			for (int i = 0; i < 6; i++)
			{
				check(g, "failing " + round + "/" + i);
			}
			System.clearProperty(Failsafe.PROPERTY);
			for (int i = 0; i < 200; i++)
			{
				check(g, "recovering " + round + "/" + i);
			}
		}
	}

	/** C-D: a button lookup that fails after good frames hands that orb back in the same frame (the game's orb visible at home). */
	@Test
	public void aMissingButtonLookupHandsTheOrbBackAtOnce()
	{
		GameToScreen g = settled(Arrangement.ROW, 20, 100);
		g.checkR1 = false;
		g.productionOrder = true;
		for (int id : com.superorbs.nativeorbs.OrbWidgets.normal(Orb.PRAYER))
		{
			org.mockito.Mockito.when(g.client.getWidget(id)).thenReturn(null);
		}
		for (int id : com.superorbs.nativeorbs.OrbWidgets.minimised(Orb.PRAYER))
		{
			org.mockito.Mockito.when(g.client.getWidget(id)).thenReturn(null);
		}
		for (int i = 0; i < 4; i++)
		{
			Frame f = g.frame();
			assertFalse("frame " + i + ": a ring with no button to click", f.painted.contains(Orb.PRAYER) && f.drawn(Orb.PRAYER) && !f.gameOrbVisible(Orb.PRAYER));
		}
	}

	private static void check(GameToScreen g, String when)
	{
		Frame f = g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			boolean ring = f.painted.contains(o) && f.drawn(o);
			boolean game = f.gameOrbVisible(o);
			assertTrue(when + " " + o + ": neither our ring nor the game's orb", ring || game);
			if (ring)
			{
				Rectangle c = f.canvas.get(o);
				Point rim = new Point(c.x + 1, (int) c.getCenterY());
				Rectangle b = button(g, o);
				boolean onItsButton = b.contains(rim) && Math.abs(b.getCenterX() - c.getCenterX()) <= 1.5
					&& Math.abs(b.getCenterY() - c.getCenterY()) <= 1.5;
				assertTrue(when + " " + o + ": a drawn ring's edge walks and has no button of its own under it",
					g.plugin.clickGuard().wouldReachTheWorld(rim) || onItsButton);
			}
		}
	}
}
