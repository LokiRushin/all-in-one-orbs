/*
 * Drain effect values adapted from Prayer Drain Timer's PrayerType.java
 * (Copyright (c) 2018, Raqes <j.raqes@gmail.com>; repository LICENSE: Copyright (c) 2026, JarateKing).
 * Both are published under the BSD 2-Clause License; the licence text is reproduced in this
 * project's LICENSE file and the notices above are retained here.
 */
package com.superorbs.timer;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import net.runelite.api.Prayer;
import java.util.*;
import static net.runelite.api.Prayer.*;

/**
 * Prayer drain effect per prayer (the value added to the drain counter every tick the prayer is
 * active). The game never has two prayers of one exclusive group active together, so the effect
 * of a set of active prayers is just the sum of their effects.
 */
public final class PrayerDrainTable
{
	private static final Map<Prayer, Integer> EFFECT = new EnumMap<>(Prayer.class);

	static
	{
		EFFECT.put(Prayer.THICK_SKIN, 1);
		EFFECT.put(Prayer.BURST_OF_STRENGTH, 1);
		EFFECT.put(Prayer.CLARITY_OF_THOUGHT, 1);
		EFFECT.put(Prayer.SHARP_EYE, 1);
		EFFECT.put(Prayer.MYSTIC_WILL, 1);
		EFFECT.put(Prayer.ROCK_SKIN, 6);
		EFFECT.put(Prayer.SUPERHUMAN_STRENGTH, 6);
		EFFECT.put(Prayer.IMPROVED_REFLEXES, 6);
		EFFECT.put(Prayer.RAPID_RESTORE, 1);
		EFFECT.put(Prayer.RAPID_HEAL, 2);
		EFFECT.put(Prayer.PROTECT_ITEM, 2);
		EFFECT.put(Prayer.HAWK_EYE, 6);
		EFFECT.put(Prayer.MYSTIC_LORE, 6);
		EFFECT.put(Prayer.STEEL_SKIN, 12);
		EFFECT.put(Prayer.ULTIMATE_STRENGTH, 12);
		EFFECT.put(Prayer.INCREDIBLE_REFLEXES, 12);
		EFFECT.put(Prayer.PROTECT_FROM_MAGIC, 12);
		EFFECT.put(Prayer.PROTECT_FROM_MISSILES, 12);
		EFFECT.put(Prayer.PROTECT_FROM_MELEE, 12);
		EFFECT.put(Prayer.EAGLE_EYE, 12);
		EFFECT.put(Prayer.MYSTIC_MIGHT, 12);
		EFFECT.put(Prayer.RETRIBUTION, 3);
		EFFECT.put(Prayer.REDEMPTION, 6);
		EFFECT.put(Prayer.SMITE, 18);
		EFFECT.put(Prayer.PRESERVE, 2);
		EFFECT.put(Prayer.CHIVALRY, 24);
		EFFECT.put(Prayer.DEADEYE, 12);
		EFFECT.put(Prayer.MYSTIC_VIGOUR, 12);
		EFFECT.put(Prayer.PIETY, 24);
		// Zeal is not in Prayer Drain Timer's table; 24 as in core RuneLite's PrayerType (Copyright (c) 2018, Raqes)
		EFFECT.put(Prayer.ZEAL, 24);
		EFFECT.put(Prayer.RIGOUR, 24);
		EFFECT.put(Prayer.AUGURY, 24);
		EFFECT.put(Prayer.RP_REJUVENATION, 4);
		EFFECT.put(Prayer.RP_ANCIENT_STRENGTH, 18);
		EFFECT.put(Prayer.RP_ANCIENT_SIGHT, 18);
		EFFECT.put(Prayer.RP_ANCIENT_WILL, 18);
		EFFECT.put(Prayer.RP_PROTECT_ITEM, 18);
		EFFECT.put(Prayer.RP_RUINOUS_GRACE, 1);
		EFFECT.put(Prayer.RP_DAMPEN_MAGIC, 14);
		EFFECT.put(Prayer.RP_DAMPEN_RANGED, 14);
		EFFECT.put(Prayer.RP_DAMPEN_MELEE, 14);
		EFFECT.put(Prayer.RP_TRINITAS, 22);
		EFFECT.put(Prayer.RP_BERSERKER, 2);
		EFFECT.put(Prayer.RP_PURGE, 18);
		EFFECT.put(Prayer.RP_METABOLISE, 12);
		EFFECT.put(Prayer.RP_REBUKE, 12);
		EFFECT.put(Prayer.RP_VINDICATION, 9);
		EFFECT.put(Prayer.RP_DECIMATE, 28);
		EFFECT.put(Prayer.RP_ANNIHILATE, 28);
		EFFECT.put(Prayer.RP_VAPORISE, 28);
		EFFECT.put(Prayer.RP_FUMUS_VOW, 14);
		EFFECT.put(Prayer.RP_UMBRA_VOW, 14);
		EFFECT.put(Prayer.RP_CRUORS_VOW, 14);
		EFFECT.put(Prayer.RP_GLACIES_VOW, 14);
		EFFECT.put(Prayer.RP_WRATH, 3);
		EFFECT.put(Prayer.RP_INTENSIFY, 28);
	}

	private PrayerDrainTable()
	{
	}

	/** Drain effect of one prayer, 0 when unknown. */
	public static int drainEffect(Prayer p)
	{
		Integer v = EFFECT.get(p);
		return v == null ? 0 : v;
	}

	/** Total drain effect of the currently active prayers. */
	public static int sum(Collection<Prayer> active)
	{
		int total = 0;
		for (Prayer p : active)
		{
			total += drainEffect(p);
		}
		return total;
	}
}
