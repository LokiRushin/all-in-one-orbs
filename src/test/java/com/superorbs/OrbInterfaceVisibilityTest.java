package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.nativeorbs.Fake;
import java.awt.Point;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

public class OrbInterfaceVisibilityTest
{
	@Test
	public void welcomeScreenWithLoadedOrbsSuppressesTheNormalAndFallbackPasses()
	{
		GameToScreen game = game();
		Fake welcome = new Fake(null, 0, 0, 600, 400);
		try
		{
			assertTrue(game.frame().drawn(Orb.HP));
			when(game.client.getWidget(InterfaceID.WelcomeScreen.UNIVERSE)).thenReturn(welcome.w);
			GameToScreen.Frame frame = game.frame();
			assertTrue(frame.canvas.isEmpty());
			assertAtHome(game);

			for (Orb orb : Orb.STATUS_ORBS)
			{
				clearInvocations(game.gameOrb(orb)[0].w);
			}
			game.skipRingOverlayRender = true;
			game.plugin.onScriptPreFired(new ScriptPreFired(907));
			game.plugin.onScriptPostFired(new ScriptPostFired(907));
			assertTrue(game.frame().canvas.isEmpty());
			assertAtHome(game);
			for (Orb orb : Orb.STATUS_ORBS)
			{
				Fake box = game.gameOrb(orb)[0];
				verify(box.w, never()).setForcedPosition(anyInt(), anyInt());
				verify(box.w, never()).setHidden(anyBoolean());
				verify(box.w, never()).setOpacity(anyInt());
			}

			welcome.hidden = true;
			game.skipRingOverlayRender = false;
			assertTrue(game.frame().drawn(Orb.HP));
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void welcomeScreenThatOpensAfterPreparationSuppressesTheFallbackPass()
	{
		GameToScreen game = game();
		Fake welcome = new Fake(null, 0, 0, 600, 400);
		welcome.hidden = true;
		when(game.client.getWidget(InterfaceID.WelcomeScreen.UNIVERSE)).thenReturn(welcome.w);
		try
		{
			assertTrue(game.frame().drawn(Orb.HP));
			game.skipRingOverlayRender = true;
			game.afterBeforeRender = () ->
			{
				welcome.hidden = false;
				WidgetLoaded loaded = new WidgetLoaded();
				loaded.setGroupId(InterfaceID.WELCOME_SCREEN);
				game.plugin.onWidgetLoaded(loaded);
			};
			assertTrue(game.frame().canvas.isEmpty());
			assertAtHome(game);
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void hiddenOrbsStayHiddenAndGetNoReplacementWhileLoggedIn()
	{
		GameToScreen game = game();
		Fake hp = game.gameOrb(Orb.HP)[0];
		try
		{
			assertTrue(game.frame().drawn(Orb.HP));
			hp.hidden = true;
			GameToScreen.Frame frame = game.frame();
			assertFalse(frame.drawn(Orb.HP));
			assertTrue(frame.drawn(Orb.PRAYER));
			assertTrue(hp.hidden);
			assertEquals(0, hp.opacity);

			hp.hidden = false;
			hp.parent.hidden = true;
			assertTrue(game.frame().canvas.isEmpty());
			assertAtHome(game);
			hp.parent.hidden = false;
			assertTrue(game.frame().drawn(Orb.HP));
		}
		finally
		{
			game.shutDown();
		}
	}

	private static GameToScreen game()
	{
		return ReviewFrameFixture.productionGame(Cfg.preset(Preset.MINIMAL, "look", OrbLook.ROUNDED_SQUARE), 120, 160);
	}

	private static void assertAtHome(GameToScreen game)
	{
		for (Orb orb : Orb.STATUS_ORBS)
		{
			Fake box = game.gameOrb(orb)[0];
			assertEquals(new Point(box.homeRelX, box.homeRelY), new Point(box.relX, box.relY));
			assertEquals(0, box.opacity);
			assertFalse(box.hidden);
		}
	}
}
