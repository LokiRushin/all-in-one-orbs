package com.superorbs.model;

/** The side of the inventory a bar keeps to. */
public enum InventorySide
{
	OFF, LEFT, RIGHT, ABOVE;

	@Override
	public String toString()
	{
		return name().charAt(0) + name().substring(1).toLowerCase(java.util.Locale.ROOT);
	}
}
