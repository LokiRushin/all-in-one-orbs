package com.superorbs.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import org.junit.Test;

public class NumberColourTest
{
	private static final Color FULL = new Color(0x00FF00);
	private static final Color LOW = new Color(0xFF0000);

	@Test
	public void gameDefaultsMatchMeasured()
	{
		Color c = NumberColour.of(0.697, FULL, LOW, true);
		assertEquals(Math.round(255 * 2 * (1 - 0.697)), c.getRed());
		assertEquals(255, c.getGreen());
		assertEquals(0, c.getBlue());
		// measured in game: prayer 69/99 -> #97FF00 (red 151); the formula lands within 4 of it
		Color m = NumberColour.of(69.0 / 99, FULL, LOW, true);
		assertTrue("red " + m.getRed(), Math.abs(m.getRed() - 0x97) <= 4);
	}

	@Test
	public void fullIsFullColour()
	{
		assertEquals(FULL, NumberColour.of(1, FULL, LOW, true));
	}

	@Test
	public void emptyIsLowColour()
	{
		assertEquals(LOW, NumberColour.of(0, FULL, LOW, true));
	}

	@Test
	public void halfIsYellow()
	{
		assertEquals(new Color(0xFFFF00), NumberColour.of(0.5, FULL, LOW, true));
	}

	@Test
	public void stepsWhenNoFade()
	{
		assertEquals(FULL, NumberColour.of(0.6, FULL, LOW, false));
		assertEquals(new Color(0xFFFF00), NumberColour.of(0.4, FULL, LOW, false));
		assertEquals(LOW, NumberColour.of(0.2, FULL, LOW, false));
	}

	@Test
	public void clampsOutOfRange()
	{
		assertEquals(LOW, NumberColour.of(-1, FULL, LOW, true));
		assertEquals(FULL, NumberColour.of(1.5, FULL, LOW, true));
	}

	@Test
	public void customColoursClampPerChannel()
	{
		Color a = new Color(200, 200, 200);
		Color b = new Color(200, 100, 255);
		for (double f = 0; f <= 1.0001; f += 0.05)
		{
			for (boolean fade : new boolean[] {true, false})
			{
				Color c = NumberColour.of(f, a, b, fade);
				assertEquals(255, c.getAlpha());
				assertTrue(c.getRed() <= 200 && c.getGreen() <= 200 && c.getBlue() <= 255);
			}
		}
	}

	@Test
	public void equalColoursStayConstant()
	{
		Color g = new Color(0x808080);
		for (double f = 0; f <= 1.0001; f += 0.05)
		{
			assertEquals(g, NumberColour.of(f, g, g, true));
			assertEquals(g, NumberColour.of(f, g, g, false));
		}
	}

	@Test
	public void customPairFadesThroughPerChannelMax()
	{
		Color full = new Color(0, 0, 255);
		Color low = new Color(255, 0, 0);
		assertEquals(new Color(255, 0, 255), NumberColour.of(0.5, full, low, true));
		assertEquals(new Color(128, 0, 255), NumberColour.of(0.75, full, low, true));
		assertEquals(new Color(255, 0, 128), NumberColour.of(0.25, full, low, true));
	}

	@Test
	public void stepModeIsOpaqueAndMidIsPerChannelMax()
	{
		Color full = new Color(10, 200, 30, 90);
		Color low = new Color(250, 20, 0, 40);
		assertEquals(255, NumberColour.of(0.9, full, low, false).getAlpha());
		assertEquals(255, NumberColour.of(0.1, full, low, false).getAlpha());
		assertEquals(new Color(250, 200, 30), NumberColour.of(0.4, full, low, false));
		assertEquals(255, NumberColour.of(0.7, full, low, true).getAlpha());
	}
}
