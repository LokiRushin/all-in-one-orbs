package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.nativeorbs.ClickGuard;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Map;
import net.runelite.api.MenuAction;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

public class Live3ProfileRegressionTest
{
	private static final int WIDTH = 765;
	private static final int HEIGHT = 503;
	private static final int PAD = OrbPainter.pad(1);
	private static final int RADIUS = OrbPainter.radius(1);
	private static final Point MAP_SPOT = new Point(WIDTH - 272, HEIGHT - 314);
	private static final Point SAVED_HP = new Point(WIDTH - 242 + PAD, HEIGHT - 281 + PAD);
	private static final Point SAVED_RUN = new Point(WIDTH - 177 + PAD, HEIGHT / 2 - 8 + PAD);

	@Test
	public void eachRingCanOpenTheReportMenuAfterTheGameRebuildsItsEntries()
	{
		try (Profile profile = new Profile())
		{
			GameToScreen game = profile.game;
			EventBus events = new EventBus();
			events.register(game.plugin);
			GameToScreen.Frame frame = game.frame();
			FakeMenu menu = new FakeMenu(game.client);
			for (Orb orb : new Orb[] {Orb.PRAYER, Orb.HP, Orb.RUN, Orb.SPEC})
			{
				assertTrue("expected a drawn " + orb + " ring", frame.drawn(orb));
				Point at = game.buttonCentre(orb);
				events.post(new ClientTick());
				menu.hover(game.client, at.x, at.y);
				if (orb == Orb.PRAYER)
				{
					menu.entries.clear(); // minimap intercepted this point and left no game options
				}
				events.post(new PostMenuSort());
				assertEquals(List.of("Cancel", BugReport.MENU_OPTION), menu.topToBottom());
				assertEquals(MenuAction.CANCEL, menu.entries.get(1).getType());
				menu.open = true;
				events.post(new MenuOpened());
				assertEquals(1, java.util.Collections.frequency(menu.options(), BugReport.MENU_OPTION));
				assertNotNull(menu.named(BugReport.MENU_OPTION).onClick());
				menu.open = false;
			}
			Point prayer = game.buttonCentre(Orb.PRAYER);
			menu.hover(game.client, prayer.x, prayer.y, "Activate Quick-prayers");
			events.post(new PostMenuSort());
			assertEquals(List.of("Activate Quick-prayers", "Cancel"), menu.topToBottom());
			events.post(new MenuOpened());
			// that profile hides the world map orb and the XP orb: their Show entries come with the minimap one
			assertEquals(List.of("Activate Quick-prayers", BugReport.MENU_OPTION, "Show world map orb", "Show XP orb",
				"Hide minimap", "Cancel"),
				menu.topToBottom());
			menu.hover(game.client, 20, 20);
			events.post(new PostMenuSort());
			assertEquals(List.of("Cancel"), menu.topToBottom());
		}
	}

	@Test
	public void switchingLooksKeepsSavedCentresAndChecksTheCurrentShape()
	{
		try (Profile profile = new Profile())
		{
			GameToScreen game = profile.game;
			Map<Orb, Rectangle> rings = game.frame().canvas;
			assertEquals(4, rings.size());
			assertEquals(at(SAVED_RUN), rings.get(Orb.RUN));
			assertEquals(at(new Point(WIDTH - 210 + PAD, SAVED_RUN.y)), rings.get(Orb.SPEC));
			for (OrbLook look : new OrbLook[] {OrbLook.SQUARE, OrbLook.ROUNDED_SQUARE, OrbLook.RINGS})
			{
				game.written.put("look", look);
				Map<Orb, Rectangle> current = game.frame().canvas;
				assertEquals(4, current.size());
				assertEquals(look.toString(), rings.get(Orb.RUN), current.get(Orb.RUN));
				assertEquals(look.toString(), rings.get(Orb.SPEC), current.get(Orb.SPEC));
				if (look == OrbLook.RINGS)
				{
					assertEquals("returning to Rings restores the same placement", rings, current);
				}
				for (Orb orb : Orb.STATUS_ORBS)
				{
					Rectangle bounds = current.get(orb);
					assertEquals(new Point((int) bounds.getCenterX(), (int) bounds.getCenterY()), game.buttonCentre(orb));
				}
			}
		}
	}

	@Test
	public void ringsMoveHealthOnlyAsFarAsNeededToClearTheMovedCompass()
	{
		try (Profile profile = new Profile())
		{
			for (int i = 0; i < 4; i++)
			{
				GameToScreen.Frame frame = profile.game.frame();
				Rectangle click = profile.compassClick.w.getBounds();
				Point nearest = new Point(SAVED_HP.x, click.y + click.height + RADIUS);
				assertEquals(at(nearest), frame.canvas.get(Orb.HP));
				assertEquals(nearest, profile.game.buttonCentre(Orb.HP));
				assertFalse(frame.gameOrbVisible(Orb.HP));
				assertFalse(profile.game.buttonBox(Orb.HP).intersects(click));
				assertClickPasses(profile.game.plugin.clickGuard(), new Point(nearest.x, click.y + click.height - 1));
			}
			profile.game.written.put("hideCompass", true);
			assertEquals(at(SAVED_HP), profile.game.frame().canvas.get(Orb.HP));
		}
	}

	@Test
	public void singlesCanNudgeAwayFromTheGlobeToo()
	{
		try (Profile profile = new Profile())
		{
			GameToScreen game = profile.game;
			Fake container = game.gameOrb(Orb.HP)[0].parent;
			int globeBottom = SAVED_RUN.y - OrbPainter.outerReach(RADIUS) + 1;
			Fake globe = new Fake(container, SAVED_RUN.x - 9 + container.canvasX() - MAP_SPOT.x,
				globeBottom - 18 + container.canvasY() - MAP_SPOT.y, 18, 18);
			when(game.client.getWidget(InterfaceID.Orbs.WORLDMAP)).thenReturn(globe.w);
			game.written.put("hideWorldMap", false);
			GameToScreen.Frame frame = game.frame();
			Point nearest = new Point(SAVED_RUN.x, SAVED_RUN.y + 1);
			assertEquals(at(nearest), frame.canvas.get(Orb.RUN));
			assertEquals(nearest, game.buttonCentre(Orb.RUN));
			assertFalse(game.buttonBox(Orb.RUN).intersects(globe.w.getBounds()));
		}
	}

	@Test
	public void nativeHealthIsVisibleAndClickableWhenTheCompassOverlapCannotDrawAReplacement()
	{
		try (Profile profile = new Profile())
		{
			GameToScreen game = profile.game;
			game.breakPainter(Orb.HP); // force hand-back even when there is room for the compass nudge
			for (int i = 0; i < 4; i++)
			{
				GameToScreen.Frame frame = game.frame();
				assertTrue(OrbShape.CIRCLE.intersects(at(SAVED_HP), profile.compass.w.getBounds(),
					OrbPainter.outerReach(RADIUS)));
				assertFalse(frame.drawn(Orb.HP));
				assertTrue(frame.gameOrbVisible(Orb.HP));
				assertTrue(frame.drawn(Orb.PRAYER));
				assertTrue(frame.drawn(Orb.RUN));
				assertTrue(frame.drawn(Orb.SPEC));
				Rectangle box = game.gameOrb(Orb.HP)[0].w.getBounds();
				Rectangle button = game.buttonBox(Orb.HP);
				assertTrue(new Rectangle(WIDTH, HEIGHT).contains(box));
				assertFalse("native HP is obscured by the moved minimap", profile.map.w.getBounds().intersects(box));
				assertFalse(profile.compass.w.getBounds().intersects(button));
				assertFalse(profile.compassClick.w.getBounds().intersects(button));
				assertTrue(game.buttonVisible(Orb.HP));
				for (Fake parent = game.gameOrb(Orb.HP)[0].parent; parent != null; parent = parent.parent)
				{
					assertTrue("HP cannot receive clicks outside its parent", parent.w.getBounds().contains(button));
				}
				assertFalse(game.plugin.clickGuard().wouldReachTheWorld(game.buttonCentre(Orb.HP)));
			}
		}
	}

	private static Rectangle at(Point centre)
	{
		return new Rectangle(centre.x - RADIUS, centre.y - RADIUS, 2 * RADIUS, 2 * RADIUS);
	}

	private static void assertClickPasses(ClickGuard guard, Point at)
	{
		Canvas canvas = new Canvas();
		assertFalse(guard.mousePressed(mouse(canvas, MouseEvent.MOUSE_PRESSED, at)).isConsumed());
		assertFalse(guard.mouseReleased(mouse(canvas, MouseEvent.MOUSE_RELEASED, at)).isConsumed());
		assertFalse(guard.mouseClicked(mouse(canvas, MouseEvent.MOUSE_CLICKED, at)).isConsumed());
	}

	private static MouseEvent mouse(Canvas canvas, int type, Point at)
	{
		return new MouseEvent(canvas, type, 0, 0, at.x, at.y, 1, false, MouseEvent.BUTTON1);
	}

	private static final class Profile implements AutoCloseable
	{
		final GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "detachedMinimap", true,
			"hideMinimap", false, "hideWorldMap", true, "hideWiki", true, "hideStore", true, "hideXpOrb", true,
			"hideActivityAdviser", true, "hideLogoutX", true, "hideCompass", false, "hideSpecWithoutSpecial", false,
			"hideWithSidePanel", false, "minimapToggleButton", true, "scalePercent", 100, "gap", 0,
			"order", "HP,PRAYER,RUN,SPEC"));
		final Fake map;
		final Fake compass;
		final Fake compassClick;

		Profile()
		{
			game.productionOrder = true;
			game.writesStick = true;
			game.saveWritesSpots = true;
			game.wear(ItemID.DRAGON_DAGGER, -1);
			game.hpButtonShown(true);
			game.resizeCanvas(WIDTH, HEIGHT);
			game.frameImageWidth = WIDTH;
			game.frameImageHeight = HEIGHT;
			game.canvasW = (int) Math.round(WIDTH * 1.25);
			game.canvasH = (int) Math.round(HEIGHT * 1.25);
			when(game.client.isStretchedEnabled()).thenReturn(true);
			when(game.client.getRealDimensions()).thenReturn(new Dimension(WIDTH, HEIGHT));
			when(game.client.getStretchedDimensions()).thenReturn(new Dimension(game.canvasW, game.canvasH));
			when(game.client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);

			// LIVE3-profile-keys.txt offsets. At four crop pixels per logical pixel, the Prayer–Run
			// offset corresponds to a 503 px logical height. HP aligns with Prayer and Spec with Run.
			// RuneLite loads that profile's spots (each checked once: they are from before the box became the face)
			game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			Fake container = game.gameOrb(Orb.HP)[0].parent;
			container.width = 205;
			container.height = 207;
			container.homeRelX = container.relX = WIDTH - container.width;
			container.homeRelY = container.relY = 0;
			int dx = container.canvasX() - MAP_SPOT.x;
			int dy = container.canvasY() - MAP_SPOT.y;
			// The crop shows the compass just above HP, with the minimap overlapping the native HP fallback.
			map = new Fake(container, SAVED_HP.x - 8 + dx, MAP_SPOT.y + dy, 152, 152);
			compass = new Fake(container, SAVED_HP.x - 25 + dx, SAVED_HP.y - 57 + dy, 44, 44);
			compassClick = new Fake(container, compass.canvasX() + 1, compass.canvasY() + 1, 44, 44);
			container.children = new Widget[] {map.w, compass.w, compassClick.w, game.gameOrb(Orb.HP)[0].w,
				game.gameOrb(Orb.PRAYER)[0].w, game.gameOrb(Orb.RUN)[0].w, game.gameOrb(Orb.SPEC)[0].w};
			when(game.client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(container.w);
			when(game.client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(map.w);
			when(game.client.getWidget(InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6)).thenReturn(compass.w);
			when(game.client.getWidget(InterfaceID.ToplevelPreEoc.COMPASSCLICK)).thenReturn(compassClick.w);
			game.plugin.onProfileChanged(new ProfileChanged());
			game.runQueued();
			save("SuperOrbsHP", -242, -281, "RIGHT", "BOTTOM");
			save("SuperOrbsPRAYER", -242, -248, "RIGHT", "BOTTOM");
			save("SuperOrbsRUN", -177, -8, "RIGHT", "CENTER");
			save("SuperOrbsSPEC", -210, -8, "RIGHT", "CENTER");
			save("SuperOrbsMinimap", -272, -314, "RIGHT", "BOTTOM");
		}

		private void save(String name, int x, int y, String originX, String originY)
		{
			Point at = new Point(x, y);
			Overlay overlay = game.overlays().stream().filter(o -> name.equals(o.getName())).findFirst().get();
			// that profile is from before RuneLite's box became the face: its spots are the painted box's corner
			when(game.configManager.getConfiguration("superorbs", name + "FaceBox")).thenReturn(null);
			overlay.setPreferredLocation(at);
			when(game.configManager.getConfiguration("runelite", name + "_preferredLocation", Point.class)).thenReturn(at);
			when(game.configManager.getConfiguration("runelite", name + "_origin")).thenReturn("AUTO");
			when(game.configManager.getConfiguration("runelite", name + "_originX")).thenReturn(originX);
			when(game.configManager.getConfiguration("runelite", name + "_originY")).thenReturn(originY);
		}

		@Override
		public void close()
		{
			game.shutDown();
		}
	}
}
