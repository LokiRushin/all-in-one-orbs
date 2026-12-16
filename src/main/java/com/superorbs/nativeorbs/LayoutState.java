package com.superorbs.nativeorbs;

import java.util.IdentityHashMap;
import java.util.Map;
import net.runelite.api.widgets.Widget;

/** Last applied values, separate from the native values saved for hand-back. */
final class LayoutState
{
	private final Map<Widget, Values> widgets = new IdentityHashMap<>();

	void remember(Widget widget)
	{
		if (widget != null)
		{
			widgets.computeIfAbsent(widget, Values::new);
		}
	}

	boolean intact()
	{
		for (Map.Entry<Widget, Values> entry : widgets.entrySet())
		{
			if (!entry.getValue().matches(entry.getKey()))
			{
				return false;
			}
		}
		return true;
	}

	void block(Widget w, boolean value)
	{
		if (value != w.getNoClickThrough())
		{
			WidgetWrites.write(w).setNoClickThrough(value);
			Values last = widgets.get(w);
			if (last != null)
			{
				last.blocking = value;
			}
		}
	}

	void move(Widget w, int x, int y)
	{
		Values last = widgets.get(w);
		if (last != null && last.x == x && last.y == y)
		{
			return;
		}
		WidgetWrites.write(w).setForcedPosition(x, y);
		WidgetWrites.write(w).revalidate();
		if (last != null)
		{
			last.x = x;
			last.y = y;
		}
	}

	private static final class Values
	{
		final Widget parent;
		int x, y;
		final int width, height, originalWidth, originalHeight, widthMode, heightMode;
		final boolean hidden;
		boolean blocking;
		final int scrollX, scrollY;

		Values(Widget w)
		{
			parent = w.getParent();
			x = w.getRelativeX();
			y = w.getRelativeY();
			width = w.getWidth();
			height = w.getHeight();
			originalWidth = w.getOriginalWidth();
			originalHeight = w.getOriginalHeight();
			widthMode = w.getWidthMode();
			heightMode = w.getHeightMode();
			scrollX = w.getScrollX();
			scrollY = w.getScrollY();
			hidden = w.isSelfHidden();
			blocking = w.getNoClickThrough();
		}

		boolean matches(Widget w)
		{
			return parent == w.getParent() && x == w.getRelativeX() && y == w.getRelativeY()
				&& width == w.getWidth() && height == w.getHeight()
				&& originalWidth == w.getOriginalWidth() && originalHeight == w.getOriginalHeight()
				&& widthMode == w.getWidthMode() && heightMode == w.getHeightMode()
				&& scrollX == w.getScrollX() && scrollY == w.getScrollY()
				&& hidden == w.isSelfHidden() && blocking == w.getNoClickThrough();
		}
	}
}
