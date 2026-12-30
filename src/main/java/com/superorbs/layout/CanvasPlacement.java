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
	private static final String RUNELITE = "runelite";
	/** What the next refresh reloads: the profile (our drag anchor and all) and / or RuneLite's saved spot. */
	private static final int PROFILE = 1, SAVED = 2;
	private final ConfigManager config;
	private final Overlay overlay;
	private final AtomicInteger pending = new AtomicInteger(PROFILE);
	private Point saved;
	private SavedSpot runeLiteSpot;
	/** The canvas edges RuneLite's saved spot and our own drag hang on (null = none). */
	private Anchor anchor, dragAnchor;
	private String source;
	private int resolvedWidth, resolvedHeight;
	private Point resolved, resolvedInset;
	/**
	 * Set for an overlay whose RuneLite box is its face (a single ring or bar): spots saved before that were the painted
	 * box's corner, this far up and left of the face, and are read as such.
	 */
	private Supplier<Point> legacyInset;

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
			dragAnchor = Anchor.parse(config.getConfiguration(SuperOrbsConfig.GROUP, dragKey()));
		}
		saved = config.getConfiguration(RUNELITE, overlay.getName() + "_preferredLocation", Point.class);
		var origin = origin();
		runeLiteSpot = SavedSpot.of(saved, origin[0], origin[1], origin[2]);
		anchor = null;
		if (runeLiteSpot == null)
		{
			source = null;
			return;
		}
		var signature = signature(saved, origin);
		boolean changed = !signature.equals(source);
		source = signature;
		String stored = config.getConfiguration(SuperOrbsConfig.GROUP, anchorKey());
		if (stored != null && stored.startsWith(signature))
			anchor = Anchor.parse(stored.substring(signature.length()));
		if ((update & SAVED) != 0 && changed && anchor == null && (origin[0] == null || "AUTO".equals(origin[0])))
		{
			var at = runeLiteSpot.at(new Dimension(width, height));
			if (at != null)
			{
				anchor = Anchor.nearest(at, overlay.getBounds().getSize(), width, height);
				config.setConfiguration(SuperOrbsConfig.GROUP, anchorKey(), signature + anchor.encode(legacyInset != null));
			}
		}
	}

	/** RuneLite's origin of the saved spot: its mode, then the horizontal and the vertical one. */
	private String[] origin()
	{
		var name = overlay.getName();
		return new String[] {config.getConfiguration(RUNELITE, name + "_origin"), config.getConfiguration(RUNELITE, name + "_originX"),
			config.getConfiguration(RUNELITE, name + "_originY")};
	}

	/** Names the saved spot an anchor belongs to: an anchor stored for another one is out of date. */
	private static String signature(Point saved, String[] origin)
	{
		return saved.x + "," + saved.y + "," + String.join(",", origin) + "/";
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
			if (resolved != null && in != null && position != null && !position.face)
				resolved.translate(in.x, in.y);
			resolvedWidth = width;
			resolvedHeight = height;
		}
		return resolved;
	}

	public boolean hasLegacyDrag()
	{
		return dragAnchor != null && !dragAnchor.face;
	}

	public boolean hasDrag()
	{
		return dragAnchor != null;
	}

	public void saveDrag(Point at, Dimension size, int width, int height)
	{
		storeDrag(Anchor.nearest(at, size, width, height));
	}

	private void storeDrag(Anchor drag)
	{
		dragAnchor = drag;
		resolvedWidth = -1;
		if (config != null)
			config.setConfiguration(SuperOrbsConfig.GROUP, dragKey(), drag.encode(legacyInset != null));
	}

	/** Counts profile loads of the drag anchors (all overlays): saved spots may have changed. */
	public static volatile int loads;

	/**
	 * The canvas edge the saved drag (a face's own corner) hangs on along one axis: 0 start, 1 centre, 2 end; -1 for
	 * no drag or one saved as the painted box's corner (the published build's, left as it places them).
	 */
	public int dragEdge(boolean vertical)
	{
		return dragAnchor == null || !dragAnchor.face ? -1 : (vertical ? dragAnchor.y : dragAnchor.x).ordinal();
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
		storeDrag(vertical ? new Anchor(dragAnchor.x, e, dragAnchor.dx, at.y - e.origin(height), true)
						   : new Anchor(e, dragAnchor.y, at.x - e.origin(width), dragAnchor.dy, true));
	}

	public void saveResize(Rectangle face, int width, int height)
	{
		var at = face.getLocation();
		saveDrag(at, face.getSize(), width, height);
		if (config == null)
			return;
		var origin = origin();
		var zero = SavedSpot.of(new Point(), origin[0], origin[1], origin[2]).at(new Dimension(width, height));
		if (zero != null)
		{
			var pref = new Point(at.x - zero.x, at.y - zero.y);
			overlay.setPreferredLocation(pref);
			config.setConfiguration(SuperOrbsConfig.GROUP, anchorKey(), signature(pref, origin) + dragAnchor.encode(true));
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
		var origin = origin();
		String stored = config.getConfiguration(SuperOrbsConfig.GROUP, anchorKey());
		var old = signature(was, origin);
		var a = stored == null || !stored.startsWith(old) ? null : Anchor.parse(stored.substring(old.length()));
		if (a != null && !a.face)
			config.setConfiguration(SuperOrbsConfig.GROUP, anchorKey(), signature(now, origin) + new Anchor(a.x, a.y, a.dx + inset.x, a.dy + inset.y, true).encode(true));
	}

	private String anchorKey()
	{
		return overlay.getName() + "CanvasAnchor";
	}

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
		/** Marks a spot saved as the face's own corner (see {@link #legacyInset}). */
		private static final String FACE = ",F";
		private final Edge x, y;
		private final int dx, dy;
		private final boolean face;

		private Anchor(Edge x, Edge y, int dx, int dy, boolean face)
		{
			this.x = x;
			this.y = y;
			this.dx = dx;
			this.dy = dy;
			this.face = face;
		}

		static Anchor nearest(Point at, Dimension size, int width, int height)
		{
			Edge x = Edge.nearest(at.x + size.width / 2, width);
			Edge y = Edge.nearest(at.y + size.height / 2, height);
			return new Anchor(x, y, at.x - x.origin(width), at.y - y.origin(height), true);
		}

		Point at(int width, int height)
		{
			return new Point(x.origin(width) + dx, y.origin(height) + dy);
		}

		String encode(boolean marked)
		{
			return x + "," + y + "," + dx + "," + dy + (marked ? FACE : "");
		}

		/** Null for nothing stored or anything unreadable. */
		static Anchor parse(String stored)
		{
			boolean face = stored != null && stored.endsWith(FACE);
			var fields = stored == null ? new String[0] : (face ? stored.substring(0, stored.length() - FACE.length()) : stored).split(",", -1);
			if (fields.length != 4)
				return null;
			try
			{
				return new Anchor(Edge.valueOf(fields[0]), Edge.valueOf(fields[1]), Integer.parseInt(fields[2]), Integer.parseInt(fields[3]), face);
			}
			catch (IllegalArgumentException ex)
			{
				return null;
			}
		}
	}
}
