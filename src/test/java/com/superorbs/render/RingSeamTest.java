package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Lane;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.Test;

/** Review 8b I1 / I2: no disc colour under the outline, smooth edges per band, the 1 px gaps stay empty. */
public class RingSeamTest
{
	private static final int SIZE = 200;
	private static final int C = 100;

	private static BufferedImage render(OrbState s, double scale)
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		OrbPainter.paint(g, s, C, C, scale, 0L, true);
		g.dispose();
		return img;
	}

	private static double dist(int x, int y)
	{
		return Math.hypot(x + 0.5 - C, y + 0.5 - C);
	}

	private static OrbState.Builder hp()
	{
		return OrbState.builder().orb(Orb.HP).fraction(0.25).level(0.7).ringColour(new Color(0xFF0000))
			.discColour(new Color(0xFF0000));
	}

	// ---- I1 ----

	@Test
	public void outlineAndSeamsAreNotTintedByTheDisc()
	{
		for (double scale : new double[] {1.0, 1.5, 2.0, 3.0})
		{
			BufferedImage img = render(hp().build(), scale);
			int rad = OrbPainter.radius(scale);
			int inner = OrbPainter.discRadius(scale);
			int tinted = 0;
			int seen = 0;
			// lower-left quadrant: the arc (25 % from 12 o'clock) is not there, only track + outline
			for (int y = C; y < SIZE; y++)
			{
				for (int x = 0; x < C; x++)
				{
					double d = dist(x, y);
					if (d >= inner + 1 && d < rad + 1.5)
					{
						int p = img.getRGB(x, y);
						if ((p >>> 24) > 0)
						{
							seen++;
							if (((p >> 16) & 255) - ((p >> 8) & 255) > 24)
							{
								tinted++;
							}
						}
					}
				}
			}
			assertTrue("scale " + scale + " saw " + seen, seen > 40);
			assertEquals("scale " + scale + ": red-tinted pixels in the track/outline zone", 0, tinted);
		}
	}

	@Test
	public void nothingOfTheDiscIsDrawnPastTheRingsInnerEdge()
	{
		OrbState s = hp().fraction(0).build();
		BufferedImage img = render(s, 2.0);
		int inner = OrbPainter.discRadius(2.0);
		int rad = OrbPainter.radius(2.0);
		for (int y = 0; y < SIZE; y++)
		{
			for (int x = 0; x < SIZE; x++)
			{
				double d = dist(x, y);
				int p = img.getRGB(x, y);
				if (d > inner + 1.5 && d < rad + 3)
				{
					assertTrue("no disc red at d=" + d, ((p >> 16) & 255) - ((p >> 8) & 255) <= 24);
				}
			}
		}
	}

	// ---- I2 ----

	@Test
	public void outlineAndTrackHaveNoTransparentSeam()
	{
		for (double scale : new double[] {0.6, 1.0, 1.5, 2.0})
		{
			int radius = OrbPainter.radius(scale);
			int boundary = radius - OrbPainter.outline(scale);
			for (double fraction : new double[] {0, 0.5, 1})
			{
				BufferedImage img = render(hp().fraction(fraction).build(), scale);
				for (int y = C - radius; y < C + radius; y++)
				{
					for (int x = C - radius; x < C + radius; x++)
					{
						double d = dist(x, y);
						if (Math.abs(d - boundary) < 0.71 && d <= radius - Math.sqrt(0.5))
						{
							int alpha = img.getRGB(x, y) >>> 24;
							assertTrue("interior seam at " + scale + "x, " + x + "," + y + " alpha " + alpha,
								alpha >= 216);
						}
					}
				}
			}
		}
	}

	private static int partial(BufferedImage img, double d0, double d1)
	{
		int n = 0;
		for (int y = 0; y < SIZE; y++)
		{
			for (int x = 0; x < SIZE; x++)
			{
				double d = dist(x, y);
				int a = img.getRGB(x, y) >>> 24;
				if (d >= d0 && d < d1 && a > 12 && a < 243)
				{
					n++;
				}
			}
		}
		return n;
	}

	@Test
	public void discRimIsSmoothOnItsOwn()
	{
		for (double scale : new double[] {1.0, 2.0})
		{
			int inner = OrbPainter.discRadius(scale);
			BufferedImage sprite = OrbPainter.flatDisc(hp().level(1).build(), inner);
			int partial = 0;
			for (int y = 0; y < sprite.getHeight(); y++)
			{
				for (int x = 0; x < sprite.getWidth(); x++)
				{
					int a = sprite.getRGB(x, y) >>> 24;
					partial += a > 12 && a < 243 ? 1 : 0;
				}
			}
			assertTrue("scale " + scale + " partial-alpha rim pixels: " + partial, partial >= 2 * inner);
		}
	}

	@Test
	public void wholePixelCutKeepsStraightEdgesAndCircularCoverage()
	{
		for (com.superorbs.model.OrbLook look : com.superorbs.model.OrbLook.values())
		{
			for (double scale : new double[] {0.6, 1, 1.25, 1.5, 2})
			{
				for (double fraction : new double[] {0.047, 0.126, 0.328, 0.597, 0.891})
				{
					OrbState.Builder state = hp().look(look);
					BufferedImage empty = render(state.fraction(0).build(), scale);
					BufferedImage full = render(state.fraction(1).build(), scale);
					BufferedImage partial = render(state.fraction(fraction).build(), scale);
					int r = OrbPainter.radius(scale);
					boolean filled = false;
					boolean unfilled = false;
					for (int y = C - r; y < C + r; y++)
					{
						for (int x = C - r; x < C + r; x++)
						{
							int on = full.getRGB(x, y);
							int off = empty.getRGB(x, y);
							int value = partial.getRGB(x, y);
							assertTrue(look + " at " + scale + "x: mixed fill/empty cut at " + x + "," + y,
								value == on || value == off);
							filled |= value == on && on != off;
							unfilled |= value == off && on != off;
						}
					}
					assertTrue("both parts visible", filled && unfilled);
				}
				if (look == com.superorbs.model.OrbLook.SQUARE || look == com.superorbs.model.OrbLook.ROUNDED_SQUARE)
				{
					OrbState state = hp().look(look).fraction(1).build();
					BufferedImage full = render(state, scale);
					int r = OrbPainter.radius(scale);
					assertEquals(0, full.getRGB(C, C - r - 1));
					assertEquals(217, full.getRGB(C, C - r) >>> 24);
					int top = C - r + OrbPainter.outline(scale);
					for (int x = C - r / 2; x < C + r / 2; x++)
					{
						assertEquals("top band is pixel aligned", state.ringColour.getRGB(), full.getRGB(x, top));
						assertEquals("left band is pixel aligned", state.ringColour.getRGB(), full.getRGB(top, x));
					}
				}
			}
		}
	}

	@Test
	public void gapsBeforeThePoisonLaneAndWarningRimStayEmpty()
	{
		double scale = 2.0;
		int rad = OrbPainter.radius(scale);
		int o = OrbPainter.outline(scale);
		OrbState s = OrbState.builder().orb(Orb.HP).fraction(1).level(1).ringColour(new Color(0xFF0000))
			.discColour(new Color(0xFF0000)).lane(Lane.POISON_HIT).laneProgress(1)
			.breathing(OrbState.Breathing.RED).build();
		BufferedImage img = render(s, scale);
		// along the vertical axis a pixel row y = C-1-k covers the radial span [k, k+1) (nearly exactly)
		int laneStart = rad + o + 1;
		int laneEnd = rad + 2 * o + 1 + 1; // LANE_EXTRA
		int rimStart = rad + 2 * o + 2 + 1;
		for (int k = rad; k < rimStart + 1; k++)
		{
			int a = img.getRGB(C, C - 1 - k) >>> 24;
			boolean gap = k < laneStart || k == laneEnd;
			if (gap)
			{
				assertTrue("gap row k=" + k + " alpha " + a, a <= 20);
			}
			else
			{
				assertTrue("band row k=" + k + " alpha " + a, a >= 60);
			}
		}
	}

	// ---- cost mark ----

	private static boolean light(int p)
	{
		return (p >>> 24) > 150 && ((p >> 16) & 255) > 200 && ((p >> 8) & 255) > 200 && (p & 255) > 200;
	}

	@Test
	public void costMarkIsALightTickOnBothSidesAtTheCostHeight()
	{
		double scale = 2.0;
		int inner = OrbPainter.discRadius(scale);
		OrbState s = OrbState.builder().orb(Orb.SPEC).fraction(1).level(0.8).ringColour(Palette.SPEC)
			.discColour(Palette.SPEC).costMark(java.util.OptionalDouble.of(0.25)).build();
		BufferedImage img = render(s, scale);
		int y = (int) Math.floor(C + inner - 0.25 * 2 * inner);
		int left = 0;
		int right = 0;
		for (int x = 0; x < SIZE; x++)
		{
			if (light(img.getRGB(x, y)) && dist(x, y) < inner)
			{
				if (x < C)
				{
					left++;
				}
				else
				{
					right++;
				}
			}
		}
		assertTrue("left tick " + left, left >= 2);
		assertEquals("symmetric", left, right);
		// short: nothing light in the middle of the row, none on other rows
		assertTrue(!light(img.getRGB(C, y)));
		assertTrue(!light(img.getRGB(C - inner / 3, y)));
		int elsewhere = 0;
		for (int yy = C - inner; yy < C + inner; yy++)
		{
			if (Math.abs(yy - y) > 2)
			{
				for (int x = C - inner; x < C + inner; x++)
				{
					elsewhere += light(img.getRGB(x, yy)) && dist(x, yy) < inner - 1 ? 1 : 0;
				}
			}
		}
		assertEquals(0, elsewhere);
		BufferedImage without = render(s.toBuilder().costMark(java.util.OptionalDouble.empty()).build(), scale);
		for (int x = 0; x < SIZE; x++)
		{
			assertTrue(!light(without.getRGB(x, y)) || dist(x, y) >= inner);
		}
	}
}
