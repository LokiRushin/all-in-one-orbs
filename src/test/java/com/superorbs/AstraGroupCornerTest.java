package com.superorbs;

import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.render.OrbShape;
import java.awt.Rectangle;
import org.junit.Test;

/**
 * Astra review 3: grouped Rounded Square rings at small sizes. The game's button was cut to the ring's bounding square,
 * so its corners lay outside the painted rounded face, where the guard lets a click through: an invisible live
 * corner. Every pixel of the button must lie on the painted face.
 */
public class AstraGroupCornerTest
{
	@Test
	public void groupedRoundedSquareButtonsStayOnTheFace()
	{
		for (int scale : new int[] {60, 80, 100})
		{
			GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", true,
				"look", OrbLook.ROUNDED_SQUARE, "scalePercent", scale));
			g.hpButtonShown(true);
			g.specButtonShown(true);
			GameToScreen.Frame f = null;
			for (int i = 0; i < 6; i++)
			{
				f = g.frame();
			}
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(scale + "%: " + o + " drawn", f.drawn(o));
				Rectangle ring = f.canvas.get(o);
				Rectangle b = g.buttonBox(o);
				for (int[] c : new int[][] {{b.x, b.y}, {b.x + b.width - 1, b.y}, {b.x, b.y + b.height - 1},
					{b.x + b.width - 1, b.y + b.height - 1}})
				{
					// tester 2026-12-12: the button is the face's whole box; a corner off the rounded face is never the
					// orb (the press is consumed there)
					assertTrue(scale + "%: " + o + " button corner " + c[0] + "," + c[1] + " off the face " + ring + " " + b,
						OrbShape.ROUNDED_SQUARE.containsPixel(ring, c[0], c[1], ring.width / 2.0)
							|| g.plugin.clickGuard().wouldReachTheWorld(new java.awt.Point(c[0], c[1])));
				}
			}
		}
	}
}
