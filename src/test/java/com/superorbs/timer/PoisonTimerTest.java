package com.superorbs.timer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class PoisonTimerTest
{
	@Test
	public void resyncsOnHit()
	{
		PoisonTimer t = new PoisonTimer();
		t.tick(5);
		t.observedPoisonHit();
		for (int i = 0; i < 15; i++)
		{
			t.tick(5);
		}
		assertEquals(0.5, t.progress(), 1e-9);
		assertTrue(t.exact());
		assertTrue(t.active());
	}

	@Test
	public void varpDecidesActive()
	{
		PoisonTimer t = new PoisonTimer();
		t.tick(0);
		assertFalse(t.active());
		t.tick(1000000);
		assertTrue(t.active());
		t.tick(-38);
		assertFalse(t.active());
	}

	@Test
	public void clearingPoisonResets()
	{
		PoisonTimer t = new PoisonTimer();
		t.tick(5);
		t.observedPoisonHit();
		t.tick(5);
		t.tick(0);
		assertFalse(t.exact());
		assertEquals(0.0, t.progress(), 1e-9);
	}

	@Test
	public void resetForgetsThePhase()
	{
		PoisonTimer t = new PoisonTimer();
		t.tick(6);
		t.observedPoisonHit();
		t.tick(6);
		assertTrue(t.exact());
		t.reset();
		assertFalse(t.active());
		assertFalse(t.exact());
		assertEquals(0.0, t.progress(), 1e-9);
		t.tick(6);
		assertEquals("a fresh estimate", 1 / 30.0, t.progress(), 1e-9);
		assertFalse(t.exact());
	}
}
