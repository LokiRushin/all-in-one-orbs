package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.Palette;
import com.superorbs.model.RailSide;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import org.junit.Test;

/**
 * Owner 2026-12-12: "Give the option for the bars to move their regen bars to any side, and with a 0 pixel range so
 * they can touch." Each bar's timer rail on any side, with any gap (0 = touching the bar); the face never changes.
 */
public class BarRailSideTest
{
	private static final Rectangle UPRIGHT = new Rectangle(20, 20, 20, 100);
	private static final Rectangle FLAT = new Rectangle(20, 20, 100, 16);

	private static Rectangle face(Orb orb)
	{
		return BarGeometry.vertical(orb) ? UPRIGHT : FLAT;
	}

	@Test
	public void theDefaultsAreTodaysLook()
	{
		for (Orb orb : Orb.STATUS_ORBS)
		{
			Rectangle f = face(orb);
			OrbState s = OrbState.builder().orb(orb).look(OrbLook.BARS).build();
			assertEquals(orb + " rail", BarGeometry.rail(orb, f, 1.0), BarGeometry.rail(s, f, 1.0));
			assertEquals(orb + " body", BarGeometry.body(orb, f, 1.0), BarGeometry.body(s, f, 1.0));
			OrbState set = OrbState.builder().orb(orb).look(OrbLook.BARS).railSide(BarGeometry.defaultSide(orb))
				.railGap(1).build();
			assertEquals(orb + " default settings", BarGeometry.rail(orb, f, 1.0), BarGeometry.rail(set, f, 1.0));
			assertEquals(orb + " default settings", BarGeometry.body(orb, f, 1.0), BarGeometry.body(set, f, 1.0));
		}
		assertEquals(RailSide.LEFT, BarGeometry.defaultSide(Orb.HP));
		assertEquals(RailSide.LEFT, BarGeometry.defaultSide(Orb.PRAYER));
		assertEquals(RailSide.BOTTOM, BarGeometry.defaultSide(Orb.RUN));
		assertEquals(RailSide.BOTTOM, BarGeometry.defaultSide(Orb.SPEC));
	}

	@Test
	public void everySideAndGapKeepsTheRailInsideTheFace()
	{
		for (Orb orb : Orb.STATUS_ORBS)
		{
			Rectangle f = face(orb);
			for (RailSide side : RailSide.values())
			{
				for (int gap : new int[]{0, 1, 4})
				{
					OrbState s = OrbState.builder().orb(orb).look(OrbLook.BARS).railSide(side).railGap(gap).build();
					Rectangle rail = BarGeometry.rail(s, f, 1.0);
					Rectangle body = BarGeometry.body(s, f, 1.0);
					String at = orb + " " + side + " gap " + gap;
					assertNotNull(at, rail);
					assertTrue(at + " rail in the face", f.contains(rail));
					assertTrue(at + " body in the face", f.contains(body));
					int separation = gap == 0 ? -1 : gap;
					int w = BarGeometry.railWidth(1.0);
					switch (side)
					{
						case LEFT:
							assertEquals(at, new Rectangle(f.x, f.y, w, f.height), rail);
							assertEquals(at, rail.x + w + separation, body.x);
							assertEquals(at, f.x + f.width, body.x + body.width);
							break;
						case RIGHT:
							assertEquals(at, new Rectangle(f.x + f.width - w, f.y, w, f.height), rail);
							assertEquals(at, rail.x - separation, body.x + body.width);
							assertEquals(at, f.x, body.x);
							break;
						case TOP:
							assertEquals(at, new Rectangle(f.x, f.y, f.width, w), rail);
							assertEquals(at, rail.y + w + separation, body.y);
							assertEquals(at, f.y + f.height, body.y + body.height);
							break;
						default:
							assertEquals(at, new Rectangle(f.x, f.y + f.height - w, f.width, w), rail);
							assertEquals(at, rail.y - separation, body.y + body.height);
							assertEquals(at, f.y, body.y);
							break;
					}
				}
			}
		}
	}

	@Test
	public void theRailIsPaintedWhereItIsAndFillsAlongItsLength()
	{
		for (Orb orb : Orb.STATUS_ORBS)
		{
			Rectangle f = face(orb);
			for (RailSide side : RailSide.values())
			{
				OrbState s = OrbState.builder().orb(orb).look(OrbLook.BARS).text("54").level(0.5).fraction(1.0)
					.ringColour(Color.MAGENTA).discColour(Palette.PRAYER).railSide(side).railGap(0).build();
				BufferedImage img = new BufferedImage(160, 160, BufferedImage.TYPE_INT_ARGB);
				Graphics2D g = img.createGraphics();
				try
				{
					BarPainter.paint(g, s, f, 1.0, 0, true, false);
				}
				finally
				{
					g.dispose();
				}
				Rectangle rail = BarGeometry.rail(s, f, 1.0);
				int x = rail.x + rail.width / 2;
				int y = rail.y + rail.height / 2;
				assertEquals(orb + " " + side + " full rail is the ring colour", Color.MAGENTA.getRGB() | 0xFF000000,
					img.getRGB(x, y) | 0xFF000000);
			}
		}
	}

	@Test
	public void outlinedRailKeepsTheTimerAndBodyInsideTheFace()
	{
		for (Orb orb : Orb.STATUS_ORBS)
		{
			for (RailSide side : RailSide.values())
			{
				for (int gap : new int[]{0, 1})
				{
					checkOutline(orb, side, gap, 1.0);
					checkOutline(orb, side, gap, 1.5);
				}
			}
		}
	}

	private static void checkOutline(Orb orb, RailSide side, int gap, double scale)
	{
		Rectangle f = new Rectangle(BarGeometry.face(orb, 100, 20, scale));
		f.translate(3, 3);
		OrbState s = OrbState.builder().orb(orb).look(OrbLook.BARS).railSide(side).railGap(gap)
			.text("").level(1).fraction(0.5).ringColour(Color.MAGENTA).discColour(Color.GREEN).build();
		BufferedImage img = new BufferedImage(f.width + 6, f.height + 6, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			BarPainter.paint(g, s, new Rectangle(f), scale, 0, true, false);
		}
		finally
		{
			g.dispose();
		}
		String at = orb + " " + side + " gap " + gap + " scale " + scale;
		int edge = scale == 1 ? 1 : 2;
		boolean upright = side == RailSide.LEFT || side == RailSide.RIGHT;
		int length = upright ? f.height : f.width;
		int width = (int) (2 * scale) + 2 * edge;
		int bodyStart = width + gap * edge;
		int fillStart = bodyStart + gap * edge;
		// Walk inward from the chosen edge, including the pixels just outside the face.
		for (int i = -1; i <= length; i++)
		{
			for (int d = -1; d <= fillStart; d++)
			{
				int x = side == RailSide.RIGHT ? f.width - 1 - d : upright ? d : i;
				int y = side == RailSide.BOTTOM ? f.height - 1 - d : upright ? i : d;
				int expected = 0;
				if (i >= 0 && i < length && d >= 0 && d < width)
				{
					expected = Color.BLACK.getRGB();
					if (i >= edge && i < length - edge && d >= edge && d < width - (gap == 0 ? 0 : edge)) // gap 0: no seam (owner: flush)
					{
						boolean filled = upright ? i >= length / 2 : i < length / 2;
						expected = (filled ? Color.MAGENTA : Palette.TRACK).getRGB();
					}
				}
				else if (d >= bodyStart && i >= 0 && i < length)
				{
					expected = (d == fillStart && i >= edge && i < length - edge
						? OrbPainter.discColour(s) : OrbPainter.OUTLINE).getRGB();
				}
				assertEquals(at, expected, img.getRGB(f.x + x, f.y + y));
			}
		}
	}

	@Test public void flushTrackTouchesFill()
	{
		for (int scale : new int[]{1, 2})
		for (RailSide side : RailSide.values())
		{
			var face = new Rectangle(0, 0, 80, 80);
			var s = OrbState.builder().orb(Orb.PRAYER).look(OrbLook.BARS).railSide(side).railGap(0)
				.text("").level(1).fraction(0).discColour(Color.GREEN).build();
			var img = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
			var g = img.createGraphics();
			try { BarPainter.paint(g, s, face, scale, 0, true, false); }
			finally { g.dispose(); }
			for (int i = scale; i <= 4 * scale; i++)
			{
				int x = side == RailSide.LEFT ? i : side == RailSide.RIGHT ? 79 - i : 40;
				int y = side == RailSide.TOP ? i : side == RailSide.BOTTOM ? 79 - i : 40;
				assertEquals(side.toString(), (i < 4 * scale ? Palette.TRACK : OrbPainter.discColour(s)).getRGB(), img.getRGB(x,y));
			}
		}
	}

	/** The timer rail is never as thick as the bar it belongs to (a 10 wide bar at 150 % had a 3 px rail and 2 px of energy). */
	@Test
	public void theRailIsThinnerThanTheFill()
	{
		StringBuilder bad = new StringBuilder();
		for (int percent = 60; percent <= 200; percent += 5)
		{
			double scale = percent / 100.0;
			for (int width = 6; width <= 80; width++)
			{
				Rectangle f = new Rectangle(BarGeometry.face(Orb.SPEC, 100, width, scale));
				OrbState s = OrbState.builder().orb(Orb.SPEC).look(OrbLook.BARS).build();
				if (percent == 100)
				{
					assertEquals("unchanged at 100 %, width " + width, width >= 11, BarGeometry.rail(s, f, scale) != null);
				}
				int inside = BarGeometry.body(s, f, scale).height - 2 * OrbPainter.outline(scale);
				if (BarGeometry.rail(s, f, scale) != null && inside <= BarGeometry.trackWidth(scale))
				{
					bad.append(width).append('@').append(percent).append(' ');
				}
			}
		}
		assertEquals("", bad.toString());
	}
}
