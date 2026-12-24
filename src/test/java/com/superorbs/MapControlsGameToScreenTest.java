package com.superorbs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbState;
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
		final Fake compass, compassButton, globe, backing, minimap, xp;
		final int compassButtonId, globeId, xpId;
		final Object[] xpOp = {2241, 0};
		final String[] xpActions = {"Show", "Setup"};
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
			this(game, fixed, modernContainer, modernContainer != null);
		}

		/** @param modern the modern layout's widget ids (on the canvas root when there is no container) */
		Controls(GameToScreen game, boolean fixed, Fake modernContainer, boolean modern)
		{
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
			// the XP drops button, left of the compass (owner: the XP orb ring)
			xpId = modern ? InterfaceID.OrbsNomap.XP_DROPS : InterfaceID.Orbs.XP_DROPS;
			xp = widget(game, modernContainer, xpId, 756, 52, 26, 26);
			when(xp.w.getId()).thenReturn(xpId);
			when(xp.w.getActions()).thenReturn(xpActions);
			when(xp.w.getOnOpListener()).thenReturn(xpOp);
			when(xp.w.getType()).thenReturn(net.runelite.api.widgets.WidgetType.GRAPHIC);
			when(xp.w.getSpriteId()).thenReturn(SpriteID.MINIMAP_ORB_XP);
			if (modernContainer != null)
			{
				modernContainer.children = new Widget[]{compass.w, compassButton.w, globe.w, backing.w, minimap.w, xp.w};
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
	public void fixedFrameKeepsItsNativeBoundsAndControls()
	{
		for (boolean grouped : new boolean[]{true, false})
		{
			GameToScreen game = game(true, grouped);
			try
			{
				Fake pane = game.addWidget(InterfaceID.Toplevel.MAPCONTAINER, 750, 0, 250, 240);
				Controls controls = new Controls(game, true, pane, false);
				Rectangle original = pane.w.getBounds();
				ready(game);
				assertEquals(original, pane.w.getBounds());
				controls.assertNative();
				assertFalse(controls.minimap.hidden);
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	@Test
	public void everyLookAndRimPaintsOnlyTheCompassAndKeepsTheirNativeOperationsWithMinimapHidden()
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
						assertGameArt(frame, Orb.WORLD_MAP, c.globe);
						assertGameArt(frame, Orb.WORLD_MAP, c.backing);
						assertEquals(compassCentre, centre(c.compassButton.w.getBounds()));
						assertEquals(globeCentre, centre(c.globe.w.getBounds()));
						assertTrue(look + " compass face", look == OrbLook.SQUARE || look == OrbLook.ROUNDED_SQUARE || look == OrbLook.BARS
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
			game.written.put("compassAllLetters", false); // the game's art as it is (its N kept)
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

	/**
	 * Owner: Compass Quadrants' features on our compass ring. A left click on a wedge runs the game's own "Look X"
	 * option for that wedge: the entry is promoted to the left click after the menu is sorted, on the game's compass
	 * button under our ring (no new actions; the right-click menu keeps all four). Wedges follow the turning face, or
	 * stay put with north at the top.
	 */
	@Test
	public void aLeftClickOnAWedgeFacesThatWay()
	{
		GameToScreen game = game(false, false);
		game.written.put("compassWedges", true); // off by default (review 2)
		try
		{
			Controls c = new Controls(game, false);
			Point at = centre(ready(game), Orb.COMPASS);
			int k = game.frame().canvas.get(Orb.COMPASS).width / 5;
			int[][] offsets = {{0, -k}, {k, 0}, {0, k}, {-k, 0}};
			for (int q = 0; q < 4; q++)
			{
				assertEquals("wedge " + q, CompassWedgesNames.LOOK[q], leftClickAt(game, c, at.x + offsets[q][0], at.y + offsets[q][1]));
			}
			// the camera turned a quarter: north is drawn at the right, and the wedges follow the face
			when(game.client.getCameraYawTarget()).thenReturn(4096);
			game.frame();
			assertEquals("Look North", leftClickAt(game, c, at.x + k, at.y));
			assertEquals("Look West", leftClickAt(game, c, at.x, at.y - k));
			// wedges held still: north is the top wedge whatever the camera
			game.written.put("compassWedgesFollow", false);
			game.configChanged("compassWedgesFollow", "false");
			game.frame();
			assertEquals("Look North", leftClickAt(game, c, at.x, at.y - k));
			assertEquals("Look East", leftClickAt(game, c, at.x + k, at.y));
			// the promoted entry is a real left click (the game files the other three as low priority)
			MenuEntry top = lastMenu.entries.get(lastMenu.entries.size() - 1);
			assertEquals(net.runelite.api.MenuAction.CC_OP, top.getType());
			// and it is what runs: the guard lets the press through and nothing consumes the click
			assertFalse(game.plugin.clickGuard().mousePressed(mouse(MouseEvent.MOUSE_PRESSED, new Point(at.x + k, at.y),
				MouseEvent.BUTTON1)).isConsumed());
			MenuOptionClicked click = new MenuOptionClicked(top);
			game.plugin.onMenuOptionClicked(click);
			assertFalse(click.isConsumed());
			// all four stay in the menu, nothing new is added
			assertEquals(5, lastMenu.entries.size());
			// another plugin (Compass Quadrants) sorted first: our wedge still decides
			FakeMenu other = new FakeMenu(game.client);
			other.hover(game.client, at.x, at.y - k, "Look West", "Look East", "Look North", "Look South");
			for (MenuEntry entry : other.entries.subList(1, other.entries.size()))
			{
				when(entry.getParam1()).thenReturn(c.compassButtonId);
				when(entry.getWidget()).thenReturn(c.compassButton.w);
			}
			game.plugin.onClientTick(new net.runelite.api.events.ClientTick());
			game.plugin.onPostMenuSort(new PostMenuSort());
			assertEquals("Look North", other.entries.get(other.entries.size() - 1).getOption());
			// away from the compass, or with the wedges switched off, the game's order stays
			assertEquals("Look North", leftClickAt(game, c, 5, 395));
			game.written.put("compassWedges", false);
			game.configChanged("compassWedges", "false");
			game.frame();
			assertEquals("Look North", leftClickAt(game, c, at.x + k, at.y));
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Review 2: the wedge click is opt-in (a fresh install keeps "left-click faces north"), and only the game's own
	 * entries (CC_OP / CC_OP_LOW_PRIORITY) are promoted, never another plugin's entry with the same text.
	 */
	@Test
	public void wedgeClickIsOffByDefaultAndPromotesOnlyTheGamesEntries()
	{
		GameToScreen game = game(false, false);
		try
		{
			Controls c = new Controls(game, false);
			Point at = centre(ready(game), Orb.COMPASS);
			int k = game.frame().canvas.get(Orb.COMPASS).width / 5;
			assertEquals("off by default", "Look North", leftClickAt(game, c, at.x + k, at.y));
			game.written.put("compassWedges", true);
			game.frame();
			assertEquals("Look East", leftClickAt(game, c, at.x + k, at.y));
			// another plugin's "Look East" on the same widget (RUNELITE type) is never made the left click
			FakeMenu menu = new FakeMenu(game.client);
			menu.hover(game.client, at.x + k, at.y, "Look West", "Look South", "Look North");
			MenuEntry foreign = menu.entry("Look East", net.runelite.api.MenuAction.RUNELITE);
			menu.entries.add(1, foreign);
			for (MenuEntry entry : menu.entries.subList(1, menu.entries.size()))
			{
				when(entry.getParam1()).thenReturn(c.compassButtonId);
				when(entry.getWidget()).thenReturn(c.compassButton.w);
			}
			game.plugin.onClientTick(new net.runelite.api.events.ClientTick());
			game.plugin.onPostMenuSort(new PostMenuSort());
			assertEquals("Look North", menu.entries.get(menu.entries.size() - 1).getOption());
			assertEquals(net.runelite.api.MenuAction.RUNELITE, foreign.getType());
		}
		finally
		{
			game.shutDown();
		}
	}

	/** The menu the last leftClickAt built. */
	private static FakeMenu lastMenu;

	/** The game's compass menu at this point (Look North is the game's left click), sorted; returns the left click. */
	static String leftClickAt(GameToScreen game, Controls c, int x, int y)
	{
		FakeMenu menu = new FakeMenu(game.client);
		menu.hover(game.client, x, y, "Look West", "Look South", "Look East", "Look North");
		for (MenuEntry entry : menu.entries.subList(1, menu.entries.size() - 1))
		{
			entry.setType(net.runelite.api.MenuAction.CC_OP_LOW_PRIORITY);
		}
		for (MenuEntry entry : menu.entries.subList(1, menu.entries.size()))
		{
			when(entry.getParam1()).thenReturn(c.compassButtonId);
			when(entry.getWidget()).thenReturn(c.compassButton.w);
		}
		when(c.compassButton.w.getId()).thenReturn(c.compassButtonId);
		game.plugin.onClientTick(new net.runelite.api.events.ClientTick());
		game.plugin.onPostMenuSort(new PostMenuSort());
		lastMenu = menu;
		return menu.entries.get(menu.entries.size() - 1).getOption();
	}

	private static final class CompassWedgesNames
	{
		static final String[] LOOK = {"Look North", "Look East", "Look South", "Look West"};
	}

	/**
	 * The wedge under the pointer is shaded, the guide lines and the true-north rim mark draw when asked, and all four
	 * letters take the chosen colours, in every look.
	 */
	@Test
	public void wedgeShadeGuidesMarkAndLettersDraw()
	{
		GameToScreen game = game(false, false);
		game.written.put("compassWedges", true); // off by default (review 2)
		try
		{
			Controls c = new Controls(game, false);
			for (OrbLook look : OrbLook.values())
			for (com.superorbs.model.CompassFace face : com.superorbs.model.CompassFace.values())
			{
				game.written.put("look", look);
				game.written.put("compassFace", face);
				when(game.client.getCameraYawTarget()).thenReturn(0);
				game.written.remove("compassWedgeGuides");
				game.written.remove("compassWedgesFollow");
				game.written.remove("compassNorthLetterColour");
				GameToScreen.Frame plain = ready(game);
				Point at = centre(plain, Orb.COMPASS);
				Rectangle ring = plain.canvas.get(Orb.COMPASS);
				int k = ring.width / 5;
				// hovering the east wedge (the compass option is the left click there) shades it
				leftClickAt(game, c, at.x + k, at.y);
				GameToScreen.Frame hovered = game.frame();
				assertNotEquals(look + ": east wedge shaded", plain.img.getRGB(at.x + k, at.y + 1), hovered.img.getRGB(at.x + k, at.y + 1));
				assertEquals(look + ": west wedge not shaded", plain.img.getRGB(at.x - k, at.y + 1), hovered.img.getRGB(at.x - k, at.y + 1));
				when(game.client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(5, 395));
				game.plugin.onPostMenuSort(new PostMenuSort());
				assertEquals(look + ": shade gone with the pointer", ringPixels(plain, Orb.COMPASS), ringPixels(game.frame(), Orb.COMPASS));
				// guide lines always
				game.written.put("compassWedgeGuides", com.superorbs.model.WedgeGuides.ALWAYS);
				assertNotEquals(look + ": guides", ringPixels(plain, Orb.COMPASS), ringPixels(game.frame(), Orb.COMPASS));
				// settings audit 2026-12-12: the guide lines in their colour
				List<Integer> defaultGuides = ringPixels(game.frame(), Orb.COMPASS);
				game.written.put("compassWedgeLineColour", new Color(0x00FFFF));
				assertNotEquals(look + " " + face + ": guide lines take their colour", defaultGuides,
					ringPixels(game.frame(), Orb.COMPASS));
				game.written.remove("compassWedgeLineColour");
				game.written.remove("compassWedgeGuides");
				// settings audit 2026-12-12: the shade in its colour, and none with "Shade the quarter" off
				leftClickAt(game, c, at.x + k, at.y);
				List<Integer> defaultShade = ringPixels(game.frame(), Orb.COMPASS);
				game.written.put("compassWedgeShadeColour", new Color(0xFFFF00));
				leftClickAt(game, c, at.x + k, at.y);
				assertNotEquals(look + " " + face + ": shade takes its colour", defaultShade, ringPixels(game.frame(), Orb.COMPASS));
				game.written.put("compassWedgeShade", false);
				leftClickAt(game, c, at.x + k, at.y);
				assertEquals(look + " " + face + ": no shade when off", plain.img.getRGB(at.x + k, at.y + 1),
					game.frame().img.getRGB(at.x + k, at.y + 1));
				game.written.remove("compassWedgeShade");
				game.written.remove("compassWedgeShadeColour");
				when(game.client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(5, 395));
				game.plugin.onPostMenuSort(new PostMenuSort());
				// settings audit 2026-12-12: E, S and W in their colour
				List<Integer> defaultLetters = ringPixels(game.frame(), Orb.COMPASS);
				game.written.put("compassLetterColour", new Color(0xFF00FF));
				assertNotEquals(look + " " + face + ": E, S, W take their colour", defaultLetters,
					ringPixels(game.frame(), Orb.COMPASS));
				game.written.remove("compassLetterColour");
				// held still: the north mark on the rim, in its colour
				game.written.put("compassWedgesFollow", false);
				game.written.put("compassNorthMarkColour", new Color(0x00FF00));
				assertTrue(look + ": north mark", count(game.frame(), Orb.COMPASS, 0xFF00FF00) > 0);
				game.written.put("compassWedgesFollow", true);
				assertEquals(look + ": no mark while the wedges follow", 0, count(game.frame(), Orb.COMPASS, 0xFF00FF00));
				// the N in the chosen colour
				game.written.put("compassNorthLetterColour", new Color(0x0000FF));
				assertTrue(look + ": N in its colour", count(game.frame(), Orb.COMPASS, 0xFF0000FF) > 0);
				// held still, the letters stay with the wedges (N at the top) while the camera turns a quarter
				when(game.client.getCameraYawTarget()).thenReturn(4096);
				GameToScreen.Frame turned = game.frame();
				assertTrue(look + " " + face + ": N turns with the face", region(turned, Orb.COMPASS, 0xFF0000FF, true) > region(turned, Orb.COMPASS, 0xFF0000FF, false));
				game.written.put("compassWedgesFollow", false);
				turned = game.frame();
				assertTrue(look + " " + face + ": N held at the top", region(turned, Orb.COMPASS, 0xFF0000FF, false) > region(turned, Orb.COMPASS, 0xFF0000FF, true));
				game.written.put("compassWedgesFollow", true);
				when(game.client.getCameraYawTarget()).thenReturn(0);
				if (face == com.superorbs.model.CompassFace.NEEDLE || look == OrbLook.RINGS || look == OrbLook.CLASSIC)
				{
					game.written.put("compassAllLetters", false);
					assertEquals(look + ": letters off", 0, count(game.frame(), Orb.COMPASS, 0xFF0000FF));
					game.written.remove("compassAllLetters");
				}
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	/** Pixels of this colour in the right quarter (east) or the top quarter (north) of the orb. */
	private static int region(GameToScreen.Frame frame, Orb orb, int argb, boolean east)
	{
		Rectangle r = frame.canvas.get(orb);
		int n = 0;
		for (int y = r.y; y < r.y + r.height; y++)
		{
			for (int x = r.x; x < r.x + r.width; x++)
			{
				boolean inEast = x >= r.x + r.width * 2 / 3 && Math.abs(y - r.getCenterY()) < r.height / 4.0;
				boolean inNorth = y < r.y + r.height / 3 && Math.abs(x - r.getCenterX()) < r.width / 4.0;
				if ((east ? inEast : inNorth) && frame.img.getRGB(x, y) == argb)
				{
					n++;
				}
			}
		}
		return n;
	}

	private static int count(GameToScreen.Frame frame, Orb orb, int argb)
	{
		int n = 0;
		for (int px : ringPixels(frame, orb))
		{
			n += px == argb ? 1 : 0;
		}
		return n;
	}

	private static void assertGameArt(GameToScreen.Frame frame, Orb orb, Fake widget)
	{
		assertFalse(widget.hidden);
		assertEquals(0, widget.opacity);
		assertEquals(centre(frame, orb), centre(widget.w.getBounds()));
		assertTrue(orb + " overlay must be transparent", ringPixels(frame, orb).stream().allMatch(px -> px == 0));
	}

	@Test
	public void xpUsesTheGameButtonInEveryLook()
	{
		for (boolean group : new boolean[]{false, true})
		{
			GameToScreen game = game(false, group);
			try
			{
				Controls c = new Controls(game, false);
				Fake xp = c.xp;
				String[] actions = c.xpActions;
				Object[] op = c.xpOp;
				for (OrbLook look : OrbLook.values())
				{
					game.written.put("look", look);
					GameToScreen.Frame frame = ready(game);
					Point at = centre(frame, Orb.XP_ORB);
					assertEquals(group + " " + look + ": the game's button under the ring", at, centre(xp.w.getBounds()));
					assertGameArt(frame, Orb.XP_ORB, xp);
					assertFalse(xp.hidden);
					assertTrue(xp.noClickThrough);
					game.varbit(net.runelite.api.gameval.VarbitID.XPDROPS_ENABLED, 1);
					GameToScreen.Frame on = game.frame();
					assertGameArt(on, Orb.XP_ORB, xp);
					org.mockito.Mockito.verify(xp.w, org.mockito.Mockito.never()).setSpriteId(org.mockito.Mockito.anyInt());
					game.varbit(net.runelite.api.gameval.VarbitID.XPDROPS_ENABLED, 0);
					assertNativeMenu(game, xp, InterfaceID.Orbs.XP_DROPS, actions, op);
					when(game.client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(0, 399));
				}
				game.written.put("orbEnabled_XP_ORB", false);
				game.configChanged("orbEnabled_XP_ORB", "false");
				GameToScreen.Frame off = ready(game);
				assertFalse(off.drawn(Orb.XP_ORB));
				assertEquals(new Rectangle(756, 52, 26, 26), xp.w.getBounds());
				assertEquals(0, xp.opacity);
				assertFalse(xp.noClickThrough);
				game.written.put("orbEnabled_XP_ORB", true);
				game.configChanged("orbEnabled_XP_ORB", "true");
				assertTrue(ready(game).drawn(Orb.XP_ORB));
				game.written.put("hideXpOrb", true);
				game.configChanged("hideXpOrb", "true");
				GameToScreen.Frame hidden = ready(game);
				assertFalse("Hide XP orb hides ours too", hidden.drawn(Orb.XP_ORB));
				assertTrue(xp.hidden);
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/**
	 * Owner live play: a resource pack (client sprite override) replaces the compass art. The ring draws the pack's
	 * compass, not the cache sprite, and switches back when the pack is removed.
	 */
	/**
	 * Owner 2026-12-12 ("make sure the minimap and map orb are easily unhidable for others"): with the minimap and the
	 * world map orb hidden, the compass's right-click menu has "Show minimap" and "Show world map orb" (our entries,
	 * on our control), each brings its part back, and one chat line per session says how.
	 */
	@Test
	public void aHiddenMinimapAndWorldMapOrbComeBackFromTheCompassMenu()
	{
		GameToScreen game = game(false, false);
		try
		{
			Controls c = new Controls(game, false);
			game.written.put("hideMinimap", true);
			game.written.put("hideWorldMap", true);
			game.configChanged("hideMinimap", "true");
			List<String> lines = new java.util.ArrayList<>();
			org.mockito.Mockito.doAnswer(i ->
			{
				lines.add(i.getArgument(2));
				return null;
			}).when(game.client).addChatMessage(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
				org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
			net.runelite.client.eventbus.EventBus events = new net.runelite.client.eventbus.EventBus();
			events.register(game.plugin);
			GameToScreen.Frame frame = ready(game);
			for (int i = 0; i < 20; i++)
			{
				frame = game.frame();
			}
			assertEquals("one minimap line " + lines, 1, lines.stream().filter(l -> l.contains("Show minimap")).count());
			assertEquals("one world map line " + lines, 1,
				lines.stream().filter(l -> l.contains("Show world map orb")).count());
			FakeMenu menu = new FakeMenu(game.client);
			Point compass = centre(frame, Orb.COMPASS);
			menu.hover(game.client, compass.x, compass.y, "Look North");
			events.post(new net.runelite.api.events.ClientTick());
			events.post(new PostMenuSort());
			menu.open = true;
			events.post(new MenuOpened());
			List<String> options = menu.topToBottom();
			assertTrue("Show minimap on the compass " + options, options.contains("Show minimap"));
			assertTrue("Show world map orb on the compass " + options, options.contains("Show world map orb"));
			menu.named("Show world map orb").onClick().accept(menu.named("Show world map orb"));
			org.mockito.Mockito.verify(game.configManager).setConfiguration(SuperOrbsConfig.GROUP, "hideWorldMap",
				(Object) Boolean.FALSE);
			menu.named("Show minimap").onClick().accept(menu.named("Show minimap"));
			org.mockito.Mockito.verify(game.configManager).setConfiguration(SuperOrbsConfig.GROUP, "hideMinimap",
				(Object) Boolean.FALSE);
			assertTrue("hidden while on", c.minimap.hidden && c.globe.hidden);
			// switching the plugin off gives the game's own minimap and globe back
			game.shutDown();
			assertFalse("minimap back", c.minimap.hidden);
			assertFalse("globe back", c.globe.hidden);
			assertFalse(c.backing.hidden);
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void compassDrawsAResourcePackOverride()
	{
		GameToScreen game = game(false, false);
		try
		{
			new Controls(game, false);
			Color packNeedle = new Color(0x10F820);
			BufferedImage packArt = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = packArt.createGraphics();
			g.setColor(packNeedle);
			g.fillRect(14, 4, 4, 11);
			g.dispose();
			net.runelite.api.SpritePixels pack = org.mockito.Mockito.mock(net.runelite.api.SpritePixels.class);
			when(pack.toBufferedImage()).thenReturn(packArt);
			java.util.Map<Integer, net.runelite.api.SpritePixels> overrides = new java.util.HashMap<>();
			when(game.client.getSpriteOverrides()).thenReturn(overrides);
			Point at = centre(ready(game), Orb.COMPASS);
			assertTrue("the cache compass without a pack", hasNeedle(game.frame(), at.x, at.y - 5));
			overrides.put(SpriteID.COMPASS_TEXTURE, pack);
			GameToScreen.Frame packed = game.frame();
			assertTrue("the pack's compass", hasColour(packed, at.x, at.y - 5, packNeedle));
			assertFalse(hasNeedle(packed, at.x, at.y - 5));
			game.frame();
			game.frame();
			org.mockito.Mockito.verify(pack, org.mockito.Mockito.times(1)).toBufferedImage();
			overrides.clear();
			assertTrue("back to the cache compass", hasNeedle(game.frame(), at.x, at.y - 5));
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Owner uses Square: the "Game image" face draws the (pack or game) compass sprite 169 in the square looks, turned
	 * with the camera and kept inside the face; the Needle face (default) never shows it. The four letters still go on
	 * top.
	 */
	@Test
	public void squareGameImageFaceShowsThePackCompass()
	{
		GameToScreen game = game(false, false);
		try
		{
			new Controls(game, false);
			Color packNeedle = new Color(0x10F820);
			BufferedImage packArt = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = packArt.createGraphics();
			g.setColor(packNeedle);
			g.fillRect(14, 4, 4, 11);
			g.dispose();
			net.runelite.api.SpritePixels pack = org.mockito.Mockito.mock(net.runelite.api.SpritePixels.class);
			when(pack.toBufferedImage()).thenReturn(packArt);
			java.util.Map<Integer, net.runelite.api.SpritePixels> overrides = new java.util.HashMap<>();
			overrides.put(169, pack);
			when(game.client.getSpriteOverrides()).thenReturn(overrides);
			for (OrbLook look : new OrbLook[] {OrbLook.SQUARE, OrbLook.ROUNDED_SQUARE})
			{
				game.written.put("look", look);
				game.written.remove("compassFace");
				when(game.client.getCameraYawTarget()).thenReturn(0);
				GameToScreen.Frame needle = ready(game);
				Point at = centre(needle, Orb.COMPASS);
				assertFalse(look + ": the Needle face draws its own art", hasColour(needle, at.x, at.y - 5, packNeedle));
				game.written.put("compassFace", com.superorbs.model.CompassFace.GAME);
				// the art as the pack drew it (with all four letters, its N would be wiped like the game's)
				game.written.put("compassAllLetters", false);
				assertTrue(look + ": the pack's compass", hasColour(game.frame(), at.x, at.y - 5, packNeedle));
				when(game.client.getCameraYawTarget()).thenReturn(4096);
				GameToScreen.Frame turned = game.frame();
				assertTrue(look + ": turned with the camera", hasColour(turned, at.x + 5, at.y, packNeedle));
				assertFalse(hasColour(turned, at.x, at.y - 5, packNeedle));
				// a pack's compass has its own letters: with "All four letters" on it stays untouched, no letters of ours
				game.written.remove("compassAllLetters");
				game.written.put("compassNorthLetterColour", new Color(0x0000FF));
				when(game.client.getCameraYawTarget()).thenReturn(0);
				GameToScreen.Frame packed = game.frame();
				assertTrue(look + ": pack art untouched", hasColour(packed, at.x, at.y - 5, packNeedle));
				assertEquals(look + ": no letters on a pack", 0, count(packed, Orb.COMPASS, 0xFF0000FF));
				// the game's own art takes the letters, as on Rings
				overrides.clear();
				assertTrue(look + ": N on the game image", count(game.frame(), Orb.COMPASS, 0xFF0000FF) > 0);
				overrides.put(169, pack);
				game.written.remove("compassNorthLetterColour");
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Live (pack-lite-ui): a pack's compass already has its letters, so ours doubled them. With sprite 169 overridden
	 * the art is drawn untouched (no N wipe, no letters of ours); the wedges, shade and north mark still work.
	 */
	@Test
	public void aPackCompassKeepsItsOwnLetters()
	{
		GameToScreen game = game(false, false);
		game.written.put("compassWedges", true); // off by default (review 2)
		try
		{
			Controls c = new Controls(game, false);
			Color packNeedle = new Color(0x10F820);
			BufferedImage packArt = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = packArt.createGraphics();
			g.setColor(packNeedle);
			g.fillRect(14, 2, 4, 13);
			g.dispose();
			net.runelite.api.SpritePixels pack = org.mockito.Mockito.mock(net.runelite.api.SpritePixels.class);
			when(pack.toBufferedImage()).thenReturn(packArt);
			java.util.Map<Integer, net.runelite.api.SpritePixels> overrides = new java.util.HashMap<>();
			when(game.client.getSpriteOverrides()).thenReturn(overrides);
			for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.CLASSIC})
			{
				game.written.put("look", look);
				game.written.put("compassNorthLetterColour", new Color(0x0000FF));
				overrides.clear();
				GameToScreen.Frame plain = ready(game);
				Point at = centre(plain, Orb.COMPASS);
				assertTrue(look + ": our letters on the game's art", count(plain, Orb.COMPASS, 0xFF0000FF) > 0);
				overrides.put(169, pack);
				GameToScreen.Frame packed = game.frame();
				assertEquals(look + ": no letters on a pack", 0, count(packed, Orb.COMPASS, 0xFF0000FF));
				game.written.put("compassAllLetters", false);
				assertEquals(look + ": the pack art exactly as with letters off", ringPixels(game.frame(), Orb.COMPASS),
					ringPixels(packed, Orb.COMPASS));
				game.written.remove("compassAllLetters");
				int k = packed.canvas.get(Orb.COMPASS).width / 5;
				assertEquals(look + ": the wedges still click", "Look East", leftClickAt(game, c, at.x + k, at.y));
				assertNotEquals(look + ": and shade", ringPixels(packed, Orb.COMPASS), ringPixels(game.frame(), Orb.COMPASS));
				when(game.client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(5, 395));
				game.plugin.onPostMenuSort(new PostMenuSort());
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	private static List<Integer> ringPixels(GameToScreen.Frame frame, Orb orb)
	{
		Rectangle r = frame.canvas.get(orb);
		List<Integer> out = new java.util.ArrayList<>();
		for (int y = r.y; y < r.y + r.height; y++)
		{
			for (int x = r.x; x < r.x + r.width; x++)
			{
				out.add(frame.img.getRGB(x, y));
			}
		}
		return out;
	}

	private static boolean hasColour(GameToScreen.Frame frame, int x, int y, Color c)
	{
		for (int dx = -1; dx <= 1; dx++)
		{
			for (int dy = -1; dy <= 1; dy++)
			{
				if (frame.img.getRGB(x + dx, y + dy) == c.getRGB())
				{
					return true;
				}
			}
		}
		return false;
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
			game.written.put("compassAllLetters", false); // the game's art pixel for pixel (its N kept)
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
	public void compassSurroundIsRestoredAndNativeGlobeMovesWithItsBacking()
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
			org.mockito.Mockito.verify(c.globe.w, org.mockito.Mockito.never()).setSpriteId(org.mockito.Mockito.anyInt());
			assertNativeMenu(game, c.globe, c.globeId, c.globeActions, c.globeOp);
			SingleOrbDrag drag = game.plugin.singleDrag();
			drag.hotkey().hotkeyPressed();
			Point globe = new Point(350, 220);
			GameToScreen.Frame moved = drop(game, drag, centre(before, Orb.WORLD_MAP), globe);
			assertEquals(globe, centre(moved, Orb.WORLD_MAP));
			assertEquals(globe, centre(c.globe.w.getBounds()));
			assertGameArt(moved, Orb.WORLD_MAP, c.globe);
			assertGameArt(moved, Orb.WORLD_MAP, c.backing);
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
				for (Orb orb : List.of(Orb.COMPASS, Orb.WORLD_MAP))
				{
					Orb other = orb == Orb.COMPASS ? Orb.WORLD_MAP : Orb.COMPASS;
					GameToScreen.Frame start = ready(game);
					Point home = centre(start, orb);
					Point neighbour = centre(start, other);
					int diameter = start.canvas.get(orb).width;
					Point touching = new Point(neighbour.x - diameter, neighbour.y);
					drop(game, drag, home, touching);
					Point landed = centre(game.frame(), orb);
					// owner, live 2026-12-12: a canvas edge within snap reach wins, so the control may go flush to the top
					assertEquals(touching.x, landed.x);
					assertTrue(landed + " " + touching, Math.abs(landed.y - touching.y) <= 12);
					touching = landed;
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

	/**
	 * Owner live test 2026-12-12 (steady layout): Bars, separate, detached and hidden minimap, everything placed by
	 * hand. Alt+right-click on the world map control puts ONLY it back at its automatic spot, drawn on every frame;
	 * every other placed bar and control stays exactly where it was.
	 */
	@Test
	public void resettingOnePlacedControlMovesOnlyThatOne()
	{
		for (boolean detached : new boolean[]{true, false})
		{
			GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "gap", 0,
				"look", OrbLook.BARS, "detachedMinimap", detached, "hideMinimap", detached));
			game.productionOrder = true;
			game.writesStick = true;
			game.frameImageWidth = 1000;
			game.frameImageHeight = 600;
			game.resizeCanvas(1000, 600);
			when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 600));
			try
			{
				new Controls(game, false);
				SingleOrbDrag drag = game.plugin.singleDrag();
				drag.hotkey().hotkeyPressed();
				GameToScreen.Frame f = ready(game);
				Point auto = centre(f, Orb.WORLD_MAP);
				Point[] spots = {new Point(300, 300), new Point(340, 300), new Point(420, 380), new Point(420, 420),
					new Point(600, 450)};
				Orb[] orbs = {Orb.HP, Orb.PRAYER, Orb.RUN, Orb.SPEC, Orb.WORLD_MAP};
				for (int i = 0; i < orbs.length; i++)
				{
					f = drop(game, drag, centre(game.frame(), orbs[i]), spots[i]);
				}
				f = ready(game);
				java.util.Map<Orb, Rectangle> placed = new java.util.EnumMap<>(Orb.class);
				for (Orb o : orbs)
				{
					assertTrue(detached + " " + o + " drawn " + f.canvas, f.drawn(o));
					placed.put(o, f.canvas.get(o));
				}
				assertNotEquals(auto, centre(f, Orb.WORLD_MAP));
				assertTrue(drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, centre(f, Orb.WORLD_MAP),
					MouseEvent.BUTTON3)).isConsumed());
				for (int i = 0; i < 12; i++)
				{
					f = game.frame();
					assertTrue(detached + " frame " + i + ": the map control stays drawn " + f.canvas, f.drawn(Orb.WORLD_MAP));
					for (Orb o : orbs)
					{
						if (o != Orb.WORLD_MAP)
						{
							assertEquals(detached + " frame " + i + ": " + o + " stays", placed.get(o), f.canvas.get(o));
						}
					}
				}
				assertNotEquals(detached + ": left its placed spot", placed.get(Orb.WORLD_MAP), f.canvas.get(Orb.WORLD_MAP));
				drag.hotkey().hotkeyReleased();
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/**
	 * Owner live test 2026-12-12 (second round): Hide minimap and Detached minimap on, the world map control placed by
	 * RuneLite's own Alt-drag (a saved overlay spot, no drag anchor of ours). Alt+right-click brings it back VISIBLE at
	 * its automatic spot ("They stay available with Hide minimap on", README) and its game button works there.
	 */
	@Test
	public void resettingAControlPlacedByRuneLiteBringsItBackVisible()
	{
		for (boolean hidden : new boolean[]{true, false})
		{
			GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "gap", 0,
				"look", OrbLook.BARS, "detachedMinimap", true, "hideMinimap", hidden, "orbEnabled_COMPASS", true,
				"orbEnabled_WORLD_MAP", true, "orbEnabled_XP_ORB", true));
			game.productionOrder = true;
			game.writesStick = true;
			game.frameImageWidth = 1000;
			game.frameImageHeight = 600;
			game.resizeCanvas(1000, 600);
			when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 600));
			try
			{
				Controls c = new Controls(game, false);
				GameToScreen.Frame f = ready(game);
				Point auto = centre(f, Orb.WORLD_MAP);
				// RuneLite's own drag saved the overlay at 509,248 (its keys, origin AUTO/LEFT/TOP)
				when(game.configManager.getConfiguration("runelite", "SuperOrbsWORLD_MAP_preferredLocation", Point.class))
					.thenReturn(new Point(509, 248));
				when(game.configManager.getConfiguration("runelite", "SuperOrbsWORLD_MAP_origin")).thenReturn("AUTO");
				when(game.configManager.getConfiguration("runelite", "SuperOrbsWORLD_MAP_originX")).thenReturn("LEFT");
				when(game.configManager.getConfiguration("runelite", "SuperOrbsWORLD_MAP_originY")).thenReturn("TOP");
				com.superorbs.overlay.SingleOrbOverlay map = (com.superorbs.overlay.SingleOrbOverlay) game.overlays().stream()
					.filter(o -> o instanceof com.superorbs.overlay.SingleOrbOverlay
						&& ((com.superorbs.overlay.SingleOrbOverlay) o).anchorOrb() == Orb.WORLD_MAP).findFirst().orElseThrow();
				map.setPreferredLocation(new Point(509, 248));
				net.runelite.client.events.ConfigChanged saved = new net.runelite.client.events.ConfigChanged();
				saved.setGroup("runelite");
				saved.setKey("SuperOrbsWORLD_MAP_preferredLocation");
				saved.setNewValue("509:248");
				game.plugin.onConfigChanged(saved);
				f = ready(game);
				f = ready(game);
				assertTrue(hidden + ": drawn where RuneLite put it " + f.canvas, f.drawn(Orb.WORLD_MAP));
				Rectangle placedAt = f.canvas.get(Orb.WORLD_MAP);
				assertNotEquals(hidden + " placed away from home", auto, centre(f, Orb.WORLD_MAP));
				SingleOrbDrag drag = game.plugin.singleDrag();
				drag.hotkey().hotkeyPressed();
				assertTrue(hidden + ": ours to reset", drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED,
					centre(placedAt), MouseEvent.BUTTON3)).isConsumed());
				drag.hotkey().hotkeyReleased();
				// RuneLite's reset cleared its keys
				when(game.configManager.getConfiguration("runelite", "SuperOrbsWORLD_MAP_preferredLocation", Point.class))
					.thenReturn(null);
				when(game.configManager.getConfiguration("runelite", "SuperOrbsWORLD_MAP_origin")).thenReturn(null);
				when(game.configManager.getConfiguration("runelite", "SuperOrbsWORLD_MAP_originX")).thenReturn(null);
				when(game.configManager.getConfiguration("runelite", "SuperOrbsWORLD_MAP_originY")).thenReturn(null);
				for (int i = 0; i < 20; i++)
				{
					f = game.frame();
					assertTrue(hidden + " frame " + i + ": the map control is drawn " + f.canvas + " "
						+ com.superorbs.Failsafe.recentWarnings(), f.drawn(Orb.WORLD_MAP));
				}
				Rectangle ring = f.canvas.get(Orb.WORLD_MAP);
				assertNotEquals(hidden + ": left the placed spot", placedAt, ring);
				// its game button sits under the ring (the click is the game's)
				Rectangle button = c.globe.w.getBounds();
				assertTrue(hidden + ": globe button " + button + " under the ring " + ring, ring.contains(
					(int) button.getCenterX(), (int) button.getCenterY()));
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/** As above with the owner's own saved spots (Main profile, 2026-12-12) and the control placed beside the compass. */
	@Test
	public void resettingTheMapControlInTheOwnersLayoutMovesOnlyIt()
	{
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "gap", 0,
			"look", OrbLook.BARS, "detachedMinimap", true, "hideMinimap", true, "orbEnabled_COMPASS", true,
			"orbEnabled_WORLD_MAP", true, "orbEnabled_XP_ORB", true, "arrangement", com.superorbs.layout.Arrangement.ROW));
		String[][] anchors = {{"HP", "END,CENTRE,-238,55"}, {"SPEC", "END,CENTRE,-208,48"},
			{"XP_ORB", "CENTRE,CENTRE,-151,-65"}, {"RUN", "END,CENTRE,-108,48"}, {"COMPASS", "CENTRE,CENTRE,113,36"},
			{"PRAYER", "END,END,-238,-149"}, {"WORLD_MAP", "CENTRE,CENTRE,170,36"}};
		for (String[] a : anchors)
		{
			when(game.configManager.getConfiguration("superorbs", "SuperOrbs" + a[0] + "DragAnchor")).thenReturn(a[1]);
		}
		game.productionOrder = true;
		game.writesStick = true;
		game.frameImageWidth = 1000;
		game.frameImageHeight = 600;
		game.resizeCanvas(1000, 600);
		when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 600));
		try
		{
			new Controls(game, false);
			game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			SingleOrbDrag drag = game.plugin.singleDrag();
			GameToScreen.Frame f = ready(game);
			for (int i = 0; i < 10; i++)
			{
				f = game.frame();
			}
			java.util.Map<Orb, Rectangle> placed = new java.util.EnumMap<>(Orb.class);
			for (Orb o : Orb.values())
			{
				assertTrue(o + " drawn " + f.canvas + " " + com.superorbs.Failsafe.recentWarnings(), f.drawn(o));
				placed.put(o, f.canvas.get(o));
			}
			drag.hotkey().hotkeyPressed();
			assertTrue(drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, centre(f, Orb.WORLD_MAP),
				MouseEvent.BUTTON3)).isConsumed());
			// the release goes on to RuneLite and the game: nothing is left thinking a button or Alt is still down
			assertFalse(drag.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, centre(f, Orb.WORLD_MAP),
				MouseEvent.BUTTON3)).isConsumed());
			for (int i = 0; i < 12; i++)
			{
				f = game.frame();
				assertTrue("frame " + i + ": the map control stays drawn " + f.canvas, f.drawn(Orb.WORLD_MAP));
				for (Orb o : Orb.values())
				{
					if (o != Orb.WORLD_MAP)
					{
						assertEquals("frame " + i + ": " + o + " stays", placed.get(o), f.canvas.get(o));
					}
				}
			}
			assertNotEquals(placed.get(Orb.WORLD_MAP), f.canvas.get(Orb.WORLD_MAP));
			drag.hotkey().hotkeyReleased();
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Owner live test 2026-12-12: "the prayer bar won't go to the bottom of the screen". In the owner's setup (Bars,
	 * separate, detached and hidden minimap, the side panel open at the bottom right) a placed bar sits flush with the
	 * bottom edge, and with the top and left edges, wherever no visible game click target is in the way.
	 */
	@Test
	public void aPlacedBarSitsFlushWithEveryCanvasEdgeInTheOwnersSetup()
	{
		for (boolean detached : new boolean[]{true, false})
		{
			GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "gap", 0,
				"look", OrbLook.BARS, "detachedMinimap", detached, "hideMinimap", detached, "orbEnabled_COMPASS", true,
				"orbEnabled_WORLD_MAP", false, "orbEnabled_XP_ORB", true));
			game.productionOrder = true;
			game.writesStick = true;
			game.frameImageWidth = 1000;
			game.frameImageHeight = 600;
			game.resizeCanvas(1000, 600);
			when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 600));
			try
			{
				new Controls(game, false);
				when(game.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
				game.addWidget(InterfaceID.ToplevelOsrsStretch.SIDE_PANELS, 760, 330, 240, 270);
				SingleOrbDrag drag = game.plugin.singleDrag();
				drag.hotkey().hotkeyPressed();
				GameToScreen.Frame f = ready(game);
				Point[] to = {new Point(700, 599), new Point(300, 599), new Point(300, 0), new Point(0, 300),
					new Point(762, 0)};
				for (Point p : to)
				{
					f = drop(game, drag, centre(game.frame(), Orb.PRAYER), p);
					f = ready(game);
					Rectangle face = f.canvas.get(Orb.PRAYER);
					assertNotNull(detached + " " + p + " drawn", face);
					String where = detached + " " + p + " " + face;
					if (p.y == 599)
					{
						assertEquals(where, 600, face.y + face.height);
					}
					else if (p.y == 0)
					{
						assertEquals(where, 0, face.y);
					}
					else
					{
						assertEquals(where, 0, face.x);
					}
					assertFalse(where, f.gameOrbVisible(Orb.PRAYER));
				}
				drag.hotkey().hotkeyReleased();
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	private static com.superorbs.overlay.SingleOrbOverlay single(GameToScreen game, Orb orb)
	{
		return (com.superorbs.overlay.SingleOrbOverlay) game.overlays().stream()
			.filter(o -> o instanceof com.superorbs.overlay.SingleOrbOverlay
				&& ((com.superorbs.overlay.SingleOrbOverlay) o).anchorOrb() == orb).findFirst().orElseThrow();
	}

	private static GameToScreen ownerSized(Object... extra)
	{
		Object[] base = {"groupOrbs", false, "gap", 0, "detachedMinimap", true, "hideMinimap", true,
			"orbEnabled_COMPASS", true, "orbEnabled_WORLD_MAP", false, "orbEnabled_XP_ORB", true};
		Object[] all = java.util.Arrays.copyOf(base, base.length + extra.length);
		System.arraycopy(extra, 0, all, base.length, extra.length);
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, all));
		game.productionOrder = true;
		game.writesStick = true;
		game.frameImageWidth = 1000;
		game.frameImageHeight = 600;
		game.resizeCanvas(1000, 600);
		when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 600));
		return game;
	}

	/**
	 * Owner live 2026-12-12 (Alt held, RuneLite's boxes showing): each bar's or ring's RuneLite box is its FACE, not the
	 * face with its painted margin, in every look; RuneLite clamps and aligns by that box, so the face goes flush.
	 */
	@Test
	public void everySingleOverlaysRuneLiteBoxIsItsFace()
	{
		for (OrbLook look : new OrbLook[]{OrbLook.BARS, OrbLook.RINGS, OrbLook.CLASSIC, OrbLook.SQUARE,
			OrbLook.ROUNDED_SQUARE})
		{
			GameToScreen game = ownerSized("look", look);
			try
			{
				new Controls(game, false);
				GameToScreen.Frame f = ready(game);
				int checked = 0;
				for (net.runelite.client.ui.overlay.Overlay ov : game.overlays())
				{
					if (!(ov instanceof com.superorbs.overlay.SingleOrbOverlay))
					{
						continue;
					}
					Orb o = ((com.superorbs.overlay.SingleOrbOverlay) ov).anchorOrb();
					Rectangle face = f.canvas.get(o);
					if (face == null || !f.drawn(o))
					{
						continue;
					}
					Rectangle box = new Rectangle(game.placed(ov), game.lastSize.get(ov));
					// a ring's second line (its own text under the face) is the only thing added below
					boolean line = com.superorbs.data.StateBuilder.maySecondLine(game.config, o) && look != OrbLook.BARS;
					assertEquals(look + " " + o + " RuneLite's box " + box, face,
						line ? new Rectangle(box.x, box.y, box.width, face.height) : box);
					checked++;
				}
				assertTrue(look + ": some drawn", checked >= 3);
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/** RuneLite's own drag (Alt on a bar) past the bottom edge: its box is clamped, and that box is the face. */
	@Test
	public void aBarRuneLiteDragsPastTheBottomEndsFaceFlush()
	{
		GameToScreen game = ownerSized("look", OrbLook.BARS);
		try
		{
			new Controls(game, false);
			ready(game);
			com.superorbs.overlay.SingleOrbOverlay prayer = single(game, Orb.PRAYER);
			when(game.configManager.getConfiguration("runelite", "SuperOrbsPRAYER_preferredLocation", Point.class))
				.thenReturn(new Point(300, 590));
			when(game.configManager.getConfiguration("runelite", "SuperOrbsPRAYER_origin")).thenReturn("AUTO");
			when(game.configManager.getConfiguration("runelite", "SuperOrbsPRAYER_originX")).thenReturn("LEFT");
			when(game.configManager.getConfiguration("runelite", "SuperOrbsPRAYER_originY")).thenReturn("TOP");
			prayer.setPreferredLocation(new Point(300, 590));
			net.runelite.client.events.ConfigChanged saved = new net.runelite.client.events.ConfigChanged();
			saved.setGroup("runelite");
			saved.setKey("SuperOrbsPRAYER_preferredLocation");
			saved.setNewValue("300:590");
			game.plugin.onConfigChanged(saved);
			GameToScreen.Frame f = ready(game);
			f = ready(game);
			Rectangle face = f.canvas.get(Orb.PRAYER);
			assertTrue("drawn " + f.canvas, f.drawn(Orb.PRAYER));
			assertEquals("face flush with the bottom " + face, 600, face.y + face.height);
			assertEquals("face where RuneLite put it " + face, 300, face.x);
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Saved spots from before the box became the face (the owner's Main profile: our drag anchors and a RuneLite
	 * spot) keep every face on the same pixels: they were the painted box's corner, and are read as such.
	 */
	@Test
	public void theOwnersEarlierSavedSpotsKeepEveryFaceOnItsPixels()
	{
		GameToScreen game = ownerSized("look", OrbLook.BARS);
		String[][] anchors = {{"PRAYER", "END,END,-238,-149"}, {"SPEC", "END,CENTRE,-208,46"},
			{"RUN", "END,CENTRE,-108,46"}, {"COMPASS", "CENTRE,CENTRE,113,36"}};
		for (String[] a : anchors)
		{
			when(game.configManager.getConfiguration("superorbs", "SuperOrbs" + a[0] + "DragAnchor")).thenReturn(a[1]);
		}
		try
		{
			new Controls(game, false);
			game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			GameToScreen.Frame f = ready(game);
			f = ready(game);
			for (String[] a : anchors)
			{
				Orb o = Orb.valueOf(a[0]);
				String[] v = a[1].split(",");
				int bx = ("END".equals(v[0]) ? 1000 : "CENTRE".equals(v[0]) ? 500 : 0) + Integer.parseInt(v[2]);
				int by = ("END".equals(v[1]) ? 600 : "CENTRE".equals(v[1]) ? 300 : 0) + Integer.parseInt(v[3]);
				com.superorbs.overlay.Footprint foot = single(game, o).footprintNow();
				Point face = new Point(bx + foot.centreX - foot.faceWidth / 2, by + foot.centreY - foot.faceHeight / 2);
				assertTrue(o + " drawn " + f.canvas, f.drawn(o));
				assertEquals(o + " " + f.canvas.get(o), face, f.canvas.get(o).getLocation());
			}
			// a spot RuneLite saved before (its box's corner, no marker in the profile): moved once by the inset
			Point legacy = new Point(300, 200);
			when(game.configManager.getConfiguration("superorbs", "SuperOrbsHPFaceBox")).thenReturn(null);
			when(game.configManager.getConfiguration("runelite", "SuperOrbsHP_preferredLocation", Point.class))
				.thenReturn(legacy);
			game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			game.runQueued();
			com.superorbs.overlay.SingleOrbOverlay hp = single(game, Orb.HP);
			hp.setPreferredLocation(new Point(legacy));
			f = ready(game);
			com.superorbs.overlay.Footprint foot = hp.footprintNow();
			Point in = foot.inset();
			assertEquals("moved by the inset", new Point(legacy.x + in.x, legacy.y + in.y), hp.getPreferredLocation());
			assertTrue("saved", game.savedOverlays.contains(hp));
			assertEquals("marked", "1", game.written.get("SuperOrbsHPFaceBox"));
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Owner live 2026-12-12: "I can't align the compass next to the spec bar and above the HP bar, it pushes it away."
	 * In his layout (his saved spots) the compass dropped with its right edge on the spec bar's left edge and its
	 * bottom on the HP bar's top stays exactly there, flush; a drop a few pixels off snaps flush; the bars he placed
	 * never move.
	 */
	@Test
	public void theCompassSitsFlushBesideTheSpecBarAndAboveTheHpBar()
	{
		for (int off : new int[]{0, 3})
		{
			GameToScreen game = ownerSized("look", OrbLook.BARS, "compassFace", com.superorbs.model.CompassFace.LETTERS);
			String[][] anchors = {{"HP", "END,CENTRE,-239,61"}, {"SPEC", "END,CENTRE,-208,46"},
				{"RUN", "END,CENTRE,-108,46"}, {"PRAYER", "END,END,-238,-149"}, {"XP_ORB", "CENTRE,CENTRE,138,-37"},
				{"COMPASS", "CENTRE,CENTRE,113,36"}};
			for (String[] a : anchors)
			{
				when(game.configManager.getConfiguration("superorbs", "SuperOrbs" + a[0] + "DragAnchor")).thenReturn(a[1]);
			}
			try
			{
				new Controls(game, false);
				game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
				GameToScreen.Frame f = ready(game);
				f = ready(game);
				Rectangle spec = f.canvas.get(Orb.SPEC);
				Rectangle hp = f.canvas.get(Orb.HP);
				Rectangle compass = f.canvas.get(Orb.COMPASS);
				assertTrue(f.canvas.toString(), f.drawn(Orb.SPEC) && f.drawn(Orb.HP) && f.drawn(Orb.COMPASS));
				// right edge on the spec bar's left edge, bottom on the HP bar's top
				Rectangle want = new Rectangle(spec.x - compass.width, hp.y - compass.height, compass.width,
					compass.height);
				for (Orb o : Orb.values())
				{
					Rectangle other = f.canvas.get(o);
					assertFalse("the spot is free of " + o + " " + other, o != Orb.COMPASS && other != null && f.drawn(o)
						&& other.intersects(want));
				}
				java.util.Map<Orb, Rectangle> before = new java.util.EnumMap<>(f.canvas);
				SingleOrbDrag drag = game.plugin.singleDrag();
				drag.hotkey().hotkeyPressed();
				Point to = new Point(centre(want).x - off, centre(want).y - off);
				f = drop(game, drag, centre(compass), to);
				f = ready(game);
				drag.hotkey().hotkeyReleased();
				assertEquals("off " + off + ": the compass flush where dropped " + f.canvas, want, f.canvas.get(Orb.COMPASS));
				for (Orb o : new Orb[]{Orb.SPEC, Orb.HP, Orb.RUN, Orb.PRAYER})
				{
					assertEquals("off " + off + ": " + o + " (placed by hand) never moves", before.get(o), f.canvas.get(o));
				}
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/**
	 * Owner live 2026-12-12: "it's not letting me align it to the inventory". With the side panel open, the prayer bar
	 * and the compass dropped a few pixels off the panel's left edge snap flush to it (face right edge on the panel's
	 * left edge), and the bar's bottom lines up with the panel's bottom.
	 */
	@Test
	public void barsAndControlsSnapFlushToTheSidePanel()
	{
		GameToScreen game = ownerSized("look", OrbLook.BARS);
		try
		{
			new Controls(game, false);
			when(game.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
			game.addWidget(InterfaceID.ToplevelOsrsStretch.SIDE_PANELS, 760, 330, 240, 270);
			Rectangle panel = new Rectangle(760, 330, 240, 270);
			SingleOrbDrag drag = game.plugin.singleDrag();
			drag.hotkey().hotkeyPressed();
			GameToScreen.Frame f = ready(game);
			Rectangle prayer = f.canvas.get(Orb.PRAYER);
			// 4 px short of the panel's left edge and 3 px above its bottom
			Point to = new Point(panel.x - 4 - prayer.width / 2, panel.y + panel.height - 3 - prayer.height / 2);
			f = drop(game, drag, centre(prayer), to);
			f = ready(game);
			Rectangle face = f.canvas.get(Orb.PRAYER);
			assertEquals("flush with the panel " + face, panel.x, face.x + face.width);
			assertEquals("bottoms aligned " + face, panel.y + panel.height, face.y + face.height);
			Rectangle compass = f.canvas.get(Orb.COMPASS);
			to = new Point(panel.x - 3 - compass.width / 2, panel.y + 40 + compass.height / 2);
			f = drop(game, drag, centre(compass), to);
			f = ready(game);
			Rectangle c = f.canvas.get(Orb.COMPASS);
			assertEquals("compass flush with the panel " + c, panel.x, c.x + c.width);
			drag.hotkey().hotkeyReleased();
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * The owner's prayer bar (Main profile 2026-12-12): a RuneLite spot (RIGHT/BOTTOM) with our stored canvas anchor
	 * (CENTRE/END) from before the box became the face. Its face stays on the same pixels after the one-time move, at
	 * the canvas size of that day and at another one, and the anchor keeps following the centre.
	 */
	@Test
	public void theOwnersPrayerSpotWithItsStoredAnchorKeepsItsPixels()
	{
		for (int width : new int[]{1000, 1200})
		{
			GameToScreen game = ownerSized("look", OrbLook.BARS);
			game.saveWritesSpots = true;
			game.resizeCanvas(width, 600);
			game.frameImageWidth = width;
			when(game.client.getRealDimensions()).thenReturn(new Dimension(width, 600));
			String legacy = "-362,-222,AUTO,RIGHT,BOTTOM/CENTRE,END,268,-222";
			when(game.configManager.getConfiguration("superorbs", "SuperOrbsPRAYERFaceBox")).thenReturn(null);
			when(game.configManager.getConfiguration("superorbs", "SuperOrbsPRAYERCanvasAnchor")).thenAnswer(i ->
				game.written.containsKey("SuperOrbsPRAYERCanvasAnchor")
					? String.valueOf(game.written.get("SuperOrbsPRAYERCanvasAnchor")) : legacy);
			when(game.configManager.getConfiguration("runelite", "SuperOrbsPRAYER_preferredLocation", Point.class))
				.thenReturn(new Point(-362, -222));
			when(game.configManager.getConfiguration("runelite", "SuperOrbsPRAYER_origin")).thenReturn("AUTO");
			when(game.configManager.getConfiguration("runelite", "SuperOrbsPRAYER_originX")).thenReturn("RIGHT");
			when(game.configManager.getConfiguration("runelite", "SuperOrbsPRAYER_originY")).thenReturn("BOTTOM");
			try
			{
				new Controls(game, false);
				com.superorbs.overlay.SingleOrbOverlay prayer = single(game, Orb.PRAYER);
				game.origin.put(prayer, () -> new Point(game.canvasW, game.canvasH));
				prayer.setPreferredLocation(new Point(-362, -222));
				game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
				GameToScreen.Frame f = ready(game);
				f = ready(game);
				com.superorbs.overlay.Footprint foot = prayer.footprintNow();
				Dimension face = new Dimension(foot.faceWidth, foot.faceHeight);
				Point in = com.superorbs.render.BarGeometry.inset(face, com.superorbs.BarSizes.scale(game.config));
				// the stored anchor: the painted box's corner 268 px right of the centre, 222 px above the bottom
				Point want = new Point(width / 2 + 268 + in.x, 600 - 222 + in.y);
				assertTrue(width + " drawn " + f.canvas, f.drawn(Orb.PRAYER));
				assertEquals(width + ": " + f.canvas.get(Orb.PRAYER), want, f.canvas.get(Orb.PRAYER).getLocation());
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
			assertGameArt(fallback, Orb.WORLD_MAP, c.globe);
			assertFalse(c.compass.hidden);
			assertFalse(c.compassButton.hidden);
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
			// beyond snap reach of the right edge: kept where dropped
			Point globe = new Point(950, 350);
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

	/**
	 * Owner live test 2026-12-12 (o2-rr), his setup: Bars, single, Hide minimap, Detached minimap, our world map ring
	 * off (the game's globe shows), the compass placed by hand, the block at -372:154 from the top right, and RuneLite's
	 * own modern minimap overlay moved too (his profile: RESIZABLE_MINIMAP_WIDGET saved from the bottom right).
	 * Alt+right-click on the globe resets an overlay there (ours or RuneLite's), and RuneLite then revalidates every
	 * overlay: its own minimap overlay hands the container back to the game. The globe and the Logout X vanished and the
	 * game's compass art was left mid-screen. Every part must stay on the canvas and visible, nothing left stray.
	 */
	@Test
	public void resettingAMinimapOverlayWithTheOwnersSetupLeavesEveryPartVisible()
	{
		for (int run = 0; run < 4; run++)
		{
			String reset = run % 2 == 0 ? "SuperOrbsMinimap" : "RESIZABLE_MINIMAP_WIDGET";
			boolean outside = run >= 2;
			GameToScreen game = game(false, false);
			try
			{
				when(game.client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
				Fake container = game.addWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER, 765, 0, 235, 260);
				// the compass, globe and Logout X live outside the container that RuneLite's overlay moves
				Controls c = new Controls(game, false, outside ? null : container, true);
				Fake stone = outside ? game.addWidget(InterfaceID.ToplevelPreEoc.STONE10, 975, 2, 22, 22)
					: game.addWidget(container, InterfaceID.ToplevelPreEoc.STONE10, 975, 2, 22, 22);
				Fake icon = game.addWidget(stone, InterfaceID.ToplevelPreEoc.ICON10, 978, 5, 16, 16);
				if (!outside)
				{
					Widget[] kids = java.util.Arrays.copyOf(container.children, container.children.length + 1);
					kids[kids.length - 1] = stone.w;
					container.children = kids;
				}
				when(icon.w.getActions()).thenReturn(new String[]{"Logout"});
				// RuneLite's own modern minimap overlay, moved by the player (from the bottom right)
				Point[] core = {new Point(-600, -330)};
				when(game.configManager.getConfiguration("runelite", "RESIZABLE_MINIMAP_WIDGET_preferredLocation", Point.class))
					.thenAnswer(i -> core[0]);
				when(game.configManager.getConfiguration("runelite", "RESIZABLE_MINIMAP_WIDGET_origin"))
					.thenAnswer(i -> core[0] == null ? null : "AUTO");
				when(game.configManager.getConfiguration("runelite", "RESIZABLE_MINIMAP_WIDGET_originX"))
					.thenAnswer(i -> core[0] == null ? null : "RIGHT");
				when(game.configManager.getConfiguration("runelite", "RESIZABLE_MINIMAP_WIDGET_originY"))
					.thenAnswer(i -> core[0] == null ? null : "BOTTOM");
				when(game.configManager.getConfiguration(SuperOrbsConfig.GROUP, "SuperOrbsCOMPASSDragAnchor"))
					.thenReturn("CENTRE,CENTRE,113,36");
				for (Object[] kv : new Object[][]{{"look", OrbLook.BARS}, {"orbEnabled_WORLD_MAP", false},
					{"hideMinimap", true}, {"compassFace", com.superorbs.model.CompassFace.LETTERS}, {"detachedMinimap", true}})
				{
					game.written.put((String) kv[0], kv[1]);
				}
				game.configChanged("detachedMinimap", "true");
				game.plugin.onProfileChanged(null);
				game.runQueued();
				MinimapBlockOverlay handle = (MinimapBlockOverlay) game.overlays().stream()
					.filter(overlay -> overlay instanceof MinimapBlockOverlay).findFirst().orElseThrow();
				// -372:154 from the top right of this 1000 wide canvas
				handle.setPreferredLocation(new Point(628, 154));
				boolean[] revalidate = {false};
				Runnable step = () ->
				{
					handle.render(null);
					game.frame();
					// WidgetOverlays.WidgetOverlay.render, after our pass: a saved spot forces the container there,
					// clamped into its parent; after a reset it hands the container back to the game once
					Rectangle parent = container.w.getParent() == null ? new Rectangle(1000, 400)
						: container.w.getParent().getBounds();
					if (core[0] != null)
					{
						int x = Math.max(parent.x, Math.min(1000 + core[0].x, parent.x + parent.width - container.width));
						int y = Math.max(parent.y, Math.min(400 + core[0].y, parent.y + parent.height - container.height));
						container.w.setForcedPosition(x - parent.x, y - parent.y);
					}
					else if (revalidate[0])
					{
						revalidate[0] = false;
						container.w.setForcedPosition(-1, -1);
						container.w.revalidate();
					}
				};
				for (int i = 0; i < 8; i++)
				{
					step.run();
				}
				reset += outside ? " (parts outside the container)" : "";
				assertVisibleParts(reset + " before", game, c, stone, icon);
				if (reset.equals("SuperOrbsMinimap"))
				{
					game.overlayManager.resetOverlay(handle);
				}
				else
				{
					core[0] = null;
					for (String suffix : new String[]{"_preferredLocation", "_origin", "_originX", "_originY"})
					{
						net.runelite.client.events.ConfigChanged unset = new net.runelite.client.events.ConfigChanged();
						unset.setGroup("runelite");
						unset.setKey("RESIZABLE_MINIMAP_WIDGET" + suffix);
						game.plugin.onConfigChanged(unset);
					}
				}
				revalidate[0] = true;
				for (int i = 0; i < 12; i++)
				{
					step.run();
					assertVisibleParts(reset + " after, frame " + i, game, c, stone, icon);
				}
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/**
	 * Owner live repro 2026-12-12 (o4c): with the orbs placed, we grow the minimap container to the canvas, so RuneLite's
	 * own minimap widget overlay (bounds = the container's) covers the canvas and took Alt+right-click (reset) and
	 * Alt-drag anywhere not covered by a smaller overlay: on the game's globe, on empty canvas. RuneLite picks the
	 * smallest overlay under the mouse (OverlayRenderer) and acts only on a movable one: our unmovable shield, a little
	 * smaller than its grown overlay, is that overlay, so RuneLite's minimap is never reset or dragged by accident and
	 * nothing is taken from the game (owner 2026-12-12: an earlier guard here took such presses itself).
	 */
	@Test
	public void altClicksNeverReachRuneLitesGrownMinimapOverlayAwayFromTheMap()
	{
		for (boolean hidden : new boolean[]{true, false})
		{
			GameToScreen game = game(false, false);
			try
			{
				when(game.client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
				Fake container = game.addWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER, 765, 0, 235, 260);
				Controls c = new Controls(game, false, container);
				game.written.put("look", OrbLook.BARS);
				game.written.put("orbEnabled_PRAYER", true);
				game.written.put("orbEnabled_WORLD_MAP", false);
				game.written.put("hideMinimap", hidden);
				game.configChanged("hideMinimap", String.valueOf(hidden));
				game.configChanged("orbEnabled_PRAYER", "true");
				// Detached minimap off (on by default since 2026-12-13, then an Alt-press on the block is our own minimap
				// drag: MinimapMoveGameToScreenTest): RuneLite's own grown overlay is shielded
				game.written.put("detachedMinimap", false);
				game.configChanged("detachedMinimap", "false");
				// RuneLite's WidgetOverlay for the modern minimap: movable, bounds = the container widget's bounds
				net.runelite.client.ui.overlay.Overlay core = new net.runelite.client.ui.overlay.Overlay()
				{
					{
						setMovable(true);
					}

					@Override
					public String getName()
					{
						return "RESIZABLE_MINIMAP_WIDGET";
					}

					@Override
					public Rectangle getBounds()
					{
						return container.w.getBounds();
					}

					@Override
					public Dimension render(java.awt.Graphics2D g)
					{
						return null;
					}
				};
				game.foreignOverlays.add(core);
				GameToScreen.Frame frame = ready(game);
				frame = ready(game);
				Rectangle grown = container.w.getBounds();
				assertTrue(hidden + ": the container is grown to the canvas " + grown, grown.contains(new Rectangle(1000, 400)));
				SingleOrbDrag drag = game.plugin.singleDrag();
				// owner live 2026-12-12 ("I can't move the orbs or anything around with Alt"): we no longer take presses
				// that are not ours; a shield overlay of ours, smaller than RuneLite's grown one and not movable, is what
				// RuneLite finds under the mouse there, so it neither drags nor resets its minimap overlay
				com.superorbs.overlay.CoreMinimapShield shield = game.plugin.coreShield();
				Rectangle covered = shield.area();
				assertNotNull(hidden + ": shielded", covered);
				assertTrue(hidden + ": the shield is smaller than RuneLite's overlay " + covered + " " + grown,
					(long) covered.width * covered.height < (long) grown.width * grown.height);
				assertTrue(shield.isMovable() == false);
				drag.hotkey().hotkeyPressed();
				Point globe = centre(c.globe.w.getBounds());
				for (Point p : new Point[] {globe, new Point(100, 300)})
				{
					assertTrue(hidden + ": the shield is under " + p, covered.contains(p));
					assertFalse(hidden + ": Alt+right-click at " + p + " is not ours",
						drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, p, MouseEvent.BUTTON3)).isConsumed());
					drag.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, p, MouseEvent.BUTTON3));
					assertFalse(hidden + ": Alt-press at " + p + " is not ours",
						drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, p, MouseEvent.BUTTON1)).isConsumed());
					drag.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, p, MouseEvent.BUTTON1));
				}
				// the prayer bar is ours (its own drag)
				Point bar = centre(frame, Orb.PRAYER);
				assertTrue(drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, bar, MouseEvent.BUTTON1)).isConsumed());
				assertNotNull("our bar is dragged", drag.motion());
				drag.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, bar, MouseEvent.BUTTON1));
				game.frame();
				// on the visible map, Alt + right-click still resets RuneLite's own minimap spot (our chat note's way
				// to let Detached minimap work again), done by us since RuneLite finds the shield there
				Point map = centre(c.minimap.w.getBounds());
				boolean taken = drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, map, MouseEvent.BUTTON3)).isConsumed();
				drag.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, map, MouseEvent.BUTTON3));
				if (!hidden)
				{
					assertTrue("Alt+right-click on the visible map resets RuneLite's minimap overlay", taken);
					org.mockito.Mockito.verify(game.plugin.overlayManager).resetOverlay(core);
				}
				else
				{
					assertFalse(taken);
					org.mockito.Mockito.verify(game.plugin.overlayManager, org.mockito.Mockito.never()).resetOverlay(core);
				}
				drag.hotkey().hotkeyReleased();
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/** RuneLite moving or resetting its own minimap overlay places everything again from the game's layout. */
	@Test
	public void aChangeOfRuneLitesMinimapSpotLaysEverythingOutAgain() throws Exception
	{
		GameToScreen game = game(false, false);
		try
		{
			new Controls(game, false);
			ready(game);
			com.superorbs.nativeorbs.NativeOrbs n = (com.superorbs.nativeorbs.NativeOrbs) game.get("nativeOrbs");
			java.lang.reflect.Field f = com.superorbs.nativeorbs.NativeOrbs.class.getDeclaredField("invalidated");
			f.setAccessible(true);
			assertFalse("steady", (Boolean) f.get(n));
			net.runelite.client.events.ConfigChanged reset = new net.runelite.client.events.ConfigChanged();
			reset.setGroup("runelite");
			reset.setKey("RESIZABLE_MINIMAP_WIDGET_preferredLocation");
			game.plugin.onConfigChanged(reset);
			assertTrue("laid out again on the next frame", (Boolean) f.get(n));
		}
		finally
		{
			game.shutDown();
		}
	}

	/** The game's globe and Logout X shown on the canvas; the game's compass art invisible or under our compass. */
	private static void assertVisibleParts(String why, GameToScreen game, Controls c, Fake stone, Fake icon)
	{
		GameToScreen.Frame frame = game.frame();
		Rectangle canvas = new Rectangle(1000, 400);
		why += " " + com.superorbs.Failsafe.recentWarnings();
		assertFalse(why + ": globe shown", c.globe.w.isHidden());
		assertTrue(why + ": globe on the canvas " + c.globe.w.getBounds(), canvas.contains(c.globe.w.getBounds()));
		assertFalse(why + ": Logout X shown", stone.w.isHidden() || icon.w.isHidden());
		assertTrue(why + ": Logout X on the canvas " + stone.w.getBounds(), canvas.contains(stone.w.getBounds()));
		Rectangle ring = frame.canvas.get(Orb.COMPASS);
		assertNotNull(why + ": our compass drawn", ring);
		Rectangle art = c.compass.w.getBounds();
		boolean invisible = c.compass.w.isHidden() || c.compass.opacity == 255 || !canvas.intersects(art);
		assertTrue(why + ": the game's compass art " + art + " (opacity " + c.compass.opacity + ") stray from our ring "
			+ ring, invisible || ring.contains(art.getCenterX(), art.getCenterY()));
	}

	/**
	 * Owner live test 2026-12-12 (o2-rr): his keys (Bars, single, Hide minimap, Detached minimap, our world map ring
	 * off so the game's globe shows, the block moved), Alt+right-click on the block. RuneLite resets the
	 * SuperOrbsMinimap overlay; the globe and the Logout X vanished and the game's compass art was left mid-screen.
	 * The block must land in the minimap's own place with every part it showed visible and nothing left behind.
	 */
	@Test
	public void resettingTheDetachedBlockPutsEveryPartBackInTheGamesPlace()
	{
		for (boolean hidden : new boolean[]{true, false})
		{
			GameToScreen game = game(false, false);
			try
			{
				when(game.client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
				Fake container = game.addWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER, 765, 0, 235, 260);
				Controls c = new Controls(game, false, container);
				Fake stone = game.addWidget(container, InterfaceID.ToplevelPreEoc.STONE10, 975, 2, 22, 22);
				Fake icon = game.addWidget(container, InterfaceID.ToplevelPreEoc.ICON10, 978, 5, 16, 16);
				Widget[] kids = java.util.Arrays.copyOf(container.children, container.children.length + 2);
				kids[kids.length - 2] = stone.w;
				kids[kids.length - 1] = icon.w;
				container.children = kids;
				when(icon.w.getActions()).thenReturn(new String[]{"Logout"});
				game.written.put("look", OrbLook.BARS);
				game.written.put("orbEnabled_WORLD_MAP", false);
				game.written.put("hideMinimap", hidden);
				game.written.put("detachedMinimap", true);
				game.configChanged("detachedMinimap", "true");
				ready(game);
				MinimapBlockOverlay handle = (MinimapBlockOverlay) game.overlays().stream()
					.filter(overlay -> overlay instanceof MinimapBlockOverlay).findFirst().orElseThrow();
				moveHandle(handle, new Point(400, 154));
				GameToScreen.Frame frame = ready(game);
				// his compass is placed by hand (CENTRE,CENTRE,113,36)
				SingleOrbDrag drag = game.plugin.singleDrag();
				drag.hotkey().hotkeyPressed();
				drop(game, drag, centre(frame, Orb.COMPASS), new Point(613, 336));
				drag.hotkey().hotkeyReleased();
				frame = ready(game);
				Point compass = centre(frame, Orb.COMPASS);
				assertNotEquals(hidden + ": block moved", new Rectangle(975, 2, 22, 22), stone.w.getBounds());
				assertFalse(c.globe.hidden);
				// RuneLite's Alt+right-click on the block
				game.overlayManager.resetOverlay(handle);
				for (int i = 0; i < 12; i++)
				{
					handle.render(null);
					frame = game.frame();
				}
				String why = hidden + ": " + com.superorbs.Failsafe.recentWarnings();
				assertEquals(why + " globe in its place", new Rectangle(938, 202, 24, 24), c.globe.w.getBounds());
				assertFalse(why + " globe shown", c.globe.hidden);
				assertTrue(why + " globe opaque", c.globe.opacity == 0);
				assertEquals(why + " Logout X in its place", new Rectangle(975, 2, 22, 22), stone.w.getBounds());
				assertFalse(why + " Logout X shown", stone.hidden || icon.hidden);
				assertTrue(why + " our compass drawn", frame.drawn(Orb.COMPASS));
				assertEquals(why + " our compass stays where it was placed", compass, centre(frame, Orb.COMPASS));
				Rectangle ring = frame.canvas.get(Orb.COMPASS);
				Rectangle art = c.compass.w.getBounds();
				assertTrue(why + " the game's compass art stays under our ring " + art + " " + ring + " opacity "
					+ c.compass.opacity, c.compass.opacity == 255 || c.compass.hidden
					|| ring.contains(art.getCenterX(), art.getCenterY()));
			}
			finally
			{
				game.shutDown();
			}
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

	/**
	 * Owner live test 2026-12-12 (C): the inventory opened over the world map ring's spot. The ring moves clear of the
	 * side panel and stays drawn; the game's globe never shows under the panel. Closed, the panel moves nothing.
	 */
	@Test
	public void theWorldMapRingSettlesClearOfTheOpenSidePanel()
	{
		GameToScreen game = game(false, false);
		try
		{
			Controls c = new Controls(game, false);
			GameToScreen.Frame f = ready(game);
			Rectangle map = f.canvas.get(Orb.WORLD_MAP);
			assertNotNull(map);
			when(game.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
			// a closed panel (TOPLEVEL_PANEL -1) still has bounds; it moves nothing
			Fake panel = game.addWidget(InterfaceID.ToplevelOsrsStretch.SIDE_PANELS, map.x - 30, map.y - 20, 300, 400);
			game.varc(net.runelite.api.gameval.VarClientID.TOPLEVEL_PANEL, -1);
			for (int i = 0; i < 6; i++)
			{
				f = game.frame();
			}
			assertEquals("a closed panel moves nothing", map, f.canvas.get(Orb.WORLD_MAP));
			game.varc(net.runelite.api.gameval.VarClientID.TOPLEVEL_PANEL, 3);
			Rectangle panelAt = panel.w.getBounds();
			for (int i = 0; i < 20; i++)
			{
				f = game.frame();
				assertTrue(i + ": the map ring stays drawn", f.drawn(Orb.WORLD_MAP));
			}
			Rectangle now = f.canvas.get(Orb.WORLD_MAP);
			assertFalse("clear of the side panel " + now + " " + panelAt, panelAt.intersects(now));
			assertTrue("the game's globe stays under our ring, not shown", c.globe.opacity == 255 || c.globe.hidden
				|| now.contains(centre(c.globe.w.getBounds())));
			assertFalse("the globe is not under the panel " + c.globe.w.getBounds(),
				!c.globe.hidden && c.globe.opacity < 255 && panelAt.intersects(c.globe.w.getBounds()));
		}
		finally
		{
			game.shutDown();
		}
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
		// the game's own entries untouched; ours (Show/Hide minimap, the world map orb's and the XP orb's) only added
		List<MenuEntry> kept = new java.util.ArrayList<>(menu.entries);
		kept.removeIf(e -> e.getType() == MenuAction.RUNELITE && List.of("Show minimap", "Hide minimap",
			"Show world map orb", "Hide world map orb", "Show XP orb", "Hide XP orb").contains(e.getOption()));
		assertEquals(nativeEntries, kept);
	}
}
