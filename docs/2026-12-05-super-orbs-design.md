# All-in-One Orbs (working name Super Orbs) — design (draft 1, 2026-12-05)

Name: **All-in-One Orbs** (owner, 2026-12-05: "Let's do my name"). "Super Orbs" was the working name; the code keeps
package `com.superorbs` and config group `superorbs` (renaming the group would drop saved settings).
Folder: `~/Projects/super-orbs`. Research: `ref/research/feature-inventory.md` (every source plugin's features and
settings, with file:line), `ref/research/user-orb-settings.txt` (the owner's current values). Art study:
`astra/round1/` (sheets + `NOTES.md`). Browser mockups: `.superpowers/brainstorm/*/content/` (final look =
`liquid-fill-v3.html`, card C).

## 0. Reliability comes first (owner, 2026-12-06)

Owner: "make sure its extremely precise and reliable, if everyone switches to this, it could risk their hard-core
status if it fails so it has to be reliable". Hardcore ironmen lose their status on one death; this plugin replaces the
orbs they watch and click to stay alive. These rules outrank every look or convenience rule in this document; when
one conflicts, this section wins, and a feature that cannot meet them ships off or not at all.

- **R1 Exact numbers.** The number in each orb is the game's own value read in the same frame (boosted HP, prayer
  points, run energy and spec energy rounded exactly as the game's orb text rounds them), never smoothed, predicted,
  cached across frames or animated. The fill and the low warnings use the same value. A test compares our text with
  the game orb's own text widget for every value the game can show.
- **R2 Fail safe: never leave the player without orbs.** The game's orbs are only hidden while ours drew
  successfully. Any exception in our state, painter or overlay code, a frame where our overlay did not draw while the
  game orbs are hidden, a missing widget, a layout we do not recognise, or plugin shutdown/disable/crash restores the
  game's own orbs at once (visible, at home, clickable) and keeps them until our orbs draw again; logged once, not per
  frame. Errors in one orb never blank the others.
- **R3 Clicks never lost.** Quick prayers, run and spec clicks always reach the game: the game's click box sits under
  the ring every frame, verified, or the game's own orb is shown at home and our ring there is display-only. Our
  right-click entries are added, never replacing or reordering the game's options. No hotkey or menu of ours can fire
  a game action.
- **R4 Warnings cannot be silenced by bugs.** Low HP/prayer warnings use only R1 values (no estimates); a failure in
  any timer, estimate or cosmetic path cannot stop the number, the fill or the warning from drawing.
- **R5 Estimates look like estimates.** Anything predicted (regen and drain timers, prayer time left) is secondary;
  before it is calibrated it shows "?" or nothing, never a confident wrong value, and never replaces the number in a
  way that hides the real points (the points stay readable: second line, hover, or the Points mode).
- **R6 Proven under stress.** Tests cover login, logout, world hop, loading screens, death and respawn, teleports,
  layout switches (fixed / classic / modern), window resize, minimised minimap, interfaces opening over the orbs,
  stretched mode, UI scale, other plugins moving widgets; plus a soak test: 100 000 game ticks of random state
  changes in which after every frame the invariants hold (number = game value, fill = number, game orbs visible
  whenever ours did not draw, click box under the ring or game orb at home).
- **R7 Light.** Drawing all orbs costs < 0.3 ms per frame at 4K with stretched mode; no allocation per frame in the
  hot path; no extra threads.
- **R8 Live proof.** Every live test checks R1 by reading the game's own orb values next to ours (logged by the test
  shim each tick) and checks R2 by forcing an error in the test build: the game orbs must come back within one frame.

### Reliability rulings (lead, 2026-12-06, from the failure-mode review `reliability-review.md`)
- Prayer: the main number is ALWAYS the prayer points (default text mode Points). Time left / ticks go to the second
  line or the hover box; the "Time left" centre mode stays as an opt-in only if the points stay readable (hover).
- Spec: the main number is ALWAYS the energy (R1). Soulreaper stacks and Rondache charges move to the ring (stacks / 5,
  charges / 20 + notch 10) and the second line; they never replace the energy number. With
  `hideSpecWithoutSpecial`, the game's spec box is hidden for real (not clickable), never invisible-but-clickable.
- Timers before calibration (HP/spec regen after login, hop, death; poison hit line): empty track (no arc) until the
  first observed event; HP ring stays full at full HP.
- Hide-with-side-panel never hides while HP is at or below the low-HP level or within 10 ticks of a hitsplat on the
  player; tooltip says it is not for dangerous content.
- Clicks (C4): the plugin must verify every frame that each ring's click box is under it and not covered by another
  orb's box; any failure gives that orb back to the game. A left click whose point is inside a drawn ring but would
  reach the game world is consumed (nothing happens) rather than walking. Exact placement rule after the live spike.

- Click spot above 100 % size (final reliability review I5, lead 2026-12-06): the game's click spot cannot grow, so
  at sizes where the ring is bigger than it, the plugin shows where the live part is: while the mouse is over a ring,
  a faint circle marks the game's live click spot, and the ring lights (hover cue) only while the mouse is over that
  live spot (driven by the game's own orb option being in the menu). Clicks on the rest of the ring stay consumed
  (never walk). The "UI scale" tooltip says plainly that above 100 % only the marked middle is clickable.

## 1. Intent

One RuneLite plugin that replaces the pile of orb plugins the owner runs today (8 for the orbs alone) with one
sleek, slim, minimal set of HP / Prayer / Run / Special-attack orbs that the player can place anywhere and tune
completely, while keeping the useful features of those plugins. Owner's words: "sleek slim design", "fully
customize it how a player would want it, move the orbs around in any manner", "extremely versatile and
minimalistic". It should be robust and clean enough to submit to the Plugin Hub, like Tab Wheel.

## 2. Goals, non-goals, anti-goals

Goals
- Four orbs in the chosen look (section 4), placeable anywhere, scalable, each part switchable.
- Carry over every feature of the eight prayer plugins the owner named ("all of them") and the orb features of the
  other orb plugins they use (section 6), expressed in the ring's own visual language where possible.
- Status at a glance: poison, venom, disease, overheal, low HP, prayer on/off, stamina, spec armed/affordable.
- Timers that say whether they are exact or estimated.
- Replace what the owner uses of Compact Orbs, so Compact Orbs and the other orb plugins can be switched off.
- Hub-legal techniques only; works in the normal client and in RuneMod.

Non-goals (v1)
- Stat bars beside the inventory (LITE Regen Meters' 25-mode side bars, core Status Bars). Keep those plugins if
  wanted, with their orb meters off.
- Infoboxes (poison, stamina, per-prayer boosts): core Timers / Poison / Prayer keep doing that.
- Skill-level orbs, boss orbs, party orbs.

Anti-goals (a failure even if it "works")
- Clutter: anything loud (screen tints, big tick bars, text banners, sounds) on by default.
- Two plugins fighting over the same orb widgets (flicker, orbs jumping back).
- Clicks that stop working or fall through to the game world.
- Icons or symbols drawn inside the orbs (owner removed them). Redrawn game art (owner wants the game's own art).
- Timers that look exact but drift.
- A settings list like Interface Layout's 122 items with no structure.

## 3. Constraints

- Plugin Hub rules: no automation, no click rebuilding the hub has not approved (Orb Only's own review notes flag
  its rebuilt click regions), no shipping edited Jagex art if it can be derived at runtime.
- RuneLite settings only change through the client (profile file edits get wiped by cloud sync).
- RuneMod: overlays are drawn into the 2D layer, which RM Crisp UI scales 2.4x and sharpens; constantly changing
  regions cost Crisp time and can trip its slow guard (steps down sharpening, then pauses).
- RuneMod also runs my local RM Crisp UI, which can hide orb icons/borders (settings "Hide orb icons", "Hide orb
  borders"). With Super Orbs on, the native orbs are invisible anyway: those two settings are switched off in RuneMod
  when Super Orbs is installed, no Crisp code change. (my call)
- Rollout (my call): local sideload first (RuneMod desktop, then the laptop for parity), Plugin Hub submission once
  it has run well for the owner. Defaults are generic hub defaults; the owner's own setup (column, HP/run order,
  hide minimap etc.) is applied as their settings, not as the defaults.
- The owner's tests run only when no client is open or the owner has stepped away (standing rules); Dev client and
  RuneMod rules from the `runelite` skill apply.

## 4. The look (decided by the owner)

> **Look v2 (owner, 2026-12-06) — supersedes every "liquid", "slosh", "wave" and "outer regen hairline/arc" rule
> below; where an older line says liquid, read "disc".** Owner, after the live test and the edge mockups
> (edges-variants.png, edges-variant-e.png): "give the orbs a solid color so you cant see pixels inside and then give
> the ring around for regen and such a nice smooth ring"; "You can scrap the fluid idea too"; "the health orbs ring
> around the whole orb should be the regen timer, and it doesn't need the detached growing ring on the outside".
> - **Disc**: one flat solid colour filling the whole disc (no fill level, no wave, no slosh, no gloss or shading),
>   = the orb's colour darkened 42 % (so the ring arc reads against it); anti-aliased round edge. Dimmed (prayer off,
>   walking, spec below cost, 0 soul stacks) = the same disc darker (x0.55) with the number at alpha 0.80.
>   Poison / venom / disease: the disc takes that condition colour (darkened the same way).
> - **Rings are smooth**: the ring and every band outside it are anti-aliased circles/arcs (thickness of variant E2:
>   the ring and arcs 1 px thicker than variant E at every scale, as rendered in E2), still with the 1 px gaps between bands. Numbers stay in
>   the game's pixel font with today's shadow/outline rules (outline when the drawn disc colour is light).
> - **What each orb's ring shows** (the coloured part fills clockwise from 12 o'clock; rest = empty track):
>   - **HP: the ring IS the regen timer** = progress to the next HP point (Rapid Heal halves it). The HP value is the
>     number (and the "Colour by health" option still colours ring + disc when on). No separate regen arc outside.
>   - **Spec: the ring is the spec regen timer** = progress to the next +10 % (Lightbearer halves it), the energy is
>     the number (lead's call by analogy with HP; owner may change). With the Soulreaper axe: ring = stacks / 5.
>     With the Rondache worn: ring = charges / 20 with the notch at 10 (bright at 10+), instead of regen.
>   - **Prayer and run: the ring is the value** (points / max, energy / 100) as before.
>   - Nothing grows outside the ring for regen any more ("doesn't need the detached growing ring on the outside").
>     Other outside bands keep their meaning (low rim breathing, armed halo, stamina time, poison hit line, overheal,
>     drain / regen-potion lines) but are drawn smooth.
> - **Flick line** sweeps across the flat disc (same geometry, radius = disc radius). **Dose ghost** becomes a faint
>   segment on the prayer ring from the current value to where one dose would reach.
> - **Look v2.1 (owner, 2026-12-06, after the look-v2 sheet): "the other rings should be the same, and when health
>   goes lower the middle of the orb drains down till empty".** Overrides the Disc and ring bullets above:
>   - **Middle = the value, as a flat solid fill that drains from the top down**: the disc is filled from the bottom
>     up to value / max with the orb's colour (flat, no wave, gloss or motion, smooth anti-aliased round edge and a
>     straight anti-aliased top line); above the level the disc is dark (#1A1A1A at alpha 0.85). Empty = all dark.
>     Changes are instant (no animation). Dim = same fill darker. Poison etc.: the fill takes the condition colour.
>     Light fills (run white, stamina yellow, light colours by level) keep the outline rule for the number.
>   - **Every ring is a timer** (fills clockwise from 12 o'clock toward the next change):
>     HP = regen to the next point (Rapid Heal halves; at full HP full ring); spec = regen to the next +10 %
>     (Lightbearer halves; at 100 % full ring; Soulreaper: stacks / 5; Rondache: charges / 20 + notch 10);
>     prayer = while a prayer is on, progress to the next point drained (the existing drain timer); prayer off = full
>     ring, dimmed with the orb; run = progress to the next whole % of energy from the client's 0-10000 energy
>     ((energy mod 100) / 100: fills while regenerating, runs back while running; at 100 % full ring); with a stamina
>     dose active the run ring is the stamina time left instead (yellow).
>   - The value is shown twice (number + fill), the timer once (ring). No outer timer bands for these any more; the
>     other outer bands (low rim, armed halo, poison hit line, overheal, regen-potion line) stay.
> - **Low warnings v2.1 (owner, 2026-12-06, after look-v21.png: "Looks good, remove the pulse and add it as a
>   feature, change the current warning to flash the inner orb when low hp for a few seconds")**:
>   - Default low warning = **inner flash**: when the value falls to or below its low level (HP "Low hitpoints at",
>     prayer "Low prayer at", run "Low run at"), the orb's inner fill flashes for 3 s: it alternates every 200 ms
>     (2.5 flashes a second) between its normal colour and a bright version (the fill colour mixed 60 % toward
>     white; run's white fill flashes red #FF1F1F instead), then stays normal. It fires when the value crosses into
>     low and again on every further drop while still low (each new hit at low HP re-flashes; lead's call), and
>     re-arms when the value goes back above the level. Reduced motion: steady bright fill for the 3 s, no blinking.
>     Toggles `lowHpFlash`, `lowPrayerFlash`, `lowRunFlash`, on in every preset. Prayer and run follow HP so the three
>     warnings look the same (lead's call; the owner named HP).
>   - 2026-12-30: the flash still lights the whole inside, but the empty part in a dark tint of the orb's colour, so the real
>     level stays readable; the same while the special is armed, and with Reduced motion.
>   - Round 2 rulings (lead, after the sheet): the flash lights the WHOLE inner disc (filled and empty part alike,
>     fill colour mixed 60 % toward white; run: #FF1F1F), not just the fill, so it reads at low values where the
>     fill is a sliver. Only HP re-flashes on a further drop while low (each hit); prayer and run flash once on
>     crossing into low (they drain point by point, so re-flashing would blink non-stop) and re-arm above the level.
>   - The **breathing outer rim ("pulse")** stays as an optional feature: `lowHpRim`, `lowPrayerRim`, `lowRunRim`
>     default OFF in every preset (tooltips say "optional pulse"). Both may be on together.
>   - Dimmed orbs (prayer off, walking, spec below cost) dim their ring too (x0.55), not only the fill.
> - **Spec cost mark moves to the fill** (lead ruling after the 8b review): `specNotch` ("Spec cost mark", on in PvM and
>   Everything) draws a short 1 px light tick on the disc edge, both sides, at height cost / 100, like a level mark on a
>   glass; it never sits on the timer ring. Rondache: charges are the ring, a mark at 10 on the ring stays.
> - Settings removed: `liquid`, `slosh`, `liquidStyle` (and their Feature rows / preset values / tooltips); the
>   "Liquid inside the orbs" row in section 11 is retired.

- **Style C, "ring + soft liquid"**: a thin coloured ring is the main gauge (fills clockwise from 12 o'clock); behind
  it, inside the dark disc, a faint see-through liquid at the same level with a gently moving wave line on top
  (two offset sine layers + a brighter surface line). When the value drops sharply (a hit) the surface sloshes and
  settles over ~1.5 s.
- **Brightness (owner, 2026-12-05 evening: "Game bright looks good")**: the liquid is near-opaque (alpha 0.92) and
  shaded like the game's own orb spheres: radial gradient, highlight up-left (30 % toward white), the orb colour
  at 55 %, edge 45 % toward black. Colours stay as below (variant C of `ref/look/brightness-variants.png`; D with the
  game's gold run / blue spec was not picked). Numbers: see "Sharp like the game's orbs" below.
  "Dim means off" still applies (x0.55).
- **Numbers only.** No icons or symbols inside the orbs (owner: "remove the symbols").
- **Stronger colours** (owner: "more saturated"): HP **pure red #FF0000** (owner, 2026-12-05: "change the green for hp
  to the pure red since im not poisoned": green means poisoned, like the game); the old ramp #22E35A (>=80 %) ->
  #FFC21A (50 %) -> #FF3030 (<=25 %) is the option "Colour by health", default off;
  prayer **cyan** #12D8FF (owner); run #F4F4F4, turning **yellow #FFCC00 while a stamina potion is active** (owner, 2026-12-05: "When stamina is off it should be white, on - yellow"; the game's run gold); spec **purple** #A45CFF (my call: cyan was taken by prayer, and the
  owner likes purple); poison #5EE016, venom #00B386, disease #E89A1C; overheal pale mint #B8FFC4.
- **Size = the game's own orbs (owner, 2026-12-05: "Make them the same size as the normal orbs")**: measured in game,
  the native orb is 32 px across its frame with a 26 px fill at 1x. So at scale 1.0: disc 32 px (radius 16); ring,
  outline and liquid radii are in the "Sharp" bullet below; empty track #45514C; outer timer hairline 1 px at radius
  17.5, overheal arc 2 px at radius 17, breathing rim 2 px at radius 19, armed halo radius 16.5. Centre spacing =
  32 + gap (gap default 8 -> 40). Scales 0.6x-2x. This also makes the ring about the size of the native click box
  (57x34), which matters because the click area is the native box (section 12, G2). (Was Astra's 44 px disc.)
- **Sharp like the game's orbs (owner, 2026-12-05: "Can you make them look as sharp as the original orbs?")**. The
  owner plays in Stretched Mode (nearest-neighbour blow-up), which smears anti-aliased edges and small smoothed text.
  Picked variant D of `ref/look/sharpness-variants.png`:
  - Pixel grid: with s = scale, R = round(16 s), outline width o = max(1, round(s)), ring width w = max(1, round(2 s)).
    Box = 2R square, centre = box origin + R (whole pixels). Outer near-black outline (#0B0B0B, alpha 0.85) covers
    radii R-o..R; empty track + coloured ring band cover R-o-w..R-o (butt caps are not used: the arc keeps round caps);
    liquid/disc clipped to R-o-w, drawn 1 px larger underneath the ring so no seam shows.
  - **Pixel-exact rings (Fable review, lead ruling 2026-12-05):** every ring-shaped layer (disc edge, outline, track,
    coloured arc with its round caps, hairline lane, overheal arc, halo, breathing rim) is rasterised by our own
    distance test on pixel centres (plus an angle test for arcs, cap discs for round caps), not by Java2D stroke/fill
    with AA off, which drops 17-42 % of a translucent 1 px circle and changes shape with unrelated graphics state.
    Static layers are cached per (R, o, w, colours); the arc is drawn the same way per frame. No band has gaps or
    holes at any scale 0.6-2.0. Bands outside R never share pixels and keep a 1 px gap: halo [R, R+o), lane
    [R+o+1, R+2o+1), overheal on the lane's band (it replaces the lane while shown), breathing rim
    [R+2o+2, R+2o+2+o'), o' = max(1, round(2 s)); the overlay pad covers the outermost band. Flick dot, notch
    and every small mark are centred on whole pixels.
  - Shape anti-aliasing OFF (hard pixel edges like the sprites); text anti-aliasing OFF; fractional metrics OFF.
  - Numbers in the game's own font, RuneLite `FontManager.getRunescapeSmallFont()` at size x m, m = max(1, floor(s))
    (whole multiples only, so the pixel font stays crisp and never grows faster than the orb; was x round(s)),
    white, with ONE black 1-px shadow at (+o,+o) like the game; no 8-way outline. Text drawn opaque (dimmed text uses
    a pre-mixed colour, not alpha). Text position on whole pixels. A second line uses the same font; whether both
    lines fit is decided per text SHAPE (every digit measured as the widest digit), never per live value, so the
    second line and the main number never blink or jump while a number counts; where the shape does not fit the
    second line moves out of the disc at that scale (measured: it fits inside from a size of 130 % up to 195 %, the font doubles at 200 %; SecondLineSizesTest keeps this). Owner round 1 (2026-12-07): where it does not fit, it is drawn as a small label just under the ring, centred, same colours and outline rules, and skipped where it would lie on another ring. The room for it (a strip under the ring) is part of the overlay's size whenever the settings can ever show such a line for that orb (prayer: Time left/Ticks/Auto or the flick trainer; spec: soul stacks or Rondache charges), so the size never follows the game and RuneLite's edge clamp never moves a ring when the line comes or goes (fix round 1).
  - Prayer time of 10 minutes or more shows whole minutes with an "m", e.g. "12m" (prior art: Orb Only shows "12m"
    the same way); under 10 minutes "m:ss". Owner confirmed: "12m is good".
  This replaced the earlier "numbers with a dark outline" and the r14.5 / 2.5 px ring.
  - Light liquid: when the liquid's own colour has relative luminance > 0.62 and the orb is not dimmed (run #F4F4F4
    and stamina yellow #FFCC00 qualify; dimmed run does not), the shadow becomes a 1 px black outline on all four
    sides at every fill level (the fill line moving behind the digits must never pop the outline on or off) so a
    white number stays readable (lead call; Fable re-review 2026-12-05).
  - At scales where the main number does not fit inside the liquid circle (e.g. "100" at 0.6x) it is still drawn
    whole and centred, overlapping the ring a little: readable beats tidy; no shrunk pixel font (lead call). The
    overlay's size grows with the widest text shape so no text pixel is ever cut off.
- **Number colours by level (owner, 2026-12-05, from drippybacon/orb-only issue #1, ShaanOSRS's request; idea only, no
  code copied; Orb Only is BSD-2)**. One toggle, default ON (changed 2026-12-06, reliability round B, I3: the game colours its numbers the same way, so a low orb must not read like a healthy one), in the Look section: "Number colours by level". When on,
  each orb's number changes colour with how full it is, like the game's own orb numbers. Fraction f: HP current/base
  (overheal counts as full), prayer points/level, run energy/100, spec energy/100, each clamped 0..1.
  - Colour: a two-step fade through a middle colour mid = per-channel max(full, low): f >= 0.5 ->
    lerp(mid, full, 2f-1); f < 0.5 -> lerp(low, mid, 2f); always opaque. With the defaults full #00FF00 and low
    #FF0000, mid is yellow and this is the game's own formula exactly (red = 2(1-f)*255 above half, green = 2f*255
    below; measured in game: prayer 69/99 -> #97FF00, formula 155 vs 151 measured from a screenshot): green when
    full, yellow at half, red when empty. Custom colours fade sensibly (equal colours stay constant). (Was a summed
    formula that only faded for the default pair; Fable review.)
  - "Full colour" (default #00FF00) and "Low colour" (default #FF0000) are settings, shown under the toggle.
  - "Smooth fade" (default ON). OFF = instant steps: f > 0.5 full colour, 0.25 < f <= 0.5 mid
    (yellow by default), f <= 0.25 low colour.
  - Applies to all four orbs and to the first line of text only (second line stays white). Time/ticks text uses the
    same colour (it still describes that orb's level).
  - Legibility: while the toggle is on, the number's single black shadow becomes a 1 px black outline on all four
    sides (+-o px), so a green number still reads on the green HP liquid.
  - Not taken from the issue: font choice, label positions, per-orb label toggles, hiding orb icons (our orbs have
    no icons; numbers can already be hidden per feature).
- **"Dim means off"**: a resource that is switched off (prayer with no prayer on, run while walking) shows its liquid
  at ~55 % strength and its number at 80 %. One rule for all orbs.
- Low HP (< 20 %): a thin red rim outside the ring breathes 20-55 % opacity over 1.8 s; never flashes. Reduced
  motion setting holds it at 40 %.

- **Flick line (owner, 2026-12-05: "make sure prayer gets the line going through it for the tick flicking help")**:
  the core Prayer plugin's orb flick helper, in our pixel grid. Each 600 ms game tick a vertical line sweeps across
  the prayer orb's liquid circle from left to right: with t = tick progress 0..1 (from the last GameTick, like core
  `PrayerPlugin.getTickProgress`), x = cx - r cos(pi t) (the line's centre: the o-wide band is centred on it, so t and 1-t mirror exactly), and the line spans the circle's chord there, half-height
  r sin(pi t), r = the liquid radius R-o-w. Width o px, whole pixels; drawn over the liquid, under the number. A 1 px near-black edge (#0B0B0B, opaque) sits
  on its left and right side, inside the liquid clip, so the line reads on the lit liquid as well as on the dark disc.
  Painter rule (review, 2026-12-05): whenever a flick line is drawn on an orb, that orb's number uses the 4-side
  outline (as `textOutline`), so a white number never fuses with a white line; the state builder need not set it.
  Colour setting `flickLineColour`, default white #FFFFFF (core's cyan would vanish on our cyan liquid). Shown while
  any prayer is on and through the current sweep after the last one turns off. It stops at the next game tick.
  `flickLineAlways` (default off) shows it whenever logged in. Toggle `flickLine`, default ON in all presets.
  Credit: core RuneLite PrayerFlickOverlay (BSD-2) for the sweep formula.
  Live test 2026-12-06: the line was painted but never fed (no tick clock wired; owner: "I still dont see the tick
  helper bar going through the orb"). Wiring it is pulled forward from Task 9: a FlickClock fed by GameTick
  (System.nanoTime at the tick), progress = min(1, elapsed / 600 ms) each frame, shown per the rules above.

### How states show without symbols

| State | Shown as |
|---|---|
| HP poisoned / venomed / diseased | liquid takes the condition colour; ring stays HP red (or the ramp colour when "Colour by health" is on) |
| Next poison/venom hit | outer hairline counts down the 18 s cycle (priority over regen) |
| Overheal | ring full + a 2 px pale mint arc outside, length = excess / base |
| HP regen | arc in the outer lane all round the HP ring, clockwise from 12 o'clock = progress to the next point (Rapid Heal halves it), lane width, light colour, readable at a glance like the core Regeneration Meter ring (owner 2026-12-06: "the health regen bar should be around the hp orb itself"); replaces LITE Regen Meter's bar under the orb |
| Prayer on / off | full vs dim liquid; flick dot only while a prayer is on |
| Prayer drain progress | outer hairline = progress toward losing the next point (Prayer Drain Timer's meter) |
| Prayer regen potion active, no drain | outer hairline in a lighter cyan counts the 12-tick regen interval |
| Prayer dose fits | a faint "ghost" line in the liquid at the level one dose would reach (core Prayer dose ring / LITE dose bar) |
| Low prayer | prayer ring rim breathes (same motion as low HP), threshold configurable |
| Quick prayers off where you asked to be reminded | prayer rim breathes amber (Prayer Reminder, in ring form) |
| Run on / walking | run ON = yellow #FFCC00 fill + ring (owner, 2026-12-06 live test: "my run is on so make sure it changes to yellow"); walking = white #F4F4F4, dimmed |
| Run almost empty | at or below "Low run at" (default 15 %) the run orb's rim flashes red, the same breathing red as low HP (owner, 2026-12-05: "Make run flash red when almost out of sprint energy"); on by default in all presets |
| Stamina active | fill + ring turn orange #FF8A1F (lead, 2026-12-06: yellow now means run on, so stamina needs its own colour); the ring = stamina time left |
| Spec cost | small notch on the ring at the equipped weapon's cost, from the game's own data (enum 906, value = energy x 10, read at runtime; values below 50 = a special that uses something other than energy: no notch, not dimmed; not listed = no special) |
| Spec below cost | liquid dimmed |
| Spec armed | ring brightens + a second thin purple ring just outside ("halo") until the attack resolves |
| Weapon has no special | spec orb stays in its place showing the energy dimmed, no cost mark, no armed halo (option: hide it) |
| Soulreaper axe wielded (`ItemID.SOULREAPER`, `SOULREAPER_AXE_ORN`) | Behead uses soul stacks, not energy (owner, 2026-12-05: "include spec orbs for the rondache and soul reaper axe"): the spec orb shows the stacks instead of energy: number = stacks 0-5 (`VarPlayerID.SOULREAPER_STACKS`), liquid = stacks / 5, spec purple; dimmed at 0 stacks (nothing to behead with); no energy-cost notch. Back to energy when another weapon is wielded. Toggle `specSoulStacks`, on in all presets |
| Rondache worn (shield slot, `ItemID.RONDACHE`) | Shield Slam uses rondache charges 0-20 (`VarbitID.RONDACHE_CHARGES`), usable at 10 or more, separate from the main weapon's energy special: the spec orb keeps showing energy for the main weapon, and the outer lane becomes a charge arc = charges / 20 with a notch at 10 (lane is dim below 10, bright spec purple at 10+, so "slam ready" reads at a glance); it takes the lane over the spec regen hairline while the rondache is worn. If the main weapon has no special, the orb shows the charges as its main content (number 0-20, liquid charges / 20, notch at 10, dimmed below 10). Toggle `specRondache`, on in all presets |
| Spec regen | same lane arc as HP regen = time to next +10 % (Lightbearer halves it) |

Outer-lane priority (only one hairline per orb): HP = poison/venom hit > overheal > regen. Prayer = drain progress
(while praying) > regen-potion interval. Run = stamina. Spec = regen.

### What the centre shows

- HP, run, spec: the number (option: percent).
- Prayer (owner asked for time left and ticks; reliability ruling C3): the main number is ALWAYS the prayer points.
  The setting picks the extra line under it: **Points** (default, none) / **Time left** / **Ticks to next point** /
  Auto (= time left). Time left shows m:ss (s below a minute); ticks show e.g. "4t"; unknown (before the first observed
  drain) shows "?" on the extra line only. The extra line shows while a prayer is on: inside the disc where it fits (a
  size of 130 % up to 195 %), elsewhere as a label under the ring (owner round 1; setting renamed "Prayer time line").
- Prayer time line adds an extra reading in Time left, Ticks and Auto. The spec orb's number is always the energy; soul stacks and Rondache charges are the ring and the extra line (ruling I5).
- Show orb icons (Look, off by default, owner round 1): each ring draws the game's current icon of that orb (sprite id read
  from the game's icon widget every frame, never its opacity), centred in the disc, behind the outlined number.
- Single rings ("Move orbs as a group" off, owner round 1): a ring whose disc or click box would overlap one already
  placed (HP, prayer, run, spec; a ring the player moved gives way) is drawn at the nearest free spot inside the canvas;
  its saved spot is not rewritten. Switching the group off with no saved single spots starts each ring where it sat in
  the group (that spot is saved).
- Settings for features that are not built yet (hub items, tasks 9-12) are off in every preset and are listed in the planned list of the wiring test, which may only shrink.
- Number hidden: the orb still works as a pure gauge.

## 5. Approaches (owner informed; approach 1 chosen)

1. **Own overlay orbs + the game's orbs kept invisible underneath (chosen).** Each orb is a RuneLite overlay we draw
   (Graphics2D arcs + liquid path, anti-aliased, `STROKE_PURE`, the recipe Interface Layout uses at
   `OrbTimers.java:190-196`). The native orb widgets stay alive but invisible (opacity 255, NOT `setHidden`, which
   breaks clicks and broke Compact Orbs before) and are moved under each ring with `setForcedPosition` (how Compact
   Orbs' `DetachedOrb` does it), so left-click toggles and right-click menus keep working. Re-applied on the orb
   update scripts / `BeforeRender`.
2. Restyle the native widgets with sprite overrides (Orb Only's backgrounds, resource-pack style). Cannot animate a
   liquid or place freely. Dropped.
3. Own overlay + native orbs hidden + clicks rebuilt from menu entries (Orb Only). Its own review notes say the hub
   has not approved that part. Dropped.

## 6. Features and where each comes from

v1 = in the first release; later = after v1; out = not carried, with the reason. "Off" = default off.

| Source plugin | Feature | Plan |
|---|---|---|
| Prayer Drain Timer | progress to next point lost (meter) | v1: prayer outer hairline |
| | ticks until next point lost (owner asked) | v1: centre mode "Ticks" |
| | calibrating "?" until the first drain | v1 |
| | low-prayer colour | v1: breathing rim |
| | drain number (amount / resistance) | out: replaced by ticks/time |
| | ping + server-load delay model | out: our counter runs in game ticks; ping only matters for flick timing (see Flick trainer) |
| Quick Prayer Preview | hover the prayer orb -> the quick prayers' icons (game sprites) | v1 (tooltip, not on the orb) |
| Prayer Regeneration Helper | 12-tick regen countdown | v1: lighter cyan hairline |
| | "sip a regen potion" reminder when none active and one is carried | v1: subtle rim cue; text banner = option, off |
| One Tick Flick | tick bar, target zone, click marks, combo counter | v1 as "Flick trainer" (off): a hand sweeps the prayer ring once per tick, target zone as an arc, clicks as marks on the ring, combo as small text; latency offset setting |
| | overhead/overlay prayer bar | v1: "Prayer bar above player" option (off) |
| One Tick Flick Metronome | tick/tock sounds | v1 (off), two volumes |
| Prayer Helper | warning at or below N prayer | v1: breathing rim at N; optional notification |
| Prayer Reminder | warning when quick prayers are off, per region, after N ticks | v1: amber breathing rim; region list via right-click on the prayer orb "Remind me here"; full-screen tint = option, off |
| Core Prayer | flick indicator | v1: flick dot (12 o'clock, lit first 120 ms of each tick) |
| | prayer bar over player | v1 (shared with One Tick Flick option) |
| | dose ring | v1: ghost line |
| | orb tooltip (time left, bonus) | v1: hover tooltip |
| | replace orb text with time | v1: centre modes |
| | per-prayer boost infoboxes, prayer book reorder | out: not orb features; keep core Prayer for them |
| LITE Regen Meters | HP / spec regen meters | v1: hairlines |
| | prayer dose flash | v1: ghost line |
| | poison tooltip (next damage, time to next, time to cure) | v1: HP hover tooltip |
| | HP regen notification before next point | later |
| | side stat bars, poison infobox, heart icon swap | out (non-goal / no icons); keep LITE for side bars with its orb meters off |
| Spec Regen Timer | hover: time to full / next spec, specs available | v1: spec hover tooltip; needs a weapon-cost table (licence check) |
| Click Minimap Orbs | no click-through on the orbs | v1: on by default |
| | hide spec orb when the weapon has no special | v1 option |
| Compact Orbs (what the owner uses) | vertical stack bottom-right, HP/run swapped | v1: free placement + layouts (section 7) |
| | hide minimap; hide XP, world map, store, activity adviser, wiki | v1: "Hide" section |
| | detached utility orbs, minimap hotkey | later |
| Core Regeneration Meter | HP + spec arcs | v1 (same hairlines) |
| Core Run Energy | run time left / tooltip | v1: run hover tooltip (time to empty / full, weight) |
| Core Timers / Poison | stamina timer, antipoison immunity, disease | stamina + disease v1; immunity later (needs a non-symbol cue) |
| (new, owner) | overhead prayers without the badge, stronger colour | GATED, see section 9 |

## 7. Layout and placement

- "Move as a group" (default on) = ONE overlay holding all four orbs in a chosen arrangement: **Row, Column, 2x2,
  Arc around the minimap** (Astra's three studies + column for the owner's current vertical stack). Alt-drag moves
  the group. Order editable (default for the owner: their current Compact Orbs order). Gap setting.
- Group off = four separate overlays, each Alt-dragged anywhere. Turning the group back on keeps the group's own
  last position; each orb's free position is remembered for the next time the group is off. (my call)
- Positions are stored by RuneLite (one per overlay, synced like any setting); no per-display-mode storage in v1.
- Free placement anywhere applies to the resizable layouts. **Fixed mode (live fix, 2026-12-06):** one orb per
  resource. Each ring is pinned on its game orb's own spot (no free placement, no group, not draggable; the overlay
  follows the spot), the game orb's art is hidden under it and clicks go through the game's own box as usual. If an
  orb cannot be reached (spot not known yet, box does not fit) the game's orb is shown at home and our ring is not
  drawn there: never both, never a display-only ring on top of a game orb (R2/R3).
- **Opacity** `opacity` (20 to 100 %, default 100): the finished picture of an orb, bar or our own compass fades as one
  before its number is painted, so the number stays solid and nothing shows through twice. Full strength while the orb
  has something to tell (the rule of "Hide orbs when idle"), under the mouse or its menu and with Alt held.
- **UI scale** (owner, 2026-12-05: "Give it a ui scaling option too"): the setting `scalePercent` is shown as
  "UI scale", 60-200 %, top of the Look section, for all orbs; optional per-orb override later. (It already scales
  with the game in Stretched Mode, because it draws on the game canvas.)
- Fixed, resizable classic, resizable modern; minimised minimap (widget group 895) handled.
- "Hide" section: game minimap, XP drops orb, world map orb, store, activity adviser, wiki banner (each a tick box),
  plus compass and Logout-X button (Compact Orbs parity, owner 2026-12-05; resizable layouts only, the tooltips say
  so). No Grid Master item: the game has no such widget and Compact Orbs has it commented out (lead ruling).
- **Compact Orbs parity (owner, 2026-12-05: "it will also include all of the compact orb feature too correct, toggling
  the minimap, ect?")**. Compact Orbs (its-cue, BSD-2) is what the owner uses today; everything it does that the owner
  could miss is in v1:
  - **Minimap toggle**: a hotkey (`minimapToggleKey`, Keybind, default unset) and a right-click option "Toggle minimap"
    on the orbs show/hide the game minimap (same as ticking "Hide minimap"; state remembered). A quick toggle never
    switches the preset to Custom (it is not a preset edit; lead ruling). The hotkey never fires and never eats the
    key while text is being entered (chat line with text, a chat-box dialog such as bank search or Enter amount,
    world map search, any focused input field); a plain letter, digit or symbol without Ctrl/Alt fires only while
    Key Remapping's "Press Enter to Chat..." lock is showing, otherwise it is passed on untouched (the tooltip
    advises an F-key or a Ctrl/Alt combination). The right-click entry is put into the hover menu every client tick
    while the mouse is over a drawn ring (and again when a menu opens), on every orb (HP included): where the game adds
    no option the entry sits under Cancel so a right-click still opens a menu; otherwise just above Cancel, under the
    game's options. It never replaces or reorders the game's options, is never the left-click action, and a click on
    it only toggles while a menu holding it is open. "Hide minimap" hides the round dark frame and the pieces around
    the map too (resizable layouts).
  - Orb order / swapping, placement, layouts, no click-through, spec tracker for the Soulreaper axe and Rondache,
    text colours: already covered (sections 4, 7, 8).
  - "Hide orbs with the side panel" (`hideWithSidePanel`, default off, resizable modern only): the orbs hide while the
    inventory side panel is closed, like Compact Orbs' "Hide orbs with inventory tab": rings not drawn AND the four
    game orb boxes hidden (nothing shown, nothing clickable), remembered and restored exactly when the panel opens,
    the option is unticked, the layout changes or the plugin stops. This is the one place the "no setHidden on
    native orb widgets" rule does not apply (lead ruling, Fable 7b review I1 option B). Ignored during cutscenes;
    a short closed-flag on world hop must not drop the rings (Compact Orbs notes it).
  - **Detached minimap (owner, 2026-12-05: "add detached mini map cause this will hopefully be an approved plugin so its
    for EVERYONE")**: option `detachedMinimap` (default off, resizable layouts; default ON since 2026-12-13, Lubyx's report: with default
    settings the minimap must Alt-drag like every face, and a never-moved minimap is left completely untouched). When on, the game minimap and its
    cluster (compass, world map orb, XP orb, store, activity adviser, wiki banner, Logout-X; our orbs keep their own
    placement) become one movable block: Alt-drag it anywhere like the orbs; it stays fully clickable (walk-here
    clicks, compass click, the cluster's buttons, right-click menus), never clicks through to the world, and goes
    back to the game's own place when turned off, on fixed mode, or when the plugin stops. "The game's own place"
    includes RuneLite's own movable minimap (live test 2026-12-06): if the player Alt-dragged RuneLite's minimap
    box, the block starts there when first switched on (no jump), and while the option is off the plugin keeps the
    minimap exactly where RuneLite puts it (container only, as RuneLite does), never in the game's corner. Same widget method as the
    orbs (expander + forced position, section 12 G2); prior art and the recipe to read first: Interface Layout's
    `MinimapViewport`, `MinimapClickProtection`, `FreePositionController` (BSD-2) and Compact Orbs' detached minimap
    (BSD-2); credit both. "Hide minimap" and the minimap toggle still work on the detached block.
  - Not taken: detached utility orbs as separate pieces (they move with the minimap block instead), Compact Orbs' own toggle button
    widget (the hotkey + right-click option replace it), legacy Grid Master layout options.
- Any orb can be switched off entirely (its native orb then goes back to the game's own place, visible).

## 8. Clicks

- The invisible native orb sits exactly under the ring (setForcedPosition each frame the overlay moves). Left-click
  quick prayers / run / spec as today; right-click menus unchanged (Select quick prayers, etc.).
- No click-through on the orb area (native `setNoClickThrough`).
- Hit box: the native orb box (orb + number tab) may be larger than the ring. Plan: size/offset the native widget so
  the hit area matches the ring disc as closely as the widget allows; Interface Layout's circle hit test
  (`CircularOrbInput.java:101,155`) is the reference. To be proven in the spike (G2).
- If G2 shows the native box cannot scale or follow (my call on what gives way): placement and hub-legal clicks win;
  the visual scale range stays 0.6x-2x but the click area stays the native orb size, centred on the ring. Rebuilt
  clicks (approach 3) stay out.

## 9. Overhead prayers (GATED)

Owner: the icons must stay the game's own art, badge removed, more saturated. Research so far: the badge is part of
sprite 440 (24 frames, tan or purple disc); a runtime strip works (`tools/strip_badge.py`: tan colour family /
frame-22 match, glyph pixels untouched, all 24 clean). BUT no hub plugin hides the native head icon; RuneLite's
`getSpriteOverrides()` is keyed by sprite id (single image) and the Resource Packs plugin's override list does not
include 440, so there may be no hub-legal way to replace head icons. Customize a Lot only draws its own icon on top.
- OWNER ANSWERED (2026-12-05): changing EVERY player's overheads is fine ("Yes im okay"); if the normal client
  cannot do it, BUILD IT FOR RUNEMOD ("yes build it for runemod") as a local RuneMod-only part.
  Example shown: ref/overhead-demo/overhead-example.png. Missiles arrow is thin without its badge: optional 1 px dark
  edge added AROUND the glyph (game pixels untouched), ref/overhead-demo/overhead-edge.png; OWNER PICKED B = thin dark edge ON by default (setting to turn off).
- Spike G1 decides: (a) does overriding 440 or editing the client's loaded head-icon sprites change what is drawn;
  (b) in RuneMod, are head icons drawn by the 2D layer at all.
- If yes: strip + saturate at runtime from the client's own sprite (nothing edited shipped); scope then follows the
  mechanism (an override is global = every player; "own player only" possible only if we draw it ourselves).
- If no: overheads move to "later" (or a RuneMod-only local build), and the owner is told plainly.

## 10. Timers: exact or estimate

| Timer | Source | Exactness |
|---|---|---|
| Stamina time left | varbit | exact |
| Spec regen to +10 % | 50-tick counter (25 with Lightbearer), reset when energy changes | exact after first observed regen |
| HP regen | 100-tick counter (50 Rapid Heal) | estimate until the first observed regen, then exact |
| Next poison/venom hit | 30-tick cycle, resynced on the poison hitsplat | estimate until the first hit |
| Prayer ticks to next point / time left | drain counter: +sum(drain effects) per tick vs resistance 60 + 2 x bonus | "?" until the first observed drain, then exact while prayers/bonus unchanged |
| Prayer regen potion interval | 12 ticks | exact after the first point |
| Run time to empty / full | weight + agility formula (core Run Energy) | estimate |
The settings list shows "(estimate)" next to the estimated ones.

## 11. Settings (simple first)

**Every setting explains itself (owner, 2026-12-05: "Make sure each setting gets an explanation tool tip")**: every
config item and section has a description (RuneLite shows it as the hover tooltip) in plain words: what it does, what
you see when it is on, its default and range or unit where it has one, and any setting it depends on (e.g. "Needs Flick
line on"). One or two short sentences, no jargon, no internal names; British spelling as in the rest of the list.

Top: **Preset**: Minimal (default) / PvM / Everything / Custom. A preset only sets the tick boxes below; changing any
box switches to Custom.
- Minimal: rings + liquid + numbers, statuses, regen hairlines, prayer Auto, no sounds or banners.
- PvM: + flick dot, prayer ticks, dose ghost line, spec notch, low-prayer warning.
- Everything: + flick trainer, metronome, tooltips, reminders.
Sections (collapsed by default): Layout · Look (liquid motion Lively/Calm/Still, colours, scale, reduced motion) ·
Hitpoints · Prayer · Run · Special attack · Alerts & sounds · Hide game parts · Fine tuning (Overheads only if
that feature ships; see below).
Every item: plain name, one-line tooltip, applies live. Loud features default off.

**Simple to use, room to fine-tune (owner, 2026-12-05: "Make sure its simple for people to navigate and use and
fine tuning for those who like to")**. Three levels, so a new player never has to open more than the top:
1. **Works with no setup.** Installing it gives sensible orbs (Minimal) next to the minimap; nothing needs changing.
2. **Top of the list, no section, always visible (at most 4 items):** Preset, UI scale, Arrangement (Row / Column /
   2x2 / Arc), Number colours by level. Everyday choices only.
3. **Sections, all collapsed:** Layout · Look · Hitpoints · Prayer · Run · Special attack · Alerts & sounds · Hide game
   parts · **Fine tuning** (last). Inside a section: the on/off features first, most used at the top; a feature's own
   colour / threshold / option sits directly under it (e.g. "Flick line" -> "Flick line colour" -> "Always show
   flick line"). Numbers that almost nobody touches (timings, latency, flick zone, breathing speed, slosh strength,
   per-orb scale, volumes beyond on/off) live in **Fine tuning**, each named after the feature it tunes.
Also: no setting for a feature that is not in this release (it appears when the feature ships); names say the
outcome ("Low run red flash"), not the mechanism; RuneLite's own "Reset" on the plugin returns everything to Minimal.
Tested in Task 12: at most 4 unsectioned items; every dependent item directly after its parent; every Fine tuning
item names a feature that exists; no item for an unbuilt feature.

### Every feature has its own toggle (owner, 2026-12-05: "I want a toggle for every feature")

Each row is one tick box (or a value next to its tick box). Presets only set these boxes. M = Minimal, P = PvM,
E = Everything (x = on). Updated 2026-12-07 to match the build (one row per box, settings order; overheads, slosh and
per-orb scale are not in this release and come back with their own plans).

| Section | Toggle (key) | M | P | E |
|---|---|---|---|---|
| Top | Number colours by level `numberLevelColours` (+ full colour, low colour, smooth fade) | x | x | x |
| Layout | Move orbs as a group `groupOrbs` (+ arrangement, order, gap) | x | x | x |
| Layout | Show hitpoints orb `orbEnabled_HP` | x | x | x |
| Layout | Show prayer orb `orbEnabled_PRAYER` | x | x | x |
| Layout | Show run orb `orbEnabled_RUN` | x | x | x |
| Layout | Show special attack orb `orbEnabled_SPEC` | x | x | x |
| Layout | Show compass orb `orbEnabled_COMPASS` | x | x | x |
| Layout | Show world map orb `orbEnabled_WORLD_MAP` | x | x | x |
| Layout | Show XP orb `orbEnabled_XP_ORB` | x | x | x |
| Layout | Stop clicks passing through `noClickThrough` | x | x | x |
| Layout | Right-click Toggle minimap `minimapToggleMenu` (+ hotkey `minimapToggleKey`) | x | x | x |
| Layout | Minimap eye button `minimapToggleButton` | - | - | - |
| Layout | Hide orbs with the side panel `hideWithSidePanel` | | | |
| Layout | Detached minimap `detachedMinimap` | x | x | x |
| Look | Number in hitpoints orb `showNumber_HP` | x | x | x |
| Look | Number in prayer orb `showNumber_PRAYER` | x | x | x |
| Look | Number in run orb `showNumber_RUN` | x | x | x |
| Look | Number in special attack orb `showNumber_SPEC` | x | x | x |
| Look | Show percent instead of number `showPercent` | | | |
| Look | Restore preview `restorePreview` | | | |
| Look | Dim when switched off `dimWhenOff` | x | x | x |
| Look | Reduced motion `reducedMotion` | | | |
| Hitpoints | Hitpoint regen ring `hpRegenLine` | x | x | x |
| Hitpoints | Low hitpoints flash `lowHpFlash` (+ `lowHpPercent`, default 20 %) | x | x | x |
| Hitpoints | Show last hit `lastHit` | | | |
| Hitpoints | Low hitpoints optional pulse `lowHpRim` | | | |
| Hitpoints | Safety marks `safetyMarks` | | | |
| Hitpoints | Next poison/venom hit line `poisonHitLine` | x | x | x |
| Hitpoints | Poison colour `poisonColour` | x | x | x |
| Hitpoints | Venom colour `venomColour` | x | x | x |
| Hitpoints | Disease colour `diseaseColour` | x | x | x |
| Hitpoints | Condition patterns `conditionPatterns` | | | |
| Hitpoints | Colour by health `hpColourRamp` (off = pure red) | | | |
| Hitpoints | Hitpoints hover tooltip `hpTooltip` | | x | x |
| Prayer | Prayer time line: Points (none) / Time left / Ticks / Auto / Time only `prayerTextMode` (Points in Minimal and PvM, Time left in Everything) | | | |
| Prayer | Drain progress ring `drainLine` | x | x | x |
| Prayer | Flick line `flickLine` (+ colour `flickLineColour`, always show `flickLineAlways`) | x | x | x |
| Prayer | Flick dot `flickDot` | | x | x |
| Prayer | Dose ghost line `doseGhost` | | x | x |
| Prayer | Prayer dose preview `prayerDosePreview` | | | |
| Prayer | Regen-potion interval line `regenPotionLine` | x | x | x |
| Prayer | Low prayer flash `lowPrayerFlash` (+ `lowPrayerAt`, default 10) | x | x | x |
| Prayer | Soft low-prayer pulse `lowPrayerPulse` (brightens the current fill every two seconds in place of the flash, steady with reduced motion) | | | |
| Prayer | Low prayer optional pulse `lowPrayerRim` | | | |
| Prayer | Prayer hover tooltip `prayerTooltip` | | x | x |
| Prayer | Quick prayers in the tooltip `quickPrayerPreview` | | x | x |
| Prayer | Flick trainer `flickTrainer` (+ zone, latency) | | | |
| Prayer | Prayer bar above player `prayerBar` | | | |
| Run | Run ring `runRingMode` (default Next percent timer) | | | |
| Run | Run orb text: Percentage / Time left (second line; beside the number on a wide enough bar) / Time only `runTextMode` (default Percentage in every preset; the time only while energy goes down) | | | |
| Run | Stamina time ring `staminaLine` | x | x | x |
| Run | Low run flash `lowRunFlash` (+ `lowRunAt`, default 15 %) | x | x | x |
| Run | Low run optional pulse `lowRunRim` | | | |
| Run | Run hover tooltip `runTooltip` | | x | x |
| Special attack | Spec cost mark `specNotch` | | x | x |
| Special attack | Dim below cost `specDimBelowCost` | x | x | x |
| Special attack | Highlight when spec is on `armedHalo` | x | x | x |
| Special attack | Spec regen ring `specRegenLine` | x | x | x |
| Special attack | Soulreaper axe soul stacks `specSoulStacks` | x | x | x |
| Special attack | Rondache charges `specRondache` | x | x | x |
| Special attack | Time to next special `nextSpecial` | | | |
| Special attack | Hide when no special `hideSpecWithoutSpecial` | | | |
| Special attack | Special hover tooltip `specTooltip` | | x | x |
| Alerts & sounds | Low prayer notification `lowPrayerNotify` | | | x |
| Alerts & sounds | Low hitpoints alert `lowHpNotify` | | | |
| Alerts & sounds | Low run alert `lowRunNotify` | | | |
| Alerts & sounds | Quick-prayers-off reminder `quickPrayerReminder` (+ regions, delay) | | | x |
| Alerts & sounds | Quick-prayers-off screen tint `reminderTint` | | | |
| Alerts & sounds | Regen-potion reminder rim `regenPotionReminder` | | x | x |
| Alerts & sounds | Regen-potion reminder text `regenPotionBanner` | | | |
| Alerts & sounds | Metronome tick `metronomeTick` (+ volume) | | | |
| Alerts & sounds | Metronome tock `metronomeTock` (+ volume) | | | |
| Hide game parts | Hide minimap `hideMinimap` | | | |
| | Own places while hidden `ownPlacesWhileHidden` | | | |
| Hide game parts | Hide XP orb `hideXpOrb` | | | |
| Hide game parts | Hide world map orb `hideWorldMap` | | | |
| Hide game parts | Hide store orb `hideStore` | | | |
| Hide game parts | Hide activity adviser orb `hideActivityAdviser` | | | |
| Hide game parts | Hide wiki button `hideWiki` | | | |
| Hide game parts | Hide compass `hideCompass` | | | |
| Hide game parts | Hide Logout-X button `hideLogoutX` | | | |

## 12. Gates: one throwaway spike before building (Dev client, no client open)

- G1 Overheads mechanism (section 9).
- G2 Clicks: native orb at opacity 255 stays clickable, survives the orb update scripts, sits under a moved ring at
  0.6x/1x/2x, right-click menu intact, no click-through; fixed + resizable + minimised minimap.
- G3 Real look: screenshots of the ring + wave at 1x game pixels in the normal client and in RuneMod, plus RM Crisp's
  cost with a wave that changes every frame (fallbacks: wave at 20 fps, Calm, or Still in RuneMod).
The spike's code is thrown away; what it proves goes back into this design.

### Spike results (2026-12-05, 8:15-8:30 PM, Dev client, resizable modern, branch spike/gates2)
- **G1 overheads: FAIL in the normal client.** Smite on, own character: `getSpriteOverrides().put(440, ...)` changes
  nothing (the head icons are not drawn through the override map); editing `getSprites(index, 440, 0)` pixels
  changes nothing either (each call returns a fresh copy: `sameArray=false`, the client draws from its own cached
  array, which the API does not expose). The badge stays. So the overhead feature needs the RuneMod-only route
  (section 9) or stays out; it moves to its own plan, not part of core.
- **G2 clicks: PASS with Interface Layout's recipe.** A plain `setForcedPosition` outside the orb container is
  clipped (right-click = "Walk here" only). Growing the orb's ancestors to the canvas first (Interface Layout's
  `WidgetBoundsExpander`, BSD-2: children keep their canvas spots, parent `setNoClickThrough(false)`) lets the native
  orb sit under the ring anywhere: left-click toggled quick prayers on and off, right-click showed "Activate / Setup
  Quick-prayers" (+ Quick Prayer Preview's tooltip), at scale 1.0 and 2.0; minimap and other orbs stayed in place.
  Opacity 255 hides the native art; other plugins' orb decorations (LITE Regen Meter bar, a prayer arc) still draw.
  Live test 2026-12-06: they draw at fixed offsets from the native orb box (number tab on the left), so next to a
  ring they look detached (owner: "the ring around prayer looks detached"). They cannot be aligned from here; this
  plugin draws those things itself on its own rings (HP/spec regen lane arcs, prayer lanes) and the switch-over
  (Task 12) turns the overlapping parts of those plugins off.
- **G2 hit box = the native orb box (57x34 at 1x), not the ring.** Growing the box + button to the ring's size made
  the orb unclickable, so the spec's fallback holds: click area = native box. Task 7: centre the native orb CIRCLE
  (not the number tab) under the ring so leftovers hide under the disc, and accept that the ring's top/bottom edge at
  1x (and more at 2x) is not clickable. Not yet tested: world hop, layout switch, fixed mode, minimised minimap
  (Task 7 live test).
- **G3 look (normal client): PASS.** Game-bright rings read cleanly at 1x over grass and stone (screens kept
  locally, not committed). RuneMod frame cost: see below when measured.
- Trap found: the Dev client saves config only every ~5 min or on a real window close; `pkill -TERM` lost the last
  settings, so test toggles are driven from a local file, not the synced profile.

## 13. Calls I made (owner: please check)

1. Spec colour purple (prayer took cyan).
2. Replaces Compact Orbs and the orb plugins; LITE Regen Meters may stay for its side bars with orb meters off.
3. Overheads apply to every player (owner OK'd); RuneMod-only fallback (owner OK'd). Gated by G1.
4. Loud features (screen tint, tick bar, metronome, banners) exist but default off.
5. Prayer Drain Timer's ping model dropped.
6. Presets Minimal / PvM / Everything with Minimal as the default.
7. Free placement through RuneLite's Alt-drag + group layouts (Row, Column, 2x2, Arc).

## 14. Left to the builder

Package and class layout, how the liquid path is cached, exact widget ids per layout, the weapon spec-cost table
source (licence), event wiring, test bench (offline renders of each state against the state sheet).
