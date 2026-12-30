package com.superorbs.nativeorbs;

import java.util.*;
import net.runelite.api.widgets.Widget;

/** The values we last gave each widget (not the game's own, which are kept for the hand-back). Client thread only. */
final class LayoutState
{
	private static final int X = 0, Y = 1, BLOCKING = 2;
	private final Map<Widget, int[]> widgets = new IdentityHashMap<>();
	private final Map<Widget, Widget> parents = new IdentityHashMap<>();
	private final int[] now = new int[12];

	void remember(Widget widget)
	{
		if (widget != null && !widgets.containsKey(widget))
		{
			widgets.put(widget, read(widget, new int[now.length]));
			parents.put(widget, widget.getParent());
		}
	}

	/** Nothing has touched a widget since. Asked every frame: it allocates nothing per widget. */
	boolean intact()
	{
		for (Map.Entry<Widget, int[]> e : widgets.entrySet())
		{
			if (parents.get(e.getKey()) != e.getKey().getParent() || !Arrays.equals(e.getValue(), read(e.getKey(), now)))
				return false;
		}
		return true;
	}

	void block(Widget w, boolean value)
	{
		if (value != w.getNoClickThrough())
		{
			WidgetWrites.write(w).setNoClickThrough(value);
			var last = widgets.get(w);
			if (last != null)
				last[BLOCKING] = value ? 1 : 0;
		}
	}

	void move(Widget w, int x, int y)
	{
		var last = widgets.get(w);
		if (last != null && last[X] == x && last[Y] == y)
			return;
		WidgetWrites.write(w).setForcedPosition(x, y);
		WidgetWrites.write(w).revalidate();
		if (last != null)
		{
			last[X] = x;
			last[Y] = y;
		}
	}

	private static int[] read(Widget w, int[] to)
	{
		to[X] = w.getRelativeX();
		to[Y] = w.getRelativeY();
		to[BLOCKING] = w.getNoClickThrough() ? 1 : 0;
		to[3] = w.isSelfHidden() ? 1 : 0;
		to[4] = w.getWidth();
		to[5] = w.getHeight();
		to[6] = w.getOriginalWidth();
		to[7] = w.getOriginalHeight();
		to[8] = w.getWidthMode();
		to[9] = w.getHeightMode();
		to[10] = w.getScrollX();
		to[11] = w.getScrollY();
		return to;
	}
}
