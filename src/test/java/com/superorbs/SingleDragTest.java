package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.overlay.SingleOrbDrag;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.Test;

public class SingleDragTest
{
	private static final int WIDTH = 1000;
	private static final int HEIGHT = 800;
	private static final int PAD = OrbPainter.pad(1);
	private static final int RADIUS = OrbPainter.radius(1);
	private static final Canvas MOUSE = new Canvas();

	@Test
	public void cornerDropsStayOnTheLogicalCanvasInEveryLookAndWindowMode()
	{
		for (OrbLook look : OrbLook.values())
		{
			for (int mode = 0; mode < 4; mode++)
			{
				GameToScreen game = game(look, 0);
				try
				{
					if ((mode & 1) != 0)
					{
						game.fixedMode();
					}
					if ((mode & 2) != 0)
					{
						when(game.client.isStretchedEnabled()).thenReturn(true);
						game.canvasW = WIDTH * 5 / 4;
						game.canvasH = HEIGHT * 5 / 4;
					}
					GameToScreen.Frame frame = ready(game);
					SingleOrbDrag drag = drag(game);
					for (Point corner : new Point[] {new Point(0, 0), new Point(WIDTH - 1, 0),
						new Point(0, HEIGHT - 1), new Point(WIDTH - 1, HEIGHT - 1)})
					{
						// an orb's box is 2 PAD square; a bar's box is its own (the drop keeps the box on the canvas)
						com.superorbs.overlay.Footprint f = look == OrbLook.BARS
							? BarsGameToScreenTest.single(game, Orb.RUN).footprintNow() : com.superorbs.overlay.Footprint.orb(1);
						Point expected = new Point(corner.x == 0 ? f.centreX : WIDTH - (f.boxWidth - f.centreX),
							corner.y == 0 ? f.centreY : HEIGHT - (f.boxHeight - f.centreY));
						press(drag, centre(frame, Orb.RUN));
						assertTrue(drag.mouseDragged(event(MouseEvent.MOUSE_DRAGGED, corner)).isConsumed());
						assertEquals(expected, centre(game.frame(), Orb.RUN));
						assertTrue(drag.mouseReleased(event(MouseEvent.MOUSE_RELEASED, corner)).isConsumed());
						frame = game.frame();
						if (look == OrbLook.BARS)
						{
							// a 100-pixel bar dropped in a corner the other bars use moves to the nearest clear spot
							expected = centre(frame, Orb.RUN);
							Rectangle face = frame.canvas.get(Orb.RUN);
							assertTrue(face + " on the canvas", new Rectangle(0, 0, WIDTH, HEIGHT).contains(face));
						}
						assertEquals(expected, centre(frame, Orb.RUN));
						assertEquals(expected, game.buttonCentre(Orb.RUN));
						assertFalse(frame.gameOrbVisible(Orb.RUN));
						assertEquals(expected, centre(game.frame(), Orb.RUN));
					}
				}
				finally
				{
					game.shutDown();
				}
			}
		}
	}

	@Test
	public void dragAcrossAnotherOrbKeepsBothThenSettlesAtTheRequestedGap()
	{
		for (OrbLook look : OrbLook.values())
		{
			for (int gap : new int[] {0, 9})
			{
				GameToScreen game = game(look, gap);
				try
				{
					GameToScreen.Frame first = ready(game);
					Point target = centre(first, Orb.HP);
					SingleOrbDrag drag = drag(game);
					press(drag, centre(first, Orb.SPEC));
					for (int dy : new int[] {65, 36, 18, 0})
					{
						Point pointer = new Point(target.x, target.y + dy);
						drag.mouseDragged(event(MouseEvent.MOUSE_DRAGGED, pointer));
						GameToScreen.Frame frame = game.frame();
						assertEquals(pointer, centre(frame, Orb.SPEC));
						assertEquals(target, centre(frame, Orb.HP));
						assertFalse(frame.gameOrbVisible(Orb.SPEC));
						assertFalse(frame.gameOrbVisible(Orb.HP));
					}
					drag.mouseReleased(event(MouseEvent.MOUSE_RELEASED, target));
					GameToScreen.Frame frame = game.frame();
					assertEquals(target, centre(frame, Orb.HP));
					Point settled = centre(frame, Orb.SPEC);
					if (look == OrbLook.BARS)
					{
						// bars keep their painted margins apart plus the gap
						Rectangle a = frame.canvas.get(Orb.HP);
						Rectangle b = frame.canvas.get(Orb.SPEC);
						int apart = com.superorbs.overlay.OrbTooltips.gap(a, b);
						assertTrue(look + " gap " + gap + ": " + a + " " + b, apart >= gap
							&& apart <= OrbPainter.outerMargin(a) + OrbPainter.outerMargin(b) + gap + 2);
					}
					else
					{
						assertEquals(2 * RADIUS + gap, target.distance(settled), 0);
					}
					assertEquals(settled, game.buttonCentre(Orb.SPEC));
					assertFalse(frame.gameOrbVisible(Orb.SPEC));
				}
				finally
				{
					game.shutDown();
				}
			}
		}
	}

	@Test
	public void compassDropUsesItsRoundFaceInEveryLook()
	{
		for (OrbLook look : OrbLook.values())
		{
			if (look == OrbLook.BARS)
			{
				continue; // ring geometry; the bars have their own: BarsGameToScreenTest
			}
			GameToScreen game = game(look, 0);
			try
			{
				Point compassCentre = new Point(450, 350);
				int compassRadius = 22;
				Rectangle face = new Rectangle(compassCentre.x - compassRadius, compassCentre.y - compassRadius,
					2 * compassRadius, 2 * compassRadius);
				game.addWidget(InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, face.x, face.y, face.width, face.height);
				game.addWidget(InterfaceID.ToplevelPreEoc.COMPASSCLICK, face.x, face.y, face.width, face.height);
				GameToScreen.Frame first = ready(game);
				SingleOrbDrag drag = drag(game);
				press(drag, centre(first, Orb.RUN));
				Point pointer = new Point(compassCentre.x + 20, compassCentre.y + 20);
				drag.mouseDragged(event(MouseEvent.MOUSE_DRAGGED, pointer));
				assertEquals(pointer, centre(game.frame(), Orb.RUN));
				drag.mouseReleased(event(MouseEvent.MOUSE_RELEASED, pointer));
				GameToScreen.Frame frame = game.frame();
				Rectangle ring = frame.canvas.get(Orb.RUN);
				OrbShape shape = OrbShape.forLook(look);
				assertFalse(shape.overlapsCompass(ring, RADIUS, face));
				assertTrue("drop can use the compass widget's empty corners", shape.intersects(ring, face, RADIUS));
				assertTrue("drop moves only to the nearest usable pixel", centre(frame, Orb.RUN).distance(pointer) < 20);
				assertFalse(frame.gameOrbVisible(Orb.RUN));
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	@Test
	public void aRealPaintFailureShowsTheNativeOrbAtTheLastDrop()
	{
		GameToScreen game = game(OrbLook.RINGS, 0);
		try
		{
			Point from = centre(ready(game), Orb.SPEC);
			Point dropped = new Point(470, 390);
			SingleOrbDrag drag = drag(game);
			press(drag, from);
			drag.mouseReleased(event(MouseEvent.MOUSE_RELEASED, dropped));
			assertEquals(dropped, centre(game.frame(), Orb.SPEC));
			assertNotNull(game.written.get("SuperOrbsSPECDragAnchor"));
			game.breakPainter(Orb.SPEC);
			GameToScreen.Frame failed = game.frame();
			assertFalse(failed.drawn(Orb.SPEC));
			assertTrue(failed.gameOrbVisible(Orb.SPEC));
			assertEquals(dropped, game.buttonCentre(Orb.SPEC));
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void armedSpecialLightsTheWholeFillAndInnerBorderWithoutMovingAnyOrb()
	{
		for (OrbLook look : OrbLook.values())
		{
			if (look == OrbLook.BARS)
			{
				continue; // ring geometry; the bars have their own: BarsGameToScreenTest
			}
			GameToScreen game = game(look, 0);
			try
			{
				game.written.put("reducedMotion", true);
				game.written.put("showNumber_SPEC", false);
				game.frameImageWidth = WIDTH;
				game.frameImageHeight = HEIGHT;
				when(game.spriteManager.getSprite(net.runelite.api.SpriteID.MINIMAP_ORB_SPECIAL_ICON, 0))
					.thenReturn(new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_ARGB));
				game.spec(30);
				GameToScreen.Frame start = ready(game);
				SingleOrbDrag drag = drag(game);
				press(drag, centre(start, Orb.SPEC));
				drag.mouseReleased(event(MouseEvent.MOUSE_RELEASED, centre(start, Orb.HP)));
				GameToScreen.Frame off = game.frame();
				assertEquals(2 * RADIUS, centre(off, Orb.HP).distance(centre(off, Orb.SPEC)), 0);
				GameToScreen.Frame on = game.varp(VarPlayerID.SA_ATTACK, 1).frame();
				assertEquals(look.toString(), off.canvas, on.canvas);
				int gauge = look == OrbLook.CLASSIC ? 12 : OrbPainter.discRadius(1);
				for (int y : new int[] {-6, 6})
				{
					assertTrue(look + " fill at " + y, brightness(on.px(Orb.SPEC, 0, y)) > brightness(off.px(Orb.SPEC, 0, y)) + 80);
				}
				assertTrue("inner border is brighter than the fill", brightness(on.px(Orb.SPEC, gauge - 1, 0)) > brightness(on.px(Orb.SPEC, 6, 0)) + 30);
				assertEquals("no paint extends the footprint", off.px(Orb.SPEC, RADIUS, 0), on.px(Orb.SPEC, RADIUS, 0));
				assertEquals(on.hash(), game.after(450).frame().hash());
				assertEquals(off.hash(), game.varp(VarPlayerID.SA_ATTACK, 0).frame().hash());
				game.written.put("armedHalo", false);
				assertEquals(off.hash(), game.varp(VarPlayerID.SA_ATTACK, 1).frame().hash());
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	private static int brightness(int pixel)
	{
		Color colour = new Color(pixel);
		return colour.getRed() + colour.getGreen() + colour.getBlue();
	}

	/**
	 * Fable review m8: when the left release of an Alt-drag never reaches us (another listener consumed it), the next
	 * plain mouse move with no button down ends the capture, so later presses reach the game again.
	 */
	@Test
	public void aLostReleaseEndsTheCaptureOnTheNextPlainMove()
	{
		GameToScreen game = game(OrbLook.RINGS, 8);
		try
		{
			GameToScreen.Frame frame = ready(game);
			Point start = centre(frame, Orb.PRAYER);
			SingleOrbDrag drag = drag(game);
			press(drag, start);
			drag.mouseDragged(event(MouseEvent.MOUSE_DRAGGED, new Point(start.x - 20, start.y + 20)));
			drag.hotkey().hotkeyReleased();
			// the release is lost; the pointer moves on with no button held
			drag.mouseMoved(new MouseEvent(MOUSE, MouseEvent.MOUSE_MOVED, 0, 0, 200, 200, 0, false, MouseEvent.NOBUTTON));
			MouseEvent later = new MouseEvent(MOUSE, MouseEvent.MOUSE_PRESSED, 0, java.awt.event.InputEvent.BUTTON1_DOWN_MASK,
				300, 300, 1, false, MouseEvent.BUTTON1);
			assertFalse("a later press reaches the game", drag.mousePressed(later).isConsumed());
			// while the button is still held, a move never ends a live drag
			drag.hotkey().hotkeyPressed();
			press(drag, centre(ready(game), Orb.PRAYER));
			drag.mouseMoved(new MouseEvent(MOUSE, MouseEvent.MOUSE_MOVED, 0, java.awt.event.InputEvent.BUTTON1_DOWN_MASK,
				210, 210, 0, false, MouseEvent.NOBUTTON));
			MouseEvent right = new MouseEvent(MOUSE, MouseEvent.MOUSE_PRESSED, 0, 0, 300, 300, 1, false, MouseEvent.BUTTON3);
			assertTrue("still captured while the button is down", drag.mousePressed(right).isConsumed());
		}
		finally
		{
			game.shutDown();
		}
	}

	private static GameToScreen game(OrbLook look, int gap)
	{
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "look", look, "gap", gap));
		game.productionOrder = true;
		game.writesStick = true;
		game.wear(ItemID.DRAGON_DAGGER, -1);
		when(game.client.getRealDimensions()).thenReturn(new Dimension(WIDTH, HEIGHT));
		return game;
	}

	private static GameToScreen.Frame ready(GameToScreen game)
	{
		GameToScreen.Frame frame = game.frame();
		for (int i = 0; i < SuperOrbsPlugin.RETRY_AFTER_FRAMES + 3; i++)
		{
			frame = game.frame();
		}
		return frame;
	}

	private static SingleOrbDrag drag(GameToScreen game)
	{
		SingleOrbDrag drag = game.plugin.singleDrag();
		drag.hotkey().hotkeyPressed();
		return drag;
	}

	private static void press(SingleOrbDrag drag, Point at)
	{
		assertTrue(drag.mousePressed(event(MouseEvent.MOUSE_PRESSED, at)).isConsumed());
	}

	private static MouseEvent event(int type, Point at)
	{
		int button = type == MouseEvent.MOUSE_DRAGGED ? MouseEvent.NOBUTTON : MouseEvent.BUTTON1;
		return new MouseEvent(MOUSE, type, 0, 0, at.x, at.y, 1, false, button);
	}

	private static Point centre(GameToScreen.Frame frame, Orb orb)
	{
		Rectangle ring = frame.canvas.get(orb);
		assertNotNull(orb + " must be drawn", ring);
		assertTrue(orb + " painted this frame", frame.drawn(orb));
		return new Point((int) ring.getCenterX(), (int) ring.getCenterY());
	}
}
