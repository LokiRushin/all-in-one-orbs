package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.client.config.ConfigItem;
import org.junit.Test;

/**
 * Task 12 Step 0: the spec's table "Every feature has its own toggle" (section 11) and the {@link Feature} registry
 * hold exactly the same tick boxes with the same preset letters, one row per box. The table is read from the spec file
 * itself, so editing one without the other fails here. Every other backticked key in the table is a value item.
 */
public class FeatureTest
{
	static final Path SPEC = Paths.get("docs", "2026-12-05-super-orbs-design.md");

	static final class Table
	{
		/** box key -> "MPE" letters (x = on, - = off). */
		final Map<String, String> boxes = new LinkedHashMap<>();
		final Set<String> values = new LinkedHashSet<>();
		final List<String> problems = new ArrayList<>();
		int rows;
	}

	static Set<String> configKeys()
	{
		Set<String> s = new LinkedHashSet<>();
		for (Method m : SuperOrbsConfig.class.getDeclaredMethods())
		{
			ConfigItem ci = m.getAnnotation(ConfigItem.class);
			if (ci != null)
			{
				s.add(ci.keyName());
			}
		}
		return s;
	}

	static Map<String, Feature> features()
	{
		Map<String, Feature> m = new LinkedHashMap<>();
		for (Feature f : Feature.values())
		{
			m.put(f.key(), f);
		}
		return m;
	}

	static String letters(Feature f)
	{
		StringBuilder b = new StringBuilder();
		for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			b.append(f.defaultIn(p) ? 'x' : '-');
		}
		return b.toString();
	}

	static Table readTable(List<String> lines)
	{
		Table t = new Table();
		Map<String, Feature> features = features();
		boolean in = false;
		Pattern key = Pattern.compile("`([A-Za-z_]+)`");
		for (String l : lines)
		{
			if (l.startsWith("### Every feature has its own toggle"))
			{
				in = true;
				continue;
			}
			if (in && l.startsWith("#"))
			{
				break;
			}
			if (!in || !l.startsWith("|") || l.startsWith("|---") || l.startsWith("| Section"))
			{
				continue;
			}
			t.rows++;
			String[] cells = l.split("\\|", -1);
			String mpe = "";
			for (int i = 3; i <= 5; i++)
			{
				mpe += "x".equals(cells[i].trim()) ? "x" : "-";
			}
			List<String> rowBoxes = new ArrayList<>();
			Matcher km = key.matcher(cells[2]);
			while (km.find())
			{
				if (features.containsKey(km.group(1)))
				{
					rowBoxes.add(km.group(1));
				}
				else
				{
					t.values.add(km.group(1));
				}
			}
			if (rowBoxes.size() > 1)
			{
				t.problems.add("one row per box: " + l);
			}
			for (String k : rowBoxes)
			{
				if (t.boxes.put(k, mpe) != null)
				{
					t.problems.add(k + " is in the table twice");
				}
			}
			if (rowBoxes.isEmpty() && !"---".equals(mpe))
			{
				t.problems.add("a value row has preset letters: " + l);
			}
		}
		return t;
	}

	static Table specTable() throws Exception
	{
		return readTable(Files.readAllLines(SPEC, StandardCharsets.UTF_8));
	}

	@Test
	public void everySpecRowHasAConfigItem() throws Exception
	{
		Table t = specTable();
		Set<String> items = configKeys();
		List<String> bad = new ArrayList<>(t.problems);
		for (String k : t.values)
		{
			if (!items.contains(k))
			{
				bad.add("spec key " + k + " has no config item (not in this release? take it out of the table)");
			}
		}
		for (Feature f : Feature.values())
		{
			String row = t.boxes.get(f.key());
			if (row == null)
			{
				bad.add("Feature " + f.key() + " has no row in the spec table");
			}
			else if (!row.equals(letters(f)))
			{
				bad.add(f.key() + ": spec says " + row + ", Feature says " + letters(f));
			}
			if (!items.contains(f.key()))
			{
				bad.add("Feature " + f.key() + " has no config item");
			}
		}
		assertTrue(String.join("\n", bad), bad.isEmpty());
		assertEquals("boxes counted one by one", Feature.values().length, t.boxes.size());
		assertEquals("one row per box plus the prayer time, run ring and run text choices", Feature.values().length + 3, t.rows);
	}

	@Test
	public void plantedTableErrorsAreCaught() throws Exception
	{
		List<String> lines = new ArrayList<>(Files.readAllLines(SPEC, StandardCharsets.UTF_8));
		List<String> missing = new ArrayList<>(lines);
		missing.removeIf(l -> l.contains("`armedHalo`"));
		assertFalse(readTable(missing).boxes.containsKey("armedHalo"));
		List<String> wrong = new ArrayList<>();
		for (String l : lines)
		{
			wrong.add(l.contains("`flickDot`") ? l.replace("| | x | x |", "| x | x | x |") : l);
		}
		assertEquals("xxx", readTable(wrong).boxes.get("flickDot"));
		assertEquals("-xx", specTable().boxes.get("flickDot"));
		List<String> unbuilt = new ArrayList<>(lines);
		unbuilt.add(unbuilt.indexOf("| Section | Toggle (key) | M | P | E |") + 2, "| Look | Slosh `slosh` | x | x | x |");
		assertTrue(readTable(unbuilt).values.contains("slosh"));
		assertFalse(configKeys().contains("slosh"));
	}
}
