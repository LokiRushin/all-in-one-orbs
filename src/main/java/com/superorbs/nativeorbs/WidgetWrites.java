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

	/** Back to the game's own place, which the next revalidate works out. */
	static void unforce(Widget w)
	{
		write(w).setForcedPosition(-1, -1);
	}

	/** The client ignores a negative forced coordinate, so the widget's own position (from the top left) says it too. */
	static void force(Widget w, int x, int y)
	{
		if (x < 0 || y < 0)
			position(w, x, y, 0, 0);
		write(w).setForcedPosition(x, y);
	}

	static void position(Widget w, int x, int y, int xMode, int yMode)
	{
		write(w).setOriginalX(x);
		write(w).setOriginalY(y);
		write(w).setXPositionMode(xMode);
		write(w).setYPositionMode(yMode);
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
