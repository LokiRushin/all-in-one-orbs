package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.PrayerTextMode;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.util.List;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.GameTick;
import net.runelite.client.plugins.PluginManager;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

/** Regression coverage for the native-widget overlays in the owner's detached singles layout. */
public class OwnerShot2Test
{
	static SuperOrbsConfig settings()
	{
		return Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "scalePercent", 100, "hideMinimap", true,
			"detachedMinimap", true, "flickDot", true, "flickLine", true, "flickLineAlways", true,
			"flickLineColour", Color.WHITE, "hpRegenLine", true, "prayerBar", false,
			"prayerTextMode", PrayerTextMode.AUTO, "numberLevelColours", false, "hideSpecWithoutSpecial", false);
	}

	private static Overlay overlay(String name)
	{
		return new Overlay()
		{
			@Override
			public String getName()
			{
				return name;
			}

			@Override
			public Dimension render(Graphics2D graphics)
			{
				return null;
			}
		};
	}

	private static GameToScreen ownerFrame(Overlay... competitors)
	{
		GameToScreen game = GameToScreen.positioned(settings());
		game.resizeCanvas(900, 500);
		int[] x = {100, 131, 205, 257};
		for (Orb orb : Orb.STATUS_ORBS)
		{
			OwnerRound1Test.single(game, orb).setPreferredLocation(new Point(x[orb.ordinal()], 120));
		}
		for (Overlay competitor : competitors)
		{
			game.overlays().add(competitor);
		}
		game.hp(99, 99).prayer(11, 99).energy(10000, true).wear(ItemID.DRAGON_DAGGER, -1).spec(100);
		game.hpButtonShown(true);
		game.specButtonShown(true);
		GameToScreen.Frame frame = null;
		for (int i = 0; i < SuperOrbsPlugin.RETRY_AFTER_FRAMES + 10; i++)
		{
			frame = game.frame();
		}
		OwnerRound1Test.assertAllOurs(game, frame);
		assertTrue("overlapping Prayer was moved away from its saved spot",
			frame.canvas.get(Orb.PRAYER).getCenterX() - frame.canvas.get(Orb.HP).getCenterX() > 32);
		return game;
	}

	private static Overlay coreFlick() throws Exception
	{
		// Core's actual overlay class is package-private.
		java.lang.reflect.Constructor<?> constructor = Class
			.forName("net.runelite.client.plugins.prayer.PrayerFlickOverlay").getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		return (Overlay) constructor.newInstance(null, null, null);
	}

	/**
	 * Compass Quadrants with our compass ring: both would set the compass's left click. Ours wins (it runs after the
	 * menu is sorted, last), and the note asks to switch Compass Quadrants off since it also draws over our ring.
	 */
	@Test
	public void compassQuadrantsGetsAPlainNote() throws Exception
	{
		GameToScreen game = ownerFrame();
		PluginManager manager = mock(PluginManager.class);
		Plugin plugin = mock(Plugin.class);
		when(plugin.getName()).thenReturn("Compass Quadrants");
		when(manager.isPluginActive(plugin)).thenReturn(true);
		when(manager.getPlugins()).thenReturn(List.of(plugin));
		java.lang.reflect.Field field = SuperOrbsPlugin.class.getDeclaredField("pluginManager");
		field.setAccessible(true);
		field.set(game.plugin, manager);
		List<String> chat = new java.util.ArrayList<>();
		when(game.client.addChatMessage(org.mockito.ArgumentMatchers.eq(ChatMessageType.GAMEMESSAGE),
			org.mockito.ArgumentMatchers.eq(""), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.isNull()))
			.thenAnswer(call ->
			{
				chat.add(call.getArgument(2));
				return null;
			});
		try
		{
			game.plugin.onGameTick(new GameTick());
			game.plugin.onGameTick(new GameTick());
			assertEquals(List.of("All-in-One Orbs: Compass Quadrants also handles compass clicks and draws over the compass"
				+ " ring. Switch it off: All-in-One Orbs has the same wedges in its Compass settings."), chat);
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void competingMetersStayRegisteredAndWarnOncePerEnable() throws Exception
	{
		Overlay drain = overlay("PrayerDrainTimerOverlay");
		Overlay lite = overlay("LiteRegenMeterOverlay");
		Overlay core = overlay("RegenMeterOverlay");
		GameToScreen game = ownerFrame(drain, lite, core);
		PluginManager manager = mock(PluginManager.class);
		List<String> names = List.of("Prayer Drain Timer", "LITE Regen Meter", "Regeneration Meter", "Overheal Save");
		List<Plugin> plugins = new java.util.ArrayList<>();
		for (String name : names)
		{
			Plugin plugin = mock(Plugin.class);
			when(plugin.getName()).thenReturn(name);
			when(manager.isPluginActive(plugin)).thenReturn(true);
			plugins.add(plugin);
		}
		when(manager.getPlugins()).thenReturn(plugins);
		java.lang.reflect.Field field = SuperOrbsPlugin.class.getDeclaredField("pluginManager");
		field.setAccessible(true);
		field.set(game.plugin, manager);
		List<String> chat = new java.util.ArrayList<>();
		when(game.client.addChatMessage(org.mockito.ArgumentMatchers.eq(ChatMessageType.GAMEMESSAGE),
			org.mockito.ArgumentMatchers.eq(""), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.isNull()))
			.thenAnswer(call ->
			{
				chat.add(call.getArgument(2));
				return null;
			});
		try
		{
			game.plugin.onGameTick(new GameTick());
			game.plugin.onGameTick(new GameTick());
			assertEquals(4, chat.size());
			for (int i = 0; i < names.size(); i++)
			{
				if (names.get(i).equals("Regeneration Meter"))
				{
					assertEquals("All-in-One Orbs: Regeneration Meter draws behind All-in-One Orbs;"
						+ " the orbs already show HP and spec regen - turn its circles off", chat.get(i));
					continue;
				}
				assertEquals("All-in-One Orbs: " + names.get(i) + " draws its ring where the game's orb used to be."
					+ " Switch it off: All-in-One Orbs shows the same timer.", chat.get(i));
			}
			Plugin litePlugin = plugins.get(1);
			when(manager.isPluginActive(litePlugin)).thenReturn(false);
			game.plugin.onPluginChanged(new PluginChanged(litePlugin, false));
			game.plugin.onGameTick(new GameTick());
			assertEquals(4, chat.size());
			when(manager.isPluginActive(litePlugin)).thenReturn(true);
			game.plugin.onPluginChanged(new PluginChanged(litePlugin, true));
			game.plugin.onGameTick(new GameTick());
			game.plugin.onGameTick(new GameTick());
			assertEquals(5, chat.size());
			assertTrue(chat.get(4).contains("LITE Regen Meter"));
			assertTrue(game.overlays().containsAll(List.of(drain, lite, core)));
		}
		finally
		{
			game.shutDown();
		}
	}

	/** Quick Prayer Preview is built in (owner 2026-12-12): the chat note says so, once per enable. */
	@Test
	public void quickPrayerPreviewPluginGetsTheBuiltInNote() throws Exception
	{
		GameToScreen game = ownerFrame();
		PluginManager manager = mock(PluginManager.class);
		Plugin plugin = mock(Plugin.class);
		when(plugin.getName()).thenReturn("Quick Prayer Preview");
		when(manager.isPluginActive(plugin)).thenReturn(true);
		when(manager.getPlugins()).thenReturn(List.of(plugin));
		java.lang.reflect.Field field = SuperOrbsPlugin.class.getDeclaredField("pluginManager");
		field.setAccessible(true);
		field.set(game.plugin, manager);
		List<String> chat = new java.util.ArrayList<>();
		when(game.client.addChatMessage(org.mockito.ArgumentMatchers.eq(ChatMessageType.GAMEMESSAGE),
			org.mockito.ArgumentMatchers.eq(""), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.isNull()))
			.thenAnswer(call ->
			{
				chat.add(call.getArgument(2));
				return null;
			});
		try
		{
			game.plugin.onGameTick(new GameTick());
			game.plugin.onGameTick(new GameTick());
			assertEquals(List.of("All-in-One Orbs: Quick Prayer Preview is built in here as Quick prayer preview (same"
				+ " choices). You can switch that plugin off."), chat);
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Review 2 (Plugin Hub: no changes to RuneLite's own overlays): the core Prayer plugin's flick overlay stays
	 * registered; when its "Pray flick location" puts the marker on the (moved) prayer orb, a chat note names the
	 * setting, once, and again after that setting changes.
	 */
	@Test
	public void coreFlickOverlayStaysAndAChatNoteNamesItsSetting() throws Exception
	{
		Overlay flick = coreFlick();
		Overlay bar = overlay("PrayerBarOverlay");
		GameToScreen game = ownerFrame(flick, bar);
		net.runelite.client.plugins.prayer.PrayerPlugin prayer = mock(net.runelite.client.plugins.prayer.PrayerPlugin.class);
		when(prayer.getName()).thenReturn("Prayer");
		PluginManager manager = mock(PluginManager.class);
		when(manager.getPlugins()).thenReturn(List.of(prayer));
		when(manager.isPluginActive(prayer)).thenReturn(true);
		game.plugin.pluginManager = manager;
		when(game.configManager.getConfiguration("prayer", "prayerFlickLocation")).thenReturn("PRAYER_ORB");
		List<String> chat = new java.util.ArrayList<>();
		when(game.client.addChatMessage(org.mockito.ArgumentMatchers.eq(ChatMessageType.GAMEMESSAGE),
			org.mockito.ArgumentMatchers.eq(""), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.isNull()))
			.thenAnswer(call ->
			{
				chat.add(call.getArgument(2));
				return null;
			});
		try
		{
			game.plugin.onPluginChanged(new PluginChanged(prayer, true));
			game.frame();
			game.frame();
			assertTrue("the core flick overlay is never taken out", game.overlays().contains(flick));
			assertTrue(game.overlays().contains(bar));
			assertEquals(List.of(SuperOrbsPlugin.CORE_FLICK_NOTE), chat);
			assertTrue(SuperOrbsPlugin.CORE_FLICK_NOTE.contains("Pray flick location"));
			// set to the prayer bar: no new note
			when(game.configManager.getConfiguration("prayer", "prayerFlickLocation")).thenReturn("PRAYER_BAR");
			game.plugin.onConfigChanged(change("prayer", "prayerFlickLocation"));
			game.frame();
			assertEquals(1, chat.size());
			// back on the orb: noted again
			when(game.configManager.getConfiguration("prayer", "prayerFlickLocation")).thenReturn("BOTH");
			game.plugin.onConfigChanged(change("prayer", "prayerFlickLocation"));
			game.frame();
			assertEquals(2, chat.size());
			game.failState(Orb.PRAYER);
			game.frame();
			assertTrue(game.overlays().contains(flick));
		}
		finally
		{
			game.shutDown();
		}
		assertTrue("left alone at shutdown too", game.overlays().contains(flick));
	}

	private static net.runelite.client.events.ConfigChanged change(String group, String key)
	{
		net.runelite.client.events.ConfigChanged c = new net.runelite.client.events.ConfigChanged();
		c.setGroup(group);
		c.setKey(key);
		return c;
	}

	@Test
	public void startingAndStoppingTheCorePrayerPluginWhileOrbsAreActive() throws Exception
	{
		GameToScreen game = ownerFrame();
		Plugin prayer = mock(net.runelite.client.plugins.prayer.PrayerPlugin.class);
		when(prayer.getName()).thenReturn("Prayer");
		Overlay flick = coreFlick();
		try
		{
			game.overlays().add(flick);
			game.plugin.onPluginChanged(new PluginChanged(prayer, true));
			game.frame();
			assertTrue("review 2: RuneLite's own overlay is left alone", game.overlays().contains(flick));
			game.overlays().remove(flick); // the core plugin stops and takes it out itself
			game.plugin.onPluginChanged(new PluginChanged(prayer, false));
			game.frame();
		}
		finally
		{
			game.shutDown();
		}
		assertFalse("a stopped plugin's overlay is never registered by us", game.overlays().contains(flick));
	}
}
