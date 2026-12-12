package com.superorbs.nativeorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertFalse;

import java.awt.Point;
import java.awt.Rectangle;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.Test;

/**
 * Opus review: a given-back game box is put clear of the moved minimap and of the rings still ours; when the rings
 * leave no room (a small canvas, a large scale) it is put clear of the minimap alone (a visible game orb beats keeping
 * a ring, which the check then gives up), never left hidden behind the minimap.
 */
public class ClearNativeSpotTest
{
	private static Point spot(Point home, List<Rectangle> obstacles, List<Rectangle> ringRoom) throws Exception
	{
		Method m = NativeOrbs.class.getDeclaredMethod("clearNativeSpot", Point.class, int.class, int.class,
			Rectangle.class, List.class, List.class);
		m.setAccessible(true);
		return (Point) m.invoke(null, home, 57, 34, new Rectangle(200, 100), obstacles, ringRoom);
	}

	@Test
	public void ringsLeavingNoRoomStillGiveAVisibleSpot() throws Exception
	{
		// the minimap covers the bottom half; the rings' room covers the whole top half
		Rectangle minimap = new Rectangle(0, 50, 200, 50);
		Point at = spot(new Point(100, 60), List.of(minimap), List.of(new Rectangle(0, 0, 200, 50)));
		assertNotNull("a spot clear of the minimap", at);
		assertFalse(new Rectangle(at.x, at.y, 57, 34).intersects(minimap));
	}

	@Test
	public void ringRoomIsKeptWhenThereIsRoom() throws Exception
	{
		Rectangle minimap = new Rectangle(0, 50, 200, 50);
		Rectangle room = new Rectangle(0, 0, 100, 50);
		Point at = spot(new Point(60, 60), List.of(minimap), List.of(room));
		assertNotNull(at);
		assertFalse(new Rectangle(at.x, at.y, 57, 34).intersects(room));
		assertEquals(new Point(100, 16), at);
	}
}
