package com.superorbs.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.Preset;
import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Lane;
import com.superorbs.model.NumberColour;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import com.superorbs.model.PrayerTextMode;
import com.superorbs.render.OrbState;
import com.superorbs.render.OrbState.Breathing;
import java.awt.Color;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.Test;

public class StateBuilderTest
{
	private static final SuperOrbsConfig MINIMAL = Cfg.preset(Preset.MINIMAL);
	private static final SuperOrbsConfig RIMS = Cfg.preset(Preset.MINIMAL, "lowHpRim", true, "lowPrayerRim", true,
		"lowRunRim", true);

	private static Optional<OrbState> maybe(SuperOrbsConfig c, Vitals v, Orb o)
	{
		return new StateBuilder(c, () -> v).state(o, 0);
	}

	private static OrbState st(SuperOrbsConfig c, Vitals v, Orb o)
	{
		Optional<OrbState> s = maybe(c, v, o);
		assertTrue("expected a state for " + o, s.isPresent());
		return s.get();
	}

	private static OrbState st(Vitals v, Orb o)
	{
		return st(MINIMAL, v, o);
	}

	private static Vitals.Builder v()
	{
		return Vitals.builder();
	}

	// ---- hitpoints ----

	@Test
	public void hpPoisonedRingStaysHpColour()
	{
		Vitals v = v().hp(30, 99).conditions(5, 0).poisonTimer(true, 0.4, true).build();
		OrbState s = st(v, Orb.HP);
		assertEquals(Palette.hp(30 / 99.0, false), s.ringColour);
		assertEquals(new Color(0xFF0000), s.ringColour);
		assertEquals(Palette.POISON, s.discColour);
		assertEquals(Lane.POISON_HIT, s.lane);
		assertEquals(0.4, s.laneProgress, 1e-9);
		assertEquals("the ring is the regen timer (no regen data yet)", 0.0, s.fraction, 1e-9);
		assertEquals("30", s.text);

		OrbState ramp = st(Cfg.preset(Preset.MINIMAL, "hpColourRamp", true), v, Orb.HP);
		assertEquals(Palette.hp(30 / 99.0, true), ramp.ringColour);
		assertEquals(Palette.POISON, ramp.discColour);
	}

	@Test
	public void venomAndDiseaseTakeTheirColours()
	{
		assertEquals(Palette.VENOM, st(v().hp(50, 99).conditions(1_000_000, 0).build(), Orb.HP).discColour);
		assertEquals(Palette.DISEASE, st(v().hp(50, 99).conditions(0, 20).build(), Orb.HP).discColour);
		assertEquals(Palette.HP, st(v().hp(50, 99).build(), Orb.HP).discColour);
	}

	@Test
	public void lowHpPulseRim()
	{
		assertEquals(Breathing.RED, st(RIMS, v().hp(19, 99).build(), Orb.HP).breathing);
		assertEquals(Breathing.NONE, st(RIMS, v().hp(20, 99).build(), Orb.HP).breathing);
		// exactly at the threshold counts ("to or below", spec)
		assertEquals(Breathing.RED, st(RIMS, v().hp(20, 100).build(), Orb.HP).breathing);
		assertEquals(Breathing.NONE, st(RIMS, v().hp(21, 100).build(), Orb.HP).breathing);
		assertEquals(Breathing.RED, st(RIMS, v().hp(19, 100).build(), Orb.HP).breathing);
		SuperOrbsConfig half = Cfg.preset(Preset.MINIMAL, "lowHpRim", true, "lowHpPercent", 50);
		assertEquals(Breathing.RED, st(half, v().hp(49, 99).build(), Orb.HP).breathing);
		assertEquals(Breathing.RED, st(half, v().hp(50, 100).build(), Orb.HP).breathing);
		assertEquals(Breathing.NONE, st(half, v().hp(51, 100).build(), Orb.HP).breathing);
	}

	@Test
	public void percentAndHiddenNumber()
	{
		assertEquals("hitpoints always show the game's number (M5)", "50", st(Cfg.preset(Preset.MINIMAL, "showPercent", true), v().hp(50, 99).build(), Orb.HP).text);
		assertEquals("", st(Cfg.preset(Preset.MINIMAL, "showNumber_HP", false), v().hp(50, 99).build(), Orb.HP).text);
	}

	// ---- prayer ----

	@Test
	public void prayerOffDimmed()
	{
		assertTrue(st(v().prayer(43, 99).anyPrayerOn(false).build(), Orb.PRAYER).dimmed);
		OrbState on = st(v().prayer(43, 99).anyPrayerOn(true).build(), Orb.PRAYER);
		assertFalse(on.dimmed);
		assertEquals(Palette.PRAYER, on.ringColour);
		assertEquals(Palette.PRAYER, on.discColour);
		assertEquals(43 / 99.0, on.level, 1e-9);
	}

	@Test
	public void prayerPointsAreAlwaysTheNumberAndTheModeOnlyPicksTheExtraLine()
	{
		Vitals praying = v().prayer(43, 99).anyPrayerOn(true).drain(0.5, OptionalInt.of(312), OptionalInt.of(4)).build();
		Vitals idle = v().prayer(43, 99).drain(0, OptionalInt.empty(), OptionalInt.empty()).build();
		Vitals unknown = v().prayer(43, 99).anyPrayerOn(true).build();
		for (PrayerTextMode m : PrayerTextMode.values())
		{
			SuperOrbsConfig c = Cfg.preset(Preset.MINIMAL, "prayerTextMode", m);
			assertEquals(m + " praying", m == PrayerTextMode.TIME_ONLY ? "5:12" : "43", st(c, praying, Orb.PRAYER).text);
			assertEquals(m + " idle", "43", st(c, idle, Orb.PRAYER).text);
			assertEquals(m + " uncalibrated", "43", st(c, unknown, Orb.PRAYER).text);
			assertEquals(m + " idle has no extra", "", st(c, idle, Orb.PRAYER).secondLine);
		}
		assertEquals("default mode is Points: no extra line", "", st(praying, Orb.PRAYER).secondLine);
		assertEquals("5:12", st(Cfg.preset(Preset.MINIMAL, "prayerTextMode", PrayerTextMode.TIME_LEFT), praying, Orb.PRAYER).secondLine);
		assertEquals("5:12", st(Cfg.preset(Preset.MINIMAL, "prayerTextMode", PrayerTextMode.AUTO), praying, Orb.PRAYER).secondLine);
		assertEquals("4t", st(Cfg.preset(Preset.MINIMAL, "prayerTextMode", PrayerTextMode.TICKS), praying, Orb.PRAYER).secondLine);
		assertEquals("a question mark stays secondary", "?",
			st(Cfg.preset(Preset.MINIMAL, "prayerTextMode", PrayerTextMode.TIME_LEFT), unknown, Orb.PRAYER).secondLine);
	}

	@Test
	public void timeLeftShowsTheTimeUnderThePoints()
	{
		SuperOrbsConfig two = Cfg.preset(Preset.MINIMAL, "prayerTextMode", PrayerTextMode.TIME_LEFT);
		Vitals praying = v().prayer(43, 99).anyPrayerOn(true).drain(0.5, OptionalInt.of(312), OptionalInt.of(4)).build();
		assertEquals("5:12", st(two, praying, Orb.PRAYER).secondLine);
		assertEquals("", st(two, v().prayer(43, 99).build(), Orb.PRAYER).secondLine);
		assertEquals("", st(praying, Orb.PRAYER).secondLine);
	}

	@Test
	public void prayerLanes()
	{
		OrbState drain = st(v().prayer(43, 99).anyPrayerOn(true).drain(0.25, OptionalInt.empty(), OptionalInt.empty())
			.regenPotion(true, 0.5).build(), Orb.PRAYER);
		assertEquals("no drain band: the ring is the drain timer", Lane.NONE, drain.lane);
		assertEquals(0.25, drain.fraction, 1e-9);
		OrbState potion = st(v().prayer(43, 99).regenPotion(true, 0.5).build(), Orb.PRAYER);
		assertEquals(Lane.REGEN_POTION, potion.lane);
		assertEquals(0.5, potion.laneProgress, 1e-9);
		assertEquals(Lane.NONE, st(v().prayer(43, 99).build(), Orb.PRAYER).lane);
		OrbState praying = st(v().prayer(43, 99).anyPrayerOn(true).regenPotion(true, 0.5).build(), Orb.PRAYER);
		assertEquals("the potion line only shows with no prayer on", Lane.NONE, praying.lane);
	}

	@Test
	public void lowPrayerAtOrBelowItsThreshold()
	{
		SuperOrbsConfig pvm = Cfg.preset(Preset.PVM, "lowPrayerRim", true);
		assertEquals(Breathing.RED, st(pvm, v().prayer(10, 99).build(), Orb.PRAYER).breathing);
		assertEquals(Breathing.RED, st(pvm, v().prayer(0, 99).build(), Orb.PRAYER).breathing);
		assertEquals(Breathing.NONE, st(pvm, v().prayer(11, 99).build(), Orb.PRAYER).breathing);
		assertEquals(Breathing.NONE, st(v().prayer(10, 99).build(), Orb.PRAYER).breathing);
	}

	// ---- run ----

	@Test
	public void runWalkingDimmed()
	{
		OrbState walk = st(v().run(60, false).build(), Orb.RUN);
		assertTrue(walk.dimmed);
		assertEquals(Palette.RUN, walk.ringColour);
		assertEquals(0.6, walk.level, 1e-9);
		assertEquals("60", walk.text);
		assertFalse(st(v().run(60, true).build(), Orb.RUN).dimmed);
		assertFalse(st(Cfg.preset(Preset.MINIMAL, "dimWhenOff", false), v().run(60, false).build(), Orb.RUN).dimmed);
		assertEquals("60%", st(Cfg.preset(Preset.MINIMAL, "showPercent", true), v().run(60, true).build(), Orb.RUN).text);
	}

	@Test
	public void lowRunPulseRimAtOrBelowTheThreshold()
	{
		assertEquals(Breathing.NONE, st(RIMS, v().run(16, true).build(), Orb.RUN).breathing);
		assertEquals(Breathing.RED, st(RIMS, v().run(15, true).build(), Orb.RUN).breathing);
		assertEquals(Breathing.RED, st(RIMS, v().run(0, true).build(), Orb.RUN).breathing);
		assertEquals(Breathing.NONE, st(Cfg.preset(Preset.MINIMAL), v().run(10, true).build(), Orb.RUN).breathing);
		assertEquals(Breathing.RED, st(Cfg.preset(Preset.MINIMAL, "lowRunRim", true, "lowRunAt", 30), v().run(30, true).build(), Orb.RUN).breathing);

		OrbState walking = st(RIMS, v().run(10, false).build(), Orb.RUN);
		assertEquals(Breathing.RED, walking.breathing);
		assertTrue(walking.dimmed);

		OrbState stamina = st(RIMS, v().run(10, true).stamina(true, 0.7).build(), Orb.RUN);
		assertEquals(Breathing.RED, stamina.breathing);
		assertEquals(Palette.RUN_STAMINA, stamina.ringColour);
		assertEquals(Palette.RUN_STAMINA, stamina.discColour);
		assertEquals(Lane.NONE, stamina.lane);
		assertEquals("stamina time replaces the energy timer", 0.7, stamina.fraction, 1e-9);
	}

	@Test
	public void staminaStaysYellowWithoutItsLine()
	{
		OrbState s = st(Cfg.preset(Preset.MINIMAL, "staminaLine", false), v().run(80, true).stamina(true, 0.7).build(), Orb.RUN);
		assertEquals(Palette.RUN_STAMINA, s.ringColour);
		assertEquals("with the stamina ring off the energy timer stays", 0.0, s.fraction, 1e-9);
	}

	@Test
	public void disabledOrbHasNoState()
	{
		Vitals v = dds(50).build();
		for (Orb off : Orb.STATUS_ORBS)
		{
			SuperOrbsConfig c = Cfg.preset(Preset.MINIMAL, "orbEnabled_" + off.name(), false);
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertEquals(off + " off, " + o, o != off, maybe(c, v, o).isPresent());
			}
		}
	}

	@Test
	public void nothingWhileLoggedOut()
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertFalse(maybe(MINIMAL, Vitals.LOGGED_OUT, o).isPresent());
			assertFalse(new StateBuilder(MINIMAL, () -> null).state(o, 0).isPresent());
		}
	}

	// ---- special attack ----

	private static Vitals.Builder dds(int energy)
	{
		return v().spec(energy, false).weapon(1215, true, OptionalInt.of(25));
	}

	@Test
	public void specBelowCostDimmed()
	{
		SuperOrbsConfig pvm = Cfg.preset(Preset.PVM, "specRegenLine", false);
		Vitals v = v().spec(40, false).weapon(13576, true, OptionalInt.of(50)).build();
		OrbState s = st(pvm, v, Orb.SPEC);
		assertTrue(s.dimmed);
		assertEquals(0.5, s.costMark.getAsDouble(), 1e-9);
		assertEquals(Palette.SPEC, s.ringColour);
		assertEquals("40", s.text);
		assertFalse(st(pvm, v().spec(50, false).weapon(13576, true, OptionalInt.of(50)).build(), Orb.SPEC).dimmed);
		// Minimal has no notch but still dims
		OrbState min = st(v, Orb.SPEC);
		assertFalse(min.costNotch.isPresent());
		assertTrue(min.dimmed);
		assertFalse(st(Cfg.preset(Preset.MINIMAL, "specDimBelowCost", false), v, Orb.SPEC).dimmed);
	}

	@Test
	public void unknownWeaponNoNotch()
	{
		OrbState s = st(Cfg.preset(Preset.PVM), v().spec(10, false).weapon(99999, true, OptionalInt.empty()).build(), Orb.SPEC);
		assertFalse(s.costNotch.isPresent());
		assertFalse(s.dimmed);
		assertEquals("10", s.text);
	}

	@Test
	public void noSpecialWeaponEmptyTrack()
	{
		Vitals v = v().spec(60, false).weapon(4151 + 1, false, OptionalInt.empty()).specRegen(0.3, true).build();
		OrbState s = st(v, Orb.SPEC);
		assertEquals("the energy number is still shown", "60", s.text);
		assertEquals("and the fill", 0.6, s.level, 1e-9);
		assertTrue("dimmed", s.dimmed);
		assertEquals("the regen ring still runs", 0.3, s.fraction, 1e-9);
		assertFalse("no halo without a special", st(v().spec(60, true).weapon(1, false, OptionalInt.empty()).build(), Orb.SPEC).armedHalo);
		assertFalse(maybe(Cfg.preset(Preset.MINIMAL, "hideSpecWithoutSpecial", true), v, Orb.SPEC).isPresent());
		assertFalse(st(dds(100).build(), Orb.SPEC).dimmed);
	}

	@Test
	public void armedHalo()
	{
		assertTrue(st(v().spec(100, true).weapon(1215, true, OptionalInt.of(25)).build(), Orb.SPEC).armedHalo);
		assertFalse(st(dds(100).build(), Orb.SPEC).armedHalo);
	}

	// ---- Soulreaper axe ----

	private static Vitals.Builder soulreaper(int stacks)
	{
		// the axe may or may not be in the game's spec list: it never counts as "no special"
		return v().spec(40, false).weapon(28338, false, OptionalInt.empty()).soulreaper(true, stacks);
	}

	@Test
	public void soulreaperKeepsTheEnergyNumberAndShowsStacksOnTheRingAndTheExtraLine()
	{
		SuperOrbsConfig pvm = Cfg.preset(Preset.PVM);
		OrbState zero = st(pvm, soulreaper(0).build(), Orb.SPEC);
		assertEquals("the number is the game's energy (R1)", "40", zero.text);
		assertEquals("0", zero.secondLine);
		assertEquals(0.0, zero.fraction, 1e-9);
		assertEquals(0.4, zero.level, 1e-9);
		assertFalse("energy is not dimmed by stacks", zero.dimmed);
		assertFalse("no energy notch", zero.costNotch.isPresent());

		OrbState three = st(pvm, soulreaper(3).build(), Orb.SPEC);
		assertEquals("40", three.text);
		assertEquals("3", three.secondLine);
		assertEquals(0.6, three.fraction, 1e-9);

		OrbState seven = st(pvm, soulreaper(7).build(), Orb.SPEC);
		assertEquals("clamped to 5", "5", seven.secondLine);
		assertEquals(1.0, seven.fraction, 1e-9);
		assertEquals("0", st(pvm, soulreaper(-2).build(), Orb.SPEC).secondLine);
		OrbState pct = st(Cfg.preset(Preset.PVM, "showPercent", true), soulreaper(5).build(), Orb.SPEC);
		assertEquals("40%", pct.text);
		assertEquals("5", pct.secondLine);
	}

	@Test
	public void soulreaperToggleOffShowsEnergyNeverEmpty()
	{
		OrbState s = st(Cfg.preset(Preset.PVM, "specSoulStacks", false, "specRegenLine", false), soulreaper(3).build(), Orb.SPEC);
		assertEquals("40", s.text);
		assertEquals(0.4, s.fraction, 1e-9);
		assertFalse(s.costNotch.isPresent());
		assertFalse(s.dimmed);
		// even if a cost were known for the axe, Behead never takes energy: no notch, no dim
		Vitals costed = v().spec(10, false).weapon(28338, true, OptionalInt.of(50)).soulreaper(true, 3).build();
		OrbState c = st(Cfg.preset(Preset.PVM, "specSoulStacks", false), costed, Orb.SPEC);
		assertFalse(c.costNotch.isPresent());
		assertFalse(c.dimmed);
	}

	@Test
	public void swappingOffTheAxeGoesBackToEnergy()
	{
		OrbState s = st(Cfg.preset(Preset.PVM, "specRegenLine", false), dds(40).soulreaper(false, 3).build(), Orb.SPEC);
		assertEquals("40", s.text);
		assertEquals(0.25, s.costMark.getAsDouble(), 1e-9);
	}

	// ---- Rondache ----

	@Test
	public void rondacheWithoutAMainWeaponSpecialKeepsTheEnergyNumberAndShowsChargesOnTheRing()
	{
		Vitals.Builder base = v().spec(100, false).weapon(1351, false, OptionalInt.empty());
		OrbState nine = st(base.rondache(true, 9).build(), Orb.SPEC);
		assertEquals("100", nine.text);
		assertEquals("9", nine.secondLine);
		assertEquals(0.45, nine.fraction, 1e-9);
		assertNotEquals("ring dims below 10", Palette.SPEC, nine.ringColour);
		assertEquals(0.5, nine.costNotch.getAsDouble(), 1e-9);
		assertEquals(Lane.NONE, nine.lane);

		OrbState ten = st(base.rondache(true, 10).build(), Orb.SPEC);
		assertEquals("10", ten.secondLine);
		assertEquals(Palette.SPEC, ten.ringColour);

		OrbState twenty = st(base.rondache(true, 20).build(), Orb.SPEC);
		assertEquals("20", twenty.secondLine);
		assertEquals(1.0, twenty.fraction, 1e-9);
		OrbState over = st(base.rondache(true, 31).build(), Orb.SPEC);
		assertEquals("clamped", "20", over.secondLine);
		assertEquals(1.0, over.fraction, 1e-9);
		assertTrue("hide-without-special never hides the rondache",
			maybe(Cfg.preset(Preset.MINIMAL, "hideSpecWithoutSpecial", true), base.rondache(true, 5).build(), Orb.SPEC).isPresent());
	}

	@Test
	public void hpRingIsTheRegenTimer()
	{
		for (double p : new double[] {0.0, 0.5, 1.0})
		{
			OrbState s = st(v().hp(50, 99).hpRegen(p, true).build(), Orb.HP);
			assertEquals("ring = regen progress " + p, p, s.fraction, 1e-9);
			assertEquals("the number is still the hitpoints", "50", s.text);
			assertEquals("nothing grows outside the ring", Lane.NONE, s.lane);
		}
	}

	@Test
	public void regenTimersAdvanceBeforeCalibrationButPoisonWaitsForAHit()
	{
		assertEquals("hp regen", 0.6, st(v().hp(50, 99).hpRegen(0.6, false).build(), Orb.HP).fraction, 1e-9);
		assertEquals("full hp follows the timer", 0.6, st(v().hp(99, 99).hpRegen(0.6, false).build(), Orb.HP).fraction, 1e-9);
		assertEquals("spec regen", 0.6, st(dds(60).specRegen(0.6, false).build(), Orb.SPEC).fraction, 1e-9);
		assertEquals("full spec stays full", 1.0, st(dds(100).specRegen(0.6, false).build(), Orb.SPEC).fraction, 1e-9);
		Vitals p = v().hp(30, 99).conditions(5, 0).poisonTimer(true, 0.4, false).build();
		assertEquals("poison hit line", Lane.NONE, st(p, Orb.HP).lane);
		assertEquals(Lane.POISON_HIT, st(v().hp(30, 99).conditions(5, 0).poisonTimer(true, 0.4, true).build(), Orb.HP).lane);
	}

	@Test
	public void healthyHpRingStillShowsRegenProgress()
	{
		OrbState s = st(v().hp(99, 99).hpRegen(0.3, true).build(), Orb.HP);
		assertEquals(0.3, s.fraction, 1e-9);
		assertEquals(Palette.hp(1, false), s.ringColour);
	}

	@Test
	public void overhealRingRunsDown()
	{
		OrbState s = st(v().hp(110, 99).hpRegen(0.3, true).build(), Orb.HP);
		assertEquals(0.7, s.fraction, 1e-9);
		assertEquals(Lane.NONE, s.lane);
	}

	@Test
	public void hpRingShowsHitpointsWhenTheRegenRingIsOff()
	{
		SuperOrbsConfig off = Cfg.preset(Preset.MINIMAL, "hpRegenLine", false);
		assertEquals(50 / 99.0, st(off, v().hp(50, 99).hpRegen(0.25, true).build(), Orb.HP).fraction, 1e-9);
	}

	@Test
	public void specRingIsTheRegenTimer()
	{
		OrbState s = st(dds(60).specRegen(0.4, true).build(), Orb.SPEC);
		assertEquals(0.4, s.fraction, 1e-9);
		assertEquals("60", s.text);
		assertEquals(Lane.NONE, s.lane);
		assertEquals("a full ring at full energy: nothing ticks", 1.0, st(dds(100).specRegen(0.4, true).build(), Orb.SPEC).fraction, 1e-9);
		assertFalse("a cost mark means nothing on a timer",
			st(Cfg.preset(Preset.PVM), dds(60).specRegen(0.4, true).build(), Orb.SPEC).costNotch.isPresent());
	}

	@Test
	public void specRingShowsEnergyWithoutTheRegenRing()
	{
		OrbState s = st(Cfg.preset(Preset.MINIMAL, "specRegenLine", false), dds(60).specRegen(0.4, true).build(), Orb.SPEC);
		assertEquals(0.6, s.fraction, 1e-9);
	}

	@Test
	public void rondacheChargesAreTheRingWithAMarkAtTen()
	{
		OrbState nine = st(dds(60).specRegen(0.4, true).rondache(true, 9).build(), Orb.SPEC);
		assertEquals("60", nine.text);
		assertEquals(0.45, nine.fraction, 1e-9);
		assertEquals(0.5, nine.costNotch.getAsDouble(), 1e-9);
		assertNotEquals("dim below ten", Palette.SPEC, nine.ringColour);
		OrbState ten = st(dds(60).rondache(true, 10).build(), Orb.SPEC);
		assertEquals(0.5, ten.fraction, 1e-9);
		assertEquals("bright from ten", Palette.SPEC, ten.ringColour);
		assertEquals("clamped to 20", 1.0, st(dds(60).rondache(true, 25).build(), Orb.SPEC).fraction, 1e-9);
		assertEquals(0.0, st(dds(60).rondache(true, -1).build(), Orb.SPEC).fraction, 1e-9);
		assertEquals(1.0, st(dds(100).rondache(true, 20).build(), Orb.SPEC).fraction, 1e-9);
	}

	@Test
	public void rondacheToggleOff()
	{
		SuperOrbsConfig off = Cfg.preset(Preset.MINIMAL, "specRondache", false);
		OrbState withSpecial = st(off, dds(60).specRegen(0.4, true).rondache(true, 12).build(), Orb.SPEC);
		assertEquals(0.4, withSpecial.fraction, 1e-9);
		assertFalse(withSpecial.costNotch.isPresent());
		OrbState plain = st(off, v().spec(70, false).weapon(1351, false, OptionalInt.empty()).rondache(true, 12).build(), Orb.SPEC);
		assertEquals("70", plain.text);
		assertFalse(plain.costNotch.isPresent());
	}

	@Test
	public void swappingOffTheRondacheGoesBackToTheRegenRing()
	{
		OrbState s = st(dds(60).specRegen(0.4, true).rondache(false, 15).build(), Orb.SPEC);
		assertEquals(0.4, s.fraction, 1e-9);
		assertFalse(s.costNotch.isPresent());
		assertEquals("60", s.text);
	}

	@Test
	public void costMarkIsOnTheFillWhateverTheRingShows()
	{
		Vitals v = v().spec(40, true).weapon(13576, true, OptionalInt.of(50)).specRegen(0.3, true).build();
		for (boolean regenRing : new boolean[] {true, false})
		{
			OrbState s = st(Cfg.preset(Preset.PVM, "specRegenLine", regenRing), v, Orb.SPEC);
			assertEquals("regen ring " + regenRing, 0.5, s.costMark.getAsDouble(), 1e-9);
			assertFalse("never a notch on the ring", s.costNotch.isPresent());
		}
		assertTrue("on in PvM", st(Cfg.preset(Preset.PVM), v, Orb.SPEC).costMark.isPresent());
		assertFalse("off in Minimal", st(Cfg.preset(Preset.MINIMAL), v, Orb.SPEC).costMark.isPresent());
	}

	// ---- shared ----

	@Test
	public void numberColoursFollowTheLevel()
	{
		SuperOrbsConfig on = Cfg.preset(Preset.MINIMAL, "numberLevelColours", true);
		Color full = new Color(0x00FF00);
		Color low = new Color(0xFF0000);
		OrbState hp = st(on, v().hp(30, 99).build(), Orb.HP);
		assertEquals(NumberColour.of(30 / 99.0, full, low, true), hp.textColour);
		assertTrue(hp.textOutline);
		assertEquals(NumberColour.of(1.0, full, low, true), st(on, v().hp(115, 99).build(), Orb.HP).textColour);
		assertEquals(NumberColour.of(43 / 99.0, full, low, true), st(on, v().prayer(43, 99).build(), Orb.PRAYER).textColour);
		assertEquals(NumberColour.of(0.6, full, low, true), st(on, v().run(60, true).build(), Orb.RUN).textColour);
		assertEquals(NumberColour.of(0.4, full, low, true), st(on, dds(40).build(), Orb.SPEC).textColour);
		assertEquals(NumberColour.of(0.4, full, low, true), st(on, soulreaper(3).build(), Orb.SPEC).textColour);
		SuperOrbsConfig steps = Cfg.preset(Preset.MINIMAL, "numberLevelColours", true, "numberColourFade", false,
			"numberColourFull", Color.BLUE);
		assertEquals(NumberColour.of(0.6, Color.BLUE, low, false), st(steps, v().run(60, true).build(), Orb.RUN).textColour);

		OrbState plain = st(Cfg.preset(Preset.MINIMAL, "numberLevelColours", false), v().hp(30, 99).build(), Orb.HP);
		assertEquals(Color.WHITE, plain.textColour);
		assertFalse(plain.textOutline);
		OrbState byDefault = st(v().hp(30, 99).build(), Orb.HP);
		assertNotEquals("on by default (I3): a low orb does not read like a healthy one", Color.WHITE, byDefault.textColour);
	}

	@Test
	public void flickLineAndOtherTask9FieldsStayNeutral()
	{
		OrbState s = st(Cfg.preset(Preset.EVERYTHING), v().prayer(43, 99).anyPrayerOn(true).build(), Orb.PRAYER);
		assertTrue(Double.isNaN(s.flickLineProgress));
		assertFalse(s.flickLit);
		assertFalse(s.ghostLevel.isPresent());
	}

	/** Spec 11 / global constraints: every toggle this builder reads removes its feature when off. */
	@Test
	public void everyWiredToggleRemovesItsFeature()
	{
		Vitals poisoned = v().hp(30, 99).conditions(5, 0).poisonTimer(true, 0.4, true).build();
		Vitals venomed = v().hp(30, 99).conditions(1_000_000, 0).build();
		Vitals diseased = v().hp(30, 99).conditions(0, 9).build();
		Vitals regen = v().hp(50, 99).hpRegen(0.25, true).build();
		Vitals low = v().hp(5, 99).prayer(3, 99).run(5, false).build();
		Vitals praying = v().prayer(50, 99).anyPrayerOn(true).drain(0.5, OptionalInt.of(10), OptionalInt.of(2)).build();
		Vitals potion = v().prayer(50, 99).regenPotion(true, 0.5).build();
		Vitals stamina = v().run(50, true).stamina(true, 0.5).build();
		Vitals belowCost = v().spec(40, true).weapon(13576, true, OptionalInt.of(50)).specRegen(0.5, true).build();

		check("dimWhenOff", low, Orb.RUN, s -> s.dimmed);
		check("dimWhenOff", potion, Orb.PRAYER, s -> s.dimmed);
		check("showNumber_HP", poisoned, Orb.HP, s -> !s.text.isEmpty());
		check("showNumber_PRAYER", praying, Orb.PRAYER, s -> !s.text.isEmpty());
		check("showNumber_RUN", stamina, Orb.RUN, s -> !s.text.isEmpty());
		check("showNumber_SPEC", belowCost, Orb.SPEC, s -> !s.text.isEmpty());
		check("poisonColour", poisoned, Orb.HP, s -> s.discColour.equals(Palette.POISON));
		check("venomColour", venomed, Orb.HP, s -> s.discColour.equals(Palette.VENOM));
		check("diseaseColour", diseased, Orb.HP, s -> s.discColour.equals(Palette.DISEASE));
		check("poisonHitLine", poisoned, Orb.HP, s -> s.lane == Lane.POISON_HIT);
		check("hpRegenLine", regen, Orb.HP, s -> Math.abs(s.fraction - 0.25) < 1e-9);
		check("lowHpRim", low, Orb.HP, s -> s.breathing == Breathing.RED);
		check("drainLine", praying, Orb.PRAYER, s -> Math.abs(s.fraction - 0.5) < 1e-9);
		check("regenPotionLine", potion, Orb.PRAYER, s -> s.lane == Lane.REGEN_POTION);
		check("lowPrayerRim", low, Orb.PRAYER, s -> s.breathing == Breathing.RED);
		check("staminaLine", stamina, Orb.RUN, s -> Math.abs(s.fraction - 0.5) < 1e-9);
		check("lowRunRim", low, Orb.RUN, s -> s.breathing == Breathing.RED);
		check("specDimBelowCost", belowCost, Orb.SPEC, s -> s.dimmed);
		check("armedHalo", belowCost, Orb.SPEC, s -> s.armedHalo);
		check("specRegenLine", belowCost, Orb.SPEC, s -> Math.abs(s.fraction - 0.5) < 1e-9);
		check("specSoulStacks", soulreaper(3).build(), Orb.SPEC, s -> "3".equals(s.secondLine));
		check("specRondache", dds(60).rondache(true, 14).build(), Orb.SPEC, s -> Math.abs(s.fraction - 0.7) < 1e-9);
		check("specRondache", v().spec(70, false).rondache(true, 12).build(), Orb.SPEC, s -> "12".equals(s.secondLine));
		check("numberLevelColours", low, Orb.HP, s -> s.textOutline && !s.textColour.equals(Color.WHITE));
		check("hpColourRamp", v().hp(90, 99).build(), Orb.HP, s -> s.ringColour.equals(Palette.HP_HIGH));
		check("showPercent", v().run(60, true).build(), Orb.RUN, s -> s.text.endsWith("%"));
	}

	@Test
	public void specNotchToggleRemovesItsMark()
	{
		Vitals belowCost = v().spec(40, true).weapon(13576, true, OptionalInt.of(50)).build();
		assertTrue(st(Cfg.preset(Preset.MINIMAL, "specNotch", true), belowCost, Orb.SPEC).costMark.isPresent());
		assertFalse(st(Cfg.preset(Preset.MINIMAL, "specNotch", false), belowCost, Orb.SPEC).costMark.isPresent());
	}

	private interface Has
	{
		boolean test(OrbState s);
	}

	private static void check(String key, Vitals v, Orb o, Has present)
	{
		// everything on, then only this one off
		SuperOrbsConfig on = Cfg.preset(Preset.EVERYTHING, key, true, "lowPrayerRim", true, "showPercent",
			"showPercent".equals(key), "numberLevelColours", "numberLevelColours".equals(key), "hpColourRamp",
			"hpColourRamp".equals(key));
		SuperOrbsConfig off = Cfg.preset(Preset.EVERYTHING, key, false, "lowPrayerRim", !"lowPrayerRim".equals(key),
			"showPercent", false, "numberLevelColours", false, "hpColourRamp", false);
		assertTrue(key + " on: feature shows", present.test(st(on, v, o)));
		assertFalse(key + " off: feature gone", present.test(st(off, v, o)));
	}

	// ---- Task 12 Step 0: one toggle off removes only its own element ----

	/** The orb a feature belongs to, or null for features that work on every orb or on game parts. */
	static Orb ownerOf(com.superorbs.Feature f)
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (f.key().endsWith("_" + o.name()))
			{
				return o;
			}
		}
		switch (f.section())
		{
			case "hitpoints":
				return Orb.HP;
			case "prayer":
			case "alerts": // the alerts and sounds are all prayer features (notification, reminders, metronome)
				return Orb.PRAYER;
			case "run":
				return Orb.RUN;
			case "special":
				return Orb.SPEC;
			default:
				return null;
		}
	}

	static java.util.Map<String, Object> fields(OrbState s) throws Exception
	{
		java.util.Map<String, Object> m = new java.util.TreeMap<>();
		if (s == null)
		{
			return m;
		}
		for (java.lang.reflect.Field fl : OrbState.class.getDeclaredFields())
		{
			if (java.lang.reflect.Modifier.isPublic(fl.getModifiers()) && !java.lang.reflect.Modifier.isStatic(fl.getModifiers()))
			{
				m.put(fl.getName(), fl.get(s));
			}
		}
		return m;
	}

	static com.superorbs.GameToScreen runScenario(Preset p, com.superorbs.Scenarios.Scenario sc, String key, boolean on)
	{
		java.util.Map<String, Object> all = new java.util.HashMap<>(sc.overrides);
		all.put(key, on);
		Object[] kv = new Object[all.size() * 2];
		int i = 0;
		for (java.util.Map.Entry<String, Object> e : all.entrySet())
		{
			kv[i++] = e.getKey();
			kv[i++] = e.getValue();
		}
		com.superorbs.GameToScreen g = new com.superorbs.GameToScreen(Cfg.preset(p, kv));
		try
		{
			sc.run.accept(g);
		}
		finally
		{
			g.shutDown();
		}
		return g;
	}

	/** What goes wrong when one orb's feature is switched off in one preset; empty = only its own orb changed. */
	static java.util.List<String> toggleOffProblems(String key, Orb owner, Preset p, com.superorbs.Scenarios.Scenario sc)
		throws Exception
	{
		java.util.List<String> bad = new java.util.ArrayList<>();
		com.superorbs.GameToScreen on = runScenario(p, sc, key, true);
		com.superorbs.GameToScreen off = runScenario(p, sc, key, false);
		if (on.signature().equals(off.signature()))
		{
			bad.add(key + " off changes nothing in " + p);
		}
		if (owner == null)
		{
			return bad;
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (o == owner)
			{
				continue;
			}
			java.util.Map<String, Object> a = fields(on.lastState(o));
			java.util.Map<String, Object> b = fields(off.lastState(o));
			for (String k : a.keySet())
			{
				if (!java.util.Objects.equals(a.get(k), b.get(k)) && !(a.get(k) instanceof Double && ((Double) a.get(k)).isNaN()
					&& ((Double) b.get(k)).isNaN()))
				{
					bad.add(key + " off in " + p + " changed the " + o + " orb's " + k + ": " + a.get(k) + " -> " + b.get(k));
				}
			}
			if (a.isEmpty() != b.isEmpty())
			{
				bad.add(key + " off in " + p + " made the " + o + " orb " + (b.isEmpty() ? "vanish" : "appear"));
			}
		}
		return bad;
	}

	/**
	 * Parameterised over {@link com.superorbs.Feature} (every feature with a game scenario; the widget-only ones are
	 * proven by their chain tests, see WiringMatrixTest.COVERED): switching it off changes what the player gets, and
	 * for an orb's own feature every other orb's built state stays exactly the same.
	 */
	@Test
	public void eachToggleOffRemovesIt() throws Exception
	{
		java.util.List<String> bad = new java.util.ArrayList<>();
		int owned = 0;
		for (java.util.Map.Entry<com.superorbs.Feature, com.superorbs.Scenarios.Scenario> e
			: com.superorbs.Scenarios.BY_FEATURE.entrySet())
		{
			owned += ownerOf(e.getKey()) != null ? 1 : 0;
			for (Preset p : new Preset[]{Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
			{
				bad.addAll(toggleOffProblems(e.getKey().key(), ownerOf(e.getKey()), p, e.getValue()));
			}
		}
		assertTrue(bad.size() + " problems:\n" + String.join("\n", bad), bad.isEmpty());
		assertTrue("most features belong to one orb (" + owned + ")", owned >= 40);
	}

	/** The check bites: a switch that reaches another orb is reported (planted: "Show percent" claimed by HP). */
	@Test
	public void toggleReachingAnotherOrbIsCaught() throws Exception
	{
		java.util.List<String> bad = toggleOffProblems("showPercent", Orb.HP, Preset.MINIMAL, com.superorbs.Scenarios.s(
			"run 60 %, spec 40 %", g -> g.energy(6000, true).wear(net.runelite.api.gameval.ItemID.DRAGON_DAGGER, -1).spec(40).frame()));
		assertTrue(bad.toString(), bad.stream().anyMatch(x -> x.contains("changed the RUN orb's text")));
		assertTrue(bad.toString(), toggleOffProblems("venomColour", null, Preset.MINIMAL, com.superorbs.Scenarios.s("not envenomed",
			g -> g.hp(42, 99).frame())).stream().anyMatch(x -> x.contains("changes nothing")));
		assertEquals(Orb.HP, ownerOf(com.superorbs.Feature.LOW_HP_FLASH));
		assertEquals(Orb.PRAYER, ownerOf(com.superorbs.Feature.SHOW_NUMBER_PRAYER));
		assertEquals(null, ownerOf(com.superorbs.Feature.SHOW_PERCENT));
	}
}
