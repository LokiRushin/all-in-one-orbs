package com.superorbs;

import com.superorbs.layout.Arrangement;
import com.superorbs.model.PrayerTextMode;
import com.superorbs.model.RunRingMode;
import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Keybind;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

/**
 * Preset tick boxes are listed in {@link Feature}, with defaults matching Minimal. The colour choices,
 * arrangement, thresholds and volumes are independent of presets. Panel (spec 11, Task 12): four everyday items
 * on top, collapsed sections, rarely touched numbers in Fine tuning (last). Key names never change (saved values).
 */
@ConfigGroup(SuperOrbsConfig.GROUP)
public interface SuperOrbsConfig extends Config
{
	String GROUP = "superorbs";

	@ConfigItem(keyName = "debugFrameTiming", name = "Debug frame timing", description = "Log layout cost every 600 frames.", hidden = true)
	default boolean debugFrameTiming()
	{
		return false;
	}

	@ConfigSection(name = "Layout", description = "Which orbs show and how they sit: grouping, order, spacing, click behaviour, minimap toggle, side panel and detached minimap.", position = 10, closedByDefault = true)
	String layoutSection = "layout";

	@ConfigSection(name = "Look", description = "Orb shape, outlines, icons, number colours, dimming, extra text, motion and the overhead prayer icons.", position = 20, closedByDefault = true)
	String lookSection = "look";

	@ConfigSection(name = "Compass", description = "Click a wedge of the compass to face that way, the wedge lines and shade, and all four letters.", position = 25, closedByDefault = true)
	String compassSection = "compass";

	@ConfigSection(name = "Hitpoints", description = "Features of the hitpoints orb: colours, status lines, warnings and hover box.", position = 30, closedByDefault = true)
	String hitpointsSection = "hitpoints";

	@ConfigSection(name = "Prayer", description = "Features of the prayer orb: rings, flick helpers, time line, low warning, hover box, flick trainer and prayer bar.", position = 40, closedByDefault = true)
	String prayerSection = "prayer";

	@ConfigSection(name = "Run", description = "Stamina timer, low run energy warnings and the run hover tooltip.", position = 50, closedByDefault = true)
	String runSection = "run";

	@ConfigSection(name = "Special attack", description = "Features of the special attack orb: cost notch, dimming, halo, regeneration line, soul stacks, rondache charges and hover box.", position = 60, closedByDefault = true)
	String specialSection = "special";

	@ConfigSection(name = "Colours", description = "Choose ring and inner colours for each orb. Game colours are used until you turn on a custom colour.", position = 70, closedByDefault = true)
	String coloursSection = "colours";

	@ConfigSection(name = "Alerts & sounds", description = "Things that call for your attention: the low prayer notification, the prayer reminders and the metronome.", position = 80, closedByDefault = true)
	String alertsSection = "alerts";

	@ConfigSection(name = "Hide game parts", description = "Tick boxes that hide parts of the game's own interface.", position = 90, closedByDefault = true)
	String hideSection = "hide";

	@ConfigSection(name = "Fine tuning", description = "Numbers few people change: the reminder delay, the flick trainer's timing and the metronome volumes.", position = 100, closedByDefault = true)
	String fineTuningSection = "finetuning";

	@ConfigItem(keyName = "preset", name = "Preset", description = "Applies the Minimal (default), PvM or Everything feature tick boxes; your layout stays. Editing one in this panel switches to Custom.", position = 0)
	default Preset preset()
	{
		return Preset.MINIMAL;
	}

	@ConfigItem(
		keyName = "arrangement",
		name = "Arrangement",
		description = "Row (default), column, 2×2 grid or arc in resizable mode.<br>Needs 'Move orbs as a group' on.",
		position = 2
	)
	default Arrangement arrangement()
	{
		return Arrangement.ROW;
	}

	@ConfigItem(
		keyName = "order",
		name = "Order",
		description = "Comma-separated order (default HP,PRAYER,RUN,SPEC) with COMPASS, WORLD_MAP and XP_ORB.<br>Needs 'Move orbs as a group' in resizable mode.",
		position = 1,
		section = layoutSection
	)
	default String order()
	{
		return "HP,PRAYER,RUN,SPEC";
	}

	@ConfigItem(
		keyName = "gap",
		name = "Gap",
		description = "Space between single or grouped orbs, 0 to 100 pixels at normal scale (default 8). Set 0 for touching single orbs.",
		position = 9,
		section = layoutSection
	)
	@Units(Units.PIXELS)
	@Range(min = 0, max = 100)
	default int gap()
	{
		return 8;
	}

	@ConfigItem(
		keyName = "scalePercent",
		name = "UI scale",
		description = "Changes orb size from 60 to 200% (default 100%). The whole face of a status orb clicks.",
		position = 1
	)
	@Units(Units.PERCENT)
	@Range(min = 60, max = 200)
	default int scalePercent()
	{
		return 100;
	}

	@ConfigItem(
		keyName = "prayerTextMode",
		name = "Prayer time line",
		description = "Points (default), or add a Time left, Auto or Ticks line. Time only shows the countdown on the orb and points on hover.",
		position = 7,
		section = prayerSection
	)
	default PrayerTextMode prayerTextMode()
	{
		return PrayerTextMode.POINTS;
	}

	@ConfigItem(
		keyName = "lowHpPercent",
		name = "Low hitpoints at",
		description = "Warn at or below 1 to 99% of max hitpoints (default 20%).<br>Used by 'Low hitpoints flash', the pulse and when to show orbs or hover boxes.",
		position = 2,
		section = hitpointsSection
	)
	@Units(Units.PERCENT)
	@Range(min = 1, max = 99)
	default int lowHpPercent()
	{
		return 20;
	}

	@ConfigItem(
		keyName = "lowPrayerAt",
		name = "Low prayer at",
		description = "Warn at or below 1 to 99 points (default 10), except when full.<br>Used by 'Low prayer flash' and 'Low prayer notification', and the pulse.",
		position = 9,
		section = prayerSection
	)
	@Units(" points")
	@Range(min = 1, max = 99)
	default int lowPrayerAt()
	{
		return 10;
	}

	@ConfigItem(
		keyName = "lowRunAt",
		name = "Low run at",
		description = "Warn when the run orb reads this percentage or less, 1 to 99% (default 15%).<br>Used by 'Low run flash' and the pulse.",
		position = 2,
		section = runSection
	)
	@Range(min = 1, max = 99)
	@Units(Units.PERCENT)
	default int lowRunAt()
	{
		return 15;
	}

	@ConfigItem(
		keyName = "reminderDelayTicks",
		name = "Quick-prayers-off reminder delay",
		description = "How long all prayers must be off, 0 to 50 game ticks (0.6 seconds each, default 3).<br>Needs 'Quick-prayers-off reminder' on.",
		position = 0,
		section = fineTuningSection
	)
	@Units(Units.TICKS)
	@Range(min = 0, max = 50)
	default int reminderDelayTicks()
	{
		return 3;
	}

	@ConfigItem(
		keyName = "reminderRegions",
		name = "Reminder regions",
		description = "Use 'Remind me here' or 'Stop reminding here' on the prayer orb to change the saved areas.<br>Needs 'Quick-prayers-off reminder' on.",
		position = 3,
		hidden = true,
		section = alertsSection
	)
	default String reminderRegions()
	{
		return "";
	}

	@ConfigItem(
		keyName = "flickZoneStartMs",
		name = "Flick trainer zone start",
		description = "Start of the flick target zone, 0 to 600 ms into the tick (default 0 ms).<br>Needs 'Flick trainer' on and a start at or before the end.",
		position = 1,
		section = fineTuningSection
	)
	@Units(Units.MILLISECONDS)
	@Range(min = 0, max = 600)
	default int flickZoneStartMs()
	{
		return 0;
	}

	@ConfigItem(
		keyName = "flickZoneEndMs",
		name = "Flick trainer zone end",
		description = "End of the flick target zone, 0 to 600 ms into the tick (default 500 ms).<br>Needs 'Flick trainer' on and an end at or after the start.",
		position = 2,
		section = fineTuningSection
	)
	@Units(Units.MILLISECONDS)
	@Range(min = 0, max = 600)
	default int flickZoneEndMs()
	{
		return 500;
	}

	@ConfigItem(
		keyName = "clickLatencyMs",
		name = "Flick trainer click latency",
		description = "Your ping to the world, as World Hopper shows it, 0 to 500 ms (default 0 ms).<br>Needs 'Flick trainer' on.",
		position = 3,
		section = fineTuningSection
	)
	@Units(Units.MILLISECONDS)
	@Range(min = 0, max = 500)
	default int clickLatencyMs()
	{
		return 0;
	}

	@ConfigItem(
		keyName = "tickVolume",
		name = "Metronome tick volume",
		description = "Tick sound volume from 0 to 100% (default 50%).<br>Needs 'Metronome tick' on and audible sound effects.",
		position = 4,
		section = fineTuningSection
	)
	@Units(Units.PERCENT)
	@Range(min = 0, max = 100)
	default int tickVolume()
	{
		return 50;
	}

	@ConfigItem(
		keyName = "tockVolume",
		name = "Metronome tock volume",
		description = "Tock sound volume from 0 to 100% (default 0%).<br>Needs 'Metronome tock' on and audible sound effects.",
		position = 5,
		section = fineTuningSection
	)
	@Units(Units.PERCENT)
	@Range(min = 0, max = 100)
	default int tockVolume()
	{
		return 0;
	}

	@ConfigItem(
		keyName = "groupOrbs",
		name = "Move orbs as a group",
		description = "Alt-drag the group in resizable mode (default on). Switch off to drag individual orbs in resizable or fixed mode.",
		position = 0,
		section = layoutSection
	)
	default boolean groupOrbs()
	{
		return true;
	}

	@ConfigItem(
		keyName = "orbEnabled_HP",
		name = "Show hitpoints orb",
		description = "Replaces the game's hitpoints orb (default on). Switch off to use the game's orb.",
		position = 10,
		section = layoutSection
	)
	default boolean orbEnabled_HP()
	{
		return true;
	}

	@ConfigItem(
		keyName = "orbEnabled_PRAYER",
		name = "Show prayer orb",
		description = "Replaces the game's prayer orb (default on). Switch off to use the game's orb.",
		position = 11,
		section = layoutSection
	)
	default boolean orbEnabled_PRAYER()
	{
		return true;
	}

	@ConfigItem(
		keyName = "orbEnabled_RUN",
		name = "Show run orb",
		description = "Replaces the game's run orb (default on). Switch off to use the game's orb.",
		position = 12,
		section = layoutSection
	)
	default boolean orbEnabled_RUN()
	{
		return true;
	}

	@ConfigItem(
		keyName = "orbEnabled_SPEC",
		name = "Show special attack orb",
		description = "Replaces the game's special attack orb (default on). Switch off to use the game's orb.",
		position = 13,
		section = layoutSection
	)
	default boolean orbEnabled_SPEC()
	{
		return true;
	}

	@ConfigItem(keyName = "size_HP", name = "Hitpoints orb size",
		description = "This orb's size as a share of UI scale, 50 to 200% (default 100%). Needs 'Move orbs as a group' off.",
		position = 2, section = layoutSection)
	@Units(Units.PERCENT)
	@Range(min = 50, max = 200)
	default int size_HP()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_PRAYER", name = "Prayer orb size",
		description = "This orb's size as a share of UI scale, 50 to 200% (default 100%). Needs 'Move orbs as a group' off.",
		position = 3, section = layoutSection)
	@Units(Units.PERCENT)
	@Range(min = 50, max = 200)
	default int size_PRAYER()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_RUN", name = "Run orb size",
		description = "This orb's size as a share of UI scale, 50 to 200% (default 100%). Needs 'Move orbs as a group' off.",
		position = 4, section = layoutSection)
	@Units(Units.PERCENT)
	@Range(min = 50, max = 200)
	default int size_RUN()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_SPEC", name = "Special attack orb size",
		description = "This orb's size as a share of UI scale, 50 to 200% (default 100%). Needs 'Move orbs as a group' off.",
		position = 5, section = layoutSection)
	@Units(Units.PERCENT)
	@Range(min = 50, max = 200)
	default int size_SPEC()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_COMPASS", name = "Compass orb size",
		description = "This orb's size as a share of UI scale, 50 to 200% (default 100%). Needs 'Move orbs as a group' off.",
		position = 6, section = layoutSection)
	@Units(Units.PERCENT)
	@Range(min = 50, max = 200)
	default int size_COMPASS()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_WORLD_MAP", name = "World map layout size",
		description = "Space kept for the game's button, as a share of UI scale, 50 to 200% (default 100%). Needs 'Move orbs as a group' off.",
		position = 7, section = layoutSection)
	@Units(Units.PERCENT)
	@Range(min = 50, max = 200)
	default int size_WORLD_MAP()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_XP_ORB", name = "XP layout size",
		description = "Space kept for the game's button, as a share of UI scale, 50 to 200% (default 100%). Needs 'Move orbs as a group' off.",
		position = 8, section = layoutSection)
	@Units(Units.PERCENT)
	@Range(min = 50, max = 200)
	default int size_XP_ORB()
	{
		return 100;
	}

	@ConfigItem(keyName = "orbEnabled_COMPASS", name = "Show compass orb",
		description = "Moves and styles the compass with the other orbs (default on). Switch off for the game's compass.",
		position = 20, section = layoutSection)
	default boolean orbEnabled_COMPASS()
	{
		return true;
	}

	@ConfigItem(hidden = true, keyName = "orbEnabled_WORLD_MAP", name = "Show world map orb",
		description = "Kept for old settings: on moves the game's button with the orbs, off leaves it in the game's place.",
		position = 21, section = layoutSection)
	default boolean orbEnabled_WORLD_MAP()
	{
		return true;
	}

	@ConfigItem(hidden = true, keyName = "orbEnabled_XP_ORB", name = "Show XP orb",
		description = "Kept for old settings: on moves the game's button with the orbs, off leaves it in the game's place.",
		position = 22, section = layoutSection)
	default boolean orbEnabled_XP_ORB()
	{
		return true;
	}

	@ConfigItem(
		keyName = "noClickThrough",
		name = "Stop clicks passing through",
		description = "Blocks clicks in the empty corners of Rings and Classic (default on). All looks always block missed clicks inside the orb.",
		position = 14,
		section = layoutSection
	)
	default boolean noClickThrough()
	{
		return true;
	}

	@ConfigItem(
		keyName = "minimapToggleKey",
		name = "Minimap toggle key",
		description = "Shows or hides the minimap (default unset). Use a function key or a shortcut with Ctrl or Alt so it works alongside chat.",
		position = 16,
		section = layoutSection
	)
	default Keybind minimapToggleKey()
	{
		return Keybind.NOT_SET;
	}

	@ConfigItem(
		keyName = "minimapToggleMenu",
		name = "Right-click Show/Hide minimap",
		description = "Adds Show or Hide minimap to each ring's and control's right-click menu (default on).",
		position = 15,
		section = layoutSection
	)
	default boolean minimapToggleMenu()
	{
		return true;
	}

	@ConfigItem(keyName = "minimapToggleButton", name = "Minimap eye button",
		description = "Adds a clickable eye beside the minimap if there is room (default off). Click it to show or hide the map.",
		position = 19, section = layoutSection)
	default boolean minimapToggleButton()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideWithSidePanel",
		name = "Hide orbs with the side panel",
		description = "Hides orbs with the side panel in resizable modern (default off). Orbs stay visible at low hitpoints or for 10 ticks after a hit.",
		position = 17,
		section = layoutSection
	)
	default boolean hideWithSidePanel()
	{
		return false;
	}

	@ConfigItem(
		keyName = "detachedMinimap",
		name = "Detached minimap",
		description = "Alt-drag the minimap and its buttons anywhere in resizable mode; Alt + right-click puts it back (default on).",
		position = 18,
		section = layoutSection
	)
	default boolean detachedMinimap()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dimWhenOff",
		name = "Dim when switched off",
		description = "Dims inactive prayer and run orbs, including their numbers (default on). In Classic, only the numbers dim.",
		position = 9,
		section = lookSection
	)
	default boolean dimWhenOff()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showNumber_HP",
		name = "Number in hitpoints orb",
		description = "Shows the hitpoints number inside the orb (default on).",
		position = 3,
		section = lookSection
	)
	default boolean showNumber_HP()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showNumber_PRAYER",
		name = "Number in prayer orb",
		description = "Shows prayer points and lets the extra text line appear (default on).",
		position = 4,
		section = lookSection
	)
	default boolean showNumber_PRAYER()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showNumber_RUN",
		name = "Number in run orb",
		description = "Shows the run energy number inside the orb (default on).",
		position = 6,
		section = lookSection
	)
	default boolean showNumber_RUN()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showNumber_SPEC",
		name = "Number in special attack orb",
		description = "Shows special attack energy and lets the stacks or charges number appear (default on).",
		position = 7,
		section = lookSection
	)
	default boolean showNumber_SPEC()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showPercent",
		name = "Show percent instead of number",
		description = "Adds a % sign to the run and special attack energy numbers (default off).",
		position = 8,
		section = lookSection
	)
	default boolean showPercent()
	{
		return false;
	}

	@ConfigItem(keyName = "look", name = "Look",
		description = "Choose Rings (default), Classic with the game's orb artwork, Square, Rounded Square or Bars.",
		position = 12, section = lookSection)
	default com.superorbs.model.OrbLook look()
	{
		return com.superorbs.model.OrbLook.RINGS;
	}

	@ConfigItem(keyName = "ringThickness", name = "Ring thickness",
		description = "Thin, Normal (default) or Thick for Rings, Square and Rounded Square; the orb size stays. Bars use their width settings.",
		position = 13, section = lookSection)
	default com.superorbs.model.RingThickness ringThickness()
	{
		return com.superorbs.model.RingThickness.NORMAL;
	}

	@ConfigItem(keyName = "rim", name = "Rim",
		description = "Dark (default), Silver or None for Rings, both square looks, and the compass in every look.",
		position = 14, section = lookSection)
	default com.superorbs.model.RimStyle rim()
	{
		return com.superorbs.model.RimStyle.DARK;
	}

	@ConfigItem(keyName = "compassFace", name = "Compass face",
		description = "Needle (default), Letters ring or Game image (the game's or a resource pack's compass) in Square and Rounded Square.",
		position = 15, section = lookSection)
	default com.superorbs.model.CompassFace compassFace()
	{
		return com.superorbs.model.CompassFace.NEEDLE;
	}

	@ConfigItem(keyName = "barLength_HP", name = "Hitpoints bar length",
		description = "Length of the hitpoints bar in Bars, 30 to 400 pixels at normal scale (default 100). Alt-drag a bar's edge to resize it.",
		position = 16, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 30, max = 400)
	default int barLength_HP()
	{
		return 100;
	}

	@ConfigItem(keyName = "barWidth_HP", name = "Hitpoints bar width",
		description = "Thickness of the hitpoints bar in Bars, 6 to 80 pixels at normal scale (default 20).",
		position = 17, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 6, max = 80)
	default int barWidth_HP()
	{
		return 20;
	}

	@ConfigItem(keyName = "barLength_PRAYER", name = "Prayer bar length",
		description = "Length of the prayer bar in Bars, 30 to 400 pixels at normal scale (default 100). Alt-drag a bar's edge to resize it.",
		position = 18, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 30, max = 400)
	default int barLength_PRAYER()
	{
		return 100;
	}

	@ConfigItem(keyName = "barWidth_PRAYER", name = "Prayer bar width",
		description = "Thickness of the prayer bar in Bars, 6 to 80 pixels at normal scale (default 20).",
		position = 19, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 6, max = 80)
	default int barWidth_PRAYER()
	{
		return 20;
	}

	@ConfigItem(keyName = "barLength_RUN", name = "Run bar length",
		description = "Length of the run bar in Bars, 30 to 400 pixels at normal scale (default 100). Alt-drag a bar's edge to resize it.",
		position = 20, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 30, max = 400)
	default int barLength_RUN()
	{
		return 100;
	}

	@ConfigItem(keyName = "barWidth_RUN", name = "Run bar width",
		description = "Thickness of the run bar in Bars, 6 to 80 pixels at normal scale (default 16).",
		position = 21, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 6, max = 80)
	default int barWidth_RUN()
	{
		return 16;
	}

	@ConfigItem(keyName = "barLength_SPEC", name = "Special attack bar length",
		description = "Length of the special attack bar in Bars, 30 to 400 pixels at normal scale (default 100). Alt-drag a bar's edge to resize it.",
		position = 22, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 30, max = 400)
	default int barLength_SPEC()
	{
		return 100;
	}

	@ConfigItem(keyName = "barWidth_SPEC", name = "Special attack bar width",
		description = "Thickness of the special attack bar in Bars, 6 to 80 pixels at normal scale (default 16).",
		position = 23, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 6, max = 80)
	default int barWidth_SPEC()
	{
		return 16;
	}

	@ConfigItem(keyName = "railSide_HP", name = "Hitpoints bar rail side",
		description = "Side of the hitpoints bar's timer rail in Bars: Left and Right run along it, Top and Bottom across its ends (default Left).",
		position = 24, section = lookSection)
	default com.superorbs.model.RailSide railSide_HP()
	{
		return com.superorbs.model.RailSide.LEFT;
	}

	@ConfigItem(keyName = "railGap_HP", name = "Hitpoints bar rail gap",
		description = "Clear space between the hitpoints bar's timer rail and the bar in Bars, 0 to 10 pixels at normal scale (default 1); 0 makes them touch.",
		position = 25, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 0, max = 10)
	default int railGap_HP()
	{
		return 1;
	}

	@ConfigItem(keyName = "railSide_PRAYER", name = "Prayer bar rail side",
		description = "Side of the prayer bar's timer rail in Bars: Left and Right run along it, Top and Bottom across its ends (default Left).",
		position = 26, section = lookSection)
	default com.superorbs.model.RailSide railSide_PRAYER()
	{
		return com.superorbs.model.RailSide.LEFT;
	}

	@ConfigItem(keyName = "railGap_PRAYER", name = "Prayer bar rail gap",
		description = "Clear space between the prayer bar's timer rail and the bar in Bars, 0 to 10 pixels at normal scale (default 1); 0 makes them touch.",
		position = 27, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 0, max = 10)
	default int railGap_PRAYER()
	{
		return 1;
	}

	@ConfigItem(keyName = "railSide_RUN", name = "Run bar rail side",
		description = "Side of the run bar's timer rail in Bars: Top and Bottom run along it, Left and Right across its ends (default Bottom).",
		position = 28, section = lookSection)
	default com.superorbs.model.RailSide railSide_RUN()
	{
		return com.superorbs.model.RailSide.BOTTOM;
	}

	@ConfigItem(keyName = "railGap_RUN", name = "Run bar rail gap",
		description = "Clear space between the run bar's timer rail and the bar in Bars, 0 to 10 pixels at normal scale (default 1); 0 makes them touch.",
		position = 29, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 0, max = 10)
	default int railGap_RUN()
	{
		return 1;
	}

	@ConfigItem(keyName = "railSide_SPEC", name = "Special attack bar rail side",
		description = "Side of the special attack bar's timer rail in Bars: Top and Bottom run along it, Left and Right across its ends (default Bottom).",
		position = 30, section = lookSection)
	default com.superorbs.model.RailSide railSide_SPEC()
	{
		return com.superorbs.model.RailSide.BOTTOM;
	}

	@ConfigItem(keyName = "railGap_SPEC", name = "Special attack bar rail gap",
		description = "Clear space between the special attack bar's timer rail and the bar in Bars, 0 to 10 pixels at normal scale (default 1); 0 makes them touch.",
		position = 31, section = lookSection)
	@Units(Units.PIXELS)
	@Range(min = 0, max = 10)
	default int railGap_SPEC()
	{
		return 1;
	}

	@ConfigItem(keyName = "hoverGlow", name = "Hover glow",
		description = "Glows around status orbs and bars under the mouse (default on). The covered shade stays when off.",
		position = 32, section = lookSection)
	default boolean hoverGlow()
	{
		return true;
	}

	@ConfigItem(keyName = "overheadIcons", name = "Overhead prayer icons",
		description = "Game (default) or Clean: the same symbol over every player's head without the round badge. Other players see no change.",
		position = 33, section = lookSection)
	default com.superorbs.model.OverheadStyle overheadIcons()
	{
		return com.superorbs.model.OverheadStyle.GAME;
	}

	@ConfigItem(
		keyName = "iconPlace", // was the tick box "showIcons" (moved once, see SuperOrbsPlugin.migrateShowIcons)
		name = "Show orb icons",
		description = "Draws the game's icons inside the orbs and bars, in the middle or at the top (default off). Classic always includes icons.",
		position = 11,
		section = lookSection
	)
	default com.superorbs.model.IconPlace iconPlace()
	{
		return com.superorbs.model.IconPlace.OFF;
	}

	@ConfigItem(
		keyName = "numberLevelColours",
		name = "Number colours by level",
		description = "Colours the orb numbers by how full their gauges are (default on). Switch off for white numbers.",
		position = 3
	)
	default boolean numberLevelColours()
	{
		return true;
	}

	@ConfigItem(
		keyName = "numberColourFull",
		name = "Full colour",
		description = "The number's colour when the orb is full (default green).<br>Needs 'Number colours by level' on.",
		position = 0,
		section = lookSection
	)
	default Color numberColourFull()
	{
		return new Color(0x00FF00);
	}

	@ConfigItem(
		keyName = "numberColourLow",
		name = "Low colour",
		description = "The number's colour when the orb is empty (default red).<br>Needs 'Number colours by level' on.",
		position = 1,
		section = lookSection
	)
	default Color numberColourLow()
	{
		return new Color(0xFF0000);
	}

	@ConfigItem(
		keyName = "numberColourFade",
		name = "Smooth fade",
		description = "The colour fades smoothly between the full and low colours; off: it changes in three steps (default on).<br>Needs 'Number colours by level' on.",
		position = 2,
		section = lookSection
	)
	default boolean numberColourFade()
	{
		return true;
	}

	@ConfigItem(
		keyName = "reducedMotion",
		name = "Reduced motion",
		description = "Keeps low warnings and reminder pulses steady (default off).",
		position = 10,
		section = lookSection
	)
	default boolean reducedMotion()
	{
		return false;
	}

	// Colours are independent of the preset.
	@ConfigItem(
		keyName = "alwaysUseMyColours",
		name = "Always use my colours",
		description = "Use custom colours even when status colours would show (default off). Warnings then rely on numbers and flashes.",
		position = 0,
		section = coloursSection
	)
	default boolean alwaysUseMyColours()
	{
		return false;
	}

	@ConfigItem(
		keyName = "resetColours",
		name = "Reset colours",
		description = "Switch on to use game colours on all orbs (default off). Your chosen colours are saved for next time.",
		position = 29,
		section = coloursSection
	)
	default boolean resetColours()
	{
		return false;
	}

	@ConfigItem(
		keyName = "customHpRingColour",
		name = "Custom HP ring colour",
		description = "Use your chosen colour for the HP ring and its empty part (default off, game colour).",
		position = 1,
		section = coloursSection
	)
	default boolean customHpRingColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "ringColourHp",
		name = "HP ring colour",
		description = "Choose the colour of the HP ring and its empty part (default #FF0000). Needs 'Custom HP ring colour' on.",
		position = 2,
		section = coloursSection
	)
	default Color ringColourHp()
	{
		return com.superorbs.model.Palette.HP;
	}

	@ConfigItem(
		keyName = "customHpInnerColour",
		name = "Custom HP inner colour",
		description = "Use your chosen colour for the HP inner fill (default off, game colour).",
		position = 3,
		section = coloursSection
	)
	default boolean customHpInnerColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "innerColourHp",
		name = "HP inner colour",
		description = "Choose the colour of the HP inner fill (default #FF0000). Needs 'Custom HP inner colour' on.",
		position = 4,
		section = coloursSection
	)
	default Color innerColourHp()
	{
		return com.superorbs.model.Palette.HP;
	}

	@ConfigItem(
		keyName = "customPrayerRingColour",
		name = "Custom Prayer ring colour",
		description = "Use your chosen colour for the Prayer ring and its empty part (default off, game colour).",
		position = 5,
		section = coloursSection
	)
	default boolean customPrayerRingColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "ringColourPrayer",
		name = "Prayer ring colour",
		description = "Choose the colour of the Prayer ring and its empty part (default #12D8FF). Needs 'Custom Prayer ring colour' on.",
		position = 6,
		section = coloursSection
	)
	default Color ringColourPrayer()
	{
		return com.superorbs.model.Palette.PRAYER;
	}

	@ConfigItem(
		keyName = "customPrayerInnerColour",
		name = "Custom Prayer inner colour",
		description = "Use your chosen colour for the Prayer inner fill (default off, game colour).",
		position = 7,
		section = coloursSection
	)
	default boolean customPrayerInnerColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "innerColourPrayer",
		name = "Prayer inner colour",
		description = "Choose the colour of the Prayer inner fill (default #12D8FF). Needs 'Custom Prayer inner colour' on.",
		position = 8,
		section = coloursSection
	)
	default Color innerColourPrayer()
	{
		return com.superorbs.model.Palette.PRAYER;
	}

	@ConfigItem(
		keyName = "customRunRingColour",
		name = "Custom Run ring colour",
		description = "Use your chosen colour for the Run ring and its empty part (default off, game colour).",
		position = 9,
		section = coloursSection
	)
	default boolean customRunRingColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "ringColourRun",
		name = "Run ring colour",
		description = "Choose the colour of the Run ring and its empty part (default #F4F4F4). Needs 'Custom Run ring colour' on.",
		position = 10,
		section = coloursSection
	)
	default Color ringColourRun()
	{
		return com.superorbs.model.Palette.RUN;
	}

	@ConfigItem(
		keyName = "customRunInnerColour",
		name = "Custom Run inner colour",
		description = "Use your chosen colour for the Run inner fill (default off, game colour).",
		position = 11,
		section = coloursSection
	)
	default boolean customRunInnerColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "innerColourRun",
		name = "Run inner colour",
		description = "Choose the colour of the Run inner fill (default #F4F4F4). Needs 'Custom Run inner colour' on.",
		position = 12,
		section = coloursSection
	)
	default Color innerColourRun()
	{
		return com.superorbs.model.Palette.RUN;
	}

	@ConfigItem(
		keyName = "customSpecRingColour",
		name = "Custom Spec ring colour",
		description = "Use your chosen colour for the Spec ring and its empty part (default off, game colour).",
		position = 13,
		section = coloursSection
	)
	default boolean customSpecRingColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "ringColourSpec",
		name = "Spec ring colour",
		description = "Choose the colour of the Spec ring and its empty part (default #A45CFF). Needs 'Custom Spec ring colour' on.",
		position = 14,
		section = coloursSection
	)
	default Color ringColourSpec()
	{
		return com.superorbs.model.Palette.SPEC;
	}

	@ConfigItem(
		keyName = "customSpecInnerColour",
		name = "Custom Spec inner colour",
		description = "Use your chosen colour for the Spec inner fill (default off, game colour).",
		position = 15,
		section = coloursSection
	)
	default boolean customSpecInnerColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "innerColourSpec",
		name = "Spec inner colour",
		description = "Choose the colour of the Spec inner fill (default #A45CFF). Needs 'Custom Spec inner colour' on.",
		position = 16,
		section = coloursSection
	)
	default Color innerColourSpec()
	{
		return com.superorbs.model.Palette.SPEC;
	}

	@ConfigItem(
		keyName = "customCompassRingColour",
		name = "Custom Compass ring colour",
		description = "Use your chosen colour for the Compass frame (default off, game colour).",
		position = 17,
		section = coloursSection
	)
	default boolean customCompassRingColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "ringColourCompass",
		name = "Compass ring colour",
		description = "Choose the colour of the Compass frame (default #686256). Needs 'Custom Compass ring colour' on.",
		position = 18,
		section = coloursSection
	)
	default Color ringColourCompass()
	{
		return new Color(0x686256);
	}

	@ConfigItem(
		keyName = "customCompassInnerColour",
		name = "Custom Compass inner colour",
		description = "Use your chosen colour for the Compass background behind the game art (default off, game colour).",
		position = 19,
		section = coloursSection
	)
	default boolean customCompassInnerColour()
	{
		return false;
	}

	@ConfigItem(
		keyName = "innerColourCompass",
		name = "Compass inner colour",
		description = "Choose the colour of the Compass background behind the game art (default #686256). Needs 'Custom Compass inner colour' on.",
		position = 20,
		section = coloursSection
	)
	default Color innerColourCompass()
	{
		return new Color(0x686256);
	}

	@ConfigItem(hidden = true,
		keyName = "customWorldMapRingColour",
		name = "Custom World map ring colour",
		description = "Kept for old settings only; the world map and XP buttons show the game's own art.",
		position = 21,
		section = coloursSection
	)
	default boolean customWorldMapRingColour()
	{
		return false;
	}

	@ConfigItem(hidden = true,
		keyName = "ringColourWorldMap",
		name = "World map ring colour",
		description = "Kept for old settings only; the world map and XP buttons show the game's own art.",
		position = 22,
		section = coloursSection
	)
	default Color ringColourWorldMap()
	{
		return new Color(0x686256);
	}

	@ConfigItem(hidden = true,
		keyName = "customWorldMapInnerColour",
		name = "Custom World map inner colour",
		description = "Kept for old settings only; the world map and XP buttons show the game's own art.",
		position = 23,
		section = coloursSection
	)
	default boolean customWorldMapInnerColour()
	{
		return false;
	}

	@ConfigItem(hidden = true,
		keyName = "innerColourWorldMap",
		name = "World map inner colour",
		description = "Kept for old settings only; the world map and XP buttons show the game's own art.",
		position = 24,
		section = coloursSection
	)
	default Color innerColourWorldMap()
	{
		return new Color(0x686256);
	}

	@ConfigItem(hidden = true,
		keyName = "customXpOrbRingColour",
		name = "Custom XP orb ring colour",
		description = "Kept for old settings only; the world map and XP buttons show the game's own art.",
		position = 25,
		section = coloursSection
	)
	default boolean customXpOrbRingColour()
	{
		return false;
	}

	@ConfigItem(hidden = true,
		keyName = "ringColourXpOrb",
		name = "XP orb ring colour",
		description = "Kept for old settings only; the world map and XP buttons show the game's own art.",
		position = 26,
		section = coloursSection
	)
	default Color ringColourXpOrb()
	{
		return new Color(0x686256);
	}

	@ConfigItem(hidden = true,
		keyName = "customXpOrbInnerColour",
		name = "Custom XP orb inner colour",
		description = "Kept for old settings only; the world map and XP buttons show the game's own art.",
		position = 27,
		section = coloursSection
	)
	default boolean customXpOrbInnerColour()
	{
		return false;
	}

	@ConfigItem(hidden = true,
		keyName = "innerColourXpOrb",
		name = "XP orb inner colour",
		description = "Kept for old settings only; the world map and XP buttons show the game's own art.",
		position = 28,
		section = coloursSection
	)
	default Color innerColourXpOrb()
	{
		return new Color(0x686256);
	}

	@ConfigItem(
		keyName = "hpColourRamp",
		name = "Colour by health",
		description = "Changes the hitpoints gauge from green to yellow to red as health falls (default off). Applies to Rings and both square looks.",
		position = 9,
		section = hitpointsSection
	)
	default boolean hpColourRamp()
	{
		return false;
	}

	@ConfigItem(
		keyName = "poisonColour",
		name = "Poison colour",
		description = "Makes the hitpoints fill green while you are poisoned (default on).",
		position = 6,
		section = hitpointsSection
	)
	default boolean poisonColour()
	{
		return true;
	}

	@ConfigItem(
		keyName = "venomColour",
		name = "Venom colour",
		description = "Changes the hitpoints fill while venom is active (default on).",
		position = 7,
		section = hitpointsSection
	)
	default boolean venomColour()
	{
		return true;
	}

	@ConfigItem(
		keyName = "diseaseColour",
		name = "Disease colour",
		description = "Changes the hitpoints fill while disease is active (default on).",
		position = 8,
		section = hitpointsSection
	)
	default boolean diseaseColour()
	{
		return true;
	}

	@ConfigItem(
		keyName = "poisonHitLine",
		name = "Next poison/venom hit line",
		description = "A thin line counts down to the next poison or venom hit once the timing is known (default on).",
		position = 4,
		section = hitpointsSection
	)
	default boolean poisonHitLine()
	{
		return true;
	}

	@ConfigItem(
		keyName = "hpRegenLine",
		name = "Hitpoint regen ring",
		description = "Follows the hitpoint timer while healing, at full health and while a boost wears off (default on). Off shows your hitpoints in the ring.",
		position = 0,
		section = hitpointsSection
	)
	default boolean hpRegenLine()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lowHpFlash",
		name = "Low hitpoints flash",
		description = "Flashes the fill for 3 seconds at low hitpoints and on further drops (default on).<br>Set the level with 'Low hitpoints at'.",
		position = 1,
		section = hitpointsSection
	)
	default boolean lowHpFlash()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lowHpRim",
		name = "Low hitpoints optional pulse",
		description = "Pulses red around the orb at low hitpoints (default off).<br>Set the level with 'Low hitpoints at'.",
		position = 3,
		section = hitpointsSection
	)
	default boolean lowHpRim()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hpTooltip",
		name = "Hitpoints hover tooltip",
		description = "Hover to see poison or venom damage and timing, and when you will gain or lose 1 hitpoint (default off).",
		position = 10,
		section = hitpointsSection
	)
	default boolean hpTooltip()
	{
		return false;
	}

	@ConfigItem(
		keyName = "drainLine",
		name = "Drain progress ring",
		description = "Ring and bar rail count ticks with active prayers and hold while off (default on). Switch off to show your points.",
		position = 0,
		section = prayerSection
	)
	default boolean drainLine()
	{
		return true;
	}

	@ConfigItem(
		keyName = "regenPotionLine",
		name = "Regen-potion interval line",
		description = "Shows a line to the next point from a prayer regeneration potion while no prayer is active (default on).",
		position = 6,
		section = prayerSection
	)
	default boolean regenPotionLine()
	{
		return true;
	}

	@ConfigItem(
		keyName = "steadyFlickHighlight",
		name = "Steady highlight while flicking",
		description = "Keeps the prayer orb lit while quick prayers are flicked at least every other tick (default on). It dims within two ticks after you stop.",
		position = 15,
		section = prayerSection
	)
	default boolean steadyFlickHighlight()
	{
		return true;
	}

	@ConfigItem(
		keyName = "flickLine",
		name = "Flick line",
		description = "Sweeps the prayer orb once per game tick while a prayer is active (default on). It stops on the next tick after prayers turn off.",
		position = 1,
		section = prayerSection
	)
	default boolean flickLine()
	{
		return true;
	}

	@ConfigItem(
		keyName = "flickLineColour",
		name = "Flick line colour",
		description = "The colour of the flick line on the prayer orb (default white).<br>Needs 'Flick line' on.",
		position = 2,
		section = prayerSection
	)
	default Color flickLineColour()
	{
		return Color.WHITE;
	}

	@ConfigItem(
		keyName = "flickLineAlways",
		name = "Always show flick line",
		description = "Keeps the flick line moving even with all prayers off (default off).<br>Needs 'Flick line' on.",
		position = 3,
		section = prayerSection
	)
	default boolean flickLineAlways()
	{
		return false;
	}

	@ConfigItem(
		keyName = "flickDot",
		name = "Flick dot",
		description = "A dot at the top of the prayer ring lights at each tick start while praying (default off). Not on Bars, which have the flick line.",
		position = 4,
		section = prayerSection
	)
	default boolean flickDot()
	{
		return false;
	}

	@ConfigItem(
		keyName = "doseGhost",
		name = "Dose ghost line",
		description = "Marks the points you would reach with your best carried prayer-restoring dose, if the whole dose fits (default off).",
		position = 5,
		section = prayerSection
	)
	default boolean doseGhost()
	{
		return false;
	}

	@ConfigItem(
		keyName = "lowPrayerFlash",
		name = "Low prayer flash",
		description = "Flashes for 3 seconds at 'Low prayer at' and again on drops to 3 points or fewer (default on).",
		position = 8,
		section = prayerSection
	)
	default boolean lowPrayerFlash()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lowPrayerRim",
		name = "Low prayer optional pulse",
		description = "Pulses red around the orb at low prayer (default off).<br>Set the level with 'Low prayer at'.",
		position = 10,
		section = prayerSection
	)
	default boolean lowPrayerRim()
	{
		return false;
	}

	@ConfigItem(
		keyName = "lowPrayerNotify",
		name = "Low prayer notification",
		description = "Sends a RuneLite notification on reaching 'Low prayer at' while below full points (default off).",
		position = 0,
		section = alertsSection
	)
	default boolean lowPrayerNotify()
	{
		return false;
	}

	@ConfigItem(
		keyName = "quickPrayerReminder",
		name = "Quick-prayers-off reminder",
		description = "Pulses amber in saved areas while all prayers are off and you have points (default off). Use 'Remind me here' on the prayer orb.",
		position = 1,
		section = alertsSection
	)
	default boolean quickPrayerReminder()
	{
		return false;
	}

	@ConfigItem(
		keyName = "reminderTint",
		name = "Quick-prayers-off screen tint",
		description = "Tints the game view when the quick-prayer reminder is due (default off).<br>Needs 'Quick-prayers-off reminder' on.",
		position = 2,
		section = alertsSection
	)
	default boolean reminderTint()
	{
		return false;
	}

	@ConfigItem(
		keyName = "regenPotionReminder",
		name = "Regen-potion reminder rim",
		description = "Pulses blue while you carry a prayer regeneration potion and none is active (default off). Low prayer and amber pulses take priority.",
		position = 4,
		section = alertsSection
	)
	default boolean regenPotionReminder()
	{
		return false;
	}

	@ConfigItem(
		keyName = "regenPotionBanner",
		name = "Regen-potion reminder text",
		description = "Shows a line of text at the top of the game view when you carry a prayer regeneration potion but none is active (default off).",
		position = 5,
		section = alertsSection
	)
	default boolean regenPotionBanner()
	{
		return false;
	}

	@ConfigItem(
		keyName = "prayerTooltip",
		name = "Prayer hover tooltip",
		description = "Hover to see estimated time left and your equipment's prayer bonus (default off). Time only also shows your points when the orb shows time.",
		position = 11,
		section = prayerSection
	)
	default boolean prayerTooltip()
	{
		return false;
	}

	@ConfigItem(
		keyName = "quickPrayerPreview",
		name = "Quick prayer preview",
		description = "Hover the prayer orb or bar to see your chosen standard quick prayers (default off).",
		position = 12,
		section = prayerSection
	)
	default boolean quickPrayerPreview()
	{
		return false;
	}

	@ConfigItem(
		keyName = "quickPrayerPreviewPlace",
		name = "Quick prayer preview position",
		description = "Opposite (default) puts it on the other side of the mouse from RuneLite's tooltips. In the hover box joins the prayer box.",
		position = 16,
		section = prayerSection
	)
	default com.superorbs.model.QuickPreviewPlace quickPrayerPreviewPlace()
	{
		return com.superorbs.model.QuickPreviewPlace.OPPOSITE;
	}

	@ConfigItem(
		keyName = "flickTrainer",
		name = "Flick trainer",
		description = "Sweep, zone and click marks each tick on Rings and Square (default off). The combo replaces the time line (not Time only), Bars too.",
		position = 13,
		section = prayerSection
	)
	default boolean flickTrainer()
	{
		return false;
	}

	@ConfigItem(
		keyName = "metronomeTick",
		name = "Metronome tick",
		description = "Plays a tick sound just after every game tick, to keep time while flicking (default off).<br>Set the loudness with 'Metronome tick volume'.",
		position = 6,
		section = alertsSection
	)
	default boolean metronomeTick()
	{
		return false;
	}

	@ConfigItem(
		keyName = "metronomeTock",
		name = "Metronome tock",
		description = "Plays a tock sound just before every game tick, to keep time while flicking (default off).<br>Raise 'Metronome tock volume' from 0 to hear it.",
		position = 7,
		section = alertsSection
	)
	default boolean metronomeTock()
	{
		return false;
	}

	@ConfigItem(
		keyName = "prayerBar",
		name = "Prayer bar above player",
		description = "Shows prayer above your character (default off). The bar also follows the flick line or trainer when either is active.",
		position = 14,
		section = prayerSection
	)
	default boolean prayerBar()
	{
		return false;
	}

	@ConfigItem(
		keyName = "runRingMode",
		name = "Run ring",
		description = "Next percent timer (default) tracks the next whole percent. Run energy level tracks energy, and None shows a solid border.",
		position = 0,
		section = runSection
	)
	default RunRingMode runRingMode()
	{
		return RunRingMode.NEXT_PERCENT;
	}

	@ConfigItem(
		keyName = "staminaLine",
		name = "Stamina time ring",
		description = "Shows stamina time left while a dose is active (default on). Uses your Run ring choice otherwise, and None always stays a solid border.",
		position = 6,
		section = runSection
	)
	default boolean staminaLine()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lowRunFlash",
		name = "Low run flash",
		description = "Flashes the run orb's inside red for 3 seconds once when run energy falls low (default on).<br>Level: 'Low run at'.",
		position = 1,
		section = runSection
	)
	default boolean lowRunFlash()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lowRunRim",
		name = "Low run optional pulse",
		description = "Pulses red around the orb at low run energy (default off).<br>Set the level with 'Low run at'.",
		position = 3,
		section = runSection
	)
	default boolean lowRunRim()
	{
		return false;
	}

	@ConfigItem(
		keyName = "runTooltip",
		name = "Run hover tooltip",
		description = "Hover to see estimated time to empty while running, time to full while resting, and your weight (default off).",
		position = 4,
		section = runSection
	)
	default boolean runTooltip()
	{
		return false;
	}

	@ConfigItem(
		keyName = "specNotch",
		name = "Spec cost mark",
		description = "Marks your weapon's known energy cost on the fill (default off).",
		position = 0,
		section = specialSection
	)
	default boolean specNotch()
	{
		return false;
	}

	@ConfigItem(
		keyName = "specDimBelowCost",
		name = "Dim below cost",
		description = "Dims the orb when energy is below your weapon's known cost (default on). In Classic, only the number dims.",
		position = 1,
		section = specialSection
	)
	default boolean specDimBelowCost()
	{
		return true;
	}

	@ConfigItem(
		keyName = "armedHalo",
		name = "Highlight when spec is on",
		description = "Lights the whole special attack fill and its inner border while special attack is switched on (default on).",
		position = 2,
		section = specialSection
	)
	default boolean armedHalo()
	{
		return true;
	}

	@ConfigItem(
		keyName = "specRegenLine",
		name = "Spec regen ring",
		description = "Tracks time to gain 10% energy or shows energy when off (default on). Only in Rings and square looks when no stacks or charges show.",
		position = 3,
		section = specialSection
	)
	default boolean specRegenLine()
	{
		return true;
	}

	@ConfigItem(
		keyName = "specSoulStacks",
		name = "Soulreaper axe soul stacks",
		description = "Adds Soulreaper axe stacks under the energy number when shown (default on). The outer gauge counts up to 5 stacks outside Classic.",
		position = 4,
		section = specialSection
	)
	default boolean specSoulStacks()
	{
		return true;
	}

	@ConfigItem(
		keyName = "specRondache",
		name = "Rondache charges",
		description = "Adds Rondache charges under the energy number when shown (default on). Outside Classic, the ring shows up to 20 charges and marks 10.",
		position = 5,
		section = specialSection
	)
	default boolean specRondache()
	{
		return true;
	}

	@ConfigItem(
		keyName = "hideSpecWithoutSpecial",
		name = "Hide when no special",
		description = "Hides the orb for weapons without a special unless you wear a Rondache (default off). Switch off to keep seeing your energy.",
		position = 6,
		section = specialSection
	)
	default boolean hideSpecWithoutSpecial()
	{
		return false;
	}

	@ConfigItem(
		keyName = "specTooltip",
		name = "Special hover tooltip",
		description = "Hover for energy timing and how many special attacks it covers, plus Soulreaper stacks or Rondache charges (default off).",
		position = 7,
		section = specialSection
	)
	default boolean specTooltip()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideMinimap",
		name = "Hide minimap",
		description = "Hides the minimap but keeps its surrounding buttons (default off).",
		position = 0,
		section = hideSection
	)
	default boolean hideMinimap()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideXpOrb",
		name = "Hide XP orb",
		description = "Hides the XP drops button next to the map (default off).",
		position = 1,
		section = hideSection
	)
	default boolean hideXpOrb()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideWorldMap",
		name = "Hide world map orb",
		description = "Hides the world map button next to the minimap (default off).",
		position = 2,
		section = hideSection
	)
	default boolean hideWorldMap()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideStore",
		name = "Hide store orb",
		description = "Hides the game's store orb. Default is off.",
		position = 3,
		section = hideSection
	)
	default boolean hideStore()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideActivityAdviser",
		name = "Hide activity adviser orb",
		description = "Hides the game's activity adviser orb. Default is off.",
		position = 4,
		section = hideSection
	)
	default boolean hideActivityAdviser()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideWiki",
		name = "Hide wiki button",
		description = "Hides the game's wiki button. Default is off.",
		position = 5,
		section = hideSection
	)
	default boolean hideWiki()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideCompass",
		name = "Hide compass",
		description = "Hides the compass and its click area (default off).",
		position = 6,
		section = hideSection
	)
	default boolean hideCompass()
	{
		return false;
	}

	@ConfigItem(
		keyName = "hideLogoutX",
		name = "Hide logout X",
		description = "Hides the logout X in resizable modern mode (default off).",
		position = 7,
		section = hideSection
	)
	default boolean hideLogoutX()
	{
		return false;
	}

	// ---- Compass (after Compass Quadrants by Puzzle-Drops; same defaults) ----

	@ConfigItem(keyName = "compassWedges", name = "Click a wedge to face it",
		description = "Left-click a quarter of the compass ring to face that way; right-click keeps all four (default off).",
		position = 0, section = compassSection)
	default boolean compassWedges()
	{
		return false;
	}

	@ConfigItem(keyName = "compassWedgesFollow", name = "Wedges follow the compass",
		description = "The quarters turn with the compass face (default on). Off keeps north at the top with a rim mark for true north.",
		position = 1, section = compassSection)
	default boolean compassWedgesFollow()
	{
		return true;
	}

	@ConfigItem(keyName = "compassWedgeGuides", name = "Wedge lines",
		description = "When to draw the lines between the quarters: Always, On hover or Never (default).",
		position = 2, section = compassSection)
	default com.superorbs.model.WedgeGuides compassWedgeGuides()
	{
		return com.superorbs.model.WedgeGuides.NEVER;
	}

	@ConfigItem(keyName = "compassWedgeShade", name = "Shade the hovered wedge",
		description = "Shades the quarter a left click would face (default on).",
		position = 3, section = compassSection)
	default boolean compassWedgeShade()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "compassWedgeLineColour", name = "Wedge line colour",
		description = "Colour of the lines between the quarters (default white, partly see-through).",
		position = 4, section = compassSection)
	default Color compassWedgeLineColour()
	{
		return new Color(0xC8FFFFFF, true);
	}

	@Alpha
	@ConfigItem(keyName = "compassWedgeShadeColour", name = "Wedge shade colour",
		description = "Colour that shades the hovered quarter (default white, partly see-through).",
		position = 5, section = compassSection)
	default Color compassWedgeShadeColour()
	{
		return new Color(0xC8FFFFFF, true);
	}

	@ConfigItem(keyName = "compassAllLetters", name = "All four letters",
		description = "Draws N, E, S and W on the compass instead of the lone N (default on).",
		position = 6, section = compassSection)
	default boolean compassAllLetters()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "compassNorthLetterColour", name = "North letter colour",
		description = "Colour of the N (default #640000). The dark square faces keep their light letters until you change it.",
		position = 7, section = compassSection)
	default Color compassNorthLetterColour()
	{
		return new Color(0xFF640000, true);
	}

	@Alpha
	@ConfigItem(keyName = "compassLetterColour", name = "Other letter colour",
		description = "Colour of the E, S and W (default #000000). The dark square faces keep their light letters until you change it.",
		position = 8, section = compassSection)
	default Color compassLetterColour()
	{
		return new Color(0xFF000000, true);
	}

	@Alpha
	@ConfigItem(keyName = "compassNorthMarkColour", name = "North mark colour",
		description = "Colour of the rim mark for true north while the wedges stay still (default red).",
		position = 9, section = compassSection)
	default Color compassNorthMarkColour()
	{
		return new Color(0xFFFF0000, true);
	}

	@ConfigItem(keyName = "sidebarButton", name = "Show sidebar button",
		description = "Opens the orbs panel from RuneLite's sidebar (default on). Turning this off keeps the settings list and Alt-drag available.",
		position = 23, section = layoutSection)
	default boolean sidebarButton()
	{
		return true;
	}
}
