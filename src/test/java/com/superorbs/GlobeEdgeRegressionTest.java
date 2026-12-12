package com.superorbs;

import static org.junit.Assert.*;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import java.awt.Point;
import java.awt.Rectangle;
import org.junit.Test;

import static com.superorbs.ReviewFrameFixture.productionGame;

public class GlobeEdgeRegressionTest
{
	@Test
	public void theGuardDoesNotCoverTheLiveEdgeOfTheGlobe()
	{
		GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL), 80, 160);
		try
		{
			game.frame();
			Rectangle prayer = game.frame().canvas.get(Orb.PRAYER);
			int x = (int) prayer.getCenterX();
			int y = (int) prayer.getCenterY();
			game.addWidget(net.runelite.api.gameval.InterfaceID.Orbs.WORLDMAP, x + 17, y - 5, 10, 10);
			GameToScreen.Frame edge = game.frame();
			assertFalse("the edge is an active globe control", game.plugin.clickGuard().wouldReachTheWorld(new Point(x + 18, y)));
			assertFalse(edge.drawn(Orb.PRAYER));
			assertTrue(edge.gameOrbVisible(Orb.PRAYER));
		}
		finally
		{
			game.shutDown();
		}
	}
}
