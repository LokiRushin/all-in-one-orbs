package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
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
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;
import org.junit.Test;

/**
 * Spec section 11: every setting and section explains itself in its hover tooltip, in at most two short sentences,
 * with a default and range that match the code, and a "Needs '...'" note for every dependent setting.
 */
public class ConfigDescriptionsTest
{
	private static final int MAX_CHARS = 140;
	private static final int MAX_SENTENCES = 2;
	private static final SuperOrbsConfig CONFIG = new SuperOrbsConfig()
	{
	};
	private static final Set<String> EXTRA_QUOTES = new HashSet<>(Arrays.asList("Remind me here", "Stop reminding here"));
	private static final String[] BANNED = {"runemod", "not built", " yet", "widget", "overlay", "varbit", "native",
		"hairline", "color", "center", "gray", "setforcedposition"};

	/** child setting name -> what its tooltip must contain (exact text). */
	private static final Map<String, String[]> NEEDS = new LinkedHashMap<>();

	static
	{
		for (String c : new String[]{"Arrangement", "Order"})
		{
			NEEDS.put(c, new String[]{"Needs 'Move orbs as a group'"});
		}
		NEEDS.put("Gap", new String[]{"grouped orbs"});
		for (String c : new String[]{"Full colour", "Low colour", "Smooth fade"})
		{
			NEEDS.put(c, new String[]{"Needs 'Number colours by level'"});
		}
		NEEDS.put("Flick line colour", new String[]{"Needs 'Flick line'"});
		NEEDS.put("Always show flick line", new String[]{"Needs 'Flick line'"});
		NEEDS.put("Low hitpoints at", new String[]{"Used by 'Low hitpoints flash'"});
		NEEDS.put("Low prayer at", new String[]{"Used by 'Low prayer flash' and 'Low prayer notification'"});
		NEEDS.put("Low run at", new String[]{"Used by 'Low run flash'"});
		for (String c : new String[]{"Quick-prayers-off reminder delay", "Reminder regions", "Quick-prayers-off screen tint"})
		{
			NEEDS.put(c, new String[]{"Needs 'Quick-prayers-off reminder'"});
		}
		for (String c : new String[]{"Flick trainer zone start", "Flick trainer zone end", "Flick trainer click latency"})
		{
			NEEDS.put(c, new String[]{"Needs 'Flick trainer'"});
		}
		NEEDS.put("Metronome tick volume", new String[]{"Needs 'Metronome tick'"});
		NEEDS.put("Metronome tock volume", new String[]{"Needs 'Metronome tock'"});
	}

	private static List<Method> itemMethods()
	{
		List<Method> out = new ArrayList<>();
		for (Method m : SuperOrbsConfig.class.getDeclaredMethods())
		{
			if (m.getAnnotation(ConfigItem.class) != null)
			{
				out.add(m);
			}
		}
		return out;
	}

	private static Set<String> itemNames()
	{
		Set<String> s = new HashSet<>();
		for (Method m : itemMethods())
		{
			s.add(m.getAnnotation(ConfigItem.class).name());
		}
		return s;
	}

	private static Method byName(String name)
	{
		for (Method m : itemMethods())
		{
			if (m.getAnnotation(ConfigItem.class).name().equals(name))
			{
				return m;
			}
		}
		throw new AssertionError("no item named " + name);
	}

	private static List<ConfigSection> sections() throws Exception
	{
		List<ConfigSection> out = new ArrayList<>();
		for (Field f : SuperOrbsConfig.class.getDeclaredFields())
		{
			ConfigSection cs = f.getAnnotation(ConfigSection.class);
			if (cs != null)
			{
				out.add(cs);
			}
		}
		return out;
	}

	private static String flat(String d)
	{
		return d.replace("<br>", " ");
	}

	private static int sentences(String d)
	{
		Matcher m = Pattern.compile("[.!?](?=\\s|$)").matcher(flat(d).trim());
		int n = 0;
		while (m.find())
		{
			n++;
		}
		return n;
	}

	private static List<String> shapeProblems(String name, String d)
	{
		List<String> p = new ArrayList<>();
		if (d == null || d.trim().isEmpty())
		{
			p.add("blank");
			return p;
		}
		if (d.trim().length() < 25)
		{
			p.add("shorter than 25 characters");
		}
		if (d.equals(name))
		{
			p.add("same as the name");
		}
		if (!d.trim().endsWith("."))
		{
			p.add("does not end with a full stop");
		}
		if (flat(d).length() > MAX_CHARS)
		{
			p.add("longer than " + MAX_CHARS + " characters (" + flat(d).length() + ")");
		}
		if (sentences(d) > MAX_SENTENCES)
		{
			p.add("more than " + MAX_SENTENCES + " sentences (" + sentences(d) + ")");
		}
		String low = d.toLowerCase(Locale.ROOT);
		for (String b : BANNED)
		{
			if (low.contains(b))
			{
				p.add("banned word '" + b.trim() + "'");
			}
		}
		for (Method m : itemMethods())
		{
			String k = m.getAnnotation(ConfigItem.class).keyName();
			if (k.matches(".*[A-Z_].*") && d.contains(k))
			{
				p.add("internal key name " + k);
			}
		}
		return p;
	}

	private static String colourWord(Color c)
	{
		int rgb = c.getRGB() & 0xFFFFFF;
		return rgb == 0xFFFFFF ? "white" : rgb == 0x00FF00 ? "green" : rgb == 0xFF0000 ? "red" : null;
	}

	/** Everything wrong with one item's tooltip text; empty = fine. */
	private static List<String> problems(Method m, String d) throws Exception
	{
		ConfigItem ci = m.getAnnotation(ConfigItem.class);
		List<String> p = shapeProblems(ci.name(), d);
		if (d == null)
		{
			return p;
		}
		String low = d.toLowerCase(Locale.ROOT);
		Object def = m.invoke(CONFIG);
		Class<?> t = m.getReturnType();
		if (!ci.hidden())
		{
			if (t == boolean.class)
			{
				Matcher mm = Pattern.compile("(?i)\\bdefault(?: is)? (on|off)\\b|\\b(on|off) \\(default\\)|\\b(on|off) by default").matcher(d);
				String want = ((Boolean) def) ? "on" : "off";
				boolean seen = false;
				while (mm.find())
				{
					seen = true;
					String g = mm.group(1) != null ? mm.group(1) : mm.group(2) != null ? mm.group(2) : mm.group(3);
					String got = g.toLowerCase(Locale.ROOT);
					if (!got.equals(want))
					{
						p.add("says default " + got + " but the default is " + want);
					}
				}
				if (!seen)
				{
					p.add("does not state its default (" + want + ")");
				}
			}
			else if (t == int.class)
			{
				Range r = m.getAnnotation(Range.class);
				Set<String> ok = new HashSet<>();
				ok.add(String.valueOf(def));
				if (r != null)
				{
					ok.add(String.valueOf(r.min()));
					ok.add(String.valueOf(r.max()));
				}
				if (!Pattern.compile("(?i)default(?: is)? " + def + "(?![\\d.])").matcher(d).find())
				{
					p.add("does not say 'default " + def + "'");
				}
				if (r != null && !Pattern.compile("(?<![\\d.])" + r.min() + "\\s*(?:to|-)\\s*" + r.max() + "(?![\\d])").matcher(d).find())
				{
					p.add("does not give the range as '" + r.min() + " to " + r.max() + "'");
				}
				Matcher nm = Pattern.compile("\\d+(?:\\.\\d+)?").matcher(d);
				while (nm.find())
				{
					if (!nm.group().contains(".") && !ok.contains(nm.group()))
					{
						p.add("number " + nm.group() + " is not the default or a range end " + ok);
					}
				}
				Units u = m.getAnnotation(Units.class);
				if (u != null)
				{
					String unit = u.value();
					boolean has = Units.PERCENT.equals(unit) ? low.contains("%") || low.contains("percent")
						: Units.MILLISECONDS.equals(unit) ? low.contains(" ms") || low.contains("millisecond")
						: Units.PIXELS.equals(unit) ? low.contains("pixel")
						: Units.TICKS.equals(unit) ? low.contains("tick") : true;
					if (!has)
					{
						p.add("does not name its unit " + unit.trim());
					}
				}
			}
			else if (t == Color.class)
			{
				String w = colourWord((Color) def);
				String hex = String.format("#%06x", ((Color) def).getRGB() & 0xFFFFFF);
				if (!low.contains("default") || !((w != null && low.contains(w)) || low.contains(hex)))
				{
					p.add("does not state its default colour " + w);
				}
			}
			else if (t == String.class)
			{
				if (!d.contains(String.valueOf(def)))
				{
					p.add("does not show its default " + def);
				}
			}
			else if (t.isEnum())
			{
				String dn = Pattern.quote(def.toString().toLowerCase(Locale.ROOT));
				if (!Pattern.compile("\\b" + dn + "\\b\\s*\\(default\\)|default(?: is)?:? " + dn + "\\b").matcher(low).find())
				{
					p.add("does not say '" + def + " (default)'");
				}
			}
		}
		String[] needs = NEEDS.get(ci.name());
		if (needs != null)
		{
			for (String n : needs)
			{
				if (!d.contains(n))
				{
					p.add("must contain: " + n);
				}
			}
		}
		Set<String> names = itemNames();
		Matcher q = Pattern.compile("(?<![A-Za-z])'([^']+)'(?![A-Za-z])").matcher(d);
		while (q.find())
		{
			if (!names.contains(q.group(1)) && !EXTRA_QUOTES.contains(q.group(1)))
			{
				p.add("quotes a setting that does not exist: '" + q.group(1) + "'");
			}
		}
		return p;
	}

	@Test
	public void everyItemExplainsItselfAndMatchesTheCode() throws Exception
	{
		List<String> bad = new ArrayList<>();
		for (Method m : itemMethods())
		{
			ConfigItem ci = m.getAnnotation(ConfigItem.class);
			for (String s : problems(m, ci.description()))
			{
				bad.add(ci.name() + ": " + s + "  [" + ci.description() + "]");
			}
		}
		assertTrue(bad.size() + " problems:\n" + String.join("\n", bad), bad.isEmpty());
	}

	@Test
	public void everyFeatureHasAnItemAndNothingIsMissing()
	{
		Set<String> keys = new HashSet<>();
		for (Method m : itemMethods())
		{
			keys.add(m.getAnnotation(ConfigItem.class).keyName());
		}
		for (Feature f : Feature.values())
		{
			assertTrue("no item for feature " + f.key(), keys.contains(f.key()));
		}
		assertFalse(keys.contains("sidebarButton"));
		assertTrue(keys.contains("overheadIcons"));
		assertEquals(173, itemMethods().size());      // + Hide orbs when idle and its delay, Restore preview, Run orb text, Opacity, four bar directions, Number size and place
	}

	@Test
	public void everySectionHasADescription() throws Exception
	{
		List<ConfigSection> sections = sections();
		assertEquals(11, sections.size());
		List<String> bad = new ArrayList<>();
		for (ConfigSection cs : sections)
		{
			for (String s : shapeProblems(cs.name(), cs.description()))
			{
				bad.add(cs.name() + ": " + s);
			}
		}
		assertTrue(String.join("\n", bad), bad.isEmpty());
	}

	@Test
	public void dependentItemsAreAllCovered()
	{
		for (String n : NEEDS.keySet())
		{
			byName(n);
		}
		assertFalse(NEEDS.isEmpty());
	}

	// The review's planted bad tooltips: every one must be caught.

	private void caught(String itemName, String badText, String expectedPart) throws Exception
	{
		List<String> p = problems(byName(itemName), badText);
		boolean hit = false;
		for (String s : p)
		{
			hit |= s.contains(expectedPart);
		}
		assertTrue(itemName + " planted '" + badText + "' gave " + p, hit);
	}

	@Test
	public void plantedWrongDefaultIsCaught() throws Exception
	{
		caught("Show hitpoints orb", "Shows the hitpoints orb and a little more text here. Default is off.", "default off");
	}

	@Test
	public void plantedWrongRangeAndDefaultAreCaught() throws Exception
	{
		String staleGap = "Space between orbs, 0 to 500 pixels. Default is 80. Used for grouped orbs and when individual Square or Rounded Square orbs settle.";
		caught("Gap", staleGap, "500");
		caught("Gap", staleGap, "80");
	}

	@Test
	public void plantedMissingNeedsIsCaught() throws Exception
	{
		caught("Flick line colour", "The colour of the flick line, white by default (default white).", "must contain");
	}

	@Test
	public void plantedInternalWordsAreCaught() throws Exception
	{
		caught("Always show flick line", "Calls setForcedPosition on a varbit using Color and center and gray (default off). Needs 'Flick line' on.", "banned word");
		caught("Show hitpoints orb", "Shows hpColourRamp (default on).", "internal key name");
	}

	@Test
	public void plantedLongTooltipIsCaught() throws Exception
	{
		StringBuilder sb = new StringBuilder("How loud the metronome tick is, 0 to 100 % (default 50 %). Needs 'Metronome tick' on.");
		for (int i = 0; i < 40; i++)
		{
			sb.append(" More.");
		}
		caught("Metronome tick volume", sb.toString(), "longer than");
		caught("Metronome tick volume", sb.toString(), "sentences");
	}

	@Test
	public void plantedUnknownSettingIsCaught() throws Exception
	{
		caught("Low hitpoints optional pulse", "Makes a red rim glow while low (default on). Needs 'A setting that does not exist' on.", "does not exist");
	}

	private void staleCaught(String itemName, String from, String to) throws Exception
	{
		Method m = byName(itemName);
		String real = m.getAnnotation(ConfigItem.class).description();
		assertTrue(itemName + " text lacks '" + from + "': " + real, real.contains(from));
		assertTrue(itemName + " real text must pass", problems(m, real).isEmpty());
		assertFalse(itemName + " with '" + to + "' should fail", problems(m, real.replace(from, to)).isEmpty());
	}

	/** The reviewer's nine flipped defaults: the code default changes, the text stays; here the text is made stale instead. */
	@Test
	public void staleDefaultsAreCaughtForEveryType() throws Exception
	{
		staleCaught("Arrangement", "Row (default)", "Column (default)");
		staleCaught("Prayer time line", "Points (default)", "Time left (default)");
		staleCaught("Preset", "Minimal (default)", "PvM (default)");
		staleCaught("Metronome tock volume", "(default 0%)", "(default 100%)");
		staleCaught("Flick line colour", "(default white)", "(default cyan)");
		staleCaught("Low run at", "(default 15%)", "(default 20%)");
		staleCaught("Flick trainer zone end", "(default 500 ms)", "(default 600 ms)");
		staleCaught("Low hitpoints flash", "(default on)", "(default off)");
		staleCaught("Gap", "0 to 100 pixels at normal scale (default 8)", "8 to 100 pixels at normal scale (default 0)");
		staleCaught("UI scale", "60 to 200% (default 100%", "100 to 200% (default 60%");
	}
}
