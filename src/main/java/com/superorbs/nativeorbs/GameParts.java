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
		XP_ORB(InterfaceID.Orbs.XP_DROPS, InterfaceID.OrbsNomap.XP_DROPS, InterfaceID.OrbsOsm.XP_DROPS,
			InterfaceID.OrbsOsmNomap.XP_DROPS),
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

	private java.util.function.BooleanSupplier gameMayHideMinimap = () -> false;

	/** True while the game itself may hide the minimap (its minimap state is not 0, e.g. the Barrows crypts). */
	public void gameMayHideMinimap(java.util.function.BooleanSupplier s)
	{
		gameMayHideMinimap = s;
	}

	/**
	 * Hides the given parts and gives back every other part this class hid, as the game last wanted it. The game's
	 * later wish wins (review 2): a part it showed while we held it comes back shown, and while the game may hide the
	 * minimap itself the minimap is given back only in {@link #restoreBeforeLayout} (the pre-layout hook; the game's layout runs
	 * right after), never from a frame pass with an old record (Jagex: no unhiding of the minimap). A record is
	 * dropped only once its write succeeded. Safe to call every frame.
	 */
	public void apply(Set<Part> hidden)
	{
		minimapsSeen.clear();
		if (hidden.isEmpty() && hiddenByUs.isEmpty())
		{
			// review 2, item 8: nothing to hide and nothing to give back; the pass still needs the minimap masks
			for (int i = 0; i < MINIMAP_MASKS; i++)
			{
				Widget w = client.getWidget(Part.MINIMAP.ids[i]);
				if (w != null)
				{
					minimapsSeen.add(w);
				}
			}
			return;
		}
		boolean minimapHeld = gameMayHideMinimap.getAsBoolean();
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
					Boolean was = hiddenByUs.putIfAbsent(w, w.isSelfHidden() && !hiddenByOurOrbs.test(w));
					if (p == Part.MINIMAP)
					{
						minimapParts.add(w);
					}
					if (!w.isSelfHidden())
					{
						if (was != null && was && !hiddenByOurOrbs.test(w))
						{
							// we held it hidden and found it shown: a game script showed it, that is its wish now
							hiddenByUs.put(w, false);
						}
						WidgetWrites.write(w).setHidden(true);
					}
				}
				else if (hiddenByUs.containsKey(w) && !(p == Part.MINIMAP && minimapHeld))
				{
					WidgetWrites.write(w).setHidden(hiddenByUs.get(w));
					hiddenByUs.remove(w);
					minimapParts.remove(w);
				}
			}
		}
	}

	/** The visible native globe and its backing, including layouts with separately positioned graphics. */
	public static List<Rectangle> worldMapBounds(Client client)
	{
		return visibleBounds(client, Part.WORLD_MAP, Collections.emptySet());
	}

	/** This part's visible game widgets (none while hidden). */
	public static List<Rectangle> visibleBoundsOf(Client client, Part part)
	{
		return visibleBounds(client, part, Collections.emptySet());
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

	/**
	 * Gives every part back as the game last wanted it (hand-back, logout, hop, shut down). While the game may hide the
	 * minimap it is not un-hidden here, only in {@link #restoreBeforeLayout}. A record is dropped only once its write
	 * succeeded, so a throwing setter is tried again next time.
	 */
	public void restoreAll()
	{
		release(false);
	}

	/**
	 * Review 3: the pre-layout hook's restore. The game's layout runs right after it and decides the minimap itself, so
	 * here the minimap is given back even while the game may hide it.
	 */
	public void restoreBeforeLayout()
	{
		release(true);
	}

	private void release(boolean layoutNext)
	{
		// review 3: outside the layout hook (hand-back, logout, hop, shut down) the minimap is never un-hidden while the
		// game may hide it; its record waits for the next layout hook (Jagex: no unhiding of the minimap)
		boolean held = !layoutNext && !minimapParts.isEmpty() && gameMayHideMinimap.getAsBoolean();
		for (java.util.Iterator<Map.Entry<Widget, Boolean>> it = hiddenByUs.entrySet().iterator(); it.hasNext();)
		{
			Map.Entry<Widget, Boolean> e = it.next();
			if (held && !e.getValue() && minimapParts.contains(e.getKey()))
			{
				continue;
			}
			try
			{
				WidgetWrites.write(e.getKey()).setHidden(e.getValue());
				it.remove();
				minimapParts.remove(e.getKey());
			}
			catch (RuntimeException | LinkageError ex)
			{
				// best effort: the record stays for the next restore, the next widget is still restored
			}
		}
	}

	/** The widgets of {@link Part#MINIMAP} among the records (the ones the game's minimap state governs). */
	private final Set<Widget> minimapParts = Collections.newSetFromMap(new IdentityHashMap<>());
}
