package com.superorbs.model;

/** When a status orb or bar with nothing to tell is not drawn. */
public enum HideIdle
{
	NEVER("Never"),
	FULL("When full"),
	OUT_OF_COMBAT("Out of combat"),
	FULL_OUT_OF_COMBAT("Full, out of combat");

	private final String label;

	HideIdle(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
