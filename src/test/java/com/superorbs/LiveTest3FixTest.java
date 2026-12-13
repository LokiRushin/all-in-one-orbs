package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.layout.Arrangement;
import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbBounds;
import com.superorbs.overlay.OrbGroupOverlay;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.After;
import org.junit.Test;

/** Live test 3: the real click buttons are 50 x 26, so rings need 51 px between centres and may never blink back. */
public class LiveTest3FixTest
{
	@After
	public void clear()
	{
		System.clearProperty(Failsafe.PROPERTY);
	}

	private static GameToScreen owners(Object... more)
	{
		Object[] kv = new Object[6 + more.length];
		System.arraycopy(new Object[] {"arrangement", Arrangement.ROW, "gap", 12, "scalePercent", 100}, 0, kv, 0, 6);
		System.arraycopy(more, 0, kv, 6, more.length);
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.EVERYTHING, kv));
		for (Overlay o : g.overlays())
		{
			if (o instanceof OrbBounds)
			{
				o.setPreferredLocation(new Point(10, 10));
			}
		}
		return g;
	}

	private static void steady(GameToScreen g, String what, boolean hpButton, boolean specButton)
	{
		for (int i = 0; i < 300; i++)
		{
			Frame f = g.frame();
			if (i < 3)
			{
				continue;
			}
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(what + " frame " + i + ": " + o + " drawn", f.drawn(o));
				assertFalse(what + " frame " + i + ": " + o + " game orb hidden under it", f.gameOrbVisible(o));
				Rectangle ring = f.canvas.get(o);
				Point c = g.buttonCentre(o);
				assertEquals(what + " " + o + " button on the ring", Math.round(ring.getCenterX()), c.x, 1);
				assertEquals(what + " " + o + " button on the ring", Math.round(ring.getCenterY()), c.y, 1);
				// tester 2026-12-12: the ring's top edge is on the game's button now (the whole face is), so it clicks
				// like the middle; a hidden button's face is consumed, never walks
				Point top = new Point((int) Math.round(ring.getCenterX()), (int) Math.round(ring.getCenterY()) - ring.height / 2 + 1);
				boolean live = o == Orb.HP ? hpButton : o == Orb.SPEC ? specButton : true;
				assertEquals(what + " " + o + " the top edge", !live, g.plugin.clickGuard().wouldReachTheWorld(top));
				// a hidden button (Cure, spec without a special) is no click target: a press there is consumed, not a hidden action
				assertEquals(what + " " + o + " the middle", !live, g.plugin.clickGuard().wouldReachTheWorld(c));
			}
		}
	}

	@Test
	public void theOwnersLayoutKeepsAllFourRingsSteady()
	{
		GameToScreen g = owners();
		g.frame();
		steady(g, "no special, not poisoned", false, false);
	}

	@Test
	public void theHiddenCureButtonCounts()
	{
		GameToScreen g = owners();
		g.hpButtonShown(true);
		g.frame();
		steady(g, "poisoned", true, false);
	}

	@Test
	public void theSpecButtonWithAndWithoutASpecial()
	{
		for (boolean shown : new boolean[] {false, true})
		{
			GameToScreen g = owners();
			g.wear(shown ? ItemID.DRAGON_DAGGER : ItemID.ABYSSAL_WHIP, -1).specButtonShown(shown);
			g.frame();
			steady(g, "spec button " + shown, false, shown);
		}
	}

	@Test
	public void closeRowGapsEverywhereKeepVerifiedClickTargets()
	{
		for (int pct : new int[] {60, 100, 150, 200})
		{
			GameToScreen game = owners("scalePercent", pct, "gap", 20);
			game.writesStick = true;
			double previous = Double.POSITIVE_INFINITY;
			for (int gap : new int[] {20, 12, 5, 0})
			{
				game.written.put("gap", gap);
				game.frame();
				Frame frame = game.frame();
				List<Rectangle> rings = new ArrayList<>(frame.canvas.values());
				assertEquals("scale " + pct + ", gap " + gap, 4, rings.size());
				double step = rings.get(1).getCenterX() - rings.get(0).getCenterX();
				assertTrue(step < previous);
				previous = step;
				for (Orb orb : Orb.STATUS_ORBS)
				{
					assertEquals(OwnerRound1Test.centre(frame.canvas.get(orb)), game.buttonCentre(orb));
				}
			}
		}
	}

	@Test
	public void aColumnNeedsOnlyTheRingsOwnRoom()
	{
		GameToScreen g = owners("arrangement", Arrangement.COLUMN, "gap", 0);
		g.frame();
		Frame f = g.frame();
		List<Rectangle> rings = new ArrayList<>(f.canvas.values());
		double d = Math.abs(rings.get(1).getCenterY() - rings.get(0).getCenterY());
		assertTrue("centres " + d, d >= 37 && d < 51);
	}

	// ---- an orb handed back for placement stays handed back: no ring, not even for one frame ----

	@Test
	public void twoRingsOnOneSpotAreMovedApartAndNeverBlink()
	{
		// (until owner round 1 the later of two stacked single rings was handed back for good; now it is drawn at the
		// nearest free spot, A1) every ring is ours within a few frames and stays ours, frame after frame
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false));
		for (Overlay o : g.overlays())
		{
			if (o instanceof OrbBounds)
			{
				o.setPreferredLocation(new Point(10, 10));
			}
		}
		// (the harness's first frames drew the singles unplaced, all at 0,0: the later ones were handed back then and
		// come back once the dry run has passed for RETRY_AFTER_FRAMES frames)
		for (int i = 0; i < SuperOrbsPlugin.RETRY_AFTER_FRAMES + 10; i++)
		{
			g.frame();
		}
		for (int i = 0; i < 600; i++)
		{
			Frame f = g.frame();
			int n = 0;
			for (Overlay ov : g.overlays())
			{
				if (ov instanceof OrbBounds)
				{
					Orb o = ((OrbBounds) ov).anchorOrb();
					assertTrue("frame " + i + ": " + o + " drawn", f.drawn(o));
					assertFalse("frame " + i + ": " + o + " game orb hidden", f.gameOrbVisible(o));
					n++;
				}
			}
			assertTrue("two or more stacked rings", n >= 2);
		}
	}

	@Test
	public void aPlacementThatReallyFailedIsNeverRetriedOnATimer()
	{
		GameToScreen g = owners();
		for (int i = 0; i < 6; i++)
		{
			g.frame();
		}
		// another plugin pins the prayer box 20 px off its ring: our position is ignored, so the check after placing fails
		com.superorbs.nativeorbs.Fake box = g.gameOrb(Orb.PRAYER)[0];
		box.stuck = true;
		box.relX += 20;
		int drawn = 0;
		for (int i = 0; i < 400; i++)
		{
			Frame f = g.frame();
			drawn += f.drawn(Orb.PRAYER) ? 1 : 0;
			if (i >= 5)
			{
				assertFalse("frame " + i + ": the ring blinked back", f.drawn(Orb.PRAYER));
				assertTrue("frame " + i + " game orb", f.gameOrbVisible(Orb.PRAYER));
			}
		}
		assertTrue("at most the failing frames drew it: " + drawn, drawn <= 3);
	}
}
