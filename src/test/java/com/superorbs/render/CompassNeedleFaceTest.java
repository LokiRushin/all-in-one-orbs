package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.Test;

/** The square looks draw the compass as a needle face (owner pick A, 2026-12-08); round looks keep the game's art. */
public class CompassNeedleFaceTest
{
	private static BufferedImage paint(OrbLook look, double rotation, double scale)
	{
		return paint(look, rotation, scale, false);
	}

	private static BufferedImage paint(OrbLook look, double rotation, double scale, boolean letters)
	{
		BufferedImage art = new BufferedImage(51, 51, BufferedImage.TYPE_INT_ARGB);
		Graphics2D a = art.createGraphics();
		a.setColor(new Color(0, 200, 0));
		a.fillRect(0, 0, 51, 51);
		a.dispose();
		OrbState s = OrbState.builder().orb(Orb.COMPASS).look(look).icon(art).iconRotation(rotation)
			.compassDiameter(51).solidBorder(true).compassLetters(letters).build();
		int size = (int) (2 * OrbPainter.pad(scale));
		BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		OrbPainter.paint(g, s, size / 2, size / 2, scale, 0, false);
		g.dispose();
		return out;
	}

	private static boolean red(int argb)
	{
		Color c = new Color(argb, true);
		return c.getAlpha() > 200 && c.getRed() > 170 && c.getGreen() < 90 && c.getBlue() < 90;
	}

	private static boolean green(int argb)
	{
		Color c = new Color(argb, true);
		return c.getGreen() > 150 && c.getRed() < 60;
	}

	private static int count(BufferedImage im, java.util.function.IntPredicate p, boolean upperHalf)
	{
		int n = 0;
		for (int y = upperHalf ? 0 : im.getHeight() / 2; y < (upperHalf ? im.getHeight() / 2 : im.getHeight()); y++)
		{
			for (int x = 0; x < im.getWidth(); x++)
			{
				n += p.test(im.getRGB(x, y)) ? 1 : 0;
			}
		}
		return n;
	}

	private static double redCentreY(BufferedImage im)
	{
		double sum = 0;
		int n = 0;
		for (int y = 0; y < im.getHeight(); y++)
		{
			for (int x = 0; x < im.getWidth(); x++)
			{
				if (red(im.getRGB(x, y)))
				{
					sum += y;
					n++;
				}
			}
		}
		assertTrue("some red needle", n > 0);
		return sum / n;
	}

	@Test
	public void squareLooksDrawANeedleThatTurnsWithTheCamera()
	{
		for (OrbLook look : new OrbLook[] {OrbLook.SQUARE, OrbLook.ROUNDED_SQUARE})
		{
			for (double scale : new double[] {1, 2})
			{
				BufferedImage up = paint(look, 0, scale);
				assertEquals(look + " no game art", 0, count(up, CompassNeedleFaceTest::green, true) + count(up, CompassNeedleFaceTest::green, false));
				assertTrue(look + " " + scale + " red north points up", redCentreY(up) < up.getHeight() / 2.0 - 2);
				BufferedImage turned = paint(look, Math.PI, scale);
				assertTrue(look + " " + scale + " turned: north points down", redCentreY(turned) > turned.getHeight() / 2.0 + 2);
			}
		}
	}

	@Test
	public void lettersRingIsItsOwnFaceAndTurnsToo() throws Exception
	{
		for (OrbLook look : new OrbLook[] {OrbLook.SQUARE, OrbLook.ROUNDED_SQUARE})
		{
			for (double scale : new double[] {1, 2})
			{
				if (Boolean.getBoolean("compass.dump"))
				{
					javax.imageio.ImageIO.write(paint(look, -0.5, scale, true), "png", new java.io.File("build", "face-letters-" + look + scale + ".png"));
					javax.imageio.ImageIO.write(paint(look, -0.5, scale, false), "png", new java.io.File("build", "face-needle-" + look + scale + ".png"));
				}
				BufferedImage up = paint(look, 0, scale, true);
				BufferedImage needle = paint(look, 0, scale, false);
				assertEquals(look + " no game art", 0, count(up, CompassNeedleFaceTest::green, true) + count(up, CompassNeedleFaceTest::green, false));
				assertTrue(look + " " + scale + " red N and needle point up", redCentreY(up) < up.getHeight() / 2.0 - 2);
				assertTrue(look + " " + scale + " turned", redCentreY(paint(look, Math.PI, scale, true)) > up.getHeight() / 2.0 + 2);
				boolean differs = false;
				for (int y = 0; y < up.getHeight() && !differs; y++)
				{
					for (int x = 0; x < up.getWidth() && !differs; x++)
					{
						differs = up.getRGB(x, y) != needle.getRGB(x, y);
					}
				}
				assertTrue("the two faces differ", differs);
			}
		}
	}

	@Test
	public void roundLooksKeepTheGamesCompassArt()
	{
		for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.CLASSIC})
		{
			BufferedImage im = paint(look, 0, 2);
			assertTrue(look + " shows the game's art", count(im, CompassNeedleFaceTest::green, true) > 0);
		}
	}
}
