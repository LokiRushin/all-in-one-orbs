# All-in-One Orbs

Four orbs show your hitpoints, prayer, run energy and special attack energy. The fill and number follow the game.
Rings, Square and Rounded Square can show a timer around the edge. Classic uses the game's artwork and also
shows the hitpoint and run rings.

| Orb | What the ring shows |
| --- | --- |
| Hitpoints | Time to the next hitpoint change. The clock also runs at full health and counts down while a boost wears off. |
| Prayer | Progress toward losing your next prayer point while a prayer is on. Full and dim with prayers off at the default settings. |
| Run | Choose the next percent timer, run energy level, or a solid border with an empty centre. Stamina can override either active gauge. |
| Special attack | Progress to the next 10% of special attack energy. Soulreaper stacks or Rondache charges take precedence when enabled. |

The hitpoint and special attack rings advance each game tick. The poison line appears after the first observed
poison or venom hit. Low hitpoints, prayer and run flash the **inside** of the orb. Click quick prayers, run or the
special attack as usual. The game’s buttons and right-click options still work under the rings.

![The four orbs as rounded squares next to the minimap](docs/rings.png)

## Getting started

Nothing needs setting up. The top of the settings panel holds the four everyday choices:

- **Preset** applies the **Minimal** (default), **PvM** or **Everything** settings. Editing a preset setting in
  this panel switches to **Custom**. The minimap shortcuts leave the preset label alone.
- **UI scale** runs from 60 to 200%. Hover a larger status orb to see its marked click area.
- With **Move orbs as a group** off, each orb can have its own size as a share of UI scale: **Hitpoints orb size**,
  **Prayer orb size**, **Run orb size**, **Special attack orb size**, **Compass orb size** and **World map orb size**
  (50 to 200%, default 100%; the result stays within 60 to 200%).
- **Arrangement** offers a row, column, 2×2 grid or arc when you group the orbs in resizable mode.
- **Number colours by level** changes the numbers from green through yellow to red as the orbs empty.

**Minimal** gives the rings, timers, low flashes, poison, venom and disease colours, and the flick line. **PvM** adds
the **Flick dot**, **Dose ghost line**, **Spec cost mark**, **Regen-potion reminder rim** and hover boxes with
**Quick prayers in the tooltip**. **Everything** also adds the *Time left* prayer line, **Low prayer notification**
and **Quick-prayers-off reminder**. The trainer, metronome, prayer bar, screen tint and reminder text are optional.

Hold Alt and drag to move the orbs together in resizable mode. Switch off **Move orbs as a group** to drag
individual orbs in fixed or resizable mode. Dropping on another orb moves the dragged orb to the nearest clear spot. Set **Gap** to 0 to let single orbs touch. Alt-right-click a single orb to reset its position.

## Settings

Every setting has a tooltip that says what it does and its default. The sections start collapsed.

| Section | What is in it |
| --- | --- |
| Layout | **Move orbs as a group**, **Order** and **Gap**. Which orbs to replace, including **Show compass orb** and **Show world map orb**. **Stop clicks passing through**. **Right-click Toggle minimap**, **Minimap toggle key** and **Minimap eye button**. **Hide orbs with the side panel** and **Detached minimap**. |
| Look | Choose Rings, Classic, Square or Rounded Square. Rings and both square looks support **Ring thickness** and **Rim** (Dark, Silver or None). The square looks draw their own compass, chosen with **Compass face** (Needle or Letters ring). **Full colour**, **Low colour** and **Smooth fade** for the numbers. **Show percent instead of number**, **Dim when switched off**, **Show orb icons** and **Reduced motion**. |
| Hitpoints | **Hitpoint regen ring**, **Low hitpoints flash** with **Low hitpoints at**, an optional pulse, the **Next poison/venom hit line**, poison, venom and disease colours, **Colour by health** and the **Hitpoints hover tooltip**. |
| Prayer | **Drain progress ring**, **Steady highlight while flicking**, **Flick line** (colour, always on), **Flick dot**, **Dose ghost line**, **Regen-potion interval line**, **Prayer time line**, **Low prayer flash** with **Low prayer at**, an optional pulse, the **Prayer hover tooltip** with **Quick prayers in the tooltip**, the **Flick trainer** and the **Prayer bar above player**. |
| Run | **Run ring**, **Stamina time ring**, **Low run flash** with **Low run at**, an optional pulse and the **Run hover tooltip**. |
| Special attack | **Spec cost mark**, **Dim below cost**, **Highlight when spec is on**, **Spec regen ring**, **Soulreaper axe soul stacks**, **Rondache charges**, **Hide when no special** and the **Special hover tooltip**. |
| Colours | Choose separate ring and inner colours for each orb and enable either one. **Always use my colours** gives enabled choices priority over status colours. **Reset colours** switches every custom colour off and keeps the saved picks. |
| Alerts & sounds | **Low prayer notification**, **Quick-prayers-off reminder** with its **Quick-prayers-off screen tint**, the **Regen-potion reminder rim** and **Regen-potion reminder text**, and the **Metronome tick** and **Metronome tock**. |
| Hide game parts | Hide the minimap, the XP, world map, store and activity adviser orbs, the wiki button, the compass or the logout X (resizable modern). |
| Fine tuning | Numbers few people change: the reminder delay, the flick trainer's zone and click latency, and the metronome volumes. |

### Prayer helpers

- **Flick line**: a line sweeps across the prayer orb once per game tick while you pray. **Flick dot**: a dot at the
  top of the ring lights at the start of each tick.
- **Prayer time line** shows the estimated time left or the ticks to your next lost point while you pray and the
  prayer number is visible. Existing profiles with *Small second line* enabled in Points mode migrate to *Time left*. When the text can't fit inside
  the orb, it appears below it if there is room. *Time only* shows the countdown as the main number, for example
  4:32 or 0:45. Hover to see your points. The orb shows points when no prayer is draining or time left is unknown.
- **Dose ghost line**: a faint line in the fill shows where one dose of the prayer potion you carry would take you,
  when the whole dose fits.
- **Flick trainer** (practice aid): a hand sweeps round the prayer ring each tick, with a target zone and a mark for
  each click. Your combo shows in the second line, in place of the time while it runs. A tick counts when you click exactly twice in the
  zone and the prayer is on afterwards (off, then on again, as a 1-tick flick is done). The trainer measures your
  world's real tick length (about 606 to 618 ms, not exactly 600). Set **Flick trainer click latency** to your ping.
- **Metronome tick** and **Metronome tock**: a sound just after and just before every game tick. The tock volume starts at 0.
- **Prayer bar above player**: a small prayer bar over your character.
- **Quick-prayers-off reminder** pulses amber in an area you saved when all prayers are off, you have prayer
  points and the delay has passed. Right-click the prayer orb and pick **Remind me here** to save the area.
  Use `Stop reminding here` to remove it. The red low-prayer pulse takes priority over the amber reminder.
- **Regen-potion reminder rim** and **Regen-potion reminder text**: a soft rim, or a line of text at the top of the screen, while you carry a
  prayer regeneration potion and none is active.

<!-- Screenshot: prayer orb with the flick line, the dose ghost line and the extra line at 150 %. -->

### Energy gauges

- **Run ring** defaults to *Next percent timer*. Select *Run energy level* to track your current energy or *None*
  for a solid border with no energy fill. **Stamina time ring** shows the dose timer over either active gauge.
- **Highlight when spec is on** lights the special attack orb’s entire fill and inner border with a steady purple
  highlight. **Hide when no special** brings the orb back as soon as you equip a weapon or shield with an orb special.

### Hover boxes

Rest the mouse on an orb for half a second. Hitpoints shows poison or venom damage and timing, and when you will
gain or lose a hitpoint. Prayer shows time left at the current drain rate and your equipment's prayer bonus, with
standard quick-prayer icons if enabled. Run shows the time to empty at the current running rate, the time to fill
while resting, and your weight. Special attack shows how many attacks your energy covers, when more energy is due,
and any Soulreaper stacks or Rondache charges. Approximate readings say **(estimate)**. A clock the plugin has yet
to time shows **?**.

The box appears only when there is room on screen clear of the orbs and their labels. It stays hidden while a game
menu is open, while your hitpoints are low or you were just hit, and after clicking the orb until you move off it.

<!-- Screenshot: the run orb's hover box. -->

### Minimap

Set **Minimap toggle key**, use **Toggle minimap** in an orb's right-click menu or enable the **Minimap eye button**
to hide or show the map. In resizable mode, **Detached minimap** lets you Alt-drag the visible map and its buttons as
one block. Dragged orbs, groups and the detached minimap follow the nearest canvas edge or centre on each axis.
When the canvas shrinks, they move into view and return to their saved spots when there is room again.

**Show compass orb** and **Show world map orb** are on by default. Both use the current Look, Rim and UI scale.
They stay available with **Hide minimap** on. In a resizable group, use `COMPASS` and `WORLD_MAP` in **Order**.
In single mode each control has its own saved position for the current profile and window mode. Alt-right-click
returns it to its place by the minimap. **Hide compass** and **Hide world map orb** hide the corresponding control.

Left-click the compass to face north. Its needle and letters follow the camera, and the game supplies the right-click
directions. The globe opens the world map. Its menu keeps the floating and fullscreen options the game offers.
When an orb cannot be placed or drawn, the original game control takes over.

In resizable modern,
**Hide orbs with the side panel** hides the rings while the side panel is closed, but never while your hitpoints are
low or you were hit in the last 10 ticks. Do not rely on it in dangerous content.

<!-- Screenshot: detached minimap with the rings arranged in an arc. -->

Custom ring colours shade the unfilled ring. The hover glow uses the custom ring colour, or the custom inner colour
when that is the only one enabled. Custom inner colours shade the disc and tint the Classic fill sprites. For the compass and world map, the choices colour the frame and the background
behind the game art. Number colours by level still work, with a contrasting outline on custom inner colours.

Game status colours normally take priority for poison, venom, disease, low-level warnings, stamina, quick prayers
and the spec-on highlight. With **Always use my colours** enabled, rely on the numbers and flashes for warnings.

## Safety

- The number in each status orb is read from the game every frame. It is never smoothed, guessed or animated, and the fill
  and low warnings use the same value. Prayer’s *Time only* choice shows the estimated countdown in the orb and
  puts the current points in the hover box.
- The game's own orbs are only hidden while the rings drew correctly and their click areas check out. If drawing or
  placement fails, or the plugin is turned off, the game's own orbs come back. During a drawing failure, a native status
  orb takes the last usable dragged position when its click target fits.
- A left click inside an orb either reaches the game's button or is blocked, so it never walks you somewhere.
  For the square looks, this protection follows the visible base shape. For Rings and Classic, **Stop clicks passing through**
  (on by default) also blocks the empty corners. Our right-click entries are only
  added; the game's own options stay as they are.
- No hotkey or menu entry of this plugin does anything in the game: the minimap key and **Toggle minimap** only flip
  the **Hide minimap** setting, and **Remind me here** only saves a place.
- Hover boxes mark estimated timings and show **?** when the phase is unknown.
- The metronome plays the game's own sound effects and does not change your sound settings. The plugin starts no
  extra threads.

## Conflicts

RuneLite treats **Compact Orbs**, **Interface Layout**, **Orb Hider**, **Movable Orbs**, **Orb Only**, **Orb Mover**
and **Click Minimap Orbs** as conflicts. If a conflicting plugin is enabled at runtime, or if **Minimap Customizer**
is enabled, All-in-One Orbs hands back the game's orbs and minimap and posts a chat message. Other plugins that draw next to the game's orbs (regen meters, spec or prayer timers, quick
prayer previews) may draw in the wrong place; this plugin covers what they do, so turn their orb parts off. That
includes two parts of RuneLite itself: the Regeneration Meter plugin and the Prayer plugin's "Prayer flick
location" when it is set to the prayer orb. While this plugin draws the prayer orb, it takes the Prayer plugin's
orb flick marker out of RuneLite's overlay list (it would follow the moved game orb, not the ring) and puts the same
marker back the moment the game's prayer orb returns or this plugin is turned off. The Prayer plugin's prayer bar
marker is never touched.

## Credits

- `WidgetBoundsExpander` (keeps the game's own orbs clickable under the rings) is adapted from the Interface Layout
  plugin (by wukuna), using its WidgetBoundsExpander, WidgetStateStore and WidgetGeometry, BSD 2-Clause, copyright (c)
  2018 Tomas Slusny, 2025 its-cue, 2025 Richardant, 2016-2017 Adam, 2026 Frederick Campbell, 2026 wukuna. The licence
  text is in the file header.
- The flick line's sweep formula (x = cx - r cos(pi t), half-height r sin(pi t)) follows the core RuneLite
  `PrayerFlickOverlay`, BSD 2-Clause, copyright (c) Adam and RuneLite contributors; implemented here on our pixel grid.
  Only the formula was reused.
- The minimap toggle (a hotkey plus a "Toggle minimap" menu entry with a click handler; `MinimapToggle`), the compass
  and Logout-X widget ids (`GameParts`) and the side-panel signal (variable -1 = closed, modern layout test, cutscene
  skip; `SuperOrbsPlugin.sidePanelClosed`) follow Compact Orbs by its-cue, BSD 2-Clause, copyright (c) 2025 cue. No
  code is copied, only ids and ideas. The hotkey's typing guard (focused input field, chat-box dialog, world map
  search, the "Press Enter to Chat..." lock) follows the core Key Remapping plugin, BSD 2-Clause, copyright (c) 2018
  Adam, 2018 Abexlry and RuneLite contributors.
- The detached minimap (`DetachedMinimap`, `MinimapBlockOverlay`) moves the game's own minimap container with a
  forced position, as RuneLite's `WidgetOverlay` does (BSD 2-Clause, copyright (c) 2018 Tomas Slusny; seen through
  Compact Orbs' `DetachedMinimap`); gives each part of the block no click-through, as Interface Layout's
  `FreePositionController.moveWidget` and `MinimapClickProtection` do (BSD 2-Clause, copyright (c) 2018 Tomas Slusny,
  2025 its-cue, 2025 Richardant, 2016-2017 Adam, 2026 Frederick Campbell, 2026 wukuna); and takes RuneLite's own
  minimap overlays out while it is on, then puts them back, and skips the minimised minimap, as Compact Orbs'
  `DetachedHandler` does (BSD 2-Clause, copyright (c) 2025 cue). The licence text is in the file header. While
  "Detached minimap" is on, RuneLite's own movable-minimap overlay is suspended; it comes back (with any spot you gave
  it) when the option is off, in fixed mode, with the minimap minimised, or when the plugin stops.
- Special attack costs (`SpecCosts`, for the cost mark) come from the game's own spec item data, enum 906, read as
  Compact Orbs' spec tracker does (`getIntValue(id)`; BSD 2-Clause, copyright (c) 2025 cue); Click Minimap Orbs uses
  the same enum (BSD 2-Clause, copyright (c) 2023 Macweese). No code is copied.
- The game data behind the orbs (`VitalsCollector`) follows core RuneLite's `RegenMeterPlugin` for the hitpoint and
  special attack regeneration clocks (Rapid Heal restart, Lightbearer shift, clock held while full) and core
  `TimersAndBuffsPlugin` for the stamina duration (both BSD 2-Clause; copyright (c) Sean Dewar, Abex, Zimaya and Adam
  for `RegenMeterPlugin`, and Seth, Jordan Atwood and winterdaze for `TimersAndBuffsPlugin`, with RuneLite
  contributors), Prayer Regeneration Helper for the 12-tick potion interval (BSD 2-Clause, copyright (c) 2021
  Supalosa) and Prayer Drain Timer for the drain flick rule (here at tick level: a prayer on for one tick only drains
  nothing; a flick inside one tick is not seen) and the death restore (BSD 2-Clause, copyright (c) 2018 Raqes, 2026
  JarateKing). No code is copied; the drain effect table (`PrayerDrainTable`) is adapted from Prayer Drain Timer and
  credited in its file header.
- The spec orb's Soulreaper axe soul stacks and Rondache charges follow the idea and item ids of Soulreaper Axe QoL
  (BSD 2-Clause, copyright (c) 2024 seacelery) and Compact Orbs' spec tracker (BSD 2-Clause, copyright (c) 2025 cue);
  no code is copied.
- The prayer dose ghost (`DoseGhost`) uses core RuneLite's Prayer plugin item list and restore formulas
  (`PrayerRestoreType`, `PrayerPlugin.updatePotionBonus`, `PrayerDoseOverlay`: shown only when a whole dose fits; BSD
  2-Clause, copyright (c) 2017 Adam, 2018 Raqes and RuneLite contributors); LITE Regen Meters does the same. Only ids
  and formulas are taken, no code.
- The quick-prayers-off reminder (`PrayerAlerts`, `ReminderRegions`, `ReminderMenu`, `ReminderTintOverlay`: quick
  prayers off for a number of ticks in a region you saved with a right-click entry, the instance-aware region lookup,
  the optional full-screen tint) follows Prayer Reminder by 1Defence (BSD 2-Clause, copyright (c) 2026 1Defence). The
  regen-potion reminder (one carried, none active; the optional text line, `RegenPotionBanner`) and its potion ids
  follow Prayer Regeneration Helper (BSD 2-Clause, copyright (c) 2021 Supalosa). Ideas and ids only, no code is copied.
- The flick trainer (`FlickTrainer`: click offsets from the last game tick plus a latency setting, a click past the
  measured tick length counted in the next tick, a combo of ticks with exactly two clicks both in the target zone
  and a prayer on afterwards, clicks read on the
  quick-prayer orb and the prayer book's prayers, default zone 0-500 ms) is adapted from One Tick Flick (BSD 2-Clause,
  copyright (c) 2025 Million Pies); here drawn on the prayer ring instead of a bar. The metronome (`Metronome`: tick
  sound 85 ms and tock sound 515 ms after every game tick, the two GE plop sounds) follows One Tick Flick Metronome
  (BSD 2-Clause, copyright (c) 2018 SomeoneWithAnInternetConnection, 2018 oplosthee, 2021 Minh Pham), without its
  timer threads and without changing the game's sound setting. "Prayer bar above player" (`PrayerBarOverlay`) follows
  core RuneLite's `PrayerBarOverlay` (size, colours, place over the head; BSD 2-Clause, copyright (c) 2018 Tomas
  Slusny, 2018 Chdata) with One Tick Flick's tick line and click marks. Licence texts are in the file headers.
- The hover boxes (`OrbTooltips`): the quick-prayer icons (`QuickPrayerIcons`: each prayer's bit in the game's
  quick-prayer selection, its game sprite, the Deadeye / Mystic Vigour / Zeal swaps, the 32 x 32 icon frame) are
  adapted from Quick Prayer Preview by Hydrox6 (BSD 2-Clause, copyright (c) 2020 Hydrox6), credited in the file
  header; the spec box's "next spec" and "available" count follow Spec Regen Timer by Bram91 (BSD 2-Clause, copyright
  (c) 2019 Bram91; idea only, the costs come from `SpecCosts`); the poison damage, time to the next hit and time to
  cure follow core RuneLite's `PoisonPlugin`, and the run times, the graceful boost and the ring of endurance rule
  follow core `RunEnergyPlugin` (both BSD 2-Clause, copyright (c) Adam and RuneLite contributors). Formulas and ids
  only from the core plugins, no code copied.
- Orb Only by drippybacon (BSD 2-Clause) inspired the short prayer time display and number colours by level. Ideas
  only.
- Interface Layout by wukuna (BSD 2-Clause): its orb timers (`OrbTimers`, a progress arc around each orb) are prior art
  for the ring-as-timer idea. Ideas only; our rings are drawn by our own code.
- Prayer Helper by jehkis (BSD 2-Clause) inspired the low-prayer threshold and notification. Click Minimap Orbs by
  Macweese (BSD 2-Clause) inspired blocking clicks and hiding the spec orb for weapons without a special. These are
  feature ideas only.
- LITE Regen Meters by Smoke (Smoked today), BSD 2-Clause, helped shape the hitpoint and spec meter features. Feature
  ideas only.
