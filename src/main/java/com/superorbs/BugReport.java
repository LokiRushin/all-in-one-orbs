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
	static Map<String, String> settings(SuperOrbsConfig c)
	{
		Map<String, String> out = new TreeMap<>();
		add(out, "preset", c::preset);
		add(out, "arrangement", c::arrangement);
		// Parse the same way as the layout, so arbitrary c text never enters the report.
		try
		{
			out.put("order", LayoutMath.order(c.order(), EnumSet.allOf(Orb.class)).stream().map(Orb::name).collect(Collectors.joining(",")));
		}
		catch (RuntimeException | LinkageError ex)
		{
			out.put("order", "[unavailable]");
		}
		add(out, "gap", c::gap);
		add(out, "scalePercent", c::scalePercent);
		add(out, "size_HP", c::size_HP);
		add(out, "size_PRAYER", c::size_PRAYER);
		add(out, "size_RUN", c::size_RUN);
		add(out, "size_SPEC", c::size_SPEC);
		add(out, "size_COMPASS", c::size_COMPASS);
		add(out, "size_WORLD_MAP", c::size_WORLD_MAP);
		add(out, "size_XP_ORB", c::size_XP_ORB);
		add(out, "prayerTextMode", c::prayerTextMode);
		add(out, "lowHpPercent", c::lowHpPercent);
		add(out, "lowPrayerAt", c::lowPrayerAt);
		add(out, "lowRunAt", c::lowRunAt);
		add(out, "reminderDelayTicks", c::reminderDelayTicks);
		out.put("reminderRegions", "[redacted]");
		add(out, "flickZoneStartMs", c::flickZoneStartMs);
		add(out, "flickZoneEndMs", c::flickZoneEndMs);
		add(out, "clickLatencyMs", c::clickLatencyMs);
		add(out, "tickVolume", c::tickVolume);
		add(out, "tockVolume", c::tockVolume);
		add(out, "groupOrbs", c::groupOrbs);
		add(out, "orbEnabled_HP", c::orbEnabled_HP);
		add(out, "orbEnabled_PRAYER", c::orbEnabled_PRAYER);
		add(out, "orbEnabled_RUN", c::orbEnabled_RUN);
		add(out, "orbEnabled_SPEC", c::orbEnabled_SPEC);
		add(out, "orbEnabled_COMPASS", c::orbEnabled_COMPASS);
		add(out, "orbEnabled_WORLD_MAP", c::orbEnabled_WORLD_MAP);
		add(out, "orbEnabled_XP_ORB", c::orbEnabled_XP_ORB);
		add(out, "noClickThrough", c::noClickThrough);
		add(out, "minimapToggleKey", c::minimapToggleKey);
		add(out, "minimapToggleMenu", c::minimapToggleMenu);
		add(out, "minimapToggleButton", c::minimapToggleButton);
		add(out, "hideWithSidePanel", c::hideWithSidePanel);
		add(out, "detachedMinimap", c::detachedMinimap);
		add(out, "dimWhenOff", c::dimWhenOff);
		add(out, "showNumber_HP", c::showNumber_HP);
		add(out, "showNumber_PRAYER", c::showNumber_PRAYER);
		add(out, "showNumber_RUN", c::showNumber_RUN);
		add(out, "showNumber_SPEC", c::showNumber_SPEC);
		add(out, "showPercent", c::showPercent);
		add(out, "look", c::look);
		for (OrbColours colours : OrbColours.values())
		{
			add(out, colours.ringToggleKey, () -> colours.ringEnabled.test(c));
			add(out, colours.ringColourKey, () -> colours.ringColour.apply(c));
			add(out, colours.innerToggleKey, () -> colours.innerEnabled.test(c));
			add(out, colours.innerColourKey, () -> colours.innerColour.apply(c));
		}
		add(out, "alwaysUseMyColours", c::alwaysUseMyColours);
		add(out, "resetColours", c::resetColours);
		add(out, "ringThickness", c::ringThickness);
		add(out, "rim", c::rim);
		add(out, "compassFace", c::compassFace);
		add(out, "compassWedges", c::compassWedges);
		add(out, "compassWedgesFollow", c::compassWedgesFollow);
		add(out, "compassWedgeGuides", c::compassWedgeGuides);
		add(out, "compassWedgeShade", c::compassWedgeShade);
		add(out, "compassAllLetters", c::compassAllLetters);
		add(out, "iconPlace", c::iconPlace);
		add(out, "numberLevelColours", c::numberLevelColours);
		add(out, "numberColourFull", c::numberColourFull);
		add(out, "numberColourLow", c::numberColourLow);
		add(out, "numberColourFade", c::numberColourFade);
		add(out, "reducedMotion", c::reducedMotion);
		add(out, "hpColourRamp", c::hpColourRamp);
		add(out, "poisonColour", c::poisonColour);
		add(out, "venomColour", c::venomColour);
		add(out, "diseaseColour", c::diseaseColour);
		add(out, "poisonHitLine", c::poisonHitLine);
		add(out, "hpRegenLine", c::hpRegenLine);
		add(out, "lowHpFlash", c::lowHpFlash);
		add(out, "lowHpRim", c::lowHpRim);
		add(out, "hpTooltip", c::hpTooltip);
		add(out, "drainLine", c::drainLine);
		add(out, "regenPotionLine", c::regenPotionLine);
		add(out, "prayerKeepColourWhenOn", c::prayerKeepColourWhenOn);
		add(out, "steadyFlickHighlight", c::steadyFlickHighlight);
		add(out, "flickLine", c::flickLine);
		add(out, "flickLineColour", c::flickLineColour);
		add(out, "flickLineAlways", c::flickLineAlways);
		add(out, "flickDot", c::flickDot);
		add(out, "doseGhost", c::doseGhost);
		add(out, "lowPrayerFlash", c::lowPrayerFlash);
		add(out, "lowPrayerPulse", c::lowPrayerPulse);
		add(out, "lowPrayerRim", c::lowPrayerRim);
		add(out, "lowHpNotify", c::lowHpNotify);
		add(out, "lowRunNotify", c::lowRunNotify);
		add(out, "prayerDosePreview", c::prayerDosePreview);
		add(out, "lowPrayerNotify", c::lowPrayerNotify);
		add(out, "quickPrayerReminder", c::quickPrayerReminder);
		add(out, "reminderTint", c::reminderTint);
		add(out, "regenPotionReminder", c::regenPotionReminder);
		add(out, "regenPotionBanner", c::regenPotionBanner);
		add(out, "prayerTooltip", c::prayerTooltip);
		add(out, "quickPrayerPreview", c::quickPrayerPreview);
		add(out, "flickTrainer", c::flickTrainer);
		add(out, "metronomeTick", c::metronomeTick);
		add(out, "metronomeTock", c::metronomeTock);
		add(out, "prayerBar", c::prayerBar);
		add(out, "staminaLine", c::staminaLine);
		add(out, "runRingMode", c::runRingMode);
		add(out, "lowRunFlash", c::lowRunFlash);
		add(out, "lowRunRim", c::lowRunRim);
		add(out, "runTooltip", c::runTooltip);
		add(out, "specNotch", c::specNotch);
		add(out, "specDimBelowCost", c::specDimBelowCost);
		add(out, "armedHalo", c::armedHalo);
		add(out, "specRegenLine", c::specRegenLine);
		add(out, "specSoulStacks", c::specSoulStacks);
		add(out, "specRondache", c::specRondache);
		add(out, "hideSpecWithoutSpecial", c::hideSpecWithoutSpecial);
		add(out, "specTooltip", c::specTooltip);
		add(out, "hideMinimap", c::hideMinimap);
		add(out, "hideXpOrb", c::hideXpOrb);
		add(out, "hideWorldMap", c::hideWorldMap);
		add(out, "hideStore", c::hideStore);
		add(out, "hideActivityAdviser", c::hideActivityAdviser);
		add(out, "hideWiki", c::hideWiki);
		add(out, "hideCompass", c::hideCompass);
		add(out, "hideLogoutX", c::hideLogoutX);
		return out;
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
