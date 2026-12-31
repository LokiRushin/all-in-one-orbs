package com.superorbs.model;

/** Bars round the inventory in one pick. */
public enum QuickBars
{
	OFF, AROUND_THE_INVENTORY, BOTH_SIDES;

	/** The settings behind a pick; none for Off. */
	public static String settings(String pick)
	{
		return pick == null || pick.equals("OFF") ? "" : "groupOrbs=false,look=BARS,gap=0,barsShareSide=true,barBeside_HP=LEFT,barBeside_RUN=ABOVE,barBeside_SPEC=ABOVE,barBeside_PRAYER="
			+ (pick.equals("BOTH_SIDES") ? "RIGHT" : "LEFT");
	}
}
