package com.superorbs.prayer;

import java.util.Arrays;
import java.util.Objects;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import java.util.*;

/**
 * The places where the quick-prayers reminder applies: game map region ids, kept in the hidden "reminderRegions"
 * setting as a comma list ("12850,13106"). Added and removed with the prayer orb's right-click entry.
 *
 * <p>Region per place, the instance-aware region lookup ({@code WorldPoint.fromLocalInstance}) and the toggle entry
 * follow Prayer Reminder by 1Defence (BSD 2-Clause, copyright (c) 2026 1Defence); it stores JSON, this a plain list.
 * No code is copied.
 */
public final class ReminderRegions
{
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(ReminderRegions.class);
	/** Highest region id the game uses ((x >> 6) << 8 | y >> 6 with x, y below 16384). */
	private static final int MAX_REGION = 0xFFFF;

	private String parsedFrom = "";
	private int[] parsed = new int[0];

	/** True when the list in the setting holds this region (-1 = unknown: never). Parses only when the text changed. */
	public boolean contains(String setting, int region)
	{
		if (region < 0)
		{
			return false;
		}
		String s = setting == null ? "" : setting;
		if (!Objects.equals(s, parsedFrom))
		{
			parsed = parse(s);
			parsedFrom = s;
		}
		for (int id : parsed)
		{
			if (id == region)
			{
				return true;
			}
		}
		return false;
	}

	/** The ids in the setting, in order, each once; anything that is not a region id is skipped. */
	public static int[] parse(String setting)
	{
		if (setting == null || setting.isEmpty())
		{
			return new int[0];
		}
		String[] parts = setting.split(",");
		int[] out = new int[parts.length];
		int n = 0;
		for (String p : parts)
		{
			int id;
			try
			{
				id = Integer.parseInt(p.trim());
			}
			catch (NumberFormatException e)
			{
				continue;
			}
			boolean seen = false;
			for (int i = 0; i < n; i++)
			{
				seen |= out[i] == id;
			}
			if (id >= 0 && id <= MAX_REGION && !seen)
			{
				out[n++] = id;
			}
		}
		return Arrays.copyOf(out, n);
	}

	public static String format(int[] ids)
	{
		StringBuilder b = new StringBuilder();
		for (int id : ids)
		{
			if (b.length() > 0)
			{
				b.append(',');
			}
			b.append(id);
		}
		return b.toString();
	}

	/** The setting with this region added, or taken out when it was there. */
	public static String toggle(String setting, int region)
	{
		int[] ids = parse(setting);
		int[] out = new int[ids.length + 1];
		int n = 0;
		boolean had = false;
		for (int id : ids)
		{
			if (id == region)
			{
				had = true;
			}
			else
			{
				out[n++] = id;
			}
		}
		if (!had && region >= 0 && region <= MAX_REGION)
		{
			out[n++] = region;
		}
		return format(Arrays.copyOf(out, n));
	}

	/**
	 * The region the player stands in, the template region inside an instance (a boss room counts as the same place
	 * each visit); -1 while there is no player or location. Client thread.
	 */
	public static int currentRegion(Client client)
	{
		Player p = client.getLocalPlayer();
		if (p == null)
		{
			return -1;
		}
		WorldPoint wp = null;
		LocalPoint lp = p.getLocalLocation();
		if (lp != null)
		{
			try
			{
				wp = WorldPoint.fromLocalInstance(client, lp);
			}
			catch (RuntimeException e)
			{
				// no world view (a loading moment): the plain location below; said once, as inside an instance that is
				// the instance's own region and a saved boss room would not match (review M5)
				com.superorbs.Failsafe.report(LOG, "the instance region lookup", e);
				wp = null;
			}
		}
		if (wp == null)
		{
			wp = p.getWorldLocation();
		}
		return wp == null ? -1 : wp.getRegionID();
	}
}
