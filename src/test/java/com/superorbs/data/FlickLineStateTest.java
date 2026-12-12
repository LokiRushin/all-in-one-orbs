package com.superorbs.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.Preset;
import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Orb;
import com.superorbs.prayer.FlickClock;
import com.superorbs.render.OrbState;
import java.awt.Color;
import org.junit.Test;

/** Round 5: the flick line is fed (progress from the tick clock) per the visibility rules. */
public class FlickLineStateTest
{
	private final FlickClock clock = new FlickClock();
	private Vitals v;

	private StateBuilder sb(SuperOrbsConfig c)
	{
		return new StateBuilder(c, () -> v, clock);
	}

	private static Vitals.Builder prayer()
	{
		return Vitals.builder().prayer(50, 99);
	}

	private OrbState prayerState(StateBuilder b, long now)
	{
		return b.state(Orb.PRAYER, now).get();
	}

	@Test
	public void progressFollowsTheTickWhileAPrayerIsOn()
	{
		StateBuilder b = sb(Cfg.preset(Preset.MINIMAL));
		v = prayer().anyPrayerOn(true).build();
		clock.onTick(1000);
		assertEquals(0.0, prayerState(b, 1000).flickLineProgress, 1e-9);
		assertEquals(0.5, prayerState(b, 1300).flickLineProgress, 1e-9);
		assertEquals(1.0, prayerState(b, 1600).flickLineProgress, 1e-9);
		assertEquals(1.0, prayerState(b, 2600).flickLineProgress, 1e-9);
	}

	@Test
	public void colourComesFromTheSetting()
	{
		StateBuilder b = sb(Cfg.preset(Preset.MINIMAL, "flickLineColour", Color.CYAN));
		v = prayer().anyPrayerOn(true).build();
		clock.onTick(0);
		assertEquals(Color.CYAN, prayerState(b, 100).flickLineColour);
	}

	@Test
	public void noLineBeforeAnyTickOrWithNoPrayer()
	{
		StateBuilder b = sb(Cfg.preset(Preset.MINIMAL));
		v = prayer().anyPrayerOn(true).build();
		assertTrue("no tick seen yet", Double.isNaN(prayerState(b, 500).flickLineProgress));
		clock.onTick(1000);
		v = prayer().build();
		assertTrue("no prayer, never prayed", Double.isNaN(prayerState(b, 1100).flickLineProgress));
	}

	@Test
	public void lastSweepFinishesWithoutStartingAnother()
	{
		StateBuilder b = sb(Cfg.preset(Preset.MINIMAL));
		clock.onTick(1000);
		v = prayer().prayerOffTicks(-1).build();
		assertFalse("the current sweep finishes", Double.isNaN(prayerState(b, 1100).flickLineProgress));
		v = prayer().prayerOffTicks(0).build();
		assertTrue("tail over", Double.isNaN(prayerState(b, 1100).flickLineProgress));
	}

	@Test
	public void toggleOffHidesIt()
	{
		StateBuilder b = sb(Cfg.preset(Preset.MINIMAL, "flickLine", false));
		v = prayer().anyPrayerOn(true).build();
		clock.onTick(1000);
		assertTrue(Double.isNaN(prayerState(b, 1100).flickLineProgress));
	}

	@Test
	public void alwaysOptionShowsItWheneverLoggedIn()
	{
		StateBuilder b = sb(Cfg.preset(Preset.MINIMAL, "flickLineAlways", true));
		v = prayer().build();
		clock.onTick(1000);
		assertEquals(0.5, prayerState(b, 1300).flickLineProgress, 1e-9);
		StateBuilder off = sb(Cfg.preset(Preset.MINIMAL));
		assertTrue(Double.isNaN(prayerState(off, 1300).flickLineProgress));
	}

	@Test
	public void onlyThePrayerOrbGetsALine()
	{
		StateBuilder b = sb(Cfg.preset(Preset.MINIMAL, "flickLineAlways", true));
		v = Vitals.builder().prayer(50, 99).hp(50, 99).run(50, true).spec(50, false).build();
		clock.onTick(1000);
		for (Orb o : new Orb[] {Orb.HP, Orb.RUN, Orb.SPEC})
		{
			assertTrue(o.name(), b.state(o, 1300).map(s -> Double.isNaN(s.flickLineProgress)).orElse(true));
		}
	}

	@Test
	public void flickLineIsOnByDefaultInEveryPreset()
	{
		for (Preset p : new Preset[] {Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			assertEquals(p.name(), "true", Preset.values(p).get("flickLine"));
		}
	}
}
