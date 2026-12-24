package com.superorbs;

import static com.superorbs.BarsGameToScreenTest.*;
import static org.junit.Assert.*;

import com.superorbs.model.*;
import com.superorbs.render.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import org.junit.Test;

/** "Bar direction": a bar turned the other way is a whole bar there, and turned back it is exactly where it was. */
public class BarDirectionTest
{
	private static GameToScreen.Frame turn(GameToScreen g, Orb o, BarDirection to)
	{
		g.written.put("barDirection_" + o.name(), to);
		g.configChanged("barDirection_" + o.name(), to.name());
		return settle(g);
	}

	private static BarDirection other(Orb o)
	{
		return BarGeometry.vertical(o) ? BarDirection.LYING : BarDirection.STANDING;
	}

	private static int[] pixels(GameToScreen.Frame f)
	{
		return f.img.getRGB(0, 0, f.img.getWidth(), f.img.getHeight(), null, 0, f.img.getWidth());
	}

	@Test
	public void aDraggedBarTurnsOnItsCornerAloneAndBackToTheSamePixels()
	{
		var g = bars("groupOrbs", false);
		try
		{
			save(g, Orb.HP, new Point(200, 300));
			save(g, Orb.PRAYER, new Point(400, 300));
			save(g, Orb.RUN, new Point(600, 300));
			save(g, Orb.SPEC, new Point(200, 500));
			g.hpButtonShown(true); // poisoned: the game offers Cure
			g.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			var before = settle(g);
			for (Orb o : Orb.STATUS_ORBS)
			{
				var was = before.canvas.get(o);
				var own = BarGeometry.vertical(o) ? BarDirection.STANDING : BarDirection.LYING;
				assertArrayEquals("its own direction by name", pixels(before), pixels(turn(g, o, own)));
				var f = turn(g, o, other(o));
				var now = new Rectangle(was.x, was.y, was.height, was.width);
				Map<Orb, Rectangle> want = new EnumMap<>(before.canvas);
				want.put(o, now);
				assertEquals(o + " turned on its corner, the others stay", want, f.canvas);
				assertFalse(f.gameOrbVisible(o));
				for (var p : new Point[] {new Point(now.x + 1, now.y + 1), new Point(now.x + now.width - 2, now.y + now.height - 2)})
				{
					g.mouseAt(p.x, p.y, buttonId(o));
					g.frame();
					assertTrue("the whole bar clicks", button(g, o).contains(p));
					assertEquals(2, g.plugin.hoverLevel(o));
				}
				// RuneLite's own resize: the long side is the length
				var single = single(g, o);
				single.setPreferredSize(BarGeometry.vertical(o) ? new Dimension(140, 26) : new Dimension(26, 140));
				for (int i = 0; i < SuperOrbsPlugin.RESIZE_SETTLE_FRAMES + 3; i++)
					g.frame();
				assertEquals("140", g.written.get("barLength_" + o.name()));
				assertEquals("26", g.written.get("barWidth_" + o.name()));
				g.written.remove("barLength_" + o.name());
				g.written.remove("barWidth_" + o.name());
				g.mouseAt(5, 780, 0);
				assertArrayEquals(o + " back: the same pixels", pixels(before), pixels(turn(g, o, BarDirection.DEFAULT)));
			}
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void aBarAtTheEdgeStaysOnTheCanvasAndAnUntouchedOneTurnsRoundTheGamesOrb()
	{
		var g = bars("groupOrbs", false);
		try
		{
			var before = settle(g);
			var was = before.canvas.get(Orb.RUN);
			var now = turn(g, Orb.RUN, BarDirection.STANDING).canvas.get(Orb.RUN);
			assertTrue("round its middle " + was + now, Math.hypot(was.getCenterX() - now.getCenterX(), was.getCenterY() - now.getCenterY()) <= 60);
			assertEquals(before.canvas, turn(g, Orb.RUN, BarDirection.DEFAULT).canvas);
			save(g, Orb.HP, new Point(g.canvasW - 10, 450));
			g.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			before = settle(g);
			assertEquals(new Rectangle(g.canvasW - 20, 400, 20, 100), before.canvas.get(Orb.HP));
			assertEquals(new Rectangle(g.canvasW - 100, 400, 100, 20), turn(g, Orb.HP, BarDirection.LYING).canvas.get(Orb.HP));
			assertEquals(before.canvas, turn(g, Orb.HP, BarDirection.DEFAULT).canvas);
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void noBarIsLostWhenATurnedOneLandsOnItsNeighbourOrAllTurn()
	{
		for (boolean dragged : new boolean[] {true, false})
		{
			var g = bars("groupOrbs", false);
			g.keep = false;
			try
			{
				if (dragged)
				{
					save(g, Orb.HP, new Point(200, 300));
					save(g, Orb.PRAYER, new Point(240, 300));
					g.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
				}
				var before = settle(g);
				var stored = new HashMap<>(g.written);
				for (Orb o : Orb.STATUS_ORBS)
				{
					turn(g, o, other(o));
					for (int i = 0; i < 140; i++)
						g.frame();
					var f = g.frame();
					assertEquals(o + " " + f.canvas + Failsafe.recentWarnings(), EnumSet.copyOf(Orb.STATUS_ORBS), f.painted);
				}
				for (Orb o : Orb.STATUS_ORBS)
					turn(g, o, BarDirection.DEFAULT);
				for (int i = 0; i < 140; i++)
					g.frame();
				assertEquals("dragged " + dragged, before.canvas, g.frame().canvas);
				g.written.keySet().removeIf(k -> k.startsWith("barDirection_"));
				assertEquals("nothing saved", stored, g.written);
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	@Test
	public void inTheGroupALyingBarIsStackedAndAStandingOneJoinsTheRow()
	{
		var g = bars();
		try
		{
			var before = settle(g);
			var f = turn(g, Orb.HP, BarDirection.LYING);
			assertTrue("under prayer: " + f.canvas, f.canvas.get(Orb.HP).y > f.canvas.get(Orb.PRAYER).getMaxY());
			f = turn(g, Orb.RUN, BarDirection.STANDING);
			assertEquals("beside prayer: " + f.canvas, f.canvas.get(Orb.PRAYER).y, f.canvas.get(Orb.RUN).y);
			assertEquals(EnumSet.allOf(Orb.class).size() - Orb.MAP_CONTROLS.size(), f.painted.size());
			turn(g, Orb.HP, BarDirection.DEFAULT);
			assertArrayEquals(pixels(before), pixels(turn(g, Orb.RUN, BarDirection.DEFAULT)));
		}
		finally
		{
			g.shutDown();
		}
	}

	private static int[] painted(Orb orb, boolean turned, RailSide side, Rectangle face, String text, String time)
	{
		var icon = new BufferedImage(9, 9, BufferedImage.TYPE_INT_ARGB);
		icon.setRGB(4, 4, 0xFFFF00FF);
		var s = OrbState.builder().orb(orb).look(OrbLook.BARS).turned(turned).railSide(side).railGap(1).level(0.3).fraction(0.6)
			.ringColour(Color.CYAN).discColour(Color.RED).lane(Lane.REGEN_POTION).laneProgress(0.5).ghostLevel(OptionalDouble.of(0.8))
			.costMark(OptionalDouble.of(0.9)).costNotch(OptionalDouble.of(0.4)).flickLineProgress(0.7).flickLineColour(Color.WHITE)
			.icon(icon).iconTop(true).text(text).secondLine(time).textColour(Color.GREEN).build();
		var img = new BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB);
		var g = img.createGraphics();
		BarPainter.paint(g, s, face, 1, 0, true, false);
		g.dispose();
		return img.getRGB(0, 0, 200, 200, null, 0, 200);
	}

	/** Fill, rail, lane, dose band, cost marks, flick line and icon: all as on a bar that has this direction by itself. */
	@Test
	public void aTurnedBarIsPaintedLikeOneOfThatDirection()
	{
		var up = new Rectangle(20, 20, 24, 100);
		var flat = new Rectangle(20, 20, 100, 24);
		assertArrayEquals(painted(Orb.HP, false, RailSide.LEFT, up, "", ""), painted(Orb.SPEC, true, RailSide.BOTTOM, up, "", ""));
		assertArrayEquals(painted(Orb.SPEC, false, RailSide.BOTTOM, flat, "", ""), painted(Orb.HP, true, RailSide.LEFT, flat, "", ""));
		for (var side : List.of(RailSide.TOP, RailSide.RIGHT))
			assertArrayEquals("a side the player picked is that side", painted(Orb.SPEC, false, side, flat, "", ""), painted(Orb.HP, true, side, flat, "", ""));
		up.width = 40;
		assertArrayEquals("the time under the number", painted(Orb.PRAYER, false, RailSide.LEFT, up, "54", "1:23"), painted(Orb.RUN, true, RailSide.BOTTOM, up, "54", "1:23"));
		assertArrayEquals("the time beside it", painted(Orb.RUN, false, RailSide.BOTTOM, flat, "54", "1:23"), painted(Orb.PRAYER, true, RailSide.LEFT, flat, "54", "1:23"));
	}
}
