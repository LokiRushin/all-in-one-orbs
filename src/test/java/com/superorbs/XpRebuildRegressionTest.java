package com.superorbs;

import static org.junit.Assert.*;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import org.junit.Test;

import static com.superorbs.ReviewFrameFixture.productionGame;

public class XpRebuildRegressionTest
{
	@Test
	public void recoveryStillTriesOnTheFirstSafeFrameAfterTheVarbitChanges()
	{
		GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL), 80, 160);
		try
		{
			game.frame();
			assertTrue(game.frame().drawn(Orb.PRAYER));
			game.plugin.onScriptPreFired(new net.runelite.api.events.ScriptPreFired(net.runelite.api.ScriptID.TOPLEVEL_REDRAW));
			game.gameOrb(Orb.PRAYER)[0].stuck = true;
			game.plugin.onScriptPostFired(new net.runelite.api.events.ScriptPostFired(net.runelite.api.ScriptID.TOPLEVEL_REDRAW));
			game.frame();
			game.varbit(net.runelite.api.gameval.VarbitID.XPDROPS_ENABLED, 1);
			assertTrue(game.frame().gameOrbVisible(Orb.PRAYER));
			game.gameOrb(Orb.PRAYER)[0].stuck = false;
			assertTrue("the first safe frame reclaims Prayer", game.frame().drawn(Orb.PRAYER));
		}
		finally
		{
			game.shutDown();
		}
	}
}
