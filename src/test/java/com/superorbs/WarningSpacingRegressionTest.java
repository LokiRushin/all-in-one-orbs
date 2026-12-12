package com.superorbs;

import static org.junit.Assert.*;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import java.awt.Rectangle;
import org.junit.Test;

import static com.superorbs.ReviewFrameFixture.productionGame;

public class WarningSpacingRegressionTest
{
	@Test
	public void zeroGapLeavesRoomForBothWarningRimsInA200PercentColumn()
	{
		GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL, "gap", 0, "scalePercent", 200,
			"arrangement", com.superorbs.layout.Arrangement.COLUMN, "lowHpRim", true, "lowPrayerRim", true), 80, 160);
		try
		{
			game.hp(5, 99).prayer(5, 99);
			game.frame();
			GameToScreen.Frame frame = game.frame();
			Rectangle hp = frame.canvas.get(Orb.HP);
			Rectangle prayer = frame.canvas.get(Orb.PRAYER);
			double distance = prayer.getCenterY() - hp.getCenterY();
			assertTrue(distance >= 2 * com.superorbs.render.OrbPainter.outerReach(hp.width / 2));
		}
		finally
		{
			game.shutDown();
		}
	}
}
