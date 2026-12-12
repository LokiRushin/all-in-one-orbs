package com.superorbs.overlay;

import com.superorbs.nativeorbs.DetachedMinimap;
import com.superorbs.layout.CanvasPlacement;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.function.Supplier;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * The drag handle of the detached minimap: an overlay the size of the game's minimap block that draws nothing (RuneLite
 * outlines it while Alt is held). Its saved position is where the block goes; the block follows it every frame.
 */
public class MinimapBlockOverlay extends Overlay implements DetachedMinimap.Handle
{
	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(MinimapBlockOverlay.class);

	/** last drawn state written to the debug log (only changes are logged) */
	private Rectangle lastLogged;
	private final Supplier<Dimension> size;
	/** where RuneLite last drew the handle (it sets the bounds' location before calling render) */
	private volatile Point drawn;
	private CanvasPlacement canvasPlacement;
	private Point displayLocation;

	public void useCanvasPlacement(CanvasPlacement placement)
	{
		canvasPlacement = placement;
	}

	@Override
	public Point savedCanvasLocation(Dimension canvas)
	{
		return canvasPlacement == null ? null : canvasPlacement.at(canvas.width, canvas.height);
	}

	@Override
	public void setDisplayLocation(Point location)
	{
		displayLocation = location;
	}

	public MinimapBlockOverlay(Supplier<Dimension> size)
	{
		this.size = size;
		setPosition(OverlayPosition.DETACHED);
		// drawn after RuneLite's own minimap overlay (under the widgets): on equal size the later one is picked to drag
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(true);
	}

	@Override
	public String getName()
	{
		return "SuperOrbsMinimap";
	}

	@Override
	public Point drawnLocation()
	{
		return drawn;
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		Rectangle b = getBounds();
		drawn = b == null ? null : b.getLocation();
		Dimension d = size.get();
		if (b != null && d != null && displayLocation != null)
		{
			b.setLocation(displayLocation);
		}
		if (log.isDebugEnabled())
		{
			Rectangle now = new Rectangle(drawn == null ? new Point() : drawn, d == null ? new Dimension() : d);
			if (!now.equals(lastLogged))
			{
				lastLogged = now;
				log.debug("Detached minimap handle drawn at {} size {} (preferred {})", drawn, d, getPreferredLocation());
			}
		}
		return d == null ? null : new Dimension(d);
	}
}
