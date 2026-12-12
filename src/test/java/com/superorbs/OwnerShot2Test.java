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

	@Test
	public void competingMetersStayRegisteredAndWarnOncePerEnable() throws Exception
	{
		Overlay drain = overlay("PrayerDrainTimerOverlay");
		Overlay lite = overlay("LiteRegenMeterOverlay");
		Overlay core = overlay("RegenMeterOverlay");
		GameToScreen game = ownerFrame(drain, lite, core);
		PluginManager manager = mock(PluginManager.class);
		List<String> names = List.of("Prayer Drain Timer", "LITE Regen Meter", "Regeneration Meter");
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
			assertEquals(3, chat.size());
			for (int i = 0; i < names.size(); i++)
			{
				assertEquals("All-in-One Orbs: " + names.get(i)
					+ " may draw timers beside the moved orbs. You can switch off its orb timers.", chat.get(i));
			}
			Plugin litePlugin = plugins.get(1);
			when(manager.isPluginActive(litePlugin)).thenReturn(false);
			game.plugin.onPluginChanged(new PluginChanged(litePlugin, false));
			game.plugin.onGameTick(new GameTick());
			assertEquals(3, chat.size());
			when(manager.isPluginActive(litePlugin)).thenReturn(true);
			game.plugin.onPluginChanged(new PluginChanged(litePlugin, true));
			game.plugin.onGameTick(new GameTick());
			game.plugin.onGameTick(new GameTick());
			assertEquals(4, chat.size());
			assertTrue(chat.get(3).contains("LITE Regen Meter"));
			assertTrue(game.overlays().containsAll(List.of(drain, lite, core)));
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void nativeOrbFlickOverlayIsSuppressedAndThePrayerBarIsKept() throws Exception
	{
		Overlay flick = coreFlick();
		Overlay bar = overlay("PrayerBarOverlay");
		Overlay unrelated = overlay("PrayerFlickOverlay");
		GameToScreen game = ownerFrame(flick, bar, unrelated);
		try
		{
			assertFalse("the core flick line follows the native widget", game.overlays().contains(flick));
			assertTrue("the core prayer bar still runs", game.overlays().contains(bar));
			assertTrue(game.overlays().contains(unrelated));
			game.failState(Orb.PRAYER);
			game.frame();
			game.frame();
			assertTrue("core flick returns with the native prayer orb", game.overlays().contains(flick));
		}
		finally
		{
			game.shutDown();
		}
		assertTrue("the core flick overlay returns on shutdown", game.overlays().contains(flick));
	}

	@Test
	public void handBackDuringCorePrayerShutdownDoesNotReRegisterItsOverlay() throws Exception
	{
		GameToScreen game = ownerFrame();
		net.runelite.client.plugins.prayer.PrayerPlugin prayer = mock(net.runelite.client.plugins.prayer.PrayerPlugin.class);
		when(prayer.getName()).thenReturn("Prayer");
		PluginManager manager = mock(PluginManager.class);
		when(manager.getPlugins()).thenReturn(List.of(prayer));
		when(manager.isPluginActive(prayer)).thenReturn(true);
		game.plugin.pluginManager = manager;
		Overlay flick = coreFlick();
		try
		{
			game.overlays().add(flick);
			game.plugin.onPluginChanged(new PluginChanged(prayer, true));
			game.frame();
			assertFalse(game.overlays().contains(flick));
			when(manager.isPluginActive(prayer)).thenReturn(false);
			game.overlays().remove(flick); // Core shutdown runs before the unload event.
			game.failState(Orb.PRAYER);
			game.frame();
			game.frame();
			assertFalse("hand-back must respect core Prayer's active status", game.overlays().contains(flick));
			game.plugin.onPluginChanged(new PluginChanged(prayer, false));
		}
		finally
		{
			game.shutDown();
		}
		assertFalse(game.overlays().contains(flick));
	}

	@Test
	public void corePrayerUnloadRemovesARestoreRacingWithShutdown() throws Exception
	{
		GameToScreen game = ownerFrame();
		net.runelite.client.plugins.prayer.PrayerPlugin prayer = mock(net.runelite.client.plugins.prayer.PrayerPlugin.class);
		when(prayer.getName()).thenReturn("Prayer");
		PluginManager manager = mock(PluginManager.class);
		when(manager.getPlugins()).thenReturn(List.of(prayer));
		when(manager.isPluginActive(prayer)).thenReturn(true);
		game.plugin.pluginManager = manager;
		Overlay flick = coreFlick();
		try
		{
			game.overlays().add(flick);
			game.plugin.onPluginChanged(new PluginChanged(prayer, true));
			game.frame();
			game.failState(Orb.PRAYER);
			game.frame();
			game.frame();
			assertTrue(game.overlays().contains(flick));
			when(manager.isPluginActive(prayer)).thenReturn(false);
			game.plugin.onPluginChanged(new PluginChanged(prayer, false));
			assertFalse(game.overlays().contains(flick));
		}
		finally
		{
			game.shutDown();
		}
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
			assertFalse("a freshly registered overlay is suppressed", game.overlays().contains(flick));
			game.plugin.onPluginChanged(new PluginChanged(prayer, false));
		}
		finally
		{
			game.shutDown();
		}
		assertFalse("a stopped plugin's overlay is never registered again", game.overlays().contains(flick));
	}
}
