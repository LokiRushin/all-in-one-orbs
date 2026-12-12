package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Lane;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.Test;

/** Pixel walks over whole rings (not four sample points), spec section 4 "Pixel-exact rings". */
public class RingPixelTest
{
	private static final double[] SCALES = {0.6, 1.0, 1.25, 1.5, 2.0};
	private static final int SIZE = 220;
	private static final int C = 110;

	private static BufferedImage render(OrbState s, double scale, boolean wideStroke)
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		if (wideStroke)
		{
			g.setStroke(new BasicStroke(3));
		}
		OrbPainter.paint(g, s, C, C, scale, 1234L, false);
		g.dispose();
		return img;
	}

	private static double dist(int x, int y)
	{
		return Math.hypot(x + 0.5 - C, y + 0.5 - C);
	}

	private static OrbState.Builder plain(double f)
	{
		return OrbState.builder().orb(Orb.HP).fraction(f).ringColour(Palette.HP_MID).discColour(Palette.HP_MID);
	}

	private static int luma(int p)
	{
		return (int) (0.299 * ((p >> 16) & 255) + 0.587 * ((p >> 8) & 255) + 0.114 * (p & 255));
	}

	@Test
	public void identicalWhateverStrokeTheCallerHad()
	{
		for (double sc : SCALES)
		{
			for (int mode = 0; mode < 3; mode++) // liquid on, liquid off, empty track
			{
			OrbState s = OrbState.builder().orb(Orb.HP).fraction(0.62).ringColour(Palette.HP_MID).discColour(Palette.POISON)
				.dimmed(mode == 2).lane(Lane.POISON_HIT).laneProgress(0.5).armedHalo(true).breathing(OrbState.Breathing.RED)
				.flickLit(true).costNotch(java.util.OptionalDouble.of(0.4)).text("69").secondLine("12").build();
			BufferedImage a = render(s, sc, false);
			BufferedImage b = render(s, sc, true);
			for (int y = 0; y < SIZE; y++)
			{
				for (int x = 0; x < SIZE; x++)
				{
					assertEquals("scale " + sc + " mode " + mode + " px " + (x - C) + "," + (y - C), a.getRGB(x, y), b.getRGB(x, y));
				}
			}
			}
		}
	}

	private static int count(double r0, double r1)
	{
		int n = 0;
		for (int y = 0; y < SIZE; y++)
		{
			for (int x = 0; x < SIZE; x++)
			{
				double d = dist(x, y);
				n += d >= r0 && d < r1 ? 1 : 0;
			}
		}
		return n;
	}

	@Test
	public void countdownKeepsSecondLineAndMainNumberStill()
	{
		for (double sc : new double[] {0.6, 1.0, 1.25, 1.49, 1.5, 1.9, 2.0})
		{
			int switches = 0;
			int jumps = 0;
			Boolean lastShown = null;
			int lastTop = Integer.MIN_VALUE;
			for (int sec = 594; sec >= 0; sec--)
			{
				String t = (sec / 60) + ":" + String.format("%02d", sec % 60);
				OrbState s = plain(0.5).text(t).secondLine(String.valueOf(10 + sec % 90)).build();
				BufferedImage img = render(s, sc, false);
				int top = Integer.MAX_VALUE;
				boolean second = false;
				for (int y = 0; y < SIZE; y++)
				{
					for (int x = 0; x < SIZE; x++)
					{
						int p = img.getRGB(x, y);
						if (p == 0xFFFFFFFF)
						{
							top = Math.min(top, y);
						}
						int r = (p >> 16) & 255;
						int gg = (p >> 8) & 255;
						if ((p >>> 24) == 255 && r > 215 && r < 245 && Math.abs(r - gg) < 4 && x > C - 20 && x < C + 20 && y > C - 20 && y < C + 20)
						{
							second = true;
						}
					}
				}
				assertTrue("main number drawn", top != Integer.MAX_VALUE);
				if (lastShown != null && lastShown != second)
				{
					switches++;
				}
				if (lastTop != Integer.MIN_VALUE && lastTop != top)
				{
					jumps++;
				}
				lastShown = second;
				lastTop = top;
			}
			assertEquals("second-line switches at scale " + sc, 0, switches);
			assertEquals("main-number jumps at scale " + sc, 0, jumps);
		}
	}


	private static int rgb(Color c)
	{
		return c.getRGB() & 0xFFFFFF;
	}

	@Test
	public void wholeRingWalkNoHolesNoStrays()
	{
		for (double sc : SCALES)
		{
			int rad = OrbPainter.radius(sc);
			int o = OrbPainter.outline(sc);
			int w = OrbPainter.ringWidth(sc);
			int inner = rad - o - w;
			for (double f : new double[] {0.5, 0.77, 1.0})
			{
				BufferedImage img = render(plain(f).build(), sc, false);
				OrbState st = plain(f).build();
				int disc = OrbPainter.discColour(st).getRGB() & 0xFFFFFF;
				for (int y = 0; y < SIZE; y++)
				{
					for (int x = 0; x < SIZE; x++)
					{
						double d = dist(x, y);
						int p = img.getRGB(x, y);
						String at = "scale " + sc + " f " + f + " px " + (x - C) + "," + (y - C) + " d " + d;
						if (d >= rad + 1)
						{
							assertEquals("stray pixel " + at, 0, p >>> 24);
						}
						else if (d >= rad - o + 1 && d < rad - 1)
						{
							assertTrue("outline hole " + at, (p >>> 24) >= 200 && luma(p) < 40);
						}
						else if (d >= inner + 1 && d < rad - o - 1)
						{
							assertEquals("band pixel not opaque " + at, 255, p >>> 24);
							int c = p & 0xFFFFFF;
							double a = Math.atan2(x + 0.5 - C, -(y + 0.5 - C));
							if (a < 0)
							{
								a += 2 * Math.PI;
							}
							double rc = rad - o - w / 2.0;
							double margin = (w / 2.0 + 1.5) / rc;
							if (a < 2 * Math.PI * f - margin)
							{
								assertEquals("track shows inside the arc " + at, rgb(Palette.HP_MID), c);
							}
							else if (f < 0.999 && a > 2 * Math.PI * f + margin && a < 2 * Math.PI - margin)
							{
								assertEquals("arc outside its angle " + at, rgb(Palette.TRACK), c);
							}
						}
						else if (d < inner - 1)
						{
							assertEquals("flat disc " + at, 255, p >>> 24);
							assertEquals("flat disc colour " + at, disc, p & 0xFFFFFF);
						}
					}
				}
			}
		}
	}

	@Test
	public void discIsOneFlatColourWithoutGradient()
	{
		for (double sc : SCALES)
		{
			OrbState st = OrbState.builder().orb(Orb.HP).fraction(0.5).ringColour(Palette.HP_LOW).discColour(Palette.HP_LOW).build();
			BufferedImage img = render(st, sc, false);
			java.util.Set<Integer> colours = new java.util.HashSet<>();
			double inner = OrbPainter.discRadius(sc) - 1;
			for (int y = 0; y < SIZE; y++)
			{
				for (int x = 0; x < SIZE; x++)
				{
					if (dist(x, y) < inner)
					{
						colours.add(img.getRGB(x, y));
					}
				}
			}
			assertEquals("scale " + sc, 1, colours.size());
			assertEquals((int) OrbPainter.discColour(st).getRGB(), (int) colours.iterator().next());
		}
	}

	@Test
	public void discEdgeIsAntiAliased()
	{
		for (double sc : SCALES)
		{
			OrbState st = OrbState.builder().orb(Orb.HP).fraction(0.5).ringColour(Palette.HP_LOW).discColour(Palette.HP_LOW).build();
			BufferedImage img = render(st, sc, false);
			int partial = 0;
			for (int y = 0; y < SIZE; y++)
			{
				for (int x = 0; x < SIZE; x++)
				{
					int a = img.getRGB(x, y) >>> 24;
					partial += a > 0 && a < 255 ? 1 : 0;
				}
			}
			assertTrue("scale " + sc + " partial-alpha rim pixels " + partial, partial >= 8);
		}
	}

	@Test
	public void arcColourAtAngle()
	{
		for (double sc : SCALES)
		{
			OrbState s = plain(0.5).build();
			BufferedImage img = render(s, sc, false);
			double rc = OrbPainter.radius(sc) - OrbPainter.outline(sc) - OrbPainter.ringWidth(sc) / 2.0;
			int xr = (int) Math.floor(C + rc);
			int xl = (int) Math.floor(C - rc) - 1;
			assertEquals(rgb(Palette.HP_MID), img.getRGB(xr, C) & 0xFFFFFF);
			assertEquals(rgb(Palette.TRACK), img.getRGB(xl, C) & 0xFFFFFF);
		}
	}

	@Test
	public void outerBandsNeverShareAPixelAndKeepTheirGap()
	{
		for (double sc : SCALES)
		{
			int rad = OrbPainter.radius(sc);
			int o = OrbPainter.outline(sc);
			int op = Math.max(1, (int) Math.round(2 * sc));
			double lane0 = rad + o + 1;
			double lane1 = rad + 2 * o + 2;
			double rim0 = rad + 2 * o + 3;
			double rim1 = rim0 + op;
			assertEquals(rim1, OrbPainter.rimEnd(sc), 0);
			OrbState s = plain(1).lane(Lane.POISON_HIT).laneProgress(1).breathing(OrbState.Breathing.RED).build();
			BufferedImage img = render(s, sc, false);
			double[] mass = new double[2];
			for (int y = 0; y < SIZE; y++)
			{
				for (int x = 0; x < SIZE; x++)
				{
					double d = dist(x, y);
					int a = img.getRGB(x, y) >>> 24;
					if (d < rad - 1)
					{
						continue;
					}
					// axis-aligned pixels sit fully inside a 1 px gap: nothing may be drawn there
					boolean axis = Math.abs(x + 0.5 - C) < 0.6 || Math.abs(y + 0.5 - C) < 0.6;
					if (axis && d >= rad + 0.01 && d + 0.99 <= lane0 + 1e-9)
					{
						assertEquals("gap 1 drawn at " + (x - C) + "," + (y - C) + " scale " + sc, 0, a);
					}
					if (axis && rim0 - lane1 >= 1 && d >= lane1 + 0.01 && d + 0.99 <= rim0 + 1e-9)
					{
						assertEquals("gap 2 drawn at " + (x - C) + "," + (y - C) + " scale " + sc, 0, a);
					}
					if (d >= rim1 + 1)
					{
						assertEquals("beyond the rim at " + (x - C) + "," + (y - C), 0, a);
					}
					if (d >= lane0 - 0.5 && d < lane1 + 0.5 && d < rim0 - 0.5)
					{
						mass[0] += a / 255.0;
					}
					if (d >= rim0 - 0.5 && d < rim1 + 0.5)
					{
						mass[1] += a / 255.0;
					}
				}
			}
			assertTrue("lane drawn " + sc, mass[0] > 0);
			assertTrue("rim drawn " + sc, mass[1] > 0);
		}
	}

	@Test
	public void rimEndIsTheOutermostBand()
	{
		for (double sc : SCALES)
		{
			assertEquals(OrbPainter.radius(sc) + 2 * OrbPainter.outline(sc) + 3 + Math.max(1, Math.round(2 * sc)), OrbPainter.rimEnd(sc));
		}
	}

	@Test
	public void outlineHugsTheDigitsAtEveryScale()
	{
		for (int pct = 60; pct <= 200; pct += 5)
		{
			double sc = pct / 100.0;
			OrbState s = OrbState.builder().orb(Orb.RUN).fraction(1.0).ringColour(Palette.RUN).discColour(Palette.RUN)
				.textOutline(true).text("80").build();
			BufferedImage img = render(s, sc, false);
			int touching = 0;
			int white = 0;
			int inner = OrbPainter.discRadius(sc);
			for (int y = C - inner; y < C + inner; y++)
			{
				for (int x = C - inner; x < C + inner; x++)
				{
					if (img.getRGB(x, y) != 0xFFFFFFFF)
					{
						continue;
					}
					white++;
					int[][] nb = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
					for (int[] d : nb)
					{
						int q = img.getRGB(x + d[0], y + d[1]);
						if (q != 0xFFFFFFFF && q != 0xFF000000)
						{
							touching++;
							break;
						}
					}
				}
			}
			assertTrue("digits drawn at " + pct, white > 10);
			assertEquals("scale " + pct + "%: white pixels touching the disc", 0, touching);
		}
	}

	@Test
	public void ringAndLaneAreOnePixelThickerThanVariantE()
	{
		assertEquals(3, OrbPainter.ringWidth(1.0));
		assertEquals(5, OrbPainter.ringWidth(2.0));
		assertEquals(2, OrbPainter.ringWidth(0.6));
		assertEquals(4, OrbPainter.ringWidth(1.25));
	}
}
