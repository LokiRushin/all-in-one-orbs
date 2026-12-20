package com.superorbs;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;



import com.superorbs.overlay.OrbGroupOverlay;
import com.superorbs.overlay.SingleOrbOverlay;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import com.superorbs.model.OverheadStyle;
import java.util.ArrayList;
import java.util.List;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.overlay.OverlayLayer;

public class OverlayRegistrationTest
{
	private static ConfigChanged change(String key)
	{
		ConfigChanged e = new ConfigChanged();
		e.setGroup(SuperOrbsConfig.GROUP);
		e.setKey(key);
		return e;
	}

	private static SuperOrbsPlugin plugin(SuperOrbsConfig cfg, OverlayManager om) throws Exception
	{
		SuperOrbsPlugin p = new SuperOrbsPlugin();
		for (String[] f : new String[][] {{"config"}, {"overlayManager"}, {"configManager"}})
		{
			java.lang.reflect.Field fl = SuperOrbsPlugin.class.getDeclaredField(f[0]);
			fl.setAccessible(true);
			fl.set(p, f[0].equals("config") ? cfg : f[0].equals("overlayManager") ? om : mock(ConfigManager.class));
		}
		return p;
	}

	private static SuperOrbsConfig cfg(boolean group)
	{
		SuperOrbsConfig c = mock(SuperOrbsConfig.class);
		when(c.groupOrbs()).thenReturn(group);
		when(c.orbEnabled_HP()).thenReturn(true);
		when(c.orbEnabled_PRAYER()).thenReturn(true);
		when(c.orbEnabled_RUN()).thenReturn(true);
		when(c.orbEnabled_SPEC()).thenReturn(false);
		when(c.preset()).thenReturn(Preset.CUSTOM);
		return c;
	}

	@Test
	public void groupRegistersOne() throws Exception
	{
		OverlayManager om = mock(OverlayManager.class);
		SuperOrbsPlugin p = plugin(cfg(true), om);
		p.startUp();
		verify(om, times(1)).add(any(OrbGroupOverlay.class));
		verify(om, times(1)).add(any(Overlay.class));
		p.shutDown();
		verify(om, times(1)).remove(any(Overlay.class));
	}

	@Test
	public void singlesRegisterEnabledOnly() throws Exception
	{
		OverlayManager om = mock(OverlayManager.class);
		SuperOrbsPlugin p = plugin(cfg(false), om);
		p.startUp();
		verify(om, times(3)).add(any(SingleOrbOverlay.class));
	}

	@Test
	public void toggleInGroupModeDoesNotRebuild() throws Exception
	{
		OverlayManager om = mock(OverlayManager.class);
		SuperOrbsPlugin p = plugin(cfg(true), om);
		p.startUp();
		reset(om);
		p.onConfigChanged(change("orbEnabled_RUN"));
		verify(om, never()).add(any(Overlay.class));
		verify(om, never()).remove(any(Overlay.class));
		p.onConfigChanged(change("groupOrbs"));
		verify(om, times(1)).add(any(Overlay.class));
		verify(om, times(1)).remove(any(Overlay.class));
	}
}
