package com.superorbs;

import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.overlay.OrbGroupOverlay;
import com.superorbs.render.OrbState;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.junit.Test;

public class PreparedDrawingBudgetTest
{
	private static final java.util.List<Orb> ORBS = Orb.STATUS_ORBS;
	private static final int FRAMES = 4000;

	@Test
	public void budgetsIncludeRasterPreparationAndPresentation()
	{
		checkBudget(OrbLook.RINGS);
	}

	@Test
	public void squareLooksStayWithinTheDrawingBudget()
	{
		checkBudget(OrbLook.SQUARE);
		checkBudget(OrbLook.ROUNDED_SQUARE);
	}

	private static void checkBudget(OrbLook look)
	{
		double[] steady = measure(false, look);
		double[] changing = measure(true, look);
		System.out.printf("PREPARED DRAWING %s steady CPU p99 %.3f ms and %.0f B/frame, changing CPU p99 %.3f ms and %.0f B/frame%n",
			look, steady[0], steady[1], changing[0], changing[1]);
		assertTrue("steady allocation " + steady[1], steady[1] < 3000);
		assertTrue("changing allocation " + changing[1], changing[1] < 10000);
		assertTrue("steady median CPU draw time " + steady[2], steady[2] < 0.3);
		assertTrue("changing median CPU draw time " + changing[2], changing[2] < 0.3);
	}

	private static double[] measure(boolean changing, OrbLook look)
	{
		SuperOrbsConfig config = new SuperOrbsConfig()
		{
			@Override
			public int scalePercent()
			{
				return 200;
			}

			@Override
			public OrbLook look()
			{
				return look;
			}
		};
		Map<Orb, Rectangle> bounds = new EnumMap<>(Orb.class);
		Map<Orb, OrbState[]> states = new EnumMap<>(Orb.class);
		for (Orb orb : ORBS)
		{
			bounds.put(orb, new Rectangle(60 + 120 * orb.ordinal(), 100, 64, 64));
			OrbState[] values = new OrbState[101];
			for (int i = 0; i < values.length; i++)
			{
				values[i] = OrbState.builder().orb(orb).look(look).text(Integer.toString(i)).fraction(i / 100.0).level(i / 100.0).build();
			}
			states.put(orb, values);
		}
		long[] frame = {0};
		OrbGroupOverlay group = new OrbGroupOverlay(config, (orb, time) ->
			Optional.of(states.get(orb)[changing ? (int) ((frame[0] + 13 * orb.ordinal()) % 101) : 63]), () -> 0L);
		group.useFrames(() -> frame[0]);
		group.usePlacement(() -> bounds);
		Graphics2D graphics = new BufferedImage(3840, 2160, BufferedImage.TYPE_INT_ARGB).createGraphics();
		com.sun.management.ThreadMXBean thread = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		long id = Thread.currentThread().getId();
		long bytes = 0;
		long[] times = new long[FRAMES];
		try
		{
			for (int i = -FRAMES; i < FRAMES; i++)
			{
				frame[0]++;
				group.nextBounds();
				long startBytes = thread.getThreadAllocatedBytes(id);
				long start = thread.getCurrentThreadCpuTime();
				for (Orb orb : ORBS)
				{
					group.prepare(orb, bounds);
				}
				group.render(graphics);
				long elapsed = thread.getCurrentThreadCpuTime() - start;
				if (i >= 0)
				{
					times[i] = elapsed;
					bytes += thread.getThreadAllocatedBytes(id) - startBytes;
				}
				assertTrue(group.lastBounds().size() == ORBS.size());
			}
		}
		finally
		{
			graphics.dispose();
		}
		Arrays.sort(times);
		return new double[] {times[(int) (FRAMES * 0.99)] / 1e6, (double) bytes / FRAMES, times[FRAMES / 2] / 1e6};
	}
}
