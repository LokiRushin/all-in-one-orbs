package com.superorbs.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.awt.*;
import static java.lang.Math.*;

/** Native artwork, scaled into the same disc as the rings. */
public final class ClassicOrbArt
{
	private final BufferedImage frame;
	private final BufferedImage empty;
	private final BufferedImage fill;
	private final BufferedImage icon;
	private Color lastTint;
	private BufferedImage tintedFill, tintedEmpty;

	/** Built from exactly these images (a resource pack swapping any of them needs new art). */
	public boolean madeFrom(BufferedImage frame, BufferedImage empty, BufferedImage fill, BufferedImage icon)
	{
		return this.frame == frame && this.empty == empty && this.fill == fill && this.icon == icon;
	}

	public ClassicOrbArt(BufferedImage frame, BufferedImage empty, BufferedImage fill, BufferedImage icon)
	{
		this.frame = frame;
		this.empty = empty;
		this.fill = fill;
		this.icon = icon;
	}

	void paintGauge(Graphics2D g, int cx, int cy, int radius, OrbState state)
	{
		int gauge = gaugeRadius(radius);
		int size = 2 * gauge;
		int filled = state.solidBorder ? 0 : (int) Math.round(size * Math.max(0, Math.min(1, state.level)));
		int y = cy - gauge;
		if (state.customDisc && !state.discColour.equals(lastTint))
		{
			// Keep the native sprite's coverage and shading, replacing its base hue.
			tintedEmpty = tint(empty, OrbPainter.emptyColour(state));
			tintedFill = tint(fill, OrbPainter.shadeDisc(state.discColour));
			lastTint = state.discColour;
		}
		g.drawImage(state.customDisc ? tintedEmpty : empty, cx - gauge, y, size, size, null);
		if (filled > 0)
		{
			Shape clip = g.getClip();
			g.clipRect(cx - gauge, cy + gauge - filled, size, filled);
			g.drawImage(state.customDisc ? tintedFill : fill, cx - gauge, y, size, size, null);
			g.setClip(clip);
		}
	}

	private static BufferedImage tint(BufferedImage source, Color colour)
	{
		int w = source.getWidth();
		int h = source.getHeight();
		BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				int pixel = source.getRGB(x, y);
				int value = Math.max((pixel >> 16) & 255, Math.max((pixel >> 8) & 255, pixel & 255));
				double shade = 0.55 + 0.45 * value / 255;
				int r = (int) Math.round(colour.getRed() * shade);
				int g = (int) Math.round(colour.getGreen() * shade);
				int b = (int) Math.round(colour.getBlue() * shade);
				image.setRGB(x, y, (pixel & 0xFF000000) | (r << 16) | (g << 8) | b);
			}
		}
		return image;
	}

	static int gaugeRadius(int radius)
	{
		return (int) Math.round(radius * 26.0 / 34);
	}


	void paintFrameAndIcon(Graphics2D g, int cx, int cy, int radius)
	{
		g.drawImage(frame, cx - radius, cy - radius, 2 * radius, 2 * radius, null);
		int w = Math.max(1, (int) Math.round(icon.getWidth() * (2.0 * radius) / 34));
		int h = Math.max(1, (int) Math.round(icon.getHeight() * (2.0 * radius) / 34));
		g.drawImage(icon, cx - w / 2, cy - h / 2, w, h, null);
	}
}
