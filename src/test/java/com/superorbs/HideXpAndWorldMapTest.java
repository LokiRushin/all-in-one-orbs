package com.superorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.nativeorbs.Fake;
import java.awt.Dimension;
import org.junit.Test;

/**
 * Owner live 2026-12-12: "When I click hide on the XP orb it doesn't hide, and the world map orb isn't hiding."
 * "Hide XP orb" and "Hide world map orb" take away BOTH our face and the game's own button (XP drops button, globe),
 * in every combination of our face on or off, the minimap detached or not and hidden or not; switched back, the
 * game's button comes back (and our face where it is on).
 */
public class HideXpAndWorldMapTest
{
	private static GameToScreen.Frame ready(GameToScreen game)
	{
		GameToScreen.Frame frame = game.frame();
		for (int i = 0; i < 4; i++)
		{
			frame = game.frame();
		}
		return frame;
	}

	@Test
	public void hidingTheXpOrbAndTheWorldMapOrbTakesAwayOursAndTheGames()
	{
		for (Orb part : new Orb[]{Orb.XP_ORB, Orb.WORLD_MAP})
		{
			String key = part == Orb.XP_ORB ? "hideXpOrb" : "hideWorldMap";
			for (OrbLook look : new OrbLook[]{OrbLook.BARS, OrbLook.RINGS})
			{
				for (boolean ours : new boolean[]{true, false})
				{
					for (boolean detached : new boolean[]{true, false})
					{
						for (boolean hideMinimap : new boolean[]{true, false})
						{
							for (boolean modern : new boolean[]{true, false})
							{
								check(part, key, look, ours, detached, hideMinimap, modern);
							}
						}
					}
				}
			}
		}
	}

	private static void check(Orb part, String key, OrbLook look, boolean ours, boolean detached, boolean hideMinimap,
		boolean modern)
	{
		String what = part + " " + look + " ours=" + ours + " detached=" + detached + " hideMinimap=" + hideMinimap
			+ " modern=" + modern;
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "gap", 0,
			"look", look, "detachedMinimap", detached, "hideMinimap", hideMinimap, "orbEnabled_COMPASS", true,
			"orbEnabled_WORLD_MAP", part == Orb.WORLD_MAP ? ours : false,
			"orbEnabled_XP_ORB", part == Orb.XP_ORB ? ours : false));
		game.productionOrder = true;
		game.writesStick = true;
		game.frameImageWidth = 1000;
		game.frameImageHeight = 600;
		game.resizeCanvas(1000, 600);
		when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 600));
		try
		{
			MapControlsGameToScreenTest.Controls c = new MapControlsGameToScreenTest.Controls(game, false, null, modern);
			if (modern)
			{
				when(game.client.getTopLevelInterfaceId()).thenReturn(net.runelite.api.gameval.InterfaceID.TOPLEVEL_PRE_EOC);
			}
			Fake button = part == Orb.XP_ORB ? c.xp : c.globe;
			GameToScreen.Frame f = ready(game);
			assertTrue(what + ": shown before " + f.canvas, ours ? f.drawn(part) : !button.w.isHidden() || hideMinimap
				&& !detached);
			game.written.put(key, true);
			game.configChanged(key, "true");
			f = afterToggle(game, what);
			assertFalse(what + ": our face hidden " + f.canvas, f.drawn(part));
			assertTrue(what + ": the game's button hidden", button.w.isHidden());
			// the game shows its button again by itself (a layout script, an interface reload): hidden again
			button.hidden = false;
			f = ready(game);
			assertTrue(what + ": the game's button hidden again after the game showed it", button.w.isHidden());
			assertFalse(what + ": ours still hidden", f.drawn(part));
			GameToScreen.Frame hidden = f;
			assertFalse(what + ": not clickable (the game's button gone, ours not drawn)", !button.w.isHidden()
				|| hidden.drawn(part));
			game.written.put(key, false);
			game.configChanged(key, "false");
			f = afterToggle(game, what);
			if (ours)
			{
				assertTrue(what + ": our face back " + f.canvas, f.drawn(part));
			}
			else if (!(hideMinimap && !detached))
			{
				assertFalse(what + ": the game's button back", button.w.isHidden());
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	private static GameToScreen.Frame afterToggle(GameToScreen game, String what)
	{
		GameToScreen.Frame frame = null;
		for (int i = 0; i < 5; i++)
		{
			frame = game.frame();
			assertTrue(what + " frame " + i + ": RUN lost its click target",
				frame.drawn(Orb.RUN) && frame.canvas.get(Orb.RUN).contains(game.buttonCentre(Orb.RUN)));
		}
		return frame;
	}

	/**
	 * The game's own "Hide" on its XP button hides the XP drops, not the orb. Right-clicking our XP face or the game's
	 * XP button (and the world map face or globe) offers "Hide XP orb" / "Hide world map orb": the setting is switched
	 * and the next frame has neither ours nor the game's; the compass then offers "Show XP orb" / "Show world map orb".
	 */
	@Test
	public void hideEntriesOnTheXpAndWorldMapOrbsAndShowEntriesOnTheCompass()
	{
		for (Orb part : new Orb[]{Orb.XP_ORB, Orb.WORLD_MAP})
		{
			for (boolean ours : new boolean[]{true, false})
			{
				String key = part == Orb.XP_ORB ? "hideXpOrb" : "hideWorldMap";
				String hide = part == Orb.XP_ORB ? "Hide XP orb" : "Hide world map orb";
				String show = part == Orb.XP_ORB ? "Show XP orb" : "Show world map orb";
				String what = part + " ours=" + ours;
				GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "gap", 0,
					"look", OrbLook.BARS, "detachedMinimap", true, "hideMinimap", true, "orbEnabled_COMPASS", true,
					"orbEnabled_WORLD_MAP", part == Orb.WORLD_MAP && ours, "orbEnabled_XP_ORB", part == Orb.XP_ORB && ours));
				game.productionOrder = true;
				game.writesStick = true;
				game.frameImageWidth = 1000;
				game.frameImageHeight = 600;
				game.resizeCanvas(1000, 600);
				when(game.client.getRealDimensions()).thenReturn(new Dimension(1000, 600));
				try
				{
					MapControlsGameToScreenTest.Controls c = new MapControlsGameToScreenTest.Controls(game, false);
					Fake button = part == Orb.XP_ORB ? c.xp : c.globe;
					net.runelite.client.eventbus.EventBus events = new net.runelite.client.eventbus.EventBus();
					events.register(game.plugin);
					GameToScreen.Frame f = ready(game);
					java.awt.Rectangle at = ours ? f.canvas.get(part) : button.w.getBounds();
					assertTrue(what + " target " + f.canvas, at != null && (!ours || f.drawn(part)));
					FakeMenu menu = new FakeMenu(game.client);
					menu.hover(game.client, (int) at.getCenterX(), (int) at.getCenterY(), "Setup");
					events.post(new net.runelite.api.events.ClientTick());
					events.post(new net.runelite.api.events.PostMenuSort());
					menu.open = true;
					events.post(new net.runelite.api.events.MenuOpened());
					java.util.List<String> options = menu.topToBottom();
					assertTrue(what + ": " + hide + " offered " + options, options.contains(hide));
					menu.named(hide).onClick().accept(menu.named(hide));
					org.mockito.Mockito.verify(game.configManager).setConfiguration(SuperOrbsConfig.GROUP, key,
						(Object) Boolean.TRUE);
					menu.open = false;
					// what RuneLite's ConfigManager then holds (the harness keeps string writes only)
					game.written.put(key, true);
					game.configChanged(key, "true");
					f = game.frame();
					assertFalse(what + ": ours gone the next frame", f.drawn(part));
					assertTrue(what + ": the game's gone the next frame", button.w.isHidden());
					// the compass brings it back
					java.awt.Rectangle compass = f.canvas.get(Orb.COMPASS);
					menu.hover(game.client, (int) compass.getCenterX(), (int) compass.getCenterY(), "Look North");
					events.post(new net.runelite.api.events.ClientTick());
					events.post(new net.runelite.api.events.PostMenuSort());
					menu.open = true;
					events.post(new net.runelite.api.events.MenuOpened());
					options = menu.topToBottom();
					assertTrue(what + ": " + show + " on the compass " + options, options.contains(show));
					assertFalse(what + ": no hide entry on the compass " + options, options.contains(hide));
					menu.named(show).onClick().accept(menu.named(show));
					org.mockito.Mockito.verify(game.configManager).setConfiguration(SuperOrbsConfig.GROUP, key,
						(Object) Boolean.FALSE);
				}
				finally
				{
					game.shutDown();
				}
			}
		}
	}

	private static GameToScreen owner() throws Exception
	{
		var keys = OwnerMainGoldenTest.keys("owner-main-live.properties");
		var game = OwnerMainGoldenTest.game(keys, 1280, 679);
		new MapControlsGameToScreenTest.Controls(game, false);
		game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
		OwnerMainGoldenTest.runeLiteLoads(game, keys);
		game.gameState(net.runelite.api.GameState.LOGGED_IN);
		ready(game);
		return game;
	}

	private static void redraw(GameToScreen game)
	{
		int id = net.runelite.api.ScriptID.TOPLEVEL_REDRAW;
		game.plugin.onScriptPreFired(new net.runelite.api.events.ScriptPreFired(id));
		// The layout script owns the native box until the redraw finishes.
		game.gameOrb(Orb.RUN)[0].stuck = true;
		game.plugin.onScriptPostFired(new net.runelite.api.events.ScriptPostFired(id));
		game.gameOrb(Orb.RUN)[0].stuck = false;
	}

	private static void globe(GameToScreen game, boolean hide)
	{
		game.written.put("hideWorldMap", hide);
		game.configChanged("hideWorldMap", String.valueOf(hide));
	}

	@Test
	public void rapidGlobeChangesKeepRunClickable() throws Exception
	{
		for (int delay : new int[]{3, 0})
		{
			var game = owner();
			try
			{
				globe(game, false);
				if (delay > 0)
				{
					redraw(game);
				}
				ticks(game, delay);
				globe(game, true);
				redraw(game);
				ticks(game, 3);
				assertTrue(Failsafe.recentWarnings().toString(), Failsafe.recentWarnings().isEmpty());
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	private static void ticks(GameToScreen game, int count)
	{
		for (int i = 0; i < count; i++)
		{
			var f = game.clientTick().frame();
			assertTrue("tick " + i + " " + f.canvas, f.drawn(Orb.RUN)
				&& f.canvas.get(Orb.RUN).contains(game.buttonCentre(Orb.RUN)));
		}
	}

	@Test
	public void runRecoversAfterItsButtonIsReleased() throws Exception
	{
		var game = owner();
		try
		{
			redraw(game);
			assertFalse(game.frame().drawn(Orb.RUN));
			assertTrue(Failsafe.recentWarnings().stream().anyMatch(w -> w.startsWith("RUN: click box")));
			game.frameImageWidth = game.frameImageHeight = 32;
			for (int i = 0; i < SuperOrbsPlugin.QUIET_RETRY_FRAMES + 2 * SuperOrbsPlugin.RETRY_AFTER_FRAMES; i++)
			{
				game.frame();
			}
			ticks(game, 3);
		}
		finally
		{
			game.shutDown();
		}
	}
}
