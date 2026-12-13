package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import org.junit.Test;

/**
 * Spec 11 "Simple to use, room to fine-tune" (Task 12 Step 0a): at most four everyday items above the sections, every
 * dependent item directly under its parent, every Fine tuning item named after the feature it tunes, and no item for a
 * feature that is not in this release. Keys never change (installs keep saved values); only names, places, sections.
 */
public class SettingsPanelTest
{
	/** The everyday items spec 11 puts above the sections, in this order. */
	static final List<String> TOP = Arrays.asList("preset", "scalePercent", "arrangement", "numberLevelColours");

	/** Section ids in panel order; Fine tuning is last. */
	static final List<String> SECTIONS = Arrays.asList("layout", "look", "compass", "hitpoints", "prayer", "run", "special", "colours", "alerts",
		"hide", "finetuning");

	/** Features of the spec that are not in this release (scrapped or a later plan): they must have no item. */
	static final Set<String> NOT_IN_THIS_RELEASE = new HashSet<>(Arrays.asList("slosh", "liquidStyle", "liquidMotion",
		"cleanOverheads", "overheadSaturation", "overheadEdge", "orbScale_HP", "orbScale_PRAYER", "orbScale_RUN",
		"orbScale_SPEC", "breathingSpeed", "hideGridMaster"));

	private static final Pattern PARENT = Pattern.compile("(?:Needs|Used by) '([^']+)'");

	static final class Item
	{
		final Method m;
		final ConfigItem ci;

		Item(Method m)
		{
			this.m = m;
			this.ci = m.getAnnotation(ConfigItem.class);
		}

		String key()
		{
			return ci.keyName();
		}

		String name()
		{
			return ci.name();
		}

		String section()
		{
			return ci.section();
		}

		/** The item its tooltip names as the one it needs or serves, or null. */
		String parentName()
		{
			Matcher mm = PARENT.matcher(ci.description());
			return mm.find() ? mm.group(1) : null;
		}
	}

	static List<Item> items()
	{
		List<Item> out = new ArrayList<>();
		for (Method m : SuperOrbsConfig.class.getDeclaredMethods())
		{
			if (m.getAnnotation(ConfigItem.class) != null)
			{
				out.add(new Item(m));
			}
		}
		out.sort(Comparator.comparing(Item::section).thenComparingInt(i -> i.ci.position()));
		return out;
	}

	static Map<String, ConfigSection> sections() throws Exception
	{
		Map<String, ConfigSection> out = new LinkedHashMap<>();
		for (Field f : SuperOrbsConfig.class.getDeclaredFields())
		{
			ConfigSection cs = f.getAnnotation(ConfigSection.class);
			if (cs != null)
			{
				out.put((String) f.get(null), cs);
			}
		}
		return out;
	}

	/** Visible items of one section ("" = top), in panel order. */
	static List<Item> inSection(String section)
	{
		List<Item> out = new ArrayList<>();
		for (Item i : items())
		{
			if (i.section().equals(section) && !i.ci.hidden())
			{
				out.add(i);
			}
		}
		return out;
	}

	static Item byName(String name)
	{
		for (Item i : items())
		{
			if (i.name().equals(name))
			{
				return i;
			}
		}
		return null;
	}

	static boolean isTopLevel(Item i)
	{
		return i.section().isEmpty();
	}

	@Test
	public void runeLiteSettingResetKeepsThePluginOverlayAndConfigSectionsInPlace() throws Exception
	{
		GameToScreen game = new GameToScreen(com.superorbs.data.Cfg.preset(Preset.MINIMAL, "gap", 24));
		List<net.runelite.client.ui.overlay.Overlay> before = new ArrayList<>(game.overlays());
		Map<String, ConfigSection> sectionsBefore = sections();
		game.writesStick = true;
		game.written.put("gap", new SuperOrbsConfig() { }.gap());
		game.configChanged("gap", null).frame();
		assertEquals(before, game.overlays());
		assertEquals(sectionsBefore, sections());
		assertEquals(8, game.config.gap());
	}

	@Test
	public void atMostFourTopLevelItems()
	{
		List<String> top = new ArrayList<>();
		for (Item i : inSection(""))
		{
			top.add(i.key());
		}
		assertTrue("at most 4 items above the sections: " + top, top.size() <= 4);
		assertEquals("spec 11: Preset, UI scale, Arrangement, Number colours by level", TOP, top);
		assertEquals("Preset", byName("Preset").name());
		assertEquals("scalePercent", byName("UI scale").key());
	}

	@Test
	public void sectionsInSpecOrderWithFineTuningLastAndCollapsed() throws Exception
	{
		Map<String, ConfigSection> s = sections();
		List<String> ids = new ArrayList<>(s.keySet());
		ids.sort(Comparator.comparingInt(id -> s.get(id).position()));
		assertEquals(SECTIONS, ids);
		assertEquals("Fine tuning", s.get("finetuning").name());
		for (Map.Entry<String, ConfigSection> e : s.entrySet())
		{
			assertTrue(e.getKey() + " collapsed", e.getValue().closedByDefault());
			assertFalse(e.getKey() + " has items", inSection(e.getKey()).isEmpty());
			assertTrue(e.getKey() + " sits below the top items", e.getValue().position() > 3);
		}
		for (Item i : items())
		{
			assertTrue(i.key() + " in a known section", i.section().isEmpty() || s.containsKey(i.section()));
		}
	}

	@Test
	public void positionsAreUniqueInEverySection()
	{
		Map<String, Set<Integer>> seen = new HashMap<>();
		List<String> bad = new ArrayList<>();
		for (Item i : items())
		{
			if (!seen.computeIfAbsent(i.section(), k -> new HashSet<>()).add(i.ci.position()))
			{
				bad.add(i.key() + " shares position " + i.ci.position() + " in '" + i.section() + "'");
			}
		}
		assertTrue(String.join("\n", bad), bad.isEmpty());
	}

	@Test
	public void featureSectionsMatchTheirItems()
	{
		for (Feature f : Feature.values())
		{
			Item i = null;
			for (Item x : items())
			{
				if (x.key().equals(f.key()))
				{
					i = x;
				}
			}
			assertTrue(f.key(), i != null);
			String want = isTopLevel(i) ? "" : i.section();
			assertEquals(f.key(), want, f.section());
		}
	}

	/**
	 * A dependent item (its tooltip says "Needs 'X'" or "Used by 'X'") sits in X's section, after X, with only X's other
	 * dependents between. Exempt: the four top items (spec puts them there); hidden items. When X is a top item, its
	 * dependents open their section. Fine tuning items are checked by {@link #fineTuningItemsNameAFeature}.
	 */
	@Test
	public void dependentItemsFollowTheirParent()
	{
		List<String> bad = problemsWithDependents(items());
		assertTrue(String.join("\n", bad), bad.isEmpty());
	}

	static List<String> problemsWithDependents(List<Item> all)
	{
		List<String> bad = new ArrayList<>();
		int dependents = 0;
		for (Item i : all)
		{
			String pn = i.parentName();
			if (pn == null || i.ci.hidden() || isTopLevel(i) || "finetuning".equals(i.section()))
			{
				continue;
			}
			dependents++;
			Item p = null;
			for (Item x : all)
			{
				if (x.name().equals(pn))
				{
					p = x;
				}
			}
			if (p == null)
			{
				bad.add(i.name() + ": parent '" + pn + "' does not exist");
				continue;
			}
			List<Item> sec = new ArrayList<>();
			for (Item x : all)
			{
				if (x.section().equals(i.section()) && !x.ci.hidden())
				{
					sec.add(x);
				}
			}
			int at = sec.indexOf(i);
			if (isTopLevel(p))
			{
				// the parent is above the sections: its dependents open their section
				for (int k = 0; k < at; k++)
				{
					if (!pn.equals(sec.get(k).parentName()))
					{
						bad.add(i.name() + " (needs top item '" + pn + "') must open its section, after " + sec.get(k).name());
						break;
					}
				}
				continue;
			}
			if (!p.section().equals(i.section()))
			{
				bad.add(i.name() + " is in '" + i.section() + "' but its parent '" + pn + "' is in '" + p.section() + "'");
				continue;
			}
			int pat = sec.indexOf(p);
			if (pat < 0 || pat > at)
			{
				bad.add(i.name() + " comes before its parent '" + pn + "'");
				continue;
			}
			for (int k = pat + 1; k < at; k++)
			{
				if (!pn.equals(sec.get(k).parentName()))
				{
					bad.add(i.name() + " is not directly under '" + pn + "': '" + sec.get(k).name() + "' is between");
					break;
				}
			}
		}
		if (dependents < 10)
		{
			bad.add("only " + dependents + " dependent items found: the parent pattern no longer matches the tooltips");
		}
		return bad;
	}

	@Test
	public void fineTuningItemsNameAFeature()
	{
		List<String> bad = new ArrayList<>();
		Set<String> featureKeys = new HashSet<>();
		for (Feature f : Feature.values())
		{
			featureKeys.add(f.key());
		}
		List<Item> fine = inSection("finetuning");
		assertTrue("Fine tuning has items", fine.size() >= 4);
		for (Item i : fine)
		{
			String pn = i.parentName();
			Item p = pn == null ? null : byName(pn);
			if (p == null)
			{
				bad.add(i.name() + ": says no feature it tunes (Needs '...')");
				continue;
			}
			if (!featureKeys.contains(p.key()))
			{
				bad.add(i.name() + ": tunes '" + pn + "', which is not a feature tick box");
			}
			if (!i.name().startsWith(pn + " "))
			{
				bad.add(i.name() + ": name must start with the feature it tunes, '" + pn + "'");
			}
			if (i.m.getReturnType() != int.class)
			{
				bad.add(i.name() + ": Fine tuning holds numbers only");
			}
		}
		assertTrue(String.join("\n", bad), bad.isEmpty());
	}

	@Test
	public void rarelyTouchedNumbersLiveInFineTuning()
	{
		for (String k : new String[]{"reminderDelayTicks", "flickZoneStartMs", "flickZoneEndMs", "clickLatencyMs", "tickVolume",
			"tockVolume"})
		{
			Item i = null;
			for (Item x : items())
			{
				if (x.key().equals(k))
				{
					i = x;
				}
			}
			assertEquals(k, "finetuning", i.section());
		}
	}

	@Test
	public void noItemsForUnbuiltFeatures() throws Exception
	{
		assertEquals("overheadIcons", byName("Overhead prayer icons").key());
		assertEquals("look", byName("Overhead prayer icons").section());
		List<String> bad = new ArrayList<>();
		for (Item i : items())
		{
			if (NOT_IN_THIS_RELEASE.contains(i.key()))
			{
				bad.add(i.key() + " is not in this release but has an item");
			}
			String text = (i.name() + " " + i.ci.description()).toLowerCase(Locale.ROOT);
			for (String w : new String[]{"overhead", "slosh", "liquid"})
			{
				if (text.contains(w) && !(w.equals("overhead") && i.key().equals("overheadIcons")))
				{
					bad.add(i.key() + " mentions '" + w + "', a feature not in this release");
				}
			}
		}
		for (ConfigSection cs : sections().values())
		{
			String n = cs.name().toLowerCase(Locale.ROOT);
			if (n.contains("overhead") || n.contains("advanced"))
			{
				bad.add("section " + cs.name() + " is for an unbuilt feature");
			}
		}
		// everything a later task was to build has shipped: nothing is left on the planned list
		assertTrue("planned-features.txt: " + WiringMatrixTest.planned(), WiringMatrixTest.planned().isEmpty());
		assertTrue(String.join("\n", bad), bad.isEmpty());
	}


	/** README: every name in bold is a real setting, section or preset, so the page cannot drift from the panel. */
	@Test
	public void readmeBoldNamesAreRealSettings() throws Exception
	{
		Set<String> names = new HashSet<>(Arrays.asList("inside", "(estimate)", "?", "Remind me here", "Show minimap", "Hide minimap", "Show world map orb"));
		for (Item i : items())
		{
			names.add(i.name());
		}
		for (ConfigSection cs : sections().values())
		{
			names.add(cs.name());
		}
		for (Preset p : Preset.values())
		{
			names.add(p.toString());
		}
		for (String c : SuperOrbsPlugin.CONFLICTS)
		{
			names.add(c);
		}
		String readme = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("README.md")),
			java.nio.charset.StandardCharsets.UTF_8);
		Matcher m = Pattern.compile("\\*\\*([^*]+)\\*\\*").matcher(readme);
		List<String> bad = new ArrayList<>();
		int n = 0;
		while (m.find())
		{
			n++;
			if (!names.contains(m.group(1)))
			{
				bad.add(m.group(1));
			}
		}
		assertTrue("README names no setting: " + bad, bad.isEmpty());
		assertTrue(n > 40);
	}

	// ---- the checks bite (planted layouts) ----

	@Test
	public void plantedDependentOutOfPlaceIsCaught() throws Exception
	{
		List<Item> all = items();
		// move "Flick line colour" to the end of its section: "Always show flick line" no longer follows its parent
		Item colour = null;
		for (Item i : all)
		{
			if (i.key().equals("flickLineColour"))
			{
				colour = i;
			}
		}
		all.remove(colour);
		int last = 0;
		for (int k = 0; k < all.size(); k++)
		{
			if (all.get(k).section().equals("prayer"))
			{
				last = k;
			}
		}
		all.add(last + 1, colour);
		List<String> bad = problemsWithDependents(all);
		assertTrue(bad.toString(), bad.stream().anyMatch(s -> s.startsWith("Flick line colour is not directly under")));
	}
}
