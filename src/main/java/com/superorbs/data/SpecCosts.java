package com.superorbs.data;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.gameval.ItemID;

/**
 * Which weapons have a special attack and what it costs, from the game's own data: enum 906 maps every item with a
 * special to its cost in tenths of a percent, the unit of the special attack energy varp (dragon dagger 250, granite
 * maul 600). Values below 50 are not energy: they mark specials that use the weapon's own resource (Soulreaper axe 1,
 * Lithic sceptre 5, Weapon of Sol 7, Rondache 10); 0 marks a shield whose special costs nothing (Dragonfire shield).
 * Reading the value this way follows Compact Orbs' spec tracker (BSD-2, copyright (c) 2025 cue, `getIntValue(id)`);
 * Click Minimap Orbs (BSD-2, copyright (c) 2023 Macweese) uses the same enum. No code is copied.
 *
 * One instance per {@link VitalsCollector}; values are cached per item id. Client thread only.
 */
public final class SpecCosts
{
	/** The game's spec item map: item id to cost in tenths of a percent, -1 when the item has no special. */
	public static final int SPEC_ITEMS_ENUM = 906;
	/** Lowest enum value that is an energy cost (5 %); smaller positive values are other resources. */
	static final int MIN_ENERGY_VALUE = 50;

	private final Map<Integer, Integer> values = new HashMap<>();

	/**
	 * The raw enum 906 value for this item, -1 when it is not listed, unarmed, or the enum is not loaded yet (then
	 * nothing is cached and the next call asks again).
	 */
	public int value(Client client, int itemId)
	{
		if (itemId <= 0)
		{
			return -1;
		}
		Integer cached = values.get(itemId);
		if (cached != null)
		{
			return cached;
		}
		EnumComposition e = client.getEnum(SPEC_ITEMS_ENUM);
		if (e == null)
		{
			return -1;
		}
		int v = e.getIntValue(itemId);
		values.put(itemId, v);
		return v;
	}

	/** M5: false while this weapon's enum 906 value has not been read (the enum was not loaded yet). */
	public boolean known(int itemId)
	{
		return itemId <= 0 || values.containsKey(itemId);
	}

	/** Has a special attack: any positive value (as Compact Orbs). */
	public static boolean hasSpecial(int value)
	{
		return value > 0;
	}

	/** Energy cost in whole percent for the cost notch; empty when the special does not use energy or is unknown. */
	public static OptionalInt cost(int value)
	{
		return value >= MIN_ENERGY_VALUE ? OptionalInt.of((value + 9) / 10) : OptionalInt.empty();
	}

	/** Soulreaper axe, plain or ornamented: its Behead uses soul stacks, not energy. */
	public static boolean isSoulreaper(int itemId)
	{
		return itemId == ItemID.SOULREAPER || itemId == ItemID.SOULREAPER_AXE_ORN;
	}

	/** The Rondache shield: its Shield Slam uses charges, not energy. */
	public static boolean isRondache(int itemId)
	{
		return itemId == ItemID.RONDACHE;
	}
}
