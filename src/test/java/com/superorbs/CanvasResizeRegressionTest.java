package com.superorbs;

import static org.junit.Assert.*;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbBounds;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

import static com.superorbs.ReviewFrameFixture.productionGame;

public class CanvasResizeRegressionTest
{
	@Test
	public void aSavedGroupAndSingleRingFollowCanvasAnchorsOnTheFirstFrameOfEachResize()
	{
		for (boolean grouped : new boolean[] {true, false})
		{
			GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL, "groupOrbs", grouped,
				"orbEnabled_PRAYER", false, "orbEnabled_RUN", false, "orbEnabled_SPEC", false), 390, 170);
			try
			{
				Overlay overlay = game.overlays().stream().filter(OrbBounds.class::isInstance).findFirst().get();
				size(game, 1000, 800);
				GameToScreen.Frame initial = game.frame();
				assertTrue(initial.drawn(Orb.HP));

				// RuneLite saves this drop as left/top. The overlay is nearest the horizontal centre and top edge.
				Point drop = new Point(390, 170);
				String prefix = overlay.getName();
				when(game.configManager.getConfiguration("runelite", prefix + "_preferredLocation", Point.class)).thenReturn(drop);
				when(game.configManager.getConfiguration("runelite", prefix + "_origin")).thenReturn("AUTO");
				when(game.configManager.getConfiguration("runelite", prefix + "_originX")).thenReturn("LEFT");
				when(game.configManager.getConfiguration("runelite", prefix + "_originY")).thenReturn("TOP");
				ConfigChanged saved = new ConfigChanged();
				saved.setGroup("runelite");
				saved.setKey(prefix + "_preferredLocation");
				game.plugin.onConfigChanged(saved);
				Rectangle before = game.frame().canvas.get(Orb.HP);
				assertNotNull(before);

				size(game, 700, 180);
				Rectangle clamped = game.frame().canvas.get(Orb.HP);
				assertNotNull(clamped);
				assertEquals(before.x - 150, clamped.x);
				assertTrue(clamped.y < before.y);
				assertTrue(new Rectangle(700, 180).contains(clamped));
				assertEquals(clamped.getCenterX(), game.buttonCentre(Orb.HP).x, 1);
				assertEquals(clamped.getCenterY(), game.buttonCentre(Orb.HP).y, 1);
				assertEquals(drop, overlay.getPreferredLocation());

				size(game, 1000, 800);
				assertEquals(before, game.frame().canvas.get(Orb.HP));
				org.mockito.Mockito.verify(game.configManager).setConfiguration(org.mockito.ArgumentMatchers.eq("superorbs"),
					org.mockito.ArgumentMatchers.eq(prefix + "CanvasAnchor"), org.mockito.ArgumentMatchers.anyString());
				assertTrue(game.savedOverlays.isEmpty());
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	private static void size(GameToScreen game, int width, int height)
	{
		when(game.client.getCanvasWidth()).thenReturn(width);
		when(game.client.getCanvasHeight()).thenReturn(height);
		when(game.client.getRealDimensions()).thenReturn(new Dimension(width, height));
		game.canvasW = width;
		game.canvasH = height;
	}

	@Test
	public void firstSmallerFrameHasAReachablePrayerOrb()
	{
		GameToScreen game = productionGame(Cfg.preset(Preset.MINIMAL), 740, 160);
		try
		{
			game.frame();
			assertTrue(game.frame().drawn(Orb.PRAYER));
			when(game.client.getCanvasWidth()).thenReturn(600);
			when(game.client.getRealDimensions()).thenReturn(new java.awt.Dimension(600, 800));
			game.canvasW = 600;
			GameToScreen.Frame small = game.frame();
			Rectangle prayer = small.canvas.get(Orb.PRAYER);
			assertTrue("Prayer must be at home or inside the current canvas",
				small.gameOrbVisible(Orb.PRAYER) || prayer != null && new Rectangle(600, 800).contains(prayer));
			GameToScreen.Frame settled = game.frame();
			assertTrue(settled.drawn(Orb.PRAYER));
			assertEquals(settled.canvas.get(Orb.PRAYER).getCenterX(), game.buttonCentre(Orb.PRAYER).x, 1);
		}
		finally
		{
			game.shutDown();
		}
	}
}
