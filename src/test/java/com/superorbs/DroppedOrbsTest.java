package com.superorbs;

import static org.junit.Assert.*;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.*;
import com.superorbs.overlay.SingleOrbDrag;
import java.awt.*;
import java.awt.event.MouseEvent;
import org.junit.Test;

/** Orbs dropped by hand: an Alt-click alone saves nothing, and a smaller canvas never loses or stacks them. */
public class DroppedOrbsTest
{
	private static final Canvas MOUSE = new Canvas();

	/** An Alt-click (press and release on the same pixel) is no drag: nothing may be saved, nothing may move. */
	@Test
	public void altClickWithoutMovingSavesNothing()
	{
		StringBuilder bad = new StringBuilder();
		for (OrbLook look : OrbLook.values())
		{
			GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "look", look, "gap", 8));
			game.productionOrder = true;
			game.writesStick = true;
			game.wear(net.runelite.api.gameval.ItemID.DRAGON_DAGGER, -1);
			when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 800));
			try
			{
				GameToScreen.Frame frame = game.frame();
				for (int i = 0; i < SuperOrbsPlugin.RETRY_AFTER_FRAMES + 3; i++)
					frame = game.frame();
				Rectangle was = frame.canvas.get(Orb.SPEC);
				Point at = new Point((int) was.getCenterX(), (int) was.getCenterY());
				SingleOrbDrag drag = game.plugin.singleDrag();
				drag.hotkey().hotkeyPressed();
				drag.mousePressed(event(MouseEvent.MOUSE_PRESSED, at));
				game.frame();
				drag.mouseReleased(event(MouseEvent.MOUSE_RELEASED, at));
				game.frame();
				Rectangle now = game.frame().canvas.get(Orb.SPEC);
				if (game.written.get("SuperOrbsSPECDragAnchor") != null || !was.equals(now))
					bad.append("\n").append(look).append(": ").append(was).append(" -> ").append(now).append(", saved ").append(game.written.get("SuperOrbsSPECDragAnchor"));
			}
			finally
			{
				game.shutDown();
			}
		}
		assertEquals("", bad.toString());
	}

	/** Dropped orbs stay on a smaller canvas, never lie on each other, and come back to the same pixel. */
	@Test
	public void droppedOrbsSurviveShrinkingAndGrowingTheCanvas()
	{
		java.util.Random r = new java.util.Random(11);
		StringBuilder bad = new StringBuilder();
		int checked = 0;
		int notDrawn = 0;
		for (OrbLook look : OrbLook.values())
		{
			for (int round = 0; round < 4; round++)
			{
				GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "look", look, "gap", 8));
				game.productionOrder = true;
				game.writesStick = true;
				game.wear(net.runelite.api.gameval.ItemID.DRAGON_DAGGER, -1);
				size(game, 1000, 800);
				try
				{
					GameToScreen.Frame frame = steady(game);
					SingleOrbDrag drag = game.plugin.singleDrag();
					for (Orb o : Orb.STATUS_ORBS)
					{
						// the first round: all four into the bottom right corner; else anywhere
						Point to = round == 0 ? new Point(960 - r.nextInt(30), 760 - r.nextInt(30)) : new Point(r.nextInt(1000), r.nextInt(800));
						Rectangle at = frame.canvas.get(o);
						drag.hotkey().hotkeyPressed();
						drag.mousePressed(event(MouseEvent.MOUSE_PRESSED, new Point((int) at.getCenterX(), (int) at.getCenterY())));
						drag.mouseReleased(event(MouseEvent.MOUSE_RELEASED, to));
						frame = steady(game);
					}
					java.util.Map<Orb, Rectangle> home = new java.util.EnumMap<>(frame.canvas);
					for (int[] wh : new int[][] {{765, 503}, {900, 420}, {1400, 1000}, {1000, 800}})
					{
						size(game, wh[0], wh[1]);
						frame = steady(game);
						for (Orb a : Orb.STATUS_ORBS)
						{
							Rectangle ra = frame.canvas.get(a);
							checked++;
							if (ra == null)
							{
								notDrawn++;
								if (!frame.gameOrbVisible(a))
									bad.append("\n").append(look).append(" ").append(wh[0]).append("x").append(wh[1]).append(" ").append(a).append(" gone, and no game orb");
								continue;
							}
							if (!new Rectangle(wh[0], wh[1]).contains(ra))
								bad.append("\n").append(look).append(" off canvas ").append(wh[0]).append("x").append(wh[1]).append(" ").append(a).append(ra);
							for (Orb b : Orb.STATUS_ORBS)
							{
								Rectangle rb = frame.canvas.get(b);
								if (a.ordinal() < b.ordinal() && rb != null && (look == OrbLook.BARS || look == OrbLook.SQUARE ? ra.intersects(rb)
									: Math.hypot(ra.getCenterX() - rb.getCenterX(), ra.getCenterY() - rb.getCenterY()) < 32))
									bad.append("\n").append(look).append(" overlap ").append(wh[0]).append("x").append(wh[1]).append(" ").append(a).append(ra).append(b).append(rb);
							}
							if (wh[0] == 1000 && !ra.equals(home.get(a)))
								bad.append("\n").append(look).append(" round ").append(round).append(" not back: ").append(a).append(home.get(a)).append(" -> ").append(ra);
						}
					}
				}
				finally
				{
					game.shutDown();
				}
			}
		}
		System.out.println("R1RESIZE checked " + checked + ", given back to the game " + notDrawn);
		assertEquals("", bad.toString());
	}

	private static GameToScreen.Frame steady(GameToScreen game)
	{
		GameToScreen.Frame frame = game.frame();
		for (int i = 0; i < SuperOrbsPlugin.RETRY_AFTER_FRAMES + 3; i++)
			frame = game.frame();
		return frame;
	}

	private static void size(GameToScreen game, int w, int h)
	{
		when(game.client.getCanvasWidth()).thenReturn(w);
		when(game.client.getCanvasHeight()).thenReturn(h);
		when(game.client.getRealDimensions()).thenReturn(new Dimension(w, h));
		game.canvasW = w;
		game.canvasH = h;
	}

	private static MouseEvent event(int type, Point at)
	{
		return new MouseEvent(MOUSE, type, 0, 0, at.x, at.y, 1, false, MouseEvent.BUTTON1);
	}
}
