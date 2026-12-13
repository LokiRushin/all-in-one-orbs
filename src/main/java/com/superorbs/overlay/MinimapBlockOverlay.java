/*
 * Copyright (c) 2018, Tomas Slusny <slusnucky@gmail.com>
 * Copyright (c) 2025, its-cue
 * Copyright (c) 2025, Richardant
 * Copyright (c) 2016-2017, Adam <Adam@sigterm.info>
 * Copyright (c) 2026, Frederick Campbell
 * Copyright (c) 2026, wukuna
 * Copyright (c) 2025, cue <https://github.com/its-cue>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 * Adapted for All-in-One Orbs from RuneLite's WidgetOverlay (Tomas Slusny) as seen through Compact Orbs'
 * DetachedMinimap (BSD-2, cue): a movable overlay the size of the minimap block whose saved position the block
 * follows. See DetachedMinimap for the rest of the detached-minimap sources.
 */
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
		// owner 2026-12-13: this plugin's own Alt-drag moves the block. RuneLite's snap corners would drop the handle's
		// spot on a release in a corner (preferred position instead of location) and the block jumped back home.
		setSnappable(false);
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
