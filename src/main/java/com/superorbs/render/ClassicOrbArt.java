package com.superorbs.render;

import java.awt.*;
import java.awt.image.BufferedImage;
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
		int filled = state.solidBorder ? 0 : (int) round(size * max(0, min(1, state.level)));
		int y = cy - gauge;
		if (state.customDisc && !state.discColour.equals(lastTint))
		{
			// Keep the native sprite's coverage and shading, replacing its base hue.
			tintedEmpty = tint(empty, OrbPainter.mix(state.discColour, Color.BLACK, 0.90));
			tintedFill = tint(fill, OrbPainter.shadeDisc(state.discColour));
			lastTint = state.discColour;
		}
		// a little larger, or the enlarged sprites leave holes between the gauge and its frame
		g.drawImage(state.customDisc ? tintedEmpty : empty, cx - gauge - 1, y - 1, size + 2, size + 2, null);
		if (filled > 0)
		{
			var clip = g.getClip();
			g.clipRect(cx - gauge, cy + gauge - filled, size, filled);
			var image = state.customDisc ? tintedFill : fill;
			if (state.pulse > 0)
			{
				var lit = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
				var brush = lit.createGraphics();
				brush.drawImage(image, 0, 0, size, size, null);
				brush.setComposite(AlphaComposite.SrcAtop.derive((float) state.pulse));
				brush.setColor(Color.WHITE);
				brush.fillRect(0, 0, size, size);
				brush.dispose();
				image = lit;
			}
			g.drawImage(image, cx - gauge, y, size, size, null);
			g.setClip(clip);
		}
	}

	private static BufferedImage tint(BufferedImage source, Color colour)
	{
		int w = source.getWidth();
		int h = source.getHeight();
		var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				int pixel = source.getRGB(x, y);
				int value = max((pixel >> 16) & 255, max((pixel >> 8) & 255, pixel & 255));
				double shade = 0.55 + 0.45 * value / 255;
				int r = (int) round(colour.getRed() * shade);
				int g = (int) round(colour.getGreen() * shade);
				int b = (int) round(colour.getBlue() * shade);
				image.setRGB(x, y, (pixel & 0xFF000000) | (r << 16) | (g << 8) | b);
			}
		}
		return image;
	}

	static int gaugeRadius(int radius)
	{
		return (int) round(radius * 26.0 / 34);
	}


	void paintFrameAndIcon(Graphics2D g, int cx, int cy, int radius, OrbState s)
	{
		g.drawImage(frame, cx - radius, cy - radius, 2 * radius, 2 * radius, null);
		int w = max(1, (int) round(icon.getWidth() * (2.0 * radius) / 34));
		int h = max(1, (int) round(icon.getHeight() * (2.0 * radius) / 34));
		if (!s.text.isEmpty())
			g.setComposite(OrbPainter.iconStrength(s));
		g.drawImage(icon, cx - w / 2, cy - h / 2, w, h, null);
		g.setComposite(AlphaComposite.SrcOver);
	}
}
