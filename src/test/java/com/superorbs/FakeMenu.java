package com.superorbs;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Point;

/**
 * The game's menu as the harness needs it: a hover list (index 0 = Cancel at the bottom, the last entry is the
 * left-click action), entries that plugins create at an index, an open flag and the mouse.
 */
final class FakeMenu
{
	final List<MenuEntry> entries = new ArrayList<>();
	boolean open;
	private final Map<MenuEntry, Consumer<MenuEntry>> clicks = new IdentityHashMap<>();

	FakeMenu(Client client)
	{
		Menu menu = mock(Menu.class);
		when(client.getMenu()).thenReturn(menu);
		when(client.isMenuOpen()).thenAnswer(i -> open);
		when(menu.getMenuEntries()).thenAnswer(i -> entries.toArray(new MenuEntry[0]));
		org.mockito.Mockito.doAnswer(i ->
		{
			MenuEntry[] now = i.getArgument(0);
			entries.clear();
			entries.addAll(java.util.Arrays.asList(now));
			return null;
		}).when(menu).setMenuEntries(org.mockito.ArgumentMatchers.any(MenuEntry[].class));
		when(menu.createMenuEntry(anyInt())).thenAnswer(i ->
		{
			int idx = i.getArgument(0);
			MenuEntry e = entry(null, null);
			entries.add(Math.max(0, Math.min(idx, entries.size())), e);
			return e;
		});
	}

	/** A menu entry that remembers what is set on it. */
	MenuEntry entry(String option, MenuAction type)
	{
		MenuEntry e = mock(MenuEntry.class);
		String[] opt = {option};
		MenuAction[] ty = {type};
		when(e.getOption()).thenAnswer(i -> opt[0]);
		when(e.getType()).thenAnswer(i -> ty[0]);
		when(e.setOption(org.mockito.ArgumentMatchers.anyString())).thenAnswer(i ->
		{
			opt[0] = i.getArgument(0);
			return e;
		});
		when(e.setType(org.mockito.ArgumentMatchers.any(MenuAction.class))).thenAnswer(i ->
		{
			ty[0] = i.getArgument(0);
			return e;
		});
		when(e.setTarget(org.mockito.ArgumentMatchers.anyString())).thenReturn(e);
		when(e.onClick(org.mockito.ArgumentMatchers.any())).thenAnswer(i ->
		{
			clicks.put(e, i.getArgument(0));
			return e;
		});
		when(e.onClick()).thenAnswer(i -> clicks.get(e));
		return e;
	}

	/** The mouse is over this spot and the game builds its hover menu: Cancel, then these options (last = left-click). */
	void hover(Client client, int x, int y, String... gameOptions)
	{
		when(client.getMouseCanvasPosition()).thenReturn(new Point(x, y));
		entries.clear();
		entries.add(entry("Cancel", MenuAction.CANCEL));
		for (String o : gameOptions)
		{
			entries.add(entry(o, MenuAction.CC_OP));
		}
	}

	List<String> options()
	{
		List<String> out = new ArrayList<>();
		for (MenuEntry e : entries)
		{
			out.add(e.getOption());
		}
		return out;
	}

	/** Display order top to bottom (the left-click action first). */
	List<String> topToBottom()
	{
		List<String> o = options();
		java.util.Collections.reverse(o);
		return o;
	}

	MenuEntry named(String option)
	{
		for (MenuEntry e : entries)
		{
			if (option.equals(e.getOption()))
			{
				return e;
			}
		}
		return null;
	}

	/** The player clicks an entry (in an open menu, or as the left-click). */
	void click(MenuEntry e)
	{
		Consumer<MenuEntry> c = clicks.get(e);
		if (c != null)
		{
			c.accept(e);
		}
	}
}
