package com.superorbs.overlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.render.OrbState;
import java.awt.Rectangle;
import java.util.Map;
import java.util.Optional;
import org.junit.Test;
import com.superorbs.model.Palette;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Fable review O6: with reduced motion the low-value rim does not breathe, so a breathing orb whose state did not
 * change keeps its prepared picture instead of repainting every frame; without reduced motion it still repaints.
 */
public class PreparedOrbReuseTest
{
	private static int repaints(boolean reducedMotion)
	{
		PreparedOrb p = new PreparedOrb(Orb.HP);
		OrbState low = OrbState.builder().orb(Orb.HP).look(OrbLook.RINGS).text("12").fraction(0.37).level(0.12)
			.breathing(OrbState.Breathing.RED).build();
		Map<Orb, Rectangle> plan = Map.of(Orb.HP, new Rectangle(100, 100, 32, 32));
		for (int frame = 0; frame < 10; frame++)
		{
			assertTrue(p.prepare(frame, (o, t) -> Optional.of(low), 1000L + frame * 20L, 1.0, false, reducedMotion,
				o -> 0, plan));
		}
		return p.repaints;
	}

	@Test
	public void reducedMotionKeepsTheBreathingOrbsPicture()
	{
		assertEquals(1, repaints(true));
		assertEquals(10, repaints(false));
	}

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
}
