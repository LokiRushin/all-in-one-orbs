package com.superorbs.layout;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.nativeorbs.DetachedMinimap.SavedSpot;
import java.awt.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.overlay.Overlay;

/** Resolves the overlay's saved free position before RuneLite draws it. Client thread only, except for invalidation. */
public final class CanvasPlacement
{
	private final ConfigManager config;
	private final Overlay overlay;
	/** What the next refresh reloads: the profile (our drag anchor and all) and / or RuneLite's saved spot. */
	private static final int PROFILE = 1;
	private static final int SAVED = 2;
	private final AtomicInteger pending = new AtomicInteger(PROFILE);
	private Point saved;
	private SavedSpot runeLiteSpot;
	private Anchor anchor;
	private Anchor dragAnchor;
	private String source;
	private int resolvedWidth;
	private int resolvedHeight;
	private Point resolved;
	/**
	 * Set for an overlay whose RuneLite box is its face (a single ring or bar, owner live 2026-12-12): spots saved
	 * before that were the painted box's corner, this far up and left of the face; they are read as such.
	 */
	private Supplier<Point> legacyInset;
	private boolean anchorIsFace;
	private boolean dragIsFace;
	private Point resolvedInset;
	public CanvasPlacement(ConfigManager config, Overlay overlay)
	{
		this.config = config;
		this.overlay = overlay;
	}

	public CanvasPlacement legacyInset(Supplier<Point> inset)
	{
		legacyInset = inset;
		return this;
	}

	public void savedPositionChanged()
	{
		// a profile load still waiting (1) is kept: both are done at the next refresh
		pending.accumulateAndGet(SAVED, (was, add) -> was | add);
	}

	public void profileChanged()
	{
		pending.accumulateAndGet(PROFILE, (was, add) -> was | add);
	}

	/** Reload the profile or the result of RuneLite saving a drag. Resizing never writes a position. */
	public void refresh(int width, int height)
	{
		if (config == null || width <= 0 || height <= 0)
			return;
		int update = pending.getAndSet(0);
		if (update == 0)
			return;
		resolvedWidth = -1;
		if ((update & PROFILE) != 0)
		{
			loads++;
			String drag = config.getConfiguration(SuperOrbsConfig.GROUP, dragKey());
			dragIsFace = drag != null && drag.endsWith(FACE);
			dragAnchor = Anchor.parse(dragIsFace ? drag.substring(0, drag.length() - FACE.length()) : drag);
		}
		var name = overlay.getName();
		var key = name + "CanvasAnchor";
		Point provision = config.getConfiguration("runelite", name + "_preferredLocation", Point.class);
		String mode = config.getConfiguration("runelite", name + "_origin");
		String x = config.getConfiguration("runelite", name + "_originX");
		String y = config.getConfiguration("runelite", name + "_originY");
		saved = provision;
		runeLiteSpot = SavedSpot.of(saved, mode, x, y);
		anchor = null;
		anchorIsFace = true;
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
			var a = stored.substring(signature.length() + 1);
			anchorIsFace = a.endsWith(FACE);
			anchor = Anchor.parse(anchorIsFace ? a.substring(0, a.length() - FACE.length()) : a);
		}
		if ((update & SAVED) != 0 && changed && anchor == null && (mode == null || "AUTO".equals(mode)))
		{
			var at = runeLiteSpot.at(new Dimension(width, height));
			if (at != null)
			{
				anchor = Anchor.nearest(at, overlay.getBounds().getSize(), width, height);
				anchorIsFace = true;
				config.setConfiguration(SuperOrbsConfig.GROUP, key, signature + "/" + anchor.encode() + (legacyInset != null ? FACE : ""));
			}
		}
	}

	/** Unclamped position belonging to the saved drag, or null while the overlay has an unsaved or widget-relative spot. */
	public Point at(int width, int height)
	{
		if (dragAnchor == null && (saved == null || !saved.equals(overlay.getPreferredLocation())))
			return null;
		var in = legacyInset == null ? null : legacyInset.get();
		if (resolvedWidth != width || resolvedHeight != height || !java.util.Objects.equals(in, resolvedInset))
		{
			resolvedInset = in;
			var position = dragAnchor == null ? anchor : dragAnchor;
			resolved = position != null ? position.at(width, height) : runeLiteSpot.at(new Dimension(width, height));
			boolean face = dragAnchor != null ? dragIsFace : position == null || anchorIsFace;
			if (resolved != null && in != null && !face)
				resolved = new Point(resolved.x + in.x, resolved.y + in.y);
			resolvedWidth = width;
			resolvedHeight = height;
		}
		return resolved;
	}

	public boolean hasLegacyDrag()
	{
		return dragAnchor != null && !dragIsFace;
	}

	public boolean hasDrag()
	{
		return dragAnchor != null;
	}

	public void saveDrag(Point at, Dimension size, int width, int height)
	{
		dragAnchor = Anchor.nearest(at, size, width, height);
		storeDrag();
	}

	private void storeDrag()
	{
		dragIsFace = true;
		resolvedWidth = -1;
		if (config != null)
		{
			config.setConfiguration(SuperOrbsConfig.GROUP, dragKey(), dragAnchor.encode() + (legacyInset != null ? FACE : ""));
		}
	}

	/** Counts profile loads of the drag anchors (all overlays): saved spots may have changed. */
	public static volatile int loads;

	/**
	 * The canvas edge the saved drag (a face's own corner) hangs on along one axis: 0 start, 1 centre, 2 end; -1 for
	 * no drag or one saved as the painted box's corner (the published build's, left as it places them).
	 */
	public int dragEdge(boolean vertical)
	{
		return dragAnchor == null || !dragIsFace ? -1 : (vertical ? dragAnchor.y : dragAnchor.x).ordinal();
	}

	/**
	 * Whether RuneLite's saved spot of this overlay was saved on a canvas this wide (or high): the spot and the canvas
	 * anchor stored with it name the same point there and not on other sizes. Never true when both hang on the same
	 * edge (they agree everywhere, which tells nothing).
	 */
	public boolean savedAt(int size, boolean vertical)
	{
		return off(size, vertical) == 0 && off(size + 2, vertical) != 0;
	}

	private int off(int size, boolean vertical)
	{
		var at = anchor == null || runeLiteSpot == null ? null : runeLiteSpot.at(new Dimension(size, size));
		if (at == null)
			return 1;
		var own = anchor.at(size, size);
		return vertical ? at.y - own.y : at.x - own.x;
	}

	/** Hangs the saved drag on another edge along one axis, keeping its spot on this canvas (and saves it). */
	public void reanchor(boolean vertical, int edge, int width, int height)
	{
		var at = dragAnchor.at(width, height);
		var e = Edge.values()[edge];
		dragAnchor = vertical ? new Anchor(dragAnchor.x, e, dragAnchor.dx, at.y - e.origin(height))
							  : new Anchor(e, dragAnchor.y, at.x - e.origin(width), dragAnchor.dy);
		storeDrag();
	}

	public void saveResize(java.awt.Rectangle face, int width, int height)
	{
		var at = face.getLocation();
		saveDrag(at, face.getSize(), width, height);
		if (config == null)
			return;
		var name = overlay.getName();
		String mode = config.getConfiguration("runelite", name + "_origin");
		String x = config.getConfiguration("runelite", name + "_originX");
		String y = config.getConfiguration("runelite", name + "_originY");
		var origin = SavedSpot.of(new Point(), mode, x, y).at(new Dimension(width, height));
		if (origin != null)
		{
			var pref = new Point(at.x - origin.x, at.y - origin.y);
			overlay.setPreferredLocation(pref);
			var signature = pref.x + "," + pref.y + "," + mode + "," + x + "," + y;
			config.setConfiguration(SuperOrbsConfig.GROUP, name + "CanvasAnchor",
									signature + "/" + dragAnchor.encode() + FACE);
		}
	}

	public void resetDrag()
	{
		dragAnchor = null;
		resolvedWidth = -1;
		if (config != null)
			config.unsetConfiguration(SuperOrbsConfig.GROUP, dragKey());
	}

	/**
	 * RuneLite's spot of this overlay is moved once from the painted box's corner to the face's (by {@code inset}): a
	 * canvas anchor stored for the old spot is carried over to the new one, moved by the same inset, so the face keeps
	 * its pixels at every canvas size.
	 */
	public void legacySpotMoved(Point was, Point now, Point inset)
	{
		if (config == null || was == null || now == null || inset == null)
			return;
		var name = overlay.getName();
		String mode = config.getConfiguration("runelite", name + "_origin");
		String x = config.getConfiguration("runelite", name + "_originX");
		String y = config.getConfiguration("runelite", name + "_originY");
		var tail = "," + mode + "," + x + "," + y;
		var key = name + "CanvasAnchor";
		String stored = config.getConfiguration(SuperOrbsConfig.GROUP, key);
		var old = was.x + "," + was.y + tail + "/";
		if (stored == null || !stored.startsWith(old) || stored.endsWith(FACE))
			return;
		var a = Anchor.parse(stored.substring(old.length()));
		if (a == null)
			return;
		var moved = new Anchor(a.x, a.y, a.dx + inset.x, a.dy + inset.y);
		config.setConfiguration(SuperOrbsConfig.GROUP, key, now.x + "," + now.y + tail + "/" + moved.encode() + FACE);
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
