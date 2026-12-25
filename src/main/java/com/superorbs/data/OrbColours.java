package com.superorbs.data;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbState;
import java.awt.Color;
import java.util.function.*;

/** The independent ring and inner colour settings for each orb. */
public enum OrbColours
{
	HP(SuperOrbsConfig::customHpRingColour, SuperOrbsConfig::ringColourHp, SuperOrbsConfig::customHpInnerColour, SuperOrbsConfig::innerColourHp),
	PRAYER(SuperOrbsConfig::customPrayerRingColour, SuperOrbsConfig::ringColourPrayer, SuperOrbsConfig::customPrayerInnerColour, SuperOrbsConfig::innerColourPrayer),
	RUN(SuperOrbsConfig::customRunRingColour, SuperOrbsConfig::ringColourRun, SuperOrbsConfig::customRunInnerColour, SuperOrbsConfig::innerColourRun),
	SPEC(SuperOrbsConfig::customSpecRingColour, SuperOrbsConfig::ringColourSpec, SuperOrbsConfig::customSpecInnerColour, SuperOrbsConfig::innerColourSpec),
	COMPASS(SuperOrbsConfig::customCompassRingColour, SuperOrbsConfig::ringColourCompass, SuperOrbsConfig::customCompassInnerColour, SuperOrbsConfig::innerColourCompass);
	public final String ringToggleKey, ringColourKey, innerToggleKey, innerColourKey;
	public final Predicate<SuperOrbsConfig> ringEnabled, innerEnabled;
	public final Function<SuperOrbsConfig, Color> ringColour, innerColour;

	OrbColours(Predicate<SuperOrbsConfig> ringEnabled, Function<SuperOrbsConfig, Color> ringColour,
		Predicate<SuperOrbsConfig> innerEnabled, Function<SuperOrbsConfig, Color> innerColour)
	{
		// the settings are named after the orb: customHpRingColour, ringColourHp, customHpInnerColour, innerColourHp
		String orb = name().charAt(0) + name().substring(1).toLowerCase(java.util.Locale.ROOT);
		ringToggleKey = "custom" + orb + "RingColour";
		ringColourKey = "ringColour" + orb;
		innerToggleKey = "custom" + orb + "InnerColour";
		innerColourKey = "innerColour" + orb;
		this.ringEnabled = ringEnabled;
		this.ringColour = ringColour;
		this.innerEnabled = innerEnabled;
		this.innerColour = innerColour;
	}

	private static final java.util.Map<Orb, OrbColours> BY_ORB = new java.util.EnumMap<>(Orb.class);

	static
	{
		for (OrbColours colours : values())
			BY_ORB.put(Orb.valueOf(colours.name()), colours);
	}

	public static OrbState.Builder apply(SuperOrbsConfig config, Orb orb, OrbState.Builder state, Color status)
	{
		var colours = BY_ORB.get(orb);
		boolean useRing = colours.ringEnabled.test(config);
		boolean useInner = colours.innerEnabled.test(config);
		boolean always = (useRing || useInner) && config.alwaysUseMyColours();
		if (useRing)
		{
			var ring = colours.ringColour.apply(config);
			if (ring != null)
			{
				if (status == null || always)
				{
					state.customRingColour(opaque(ring));
				}
				else
				{
					// by design (CustomColoursGameToScreenTest): a warning or poison colour takes priority over the
					// player's ring until "Always use my colours" is on
					state.ringColour(status);
				}
			}
		}
		if (useInner && (status == null || always))
		{
			var inner = colours.innerColour.apply(config);
			if (inner != null)
				state.customDiscColour(opaque(inner)).textOutline(true);
		}
		return state;
	}

	private static Color opaque(Color colour)
	{
		return colour.getAlpha() == 255 ? colour : new Color(colour.getRGB());
	}
}
