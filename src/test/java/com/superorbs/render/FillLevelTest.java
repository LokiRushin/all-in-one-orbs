package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.Test;

/** Spec "Look v2.1": the middle of the orb is the value, a flat fill that drains from the top down. */
public class FillLevelTest
{
	private static final int SIZE = 120;
	private static final int C = 60;

	private static BufferedImage render(OrbState s, double scale)
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		OrbPainter.paint(g, s, C, C, scale, 0L, true);
		g.dispose();
		return img;
	}

	private static OrbState.Builder orb(double level)
	{
		return OrbState.builder().orb(Orb.HP).fraction(1.0).level(level).ringColour(Palette.HP_HIGH)
			.discColour(Palette.HP_HIGH);
	}

	private static int inner(double scale)
	{
		return OrbPainter.discRadius(scale);
	}

	private static boolean isFill(int p, OrbState s)
	{
		return (p >>> 24) == 255 && (p & 0xFFFFFF) == (OrbPainter.discColour(s).getRGB() & 0xFFFFFF);
	}

	private static boolean isEmpty(int p)
	{
		Color e = OrbPainter.emptyColour(OrbState.builder().build());
		return (p >>> 24) == e.getAlpha() && (p & 0xFFFFFF) == (e.getRGB() & 0xFFFFFF);
	}

	/** Pixel rows (relative to the centre) of the column through the middle that are solid fill. */
	private static int filledRows(OrbState s, double scale)
	{
		BufferedImage img = render(s, scale);
		int n = 0;
		int r = inner(scale) - 2;
		for (int dy = -r; dy < r; dy++)
		{
			if (isFill(img.getRGB(C + 3, C + dy), s))
			{
				n++;
			}
		}
		return n;
	}

	@Test
	public void emptyIsAllDarkFullIsAllFill()
	{
		OrbState empty = orb(0).build();
		BufferedImage e = render(empty, 2.0);
		BufferedImage f = render(orb(1).build(), 2.0);
		int r = inner(2.0) - 3;
		for (int dy = -r; dy <= r; dy += 3)
		{
			assertTrue("empty row " + dy, isEmpty(e.getRGB(C + 4, C + dy)));
			assertTrue("full row " + dy, isFill(f.getRGB(C + 4, C + dy), orb(1).build()));
		}
	}

	@Test
	public void fillGrowsFromTheBottomUpAndIsFlat()
	{
		OrbState half = orb(0.5).build();
		BufferedImage img = render(half, 2.0);
		int r = inner(2.0) - 2;
		assertTrue("bottom is filled", isFill(img.getRGB(C + 3, C + r), half));
		assertTrue("top is dark", isEmpty(img.getRGB(C + 3, C - r)));
		// flat: the same colour at the bottom everywhere inside the disc (no gradient, no wave)
		assertEquals(img.getRGB(C - 5, C + r - 3), img.getRGB(C + 6, C + r - 3));
		int rows = filledRows(half, 2.0);
		assertEquals("about half of the disc height", r, rows, 3);
	}

	@Test
	public void levelsAreMonotonic()
	{
		int last = -1;
		for (double l = 0; l <= 1.0001; l += 0.125)
		{
			int rows = filledRows(orb(l).build(), 2.0);
			assertTrue("level " + l + " rows " + rows + " after " + last, rows >= last);
			last = rows;
		}
		assertTrue(last > 20);
	}

	@Test
	public void topLineIsAntiAliased()
	{
		// a level between two pixel rows: one row is a blend of fill and dark
		boolean blended = false;
		for (double l = 0.40; l < 0.60 && !blended; l += 0.011)
		{
			OrbState s = orb(l).build();
			BufferedImage img = render(s, 2.0);
			int r = inner(2.0) - 2;
			for (int dy = -r; dy < r; dy++)
			{
				int p = img.getRGB(C + 3, C + dy);
				if (!isFill(p, s) && !isEmpty(p) && (p >>> 24) > 0)
				{
					blended = true;
				}
			}
		}
		assertTrue("some level puts the line between two pixel rows", blended);
	}

	@Test
	public void levelOutsideZeroToOneIsClamped()
	{
		assertEquals(filledRows(orb(1).build(), 2.0), filledRows(orb(1.7).build(), 2.0));
		assertEquals(filledRows(orb(0).build(), 2.0), filledRows(orb(-0.3).build(), 2.0));
		assertEquals(0, filledRows(orb(Double.NaN).build(), 2.0));
	}

	@Test
	public void dimmedFillIsDarker()
	{
		OrbState on = orb(1).build();
		OrbState off = orb(1).dimmed(true).build();
		assertTrue(OrbPainter.discColour(off).getGreen() < OrbPainter.discColour(on).getGreen());
		assertTrue("dim fill is still a fill", filledRows(off, 2.0) > 20);
	}

	@Test
	public void conditionColourFillsTheDisc()
	{
		OrbState s = orb(0.8).discColour(Palette.POISON).build();
		assertTrue(filledRows(s, 2.0) > 10);
		assertEquals(OrbPainter.discColour(s), OrbPainter.discColour(orb(0.8).discColour(Palette.POISON).build()));
		assertNotEquals(OrbPainter.discColour(s), OrbPainter.discColour(orb(0.8).build()));
	}

	@Test
	public void noMotion()
	{
		OrbState s = orb(0.37).build();
		BufferedImage a = render(s, 2.0);
		BufferedImage b = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = b.createGraphics();
		OrbPainter.paint(g, s, C, C, 2.0, 987654L, false);
		g.dispose();
		for (int y = 0; y < SIZE; y++)
		{
			for (int x = 0; x < SIZE; x++)
			{
				assertEquals(a.getRGB(x, y), b.getRGB(x, y));
			}
		}
	}

	@Test
	public void numberOutlineFollowsTheColourBehindIt()
	{
		// a light fill behind the number: outlined; the same colour with the fill drained below the middle: the
		// number sits on the dark disc, so it is not
		Color light = new Color(0xFFFFFF);
		OrbState full = orb(1).discColour(light).ringColour(light).text("50").build();
		OrbState drained = orb(0.2).discColour(light).ringColour(light).text("50").build();
		assertEquals(OrbPainter.emptyColour(OrbState.builder().build()), OrbPainter.behindNumber(drained));
		assertEquals(OrbPainter.discColour(full), OrbPainter.behindNumber(full));
	}

	// ---- Look v2.1 round 2: flash colours, dim ring, outline on light fills ----

	private static OrbState run(Color c, double level)
	{
		return OrbState.builder().orb(Orb.RUN).fraction(1).level(level).ringColour(c).discColour(c).text("100").build();
	}

	@Test
	public void flashBrightIsTheFillSixtyPercentTowardWhite()
	{
		OrbState n = orb(1).build();
		Color base = OrbPainter.discColour(n);
		Color bright = OrbPainter.discColour(n.toBuilder().flashBright(true).build());
		assertEquals(base.getRed() + (255 - base.getRed()) * 0.6, bright.getRed(), 1);
		assertEquals(base.getGreen() + (255 - base.getGreen()) * 0.6, bright.getGreen(), 1);
		assertEquals(base.getBlue() + (255 - base.getBlue()) * 0.6, bright.getBlue(), 1);
		// the whole inner disc is bright, filled and empty part alike
		OrbState low = orb(0.1).flashBright(true).build();
		BufferedImage img = render(low, 2.0);
		int r = inner(2.0) - 3;
		for (int dy = -r; dy <= r; dy += 3)
		{
			assertTrue("row " + dy, isFill(img.getRGB(C + 3, C + dy), low));
		}
		OrbState lowNormal = orb(0.1).build();
		assertTrue("not flashing: the top is dark", isEmpty(render(lowNormal, 2.0).getRGB(C + 3, C - r)));
	}

	@Test
	public void everyRunFillFlashesRedOthersFlashBright()
	{
		for (Color c : new Color[] {Palette.RUN, Palette.RUN_ON, Palette.RUN_STAMINA})
		{
			OrbState f = run(c, 1).toBuilder().flashBright(true).build();
			assertEquals(0xFF1F1F, OrbPainter.discColour(f).getRGB() & 0xFFFFFF);
		}
		OrbState hp = orb(1).build();
		assertNotEquals(0xFF1F1F, OrbPainter.discColour(hp.toBuilder().flashBright(true).build()).getRGB() & 0xFFFFFF);
	}

	@Test
	public void dimmedRingIsDimmedToo()
	{
		OrbState lit = orb(1).ringColour(Palette.PRAYER).discColour(Palette.PRAYER).build();
		OrbState dim = lit.toBuilder().dimmed(true).build();
		int r = OrbPainter.radius(2.0) - OrbPainter.outline(2.0) - 1; // inside the ring band
		int a = render(lit, 2.0).getRGB(C, C - r);
		int b = render(dim, 2.0).getRGB(C, C - r);
		assertEquals(0x12 * 0.55, (b >> 16) & 255, 2);
		assertEquals(0xD8 * 0.55, (b >> 8) & 255, 2);
		assertEquals(0xFF * 0.55, b & 255, 2);
		assertEquals(0xD8, (a >> 8) & 255, 2);
	}

	/** Whether the number carries the dark outline: compare with the same state with the outline forced on. */
	private static boolean outlined(OrbState s)
	{
		BufferedImage plain = render(s, 2.0);
		BufferedImage forced = render(s.toBuilder().textOutline(true).build(), 2.0);
		for (int y = 0; y < SIZE; y++)
		{
			for (int x = 0; x < SIZE; x++)
			{
				if (plain.getRGB(x, y) != forced.getRGB(x, y))
				{
					return false;
				}
			}
		}
		return true;
	}

	@Test
	public void numberIsOutlinedOnTheRealLightFills()
	{
		assertTrue("run white at 100", outlined(run(Palette.RUN, 1)));
		assertTrue("run-on yellow at 100", outlined(run(Palette.RUN_ON, 1)));
		assertFalse("stamina orange is dark enough", outlined(run(Palette.RUN_STAMINA, 1)));
		assertTrue("bright flash phase", outlined(orb(1).flashBright(true).text("15").build()));
		assertTrue("bright flash phase at a low level: the whole disc is bright", outlined(orb(0.1).flashBright(true).text("9").build()));
		assertFalse("hp red is dark enough", outlined(orb(1).text("99").build()));
		assertFalse("prayer cyan is dark enough", outlined(orb(1).ringColour(Palette.PRAYER).discColour(Palette.PRAYER).text("40").build()));
		assertFalse("spec purple", outlined(orb(1).ringColour(Palette.SPEC).discColour(Palette.SPEC).text("50").build()));
	}

	@Test
	public void lightFillBelowTheNumberDoesNotOutline()
	{
		assertFalse("fill drained below the middle: the number is on the dark disc", outlined(run(Palette.RUN, 0.2)));
		assertTrue(outlined(run(Palette.RUN, 0.5)));
	}

	@Test
	public void outlineCutoffSitsClearlyBetweenTheRealFills()
	{
		// drawn-fill luminances: prayer cyan 0.169 (no outline), HP mid-ramp 0.181 and stamina 0.193 (outline)
		assertTrue(OrbPainter.luminance(OrbPainter.discColour(run(Palette.RUN_ON, 1))) > 0.19);
		OrbState prayer = run(Palette.PRAYER, 1);
		assertTrue(OrbPainter.luminance(OrbPainter.discColour(prayer)) < 0.17);
		assertFalse("prayer cyan: no outline", outlined(prayer));
		OrbState mid = orb(1).ringColour(Palette.HP_MID).discColour(Palette.HP_MID).text("50").build();
		assertTrue("hp mid-ramp: outline", outlined(mid));
		assertTrue(OrbPainter.luminance(OrbPainter.discColour(mid)) > 0.18);
	}
}
