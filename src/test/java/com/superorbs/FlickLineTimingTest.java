package com.superorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import net.runelite.api.Prayer;
import org.junit.Test;

public class FlickLineTimingTest
{
	@Test
	public void prayerOffBetweenTicksFinishesOneSweep()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "flickLineAlways", false));
		game.at(1000).tick();
		game.pray(Prayer.PROTECT_FROM_MELEE).after(90).frame();
		assertFalse(Double.isNaN(game.lastState(Orb.PRAYER).flickLineProgress));
		game.pray().after(150).frame();
		assertFalse(Double.isNaN(game.lastState(Orb.PRAYER).flickLineProgress));
		game.at(1600).tick().frame();
		assertTrue(Double.isNaN(game.lastState(Orb.PRAYER).flickLineProgress));
	}

	/**
	 * Owner live test 2026-12-12: the prayer flick line draws on the Bars look too, game to screen: a prayer on, a tick,
	 * a frame half a tick later shows a line in the chosen colour across the prayer bar; "Flick line" off, none.
	 */
	@Test
	public void theFlickLineDrawsAcrossThePrayerBar()
	{
		for (boolean on : new boolean[]{true, false})
		{
			GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "look", com.superorbs.model.OrbLook.BARS,
				"flickLine", on, "flickLineColour", new java.awt.Color(0xFF2020), "groupOrbs", false));
			game.frameImageWidth = 1000;
			game.frameImageHeight = 800;
			try
			{
				for (int i = 0; i < 10; i++)
				{
					game.frame();
				}
				game.at(game.now + 1000).tick();
				game.pray(Prayer.PROTECT_FROM_MELEE).after(300);
				GameToScreen.Frame f = game.frame();
				org.junit.Assert.assertEquals(on, !Double.isNaN(game.lastState(Orb.PRAYER).flickLineProgress));
				java.awt.Rectangle face = f.canvas.get(Orb.PRAYER);
				org.junit.Assert.assertNotNull(f.canvas.toString(), face);
				// rows with the line colour anywhere across the bar (the number may sit over its middle)
				int red = 0;
				for (int y = face.y; y < face.y + face.height; y++)
				{
					for (int x = face.x; x < face.x + face.width; x++)
					{
						if ((f.img.getRGB(x, y) & 0xFFFFFF) == 0xFF2020)
						{
							red++;
							break;
						}
					}
				}
				if (on)
				{
					assertTrue("a line across the bar: " + red, red >= 1 && red <= 3);
				}
				else
				{
					org.junit.Assert.assertEquals("Flick line off: none", 0, red);
				}
			}
			finally
			{
				game.shutDown();
			}
		}
	}
}
