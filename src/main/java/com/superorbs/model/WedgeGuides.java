package com.superorbs.model;

/** When the compass draws the lines between its four click wedges (after Compass Quadrants' WedgeGuideMode). */
public enum WedgeGuides
{
	ALWAYS("Always"),
	ON_HOVER("On hover"),
	NEVER("Never");

	private final String label;

	WedgeGuides(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
