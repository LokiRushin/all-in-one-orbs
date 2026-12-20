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
}
