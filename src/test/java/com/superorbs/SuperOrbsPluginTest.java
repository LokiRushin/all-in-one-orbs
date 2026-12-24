package com.superorbs;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.runelite.client.RuneLite;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.externalplugins.ExternalPluginManager;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Unit tests plus a main() that starts a RuneLite client with the plugin loaded. */
public class SuperOrbsPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(SuperOrbsPlugin.class);
		RuneLite.main(args);
	}

	@Test
	public void pluginNameIsAllInOneOrbs()
	{
		net.runelite.client.plugins.PluginDescriptor d = SuperOrbsPlugin.class.getAnnotation(net.runelite.client.plugins.PluginDescriptor.class);
		assertEquals("All-in-One Orbs", d.name());
	}

	private static ConfigChanged change(String key, String oldV, String newV)
	{
		ConfigChanged e = new ConfigChanged();
		e.setGroup(SuperOrbsConfig.GROUP);
		e.setKey(key);
		e.setOldValue(oldV);
		e.setNewValue(newV);
		return e;
	}

	private static SuperOrbsPlugin plugin(ConfigManager cm, SuperOrbsConfig cfg)
	{
		SuperOrbsPlugin p = new SuperOrbsPlugin();
		p.configManager = cm;
		p.config = cfg;
		return Injected.rest(p);
	}

	@Test
	public void changingOwnedKeySwitchesToCustom()
	{
		ConfigManager cm = mock(ConfigManager.class);
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class);
		when(cfg.preset()).thenReturn(Preset.MINIMAL);
		SuperOrbsPlugin p = plugin(cm, cfg);
		p.onConfigChanged(change("flickTrainer", "false", "true"));
		verify(cm).setConfiguration(SuperOrbsConfig.GROUP, "preset", Preset.CUSTOM);
	}

	@Test
	public void sameValueAsPresetStaysPut()
	{
		ConfigManager cm = mock(ConfigManager.class);
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class);
		when(cfg.preset()).thenReturn(Preset.MINIMAL);
		SuperOrbsPlugin p = plugin(cm, cfg);
		p.onConfigChanged(change("flickTrainer", "true", "false"));
		verify(cm, never()).setConfiguration(anyString(), anyString(), any(Object.class));
	}

	@Test
	public void choosingPresetWritesItsValuesWithoutFlippingToCustom()
	{
		ConfigManager cm = mock(ConfigManager.class);
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class);
		when(cfg.preset()).thenReturn(Preset.EVERYTHING);
		SuperOrbsPlugin p = plugin(cm, cfg);
		// the real ConfigManager fires ConfigChanged synchronously from setConfiguration
		org.mockito.Mockito.doAnswer(inv -> {
			p.onConfigChanged(change(inv.getArgument(1), "x", String.valueOf((Object) inv.getArgument(2))));
			return null;
		}).when(cm).setConfiguration(anyString(), anyString(), anyString());
		p.onConfigChanged(change("preset", "MINIMAL", "EVERYTHING"));
		verify(cm).setConfiguration(SuperOrbsConfig.GROUP, "prayerTextMode", "TIME_LEFT");
		verify(cm, never()).setConfiguration(SuperOrbsConfig.GROUP, "preset", Preset.CUSTOM);
	}

	/**
	 * Review 2, item 6: switching profiles, RuneLite loads the new profile's values and then posts a change for every
	 * key that differs, then ProfileChanged. Those changes are the destination's saved state: no preset is applied
	 * and nothing is relabelled Custom (the minimap shortcut may keep "Hide minimap" on under a named preset). Each
	 * profile carries a stamp of its own; a stamp that is not the one last seen means a profile is loading.
	 */
	@Test
	public void aProfileBeingLoadedIsNeverRewritten()
	{
		ConfigManager cm = mock(ConfigManager.class);
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class);
		when(cfg.preset()).thenReturn(Preset.EVERYTHING);
		net.runelite.client.config.ConfigProfile a = mock(net.runelite.client.config.ConfigProfile.class);
		net.runelite.client.config.ConfigProfile b = mock(net.runelite.client.config.ConfigProfile.class);
		when(a.getId()).thenReturn(1L);
		when(b.getId()).thenReturn(2L); // review 3: a clone of A, same saved values, its own id
		net.runelite.client.config.ConfigProfile[] now = {a};
		when(cm.getProfile()).thenAnswer(i -> now[0]);
		SuperOrbsPlugin p = plugin(cm, cfg);
		p.onProfileChanged(null); // A seen
		now[0] = b; // RuneLite switched to the destination profile, the replayed changes follow
		p.onConfigChanged(change("preset", "MINIMAL", "EVERYTHING"));
		p.onConfigChanged(change("hideMinimap", "false", "true"));
		verify(cm, never()).setConfiguration(anyString(), anyString(), any(Object.class));
		verify(cm, never()).setConfiguration(anyString(), anyString(), anyString());
		p.onProfileChanged(null); // now B is the profile in use: a player's own change counts again
		p.onConfigChanged(change("flickTrainer", "false", "true"));
		verify(cm).setConfiguration(SuperOrbsConfig.GROUP, "preset", Preset.CUSTOM);
	}

	/** Owner 2026-12-12: a preset never puts the orbs back Together or shows a hidden orb again. */
	@Test
	public void choosingPresetLeavesLayoutAndShowAlone()
	{
		ConfigManager cm = mock(ConfigManager.class);
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class);
		when(cfg.preset()).thenReturn(Preset.PVM);
		SuperOrbsPlugin p = plugin(cm, cfg);
		p.onConfigChanged(change("preset", "MINIMAL", "PVM"));
		verify(cm).setConfiguration(SuperOrbsConfig.GROUP, "flickDot", "true");
		for (String k : new String[]{"groupOrbs", "orbEnabled_HP", "orbEnabled_COMPASS", "hideMinimap", "hideXpOrb",
			"detachedMinimap", "reducedMotion", "showNumber_HP"})
		{
			verify(cm, never()).setConfiguration(org.mockito.ArgumentMatchers.eq(SuperOrbsConfig.GROUP),
				org.mockito.ArgumentMatchers.eq(k), anyString());
		}
	}

	/** ... and switching to Separate or hiding an orb no longer relabels the preset Custom. */
	@Test
	public void layoutAndShowChangesKeepThePreset()
	{
		ConfigManager cm = mock(ConfigManager.class);
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class);
		when(cfg.preset()).thenReturn(Preset.PVM);
		SuperOrbsPlugin p = plugin(cm, cfg);
		p.onConfigChanged(change("groupOrbs", "true", "false"));
		p.onConfigChanged(change("orbEnabled_SPEC", "true", "false"));
		p.onConfigChanged(change("reducedMotion", "false", "true"));
		verify(cm, never()).setConfiguration(SuperOrbsConfig.GROUP, "preset", Preset.CUSTOM);
	}

	@Test
	public void choosingCustomWritesNothing()
	{
		ConfigManager cm = mock(ConfigManager.class);
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class);
		when(cfg.preset()).thenReturn(Preset.CUSTOM);
		SuperOrbsPlugin p = plugin(cm, cfg);
		p.onConfigChanged(change("preset", "PVM", "CUSTOM"));
		verify(cm, never()).setConfiguration(anyString(), anyString(), anyString());
	}

	@Test
	public void oldPrayerTimeLineMigratesOncePerProfile()
	{
		for (com.superorbs.model.PrayerTextMode mode : com.superorbs.model.PrayerTextMode.values())
		{
			for (boolean enabled : new boolean[]{true, false})
			{
				String group = SuperOrbsConfig.GROUP;
				ConfigManager cm = mock(ConfigManager.class);
				when(cm.getConfiguration(group, "secondLine")).thenReturn(Boolean.toString(enabled), (String) null);
				SuperOrbsConfig cfg = com.superorbs.data.Cfg.with("prayerTextMode", mode);
				SuperOrbsPlugin p = plugin(cm, cfg);
				p.overlayManager = mock(net.runelite.client.ui.overlay.OverlayManager.class);
				p.startUp();
				p.onProfileChanged(null);
				int migrations = enabled && mode == com.superorbs.model.PrayerTextMode.POINTS ? 1 : 0;
				verify(cm, org.mockito.Mockito.times(migrations)).setConfiguration(group, "prayerTextMode", "TIME_LEFT");
				verify(cm).unsetConfiguration(group, "secondLine");
				p.shutDown();
			}
		}
	}

	/**
	 * Review 2, item 11: "Show orb icons" was a tick box saved under "showIcons". The choice lives under a new key,
	 * "iconPlace", so RuneLite never parses an old true/false as the choice (its "Unable to unmarshal" warning at
	 * start). The old value is read once as text, written to the new key, and the old key is removed.
	 */
	@Test
	public void oldShowIconsTickBoxBecomesTheIconChoice()
	{
		String group = SuperOrbsConfig.GROUP;
		String[][] cases = {{"true", "INSIDE"}, {"false", "OFF"}, {" TRUE ", "INSIDE"}, {"INSIDE_TOP", "INSIDE_TOP"}};
		for (String[] c : cases)
		{
			ConfigManager cm = mock(ConfigManager.class);
			when(cm.getConfiguration(group, "showIcons")).thenReturn(c[0], (String) null);
			SuperOrbsPlugin p = plugin(cm, com.superorbs.data.Cfg.with());
			p.overlayManager = mock(net.runelite.client.ui.overlay.OverlayManager.class);
			p.startUp();
			p.onProfileChanged(null);
			verify(cm).setConfiguration(group, "iconPlace", c[1]);
			verify(cm).unsetConfiguration(group, "showIcons");
			verify(cm, never()).setConfiguration(org.mockito.ArgumentMatchers.eq(group),
				org.mockito.ArgumentMatchers.eq("showIcons"), anyString());
			p.shutDown();
		}
		// review 3: RuneLite writes the defaults before startUp, so the new key already reads OFF; a saved tick still wins
		{
			ConfigManager cm = mock(ConfigManager.class);
			when(cm.getConfiguration(group, "showIcons")).thenReturn("true", (String) null);
			when(cm.getConfiguration(group, "iconPlace")).thenReturn("OFF");
			SuperOrbsPlugin p = plugin(cm, com.superorbs.data.Cfg.with());
			p.overlayManager = mock(net.runelite.client.ui.overlay.OverlayManager.class);
			p.startUp();
			verify(cm).setConfiguration(group, "iconPlace", "INSIDE");
			verify(cm).unsetConfiguration(group, "showIcons");
			p.shutDown();
		}
		// a choice made already under the new key wins; the old key is still removed
		{
			ConfigManager cm = mock(ConfigManager.class);
			when(cm.getConfiguration(group, "showIcons")).thenReturn("true", (String) null);
			when(cm.getConfiguration(group, "iconPlace")).thenReturn("INSIDE_TOP");
			SuperOrbsPlugin p = plugin(cm, com.superorbs.data.Cfg.with());
			p.overlayManager = mock(net.runelite.client.ui.overlay.OverlayManager.class);
			p.startUp();
			verify(cm, never()).setConfiguration(org.mockito.ArgumentMatchers.eq(group),
				org.mockito.ArgumentMatchers.eq("iconPlace"), anyString());
			verify(cm).unsetConfiguration(group, "showIcons");
			p.shutDown();
		}
		// nothing saved: nothing written
		{
			ConfigManager cm = mock(ConfigManager.class);
			SuperOrbsPlugin p = plugin(cm, com.superorbs.data.Cfg.with());
			p.overlayManager = mock(net.runelite.client.ui.overlay.OverlayManager.class);
			p.startUp();
			verify(cm, never()).setConfiguration(org.mockito.ArgumentMatchers.eq(group),
				org.mockito.ArgumentMatchers.eq("iconPlace"), anyString());
			verify(cm, never()).unsetConfiguration(group, "showIcons");
			p.shutDown();
		}
		// the setting's key is the new one
		try
		{
			assertEquals("iconPlace", SuperOrbsConfig.class.getMethod("iconPlace")
				.getAnnotation(net.runelite.client.config.ConfigItem.class).keyName());
		}
		catch (NoSuchMethodException e)
		{
			throw new AssertionError(e);
		}
		assertEquals(com.superorbs.model.IconPlace.INSIDE, com.superorbs.model.IconPlace.fromOldTickBox("true"));
		assertEquals(com.superorbs.model.IconPlace.OFF, com.superorbs.model.IconPlace.fromOldTickBox("no"));
	}
}
