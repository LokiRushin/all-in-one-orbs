package com.superorbs;

import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import org.junit.Test;

/**
 * Live 2026-12-13 (Test Kit settings sweep on the owner's layout, Bars with the minimap and the globe hidden): "The
 * click box of the RUN orb could not be put under its ring" was logged while the sweep tried "Hide world map orb" with
 * its prerequisite "Show world map orb" on. The sweep is replayed here: for every setting, its prerequisites are
 * written, then the setting itself, then everything is put back, a few frames apart. No change of any setting may
 * leave a status orb on the game's own orb with the placement warning: a ring refused in the frames right after a
 * change is tried again, not held back.
 */
public class ConfigFlipKeepsClickBoxesTest
{
	/** The settings that move, resize, show or hide an orb, a bar or a part of the minimap. */
	private static final String LAYOUT = "look|arrangement|gap|scalePercent|groupOrbs|orbEnabled_.*|size_.*|bar(Length|Width)_.*"
		+ "|rail(Gap|Side)_.*|hide.*|detachedMinimap|minimapToggleButton|ringThickness|rim|number(Size|Place)|prayerTextMode|showNumber_.*"
		+ "|iconPlace|noClickThrough|compassFace";
	/** Settings that do something else than change how the orbs are laid out or drawn. */
	private static final List<String> NOT_SETTINGS = List.of("resetColours", "preset", "debugFrameTiming");

	@org.junit.Before
	public void light()
	{
		com.superorbs.nativeorbs.Fake.stubOnly = true;
	}

	@org.junit.After
	public void normal()
	{
		com.superorbs.nativeorbs.Fake.stubOnly = false;
	}

	private static GameToScreen owner(int w, int h) throws Exception
	{
		var keys = OwnerMainGoldenTest.keys("owner-main-live.properties");
		var game = OwnerMainGoldenTest.game(keys, w, h);
		new MapControlsGameToScreenTest.Controls(game, false);
		game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
		OwnerMainGoldenTest.runeLiteLoads(game, keys);
		game.gameState(net.runelite.api.GameState.LOGGED_IN);
		// a long run: no frame is kept
		game.keep = false;
		frames(game, 5);
		game.frameImageWidth = game.frameImageHeight = 32;
		return game;
	}

	private static void frames(GameToScreen game, int n)
	{
		for (int i = 0; i < n; i++)
		{
			game.clientTick().frame();
		}
	}

	/** The game lays its interface out again; while its script runs, the run orb's box is the script's. */
	private static void redraw(GameToScreen game)
	{
		int id = net.runelite.api.ScriptID.TOPLEVEL_REDRAW;
		game.plugin.onScriptPreFired(new net.runelite.api.events.ScriptPreFired(id));
		game.gameOrb(Orb.RUN)[0].stuck = true;
		game.plugin.onScriptPostFired(new net.runelite.api.events.ScriptPostFired(id));
		game.gameOrb(Orb.RUN)[0].stuck = false;
	}

	private static Map<String, Method> settings()
	{
		Map<String, Method> out = new TreeMap<>();
		for (Method m : SuperOrbsConfig.class.getMethods())
		{
			ConfigItem item = m.getAnnotation(ConfigItem.class);
			Class<?> t = m.getReturnType();
			if (item != null && m.getParameterCount() == 0 && !NOT_SETTINGS.contains(item.keyName())
				&& (t == boolean.class || t == int.class || t.isEnum()))
			{
				out.put(item.keyName(), m);
			}
		}
		return out;
	}

	/** Another value of the setting, as the Test Kit sweep picks it. */
	private static Object other(Method m, Object now)
	{
		Class<?> t = m.getReturnType();
		if (t == boolean.class)
		{
			return !(Boolean) now;
		}
		if (t == int.class)
		{
			int n = (Integer) now;
			if (m.getName().startsWith("size_"))
			{
				return n >= 150 ? 75 : 150;
			}
			Range r = m.getAnnotation(Range.class);
			return r != null && n >= r.max() ? n - 1 : n + 1;
		}
		Object[] all = t.getEnumConstants();
		return all[(((Enum<?>) now).ordinal() + 1) % all.length];
	}

	/** What the sweep switches on first so that the setting shows (Test Kit's Trials.setup, the layout part). */
	private static Map<String, Object> setup(String key, String look)
	{
		Map<String, Object> p = new LinkedHashMap<>();
		p.put("look", com.superorbs.model.OrbLook.valueOf(look));
		if (key.startsWith("size_"))
		{
			p.put("look", com.superorbs.model.OrbLook.RINGS);
			p.put("groupOrbs", false);
		}
		if (key.matches("bar(Length|Width)_.*|rail(Side|Gap)_.*"))
		{
			p.put("look", com.superorbs.model.OrbLook.BARS);
			p.put("groupOrbs", false);
		}
		if (key.contains("_"))
		{
			p.put("orbEnabled_" + key.substring(key.indexOf('_') + 1), true);
		}
		if (key.matches("arrangement|gap|scalePercent"))
		{
			p.put("groupOrbs", true);
		}
		if (key.equals("hideCompass") || key.startsWith("compass") || key.contains("Compass"))
		{
			p.put("orbEnabled_COMPASS", true);
		}
		if (key.contains("WorldMap"))
		{
			p.put("orbEnabled_WORLD_MAP", true);
		}
		if (key.contains("XpOrb"))
		{
			p.put("orbEnabled_XP_ORB", true);
		}
		if (p.containsKey("orbEnabled_COMPASS"))
		{
			p.put("hideCompass", false);
		}
		if (p.containsKey("orbEnabled_WORLD_MAP"))
		{
			p.put("hideWorldMap", false);
		}
		if (p.containsKey("orbEnabled_XP_ORB"))
		{
			p.put("hideXpOrb", false);
		}
		p.remove(key);
		return p;
	}

	private static void write(GameToScreen game, String key, Object value)
	{
		game.written.put(key, value);
		game.configChanged(key, String.valueOf(value));
	}

	/** The status orbs that are ours right now: ring drawn and the game's button under it. */
	private static java.util.Set<Orb> ours(GameToScreen game)
	{
		var f = game.clientTick().frame();
		java.util.Set<Orb> out = java.util.EnumSet.noneOf(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (f.drawn(o) && f.canvas.get(o).contains(game.buttonCentre(o)))
			{
				out.add(o);
			}
		}
		return out;
	}

	/** Within a few frames every orb that was ours before the trial is ours again (not only "no warning"). */
	private static boolean back(GameToScreen game, java.util.Set<Orb> before)
	{
		for (int i = 0; i < 6; i++)
		{
			if (ours(game).containsAll(before))
			{
				return true;
			}
		}
		return false;
	}

	private static List<String> placementWarnings()
	{
		List<String> out = new ArrayList<>();
		for (String w : Failsafe.recentWarnings())
		{
			if (w.contains("click box"))
			{
				out.add(w);
			}
		}
		return out;
	}

	/**
	 * @param gap frames between two steps of a trial (the sweep waits three client ticks, 60 ms)
	 * @param late -1: the game's scripts stay quiet; else the game lays its interface out again this many frames after
	 * each change (at the owner's 237 fps a client tick, the game's script step, is about five frames)
	 */
	private static List<String> sweep(int w, int h, int gap, int late, String only) throws Exception
	{
		List<String> failed = new ArrayList<>();
		Map<String, Method> settings = settings();
		assertTrue("settings found: " + settings.size(), settings.size() > 100);
		var game = owner(w, h);
		int tried = 0;
		try
		{
			assertTrue("the owner's layout starts clean " + Failsafe.recentWarnings(), placementWarnings().isEmpty());
			java.util.Set<Orb> before = ours(game);
			assertTrue("the owner's four orbs are ours at the start: " + before, before.containsAll(Orb.STATUS_ORBS));
			for (String look : new String[]{"BARS", "RINGS"})
			{
				for (Map.Entry<String, Method> s : settings.entrySet())
				{
					String key = s.getKey();
					if (!key.matches(only))
					{
						continue;
					}
					tried++;
					Map<String, Object> saved = new LinkedHashMap<>();
					Map<String, Object> trial = setup(key, look);
					for (Map.Entry<String, Object> e : trial.entrySet())
					{
						saved.put(e.getKey(), settings.get(e.getKey()).invoke(game.config));
						write(game, e.getKey(), e.getValue());
					}
					settle(game, gap, late);
					Object was = s.getValue().invoke(game.config);
					saved.put(key, was);
					write(game, key, other(s.getValue(), was));
					settle(game, gap, late);
					for (Map.Entry<String, Object> e : saved.entrySet())
					{
						write(game, e.getKey(), e.getValue());
					}
					settle(game, gap, late);
					boolean back = back(game, before);
					if (!back || !placementWarnings().isEmpty())
					{
						failed.add(look + "/" + key + " " + trial + " " + (back ? "" : "an orb stayed the game's ")
							+ placementWarnings());
						// a fresh game for the rest: one fallback must not hide the next setting's
						game.shutDown();
						game = owner(w, h);
					}
				}
			}
			// not merely put off: well after the last change's retry time nothing has fallen back
			frames(game, SuperOrbsPlugin.RETRY_AFTER_FRAMES + 2);
			if (!ours(game).containsAll(before) || !placementWarnings().isEmpty())
			{
				failed.add("after the sweep: ours " + ours(game) + " " + placementWarnings());
			}
		}
		finally
		{
			game.shutDown();
		}
		assertTrue("settings tried: " + tried, tried >= 80);
		return failed;
	}

	private static void settle(GameToScreen game, int gap, int late)
	{
		if (late >= 0)
		{
			frames(game, late);
			redraw(game);
		}
		frames(game, gap);
	}

	/** The sweep as it ran live, the game's scripts quiet: every setting, in Bars and in Rings. */
	@Test
	public void noSettingChangeLeavesAnOrbOnTheGamesOwnOrb() throws Exception
	{
		List<String> failed = sweep(1273, 672, 2, -1, ".*");
		assertTrue(failed.size() + " settings fell back: " + failed, failed.isEmpty());
	}

	/**
	 * The game lays its interface out right after a change, or a few frames later (live the warning came with "Hide
	 * world map orb" itself, whose retry lasted one frame: about 4 ms at 237 fps, less than one client tick).
	 */
	@Test
	public void aRedrawSoonAfterAnySettingChangeIsTriedAgainNotHeldBack() throws Exception
	{
		for (int late : new int[]{0, 3})
		{
			List<String> failed = sweep(1273, 672, 1, late, LAYOUT);
			assertTrue("redraw " + late + " frames after the change: " + failed.size() + " settings fell back: " + failed,
				failed.isEmpty());
		}
	}
}
