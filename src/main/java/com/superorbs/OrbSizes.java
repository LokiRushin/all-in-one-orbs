package com.superorbs;

import com.superorbs.model.Orb;

/**
 * Each orb's own size (owner request 2026-12-08): a percentage of "UI scale" for orbs moved separately. While the orbs
 * move as a group every orb uses UI scale alone, so the group's spacing stays one size.
 */
public final class OrbSizes
{
	private OrbSizes()
	{
	}

	/** The scale percent this orb is drawn at, always within the painter's 60 to 200% range. */
	public static int percent(SuperOrbsConfig config, Orb orb)
	{
		int ui = config.scalePercent();
		if (config.groupOrbs() || orb == null)
		{
			return ui;
		}
		int raw = own(config, orb);
		int size = raw <= 0 ? 100 : Math.max(50, Math.min(200, raw)); // 0 = never set: same as the others
		return Math.max(60, Math.min(200, (int) Math.round(ui * size / 100.0)));
	}

	static int own(SuperOrbsConfig config, Orb orb)
	{
		switch (orb)
		{
			case HP:
				return config.size_HP();
			case PRAYER:
				return config.size_PRAYER();
			case RUN:
				return config.size_RUN();
			case SPEC:
				return config.size_SPEC();
			case COMPASS:
				return config.size_COMPASS();
			case WORLD_MAP:
				return config.size_WORLD_MAP();
			case XP_ORB:
				return config.size_XP_ORB();
			default:
				return 100;
		}
	}
}
