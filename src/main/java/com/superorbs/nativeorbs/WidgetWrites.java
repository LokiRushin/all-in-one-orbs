package com.superorbs.nativeorbs;

import net.runelite.api.widgets.*;

/** Client-thread count of setter calls and revalidations, including best-effort restores. */
public final class WidgetWrites
{
	private static int calls;

	private WidgetWrites()
	{
	}

	static Widget write(Widget widget)
	{
		calls++;
		return widget;
	}

	static void size(Widget w, int width, int height, int widthMode, int heightMode)
	{
		write(w).setOriginalWidth(width);
		write(w).setOriginalHeight(height);
		write(w).setWidthMode(widthMode);
		write(w).setHeightMode(heightMode);
	}

	/** A size in pixels, whatever the parent's. */
	static void size(Widget w, int width, int height)
	{
		size(w, width, height, WidgetSizeMode.ABSOLUTE, WidgetSizeMode.ABSOLUTE);
	}

	public static int count()
	{
		return calls;
	}
}
