package com.superorbs.overlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.Palette;
import com.superorbs.render.OrbState;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Optional;
import org.junit.Test;

/**
 * Owner 2026-12-13 ("the outer glow extends to other orbs a little"): a hovered bar's glow stops at the half-way line
 * of the gap to a neighbouring orb or bar, also beside the neighbour (its rail); and nothing of an orb is drawn over a
 * game tooltip widget ("the prayers hide behind the bars").
 */
public class NeighbourGlowTest
{
	private static final Rectangle HP = new Rectangle(100, 100, 36, 136);
	/** The owner's crop: the Prayer bar right under the HP bar, a 4 px gap, left edges together. */
	private static final Rectangle PRAYER = new Rectangle(100, 240, 35, 136);

	private static OrbState bar(Orb orb, OrbLook look)
	{
		return OrbState.builder().orb(orb).look(look).text("54").level(0.5).fraction(0.25)
			.ringColour(Palette.HP_LOW).discColour(Palette.HP_LOW).build();
	}

	private static BufferedImage present(Orb orb, OrbLook look, Map<Orb, Rectangle> plan, HoverSource hover)
	{
		PreparedOrb p = new PreparedOrb(orb);
		OrbState s = bar(orb, look);
		assertTrue(p.prepare(1, (o, t) -> Optional.of(s), 0, 1.0, false, true, hover, plan));
		BufferedImage img = new BufferedImage(400, 500, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			assertTrue(p.present(g, plan.get(orb), 1, 0, 0));
		}
		finally
		{
			g.dispose();
		}
		return img;
	}

	private static int alpha(BufferedImage img, int x, int y)
	{
		return img.getRGB(x, y) >>> 24;
	}

	@Test
	public void hoverGlowStopsHalfWayToTheBarBelow()
	{
		BufferedImage img = present(Orb.HP, OrbLook.BARS, Map.of(Orb.HP, HP, Orb.PRAYER, PRAYER), o -> 1);
		assertTrue("the glow is drawn beside the HP bar", alpha(img, 98, 200) > 0);
		int mid = (HP.y + HP.height + PRAYER.y + 1) / 2;
		for (int y = mid; y < PRAYER.y + 10; y++)
		{
			for (int x = 90; x < 140; x++)
			{
				assertEquals("no HP glow past the half-way line at " + x + "," + y, 0, alpha(img, x, y));
			}
		}
		// without the neighbour the glow keeps its full corner
		BufferedImage alone = present(Orb.HP, OrbLook.BARS, Map.of(Orb.HP, HP), o -> 1);
		assertTrue("alone, the glow goes round the end", alpha(alone, 98, mid) > 0);
	}

	/**
	 * The owner's saved layout (owner-layout.txt, 2026-12-13) on a 1000 x 700 canvas: bars 32 wide, rail gap 0, HP at
	 * RIGHT/BOTTOM -234:-272, Prayer -234:-136 (flush under HP), Spec -202:-304 (flat, touching HP's top-right corner).
	 */
	@Test
	public void ownerLayoutGlowsStayOnTheirOwnBar()
	{
		Rectangle hp = new Rectangle(766, 428, 32, 136);
		Rectangle pray = new Rectangle(766, 564, 32, 136);
		Rectangle spec = new Rectangle(798, 396, 100, 32);
		Map<Orb, Rectangle> plan = Map.of(Orb.HP, hp, Orb.PRAYER, pray, Orb.SPEC, spec);
		BufferedImage h = presentOwner(Orb.HP, plan);
		BufferedImage p = presentOwner(Orb.PRAYER, plan);
		assertTrue("HP glow drawn on its left", alpha(h, 764, 500) > 0);
		assertTrue("Prayer glow drawn on its left", alpha(p, 764, 620) > 0);
		for (int x = 700; x < 1000; x++)
		{
			for (int y = 564; y < 700; y++)
			{
				assertEquals("HP glow beside/over Prayer at " + x + "," + y, 0, alpha(h, x, y));
			}
			for (int y = 300; y < 564; y++)
			{
				assertEquals("Prayer glow beside/over HP at " + x + "," + y, 0, alpha(p, x, y));
			}
		}
		for (int x = 798; x < 1000; x++)
		{
			for (int y = 300; y < 428; y++)
			{
				assertEquals("HP glow over Spec's corner at " + x + "," + y, 0, alpha(h, x, y));
			}
		}
	}

	private static BufferedImage presentOwner(Orb orb, Map<Orb, Rectangle> plan)
	{
		PreparedOrb p = new PreparedOrb(orb);
		OrbState s = OrbState.builder().orb(orb).look(OrbLook.BARS).text("54").level(0.5).fraction(0.25)
			.ringColour(Palette.HP_LOW).discColour(Palette.HP_LOW).railSide(com.superorbs.model.RailSide.LEFT).railGap(0)
			.build();
		assertTrue(p.prepare(1, (o, t) -> Optional.of(s), 0, 1.0, false, true, o -> 1, plan));
		BufferedImage img = new BufferedImage(1000, 700, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			assertTrue(p.present(g, plan.get(orb), 1, 0, 0));
		}
		finally
		{
			g.dispose();
		}
		return img;
	}

	@Test
	public void roundGlowStopsHalfWayToTheOrbBeside()
	{
		Rectangle hp = new Rectangle(100, 100, 32, 32);
		Rectangle pray = new Rectangle(134, 100, 32, 32);
		BufferedImage img = present(Orb.HP, OrbLook.RINGS, Map.of(Orb.HP, hp, Orb.PRAYER, pray), o -> 1);
		for (int y = 90; y < 142; y++)
		{
			for (int x = 133; x < 140; x++)
			{
				assertEquals("no HP glow past the half-way line at " + x + "," + y, 0, alpha(img, x, y));
			}
		}
		BufferedImage alone = present(Orb.HP, OrbLook.RINGS, Map.of(Orb.HP, hp), o -> 1);
		assertTrue("alone, the glow reaches past x=133", alpha(alone, 133, 116) > 0);
	}

	@Test
	public void farNeighboursChangeNothing()
	{
		Rectangle far = new Rectangle(100, 300, 35, 136);
		BufferedImage near = present(Orb.HP, OrbLook.BARS, Map.of(Orb.HP, HP, Orb.PRAYER, far), o -> 1);
		BufferedImage alone = present(Orb.HP, OrbLook.BARS, Map.of(Orb.HP, HP), o -> 1);
		for (int y = 0; y < 500; y++)
		{
			for (int x = 0; x < 400; x++)
			{
				assertEquals(alone.getRGB(x, y), near.getRGB(x, y));
			}
		}
	}

	@Test
	public void nothingIsDrawnOverAGameTooltip()
	{
		Rectangle tip = new Rectangle(110, 150, 60, 30);
		HoverSource hover = new HoverSource()
		{
			@Override
			public int level(Orb o)
			{
				return 1;
			}

			@Override
			public Rectangle[] keepOut()
			{
				return new Rectangle[] {tip};
			}
		};
		BufferedImage img = present(Orb.HP, OrbLook.BARS, Map.of(Orb.HP, HP), hover);
		for (int y = tip.y; y < tip.y + tip.height; y++)
		{
			for (int x = tip.x; x < tip.x + tip.width; x++)
			{
				assertEquals("the tooltip stays on top at " + x + "," + y, 0, alpha(img, x, y));
			}
		}
		assertTrue("the rest of the bar is drawn", alpha(img, 120, 200) > 0);
	}
}
