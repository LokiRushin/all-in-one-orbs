package com.superorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import net.runelite.api.Prayer;
import org.junit.Test;

public class FlickLineTimingTest
{
	@Test
	public void prayerOffBetweenTicksFinishesOneSweep()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "flickLineAlways", false));
		game.at(1000).tick();
		game.pray(Prayer.PROTECT_FROM_MELEE).after(90).frame();
		assertFalse(Double.isNaN(game.lastState(Orb.PRAYER).flickLineProgress));
		game.pray().after(150).frame();
		assertFalse(Double.isNaN(game.lastState(Orb.PRAYER).flickLineProgress));
		game.at(1600).tick().frame();
		assertTrue(Double.isNaN(game.lastState(Orb.PRAYER).flickLineProgress));
	}
}
