package com.superorbs.layout;

import com.superorbs.*;
import com.superorbs.model.*;
import java.awt.Rectangle;
import java.util.*;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarClientID;
import static com.superorbs.model.InventorySide.*;
import static net.runelite.api.gameval.InterfaceID.*;

/** Where the bars set "beside the inventory" stand: flush to it, and as long as that side of it. */
public final class BesideInventory
{
	/**
	 * Modern's inventory, or Classic's whole side menu with its tabs and stone pillars, as last seen open, from the
	 * canvas's bottom right corner: a closed one's box stays behind when the window changes, that distance does not. Never
	 * inside it: the game's menu lies above the orbs and takes every click there, on the pillars too (live, 30 December 2026).
	 */
	private Rectangle seen;
	private int arrangement;

	/** A hop, a start, another layout or the tabs in one row instead of two lays the side panel out anew. */
	public void forget()
	{
		seen = null;
		last = null;
	}

	private List<Integer> last;
	/** How often {@link #box} still reads it: a few times after a change, then once per game tick. */
	public int reads;

	/** That box on this canvas, for a closed inventory where it opens; null while it is not known. */
	public Rectangle box(Client client, int width, int height)
	{
		var now = List.of(client.getTopLevelInterfaceId(), client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL), width, height);
		if (!now.equals(last))
			reads = 5;
		if (reads > 0)
		{
			reads--;
			read(client, width, height);
		}
		last = now;
		return seen == null ? null : new Rectangle(width + seen.x, height + seen.y, seen.width, seen.height);
	}

	private void read(Client client, int width, int height)
	{
		int layout = client.getTopLevelInterfaceId();
		var row = client.getWidget(ToplevelPreEoc.SIDE_STATIC_LAYER);
		var other = client.getWidget(ToplevelPreEoc.SIDE_MOVABLE_LAYER);
		int now = layout * 999 + (row == null || other == null ? 0 : row.getBounds().y - other.getBounds().y);
		if (arrangement != now)
			forget();
		arrangement = now;
		var canvas = new Rectangle(width, height);
		var w = client.getWidget(layout == TOPLEVEL_PRE_EOC ? ToplevelPreEoc.SIDE_CONTAINER : ToplevelOsrsStretch.SIDE_MENU);
		var b = w == null || seen != null && w.isHidden() ? new Rectangle() : w.getBounds();
		if (!b.isEmpty() && canvas.contains(b))
			seen = new Rectangle(b.x - width, b.y - height, b.width, b.height);
	}

	/**
	 * The faces of those of these bars that fit, in the "Order" setting's order: with "Share the side" along the side,
	 * else from the inventory outwards, each as long as the side.
	 * One without room above gets LEFT in {@code sides}: decided by the inventory and the parts to keep off alone.
	 */
	public Map<Orb, Rectangle> faces(Client client, SuperOrbsConfig config, Map<Orb, InventorySide> sides, List<Rectangle> keepOff, int width, int height)
	{
		reads = 1;
		var box = box(client, width, height);
		var canvas = new Rectangle(width, height);
		Map<Orb, Rectangle> faces = new EnumMap<>(Orb.class);
		if (box == null)
			return faces;
		boolean share = config.barsShareSide();
		double scale = BarSizes.scale(config);
		int room = width - box.x - box.width;
		int[] thick = new int[Orb.values().length];
		Map<InventorySide, List<Orb>> bars = new EnumMap<>(InventorySide.class);
		for (Orb o : LayoutMath.order(config.order(), sides.keySet()))
		{
			int t = thick[o.ordinal()] = (int) Math.round(BarSizes.width(config, o) * scale);
			// no room up to the screen's edge (as in Modern): on the left
			boolean right = sides.get(o) == RIGHT && t <= room;
			room -= right && !share ? t : 0;
			bars.computeIfAbsent(right || sides.get(o) == ABOVE ? sides.get(o) : LEFT, side -> new ArrayList<>()).add(o);
		}
		for (var side : bars.keySet())
		{
			var on = bars.get(side);
			int length = side == ABOVE ? box.width : box.height;
			int out = 0;
			for (int i = 0; i < on.size(); i++)
			{
				int t = thick[on.get(i).ordinal()];
				int from = share ? length * i / on.size() : 0;
				int span = share ? length * (i + 1) / on.size() - from : length;
				var face = side == ABOVE ? new Rectangle(box.x + from, box.y - out - t, span, t)
										 : new Rectangle(side == LEFT ? box.x - out - t : box.x + box.width + out, box.y + from, t, span);
				out += share ? 0 : t;
				if (canvas.contains(face) && keepOff.stream().noneMatch(face::intersects))
				{
					faces.put(on.get(i), face);
				}
				else if (side == ABOVE)
				{
					sides.put(on.get(i), LEFT);
					return faces(client, config, sides, keepOff, width, height);
				}
				else
				{
					faces.remove(on.remove(i)); // the others divide the side again
					i = -1;
					out = 0;
				}
			}
		}
		return faces;
	}
}
