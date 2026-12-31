# All-in-One Orbs

Four orbs, or bars, for your hitpoints, prayer, run energy and special attack energy, with timers, warnings and hover
boxes. You can move them anywhere, together or one by one, and the compass, world map and XP buttons come along. The
game's own clicks and right-click options keep working on them.

![The four orbs as rounded squares next to the minimap](docs/rings.png)

## Start here

It works as soon as you switch it on. The orbs replace the game's in the resizable layouts; fixed mode keeps the
game's own orbs and minimap. The four settings at the top of the list are the ones to look at first:

1. **Look**: Rings (default), Classic with the game's artwork, Square, Rounded Square or Bars.
2. **Preset**: which helpers are on. **Minimal** (default) has the timers, the low flashes, the poison, venom and
   disease colours and the flick line. **PvM** adds hover boxes, the **Flick dot**, **Dose ghost line**,
   **Spec cost mark**, **Regen-potion reminder rim** and **Quick prayer preview**. **Everything** adds the time left
   on the prayer orb, the **Low prayer alert** and the **Quick-prayers-off reminder**. Change one of these yourself
   and it says **Custom**; pick Custom after a preset and your own choices come back. A preset never touches your
   layout, sizes or colours.
3. **UI scale**: 60 to 200%.
4. **Move orbs as a group**: on, you move all orbs at once; off, each on its own.

Every setting has a tooltip that says what it does and what the default is.

### Bars round the inventory

Open the **Bars** section and set **Quick bars**. No dragging needed:

- *Around The Inventory*: hitpoints and prayer on the left, run and special attack above.
- *Both Sides*: the same, with prayer on the right where there is room.
- *Off* gives back what you had, except what you changed yourself since.

It sets **Look**, **Move orbs as a group**, **Gap**, **Share the side** and the four settings that keep a bar beside
the inventory. To swap run and special attack, set **Order** to `HP,PRAYER,SPEC,RUN`. More under [Bars](#bars).

### Move, resize and reset

- Hold Alt (RuneLite's drag hotkey) and drag: an orb, the whole group, or the minimap. Drops line up with nearby edges
  and orbs unless **Snap when dragging** is off. Dropped on another orb, it goes to the nearest free spot.
- Hold Alt and right-click to put it back.
- To the pixel, with **Move orbs as a group** off: hold Alt, click the orb, press the arrow keys (with Shift ten
  pixels), let go of Alt.
- Sizes: **UI scale** for everything. With the group off, each orb has its own size setting as a share of it, such as
  **Hitpoints orb size**, and a bar's edge can be Alt-dragged.
- **Arrangement** makes the group a row, column, 2×2 grid or arc; **Order** and **Gap** do the rest.
- When the window changes size, orbs follow the nearest edge or the centre. If they no longer fit they move into view,
  and go back when there is room again.

### Something is gone?

- Right-click the compass, an orb or a bar and pick **Show minimap**, **Show world map orb** or **Show XP orb** (the
  last two are there only while that orb is hidden). Or switch off **Hide minimap**, **Hide world map orb** or
  **Hide XP orb**.
- An orb that cannot be placed or drawn shows as the game's own orb instead.
- Switch the plugin off and the game's own minimap and orbs are back.

## What the orbs show

The number and the fill are the game's own value, read every frame (with *Time only* the number is an estimate). The
ring around it is a timer:

| Orb | Ring |
| --- | --- |
| Hitpoints | Time to your next hitpoint. It also runs at full health, and counts down while a boost wears off. |
| Prayer | Estimated progress to the next prayer point you lose. |
| Run | The next whole percent, your energy, or nothing (**Run ring**). While a stamina potion works it shows the time left (**Stamina time ring**). |
| Special attack | Progress to the next 10%. With a Soulreaper axe the stacks, with a Rondache the charges. |

Classic has room for the hitpoint and run rings only. Bars have a slim rail beside the bar instead of a ring.

- Low hitpoints, prayer and run flash inside the orb for three seconds. **Low hitpoints at**, **Low prayer at** and
  **Low run at** set the levels. Each can also pulse red around the orb for as long as it is low, and send a RuneLite
  notification (**Low hitpoints pulse**, **Low hitpoints alert** and so on). Orbs in a group stand a little further
  apart while one of the pulses or reminder rims is switched on: they need that room.
- Poison, venom and disease colour the hitpoints fill; **Condition patterns** adds stripes, dots and lines for telling
  them apart without colour. A thin line counts down to the next poison or venom hit, from the first hit it sees.
- **Show last hit** marks for one game tick what a hit took. **Safety marks** shows the hitpoints at which Redemption,
  a ring of life or a phoenix necklace triggers; it promises no rescue. Marks one hitpoint apart become one.
- **Restore preview**: hover food or a potion in the inventory and the orb shows how far it would fill you, with
  RuneLite's own item table.
- **Highlight when spec is on** lights the special attack orb. **Dim below cost** dims it when your weapon's special
  costs more than you have, **Spec cost mark** marks the cost, and **Time to next special** adds the time until you
  can, then how many you can do (x2); ? means the time is not known. Stacks and charges take that line first.

### Numbers and look

- **Number size**: Small, Normal or Large, in the game's own sharp font. Large takes the biggest size that fits; Small
  only differs at an orb size of 200%.
- **Number place**: inside, or beside the orb or bar. Nothing moves to make room: with the window's edge, another orb
  or an open window in the way, the number stays inside.
- **Number colours by level** (on by default) turns numbers from green to red as an orb empties.
  **Add % to run and special attack** does what it says.
- **Prayer orb text** and **Run orb text** add the time you have left, or show only that. Run time is RuneLite's own
  estimate and shows only while your energy goes down.
- **Opacity**, down to 20%, lets the game show through. Numbers stay solid, and an orb is solid while it is low,
  poisoned, diseased, armed, under the mouse, or shows a reminder or restore preview, and while you hold Alt.
- **Rim** is dark, silver or none; **Ring thickness** is for Rings and the square looks; **Show orb icons** draws the
  game's icons in the orbs.
- **Colours**: your own ring and inner colour for each orb and the compass. Warnings, poison, stamina, quick prayers
  and a special attack that is switched on still show their own colour unless **Always use my colours** is on; then go
  by the numbers and flashes. **Reset colours** switches yours off and remembers them.

### Hover boxes

PvM and Everything switch them on. Rest the mouse on an orb for half a second:

- Hitpoints: the next poison or venom hit, when poison wears off, your next hitpoint.
- Prayer: time left (the points of a prayer regeneration potion are counted), how long that potion works, your prayer
  bonus.
- Run: stamina time left, time to empty while running, time to full while resting, your weight.
- Special attack: how many specials you have energy for, when the next one is ready and when you are full.

**(estimate)** and **?** mean what they say. The box needs free room next to the orbs, and stays away while a menu is
open, at low hitpoints, for ten ticks after a hit, and after a click on the orb until the mouse leaves it.

**Quick prayer preview** shows your quick prayers at once when the mouse is on the prayer orb, not for the Ruinous
Powers. **Prayer dose preview** adds what your best dose would give and waste.

## Prayer helpers

- **Flick line**: a line sweeps across the prayer orb once per game tick while you pray. **Flick dot**: a dot on the
  ring at the start of each tick, not on bars.
- **Dose ghost line**: where one dose of your best prayer potion would take you, if all of it fits.
- **Flick trainer**: a hand sweeps round the ring each tick, with a target zone and a mark for each click; on bars
  only your combo shows. A tick counts when you click exactly twice in the zone and the prayer is on afterwards (off,
  then on again). Set **Flick trainer click latency** to your ping.
- **Metronome tick** and **Metronome tock**: a sound just after and just before every game tick. The tock is silent
  until you raise **Metronome tock volume**.
- **Prayer bar above player**: a small prayer bar over your character.
- **Quick-prayers-off reminder**: pulses amber when all prayers are off in a place you saved. Right-click the prayer
  orb and pick **Remind me here**; the same place offers `Stop reminding here`. **Quick-prayers-off screen tint**
  tints the game view as well.
- **Regen-potion reminder rim** and **Regen-potion reminder text**: while you carry a prayer regeneration potion and
  none is working.

### Overhead prayer icons

**Overhead prayer icons** set to Clean removes the round badge behind the prayer symbol over every player's head, on
your screen only. NPCs keep the game's icons, and so does an icon that is changed by another plugin or more than about
40% covered. Where a badge covered a health bar or hitsplat, the scene can show through. RuneMod may draw overheads
itself.

## Bars

**Look** set to *Bars*: hitpoints and prayer stand and fill upwards, run and special attack lie and fill to the right.
For each bar there is a direction, length, width, rail side and rail gap, such as **Hitpoints bar length**. Sizes are
at 100% **UI scale**. The rail stays inside the bar's face: moving it never moves the bar. In a group, standing bars
are side by side and lying ones stacked below.

### Beside the inventory

**Hitpoints beside the inventory**, and the same for the other three, keeps a bar flush at the *Left*, *Right* or
*Above* the open inventory, exactly as long as that side. **Quick bars** sets these for you. They need the Bars look
and **Move orbs as a group** off.

- With **Share the side** on, bars at one side divide its length. Off, each has all of it and they stand next to each
  other, from the inventory outwards in the order of **Order**.
- They follow the inventory in both resizable layouts and stay when it closes. In classic they stand outside the whole
  side menu, because the game takes every click on it.
- Without room on the right, or above under the minimap, they go left; without room there, to their normal place.
- Alt-drag one away, or Alt + right-click it, and its setting goes to Off. Its own place and size were kept.
- With four bars of one width, 32 for example, the compass fits the corner between them: Alt-drag it there.

![The bars beside the minimap, the prayer bar lit while a prayer is on](docs/bars.png)

## Minimap and compass

- Hide or show the minimap with **Minimap toggle key**, the right-click menu of an orb, or the **Minimap eye button**.
  Orbs stay where they are; only a bar you placed where the map is makes room while it shows.
- **Own places while hidden**: a second set of places for everything, used while the minimap is hidden. It starts as a
  copy, so nothing moves until you drag something. Bars beside the inventory stand there in both. Switched off, the
  second set is remembered.
- **Detached minimap** (on by default): Alt-drag the minimap with its compass, globe and buttons anywhere; Alt +
  right-click puts it back. One you never moved is left alone.
- **Show compass orb** puts the compass with the orbs, in the look you chose. **Compass face** has a needle, a ring of
  letters or the game's picture for the square looks; *Game's own* shows the real compass in every look, resource
  packs too, always at the game's size. The world map and XP buttons keep the game's art.
- Left-click the compass to face north. With **Click a wedge to face it**, a left click on a quarter faces that way;
  the right-click menu keeps all four.

## Hiding the orbs

- **Hide orbs when idle**: hides each orb while it is full, while you are out of combat, or both. Combat is the last
  hit you gave or took, blocked ones too; **Idle after combat** sets how long orbs stay after it. Low or poisoned
  hitpoints, hitpoints just lost, low prayer, a prayer that is on, low run energy and a special attack that is
  switched on always show. Move the mouse there or hold Alt to see them; a click on an orb you cannot see does
  nothing.
- **Hide orbs with the side panel** (resizable modern): hides them while the side panel is closed, but not at low
  hitpoints or prayer, while praying, or for ten ticks after a hit. Do not rely on it in dangerous content.
- **Hide game parts** hides the game's XP, world map, store and activity adviser orbs, wiki button, compass or logout
  X.

## All settings

| Section | What is in it |
| --- | --- |
| Top | **Preset**, **Look**, **UI scale**, **Move orbs as a group** |
| Layout | **Arrangement** and **Order**, a size for each orb moved on its own, which game orbs to replace, **Gap**, **Snap when dragging**, **Stop clicks passing through**, **Hide orbs with the side panel**, **Hide orbs when idle** |
| Look | **Ring thickness**, **Rim**, **Compass face**, **Show orb icons**, **Opacity**, the numbers, **Dim when switched off**, **Hover glow**, **Reduced motion** (warnings stay steady instead of flashing), **Condition patterns**, **Restore preview**, **Overhead prayer icons** |
| Bars | **Quick bars**, five settings and a place beside the inventory for each bar, **Share the side** |
| Minimap | **Hide minimap**, **Own places while hidden**, **Minimap toggle key**, **Right-click Show/Hide minimap**, **Minimap eye button**, **Detached minimap** |
| Compass | **Click a wedge to face it** and how the wedges look, **All four letters** and their colours |
| Hitpoints | **Hitpoint regen ring**, **Safety marks**, **Next poison/venom hit line**, **Show last hit**, the poison, venom and disease colours, **Colour by health**, **Hitpoints hover tooltip** |
| Prayer | **Drain progress ring**, the flick helpers, **Dose ghost line**, **Regen-potion interval line**, **Prayer orb text**, **Prayer hover tooltip**, **Quick prayer preview**, **Flick trainer**, **Prayer bar above player**, **Steady highlight while flicking**, **Keep colour when on**, **Prayer dose preview** |
| Run | **Run ring**, **Run hover tooltip**, **Run orb text**, **Stamina time ring** |
| Special attack | **Spec cost mark**, **Dim below cost**, **Highlight when spec is on**, **Spec regen ring**, **Soulreaper axe soul stacks**, **Rondache charges**, **Hide when no special**, **Special hover tooltip**, **Time to next special** |
| Colours | A ring and an inner colour for each orb and the compass, **Always use my colours**, **Reset colours** |
| Alerts & sounds | The low warnings, the two reminders, the metronome |
| Hide game parts | The game's own buttons |
| Fine tuning | The reminder delay, the flick trainer's zone and latency, the metronome volumes |

## Clicks and safety

- A click on an orb or bar is a click on the game's own button, sized to it. The plugin adds only its own right-click
  entries: showing and hiding the minimap, world map and XP orbs, **Remind me here** and `Copy bug report`. None of
  them does anything in the game.
- A click inside an orb never walks you somewhere. **Stop clicks passing through** (on by default) covers the empty
  corners of Rings and Classic too.
- Under an open window, such as the bank, an orb is not drawn and the window gets the click. If something of the game
  still lies over an orb you see, a click there does nothing and a chat line says so.
- If drawing or placing an orb fails, the game's own orb comes back.

### Something wrong?

Right-click an orb and pick `Copy bug report`. It puts your settings, versions and recent warnings of this plugin on
your clipboard; nothing is sent.

## Conflicts

These plugins move the same orbs, so RuneLite switches them off when you turn this one on, and the other way round:
**Compact Orbs**, **Interface Layout**, **Orb Hider**, **Movable Orbs**, **Orb Only**, **Orb Mover** and
**Click Minimap Orbs**. While one of them or **Minimap Customizer** is on, this plugin gives the game's orbs and
minimap back and says so in chat.

Plugins that draw next to the game's orbs, such as regeneration meters, spec or prayer timers, may draw in the wrong
place. The orbs already show what they do, so turn those parts off. Quick Prayer Preview is built in. If RuneLite's
own Prayer plugin has its "Pray flick location" on the prayer orb, set it to Prayer bar or None. This plugin tells you
in chat about the ones it knows, and never changes another plugin's settings.

### A red arc or a circle behind a bar?

That is RuneLite's `Regeneration Meter`. Turn off `Show hitpoints regen` and `Show spec. attack regen` there: the orbs
show both timers.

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
