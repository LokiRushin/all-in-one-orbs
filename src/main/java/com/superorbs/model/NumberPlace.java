package com.superorbs.model;

/** "Number place": in the orb or bar, or beside it. A place without room falls back to inside, nothing is moved. */
public enum NumberPlace
{
	INSIDE("Inside"), ABOVE("Above"), BELOW("Below"), LEFT("Left"), RIGHT("Right");

	private final String label;

	NumberPlace(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
