package com.superorbs.model;

/** Which way a bar points in the Bars look. */
public enum BarDirection
{
	DEFAULT("Default"),
	STANDING("Standing"),
	LYING("Lying");

	private final String label;

	BarDirection(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
