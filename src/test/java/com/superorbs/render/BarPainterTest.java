package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.OrbLook;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import org.junit.Test;

/** The Bars look, style A "Fine rails": what one bar paints, pixel by pixel, from the same state the rings use. */
public class BarPainterTest
{
	private static final Rectangle UPRIGHT = new Rectangle(20, 20, 20, 100);
	private static final Rectangle FLAT = new Rectangle(20, 20, 100, 16);

	private static OrbState.Builder state(Orb orb)
	{
		return OrbState.builder().orb(orb).look(OrbLook.BARS).text("54").level(0.5).fraction(0.25)
			.ringColour(Palette.PRAYER).discColour(Palette.PRAYER);
	}

	private static BufferedImage paint(OrbState s, Rectangle face)
	{
		BufferedImage img = new BufferedImage(160, 160, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			BarPainter.paint(g, s, face, 1.0, 0, true, false);
		}
		finally
		{
			g.dispose();
		}
		return img;
	}

	private static int rgb(BufferedImage img, int x, int y)
	{
		return img.getRGB(x, y) & 0xFFFFFF;
	}

	@Test
	public void theFillRisesFromTheBottomToTheLevelInTheFillColour()
	{
		OrbState s = state(Orb.HP).ringColour(Palette.HP_HIGH).discColour(Palette.HP_HIGH).text("").build();
		BufferedImage img = paint(s, UPRIGHT);
		Rectangle body = BarGeometry.body(Orb.HP, UPRIGHT, 1.0);
		Rectangle fill = BarPainter.fillRect(s, body, 1);
		int inner = body.height - 2;
		assertEquals("half the inside is filled", Math.round(0.5 * inner), fill.height);
		assertEquals("from the bottom", body.y + body.height - 1, fill.y + fill.height);
		int fillRgb = OrbPainter.discColour(s).getRGB() & 0xFFFFFF;
		int x = (int) body.getCenterX();
		assertEquals(fillRgb, rgb(img, x, fill.y + 1));
		assertEquals(fillRgb, rgb(img, x, fill.y + fill.height - 1));
		assertTrue("above the level: the dark empty part", rgb(img, x, fill.y - 2) != fillRgb);
	}

	@Test
	public void flatBarsFillFromTheLeft()
	{
		OrbState s = state(Orb.SPEC).ringColour(Palette.SPEC).discColour(Palette.SPEC).text("").level(0.75).build();
		BufferedImage img = paint(s, FLAT);
		Rectangle body = BarGeometry.body(Orb.SPEC, FLAT, 1.0);
		Rectangle fill = BarPainter.fillRect(s, body, 1);
		assertEquals(body.x + 1, fill.x);
		assertEquals(Math.round(0.75 * (body.width - 2)), fill.width);
		int fillRgb = OrbPainter.discColour(s).getRGB() & 0xFFFFFF;
		assertEquals(fillRgb, rgb(img, fill.x + fill.width - 1, (int) body.getCenterY()));
		assertTrue(rgb(img, fill.x + fill.width + 1, (int) body.getCenterY()) != fillRgb);
	}

	@Test
	public void theRailSitsOnTheOuterSideAndShowsTheRingTimer()
	{
		for (Orb orb : Orb.STATUS_ORBS)
		{
			Rectangle face = BarGeometry.vertical(orb) ? UPRIGHT : FLAT;
			OrbState s = state(orb).ringColour(Color.MAGENTA).build();
			BufferedImage img = paint(s, face);
			Rectangle rail = BarGeometry.rail(orb, face, 1.0);
			assertNotNull(orb + " has a rail", rail);
			Rectangle body = BarGeometry.body(orb, face, 1.0);
			assertFalse(orb + " rail apart from the body", rail.intersects(body));
			assertTrue(orb + " rail inside the face", face.contains(rail));
			switch (orb)
			{
				case HP:
					assertEquals("hitpoints: rail on the left", face.x, rail.x);
					break;
				case PRAYER:
					assertEquals("prayer: rail on the left, like hitpoints (owner)", face.x, rail.x);
					break;
				default:
					assertEquals(orb + ": rail below", face.y + face.height, rail.y + rail.height);
					break;
			}
			int lit = 0;
			int along = BarGeometry.vertical(orb) ? rail.height : rail.width;
			for (int i = 0; i < along; i++)
			{
				int x = BarGeometry.vertical(orb) ? rail.x : rail.x + i;
				int y = BarGeometry.vertical(orb) ? rail.y + i : rail.y;
				if (rgb(img, x, y) == 0xFF00FF)
				{
					lit++;
				}
			}
			assertEquals(orb + " a quarter of the rail shows the timer", Math.round(0.25 * along), lit);
			int start = BarGeometry.vertical(orb) ? rgb(img, rail.x, rail.y + rail.height - 1) : rgb(img, rail.x, rail.y);
			assertEquals(orb + " the timer starts where the fill starts", 0xFF00FF, start);
		}
	}

	@Test
	public void theExactNumberIsDrawnInTheMiddleOfTheBody()
	{
		OrbState s = state(Orb.PRAYER).text("54").build();
		BufferedImage img = paint(s, UPRIGHT);
		Rectangle body = BarGeometry.body(Orb.PRAYER, UPRIGHT, 1.0);
		Rectangle number = BarPainter.numberBounds(s, UPRIGHT, 1.0);
		assertEquals(body.getCenterX(), number.getCenterX(), 1.0);
		assertEquals(body.getCenterY(), number.getCenterY(), 1.0);
		int white = 0;
		for (int y = number.y; y < number.y + number.height; y++)
		{
			for (int x = number.x; x < number.x + number.width; x++)
			{
				white += rgb(img, x, y) == 0xFFFFFF ? 1 : 0;
			}
		}
		assertTrue("the digits are drawn there: " + white, white > 10);
	}

	@Test
	public void poisonAndVenomColourTheFillAsTheyDoTheRings()
	{
		for (Color c : new Color[] {Palette.POISON, Palette.VENOM})
		{
			OrbState s = state(Orb.HP).discColour(c).ringColour(Palette.HP_HIGH).text("").level(1).build();
			BufferedImage img = paint(s, UPRIGHT);
			Rectangle body = BarGeometry.body(Orb.HP, UPRIGHT, 1.0);
			assertEquals(OrbPainter.discColour(s).getRGB() & 0xFFFFFF, rgb(img, (int) body.getCenterX(), (int) body.getCenterY()));
		}
	}

	@Test
	public void thePrayerBarIsDimWhenOffAndLitWithAnEdgeGlowWhenOn()
	{
		OrbState off = state(Orb.PRAYER).text("").level(1).dimmed(true).build();
		OrbState on = state(Orb.PRAYER).text("").level(1).lit(true).build();
		BufferedImage dim = paint(off, UPRIGHT);
		BufferedImage lit = paint(on, UPRIGHT);
		Rectangle body = BarGeometry.body(Orb.PRAYER, UPRIGHT, 1.0);
		int cx = (int) body.getCenterX();
		int cy = (int) body.getCenterY();
		assertTrue("noticeably dimmer when off", luminance(dim.getRGB(cx, cy)) < 0.7 * luminance(lit.getRGB(cx, cy)));
		// the glow: just outside the body, where nothing is drawn while off
		int above = body.y - 2;
		assertEquals("no glow while off", 0, dim.getRGB(cx, above) >>> 24);
		assertTrue("a glow while on", (lit.getRGB(cx, above) >>> 24) > 0);
		int spread = BarGeometry.glowSpread(UPRIGHT.getSize(), 1.0);
		assertEquals("a thin halo (4 px at 100%)", 4, spread);
		assertEquals("nothing past the spread", 0, lit.getRGB(cx, body.y - spread - 1) >>> 24);
	}

	@Test
	public void theLowWarningRimBreathesOutsideTheFace()
	{
		OrbState s = state(Orb.HP).breathing(OrbState.Breathing.RED).text("").build();
		BufferedImage img = paint(s, UPRIGHT);
		assertTrue((img.getRGB(UPRIGHT.x + 5, UPRIGHT.y - 1) >>> 24) > 0);
		assertTrue("inside the painted margin",
			BarGeometry.margin(UPRIGHT.getSize()) > 1 + (int) Math.round(2.0));
	}

	@Test
	public void theIconSitsInTheMiddleOrAtTheTop()
	{
		BufferedImage icon = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		Rectangle body = BarGeometry.body(Orb.HP, UPRIGHT, 1.0);
		OrbState middle = state(Orb.HP).icon(icon).build();
		Rectangle m = BarPainter.iconBounds(middle, body, 1);
		assertEquals(body.getCenterY(), m.getCenterY(), 1.0);
		OrbState top = state(Orb.HP).icon(icon).iconTop(true).build();
		Rectangle t = BarPainter.iconBounds(top, body, 1);
		assertEquals("at the top, inside the outline", body.y + 2, t.y);
		Rectangle number = BarPainter.numberBounds(top, UPRIGHT, 1.0);
		assertFalse("clear of the number", t.intersects(number));
		Rectangle flatBody = BarGeometry.body(Orb.RUN, FLAT, 1.0);
		Rectangle left = BarPainter.iconBounds(state(Orb.RUN).icon(icon).iconTop(true).build(), flatBody, 1);
		assertEquals("a flat bar: its left end", flatBody.x + 2, left.x);
	}

	@Test
	public void noRailOnABarTooThin()
	{
		assertNull(BarGeometry.rail(Orb.HP, new Rectangle(0, 0, 6, 60), 1.0));
	}

	@Test
	public void resizingTheBoxGivesTheNearestSettings()
	{
		for (int[] lw : new int[][] {{100, 20}, {160, 30}, {45, 8}})
		{
			Dimension face = BarGeometry.face(Orb.PRAYER, lw[0], lw[1], 1.0);
			Dimension box = BarGeometry.box(face, 1.0);
			int[] back = BarGeometry.settingsFor(Orb.PRAYER, box, 1.0, 30, 400, 6, 80);
			Dimension again = BarGeometry.face(Orb.PRAYER, back[0], back[1], 1.0);
			assertEquals(box, BarGeometry.box(again, 1.0));
			assertEquals(lw[0], back[0]);
		}
	}

	private static double luminance(int argb)
	{
		return 0.2126 * ((argb >> 16) & 255) + 0.7152 * ((argb >> 8) & 255) + 0.0722 * (argb & 255);
	}
}
