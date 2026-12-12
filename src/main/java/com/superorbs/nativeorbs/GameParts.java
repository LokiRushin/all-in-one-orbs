package com.superorbs.nativeorbs;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;

/**
 * The "Hide game parts" switches: hides minimap, XP orb, world map, store, activity adviser, wiki, compass and Logout-X
 * widgets, plus the orb boxes while the side panel hides the orbs.
 *
 * <p>Compass and Logout-X ids follow Compact Orbs (BSD-2, copyright (c) 2025 cue / its-cue):
 * {@code CompactOrbsConstants.java} Widgets.Classic/Modern COMPASS + COMPASS_OPTIONS (:659-660, :678-679),
 * Modern LOGOUT_X_ICON / LOGOUT_X_STONE (:681-682).
 */
public class GameParts
{
	public enum Part
	{
		/**
		 * The minimap and its round dark frame (the frame graphic and the six click-blocking pieces around the map), in
		 * both resizable layouts, as Compact Orbs' Minimap.COMPONENTS (CompactOrbsConstants.java:649-682). The fixed
		 * layout's frame pieces are not listed: not verified.
		 */
		MINIMAP(InterfaceID.Toplevel.MINIMAP, InterfaceID.ToplevelOsrsStretch.MINIMAP, InterfaceID.ToplevelPreEoc.MINIMAP,
			InterfaceID.ToplevelOsm.MINIMAP,
			InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC9, InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC9,
			InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_0, InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_1,
			InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_2, InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_3,
			InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_4, InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_5,
			InterfaceID.ToplevelPreEoc.MAP_NOCLICK_0, InterfaceID.ToplevelPreEoc.MAP_NOCLICK_1,
			InterfaceID.ToplevelPreEoc.MAP_NOCLICK_2, InterfaceID.ToplevelPreEoc.MAP_NOCLICK_3,
			InterfaceID.ToplevelPreEoc.MAP_NOCLICK_4, InterfaceID.ToplevelPreEoc.MAP_NOCLICK_5),
		XP_ORB(InterfaceID.Orbs.XP_DROPS, InterfaceID.OrbsNomap.XP_DROPS),
		WORLD_MAP(InterfaceID.Orbs.ORB_WORLDMAP, InterfaceID.Orbs.WORLDMAP_BACKING, InterfaceID.Orbs.WORLDMAP,
			InterfaceID.OrbsNomap.ORB_WORLDMAP, InterfaceID.OrbsNomap.WORLDMAP_BACKING, InterfaceID.OrbsNomap.WORLDMAP,
			InterfaceID.OrbsOsm.ORB_WORLDMAP, InterfaceID.OrbsOsm.WORLDMAP_BACKING, InterfaceID.OrbsOsm.WORLDMAP,
			InterfaceID.OrbsOsmNomap.ORB_WORLDMAP, InterfaceID.OrbsOsmNomap.WORLDMAP_BACKING, InterfaceID.OrbsOsmNomap.WORLDMAP),
		STORE(InterfaceID.Orbs.ORB_STORE, InterfaceID.OrbsNomap.ORB_STORE),
		ACTIVITY_ADVISER(InterfaceID.Orbs.ORB_CONTENTRECOM, InterfaceID.OrbsNomap.ORB_CONTENTRECOM),
		WIKI(InterfaceID.Orbs.WIKI, InterfaceID.OrbsNomap.WIKI),
		/** The compass picture and its click area. */
		COMPASS(InterfaceID.Toplevel.MAPCONTAINER_GRAPHIC5, InterfaceID.Toplevel.COMPASSCLICK,
			InterfaceID.ToplevelOsm.MAP_MINIMAP_GRAPHIC1, InterfaceID.ToplevelOsm.COMPASSCLICK,
			InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6, InterfaceID.ToplevelOsrsStretch.COMPASSCLICK,
			InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, InterfaceID.ToplevelPreEoc.COMPASSCLICK),
		/** modern resizable only (Compact Orbs :681-682) */
		LOGOUT_X(InterfaceID.ToplevelPreEoc.STONE10, InterfaceID.ToplevelPreEoc.ICON10),
		/**
		 * The game's own four orb boxes (both minimap groups). Hidden only while "Hide orbs with the side panel" has
		 * the panel closed; the one place setHidden is allowed on them (lead ruling, 7b review I1).
		 */
		ORB_BOXES(InterfaceID.Orbs.ORB_HEALTH, InterfaceID.Orbs.ORB_PRAYER, InterfaceID.Orbs.ORB_RUNENERGY,
			InterfaceID.Orbs.ORB_SPECENERGY, InterfaceID.OrbsNomap.ORB_HEALTH, InterfaceID.OrbsNomap.ORB_PRAYER,
			InterfaceID.OrbsNomap.ORB_RUNENERGY, InterfaceID.OrbsNomap.ORB_SPECENERGY);

		final int[] ids;

		Part(int... ids)
		{
			this.ids = ids;
		}
	}

	private final Client client;
	/** widgets this class hid, with whether they were hidden before */
	private final Map<Widget, Boolean> hiddenByUs = new IdentityHashMap<>();
	/** Widgets someone else of ours hid (the spec box switched off on purpose): not "the game's own" hidden state. */
	private java.util.function.Predicate<Widget> hiddenByOurOrbs = w -> false;

	public void hiddenByOurOrbs(java.util.function.Predicate<Widget> p)
	{
		hiddenByOurOrbs = p;
	}

	public GameParts(Client client)
	{
		this.client = client;
	}

	/** Whether this plugin hid a widget that the game itself had left visible. */
	boolean hidesVisibleWidget(Widget widget)
	{
		return Boolean.FALSE.equals(hiddenByUs.get(widget));
	}

	/** The first ids of {@link Part#MINIMAP}: the round map area of each layout (the rest is its frame). */
	private static final int MINIMAP_MASKS = 4;
	/** The minimap widgets the last {@link #apply} looked up (the same lookups, kept for the pass: no extra read). */
	private final List<Widget> minimapsSeen = new ArrayList<>(MINIMAP_MASKS);

	/** The game's round minimap widgets of every layout that exist this pass, as the last {@link #apply} found them. */
	public List<Widget> minimaps()
	{
		return minimapsSeen;
	}

	/** Hides the given parts and shows every other part this class hid before. Safe to call every frame. */
	public void apply(Set<Part> hidden)
	{
		minimapsSeen.clear();
		for (Part p : Part.values())
		{
			boolean hide = hidden.contains(p);
			for (int i = 0; i < p.ids.length; i++)
			{
				int id = p.ids[i];
				Widget w = client.getWidget(id);
				if (w == null)
				{
					continue;
				}
				if (p == Part.MINIMAP && i < MINIMAP_MASKS)
				{
					minimapsSeen.add(w);
				}
				if (hide)
				{
					if (p == Part.ORB_BOXES && w.isHidden() && !hiddenByUs.containsKey(w) && !hiddenByOurOrbs.test(w))
					{
						continue;
					}
					// remember what the game itself wanted (it may have hidden the part already)
					hiddenByUs.putIfAbsent(w, w.isSelfHidden() && !hiddenByOurOrbs.test(w));
					if (!w.isSelfHidden())
					{
						w.setHidden(true);
					}
				}
				else if (hiddenByUs.containsKey(w))
				{
					w.setHidden(hiddenByUs.remove(w));
				}
			}
		}
	}

	/** The visible native globe and its backing, including layouts with separately positioned graphics. */
	public static List<Rectangle> worldMapBounds(Client client)
	{
		return visibleBounds(client, Part.WORLD_MAP, Collections.emptySet());
	}

	/** The compass graphic and click area can have different positions and sizes. */
	public static List<Rectangle> compassBounds(Client client)
	{
		return visibleBounds(client, Part.COMPASS, Collections.emptySet());
	}

	static List<Rectangle> visibleBounds(Client client, Part part, Set<Integer> excluded)
	{
		List<Rectangle> result = Collections.emptyList();
		for (int id : part.ids)
		{
			if (excluded.contains(id))
			{
				continue;
			}
			Widget widget = client.getWidget(id);
			if (widget != null && !widget.isHidden())
			{
				Rectangle bounds = WidgetGeometry.bounds(widget);
				if (!bounds.isEmpty())
				{
					if (result.isEmpty())
					{
						result = new ArrayList<>(3);
					}
					result.add(bounds);
				}
			}
		}
		return result;
	}

	public void restoreAll()
	{
		com.superorbs.Failsafe.quietly(() -> apply(EnumSet.noneOf(Part.class)));
		for (Map.Entry<Widget, Boolean> e : hiddenByUs.entrySet())
		{
			com.superorbs.Failsafe.quietly(() -> e.getKey().setHidden(e.getValue()));
		}
		hiddenByUs.clear();
	}
}
