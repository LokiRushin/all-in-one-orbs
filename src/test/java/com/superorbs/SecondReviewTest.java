package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.ClickGuard;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Canvas;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.HitsplatID;
import org.junit.Test;

/** The fixes from the second Opus review (2026-12-08). */
public class SecondReviewTest
{
	private static final Canvas SOURCE = new Canvas();

	private static MouseEvent press(int x, int y)
	{
		return new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
	}

	/** Important 1 + m3: a covered ring's press (face or painted outer band) is swallowed and the plugin is told which orb. */
	@Test
	public void aCoveredRingTellsWhichOrbSwallowedTheClickAlsoOnItsOuterBand()
	{
		Client client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		ClickGuard guard = new ClickGuard(client);
		List<Orb> told = new ArrayList<>();
		guard.onCoveredClick(told::add);
		Rectangle face = new Rectangle(100, 100, 40, 40);
		guard.covered(Map.of(Orb.PRAYER, face), OrbShape.CIRCLE);
		int band = OrbPainter.outerReach(20) - 20;
		assertTrue("outer band exists", band >= 2);
		assertTrue(guard.mousePressed(press(120, 120)).isConsumed());
		assertTrue("the outer band is covered too", guard.mousePressed(press(120, 100 - band + 1)).isConsumed());
		assertFalse(guard.mousePressed(press(120, 100 - band - 3)).isConsumed());
		assertEquals(List.of(Orb.PRAYER, Orb.PRAYER), told);
	}

	/** m12: damage over time and heals are not attacks (the hover boxes stay). */
	@Test
	public void damageOverTimeAndHealsAreNotDanger()
	{
		for (int t : new int[] {HitsplatID.POISON, HitsplatID.VENOM, HitsplatID.DISEASE, HitsplatID.HEAL})
		{
			assertFalse(SuperOrbsPlugin.isAttackSplat(t));
		}
		assertTrue(SuperOrbsPlugin.isAttackSplat(HitsplatID.DAMAGE_ME));
		assertTrue(SuperOrbsPlugin.isAttackSplat(HitsplatID.BLOCK_ME));
	}

	/** m11: the box never lands far from its ring in the first pass. */
	@Test
	public void theHoverBoxStaysNearItsRing()
	{
		Rectangle canvas = new Rectangle(0, 0, 1600, 900);
		Rectangle ring = new Rectangle(200, 700, 40, 40);
		Rectangle farOrb = new Rectangle(1500, 20, 40, 40); // a game orb still on show at the top right
		Rectangle box = com.superorbs.overlay.OrbTooltips.place(new java.awt.Dimension(150, 60), List.of(ring, farOrb),
			List.of(), ring, canvas);
		assertTrue("placed", box != null);
		assertTrue("near the ring: " + box, com.superorbs.overlay.OrbTooltips.gap(box, com.superorbs.overlay.OrbTooltips.ringReach(ring)) <= 40);
	}

	/** Hover level 3 draws the covered veil (dark + cross) over the face. */
	@Test
	public void aCoveredRingIsVeiled()
	{
		BufferedImage plain = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
		BufferedImage veiled = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = veiled.createGraphics();
		OrbPainter.paintCoveredVeil(g, 40, 40, 1, OrbShape.CIRCLE);
		g.dispose();
		assertNotEquals(plain.getRGB(40, 40), veiled.getRGB(40, 40));
		assertEquals("nothing outside the face", plain.getRGB(1, 1), veiled.getRGB(1, 1));
	}

	/**
	 * Tester 2026-12-12 ("a weird X icon" on the Square and Rounded Square run orb): the covered veil is a plain dark
	 * shade, for every look and for bars: no light pixel (the old white cross) anywhere on it.
	 */
	@Test
	public void theCoveredVeilDrawsNoCross()
	{
		for (OrbShape shape : OrbShape.values())
		{
			BufferedImage veiled = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = veiled.createGraphics();
			OrbPainter.paintCoveredVeil(g, 40, 40, 2, shape);
			g.dispose();
			assertNoLightPixel(shape.name(), veiled);
		}
		BufferedImage bar = new BufferedImage(200, 60, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = bar.createGraphics();
		java.lang.reflect.Method veil;
		try
		{
			veil = com.superorbs.render.BarPainter.class.getDeclaredMethod("paintCoveredVeil", java.awt.Graphics2D.class,
				java.awt.Rectangle.class, double.class);
			veil.setAccessible(true);
			veil.invoke(null, g, new java.awt.Rectangle(10, 10, 180, 40), 2.0);
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
		g.dispose();
		assertNoLightPixel("bar", bar);
	}

	private static void assertNoLightPixel(String what, BufferedImage img)
	{
		for (int y = 0; y < img.getHeight(); y++)
		{
			for (int x = 0; x < img.getWidth(); x++)
			{
				java.awt.Color c = new java.awt.Color(img.getRGB(x, y), true);
				assertTrue(what + " light pixel at " + x + "," + y + ": " + c,
					c.getAlpha() == 0 || (c.getRed() < 40 && c.getGreen() < 40 && c.getBlue() < 40));
			}
		}
	}
}
