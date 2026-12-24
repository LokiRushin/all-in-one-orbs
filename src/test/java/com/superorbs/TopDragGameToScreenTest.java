package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.render.OrbPainter;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.stretchedmode.StretchedModePlugin;
import net.runelite.client.plugins.stretchedmode.TranslateMouseListener;
import org.junit.Test;

public class TopDragGameToScreenTest
{
	private static final Canvas MOUSE = new Canvas();
	private static final Color LATE_WIDGET = new Color(0x32659A);

	@Test
	public void topEdgeCornersAndCrossingBackKeepTheOrbDrawnAndClickable() throws ReflectiveOperationException
	{
		for (OrbLook look : OrbLook.values())
		{
			if (look == OrbLook.BARS)
			{
				continue; // ring geometry; the bars have their own: BarsGameToScreenTest
			}
			for (int displayScale : new int[] {1, 2})
			{
				for (boolean fixed : new boolean[] {false, true})
				{
					for (boolean stretched : new boolean[] {false, true})
					{
						checkDrag(look, displayScale, fixed, stretched);
					}
				}
			}
		}
	}

	private static void checkDrag(OrbLook look, int displayScale, boolean fixed, boolean stretched)
		throws ReflectiveOperationException
	{
		Dimension display = new Dimension(1920 * displayScale, 1080 * displayScale);
		Dimension logical = fixed ? new Dimension(765, 503)
			: stretched ? new Dimension(display.width / 2, display.height / 2) : new Dimension(display);
		int scale = displayScale * 100;
		int pad = OrbPainter.pad(displayScale);
		int radius = OrbPainter.radius(displayScale);
		MouseManager mouse = GameToScreen.mouseManager();
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "look", look,
			"scalePercent", scale, "orbEnabled_HP", false, "orbEnabled_PRAYER", false, "orbEnabled_SPEC", false), g ->
		{
			g.keep = false;
			g.productionOrder = true;
			g.positionOverlays = true;
			if (fixed)
			{
				g.fixedMode();
			}
			g.resizeCanvas(logical.width, logical.height);
			g.frameImageWidth = logical.width;
			g.frameImageHeight = 256;
			Fake container = g.gameOrb(Orb.RUN)[0].parent;
			container.homeRelX = container.relX = logical.width - 240;
			container.homeRelY = container.relY = 0;
			for (Orb other : new Orb[] {Orb.HP, Orb.PRAYER, Orb.SPEC})
			{
				g.gameOrb(other)[0].hidden = true;
			}
			when(g.client.getRealDimensions()).thenReturn(logical);
			when(g.client.isStretchedEnabled()).thenReturn(stretched);
			if (stretched)
			{
				when(g.client.getStretchedDimensions()).thenReturn(display);
				mouse.registerMouseListener(0, new TranslateMouseListener(g.client));
			}
			g.setPlugin("mouseManager", mouse);
		});
		try
		{
			game.overlays().stream()
				.filter(overlay -> overlay instanceof com.superorbs.overlay.SingleOrbOverlay)
				.filter(overlay -> ((com.superorbs.overlay.SingleOrbOverlay) overlay).anchorOrb() == Orb.RUN)
				.findFirst().orElseThrow().setPreferredLocation(new Point(logical.width / 2 - pad, 130));
			Point middle = new Point(logical.width / 2, 0);
			Fake xp = game.addWidget(InterfaceID.Orbs.XP_DROPS, middle.x - 18, 0, 36, 30);
			game.lateWidgets = g ->
			{
				g.setColor(LATE_WIDGET);
				g.fillRect(0, 0, logical.width, 100);
			};
			GameToScreen.Frame frame = game.frame();
			for (int i = 0; i < 3; i++)
			{
				frame = game.frame();
			}
			game.plugin.singleDrag().hotkey().hotkeyPressed();
			Dimension input = stretched ? display : logical;
			for (Point edge : new Point[] {middle, new Point(0, 0), new Point(logical.width - 1, 0)})
			{
				String context = look + " x" + displayScale + " fixed=" + fixed + " stretched=" + stretched + " edge=" + edge;
				Point expected = new Point(Math.max(pad, Math.min(edge.x, logical.width - pad)), pad);
				Point start = centre(frame, context);
				assertTrue(context + " press", mouse.processMousePressed(event(MouseEvent.MOUSE_PRESSED, start, logical, input)).isConsumed());
				Point outside = new Point(edge.x, -45);
				assertTrue(mouse.processMouseDragged(event(MouseEvent.MOUSE_DRAGGED, outside, logical, input)).isConsumed());
				assertAt(context + " outside", game.frame(), expected);
				Point inside = new Point(expected.x, 120);
				assertTrue(mouse.processMouseDragged(event(MouseEvent.MOUSE_DRAGGED, inside, logical, input)).isConsumed());
				assertAt(context + " back inside", game.frame(), inside);
				assertTrue(mouse.processMouseDragged(event(MouseEvent.MOUSE_DRAGGED, edge, logical, input)).isConsumed());
				assertAt(context + " edge", game.frame(), expected);
				assertTrue(mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, outside, logical, input)).isConsumed());
				frame = game.frame();
				Point drop = centre(frame, context);
				if (edge.equals(middle))
				{
					assertTrue(context, drop.distance(expected) <= 30 + OrbPainter.outerReach(radius) - pad);
					assertFalse(context + " native controls must keep their click targets",
						game.buttonBox(Orb.RUN).intersects(xp.w.getBounds()));
					assertFalse(context, com.superorbs.render.OrbShape.forLook(look)
						.intersects(frame.canvas.get(Orb.RUN), xp.w.getBounds(), OrbPainter.outerReach(radius)));
				}
				else
				{
					assertEquals(context, expected, drop);
				}
				assertAt(context + " released", frame, drop);
				assertEquals(context, drop, game.buttonCentre(Orb.RUN));
				assertAt(context + " following frame", game.frame(), drop);
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void stretchCanBeTurnedOnAfterTheOrbsHaveRegistered() throws ReflectiveOperationException
	{
		MouseManager mouse = GameToScreen.mouseManager();
		Dimension logical = new Dimension(1000, 800);
		Dimension display = new Dimension(1920, 1080);
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "groupOrbs", false), g ->
		{
			g.setPlugin("mouseManager", mouse);
			g.positionOverlays = true;
			g.productionOrder = true;
			when(g.client.getRealDimensions()).thenReturn(logical);
			when(g.client.getStretchedDimensions()).thenReturn(display);
		});
		TranslateMouseListener translate = new TranslateMouseListener(game.client);
		try
		{
			Point at = centre(game.frame(), "before stretch");
			StretchedModePlugin stretch = new StretchedModePlugin();
			mouse.registerMouseListener(0, translate);
			when(game.client.isStretchedEnabled()).thenReturn(true);
			game.plugin.onPluginChanged(new net.runelite.client.events.PluginChanged(stretch, true));
			game.plugin.singleDrag().hotkey().hotkeyPressed();
			assertTrue(mouse.processMousePressed(event(MouseEvent.MOUSE_PRESSED, at, logical, display)).isConsumed());
			assertTrue(mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, at, logical, display)).isConsumed());

			mouse.unregisterMouseListener(translate);
			when(game.client.isStretchedEnabled()).thenReturn(false);
			game.plugin.onPluginChanged(new net.runelite.client.events.PluginChanged(stretch, false));
			Point restored = centre(game.frame(), "after stretch");
			assertTrue(mouse.processMousePressed(event(MouseEvent.MOUSE_PRESSED, restored, logical, logical)).isConsumed());
			assertTrue(mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, restored, logical, logical)).isConsumed());
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Final review C1: a moved single ring is presented on top of later widgets, but never over the game's open
	 * right-click menu: while a menu is open it is drawn in the normal pass (the menu, here the late widget, covers
	 * it), it still counts as drawn (the game's orb is not handed back) and it is on top again once the menu closes.
	 */
	@Test
	public void aMovedRingNeverCoversTheOpenMenu() throws ReflectiveOperationException
	{
		Dimension logical = new Dimension(1000, 600);
		MouseManager mouse = GameToScreen.mouseManager();
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "groupOrbs", false,
			"orbEnabled_HP", false, "orbEnabled_PRAYER", false, "orbEnabled_SPEC", false), g ->
		{
			g.keep = false;
			g.productionOrder = true;
			g.positionOverlays = true;
			g.resizeCanvas(logical.width, logical.height);
			g.frameImageWidth = logical.width;
			g.frameImageHeight = logical.height;
			for (Orb other : new Orb[] {Orb.HP, Orb.PRAYER, Orb.SPEC})
			{
				g.gameOrb(other)[0].hidden = true;
			}
			when(g.client.getRealDimensions()).thenReturn(logical);
			g.setPlugin("mouseManager", mouse);
		});
		try
		{
			GameToScreen.Frame frame = game.frame();
			for (int i = 0; i < 3; i++)
			{
				frame = game.frame();
			}
			game.plugin.singleDrag().hotkey().hotkeyPressed();
			Point start = centre(frame, "start");
			Point drop = new Point(400, 300);
			assertTrue(mouse.processMousePressed(event(MouseEvent.MOUSE_PRESSED, start, logical, logical)).isConsumed());
			assertTrue(mouse.processMouseDragged(event(MouseEvent.MOUSE_DRAGGED, drop, logical, logical)).isConsumed());
			assertTrue(mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, drop, logical, logical)).isConsumed());
			game.plugin.singleDrag().hotkey().hotkeyReleased();
			game.lateWidgets = g ->
			{
				g.setColor(LATE_WIDGET);
				g.fillRect(0, 0, logical.width, logical.height);
			};
			for (int i = 0; i < 3; i++)
			{
				frame = game.frame();
			}
			assertAt("moved, no menu: on top", frame, drop);
			game.menuOpen(true);
			for (int i = 0; i < 3; i++)
			{
				frame = game.frame();
				assertEquals("menu open: the menu covers the ring", LATE_WIDGET.getRGB(), frame.px(Orb.RUN, 0, 0));
				assertTrue("menu open: still counted as drawn", frame.painted.contains(Orb.RUN));
				assertFalse("menu open: the game's orb is not handed back", frame.gameOrbVisible(Orb.RUN));
			}
			game.menuOpen(false);
			frame = game.frame();
			assertAt("menu closed: on top again", frame, drop);
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Owner 2026-12-13 ("with other tooltips on, the prayers hide behind the bars"): a moved ring is drawn on top of
	 * later widgets, but never over RuneLite's tooltips (other plugins' too) nor over the game's own tooltip widgets.
	 */
	@Test
	public void aMovedRingNeverCoversATooltip() throws ReflectiveOperationException
	{
		Dimension logical = new Dimension(1000, 600);
		MouseManager mouse = GameToScreen.mouseManager();
		net.runelite.client.ui.overlay.tooltip.TooltipManager tips = new net.runelite.client.ui.overlay.tooltip.TooltipManager();
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "groupOrbs", false,
			"orbEnabled_HP", false, "orbEnabled_PRAYER", false, "orbEnabled_SPEC", false), g ->
		{
			g.keep = false;
			g.productionOrder = true;
			g.positionOverlays = true;
			g.resizeCanvas(logical.width, logical.height);
			g.frameImageWidth = logical.width;
			g.frameImageHeight = logical.height;
			for (Orb other : new Orb[] {Orb.HP, Orb.PRAYER, Orb.SPEC})
			{
				g.gameOrb(other)[0].hidden = true;
			}
			when(g.client.getRealDimensions()).thenReturn(logical);
			g.setPlugin("mouseManager", mouse);
			g.setPlugin("tooltipManager", tips);
		});
		try
		{
			GameToScreen.Frame frame = game.frame();
			for (int i = 0; i < 3; i++)
			{
				frame = game.frame();
			}
			game.plugin.singleDrag().hotkey().hotkeyPressed();
			Point start = centre(frame, "start");
			Point drop = new Point(400, 300);
			assertTrue(mouse.processMousePressed(event(MouseEvent.MOUSE_PRESSED, start, logical, logical)).isConsumed());
			assertTrue(mouse.processMouseDragged(event(MouseEvent.MOUSE_DRAGGED, drop, logical, logical)).isConsumed());
			assertTrue(mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, drop, logical, logical)).isConsumed());
			game.plugin.singleDrag().hotkey().hotkeyReleased();
			// a RuneLite tooltip over the ring (another plugin adds it while the overlays draw)
			game.lateWidgets = g ->
			{
				g.setColor(LATE_WIDGET);
				g.fillRect(drop.x - 20, drop.y - 20, 40, 40);
			};
			game.afterBeforeRender = () -> tips.add(new net.runelite.client.ui.overlay.tooltip.Tooltip("Protect from Magic"));
			for (int i = 0; i < 3; i++)
			{
				frame = game.frame();
				assertEquals("tooltip: on top of the ring", LATE_WIDGET.getRGB(), frame.px(Orb.RUN, 0, 0));
				assertTrue("tooltip: still counted as drawn", frame.painted.contains(Orb.RUN));
				assertFalse("tooltip: the game's orb is not handed back", frame.gameOrbVisible(Orb.RUN));
				tips.clear();
			}
			game.afterBeforeRender = () -> { };
			frame = game.frame();
			assertAt("no tooltip: on top again", frame, drop);
			// the game's own prayer tooltip (a widget, drawn before any overlay) over the ring
			game.lateWidgets = g -> { };
			// live 2026-12-23: the stat boost panel's tooltip layer is always there, empty and 512 x 334; it hid every orb under it
			game.addWidget(InterfaceID.StatBoostsHud.TOOLTIP, 0, 0, 512, 334);
			assertAt("empty tooltip layer", game.frame(), drop);
			Fake tip = game.addWidget(InterfaceID.Prayerbook.TOOLTIP, drop.x - 8, drop.y - 8, 16, 16);
			tip.children = new net.runelite.api.widgets.Widget[] {null, new Fake(tip, drop.x - 8, drop.y - 8, 16, 16).w};
			frame = game.frame();
			assertEquals("game tooltip: nothing of the ring over it", 0, frame.px(Orb.RUN, 0, 0));
			assertNotEquals("game tooltip: the rest of the ring is drawn", 0, frame.px(Orb.RUN, 0, 12));
			tip.hidden = true;
			frame = game.frame();
			assertAt("game tooltip closed: whole again", frame, drop);
		}
		finally
		{
			game.shutDown();
		}
	}

	private static Point centre(GameToScreen.Frame frame, String context)
	{
		Rectangle ring = frame.canvas.get(Orb.RUN);
		assertNotNull(context + " run orb", ring);
		assertTrue(context + " run orb presented", frame.painted.contains(Orb.RUN));
		return new Point((int) ring.getCenterX(), (int) ring.getCenterY());
	}

	private static void assertAt(String context, GameToScreen.Frame frame, Point expected)
	{
		assertEquals(context, expected, centre(frame, context));
		assertFalse(context, frame.gameOrbVisible(Orb.RUN));
		assertNotEquals(context + " later widget covered the orb", LATE_WIDGET.getRGB(), frame.px(Orb.RUN, 0, 0));
		assertNotEquals(context + " no centre pixel", 0, frame.px(Orb.RUN, 0, 0));
	}

	private static MouseEvent event(int type, Point at, Dimension game, Dimension input)
	{
		int x = (int) Math.ceil(at.x * (input.width / game.getWidth()));
		int y = (int) Math.ceil(at.y * (input.height / game.getHeight()));
		int button = type == MouseEvent.MOUSE_DRAGGED ? MouseEvent.NOBUTTON : MouseEvent.BUTTON1;
		return new MouseEvent(MOUSE, type, 0, 0, x, y, 1, false, button);
	}
}
