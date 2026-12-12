/*
 * Copyright (c) 2020, Hydrox6 <ikada@protonmail.ch>
 * Copyright (c) 2026, Enriath <ikada@protonmail.ch>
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
 * Adapted for All-in-One Orbs from Quick Prayer Preview's QuickPrayerPreviewOverlay and QuickPrayerPreviewConfig
 * (Enriath / Hydrox6, BSD-2, commit db50028b): the row of quick-prayer icons shown at once while the mouse is on the
 * prayer orb, placed on the side opposite RuneLite's own tooltips or added to them.
 */
package com.superorbs.overlay;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.util.List;
import net.runelite.client.ui.overlay.components.ComponentOrientation;
import net.runelite.client.ui.overlay.components.ImageComponent;
import net.runelite.client.ui.overlay.components.PanelComponent;

/** The quick prayer preview: the chosen quick prayers' icons in a row, near the mouse on the prayer orb or bar. */
public final class QuickPrayerPreview
{
	/** Below the mouse by this much when RuneLite's tooltips go above it (upstream's UNDER_OFFSET). */
	static final int UNDER_OFFSET = 24;

	private QuickPrayerPreview()
	{
	}

	/** The row of icons; the sprite ids actually drawn (a sprite can load late) are added to {@code drawn}. */
	static PanelComponent panel(int[] spriteIds, QuickPrayerIcons icons, Color background, List<Integer> drawn)
	{
		PanelComponent panel = new PanelComponent();
		panel.setOrientation(ComponentOrientation.HORIZONTAL);
		panel.setBackgroundColor(background);
		for (int id : spriteIds)
		{
			BufferedImage img = icons.icon(id);
			if (img != null)
			{
				panel.getChildren().add(new ImageComponent(img));
				drawn.add(id);
			}
		}
		return panel;
	}

	/**
	 * Upstream's "Opposite": at the mouse, kept on the canvas, above the mouse when RuneLite's tooltips go under it
	 * and under it otherwise.
	 */
	static Point opposite(Dimension size, int mouseX, int mouseY, int canvasWidth, int canvasHeight,
		boolean runeLiteUnderCursor)
	{
		int x = Math.max(0, Math.min(canvasWidth - size.width, mouseX));
		int y = runeLiteUnderCursor
			? Math.max(0, mouseY - 2 - size.height)
			: Math.max(0, Math.min(canvasHeight - size.height, mouseY + UNDER_OFFSET));
		return new Point(x, y);
	}
}
