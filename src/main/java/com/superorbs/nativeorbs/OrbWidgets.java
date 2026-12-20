package com.superorbs.nativeorbs;

import com.superorbs.model.Orb;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.*;

/**
 * Widget ids of the game's own orbs: the orb box (orb circle + number tab, one layer) and its button (the circle,
 * the click target). Normal minimap = group 160 ({@code InterfaceID.Orbs}), minimised minimap = group 895
 * ({@code InterfaceID.OrbsNomap}).
 */
public final class OrbWidgets
{
	private OrbWidgets()
	{
	}

	/** {box, button} in the normal minimap group (160). */
	public static int[] normal(Orb o)
	{
		switch (o)
		{
			case HP:
				return new int[] {InterfaceID.Orbs.ORB_HEALTH, InterfaceID.Orbs.HEALTHBUTTON};
			case PRAYER:
				return new int[] {InterfaceID.Orbs.ORB_PRAYER, InterfaceID.Orbs.PRAYERBUTTON};
			case RUN:
				return new int[] {InterfaceID.Orbs.ORB_RUNENERGY, InterfaceID.Orbs.RUNBUTTON};
			default:
				return new int[] {InterfaceID.Orbs.ORB_SPECENERGY, InterfaceID.Orbs.SPECBUTTON};
		}
	}

	/** True when {@code widgetId} (a menu entry's param1) is this orb's click button in either minimap group. */
	public static boolean isButton(Orb o, int widgetId)
	{
		return widgetId == normal(o)[1] || widgetId == minimised(o)[1];
	}

	/** {box, button} in the minimised-minimap group (895). */
	public static int[] minimised(Orb o)
	{
		switch (o)
		{
			case HP:
				return new int[] {InterfaceID.OrbsNomap.ORB_HEALTH, InterfaceID.OrbsNomap.HEALTHBUTTON};
			case PRAYER:
				return new int[] {InterfaceID.OrbsNomap.ORB_PRAYER, InterfaceID.OrbsNomap.PRAYERBUTTON};
			case RUN:
				return new int[] {InterfaceID.OrbsNomap.ORB_RUNENERGY, InterfaceID.OrbsNomap.RUNBUTTON};
			default:
				return new int[] {InterfaceID.OrbsNomap.ORB_SPECENERGY, InterfaceID.OrbsNomap.SPECBUTTON};
		}
	}

	/** The game's own number text of this orb, in the normal and the minimised minimap group. */
	static int[] text(Orb o)
	{
		switch (o)
		{
			case HP:
				return new int[] {InterfaceID.Orbs.HEALTH_TEXT, InterfaceID.OrbsNomap.HEALTH_TEXT};
			case PRAYER:
				return new int[] {InterfaceID.Orbs.PRAYER_TEXT, InterfaceID.OrbsNomap.PRAYER_TEXT};
			case RUN:
				return new int[] {InterfaceID.Orbs.RUNENERGY_TEXT, InterfaceID.OrbsNomap.RUNENERGY_TEXT};
			default:
				return new int[] {InterfaceID.Orbs.SPECENERGY_TEXT, InterfaceID.OrbsNomap.SPECENERGY_TEXT};
		}
	}
}
