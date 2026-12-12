package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbBounds;
import java.awt.Point;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

public class XpOrbRecoveryTest
{
	@Test
	public void togglingXpDropsRetriesTheRebuiltLayoutWithoutTheQuietWait()
	{
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		game.productionOrder = true;
		game.overlays().stream().filter(o -> o instanceof OrbBounds).findFirst().get()
			.setPreferredLocation(new Point(80, 160));
		game.frame();
		game.frame();
		for (int enabled : new int[] {1, 0})
		{
			game.plugin.onScriptPreFired(new ScriptPreFired(ScriptID.TOPLEVEL_REDRAW));
			game.gameOrb(Orb.PRAYER)[0].stuck = true;
			game.plugin.onScriptPostFired(new ScriptPostFired(ScriptID.TOPLEVEL_REDRAW));
			GameToScreen.Frame handedBack = game.frame();
			assertFalse(handedBack.drawn(Orb.PRAYER));
			assertTrue(game.gameOrbVisibleNow(Orb.PRAYER));
			game.gameOrb(Orb.PRAYER)[0].stuck = false;
			game.varbit(VarbitID.XPDROPS_ENABLED, enabled);
			game.plugin.onScriptPostFired(new ScriptPostFired(ScriptID.ORBS_UPDATE_RUNENERGY));
			GameToScreen.Frame owned = game.frame();
			assertTrue("the first frame of the rebuilt layout draws Prayer", owned.drawn(Orb.PRAYER));
			assertFalse(game.gameOrbVisibleNow(Orb.PRAYER));
			assertEquals(OwnerRound1Test.centre(owned.canvas.get(Orb.PRAYER)), game.buttonCentre(Orb.PRAYER));
		}
	}
}
