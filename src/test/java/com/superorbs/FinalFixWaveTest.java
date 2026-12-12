package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Test;

/** Final whole-branch review, fix wave: I2 (no debug or spike code ships), I3 (conflicts), the drawnNow() snapshot. */
public class FinalFixWaveTest
{
	/** Words that mark debug or temporary code; none may appear in src/main (case ignored). */
	static final String[] FORBIDDEN = {"spike", "temporary", "system.out", "system.err", "printstacktrace"};

	static List<String> forbiddenHits(Path root) throws IOException
	{
		List<String> hits = new ArrayList<>();
		List<Path> files;
		try (Stream<Path> s = Files.walk(root))
		{
			files = s.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
		}
		for (Path f : files)
		{
			List<String> lines = Files.readAllLines(f, StandardCharsets.UTF_8);
			for (int i = 0; i < lines.size(); i++)
			{
				String l = lines.get(i).toLowerCase(Locale.ROOT);
				for (String w : FORBIDDEN)
				{
					if (l.contains(w))
					{
						hits.add(f.getFileName() + ":" + (i + 1) + " " + w);
					}
				}
			}
		}
		return hits;
	}

	@Test
	public void noSpikeOrDebugCodeShips() throws IOException
	{
		Path main = Paths.get("src/main/java");
		assertTrue("run from the project root", Files.isDirectory(main));
		assertEquals("[]", forbiddenHits(main).toString());
	}

	@Test
	public void theScanFindsAPlantedSpike() throws IOException
	{
		Path dir = Files.createTempDirectory("scan");
		try
		{
			Files.write(dir.resolve("X.java"), "class X { /* TEMPORARY spike */ void f() { System.out.println(); } }"
				.getBytes(StandardCharsets.UTF_8));
			assertEquals(3, forbiddenHits(dir).size());
		}
		finally
		{
			Files.delete(dir.resolve("X.java"));
			Files.delete(dir);
		}
	}

	/** I3: the README's Conflicts paragraph names exactly the plugins checked at runtime, no more, no fewer. */
	@Test
	public void readmeConflictsMatchRuntimeDetection() throws IOException
	{
		String readme = new String(Files.readAllBytes(Paths.get("README.md")), StandardCharsets.UTF_8);
		int start = readme.indexOf("## Conflicts");
		assertTrue(start >= 0);
		int end = readme.indexOf("\n## ", start + 1);
		String section = readme.substring(start, end < 0 ? readme.length() : end);
		java.util.Set<String> bold = new java.util.TreeSet<>();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\*\\*([^*]+)\\*\\*").matcher(section);
		while (m.find())
		{
			bold.add(m.group(1));
		}
		assertEquals(new java.util.TreeSet<>(java.util.Arrays.asList(SuperOrbsPlugin.CONFLICTS)), bold);
		assertTrue(bold.contains("Orb Mover"));
		assertTrue(bold.contains("Click Minimap Orbs"));
	}

	/**
	 * drawnNow() runs on the AWT thread (the click guard's mousePressed, the tooltips' press watcher) while
	 * registerOverlays() rebuilds the overlays on the client thread or the EDT. The probe rebuilds in a loop on one
	 * thread and reads on another; no read may throw (a ConcurrentModificationException there drops the click).
	 */
	@Test(timeout = 60_000)
	public void drawnNowIsSafeWhileTheOverlaysAreRebuilt() throws Exception
	{
		GameToScreen g = GameToScreen.positioned(com.superorbs.data.Cfg.preset(Preset.MINIMAL, "groupOrbs", false));
		g.frame();
		SuperOrbsPlugin p = g.plugin;
		java.lang.reflect.Method drawnNow = SuperOrbsPlugin.class.getDeclaredMethod("drawnNow");
		drawnNow.setAccessible(true);
		java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
		java.util.concurrent.atomic.AtomicReference<Throwable> failure = new java.util.concurrent.atomic.AtomicReference<>();
		java.util.concurrent.atomic.AtomicLong reads = new java.util.concurrent.atomic.AtomicLong();
		int rebuilds = 0;
		Thread reader = new Thread(() ->
		{
			while (!stop.get() && failure.get() == null)
			{
				try
				{
					drawnNow.invoke(p);
					reads.incrementAndGet();
				}
				catch (java.lang.reflect.InvocationTargetException ex)
				{
					failure.compareAndSet(null, ex.getCause());
				}
				catch (Throwable ex)
				{
					failure.compareAndSet(null, ex);
				}
			}
		}, "drawnNow-probe");
		reader.start();
		try
		{
			long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
			while (System.nanoTime() < end && failure.get() == null)
			{
				p.registerOverlays();
				rebuilds++;
			}
		}
		finally
		{
			stop.set(true);
			reader.join(10_000);
		}
		assertEquals("a read failed after " + rebuilds + " rebuilds", null, failure.get());
		assertTrue("rebuilds " + rebuilds, rebuilds > 100);
		assertTrue("reads " + reads.get(), reads.get() > 100);
		// and it still answers: after a few frames, the rings the frame drew
		GameToScreen.Frame f = null;
		for (int i = 0; i < 5; i++)
		{
			f = g.frame();
		}
		@SuppressWarnings("unchecked")
		java.util.Collection<java.awt.Rectangle> now = (java.util.Collection<java.awt.Rectangle>) drawnNow.invoke(p);
		assertTrue(f.rects.size() > 0);
		assertEquals(new java.util.HashSet<>(f.canvas.values()), new java.util.HashSet<>(now));
	}
}
