package com.superorbs;

import com.superorbs.layout.LayoutMath;
import com.superorbs.model.Orb;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.runelite.client.config.*;

final class BugReport
{
	static final String PLUGIN_NAME = "All-in-One Orbs";
	// Match build.gradle's plugin version.
	static final String PLUGIN_VERSION = "1.0.0";
	static final String COMMAND = "orbsreport";
	static final String MENU_OPTION = "Copy bug report";
	private static final Pattern INTERFACE_PLUGIN = Pattern.compile("\\b(?:orbs?|minimap|tabs?|interface)\\b");

	private BugReport()
	{
	}

	static boolean relevantPlugin(String name)
	{
		return INTERFACE_PLUGIN.matcher(name.toLowerCase(Locale.ROOT)).find();
	}

	/** Every setting RuneLite lists for our config, as saved (a new option is in the report by itself); no free text. */
	static Map<String, String> settings(SuperOrbsConfig c, ConfigManager manager)
	{
		Map<String, String> out = new TreeMap<>();
		for (ConfigItemDescriptor item : manager.getConfigDescriptor(c).getItems())
		{
			var key = item.key();
			try
			{
				out.put(key, value(key, c, manager));
			}
			catch (RuntimeException | LinkageError ex)
			{
				out.put(key, "[unavailable]");
			}
		}
		return out;
	}

	private static String value(String key, SuperOrbsConfig c, ConfigManager manager)
	{
		switch (key)
		{
		case "reminderRegions":
			return "[redacted]";
		case "order":
			// Parse the same way as the layout, so arbitrary text never enters the report.
			return LayoutMath.order(c.order(), EnumSet.allOf(Orb.class)).stream().map(Orb::name).collect(Collectors.joining(","));
		case "lowHpNotify":
			return String.valueOf(c.lowHpNotify().isEnabled());
		case "lowRunNotify":
			return String.valueOf(c.lowRunNotify().isEnabled());
		default:
			var saved = manager.getConfiguration(SuperOrbsConfig.GROUP, key);
			if (saved == null)
				return "[unset]";
			if (key.contains("olour") && saved.matches("-?\\d{1,10}"))
				return String.format(Locale.ROOT, "#%08X", (int) Long.parseLong(saved));
			return saved.matches("[\\w:-]{1,40}") ? saved : "[redacted]";
		}
	}

	/** Formats report data supplied by the caller, with no client, clipboard or logging dependencies. */
	static String build(List<String> details, Map<String, String> settings, List<String> recent)
	{
		var out = new StringBuilder(4096).append(PLUGIN_NAME).append(" bug report\n");
		for (String line : details)
			out.append(line).append('\n');
		out.append("Settings (" + SuperOrbsConfig.GROUP + ")\n");
		int index = 0;
		for (Map.Entry<String, String> entry : settings.entrySet())
		{
			if (index != 0)
				out.append(index % 4 == 0 ? "\n" : " | ");
			out.append(entry.getKey()).append('=').append(entry.getValue());
			index++;
		}
		out.append("\nRecent warnings and fallbacks (oldest first)\n");
		if (recent.isEmpty())
			out.append("None\n");
		for (int i = Math.max(0, recent.size() - History.CAPACITY); i < recent.size(); i++)
		{
			out.append("- ").append(recent.get(i)).append('\n');
		}
		return out.toString();
	}

	/**
	 * Stores plugin-authored labels only (two fallback lines also carry numbers: a click box size and the orb's own
	 * digits; no names, chat or paths). The hot path reuses the slots; a line repeated in a row is counted.
	 */
	static final class History
	{
		static final int CAPACITY = 20;
		private final String[] places = new String[CAPACITY];
		private final String[] reasons = new String[CAPACITY];
		/** Fable review m4: how many times in a row the line in this slot was added (1 = once). */
		private final int[] repeats = new int[CAPACITY];
		private int next;
		private int size;

		synchronized void add(String place, String reason)
		{
			int last = (next - 1 + CAPACITY) % CAPACITY;
			if (size > 0 && java.util.Objects.equals(places[last], place) && java.util.Objects.equals(reasons[last], reason))
			{
				// one error repeating every frame stays one line, so it cannot push the useful lines out
				repeats[last]++;
				return;
			}
			places[next] = place;
			reasons[next] = reason;
			repeats[next] = 1;
			next = (next + 1) % CAPACITY;
			size = Math.min(size + 1, CAPACITY);
		}

		synchronized List<String> snapshot()
		{
			List<String> lines = new ArrayList<>(size);
			for (int i = 0; i < size; i++)
			{
				int at = (next - size + i + CAPACITY) % CAPACITY;
				lines.add(places[at] + ": " + reasons[at] + (repeats[at] > 1 ? " (x" + repeats[at] + ")" : ""));
			}
			return lines;
		}

		synchronized void clear()
		{
			Arrays.fill(places, null);
			Arrays.fill(reasons, null);
			Arrays.fill(repeats, 0);
			next = 0;
			size = 0;
		}
	}
}
