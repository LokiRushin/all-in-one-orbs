package com.superorbs.timer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class RegenTimerTest
{
	@Test
	public void hpRegenEstimateUntilObserved()
	{
		RegenTimer t = new RegenTimer(100);
		assertFalse(t.exact());
		t.observedRegen();
		for (int i = 0; i < 25; i++)
		{
			t.tick(false, true);
		}
		assertEquals(0.25, t.progress(), 1e-9);
		assertTrue(t.exact());

		RegenTimer h = new RegenTimer(100);
		h.observedRegen();
		for (int i = 0; i < 25; i++)
		{
			h.tick(true, true);
		}
		assertEquals(0.50, h.progress(), 1e-9);
	}

	@Test
	public void resetsOnLoginOrHop()
	{
		RegenTimer t = new RegenTimer(100);
		t.observedRegen();
		t.tick(false, true);
		t.reset();
		assertFalse(t.exact());
		assertEquals(0.0, t.progress(), 1e-9);
	}

	@Test
	public void wrapsAtPeriod()
	{
		RegenTimer t = new RegenTimer(50);
		for (int i = 0; i < 50; i++)
		{
			t.tick(false, true);
		}
		assertEquals(0.0, t.progress(), 1e-9);
	}

	@Test
	public void inactiveHolds()
	{
		RegenTimer t = new RegenTimer(100);
		t.tick(false, true);
		t.tick(false, false);
		assertEquals(0.01, t.progress(), 1e-9);
	}

	@Test
	public void zeroKeepsExactness()
	{
		RegenTimer t = new RegenTimer(50);
		t.observedRegen();
		for (int i = 0; i < 20; i++)
		{
			t.tick(false, true);
		}
		t.zero(false);
		assertEquals(0.0, t.progress(), 1e-9);
		assertTrue(t.exact());
		t.tick(false, true);
		assertEquals(0.02, t.progress(), 1e-9);
	}

	@Test
	public void rebaseMovesBackNeverBelowZero()
	{
		RegenTimer t = new RegenTimer(50);
		for (int i = 0; i < 30; i++)
		{
			t.tick(false, true);
		}
		t.rebase(25, true);
		assertEquals(20, t.ticksLeft());
		t.tick(true, true);
		assertEquals("6 of 25", 6 / 25.0, t.progress(), 1e-9);
		t.rebase(25, false);
		assertEquals(50, t.ticksLeft());
		assertEquals(0.0, t.progress(), 1e-9);
		t.tick(false, true);
		assertEquals(1 / 50.0, t.progress(), 1e-9);
	}
}
