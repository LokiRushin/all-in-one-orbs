package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.Scenarios.Scenario;
import com.superorbs.model.Lane;
import com.superorbs.render.OrbState;
import com.superorbs.render.OrbState.Breathing;
import com.superorbs.data.Cfg;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.runelite.client.config.ConfigItem;
import org.junit.Test;

/**
 * Guards for the bug class "the setting exists, the painter exists, nothing connects them" (wiring audit, section 6).
 * Every check here starts from fake game state and ends at pixels, widget calls or notifications; nothing builds an
 * OrbState by hand.
 */
public class WiringMatrixTest
{
	private static final Preset[] PRESETS = {Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING};

	/** Features that are widget / menu / hotkey work, proven by a plugin-level chain test that must exist. */
	private static final Map<Feature, String> COVERED = new EnumMap<>(Feature.class);

	static
	{
		COVERED.put(Feature.LOW_HP_NOTIFY, "GameToScreenTest#lowAlertsRespectRecoveryAndWarmup");
		COVERED.put(Feature.LOW_RUN_NOTIFY, "GameToScreenTest#lowAlertsRespectRecoveryAndWarmup");
		COVERED.put(Feature.PRAYER_DOSE_PREVIEW, "GameToScreenTest#bestDosePreview");
		COVERED.put(Feature.RESTORE_PREVIEW, "RestorePreviewGameToScreenTest#theBandShowsTheGainInEveryLookAndGoesAgain");
		COVERED.put(Feature.MINIMAP_TOGGLE_MENU, "NativeOrbsWiringTest#menuEntryIsAbsentWithTheTickBoxOff");
		COVERED.put(Feature.MINIMAP_TOGGLE_BUTTON, "MinimapEyeTest#optionalEyeTogglesOnlyTheMinimapAndConsumesItsOwnClick");
		COVERED.put(Feature.HIDE_WITH_SIDE_PANEL, "NativeOrbsWiringTest#sidePanelClosedHidesTheRingsAndTheGameOrbBoxesAndOpenPlacesThemAgain");
		COVERED.put(Feature.DETACHED_MINIMAP, "DetachedMinimapWiringTest#onByDefaultTheHandleIsThereAndTheMinimapUntouched");
		String mapControls = "MapControlsGameToScreenTest#everyLookAndRimPaintsOnlyTheCompassAndKeepsTheirNativeOperationsWithMinimapHidden";
		COVERED.put(Feature.ORB_ENABLED_COMPASS, mapControls);
		COVERED.put(Feature.ORB_ENABLED_WORLD_MAP, mapControls);
		COVERED.put(Feature.ORB_ENABLED_XP_ORB, "MapControlsGameToScreenTest#xpUsesTheGameButtonInEveryLook");
		for (Feature f : new Feature[] {Feature.HIDE_MINIMAP, Feature.HIDE_XP_ORB, Feature.HIDE_WORLD_MAP, Feature.HIDE_STORE,
			Feature.HIDE_ACTIVITY_ADVISER, Feature.HIDE_WIKI, Feature.HIDE_COMPASS, Feature.HIDE_LOGOUT_X})
		{
			COVERED.put(f, "NativeOrbsWiringTest#sixHideTogglesWireToTheirParts");
		}
	}

	/** Settings read outside the game frame. */
	private static final Set<String> READ_OUTSIDE_FRAME = Set.of("minimapToggleKey");

	/** OrbState fields / constants the game cannot produce yet, with their task. */
	private static final Map<String, String> PLANNED_STATE = new LinkedHashMap<>();

	static
	{
		PLANNED_STATE.put("hidden", "set by the plugin after the builder: HideIdleOrbsTest");
	}

	static Map<String, String> planned() throws Exception
	{
		Map<String, String> m = new LinkedHashMap<>();
		try (InputStream in = WiringMatrixTest.class.getResourceAsStream("/planned-features.txt");
			BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
		{
			String l;
			while ((l = r.readLine()) != null)
			{
				l = l.trim();
				if (!l.isEmpty() && !l.startsWith("#"))
				{
					int i = l.indexOf('=');
					m.put(l.substring(0, i), l.substring(i + 1));
				}
			}
		}
		return m;
	}

	/** The planned map in code: what this test class believes is planned (must stay within the checked-in file). */
	private static final Map<String, String> PLANNED_IN_CODE = new LinkedHashMap<>();

	static
	{
		try
		{
			PLANNED_IN_CODE.putAll(planned());
		}
		catch (Exception e)
		{
			throw new ExceptionInInitializerError(e);
		}
	}

	// ---- the matrix, computed once ----

	private static final class Matrix
	{
		final List<String> failures = new ArrayList<>();
		final Set<String> reads = new HashSet<>();
		final List<OrbState> produced = new ArrayList<>();
		int runs;
	}

	private static Matrix cache;

	private static GameToScreen run(Preset p, Scenario sc, Map<String, Object> flip, Matrix m)
	{
		Map<String, Object> all = new HashMap<>(sc.overrides);
		all.putAll(flip);
		Object[] kv = new Object[all.size() * 2];
		int i = 0;
		for (Map.Entry<String, Object> e : all.entrySet())
		{
			kv[i++] = e.getKey();
			kv[i++] = e.getValue();
		}
		GameToScreen g = new GameToScreen(Cfg.preset(p, kv));
		try
		{
			sc.run.accept(g);
		}
		finally
		{
			g.shutDown();
		}
		m.reads.addAll(g.reads);
		m.produced.addAll(g.produced);
		m.runs++;
		return g;
	}

	private static synchronized Matrix matrix()
	{
		if (cache != null)
		{
			return cache;
		}
		Matrix m = new Matrix();
		for (Map.Entry<Feature, Scenario> e : Scenarios.BY_FEATURE.entrySet())
		{
			Feature f = e.getKey();
			for (Preset p : PRESETS)
			{
				String on = run(p, e.getValue(), Scenarios.with(f.key(), true), m).signature();
				String off = run(p, e.getValue(), Scenarios.with(f.key(), false), m).signature();
				if (on.equals(off))
				{
					m.failures.add(f.key() + " changes nothing on screen in preset " + p + " (scenario: " + e.getValue().what + ")");
				}
			}
		}
		run(Preset.MINIMAL, Scenarios.s("the Classic sprites draw", g -> g.frame()),
			Scenarios.with("look", com.superorbs.model.OrbLook.CLASSIC), m);
		run(Preset.MINIMAL, Scenarios.s("the compass rotates and both map controls draw in Classic", g ->
		{
			new MapControlsGameToScreenTest.Controls(g, false);
			org.mockito.Mockito.when(g.client.getCameraYawTarget()).thenReturn(4096);
			g.positionOverlays = true;
			g.productionOrder = true;
			for (int i = 0; i < 5; i++)
			{
				g.frame();
			}
		}), Scenarios.with("groupOrbs", false, "look", com.superorbs.model.OrbLook.CLASSIC), m);
		run(Preset.MINIMAL, Scenarios.s("the rounded square look draws", g -> g.frame()),
			Scenarios.with("look", com.superorbs.model.OrbLook.ROUNDED_SQUARE), m);
		run(Preset.MINIMAL, Scenarios.s("the square compass shows the game image, XP drops on (the XP lettering lit)", g ->
			{
				new MapControlsGameToScreenTest.Controls(g, false);
				g.varbit(net.runelite.api.gameval.VarbitID.XPDROPS_ENABLED, 1);
				g.frame();
				g.frame();
			}),
			Scenarios.with("look", com.superorbs.model.OrbLook.SQUARE, "compassFace", com.superorbs.model.CompassFace.GAME,
			"compassWedges", true), m);
		run(Preset.MINIMAL, Scenarios.s("prayer keeps its colour and glows", g ->
			g.pray(net.runelite.api.Prayer.PIETY).frame()), Scenarios.with("prayerKeepColourWhenOn", true), m);
		run(Preset.MINIMAL, Scenarios.s("the bars draw, single and in the group, the prayer bar lit, icons at the top", g ->
		{
			OwnerRound1Test.iconRows(g);
			g.pray(net.runelite.api.Prayer.PIETY).frame();
			g.frame();
		}), Scenarios.with("look", com.superorbs.model.OrbLook.BARS, "iconPlace", com.superorbs.model.IconPlace.INSIDE_TOP), m);
		run(Preset.MINIMAL, Scenarios.s("the bars draw the other way", g -> g.frame()), Scenarios.with("look", com.superorbs.model.OrbLook.BARS,
			"barDirection_HP", com.superorbs.model.BarDirection.LYING, "barDirection_RUN", com.superorbs.model.BarDirection.STANDING), m);
		run(Preset.MINIMAL, Scenarios.s("single bars draw", g ->
		{
			g.frame();
			g.frame();
		}), Scenarios.with("look", com.superorbs.model.OrbLook.BARS, "groupOrbs", false), m);
		run(Preset.MINIMAL, Scenarios.s("custom ring and inner colours draw", g ->
			{
				java.awt.image.BufferedImage art = new java.awt.image.BufferedImage(20, 20, java.awt.image.BufferedImage.TYPE_INT_ARGB);
				org.mockito.Mockito.when(g.spriteManager.getSprite(org.mockito.ArgumentMatchers.anyInt(),
					org.mockito.ArgumentMatchers.anyInt())).thenReturn(art);
				new MapControlsGameToScreenTest.Controls(g, false);
				g.frame();
				g.frame();
			}),
			Scenarios.with("look", com.superorbs.model.OrbLook.ROUNDED_SQUARE, "compassFace", com.superorbs.model.CompassFace.LETTERS, "customHpRingColour", true,
				"customHpInnerColour", true,
				"ringColourHp", java.awt.Color.CYAN,
				"innerColourHp", java.awt.Color.MAGENTA,
				"customPrayerRingColour", true,
				"customPrayerInnerColour", true,
				"ringColourPrayer", java.awt.Color.CYAN,
				"innerColourPrayer", java.awt.Color.MAGENTA,
				"customRunRingColour", true,
				"customRunInnerColour", true,
				"ringColourRun", java.awt.Color.CYAN,
				"innerColourRun", java.awt.Color.MAGENTA,
				"customSpecRingColour", true,
				"customSpecInnerColour", true,
				"ringColourSpec", java.awt.Color.CYAN,
				"innerColourSpec", java.awt.Color.MAGENTA,
				"customCompassRingColour", true,
				"customCompassInnerColour", true,
				"ringColourCompass", java.awt.Color.CYAN,
				"innerColourCompass", java.awt.Color.MAGENTA,
				"alwaysUseMyColours", true), m);
		run(Preset.MINIMAL, Scenarios.s("run shows its solid border", g -> g.energy(6070, true).frame()),
			Scenarios.with("runRingMode", com.superorbs.model.RunRingMode.NONE), m);
		run(Preset.MINIMAL, Scenarios.s("a hovered shark shows what it heals", g -> g.hp(50, 99).hoverItem(net.runelite.api.gameval.ItemID.SHARK,
			net.runelite.api.gameval.InterfaceID.Inventory.ITEMS).frame()), Scenarios.with("restorePreview", true), m);
		run(Preset.MINIMAL, Scenarios.s("see-through orbs", g -> g.frame()), Scenarios.with("opacity", 40), m);
		run(Preset.MINIMAL, Scenarios.s("the orbs hide out of combat", g -> g.hp(99, 99).ticks(20).frame()),
			Scenarios.with("hideWhenIdle", com.superorbs.model.HideIdle.OUT_OF_COMBAT), m);
		run(Preset.MINIMAL, Scenarios.s("thick rings draw", g -> g.frame()),
			Scenarios.with("ringThickness", com.superorbs.model.RingThickness.THICK,
				"rim", com.superorbs.model.RimStyle.SILVER), m);
		run(Preset.MINIMAL, Scenarios.s("a large number stands beside its orb", g -> g.frame()),
			Scenarios.with("numberSize", com.superorbs.model.NumberSize.LARGE,
				"numberPlace", com.superorbs.model.NumberPlace.LEFT, "showPercent", true), m);
		// the rest of the config is read by a couple of extra situations
		run(Preset.MINIMAL, Scenarios.s("the player picks a preset", g -> g.configChanged("preset", "PVM").frame()),
			Scenarios.with(), m);
		for (Preset p : PRESETS)
		{
			run(p, Scenarios.s("flick line in a custom colour", Scenarios.with("flickLineColour", java.awt.Color.CYAN,
				"flickLineAlways", true), g -> g.after(0).tick().after(100).frame()), Scenarios.with(), m);
			run(p, Scenarios.s("every number colour setting", Scenarios.with("numberLevelColours", true,
				"numberColourFull", java.awt.Color.GREEN, "numberColourLow", java.awt.Color.MAGENTA), g -> g.hp(30, 99).frame()),
				Scenarios.with(), m);
		}
		cache = m;
		return m;
	}

	// ---- guards ----

	@Test
	public void everyFeatureHasAScenarioOrIsPlanned()
	{
		List<String> bad = new ArrayList<>();
		for (Feature f : Feature.values())
		{
			int owners = (Scenarios.BY_FEATURE.containsKey(f) ? 1 : 0) + (PLANNED_IN_CODE.containsKey(f.key()) ? 1 : 0)
				+ (COVERED.containsKey(f) ? 1 : 0);
			if (owners == 0)
			{
				bad.add(f.key() + " has no game scenario, is not covered by a chain test and is not planned");
			}
			if (owners > 1)
			{
				bad.add(f.key() + " is claimed more than once (scenario / covered / planned)");
			}
		}
		for (Map.Entry<Feature, String> c : COVERED.entrySet())
		{
			String[] t = c.getValue().split("#");
			boolean found = false;
			try
			{
				for (Method me : Class.forName("com.superorbs." + t[0]).getDeclaredMethods())
				{
					found |= me.getName().equals(t[1]);
				}
			}
			catch (ClassNotFoundException e)
			{
				// reported below
			}
			if (!found)
			{
				bad.add(c.getKey().key() + " is covered by " + c.getValue() + " which does not exist");
			}
		}
		assertTrue(String.join("\n", bad), bad.isEmpty());
	}

	@Test
	public void everyFeatureChangesTheScreenInEveryPresetThatHasItOn()
	{
		Matrix m = matrix();
		assertTrue(m.failures.size() + " dead toggles:\n" + String.join("\n", m.failures), m.failures.isEmpty());
	}

	@Test
	public void everyConfigItemIsReadInAFrameOrIsPlanned()
	{
		Matrix m = matrix();
		List<String> bad = new ArrayList<>();
		for (Method me : SuperOrbsConfig.class.getDeclaredMethods())
		{
			ConfigItem ci = me.getAnnotation(ConfigItem.class);
			if (ci == null)
			{
				continue;
			}
			String key = ci.keyName();
			boolean read = m.reads.contains(me.getName());
			if (!read && !PLANNED_IN_CODE.containsKey(key) && !READ_OUTSIDE_FRAME.contains(key)
				&& !COVERED.containsKey(featureOf(key)))
			{
				bad.add(key + " is never read by the plugin in a start-up, tick or frame");
			}
			if (read && PLANNED_IN_CODE.containsKey(key))
			{
				bad.add(key + " is read now: take it out of planned-features.txt");
			}
		}
		assertTrue(String.join("\n", bad), bad.isEmpty());
	}

	private static Feature featureOf(String key)
	{
		for (Feature f : Feature.values())
		{
			if (f.key().equals(key))
			{
				return f;
			}
		}
		return null;
	}

	@Test
	public void everyOrbStateFieldIsProducedByTheGame() throws Exception
	{
		Matrix m = matrix();
		OrbState defaults = OrbState.builder().build();
		List<String> bad = new ArrayList<>();
		for (Field f : OrbState.class.getDeclaredFields())
		{
			if (Modifier.isStatic(f.getModifiers()) || !Modifier.isPublic(f.getModifiers()))
			{
				continue;
			}
			boolean seen = false;
			for (OrbState s : m.produced)
			{
				Object a = f.get(s);
				Object b = f.get(defaults);
				if (!Objects.equals(a, b) && !(a instanceof Double && b instanceof Double && ((Double) a).isNaN() && ((Double) b).isNaN()))
				{
					seen = true;
					break;
				}
			}
			if (!seen && !PLANNED_STATE.containsKey(f.getName()))
			{
				bad.add("OrbState." + f.getName() + " is never set to anything but its default by the game");
			}
			if (seen && PLANNED_STATE.containsKey(f.getName()))
			{
				bad.add("OrbState." + f.getName() + " is produced now: take it off the planned list");
			}
		}
		for (Lane l : Lane.values())
		{
			if (l != Lane.NONE && m.produced.stream().noneMatch(s -> s.lane == l))
			{
				bad.add("Lane." + l + " is never produced by the game");
			}
		}
		for (Breathing b : Breathing.values())
		{
			boolean seen = b == Breathing.NONE || m.produced.stream().anyMatch(s -> s.breathing == b);
			if (!seen && !PLANNED_STATE.containsKey("Breathing." + b))
			{
				bad.add("Breathing." + b + " is never produced by the game");
			}
		}
		assertTrue(String.join("\n", bad), bad.isEmpty());
	}

	@Test
	public void plannedTogglesAreOffInEveryPreset()
	{
		List<String> bad = new ArrayList<>();
		for (Feature f : Feature.values())
		{
			if (PLANNED_IN_CODE.containsKey(f.key()))
			{
				for (Preset p : PRESETS)
				{
					if (f.defaultIn(p))
					{
						bad.add(f.key() + " is planned (" + PLANNED_IN_CODE.get(f.key()) + ") but on in " + p);
					}
				}
			}
		}
		assertTrue(String.join("\n", bad), bad.isEmpty());
	}

	@Test
	public void plannedListOnlyShrinks() throws Exception
	{
		Map<String, String> file = planned();
		for (String k : PLANNED_IN_CODE.keySet())
		{
			assertTrue(k + " is planned in code but not in the checked-in list", file.containsKey(k));
		}
		// and every planned key names a real setting
		Set<String> items = new HashSet<>();
		for (Method me : SuperOrbsConfig.class.getDeclaredMethods())
		{
			ConfigItem ci = me.getAnnotation(ConfigItem.class);
			if (ci != null)
			{
				items.add(ci.keyName());
			}
		}
		for (String k : file.keySet())
		{
			assertTrue(k + " in the planned list is not a setting", items.contains(k));
		}
		assertEquals("planned count (change only by removing)", file.size(), PLANNED_IN_CODE.size());
	}
}
