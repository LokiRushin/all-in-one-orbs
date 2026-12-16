package com.superorbs.nativeorbs;

import net.runelite.api.ScriptID;

/**
 * Script ids that touch the minimap cluster. Checked against Interface Layout (OrbConstants.Script) and RuneLite's
 * ScriptID: 907 TOPLEVEL_REDRAW, 920 TOPLEVEL_RESIZE_CUSTOMISE, 447 ORBS_UPDATE_RUNENERGY, 3306 WIKI_ICON_UPDATE are
 * RuneLite constants; the rest come from Interface Layout.
 */
public final class OrbScripts
{
	private OrbScripts()
	{
	}

	/** Scripts that lay the interface out: our changes are taken back before them and redone after them. */
	public static boolean isLayout(int id)
	{
		return id == ScriptID.TOPLEVEL_REDRAW || id == 903 /* TOPLEVEL_SUBCHANGE */ || id == 908 /* PROC_TOPLEVEL_SUBCHANGE */
			|| id == 919 /* TOPLEVEL_SIDE_CUSTOMIZE */ || id == ScriptID.TOPLEVEL_RESIZE_CUSTOMISE
			|| id == 2396 /* ORBS_UPDATE_STORE */ || id == 2480 /* ORBS_UPDATE_ACTIVITY */ || id == 1700 /* WORLD_MAP_UPDATE */
			|| id == 3304 /* WIKI_ICON_INIT */ || id == ScriptID.WIKI_ICON_UPDATE || id == 914 /* TOPLEVEL_SIDEBUTTON_OP */;
	}

	/** Scripts that rewrite the orbs' own widgets (health, run energy, spec energy): redo ours right after. */
	public static boolean isOrbUpdate(int id)
	{
		return id == 446 /* ORBS_UPDATE_HEALTH */ || id == ScriptID.ORBS_UPDATE_RUNENERGY || id == 2069 /* ORBS_UPDATE_SPECENERGY */;
	}
}
