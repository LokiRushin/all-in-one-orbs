package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.overlay.MinimapEyeOverlay;
import java.awt.Canvas;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

public class MinimapEyeTest
{
	@Test
	public void optionalEyeTogglesOnlyTheMinimapAndConsumesItsOwnClick()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		assertFalse(game.overlays().stream().anyMatch(o -> o instanceof MinimapEyeOverlay));
		game.writesStick = true;
		org.mockito.Mockito.doAnswer(call ->
		{
			game.written.put("hideMinimap", call.getArgument(2));
			return null;
		}).when(game.configManager).setConfiguration(org.mockito.ArgumentMatchers.eq(SuperOrbsConfig.GROUP),
			org.mockito.ArgumentMatchers.eq("hideMinimap"), org.mockito.ArgumentMatchers.any(Object.class));
		game.written.put("minimapToggleButton", true);
		when(game.client.getRealDimensions()).thenReturn(new java.awt.Dimension(480, 160));
		game.configChanged("minimapToggleButton", "true");
		com.superorbs.nativeorbs.Fake map = game.addWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP, 300, 20, 100, 100);
		when(map.w.getBounds()).thenReturn(new Rectangle(300, 20, 100, 100));
		MinimapEyeOverlay eye = (MinimapEyeOverlay) game.overlays().stream()
			.filter(o -> o instanceof MinimapEyeOverlay).findFirst().get();
		BufferedImage image = new BufferedImage(480, 160, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		try
		{
			eye.render(g);
			assertEquals(new Rectangle(274, 42, 24, 24), eye.getBounds());
			assertTrue(image.getRGB(285, 52) != 0);
			assertFalse(mouse(eye, MouseEvent.MOUSE_PRESSED, 200).isConsumed());
			assertTrue(mouse(eye, MouseEvent.MOUSE_PRESSED, 285).isConsumed());
			game.menuOpen(true);
			assertTrue(mouse(eye, MouseEvent.MOUSE_RELEASED, 285).isConsumed());
			game.runQueued();
			assertFalse(map.w.isHidden());
			game.menuOpen(false);
			assertTrue(mouse(eye, MouseEvent.MOUSE_PRESSED, 285).isConsumed());
			assertTrue(mouse(eye, MouseEvent.MOUSE_RELEASED, 285).isConsumed());
			assertTrue(mouse(eye, MouseEvent.MOUSE_CLICKED, 285).isConsumed());
			game.runQueued();
			game.frame();
			assertEquals(Boolean.TRUE, game.written.get("hideMinimap"));
			assertTrue(map.w.isHidden());
			eye.render(g);
			assertTrue(mouse(eye, MouseEvent.MOUSE_PRESSED, 285).isConsumed());
			assertTrue(mouse(eye, MouseEvent.MOUSE_RELEASED, 285).isConsumed());
			game.runQueued();
			game.frame();
			assertEquals(Boolean.FALSE, game.written.get("hideMinimap"));
			assertFalse(map.w.isHidden());
			var saved = new java.awt.Point(-100, 50);
			eye.setPreferredLocation(saved);
			eye.getBounds().setLocation(380, 50);
			g.translate(380, 50);
			assertEquals(new java.awt.Dimension(24, 24), eye.render(g));
			assertEquals(new Rectangle(380, 50, 24, 24), eye.getBounds());
			assertEquals(saved, eye.getPreferredLocation());
			assertTrue(image.getRGB(392, 62) != 0);
			assertFalse(mouse(eye, MouseEvent.MOUSE_PRESSED, 285).isConsumed());
			assertTrue(mouse(eye, MouseEvent.MOUSE_PRESSED, 392, 62).isConsumed());
			game.written.put("minimapToggleButton", false);
			game.configChanged("minimapToggleButton", "false");
			assertFalse(game.overlays().contains(eye));
		}
		finally
		{
			g.dispose();
			game.shutDown();
		}
	}

	/** Fixed mode keeps the game's own minimap, so the eye could do nothing there: no eye, and its place takes no click. */
	@Test
	public void theEyeStaysAwayInFixedModeAndComesBack()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		game.writesStick = true;
		game.written.put("minimapToggleButton", true);
		when(game.client.getRealDimensions()).thenReturn(new java.awt.Dimension(480, 160));
		game.configChanged("minimapToggleButton", "true");
		for (int id : new int[] {InterfaceID.ToplevelOsrsStretch.MINIMAP, InterfaceID.Toplevel.MINIMAP})
		{
			com.superorbs.nativeorbs.Fake map = game.addWidget(id, 300, 20, 100, 100);
			when(map.w.getBounds()).thenReturn(new Rectangle(300, 20, 100, 100));
		}
		MinimapEyeOverlay eye = (MinimapEyeOverlay) game.overlays().stream()
			.filter(o -> o instanceof MinimapEyeOverlay).findFirst().get();
		try
		{
			for (boolean resizable : new boolean[] {true, false, true, false, true})
			{
				game.resized = resizable;
				BufferedImage image = new BufferedImage(480, 160, BufferedImage.TYPE_INT_ARGB);
				Graphics2D g = image.createGraphics();
				eye.render(g);
				g.dispose();
				assertEquals("resizable " + resizable, resizable, image.getRGB(285, 52) != 0);
				assertEquals("resizable " + resizable, !resizable, eye.getBounds().isEmpty());
				assertEquals("resizable " + resizable, resizable, mouse(eye, MouseEvent.MOUSE_PRESSED, 285).isConsumed());
				mouse(eye, MouseEvent.MOUSE_RELEASED, 285);
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void hiddenMinimapKeepsEyeStableAcrossEmptyWidgetFrames()
	{
		GameToScreen game = new GameToScreen(Cfg.with("minimapToggleButton", true, "hideMinimap", true));
		when(game.client.getRealDimensions()).thenReturn(new java.awt.Dimension(480, 160));
		var map = game.addWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP, 300, 20, 100, 100);
		when(map.w.getBounds()).thenReturn(new Rectangle(300, 20, 100, 100), new Rectangle(),
			new Rectangle(301, 20, 100, 100));
		var eye = game.overlays().stream().filter(MinimapEyeOverlay.class::isInstance)
			.map(MinimapEyeOverlay.class::cast).findFirst().get();
		var g = new BufferedImage(480, 160, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			for (int i = 0; i < 3; i++)
			{
				eye.render(g);
				assertEquals(new Rectangle(274, 42, 24, 24), eye.getBounds());
			}
			assertTrue(mouse(eye, MouseEvent.MOUSE_PRESSED, 285).isConsumed());
		}
		finally
		{
			g.dispose();
			game.shutDown();
		}
	}

	/** Fable review m5: with the minimap hidden, a wider window moves the eye with the top-right corner. */
	@Test
	public void theEyeFollowsTheCornerWhenTheWindowWidensWhileTheMinimapIsHidden()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		game.writesStick = true;
		org.mockito.Mockito.doAnswer(call ->
		{
			game.written.put("hideMinimap", call.getArgument(2));
			return null;
		}).when(game.configManager).setConfiguration(org.mockito.ArgumentMatchers.eq(SuperOrbsConfig.GROUP),
			org.mockito.ArgumentMatchers.eq("hideMinimap"), org.mockito.ArgumentMatchers.any(Object.class));
		game.written.put("minimapToggleButton", true);
		when(game.client.getRealDimensions()).thenReturn(new java.awt.Dimension(480, 160));
		game.configChanged("minimapToggleButton", "true");
		com.superorbs.nativeorbs.Fake map = game.addWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP, 300, 20, 100, 100);
		when(map.w.getBounds()).thenReturn(new Rectangle(300, 20, 100, 100));
		MinimapEyeOverlay eye = (MinimapEyeOverlay) game.overlays().stream()
			.filter(o -> o instanceof MinimapEyeOverlay).findFirst().get();
		BufferedImage image = new BufferedImage(680, 160, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		try
		{
			eye.render(g);
			assertTrue(mouse(eye, MouseEvent.MOUSE_PRESSED, 285).isConsumed());
			assertTrue(mouse(eye, MouseEvent.MOUSE_RELEASED, 285).isConsumed());
			assertTrue(mouse(eye, MouseEvent.MOUSE_CLICKED, 285).isConsumed());
			game.runQueued();
			game.frame();
			assertTrue("minimap hidden", map.w.isHidden());
			// the window grows 200 px wider; the hidden minimap's widget still reports its old place
			when(game.client.getRealDimensions()).thenReturn(new java.awt.Dimension(680, 160));
			eye.render(g);
			assertFalse("the eye left its old spot", mouse(eye, MouseEvent.MOUSE_PRESSED, 285).isConsumed());
			assertTrue("the eye moved with the corner", mouse(eye, MouseEvent.MOUSE_PRESSED, 485).isConsumed());
		}
		finally
		{
			g.dispose();
			game.shutDown();
		}
	}

	@Test
	public void theEyeLeavesBothTheCompassGraphicAndItsClickAreaClear()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "minimapToggleButton", true));
		when(game.client.getRealDimensions()).thenReturn(new java.awt.Dimension(480, 180));
		game.addWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP, 300, 20, 100, 100);
		game.addWidget(InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6, 280, 18, 42, 33);
		game.addWidget(InterfaceID.ToplevelOsrsStretch.COMPASSCLICK, 280, 56, 38, 25);
		MinimapEyeOverlay eye = game.overlays().stream().filter(MinimapEyeOverlay.class::isInstance)
			.map(MinimapEyeOverlay.class::cast).findFirst().get();
		BufferedImage image = new BufferedImage(480, 180, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try
		{
			eye.render(graphics);
			assertEquals(0, image.getRGB(285, 48));
			assertEquals(0, image.getRGB(285, 70));
			assertTrue(image.getRGB(285, 100) != 0);
			assertFalse(mouse(eye, MouseEvent.MOUSE_PRESSED, 285, 48).isConsumed());
			assertFalse(mouse(eye, MouseEvent.MOUSE_PRESSED, 285, 70).isConsumed());
			assertTrue(mouse(eye, MouseEvent.MOUSE_PRESSED, 285, 100).isConsumed());
		}
		finally
		{
			graphics.dispose();
			game.shutDown();
		}
	}

	@Test
	public void visibleEyeStillConsumesThePressWhileTheNextFrameFindsItsAnchor() throws Exception
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "minimapToggleButton", true));
		when(game.client.getRealDimensions()).thenReturn(new java.awt.Dimension(480, 160));
		com.superorbs.nativeorbs.Fake map = game.addWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP, 300, 20, 100, 100);
		when(map.w.getBounds()).thenReturn(new Rectangle(300, 20, 100, 100));
		MinimapEyeOverlay eye = game.overlays().stream().filter(MinimapEyeOverlay.class::isInstance)
			.map(MinimapEyeOverlay.class::cast).findFirst().get();
		Graphics2D g = new BufferedImage(480, 160, BufferedImage.TYPE_INT_ARGB).createGraphics();
		java.util.concurrent.CountDownLatch entered = new java.util.concurrent.CountDownLatch(1);
		java.util.concurrent.CountDownLatch resume = new java.util.concurrent.CountDownLatch(1);
		Thread render = new Thread(() -> eye.render(g));
		try
		{
			eye.render(g);
			when(game.client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP)).thenAnswer(call ->
			{
				entered.countDown();
				if (!resume.await(5, java.util.concurrent.TimeUnit.SECONDS))
				{
					throw new AssertionError("Render did not resume");
				}
				return map.w;
			});
			render.start();
			assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
			javax.swing.SwingUtilities.invokeAndWait(() ->
				assertTrue(mouse(eye, MouseEvent.MOUSE_PRESSED, 285).isConsumed()));
		}
		finally
		{
			resume.countDown();
			render.join(5000);
			g.dispose();
			game.shutDown();
		}
	}

	/**
	 * Tester 2026-12-12: a right-click on the eye made it vanish (the game's menu opened under it and the eye steps away
	 * while a menu is open). The eye takes its own right-click: no menu, still drawn. And it dims under the mouse, as
	 * Compact Orbs' button does.
	 */
	@Test
	public void rightClickKeepsTheEyeAndHoverDimsIt()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		game.writesStick = true;
		game.written.put("minimapToggleButton", true);
		when(game.client.getRealDimensions()).thenReturn(new java.awt.Dimension(480, 160));
		game.configChanged("minimapToggleButton", "true");
		com.superorbs.nativeorbs.Fake map = game.addWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP, 300, 20, 100, 100);
		when(map.w.getBounds()).thenReturn(new Rectangle(300, 20, 100, 100));
		MinimapEyeOverlay eye = (MinimapEyeOverlay) game.overlays().stream()
			.filter(o -> o instanceof MinimapEyeOverlay).findFirst().get();
		try
		{
			game.mouseAt(5, 150, 0);
			BufferedImage plain = new BufferedImage(480, 160, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = plain.createGraphics();
			eye.render(g);
			g.dispose();
			assertTrue("eye drawn", plain.getRGB(285, 52) != 0);
			MouseEvent right = new MouseEvent(new Canvas(), MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON3_DOWN_MASK, 285, 52, 1,
				true, MouseEvent.BUTTON3);
			assertTrue("the eye's own right-click: no game menu", eye.mouse().mousePressed(right).isConsumed());
			assertTrue(eye.mouse().mouseReleased(new MouseEvent(new Canvas(), MouseEvent.MOUSE_RELEASED, 0, 0, 285, 52, 1,
				false, MouseEvent.BUTTON3)).isConsumed());
			MouseEvent away = new MouseEvent(new Canvas(), MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON3_DOWN_MASK, 200, 52, 1,
				true, MouseEvent.BUTTON3);
			assertFalse("a right-click elsewhere is the game's", eye.mouse().mousePressed(away).isConsumed());
			game.mouseAt(285, 52, 0);
			BufferedImage hovered = new BufferedImage(480, 160, BufferedImage.TYPE_INT_ARGB);
			g = hovered.createGraphics();
			eye.render(g);
			g.dispose();
			int a = plain.getRGB(285, 52) >>> 24;
			int b = hovered.getRGB(285, 52) >>> 24;
			assertTrue("still drawn under the mouse", b > 0);
			assertTrue("dimmed under the mouse: alpha " + a + " -> " + b, b < a);
		}
		finally
		{
			game.shutDown();
		}
	}

	private static MouseEvent mouse(MinimapEyeOverlay eye, int type, int x)
	{
		return mouse(eye, type, x, 52);
	}

	private static MouseEvent mouse(MinimapEyeOverlay eye, int type, int x, int y)
	{
		MouseEvent event = new MouseEvent(new Canvas(), type, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
		switch (type)
		{
			case MouseEvent.MOUSE_PRESSED:
				return eye.mouse().mousePressed(event);
			case MouseEvent.MOUSE_RELEASED:
				return eye.mouse().mouseReleased(event);
			default:
				return eye.mouse().mouseClicked(event);
		}
	}

	// ported from the fixes-only release (hotfix 2026-12-16)
	@Test
	public void togglingMinimapDoesNotMoveBars()
	{
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false,
			"look", com.superorbs.model.OrbLook.BARS, "minimapToggleButton", true));
		game.writesStick = true;
		try
		{
			new MapControlsGameToScreenTest.Controls(game, false);
			for (int i = 0; i < 10; i++) game.frame();
			var before = new java.util.EnumMap<>(game.frame().canvas);
			assertTrue(before.size() >= 4);
			for (boolean hide : new boolean[]{true, false})
			{
				game.written.put("hideMinimap", hide);
				game.configChanged("hideMinimap", String.valueOf(hide));
				for (int i = 0; i < 10; i++) game.frame();
				assertEquals(before, game.frame().canvas);
			}
		}
		finally
		{
			game.shutDown();
		}
	}
}
