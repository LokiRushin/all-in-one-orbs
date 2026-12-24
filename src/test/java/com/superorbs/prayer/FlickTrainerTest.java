package com.superorbs.prayer;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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
		trainer.onClick(10_100, 0, true, 1L);
		trainer.onClick(10_250, 0, true, 1L);
		clock.onTick(10_600);
		trainer.onTick(1L);
		assertEquals(1, trainer.combo());
		trainer.onClick(10_700, 0, true, 1L);
		trainer.onClick(10_850, 0, true, 1L);
		clock.onTick(11_200);
		trainer.onTick(1L);
		assertEquals(2, trainer.combo());
		// one of the two outside the zone (550 ms > 500): the combo breaks
		trainer.onClick(11_300, 0, true, 1L);
		trainer.onClick(11_750, 0, true, 1L);
		clock.onTick(11_800);
		trainer.onTick(1L);
		assertEquals(0, trainer.combo());
	}

	@Test
	public void oneOrThreeClicksBreakTheCombo()
	{
		clock.onTick(0);
		trainer.onClick(100, 0, true, 1L);
		trainer.onClick(200, 0, true, 1L);
		clock.onTick(600);
		trainer.onTick(1L);
		assertEquals(1, trainer.combo());
		trainer.onClick(700, 0, true, 1L);
		clock.onTick(1200);
		trainer.onTick(1L);
		assertEquals("one click is not a flick", 0, trainer.combo());
		trainer.onClick(1300, 0, true, 1L);
		trainer.onClick(1400, 0, true, 1L);
		trainer.onClick(1500, 0, true, 1L);
		clock.onTick(1800);
		trainer.onTick(1L);
		assertEquals("three clicks leave the prayer off", 0, trainer.combo());
	}

	@Test
	public void clicksPastTickRoll()
	{
		latency[0] = 100;
		clock.onTick(0);
		trainer.onClick(550, 0, true, 1L); // 550 + 100 = 650 ms: lands 50 ms into the next tick
		assertTrue("not in this tick", trainer.clickMarks().length == 0);
		clock.onTick(600);
		trainer.onTick(1L);
		assertArrayEquals(new double[] {50 / 600.0}, trainer.clickMarks(), 0);
		trainer.onClick(700, 0, true, 1L); // 100 + 100 = 200 ms
		clock.onTick(1200);
		trainer.onTick(1L);
		assertEquals("the rolled click and this one, both green", 1, trainer.combo());
	}

	@Test
	public void aClickExactly600msAfterTheTickBelongsToTheNextTick()
	{
		clock.onTick(0);
		trainer.onClick(599, 0, true, 1L);
		assertArrayEquals(new double[] {599 / 600.0}, trainer.clickMarks(), 0);
		trainer.onClick(600, 0, true, 1L);
		assertEquals("600 ms is the next tick, not the end of this one", 1, trainer.clickMarks().length);
		clock.onTick(600);
		trainer.onTick(1L);
		assertArrayEquals(new double[] {0.0}, trainer.clickMarks(), 0);
	}

	@Test
	public void latencyOffsetApplied()
	{
		clock.onTick(0);
		trainer.onClick(100, 0, true, 1L);
		assertArrayEquals(new double[] {100 / 600.0}, trainer.clickMarks(), 0);
		latency[0] = 120;
		trainer.onClick(100, 0, true, 1L);
		assertArrayEquals(new double[] {100 / 600.0, 220 / 600.0}, trainer.clickMarks(), 0);
	}

	@Test
	public void phasesStartEmptyEachTickAndArrayFollowsTheList()
	{
		clock.onTick(0);
		trainer.onClick(300, 0, true, 1L);
		assertEquals(1, trainer.clickMarks().length);
		double[] same = trainer.clickMarks();
		assertTrue("no new array per frame", same == trainer.clickMarks());
		clock.onTick(600);
		trainer.onTick(1L);
		assertEquals(0, trainer.clickMarks().length);
		assertTrue(trainer.clickMarks().length == 0);
	}

	@Test
	public void noClickBeforeTheFirstTick()
	{
		trainer.onClick(100, 0, true, 1L);
		assertTrue(trainer.clickMarks().length == 0);
		clock.onTick(600);
		trainer.onTick(1L);
		assertEquals(0, trainer.combo());
	}

	@Test
	public void zoneStartAfterEndIsNoZone()
	{
		zone[0] = 400;
		zone[1] = 100;
		clock.onTick(0);
		trainer.onClick(50, 0, true, 1L);
		trainer.onClick(450, 0, true, 1L);
		clock.onTick(600);
		trainer.onTick(1L);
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
		trainer.onClick(100, 0, true, 1L);
		trainer.onClick(200, 0, true, 1L);
		clock.onTick(600);
		trainer.onTick(1L);
		trainer.onClick(650, 0, true, 1L);
		trainer.reset();
		assertEquals(0, trainer.combo());
		assertTrue(trainer.clickMarks().length == 0);
	}

	/**
	 * Review 2, item 7 (Astra A5): a flick is two toggles of the SAME prayer that was on when the tick began and is on
	 * again when it ends. Two clicks on different prayers, two clicks on a prayer that was off, or a tick that ends
	 * with the prayers changed earn nothing.
	 */
	@Test
	public void onlyTwoTogglesOfTheSamePrayerOnBeforeAndAfterCount()
	{
		clock.onTick(0);
		trainer.onClick(100, 1, true, 0b11);
		trainer.onClick(200, 1, true, 0b11);
		clock.onTick(600);
		trainer.onTick(0b11);
		assertEquals("the same prayer, on before and after", 1, trainer.combo());
		trainer.onClick(700, 1, true, 0b11);
		trainer.onClick(800, 2, true, 0b11);
		clock.onTick(1200);
		trainer.onTick(0b11);
		assertEquals("two different prayers", 0, trainer.combo());
		trainer.onClick(1300, 1, true, 0b11);
		trainer.onClick(1400, 1, true, 0b11);
		clock.onTick(1800);
		trainer.onTick(0b11);
		assertEquals(1, trainer.combo());
		trainer.onClick(1900, 3, false, 0b11);
		trainer.onClick(2000, 3, false, 0b11);
		clock.onTick(2400);
		trainer.onTick(0b11);
		assertEquals("a prayer that was off (on, then off again)", 0, trainer.combo());
		trainer.onClick(2500, 1, true, 0b11);
		trainer.onClick(2600, 1, true, 0b11);
		clock.onTick(3000);
		trainer.onTick(0b01);
		assertEquals("the prayers changed over the tick", 0, trainer.combo());
	}
}
