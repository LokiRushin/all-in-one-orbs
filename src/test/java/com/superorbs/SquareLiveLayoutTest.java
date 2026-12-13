package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.nativeorbs.ClickGuard;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.overlay.OrbBounds;
import com.superorbs.render.OrbShape;
import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.Map;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import org.junit.Test;

public class SquareLiveLayoutTest
{
	private static final Map<Orb, Point> SAVED = Map.of(Orb.HP, new Point(430, 280), Orb.PRAYER, new Point(430, 340),
		Orb.RUN, new Point(490, 340), Orb.SPEC, new Point(630, 340));

	@Test
	public void squareLooksDrawOverTheDetachedMinimapAtTheSameSavedCentresAsRings()
	{
		GameToScreen game = game();
		try
		{
			Fake map = attachMinimap(game);
			game.frameImageWidth = 750;
			game.frameImageHeight = 450;
			assertTrue(game.overlays().stream().filter(OrbBounds.class::isInstance)
				.allMatch(overlay -> overlay.getLayer() == OverlayLayer.ABOVE_WIDGETS));
			for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.SQUARE, OrbLook.ROUNDED_SQUARE, OrbLook.RINGS})
			{
				game.written.put("look", look);
				for (int i = 0; i < 4; i++)
				{
					GameToScreen.Frame frame = game.frame();
					assertEquals(new Point(596, 260), new Point(map.canvasX(), map.canvasY()));
					for (Orb orb : Orb.STATUS_ORBS)
					{
						assertEquals(look + " " + orb, SAVED.get(orb), centre(frame, orb));
						assertEquals(SAVED.get(orb), game.buttonCentre(orb));
					}
					Point spec = SAVED.get(Orb.SPEC);
					assertTrue(map.w.getBounds().contains(frame.canvas.get(Orb.SPEC)));
					assertTrue((frame.img.getRGB(spec.x, spec.y) >>> 24) > 0);
					assertFalse(game.plugin.clickGuard().wouldReachTheWorld(spec));
					if (look != OrbLook.RINGS)
					{
						int top = frame.canvas.get(Orb.SPEC).y;
						// tester 2026-12-12: the face's top row is the game's button now (it was only consumed)
						assertTrue(game.buttonBox(Orb.SPEC).contains(spec.x, top));
						assertFalse(game.plugin.clickGuard().wouldReachTheWorld(new Point(spec.x, top)));
						assertFalse(game.plugin.clickGuard().wouldReachTheWorld(new Point(spec.x, top - 1)));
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
	public void singleOrbGapScalesInAllFourLooks()
	{
		GameToScreen game = game();
		try
		{
			Fake map = attachMinimap(game);
			game.written.put("gap", 12);
			save(game, Orb.RUN, new Point(478, 340));
			game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			for (OrbLook look : OrbLook.values())
			{
				if (look == OrbLook.BARS)
				{
					continue; // ring geometry; the bars have their own: BarsGameToScreenTest
				}
				game.written.put("look", look);
				GameToScreen.Frame frame = game.frame();
				assertEquals(SAVED.get(Orb.HP), centre(frame, Orb.HP));
				assertEquals(new Point(430, 346), centre(frame, Orb.PRAYER));
				Point delta = centre(frame, Orb.RUN);
				delta.translate(-430, -346);
				assertFalse(OrbShape.forLook(look).overlaps(delta.x, delta.y, 24, 24, 24, 18));
				assertEquals(SAVED.get(Orb.SPEC), centre(frame, Orb.SPEC));
				assertTrue(map.w.getBounds().contains(frame.canvas.get(Orb.SPEC)));
				for (Orb orb : Orb.STATUS_ORBS)
				{
					assertEquals(centre(frame, orb), game.buttonCentre(orb));
				}
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void detachedCompassKeepsItsGraphicAndClickAreaClearOfBothSquareLooks()
	{
		for (OrbLook look : new OrbLook[] {OrbLook.SQUARE, OrbLook.ROUNDED_SQUARE})
		{
			GameToScreen game = game();
			try
			{
				Fake map = attachMinimap(game);
				Fake graphic = new Fake(map.parent, 800, 20, 34, 32);
				Fake click = new Fake(map.parent, 804, 21, 44, 30);
				map.parent.children = new net.runelite.api.widgets.Widget[] {map.w, graphic.w, click.w};
				when(game.client.getWidget(InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6)).thenReturn(graphic.w);
				when(game.client.getWidget(InterfaceID.ToplevelPreEoc.COMPASSCLICK)).thenReturn(click.w);
				Point savedRun = new Point(545, 300);
				save(game, Orb.RUN, savedRun);
				game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
				game.written.put("look", look);
				for (int i = 0; i < 4; i++)
				{
					GameToScreen.Frame frame = game.frame();
					assertEquals(new Point(561, 270), graphic.w.getBounds().getLocation());
					for (Map.Entry<Orb, Rectangle> entry : frame.canvas.entrySet())
					{
						Rectangle at = entry.getValue();
						int reach = at.width / 2;
						assertFalse(OrbShape.forLook(look).overlapsCompass(at, reach, graphic.w.getBounds()));
						assertFalse(OrbShape.forLook(look).overlapsCompass(at, reach, click.w.getBounds()));
						assertFalse(OrbShape.coversCompass(game.buttonBox(entry.getKey()), click.w.getBounds()));
					}
					assertEquals(SAVED.get(Orb.SPEC), centre(frame, Orb.SPEC));
					assertCompassClickPasses(game, (int) click.w.getBounds().getCenterX(), (int) click.w.getBounds().getCenterY());
					if (i > 0)
					{
						assertFalse(savedRun.equals(centre(frame, Orb.RUN)));
						assertEquals(centre(frame, Orb.RUN), game.buttonCentre(Orb.RUN));
					}
				}
				game.written.put("hideCompass", true);
				assertEquals(savedRun, centre(game.frame(), Orb.RUN));
				assertEquals(savedRun, game.buttonCentre(Orb.RUN));
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	@Test
	public void aSmallSquaresTransparentParentDoesNotBlockTheCompass()
	{
		GameToScreen game = game();
		Fake box = game.gameOrb(Orb.RUN)[0];
		try
		{
			game.gameState(GameState.LOGIN_SCREEN);
			box.noClickThrough = true;
			game.written.put("look", OrbLook.SQUARE);
			game.written.put("scalePercent", 60);
			SAVED.forEach((orb, at) -> save(game, orb, at));
			attachMinimap(game);
			Fake compass = game.addWidget(InterfaceID.ToplevelPreEoc.COMPASSCLICK, 751, 78, 30, 28);
			game.gameState(GameState.LOGGED_IN);
			assertEquals(SAVED.get(Orb.RUN), centre(game.frame(), Orb.RUN));
			assertEquals(new Point(512, 328), compass.w.getBounds().getLocation());
			// the box is the face since the tester's report (2026-12-12): it no longer even reaches the compass
			assertFalse(game.buttonBox(Orb.RUN).intersects(compass.w.getBounds()));
			assertFalse(box.w.getBounds().intersects(compass.w.getBounds()));
			assertCompassClickPasses(game, compass.canvasX(), 340);
		}
		finally
		{
			game.shutDown();
		}
		assertTrue(box.noClickThrough);
	}

	private static void assertCompassClickPasses(GameToScreen game, int x, int y)
	{
		ClickGuard guard = game.plugin.clickGuard();
		Canvas canvas = new Canvas();
		MouseEvent press = new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
		MouseEvent release = new MouseEvent(canvas, MouseEvent.MOUSE_RELEASED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
		MouseEvent click = new MouseEvent(canvas, MouseEvent.MOUSE_CLICKED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
		assertFalse(guard.mousePressed(press).isConsumed());
		assertFalse(guard.mouseReleased(release).isConsumed());
		assertFalse(guard.mouseClicked(click).isConsumed());
	}

	private static GameToScreen game()
	{
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "detachedMinimap", true,
			"scalePercent", 150, "gap", 8));
		game.productionOrder = true;
		game.writesStick = true;
		game.wear(ItemID.DRAGON_DAGGER, -1);
		game.canvasW = 1250;
		game.canvasH = 1000;
		when(game.client.isStretchedEnabled()).thenReturn(true);
		when(game.client.getStretchedDimensions()).thenReturn(new Dimension(1250, 1000));
		when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 800));
		when(game.client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		SAVED.forEach((orb, at) -> save(game, orb, at));
		return game;
	}

	private static void save(GameToScreen game, Orb orb, Point centre)
	{
		Overlay overlay = game.overlays().stream().filter(o -> o instanceof OrbBounds && ((OrbBounds) o).anchorOrb() == orb)
			.findFirst().get();
		Point at = ((OrbBounds) overlay).defaultLocation(centre);
		overlay.setPreferredLocation(at);
		when(game.configManager.getConfiguration("runelite", overlay.getName() + "_preferredLocation", Point.class))
			.thenReturn(at);
	}

	private static Fake attachMinimap(GameToScreen game)
	{
		Fake root = game.gameOrb(Orb.HP)[0].parent.parent;
		Fake container = new Fake(root, 795, 0, 205, 207);
		Fake map = new Fake(container, 835, 10, 152, 152);
		container.children = new net.runelite.api.widgets.Widget[] {map.w};
		when(game.client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(container.w);
		when(game.client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(map.w);
		Overlay handle = game.overlays().stream().filter(o -> "SuperOrbsMinimap".equals(o.getName())).findFirst().get();
		Point at = new Point(556, 250);
		handle.setPreferredLocation(at);
		when(game.configManager.getConfiguration("runelite", handle.getName() + "_preferredLocation", Point.class))
			.thenReturn(at);
		game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
		return map;
	}

	private static Point centre(GameToScreen.Frame frame, Orb orb)
	{
		assertTrue(orb + " missing from " + frame.canvas, frame.drawn(orb));
		Rectangle bounds = frame.canvas.get(orb);
		return new Point((int) bounds.getCenterX(), (int) bounds.getCenterY());
	}
}
