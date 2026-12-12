package com.superorbs.data;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbState;
import java.awt.Color;
import java.util.function.Function;
import java.util.function.Predicate;

/** The independent ring and inner colour settings for each orb. */
public enum OrbColours
{
	HP("customHpRingColour", SuperOrbsConfig::customHpRingColour, "ringColourHp", SuperOrbsConfig::ringColourHp,
		"customHpInnerColour", SuperOrbsConfig::customHpInnerColour, "innerColourHp", SuperOrbsConfig::innerColourHp),
	PRAYER("customPrayerRingColour", SuperOrbsConfig::customPrayerRingColour, "ringColourPrayer", SuperOrbsConfig::ringColourPrayer,
		"customPrayerInnerColour", SuperOrbsConfig::customPrayerInnerColour, "innerColourPrayer", SuperOrbsConfig::innerColourPrayer),
	RUN("customRunRingColour", SuperOrbsConfig::customRunRingColour, "ringColourRun", SuperOrbsConfig::ringColourRun,
		"customRunInnerColour", SuperOrbsConfig::customRunInnerColour, "innerColourRun", SuperOrbsConfig::innerColourRun),
	SPEC("customSpecRingColour", SuperOrbsConfig::customSpecRingColour, "ringColourSpec", SuperOrbsConfig::ringColourSpec,
		"customSpecInnerColour", SuperOrbsConfig::customSpecInnerColour, "innerColourSpec", SuperOrbsConfig::innerColourSpec),
	COMPASS("customCompassRingColour", SuperOrbsConfig::customCompassRingColour, "ringColourCompass", SuperOrbsConfig::ringColourCompass,
		"customCompassInnerColour", SuperOrbsConfig::customCompassInnerColour, "innerColourCompass", SuperOrbsConfig::innerColourCompass),
	WORLD_MAP("customWorldMapRingColour", SuperOrbsConfig::customWorldMapRingColour, "ringColourWorldMap", SuperOrbsConfig::ringColourWorldMap,
		"customWorldMapInnerColour", SuperOrbsConfig::customWorldMapInnerColour, "innerColourWorldMap", SuperOrbsConfig::innerColourWorldMap),
	XP_ORB("customXpOrbRingColour", SuperOrbsConfig::customXpOrbRingColour, "ringColourXpOrb", SuperOrbsConfig::ringColourXpOrb,
		"customXpOrbInnerColour", SuperOrbsConfig::customXpOrbInnerColour, "innerColourXpOrb", SuperOrbsConfig::innerColourXpOrb);

	public final String ringToggleKey, ringColourKey, innerToggleKey, innerColourKey;
	public final Predicate<SuperOrbsConfig> ringEnabled, innerEnabled;
	public final Function<SuperOrbsConfig, Color> ringColour, innerColour;

	OrbColours(String ringToggleKey, Predicate<SuperOrbsConfig> ringEnabled, String ringColourKey,
		Function<SuperOrbsConfig, Color> ringColour, String innerToggleKey, Predicate<SuperOrbsConfig> innerEnabled,
		String innerColourKey, Function<SuperOrbsConfig, Color> innerColour)
	{
		this.ringToggleKey = ringToggleKey;
		this.ringEnabled = ringEnabled;
		this.ringColourKey = ringColourKey;
		this.ringColour = ringColour;
		this.innerToggleKey = innerToggleKey;
		this.innerEnabled = innerEnabled;
		this.innerColourKey = innerColourKey;
		this.innerColour = innerColour;
	}

	private static final java.util.Map<Orb, OrbColours> BY_ORB = new java.util.EnumMap<>(Orb.class);

	static
	{
		for (OrbColours colours : values())
		{
			BY_ORB.put(Orb.valueOf(colours.name()), colours);
		}
	}

	public static OrbState.Builder apply(SuperOrbsConfig config, Orb orb, OrbState.Builder state, Color status)
	{
		OrbColours colours = BY_ORB.get(orb);
		boolean useRing = colours.ringEnabled.test(config);
		boolean useInner = colours.innerEnabled.test(config);
		boolean always = (useRing || useInner) && config.alwaysUseMyColours();
		if (useRing)
		{
			Color ring = colours.ringColour.apply(config);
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
			Color inner = colours.innerColour.apply(config);
			if (inner != null)
			{
				state.customDiscColour(opaque(inner)).textOutline(true);
			}
		}
		return state;
	}

	private static Color opaque(Color colour)
	{
		return colour.getAlpha() == 255 ? colour : new Color(colour.getRGB());
	}
}
