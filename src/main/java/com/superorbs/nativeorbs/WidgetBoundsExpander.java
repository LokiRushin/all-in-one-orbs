/*
 * Copyright (c) 2018, Tomas Slusny <slusnucky@gmail.com>
 * Copyright (c) 2025, its-cue
 * Copyright (c) 2025, Richardant
 * Copyright (c) 2016-2017, Adam <Adam@sigterm.info>
 * Copyright (c) 2026, Frederick Campbell
 * Copyright (c) 2026, wukuna
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 * Adapted for All-in-One Orbs from Interface Layout's WidgetBoundsExpander, WidgetStateStore and WidgetGeometry (BSD-2):
 * the state store is folded in (restore() puts every touched widget back, parents first) and positions come from
 * the same computed geometry (relative positions summed up the parent chain).
 */
package com.superorbs.nativeorbs;

import static com.superorbs.nativeorbs.WidgetWrites.*;
import java.awt.Point;
import java.util.*;
import net.runelite.api.Client;
import net.runelite.api.widgets.*;
import static com.superorbs.Failsafe.*;

/**
 * A widget placed outside its parent's box is clipped (and unclickable). This grows the widget's ancestors to cover
 * the whole canvas, outermost first, and puts every child back on its own canvas spot, so the widget can then be
 * forced anywhere on the canvas and still receive clicks.
 *
 * <p>Growth lasts until hand-back or a change of layout. Restore before the game's own layout scripts.
 */
public class WidgetBoundsExpander
{
	private static final class State
	{
		final int width;
		final int height;
		final int widthMode;
		final int heightMode;
		final boolean noClickThrough;

		State(Widget w)
		{
			width = w.getOriginalWidth();
			height = w.getOriginalHeight();
			widthMode = w.getWidthMode();
			heightMode = w.getHeightMode();
			noClickThrough = w.getNoClickThrough();
		}
	}

	/** How far the grown container reaches beyond the canvas on its top and left sides. */
	static final int MARGIN = 64;
	private int margin = MARGIN;

	/**
	 * Margin for the next growths. 0 when RuneLite's own minimap overlay forces the container to the canvas origin
	 * every frame (a spot the player saved there): a container that starts above the canvas would be pushed back.
	 */
	public void setMargin(int px)
	{
		margin = Math.max(0, px);
	}

	private final Client client;
	private final Map<Widget, State> states = new IdentityHashMap<>();
	private final Map<Widget, Boolean> expanded = new IdentityHashMap<>();

	public WidgetBoundsExpander(Client client)
	{
		this.client = client;
	}

	void remember(LayoutState state)
	{
		states.keySet().forEach(state::remember);
	}

	public boolean isEmpty()
	{
		return states.isEmpty();
	}

	/** True while this container has been grown to the canvas and its children pinned. */
	public boolean isGrown(Widget container)
	{
		return expanded.containsKey(container);
	}

	private boolean coversCanvas(Widget w)
	{
		var b = WidgetGeometry.bounds(w);
		return b.x <= 0 && b.y <= 0 && b.x + b.width >= client.getCanvasWidth() && b.y + b.height >= client.getCanvasHeight();
	}

	/** Makes it possible to give {@code widget} a forced position anywhere on the canvas. */
	public void allowCanvasPosition(Widget widget)
	{
		List<Widget> ancestors = new ArrayList<>();
		for (var p = widget.getParent(); p != null && ancestors.size() < 16; p = p.getParent())
		{
			ancestors.add(p);
			if (coversCanvas(p))
				break;
		}
		Collections.reverse(ancestors);
		for (Widget p : ancestors)
			expand(p);
	}

	private void expand(Widget parent)
	{
		if (expanded.containsKey(parent) || coversCanvas(parent))
			return;
		expanded.put(parent, Boolean.TRUE);
		Map<Widget, Point> canvasSpots = new IdentityHashMap<>();
		collect(parent.getStaticChildren(), canvasSpots);
		collect(parent.getDynamicChildren(), canvasSpots);
		collect(parent.getNestedChildren(), canvasSpots);
		for (Widget k : canvasSpots.keySet())
		{
			states.putIfAbsent(k, new State(k));
			if (parent.getNoClickThrough() && k.getType() == WidgetType.LAYER)
				write(k).setNoClickThrough(true);
			write(k).setOriginalWidth(k.getWidth());
			write(k).setOriginalHeight(k.getHeight());
			write(k).setWidthMode(WidgetSizeMode.ABSOLUTE);
			write(k).setHeightMode(WidgetSizeMode.ABSOLUTE);
		}
		states.putIfAbsent(parent, new State(parent));
		var outer = WidgetGeometry.bounds(parent.getParent());
		// from MARGIN px above and left of the canvas, so a box whose ring sits at the window edge never needs a
		// negative position (and so is never clamped away from its ring)
		write(parent).setForcedPosition(-outer.x - margin, -outer.y - margin);
		write(parent).setOriginalWidth(client.getCanvasWidth() + 2 * margin);
		write(parent).setOriginalHeight(client.getCanvasHeight() + 2 * margin);
		write(parent).setWidthMode(WidgetSizeMode.ABSOLUTE);
		write(parent).setHeightMode(WidgetSizeMode.ABSOLUTE);
		write(parent).setNoClickThrough(false);
		write(parent).revalidate();
		var now = WidgetGeometry.bounds(parent);
		for (Map.Entry<Widget, Point> e : canvasSpots.entrySet())
		{
			write(e.getKey()).setForcedPosition(e.getValue().x - now.x, e.getValue().y - now.y);
			write(e.getKey()).revalidate();
		}
	}

	private static void collect(Widget[] children, Map<Widget, Point> spots)
	{
		if (children == null)
			return;
		for (Widget k : children)
		{
			if (k != null)
				spots.put(k, WidgetGeometry.location(k));
		}
	}

	/**
	 * Puts every widget this expander touched back: forced position off, original size, modes and click-through.
	 * Revalidates parents first, so a child never computes against a parent that is still canvas-sized.
	 */
	public void restore()
	{
		for (Map.Entry<Widget, State> e : states.entrySet())
		{
			var w = e.getKey();
			var s = e.getValue();
			// best effort per call: a widget that throws never stops the rest
			quietly(() -> write(w).setForcedPosition(-1, -1));
			quietly(() -> write(w).setOriginalWidth(s.width));
			quietly(() -> write(w).setOriginalHeight(s.height));
			quietly(() -> write(w).setWidthMode(s.widthMode));
			quietly(() -> write(w).setHeightMode(s.heightMode));
			quietly(() -> write(w).setNoClickThrough(s.noClickThrough));
		}
		Map<Widget, Integer> depths = new IdentityHashMap<>();
		for (Widget w : states.keySet())
			depths.put(w, depth(w));
		List<Widget> byDepth = new ArrayList<>(states.keySet());
		byDepth.sort(Comparator.comparingInt(depths::get));
		for (Widget w : byDepth)
			quietly(() -> layOut(w));
		states.clear();
		expanded.clear();
	}

	/**
	 * An interface's root has no parent in the client: laid out alone it is sized from the canvas instead of the box it is
	 * shown in, and its right-aligned children (the world map button) land off the screen. Such a root gets its size from
	 * its box first, then its own rules back for the game's next layout.
	 */
	private static void layOut(Widget w)
	{
		var box = w.getParent();
		int wide = w.getWidthMode(), high = w.getHeightMode();
		if (box == null || box.getId() >>> 16 == w.getId() >>> 16 || (wide != WidgetSizeMode.MINUS && high != WidgetSizeMode.MINUS))
		{
			write(w).revalidate();
			return;
		}
		int width = w.getOriginalWidth(), height = w.getOriginalHeight();
		if (wide == WidgetSizeMode.MINUS)
		{
			write(w).setWidthMode(WidgetSizeMode.ABSOLUTE);
			write(w).setOriginalWidth(box.getWidth() - width);
		}
		if (high == WidgetSizeMode.MINUS)
		{
			write(w).setHeightMode(WidgetSizeMode.ABSOLUTE);
			write(w).setOriginalHeight(box.getHeight() - height);
		}
		write(w).revalidate();
		write(w).setOriginalWidth(width);
		write(w).setOriginalHeight(height);
		write(w).setWidthMode(wide);
		write(w).setHeightMode(high);
	}

	private static int depth(Widget widget)
	{
		int depth = 0;
		for (var parent = widget.getParent(); parent != null && depth < 32; parent = parent.getParent())
			depth++;
		return depth;
	}
}
