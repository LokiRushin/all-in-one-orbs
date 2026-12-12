package com.superorbs;

import com.superorbs.overlay.OrbBounds;
import java.awt.Point;

final class ReviewFrameFixture
{
	private ReviewFrameFixture()
	{
	}

	static GameToScreen productionGame(SuperOrbsConfig config, int x, int y)
	{
		GameToScreen game = GameToScreen.positioned(config);
		game.productionOrder = true;
		game.overlays().stream().filter(OrbBounds.class::isInstance).findFirst().get()
			.setPreferredLocation(new Point(x, y));
		return game;
	}
}
