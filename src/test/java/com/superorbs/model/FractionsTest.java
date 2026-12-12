package com.superorbs.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class FractionsTest
{
	private static final double EPS = 1e-9;

	@Test
	public void boostedLevelClamps()
	{
		assertEquals(1.0, Fractions.ring(115, 99), EPS);
		assertEquals(0.0, Fractions.ring(0, 0), EPS);
	}

	@Test
	public void ringIsClampedToUnitRange()
	{
		assertEquals(0.5, Fractions.ring(50, 100), EPS);
		assertEquals(0.0, Fractions.ring(-5, 100), EPS);
	}
}
