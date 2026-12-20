package com.superorbs;

import com.superorbs.data.OrbColours;
import com.superorbs.layout.LayoutMath;
import com.superorbs.model.Orb;
import java.awt.Color;
import java.util.*;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.runelite.client.config.Keybind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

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

	/** Read the public settings on our own config interface, including settings still at their defaults. */
	static Map<String, String> settings(SuperOrbsConfig config)
	{
		Map<String, String> settings = new TreeMap<>();
		add(settings, "preset", config::preset);
		add(settings, "arrangement", config::arrangement);
		// Parse the same way as the layout, so arbitrary c text never enters the report.
		try
		{
			settings.put("order", LayoutMath.order(config.order(), EnumSet.allOf(Orb.class)).stream()
				.map(Orb::name).collect(Collectors.joining(",")));
		}
		catch (RuntimeException | LinkageError ex)
		{
			settings.put("order", "[unavailable]");
		}
		add(settings, "gap", config::gap);
		add(settings, "scalePercent", config::scalePercent);
		add(settings, "size_HP", config::size_HP);
		add(settings, "size_PRAYER", config::size_PRAYER);
		add(settings, "size_RUN", config::size_RUN);
		add(settings, "size_SPEC", config::size_SPEC);
		add(settings, "size_COMPASS", config::size_COMPASS);
		add(settings, "size_WORLD_MAP", config::size_WORLD_MAP);
		add(settings, "size_XP_ORB", config::size_XP_ORB);
		add(settings, "prayerTextMode", config::prayerTextMode);
		add(settings, "lowHpPercent", config::lowHpPercent);
		add(settings, "lowPrayerAt", config::lowPrayerAt);
		add(settings, "lowRunAt", config::lowRunAt);
		add(settings, "reminderDelayTicks", config::reminderDelayTicks);
		settings.put("reminderRegions", "[redacted]");
		add(settings, "flickZoneStartMs", config::flickZoneStartMs);
		add(settings, "flickZoneEndMs", config::flickZoneEndMs);
		add(settings, "clickLatencyMs", config::clickLatencyMs);
		add(settings, "tickVolume", config::tickVolume);
		add(settings, "tockVolume", config::tockVolume);
		add(settings, "groupOrbs", config::groupOrbs);
		add(settings, "orbEnabled_HP", config::orbEnabled_HP);
		add(settings, "orbEnabled_PRAYER", config::orbEnabled_PRAYER);
		add(settings, "orbEnabled_RUN", config::orbEnabled_RUN);
		add(settings, "orbEnabled_SPEC", config::orbEnabled_SPEC);
		add(settings, "orbEnabled_COMPASS", config::orbEnabled_COMPASS);
		add(settings, "orbEnabled_WORLD_MAP", config::orbEnabled_WORLD_MAP);
		add(settings, "orbEnabled_XP_ORB", config::orbEnabled_XP_ORB);
		add(settings, "noClickThrough", config::noClickThrough);
		add(settings, "minimapToggleKey", config::minimapToggleKey);
		add(settings, "minimapToggleMenu", config::minimapToggleMenu);
		add(settings, "minimapToggleButton", config::minimapToggleButton);
		add(settings, "hideWithSidePanel", config::hideWithSidePanel);
		add(settings, "detachedMinimap", config::detachedMinimap);
		add(settings, "dimWhenOff", config::dimWhenOff);
		add(settings, "showNumber_HP", config::showNumber_HP);
		add(settings, "showNumber_PRAYER", config::showNumber_PRAYER);
		add(settings, "showNumber_RUN", config::showNumber_RUN);
		add(settings, "showNumber_SPEC", config::showNumber_SPEC);
		add(settings, "showPercent", config::showPercent);
		add(settings, "look", config::look);
		for (OrbColours colours : OrbColours.values())
		{
			add(settings, colours.ringToggleKey, () -> colours.ringEnabled.test(config));
			add(settings, colours.ringColourKey, () -> colours.ringColour.apply(config));
			add(settings, colours.innerToggleKey, () -> colours.innerEnabled.test(config));
			add(settings, colours.innerColourKey, () -> colours.innerColour.apply(config));
		}
		add(settings, "alwaysUseMyColours", config::alwaysUseMyColours);
		add(settings, "resetColours", config::resetColours);
		add(settings, "ringThickness", config::ringThickness);
		add(settings, "rim", config::rim);
		add(settings, "compassFace", config::compassFace);
		add(settings, "compassWedges", config::compassWedges);
		add(settings, "compassWedgesFollow", config::compassWedgesFollow);
		add(settings, "compassWedgeGuides", config::compassWedgeGuides);
		add(settings, "compassWedgeShade", config::compassWedgeShade);
		add(settings, "compassAllLetters", config::compassAllLetters);
		add(settings, "iconPlace", config::iconPlace);
		add(settings, "numberLevelColours", config::numberLevelColours);
		add(settings, "numberColourFull", config::numberColourFull);
		add(settings, "numberColourLow", config::numberColourLow);
		add(settings, "numberColourFade", config::numberColourFade);
		add(settings, "reducedMotion", config::reducedMotion);
		add(settings, "hpColourRamp", config::hpColourRamp);
		add(settings, "poisonColour", config::poisonColour);
		add(settings, "venomColour", config::venomColour);
		add(settings, "diseaseColour", config::diseaseColour);
		add(settings, "poisonHitLine", config::poisonHitLine);
		add(settings, "hpRegenLine", config::hpRegenLine);
		add(settings, "lowHpFlash", config::lowHpFlash);
		add(settings, "lowHpRim", config::lowHpRim);
		add(settings, "hpTooltip", config::hpTooltip);
		add(settings, "drainLine", config::drainLine);
		add(settings, "regenPotionLine", config::regenPotionLine);
		add(settings, "steadyFlickHighlight", config::steadyFlickHighlight);
		add(settings, "flickLine", config::flickLine);
		add(settings, "flickLineColour", config::flickLineColour);
		add(settings, "flickLineAlways", config::flickLineAlways);
		add(settings, "flickDot", config::flickDot);
		add(settings, "doseGhost", config::doseGhost);
		add(settings, "lowPrayerFlash", config::lowPrayerFlash);
		add(settings, "lowPrayerRim", config::lowPrayerRim);
		add(settings, "lowPrayerNotify", config::lowPrayerNotify);
		add(settings, "quickPrayerReminder", config::quickPrayerReminder);
		add(settings, "reminderTint", config::reminderTint);
		add(settings, "regenPotionReminder", config::regenPotionReminder);
		add(settings, "regenPotionBanner", config::regenPotionBanner);
		add(settings, "prayerTooltip", config::prayerTooltip);
		add(settings, "quickPrayerPreview", config::quickPrayerPreview);
		add(settings, "flickTrainer", config::flickTrainer);
		add(settings, "metronomeTick", config::metronomeTick);
		add(settings, "metronomeTock", config::metronomeTock);
		add(settings, "prayerBar", config::prayerBar);
		add(settings, "staminaLine", config::staminaLine);
		add(settings, "runRingMode", config::runRingMode);
		add(settings, "lowRunFlash", config::lowRunFlash);
		add(settings, "lowRunRim", config::lowRunRim);
		add(settings, "runTooltip", config::runTooltip);
		add(settings, "specNotch", config::specNotch);
		add(settings, "specDimBelowCost", config::specDimBelowCost);
		add(settings, "armedHalo", config::armedHalo);
		add(settings, "specRegenLine", config::specRegenLine);
		add(settings, "specSoulStacks", config::specSoulStacks);
		add(settings, "specRondache", config::specRondache);
		add(settings, "hideSpecWithoutSpecial", config::hideSpecWithoutSpecial);
		add(settings, "specTooltip", config::specTooltip);
		add(settings, "hideMinimap", config::hideMinimap);
		add(settings, "hideXpOrb", config::hideXpOrb);
		add(settings, "hideWorldMap", config::hideWorldMap);
		add(settings, "hideStore", config::hideStore);
		add(settings, "hideActivityAdviser", config::hideActivityAdviser);
		add(settings, "hideWiki", config::hideWiki);
		add(settings, "hideCompass", config::hideCompass);
		add(settings, "hideLogoutX", config::hideLogoutX);
		return settings;
	}

	private static void add(Map<String, String> settings, String key, Supplier<?> read)
	{
		try
		{
			settings.put(key, settingValue(read.get()));
		}
		catch (RuntimeException | LinkageError ex)
		{
			settings.put(key, "[unavailable]");
		}
	}

	private static String settingValue(Object value)
	{
		if (value instanceof net.runelite.client.config.Notification)
			return String.valueOf(((net.runelite.client.config.Notification) value).isEnabled());
		if (value instanceof Color)
			return String.format(Locale.ROOT, "#%08X", ((Color) value).getRGB());
		if (value instanceof Keybind || value instanceof Boolean || value instanceof Integer)
			return value.toString();
		if (value instanceof Enum<?>)
			return ((Enum<?>) value).name();
		return value == null ? "[unset]" : "[redacted]";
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
