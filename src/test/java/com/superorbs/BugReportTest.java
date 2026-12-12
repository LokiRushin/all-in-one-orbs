package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import org.junit.Test;

public class BugReportTest
{
	private static final SuperOrbsConfig DEFAULTS = new SuperOrbsConfig() {};

	@Test
	public void reportCollectorHasNoRuntimeReflectionAndDoesNotReadLocations() throws Exception
	{
		try (java.io.InputStream code = BugReport.class.getResourceAsStream("BugReport.class"))
		{
			String bytecode = new String(code.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1);
			assertFalse(bytecode.contains("java/lang/" + "reflect/"));
		}
		SuperOrbsConfig config = new SuperOrbsConfig()
		{
			@Override
			public String reminderRegions()
			{
				throw new AssertionError("Locations must never be read");
			}

			@Override
			public String order()
			{
				return "SPEC, personal text, PRAYER";
			}
		};
		Map<String, String> settings = BugReport.settings(config);
		assertEquals("[redacted]", settings.get("reminderRegions"));
		assertEquals("SPEC,PRAYER,HP,RUN,COMPASS,WORLD_MAP,XP_ORB", settings.get("order"));
	}

	@Test
	public void settingsCoverTheConfigAndRedactLocations()
	{
		Map<String, String> s = BugReport.settings(DEFAULTS);
		assertTrue(s.containsKey("look"));
		assertTrue(s.containsKey("ringThickness"));
		if (s.containsKey("reminderRegions"))
		{
			assertEquals("[redacted]", s.get("reminderRegions"));
		}
	}

	@Test
	public void reportHasHeaderDetailsSettingsAndHistory()
	{
		String r = BugReport.build(Arrays.asList("Plugin version=1.0.0"), BugReport.settings(DEFAULTS),
			Collections.singletonList("PRAYER: click box could not be placed, game orb used"));
		assertTrue(r.startsWith("All-in-One Orbs bug report\n"));
		assertTrue(r.contains("look=RINGS"));
		assertTrue(r.contains("- PRAYER: click box could not be placed"));
		assertTrue(r.split("\n").length < 80);
	}

	@Test
	public void historyKeepsTheNewestTwenty()
	{
		BugReport.History h = new BugReport.History();
		for (int i = 0; i < 25; i++)
		{
			h.add("p" + i, "r");
		}
		assertEquals(BugReport.History.CAPACITY, h.snapshot().size());
		assertEquals("p5: r", h.snapshot().get(0));
		assertFalse(h.snapshot().contains("p4: r"));
	}

	/** Fable review m4: one error repeating every frame is one counted line; the older useful lines stay. */
	@Test
	public void aRepeatingLineIsCountedNotRepeated()
	{
		BugReport.History h = new BugReport.History();
		h.add("PRAYER", "click box could not be placed, game orb used");
		for (int i = 0; i < 57; i++)
		{
			h.add("the HP ring", "caught an error");
		}
		h.add("RUN", "number check failed");
		assertEquals(java.util.List.of("PRAYER: click box could not be placed, game orb used",
			"the HP ring: caught an error (x57)", "RUN: number check failed"), h.snapshot());
		h.add("the HP ring", "caught an error");
		assertEquals("the HP ring: caught an error", h.snapshot().get(3));
	}
}
