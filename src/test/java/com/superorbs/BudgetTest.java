package com.superorbs;

import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import net.runelite.api.Prayer;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

/**
 * R7 / I8: what drawing all four orbs costs per frame, at 4K-equivalent scale, and what it allocates. Measured against a
 * fixed drawing in the same rounds, so a busy PC slows both; making the discs is {@link PreparedDrawingBudgetTest}'s.
 */
public class BudgetTest
{
	@org.junit.Before
	public void light()
	{
		com.superorbs.nativeorbs.Fake.stubOnly = true;
	}

	@org.junit.After
	public void normal()
	{
		com.superorbs.nativeorbs.Fake.stubOnly = false;
	}

	static final int WARMUP = 2000;
	/** Measured in rounds; the best round counts. A busy PC spoils some rounds, a real slowdown is in every one. */
	static final int ROUNDS = 25;
	static final int ROUND = 100;
	/** The reference is drawn in every so many frames. */
	static final int EVERY = 5;
	/** Double the paint work: the limits must catch it ({@link #doubledPaintWorkIsCaught}). */
	private boolean twice;

	/** The cost of one draw, in units of the reference drawing measured in the same rounds, and what goes with it. */
	static final class Cost
	{
		/** the best round's median and 95th percentile */
		double median, p95;
		/** the best round's median in ms of CPU time, and of the reference drawing */
		double ms, reference;
		double bytes, drawn;
		long rebuilt, wipes;

		@Override
		public String toString()
		{
			return String.format("median %.2f p95 %.2f x the reference (%.3f ms, reference %.3f ms), %.0f B/frame", median, p95, ms, reference, bytes);
		}
	}

	static BufferedImage tile()
	{
		BufferedImage tile = new BufferedImage(110, 110, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = tile.createGraphics();
		g.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(0x40FF0000, true), 110, 110, java.awt.Color.BLUE));
		g.fillRect(0, 0, 110, 110);
		g.dispose();
		return tile;
	}

	/** A fixed piece of Java2D work that shares nothing with our painter: how fast this PC is right now. */
	static void reference(Graphics2D g, BufferedImage tile)
	{
		for (int i = 0; i < 4; i++)
		{
			Graphics2D c = (Graphics2D) g.create();
			c.translate(20 + 130 * i, 300);
			c.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
			c.drawImage(tile, 0, 0, null);
			c.setColor(java.awt.Color.ORANGE);
			c.fillOval(8, 8, 24, 24);
			c.dispose();
		}
	}

	private Cost measure(int scalePercent, boolean changing)
	{
		return measure(scalePercent, changing, false, false);
	}

	private Cost measure(int scalePercent, boolean changing, boolean flickTools, boolean prayerBar)
	{
		GameToScreen g = new GameToScreen(flickTools
			? Cfg.preset(Preset.EVERYTHING, "scalePercent", scalePercent, "flickTrainer", true, "prayerBar", prayerBar)
			: Cfg.preset(Preset.EVERYTHING, "scalePercent", scalePercent));
		g.keep = false;
		g.checkR1 = false;
		g.cacheConfig = true;
		g.hp(55, 99).prayer(40, 99).pray(Prayer.PIETY).energy(6000, true).wear(ItemID.DRAGON_DAGGER, -1).spec(60);
		g.at(1_000_000).tick();
		if (flickTools)
		{
			// Task 10: two click marks on the ring for the whole run
			g.after(100).clickQuickPrayers().after(150).clickQuickPrayers();
		}
		g.frame();
		BufferedImage img = new BufferedImage(1400, 500, BufferedImage.TYPE_INT_ARGB);
		Graphics2D gr = img.createGraphics();
		java.util.List<Overlay> ovs = g.overlays();
		com.sun.management.ThreadMXBean tb = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		long tid = Thread.currentThread().getId();
		BufferedImage tile = tile();
		double[][] ours = new double[ROUNDS][ROUND];
		double[][] reference = new double[ROUNDS][ROUND / EVERY];
		Cost cost = new Cost();
		long bytes = 0;
		long drawn = 0;
		long rebuilds0 = 0;
		long wipes0 = 0;
		for (int i = -WARMUP; i < ROUNDS * ROUND; i++)
		{
			if (i == 0)
			{
				wipes0 = com.superorbs.render.OrbPainter.discWipes();
				rebuilds0 = com.superorbs.render.OrbPainter.discRebuilds();
			}
			if (changing)
			{
				// every orb changes every frame over its whole range: the disc cache sees a new level each time
				int v = i + WARMUP;
				g.hp(1 + (v * 7) % 99, 99).prayer(1 + (v * 11) % 99, 99).energy(((v * 13) % 101) * 100, false).spec((v * 13) % 101);
			}
			g.after(16);
			if (changing && i >= 0 && i % ROUND == 0)
			{
				// the values the warm-up never showed (a colour change, a new size, a first hit) need new discs
				com.superorbs.render.OrbPainter.clearDiscCache();
			}
			if (changing)
			{
				g.gameWritesItsTexts(); // the game's own text follows, so the watchdog never hands HP back
				g.plugin.onBeforeRender(new net.runelite.api.events.BeforeRender());
				g.plugin.updateNativeWidgetsBetweenFrames();
			}
			long a0 = tb.getThreadAllocatedBytes(tid);
			// CPU time of this thread: time the PC gives to another program does not count
			long t0 = tb.getCurrentThreadCpuTime();
			for (int pass = 0; pass < (twice ? 2 : 1); pass++)
			{
				for (Overlay o : ovs)
				{
					o.render(gr);
				}
			}
			long t1 = tb.getCurrentThreadCpuTime();
			for (Overlay o : ovs)
			{
				if (o instanceof com.superorbs.overlay.OrbBounds)
				{
					drawn += ((com.superorbs.overlay.OrbBounds) o).lastBounds().size();
				}
			}
			long a1 = tb.getThreadAllocatedBytes(tid);
			if (i % EVERY == 0)
			{
				long t2 = tb.getCurrentThreadCpuTime();
				reference(gr, tile);
				long t3 = tb.getCurrentThreadCpuTime();
				if (i >= 0)
					reference[i / ROUND][i % ROUND / EVERY] = (t3 - t2) / 1e6;
			}
			if (i >= 0)
			{
				ours[i / ROUND][i % ROUND] = (t1 - t0) / 1e6;
				bytes += a1 - a0; // every frame, rebuilds included
			}
		}
		gr.dispose();
		g.shutDown();
		cost.reference = best(reference, 0.5);
		cost.ms = best(ours, 0.5);
		cost.median = cost.ms / cost.reference;
		cost.p95 = best(ours, 0.95) / cost.reference;
		cost.bytes = bytes / (double) (ROUNDS * ROUND);
		cost.drawn = drawn / (double) (WARMUP + ROUNDS * ROUND);
		cost.rebuilt = com.superorbs.render.OrbPainter.discRebuilds() - rebuilds0;
		cost.wipes = com.superorbs.render.OrbPainter.discWipes() - wipes0;
		return cost;
	}

	/** This share of a round's frames is no dearer, in the round where that is cheapest. */
	static double best(double[][] rounds, double share)
	{
		double out = Double.MAX_VALUE;
		for (double[] round : rounds)
		{
			double[] sorted = round.clone();
			Arrays.sort(sorted);
			out = Math.min(out, sorted[(int) (sorted.length * share)]);
		}
		return out;
	}

	/** About half as much again as measured (0.27 / 0.31 / 0.34): twice the work is well past it. */
	private static final double STEADY = 0.40, CHANGING = 0.46, TRAINER = 0.49;

	private static boolean inBudget(Cost c, double limit)
	{
		return c.median < limit && c.p95 < 1.7 * limit; // the dearest frames of a round: no fixed size, so more room
	}

	@Test
	public void drawingAllOrbsStaysInsideTheBudget()
	{
		Cost steady = measure(200, false);
		Cost changing = measure(200, true);
		System.out.println("BUDGET steady " + steady + "; changing " + changing + ", discs rebuilt " + changing.rebuilt);
		assertTrue("every orb drawn in every frame, HP included: " + changing.drawn, changing.drawn >= 4.0 && steady.drawn >= 4.0);
		assertTrue("the disc cache was wiped " + changing.wipes + " times after the warm-up (a limit that is too small)", changing.wipes == 0);
		assertTrue("discs rebuilt: " + changing.rebuilt, changing.rebuilt >= ROUNDS * 4);
		assertTrue("steady " + steady, inBudget(steady, STEADY) && steady.ms < 0.3);
		assertTrue("changing " + changing, inBudget(changing, CHANGING) && changing.ms < 0.3);
		// R7 asks for none; what is left is the Graphics2D copies (one per orb), the state objects and the text work
		assertTrue("allocation " + steady, steady.bytes < 9_000);
		assertTrue("allocation with changing values " + changing, changing.bytes < 60_000);
	}

	/** Task 10: the flick trainer (hand, zone arc, two marks) and the prayer bar on, at 200 %: still inside R7. */
	@Test
	public void drawingWithTheFlickTrainerStaysInsideTheBudget()
	{
		Cost both = measure(200, false, true, true);
		// the bar's three game reads (player, real and boosted prayer) allocate ~10 KB in the Mockito client
		// (measured: 9 952 B per 3 calls) and nothing in the real one, so the allocation is checked without the bar
		Cost trainer = measure(200, false, true, false);
		System.out.println("BUDGET trainer and bar " + both + "; trainer alone " + trainer);
		assertTrue("trainer and bar " + both, inBudget(both, TRAINER) && both.ms < 0.3);
		assertTrue("allocation " + trainer, trainer.bytes < 9_000);
	}

	/** The limits are not blind: the same drawing done twice is over each of them. */
	@Test
	public void doubledPaintWorkIsCaught()
	{
		twice = true;
		Cost steady = measure(200, false);
		Cost changing = measure(200, true);
		Cost both = measure(200, false, true, true);
		System.out.println("BUDGET twice: steady " + steady + "; changing " + changing + "; trainer and bar " + both);
		assertTrue("steady " + steady, !inBudget(steady, STEADY));
		assertTrue("changing " + changing, !inBudget(changing, CHANGING));
		assertTrue("trainer and bar " + both, !inBudget(both, TRAINER));
	}
}
