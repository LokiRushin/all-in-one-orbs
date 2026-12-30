package com.superorbs.data;

import com.superorbs.model.Orb;
import java.util.Arrays;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.plugins.itemstats.*;
import net.runelite.client.plugins.itemstats.stats.Stats;
import static net.runelite.api.gameval.ItemID.*;

/**
 * "Restore preview": what the item under the pointer in the inventory would give back now. The numbers are RuneLite's own
 * food and potion table ({@link ItemStatChanges}), which answers whether or not its Item Stats plugin is on. Read once per
 * item and game tick, and only while something is hovered. Client thread only.
 */
public final class RestorePreview
{
	/** Wiki "Surge potion": 25 % special attack energy a dose; RuneLite's table has no special attack energy. */
	private static final int SURGE = 25;
	private final Client client;
	private final Supplier<ItemStatChanges> table;
	private final int[] gains = new int[Orb.values().length];
	private int noted, item, readItem, readTick;

	public RestorePreview(Client client, Supplier<ItemStatChanges> table)
	{
		this.client = client;
		this.table = table;
	}

	/** The inventory item under the pointer, from the menu being built for it. */
	public void hover(int itemId)
	{
		noted = itemId;
	}

	/** The client ticks after it built that menu: what was noted holds until the next tick. An open menu keeps the last one. */
	public void clientTick(boolean menuOpen)
	{
		if (!menuOpen)
			item = noted;
		noted = 0;
	}

	/** Points (run and special attack: percent) the hovered item would give this orb now; 0 or less: nothing to show. */
	public int gain(Orb orb)
	{
		if (item <= 0)
			return 0;
		int tick = client.getTickCount();
		if (item != readItem || tick != readTick)
		{
			readItem = item;
			readTick = tick;
			Arrays.fill(gains, 0);
			read();
		}
		return gains[orb.ordinal()];
	}

	private void read()
	{
		// refused for five minutes after a dose: the varbit is the time left
		if ((item == _1DOSESURGE || item == _2DOSESURGE || item == _3DOSESURGE || item == _4DOSESURGE) && client.getVarbitValue(VarbitID.SURGE_POTION_TIMER) == 0)
			gains[Orb.SPEC.ordinal()] = SURGE;
		var effect = table.get().get(item);
		if (effect == null)
			return;
		var changes = effect.calculate(client).getStatChanges();
		for (Orb orb : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN})
		{
			var stat = orb == Orb.HP ? Stats.HITPOINTS : orb == Orb.PRAYER ? Stats.PRAYER : Stats.RUN_ENERGY;
			int gain = 0;
			int room = stat.getMaximum(client) - stat.getValue(client);
			for (StatChange c : changes)
			{
				// a second gain of the same stat comes later (hunter meat, silk dressing)
				if (c.getStat() != stat || gain > 0 && c.getRelative() > 0)
					continue;
				// a random amount: what it gives at least
				gain += c instanceof RangeStatChange ? ((RangeStatChange) c).getMinRelative() : c.getRelative();
				if (c.getAbsolute() > stat.getMaximum(client))
					room = Integer.MAX_VALUE; // this one may go over the maximum
			}
			gains[orb.ordinal()] = Math.min(gain, room);
		}
	}
}
