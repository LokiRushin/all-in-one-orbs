package com.superorbs;

import static org.junit.Assert.*;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbBounds;
import java.awt.Point;
import org.junit.Test;

import static com.superorbs.ReviewFrameFixture.productionGame;

public class FrameHandoffRegressionTest
{
	@Test
	public void skippedRingOverlayStillPresentsPreparedPixels()
	{
		GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL), 80, 30);
		try
		{
			game.frame();
			assertTrue(game.frame().drawn(Orb.PRAYER));
			game.skipRingOverlayRender = true;
			GameToScreen.Frame skipped = game.frame();
			assertTrue(skipped.drawn(Orb.PRAYER));
			assertFalse(skipped.gameOrbVisible(Orb.PRAYER));
			java.awt.Rectangle prayer = skipped.canvas.get(Orb.PRAYER);
			assertTrue("fallback presentation puts pixels under the verified button",
				skipped.img.getRGB((int) prayer.getCenterX(), (int) prayer.getCenterY()) >>> 24 > 0);
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void preparationFailureImmediatelyGivesBackTheAffectedOrb()
	{
		GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL), 80, 160);
		try
		{
			game.frame();
			assertTrue(game.frame().drawn(Orb.PRAYER));
			game.failState(Orb.PRAYER);
			GameToScreen.Frame failed = game.frame();
			assertFalse(failed.drawn(Orb.PRAYER));
			assertTrue("the native widget must already draw in this frame", failed.gameOrbVisible(Orb.PRAYER));
			assertTrue(failed.drawn(Orb.HP));
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void firstPresentationAndWidgetHandoffHappenInTheSameFrame()
	{
		GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL), 80, 160);
		try
		{
			game.shutDown();
			game.plugin.startUp();
			game.overlays().stream().filter(OrbBounds.class::isInstance).findFirst().get()
				.setPreferredLocation(new Point(80, 160));
			boolean replaced = false;
			for (int i = 0; i < 4; i++)
			{
				GameToScreen.Frame frame = game.frame();
				assertNotEquals("exactly one Prayer orb in frame " + i, frame.drawn(Orb.PRAYER), frame.gameOrbVisible(Orb.PRAYER));
				replaced |= frame.drawn(Orb.PRAYER);
			}
			assertTrue("the replacement takes over", replaced);
		}
		finally
		{
			game.shutDown();
		}
	}
}
