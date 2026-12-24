package com.superorbs.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.Preset;
import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbState;
import java.awt.Color;
import org.junit.Test;

/** Spec "Low warnings v2.1": the inner flash of a low value. */
public class LowFlashTest
{
	@Test
	public void softPulseFollowsTheFillAcrossFramesAndDrops()
	{
		Rig r = new Rig(Cfg.with("lowPrayerPulse", true, "customPrayerInnerColour", true,
			"innerColourPrayer", new Color(0xB404FA), "alwaysUseMyColours", true));
		r.v = Vitals.builder().prayer(10, 99).build();
		OrbState start = r.sb.state(Orb.PRAYER, 400).get();
		assertFalse(start.flashBright);
		Color base = OrbPainter.discColour(start);
		assertEquals(new Color(57, 1, 80), base);
		OrbState peak = r.sb.state(Orb.PRAYER, 1400).get();
		assertEquals(10.0 / 99, peak.level, 0);
		assertEquals(new Color(196, 179, 203), OrbPainter.discColour(peak));
		assertFalse(start.sameVisuals(peak));
		assertEquals(base, OrbPainter.discColour(r.sb.state(Orb.PRAYER, 2400).get()));
		r.v = Vitals.builder().prayer(2, 99).build();
		assertEquals(OrbPainter.discColour(peak), OrbPainter.discColour(r.sb.state(Orb.PRAYER, 5400).get()));
		r.v = Vitals.builder().prayer(11, 99).build();
		assertEquals(base, OrbPainter.discColour(r.sb.state(Orb.PRAYER, 5401).get()));
	}

	@Test
	public void pulseWorksWithoutFlashAndWaitsForWarmup()
	{
		Rig r = new Rig(Cfg.with("lowPrayerPulse", true, "lowPrayerFlash", false));
		var v = Vitals.builder().prayer(5, 99);
		v.v.warming = true;
		r.v = v.build();
		assertTrue(r.sb.state(Orb.PRAYER, 0).get().sameVisuals(r.sb.state(Orb.PRAYER, 1000).get()));
		v.v.warming = false;
		r.v = v.build();
		var start = r.sb.state(Orb.PRAYER, 1100).get();
		assertFalse(start.sameVisuals(r.sb.state(Orb.PRAYER, 1200).get()));
		assertEquals(OrbPainter.discColour(start), OrbPainter.discColour(r.sb.state(Orb.PRAYER, 3100).get()));
	}

	@Test
	public void turningPulseOffWhileLowRestoresTheConfiguredFlash()
	{
		var config = new SuperOrbsConfig()
		{
			boolean pulse = true;

			@Override public boolean lowPrayerPulse() { return pulse; }
		};
		Rig r = new Rig(config);
		r.v = Vitals.builder().prayer(8, 99).build();
		assertFalse(r.bright(Orb.PRAYER, 0));
		assertFalse(r.bright(Orb.PRAYER, 1000));
		config.pulse = false;
		assertTrue(r.bright(Orb.PRAYER, 1001));
		assertFalse(r.bright(Orb.PRAYER, 1201));
		assertEquals(0, r.sb.state(Orb.PRAYER, 1201).get().pulse, 0);
	}

	private static final class Rig
	{
		Vitals v;
		final StateBuilder sb;

		Rig(SuperOrbsConfig c)
		{
			sb = new StateBuilder(c, () -> v);
		}

		boolean bright(Orb o, long t)
		{
			return sb.state(o, t).get().flashBright;
		}
	}

	private static Rig rig()
	{
		return new Rig(Cfg.preset(Preset.MINIMAL));
	}

	private static Vitals hp(int h)
	{
		return Vitals.builder().hp(h, 99).build();
	}

	@Test
	public void crossingIntoLowStartsBrightThenAlternatesEvery200ms()
	{
		Rig r = rig();
		r.v = hp(50);
		assertFalse(r.bright(Orb.HP, 1000));
		r.v = hp(19);
		assertTrue("starts bright", r.bright(Orb.HP, 2000));
		assertTrue(r.bright(Orb.HP, 2199));
		assertFalse(r.bright(Orb.HP, 2200));
		assertFalse(r.bright(Orb.HP, 2399));
		assertTrue(r.bright(Orb.HP, 2400));
		assertFalse(r.bright(Orb.HP, 2600));
	}

	@Test
	public void endsAfterThreeSeconds()
	{
		Rig r = rig();
		r.v = hp(19);
		assertTrue(r.bright(Orb.HP, 0));
		assertTrue("2.8 s is a bright phase", r.bright(Orb.HP, 2800));
		assertTrue("the last bright phase runs to 3 s", r.bright(Orb.HP, 2999));
		assertFalse(r.bright(Orb.HP, 3000));
		assertFalse("stays normal at 3.4 s (would be a bright phase)", r.bright(Orb.HP, 3400));
		assertFalse(r.bright(Orb.HP, 60000));
	}

	@Test
	public void furtherDropWhileLowFlashesAgain()
	{
		Rig r = rig();
		r.v = hp(19);
		assertTrue(r.bright(Orb.HP, 0));
		assertFalse(r.bright(Orb.HP, 5000));
		r.v = hp(12);
		assertTrue("new hit, new flash", r.bright(Orb.HP, 6000));
		assertFalse(r.bright(Orb.HP, 6200));
		r.v = hp(12);
		assertFalse("same value does not restart", r.bright(Orb.HP, 6200));
		r.v = hp(14);
		assertFalse("a heal does not restart", r.bright(Orb.HP, 9500));
		r.v = hp(14);
		assertFalse(r.bright(Orb.HP, 9600));
	}

	@Test
	public void prayerAndRunFlashOnceOnCrossingOnly()
	{
		Rig r = rig();
		r.v = Vitals.builder().prayer(10, 99).build();
		assertTrue(r.bright(Orb.PRAYER, 0));
		r.v = Vitals.builder().prayer(9, 99).build();
		assertFalse("a further drop does not re-flash prayer", r.bright(Orb.PRAYER, 5000));
		r.v = Vitals.builder().run(15, true).build();
		assertTrue(r.bright(Orb.RUN, 0));
		r.v = Vitals.builder().run(14, true).build();
		assertFalse("a further drop does not re-flash run", r.bright(Orb.RUN, 5000));
		r.v = Vitals.builder().run(14, true).build();
		assertFalse(r.bright(Orb.RUN, 5200));
		// re-arm above the level, then cross again
		r.v = Vitals.builder().prayer(50, 99).build();
		assertFalse(r.bright(Orb.PRAYER, 6000));
		r.v = Vitals.builder().prayer(10, 99).build();
		assertTrue(r.bright(Orb.PRAYER, 7000));
		r.v = Vitals.builder().run(40, true).build();
		assertFalse(r.bright(Orb.RUN, 6000));
		r.v = Vitals.builder().run(15, true).build();
		assertTrue(r.bright(Orb.RUN, 7000));
	}

	@Test
	public void goingAboveTheLevelRearms()
	{
		Rig r = rig();
		r.v = hp(19);
		assertTrue(r.bright(Orb.HP, 0));
		r.v = hp(40);
		assertFalse("rise above ends it", r.bright(Orb.HP, 100));
		r.v = hp(19);
		assertTrue("crossing again flashes again", r.bright(Orb.HP, 1000));
	}

	@Test
	public void thresholdsFollowEachOrbsRule()
	{
		Rig r = rig();
		r.v = hp(20);
		assertFalse("hp: below, not at", r.bright(Orb.HP, 0));
		r.v = Vitals.builder().prayer(10, 99).build();
		assertTrue("prayer: at or below", r.bright(Orb.PRAYER, 0));
		r.v = Vitals.builder().prayer(11, 99).build();
		assertFalse(r.bright(Orb.PRAYER, 1));
		r.v = Vitals.builder().run(15, true).build();
		assertTrue("run: at or below", r.bright(Orb.RUN, 0));
		r.v = Vitals.builder().run(16, true).build();
		assertFalse(r.bright(Orb.RUN, 1));
	}

	@Test
	public void orbsFlashIndependently()
	{
		Rig r = rig();
		r.v = Vitals.builder().hp(10, 99).prayer(50, 99).build();
		assertTrue(r.bright(Orb.HP, 0));
		assertFalse(r.bright(Orb.PRAYER, 0));
		assertFalse(r.bright(Orb.HP, 3500));
		assertFalse(r.bright(Orb.SPEC, 0));
	}

	@Test
	public void reducedMotionIsSteadyBrightForThreeSeconds()
	{
		Rig r = new Rig(Cfg.preset(Preset.MINIMAL, "reducedMotion", true));
		r.v = hp(10);
		assertTrue(r.bright(Orb.HP, 0));
		assertTrue("no blinking at 200 ms", r.bright(Orb.HP, 200));
		assertTrue(r.bright(Orb.HP, 2999));
		assertFalse(r.bright(Orb.HP, 3000));
	}

	@Test
	public void eachToggleTurnsItsFlashOff()
	{
		for (String[] k : new String[][] {{"lowHpFlash", "HP"}, {"lowPrayerFlash", "PRAYER"}, {"lowRunFlash", "RUN"}})
		{
			Rig r = new Rig(Cfg.preset(Preset.MINIMAL, k[0], false));
			r.v = Vitals.builder().hp(5, 99).prayer(2, 99).run(3, true).build();
			for (Orb o : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN})
			{
				assertEquals(k[0] + " " + o, !o.name().equals(k[1]), r.bright(o, 0));
			}
		}
	}

	@Test
	public void flashAndRimAreIndependent()
	{
		Rig r = new Rig(Cfg.preset(Preset.MINIMAL, "lowHpRim", true));
		r.v = hp(10);
		OrbState s = r.sb.state(Orb.HP, 0).get();
		assertTrue(s.flashBright);
		assertEquals(OrbState.Breathing.RED, s.breathing);
		Rig off = rig();
		off.v = hp(10);
		assertEquals("pulse rim is off by default", OrbState.Breathing.NONE, off.sb.state(Orb.HP, 0).get().breathing);
	}

	@Test
	public void toggleOffThenOnWhileLowFlashesWhenSwitchedBack()
	{
		// the clock only runs while the toggle is on; no stale state
		Rig r = new Rig(Cfg.preset(Preset.MINIMAL, "lowHpFlash", false));
		r.v = hp(10);
		assertFalse(r.bright(Orb.HP, 0));
		assertFalse(r.bright(Orb.HP, 400));
	}

	@Test
	public void clockGoingBackwardsRestarts()
	{
		Rig r = rig();
		r.v = hp(10);
		assertTrue(r.bright(Orb.HP, 10_000));
		assertTrue(r.bright(Orb.HP, 5_000));
	}
}
