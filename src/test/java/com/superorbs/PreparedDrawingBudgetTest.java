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
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.junit.Test;

public class PreparedDrawingBudgetTest
{
	private static final java.util.List<Orb> ORBS = Orb.STATUS_ORBS;
	private static final int ROUNDS = BudgetTest.ROUNDS;
	private static final int ROUND = BudgetTest.ROUND;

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

	/** The limits are not blind: the same work done twice is over each of them. */
	@Test
	public void doubledWorkIsCaught()
	{
		for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.SQUARE})
		{
			for (Kind kind : Kind.values())
			{
				double[] cost = measure(kind, look, true);
				System.out.printf("PREPARED twice %s %s %.2f x the reference%n", look, kind, cost[0]);
				assertTrue(look + " " + kind + " " + cost[0], cost[0] > limit(kind, look));
			}
		}
	}

	private enum Kind
	{
		STEADY, CHANGING,
		/** every disc is made anew: a colour change, a new size, a first hit */
		NO_DISCS
	}

	/**
	 * In units of {@link BudgetTest#reference}, about half as much again as measured: 0.25 steady, 0.97
	 * changing (the square looks 0.72), 2.09 without discs.
	 */
	private static double limit(Kind kind, OrbLook look)
	{
		return kind == Kind.STEADY ? 0.36 : kind == Kind.NO_DISCS ? 3.0 : look == OrbLook.RINGS ? 1.45 : 1.05;
	}

	private static void checkBudget(OrbLook look)
	{
		for (Kind kind : Kind.values())
		{
			double[] cost = measure(kind, look, false);
			System.out.printf("PREPARED DRAWING %s %s %.2f x the reference (%.3f ms), %.0f B/frame%n", look, kind, cost[0], cost[0] * cost[2], cost[1]);
			assertTrue(look + " " + kind + " " + cost[0] + " x the reference", cost[0] < limit(kind, look));
			if (kind != Kind.NO_DISCS)
			{
				assertTrue(look + " " + kind + " allocation " + cost[1], cost[1] < (kind == Kind.STEADY ? 3000 : 10000));
				assertTrue(look + " " + kind + " CPU draw time", cost[0] * cost[2] < 0.3);
			}
		}
	}

	private static double[] measure(Kind kind, OrbLook look, boolean twice)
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
			Optional.of(states.get(orb)[kind != Kind.STEADY ? (int) ((frame[0] + 13 * orb.ordinal()) % 101) : 63]), () -> 0L);
		group.useFrames(() -> frame[0]);
		group.usePlacement(() -> bounds);
		Graphics2D graphics = new BufferedImage(3840, 2160, BufferedImage.TYPE_INT_ARGB).createGraphics();
		com.sun.management.ThreadMXBean thread = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		long id = Thread.currentThread().getId();
		long bytes = 0;
		double[][] times = new double[ROUNDS][ROUND];
		double[][] reference = new double[ROUNDS][ROUND / BudgetTest.EVERY];
		BufferedImage tile = BudgetTest.tile();
		try
		{
			for (int i = -ROUNDS * ROUND; i < ROUNDS * ROUND; i++)
			{
				long startBytes = thread.getThreadAllocatedBytes(id);
				long start = thread.getCurrentThreadCpuTime();
				for (int pass = 0; pass < (twice ? 2 : 1); pass++)
				{
					frame[0]++;
					if (kind == Kind.NO_DISCS)
					{
						com.superorbs.render.OrbPainter.clearDiscCache();
					}
					group.nextBounds(10_000, 10_000);
					for (Orb orb : ORBS)
					{
						group.prepare(orb, bounds);
					}
					group.render(graphics);
				}
				long elapsed = thread.getCurrentThreadCpuTime() - start;
				if (i >= 0)
				{
					times[i / ROUND][i % ROUND] = elapsed / 1e6;
					bytes += thread.getThreadAllocatedBytes(id) - startBytes;
				}
				if (i % BudgetTest.EVERY == 0)
				{
					start = thread.getCurrentThreadCpuTime();
					BudgetTest.reference(graphics, tile);
					if (i >= 0)
						reference[i / ROUND][i % ROUND / BudgetTest.EVERY] = (thread.getCurrentThreadCpuTime() - start) / 1e6;
				}
				assertTrue(group.lastBounds().size() == ORBS.size());
			}
		}
		finally
		{
			graphics.dispose();
		}
		double unit = BudgetTest.best(reference, 0.5);
		return new double[] {BudgetTest.best(times, 0.5) / unit, (double) bytes / (ROUNDS * ROUND), unit};
	}
}
