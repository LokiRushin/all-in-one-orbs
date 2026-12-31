/*
 * Drain effect values adapted from Prayer Drain Timer's PrayerType.java
 * (Copyright (c) 2018, Raqes <j.raqes@gmail.com>; repository LICENSE: Copyright (c) 2026, JarateKing).
 * Both are published under the BSD 2-Clause License; the licence text is reproduced in this
 * project's LICENSE file and the notices above are retained here.
 */
package com.superorbs.timer;

import java.util.*;
import net.runelite.api.Prayer;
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
		// Zeal is not in Prayer Drain Timer's table; 24 as in core RuneLite's PrayerType (Copyright (c) 2018, Raqes)
		put(1, THICK_SKIN, BURST_OF_STRENGTH, CLARITY_OF_THOUGHT, SHARP_EYE, MYSTIC_WILL, RAPID_RESTORE,
			RP_RUINOUS_GRACE);
		put(2, RAPID_HEAL, PROTECT_ITEM, PRESERVE, RP_BERSERKER);
		put(3, RETRIBUTION, RP_WRATH);
		put(4, RP_REJUVENATION);
		put(6, ROCK_SKIN, SUPERHUMAN_STRENGTH, IMPROVED_REFLEXES, HAWK_EYE, MYSTIC_LORE, REDEMPTION);
		put(9, RP_VINDICATION);
		put(12, STEEL_SKIN, ULTIMATE_STRENGTH, INCREDIBLE_REFLEXES, PROTECT_FROM_MAGIC, PROTECT_FROM_MISSILES,
			PROTECT_FROM_MELEE, EAGLE_EYE, MYSTIC_MIGHT, CHIVALRY, DEADEYE, MYSTIC_VIGOUR, RP_METABOLISE, RP_REBUKE);
		put(14, RP_DAMPEN_MAGIC, RP_DAMPEN_RANGED, RP_DAMPEN_MELEE, RP_FUMUS_VOW, RP_UMBRA_VOW, RP_CRUORS_VOW,
			RP_GLACIES_VOW);
		put(18, SMITE, RP_ANCIENT_STRENGTH, RP_ANCIENT_SIGHT, RP_ANCIENT_WILL, RP_PROTECT_ITEM, RP_PURGE);
		put(22, RP_TRINITAS);
		put(24, PIETY, ZEAL, RIGOUR, AUGURY);
		put(28, RP_DECIMATE, RP_ANNIHILATE, RP_VAPORISE, RP_INTENSIFY);
	}

	private static void put(int effect, Prayer... prayers)
	{
		for (Prayer p : prayers)
			EFFECT.put(p, effect);
	}

	private PrayerDrainTable()
	{
	}

	/** Drain effect of one prayer, 0 when unknown. */
	public static int drainEffect(Prayer p)
	{
		return EFFECT.getOrDefault(p, 0);
	}

	/** Total drain effect of the currently active prayers. */
	public static int sum(Collection<Prayer> active)
	{
		int total = 0;
		for (Prayer p : active)
			total += drainEffect(p);
		return total;
	}
}
