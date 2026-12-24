package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.*;
import java.awt.Rectangle;
import org.junit.Test;

/**
 * "Compass face: Game's own" moves the game's compass itself (with whatever picture a resource pack gave
 * it) into the compass orb, at its own size, in every look; our art is not drawn, and everything goes back when it is off.
 */
public class OwnCompassTest
{
	private static GameToScreen.Frame settle(GameToScreen g)
	{
		GameToScreen.Frame f = null;
		for (int i = 0; i < 6; i++)
		{
			f = g.frame();
		}
		return f;
	}

	@Test
	public void theGamesCompassSitsInTheOrbAndGoesHomeAgain()
	{
		for (boolean group : new boolean[] {true, false})
		{
			for (OrbLook look : OrbLook.values())
			{
				GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "look", look, "groupOrbs", group, "hideMinimap", true));
				g.writesStick = true;
				g.frameImageWidth = g.canvasW;
				g.frameImageHeight = g.canvasH;
				try
				{
					MapControlsGameToScreenTest.Controls c = new MapControlsGameToScreenTest.Controls(g, false);
					String at = look + " group " + group;
					Rectangle home = c.compass.w.getBounds();
					GameToScreen.Frame ours = settle(g);
					assertTrue(at + ": ours by default", c.compass.hidden);
					Rectangle orb = ours.canvas.get(Orb.COMPASS);
					g.written.put("compassFace", CompassFace.OWN);
					GameToScreen.Frame f = settle(g);
					assertTrue(at + ": the orb stands: " + Failsafe.recentWarnings(), f.drawn(Orb.COMPASS));
					assertEquals(at + ": the orb did not move", orb, f.canvas.get(Orb.COMPASS));
					assertFalse(at + ": the game's compass shows", c.compass.hidden);
					Rectangle now = c.compass.w.getBounds();
					assertEquals(at + ": its own size", home.getSize(), now.getSize());
					assertEquals(at, orb.getCenterX(), now.getCenterX(), 1);
					assertEquals(at, orb.getCenterY(), now.getCenterY(), 1);
					assertNull(at + ": our art is not drawn", g.lastState(Orb.COMPASS) == null ? null : g.lastState(Orb.COMPASS).icon);
					assertEquals(at + ": nothing of ours over its middle", 0, f.img.getRGB((int) orb.getCenterX(), (int) orb.getCenterY()) >>> 24);
					g.written.put("compassFace", CompassFace.NEEDLE);
					settle(g);
					assertTrue(at + ": ours again", c.compass.hidden);
					g.written.put("compassFace", CompassFace.OWN);
					settle(g);
					g.written.put("orbEnabled_COMPASS", false);
					g.configChanged("orbEnabled_COMPASS", "false");
					settle(g);
					assertFalse(c.compass.hidden);
					assertEquals(at + ": home again", home, c.compass.w.getBounds());
				}
				finally
				{
					g.shutDown();
				}
			}
		}
	}
}
