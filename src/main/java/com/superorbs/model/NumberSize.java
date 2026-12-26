package com.superorbs.model;

/** "Number size": the game font as it always was, or its next whole-pixel size where that fits. */
public enum NumberSize
{
	SMALL("Small"),
	NORMAL("Normal"), LARGE("Large");

	private final String label;

	NumberSize(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
