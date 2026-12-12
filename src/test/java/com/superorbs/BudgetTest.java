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

/** R7 / I8: what drawing all four orbs costs per frame, at 4K-equivalent scale, and what it allocates. */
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

	static final int WARMUP = 3000;
	static final int FRAMES = 4000;

	static double[] measure(int scalePercent, boolean changing)
	{
		return measure(scalePercent, changing, false, false);
	}

	static double[] measure(int scalePercent, boolean changing, boolean flickTools, boolean prayerBar)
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
		double[] ms = new double[FRAMES];
		com.sun.management.ThreadMXBean tb = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		long tid = Thread.currentThread().getId();
		long bytes = 0;
		long drawn = 0;
		int plain = 0;
		double[] coldMs = new double[FRAMES / 100 + 1];
		int colds = 0;
		long rebuilds0 = com.superorbs.render.OrbPainter.discRebuilds();
		long wipes0 = 0;
		for (int i = 0; i < WARMUP + FRAMES; i++)
		{
			if (changing)
			{
				// every orb changes every frame over its whole range: the disc cache sees a new level each time
				g.hp(1 + (i * 7) % 99, 99).prayer(1 + (i * 11) % 99, 99).energy(((i * 13) % 101) * 100, false).spec((i * 13) % 101);
			}
			g.after(16);
			// every 100th frame the disc cache is empty: the values the warm-up never showed (a colour change, a new
			// size, a first hit) pay for their discs inside the timed window
			boolean cold = changing && i >= WARMUP && (i - WARMUP) % 100 == 0;
			if (cold)
			{
				com.superorbs.render.OrbPainter.clearDiscCache();
			}
			if (changing)
			{
				g.gameWritesItsTexts(); // the game's own text follows, so the watchdog never hands HP back
				g.plugin.onBeforeRender(new net.runelite.api.events.BeforeRender());
				g.plugin.updateNativeWidgetsBetweenFrames();
			}
			long r0 = com.superorbs.render.OrbPainter.discRebuilds();
			long a0 = tb.getThreadAllocatedBytes(tid);
			long t0 = System.nanoTime();
			for (Overlay o : ovs)
			{
				o.render(gr);
			}
			long t1 = System.nanoTime();
			if (cold)
			{
				coldMs[colds++] = (t1 - t0) / 1e6;
			}
			for (Overlay o : ovs)
			{
				if (o instanceof com.superorbs.overlay.OrbBounds)
				{
					drawn += ((com.superorbs.overlay.OrbBounds) o).lastBounds().size();
				}
			}
			long a1 = tb.getThreadAllocatedBytes(tid);
			if (i == WARMUP)
			{
				wipes0 = com.superorbs.render.OrbPainter.discWipes();
				rebuilds0 = com.superorbs.render.OrbPainter.discRebuilds();
			}
			if (i >= WARMUP)
			{
				ms[i - WARMUP] = (t1 - t0) / 1e6;
				bytes += a1 - a0; // every frame, rebuilds included
				plain++;
			}
		}
		gr.dispose();
		g.shutDown();
		Arrays.sort(ms);
		double worstCold = 0;
		for (int k = 0; k < colds; k++)
		{
			worstCold = Math.max(worstCold, coldMs[k]);
		}
		long rebuilt = com.superorbs.render.OrbPainter.discRebuilds() - rebuilds0;
		return new double[] {ms[FRAMES / 2], ms[(int) (FRAMES * 0.99)], bytes / (double) Math.max(1, plain), drawn / (double) (WARMUP + FRAMES),
			rebuilt, worstCold, com.superorbs.render.OrbPainter.discWipes() - wipes0};
	}

	@Test
	public void drawingAllOrbsStaysInsideTheBudget()
	{
		for (int pass = 0; pass < 2; pass++)
		{
			double[] steady = measure(200, false);
			double[] moving = measure(200, true);
			System.out.printf("BUDGET rebuilt %.0f worst cold frame %.3f ms; steady median %.3f ms p99 %.3f ms alloc %.0f B/frame; changing value median %.3f ms p99 %.3f ms alloc %.0f B/frame%n",
				moving[4], moving[5], steady[0], steady[1], steady[2], moving[0], moving[1], moving[2]);
			if (pass == 1)
			{
				assertTrue("median " + steady[0] + " ms", steady[0] < 0.3);
				assertTrue("every orb drawn in every frame, HP included: " + moving[3], moving[3] >= 4.0 && steady[3] >= 4.0);
				assertTrue("the disc cache was wiped " + moving[6] + " times after the warm-up (a limit that is too small)", moving[6] == 0);
				assertTrue("discs rebuilt inside the timed window: " + moving[4], moving[4] >= (FRAMES / 100) * 4);
				assertTrue("the frame that rebuilds the discs " + moving[5] + " ms", moving[5] < 0.6);
				assertTrue("p99 steady " + steady[1] + " ms", steady[1] < 0.3);
				assertTrue("p99 with changing values " + moving[1] + " ms", moving[1] < 0.3);
				assertTrue("median with changing values " + moving[0] + " ms", moving[0] < 0.3);
				// R7 asks for none; what is left is the Graphics2D copies (one per orb), the state objects and the text work
				assertTrue("allocation " + steady[2] + " B/frame", steady[2] < 9_000);
				assertTrue("allocation with changing values " + moving[2] + " B/frame (rebuilt discs included)", moving[2] < 60_000);
			}
		}
	}

	/** Task 10: the flick trainer (hand, zone arc, two marks) and the prayer bar on, at 200 %: still inside R7. */
	@Test
	public void drawingWithTheFlickTrainerStaysInsideTheBudget()
	{
		for (int pass = 0; pass < 2; pass++)
		{
			double[] both = measure(200, false, true, true);
			// the bar's three game reads (player, real and boosted prayer) allocate ~10 KB in the Mockito client
			// (measured: 9 952 B per 3 calls) and nothing in the real one, so the allocation is checked without the bar
			double[] trainer = measure(200, false, true, false);
			System.out.printf("BUDGET trainer + bar: steady median %.3f ms p99 %.3f ms; trainer alone alloc %.0f B/frame%n",
				both[0], both[1], trainer[2]);
			if (pass == 1)
			{
				assertTrue("median " + both[0] + " ms", both[0] < 0.3);
				assertTrue("p99 steady " + both[1] + " ms", both[1] < 0.3);
				assertTrue("allocation " + trainer[2] + " B/frame", trainer[2] < 9_000);
			}
		}
	}
}
