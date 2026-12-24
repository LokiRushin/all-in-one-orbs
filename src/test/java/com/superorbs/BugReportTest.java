package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigManager;
import org.junit.Test;

public class BugReportTest
{
	private static final SuperOrbsConfig DEFAULTS = new SuperOrbsConfig() {};

	/** RuneLite's own item list for this config, and each setting's value in the text form RuneLite saves. */
	static ConfigManager manager(SuperOrbsConfig config)
	{
		ConfigManager m = mock(ConfigManager.class);
		when(m.getConfigDescriptor(any())).thenCallRealMethod();
		Map<String, String> saved = new java.util.HashMap<>();
		for (java.lang.reflect.Method method : SuperOrbsConfig.class.getMethods())
		{
			ConfigItem item = method.getAnnotation(ConfigItem.class);
			if (item == null || item.keyName().equals("reminderRegions"))
			{
				continue;
			}
			try
			{
				Object v = method.invoke(config);
				saved.put(item.keyName(), v instanceof Enum ? ((Enum<?>) v).name()
					: v instanceof java.awt.Color ? String.valueOf(((java.awt.Color) v).getRGB()) : String.valueOf(v));
			}
			catch (ReflectiveOperationException e)
			{
				throw new AssertionError(e);
			}
		}
		when(m.getConfiguration(eq(SuperOrbsConfig.GROUP), anyString())).thenAnswer(i -> saved.get(i.<String>getArgument(1)));
		return m;
	}

	/** A Bars report names the sizes; colours read as before; a text nobody expects stays out. */
	@Test
	public void valuesAreReadableAndFreeTextIsKeptOut()
	{
		ConfigManager m = manager(DEFAULTS);
		when(m.getConfiguration(SuperOrbsConfig.GROUP, "look")).thenReturn("my own text, with a name");
		Map<String, String> s = BugReport.settings(DEFAULTS, m);
		assertEquals("100", s.get("barLength_HP"));
		assertEquals("LEFT", s.get("railSide_HP"));
		assertEquals("#FFFFFFFF", s.get("flickLineColour"));
		assertEquals("#C8FFFFFF", s.get("compassWedgeLineColour"));
		assertEquals("false", s.get("lowHpNotify"));
		assertEquals("[redacted]", s.get("look"));
	}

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
		Map<String, String> settings = BugReport.settings(config, manager(config));
		assertEquals("[redacted]", settings.get("reminderRegions"));
		assertEquals("SPEC,PRAYER,HP,RUN,COMPASS,WORLD_MAP,XP_ORB", settings.get("order"));
	}

	@Test
	public void settingsCoverTheConfigAndRedactLocations()
	{
		Map<String, String> s = BugReport.settings(DEFAULTS, manager(DEFAULTS));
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
		String r = BugReport.build(Arrays.asList("Plugin version=1.0.0"), BugReport.settings(DEFAULTS, manager(DEFAULTS)),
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
