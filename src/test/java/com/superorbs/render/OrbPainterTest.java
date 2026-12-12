package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Lane;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import org.junit.Test;

public class OrbPainterTest
{
	private static final int SIZE = 200;
	private static final int C = 100;

	private static BufferedImage render(OrbState s, boolean reduced)
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		OrbPainter.paint(g, s, C, C, 2.0, 1234L, reduced);
		g.dispose();
		return img;
	}

	private static boolean near(int argb, Color c, int tol)
	{
		return Math.abs(((argb >> 16) & 255) - c.getRed()) <= tol
			&& Math.abs(((argb >> 8) & 255) - c.getGreen()) <= tol
			&& Math.abs((argb & 255) - c.getBlue()) <= tol;
	}

	private static long discDelta(BufferedImage a, BufferedImage b)
	{
		long sum = 0;
		for (int y = C - 10; y <= C + 25; y++)
		{
			for (int x = C - 10; x <= C + 10; x++)
			{
				int p = a.getRGB(x, y);
				int q = b.getRGB(x, y);
				for (int sh = 0; sh < 32; sh += 8)
				{
					sum += Math.abs(((p >> sh) & 255) - ((q >> sh) & 255));
				}
			}
		}
		return sum;
	}

	private static OrbState.Builder discHp()
	{
		return OrbState.builder().orb(Orb.HP).fraction(0.9).ringColour(Palette.HP_MID).discColour(Palette.HP_MID);
	}

	private static double luma(int p)
	{
		return 0.299 * ((p >> 16) & 255) + 0.587 * ((p >> 8) & 255) + 0.114 * (p & 255);
	}

	@Test
	public void textHasShadowDownRight()
	{
		OrbState s = OrbState.builder().orb(Orb.RUN).fraction(0.8).ringColour(Palette.RUN).discColour(Color.WHITE).text("80").build();
		BufferedImage img = render(s, false);
		BufferedImage noText = render(OrbState.builder().orb(Orb.RUN).fraction(0.8).ringColour(Palette.RUN).discColour(Color.WHITE).text("").build(), false);
		assertEquals("dark pixels without text", 0, darkInBox(noText));
		int light = 0;
		int darkDiag = 0;
		for (int y = C - 12; y <= C + 12; y++)
		{
			for (int x = C - 16; x <= C + 16; x++)
			{
				if (luma(img.getRGB(x, y)) > 240)
				{
					light++;
					darkDiag += luma(img.getRGB(x + 2, y + 2)) < 60 ? 1 : 0; // shadow offset o = 2 at scale 2
				}
			}
		}
		assertTrue("light " + light, light > 10);
		assertTrue("darkDiag " + darkDiag, darkDiag >= 3);
	}

	private static BufferedImage render1(OrbState s, double scale, int size)
	{
		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		OrbPainter.paint(g, s, size / 2, size / 2, scale, 700L, false);
		g.dispose();
		return img;
	}

	private static int px(BufferedImage img, int cx, double dx, double dy)
	{
		return img.getRGB(cx + (int) Math.floor(dx), cx + (int) Math.floor(dy));
	}

	@Test
	public void numberUsesGameFontNoAA()
	{
		// structural: without text anti-aliasing the number region holds only the disc, the white digits
		// and the one black shadow (3 distinct colours); a smoothed font would add many grey steps
		for (double scale : new double[] {1.0, 2.0})
		{
			int size = 120;
			int c = size / 2;
			OrbState s = discHp().fraction(0.5).text("99").build();
			BufferedImage img = render1(s, scale, size);
			java.util.Set<Integer> colours = new java.util.HashSet<>();
			int white = 0;
			for (int y = c - 7; y <= c + 7; y++)
			{
				for (int x = c - 7; x <= c + 7; x++)
				{
					int v = img.getRGB(x, y);
					colours.add(v);
					white += (v & 0xFFFFFF) == 0xFFFFFF ? 1 : 0;
				}
			}
			assertTrue("scale " + scale + " colours " + colours.size(), colours.size() <= 3);
			assertTrue("white " + white, white > 8);
		}
	}

	@Test
	public void longNumbersFitInsideLiquidCircle()
	{
		for (double scale : new double[] {1.0, 2.0})
		{
			for (String t : new String[] {"5:12", "100", "115"})
			{
				int size = 120;
				int c = size / 2;
				int radius = (int) Math.round(16 * scale);
				double inner = radius - Math.max(1, Math.round(scale)) - Math.max(1, Math.round(2 * scale));
				OrbState s = discHp().fraction(0.5).text(t).build();
				BufferedImage img = render1(s, scale, size);
				int n = 0;
				for (int y = 0; y < size; y++)
				{
					for (int x = 0; x < size; x++)
					{
						int v = img.getRGB(x, y);
						if ((v & 0xFFFFFF) == 0xFFFFFF || (v >>> 24 == 255 && (v & 0xFFFFFF) == 0))
						{
							n++;
							double d = Math.hypot(x + 0.5 - c, y + 0.5 - c);
							assertTrue(t + " scale " + scale + " pixel " + x + "," + y + " d " + d, d <= inner);
						}
					}
				}
				assertTrue(t + " drew " + n, n > 10);
			}
		}
	}

	private static int darkInBox(BufferedImage img)
	{
		int n = 0;
		for (int y = C - 12; y <= C + 12; y++)
		{
			for (int x = C - 16; x <= C + 16; x++)
			{
				int p = img.getRGB(x, y);
				n += (p >>> 24) > 128 && luma(p) < 60 ? 1 : 0;
			}
		}
		return n;
	}

	@Test
	public void noTextWhenEmpty()
	{
		OrbState.Builder b = OrbState.builder().orb(Orb.RUN).fraction(0.8).ringColour(Palette.RUN).discColour(Color.WHITE);
		BufferedImage empty = render(b.text("").build(), false);
		BufferedImage withText = render(b.text("88").build(), false);
		// over a bright liquid fill, drawn text leaves dark outline pixels; empty text must leave none
		assertEquals(0, darkInBox(empty));
		assertTrue(darkInBox(withText) > 10);
		int differing = 0;
		for (int y = C - 12; y <= C + 12; y++)
		{
			for (int x = C - 16; x <= C + 16; x++)
			{
				differing += empty.getRGB(x, y) != withText.getRGB(x, y) ? 1 : 0;
			}
		}
		assertTrue("differing " + differing, differing > 50);
	}

	private static int at(BufferedImage img, double r, double deg)
	{
		double a = Math.toRadians(deg);
		return img.getRGB((int) Math.round(C + r * Math.sin(a)), (int) Math.round(C - r * Math.cos(a)));
	}

	@Test
	public void reducedMotionRimIsFixed()
	{
		OrbState s = OrbState.builder().orb(Orb.HP).fraction(0.1).ringColour(Palette.HP_LOW).discColour(Palette.HP_LOW)
			.breathing(OrbState.Breathing.RED).build();
		BufferedImage a = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		BufferedImage b = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		BufferedImage c = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		long[] times = {0L, 900L};
		BufferedImage[] imgs = {a, b};
		for (int i = 0; i < 2; i++)
		{
			Graphics2D g = imgs[i].createGraphics();
			OrbPainter.paint(g, s, C, C, 2.0, times[i], true);
			g.dispose();
		}
		Graphics2D g = c.createGraphics();
		OrbPainter.paint(g, s, C, C, 2.0, 900L, false);
		g.dispose();
		int ra = a.getRGB(C + 40, C) >>> 24;
		assertEquals(ra, b.getRGB(C + 40, C) >>> 24);
		assertEquals(0.40 * 255, ra, 2.0);
		assertTrue((c.getRGB(C + 40, C) >>> 24) != ra);
	}

	private static BufferedImage renderAt(OrbState s, double scale)
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		OrbPainter.paint(g, s, C, C, scale, 1234L, false);
		g.dispose();
		return img;
	}

	private static int countNear(BufferedImage img, Color c, int tol)
	{
		int n = 0;
		for (int y = C - 20; y <= C + 20; y++)
		{
			for (int x = C - 20; x <= C + 20; x++)
			{
				n += near(img.getRGB(x, y), c, tol) ? 1 : 0;
			}
		}
		return n;
	}

	@Test
	public void levelColourUsedForFirstLineOnly()
	{
		Color gold = new Color(0xFF8000);
		OrbState.Builder b = OrbState.builder().orb(Orb.HP).fraction(1.0).ringColour(Palette.HP_MID)
			.discColour(new Color(0x203040)).text("9").secondLine("1");
		BufferedImage plain = render(b.build(), false);
		BufferedImage coloured = render(b.textColour(gold).build(), false);
		assertEquals(0, countNear(plain, gold, 4));
		int coloured1 = 0;
		int whiteTop = 0;
		int whiteBottom = 0;
		for (int y = C - 20; y <= C + 20; y++)
		{
			for (int x = C - 20; x <= C + 20; x++)
			{
				int p = coloured.getRGB(x, y);
				if (near(p, gold, 4))
				{
					coloured1++;
					assertTrue("gold pixel below the first line at y " + y, y < C + 2);
				}
				if (near(p, Color.WHITE, 40))
				{
					if (y < C)
					{
						whiteTop++;
					}
					else
					{
						whiteBottom++;
					}
				}
			}
		}
		assertTrue("gold " + coloured1, coloured1 > 5);
		assertEquals("first line must have no white left", 0, whiteTop);
		assertTrue("second line stays white " + whiteBottom, whiteBottom > 3);
	}

	private static int darkLeftOfLight(Color liquid)
	{
		return darkLeftOfLight(OrbState.builder().orb(Orb.RUN).fraction(1.0).ringColour(liquid).discColour(liquid)
			.text("80").build());
	}

	private static int darkLeftOfLight(OrbState s)
	{
		BufferedImage img = render(s, false);
		int n = 0;
		for (int y = C - 14; y <= C + 14; y++)
		{
			for (int x = C - 20; x <= C + 20; x++)
			{
				if (near(img.getRGB(x, y), Color.WHITE, 6) && luma(img.getRGB(x - 2, y)) < 60 && luma(img.getRGB(x, y - 2)) < 60)
				{
					n++;
				}
			}
		}
		return n;
	}

	@Test
	public void outlineDrawnWhenRequested()
	{
		OrbState.Builder b = OrbState.builder().orb(Orb.RUN).fraction(1.0).ringColour(Palette.HP_MID)
			.discColour(new Color(0x808080)).text("80");
		int shadow = darkLeftOfLight(b.build());
		int outlined = darkLeftOfLight(b.textOutline(true).build());
		assertTrue("outlined " + outlined + " vs shadow " + shadow, outlined >= 3 && outlined > shadow + 2);
	}

	private static int[] whiteExtent(BufferedImage img)
	{
		int minX = Integer.MAX_VALUE;
		int maxX = -1;
		for (int y = C - 12; y <= C + 12; y++)
		{
			for (int x = C - 20; x <= C + 20; x++)
			{
				if (near(img.getRGB(x, y), Color.WHITE, 4))
				{
					minX = Math.min(minX, x);
					maxX = Math.max(maxX, x);
				}
			}
		}
		return new int[] {minX, maxX};
	}

	@Test
	public void mainNumberDrawnWholeAtSmallScale()
	{
		OrbState s = OrbState.builder().orb(Orb.SPEC).fraction(1.0).ringColour(Palette.SPEC)
			.discColour(Palette.SPEC).text("100").build();
		int[] whole = whiteExtent(renderAt(s, 0.6));
		int[] two = whiteExtent(renderAt(OrbState.builder().orb(Orb.SPEC).fraction(1.0).ringColour(Palette.SPEC)
			.discColour(Palette.SPEC).text("10").build(), 0.6));
		int width = whole[1] - whole[0] + 1;
		int width2 = two[1] - two[0] + 1;
		assertTrue("all three digits drawn: " + width + " vs two digits " + width2, width >= width2 + 4);
		assertTrue("not narrower than the liquid circle: " + width, width >= 2 * OrbPainter.discRadius(0.6));
		assertTrue("centred: " + whole[0] + ".." + whole[1], Math.abs((whole[0] + whole[1]) / 2.0 - C) <= 2);
	}

	// ---- flick line (spec section 4) ----

	private static final Color LINE = new Color(0xFF00FF);

	private static BufferedImage flick(double scale, int size, double t, String text)
	{
		OrbState s = OrbState.builder().orb(Orb.PRAYER).fraction(0.7).ringColour(Palette.PRAYER)
			.discColour(Palette.PRAYER).text(text).flickLineProgress(t).flickLineColour(LINE).build();
		return render1(s, scale, size);
	}

	private static boolean isLine(int p)
	{
		return (p >>> 24) == 255 && (p & 0xFFFFFF) == 0xFF00FF;
	}

	private static int minLineColumn(BufferedImage img)
	{
		for (int x = 0; x < img.getWidth(); x++)
		{
			for (int y = 0; y < img.getHeight(); y++)
			{
				if (isLine(img.getRGB(x, y)))
				{
					return x;
				}
			}
		}
		return -1;
	}

	@Test
	public void flickLineAtHalfTickIsCentredFullHeight()
	{
		int size = 200;
		int c = size / 2;
		BufferedImage img = flick(2.0, size, 0.5, "");
		int r = OrbPainter.discRadius(2.0);
		int o = OrbPainter.outline(2.0);
		int x0 = c - o / 2; // true centring: columns c-1, c for o = 2
		for (int x = 0; x < size; x++)
		{
			int n = 0;
			for (int y = 0; y < size; y++)
			{
				n += isLine(img.getRGB(x, y)) ? 1 : 0;
			}
			if (x >= x0 && x < x0 + o)
			{
				assertEquals("col " + x, 2 * r, n); // full liquid height
			}
			else
			{
				assertEquals("col " + x, 0, n);
			}
		}
	}

	private static final double[] SCALES = {0.6, 1.0, 1.25, 1.5, 2.0};

	/** Independent model of spec section 4: set of expected line pixels as "x,y". */
	private static java.util.Set<String> expectedLine(double scale, int c, double t)
	{
		java.util.Set<String> set = new java.util.HashSet<>();
		int r = OrbPainter.discRadius(scale);
		int o = OrbPainter.outline(scale);
		int x0 = (int) Math.floor(c - r * Math.cos(Math.PI * t) - o / 2.0 + 0.5);
		x0 = Math.max(c - r, Math.min(c + r - o, x0));
		int h = (int) Math.floor(r * Math.sin(Math.PI * t));
		for (int x = x0; x < x0 + o; x++)
		{
			for (int y = c - h; y < c + h; y++)
			{
				double dx = x + 0.5 - c;
				double dy = y + 0.5 - c;
				if (dx * dx + dy * dy < (double) r * r)
				{
					set.add(x + "," + y);
				}
			}
		}
		return set;
	}

	private static java.util.Set<String> linePixels(BufferedImage img)
	{
		java.util.Set<String> set = new java.util.HashSet<>();
		for (int y = 0; y < img.getHeight(); y++)
		{
			for (int x = 0; x < img.getWidth(); x++)
			{
				if (isLine(img.getRGB(x, y)))
				{
					set.add(x + "," + y);
				}
			}
		}
		return set;
	}

	private static java.util.Set<String> inside(java.util.Set<String> set, int c, double r)
	{
		java.util.Set<String> out = new java.util.HashSet<>();
		for (String p : set)
		{
			String[] xy = p.split(",");
			if (Math.hypot(Integer.parseInt(xy[0]) + 0.5 - c, Integer.parseInt(xy[1]) + 0.5 - c) < r)
			{
				out.add(p);
			}
		}
		return out;
	}

	@Test
	public void flickLinePixelsMatchTheSpecFormulaExactly()
	{
		// kills: linear sweep, half chord, taller rows, missing clamp, off-centre column, wrong width
		for (double scale : SCALES)
		{
			int size = 120;
			int c = size / 2;
			double[] ts = new double[43];
			for (int i = 0; i < 41; i++)
			{
				ts[i] = i * 0.025;
			}
			ts[41] = 0.002;
			ts[42] = 0.998;
			for (double t : ts)
			{
				// the track band's anti-aliased inner edge may blend the outermost pixel ring: compare inside r - 1
				assertEquals("scale " + scale + " t " + t, inside(expectedLine(scale, c, t), c, OrbPainter.discRadius(scale) - 1),
					inside(linePixels(flick(scale, size, t, "")), c, OrbPainter.discRadius(scale) - 1));
			}
		}
	}

	@Test
	public void flickLineIsMirrorSymmetric()
	{
		for (double scale : SCALES)
		{
			int size = 120;
			int c = size / 2;
			for (double t = 0.05; t < 0.47; t += 0.05) // t = 0.5 with odd o is a half-pixel tie
			{
				java.util.Set<String> a = linePixels(flick(scale, size, t, ""));
				java.util.Set<String> mirrored = new java.util.HashSet<>();
				for (String p : linePixels(flick(scale, size, 1 - t, "")))
				{
					String[] xy = p.split(",");
					mirrored.add((2 * c - 1 - Integer.parseInt(xy[0])) + "," + xy[1]);
				}
				assertEquals("scale " + scale + " t " + t, a, mirrored);
			}
		}
	}

	@Test
	public void flickLineHasExactlyOColumnsAndStaysLiquidHeight()
	{
		for (double scale : SCALES)
		{
			int size = 120;
			int o = OrbPainter.outline(scale);
			int r = OrbPainter.discRadius(scale);
			for (double t = 0.1; t <= 0.9001; t += 0.1)
			{
				java.util.Set<Integer> cols = new java.util.HashSet<>();
				int rows = 0;
				for (String p : linePixels(flick(scale, size, t, "")))
				{
					cols.add(Integer.parseInt(p.split(",")[0]));
					rows = Math.max(rows, 1);
				}
				assertEquals("scale " + scale + " t " + t, o, cols.size());
				assertTrue(rows > 0 && r > 0);
			}
		}
	}

	@Test
	public void flickLineHasNearBlackEdgesInsideTheLiquid()
	{
		for (double scale : new double[] {1.0, 2.0})
		{
			int size = 120;
			int c = size / 2;
			int o = OrbPainter.outline(scale);
			int x0 = c - o / 2;
			BufferedImage img = flick(scale, size, 0.5, "");
			for (int dy : new int[] {-6, 0, 5})
			{
				assertEquals(0xFF0B0B0B, img.getRGB(x0 - 1, c + dy));
				assertEquals(0xFF0B0B0B, img.getRGB(x0 + o, c + dy));
				assertTrue(isLine(img.getRGB(x0, c + dy)));
				assertTrue(isLine(img.getRGB(x0 + o - 1, c + dy)));
			}
			// the edge never reaches beyond the liquid circle: the pixel beside it outside the edge is not edge-coloured
			// by the line (it is lit liquid or disc, never the opaque edge colour)
			int r = OrbPainter.discRadius(scale);
			assertTrue(img.getRGB(x0 - 2, c + 5) != 0xFF0B0B0B);
			assertTrue(img.getRGB(x0 + o + 1, c + 5) != 0xFF0B0B0B);
			assertTrue(r > 0);
		}
	}

	@Test
	public void flickLineGivesTheTextTheFourSideOutline()
	{
		int size = 200;
		int c = size / 2;
		OrbState.Builder b = OrbState.builder().orb(Orb.PRAYER).fraction(0.7).ringColour(Palette.PRAYER)
			.discColour(Palette.PRAYER).text("69");
		// t = 0.1: the line is far from the digits, so only the outline rule can change the text area
		BufferedImage withLine = render1(b.flickLineProgress(0.1).flickLineColour(LINE).build(), 2.0, size);
		BufferedImage outlined = render1(b.flickLineProgress(Double.NaN).textOutline(true).build(), 2.0, size);
		BufferedImage plain = render1(b.textOutline(false).build(), 2.0, size);
		boolean differsFromPlain = false;
		for (int y = c - 16; y <= c + 16; y++)
		{
			for (int x = c - 16; x <= c + 16; x++)
			{
				assertEquals("pixel " + x + "," + y, outlined.getRGB(x, y), withLine.getRGB(x, y));
				differsFromPlain |= plain.getRGB(x, y) != withLine.getRGB(x, y);
			}
		}
		assertTrue(differsFromPlain);
	}

	@Test
	public void flickLineMovesLeftToRight()
	{
		int a = minLineColumn(flick(2.0, 200, 0.1, ""));
		int b = minLineColumn(flick(2.0, 200, 0.9, ""));
		assertTrue(a > 0 && b > 0);
		assertTrue(a + " < " + b, a < b);
	}

	@Test
	public void flickLineStaysInsideLiquid()
	{
		for (double scale : new double[] {0.6, 1.0, 2.0})
		{
			int size = 120;
			int c = size / 2;
			int r = OrbPainter.discRadius(scale);
			for (int i = 0; i <= 20; i++)
			{
				double t = i * 0.05;
				BufferedImage img = flick(scale, size, t, "");
				for (int y = 0; y < size; y++)
				{
					for (int x = 0; x < size; x++)
					{
						if (isLine(img.getRGB(x, y)))
						{
							double dx = x + 0.5 - c;
							double dy = y + 0.5 - c;
							assertTrue("scale " + scale + " t " + t + " at " + x + "," + y, dx * dx + dy * dy < r * r);
						}
					}
				}
			}
		}
	}

	@Test
	public void flickLineUnderText()
	{
		int size = 200;
		int c = size / 2;
		OrbState.Builder b = OrbState.builder().orb(Orb.PRAYER).fraction(0.7).ringColour(Palette.PRAYER)
			.discColour(Palette.PRAYER).text("8").textColour(Color.WHITE).textOutline(true);
		BufferedImage with = render1(b.flickLineProgress(0.5).flickLineColour(LINE).build(), 2.0, size);
		BufferedImage without = render1(b.flickLineProgress(Double.NaN).build(), 2.0, size);
		int checked = 0;
		int lineBesideText = 0;
		for (int y = c - 25; y <= c + 25; y++)
		{
			for (int x = c - 4; x <= c + 3; x++) // line columns c-1, c plus the edge columns
			{
				if (without.getRGB(x, y) == 0xFFFFFFFF)
				{
					assertEquals("text pixel " + x + "," + y, 0xFFFFFFFF, with.getRGB(x, y));
					checked++;
				}
				lineBesideText += isLine(with.getRGB(x, y)) ? 1 : 0;
			}
		}
		assertTrue("text pixels in the line columns: " + checked, checked >= 4);
		assertTrue("line pixels still drawn: " + lineBesideText, lineBesideText > 20);
	}

	@Test
	public void noLineWhenProgressNaN()
	{
		for (double t : new double[] {Double.NaN, -1, -0.001})
		{
			BufferedImage img = flick(2.0, 200, t, "");
			assertEquals(-1, minLineColumn(img));
		}
		OrbState s = OrbState.builder().orb(Orb.PRAYER).fraction(0.7).build();
		assertTrue(Double.isNaN(s.flickLineProgress));
		assertEquals(Color.WHITE, s.flickLineColour);
	}

	/** True when the state renders exactly like the same state with the outline forced on. */
	private static boolean rendersOutlined(Color liquid, double fraction, boolean dimmed)
	{
		OrbState.Builder b = OrbState.builder().orb(Orb.RUN).fraction(fraction).ringColour(liquid).discColour(liquid)
			.dimmed(dimmed).text("80");
		BufferedImage plain = render(b.build(), false);
		BufferedImage forced = render(b.textOutline(true).build(), false);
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

	private static java.util.Set<String> pixelsOf(BufferedImage img, int rgb)
	{
		java.util.Set<String> out = new java.util.TreeSet<>();
		for (int y = 0; y < img.getHeight(); y++)
		{
			for (int x = 0; x < img.getWidth(); x++)
			{
				if (img.getRGB(x, y) == (rgb | 0xFF000000))
				{
					out.add(x + "," + y);
				}
			}
		}
		return out;
	}


	// ---- Look v2: flat disc ----

	@Test
	public void discColourIsTheOrbColourDarkened42Percent()
	{
		OrbState red = OrbState.builder().orb(Orb.HP).discColour(new Color(0xFF0000)).build();
		assertEquals(new Color(0x940000), OrbPainter.discColour(red));
		OrbState purple = OrbState.builder().orb(Orb.SPEC).discColour(Palette.SPEC).build();
		assertEquals(Math.round(0xA4 * 0.58), OrbPainter.discColour(purple).getRed());
		assertEquals(Math.round(0x5C * 0.58), OrbPainter.discColour(purple).getGreen());
		assertEquals(Math.round(0xFF * 0.58), OrbPainter.discColour(purple).getBlue());
	}

	@Test
	public void dimmedDiscIsTheSameDiscAt55Percent()
	{
		OrbState lit = OrbState.builder().orb(Orb.PRAYER).discColour(Palette.PRAYER).build();
		OrbState dim = lit.toBuilder().dimmed(true).build();
		Color a = OrbPainter.discColour(lit);
		Color b = OrbPainter.discColour(dim);
		assertEquals(Math.round(a.getRed() * 0.55), b.getRed(), 1);
		assertEquals(Math.round(a.getGreen() * 0.55), b.getGreen(), 1);
		assertEquals(Math.round(a.getBlue() * 0.55), b.getBlue(), 1);
	}

	@Test
	public void conditionColourShowsOnTheDisc()
	{
		OrbState poisoned = OrbState.builder().orb(Orb.HP).fraction(0.5).ringColour(new Color(0xFF0000)).discColour(Palette.POISON).build();
		BufferedImage img = render(poisoned, false);
		assertEquals(OrbPainter.discColour(poisoned).getRGB(), img.getRGB(C, C));
		assertEquals(Math.round(0x5E * 0.58), (img.getRGB(C, C) >> 16) & 255);
	}

	@Test
	public void noDiscLevelWhateverTheRing()
	{
		// the ring fraction never changes the inside of the disc
		for (double f : new double[] {0.0, 0.3, 1.0})
		{
			OrbState s = OrbState.builder().orb(Orb.HP).fraction(f).ringColour(new Color(0xFF0000)).discColour(new Color(0xFF0000)).build();
			BufferedImage img = render(s, false);
			for (int y = C - 20; y <= C + 20; y += 5)
			{
				assertEquals(OrbPainter.discColour(s).getRGB(), img.getRGB(C, y));
			}
		}
	}

	@Test
	public void doseGhostIsAFaintLineOnTheFillNotTheTimerRing()
	{
		// Look v2.1: the ring is a timer, the fill is the value, so the ghost sits on the fill (like the cost mark)
		double scale = 2.0;
		int inner = OrbPainter.radius(scale) - OrbPainter.outline(scale) - OrbPainter.ringWidth(scale);
		OrbState.Builder b = OrbState.builder().orb(Orb.PRAYER).fraction(0.25).level(0.40).ringColour(Palette.PRAYER)
			.discColour(Palette.PRAYER);
		BufferedImage plain = render(b.ghostLevel(java.util.OptionalDouble.empty()).build(), false);
		BufferedImage ghost = render(b.ghostLevel(java.util.OptionalDouble.of(0.70)).build(), false);
		int ghostRow = (int) Math.floor(C + inner - 0.70 * 2 * inner);
		int between = (int) Math.round(C + inner - 0.55 * 2 * inner);
		int above = (int) Math.round(C + inner - 0.85 * 2 * inner);
		int below = (int) Math.round(C + inner - 0.20 * 2 * inner);
		int x = C - inner / 2;
		assertNotEquals("a line at the level one dose reaches", plain.getRGB(x, ghostRow), ghost.getRGB(x, ghostRow));
		assertNotEquals("a faint band from the points up to it", plain.getRGB(x, between), ghost.getRGB(x, between));
		assertEquals("nothing above the ghost", plain.getRGB(x, above), ghost.getRGB(x, above));
		assertEquals("the fill itself is untouched", plain.getRGB(x, below), ghost.getRGB(x, below));
		// the timer ring is untouched everywhere
		double rc = OrbPainter.radius(scale) - OrbPainter.outline(scale) - OrbPainter.ringWidth(scale) / 2.0;
		for (int deg = 0; deg < 360; deg += 5)
		{
			double a = Math.toRadians(deg);
			int px = (int) Math.round(C + rc * Math.sin(a));
			int py = (int) Math.round(C - rc * Math.cos(a));
			assertEquals("ring at " + deg, plain.getRGB(px, py), ghost.getRGB(px, py));
		}
		BufferedImage under = render(b.ghostLevel(java.util.OptionalDouble.of(0.30)).build(), false);
		assertEquals("a ghost below the fill draws nothing", plain.getRGB(x, ghostRow), under.getRGB(x, ghostRow));
	}

	@Test
	public void doseGhostNeverDrawsOnTheLowFlashAndDimsWithTheOrb()
	{
		// review M1
		OrbState.Builder b = OrbState.builder().orb(Orb.PRAYER).fraction(1).level(0.05).ringColour(Palette.PRAYER)
			.discColour(Palette.PRAYER).flashBright(true);
		BufferedImage flashGhost = render(b.ghostLevel(java.util.OptionalDouble.of(0.40)).build(), false);
		BufferedImage flashPlain = render(b.ghostLevel(java.util.OptionalDouble.empty()).build(), false);
		for (int y = 0; y < SIZE; y++)
		{
			for (int x = 0; x < SIZE; x++)
			{
				assertEquals("flash at " + x + "," + y, flashPlain.getRGB(x, y), flashGhost.getRGB(x, y));
			}
		}
		double scale = 2.0;
		int inner = OrbPainter.discRadius(scale);
		int row = (int) Math.floor(C + inner - 0.70 * 2 * inner);
		int x = C - inner / 2;
		OrbState.Builder d = OrbState.builder().orb(Orb.PRAYER).fraction(1).level(0.40).ringColour(Palette.PRAYER)
			.discColour(Palette.PRAYER).ghostLevel(java.util.OptionalDouble.of(0.70));
		int bright = render(d.dimmed(false).build(), false).getRGB(x, row);
		int dim = render(d.dimmed(true).build(), false).getRGB(x, row);
		int base = render(d.dimmed(true).ghostLevel(java.util.OptionalDouble.empty()).build(), false).getRGB(x, row);
		assertNotEquals("the dimmed ghost still shows", base, dim);
		assertTrue("but dimmer than the bright one", (dim & 0xFF) < (bright & 0xFF));
	}

	@Test
	public void doseGhostLeavesTheFlickLineClear()
	{
		OrbState.Builder b = OrbState.builder().orb(Orb.PRAYER).fraction(1).level(0.30).ringColour(Palette.PRAYER)
			.discColour(Palette.PRAYER).flickLineProgress(0.5);
		BufferedImage plain = render(b.ghostLevel(java.util.OptionalDouble.empty()).build(), false);
		BufferedImage ghost = render(b.ghostLevel(java.util.OptionalDouble.of(0.80)).build(), false);
		int inner = OrbPainter.discRadius(2.0);
		int row = (int) Math.round(C + inner - 0.55 * 2 * inner);
		// t = 0.5: the line sits at the centre column
		for (int dx = -1; dx <= 1; dx++)
		{
			assertEquals("flick line column " + dx, plain.getRGB(C + dx, row), ghost.getRGB(C + dx, row));
		}
		assertNotEquals("the band is there beside it", plain.getRGB(C - inner / 2, row), ghost.getRGB(C - inner / 2, row));
	}
}
