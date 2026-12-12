package com.superorbs.prayer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public class FlickTrainerTest
{
	private final FlickClock clock = new FlickClock();
	private final int[] zone = {0, 500};
	private final int[] latency = {0};
	private final FlickTrainer trainer = new FlickTrainer(clock, () -> zone[0], () -> zone[1], () -> latency[0]);

	@Test
	public void comboCountsTwoGreenClicks()
	{
		clock.onTick(10_000);
		trainer.onClick(10_100);
		trainer.onClick(10_250);
		clock.onTick(10_600);
		trainer.onTick();
		assertEquals(1, trainer.combo());
		trainer.onClick(10_700);
		trainer.onClick(10_850);
		clock.onTick(11_200);
		trainer.onTick();
		assertEquals(2, trainer.combo());
		// one of the two outside the zone (550 ms > 500): the combo breaks
		trainer.onClick(11_300);
		trainer.onClick(11_750);
		clock.onTick(11_800);
		trainer.onTick();
		assertEquals(0, trainer.combo());
	}

	@Test
	public void oneOrThreeClicksBreakTheCombo()
	{
		clock.onTick(0);
		trainer.onClick(100);
		trainer.onClick(200);
		clock.onTick(600);
		trainer.onTick();
		assertEquals(1, trainer.combo());
		trainer.onClick(700);
		clock.onTick(1200);
		trainer.onTick();
		assertEquals("one click is not a flick", 0, trainer.combo());
		trainer.onClick(1300);
		trainer.onClick(1400);
		trainer.onClick(1500);
		clock.onTick(1800);
		trainer.onTick();
		assertEquals("three clicks leave the prayer off", 0, trainer.combo());
	}

	@Test
	public void clicksPastTickRoll()
	{
		latency[0] = 100;
		clock.onTick(0);
		trainer.onClick(550); // 550 + 100 = 650 ms: lands 50 ms into the next tick
		assertTrue("not in this tick", trainer.clickPhases().isEmpty());
		clock.onTick(600);
		trainer.onTick();
		assertEquals(Arrays.asList(50 / 600.0), trainer.clickPhases());
		trainer.onClick(700); // 100 + 100 = 200 ms
		clock.onTick(1200);
		trainer.onTick();
		assertEquals("the rolled click and this one, both green", 1, trainer.combo());
	}

	@Test
	public void aClickExactly600msAfterTheTickBelongsToTheNextTick()
	{
		clock.onTick(0);
		trainer.onClick(599);
		assertEquals(Arrays.asList(599 / 600.0), trainer.clickPhases());
		trainer.onClick(600);
		assertEquals("600 ms is the next tick, not the end of this one", 1, trainer.clickPhases().size());
		clock.onTick(600);
		trainer.onTick();
		assertEquals(Arrays.asList(0.0), trainer.clickPhases());
	}

	@Test
	public void latencyOffsetApplied()
	{
		clock.onTick(0);
		trainer.onClick(100);
		assertEquals(Arrays.asList(100 / 600.0), trainer.clickPhases());
		latency[0] = 120;
		trainer.onClick(100);
		assertEquals(Arrays.asList(100 / 600.0, 220 / 600.0), trainer.clickPhases());
	}

	@Test
	public void phasesStartEmptyEachTickAndArrayFollowsTheList()
	{
		clock.onTick(0);
		trainer.onClick(300);
		assertEquals(1, trainer.clickMarks().length);
		double[] same = trainer.clickMarks();
		assertTrue("no new array per frame", same == trainer.clickMarks());
		clock.onTick(600);
		trainer.onTick();
		assertEquals(0, trainer.clickMarks().length);
		assertTrue(trainer.clickPhases().isEmpty());
	}

	@Test
	public void noClickBeforeTheFirstTick()
	{
		trainer.onClick(100);
		assertTrue(trainer.clickPhases().isEmpty());
		clock.onTick(600);
		trainer.onTick();
		assertEquals(0, trainer.combo());
	}

	@Test
	public void zoneStartAfterEndIsNoZone()
	{
		zone[0] = 400;
		zone[1] = 100;
		clock.onTick(0);
		trainer.onClick(50);
		trainer.onClick(450);
		clock.onTick(600);
		trainer.onTick();
		assertEquals(0, trainer.combo());
		assertTrue(Double.isNaN(trainer.zoneStart()));
	}

	@Test
	public void zoneAsFractions()
	{
		assertEquals(0.0, trainer.zoneStart(), 1e-9);
		assertEquals(500 / 600.0, trainer.zoneEnd(), 1e-9);
	}

	@Test
	public void resetForgetsEverything()
	{
		clock.onTick(0);
		trainer.onClick(100);
		trainer.onClick(200);
		clock.onTick(600);
		trainer.onTick();
		trainer.onClick(650);
		trainer.reset();
		assertEquals(0, trainer.combo());
		assertTrue(trainer.clickPhases().isEmpty());
	}
}
