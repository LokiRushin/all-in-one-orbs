package com.superorbs.data;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.*;
import com.superorbs.overlay.OrbStateSource;
import com.superorbs.prayer.*;
import com.superorbs.render.OrbState;
import com.superorbs.render.OrbState.Breathing;
import java.awt.Color;
import java.util.*;
import java.util.function.*;
import static com.superorbs.Failsafe.*;
import static java.lang.Math.*;

/**
 * Turns a {@link Vitals} reading and the settings into what each orb shows (spec section 4, "How states show
 * without symbols"). Reads no game state itself; every toggle is expressed through {@link OrbState} fields.
 *
 * Thresholds, one rule per orb: hitpoints warn AT OR BELOW "Low hitpoints at" (a percentage);
 * prayer warns AT OR BELOW "Low prayer at" (points); run warns AT OR BELOW "Low run at" (a percentage).
 *
 * The Soulreaper axe and Rondache rows (soul stacks, rondache charges) follow the idea and item ids of the
 * Soulreaper Axe QoL plugin (BSD-2, copyright (c) 2024 seacelery) and Compact Orbs' spec tracker (BSD-2, copyright
 * (c) 2025 cue); no code is copied.
 *
 * Called by the overlays on the client thread. Its only memory is the low-value flash clock per orb (spec "Low
 * warnings v2.1"): the flash starts when the value falls to the low level and on every further drop while low, lasts
 * {@value #FLASH_MS} ms (prayer and run only on crossing; they drain point by point) and alternates every {@value #FLASH_PHASE_MS} ms; time is the caller's nowMs.
 */
public final class StateBuilder implements OrbStateSource
{
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(StateBuilder.class);
	static final int SOUL_STACKS_MAX = 5;
	static final int RONDACHE_MAX = 20;
	static final int RONDACHE_USABLE = 10;

	/** The spec ring while the Rondache is below its usable level of charges. */
	private static final Color SPEC_DIM = new Color(0x6E3FB3);

	/** From this many points down every lost prayer point flashes again. */
	private static final int PRAYER_LAST_POINTS = 3;

	private final SuperOrbsConfig config;
	private final Supplier<Vitals> vitals;
	private Supplier<OrbLook> look;
	private final Flash[] flashes = {new Flash(), new Flash(), new Flash(), new Flash()};
	/** The saved reminder regions, parsed only when the setting changes. */
	private final ReminderRegions regions = new ReminderRegions();

	static final int FLASH_MS = 3000;
	static final int FLASH_PHASE_MS = 200;

	/** One orb's flash clock. */
	private static final class Flash
	{
		private boolean low;
		private int last;
		private long start = -1;

		/** Returns 0 = no flash, 1 = normal phase, 2 = bright phase. */
		int update(long now, boolean enabled, boolean isLow, int value, boolean steady, boolean refire)
		{
			if (!enabled || !isLow)
			{
				low = false;
				start = -1;
				return 0;
			}
			if (!low || (refire && value < last) || now < start)
				start = now;
			low = true;
			last = value;
			long t = now - start;
			if (t >= FLASH_MS)
				return 1;
			return steady || (t / FLASH_PHASE_MS) % 2 == 0 ? 2 : 1;
		}
	}

	private final FlickClock flick;
	/** The current frame; a reading taken in another frame is never drawn as current (null = no check). */
	private LongSupplier frames;
	private Object styleOf;
	private NumberSize numberSize;
	private NumberPlace numberPlace;
	private Map<Orb, String> widest;
	private RingThickness ringThickness;
	private RimStyle rim;

	/** Task 10: the flick trainer's clicks and combo (null = none). */
	private volatile FlickTrainer trainer;

	/** Task 10: the flick trainer drawn on the prayer ring while "Flick trainer" is on. */
	public StateBuilder trainer(FlickTrainer t)
	{
		trainer = t;
		return this;
	}

	/** "Show orb icons": the game's icon of an orb at a size in percent (null = none). */
	private volatile BiFunction<Orb, Integer, java.awt.image.BufferedImage> icons;

	public StateBuilder icons(BiFunction<Orb, Integer, java.awt.image.BufferedImage> i)
	{
		icons = i;
		return this;
	}

	private com.superorbs.overlay.ClassicOrbSprites classicSprites;

	public StateBuilder classicSprites(com.superorbs.overlay.ClassicOrbSprites sprites)
	{
		classicSprites = sprites;
		return this;
	}

	/** Readings older than this supplier's frame are treated as no reading at all. */
	public StateBuilder frames(LongSupplier f)
	{
		frames = f;
		return this;
	}

	/** The artwork selected for the same frame as the native click placement. */
	public StateBuilder useFrameLook(Supplier<OrbLook> look)
	{
		this.look = look;
		return this;
	}

	public StateBuilder(SuperOrbsConfig config, Supplier<Vitals> vitals)
	{
		this(config, vitals, new FlickClock());
	}

	/** The flick line follows this tick clock (the plugin feeds it from GameTick). */
	public StateBuilder(SuperOrbsConfig config, Supplier<Vitals> vitals, FlickClock flick)
	{
		this.config = config;
		this.vitals = vitals;
		this.look = config::look;
		this.flick = flick;
	}

	@Override
	public Optional<OrbState> state(Orb o, long nowMs)
	{
		var v = current();
		if (v == null || !enabled(o))
			return Optional.empty();
		OrbState.Builder b;
		switch (o)
		{
			case HP:
				b = hp(v);
				break;
			case PRAYER:
				b = prayer(v, nowMs);
				break;
			case RUN:
				b = run(v);
				break;
			default:
				b = spec(v);
				break;
		}
		if (b == null)
			return Optional.empty();
		var ic = icons;
		var frameLook = look.get();
		if (classicSprites != null && frameLook == OrbLook.CLASSIC)
		{
			try
			{
				b.classicArt(classicSprites.art(o, v));
			}
			catch (RuntimeException | LinkageError e)
			{
				reportAlone(LOG, "the classic orb sprites", e);
			}
		}
		var iconPlace = ic == null ? null : config.iconPlace();
		if (iconPlace != null && iconPlace != IconPlace.OFF)
		{
			try
			{
				b.iconTop(iconPlace == IconPlace.INSIDE_TOP);
				b.icon(ic.apply(o, com.superorbs.OrbSizes.percent(config, o)));
			}
			catch (RuntimeException | LinkageError e)
			{
				// failure = no icon (R2): the orb itself is unaffected
				reportAlone(LOG, "the orb icon", e);
			}
		}
		if (restores != null)
		{
			try
			{
				// "Show last hit" goes first for its one tick
				if (o != Orb.HP || v.hpBeforeHit <= v.hp || !config.lastHit())
					restore(b, o, v, restores.gain(o));
			}
			catch (RuntimeException | LinkageError e)
			{
				reportAlone(LOG, "the restore preview", e);
			}
		}
		if (styleOf != v)
		{
			// one read for all orbs of a frame
			styleOf = v;
			numberSize = config.numberSize();
			numberPlace = config.numberPlace();
			widest = numberSize == NumberSize.NORMAL && numberPlace == NumberPlace.INSIDE ? Map.of() : widest();
			ringThickness = config.ringThickness();
			rim = config.rim();
		}
		if (frameLook == OrbLook.BARS && Orb.STATUS_ORBS.contains(o))
		{
			b.turned(com.superorbs.BarSizes.turned(config, o)).railSide(com.superorbs.BarSizes.railSide(config, o)).railGap(com.superorbs.BarSizes.railGap(config, o));
		}
		int flash = flashPhase(o, v, nowMs, b);
		double solid = opacity.applyAsDouble(o);
		return Optional.of(b.orb(o).look(frameLook).ringThickness(ringThickness).rim(rim).number(numberSize, numberPlace, widest).flashBright(flash == 2).opacity(solid < 1 && tells(config, o, v) ? 1 : solid).build());
	}

	/** The widest number texts of these settings: the size and place of a number never change with what it says. */
	private Map<Orb, String> widest()
	{
		Map<Orb, String> m = new EnumMap<>(Orb.class);
		if (config.showPercent())
		{
			m.put(Orb.RUN, "888%");
			m.put(Orb.SPEC, "888%");
		}
		if (config.runTextMode() == RunTextMode.TIME_ONLY)
			m.put(Orb.RUN, "88:88");
		if (config.prayerTextMode() == PrayerTextMode.TIME_ONLY)
			m.put(Orb.PRAYER, "888m");
		return m;
	}

	/** Low, poisoned, diseased or armed: this orb is shown in full, also with "Hide orbs when idle" or "Opacity". */
	public static boolean tells(SuperOrbsConfig config, Orb o, Vitals v)
	{
		switch (o)
		{
			case HP:
				return v.poisonVarp > 0 || v.diseaseVarp > 0 || lowHp(v.hp, v.hpMax, config.lowHpPercent());
			case PRAYER:
				return !v.warming && lowPrayer(v.prayer, v.prayerMax, config.lowPrayerAt());
			case RUN:
				return lowRun(v.runEnergy, config.lowRunAt());
			default:
				return v.specArmed;
		}
	}

	private ToDoubleFunction<Orb> opacity = o -> 1;

	/** "Opacity" of an orb now, 0..1; a warning is shown at full strength whatever this says. */
	public StateBuilder opacity(ToDoubleFunction<Orb> now)
	{
		opacity = now;
		return this;
	}

	private RestorePreview restores;

	/** "Restore preview": what the hovered inventory item would give back. */
	public StateBuilder restores(RestorePreview preview)
	{
		restores = preview;
		return this;
	}

	/**
	 * The restore preview uses the dose ghost's place on the fill and wins over it while an item is hovered: a band from
	 * the value now up to the new one, or to the top. Already full, an over-heal is a band of its size at the top.
	 */
	private static void restore(OrbState.Builder b, Orb o, Vitals v, int gain)
	{
		int max = o == Orb.HP ? v.hpMax : o == Orb.PRAYER ? v.prayerMax : 100;
		int now = o == Orb.HP ? v.hp : o == Orb.PRAYER ? v.prayer : o == Orb.RUN ? v.runEnergy : v.specEnergy;
		if (o == Orb.SPEC)
			gain = min(gain, max - now);
		if (gain <= 0 || max <= 0 || o == Orb.PRAYER && v.warming)
			return;
		double to = min(1, (double) (now + gain) / max);
		b.ghostLevel(OptionalDouble.of(to)).restoreFrom(now < max ? (double) now / max : max(0, 1 - (double) gain / max)).textOutline(true);
	}

	private long pulseStart = -1;
	private int flashPhase(Orb o, Vitals v, long nowMs, OrbState.Builder b)
	{
		boolean on;
		boolean low;
		int value;
		switch (o)
		{
		case HP:
			on = config.lowHpFlash();
			low = lowHp(v.hp, v.hpMax, config.lowHpPercent());
			value = v.hp;
			break;
		case PRAYER:
			low = lowPrayer(v.prayer, v.prayerMax, config.lowPrayerAt());
			boolean pulse = low && !v.warming && config.lowPrayerPulse();
			if (pulse)
			{
				if (pulseStart < 0 || nowMs < pulseStart)
					pulseStart = nowMs;
				b.pulse(config.reducedMotion() ? 0.7 : 0.35 * (1 - Math.cos((nowMs - pulseStart) % 2000 * Math.PI / 1000)));
			}
			else
				pulseStart = -1;
			on = !pulse && !v.warming && config.lowPrayerFlash();
			value = v.prayer;
			break;
		case RUN:
			on = config.lowRunFlash();
			low = lowRun(v.runEnergy, config.lowRunAt());
			value = v.runEnergy;
			break;
		default:
			return 0;
		}
		// HP flashes again on every further drop; prayer too once it is down to 3 points or fewer (I3)
		boolean refire = o == Orb.HP || (o == Orb.PRAYER && value <= PRAYER_LAST_POINTS);
		return flashes[o.ordinal()].update(nowMs, on, low, value, config.reducedMotion(), refire);
	}

	/**
	 * True while this orb is switched off on purpose (only the spec orb without a special weapon, when the player asked
	 * for that): the game's own box is then kept invisible instead of handed back.
	 */
	public boolean hiddenOnPurpose(Orb o)
	{
		var v = current();
		// only on a fresh reading of a known weapon: a stale or unknown reading never hides the game's box (R2)
		return o == Orb.SPEC && config.hideSpecWithoutSpecial() && config.orbEnabled_SPEC() && v != null && v.weaponKnown && spec(v) == null;
	}

	private boolean enabled(Orb o)
	{
		switch (o)
		{
			case HP:
				return config.orbEnabled_HP();
			case PRAYER:
				return config.orbEnabled_PRAYER();
			case RUN:
				return config.orbEnabled_RUN();
			default:
				return config.orbEnabled_SPEC();
		}
	}

	/** Number text and its colour; the fraction drives "Number colours by level". */
	private OrbState.Builder number(OrbState.Builder b, boolean show, String text, double fraction)
	{
		b.text(show ? text : "");
		if (config.numberLevelColours())
		{
			b.textColour(NumberColour.of(fraction, config.numberColourFull(), config.numberColourLow(),
				config.numberColourFade())).textOutline(true);
		}
		return b;
	}

	// ---- hitpoints ----

	/** At or below the threshold percentage (spec: "to or below"): 19/99 and 20/100 warn at 20 %, 21/100 does not. */
	public static boolean lowHp(int hp, int max, int percent)
	{
		return max > 0 && hp * 100 <= percent * max;
	}

	private OrbState.Builder hp(Vitals v)
	{
		double value = Fractions.ring(v.hp, v.hpMax);
		var ring = Palette.hp(value, config.hpColourRamp());
		var disc = ring;
		var condition = HpCondition.from(v.poisonVarp, v.diseaseVarp);
		switch (condition)
		{
			case POISON:
				disc = config.poisonColour() ? Palette.POISON : ring;
				break;
			case VENOM:
				disc = config.venomColour() ? Palette.VENOM : ring;
				break;
			case DISEASE:
				disc = config.diseaseColour() ? Palette.DISEASE : ring;
				break;
			default:
				break;
		}
		boolean overheal = v.hp > v.hpMax;
		Lane lane = OuterLane.hp(config.poisonHitLine() && v.poisonActive && v.poisonExact);
		var b = OrbState.builder().fraction(hpRing(v, value, overheal)).level(value).ringColour(ring).discColour(disc).classicRing(config.hpRegenLine()).lane(lane);
		if (v.hpBeforeHit > v.hp && config.lastHit())
			b.ghostLevel(OptionalDouble.of(Fractions.ring(v.hpBeforeHit, v.hpMax)));
		if (lane == Lane.POISON_HIT)
			b.laneProgress(v.poisonHitProgress);
		if (config.safetyMarks() && v.hpMax > 0)
		{
			// one hitpoint apart is one mark, where both work
			int at = v.redemptionAt > 0 ? v.redemptionAt : v.lifeAt;
			b.marks((double) at / v.hpMax, at > 0 && v.phoenixAt <= at + 1 ? 0 : (double) v.phoenixAt / v.hpMax);
		}
		boolean low = lowHp(v.hp, v.hpMax, config.lowHpPercent());
		if (config.lowHpRim() && low)
			b.breathing(Breathing.RED);
		var status = disc != ring ? disc : low && (config.lowHpRim() || config.lowHpFlash()) ? ring
																							 : null;
		OrbColours.apply(config, Orb.HP, b, status);
		if (condition != HpCondition.NONE && config.conditionPatterns())
			b.condition(condition);
		return number(b, config.showNumber_HP(), Integer.toString(v.hp), value);
	}

	/** The same health clock counts up while recovering and down while a boost wears off. */
	private double hpRing(Vitals v, double value, boolean overheal)
	{
		if (!config.hpRegenLine())
			return value;
		return overheal ? 1 - v.hpRegenProgress : v.hpRegenProgress;
	}

	// ---- prayer ----

	/** At or below the threshold in points, and below the maximum (nothing is "low" at full prayer). */
	public static boolean lowPrayer(int points, int max, int at)
	{
		return max > 0 && points <= at && points < max;
	}

	private OrbState.Builder prayer(Vitals v, long nowMs)
	{
		double f = Fractions.ring(v.prayer, v.prayerMax);
		if (v.warming)
		{
			var idle = OrbState.builder().level(0).fraction(0).ringColour(Palette.PRAYER).discColour(Palette.PRAYER).dimmed(config.dimWhenOff());
			OrbColours.apply(config, Orb.PRAYER, idle, null);
			return number(idle, config.showNumber_PRAYER() && v.prayerMax > 0, Integer.toString(v.prayer), 0);
		}
		boolean on = v.anyPrayerOn;
		boolean keep = config.prayerKeepColourWhenOn();
		boolean lit = on || v.prayer > 0 && config.steadyFlickHighlight() && v.steadyQuickPrayer;
		Lane lane = OuterLane.prayer(!on && v.regenPotionActive && config.regenPotionLine());
		// The ring and bar rail retain the last tick's progress through between-tick switches.
		double ring = config.drainLine() ? clamp01(v.drainProgress) : f;
		var b = OrbState.builder().fraction(ring).level(f).ringColour(Palette.PRAYER).discColour(Palette.PRAYER).lit(lit).prayerGlow(keep && lit).dimmed((keep || !lit) && config.dimWhenOff()).lane(lane);
		if (lane == Lane.REGEN_POTION)
			b.laneProgress(v.regenPotionProgress);
		if (config.flickDot() && on && flick.lit(nowMs))
			b.flickLit(true);
		if (config.flickLine() && FlickLineRule.visible(on, v.prayerOffTicks, config.flickLineAlways()))
		{
			double t = flick.phase(nowMs);
			if (!Double.isNaN(t))
				b.flickLineProgress(t).flickLineColour(config.flickLineColour());
		}
		boolean lowRim = config.lowPrayerRim() && lowPrayer(v.prayer, v.prayerMax, config.lowPrayerAt());
		if (lowRim)
			b.breathing(Breathing.RED);
		prayerCues(b, v, lowRim);
		boolean status = !keep && (v.quickPrayersOn || lit && !on) || lowRim || config.lowPrayerFlash() && lowPrayer(v.prayer, v.prayerMax, config.lowPrayerAt()) && !config.lowPrayerPulse();
		OrbColours.apply(config, Orb.PRAYER, b, status ? Palette.PRAYER : null);
		int combo = trainerCue(b, nowMs);
		boolean show = config.showNumber_PRAYER();
		var mode = config.prayerTextMode();
		var points = Integer.toString(v.prayer);
		if (mode == PrayerTextMode.TIME_ONLY)
		{
			// second review m7: "118:48" overran small discs; from 10 minutes on the time reads "118m"
			int s = on ? v.prayerSeconds.orElse(-1) : -1;
			return number(b, show, s < 0 ? points : s >= 600 ? s / 60 + "m" : CentreText.minutesSeconds(s), f);
		}
		var extra = CentreText.prayerExtra(mode, on, v.prayerSeconds, v.prayerTicks);
		if (show && combo > 0)
		{
			// live test 2026-12-08: while praying the time line is always there, so a combo behind it never showed;
			// the trainer is switched on to practise, so its combo takes the second line while it runs
			b.secondLine(comboText(combo));
		}
		else if (show && !extra.isEmpty())
		{
			b.secondLine(extra);
		}
		return number(b, show, points, f);
	}

	/**
	 * Task 9's optional prayer cues (dose ghost, reminders). Each fails alone: an error here is logged once and leaves
	 * the cue out; the points, the fill, the flash and the low-prayer rim are already set and stay (R2, R4).
	 */
	private void prayerCues(OrbState.Builder b, Vitals v, boolean lowRim)
	{
		try
		{
			force("cues");
			if (config.doseGhost())
				b.ghostLevel(DoseGhost.level(v.prayer, v.prayerMax, v.doseRestore));
			if (!lowRim)
			{
				// the low-prayer pulse (already set) outranks both reminders
				var r = PrayerAlerts.rim(quickPrayerReminderDue(v), config.regenPotionReminder() && regenPotionReminderDue(v));
				if (r != Breathing.NONE)
					b.breathing(r);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "the prayer cues", e);
		}
	}

	/**
	 * Task 10: the flick trainer (hand, target zone, click marks) on the prayer ring; returns the combo to show (0 =
	 * none). Fails alone: an error is logged once and leaves the trainer out; the points, fill and warnings stay.
	 */
	private int trainerCue(OrbState.Builder b, long nowMs)
	{
		var t = trainer;
		if (t == null || !config.flickTrainer())
			return 0;
		try
		{
			force("trainer");
			double hand = flick.phase(nowMs);
			if (Double.isNaN(hand))
				return 0;
			b.trainer(hand, t.zoneStart(), t.zoneEnd(), t.clickMarks());
			return t.combo();
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "the flick trainer", e);
			return 0;
		}
	}

	private static final String[] COMBO_TEXT = new String[100];

	/**
	 * True when these settings can ever give this orb an extra line (prayer time/ticks, run time, the trainer's combo, soul
	 * stacks, rondache charges): settings only, never the game, so an overlay that reserves room for the under-ring
	 * label keeps one size while prayers, weapons and charges change. Must cover every {@code secondLine} set here.
	 */
	public static boolean maySecondLine(SuperOrbsConfig c, Orb o)
	{
		switch (o)
		{
			case PRAYER:
				return c.showNumber_PRAYER() && c.prayerTextMode() != PrayerTextMode.TIME_ONLY
					&& (c.prayerTextMode() != PrayerTextMode.POINTS || c.flickTrainer());
			case RUN:
				return c.runTextMode() == RunTextMode.TIME_LEFT && c.showNumber_RUN();
			case SPEC:
				return c.showNumber_SPEC() && (c.specSoulStacks() || c.specRondache() || c.nextSpecial());
			default:
				return false;
		}
	}

	/** "x3": the combo as small text, made once per value (no garbage per frame); 99+ shows as "x99+". */
	static String comboText(int combo)
	{
		int c = min(combo, COMBO_TEXT.length - 1);
		var t = COMBO_TEXT[c];
		if (t == null)
		{
			t = c == COMBO_TEXT.length - 1 ? "x" + c + "+" : "x" + c;
			COMBO_TEXT[c] = t;
		}
		return t;
	}

	private boolean quickPrayerReminderDue(Vitals v)
	{
		// the delay and the regions are read only while the reminder is on
		return config.quickPrayerReminder() && PrayerAlerts.quickPrayerReminderDue(v.quickPrayersOn,
			v.anyPrayerOn, v.prayer, v.quickPrayerOffTicks, config.reminderDelayTicks(), regions.contains(config.reminderRegions(), v.region));
	}

	/** A prayer regeneration potion is carried and none is active. */
	private static boolean regenPotionReminderDue(Vitals v)
	{
		return v.regenPotionCarried && !v.regenPotionActive;
	}

	/** A fresh logged-in reading of this frame, or null. */
	private Vitals current()
	{
		var v = vitals.get();
		return v == null || !v.loggedIn || (frames != null && v.frame != frames.getAsLong()) ? null : v;
	}

	/**
	 * The optional screen tint: the quick-prayers reminder is showing and the tint is asked for (it needs the reminder
	 * rim on). Never throws; an error is logged once and shows nothing.
	 */
	public boolean reminderTintDue()
	{
		try
		{
			force("cues");
			var v = current();
			return v != null && config.reminderTint() && quickPrayerReminderDue(v);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "the reminder tint", e);
			return false;
		}
	}

	/**
	 * Task 10, "Prayer bar above player": where its tick line is (0..1), or NaN for no line. The line shows with the
	 * flick trainer, or whenever the prayer orb's flick line shows. Never throws.
	 */
	public double prayerBarSweep(long nowMs)
	{
		try
		{
			force("prayerBarLine");
			var v = current();
			if (v == null || v.warming)
				return Double.NaN;
			boolean line = config.flickTrainer() || (config.flickLine() && FlickLineRule.visible(v.anyPrayerOn, v.prayerOffTicks, config.flickLineAlways()));
			return line ? flick.phase(nowMs) : Double.NaN;
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "the prayer bar line", e);
			return Double.NaN;
		}
	}

	/** The optional regen-potion text: a regen potion carried, none active. Never throws. */
	public boolean regenPotionBannerDue()
	{
		try
		{
			force("cues");
			var v = current();
			return v != null && config.regenPotionBanner() && regenPotionReminderDue(v);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "the regen-potion text", e);
			return false;
		}
	}

	// ---- run ----

	/** At or below the threshold percentage: the flash starts when the number reads the threshold. */
	public static boolean lowRun(int energy, int at)
	{
		return energy <= at;
	}

	private OrbState.Builder run(Vitals v)
	{
		double f = Fractions.ring(v.runEnergy, 100);
		var c = Palette.run(v.running, v.stamina);
		var mode = config.runRingMode();
		var b = OrbState.builder().fraction(runRing(v, f, mode)).level(f).classicRing(true).solidBorder(mode == RunRingMode.NONE).ringColour(c).discColour(c).dimmed(!v.running && config.dimWhenOff());
		// running or walking, with or without stamina: low energy matters either way
		boolean low = lowRun(v.runEnergy, config.lowRunAt());
		if (low && config.lowRunRim())
			b.breathing(Breathing.RED);
		boolean status = v.stamina || low && (config.lowRunRim() || config.lowRunFlash());
		OrbColours.apply(config, Orb.RUN, b, status ? c : null);
		boolean show = config.showNumber_RUN();
		var text = CentreText.value(v.runEnergy, 100, config.showPercent());
		if (show && v.runTicksLeft != 0)
		{
			var textMode = config.runTextMode();
			if (textMode == RunTextMode.TIME_LEFT)
				b.secondLine(CentreText.runTime(v.runTicksLeft));
			else if (textMode == RunTextMode.TIME_ONLY && v.runTicksLeft > 0)
				text = CentreText.runTime(v.runTicksLeft);
		}
		return number(b, show, text, f);
	}

	private double runRing(Vitals v, double value, RunRingMode mode)
	{
		if (mode == RunRingMode.NONE)
			return 0;
		if (config.staminaLine() && v.stamina)
			return clamp01(v.staminaProgress);
		if (mode == RunRingMode.ENERGY_LEVEL)
			return value;
		return v.runEnergyRaw >= 10000 ? 1.0 : max(0, v.runEnergyRaw) % 100 / 100.0;
	}

	private static double clamp01(double x)
	{
		return max(0, min(1, x));
	}

	// ---- special attack ----

	private OrbState.Builder spec(Vitals v)
	{
		boolean show = config.showNumber_SPEC();
		var b = OrbState.builder().ringColour(Palette.SPEC).discColour(Palette.SPEC).armedHalo(config.armedHalo() && v.specArmed);
		// the number is always the energy (R1); soul stacks / rondache charges are the ring and the extra line
		boolean stacks = config.specSoulStacks() && v.soulreaperWielded;
		boolean rondache = config.specRondache() && v.rondacheWorn;
		int charges = max(0, min(RONDACHE_MAX, v.rondacheCharges));

		// neither the axe nor the rondache ever counts as "no special"
		boolean hasSpecial = v.weaponHasSpecial || v.soulreaperWielded || v.rondacheWorn;
		double f = Fractions.ring(v.specEnergy, 100);
		b.level(f);
		if (!hasSpecial)
		{
			if (config.hideSpecWithoutSpecial() && v.weaponKnown)
				return null;
			// no special on the weapon (or unarmed): the energy number and fill, dimmed; the regen ring still runs
			// (an unknown weapon is shown as it is, not dimmed)
			b.dimmed(v.weaponKnown).armedHalo(false);
		}
		int cost = v.specCost();
		if (stacks)
		{
			// Behead uses soul stacks: the ring counts them (no regen ring, no cost mark); the extra line says how many
			int n = max(0, min(SOUL_STACKS_MAX, v.soulStacks));
			b.fraction((double) n / SOUL_STACKS_MAX);
			if (show)
				b.secondLine(Integer.toString(n));
		}
		else if (rondache)
		{
			// the rondache's charges are the ring (instead of regen), with the usable mark at 10, bright from there
			b.fraction((double) charges / RONDACHE_MAX).costNotch(OptionalDouble.of((double) RONDACHE_USABLE / RONDACHE_MAX))
				.ringColour(charges < RONDACHE_USABLE ? SPEC_DIM : Palette.SPEC);
			if (show)
				b.secondLine(Integer.toString(charges));
		}
		else
		{
			// the ring is the regen timer: progress to the next +10 %, a full ring at full energy (no ticking)
			b.fraction(!config.specRegenLine() ? f : v.specEnergy >= 100 ? 1.0 : v.specRegenProgress);
		}
		if (show && cost > 0 && !stacks && !rondache && config.nextSpecial())
		{
			int ready = v.specials(v.specRaw);
			b.secondLine(ready > 0 ? "x" + ready : v.specRegenExact ? CentreText.minutesSeconds((v.ticksToReach(cost) * 6 + 9) / 10) : "?");
		}
		// the cost mark sits on the fill (the value), never on the timer ring
		if (cost > 0)
		{
			if (config.specNotch())
				b.costMark(OptionalDouble.of(cost / 1000.0));
			b.dimmed(config.specDimBelowCost() && v.specRaw < cost);
		}
		OrbColours.apply(config, Orb.SPEC, b, hasSpecial && config.armedHalo() && v.specArmed ? Palette.SPEC : null);
		return number(b, show, CentreText.value(v.specEnergy, 100, config.showPercent()), f);
	}
}
