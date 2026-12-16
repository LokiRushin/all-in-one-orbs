package com.superorbs.model;

/**
 * Poison, venom or disease state shown on the HP orb.
 */
public enum HpCondition
{
	NONE, POISON, VENOM, DISEASE;

	/**
	 * Poison varp 1..999999 is poison, 1000000 and up is venom, 0 or below is not poisoned
	 * (negative means immunity). Disease counts only when not poisoned or venomed.
	 */
	public static HpCondition from(int poisonVarp, int diseaseVarp)
	{
		if (poisonVarp >= 1000000)
		{
			return VENOM;
		}
		if (poisonVarp > 0)
		{
			return POISON;
		}
		return diseaseVarp > 0 ? DISEASE : NONE;
	}
}
