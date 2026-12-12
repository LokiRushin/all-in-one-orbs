package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.OrbLook;
import java.awt.Dimension;
import java.awt.Rectangle;
import org.junit.Test;

/** The Bars look's shape: every pointer, placement and overlap test follows the bar's own rectangle. */
public class BarShapeTest
{
	private static final OrbShape BAR = OrbShape.forLook(OrbLook.BARS);
	private static final Rectangle UPRIGHT = new Rectangle(100, 100, 20, 100);
	private static final Rectangle FLAT = new Rectangle(100, 100, 100, 16);

	@Test
	public void theFaceIsTheBarsRectangleNotASquare()
	{
		assertEquals(OrbShape.BAR, BAR);
		for (Rectangle r : new Rectangle[] {UPRIGHT, FLAT})
		{
			double face = r.width / 2.0;
			for (int y = r.y - 30; y < r.y + r.height + 30; y++)
			{
				for (int x = r.x - 30; x < r.x + r.width + 30; x++)
				{
					assertEquals(x + "," + y, r.contains(x, y), BAR.containsPixel(r, x, y, face));
				}
			}
		}
	}

	@Test
	public void theOuterReachFollowsTheThicknessNotTheLength()
	{
		int reachUp = OrbPainter.outerReach(UPRIGHT.width / 2);
		int reachFlat = OrbPainter.outerReach(FLAT.width / 2);
		int m = OrbPainter.outerMargin(UPRIGHT);
		assertEquals(m, OrbPainter.outerMargin(new Rectangle(0, 0, 100, 20)));
		assertTrue(BAR.containsPixel(UPRIGHT, UPRIGHT.x - m, UPRIGHT.y + 50, reachUp));
		assertFalse(BAR.containsPixel(UPRIGHT, UPRIGHT.x - m - 1, UPRIGHT.y + 50, reachUp));
		int mf = OrbPainter.outerMargin(FLAT);
		assertTrue("the long side does not widen the margin", mf < 12);
		assertTrue(BAR.containsPixel(FLAT, FLAT.x + 50, FLAT.y - mf, reachFlat));
		assertFalse(BAR.containsPixel(FLAT, FLAT.x + 50, FLAT.y - mf - 1, reachFlat));
		assertFalse(BAR.intersects(FLAT, new Rectangle(FLAT.x, FLAT.y - mf - 5, 10, 5), reachFlat));
		assertTrue(BAR.intersects(FLAT, new Rectangle(FLAT.x, FLAT.y - mf - 4, 10, 5), reachFlat));
		assertFalse("face only", BAR.intersects(FLAT, new Rectangle(FLAT.x, FLAT.y - 5, 10, 5), FLAT.width / 2.0));
	}

	@Test
	public void theGamesButtonIsKeptInsideTheBar()
	{
		assertEquals(new Dimension(20, 26), BAR.inscribedTarget(50, 26, UPRIGHT));
		assertEquals(new Dimension(50, 16), BAR.inscribedTarget(50, 26, FLAT));
		Rectangle square = new Rectangle(0, 0, 32, 32);
		assertEquals(OrbShape.SQUARE.inscribedTarget(50, 26, 16), BAR.inscribedTarget(50, 26, square));
	}

	@Test
	public void aSquareUnderBarsIsTheSquareLook()
	{
		Rectangle sq = new Rectangle(10, 10, 32, 32);
		int outer = OrbPainter.outerReach(16);
		for (int y = 0; y < 60; y++)
		{
			for (int x = 0; x < 60; x++)
			{
				assertEquals(OrbShape.SQUARE.containsPixel(sq, x, y, outer), BAR.containsPixel(sq, x, y, outer));
			}
		}
		Rectangle compass = new Rectangle(40, 10, 30, 30);
		assertEquals(OrbShape.SQUARE.overlapsCompass(sq, 16, compass), BAR.overlapsCompass(sq, 16, compass));
		assertTrue(BAR.sharpCorners());
	}

	@Test
	public void aCompassIsAvoidedByTheBarsRectangle()
	{
		Rectangle compass = new Rectangle(125, 150, 30, 30);
		assertFalse(BAR.overlapsCompass(UPRIGHT, UPRIGHT.width / 2.0, compass));
		assertTrue(BAR.overlapsCompass(UPRIGHT, UPRIGHT.width / 2.0, new Rectangle(115, 150, 30, 30)));
	}
}
