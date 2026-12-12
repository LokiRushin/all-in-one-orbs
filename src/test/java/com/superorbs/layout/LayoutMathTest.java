package com.superorbs.layout;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import java.awt.Point;
import java.util.EnumSet;
import java.util.List;
import org.junit.Test;

public class LayoutMathTest
{
	private static final Point ORIGIN = new Point(0, 0);

	@Test
	public void rowSpacing()
	{
		List<Point> p = LayoutMath.centres(Arrangement.ROW, 4, 56, 1.0, ORIGIN, 90);
		assertEquals(4, p.size());
		for (int i = 0; i < 4; i++)
		{
			assertEquals(56 * i, p.get(i).x);
			assertEquals(p.get(0).y, p.get(i).y);
		}
	}

	@Test
	public void columnScales()
	{
		List<Point> p = LayoutMath.centres(Arrangement.COLUMN, 3, 56, 2.0, ORIGIN, 90);
		assertEquals(0, p.get(0).y);
		assertEquals(112, p.get(1).y);
		assertEquals(224, p.get(2).y);
		assertEquals(p.get(0).x, p.get(2).x);
	}

	@Test
	public void gridTwoByTwo()
	{
		List<Point> p = LayoutMath.centres(Arrangement.GRID_2X2, 4, 56, 1.0, ORIGIN, 90);
		assertEquals(new Point(0, 0), p.get(0));
		assertEquals(new Point(56, 0), p.get(1));
		assertEquals(new Point(0, 56), p.get(2));
		assertEquals(new Point(56, 56), p.get(3));
	}

	@Test
	public void arcEquidistant()
	{
		Point c = new Point(200, 300);
		List<Point> p = LayoutMath.centres(Arrangement.ARC, 4, 56, 1.0, c, 90);
		assertEquals(4, p.size());
		for (int i = 0; i < 4; i++)
		{
			assertEquals(90.0, p.get(i).distance(c), 1.0);
			if (i > 0)
			{
				assertEquals(56.0, p.get(i).distance(p.get(i - 1)), 1.0);
			}
		}
		// first at 9 o'clock, then down-left toward 6 o'clock
		assertEquals(110, p.get(0).x);
		assertEquals(300, p.get(0).y);
		assertTrue(p.get(1).y > p.get(0).y);
		assertTrue(p.get(3).x > p.get(0).x);
	}

	@Test
	public void arcRadiusGrowsWhenStepTooWide()
	{
		assertTrue(LayoutMath.arcRadius(90, 56, 1.0) >= 90);
		// chord 56*2=112 on radius 90 would be > 40 degrees, so it must grow
		double r = LayoutMath.arcRadius(90, 112, 1.0);
		double step = 2 * Math.asin(112 / (2 * r));
		assertTrue(Math.toDegrees(step) <= 40.0001);
	}

	@Test
	public void orderRespected()
	{
		List<Orb> o = LayoutMath.order("RUN,HP,PRAYER,SPEC", EnumSet.allOf(Orb.class));
		assertEquals(List.of(Orb.RUN, Orb.HP, Orb.PRAYER, Orb.SPEC, Orb.COMPASS, Orb.WORLD_MAP, Orb.XP_ORB), o);
	}

	@Test
	public void orderMalformed()
	{
		List<Orb> o = LayoutMath.order(" spec , bogus,SPEC,,run ", EnumSet.allOf(Orb.class));
		assertEquals(List.of(Orb.SPEC, Orb.RUN, Orb.HP, Orb.PRAYER, Orb.COMPASS, Orb.WORLD_MAP, Orb.XP_ORB), o);
		assertEquals(List.of(Orb.HP, Orb.PRAYER, Orb.RUN, Orb.SPEC, Orb.COMPASS, Orb.WORLD_MAP, Orb.XP_ORB), LayoutMath.order(null, EnumSet.allOf(Orb.class)));
	}

	@Test
	public void disabledOrbsDropped()
	{
		List<Orb> o = LayoutMath.order("RUN,HP,PRAYER,SPEC", EnumSet.of(Orb.HP, Orb.SPEC));
		assertEquals(List.of(Orb.HP, Orb.SPEC), o);
	}
}
