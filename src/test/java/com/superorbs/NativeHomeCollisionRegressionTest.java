package com.superorbs;

import static org.junit.Assert.*;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbBounds;
import java.awt.Point;
import org.junit.Test;

import static com.superorbs.ReviewFrameFixture.productionGame;

public class NativeHomeCollisionRegressionTest
{
	@Test
	public void replacementDoesNotCoverAnUnownedPrayersButton()
	{
		GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL, "orbEnabled_PRAYER", false,
			"orbEnabled_RUN", false, "orbEnabled_SPEC", false), 80, 160);
		try
		{
			Point prayer = game.buttonCentre(Orb.PRAYER);
			int pad = com.superorbs.render.OrbPainter.pad(1.0);
			game.overlays().stream().filter(OrbBounds.class::isInstance).findFirst().get()
				.setPreferredLocation(new Point(prayer.x - pad, prayer.y - pad));
			game.hpButtonShown(false);
			game.frame();
			GameToScreen.Frame collision = game.frame();
			assertTrue(collision.gameOrbVisible(Orb.PRAYER));
			assertEquals(prayer, game.buttonCentre(Orb.PRAYER));
			assertFalse("the guard must leave native quick prayers clickable", game.plugin.clickGuard().wouldReachTheWorld(prayer));
			assertFalse("HP cannot cover native Prayer", collision.drawn(Orb.HP));
		}
		finally
		{
			game.shutDown();
		}
	}
}
