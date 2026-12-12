package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Lane;
import com.superorbs.model.OrbLook;
import com.superorbs.model.Palette;
import com.superorbs.model.RimStyle;
import com.superorbs.model.RingThickness;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.OptionalDouble;
import org.junit.Test;

public class SquarePainterTest
{
	private static final int CENTRE = 50;
	private static final double SCALE = 2.0;
	private static final OrbLook[] SQUARE_LOOKS = {OrbLook.SQUARE, OrbLook.ROUNDED_SQUARE};

	private static OrbState.Builder orb(OrbLook look)
	{
		return OrbState.builder().look(look).ringColour(Color.CYAN).discColour(Color.RED).level(0.5).fraction(0.25);
	}

	private static BufferedImage paint(OrbState state)
	{
		BufferedImage image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		try
		{
			OrbPainter.paint(graphics, state, CENTRE, CENTRE, SCALE, 0, true, OrbPainter.ANYWHERE);
		}
		finally
		{
			graphics.dispose();
		}
		return image;
	}

	private static int pixel(BufferedImage image, int x, int y)
	{
		return image.getRGB(CENTRE + x, CENTRE + y);
	}

	@Test
	public void geometryUsesAnOffsetCornerAndThePerimeterRunsClockwiseByDistance()
	{
		int rad = 32;
		for (OrbLook look : SQUARE_LOOKS)
		{
			OrbShape shape = OrbShape.forLook(look);
			assertTrue(shape.contains(31.5, 0, rad, rad));
			assertFalse(shape.contains(32.5, 0, rad, rad));
			assertEquals(look == OrbLook.SQUARE, shape.contains(31.5, 31.5, rad, rad));
			assertTrue(shape.contains(28, 28, rad, rad));
			Rectangle ring = new Rectangle(18, 18, 64, 64);
			assertEquals(look == OrbLook.SQUARE, shape.intersects(ring, new Rectangle(18, 18, 1, 1), rad));

			SquareBands.Perimeter perimeter = new SquareBands.Perimeter(shape, rad, 27.5);
			assertEquals(new Point2D.Double(0, -27.5), perimeter.point(0));
			assertEquals(new Point2D.Double(27.5, 0), perimeter.point(0.25));
			assertEquals(27.5, perimeter.point(0.5).getY(), 0);
			assertEquals(-27.5, perimeter.point(0.75).getX(), 0);
			for (int i = 0; i <= 100; i++)
			{
				double fraction = i / 100.0;
				Point2D tip = perimeter.point(fraction);
				assertEquals(fraction % 1, perimeter.fraction(tip.getX(), tip.getY()), 1e-6);
			}
		}
		assertEquals(9.6, OrbShape.ROUNDED_SQUARE.corner(rad, rad), 1e-9);
		assertEquals(2.6, OrbShape.ROUNDED_SQUARE.corner(rad, rad - 7), 1e-9);
	}

	@Test
	public void progressFillThicknessAndRimFollowTheChosenCorners()
	{
		for (OrbLook look : SQUARE_LOOKS)
		{
			OrbState state = orb(look).rim(RimStyle.SILVER).build();
			BufferedImage image = paint(state);
			assertEquals(0xffc7ccd2, pixel(image, 0, -32));
			assertEquals(look == OrbLook.SQUARE ? 0xffc7ccd2 : 0, pixel(image, -32, -32));
			assertEquals(Color.CYAN.getRGB(), pixel(image, 12, -28));
			assertEquals(Color.CYAN.getRGB(), pixel(image, 28, -8));
			assertEquals(Palette.TRACK.getRGB(), pixel(image, 28, 8));
			assertEquals(Palette.TRACK.getRGB(), pixel(image, -12, -28));
			assertEquals(OrbPainter.discColour(state).getRGB(), pixel(image, 22, 21));
			assertNotEquals(OrbPainter.discColour(state).getRGB(), pixel(image, 22, -21));
			BufferedImage thick = paint(state.toBuilder().rim(RimStyle.NONE).ringThickness(RingThickness.THICK).fraction(1).build());
			assertEquals(Color.CYAN.getRGB(), pixel(thick, 0, -32));
			assertEquals(Color.CYAN.getRGB(), pixel(thick, 0, -26));
		}
	}

	@Test
	public void warningLanesFlickAndMarkersUseTheSquareGeometry()
	{
		for (OrbLook look : SQUARE_LOOKS)
		{
			BufferedImage base = paint(orb(look).build());
			BufferedImage cues = paint(orb(look).lane(Lane.POISON_HIT).laneProgress(0.5)
				.breathing(OrbState.Breathing.RED).flickLineProgress(0.25).flickLit(true).costNotch(OptionalDouble.of(0.25))
				.ghostLevel(OptionalDouble.of(0.85)).build());
			assertEquals(Color.RED.getRGB(), pixel(cues, 36, -16));
			assertNotEquals(0, pixel(cues, 41, 20));
			assertEquals(0, pixel(cues, 43, 20));
			assertEquals(Color.WHITE.getRGB(), pixel(cues, -18, 19)); // clipped vertical flick line
			assertEquals(Color.CYAN.getRGB(), pixel(cues, 0, -28)); // top dot
			assertEquals(0xff101614, pixel(cues, 28, 0)); // quarter-way notch
			assertNotEquals(pixel(base, 10, -15), pixel(cues, 10, -15)); // dose ghost
			BufferedImage trainer = paint(orb(look).trainer(0.25, 0.30, 0.45, new double[] {0.375}).build());
			assertEquals(Color.WHITE.getRGB(), pixel(trainer, 32, 0)); // quarter-way hand
			assertNotEquals(0, pixel(trainer, 16, 36)); // target zone on the bottom edge
		}
	}

	@Test
	public void theIconClipKeepsTheSquareLookCorners()
	{
		BufferedImage icon = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = icon.createGraphics();
		graphics.setColor(Color.MAGENTA);
		graphics.fillRect(0, 0, 64, 64);
		graphics.dispose();
		for (OrbLook look : SQUARE_LOOKS)
		{
			OrbState state = orb(look).icon(icon).build();
			BufferedImage image = paint(state);
			assertEquals(Color.MAGENTA.getRGB(), pixel(image, 23, 23));
			assertNotEquals(Color.MAGENTA.getRGB(), pixel(image, 25, 25));
		}
	}
}
