package com.superorbs.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class StatusTest
{
	@Test
	public void conditionFromVarps()
	{
		assertEquals(HpCondition.POISON, HpCondition.from(1, 0));
		assertEquals(HpCondition.POISON, HpCondition.from(999999, 0));
		assertEquals(HpCondition.VENOM, HpCondition.from(1000000, 0));
		assertEquals(HpCondition.NONE, HpCondition.from(-10, 0));
		assertEquals(HpCondition.DISEASE, HpCondition.from(0, 5));
		assertEquals(HpCondition.NONE, HpCondition.from(0, 0));
	}

	@Test
	public void hpLanePriority()
	{
		assertEquals(Lane.POISON_HIT, OuterLane.hp(true));
		assertEquals(Lane.NONE, OuterLane.hp(false));
	}

	@Test
	public void prayerLane()
	{
		assertEquals(Lane.REGEN_POTION, OuterLane.prayer(true));
		assertEquals(Lane.NONE, OuterLane.prayer(false));
	}
}
