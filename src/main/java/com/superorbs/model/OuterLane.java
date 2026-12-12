package com.superorbs.model;

/**
 * Picks the outer lane for each orb. Callers pass "feature switched on AND condition true".
 */
public final class OuterLane
{
	private OuterLane()
	{
	}

	/** Show the poison countdown when its timing is known. */
	public static Lane hp(boolean poisonHit)
	{
		if (poisonHit)
		{
			return Lane.POISON_HIT;
		}
		return Lane.NONE;
	}

	/** The prayer drain and the stamina time are the rings themselves now; only the regeneration potion is a band. */
	public static Lane prayer(boolean regenPotion)
	{
		return regenPotion ? Lane.REGEN_POTION : Lane.NONE;
	}
}
