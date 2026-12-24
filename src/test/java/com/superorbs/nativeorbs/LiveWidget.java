package com.superorbs.nativeorbs;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.runelite.api.widgets.Widget;

/**
 * A widget laid out by the real client's rules, where {@link Fake} is kinder than the game. Read from the
 * running game (canvas 955 x 504, Resizable - Modern, group 160):
 * <ul>
 * <li>positions and sizes come from the original values and their modes, and only a revalidate works them out;</li>
 * <li>a mounted interface's root (160:0) has no parent id: a revalidate from outside the game's own layout sizes it
 * against the CANVAS (207 x 197 became 955 x 504); only the game's layout uses the layer it is mounted in;</li>
 * <li>a forced coordinate counts per axis and only when it is not negative (the container forced to -64,-64 was at its
 * native -128,0; 160:0 forced to y -74 stayed at y 10).</li>
 * </ul>
 */
public final class LiveWidget
{
	/** Answers by hand: a mock's bookkeeping made a frame ten times slower. */
	public final Widget w = (Widget) Proxy.newProxyInstance(Widget.class.getClassLoader(), new Class<?>[] {Widget.class}, (o, m, a) -> answer(m, a));
	public String[] actions;
	public int contentType, spriteId;
	public final LiveWidget parent;
	private final Supplier<Dimension> canvas;
	private final boolean mountedRoot;
	private final List<LiveWidget> kids = new ArrayList<>();
	private int originalX, originalY, originalWidth, originalHeight, widthMode, heightMode;
	/** 0 = from the left / top, 2 = from the right / bottom */
	private int xMode, yMode;
	private int relX, relY, width, height;
	private int forcedX = -1, forcedY = -1;
	private boolean noClickThrough;
	private int opacity;
	public boolean hidden;
	public String text;
	public int id;

	/** @param align "r" right aligned, "b" bottom aligned, "f" fills its parent (sizes are then what is left free), "m" mounted root */
	public LiveWidget(Supplier<Dimension> canvas, LiveWidget parent, String align, int x, int y, int width, int height)
	{
		this.canvas = canvas;
		this.parent = parent;
		xMode = align.contains("r") ? 2 : 0;
		yMode = align.contains("b") ? 2 : 0;
		mountedRoot = align.contains("m");
		widthMode = heightMode = align.contains("f") || mountedRoot ? 1 : 0;
		originalX = x;
		originalY = y;
		originalWidth = width;
		originalHeight = height;
		if (parent != null)
			parent.kids.add(this);
	}

	private Object answer(Method m, Object[] a)
	{
		switch (m.getName())
		{
		case "equals": return w == a[0];
		case "hashCode": return System.identityHashCode(this);
		case "toString": return (id >>> 16) + ":" + (id & 0xFFFF);
		case "getId": return id;
		case "getActions": return actions;
		case "getContentType": return contentType;
		case "getSpriteId": return spriteId;
		case "getRelativeX": return relX;
		case "getRelativeY": return relY;
		case "getWidth": return width;
		case "getHeight": return height;
		case "getOriginalWidth": return originalWidth;
		case "getOriginalHeight": return originalHeight;
		case "getWidthMode": return widthMode;
		case "getHeightMode": return heightMode;
		case "getOriginalX": return originalX;
		case "getOriginalY": return originalY;
		case "getXPositionMode": return xMode;
		case "getYPositionMode": return yMode;
		case "getParent": return parent == null ? null : parent.w;
		case "getNoClickThrough": return noClickThrough;
		case "getOpacity": return opacity;
		case "getText": return text;
		case "isSelfHidden": return hidden;
		case "isHidden": return hidden || parent != null && parent.w.isHidden();
		case "getBounds": return bounds();
		case "getStaticChildren": return kids.stream().filter(k -> !k.mountedRoot).map(k -> k.w).toArray(Widget[]::new);
		case "getNestedChildren": return kids.stream().filter(k -> k.mountedRoot).map(k -> k.w).toArray(Widget[]::new);
		case "setForcedPosition":
			forcedX = (Integer) a[0];
			forcedY = (Integer) a[1];
			force();
			return null;
		case "revalidate":
			align(mountedRoot || parent == null ? canvas.get() : parent.size());
			return null;
		case "setOriginalX": originalX = (Integer) a[0]; return w;
		case "setOriginalY": originalY = (Integer) a[0]; return w;
		case "setXPositionMode": xMode = (Integer) a[0]; return w;
		case "setYPositionMode": yMode = (Integer) a[0]; return w;
		case "setOriginalWidth": originalWidth = (Integer) a[0]; return w;
		case "setOriginalHeight": originalHeight = (Integer) a[0]; return w;
		case "setWidthMode": widthMode = (Integer) a[0]; return w;
		case "setHeightMode": heightMode = (Integer) a[0]; return w;
		case "setOpacity": opacity = (Integer) a[0]; return w;
		case "setHidden": hidden = (Boolean) a[0]; return w;
		case "setNoClickThrough": noClickThrough = (Boolean) a[0]; return null;
		default:
			var t = m.getReturnType();
			return t == boolean.class ? (Object) false : t == int.class ? (Object) 0 : t == long.class ? (Object) 0L : null;
		}
	}

	private Dimension size()
	{
		return new Dimension(width, height);
	}

	private void align(Dimension in)
	{
		width = widthMode == 1 ? in.width - originalWidth : originalWidth;
		height = heightMode == 1 ? in.height - originalHeight : originalHeight;
		relX = xMode == 2 ? in.width - width - originalX : originalX;
		relY = yMode == 2 ? in.height - height - originalY : originalY;
		force();
	}

	private void force()
	{
		relX = forcedX >= 0 ? forcedX : relX;
		relY = forcedY >= 0 ? forcedY : relY;
	}

	/** The game lays this widget and everything in it out (a layout script): a mounted root gets its layer's size. */
	public void gameLayout()
	{
		align(parent == null ? canvas.get() : parent.size());
		kids.forEach(LiveWidget::gameLayout);
	}

	public Rectangle bounds()
	{
		var at = parent == null ? new Rectangle() : parent.bounds();
		return new Rectangle(at.x + relX, at.y + relY, width, height);
	}
}
