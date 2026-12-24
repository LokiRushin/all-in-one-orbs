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
		EFFECT.put(THICK_SKIN, 1);
		EFFECT.put(BURST_OF_STRENGTH, 1);
		EFFECT.put(CLARITY_OF_THOUGHT, 1);
		EFFECT.put(SHARP_EYE, 1);
		EFFECT.put(MYSTIC_WILL, 1);
		EFFECT.put(ROCK_SKIN, 6);
		EFFECT.put(SUPERHUMAN_STRENGTH, 6);
		EFFECT.put(IMPROVED_REFLEXES, 6);
		EFFECT.put(RAPID_RESTORE, 1);
		EFFECT.put(RAPID_HEAL, 2);
		EFFECT.put(PROTECT_ITEM, 2);
		EFFECT.put(HAWK_EYE, 6);
		EFFECT.put(MYSTIC_LORE, 6);
		EFFECT.put(STEEL_SKIN, 12);
		EFFECT.put(ULTIMATE_STRENGTH, 12);
		EFFECT.put(INCREDIBLE_REFLEXES, 12);
		EFFECT.put(PROTECT_FROM_MAGIC, 12);
		EFFECT.put(PROTECT_FROM_MISSILES, 12);
		EFFECT.put(PROTECT_FROM_MELEE, 12);
		EFFECT.put(EAGLE_EYE, 12);
		EFFECT.put(MYSTIC_MIGHT, 12);
		EFFECT.put(RETRIBUTION, 3);
		EFFECT.put(REDEMPTION, 6);
		EFFECT.put(SMITE, 18);
		EFFECT.put(PRESERVE, 2);
		EFFECT.put(CHIVALRY, 12);
		EFFECT.put(DEADEYE, 12);
		EFFECT.put(MYSTIC_VIGOUR, 12);
		EFFECT.put(PIETY, 24);
		// Zeal is not in Prayer Drain Timer's table; 24 as in core RuneLite's PrayerType (Copyright (c) 2018, Raqes)
		EFFECT.put(ZEAL, 24);
		EFFECT.put(RIGOUR, 24);
		EFFECT.put(AUGURY, 24);
		EFFECT.put(RP_REJUVENATION, 4);
		EFFECT.put(RP_ANCIENT_STRENGTH, 18);
		EFFECT.put(RP_ANCIENT_SIGHT, 18);
		EFFECT.put(RP_ANCIENT_WILL, 18);
		EFFECT.put(RP_PROTECT_ITEM, 18);
		EFFECT.put(RP_RUINOUS_GRACE, 1);
		EFFECT.put(RP_DAMPEN_MAGIC, 14);
		EFFECT.put(RP_DAMPEN_RANGED, 14);
		EFFECT.put(RP_DAMPEN_MELEE, 14);
		EFFECT.put(RP_TRINITAS, 22);
		EFFECT.put(RP_BERSERKER, 2);
		EFFECT.put(RP_PURGE, 18);
		EFFECT.put(RP_METABOLISE, 12);
		EFFECT.put(RP_REBUKE, 12);
		EFFECT.put(RP_VINDICATION, 9);
		EFFECT.put(RP_DECIMATE, 28);
		EFFECT.put(RP_ANNIHILATE, 28);
		EFFECT.put(RP_VAPORISE, 28);
		EFFECT.put(RP_FUMUS_VOW, 14);
		EFFECT.put(RP_UMBRA_VOW, 14);
		EFFECT.put(RP_CRUORS_VOW, 14);
		EFFECT.put(RP_GLACIES_VOW, 14);
		EFFECT.put(RP_WRATH, 3);
		EFFECT.put(RP_INTENSIFY, 28);
	}

	private PrayerDrainTable()
	{
	}

	/** Drain effect of one prayer, 0 when unknown. */
	public static int drainEffect(Prayer p)
	{
		var v = EFFECT.get(p);
		return v == null ? 0 : v;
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
