package com.superorbs.timer;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class CountdownTest
{
	@Test
	public void twelveTickCycle()
	{
		Countdown c = new Countdown(12);
		assertEquals(12, c.remaining());
		c.tick();
		assertEquals(11, c.remaining());
		for (int i = 0; i < 11; i++)
		{
			c.tick();
		}
		assertEquals(12, c.remaining());
		c.tick();
		c.restart();
		assertEquals(12, c.remaining());
	}
}
