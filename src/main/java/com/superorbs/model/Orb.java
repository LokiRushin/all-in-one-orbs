package com.superorbs.model;

import java.util.List;

public enum Orb
{
	HP,
	PRAYER,
	RUN,
	SPEC,
	COMPASS,
	WORLD_MAP,
	XP_ORB;
	public static final List<Orb> STATUS_ORBS = List.of(HP, PRAYER, RUN, SPEC);
	public static final List<Orb> MAP_CONTROLS = List.of(COMPASS, WORLD_MAP, XP_ORB);
	public boolean isMapControl()
	{
		return this == COMPASS || this == WORLD_MAP || this == XP_ORB;
	}
}
