package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.superorbs.model.OverheadStyle;
import com.superorbs.overlay.OrbGroupOverlay;
import com.superorbs.overlay.SingleOrbOverlay;
import java.util.ArrayList;
import java.util.List;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Test;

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
		Injected.rest(p).startUp();
		verify(om, times(1)).add(any(OrbGroupOverlay.class));
		verify(om, times(1)).add(org.mockito.ArgumentMatchers.argThat(o -> o instanceof com.superorbs.overlay.OrbBounds));
		p.shutDown();
		verify(om, times(1)).remove(org.mockito.ArgumentMatchers.argThat(o -> o instanceof com.superorbs.overlay.OrbBounds));
	}

	@Test
	public void singlesRegisterEnabledOnly() throws Exception
	{
		OverlayManager om = mock(OverlayManager.class);
		SuperOrbsPlugin p = plugin(cfg(false), om);
		Injected.rest(p).startUp();
		verify(om, times(3)).add(any(SingleOrbOverlay.class));
	}

	@Test
	public void toggleInGroupModeDoesNotRebuild() throws Exception
	{
		OverlayManager om = mock(OverlayManager.class);
		SuperOrbsPlugin p = plugin(cfg(true), om);
		Injected.rest(p).startUp();
		reset(om);
		p.onConfigChanged(change("orbEnabled_RUN"));
		verify(om, never()).add(any(Overlay.class));
		verify(om, never()).remove(any(Overlay.class));
		p.onConfigChanged(change("groupOrbs"));
		verify(om, times(1)).add(any(Overlay.class));
		verify(om, times(1)).remove(any(Overlay.class));
	}

	@Test
	public void overheadDefault() throws Exception
	{
		SuperOrbsConfig config = new SuperOrbsConfig() {};
		assertEquals(OverheadStyle.GAME, config.overheadIcons());
		assertEquals("Game", OverheadStyle.GAME.toString());
		assertEquals("Clean", OverheadStyle.CLEAN.toString());
		SuperOrbsPlugin plugin = plugin(config, mock(OverlayManager.class));
		plugin.client = mock(net.runelite.api.Client.class);
		Injected.rest(plugin).startUp();
		assertEquals("Overheads=Game", plugin.overheadStatus());
		for (int i = 0; i < 10; i++)
		{
			plugin.onBeforeRender(null);
		}
		plugin.shutDown();
		verify(plugin.client, never()).getBufferProvider();
		verify(plugin.client, never()).getSprites(any(), anyInt(), anyInt());
		verify(plugin.client, never()).getSpriteOverrides();
	}

	@Test
	public void overheadLifecycle()
	{
		for (String stop : List.of("game", "profile", "conflict", "shutdown"))
		{
			GameToScreen game = new GameToScreen(new SuperOrbsConfig() {});
			List<Overlay> original = new ArrayList<>(game.overlays());
			game.writesStick = true;
			game.written.put("overheadIcons", OverheadStyle.CLEAN);
			game.plugin.onConfigChanged(change("overheadIcons"));
			game.plugin.onConfigChanged(change("overheadIcons"));
			List<Overlay> added = new ArrayList<>(game.overlays());
			added.removeAll(original);
			assertEquals(2, added.size());
			assertEquals(OverlayLayer.ABOVE_SCENE, added.get(0).getLayer());
			assertEquals(1f, added.get(0).getPriority(), 0f);
			assertEquals(OverlayLayer.UNDER_WIDGETS, added.get(1).getLayer());
			assertEquals(.01f, added.get(1).getPriority(), 0f);
			assertEquals("Overheads=Clean masks 0/15 last frame 0/0", game.plugin.overheadStatus());
			if (stop.equals("shutdown"))
			{
				game.shutDown();
			}
			else if (stop.equals("conflict"))
			{
				Plugin compact = mock(Plugin.class);
				when(compact.getName()).thenReturn("Compact Orbs");
				PluginManager manager = mock(PluginManager.class);
				when(manager.getPlugins()).thenReturn(List.of(compact));
				when(manager.isPluginEnabled(compact)).thenReturn(true);
				game.plugin.pluginManager = manager;
				for (int i = 0; i < SuperOrbsPlugin.CONFLICT_CHECK_FRAMES; i++)
				{
					game.plugin.onBeforeRender(null);
				}
			}
			else
			{
				game.written.put("overheadIcons", OverheadStyle.GAME);
				if (stop.equals("profile"))
				{
					game.plugin.onProfileChanged(null);
				}
				else
				{
					game.plugin.onConfigChanged(change("overheadIcons"));
				}
			}
			assertEquals(stop, "Overheads=Game", game.plugin.overheadStatus());
			for (Overlay overlay : added)
			{
				verify(game.overlayManager).remove(overlay);
			}
			if (!stop.equals("shutdown"))
			{
				game.shutDown();
			}
		}
	}
}
