package com.superorbs.overlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Orb;
import java.util.HashSet;
import java.util.Set;
import net.runelite.client.ui.overlay.OverlayPosition;
import org.junit.Test;

public class SingleOrbOverlayTest
{
	@Test
	public void singleOverlayNamesUnique()
	{
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class);
		OrbStateSource src = (o, t) -> java.util.Optional.empty();
		Set<String> names = new HashSet<>();
		for (Orb o : Orb.STATUS_ORBS)
		{
			SingleOrbOverlay ov = new SingleOrbOverlay(o, cfg, src);
			names.add(ov.getName());
			assertEquals(OverlayPosition.DETACHED, ov.getPosition());
			assertTrue(ov.isMovable());
			assertTrue(ov.lastBounds().isEmpty());
		}
		assertEquals(4, names.size());
	}

	@Test
	public void emptyStateKeepsSlot()
	{
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class);
		org.mockito.Mockito.when(cfg.scalePercent()).thenReturn(100);
		SingleOrbOverlay ov = new SingleOrbOverlay(Orb.HP, cfg, (o, t) -> java.util.Optional.empty());
		java.awt.Dimension d = ov.render(null);
		org.junit.Assert.assertNotNull(d);
		// RuneLite's box is the face (owner live 2026-12-12)
		assertEquals(2 * com.superorbs.render.OrbPainter.radius(1.0), d.width);
		assertTrue(ov.lastBounds().isEmpty());
	}

	@Test
	public void defaultSpacingIs51()
	{
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class, org.mockito.Mockito.CALLS_REAL_METHODS);
		assertEquals(51, OrbGroupOverlay.spacing(cfg)); // the game's click button is 50 px wide
	}
}
