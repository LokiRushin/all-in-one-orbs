package com.superorbs.nativeorbs;

import net.runelite.api.widgets.Widget;
import static com.superorbs.nativeorbs.WidgetWrites.*;

/**
 * What the game had for a widget before we touched it: its own settings, never the pixels worked out from them. Everything
 * that is moved or sized is given back from one of these; each setter alone, as one that throws must not stop the rest.
 */
final class GameValues
{
	private final int x, y, xMode, yMode, width, height, widthMode, heightMode;
	private final boolean noClickThrough;

	GameValues(Widget w)
	{
		x = w.getOriginalX();
		y = w.getOriginalY();
		xMode = w.getXPositionMode();
		yMode = w.getYPositionMode();
		width = w.getOriginalWidth();
		height = w.getOriginalHeight();
		widthMode = w.getWidthMode();
		heightMode = w.getHeightMode();
		noClickThrough = w.getNoClickThrough();
	}

	void restorePlace(Widget w)
	{
		position(w, x, y, xMode, yMode);
	}

	void restoreSize(Widget w)
	{
		size(w, width, height, widthMode, heightMode);
	}

	void restoreClicks(Widget w)
	{
		write(w).setNoClickThrough(noClickThrough);
	}
}
