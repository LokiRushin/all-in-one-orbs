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
 * Adapted for All-in-One Orbs from Interface Layout's WidgetGeometry (BSD-2).
 */
package com.superorbs.nativeorbs;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.runelite.api.widgets.Widget;

/**
 * Widget positions computed from relative positions up the parent chain. Correct right after a
 * {@code revalidate()}, unlike {@code getCanvasLocation()}, which may be the last drawn position.
 */
final class WidgetGeometry
{
	/** client thread only, like every caller; reused to avoid garbage (Interface Layout does the same) */
	private static final Set<Widget> VISITED = Collections.newSetFromMap(new IdentityHashMap<>());

	private WidgetGeometry()
	{
	}

	static Point location(Widget widget)
	{
		int x = 0;
		int y = 0;
		Set<Widget> visited = VISITED;
		visited.clear();
		for (Widget current = widget; current != null && visited.add(current);)
		{
			x += current.getRelativeX();
			y += current.getRelativeY();
			Widget parent = current.getParent();
			if (parent != null)
			{
				x -= parent.getScrollX();
				y -= parent.getScrollY();
			}
			current = parent;
		}
		visited.clear();
		return new Point(x, y);
	}

	static Rectangle bounds(Widget widget)
	{
		if (widget == null)
		{
			return new Rectangle();
		}
		Point p = location(widget);
		return new Rectangle(p.x, p.y, widget.getWidth(), widget.getHeight());
	}
}
