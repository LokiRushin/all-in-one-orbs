package com.superorbs.nativeorbs;

import com.superorbs.model.Orb;
import net.runelite.api.gameval.InterfaceID.*;

/**
 * Widget ids of the game's four status orbs, in the order of {@link Orb}: the box (circle and number tab) and its button
 * (the circle, the click target). The normal minimap is group 160, the minimised one group 895.
 */
public final class OrbWidgets
{
	private static final int[][] NORMAL = {{Orbs.ORB_HEALTH, Orbs.HEALTHBUTTON}, {Orbs.ORB_PRAYER, Orbs.PRAYERBUTTON},
		{Orbs.ORB_RUNENERGY, Orbs.RUNBUTTON}, {Orbs.ORB_SPECENERGY, Orbs.SPECBUTTON}};
	private static final int[][] MINIMISED = {{OrbsNomap.ORB_HEALTH, OrbsNomap.HEALTHBUTTON}, {OrbsNomap.ORB_PRAYER, OrbsNomap.PRAYERBUTTON},
		{OrbsNomap.ORB_RUNENERGY, OrbsNomap.RUNBUTTON}, {OrbsNomap.ORB_SPECENERGY, OrbsNomap.SPECBUTTON}};
	private static final int[][] TEXT = {{Orbs.HEALTH_TEXT, OrbsNomap.HEALTH_TEXT}, {Orbs.PRAYER_TEXT, OrbsNomap.PRAYER_TEXT},
		{Orbs.RUNENERGY_TEXT, OrbsNomap.RUNENERGY_TEXT}, {Orbs.SPECENERGY_TEXT, OrbsNomap.SPECENERGY_TEXT}};

	private OrbWidgets()
	{
	}

	/** {box, button} beside the normal minimap. */
	public static int[] normal(Orb o)
	{
		return NORMAL[o.ordinal()];
	}

	/** {box, button} beside the minimised minimap. */
	public static int[] minimised(Orb o)
	{
		return MINIMISED[o.ordinal()];
	}

	/** The game's own number of this orb, beside the normal and the minimised minimap. */
	static int[] text(Orb o)
	{
		return TEXT[o.ordinal()];
	}

	/** True when {@code widgetId} (a menu entry's param1) is this orb's click button. */
	public static boolean isButton(Orb o, int widgetId)
	{
		return widgetId == normal(o)[1] || widgetId == minimised(o)[1];
	}
}
