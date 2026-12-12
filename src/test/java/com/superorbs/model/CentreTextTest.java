package com.superorbs.model;

import java.util.OptionalInt;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CentreTextTest
{
	private static final OptionalInt NONE = OptionalInt.empty();

	@Test
	public void prayerText()
	{
		assertEquals("2:40", CentreText.prayerExtra(PrayerTextMode.AUTO, true, OptionalInt.of(160), NONE));
		assertEquals("", CentreText.prayerExtra(PrayerTextMode.AUTO, false, OptionalInt.of(160), NONE));
		assertEquals("45s", CentreText.prayerExtra(PrayerTextMode.TIME_LEFT, true, OptionalInt.of(45), NONE));
		assertEquals("4t", CentreText.prayerExtra(PrayerTextMode.TICKS, true, NONE, OptionalInt.of(4)));
		assertEquals("?", CentreText.prayerExtra(PrayerTextMode.TIME_LEFT, true, NONE, NONE));
		assertEquals("?", CentreText.prayerExtra(PrayerTextMode.TICKS, true, NONE, NONE));
		assertEquals("", CentreText.prayerExtra(PrayerTextMode.POINTS, true, OptionalInt.of(160), OptionalInt.of(4)));
	}

	@Test
	public void tenMinutesOrMoreShowWholeMinutes()
	{
		assertEquals("9:59", CentreText.prayerExtra(PrayerTextMode.AUTO, true, OptionalInt.of(599), NONE));
		assertEquals("10m", CentreText.prayerExtra(PrayerTextMode.AUTO, true, OptionalInt.of(600), NONE));
		assertEquals("12m", CentreText.prayerExtra(PrayerTextMode.TIME_LEFT, true, OptionalInt.of(755), NONE));
		assertEquals("120m", CentreText.prayerExtra(PrayerTextMode.AUTO, true, OptionalInt.of(7200), NONE));
	}

	@Test
	public void extraLineIsEmptyWhileNotPraying()
	{
		assertEquals("", CentreText.prayerExtra(PrayerTextMode.TIME_LEFT, false, OptionalInt.of(160), NONE));
		assertEquals("", CentreText.prayerExtra(PrayerTextMode.TICKS, false, NONE, OptionalInt.of(4)));
	}


	@Test
	public void valueAndPercent()
	{
		assertEquals("63", CentreText.value(63, 100, false));
		assertEquals("50%", CentreText.value(45, 90, true));
		assertEquals("0%", CentreText.value(5, 0, true));
	}
}
