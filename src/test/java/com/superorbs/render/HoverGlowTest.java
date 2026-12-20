package com.superorbs.render;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.Palette;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import org.junit.Test;

public class HoverGlowTest
{
	private static final int CENTRE = 64;
	private static final int SIZE = 2 * CENTRE;

	@Test
	public void mapControlsNeverDrawHoverGlow()
	{
		for (OrbLook look : OrbLook.values())
		{
			for (Orb orb : Orb.MAP_CONTROLS)
			{
				OrbState state = OrbState.builder().orb(orb).look(look)
					.icon(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)).ringColour(Palette.PRAYER).build();
				int[] base = paint(state, 1, 0, true).getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
				for (int level = 1; level <= 3; level++)
				{
					BufferedImage hovered = paint(state, 1, level, true);
					assertArrayEquals(look + " " + orb + " level " + level, base,
						hovered.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE));
				}
			}
		}
	}

	@Test
	public void glowFollowsEveryLookOutsideItsFootprintWithTwoStrengths()
	{
		for (OrbLook look : OrbLook.values())
		{
			OrbState state = state(look);
			int radius = OrbPainter.radius(1);
			BufferedImage base = paint(state, 1, 0, true);
			BufferedImage hover = paint(state, 1, 1, true);
			BufferedImage live = paint(state, 1, 2, true);
			Rectangle footprint = new Rectangle(CENTRE - radius, CENTRE - radius, 2 * radius, 2 * radius);
			for (int y = 0; y < SIZE; y++)
			{
				for (int x = 0; x < SIZE; x++)
				{
					if (state.shape.containsPixel(footprint, x, y, radius))
					{
						assertEquals(look.toString(), base.getRGB(x, y), hover.getRGB(x, y));
						assertEquals(look.toString(), base.getRGB(x, y), live.getRGB(x, y));
					}
				}
			}
			int near = live.getRGB(CENTRE + radius, CENTRE);
			int far = live.getRGB(CENTRE + radius + 3, CENTRE);
			assertTrue((near >>> 24) > (far >>> 24) && (far >>> 24) > 0);
			assertEquals(0, live.getRGB(CENTRE + radius + 5, CENTRE));
			assertTrue((near >>> 24) > (hover.getRGB(CENTRE + radius, CENTRE) >>> 24));
			assertEquals(Palette.PRAYER.getRed(), new Color(near, true).getRed(), 2.0);
			assertEquals(Palette.PRAYER.getBlue(), new Color(near, true).getBlue(), 2.0);
			int corner = live.getRGB(CENTRE + radius, CENTRE + radius) >>> 24;
			assertEquals(look == OrbLook.SQUARE || look == OrbLook.BARS, corner >= (near >>> 24) - 4);
			assertEquals("no animation or change in reduced motion", live.getRGB(CENTRE + radius, CENTRE),
				paint(state, 1, 2, false).getRGB(CENTRE + radius, CENTRE));
		}
	}

	@Test
	public void enlargedOrbsShowOnlyAFaintLiveSpotAndGlowScales()
	{
		for (OrbLook look : OrbLook.values())
		{
			OrbState state = state(look);
			BufferedImage base = paint(state, 2, 0, true);
			BufferedImage hover = paint(state, 2, 1, true);
			BufferedImage live = paint(state, 2, 2, true);
			int x = CENTRE;
			int y = CENTRE - OrbPainter.LIVE_SPOT_H / 2;
			assertNotEquals(base.getRGB(x, y), hover.getRGB(x, y));
			assertEquals(hover.getRGB(x, y), live.getRGB(x, y));
			assertEquals(base.getRGB(CENTRE, CENTRE), live.getRGB(CENTRE, CENTRE));
			Color before = new Color(base.getRGB(x, y), true);
			Color after = new Color(live.getRGB(x, y), true);
			assertEquals(before.getRed() + (255 - before.getRed()) * 40 / 255.0, after.getRed(), 2.0);
			assertTrue((live.getRGB(CENTRE + OrbPainter.radius(2) + 6, CENTRE) >>> 24) > 0);
			assertEquals(0, live.getRGB(CENTRE + OrbPainter.radius(2) + 9, CENTRE));
		}
	}

	private static OrbState state(OrbLook look)
	{
		OrbState.Builder builder = OrbState.builder().orb(Orb.PRAYER).look(look)
			.ringColour(Palette.PRAYER).discColour(Palette.PRAYER).fraction(1).level(1);
		if (look == OrbLook.CLASSIC)
		{
			BufferedImage sprite = new BufferedImage(26, 26, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = sprite.createGraphics();
			g.setColor(Palette.PRAYER);
			g.fillRect(0, 0, 26, 26);
			g.dispose();
			builder.classicArt(new ClassicOrbArt(sprite, sprite, sprite, sprite));
		}
		return builder.build();
	}

	private static BufferedImage paint(OrbState state, double scale, int hover, boolean reducedMotion)
	{
		BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		OrbPainter.paintHoverGlow(g, state, CENTRE, CENTRE, scale, hover);
		OrbPainter.paint(g, state, CENTRE, CENTRE, scale, 0, reducedMotion);
		OrbPainter.paintLiveSpot(g, CENTRE, CENTRE, scale, hover, state.shape);
		g.dispose();
		return image;
	}
}
