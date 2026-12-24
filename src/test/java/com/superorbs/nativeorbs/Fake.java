package com.superorbs.nativeorbs;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Rectangle;
import net.runelite.api.Point;
import net.runelite.api.widgets.Widget;

/** A Mockito widget that behaves like the game's: forced positions move it, restoring (-1,-1) puts it back. */
public final class Fake
{
	/** Long runs (the soak test) set this: a stub-only mock does not record invocations, so memory stays flat. */
	public static boolean stubOnly;

	/** A cost test sets this: its own plain widget instead of a mock, so the harness costs next to nothing. */
	public static java.util.function.Function<Fake, Widget> factory;

	public final Widget w = factory != null ? factory.apply(this) : stubOnly ? mock(Widget.class, org.mockito.Mockito.withSettings().stubOnly()) : mock(Widget.class);
	public final Fake parent;
	public int homeRelX;
	public int homeRelY;
	public int relX;
	public int relY;
	public int width;
	public int height;
	/** The game's original width setting when it differs from the computed width (relative size modes); null = same. */
	public Integer origW;
	public int widthMode;
	public int heightMode;
	public boolean noClickThrough;
	public int opacity;
	public boolean hidden;
	/** Another plugin pins this widget: forced positions are ignored while set. */
	public boolean stuck;
	public String text;
	public Widget[] children;

	public Fake(Fake parent, int canvasX, int canvasY, int width, int height)
	{
		this.parent = parent;
		this.homeRelX = canvasX - (parent == null ? 0 : parent.canvasX());
		this.homeRelY = canvasY - (parent == null ? 0 : parent.canvasY());
		this.relX = homeRelX;
		this.relY = homeRelY;
		this.width = width;
		this.height = height;
		if (factory != null)
			return;
		when(w.getRelativeX()).thenAnswer(i -> relX);
		when(w.getRelativeY()).thenAnswer(i -> relY);
		when(w.getWidth()).thenAnswer(i -> this.width);
		when(w.getHeight()).thenAnswer(i -> this.height);
		when(w.getOriginalWidth()).thenAnswer(i -> origW != null ? origW : this.width);
		when(w.getOriginalHeight()).thenAnswer(i -> this.height);
		when(w.getWidthMode()).thenAnswer(i -> widthMode);
		when(w.getHeightMode()).thenAnswer(i -> heightMode);
		when(w.getParent()).thenReturn(parent == null ? null : parent.w);
		when(w.getNoClickThrough()).thenAnswer(i -> noClickThrough);
		when(w.getText()).thenAnswer(i -> text);
		when(w.getOpacity()).thenAnswer(i -> opacity);
		when(w.isHidden()).thenAnswer(i -> hidden || (parent != null && parent.w.isHidden()));
		when(w.isSelfHidden()).thenAnswer(i -> hidden);
		when(w.getCanvasLocation()).thenAnswer(i -> new Point(canvasX(), canvasY()));
		when(w.getBounds()).thenAnswer(i -> new Rectangle(canvasX(), canvasY(), this.width, this.height));
		when(w.getDynamicChildren()).thenAnswer(i -> children);
		doAnswer(i ->
		{
			int x = i.getArgument(0);
			int y = i.getArgument(1);
			if (stuck)
			{
				return null;
			}
			if (x == -1 && y == -1)
			{
				relX = homeRelX;
				relY = homeRelY;
			}
			else
			{
				relX = x;
				relY = y;
			}
			return null;
		}).when(w).setForcedPosition(anyInt(), anyInt());
		doAnswer(i ->
		{
			int v = i.getArgument(0);
			if (origW != null)
			{
				origW = v;
			}
			this.width = origW != null && widthMode == 1 && parent != null ? parent.width - v : v; // MINUS: box width minus the setting
			return null;
		}).when(w).setOriginalWidth(anyInt());
		doAnswer(i ->
		{
			this.height = i.getArgument(0);
			return null;
		}).when(w).setOriginalHeight(anyInt());
		doAnswer(i ->
		{
			widthMode = i.getArgument(0);
			if (origW != null)
			{
				this.width = widthMode == 1 && parent != null ? parent.width - origW : origW;
			}
			return null;
		}).when(w).setWidthMode(anyInt());
		doAnswer(i ->
		{
			heightMode = i.getArgument(0);
			return null;
		}).when(w).setHeightMode(anyInt());
		doAnswer(i ->
		{
			noClickThrough = i.getArgument(0);
			return null;
		}).when(w).setNoClickThrough(anyBoolean());
		doAnswer(i ->
		{
			opacity = i.getArgument(0);
			return null;
		}).when(w).setOpacity(anyInt());
		doAnswer(i ->
		{
			hidden = i.getArgument(0);
			return null;
		}).when(w).setHidden(anyBoolean());
	}

	/** The game sizes this widget relative to its parent: width = parent width - {@code original} (mode MINUS). */
	public void relativeWidth(int original)
	{
		origW = original;
		widthMode = 1;
		width = parent.width - original;
	}

	public int canvasX()
	{
		return relX + (parent == null ? 0 : parent.canvasX());
	}

	public int canvasY()
	{
		return relY + (parent == null ? 0 : parent.canvasY());
	}
}
