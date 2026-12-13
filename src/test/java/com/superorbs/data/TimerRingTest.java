package com.superorbs.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.Preset;
import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Lane;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import com.superorbs.render.OrbState;
import java.util.OptionalInt;
import org.junit.Test;

/** Spec "Look v2.1": the middle is the value (level), every ring is a timer (fraction). */
public class TimerRingTest
{
	private static final SuperOrbsConfig MINIMAL = Cfg.preset(Preset.MINIMAL);

	private static OrbState st(SuperOrbsConfig c, Vitals v, Orb o)
	{
		return new StateBuilder(c, () -> v).state(o, 0).get();
	}

	private static OrbState st(Vitals v, Orb o)
	{
		return st(MINIMAL, v, o);
	}

	private static Vitals.Builder v()
	{
		return Vitals.builder();
	}

	// ---- the fill level carries the value ----

	@Test
	public void hpLevelIsTheHitpointFraction()
	{
		assertEquals(0.0, st(v().hp(0, 99).build(), Orb.HP).level, 1e-9);
		assertEquals(1 / 99.0, st(v().hp(1, 99).build(), Orb.HP).level, 1e-9);
		assertEquals(0.5, st(v().hp(50, 100).build(), Orb.HP).level, 1e-9);
		assertEquals(1.0, st(v().hp(99, 99).build(), Orb.HP).level, 1e-9);
		assertEquals("overheal is capped at a full disc", 1.0, st(v().hp(120, 99).build(), Orb.HP).level, 1e-9);
	}

	@Test
	public void levelIsIndependentOfTheRing()
	{
		OrbState s = st(v().hp(30, 99).hpRegen(0.8, true).build(), Orb.HP);
		assertEquals(30 / 99.0, s.level, 1e-9);
		assertEquals(0.8, s.fraction, 1e-9);
		OrbState off = st(Cfg.preset(Preset.MINIMAL, "hpRegenLine", false), v().hp(30, 99).hpRegen(0.8, true).build(), Orb.HP);
		assertEquals(30 / 99.0, off.level, 1e-9);
		assertEquals(30 / 99.0, off.fraction, 1e-9);
	}

	@Test
	public void prayerRunSpecLevels()
	{
		assertEquals(43 / 99.0, st(v().prayer(43, 99).anyPrayerOn(true).build(), Orb.PRAYER).level, 1e-9);
		assertEquals(0.0, st(v().prayer(0, 99).build(), Orb.PRAYER).level, 1e-9);
		assertEquals(0.55, st(v().run(55, true).runRaw(5530).build(), Orb.RUN).level, 1e-9);
		assertEquals(1.0, st(v().run(100, true).build(), Orb.RUN).level, 1e-9);
		assertEquals(0.5, st(v().spec(50, false).weapon(13576, true, OptionalInt.of(50)).specRegen(0.3, true).build(), Orb.SPEC).level, 1e-9);
		assertEquals("the fill is the energy, not the stacks", 1.0, st(v().soulreaper(true, 3).weapon(1, false, OptionalInt.empty()).build(), Orb.SPEC).level, 1e-9);
		assertEquals(0.6, st(v().spec(60, false).rondache(true, 10).build(), Orb.SPEC).level, 1e-9);
	}

	// ---- prayer ring = drain timer ----

	@Test
	public void prayerRingIsTheDrainTimerWhileOn()
	{
		OrbState on = st(v().prayer(43, 99).anyPrayerOn(true).drain(0.4, OptionalInt.empty(), OptionalInt.empty()).build(), Orb.PRAYER);
		assertEquals(0.4, on.fraction, 1e-9);
		assertEquals(Lane.NONE, on.lane);
		assertEquals(Palette.PRAYER, on.ringColour);
	}

	@Test
	public void prayerOffHoldsProgressAndDims()
	{
		OrbState off = st(v().prayer(43, 99).drain(0.4, OptionalInt.empty(), OptionalInt.empty()).build(), Orb.PRAYER);
		assertEquals(0.4, off.fraction, 1e-9);
		assertTrue(off.dimmed);
	}

	@Test
	public void prayerRingWithTheDrainSettingOffShowsThePoints()
	{
		OrbState s = st(Cfg.preset(Preset.MINIMAL, "drainLine", false),
			v().prayer(43, 99).anyPrayerOn(true).drain(0.4, OptionalInt.empty(), OptionalInt.empty()).build(), Orb.PRAYER);
		assertEquals(43 / 99.0, s.fraction, 1e-9);
	}

	// ---- run ring = hundredths of the client energy ----

	@Test
	public void runRingIsTheHundredths()
	{
		assertEquals(0.30, st(v().run(55, true).runRaw(5530).build(), Orb.RUN).fraction, 1e-9);
		assertEquals(0.99, st(v().run(55, true).runRaw(5599).build(), Orb.RUN).fraction, 1e-9);
		assertEquals(0.0, st(v().run(55, true).runRaw(5500).build(), Orb.RUN).fraction, 1e-9);
		assertEquals(0.70, st(v().run(99, false).runRaw(9970).build(), Orb.RUN).fraction, 1e-9);
	}

	@Test
	public void runRingIsFullAtOneHundredPercent()
	{
		assertEquals(1.0, st(v().run(100, true).runRaw(10000).build(), Orb.RUN).fraction, 1e-9);
		assertEquals(1.0, st(v().run(100, true).runRaw(10050).build(), Orb.RUN).fraction, 1e-9);
	}

	@Test
	public void runRingWithoutTheRawEnergyUsesWholePercents()
	{
		// the raw value defaults to energy * 100: no hundredths to show
		assertEquals(0.0, st(v().run(40, true).build(), Orb.RUN).fraction, 1e-9);
		assertEquals(1.0, st(v().run(100, true).build(), Orb.RUN).fraction, 1e-9);
	}

	@Test
	public void staminaTimeReplacesTheRunRing()
	{
		OrbState s = st(v().run(55, true).runRaw(5530).stamina(true, 0.65).build(), Orb.RUN);
		assertEquals(0.65, s.fraction, 1e-9);
		assertEquals(Palette.RUN_STAMINA, s.ringColour);
		assertEquals(Lane.NONE, s.lane);
		assertEquals("the level is still the energy", 0.55, s.level, 1e-9);
		OrbState stamina100 = st(v().run(100, true).runRaw(10000).stamina(true, 0.2).build(), Orb.RUN);
		assertEquals(0.2, stamina100.fraction, 1e-9);
	}

	// ---- HP and spec rings stay timers ----

	@Test
	public void hpAndSpecRingsStayTimers()
	{
		assertEquals(0.3, st(v().hp(99, 99).hpRegen(0.3, true).build(), Orb.HP).fraction, 1e-9);
		assertEquals(0.3, st(v().hp(50, 99).hpRegen(0.3, true).build(), Orb.HP).fraction, 1e-9);
		assertEquals(1.0, st(v().spec(100, false).weapon(13576, true, OptionalInt.of(50)).specRegen(0.3, true).build(), Orb.SPEC).fraction, 1e-9);
		assertEquals(0.3, st(v().spec(60, false).weapon(13576, true, OptionalInt.of(50)).specRegen(0.3, true).build(), Orb.SPEC).fraction, 1e-9);
	}

	@Test
	public void noOuterBandsForThePrayerDrainOrStamina()
	{
		OrbState p = st(v().prayer(43, 99).anyPrayerOn(true).drain(0.4, OptionalInt.empty(), OptionalInt.empty()).build(), Orb.PRAYER);
		OrbState r = st(v().run(60, true).stamina(true, 0.5).build(), Orb.RUN);
		assertEquals(Lane.NONE, p.lane);
		assertEquals(Lane.NONE, r.lane);
		assertEquals(0.0, p.laneProgress, 1e-9);
		assertEquals(0.0, r.laneProgress, 1e-9);
	}

	// ---- run colours (owner, live test 2026-12-06) ----

	@Test
	public void runOnIsYellowWalkingWhiteDimmedStaminaOrange()
	{
		OrbState on = st(v().run(60, true).build(), Orb.RUN);
		assertEquals(Palette.RUN_ON, on.ringColour);
		assertEquals(Palette.RUN_ON, on.discColour);
		assertFalse(on.dimmed);
		OrbState walk = st(v().run(60, false).build(), Orb.RUN);
		assertEquals(Palette.RUN, walk.ringColour);
		assertEquals(Palette.RUN, walk.discColour);
		assertTrue(walk.dimmed);
		OrbState stamina = st(v().run(60, true).stamina(true, 0.5).build(), Orb.RUN);
		assertEquals(Palette.RUN_STAMINA, stamina.ringColour);
		assertEquals(Palette.RUN_STAMINA, stamina.discColour);
		assertEquals(0.5, stamina.fraction, 1e-9);
		assertEquals("stamina wins while walking too", Palette.RUN_STAMINA, st(v().run(60, false).stamina(true, 0.5).build(), Orb.RUN).ringColour);
	}
}
