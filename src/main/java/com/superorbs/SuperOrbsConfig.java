package com.superorbs;

import com.superorbs.layout.Arrangement;
import com.superorbs.model.*;
import java.awt.Color;
import net.runelite.client.config.*;
import static com.superorbs.model.Palette.*;
import static net.runelite.client.config.Units.*;

/**
 * Preset tick boxes are listed in {@link Feature}, with defaults matching Minimal. The colour choices,
 * arrangement, thresholds and volumes are independent of presets. Settings list (spec 11, Task 12): four everyday items
 * on top, collapsed sections, rarely touched numbers in Fine tuning (last). Key names never change (saved values).
 */
@ConfigGroup(SuperOrbsConfig.GROUP)
public interface SuperOrbsConfig extends Config {
	static boolean enabled(SuperOrbsConfig c, Orb orb)
	{
		switch (orb)
		{
		case HP:
			return c.orbEnabled_HP();
		case PRAYER:
			return c.orbEnabled_PRAYER();
		case RUN:
			return c.orbEnabled_RUN();
		case SPEC:
			return c.orbEnabled_SPEC();
		case COMPASS:
			return c.orbEnabled_COMPASS();
		case WORLD_MAP:
			return c.orbEnabled_WORLD_MAP();
		default:
			return c.orbEnabled_XP_ORB();
		}
	}

	String LENGTH_HELP = " bar in Bars, 30 to 400 pixels at normal scale (default 100). Alt-drag a bar's edge to resize it.";
	String TURN_HELP = " in Bars. Length stays the long side; a rail on its default side turns with it.";
	String BESIDE_HELP = "Keeps this bar flush at that side of the inventory, at its length (default Off).<br>Only in Bars; needs 'Move orbs as a group' off.";
	String WIDTH_HELP = " bar in Bars, 6 to 80 pixels at normal scale ";
	String RAIL_HELP = " bar's timer rail and the bar in Bars, 0 to 10 pixels at normal scale (default 1); 0 = flush.";
	String VERTICAL_HELP = " bar's timer rail in Bars: Left and Right run along it, Top and Bottom across its ends (default Left).";
	String HORIZONTAL_HELP = " bar's timer rail in Bars: Top and Bottom run along it, Left and Right across its ends (default Bottom).";
	String INNER_HELP = " inner fill (default off, game colour).";
	String RING_HELP = " ring and its empty part (default off, game colour).";
	String LEVEL_HELP = "<br>Needs 'Number colours by level' on.";
	String FLICK_HELP = "<br>Needs 'Flick trainer' on and a start at or before the end.";
	String SIZE_HELP = "This orb's size as a share of UI scale, 50 to 200% (default 100%). Needs 'Move orbs as a group' off; bars have their own.";
	String SPACE_HELP = "Space kept for the game's button, as a share of UI scale, 50 to 200% (default 100%). Needs 'Move orbs as a group' off.";
	String LEGACY_MOVE = "On (default) moves the game's button with the orbs, off leaves it in the game's place.";
	String GROUP = "superorbs";

	@ConfigItem(keyName = "debugFrameTiming", name = "Debug frame timing", description = "Log layout cost every 600 frames.", hidden = true)
	default boolean debugFrameTiming()
	{
		return false;
	}

	@ConfigSection(name = "Layout", description = "Which orbs show, their order, sizes and spacing, click behaviour and when they hide.", position = 10, closedByDefault = true)
	String S_LAYOUT = "layout";
	@ConfigSection(name = "Look", description = "Outlines, icons, opacity, numbers and their colours, dimming, motion and the overhead prayer icons.", position = 20, closedByDefault = true)
	String S_LOOK = "look";
	@ConfigSection(name = "Bars", description = "Only for the Bars look: which way each bar lies, its size, its timer rail and a place beside the inventory.", position = 22, closedByDefault = true)
	String S_BARS = "bars";
	@ConfigSection(name = "Minimap", description = "Hide or show the minimap, with a key or a button, and move it.", position = 24, closedByDefault = true)
	String S_MINIMAP = "minimap";
	@ConfigSection(name = "Compass", description = "Click a wedge of the compass to face that way, the wedge lines and shade, and all four letters.", position = 25, closedByDefault = true)
	String S_COMPASS = "compass";
	@ConfigSection(name = "Hitpoints", description = "Features of the hitpoints orb: ring, colours, lines, marks and hover box.", position = 30, closedByDefault = true)
	String S_HITPOINTS = "hitpoints";
	@ConfigSection(name = "Prayer", description = "Features of the prayer orb: ring, flick helpers, text, hover box and the bar above your character.", position = 40, closedByDefault = true)
	String S_PRAYER = "prayer";
	@ConfigSection(name = "Run", description = "Features of the run orb: ring, stamina timer, text and hover box.", position = 50, closedByDefault = true)
	String S_RUN = "run";
	@ConfigSection(name = "Special attack", description = "Features of the special attack orb: ring, cost mark, dimming, stacks, charges and hover box.", position = 60, closedByDefault = true)
	String S_SPECIAL = "special";
	@ConfigSection(name = "Colours", description = "Choose ring and inner colours for each orb. Game colours are used until you turn on a custom colour.", position = 70, closedByDefault = true)
	String S_COLOURS = "colours";
	@ConfigSection(name = "Alerts & sounds", description = "Things that call for your attention: low hitpoints, prayer and run, the prayer reminders and the metronome.", position = 80, closedByDefault = true)
	String S_ALERTS = "alerts";
	@ConfigSection(name = "Hide game parts", description = "Tick boxes that hide parts of the game's own interface in resizable mode.", position = 90, closedByDefault = true)
	String S_HIDE = "hide";
	@ConfigSection(name = "Fine tuning", description = "Numbers few people change: the reminder delay, the flick trainer's timing and the metronome volumes.", position = 100, closedByDefault = true)
	String S_FINETUNING = "finetuning";
	@ConfigItem(keyName = "preset", name = "Preset", description = "Applies the Minimal (default), PvM or Everything feature tick boxes, not your layout. An edit makes it Custom; Custom returns yours.", position = 0)
	default Preset preset()
	{
		return Preset.MINIMAL;
	}

	@ConfigItem(keyName = "arrangement", name = "Arrangement",
				description = "Row (default), column, 2×2 grid or arc in resizable mode.<br>Needs 'Move orbs as a group' on; not used by the Bars look.", position = 0, section = S_LAYOUT)
	default Arrangement
	arrangement()
	{
		return Arrangement.ROW;
	}

	@ConfigItem(keyName = "order", name = "Order",
				description = "Comma-separated (default HP,PRAYER,RUN,SPEC) with COMPASS, WORLD_MAP, XP_ORB.<br>Needs 'Move orbs as a group' or bars beside the inventory.", position = 1, section = S_LAYOUT)
	default String
	order()
	{
		return "HP,PRAYER,RUN,SPEC";
	}

	@ConfigItem(keyName = "gap", name = "Gap",
				description = "Space between single or grouped orbs, 0 to 100 pixels at normal scale (default 8). Set 0 for touching single orbs.", position = 16, section = S_LAYOUT)
	@Units(PIXELS)
	@Range(min = 0, max = 100)
	default int gap()
	{
		return 8;
	}

	@ConfigItem(keyName = "scalePercent", name = "UI scale",
				description = "Size of orbs and bars, 60 to 200% (default 100%).", position = 2)
	@Units(PERCENT)
	@Range(min = 60, max = 200)
	default int scalePercent()
	{
		return 100;
	}

	@ConfigItem(keyName = "prayerTextMode", name = "Prayer orb text",
				description = "Points (default); Time left (Auto is the same) or Ticks add a line, on Bars only if wide enough. Time only shows points on hover.", position = 7, section = S_PRAYER)
	default PrayerTextMode
	prayerTextMode()
	{
		return PrayerTextMode.POINTS;
	}

	@ConfigItem(keyName = "lowHpPercent", name = "Low hitpoints at",
				description = "Warn at or below 1 to 99% of hitpoints (default 20%).<br>Used by 'Low hitpoints flash', its pulse and alert, and to show orbs or hover boxes.", position = 1, section = S_ALERTS)
	@Units(PERCENT)
	@Range(min = 1, max = 99)
	default int lowHpPercent()
	{
		return 20;
	}

	@ConfigItem(keyName = "lowPrayerAt", name = "Low prayer at",
				description = "Warn at or below 1 to 99 points (default 10), except when full.<br>Used by 'Low prayer flash' and 'Low prayer alert', and the pulse.", position = 11, section = S_ALERTS)
	@Units(" points")
	@Range(min = 1, max = 99)
	default int lowPrayerAt()
	{
		return 10;
	}

	@ConfigItem(keyName = "lowRunAt", name = "Low run at",
				description = "Warn when the run orb reads this percentage or less, 1 to 99% (default 15%).<br>Used by 'Low run flash', the pulse and the alert.", position = 21, section = S_ALERTS)
	@Range(min = 1, max = 99)
	@Units(PERCENT)
	default int
	lowRunAt()
	{
		return 15;
	}

	@ConfigItem(keyName = "reminderDelayTicks", name = "Quick-prayers-off reminder delay",
				description = "How long all prayers must be off, 0 to 50 game ticks (0.6 seconds each, default 3).<br>Needs 'Quick-prayers-off reminder' on.", position = 0, section = S_FINETUNING)
	@Units(TICKS)
	@Range(min = 0, max = 50)
	default int reminderDelayTicks()
	{
		return 3;
	}

	@ConfigItem(keyName = "reminderRegions", name = "Reminder regions",
				description = "Use 'Remind me here' or 'Stop reminding here' on the prayer orb to change the saved areas.<br>Needs 'Quick-prayers-off reminder' on.", position = 32, section = S_ALERTS, hidden = true)
	default String
	reminderRegions()
	{
		return "";
	}

	@ConfigItem(keyName = "flickZoneStartMs", name = "Flick trainer zone start",
				description = "Start of the flick target zone, 0 to 600 ms into the tick (default 0 ms)." + FLICK_HELP, position = 1, section = S_FINETUNING)
	@Units(MILLISECONDS)
	@Range(min = 0, max = 600)
	default int flickZoneStartMs()
	{
		return 0;
	}

	@ConfigItem(keyName = "flickZoneEndMs", name = "Flick trainer zone end",
				description = "End of the flick target zone, 0 to 600 ms into the tick (default 500 ms).<br>Needs 'Flick trainer' on and an end at or after the start.", position = 2, section = S_FINETUNING)
	@Units(MILLISECONDS)
	@Range(min = 0, max = 600)
	default int flickZoneEndMs()
	{
		return 500;
	}

	@ConfigItem(keyName = "clickLatencyMs", name = "Flick trainer click latency",
				description = "Your ping to the world, as World Hopper shows it, 0 to 500 ms (default 0 ms).<br>Needs 'Flick trainer' on.", position = 3, section = S_FINETUNING)
	@Units(MILLISECONDS)
	@Range(min = 0, max = 500)
	default int clickLatencyMs()
	{
		return 0;
	}

	@ConfigItem(keyName = "tickVolume", name = "Metronome tick volume",
				description = "Tick sound volume from 0 to 100% (default 50%).<br>Needs 'Metronome tick' on and audible sound effects.", position = 4, section = S_FINETUNING)
	@Units(PERCENT)
	@Range(min = 0, max = 100)
	default int tickVolume()
	{
		return 50;
	}

	@ConfigItem(keyName = "tockVolume", name = "Metronome tock volume",
				description = "Tock sound volume from 0 to 100% (default 0%).<br>Needs 'Metronome tock' on and audible sound effects.", position = 5, section = S_FINETUNING)
	@Units(PERCENT)
	@Range(min = 0, max = 100)
	default int tockVolume()
	{
		return 0;
	}

	@ConfigItem(keyName = "groupOrbs", name = "Move orbs as a group",
				description = "Alt-drag all orbs together (default on) or, switched off, each on its own. Resizable mode only: fixed mode keeps the game's orbs.", position = 3)
	default boolean
	groupOrbs()
	{
		return true;
	}

	@ConfigItem(keyName = "snapWhenDragging", name = "Snap when dragging",
				description = "Dropped orbs, bars and the minimap line up with nearby edges and orbs (default on). Off: they stay exactly where you let go.", position = 17, section = S_LAYOUT)
	default boolean
	snapWhenDragging()
	{
		return true;
	}

	@ConfigItem(keyName = "orbEnabled_HP", name = "Show hitpoints orb",
				description = "Replaces the game's hitpoints orb (default on). Switch off to use the game's orb.", position = 9, section = S_LAYOUT)
	default boolean
	orbEnabled_HP()
	{
		return true;
	}

	@ConfigItem(keyName = "orbEnabled_PRAYER", name = "Show prayer orb",
				description = "Replaces the game's prayer orb (default on). Switch off to use the game's orb.", position = 10, section = S_LAYOUT)
	default boolean
	orbEnabled_PRAYER()
	{
		return true;
	}

	@ConfigItem(keyName = "orbEnabled_RUN", name = "Show run orb",
				description = "Replaces the game's run orb (default on). Switch off to use the game's orb.", position = 11, section = S_LAYOUT)
	default boolean
	orbEnabled_RUN()
	{
		return true;
	}

	@ConfigItem(keyName = "orbEnabled_SPEC", name = "Show special attack orb",
				description = "Replaces the game's special attack orb (default on). Switch off to use the game's orb.", position = 12, section = S_LAYOUT)
	default boolean
	orbEnabled_SPEC()
	{
		return true;
	}

	@ConfigItem(keyName = "size_HP", name = "Hitpoints orb size",
				description = SIZE_HELP, position = 2, section = S_LAYOUT)
	@Units(PERCENT)
	@Range(min = 50, max = 200)
	default int size_HP()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_PRAYER", name = "Prayer orb size",
				description = SIZE_HELP, position = 3, section = S_LAYOUT)
	@Units(PERCENT)
	@Range(min = 50, max = 200)
	default int size_PRAYER()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_RUN", name = "Run orb size",
				description = SIZE_HELP, position = 4, section = S_LAYOUT)
	@Units(PERCENT)
	@Range(min = 50, max = 200)
	default int size_RUN()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_SPEC", name = "Special attack orb size",
				description = SIZE_HELP, position = 5, section = S_LAYOUT)
	@Units(PERCENT)
	@Range(min = 50, max = 200)
	default int size_SPEC()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_COMPASS", name = "Compass orb size",
				description = SIZE_HELP, position = 6, section = S_LAYOUT)
	@Units(PERCENT)
	@Range(min = 50, max = 200)
	default int size_COMPASS()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_WORLD_MAP", name = "World map layout size",
				description = SPACE_HELP, position = 7, section = S_LAYOUT)
	@Units(PERCENT)
	@Range(min = 50, max = 200)
	default int size_WORLD_MAP()
	{
		return 100;
	}

	@ConfigItem(keyName = "size_XP_ORB", name = "XP layout size",
				description = SPACE_HELP, position = 8, section = S_LAYOUT)
	@Units(PERCENT)
	@Range(min = 50, max = 200)
	default int size_XP_ORB()
	{
		return 100;
	}

	@ConfigItem(keyName = "orbEnabled_COMPASS", name = "Show compass orb",
				description = "Moves and styles the compass with the other orbs (default on). Switch off for the game's compass.", position = 13, section = S_LAYOUT)
	default boolean
	orbEnabled_COMPASS()
	{
		return true;
	}

	@ConfigItem(hidden = true, keyName = "orbEnabled_WORLD_MAP", name = "Show world map orb",
				description = LEGACY_MOVE, position = 14, section = S_LAYOUT)
	default boolean
	orbEnabled_WORLD_MAP()
	{
		return true;
	}

	@ConfigItem(hidden = true, keyName = "orbEnabled_XP_ORB", name = "Show XP orb",
				description = LEGACY_MOVE, position = 15, section = S_LAYOUT)
	default boolean
	orbEnabled_XP_ORB()
	{
		return true;
	}

	@ConfigItem(keyName = "noClickThrough", name = "Stop clicks passing through",
				description = "Blocks clicks in the empty corners of Rings and Classic (default on). All looks always block missed clicks inside the orb.", position = 18, section = S_LAYOUT)
	default boolean
	noClickThrough()
	{
		return true;
	}

	@ConfigItem(keyName = "minimapToggleKey", name = "Minimap toggle key",
				description = "Shows or hides the minimap (default unset). Use a function key or a shortcut with Ctrl or Alt so it works alongside chat.", position = 2, section = S_MINIMAP)
	default Keybind
	minimapToggleKey()
	{
		return Keybind.NOT_SET;
	}

	@ConfigItem(keyName = "minimapToggleMenu", name = "Right-click Show/Hide minimap",
				description = "Adds Show or Hide minimap to each ring's and control's right-click menu (default on).", position = 3, section = S_MINIMAP)
	default boolean
	minimapToggleMenu()
	{
		return true;
	}

	@ConfigItem(keyName = "minimapToggleButton", name = "Minimap eye button",
				description = "In resizable mode, adds a clickable eye beside the minimap if there is room (default off). Click it to show or hide the map.", position = 4, section = S_MINIMAP)
	default boolean
	minimapToggleButton()
	{
		return false;
	}

	@ConfigItem(keyName = "hideWithSidePanel", name = "Hide orbs with the side panel",
				description = "Hides orbs with the side panel in resizable modern (default off). Orbs stay at low hitpoints or prayer, while praying and after a hit.", position = 19, section = S_LAYOUT)
	default boolean
	hideWithSidePanel()
	{
		return false;
	}

	@ConfigItem(keyName = "hideWhenIdle", name = "Hide orbs when idle",
				description = "Hides orbs and bars when full, out of combat or both (default Never). Warnings, active prayers, the mouse or Alt bring them back.", position = 20, section = S_LAYOUT)
	default HideIdle
	hideWhenIdle()
	{
		return HideIdle.NEVER;
	}

	@ConfigItem(keyName = "hideIdleDelay", name = "Idle after combat",
				description = "Game ticks after the last hit you gave or took before orbs hide, 0 to 100 (default 10).<br>Needs 'Hide orbs when idle' out of combat.", position = 21, section = S_LAYOUT)
	@Units(TICKS)
	@Range(min = 0, max = 100)
	default int hideIdleDelay()
	{
		return 10;
	}

	@ConfigItem(keyName = "detachedMinimap", name = "Detached minimap",
				description = "Alt-drag the minimap and its buttons anywhere in resizable mode; Alt + right-click puts it back (default on).", position = 5, section = S_MINIMAP)
	default boolean
	detachedMinimap()
	{
		return true;
	}

	@ConfigItem(keyName = "dimWhenOff", name = "Dim when switched off",
				description = "Dims inactive prayer and run orbs, including their numbers (default on). In Classic, only the numbers and the run ring dim.", position = 30, section = S_LOOK)
	default boolean
	dimWhenOff()
	{
		return true;
	}

	@ConfigItem(keyName = "showNumber_HP", name = "Number in hitpoints orb",
				description = "Shows the hitpoints number inside the orb (default on).", position = 14, section = S_LOOK)
	default boolean
	showNumber_HP()
	{
		return true;
	}

	@ConfigItem(keyName = "showNumber_PRAYER", name = "Number in prayer orb",
				description = "Shows prayer points and lets the second line appear (default on).", position = 15, section = S_LOOK)
	default boolean
	showNumber_PRAYER()
	{
		return true;
	}

	@ConfigItem(keyName = "showNumber_RUN", name = "Number in run orb",
				description = "Shows run energy, or the run time, in the orb (default on).", position = 16, section = S_LOOK)
	default boolean
	showNumber_RUN()
	{
		return true;
	}

	@ConfigItem(keyName = "showNumber_SPEC", name = "Number in special attack orb",
				description = "Shows special attack energy and lets its second line appear (default on).", position = 17, section = S_LOOK)
	default boolean
	showNumber_SPEC()
	{
		return true;
	}

	@ConfigItem(keyName = "showPercent", name = "Add % to run and special attack",
				description = "Adds a % sign to the run and special attack energy numbers (default off).", position = 18, section = S_LOOK)
	default boolean
	showPercent()
	{
		return false;
	}

	@ConfigItem(keyName = "opacity", name = "Opacity",
				description = "How solid orbs, bars and our compass are, 20 to 100% (default 100%). Numbers and orbs low, poisoned, armed or pointed at stay solid.", position = 4, section = S_LOOK)
	@Units(PERCENT)
	@Range(min = 20, max = 100)
	default int opacity()
	{
		return 100;
	}

	@ConfigItem(keyName = "numberSize", name = "Number size",
				description = "Small, Normal (default) or Large. Small needs an orb size of 200%; a Large number that does not fit gets less large.", position = 19, section = S_LOOK)
	default NumberSize
	numberSize()
	{
		return NumberSize.NORMAL;
	}

	@ConfigItem(keyName = "numberPlace", name = "Number place",
				description = "Inside (default), or Above, Below, Left or Right of the orb or bar. Without room there the number stays inside; nothing moves.", position = 20, section = S_LOOK)
	default NumberPlace
	numberPlace()
	{
		return NumberPlace.INSIDE;
	}

	@ConfigItem(keyName = "restorePreview", name = "Restore preview",
				description = "Hover food or a potion in the inventory and the orb or bar shows, in a lighter colour, how far it would fill you (default off).", position = 34, section = S_LOOK)
	default boolean
	restorePreview()
	{
		return false;
	}

	@ConfigItem(keyName = "look", name = "Look",
				description = "Choose Rings (default), Classic with the game's orb artwork, Square, Rounded Square or Bars.", position = 1)
	default OrbLook
	look()
	{
		return OrbLook.RINGS;
	}

	@ConfigItem(keyName = "ringThickness", name = "Ring thickness",
				description = "Thin, Normal (default) or Thick for Rings, Square and Rounded Square; the orb size stays. Bars use their width settings.", position = 0, section = S_LOOK)
	default RingThickness
	ringThickness()
	{
		return RingThickness.NORMAL;
	}

	@ConfigItem(keyName = "rim", name = "Rim",
				description = "Dark (default), Silver or None for orbs and bars, but not Classic orbs, and for the compass in every look.", position = 1, section = S_LOOK)
	default RimStyle
	rim()
	{
		return RimStyle.DARK;
	}

	@ConfigItem(keyName = "compassFace", name = "Compass face",
				description = "Needle (default), Letters ring or Game image in the square looks. Game's own shows the real one, packs too, in every look at one size.", position = 2, section = S_LOOK)
	default CompassFace
	compassFace()
	{
		return CompassFace.NEEDLE;
	}

	@ConfigItem(keyName = "quickBars", name = "Quick bars",
				description = "Bars round the inventory at once. Off (default) returns what you had.", position = -1, section = S_BARS)
	default QuickBars
	quickBars()
	{
		return QuickBars.OFF;
	}

	@ConfigItem(keyName = "barDirection_HP", name = "Hitpoints bar direction",
				description = "Default (default) stands the hitpoints bar up" + TURN_HELP, position = 0, section = S_BARS)
	default BarDirection
	barDirection_HP()
	{
		return BarDirection.DEFAULT;
	}

	@ConfigItem(keyName = "barLength_HP", name = "Hitpoints bar length",
				description = "Length of the hitpoints" + LENGTH_HELP, position = 1, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 30, max = 400)
	default int barLength_HP()
	{
		return 100;
	}

	@ConfigItem(keyName = "barWidth_HP", name = "Hitpoints bar width",
				description = "Thickness of the hitpoints" + WIDTH_HELP + "(default 20).", position = 2, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 6, max = 80)
	default int barWidth_HP()
	{
		return 20;
	}

	@ConfigItem(keyName = "barBeside_HP", name = "Hitpoints beside the inventory",
				description = BESIDE_HELP, position = 3, section = S_BARS)
	default InventorySide
	barBeside_HP()
	{
		return InventorySide.OFF;
	}

	@ConfigItem(keyName = "barDirection_PRAYER", name = "Prayer bar direction",
				description = "Default (default) stands the prayer bar up" + TURN_HELP, position = 10, section = S_BARS)
	default BarDirection
	barDirection_PRAYER()
	{
		return BarDirection.DEFAULT;
	}

	@ConfigItem(keyName = "barLength_PRAYER", name = "Prayer bar length",
				description = "Length of the prayer" + LENGTH_HELP, position = 11, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 30, max = 400)
	default int barLength_PRAYER()
	{
		return 100;
	}

	@ConfigItem(keyName = "barWidth_PRAYER", name = "Prayer bar width",
				description = "Thickness of the prayer" + WIDTH_HELP + "(default 20).", position = 12, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 6, max = 80)
	default int barWidth_PRAYER()
	{
		return 20;
	}

	@ConfigItem(keyName = "barBeside_PRAYER", name = "Prayer beside the inventory",
				description = BESIDE_HELP, position = 13, section = S_BARS)
	default InventorySide
	barBeside_PRAYER()
	{
		return InventorySide.OFF;
	}

	@ConfigItem(keyName = "barDirection_RUN", name = "Run bar direction",
				description = "Default (default) lays the run bar flat" + TURN_HELP, position = 20, section = S_BARS)
	default BarDirection
	barDirection_RUN()
	{
		return BarDirection.DEFAULT;
	}

	@ConfigItem(keyName = "barLength_RUN", name = "Run bar length",
				description = "Length of the run" + LENGTH_HELP, position = 21, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 30, max = 400)
	default int barLength_RUN()
	{
		return 100;
	}

	@ConfigItem(keyName = "barWidth_RUN", name = "Run bar width",
				description = "Thickness of the run" + WIDTH_HELP + "(default 16).", position = 22, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 6, max = 80)
	default int barWidth_RUN()
	{
		return 16;
	}

	@ConfigItem(keyName = "barBeside_RUN", name = "Run beside the inventory",
				description = BESIDE_HELP, position = 23, section = S_BARS)
	default InventorySide
	barBeside_RUN()
	{
		return InventorySide.OFF;
	}

	@ConfigItem(keyName = "barDirection_SPEC", name = "Special attack bar direction",
				description = "Default (default) lays the special attack bar flat" + TURN_HELP, position = 30, section = S_BARS)
	default BarDirection
	barDirection_SPEC()
	{
		return BarDirection.DEFAULT;
	}

	@ConfigItem(keyName = "barLength_SPEC", name = "Special attack bar length",
				description = "Length of the special attack" + LENGTH_HELP, position = 31, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 30, max = 400)
	default int barLength_SPEC()
	{
		return 100;
	}

	@ConfigItem(keyName = "barWidth_SPEC", name = "Special attack bar width",
				description = "Thickness of the special attack" + WIDTH_HELP + "(default 16).", position = 32, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 6, max = 80)
	default int barWidth_SPEC()
	{
		return 16;
	}

	@ConfigItem(keyName = "barBeside_SPEC", name = "Special attack beside the inventory",
				description = BESIDE_HELP, position = 33, section = S_BARS)
	default InventorySide
	barBeside_SPEC()
	{
		return InventorySide.OFF;
	}

	@ConfigItem(keyName = "barsShareSide", name = "Share the side",
				description = "Bars at one side of the inventory share its length (default on). Off: they stand next to each other, each at full length.", position = 40, section = S_BARS)
	default boolean
	barsShareSide()
	{
		return true;
	}

	@ConfigItem(keyName = "railSide_HP", name = "Hitpoints bar rail side",
				description = "Side of the hitpoints" + VERTICAL_HELP, position = 5, section = S_BARS)
	default RailSide
	railSide_HP()
	{
		return RailSide.LEFT;
	}

	@ConfigItem(keyName = "railGap_HP", name = "Hitpoints bar rail gap",
				description = "Clear space between the hitpoints" + RAIL_HELP, position = 6, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 0, max = 10)
	default int
	railGap_HP()
	{
		return 1;
	}

	@ConfigItem(keyName = "railSide_PRAYER", name = "Prayer bar rail side",
				description = "Side of the prayer" + VERTICAL_HELP, position = 15, section = S_BARS)
	default RailSide
	railSide_PRAYER()
	{
		return RailSide.LEFT;
	}

	@ConfigItem(keyName = "railGap_PRAYER", name = "Prayer bar rail gap",
				description = "Clear space between the prayer" + RAIL_HELP, position = 16, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 0, max = 10)
	default int
	railGap_PRAYER()
	{
		return 1;
	}

	@ConfigItem(keyName = "railSide_RUN", name = "Run bar rail side",
				description = "Side of the run" + HORIZONTAL_HELP, position = 25, section = S_BARS)
	default RailSide
	railSide_RUN()
	{
		return RailSide.BOTTOM;
	}

	@ConfigItem(keyName = "railGap_RUN", name = "Run bar rail gap",
				description = "Clear space between the run" + RAIL_HELP, position = 26, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 0, max = 10)
	default int
	railGap_RUN()
	{
		return 1;
	}

	@ConfigItem(keyName = "railSide_SPEC", name = "Special attack bar rail side",
				description = "Side of the special attack" + HORIZONTAL_HELP, position = 35, section = S_BARS)
	default RailSide
	railSide_SPEC()
	{
		return RailSide.BOTTOM;
	}

	@ConfigItem(keyName = "railGap_SPEC", name = "Special attack bar rail gap",
				description = "Clear space between the special attack" + RAIL_HELP, position = 36, section = S_BARS)
	@Units(PIXELS)
	@Range(min = 0, max = 10)
	default int
	railGap_SPEC()
	{
		return 1;
	}

	@ConfigItem(keyName = "hoverGlow", name = "Hover glow",
				description = "Glows around status orbs and bars under the mouse (default on). The covered shade stays when off.", position = 31, section = S_LOOK)
	default boolean
	hoverGlow()
	{
		return true;
	}

	@ConfigItem(keyName = "overheadIcons", name = "Overhead prayer icons",
				description = "Game (default) or Clean: the same symbol over every player's head without the round badge. Other players see no change.", position = 35, section = S_LOOK)
	default OverheadStyle
	overheadIcons()
	{
		return OverheadStyle.GAME;
	}

	@ConfigItem(keyName = "iconPlace", // was the tick box "showIcons" (moved once, see SuperOrbsPlugin.migrateShowIcons)
				name = "Show orb icons",
				description = "Draws the game's icons in orbs and bars, in the middle or at the top (default off). Not on flat bars under 17 wide; always in Classic.", position = 3, section = S_LOOK)
	default IconPlace iconPlace()
	{
		return IconPlace.OFF;
	}

	@ConfigItem(keyName = "numberLevelColours", name = "Number colours by level",
				description = "Colours the orb numbers by how full their gauges are (default on). Switch off for white numbers.", position = 10, section = S_LOOK)
	default boolean
	numberLevelColours()
	{
		return true;
	}

	@ConfigItem(keyName = "numberColourFull", name = "Full colour",
				description = "The number's colour when the orb is full (default green)." + LEVEL_HELP, position = 11, section = S_LOOK)
	default Color
	numberColourFull()
	{
		return new Color(0x00FF00);
	}

	@ConfigItem(keyName = "numberColourLow", name = "Low colour",
				description = "The number's colour when the orb is empty (default red)." + LEVEL_HELP, position = 12, section = S_LOOK)
	default Color
	numberColourLow()
	{
		return new Color(0xFF0000);
	}

	@ConfigItem(keyName = "numberColourFade", name = "Smooth fade",
				description = "The colour fades smoothly between the full and low colours; off: it changes in three steps (default on)." + LEVEL_HELP, position = 13, section = S_LOOK)
	default boolean
	numberColourFade()
	{
		return true;
	}

	@ConfigItem(keyName = "reducedMotion", name = "Reduced motion",
				description = "Keeps low warnings and reminder pulses steady (default off).", position = 32, section = S_LOOK)
	default boolean
	reducedMotion()
	{
		return false;
	}

	// Colours are independent of the preset.
	@ConfigItem(keyName = "alwaysUseMyColours", name = "Always use my colours",
				description = "Use custom colours even when status colours would show (default off). Warnings then rely on numbers and flashes.", position = 0, section = S_COLOURS)
	default boolean
	alwaysUseMyColours()
	{
		return false;
	}

	@ConfigItem(keyName = "resetColours", name = "Reset colours",
				description = "Switch on to use game colours on all orbs (default off). Your chosen colours are saved for next time.", position = 29, section = S_COLOURS)
	default boolean
	resetColours()
	{
		return false;
	}

	@ConfigItem(keyName = "customHpRingColour", name = "Custom HP ring colour",
				description = "Use your chosen colour for the HP" + RING_HELP, position = 1, section = S_COLOURS)
	default boolean
	customHpRingColour()
	{
		return false;
	}

	@ConfigItem(keyName = "ringColourHp", name = "HP ring colour",
				description = "Colour of the HP ring and its empty part (default #FF0000). Needs 'Custom HP ring colour' on.", position = 2, section = S_COLOURS)
	default Color
	ringColourHp()
	{
		return HP;
	}

	@ConfigItem(keyName = "customHpInnerColour", name = "Custom HP inner colour",
				description = "Use your chosen colour for the HP" + INNER_HELP, position = 3, section = S_COLOURS)
	default boolean
	customHpInnerColour()
	{
		return false;
	}

	@ConfigItem(keyName = "innerColourHp", name = "HP inner colour",
				description = "Colour of the HP inner fill (default #FF0000). Needs 'Custom HP inner colour' on.", position = 4, section = S_COLOURS)
	default Color
	innerColourHp()
	{
		return HP;
	}

	@ConfigItem(keyName = "customPrayerRingColour", name = "Custom Prayer ring colour",
				description = "Use your chosen colour for the Prayer" + RING_HELP, position = 5, section = S_COLOURS)
	default boolean
	customPrayerRingColour()
	{
		return false;
	}

	@ConfigItem(keyName = "ringColourPrayer", name = "Prayer ring colour",
				description = "Colour of the Prayer ring and its empty part (default #12D8FF). Needs 'Custom Prayer ring colour' on.", position = 6, section = S_COLOURS)
	default Color
	ringColourPrayer()
	{
		return PRAYER;
	}

	@ConfigItem(keyName = "customPrayerInnerColour", name = "Custom Prayer inner colour",
				description = "Use your chosen colour for the Prayer" + INNER_HELP, position = 7, section = S_COLOURS)
	default boolean
	customPrayerInnerColour()
	{
		return false;
	}

	@ConfigItem(keyName = "innerColourPrayer", name = "Prayer inner colour",
				description = "Colour of the Prayer inner fill (default #12D8FF). Needs 'Custom Prayer inner colour' on.", position = 8, section = S_COLOURS)
	default Color
	innerColourPrayer()
	{
		return PRAYER;
	}

	@ConfigItem(keyName = "customRunRingColour", name = "Custom Run ring colour",
				description = "Use your chosen colour for the Run" + RING_HELP, position = 9, section = S_COLOURS)
	default boolean
	customRunRingColour()
	{
		return false;
	}

	@ConfigItem(keyName = "ringColourRun", name = "Run ring colour",
				description = "Colour of the Run ring and its empty part (default #F4F4F4). Needs 'Custom Run ring colour' on.", position = 10, section = S_COLOURS)
	default Color
	ringColourRun()
	{
		return RUN;
	}

	@ConfigItem(keyName = "customRunInnerColour", name = "Custom Run inner colour",
				description = "Use your chosen colour for the Run" + INNER_HELP, position = 11, section = S_COLOURS)
	default boolean
	customRunInnerColour()
	{
		return false;
	}

	@ConfigItem(keyName = "innerColourRun", name = "Run inner colour",
				description = "Colour of the Run inner fill (default #F4F4F4). Needs 'Custom Run inner colour' on.", position = 12, section = S_COLOURS)
	default Color
	innerColourRun()
	{
		return RUN;
	}

	@ConfigItem(keyName = "customSpecRingColour", name = "Custom Spec ring colour",
				description = "Use your chosen colour for the Spec" + RING_HELP, position = 13, section = S_COLOURS)
	default boolean
	customSpecRingColour()
	{
		return false;
	}

	@ConfigItem(keyName = "ringColourSpec", name = "Spec ring colour",
				description = "Colour of the Spec ring and its empty part (default #A45CFF). Needs 'Custom Spec ring colour' on.", position = 14, section = S_COLOURS)
	default Color
	ringColourSpec()
	{
		return SPEC;
	}

	@ConfigItem(keyName = "customSpecInnerColour", name = "Custom Spec inner colour",
				description = "Use your chosen colour for the Spec" + INNER_HELP, position = 15, section = S_COLOURS)
	default boolean
	customSpecInnerColour()
	{
		return false;
	}

	@ConfigItem(keyName = "innerColourSpec", name = "Spec inner colour",
				description = "Colour of the Spec inner fill (default #A45CFF). Needs 'Custom Spec inner colour' on.", position = 16, section = S_COLOURS)
	default Color
	innerColourSpec()
	{
		return SPEC;
	}

	@ConfigItem(keyName = "customCompassRingColour", name = "Custom Compass ring colour",
				description = "Use your chosen colour for the Compass frame (default off, game colour).", position = 17, section = S_COLOURS)
	default boolean
	customCompassRingColour()
	{
		return false;
	}

	@ConfigItem(keyName = "ringColourCompass", name = "Compass ring colour",
				description = "Colour of the Compass frame (default #686256). Needs 'Custom Compass ring colour' on.", position = 18, section = S_COLOURS)
	default Color
	ringColourCompass()
	{
		return new Color(0x686256);
	}

	@ConfigItem(keyName = "customCompassInnerColour", name = "Custom Compass inner colour",
				description = "Use your chosen colour for the Compass background behind the game art (default off, game colour).", position = 19, section = S_COLOURS)
	default boolean
	customCompassInnerColour()
	{
		return false;
	}

	@ConfigItem(keyName = "innerColourCompass", name = "Compass inner colour",
				description = "Colour of the Compass background behind the game art (default #686256). Needs 'Custom Compass inner colour' on.", position = 20, section = S_COLOURS)
	default Color
	innerColourCompass()
	{
		return new Color(0x686256);
	}

	@ConfigItem(keyName = "hpColourRamp", name = "Colour by health",
				description = "Hitpoints turn from green to yellow to red as health falls (default off). In Classic only the thin ring does.", position = 9, section = S_HITPOINTS)
	default boolean
	hpColourRamp()
	{
		return false;
	}

	@ConfigItem(keyName = "poisonColour", name = "Poison colour",
				description = "Makes the hitpoints fill green while you are poisoned (default on).", position = 6, section = S_HITPOINTS)
	default boolean
	poisonColour()
	{
		return true;
	}

	@ConfigItem(keyName = "venomColour", name = "Venom colour",
				description = "Changes the hitpoints fill while venom is active (default on).", position = 7, section = S_HITPOINTS)
	default boolean
	venomColour()
	{
		return true;
	}

	@ConfigItem(keyName = "diseaseColour", name = "Disease colour",
				description = "Changes the hitpoints fill while disease is active (default on).", position = 8, section = S_HITPOINTS)
	default boolean
	diseaseColour()
	{
		return true;
	}

	@ConfigItem(keyName = "conditionPatterns", name = "Condition patterns",
				description = "Poison in stripes, venom in dots and disease in lines, not by colour alone (default off).", position = 33, section = S_LOOK)
	default boolean
	conditionPatterns()
	{
		return false;
	}

	@ConfigItem(keyName = "poisonHitLine", name = "Next poison/venom hit line",
				description = "A thin line counts down to the next poison or venom hit once the timing is known (default on).", position = 4, section = S_HITPOINTS)
	default boolean
	poisonHitLine()
	{
		return true;
	}

	@ConfigItem(keyName = "hpRegenLine", name = "Hitpoint regen ring",
				description = "Follows the hitpoint timer, at full health and over-healed too (default on). Off: it shows your hitpoints, and in Classic it goes away.", position = 0, section = S_HITPOINTS)
	default boolean
	hpRegenLine()
	{
		return true;
	}

	@ConfigItem(keyName = "lowHpFlash", name = "Low hitpoints flash",
				description = "Flashes the fill for 3 seconds at low hitpoints and on further drops (default on).<br>Set the level with 'Low hitpoints at'.", position = 0, section = S_ALERTS)
	default boolean
	lowHpFlash()
	{
		return true;
	}

	@ConfigItem(keyName = "lowHpRim", name = "Low hitpoints pulse",
				description = "Pulses red around the orb at low hitpoints (default off).<br>Set the level with 'Low hitpoints at'.", position = 2, section = S_ALERTS)
	default boolean
	lowHpRim()
	{
		return false;
	}

	@ConfigItem(keyName = "lastHit", name = "Show last hit",
				description = "Marks for one game tick what a hit just took from your hitpoints (default off).", position = 5, section = S_HITPOINTS)
	default boolean
	lastHit()
	{
		return false;
	}

	@ConfigItem(keyName = "safetyMarks", name = "Safety marks",
				description = "Marks the threshold of your active Redemption, ring of life or phoenix necklace, named on hover (default off). It promises no rescue.", position = 3, section = S_HITPOINTS)
	default boolean
	safetyMarks()
	{
		return false;
	}

	@ConfigItem(keyName = "hpTooltip", name = "Hitpoints hover tooltip",
				description = "Hover to see poison or venom damage and timing, and when you will gain or lose 1 hitpoint (default off).", position = 10, section = S_HITPOINTS)
	default boolean
	hpTooltip()
	{
		return false;
	}

	@ConfigItem(keyName = "drainLine", name = "Drain progress ring",
				description = "Ring and bar rail count ticks with active prayers and hold while off (default on). Off shows your points; not in Classic.", position = 0, section = S_PRAYER)
	default boolean
	drainLine()
	{
		return true;
	}

	@ConfigItem(keyName = "regenPotionLine", name = "Regen-potion interval line",
				description = "Shows a line to the next point from a prayer regeneration potion while no prayer is active (default on).", position = 6, section = S_PRAYER)
	default boolean
	regenPotionLine()
	{
		return true;
	}

	@ConfigItem(keyName = "prayerKeepColourWhenOn", name = "Keep colour when on",
				description = "The prayer orb keeps its normal colour while a prayer is on. Only the glow shows it is on (default off).", position = 18, section = S_PRAYER)
	default boolean
	prayerKeepColourWhenOn()
	{
		return false;
	}

	@ConfigItem(keyName = "steadyFlickHighlight", name = "Steady highlight while flicking",
				description = "Keeps the prayer orb lit while quick prayers are flicked at least every other tick (default on). It dims within two ticks after you stop.", position = 17, section = S_PRAYER)
	default boolean
	steadyFlickHighlight()
	{
		return true;
	}

	@ConfigItem(keyName = "flickLine", name = "Flick line",
				description = "Sweeps the prayer orb once per game tick while a prayer is active (default on). It stops on the next tick after prayers turn off.", position = 1, section = S_PRAYER)
	default boolean
	flickLine()
	{
		return true;
	}

	@ConfigItem(keyName = "flickLineColour", name = "Flick line colour",
				description = "The colour of the flick line on the prayer orb (default white).<br>Needs 'Flick line' on.", position = 2, section = S_PRAYER)
	default Color
	flickLineColour()
	{
		return Color.WHITE;
	}

	@ConfigItem(keyName = "flickLineAlways", name = "Always show flick line",
				description = "Keeps the flick line moving even with all prayers off (default off).<br>Needs 'Flick line' on.", position = 3, section = S_PRAYER)
	default boolean
	flickLineAlways()
	{
		return false;
	}

	@ConfigItem(keyName = "flickDot", name = "Flick dot",
				description = "A dot at the top of the prayer ring lights at each tick start while praying (default off). Not on Bars, which have the flick line.", position = 4, section = S_PRAYER)
	default boolean
	flickDot()
	{
		return false;
	}

	@ConfigItem(keyName = "doseGhost", name = "Dose ghost line",
				description = "Marks the points you would reach with your best carried prayer-restoring dose, if the whole dose fits (default off).", position = 5, section = S_PRAYER)
	default boolean
	doseGhost()
	{
		return false;
	}

	@ConfigItem(keyName = "lowPrayerFlash", name = "Low prayer flash",
				description = "Flashes for 3 seconds at 'Low prayer at' and again on drops to 3 points or fewer (default on).", position = 10, section = S_ALERTS)
	default boolean
	lowPrayerFlash()
	{
		return true;
	}

	@ConfigItem(keyName = "lowPrayerPulse", name = "Low prayer soft flash",
				description = "Brightens the current fill every two seconds while low, replacing 'Low prayer flash' (default off).", position = 12, section = S_ALERTS)
	default boolean
	lowPrayerPulse()
	{
		return false;
	}

	@ConfigItem(keyName = "lowPrayerRim", name = "Low prayer pulse",
				description = "Pulses red around the orb at low prayer (default off).<br>Set the level with 'Low prayer at'.", position = 13, section = S_ALERTS)
	default boolean
	lowPrayerRim()
	{
		return false;
	}

	@ConfigItem(keyName = "lowHpNotify", name = "Low hitpoints alert",
				description = "Sends a RuneLite notification when hitpoints drop to 'Low hitpoints at' or below (default off).", position = 3, section = S_ALERTS)
	default Notification
	lowHpNotify()
	{
		return Notification.OFF;
	}

	@ConfigItem(keyName = "lowRunNotify", name = "Low run alert",
				description = "Notifies you at 'Low run at' or below. Alerts resume after energy reaches ten points above it or full (default off).", position = 23, section = S_ALERTS)
	default Notification
	lowRunNotify()
	{
		return Notification.OFF;
	}

	@ConfigItem(keyName = "prayerDosePreview", name = "Prayer dose preview",
				description = "Shows how many points your best carried dose would restore and waste on prayer orb hover (default off).", position = 19, section = S_PRAYER)
	default boolean
	prayerDosePreview()
	{
		return false;
	}

	@ConfigItem(keyName = "lowPrayerNotify", name = "Low prayer alert",
				description = "Sends a RuneLite notification on reaching 'Low prayer at' while below full points (default off).", position = 14, section = S_ALERTS)
	default boolean
	lowPrayerNotify()
	{
		return false;
	}

	@ConfigItem(keyName = "quickPrayerReminder", name = "Quick-prayers-off reminder",
				description = "Pulses amber in saved areas while all prayers are off and you have points (default off). Use 'Remind me here' on the prayer orb.", position = 30, section = S_ALERTS)
	default boolean
	quickPrayerReminder()
	{
		return false;
	}

	@ConfigItem(keyName = "reminderTint", name = "Quick-prayers-off screen tint",
				description = "Tints the game view when the quick-prayer reminder is due (default off).<br>Needs 'Quick-prayers-off reminder' on.", position = 31, section = S_ALERTS)
	default boolean
	reminderTint()
	{
		return false;
	}

	@ConfigItem(keyName = "regenPotionReminder", name = "Regen-potion reminder rim",
				description = "Pulses blue while you carry a prayer regeneration potion and none is active (default off). Low prayer and amber pulses take priority.", position = 33, section = S_ALERTS)
	default boolean
	regenPotionReminder()
	{
		return false;
	}

	@ConfigItem(keyName = "regenPotionBanner", name = "Regen-potion reminder text",
				description = "Shows a line of text at the top of the game view when you carry a prayer regeneration potion but none is active (default off).", position = 34, section = S_ALERTS)
	default boolean
	regenPotionBanner()
	{
		return false;
	}

	@ConfigItem(keyName = "prayerTooltip", name = "Prayer hover tooltip",
				description = "Hover for time left, a regeneration potion's time and your prayer bonus (default off). Time only adds your points when the orb shows time.", position = 12, section = S_PRAYER)
	default boolean
	prayerTooltip()
	{
		return false;
	}

	@ConfigItem(keyName = "quickPrayerPreview", name = "Quick prayer preview",
				description = "Hover the prayer orb or bar to see your chosen standard quick prayers (default off).", position = 13, section = S_PRAYER)
	default boolean
	quickPrayerPreview()
	{
		return false;
	}

	@ConfigItem(keyName = "quickPrayerPreviewPlace", name = "Quick prayer preview position",
				description = "Opposite (default) is across the mouse from RuneLite's tooltips, or with them, or in our hover box.<br>Needs 'Quick prayer preview' on.", position = 14, section = S_PRAYER)
	default QuickPreviewPlace
	quickPrayerPreviewPlace()
	{
		return QuickPreviewPlace.OPPOSITE;
	}

	@ConfigItem(keyName = "flickTrainer", name = "Flick trainer",
				description = "Sweep, zone and click marks each tick, not on Bars (default off). Your combo shows instead of the time line, unless that is Time only.", position = 15, section = S_PRAYER)
	default boolean
	flickTrainer()
	{
		return false;
	}

	@ConfigItem(keyName = "metronomeTick", name = "Metronome tick",
				description = "Plays a tick sound just after every game tick, to keep time while flicking (default off).<br>Set the loudness with 'Metronome tick volume'.", position = 35, section = S_ALERTS)
	default boolean
	metronomeTick()
	{
		return false;
	}

	@ConfigItem(keyName = "metronomeTock", name = "Metronome tock",
				description = "Plays a tock sound just before every game tick, to keep time while flicking (default off).<br>Silent until 'Metronome tock volume' is above 0.", position = 36, section = S_ALERTS)
	default boolean
	metronomeTock()
	{
		return false;
	}

	@ConfigItem(keyName = "prayerBar", name = "Prayer bar above player",
				description = "Shows prayer above your character (default off). The bar also follows the flick line or trainer when either is active.", position = 16, section = S_PRAYER)
	default boolean
	prayerBar()
	{
		return false;
	}

	@ConfigItem(keyName = "runRingMode", name = "Run ring",
				description = "Next percent timer (default) tracks the next whole percent. Run energy level tracks energy, and None shows a solid border.", position = 0, section = S_RUN)
	default RunRingMode
	runRingMode()
	{
		return RunRingMode.NEXT_PERCENT;
	}

	@ConfigItem(keyName = "staminaLine", name = "Stamina time ring",
				description = "Shows stamina time left while a dose is active (default on). Uses your Run ring choice otherwise, and None always stays a solid border.", position = 6, section = S_RUN)
	default boolean
	staminaLine()
	{
		return true;
	}

	@ConfigItem(keyName = "runTextMode", name = "Run orb text",
				description = "Percentage (default); Time left adds the run time while you run (on Bars only if wide enough). Time only replaces it, percentage on hover.", position = 5, section = S_RUN)
	default RunTextMode
	runTextMode()
	{
		return RunTextMode.PERCENTAGE;
	}

	@ConfigItem(keyName = "lowRunFlash", name = "Low run flash",
				description = "Flashes the run orb's inside red for 3 seconds once when run energy falls low (default on).<br>Level: 'Low run at'.", position = 20, section = S_ALERTS)
	default boolean
	lowRunFlash()
	{
		return true;
	}

	@ConfigItem(keyName = "lowRunRim", name = "Low run pulse",
				description = "Pulses red around the orb at low run energy (default off).<br>Set the level with 'Low run at'.", position = 22, section = S_ALERTS)
	default boolean
	lowRunRim()
	{
		return false;
	}

	@ConfigItem(keyName = "runTooltip", name = "Run hover tooltip",
				description = "Hover for time to empty while running, to full while resting, stamina time left and your weight (default off).", position = 4, section = S_RUN)
	default boolean
	runTooltip()
	{
		return false;
	}

	@ConfigItem(keyName = "specNotch", name = "Spec cost mark",
				description = "Marks your weapon's known energy cost on the fill (default off).", position = 0, section = S_SPECIAL)
	default boolean
	specNotch()
	{
		return false;
	}

	@ConfigItem(keyName = "specDimBelowCost", name = "Dim below cost",
				description = "Dims the orb when energy is below your weapon's known cost (default on). In Classic, only the number dims.", position = 1, section = S_SPECIAL)
	default boolean
	specDimBelowCost()
	{
		return true;
	}

	@ConfigItem(keyName = "armedHalo", name = "Highlight when spec is on",
				description = "Lights the whole special attack fill and its inner border while special attack is switched on (default on).", position = 2, section = S_SPECIAL)
	default boolean
	armedHalo()
	{
		return true;
	}

	@ConfigItem(keyName = "specRegenLine", name = "Spec regen ring",
				description = "Tracks time to gain 10% energy or shows energy when off (default on). Not in Classic, nor while stacks or charges show.", position = 3, section = S_SPECIAL)
	default boolean
	specRegenLine()
	{
		return true;
	}

	@ConfigItem(keyName = "specSoulStacks", name = "Soulreaper axe soul stacks",
				description = "Adds Soulreaper axe stacks under the energy number, not on flat bars (default on). The ring counts up to 5, but not in Classic.", position = 4, section = S_SPECIAL)
	default boolean
	specSoulStacks()
	{
		return true;
	}

	@ConfigItem(keyName = "specRondache", name = "Rondache charges",
				description = "Adds Rondache charges under the energy number, not on flat bars (default on). The ring shows up to 20 and marks 10, but not in Classic.", position = 5, section = S_SPECIAL)
	default boolean
	specRondache()
	{
		return true;
	}

	@ConfigItem(keyName = "hideSpecWithoutSpecial", name = "Hide when no special",
				description = "Hides the orb for weapons without a special unless you wear a Rondache (default off). Switch off to keep seeing your energy.", position = 6, section = S_SPECIAL)
	default boolean
	hideSpecWithoutSpecial()
	{
		return false;
	}

	@ConfigItem(keyName = "nextSpecial", name = "Time to next special",
				description = "Time until your weapon's special is ready, then how many, as x2 (default off). On Bars only if wide enough.", position = 8, section = S_SPECIAL)
	default boolean
	nextSpecial()
	{
		return false;
	}

	@ConfigItem(keyName = "specTooltip", name = "Special hover tooltip",
				description = "Hover for energy timing and how many special attacks it covers, plus Soulreaper stacks or Rondache charges (default off).", position = 7, section = S_SPECIAL)
	default boolean
	specTooltip()
	{
		return false;
	}

	@ConfigItem(keyName = "hideMinimap", name = "Hide minimap",
				description = "Hides the minimap but keeps its surrounding buttons (default off).", position = 0, section = S_MINIMAP)
	default boolean
	hideMinimap()
	{
		return false;
	}

	@ConfigItem(keyName = "ownPlacesWhileHidden", name = "Own places while hidden",
				description = "A second set of places for orbs and bars while the minimap is hidden (default off). Bars beside the inventory stay there in both.", position = 1, section = S_MINIMAP)
	default boolean
	ownPlacesWhileHidden()
	{
		return false;
	}

	@ConfigItem(keyName = "hideXpOrb", name = "Hide XP orb",
				description = "Hides the XP drops button next to the map (default off).", position = 2, section = S_HIDE)
	default boolean
	hideXpOrb()
	{
		return false;
	}

	@ConfigItem(keyName = "hideWorldMap", name = "Hide world map orb",
				description = "Hides the world map button next to the minimap (default off).", position = 3, section = S_HIDE)
	default boolean
	hideWorldMap()
	{
		return false;
	}

	@ConfigItem(keyName = "hideStore", name = "Hide store orb",
				description = "Hides the game's store orb (default off).", position = 4, section = S_HIDE)
	default boolean
	hideStore()
	{
		return false;
	}

	@ConfigItem(keyName = "hideActivityAdviser", name = "Hide activity adviser orb",
				description = "Hides the game's activity adviser orb (default off).", position = 5, section = S_HIDE)
	default boolean
	hideActivityAdviser()
	{
		return false;
	}

	@ConfigItem(keyName = "hideWiki", name = "Hide wiki button",
				description = "Hides the game's wiki button (default off).", position = 6, section = S_HIDE)
	default boolean
	hideWiki()
	{
		return false;
	}

	@ConfigItem(keyName = "hideCompass", name = "Hide compass",
				description = "Hides the compass and its click area (default off).", position = 7, section = S_HIDE)
	default boolean
	hideCompass()
	{
		return false;
	}

	@ConfigItem(keyName = "hideLogoutX", name = "Hide logout X",
				description = "Hides the logout X in resizable modern mode (default off).", position = 8, section = S_HIDE)
	default boolean
	hideLogoutX()
	{
		return false;
	}

	// ---- Compass (after Compass Quadrants by Puzzle-Drops; same defaults) ----

	@ConfigItem(keyName = "compassWedges", name = "Click a wedge to face it",
				description = "Left-click a quarter of the compass ring to face that way; right-click keeps all four (default off).", position = 0, section = S_COMPASS)
	default boolean
	compassWedges()
	{
		return false;
	}

	@ConfigItem(keyName = "compassWedgesFollow", name = "Wedges follow the compass",
				description = "The quarters turn with the compass (default on); off: north on top and a mark for true north.<br>Needs 'Click a wedge to face it' on.", position = 1, section = S_COMPASS)
	default boolean
	compassWedgesFollow()
	{
		return true;
	}

	@ConfigItem(keyName = "compassWedgeGuides", name = "Wedge lines",
				description = "When to draw the lines between the quarters: Always, On hover or Never (default).<br>Needs 'Click a wedge to face it' on.", position = 2, section = S_COMPASS)
	default WedgeGuides
	compassWedgeGuides()
	{
		return WedgeGuides.NEVER;
	}

	@ConfigItem(keyName = "compassWedgeShade", name = "Shade the hovered wedge",
				description = "Shades the quarter a left click would face (default on).<br>Needs 'Click a wedge to face it' on.", position = 3, section = S_COMPASS)
	default boolean
	compassWedgeShade()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "compassWedgeLineColour", name = "Wedge line colour",
				description = "Colour of the 'Wedge lines' (default white, partly see-through).", position = 4, section = S_COMPASS)
	default Color
	compassWedgeLineColour()
	{
		return new Color(0xC8FFFFFF, true);
	}

	@Alpha
	@ConfigItem(keyName = "compassWedgeShadeColour", name = "Wedge shade colour",
				description = "Colour of 'Shade the hovered wedge' (default white, partly see-through).", position = 5, section = S_COMPASS)
	default Color
	compassWedgeShadeColour()
	{
		return new Color(0xC8FFFFFF, true);
	}

	@ConfigItem(keyName = "compassAllLetters", name = "All four letters",
				description = "Draws N, E, S and W on the compass instead of the lone N (default on).", position = 6, section = S_COMPASS)
	default boolean
	compassAllLetters()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "compassNorthLetterColour", name = "North letter colour",
				description = "Colour of the N (default #640000). The dark square faces keep their light letters until you change it.", position = 7, section = S_COMPASS)
	default Color
	compassNorthLetterColour()
	{
		return new Color(0xFF640000, true);
	}

	@Alpha
	@ConfigItem(keyName = "compassLetterColour", name = "Other letter colour",
				description = "Colour of the E, S and W (default #000000). The dark square faces keep their light letters until you change it.", position = 8, section = S_COMPASS)
	default Color
	compassLetterColour()
	{
		return new Color(0xFF000000, true);
	}

	@Alpha
	@ConfigItem(keyName = "compassNorthMarkColour", name = "North mark colour",
				description = "Colour of the rim mark for true north while the wedges stay still (default red).", position = 9, section = S_COMPASS)
	default Color
	compassNorthMarkColour()
	{
		return new Color(0xFFFF0000, true);
	}
}
