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
		return p;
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
}
