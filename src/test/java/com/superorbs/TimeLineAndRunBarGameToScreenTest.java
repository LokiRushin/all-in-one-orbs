package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.*;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbState;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

/** The prayer time line and the run bar, game data in, pixels out. */
public class TimeLineAndRunBarGameToScreenTest
{
	/** Pixels below the prayer ring (where the time line goes) that differ between points only and points + time. */
	private static int timeLinePixels(IconPlace place)
	{
		BufferedImage[] shots = new BufferedImage[2];
		Rectangle ring = null;
		for (int i = 0; i < 2; i++)
		{
			GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "iconPlace", place, "flickLine", false,
				"prayerTextMode", i == 0 ? PrayerTextMode.POINTS : PrayerTextMode.TIME_LEFT));
			try
			{
				g.frameImageWidth = g.canvasW;
				g.frameImageHeight = g.canvasH;
				Scenarios.gameIcon(g, InterfaceID.Orbs.PRAYER_ICON, 0x00A0B0);
				g.hp(76, 99);
				Scenarios.praying(g);
				GameToScreen.Frame f = null;
				for (int k = 0; k < 4; k++)
				{
					f = g.frame();
				}
				assertTrue(place + " prayer drawn", f.drawn(Orb.PRAYER));
				if (i == 1)
				{
					assertTrue(place + " has a time line", g.lastState(Orb.PRAYER).secondLine.length() > 2);
				}
				ring = f.rects.get(Orb.PRAYER);
				shots[i] = f.orbImage(Orb.PRAYER, 24);
			}
			finally
			{
				g.shutDown();
			}
		}
		int n = 0;
		int from = 24 + ring.height + OrbPainter.outerMargin(ring);
		for (int y = from; y < Math.min(shots[0].getHeight(), shots[1].getHeight()); y++)
		{
			for (int x = 0; x < Math.min(shots[0].getWidth(), shots[1].getWidth()); x++)
			{
				n += shots[0].getRGB(x, y) != shots[1].getRGB(x, y) ? 1 : 0;
			}
		}
		return n;
	}

	/** Rings at 100 %, "Prayer time line: Time left", praying: the time under the ring with every icon place. */
	@Test
	public void thePrayerTimeLineShowsWithEveryIconPlace()
	{
		assertTrue("icons off", timeLinePixels(IconPlace.OFF) > 10);
		assertTrue("icon inside", timeLinePixels(IconPlace.INSIDE) > 10);
		assertTrue("icon inside at the top", timeLinePixels(IconPlace.INSIDE_TOP) > 10);
	}

	/** "Run ring: None" on the Bars look still shows how much energy is left. */
	@Test
	public void theRunBarShowsEnergyWithoutItsTimer()
	{
		Object[] kv = {"look", OrbLook.BARS, "runRingMode", RunRingMode.NONE, "showNumber_RUN", false};
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, kv));
		try
		{
			g.frameImageWidth = g.canvasW;
			g.frameImageHeight = g.canvasH;
			g.hp(76, 99).prayer(54, 99).spec(75).energy(9000, true);
			GameToScreen.Frame full = null;
			for (int i = 0; i < 4; i++)
			{
				full = g.frame();
			}
			assertTrue("the run bar is drawn", full.drawn(Orb.RUN));
			g.energy(3000, true);
			GameToScreen.Frame less = null;
			for (int i = 0; i < 4; i++)
			{
				less = g.frame();
			}
			int changed = 0;
			BufferedImage a = full.orbImage(Orb.RUN, 0);
			BufferedImage b = less.orbImage(Orb.RUN, 0);
			for (int y = 0; y < a.getHeight(); y++)
			{
				for (int x = 0; x < a.getWidth(); x++)
				{
					changed += a.getRGB(x, y) != b.getRGB(x, y) ? 1 : 0;
				}
			}
			assertTrue("the bar looks different at 90 and 30 energy", changed > 0);
		}
		finally
		{
			g.shutDown();
		}
	}


	/** The prayer orb with the run orb right under it, as separate orbs on a 955 x 504 canvas. */
	private static GameToScreen.Frame crowded(IconPlace place, PrayerTextMode mode, OrbLook look, OrbState[] state)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "iconPlace", place, "prayerTextMode", mode, "groupOrbs", false,
			"look", look, "flickLine", false, "hideMinimap", true));
		try
		{
			g.checkR1 = false;
			g.resizeCanvas(955, 504);
			g.frameImageWidth = 955;
			g.frameImageHeight = 504;
			for (net.runelite.client.ui.overlay.Overlay o : g.overlays())
			{
				if (o instanceof com.superorbs.overlay.SingleOrbOverlay)
				{
					Orb orb = ((com.superorbs.overlay.SingleOrbOverlay) o).anchorOrb();
					o.setPreferredLocation(orb == Orb.PRAYER ? new java.awt.Point(755, 83) : orb == Orb.RUN ? new java.awt.Point(772, 125)
						: new java.awt.Point(orb == Orb.HP ? 100 : 200, 300));
				}
			}
			Scenarios.gameIcon(g, InterfaceID.Orbs.PRAYER_ICON, 0x00A0B0);
			g.hp(76, 99);
			Scenarios.praying(g);
			GameToScreen.Frame f = null;
			for (int k = 0; k < 6; k++)
			{
				f = g.frame();
			}
			assertTrue(place + " both drawn", f.drawn(Orb.PRAYER) && f.drawn(Orb.RUN));
			Rectangle prayer = f.canvas.get(Orb.PRAYER);
			Rectangle run = f.canvas.get(Orb.RUN);
			assertTrue("no room for a label between them: " + prayer + " " + run, run.y - prayer.y - prayer.height < 20);
			state[0] = g.lastState(Orb.PRAYER);
			return f;
		}
		finally
		{
			g.shutDown();
		}
	}

	/** With another orb right under the prayer orb there is no room for a label: both lines are in the orb. */
	@Test
	public void theTimeLineShowsWithAnotherOrbRightBelow() throws Exception
	{
		for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.SQUARE, OrbLook.CLASSIC})
		{
			for (IconPlace place : IconPlace.values())
			{
				OrbState[] state = new OrbState[1];
				GameToScreen.Frame points = crowded(place, PrayerTextMode.POINTS, look, state);
				GameToScreen.Frame time = crowded(place, PrayerTextMode.TIME_LEFT, look, state);
				String at = look + " " + place + " " + state[0].text + " " + state[0].secondLine;
				assertTrue(at, state[0].secondLine.length() > 2);
				Rectangle r = time.canvas.get(Orb.PRAYER);
				assertEquals(at, r, points.canvas.get(Orb.PRAYER));
				int inside = 0;
				int outside = 0;
				for (int y = 0; y < 504; y++)
				{
					for (int x = 0; x < 955; x++)
					{
						if (points.img.getRGB(x, y) != time.img.getRGB(x, y))
						{
							inside += r.contains(x, y) ? 1 : 0;
							outside += r.contains(x, y) ? 0 : 1;
						}
					}
				}
				assertTrue(at + ": the time is in the orb: " + inside, inside > 40);
				assertEquals(at + ": the orb below is untouched", 0, outside);
			}
		}
	}
}
