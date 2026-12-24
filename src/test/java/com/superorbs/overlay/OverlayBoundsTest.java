package com.superorbs.overlay;

import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Lane;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import com.superorbs.render.OrbState;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Optional;
import org.junit.Test;

/** Every non-transparent pixel an overlay draws lies inside the size it reports (spec: no cut-off text). */
public class OverlayBoundsTest
{
	private static final int M = 120;

	private static OrbState state(Orb o, String text, String second)
	{
		return OrbState.builder().orb(o).fraction(0.8).ringColour(Palette.HP_MID).discColour(Palette.POISON)
			.lane(Lane.POISON_HIT).laneProgress(0.7).armedHalo(true).breathing(OrbState.Breathing.RED).flickLit(true)
			.text(text).secondLine(second).build();
	}

	private static void check(java.util.function.Function<Graphics2D, Dimension> render, String what)
	{
		BufferedImage img = new BufferedImage(600, 600, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.translate(M, M);
		Dimension d = render.apply(g);
		g.dispose();
		int outside = 0;
		int drawn = 0;
		for (int y = 0; y < 600; y++)
		{
			for (int x = 0; x < 600; x++)
			{
				if ((img.getRGB(x, y) >>> 24) != 0)
				{
					drawn++;
					if (x < M || y < M || x >= M + d.width || y >= M + d.height)
					{
						outside++;
					}
				}
			}
		}
		assertTrue(what + " drew", drawn > 0);
		assertTrue(what + ": " + outside + " pixels outside " + d, outside == 0);
	}

	/** {@code allowed}: where painting may go, from the reported size (the overlay's top-left is 0,0). */
	private static void check(java.util.function.Function<Graphics2D, Dimension> render, String what,
		java.util.function.Function<Dimension, java.awt.Rectangle> allowed)
	{
		BufferedImage img = new BufferedImage(600, 600, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.translate(M, M);
		Dimension d = render.apply(g);
		g.dispose();
		java.awt.Rectangle a = allowed.apply(d);
		int outside = 0;
		int drawn = 0;
		for (int y = 0; y < 600; y++)
		{
			for (int x = 0; x < 600; x++)
			{
				if ((img.getRGB(x, y) >>> 24) != 0)
				{
					drawn++;
					if (!a.contains(x - M, y - M))
					{
						outside++;
					}
				}
			}
		}
		assertTrue(what + " drew", drawn > 0);
		assertTrue(what + ": " + outside + " pixels outside " + d, outside == 0);
	}

	@Test
	public void singleOverlayKeepsEverythingInside()
	{
		for (int pct : new int[] {60, 100, 125, 150, 200})
		{
			for (String t : new String[] {"100", "100%", "12m", "88888"})
			{
				SuperOrbsConfig cfg = mock(SuperOrbsConfig.class, CALLS_REAL_METHODS);
				doReturn(pct).when(cfg).scalePercent();
				SingleOrbOverlay ov = new SingleOrbOverlay(Orb.HP, cfg, (o, now) -> Optional.of(state(o, t, "55")));
				// RuneLite's box is the face (owner live 2026-12-12): the rim and halo lie round it, inside the
				// painted box, and the second line below
				check(ov::render, "single " + pct + "% " + t, d ->
				{
					Footprint f = ov.footprintNow();
					java.awt.Point in = f.inset();
					return new java.awt.Rectangle(-in.x, -in.y, f.boxWidth, Math.max(f.boxHeight, in.y + d.height));
				});
			}
		}
	}

	@Test
	public void groupOverlayKeepsEverythingInside()
	{
		for (int pct : new int[] {60, 100, 125, 150, 200})
		{
			for (String t : new String[] {"100", "100%", "12m", "88888"})
			{
				SuperOrbsConfig cfg = mock(SuperOrbsConfig.class, CALLS_REAL_METHODS);
				doReturn(pct).when(cfg).scalePercent();
				OrbGroupOverlay ov = new OrbGroupOverlay(cfg, (o, now) -> Optional.of(state(o, t, "55")));
				check(ov::render, "group " + pct + "% " + t);
			}
		}
	}
}
