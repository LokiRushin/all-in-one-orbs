package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class PresetTest
{
	@Test
	public void minimalTurnsLoudFeaturesOff()
	{
		Map<String, String> m = Preset.values(Preset.MINIMAL);
		for (String k : new String[]{"flickTrainer", "metronomeTick", "metronomeTock", "reminderTint", "regenPotionBanner"})
		{
			assertEquals(k, "false", m.get(k));
		}
	}

	@Test
	public void hpColourRampOffInAllPresets()
	{
		for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			assertEquals(p.name(), "false", Preset.values(p).get("hpColourRamp"));
		}
	}

	@Test
	public void lowFlashesOnAndPulsesOffInAllPresets()
	{
		for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			for (String k : new String[]{"lowHpFlash", "lowPrayerFlash", "lowRunFlash"})
			{
				assertEquals(p.name() + " " + k, "true", Preset.values(p).get(k));
			}
			for (String k : new String[]{"lowHpRim", "lowPrayerRim", "lowRunRim"})
			{
				assertEquals(p.name() + " " + k, "false", Preset.values(p).get(k));
			}
		}
	}

	@Test
	public void customOwnsNothing()
	{
		assertTrue(Preset.values(Preset.CUSTOM).isEmpty());
	}

	@Test
	public void presetsOwnEveryFeature()
	{
		for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			int owned = 0;
			for (Feature f : Feature.values())
			{
				owned += f.presetOwned() ? 1 : 0;
			}
			assertEquals(owned + 1, Preset.values(p).size());
		}
	}

	@Test
	public void pvmAndEverythingMatchSpecTable()
	{
		Map<String, String> p = Preset.values(Preset.PVM);
		Map<String, String> e = Preset.values(Preset.EVERYTHING);
		assertEquals("true", p.get("flickDot"));
		assertEquals("false", p.get("flickTrainer"));
		assertFalse(p.containsKey("secondLine"));
		assertEquals("TIME_LEFT", e.get("prayerTextMode"));
		assertEquals("false", e.get("lowRunRim"));
		assertEquals("false", p.get("lowRunRim"));
		assertFalse("hide boxes are the player's own", e.containsKey("hideMinimap"));
		assertFalse("the number look is the player's own", e.containsKey("showPercent"));
	}

	@Test
	public void featureKeysUniqueAndInConfig() throws Exception
	{
		Set<String> keys = new HashSet<>();
		Set<String> items = new HashSet<>();
		for (Method m : SuperOrbsConfig.class.getDeclaredMethods())
		{
			net.runelite.client.config.ConfigItem ci = m.getAnnotation(net.runelite.client.config.ConfigItem.class);
			if (ci != null)
			{
				assertTrue(ci.keyName(), items.add(ci.keyName()));
				assertTrue(ci.keyName(), m.getName().equals(ci.keyName()));
			}
		}
		for (Feature f : Feature.values())
		{
			assertTrue(f.key(), keys.add(f.key()));
			assertTrue("config item for " + f.key(), items.contains(f.key()));
			Method m = SuperOrbsConfig.class.getMethod(f.key());
		}
		for (String k : new String[]{"preset", "arrangement", "order", "gap", "scalePercent", "prayerTextMode",
			"lowHpPercent", "lowPrayerAt", "lowRunAt", "reminderDelayTicks", "reminderRegions", "flickZoneStartMs",
			"flickZoneEndMs", "clickLatencyMs", "tickVolume", "tockVolume"})
		{
			assertTrue(k, items.contains(k));
		}
	}

	@Test
	public void configDefaultsEqualMinimal() throws Exception
	{
		SuperOrbsConfig cfg = (SuperOrbsConfig) java.lang.reflect.Proxy.newProxyInstance(
			SuperOrbsConfig.class.getClassLoader(), new Class<?>[]{SuperOrbsConfig.class},
			(proxy, method, args) -> java.lang.invoke.MethodHandles.privateLookupIn(SuperOrbsConfig.class, java.lang.invoke.MethodHandles.lookup())
				.unreflectSpecial(method, SuperOrbsConfig.class).bindTo(proxy).invokeWithArguments());
		for (Feature f : Feature.values())
		{
			Object value = SuperOrbsConfig.class.getMethod(f.key()).invoke(cfg);
			if (value instanceof net.runelite.client.config.Notification)
			{
				value = ((net.runelite.client.config.Notification) value).isEnabled();
			}
			assertEquals(f.key(), f.defaultIn(Preset.MINIMAL), value);
		}
		assertEquals(Preset.MINIMAL, cfg.preset());
	}

	@Test
	public void flickLineOnInAllPresets()
	{
		for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			assertEquals(p.name(), "true", Preset.values(p).get("flickLine"));
		}
		assertTrue(Feature.FLICK_LINE.defaultIn(Preset.MINIMAL));
		assertFalse(Preset.values(Preset.MINIMAL).containsKey("flickLineColour"));
		assertFalse(Preset.values(Preset.MINIMAL).containsKey("flickLineAlways"));
	}

	@Test
	public void flickLineConfigDefaults()
	{
		SuperOrbsConfig c = (SuperOrbsConfig) java.lang.reflect.Proxy.newProxyInstance(
			SuperOrbsConfig.class.getClassLoader(), new Class<?>[]{SuperOrbsConfig.class},
			(proxy, m, a) -> m.isDefault() ? java.lang.invoke.MethodHandles.privateLookupIn(SuperOrbsConfig.class,
				java.lang.invoke.MethodHandles.lookup()).unreflectSpecial(m, SuperOrbsConfig.class).bindTo(proxy).invokeWithArguments() : null);
		assertTrue(c.flickLine());
		assertEquals(java.awt.Color.WHITE.getRGB(), c.flickLineColour().getRGB());
		assertFalse(c.flickLineAlways());
	}

	/** Spec 11 (Task 12): UI scale is one of the four everyday items above the sections, right after Preset. */
	@Test
	public void scaleIsNamedUiScaleAndSecondOnTop()
	{
		net.runelite.client.config.ConfigItem scale = null;
		for (Method m : SuperOrbsConfig.class.getDeclaredMethods())
		{
			net.runelite.client.config.ConfigItem ci = m.getAnnotation(net.runelite.client.config.ConfigItem.class);
			if (ci != null && ci.keyName().equals("scalePercent"))
			{
				scale = ci;
			}
		}
		assertTrue(scale != null);
		assertEquals("UI scale", scale.name());
		assertTrue(scale.description(), scale.description().contains("60 to 200%"));
		assertEquals("", scale.section());
		assertEquals(1, scale.position());
	}

	@Test
	public void compactOrbsParityRowsMatchTheSpecTable()
	{
		for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			Map<String, String> v = Preset.values(p);
			// since the side panel a preset leaves layout and hide boxes alone (owner 2026-12-12)
			for (String k : new String[]{"minimapToggleMenu", "hideWithSidePanel", "hideCompass", "hideLogoutX"})
			{
				assertFalse(p.name() + " " + k, v.containsKey(k));
			}
			// the hotkey itself is a value, never owned by a preset
			assertFalse(v.containsKey("minimapToggleKey"));
		}
		assertEquals("layout", Feature.MINIMAP_TOGGLE_MENU.section());
		assertEquals("layout", Feature.HIDE_WITH_SIDE_PANEL.section());
		assertEquals("hide", Feature.HIDE_COMPASS.section());
		assertEquals("hide", Feature.HIDE_LOGOUT_X.section());
	}

	@Test
	public void detachedMinimapIsALayoutToggleNoPresetOwns()
	{
		assertEquals("detachedMinimap", Feature.DETACHED_MINIMAP.key());
		assertEquals("layout", Feature.DETACHED_MINIMAP.section());
		for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			assertFalse(p.name(), Preset.values(p).containsKey("detachedMinimap"));
		}
		// owner 2026-12-13 (players could not move the minimap with the default settings): on by default; a minimap
		// never moved stays the game's own, untouched (DetachedMinimapTest.firstFrameKeepsTheBlockInTheGamesOwnPlace)
		assertTrue("on by default", new SuperOrbsConfig()
		{
		}.detachedMinimap());
	}

	@Test
	public void noGridMasterItemExists()
	{
		for (Feature f : Feature.values())
		{
			assertFalse(f.key(), f.key().toLowerCase().contains("grid"));
		}
	}

	@Test
	public void hotkeyIsUnsetByDefault()
	{
		assertEquals(net.runelite.client.config.Keybind.NOT_SET, new SuperOrbsConfig()
		{
		}.minimapToggleKey());
	}

	@Test
	public void soulStacksAndRondacheOnInAllPresets()
	{
		for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			assertEquals(p + " specSoulStacks", "true", Preset.values(p).get("specSoulStacks"));
			assertEquals(p + " specRondache", "true", Preset.values(p).get("specRondache"));
		}
		assertEquals("special", Feature.SPEC_SOUL_STACKS.section());
		assertEquals("special", Feature.SPEC_RONDACHE.section());
	}

	@Test
	public void everyPresetCoversSameKeys()
	{
		java.util.Set<String> keys = Preset.values(Preset.MINIMAL).keySet();
		assertFalse(keys.isEmpty());
		assertEquals(keys, Preset.values(Preset.PVM).keySet());
		assertEquals(keys, Preset.values(Preset.EVERYTHING).keySet());
		for (Feature f : Feature.values())
		{
			assertEquals(f.key(), f.presetOwned(), keys.contains(f.key()));
		}
	}

	/**
	 * Owner 2026-12-12 (side panel step 1): Minimal, PvM and Everything only change feature settings. Together or
	 * Separate, which orbs show, the hide boxes, the minimap toggles, the number look and Reduced motion stay as the
	 * player set them, so a Features click can never undo a layout.
	 */
	@Test
	public void presetsLeaveLayoutShowHideAndMotionAlone()
	{
		String[] mine = {"groupOrbs", "orbEnabled_HP", "orbEnabled_PRAYER", "orbEnabled_RUN", "orbEnabled_SPEC",
			"orbEnabled_COMPASS", "orbEnabled_WORLD_MAP", "orbEnabled_XP_ORB", "noClickThrough", "minimapToggleMenu",
			"minimapToggleButton", "hideWithSidePanel", "detachedMinimap", "hideMinimap", "hideXpOrb", "hideWorldMap",
			"hideStore", "hideActivityAdviser", "hideWiki", "hideCompass", "hideLogoutX", "reducedMotion",
			"dimWhenOff", "showNumber_HP", "showNumber_PRAYER", "showNumber_RUN", "showNumber_SPEC", "showPercent",
			"numberLevelColours", "arrangement", "order", "gap", "scalePercent", "look"};
		for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			Map<String, String> v = Preset.values(p);
			for (String k : mine)
			{
				assertFalse(p + " " + k, v.containsKey(k));
			}
			for (String k : v.keySet())
			{
				String section = "prayerTextMode".equals(k) ? "prayer" : Feature.valueOf(featureName(k)).section();
				assertTrue(p + " " + k + " in " + section, Arrays.asList("hitpoints", "prayer", "run", "special", "alerts")
					.contains(section));
			}
		}
	}

	private static String featureName(String key)
	{
		for (Feature f : Feature.values())
		{
			if (f.key().equals(key))
			{
				return f.name();
			}
		}
		throw new AssertionError(key);
	}

	/**
	 * Brief: "PvM turns on prayer ticks". The spec table (which outranks the brief, lead 2026-12-07) keeps the prayer
	 * extra line on Points in every preset (R5: the points are the number) and presets own tick boxes only, so the
	 * mode is Points and the "Low prayer at" level stays the player's value.
	 */
	@Test
	public void pvmTurnsOnPrayerTicks()
	{
		Map<String, String> p = Preset.values(Preset.PVM);
		for (String k : new String[]{"flickDot", "doseGhost", "specNotch", "flickLine", "drainLine"})
		{
			assertEquals(k, "true", p.get(k));
		}
		assertEquals("POINTS", p.get("prayerTextMode"));
		assertFalse("the low prayer level is the player's value", p.containsKey("lowPrayerAt"));
		assertEquals(com.superorbs.model.PrayerTextMode.POINTS, new SuperOrbsConfig()
		{
		}.prayerTextMode());
		assertEquals(10, new SuperOrbsConfig()
		{
		}.lowPrayerAt());
	}

	/** Spec table + lead rulings: trainer and metronome off everywhere; tooltips off in Minimal, on in PvM and Everything. */
	@Test
	public void loudToolsOffAndTooltipsFromPvm()
	{
		for (Preset pr : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			Map<String, String> v = Preset.values(pr);
			for (String k : new String[]{"flickTrainer", "metronomeTick", "metronomeTock", "prayerBar"})
			{
				assertEquals(pr + " " + k, "false", v.get(k));
			}
			for (String k : new String[]{"hpTooltip", "prayerTooltip", "quickPrayerPreview", "runTooltip", "specTooltip"})
			{
				assertEquals(pr + " " + k, String.valueOf(pr != Preset.MINIMAL), v.get(k));
			}
		}
		assertEquals("true", Preset.values(Preset.EVERYTHING).get("quickPrayerReminder"));
		assertEquals("false", Preset.values(Preset.PVM).get("quickPrayerReminder"));
		assertEquals("true", Preset.values(Preset.PVM).get("regenPotionReminder"));
	}
}
