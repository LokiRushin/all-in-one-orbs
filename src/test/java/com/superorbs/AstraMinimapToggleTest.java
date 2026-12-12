package com.superorbs;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.superorbs.data.Cfg;
import org.junit.Test;

/**
 * Astra review 8: a minimap hotkey press queued for the client thread just before the plugin is switched off must not
 * change the setting afterwards (the plugin is off: its hotkey has no say any more).
 */
public class AstraMinimapToggleTest
{
	@Test
	public void aQueuedToggleAfterShutdownWritesNothing() throws Exception
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "minimapToggleButton", true));
		java.lang.reflect.Field f = SuperOrbsPlugin.class.getDeclaredField("minimapToggle");
		f.setAccessible(true);
		MinimapToggle toggle = (MinimapToggle) f.get(g.plugin);
		toggle.onHotkey(); // queued on the client thread
		g.shutDown(); // the plugin stops, then the queue runs
		verify(g.configManager, never()).setConfiguration(eq(SuperOrbsConfig.GROUP), eq("hideMinimap"), any(Object.class));
		verify(g.configManager, never()).setConfiguration(eq(SuperOrbsConfig.GROUP), eq("hideMinimap"), anyString());
	}
}
