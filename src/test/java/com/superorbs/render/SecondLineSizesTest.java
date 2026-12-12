package com.superorbs.render;

import static org.junit.Assert.assertEquals;

import com.superorbs.model.Orb;
import org.junit.Test;

/** M-5: the sizes at which the prayer's extra line shows are the ones the tooltips and the spec name. */
public class SecondLineSizesTest
{
	private static boolean shows(String second, int percent)
	{
		OrbState s = OrbState.builder().orb(Orb.PRAYER).text("99").secondLine(second).build();
		return OrbPainter.showsSecondLine(s, OrbPainter.scaleOf(percent));
	}

	/** First and last size in percent (5 % steps) at which the line shows, or "none". */
	private static String range(String second)
	{
		int lo = -1;
		int hi = -1;
		for (int p = 60; p <= 200; p += 5)
		{
			if (shows(second, p))
			{
				lo = lo < 0 ? p : lo;
				hi = p;
			}
		}
		return lo < 0 ? "none" : lo + "-" + hi;
	}

	@Test
	public void theExtraLineShowsFrom130PercentAndNotAt200()
	{
		System.out.println("P130 1:55 " + range("1:55") + ", 12m " + range("12m") + ", 45s " + range("45s") + ", 4t " + range("4t"));
		assertEquals("none below 130 for the longest shape", false, shows("1:55", 125));
		assertEquals(true, shows("1:55", 130));
		assertEquals(true, shows("1:55", 195));
		assertEquals("the font doubles at 200 %: no room", false, shows("1:55", 200));
	}
}
