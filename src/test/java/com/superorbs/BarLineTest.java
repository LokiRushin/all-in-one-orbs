package com.superorbs;

import com.superorbs.model.Orb;
import java.awt.Rectangle;
import net.runelite.api.GameState;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class BarLineTest
{
	@Test
	public void savedRowStaysAlignedOnShorterCanvas() throws Exception
	{
		var keys = OwnerMainGoldenTest.keys("owner-main-live.properties");
		for (Orb o : Orb.STATUS_ORBS)
		{
			keys.setProperty("superorbs.barWidth_" + o, "32");
		}
		keys.setProperty("superorbs.SuperOrbsCOMPASSDragAnchor", "END,END,-234,-304,F");
		keys.setProperty("superorbs.SuperOrbsHPDragAnchor", "END,END,-234,-272,F");
		keys.setProperty("superorbs.SuperOrbsPRAYERDragAnchor", "END,END,-234,-136,F");
		keys.setProperty("superorbs.SuperOrbsSPECDragAnchor", "END,END,-202,-304,F");
		keys.setProperty("superorbs.SuperOrbsRUNDragAnchor", "END,CENTRE,-102,36,F");
		keys.setProperty("runelite.SuperOrbsRUN_preferredLocation", "996:375");
		keys.setProperty("superorbs.SuperOrbsRUNCanvasAnchor", "996,375,AUTO,LEFT,TOP/END,CENTRE,-102,36,F");
		var game = OwnerMainGoldenTest.game(keys, 1273, 672);
		try
		{
			new MapControlsGameToScreenTest.Controls(game, false);
			game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			OwnerMainGoldenTest.runeLiteLoads(game, keys);
			game.gameState(GameState.LOGGED_IN);
			for (int i = 0; i < 10; i++) game.frame();
			assertEquals(new Rectangle(1071, 368, 100, 32), BarsGameToScreenTest.single(game, Orb.SPEC).getBounds());
			assertEquals(new Rectangle(1171, 368, 102, 32), BarsGameToScreenTest.single(game, Orb.RUN).getBounds());
		}
		finally
		{
			game.shutDown();
		}
	}
}
