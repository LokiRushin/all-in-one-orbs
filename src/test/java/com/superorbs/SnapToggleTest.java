package com.superorbs;

import static org.junit.Assert.assertEquals;

import com.superorbs.overlay.SingleSettle;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.List;
import org.junit.Test;

/** "Snap when dragging" (owner 2026-12-15): on = a drop near a face or edge lines up; off = it stays where it was let go. */
public class SnapToggleTest
{
	private final List<Rectangle> faces = List.of(new Rectangle(500, 300, 40, 40));
	// dropped 6 px right of the face's right edge and 5 px below its top: within the 12 px reach
	private final Rectangle dropped = new Rectangle(546, 305, 40, 40);

	@Test
	public void onByDefaultSnapsFlush()
	{
		SingleSettle s = new SingleSettle();
		s.screenScale(1);
		Point p = s.snapBox(dropped, faces, 1920, 1080);
		assertEquals(540, p.x);
		assertEquals(300, p.y);
	}

	@Test
	public void offLeavesTheDropWhereItWas()
	{
		SingleSettle s = new SingleSettle();
		s.snapping(false);
		s.screenScale(1);
		Point p = s.snapBox(dropped, faces, 1920, 1080);
		assertEquals(546, p.x);
		assertEquals(305, p.y);
	}

	@Test
	public void offStillKeepsItOnTheCanvas()
	{
		SingleSettle s = new SingleSettle();
		s.snapping(false);
		s.screenScale(1);
		Point p = s.snapBox(new Rectangle(1900, 100, 40, 40), List.of(), 1920, 1080);
		assertEquals(1880, p.x);
	}
}
