package com.superorbs.model;

public enum OverheadStyle
{
	GAME("Game"), CLEAN("Clean");

	private final String label;

	OverheadStyle(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
