package com.superorbs.overlay;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayPriority;

/**
 * Invisible and never movable: lies over RuneLite's own minimap overlay while we have grown the minimap container to
 * the canvas, a little smaller than that overlay.
 *
 * <p>RuneLite's minimap overlay takes the container's bounds, so in its Alt mode (OverlayRenderer) that overlay would
 * be the one under the mouse wherever no smaller overlay is: Alt-dragged or reset from anywhere on the screen, outlined
 * over the whole screen, dragging our orbs and the game's compass with it (owner live 2026-12-12; tester clips B and
 * C). RuneLite hands an Alt press to the smallest overlay under the mouse and acts on it only when it is movable; this
 * one is smaller and not movable, so such a press goes on to the game untouched, as on any empty spot. Every smaller
 * overlay (our faces, the detached minimap block, other plugins' overlays) is still the one RuneLite picks.
 */
public final class CoreMinimapShield extends Overlay
{
	/** Where to lie, on RuneLite's canvas; null while the container is its own size. Client thread writes. */
	private volatile Rectangle area;

	public CoreMinimapShield()
	{
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
		setPriority(OverlayPriority.LOW);
		setMovable(false);
		setResettable(false);
		setDragTargetable(false);
		setSnappable(false);
	}

	@Override
	public String getName()
	{
		return "SuperOrbsCoreMinimapShield";
	}

	/**
	 * The shield for RuneLite's grown minimap overlay of these bounds: its part on the canvas, kept strictly smaller
	 * than the overlay (RuneLite keeps the later of two equal hovered overlays, so equal would not be enough).
	 *
	 * @return null when there is nothing to cover
	 */
	public static Rectangle cover(Rectangle core, Dimension canvas)
	{
		if (core == null || canvas == null || core.isEmpty())
		{
			return null;
		}
		Rectangle r = core.intersection(new Rectangle(0, 0, canvas.width, canvas.height));
		if (r.isEmpty())
		{
			return null;
		}
		if ((long) r.width * r.height >= (long) core.width * core.height)
		{
			r.width--;
		}
		return r.isEmpty() ? null : r;
	}

	public void cover(Rectangle at)
	{
		Rectangle now = area;
		if (at == null ? now != null : !at.equals(now))
		{
			area = at == null ? null : new Rectangle(at);
		}
	}

	/** Test view. */
	public Rectangle area()
	{
		Rectangle a = area;
		return a == null ? null : new Rectangle(a);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Rectangle a = area;
		if (a == null)
		{
			return null;
		}
		// DYNAMIC: RuneLite takes the next frame's spot from these bounds
		getBounds().setLocation(a.x, a.y);
		return new Dimension(a.width, a.height);
	}
}
