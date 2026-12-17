package com.superorbs.layout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.awt.Dimension;
import java.awt.Point;
import org.junit.Test;

/** The minimap's saved spot: nearest canvas edge or centre per axis, measured from the block's own matching edge. */
public class MinimapSpotTest
{
	private static final Dimension BLOCK = new Dimension(211, 207);
	private static final Dimension CANVAS = new Dimension(1000, 800);

	@Test
	public void roundTripsAtTheSameCanvas()
	{
		for (Point at : new Point[] {new Point(0, 0), new Point(789, 0), new Point(400, 300), new Point(789, 593),
			new Point(-11, -5), new Point(100, 700)})
		{
			MinimapSpot s = MinimapSpot.of(at, BLOCK, CANVAS);
			assertEquals(at, s.at(BLOCK, CANVAS));
			assertEquals(s, MinimapSpot.parse(s.encode()));
		}
	}

	@Test
	public void eachAxisKeepsToItsNearestEdgeOrTheCentre()
	{
		Dimension bigger = new Dimension(1200, 900);
		// top-right: the right edge and the top stay
		assertEquals(new Point(989, 0), MinimapSpot.of(new Point(789, 0), BLOCK, CANVAS).at(BLOCK, bigger));
		// top-left
		assertEquals(new Point(20, 30), MinimapSpot.of(new Point(20, 30), BLOCK, CANVAS).at(BLOCK, bigger));
		// bottom-right
		assertEquals(new Point(989, 693), MinimapSpot.of(new Point(789, 593), BLOCK, CANVAS).at(BLOCK, bigger));
		// the middle: follows the centre
		assertEquals(new Point(495, 347), MinimapSpot.of(new Point(395, 297), BLOCK, CANVAS).at(BLOCK, bigger));
	}

	@Test
	public void aBlockOfAnotherSizeKeepsTheSameEdge()
	{
		// the other resizable layout's block is narrower: flush right stays flush right
		Dimension classic = new Dimension(180, 170);
		Point at = MinimapSpot.of(new Point(789, 593), BLOCK, CANVAS).at(classic, CANVAS);
		assertEquals(1000, at.x + classic.width);
		assertEquals(800, at.y + classic.height);
	}

	@Test
	public void unreadableIsNothing()
	{
		assertNull(MinimapSpot.parse(null));
		assertNull(MinimapSpot.parse(""));
		assertNull(MinimapSpot.parse("LEFT,TOP,1,2"));
		assertNull(MinimapSpot.parse("START,END,x,2"));
		assertNull(MinimapSpot.parse("START,END,1"));
	}
}
