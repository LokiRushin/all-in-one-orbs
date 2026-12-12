package com.superorbs.model;

/** "Show orb icons" (owner, 2026-12-12): no icon, the game's icon in the middle, or at the top (a long bar: its left end). */
public enum IconPlace
{
	OFF("Off"), INSIDE("Inside"), INSIDE_TOP("Inside at the top");

	private final String label;

	IconPlace(String label)
	{
		this.label = label;
	}

	/** The saved value of the old tick box: true was "Inside", false (or anything else) "Off". */
	public static IconPlace fromOldTickBox(String saved)
	{
		return Boolean.parseBoolean(saved == null ? null : saved.trim()) ? INSIDE : OFF;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
