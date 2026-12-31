# All-in-One Orbs

Four orbs show your hitpoints, prayer, run energy and special attack energy. The fill and number follow the game.
Rings, Square and Rounded Square can show a timer around the edge. Classic uses the game's artwork and also
shows the hitpoint and run rings. Bars draws hitpoints and prayer as tall bars and run and special attack as flat
bars, with the same fill, colours and timers.

| Orb | What the ring shows |
| --- | --- |
| Hitpoints | Time to the next hitpoint change. The clock also runs at full health and counts down while a boost wears off. |
| Prayer | The ring or bar rail shows estimated progress toward the next prayer point lost. Each game tick counts all prayers active at that tick. Flicks entirely between ticks leave progress unchanged. |
| Run | Choose the next percent timer, run energy level, or a solid border with an empty centre. Stamina can override either active gauge. |
| Special attack | Progress to the next 10% of special attack energy. Soulreaper stacks or Rondache charges take precedence when enabled. |

The hitpoint and special attack rings advance each game tick. The poison line appears after the first observed
poison or venom hit. Low hitpoints, prayer and run flash the **inside** of the orb. Click quick prayers, run or the
special attack as usual. The game’s buttons and right-click options still work under the rings.

![The four orbs as rounded squares next to the minimap](docs/rings.png)

## Getting started

Open All-in-One Orbs in RuneLite's settings list.

Nothing needs setting up. The top of the settings list holds the four everyday choices:

- **Preset** applies the **Minimal** (default), **PvM** or **Everything** feature settings: the hitpoints, prayer,
  run, special attack and alert helpers. Editing a preset setting in the list switches to **Custom**. A preset
  leaves your layout alone: grouping, which orbs show, the hide boxes, the minimap toggles, how the numbers look and
  **Reduced motion** stay as you set them.
- **UI scale** runs from 60 to 200%. The whole face of a status orb clicks, at every size.
- With **Move orbs as a group** off, each orb can have its own size as a share of UI scale: **Hitpoints orb size**,
  **Prayer orb size**, **Run orb size**, **Special attack orb size** and **Compass orb size**
  (50 to 200%, default 100%; the result stays within 60 to 200%). **World map layout size** and **XP layout size**
  set the space those two game buttons take in the layout; the buttons keep the game's own size.
- **Arrangement** offers a row, column, 2×2 grid or arc when you group the orbs in resizable mode.
- **Number colours by level** changes the numbers from green through yellow to red as the orbs empty.

**Minimal** gives the rings, timers, low flashes, poison, venom and disease colours, and the flick line. **PvM** adds
the **Flick dot**, **Dose ghost line**, **Spec cost mark**, **Regen-potion reminder rim**, hover boxes and the
**Quick prayer preview**. **Everything** also adds the *Time left* prayer line, **Low prayer notification**
and **Quick-prayers-off reminder**. The trainer, metronome, prayer bar, screen tint and reminder text are optional.

Hold Alt and drag to move the orbs together. Switch off **Move orbs as a group** to drag individual orbs.
Fixed mode keeps the game's own orbs and minimap. Dropping on another orb moves the dragged orb to the nearest clear spot. Set **Gap** to 0 to let single orbs touch. Alt-right-click a single orb to reset its position.

## Settings

Every setting has a tooltip that says what it does and its default. The sections start collapsed.

| Section | What is in it |
| --- | --- |
| Layout | **Move orbs as a group**, **Order** and **Gap**. Which orbs to replace, including **Show compass orb**. **Stop clicks passing through**. **Right-click Show/Hide minimap**, **Minimap toggle key** and **Minimap eye button**. **Hide orbs with the side panel**, **Hide orbs when idle**, **Detached minimap** and **Snap when dragging**. |
| Look | Choose Rings, Classic, Square, Rounded Square or Bars. Each bar has a direction, length, width, rail side and rail gap setting (**Hitpoints bar direction**, **Hitpoints bar length**, **Hitpoints bar width**, **Hitpoints bar rail side**, **Hitpoints bar rail gap** and the same for prayer, run and special attack). Rings and both square looks support **Ring thickness** and **Rim** (Dark, Silver or None). The square looks draw their own compass, chosen with **Compass face** (Needle, Letters ring, or Game image: the game's or your resource pack's compass art). **Full colour**, **Low colour** and **Smooth fade** for the numbers. **Show percent instead of number**, **Dim when switched off**, **Show orb icons** (Off, Inside or Inside at the top; for orbs and bars), **Hover glow** (status orbs and bars only) and **Reduced motion**. |
| Compass | **Click a wedge to face it** (left-click a quarter of the compass ring), **Wedges follow the compass** (off: north stays at the top, a rim mark shows true north), **Wedge lines** (Always, On hover, Never), **Shade the hovered wedge**, their colours, **All four letters** and the letter colours. |
| Hitpoints | **Hitpoint regen ring**, **Low hitpoints flash** with **Low hitpoints at**, an optional pulse, the **Next poison/venom hit line**, poison, venom and disease colours, **Colour by health** and the **Hitpoints hover tooltip**. |
| Prayer | **Drain progress ring**, **Steady highlight while flicking**, **Flick line** (colour, always on), **Flick dot**, **Dose ghost line**, **Regen-potion interval line**, **Prayer time line**, **Low prayer flash** with **Low prayer at**, an optional pulse, the **Prayer hover tooltip**, the **Quick prayer preview** with **Quick prayer preview position**, the **Flick trainer** and the **Prayer bar above player**. |
| Run | **Run ring**, **Stamina time ring**, **Low run flash** with **Low run at**, an optional pulse and the **Run hover tooltip**. |
| Special attack | **Spec cost mark**, **Dim below cost**, **Highlight when spec is on**, **Spec regen ring**, **Soulreaper axe soul stacks**, **Rondache charges**, **Hide when no special** and the **Special hover tooltip**. |
| Colours | Choose separate ring and inner colours for each orb and the compass and enable either one (the world map and XP buttons keep the game's colours). **Always use my colours** gives enabled choices priority over status colours. **Reset colours** switches every custom colour off and keeps the saved picks. |
| Alerts & sounds | **Low prayer notification**, **Quick-prayers-off reminder** with its **Quick-prayers-off screen tint**, the **Regen-potion reminder rim** and **Regen-potion reminder text**, and the **Metronome tick** and **Metronome tock**. |
| Hide game parts | Hide the minimap, the XP, world map, store and activity adviser orbs, the wiki button, the compass or the logout X (resizable modern). |
| Fine tuning | Numbers few people change: the reminder delay, the flick trainer's zone and click latency, and the metronome volumes. |

### Overhead prayer icons

In Look, set **Overhead prayer icons** to Clean to remove the round badge and add a one-pixel dark edge
to the game's prayer symbols. Game is the default.
Clean affects only your screen, including your character and up to 63 other players with icons in a busy scene.
Choose Game or disable the plugin to restore the badges on the next frame.

Clean checks the 15 known player icons in standard RuneLite. NPCs, unknown icons and changed sprite art keep
their game appearance. Resource Packs currently cannot replace these sprites. Clean leaves pixels changed by
other plugins alone. For see-through icons, use Prayer Transparency's own Clean setting. RuneMod may draw
overheads separately.

An icon more than about 40% covered may keep its badge. Overlapping icons can leave a round cutout in the
one behind. Where a badge covered a health bar, hitsplat or a later scene overlay, the scene can show through
instead. The two narrow arrows can be hard to see against dark ground.

### See-through orbs

**Opacity** (under **Look**, 100% by default) lets the scene show through the orbs, the bars and the compass this plugin
draws, down to 20%. Numbers stay solid. An orb shows at full strength while it is low, poisoned, diseased or armed (special
attack), for a reminder or a restore preview, under the mouse or its own menu, and while you hold Alt. The world map and XP buttons are the game's own and stay as they are.

### Prayer helpers

- **Flick line**: a line sweeps across the prayer orb once per game tick while you pray. **Flick dot**: a dot at the
  top of the ring lights at the start of each tick.
- **Number size** (under **Look**): *Small*, *Normal* or *Large*, always in the game's own sharp font. *Large* takes the
  biggest size that fits; *Small* only differs at an orb size of 200%.
- **Number place** (under **Look**): *Inside* the orb or bar, or *Above*, *Below*, *Left* or *Right* of it. Nothing moves to make
  room: at the window's edge, or with another orb, an open window or the side panel in the way, the number stays inside. With the number below, a time stands inside. Grouped orbs do this together in one size; of grouped bars, those with room for it.
- **Restore preview** (under **Look**, off by default): hover food or a potion in the inventory and the matching orb or bar shows
  in a lighter colour how far it would fill you. On a full orb an over-heal shows as a band of its size at the top. The
  numbers are RuneLite's own food and potion table, whether its Item Stats plugin is on or off.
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

### Bars

**Look** set to *Bars* turns the status orbs into bars: hitpoints and prayer stand upright, run and special attack
lie flat. A bar's direction setting, such as **Hitpoints bar direction**, stands it up or lays it down: a standing bar fills
upwards, a lying one to the right, and its length stays the long side. A dragged bar turns on its top-left corner, others
round their place at the game's orb; switching back puts it exactly where it was. A rail on its default side turns along (left of a
standing bar, under a lying one); any other side you pick stays that side. The fill moves continuously, the number sits in the middle, and a slim rail (left of the upright bars, under the flat ones) carries the
ring's timer (hitpoint regen, prayer drain, the run and spec timers). Each bar's rail can go on any side with its
rail side setting, such as **Hitpoints bar rail side** (on the bar's long sides it runs along the bar, on its ends
across it), and **Hitpoints bar rail gap** sets the space between rail and bar (0 to 10 pixels, 0 makes them touch).
Each rail has a thin black outline. The rail stays inside the bar's face, so moving it never moves or resizes the bar. Poison, venom, disease and low warnings colour
the bar as they colour the rings. The prayer bar is dim with no prayer on and lights up, with a thin edge glow,
while one is on. The compass keeps the Square look; the world map and XP buttons are the game's own.

Each bar's size comes from its length and width settings, such as **Prayer bar length** and **Prayer bar width**
(times **UI scale**). With **Move orbs as a group** off, each bar is its own overlay: hold Alt and drag a bar's edge to resize it, and the new size is saved
to those settings. In the group, the bars that stand are side by side with the compass and world map, and those that
lie are stacked below; **Order** applies within each part.

Clicks work as on the orbs, on the whole bar: the game's own orb button is sized to the bar, so a click anywhere on
a bar toggles quick prayers, run or the special attack, or offers Cure for hitpoints, from the first click. The
button keeps the game's own actions: nothing new is added to any menu, and every click is the game's own button. If
a bar cannot take the game's button at its size (it would cover another orb or a map control), the button sits in
the middle and follows the mouse instead, and a click in the same instant the mouse arrives does nothing, so it never
walks you somewhere. The ring-only
extras (flick line and dot, flick trainer, dose ghost, the poison-hit and regen-potion lines) are not drawn on bars.

![The bars beside the minimap, the prayer bar lit while a prayer is on](docs/bars.png)

### Energy gauges

- **Run orb text** shows the percentage. *Time left* adds how long you can keep running (on bars beside the number, if wide
  enough) and *Time only* shows it instead, with the percentage on hover. The time is RuneLite's own Run Energy estimate and
  shows only while your energy goes down; while you stand, walk or recover it is the percentage.
- **Run ring** defaults to *Next percent timer*. Select *Run energy level* to track your current energy or *None*
  for a solid border with no energy fill. **Stamina time ring** shows the dose timer over either active gauge.
- **Highlight when spec is on** lights the special attack orb’s entire fill and inner border with a steady purple
  highlight. **Hide when no special** brings the orb back as soon as you equip a weapon or shield with an orb special.

### Hover boxes

Rest the mouse on an orb for half a second. Hitpoints shows poison or venom damage and timing, and when you will
gain or lose a hitpoint. Prayer shows time left at the current drain rate and your equipment's prayer bonus. Run shows the time to empty at the current running rate, the time to fill
while resting, and your weight. Special attack shows how many attacks your energy covers, when more energy is due,
and any Soulreaper stacks or Rondache charges. Approximate readings say **(estimate)**. A clock the plugin has yet
to time shows **?**.

The box appears only when there is room on screen clear of the orbs and their labels. It stays hidden while a game
menu is open, while your hitpoints are low or you were just hit, and after clicking the orb until you move off it.

**Quick prayer preview** (from the Quick Prayer Preview plugin) shows your chosen standard quick prayers as soon as
the mouse is on the prayer orb or bar, with no wait. **Quick prayer preview position**: *Opposite* (default) puts
the row of icons on the other side of the mouse from RuneLite's own tooltips; *With other tooltips* adds it to them;
*In the hover box* puts the icons in the prayer hover box instead (a box of icons alone when that box is off). The
icons show once, never twice. Nothing shows on the Ruinous Powers book.

<!-- Screenshot: the run orb's hover box. -->

### Minimap

Set **Minimap toggle key**, use **Hide minimap** or **Show minimap** in a ring's or control's right-click menu, or
enable the **Minimap eye button** (resizable mode only) to hide or show the map. Hiding or showing the map never moves the orbs.

In resizable mode, hold Alt and drag the minimap (or any of its buttons) to put it anywhere; it moves as one block
with its compass, world map globe and buttons. A drop within a few pixels of a window edge goes flush with that edge,
and next to one of the orbs or bars it goes flush beside what is painted. An Alt-click without moving changes nothing.
Alt + right-click the minimap puts it back in the game's place. **Detached minimap** (on by default) switches this
off; with it off the map stays in the game's place (Alt on the map says so once). A minimap you never moved is left
completely alone. Rings and bars you have not dragged stay where they are when the minimap moves.
Dragged orbs, groups and the minimap follow the nearest canvas edge or centre on each axis.
When the canvas shrinks, they move into view and return to their saved spots when there is room again.

**Show compass orb** is on by default; the compass uses the current Look, Rim and UI scale. The world map globe and
the XP drops button always show the game's own art (and your resource pack's), in every look, and move with the orbs
like the compass. All three stay available with **Hide minimap** on. In a resizable group, use `COMPASS`, `WORLD_MAP` and
`XP_ORB` in **Order**.
In single mode each control has its own saved position for the current profile and window mode. Alt-right-click
returns it to its place by the minimap. **Hide compass**, **Hide world map orb** and **Hide XP orb** hide the corresponding control.

#### Getting the minimap or map orb back

- Right-click the compass, an orb or a bar and pick **Show minimap**, **Show world map orb** or **Show XP orb** (the
  last two appear only while that orb is hidden). The XP and world map orb entries are always there; the minimap
  one can be switched off with **Right-click Show/Hide minimap**.
- To hide the XP orb or the world map orb, right-click it and pick **Hide XP orb** or **Hide world map orb**. The
  game's own "Hide" on the XP orb hides the XP drops, not the orb.
- Or turn off **Hide minimap**, **Hide XP orb** or **Hide world map orb** in the plugin settings.
- While either is hidden, one chat line per session says this too.
- Alt-right-click a moved minimap block or control to put it back in its place by the minimap.
- Turning the plugin off gives the game's own minimap and orbs back.

Left-click the compass to face north (or, with **Click a wedge to face it** on, the way of the wedge you click). Its needle and letters follow the camera, and the game supplies the right-click
directions. The globe opens the world map. Its menu keeps the floating and fullscreen options the game offers.
The XP orb is the game's own XP drops button, lit while XP drops are on. A click toggles them and its menu keeps the
game's options.
When an orb cannot be placed or drawn, the original game control takes over.

With **Click a wedge to face it** on (it is off by default), the compass ring is split into four wedges on the
diagonals. A left click on a wedge runs the game's own "Look North",
"Look East", "Look South" or "Look West" for that wedge (the right-click menu keeps all four, nothing is added). The
wedges turn with the face, or with **Wedges follow the compass** off stay put with north at the top and a red rim mark
for true north. With **All four letters**, N, E, S and W are drawn on the compass (the game's lone N is taken out of our
copy of its art; the square looks' light letters stay until you change the letter colours). RuneLite does not let other plugins read a
resource pack's compass, so set **Compass face** to "Game's own" to see it: the game's compass itself then moves into
the orb, always at the game's size, and only our rim, the wedges, shade and north mark are added. The click works where the
game's compass button sits under the ring, most of the face; the outermost edge does nothing. If the Compass
Quadrants plugin is on too, this plugin's wedge decides the click and a chat note suggests switching Compass
Quadrants off, since it would also draw over the ring.

In resizable modern,
**Hide orbs with the side panel** hides the rings while the side panel is closed, but never while your hitpoints are
low or you were hit in the last 10 ticks. Do not rely on it in dangerous content.

**Hide orbs when idle** (default Never) hides each orb or bar while it is full, while you are out of combat, or only when both
are true. Combat starts with the first hit you give or take, blocked ones too, not when something only targets you, and
**Idle after combat** sets how long the orbs stay after the last hit. Low or poisoned hitpoints, hitpoints lost in the last 10
ticks, low prayer, an active prayer, low run energy and a special attack that is switched on always show. Move the mouse to an
orb's place to see and use it, or hold Alt (RuneLite's drag hotkey) to see them all; a click on an orb you cannot see yet does nothing.

<!-- Screenshot: detached minimap with the rings arranged in an arc. -->

Custom ring colours shade the unfilled ring. On status orbs and bars, the hover glow uses the custom ring colour, or the custom inner colour
when that is the only one enabled. Custom inner colours shade the disc and tint the Classic fill sprites. For the compass, the choices colour the frame and the background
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
- The game's own button is sized to the orb's face, so every pixel of the face is the game's click. A left click
  inside an orb either reaches the game's button or is blocked, so it never walks you somewhere.
  For the square looks, this protection follows the visible base shape. For Rings and Classic, **Stop clicks passing through**
  (on by default) also blocks the empty corners. Our right-click entries are only
  added; the game's own options stay as they are.
- A ring or bar under an open interface (bank, Grand Exchange, world map) is not drawn and lets that interface have
  the click; the game's own orb shows in its usual spot until the interface closes.
- No hotkey or menu entry of this plugin does anything in the game: the minimap key and **Show minimap** / **Hide minimap** only
  flip the **Hide minimap** setting, **Show world map orb** only switches off **Hide world map orb**, and **Remind me here** only saves a place.
- Hover boxes mark estimated timings and show **?** when the phase is unknown.
- The metronome plays the game's own sound effects and does not change your sound settings. The plugin starts no
  extra threads.

## Conflicts

RuneLite treats **Compact Orbs**, **Interface Layout**, **Orb Hider**, **Movable Orbs**, **Orb Only**, **Orb Mover**
and **Click Minimap Orbs** as conflicts. If a conflicting plugin is enabled at runtime, or if **Minimap Customizer**
is enabled, All-in-One Orbs hands back the game's orbs and minimap and posts a chat message. Other plugins that draw next to the game's orbs (regen meters, spec or prayer timers, quick
prayer previews) may draw in the wrong place; this plugin covers what they do, so turn their orb parts off. Quick
Prayer Preview is built in as the Quick prayer preview setting; a chat note says so when that plugin is on. That
includes two parts of RuneLite itself: the Regeneration Meter plugin and the Prayer plugin's "Prayer flick
location" when it is set to the prayer orb. This plugin never changes RuneLite's own overlays: when the Prayer
plugin's flick marker is set to the prayer orb (it would follow the moved game orb, not the ring), a chat note asks to
set its "Pray flick location" to Prayer bar or None.

### Troubleshooting circles behind bars or rings

If a red arc or a special attack circle peeks out behind a bar, open RuneLite’s `Regeneration Meter`
settings and turn off `Show hitpoints regen` and `Show spec. attack regen`. All-in-One Orbs already
shows both timers. Regeneration Meter follows the game widgets that stay active for clicks.

## Changes

- Presets only change feature settings. Picking **Minimal**, **PvM** or **Everything** no longer puts the orbs
  back together, shows hidden orbs again, resets the hide boxes or the number look, or switches **Reduced motion**
  off; changing one of those no longer switches the preset to **Custom**.

## Third-party notices

All adapted code is under the BSD 2-Clause licence; the full licence text with each copyright notice is in the header
of the file named. This list gathers those notices in one place.

| File | Adapted from | Copyright |
|---|---|---|
| `nativeorbs/WidgetBoundsExpander.java`, `nativeorbs/WidgetGeometry.java` | Interface Layout (WidgetBoundsExpander, WidgetStateStore, WidgetGeometry) | (c) 2018 Tomas Slusny, 2025 its-cue, 2025 Richardant, 2016-2017 Adam, 2026 Frederick Campbell, 2026 wukuna |
| `nativeorbs/DetachedMinimap.java`, `overlay/MinimapBlockOverlay.java` | RuneLite WidgetOverlay, Interface Layout, Compact Orbs | the above, and (c) 2025 cue |
| `overlay/QuickPrayerIcons.java`, `overlay/QuickPrayerPreview.java` | Quick Prayer Preview | (c) 2020 Hydrox6, 2026 Enriath |
| `prayer/FlickTrainer.java` | One Tick Flick | (c) 2025 Million Pies |
| `prayer/Metronome.java` | One Tick Flick Metronome | (c) 2018 SomeoneWithAnInternetConnection, 2018 oplosthee, 2021 Minh Pham |
| `overlay/PrayerBarOverlay.java` | RuneLite PrayerBarOverlay, One Tick Flick | (c) 2018 Tomas Slusny, 2018 Chdata, 2025 Million Pies |
| `timer/PrayerDrainTable.java` | Prayer Drain Timer, RuneLite PrayerType | (c) 2018 Raqes, 2026 JarateKing |
| `data/VitalsCollector.java` | RuneLite PrayerType.isEnabled | (c) 2018 Raqes |
| `MinimapToggle.java` | RuneLite Key Remapping plugin | (c) 2018 Adam, Abex and RuneLite contributors |
| `render/CompassWedges.java` | Compass Quadrants (commit 3e27471) | (c) 2026 Puzzle-Drops |

## Credits

- Clean overhead icons use the capture-before / change-after frame buffer approach from Prayer Transparency
  by P2GR, BSD 2-Clause, copyright (c) 2026 P2GR. No code was copied.

- `WidgetBoundsExpander` (keeps the game's own orbs clickable under the rings) is adapted from the Interface Layout
  plugin (by wukuna), using its WidgetBoundsExpander, WidgetStateStore and WidgetGeometry, BSD 2-Clause, copyright (c)
  2018 Tomas Slusny, 2025 its-cue, 2025 Richardant, 2016-2017 Adam, 2026 Frederick Campbell, 2026 wukuna. The licence
  text is in the file header.
- The flick line's sweep formula (x = cx - r cos(pi t), half-height r sin(pi t)) follows the core RuneLite
  `PrayerFlickOverlay`, BSD 2-Clause, copyright (c) Adam and RuneLite contributors; implemented here on our pixel grid.
  Only the formula was reused.
- The minimap toggle (a hotkey plus "Show minimap" / "Hide minimap" menu entries with a click handler; `MinimapToggle`), the compass
  and Logout-X widget ids (`GameParts`) and the side-panel signal (variable -1 = closed, modern layout test, cutscene
  skip; `SuperOrbsPlugin.sidePanelClosed`) follow Compact Orbs by its-cue, BSD 2-Clause, copyright (c) 2025 cue. No
  code is copied, only ids and ideas. The hotkey's typing guard (focused input field, chat-box dialog, world map
  search, the "Press Enter to Chat..." lock) follows the core Key Remapping plugin, BSD 2-Clause, copyright (c) 2018
  Adam, 2018 Abexlry and RuneLite contributors.
- The detached minimap (`DetachedMinimap`, `MinimapBlockOverlay`) moves the game's own minimap container with a
  forced position, as RuneLite's `WidgetOverlay` does (BSD 2-Clause, copyright (c) 2018 Tomas Slusny; seen through
  Compact Orbs' `DetachedMinimap`); gives each part of the block no click-through, as Interface Layout's
  `FreePositionController.moveWidget` and `MinimapClickProtection` do (BSD 2-Clause, copyright (c) 2018 Tomas Slusny,
  2025 its-cue, 2025 Richardant, 2016-2017 Adam, 2026 Frederick Campbell, 2026 wukuna); and skips the minimised
  minimap, as Compact Orbs' `DetachedHandler` does (BSD 2-Clause, copyright (c) 2025 cue). The licence text is in the
  file header. RuneLite's own movable-minimap overlays are never removed or rewritten: an Alt-press on the minimap is
  this plugin's own drag (it comes before RuneLite's overlay handling), so RuneLite never drags its minimap overlay
  while the orbs have grown it to the whole window. A spot you gave RuneLite's minimap before stays until you Alt-drag
  the minimap (that spot is then reset, as RuneLite's own Alt + right-click does) or Alt + right-click it.
- Special attack costs (`SpecCosts`, for the cost mark) come from the game's own spec item data, enum 906, read as
  Compact Orbs' spec tracker does (`getIntValue(id)`; BSD 2-Clause, copyright (c) 2025 cue); Click Minimap Orbs uses
  the same enum (BSD 2-Clause, copyright (c) 2023 Macweese). No code is copied.
- The game data behind the orbs (`VitalsCollector`) follows core RuneLite's `RegenMeterPlugin` for the hitpoint and
  special attack regeneration clocks (Rapid Heal restart, Lightbearer shift, clock held while full) and core
  `TimersAndBuffsPlugin` for the stamina duration (both BSD 2-Clause; copyright (c) Sean Dewar, Abex, Zimaya and Adam
  for `RegenMeterPlugin`, and Seth, Jordan Atwood and winterdaze for `TimersAndBuffsPlugin`, with RuneLite
  contributors), Prayer Regeneration Helper for the 12-tick potion interval (BSD 2-Clause, copyright (c) 2021
  Supalosa) and Prayer Drain Timer for the death restore (BSD 2-Clause, copyright (c) 2018 Raqes, 2026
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
  header; the quick prayer preview itself (`QuickPrayerPreview`: shown at once on the prayer orb, its *Opposite* and
  *With other tooltips* positions, above or under the mouse opposite RuneLite's tooltips, RuneLite's overlay colour)
  is adapted from Quick Prayer Preview by Enriath / Hydrox6 (BSD 2-Clause, copyright (c) 2020 Hydrox6, 2026 Enriath;
  commit db50028b), credited in the file header; the spec box's "next spec" and "available" count follow Spec Regen Timer by Bram91 (BSD 2-Clause, copyright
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
- The compass wedges (`CompassWedges`, the "Compass" settings: a left click on a wedge promotes the game's matching
  "Look" option after the menu is sorted, wedges split on the diagonals and turned with the face or held with a
  true-north rim slice, guide lines, the hover shade, all four letters, and every default) follow Compass Quadrants by
  Puzzle-Drops (BSD 2-Clause, copyright (c) 2026 Puzzle-Drops, commit 3e27471). The erasing of the game's N
  (`CompassWedges.eraseNorthLetter`) is adapted from its code, here on our copy of the art rather than the game's
  sprite; the wedge maths follows its `quadrantAt`. The rest is ideas only. The licence text is in the file header.
