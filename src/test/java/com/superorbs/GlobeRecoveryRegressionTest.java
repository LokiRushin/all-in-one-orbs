package com.superorbs;

import static org.junit.Assert.*;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import java.awt.Rectangle;
import org.junit.Test;

import static com.superorbs.ReviewFrameFixture.productionGame;

public class GlobeRecoveryRegressionTest
{
	@Test
	public void globeOverlapReleasesAfterTheGlobeIsGone()
	{
		GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL), 80, 160);
		try
		{
			game.frame();
			Rectangle prayer = game.frame().canvas.get(Orb.PRAYER);
			int x = (int) prayer.getCenterX();
			int y = (int) prayer.getCenterY();
			com.superorbs.nativeorbs.Fake globe = game.addWidget(net.runelite.api.gameval.InterfaceID.Orbs.WORLDMAP,
				x - 5, y - 5, 10, 10);
			game.frame();
			assertFalse(game.frame().drawn(Orb.PRAYER));
			globe.w.setHidden(true);
			GameToScreen.Frame result = null;
			for (int i = 0; i < 35; i++)
			{
				result = game.frame();
			}
			assertTrue("clear geometry releases a dry-run failure", result.drawn(Orb.PRAYER));
			assertFalse(result.gameOrbVisible(Orb.PRAYER));
		}
		finally
		{
			game.shutDown();
		}
	}
}
