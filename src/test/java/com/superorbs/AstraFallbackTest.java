package com.superorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.overlay.SingleOrbOverlay;
import java.awt.Point;
import java.awt.Rectangle;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

/**
 * Astra review 1: when a whole presentation pass is lost every game orb comes back; one the player dragged comes back
 * at its last free ring spot. That spot can lie on another orb's game box at home (the box is wider than the ring), so
 * two game buttons competed for one click. Every game orb shown must be clear of the others.
 */
public class AstraFallbackTest
{
	@Test
	public void aDraggedOrbsFallbackNeverCoversAnotherGameOrb()
	{
		for (int dx : new int[] {-36, 36, 0})
		{
			GameToScreen g = LiveModernSpecOffTest.liveWith(false, false, new java.util.HashMap<>());
			GameToScreen.Frame f = g.frame();
			Rectangle hp = f.canvas.get(Orb.HP);
			Rectangle run = f.canvas.get(Orb.RUN);
			// prayer dragged beside the hitpoints ring (or onto the run ring's spot, dx 0); hitpoints and run unsaved
			Point drop = dx == 0 ? new Point((int) run.getCenterX(), (int) run.getCenterY())
				: new Point((int) hp.getCenterX() + dx, (int) hp.getCenterY());
			for (Overlay o : g.overlays())
			{
				if (o instanceof SingleOrbOverlay && ((SingleOrbOverlay) o).anchorOrb() == Orb.PRAYER)
				{
					((SingleOrbOverlay) o).saveDrag(drop, LiveModernSpecOffTest.CANVAS_W, LiveModernSpecOffTest.CANVAS_H);
				}
			}
			for (int i = 0; i < 10; i++)
			{
				f = g.frame();
			}
			assertTrue("prayer ours at its dragged spot", f.drawn(Orb.PRAYER));
			// the presentation pass is lost: every game orb comes back, prayer at its last free spot
			g.frameWithoutRender();
			for (Orb a : Orb.STATUS_ORBS)
			{
				assertTrue(a + " back", g.visibleAfterNoRender(a));
				for (Orb b : Orb.STATUS_ORBS)
				{
					// the game's own boxes at home already touch (2 px in the live layout): only the moved one counts
					if (a == Orb.PRAYER && b != a)
					{
						Rectangle ba = g.gameOrb(a)[0].w.getBounds();
						Rectangle bb = g.gameOrb(b)[0].w.getBounds();
						assertFalse("dx " + dx + ": " + a + "'s game orb " + ba + " on " + b + "'s " + bb, ba.intersects(bb));
					}
				}
			}
		}
	}
}
