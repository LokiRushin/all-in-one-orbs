package com.superorbs.model;

public enum Orb
{
	HP, PRAYER, RUN, SPEC, COMPASS, WORLD_MAP, XP_ORB;

	public static final java.util.List<Orb> STATUS_ORBS = java.util.List.of(HP, PRAYER, RUN, SPEC);
	public static final java.util.List<Orb> MAP_CONTROLS = java.util.List.of(COMPASS, WORLD_MAP, XP_ORB);

	public boolean isMapControl()
	{
		return this == COMPASS || this == WORLD_MAP || this == XP_ORB;
	}
}
