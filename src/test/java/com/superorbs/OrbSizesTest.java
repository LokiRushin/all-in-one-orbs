package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import java.awt.Point;
import java.awt.Rectangle;
import org.junit.Test;

/** Each orb's own size (owner request 2026-12-08): separate orbs only, a share of UI scale, kept within 60-200%. */
public class OrbSizesTest
{
	private static GameToScreen settled(Object... config)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, config));
		for (int i = 0; i < 25; i++)
		{
			g.frame();
		}
		return g;
	}

	@Test
	public void theSizeIsAShareOfUiScaleWithinThePaintersRange()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "scalePercent", 120,
			"size_PRAYER", 150, "size_RUN", 50, "size_SPEC", 200));
		try
		{
			assertEquals(120, OrbSizes.percent(g.config, Orb.HP));
			assertEquals(180, OrbSizes.percent(g.config, Orb.PRAYER));
			assertEquals(60, OrbSizes.percent(g.config, Orb.RUN)); // 60 % floor
			assertEquals(200, OrbSizes.percent(g.config, Orb.SPEC)); // 200 % ceiling
		}
		finally
		{
			g.shutDown();
		}
	}

	/**
	 * Fable review S0: with overlays positioned from the first frame (as in the real client), any one orb at 150 or
	 * 200 %, or UI scale 150 / 200 %, still leaves all four rings drawn at the default spots in every look.
	 */
	@Test
	public void everyOrbAtItsLargestSizeLeavesAllFourRingsDrawn()
	{
		java.util.List<Object[]> cases = new java.util.ArrayList<>();
		for (com.superorbs.model.OrbLook look : new com.superorbs.model.OrbLook[] {com.superorbs.model.OrbLook.RINGS,
			com.superorbs.model.OrbLook.SQUARE, com.superorbs.model.OrbLook.ROUNDED_SQUARE})
		{
			for (Orb o : Orb.STATUS_ORBS)
			{
				for (int p : new int[] {150, 200})
				{
					cases.add(new Object[] {"groupOrbs", false, "look", look, "size_" + o.name(), p});
				}
			}
			cases.add(new Object[] {"groupOrbs", false, "look", look, "scalePercent", 150});
			cases.add(new Object[] {"groupOrbs", false, "look", look, "scalePercent", 200});
		}
		for (Object[] c : cases)
		{
			GameToScreen g = settled(c);
			try
			{
				GameToScreen.Frame f = null;
				for (int i = 0; i < 60; i++)
				{
					f = g.frame();
				}
				for (Orb o : Orb.STATUS_ORBS)
				{
					assertTrue(java.util.Arrays.toString(c) + ": " + o + " drawn", f.drawn(o));
				}
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	@Test
	public void separateOrbsAreDrawnAtTheirOwnSizeWithTheirClickTargetsInside()
	{
		GameToScreen g = settled("groupOrbs", false, "size_PRAYER", 150, "size_RUN", 70);
		try
		{
			GameToScreen.Frame f = g.frame();
			Rectangle hp = f.canvas.get(Orb.HP);
			Rectangle prayer = f.canvas.get(Orb.PRAYER);
			Rectangle run = f.canvas.get(Orb.RUN);
			assertTrue("prayer bigger: " + prayer + " vs " + hp, prayer.width > hp.width * 1.3);
			assertTrue("run smaller: " + run + " vs " + hp, run.width < hp.width * 0.9);
			for (Orb o : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN})
			{
				assertTrue(o + " drawn", f.drawn(o));
				assertEquals(o + " keeps its click target", 255, g.gameOrb(o)[0].opacity);
			}
			// dragged on top of each other, the different sizes still settle apart
			for (net.runelite.client.ui.overlay.Overlay o : g.overlays())
			{
				if (o instanceof com.superorbs.overlay.SingleOrbOverlay && o.isMovable())
				{
					o.setPreferredLocation(new Point(300, 300));
				}
			}
			for (int i = 0; i < 20; i++)
			{
				f = g.frame();
			}
			java.util.List<Rectangle> rings = new java.util.ArrayList<>();
			for (Orb o : Orb.STATUS_ORBS)
			{
				if (f.drawn(o))
				{
					Rectangle r = f.canvas.get(o);
					for (Rectangle other : rings)
					{
						// the Rings look: round discs, apart when their centres are at least both radii away
						double apart = java.awt.geom.Point2D.distance(r.getCenterX(), r.getCenterY(), other.getCenterX(), other.getCenterY());
						assertTrue(o + " " + r + " apart from " + other, apart >= (r.width + other.width) / 2.0);
					}
					rings.add(r);
				}
			}
			assertTrue(rings.size() >= 3);
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void theGroupKeepsOneSize()
	{
		GameToScreen g = settled("groupOrbs", true, "size_PRAYER", 150);
		try
		{
			GameToScreen.Frame f = g.frame();
			assertEquals(f.canvas.get(Orb.HP).width, f.canvas.get(Orb.PRAYER).width);
		}
		finally
		{
			g.shutDown();
		}
	}
}
