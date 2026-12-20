package com.superorbs.layout;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.nativeorbs.DetachedMinimap.SavedSpot;
import java.awt.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.overlay.Overlay;
import java.awt.Dimension;
import java.awt.Point;

/** Resolves the overlay's saved free position before RuneLite draws it. Client thread only, except for invalidation. */
public final class CanvasPlacement
{
	private final ConfigManager config;
	private final Overlay overlay;
	private final AtomicInteger pending = new AtomicInteger(1);
	private Point saved;
	private SavedSpot runeLiteSpot;
	private Anchor anchor;
	private Anchor dragAnchor;
	private String source;
	private int resolvedWidth;
	private int resolvedHeight;
	private Point resolved;
	public CanvasPlacement(ConfigManager config, Overlay overlay)
	{
		this.config = config;
		this.overlay = overlay;
	}

	public void savedPositionChanged()
	{
		pending.set(2);
	}

	public void profileChanged()
	{
		pending.set(1);
	}

	/** Reload the profile or the result of RuneLite saving a drag. Resizing never writes a position. */
	public void refresh(int width, int height)
	{
		if (config == null || width <= 0 || height <= 0)
			return;
		int update = pending.getAndSet(0);
		if (update == 0)
		{
			return;
		}
		resolvedWidth = -1;
		if (update == 1)
		{
			dragAnchor = Anchor.parse(config.getConfiguration(SuperOrbsConfig.GROUP, dragKey()));
		}
		String name = overlay.getName();
		String key = name + "CanvasAnchor";
		Point provision = config.getConfiguration("runelite", name + "_preferredLocation", Point.class);
		String mode = config.getConfiguration("runelite", name + "_origin");
		String x = config.getConfiguration("runelite", name + "_originX");
		String y = config.getConfiguration("runelite", name + "_originY");
		saved = provision;
		runeLiteSpot = SavedSpot.of(saved, mode, x, y);
		anchor = null;
		if (runeLiteSpot == null)
		{
			source = null;
			return;
		}
		var signature = saved.x + "," + saved.y + "," + mode + "," + x + "," + y;
		boolean changed = !signature.equals(source);
		source = signature;
		String stored = config.getConfiguration(SuperOrbsConfig.GROUP, key);
		if (stored != null && stored.startsWith(signature + "/"))
		{
			anchor = Anchor.parse(stored.substring(signature.length() + 1));
		}
		if (update == 2 && changed && anchor == null && (mode == null || "AUTO".equals(mode)))
		{
			var at = runeLiteSpot.at(new Dimension(width, height));
			if (at != null)
			{
				anchor = Anchor.nearest(at, overlay.getBounds().getSize(), width, height);
				config.setConfiguration(SuperOrbsConfig.GROUP, key, signature + "/" + anchor.encode());
			}
		}
	}

	/** Unclamped position belonging to the saved drag, or null while the overlay has an unsaved or widget-relative spot. */
	public Point at(int width, int height)
	{
		if (dragAnchor == null && (saved == null || !saved.equals(overlay.getPreferredLocation())))
		{
			return null;
		}
		if (resolvedWidth != width || resolvedHeight != height)
		{
			Anchor position = dragAnchor == null ? anchor : dragAnchor;
			resolved = position != null ? position.at(width, height) : runeLiteSpot.at(new Dimension(width, height));
			resolvedWidth = width;
			resolvedHeight = height;
		}
		return resolved;
	}

	public boolean hasDrag()
	{
		return dragAnchor != null;
	}

	public void saveDrag(Point at, Dimension size, int width, int height)
	{
		dragAnchor = Anchor.nearest(at, size, width, height);
		resolvedWidth = -1;
		if (config != null)
		{
			config.setConfiguration(SuperOrbsConfig.GROUP, dragKey(), dragAnchor.encode());
		}
	}

	public void resetDrag()
	{
		dragAnchor = null;
		resolvedWidth = -1;
		if (config != null)
			config.unsetConfiguration(SuperOrbsConfig.GROUP, dragKey());
	}

	/** Marks a spot saved as the face's own corner (see {@link #legacyInset}). */
	private static final String FACE = ",F";
	private String dragKey()
	{
		return overlay.getName() + "DragAnchor";
	}

	public static int clamp(int coordinate, int span, int extent)
	{
		return Math.max(0, Math.min(coordinate, span - extent));
	}

	private enum Edge
	{
		START, CENTRE, END;

		static Edge nearest(int position, int span)
		{
			int centre = span / 2;
			if (Math.abs((long) position - centre) <= Math.min(Math.abs((long) position), Math.abs((long) span - position)))
			{
				return CENTRE;
			}
			return position < centre ? START : END;
		}

		int origin(int span)
		{
			return this == START ? 0 : this == END ? span : span / 2;
		}
	}

	private static final class Anchor
	{
		private final Edge x;
		private final Edge y;
		private final int dx;
		private final int dy;

		private Anchor(Edge x, Edge y, int dx, int dy)
		{
			this.x = x;
			this.y = y;
			this.dx = dx;
			this.dy = dy;
		}

		static Anchor nearest(Point at, Dimension size, int width, int height)
		{
			Edge x = Edge.nearest(at.x + size.width / 2, width);
			Edge y = Edge.nearest(at.y + size.height / 2, height);
			return new Anchor(x, y, at.x - x.origin(width), at.y - y.origin(height));
		}

		Point at(int width, int height)
		{
			return new Point(x.origin(width) + dx, y.origin(height) + dy);
		}

		String encode()
		{
			return x + "," + y + "," + dx + "," + dy;
		}

		static Anchor parse(String stored)
		{
			var fields = stored == null ? new String[0] : stored.split(",", -1);
			if (fields.length != 4)
				return null;
			try
			{
				return new Anchor(Edge.valueOf(fields[0]), Edge.valueOf(fields[1]),
					Integer.parseInt(fields[2]), Integer.parseInt(fields[3]));
			}
			catch (IllegalArgumentException ex)
			{
				return null;
			}
		}
	}
}
