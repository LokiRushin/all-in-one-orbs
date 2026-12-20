package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.RailSide;
import com.superorbs.render.BarGeometry;
import java.awt.Rectangle;
import java.util.Map;
import org.junit.Test;

/**
 * Owner 2026-12-12: "Give the option for the bars to move their regen bars to any side, and with a 0 pixel range so
 * they can touch." Each bar's "rail side" and "rail gap" settings move its timer rail live; the face (bounds, snap,
 * canvas clamp, click area) stays exactly where and as big as it was.
 */
public class RailSettingsGameToScreenTest
{
	private static GameToScreen.Frame settled(GameToScreen g)
	{
		g.frame();
		g.frame();
		return g.frame();
	}

	private static void set(GameToScreen g, String key, Object value)
	{
		g.written.put(key, value);
		g.configChanged(key, String.valueOf(value));
	}

	@Test
	public void eachBarsRailMovesToAnySideAndTouchesWithGapZeroWhileItsFaceStays()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "look", OrbLook.BARS));
		g.writesStick = true;
		g.frameImageWidth = g.canvasW;
		g.frameImageHeight = g.canvasH;
		try
		{
			GameToScreen.Frame before = settled(g);
			Map<Orb, Rectangle> faces = new java.util.EnumMap<>(before.canvas);
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(o + " drawn", before.drawn(o));
				assertEquals(o + " today's side", BarGeometry.defaultSide(o), BarGeometry.side(g.lastState(o)));
				for (RailSide side : RailSide.values())
				{
					for (int gap : new int[]{0, 1, 5})
					{
						set(g, "railSide_" + o.name(), side);
						set(g, "railGap_" + o.name(), gap);
						GameToScreen.Frame f = settled(g);
						String at = o + " " + side + " gap " + gap;
						assertEquals(at + " side", side, g.lastState(o).railSide);
						assertEquals(at + " gap", gap, g.lastState(o).railGap);
						assertEquals(at + ": every face unchanged", faces, f.canvas);
						assertEquals(at + ": still ours", false, f.gameOrbVisible(o));
					}
				}
				set(g, "railSide_" + o.name(), BarGeometry.defaultSide(o));
				set(g, "railGap_" + o.name(), 1);
			}
			GameToScreen.Frame back = settled(g);
			assertEquals(faces, back.canvas);
			// the HP rail moved from the left to the right: the face's left and right columns swap what they show
			Rectangle hp = back.canvas.get(Orb.HP);
			int y = (int) hp.getCenterY();
			int left = back.img.getRGB(hp.x, y);
			set(g, "railSide_HP", RailSide.RIGHT);
			set(g, "railGap_HP", 0);
			GameToScreen.Frame right = settled(g);
			assertNotEquals("left column changed", left, right.img.getRGB(hp.x, y));
			assertEquals("the rail now on the right", left, right.img.getRGB(hp.x + hp.width - 1, y));
		}
		finally
		{
			g.shutDown();
		}
	}
}
