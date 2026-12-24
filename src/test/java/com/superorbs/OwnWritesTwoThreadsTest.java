package com.superorbs;

import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;

import com.superorbs.data.Cfg;
import java.util.concurrent.*;
import net.runelite.client.events.ConfigChanged;
import org.junit.Test;

/**
 * The settings panel applies a preset on the Swing thread; the minimap key flips "Hide minimap" on the client thread. When
 * the two overlap, the mark "these writes are ours" must be gone once both are done, or presets do nothing until a restart.
 */
public class OwnWritesTwoThreadsTest
{
	@Test
	public void aMinimapFlipDuringAPresetLeavesNoMarkBehind() throws Exception
	{
		var g = new GameToScreen(Cfg.with("preset", Preset.MINIMAL));
		var presetWrites = new CountDownLatch(1);
		var flipWrites = new CountDownLatch(1);
		var presetDone = new CountDownLatch(1);
		var custom = new CountDownLatch(1);
		doAnswer(i ->
		{
			presetWrites.countDown();
			flipWrites.await(5, TimeUnit.SECONDS);
			return null;
		}).when(g.configManager).setConfiguration(anyString(), anyString(), anyString());
		doAnswer(i ->
		{
			if ("hideMinimap".equals(i.getArgument(1)))
			{
				flipWrites.countDown();
				presetDone.await(5, TimeUnit.SECONDS);
			}
			if (i.getArgument(2) == Preset.CUSTOM)
				custom.countDown();
			return null;
		}).when(g.configManager).setConfiguration(anyString(), anyString(), any(Object.class));
		var flip = SuperOrbsPlugin.class.getDeclaredMethod("flipMinimap");
		flip.setAccessible(true);
		var pool = Executors.newFixedThreadPool(2);
		try
		{
			g.frame();
			var preset = pool.submit(() -> g.plugin.onConfigChanged(changed("preset", "MINIMAL")));
			assertTrue("the preset is being written", presetWrites.await(5, TimeUnit.SECONDS));
			var key = pool.submit(() -> flip.invoke(g.plugin));
			preset.get(8, TimeUnit.SECONDS);
			presetDone.countDown();
			key.get(8, TimeUnit.SECONDS);
			var owned = Preset.values(Preset.MINIMAL).entrySet().iterator().next();
			g.plugin.onConfigChanged(changed(owned.getKey(), owned.getValue() + "x"));
			assertTrue("the player's own change is seen again: the preset goes to Custom", custom.await(1, TimeUnit.SECONDS));
		}
		finally
		{
			pool.shutdownNow();
			g.shutDown();
		}
	}

	private static ConfigChanged changed(String key, String value)
	{
		var e = new ConfigChanged();
		e.setGroup("superorbs");
		e.setKey(key);
		e.setNewValue(value);
		return e;
	}
}
