package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import net.runelite.api.ChatMessageType;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import org.junit.Test;

public class PluginConflictRegressionTest
{
	@Test
	public void declaredConflictStillHasRuntimeHandBackAndOneChatMessage()
	{
		assertTrue(java.util.Arrays.asList(SuperOrbsPlugin.class.getAnnotation(PluginDescriptor.class).conflicts())
			.contains("Compact Orbs"));
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		try
		{
			PluginManager manager = mock(PluginManager.class);
			Plugin compact = mock(Plugin.class);
			when(compact.getName()).thenReturn("Compact Orbs");
			when(manager.getPlugins()).thenReturn(java.util.List.of(compact));
			when(manager.isPluginEnabled(compact)).thenReturn(true);
			game.plugin.pluginManager = manager;
			java.util.List<String> chat = new java.util.ArrayList<>();
			when(game.client.addChatMessage(org.mockito.ArgumentMatchers.eq(ChatMessageType.GAMEMESSAGE),
				org.mockito.ArgumentMatchers.eq(""), org.mockito.ArgumentMatchers.contains("Compact Orbs"),
				org.mockito.ArgumentMatchers.isNull())).thenAnswer(call ->
				{
					chat.add(call.getArgument(2));
					return null;
				});
			for (int i = 0; i < SuperOrbsPlugin.CONFLICT_CHECK_FRAMES * 2; i++)
			{
				game.frame();
			}
			for (Orb orb : Orb.STATUS_ORBS)
			{
				assertTrue(game.gameOrbVisibleNow(orb));
			}
			assertEquals(1, chat.size());
			verify(manager, org.mockito.Mockito.never()).setPluginEnabled(compact, false);
		}
		finally
		{
			game.shutDown();
		}
	}
}
