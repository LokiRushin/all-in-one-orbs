package com.superorbs.overlay;

import com.superorbs.model.Orb;
import com.superorbs.layout.CanvasPlacement;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Map;
import net.runelite.client.ui.overlay.Overlay;

/** What the native-orb manager needs from a ring overlay: where its rings are, and a default spot. */
public interface OrbBounds
{
	/** Canvas rectangle of each drawn disc, as of the last frame. */
	Map<Orb, Rectangle> lastBounds();

	/**
	 * Where each orb of this overlay's layout would be drawn this frame, drawn or not (an orb handed back has no ring but
	 * keeps its planned place: the plugin checks that the game's click area could sit under it before it lets it back).
	 */
	default Map<Orb, Rectangle> plannedBounds()
	{
		return lastBounds();
	}

	/** Frame number in which the orb was last presented, or a negative number when it has never drawn. */
	default long drawnFrame(Orb orb)
	{
		return -1;
	}

	/** Canvas rectangle of a label drawn beneath this orb, when present in this frame. */
	default Rectangle labelBounds(Orb orb, long frame)
	{
		return null;
	}

	/** Where the hover cue comes from (the plugin); without it nothing is drawn. */
	default void useHover(HoverSource hover)
	{
	}

	/** The look the plugin draws this frame (Bars in fixed mode falls back to Square); without it the setting is read. */
	default void useLook(java.util.function.Supplier<com.superorbs.model.OrbLook> look)
	{
	}

	/** Where the frame number comes from (the plugin); without it nothing is stamped. */
	default void useFrames(java.util.function.LongSupplier frames)
	{
	}

	/** Current settings at the last position resolved by RuneLite, ready for the next widget pass. */
	default Map<Orb, Rectangle> nextBounds()
	{
		return plannedBounds();
	}

	/** Resolve the planned position within the current canvas before putting native widgets there. */
	default Map<Orb, Rectangle> nextBounds(int canvasWidth, int canvasHeight)
	{
		return nextBounds();
	}

	default void useCanvasPlacement(CanvasPlacement placement)
	{
	}

	/** Verified native button positions for the frame being drawn. */
	default void usePlacement(java.util.function.Supplier<Map<Orb, Rectangle>> placement)
	{
	}

	/** Builds and paints an orb off-screen. Only a successful raster can take over its native widget. */
	boolean prepare(Orb orb, Map<Orb, Rectangle> plan);

	/** Presents verified rasters that the regular overlay pass skipped. Coordinates are relative to the canvas. */
	void presentMissed(java.awt.Graphics2D graphics);

	/** The native orb whose place is this overlay's default spot (the first ring goes there). */
	Orb anchorOrb();

	/**
	 * Default position: puts the first ring's centre on the given canvas point, but only while RuneLite has no saved
	 * position for this overlay (a dragged position always wins). Returns true when it set one.
	 */
	boolean placeFirstOrbAt(Point canvasCentre);

	/** Overlay top-left that puts the first ring's centre on the given canvas point, or null. */
	Point defaultLocation(Point canvasCentre);

	static boolean place(Overlay overlay, OrbBounds bounds, Point canvasCentre)
	{
		if (overlay.getPreferredLocation() != null || canvasCentre == null)
		{
			return false;
		}
		Point at = bounds.defaultLocation(canvasCentre);
		if (at == null)
		{
			return false;
		}
		overlay.setPreferredLocation(at);
		return true;
	}

	static Point at(Point centreOffset, Point canvasCentre)
	{
		if (centreOffset == null || canvasCentre == null)
		{
			return null;
		}
		return new Point(canvasCentre.x - centreOffset.x, canvasCentre.y - centreOffset.y);
	}
}
