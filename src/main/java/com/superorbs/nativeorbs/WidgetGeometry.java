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

import java.awt.*;
import java.util.*;
import java.util.List;
import net.runelite.api.widgets.Widget;

/**
 * Widget positions computed from relative positions up the parent chain. Correct right after a
 * {@code revalidate()}, unlike {@code getCanvasLocation()}, which may be the last drawn position.
 */
final class WidgetGeometry
{
	/** Far deeper than any interface; only stops a broken parent chain that runs in a circle. */
	private static final int MAX_DEPTH = 64;

	private WidgetGeometry()
	{
	}

	/** The widget's static, dynamic and nested children. */
	static List<Widget> children(Widget w)
	{
		List<Widget> out = new ArrayList<>();
		for (Widget[] kids : new Widget[][] {w.getStaticChildren(), w.getDynamicChildren(), w.getNestedChildren()})
		{
			if (kids == null)
				continue;
			for (Widget k : kids)
			{
				if (k != null)
					out.add(k);
			}
		}
		return out;
	}

	static Point location(Widget widget)
	{
		int x = 0, y = 0;
		var w = widget;
		for (int depth = 0; w != null && depth < MAX_DEPTH; depth++)
		{
			x += w.getRelativeX();
			y += w.getRelativeY();
			w = w.getParent();
			if (w != null)
			{
				x -= w.getScrollX();
				y -= w.getScrollY();
			}
		}
		return new Point(x, y);
	}

	/** RuneLite's canvas size for overlays (before stretching); the game's canvas size when unknown. */
	static Dimension canvas(net.runelite.api.Client client)
	{
		var d = client.getRealDimensions();
		return d != null ? d : new Dimension(client.getCanvasWidth(), client.getCanvasHeight());
	}

	/** True when {@code ancestor} is one of {@code w}'s parents. */
	static boolean under(Widget w, Widget ancestor)
	{
		var p = w.getParent();
		for (int depth = 0; p != null && p != ancestor && depth < MAX_DEPTH; depth++)
			p = p.getParent();
		return p != null && p == ancestor;
	}

	static Rectangle bounds(Widget widget)
	{
		if (widget == null)
			return new Rectangle();
		var p = location(widget);
		return new Rectangle(p.x, p.y, widget.getWidth(), widget.getHeight());
	}
}
