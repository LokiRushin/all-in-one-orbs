package com.superorbs.nativeorbs;

import net.runelite.api.widgets.Widget;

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

	public static int count()
	{
		return calls;
	}
}
