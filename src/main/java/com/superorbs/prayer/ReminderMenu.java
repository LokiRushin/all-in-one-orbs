package com.superorbs.prayer;

import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.OrbWidgets;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import java.util.function.*;
import net.runelite.api.*;

/**
 * The prayer orb's right-click entry "Remind me here" / "Stop reminding here" (spec section 6, Prayer Reminder row).
 * Added to the open menu for the prayer orb, below the game's actions. Its click only changes the region list.
 */
public final class ReminderMenu
{
	public static final String ADD = "Remind me here";
	public static final String REMOVE = "Stop reminding here";

	private final Client client;
	private final BooleanSupplier enabled;
	private final Supplier<String> regions;
	private final Consumer<String> save;
	private final ReminderRegions savedRegions = new ReminderRegions();

	public ReminderMenu(Client client, BooleanSupplier enabled, Supplier<String> regions, Consumer<String> save)
	{
		this.client = client;
		this.enabled = enabled;
		this.regions = regions;
		this.save = save;
	}

	/** Client thread, after the game has made its left-click decision. */
	public void onMenuOpened()
	{
		if (!enabled.getAsBoolean())
		{
			return;
		}
		Menu menu = client.getMenu();
		MenuEntry[] entries = menu.getMenuEntries();
		MenuEntry prayer = null;
		for (MenuEntry entry : entries)
		{
			String option = entry.getOption();
			if (ADD.equals(option) || REMOVE.equals(option))
			{
				return;
			}
			MenuAction action = entry.getType();
			if ((action == MenuAction.CC_OP || action == MenuAction.CC_OP_LOW_PRIORITY)
				&& OrbWidgets.isButton(Orb.PRAYER, entry.getParam1()))
			{
				prayer = entry;
			}
		}
		if (prayer == null)
		{
			return;
		}
		int region = ReminderRegions.currentRegion(client);
		if (region < 0)
		{
			return;
		}
		boolean saved = savedRegions.contains(regions.get(), region);
		menu.createMenuEntry(entries[0].getType() == MenuAction.CANCEL ? 1 : 0)
			.setOption(saved ? REMOVE : ADD)
			.setTarget("")
			.setType(MenuAction.RUNELITE)
			.onClick(c ->
			{
				String current = regions.get();
				if (enabled.getAsBoolean() && ReminderRegions.currentRegion(client) == region
					&& savedRegions.contains(current, region) == saved)
				{
					save.accept(ReminderRegions.toggle(current, region));
				}
			});
	}
}
