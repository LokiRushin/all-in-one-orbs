package com.superorbs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.RimStyle;
import com.superorbs.nativeorbs.ClickGuard;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.overlay.MinimapBlockOverlay;
import com.superorbs.overlay.SingleOrbDrag;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.SpriteID;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import org.junit.Test;

public class MapControlsGameToScreenTest
{
	private static final Color NEEDLE = new Color(0xF810C0);
	private static final Canvas MOUSE = new Canvas();

	static final class Controls
	{
		final Fake compass, compassButton, globe, backing, minimap;
		final int compassButtonId, globeId;
		final Object[] compassOp = {1050, 0};
		final Object[] globeOp = {1282, 0};
		final String[] compassActions = {"Look North", "Look East", "Look South", "Look West"};
		final String[] globeActions = {"Floating world map", "Fullscreen world map"};

		Controls(GameToScreen game, boolean fixed)
		{
			this(game, fixed, null);
		}

		Controls(GameToScreen game, boolean fixed, Fake modernContainer)
		{
			boolean modern = modernContainer != null;
			compassButtonId = modern ? InterfaceID.ToplevelPreEoc.COMPASSCLICK
				: fixed ? InterfaceID.Toplevel.COMPASSCLICK : InterfaceID.ToplevelOsrsStretch.COMPASSCLICK;
			int compassId = modern ? InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6
				: fixed ? InterfaceID.Toplevel.MAPCONTAINER_GRAPHIC5 : InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6;
			globeId = modern ? InterfaceID.OrbsNomap.WORLDMAP : InterfaceID.Orbs.WORLDMAP;
			int backingId = modern ? InterfaceID.OrbsNomap.WORLDMAP_BACKING : InterfaceID.Orbs.WORLDMAP_BACKING;
			int minimapId = modern ? InterfaceID.ToplevelPreEoc.MINIMAP
				: fixed ? InterfaceID.Toplevel.MINIMAP : InterfaceID.ToplevelOsrsStretch.MINIMAP;
			compass = widget(game, modernContainer, compassId, 790, 11, 35, 35);
			compassButton = widget(game, modernContainer, compassButtonId, 788, 9, 39, 39);
			globe = widget(game, modernContainer, globeId, 938, 202, 24, 24);
			backing = widget(game, modernContainer, backingId, 934, 198, 32, 32);
			minimap = widget(game, modernContainer, minimapId, 835, 30, 152, 152);
			if (modern)
			{
				modernContainer.children = new Widget[]{compass.w, compassButton.w, globe.w, backing.w, minimap.w};
			}
			when(compass.w.getContentType()).thenReturn(1339);
			when(compassButton.w.getActions()).thenReturn(compassActions);
			when(compassButton.w.getOnOpListener()).thenReturn(compassOp);
			when(globe.w.getActions()).thenReturn(globeActions);
			when(globe.w.getOnOpListener()).thenReturn(globeOp);
			when(globe.w.getSpriteId()).thenReturn(SpriteID.MINIMAP_ORB_WORLD_MAP_PLANET);
			BufferedImage compassArt = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = compassArt.createGraphics();
			g.setColor(NEEDLE);
			g.fillRect(14, 4, 4, 11);
			g.dispose();
			when(game.spriteManager.getSprite(SpriteID.COMPASS_TEXTURE, 0)).thenReturn(compassArt);
		}

		private static Fake widget(GameToScreen game, Fake parent, int id, int x, int y, int w, int h)
		{
			return parent == null ? game.addWidget(id, x, y, w, h) : game.addWidget(parent, id, x, y, w, h);
		}

		void assertNative()
		{
			assertFalse(compass.hidden);
			assertFalse(compassButton.hidden);
			assertFalse(globe.hidden);
			assertFalse(backing.hidden);
			assertEquals(new Rectangle(788, 9, 39, 39), compassButton.w.getBounds());
			assertEquals(new Rectangle(938, 202, 24, 24), globe.w.getBounds());
			assertEquals(0, globe.opacity);
			assertFalse(compassButton.noClickThrough);
			assertFalse(globe.noClickThrough);
		}
	}

	@Test
	public void everyLookAndRimPaintsBothControlsAndKeepsTheirNativeOperationsWithMinimapHidden()
	{
		for (boolean fixed : new boolean[]{false, true})
		{
			GameToScreen game = game(fixed, false);
			try
			{
				Controls c = new Controls(game, fixed);
				game.written.put("hideMinimap", true);
				for (OrbLook look : OrbLook.values())
				{
					game.written.put("look", look);
					Integer lastEdge = null;
					for (RimStyle rim : RimStyle.values())
					{
						game.written.put("rim", rim);
						GameToScreen.Frame frame = ready(game);
						Point compassCentre = centre(frame, Orb.COMPASS);
						Point globeCentre = centre(frame, Orb.WORLD_MAP);
						assertTrue(c.minimap.hidden);
						assertTrue(c.compass.hidden);
						assertTrue(c.backing.hidden);
						assertEquals(255, c.globe.opacity);
						assertEquals(compassCentre, centre(c.compassButton.w.getBounds()));
						assertEquals(globeCentre, centre(c.globe.w.getBounds()));
						assertTrue(look + " compass face", look == OrbLook.SQUARE || look == OrbLook.ROUNDED_SQUARE
							? hasRedNorth(frame, compassCentre.x, compassCentre.y)
							: hasNeedle(frame, compassCentre.x, compassCentre.y - 5));
						Rectangle face = frame.canvas.get(Orb.COMPASS);
						int edge = frame.img.getRGB(face.x, compassCentre.y);
						if (lastEdge != null)
						{
							assertTrue(look + " " + rim, lastEdge != edge);
						}
						lastEdge = edge;
					}
					assertNativeMenu(game, c.compassButton, c.compassButtonId, c.compassActions, c.compassOp);
					assertNativeMenu(game, c.globe, c.globeId, c.globeActions, c.globeOp);
				}
				game.written.put("orbEnabled_COMPASS", false);
				game.configChanged("orbEnabled_COMPASS", "false");
				GameToScreen.Frame oneOff = ready(game);
				assertFalse(oneOff.drawn(Orb.COMPASS));
				assertTrue(oneOff.drawn(Orb.WORLD_MAP));
				game.written.put("orbEnabled_WORLD_MAP", false);
				game.configChanged("orbEnabled_WORLD_MAP", "false");
				GameToScreen.Frame nativeFrame = ready(game);
				assertFalse(nativeFrame.drawn(Orb.COMPASS));
				assertFalse(nativeFrame.drawn(Orb.WORLD_MAP));
				c.assertNative();
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	@Test
	public void compassFollowsTheGameMinimapHeading()
	{
		GameToScreen game = game(false, false);
		try
		{
			new Controls(game, false);
			when(game.client.getCameraYaw()).thenReturn(8192);
			Point at = centre(ready(game), Orb.COMPASS);
			assertTrue(hasNeedle(game.frame(), at.x, at.y - 5));
			when(game.client.getCameraYawTarget()).thenReturn(4096);
			GameToScreen.Frame quarterTurn = game.frame();
			assertTrue(hasNeedle(quarterTurn, at.x + 5, at.y));
			assertFalse(hasNeedle(quarterTurn, at.x, at.y - 5));
			when(game.client.getCameraYawTarget()).thenReturn(8192);
			assertTrue(hasNeedle(game.frame(), at.x, at.y + 5));
			when(game.client.getCameraYawTarget()).thenReturn(12288);
			assertTrue(hasNeedle(game.frame(), at.x - 5, at.y));
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void nativeCompassTextureUsesItsCentreAndPreservesItsPixelsAtEveryScale() throws java.io.IOException
	{
		GameToScreen game = game(false, false);
		try
		{
			new Controls(game, false);
			// RuneLite ships this compass texture for its 2005 interface style under the game's sprite ID.
			BufferedImage sprite = javax.imageio.ImageIO.read(net.runelite.client.game.SpriteManager.class
				.getResource("/net/runelite/client/plugins/interfacestyles/2005/169.png"));
			assertEquals(51, sprite.getWidth());
			when(game.spriteManager.getSprite(net.runelite.api.gameval.SpriteID.COMPASS, 0)).thenReturn(sprite);
			game.written.put("rim", RimStyle.DARK);
			// the square looks draw their own needle face (CompassNeedleFaceTest); the round looks keep this texture
			for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.CLASSIC})
			{
				game.written.put("look", look);
				for (int percent : new int[]{60, 100, 125, 150, 200})
				{
					game.written.put("scalePercent", percent);
					when(game.client.getCameraYawTarget()).thenReturn(0);
					GameToScreen.Frame frame = ready(game);
					int inner = frame.canvas.get(Orb.COMPASS).width / 2
						- com.superorbs.render.OrbPainter.outline(percent / 100.0);
					for (int yaw : new int[]{0, 4096, 8192, 12288})
					{
						when(game.client.getCameraYawTarget()).thenReturn(yaw);
						frame = game.frame();
						int checked = 0;
						double rotation = yaw * net.runelite.api.Perspective.UNIT14;
						for (int y = -inner + 1; y < inner - 1; y++)
						{
							for (int x = -inner + 1; x < inner - 1; x++)
							{
								if (Math.hypot(x + 0.5, y + 0.5) > inner - 1)
								{
									continue;
								}
								double sx = 25 + 17 * ((x + 0.5) * Math.cos(rotation) + (y + 0.5) * Math.sin(rotation)) / inner;
								double sy = 25 + 17 * (-(x + 0.5) * Math.sin(rotation) + (y + 0.5) * Math.cos(rotation)) / inner;
								// Java2D raster rounding can pick either neighbour on a sampling boundary.
								if (Math.abs(sx - Math.rint(sx)) < 0.02 || Math.abs(sy - Math.rint(sy)) < 0.02)
								{
									continue;
								}
								int pixel = sprite.getRGB((int) sx, (int) sy);
								if ((pixel >>> 24) == 255)
								{
									assertEquals(look + " " + percent + "% yaw " + yaw, pixel, frame.px(Orb.COMPASS, x, y));
									checked++;
								}
							}
						}
						assertTrue("native face must cover the centre of the replacement", checked > 50);
					}
				}
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void nativeCompassSurroundAndGlobePaintAreRemovedAndRestoredWithTheirOperations()
	{
		GameToScreen game = game(false, false);
		try
		{
			Controls c = new Controls(game, false);
			int coverId = InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC9;
			Fake cover = game.addWidget(coverId, 782, 3, 218, 182);
			when(cover.w.getId()).thenReturn(coverId);
			int standaloneId = InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_0;
			Fake standalone = game.addWidget(c.compass.parent, standaloneId, 786, 7, 43, 43);
			c.compass.parent.children = new Widget[]{c.compass.w, c.compassButton.w, cover.w, standalone.w};
			when(cover.w.getSpriteId()).thenReturn(net.runelite.api.gameval.SpriteID.OSRS_STRETCH_MAPSURROUND);
			when(standalone.w.getSpriteId()).thenReturn(net.runelite.api.gameval.SpriteID.COMPASS_OUTLINE);
			when(c.globe.w.getType()).thenReturn(net.runelite.api.widgets.WidgetType.GRAPHIC);
			java.util.Map<Integer, net.runelite.api.SpritePixels> overrides = new java.util.HashMap<>();
			when(game.client.getWidgetSpriteOverrides()).thenReturn(overrides);
			net.runelite.api.SpritePixels previous = org.mockito.Mockito.mock(net.runelite.api.SpritePixels.class);
			BufferedImage original = new BufferedImage(218, 182, BufferedImage.TYPE_INT_ARGB);
			original.setRGB(24, 3, Color.MAGENTA.getRGB()); // the compass surround
			original.setRGB(170, 30, Color.ORANGE.getRGB()); // the minimap surround
			when(previous.toBufferedImage()).thenReturn(original);
			overrides.put(coverId, previous);
			when(game.client.createSpritePixels(org.mockito.ArgumentMatchers.any(int[].class),
				org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt())).thenAnswer(call ->
			{
				BufferedImage modified = new BufferedImage(call.getArgument(1), call.getArgument(2), BufferedImage.TYPE_INT_ARGB);
				modified.setRGB(0, 0, modified.getWidth(), modified.getHeight(), call.getArgument(0), 0, modified.getWidth());
				net.runelite.api.SpritePixels pixels = org.mockito.Mockito.mock(net.runelite.api.SpritePixels.class);
				when(pixels.toBufferedImage()).thenReturn(modified);
				return pixels;
			});
			game.written.put("look", OrbLook.ROUNDED_SQUARE);
			game.written.put("scalePercent", 125);
			GameToScreen.Frame before = ready(game);
			assertTrue(before.drawn(Orb.COMPASS));
			assertTrue(standalone.hidden);
			BufferedImage remaining = overrides.get(coverId).toBufferedImage();
			assertEquals(0, remaining.getRGB(24, 3));
			assertEquals(Color.ORANGE.getRGB(), remaining.getRGB(170, 30));
			org.mockito.Mockito.verify(c.globe.w, org.mockito.Mockito.atLeastOnce()).setSpriteId(-1);
			assertNativeMenu(game, c.globe, c.globeId, c.globeActions, c.globeOp);
			SingleOrbDrag drag = game.plugin.singleDrag();
			drag.hotkey().hotkeyPressed();
			Point globe = new Point(350, 220);
			GameToScreen.Frame moved = drop(game, drag, centre(before, Orb.WORLD_MAP), globe);
			assertEquals(globe, centre(moved, Orb.WORLD_MAP));
			assertEquals(globe, centre(c.globe.w.getBounds()));
			assertNotEquals("replacement has a border", moved.px(Orb.WORLD_MAP, -20, 0), moved.px(Orb.WORLD_MAP, 0, 0));
			when(game.spriteManager.getSprite(net.runelite.api.gameval.SpriteID.COMPASS, 0)).thenReturn(null);
			assertFalse(ready(game).drawn(Orb.COMPASS));
			assertSame(previous, overrides.get(coverId));
			assertFalse(standalone.hidden);
			assertFalse(c.compass.hidden);
			assertFalse(c.compassButton.hidden);
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void eitherControlCanTouchAnotherOrbDragToAnEdgeAndReset()
	{
		for (boolean fixed : new boolean[]{false, true})
		{
			GameToScreen game = game(fixed, false);
			try
			{
				new Controls(game, fixed);
				SingleOrbDrag drag = game.plugin.singleDrag();
				drag.hotkey().hotkeyPressed();
				for (Orb orb : Orb.MAP_CONTROLS)
				{
					Orb other = orb == Orb.COMPASS ? Orb.WORLD_MAP : Orb.COMPASS;
					GameToScreen.Frame start = ready(game);
					Point home = centre(start, orb);
					Point neighbour = centre(start, other);
					int diameter = start.canvas.get(orb).width;
					Point touching = new Point(neighbour.x - diameter, neighbour.y);
					drop(game, drag, home, touching);
					assertEquals(touching, centre(game.frame(), orb));
					Point corner = new Point(999, 399);
					drop(game, drag, touching, corner);
					Point at = centre(game.frame(), orb);
					assertTrue(at.x < 1000 && at.y < 400);
					assertTrue(game.written.keySet().stream().anyMatch(key -> key.endsWith("DragAnchor")));
					assertTrue(drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, at, MouseEvent.BUTTON3)).isConsumed());
					assertEquals(home, centre(ready(game), orb));
				}
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	@Test
	public void groupOrderIncludesBothAndFailedArtLeavesBothNativeWidgetsVisible()
	{
		GameToScreen game = game(false, true);
		try
		{
			Controls c = new Controls(game, false);
			game.written.put("order", "WORLD_MAP,COMPASS,RUN");
			game.written.put("orbEnabled_RUN", true);
			ready(game);
			game.overlays().stream().filter(o -> o instanceof com.superorbs.overlay.OrbGroupOverlay)
				.findFirst().orElseThrow().setPreferredLocation(new Point(200, 140));
			GameToScreen.Frame group = ready(game);
			Point compass = centre(group, Orb.COMPASS);
			Point globe = centre(group, Orb.WORLD_MAP);
			assertTrue(globe.x < compass.x && compass.x < centre(group, Orb.RUN).x);
			when(game.spriteManager.getSprite(SpriteID.COMPASS_TEXTURE, 0)).thenReturn(null);
			when(game.spriteManager.getSprite(SpriteID.MINIMAP_ORB_WORLD_MAP_PLANET, 0)).thenReturn(null);
			GameToScreen.Frame fallback = ready(game);
			assertFalse(fallback.drawn(Orb.COMPASS));
			assertFalse(fallback.drawn(Orb.WORLD_MAP));
			c.assertNative();
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void blockedMoveRestoresOnlyThatControl()
	{
		GameToScreen game = game(false, false);
		try
		{
			Controls c = new Controls(game, false);
			ready(game);
			c.compassButton.stuck = true;
			Point at = centre(game.frame(), Orb.COMPASS);
			SingleOrbDrag drag = game.plugin.singleDrag();
			drag.hotkey().hotkeyPressed();
			GameToScreen.Frame f = drop(game, drag, at, new Point(350, 160));
			assertFalse(f.drawn(Orb.COMPASS));
			assertFalse(c.compass.hidden);
			assertFalse(c.compassButton.hidden);
			assertTrue(f.drawn(Orb.WORLD_MAP));
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void hidingAndShowingTheWorldMapRestoresItsBackingEvenAfterAFrameWasMissed()
	{
		GameToScreen game = game(false, false);
		try
		{
			Controls c = new Controls(game, false);
			assertTrue(ready(game).drawn(Orb.WORLD_MAP));
			game.written.put("hideWorldMap", true);
			GameToScreen.Frame hidden = ready(game);
			assertFalse(hidden.drawn(Orb.WORLD_MAP));
			assertTrue(hidden.drawn(Orb.COMPASS));
			assertTrue(c.backing.hidden);
			assertTrue(c.globe.hidden);
			game.written.put("hideWorldMap", false);
			Point globe = centre(ready(game), Orb.WORLD_MAP);
			SingleOrbDrag drag = game.plugin.singleDrag();
			drag.hotkey().hotkeyPressed();
			assertTrue(drop(game, drag, globe, new Point(290, 240)).drawn(Orb.WORLD_MAP));
			Rectangle specHome = game.gameOrb(Orb.SPEC)[0].w.getBounds();
			game.frameWithoutRender();
			c.assertNative();
			assertEquals(specHome, game.gameOrb(Orb.SPEC)[0].w.getBounds());
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void profileSwitchReloadsEachSavedAnchorAndResizeClampsIt()
	{
		GameToScreen game = game(false, false);
		try
		{
			new Controls(game, false);
			SingleOrbDrag drag = game.plugin.singleDrag();
			drag.hotkey().hotkeyPressed();
			GameToScreen.Frame frame = ready(game);
			Point compass = new Point(230, 120);
			Point globe = new Point(970, 350);
			frame = drop(game, drag, centre(frame, Orb.COMPASS), compass);
			drop(game, drag, centre(frame, Orb.WORLD_MAP), globe);
			String compassKey = "SuperOrbsCOMPASSDragAnchor";
			String globeKey = "SuperOrbsWORLD_MAPDragAnchor";
			String compassAnchor = (String) game.written.get(compassKey);
			String globeAnchor = (String) game.written.get(globeKey);
			assertNotNull(compassAnchor);
			assertNotNull(globeAnchor);
			game.plugin.onProfileChanged(null);
			game.runQueued();
			assertFalse(compass.equals(centre(ready(game), Orb.COMPASS)));
			when(game.configManager.getConfiguration(SuperOrbsConfig.GROUP, compassKey)).thenReturn(compassAnchor);
			when(game.configManager.getConfiguration(SuperOrbsConfig.GROUP, globeKey)).thenReturn(globeAnchor);
			game.plugin.onProfileChanged(null);
			game.runQueued();
			frame = ready(game);
			assertEquals(compass, centre(frame, Orb.COMPASS));
			assertEquals(globe, centre(frame, Orb.WORLD_MAP));
			game.resizeCanvas(620, 280);
			when(game.client.getRealDimensions()).thenReturn(new Dimension(620, 280));
			frame = ready(game);
			assertTrue(new Rectangle(620, 280).contains(frame.canvas.get(Orb.COMPASS)));
			assertTrue(new Rectangle(620, 280).contains(frame.canvas.get(Orb.WORLD_MAP)));
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void modernDetachedMinimapAndAlternateGlobeFollowTheHandleUntilDraggedIndependently()
	{
		GameToScreen game = game(false, false);
		try
		{
			when(game.client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
			Fake container = game.addWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER, 765, 0, 235, 260);
			Controls c = new Controls(game, false, container);
			game.written.put("detachedMinimap", true);
			game.configChanged("detachedMinimap", "true");
			ready(game);
			MinimapBlockOverlay handle = (MinimapBlockOverlay) game.overlays().stream()
				.filter(overlay -> overlay instanceof MinimapBlockOverlay).findFirst().orElseThrow();
			moveHandle(handle, new Point(200, 100));
			GameToScreen.Frame frame = ready(game);
			Point home = centre(frame, Orb.WORLD_MAP);
			assertEquals(new Point(385, 314), home);
			SingleOrbDrag drag = game.plugin.singleDrag();
			drag.hotkey().hotkeyPressed();
			Point moved = new Point(120, 250);
			drop(game, drag, home, moved);
			game.written.put("hideMinimap", true);
			moveHandle(handle, new Point(500, 70));
			frame = ready(game);
			assertTrue(c.minimap.hidden);
			assertEquals(moved, centre(frame, Orb.WORLD_MAP));
			assertEquals(new Point(542, 98), centre(frame, Orb.COMPASS));
			game.shutDown();
			c.assertNative();
			assertEquals(new Rectangle(765, 0, 235, 260), container.w.getBounds());
		}
		finally
		{
			game.shutDown();
		}
	}

	private static void moveHandle(MinimapBlockOverlay handle, Point location)
	{
		handle.setPreferredLocation(location);
		handle.getBounds().setLocation(location);
		handle.render(null);
	}

	@Test
	public void changingScaleLookAndCameraKeepsEachControlClickable()
	{
		boolean previousStubMode = Fake.stubOnly;
		Fake.stubOnly = true;
		GameToScreen game = game(false, false);
		try
		{
			Controls c = new Controls(game, false);
			game.keep = false;
			game.frameImageWidth = 80;
			game.frameImageHeight = 80;
			ready(game);
			int count = Integer.getInteger("map.soak.frames", 240);
			int[] yaw = {0};
			when(game.client.getCameraYawTarget()).thenAnswer(call -> yaw[0]);
			for (int i = 0; i < count; i++)
			{
				if (i % 15 == 0)
				{
					game.written.put("look", OrbLook.values()[(i / 15) % OrbLook.values().length]);
					game.written.put("scalePercent", 60 + 20 * ((i / 15) % 8));
					game.written.put("hideMinimap", i % 30 == 0);
				}
				yaw[0] = i * 133 & 16383;
				GameToScreen.Frame frame = game.frame();
				assertClickable(frame, game, Orb.COMPASS, c.compass, c.compassButton);
				assertClickable(frame, game, Orb.WORLD_MAP, c.globe, c.globe);
			}
		}
		finally
		{
			game.shutDown();
			Fake.stubOnly = previousStubMode;
		}
	}

	private static void assertClickable(GameToScreen.Frame frame, GameToScreen game, Orb orb, Fake art, Fake button)
	{
		assertFalse(button.hidden);
		Point centre = centre(button.w.getBounds());
		if (frame.drawn(orb))
		{
			assertEquals(centre(frame.canvas.get(orb)), centre);
		}
		else
		{
			assertFalse(art.hidden);
			assertEquals(0, art.opacity);
		}
		assertFalse(game.plugin.clickGuard().wouldReachTheWorld(centre));
	}

	private static GameToScreen game(boolean fixed, boolean group)
	{
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", group, "gap", 0,
			"orbEnabled_HP", false, "orbEnabled_PRAYER", false, "orbEnabled_RUN", false, "orbEnabled_SPEC", false));
		game.productionOrder = true;
		game.writesStick = true;
		game.frameImageWidth = 1000;
		game.frameImageHeight = 400;
		game.resizeCanvas(1000, 400);
		when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 400));
		if (fixed)
		{
			game.fixedMode();
		}
		return game;
	}

	private static GameToScreen.Frame ready(GameToScreen game)
	{
		GameToScreen.Frame frame = game.frame();
		for (int i = 0; i < 4; i++)
		{
			frame = game.frame();
		}
		return frame;
	}

	private static GameToScreen.Frame drop(GameToScreen game, SingleOrbDrag drag, Point from, Point to)
	{
		assertTrue(drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, from, MouseEvent.BUTTON1)).isConsumed());
		assertTrue(drag.mouseDragged(mouse(MouseEvent.MOUSE_DRAGGED, to, MouseEvent.NOBUTTON)).isConsumed());
		game.frame();
		assertTrue(drag.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, to, MouseEvent.BUTTON1)).isConsumed());
		return game.frame();
	}

	private static MouseEvent mouse(int type, Point at, int button)
	{
		return new MouseEvent(MOUSE, type, 0, 0, at.x, at.y, 1, false, button);
	}

	/** The square looks' needle face (owner pick, 2026-12-08): its red north half sits just above the centre. */
	private static boolean hasRedNorth(GameToScreen.Frame frame, int x, int y)
	{
		for (int dy = 2; dy <= 10; dy++)
		{
			for (int dx = -2; dx <= 2; dx++)
			{
				java.awt.Color c = new java.awt.Color(frame.img.getRGB(x + dx, y - dy), true);
				if (c.getRed() > 150 && c.getGreen() < 80 && c.getBlue() < 80)
				{
					return true;
				}
			}
		}
		return false;
	}

	private static boolean hasNeedle(GameToScreen.Frame frame, int x, int y)
	{
		for (int dx = -1; dx <= 1; dx++)
		{
			for (int dy = -1; dy <= 1; dy++)
			{
				if (frame.img.getRGB(x + dx, y + dy) == NEEDLE.getRGB())
				{
					return true;
				}
			}
		}
		return false;
	}

	private static Point centre(GameToScreen.Frame frame, Orb orb)
	{
		assertTrue(orb + " drawn", frame.drawn(orb));
		Rectangle disc = frame.canvas.get(orb);
		assertNotNull(disc);
		return centre(disc);
	}

	private static Point centre(Rectangle bounds)
	{
		return new Point((int) bounds.getCenterX(), (int) bounds.getCenterY());
	}

	private static void assertNativeMenu(GameToScreen game, Fake button, int id, String[] actions, Object[] listener)
	{
		Point at = centre(button.w.getBounds());
		ClickGuard guard = game.plugin.clickGuard();
		assertFalse(guard.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, at, MouseEvent.BUTTON1)).isConsumed());
		assertFalse(guard.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, at, MouseEvent.BUTTON3)).isConsumed());
		assertSame(button.w, game.client.getWidget(id));
		assertSame(listener, button.w.getOnOpListener());
		assertArrayEquals(actions, button.w.getActions());
		FakeMenu menu = new FakeMenu(game.client);
		menu.hover(game.client, at.x, at.y, actions);
		List<MenuEntry> nativeEntries = List.copyOf(menu.entries);
		for (MenuEntry entry : nativeEntries.subList(1, nativeEntries.size()))
		{
			when(entry.getWidget()).thenReturn(button.w);
			when(entry.getParam1()).thenReturn(id);
			MenuOptionClicked click = new MenuOptionClicked(entry);
			game.plugin.onMenuOptionClicked(click);
			assertFalse(click.isConsumed());
			assertEquals(MenuAction.CC_OP, entry.getType());
		}
		game.plugin.onPostMenuSort(new PostMenuSort());
		game.plugin.onMenuOpened(new MenuOpened());
		assertEquals(nativeEntries, menu.entries);
	}
}
