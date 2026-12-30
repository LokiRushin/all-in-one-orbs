package com.superorbs.nativeorbs;

import com.superorbs.Failsafe;
import java.awt.Rectangle;
import java.util.*;
import java.util.function.*;
import net.runelite.api.Client;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InterfaceID.*;
import static java.util.Collections.*;

/**
 * The "Hide game parts" switches: hides minimap, XP orb, world map, store, activity adviser, wiki, compass and Logout-X
 * widgets, plus the orb boxes while the side panel hides the orbs.
 *
 * <p>Compass and Logout-X ids follow Compact Orbs (BSD-2, copyright (c) 2025 cue / its-cue).
 */
public class GameParts
{
	public enum Part
	{
		/** The round map of each layout first, then its dark frame and the click-blocking pieces around it. */
		MINIMAP(Toplevel.MINIMAP, ToplevelOsrsStretch.MINIMAP, ToplevelPreEoc.MINIMAP,
				ToplevelOsm.MINIMAP,
				ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC9, ToplevelPreEoc.MAP_MINIMAP_GRAPHIC9,
				ToplevelOsrsStretch.MAP_NOCLICK_0, ToplevelOsrsStretch.MAP_NOCLICK_1,
				ToplevelOsrsStretch.MAP_NOCLICK_2, ToplevelOsrsStretch.MAP_NOCLICK_3,
				ToplevelOsrsStretch.MAP_NOCLICK_4, ToplevelOsrsStretch.MAP_NOCLICK_5,
				ToplevelPreEoc.MAP_NOCLICK_0, ToplevelPreEoc.MAP_NOCLICK_1,
				ToplevelPreEoc.MAP_NOCLICK_2, ToplevelPreEoc.MAP_NOCLICK_3,
				ToplevelPreEoc.MAP_NOCLICK_4, ToplevelPreEoc.MAP_NOCLICK_5),
		XP_ORB(Orbs.XP_DROPS, OrbsNomap.XP_DROPS, OrbsOsm.XP_DROPS,
			   OrbsOsmNomap.XP_DROPS),
		WORLD_MAP(Orbs.ORB_WORLDMAP, Orbs.WORLDMAP_BACKING, Orbs.WORLDMAP,
				  OrbsNomap.ORB_WORLDMAP, OrbsNomap.WORLDMAP_BACKING, OrbsNomap.WORLDMAP,
				  OrbsOsm.ORB_WORLDMAP, OrbsOsm.WORLDMAP_BACKING, OrbsOsm.WORLDMAP,
				  OrbsOsmNomap.ORB_WORLDMAP, OrbsOsmNomap.WORLDMAP_BACKING, OrbsOsmNomap.WORLDMAP),
		STORE(Orbs.ORB_STORE, OrbsNomap.ORB_STORE),
		ACTIVITY_ADVISER(Orbs.ORB_CONTENTRECOM, OrbsNomap.ORB_CONTENTRECOM),
		WIKI(Orbs.WIKI, OrbsNomap.WIKI),
		COMPASS(Toplevel.MAPCONTAINER_GRAPHIC5, Toplevel.COMPASSCLICK,
				ToplevelOsm.MAP_MINIMAP_GRAPHIC1, ToplevelOsm.COMPASSCLICK,
				ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6, ToplevelOsrsStretch.COMPASSCLICK,
				ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, ToplevelPreEoc.COMPASSCLICK),
		LOGOUT_X(ToplevelPreEoc.STONE10, ToplevelPreEoc.ICON10),
		/** The game's own four orb boxes, only for "Hide orbs with the side panel". */
		ORB_BOXES(Orbs.ORB_HEALTH, Orbs.ORB_PRAYER, Orbs.ORB_RUNENERGY,
				  Orbs.ORB_SPECENERGY, OrbsNomap.ORB_HEALTH, OrbsNomap.ORB_PRAYER,
				  OrbsNomap.ORB_RUNENERGY, OrbsNomap.ORB_SPECENERGY);
		final int[] ids;

		Part(int... ids)
		{
			this.ids = ids;
		}
	}

	/** The first ids of {@link Part#MINIMAP}: the round map of each layout. */
	private static final int MINIMAP_MASKS = 4;
	private final Client client;
	/** The widgets this class hid, with whether the game last wanted them hidden itself. */
	private final Map<Widget, Boolean> hiddenByUs = new IdentityHashMap<>();
	/** The widgets of {@link Part#MINIMAP} among them: the game's minimap state governs these. */
	private final Set<Widget> minimapParts = newSetFromMap(new IdentityHashMap<>());
	/** The minimaps the last {@link #apply} looked up, kept for the pass. */
	private final List<Widget> minimapsSeen = new ArrayList<>(MINIMAP_MASKS);
	private Predicate<Widget> hiddenByOurOrbs = w -> false;
	private BooleanSupplier gameMayHideMinimap = () -> false;

	public GameParts(Client client)
	{
		this.client = client;
	}

	/** Widgets another class of ours hides (the spec box switched off on purpose): not the game's own wish. */
	public void hiddenByOurOrbs(Predicate<Widget> p)
	{
		hiddenByOurOrbs = p;
	}

	/** True while the game itself may hide the minimap (its minimap state is not 0, e.g. the Barrows crypts). */
	public void gameMayHideMinimap(BooleanSupplier s)
	{
		gameMayHideMinimap = s;
	}

	/** Its state could not be read: the minimap waits, the rest is given back. */
	private boolean mayHideMinimap()
	{
		try
		{
			return gameMayHideMinimap.getAsBoolean();
		}
		catch (RuntimeException | LinkageError e)
		{
			return true;
		}
	}

	/** Whether this plugin hid a widget that the game itself had left visible. */
	boolean hidesVisibleWidget(Widget widget)
	{
		return Boolean.FALSE.equals(hiddenByUs.get(widget));
	}

	/** The game's round minimap widgets of every layout that exist this pass. */
	public List<Widget> minimaps()
	{
		return minimapsSeen;
	}

	/**
	 * Hides the given parts and gives back every other part this class hid, as the game last wanted it: a part it showed
	 * while we held it comes back shown. While the game may hide the minimap itself, the minimap is given back only in
	 * {@link #restoreBeforeLayout}, as the game's layout then decides (Jagex: no unhiding of the minimap). A record is
	 * dropped only once its write succeeded. Safe to call every frame.
	 */
	public void apply(Set<Part> hidden)
	{
		minimapsSeen.clear();
		// nothing to hide and nothing to give back: only the minimaps are looked up
		boolean idle = hidden.isEmpty() && hiddenByUs.isEmpty();
		boolean minimapHeld = !idle && mayHideMinimap();
		for (Part p : idle ? new Part[] {Part.MINIMAP} : Part.values())
		{
			for (int i = 0; i < (idle ? MINIMAP_MASKS : p.ids.length); i++)
			{
				var w = client.getWidget(p.ids[i]);
				if (w == null)
					continue;
				if (p == Part.MINIMAP && i < MINIMAP_MASKS)
					minimapsSeen.add(w);
				if (hidden.contains(p))
				{
					hide(p, w);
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

	private void hide(Part p, Widget w)
	{
		if (p == Part.ORB_BOXES && w.isHidden() && !hiddenByUs.containsKey(w) && !hiddenByOurOrbs.test(w))
			return;
		var was = hiddenByUs.putIfAbsent(w, w.isSelfHidden() && !hiddenByOurOrbs.test(w));
		if (p == Part.MINIMAP)
			minimapParts.add(w);
		if (w.isSelfHidden())
			return;
		// we held it hidden and found it shown: a game script showed it, that is its wish now
		if (was != null && was && !hiddenByOurOrbs.test(w))
			hiddenByUs.put(w, false);
		WidgetWrites.write(w).setHidden(true);
	}

	/** This part's visible game widgets (none while hidden). */
	public static List<Rectangle> visibleBoundsOf(Client client, Part part)
	{
		return visibleBounds(client, part, emptySet());
	}

	static List<Rectangle> visibleBounds(Client client, Part part, Set<Integer> excluded)
	{
		List<Rectangle> result = emptyList();
		for (int id : part.ids)
		{
			var widget = excluded.contains(id) ? null : client.getWidget(id);
			if (widget == null || widget.isHidden())
				continue;
			var bounds = WidgetGeometry.bounds(widget);
			if (bounds.isEmpty())
				continue;
			if (result.isEmpty())
				result = new ArrayList<>(3);
			result.add(bounds);
		}
		return result;
	}

	/** Gives every part back as the game last wanted it (hand-back, logout, hop, shut down); see {@link #apply}. */
	public void restoreAll()
	{
		release(!minimapParts.isEmpty() && mayHideMinimap());
	}

	/** The same just before the game's own layout: it decides the minimap itself, so that is given back here too. */
	public void restoreBeforeLayout()
	{
		release(false);
	}

	private void release(boolean holdMinimap)
	{
		// a write that throws keeps its record for the next restore
		hiddenByUs.entrySet().removeIf(e -> (!holdMinimap || e.getValue() || !minimapParts.contains(e.getKey()))
			&& Failsafe.attempt(() -> WidgetWrites.write(e.getKey()).setHidden(e.getValue())));
		minimapParts.retainAll(hiddenByUs.keySet());
	}
}
