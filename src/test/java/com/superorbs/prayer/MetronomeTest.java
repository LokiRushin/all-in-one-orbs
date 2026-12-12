package com.superorbs.prayer;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MetronomeTest
{
	private final Metronome m = new Metronome();

	@Test
	public void tickAt85AndTockAt515()
	{
		m.onTick(1000);
		assertEquals(0, m.poll(1084));
		assertEquals(Metronome.TICK, m.poll(1085));
		assertEquals("once per game tick", 0, m.poll(1100));
		assertEquals(0, m.poll(1514));
		assertEquals(Metronome.TOCK, m.poll(1520));
		assertEquals(0, m.poll(1580));
	}

	@Test
	public void bothDueInOneLatePollStillPlayOnceEach()
	{
		m.onTick(0);
		assertEquals(Metronome.TICK, m.poll(100));
		assertEquals(Metronome.TOCK, m.poll(560));
	}

	@Test
	public void longOverdueSoundsAreDroppedNotBurst()
	{
		m.onTick(0);
		assertEquals("a stall of a second: no catch-up burst", 0, m.poll(1500));
		m.onTick(1600);
		assertEquals(Metronome.TICK, m.poll(1690));
	}

	@Test
	public void aNewTickDropsWhatThePreviousOneLeft()
	{
		m.onTick(0);
		assertEquals(Metronome.TICK, m.poll(90));
		m.onTick(400); // an early tick: the old tock (515) is gone, a fresh tick is armed
		assertEquals(0, m.poll(480));
		assertEquals(Metronome.TICK, m.poll(490));
	}

	@Test
	public void nothingBeforeTheFirstTick()
	{
		assertEquals(0, m.poll(100));
		assertEquals(0, m.poll(600));
	}

	@Test
	public void volumeMapsPercentToTheGameScale()
	{
		assertEquals(0, Metronome.volume(0));
		assertEquals(127, Metronome.volume(100));
		assertEquals(64, Metronome.volume(50));
		assertEquals("out of range values are clamped", 127, Metronome.volume(400));
		assertEquals(0, Metronome.volume(-5));
	}
}
