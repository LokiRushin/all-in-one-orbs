package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.TreeSet;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.config.ConfigItem;
import org.junit.Test;

/** Alerts, the settings' own texts and the bug report, and when an orb the game keeps is tried again. */
public class SettingsAndHeldOrbsTest
{
	/** Low prayer is one crossing; a world hop with the same low prayer is no new one (HP and run agree). */
	@Test
	public void lowPrayerNotificationIsNotRepeatedByAWorldHop()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "lowPrayerNotify", true,
			"lowHpNotify", net.runelite.client.config.Notification.ON, "lowRunNotify", net.runelite.client.config.Notification.ON));
		try
		{
			g.hp(99, 99).prayer(50, 99).energy(9000, false).ticks(4);
			g.hp(5, 99).prayer(5, 99).energy(500, false).ticks(4);
			assertEquals("one of each on the way down " + g.notifications, 3, g.notifications.size());
			g.notifications.clear();
			for (int hop = 0; hop < 3; hop++)
			{
				g.gameState(GameState.HOPPING).frame();
				g.gameState(GameState.LOADING).frame();
				g.gameState(GameState.LOGGED_IN).ticks(4);
			}
			assertEquals("nothing changed but the world", java.util.List.of(), g.notifications);
			g.prayer(50, 99).ticks(2);
			g.prayer(5, 99).ticks(2);
			assertEquals("a real new drop is told", java.util.List.of("Your prayer points are low (5)."), g.notifications);
		}
		finally
		{
			g.shutDown();
		}
	}

	/** Every setting is in the bug report. */
	@Test
	public void theBugReportListsEverySetting()
	{
		Set<String> missing = new TreeSet<>();
		for (Method m : SuperOrbsConfig.class.getMethods())
		{
			ConfigItem item = m.getAnnotation(ConfigItem.class);
			if (item != null)
			{
				missing.add(item.keyName());
			}
		}
		SuperOrbsConfig defaults = new SuperOrbsConfig() { };
		missing.removeAll(BugReport.settings(defaults, BugReportTest.manager(defaults)).keySet());
		assertEquals(Set.of(), missing);
	}

	/** The real fixed top level (548) keeps the game's own orbs, grouped or not, and the setting's text says so. */
	@Test
	public void fixedModeKeepsTheGamesOrbsAsTheSettingSays() throws Exception
	{
		String text = SuperOrbsConfig.class.getMethod("groupOrbs").getAnnotation(ConfigItem.class).description();
		assertTrue(text, text.contains("fixed mode keeps the game's orbs"));
		for (boolean group : new boolean[] {true, false})
		{
			GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", group));
			try
			{
				g.fixedMode();
				when(g.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL);
				GameToScreen.Frame f = null;
				for (int i = 0; i < 10; i++)
				{
					f = g.frame();
				}
				assertEquals(Set.of(), f.painted);
				for (Orb orb : Orb.STATUS_ORBS)
				{
					assertTrue(orb + " is the game's", f.gameOrbVisible(orb) && g.boxAtHome(orb));
				}
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	/** With a prayer on the orbs stay although the side panel is closed; the setting's text says so. */
	@Test
	public void prayingKeepsTheOrbsWhenTheSidePanelClosesAsTheSettingSays() throws Exception
	{
		String text = SuperOrbsConfig.class.getMethod("hideWithSidePanel").getAnnotation(ConfigItem.class).description();
		assertTrue(text, text.contains("while praying"));
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "hideWithSidePanel", true));
		try
		{
			g.varbit(net.runelite.api.gameval.VarbitID.RESIZABLE_STONE_ARRANGEMENT, 1)
				.varc(net.runelite.api.gameval.VarClientID.TOPLEVEL_PANEL, -1).pray(net.runelite.api.Prayer.PIETY).ticks(3);
			assertTrue("praying: orbs stay", g.frame().painted.contains(Orb.HP));
			g.pray().ticks(3);
			assertEquals("no prayer: orbs go", Set.of(), g.frame().painted);
		}
		finally
		{
			g.shutDown();
		}
	}

	/** Separate bars never dragged: UI scale up and back leaves them where they started and where a restart puts them. */
	@Test
	public void barsNeverDraggedAreBackWhereTheyWereAfterScaleUpAndDown()
	{
		com.superorbs.nativeorbs.Fake.stubOnly = true;
		GameToScreen g = GameToScreen.positioned(Cfg.with("look", com.superorbs.model.OrbLook.BARS, "groupOrbs", false));
		try
		{
			g.writesStick = true;
			String start = spots(g);
			scale(g, 133);
			spots(g);
			scale(g, 100);
			String back = spots(g);
			g.shutDown();
			g.plugin.startUp();
			assertEquals("a restart puts them at the start spots", start, spots(g));
			assertEquals("so must the setting put back", start, back);
		}
		finally
		{
			g.shutDown();
			com.superorbs.nativeorbs.Fake.stubOnly = false;
		}
	}

	private static void scale(GameToScreen g, int percent)
	{
		g.written.put("scalePercent", percent);
		g.configChanged("scalePercent", String.valueOf(percent));
	}

	private static String spots(GameToScreen g)
	{
		GameToScreen.Frame f = null;
		for (int i = 0; i < 40; i++)
		{
			f = g.frame();
		}
		StringBuilder out = new StringBuilder();
		f.canvas.forEach((orb, r) -> out.append(orb).append(' ').append(r.x).append(',').append(r.y).append(' '));
		return out.toString();
	}

	/** An orb refused under an open bank is tried again when the bank closes, not 600 frames later. */
	@Test
	public void anOrbHeldBackIsTriedAgainWhenTheCoveredRingsChange() throws Exception
	{
		int frames = framesUntilRunIsBack(java.util.EnumSet.of(Orb.HP), g -> { });
		assertTrue("" + frames, frames <= 60);
	}

	/** A drop or reset (RuneLite saves the spot) forgets the wait an orb learned at its old spot. */
	@Test
	public void anOrbHeldBackIsTriedAgainAfterADropOrReset() throws Exception
	{
		var saved = new net.runelite.client.events.ConfigChanged();
		saved.setGroup("runelite");
		saved.setKey("SuperOrbsGroup_preferredLocation");
		var none = java.util.EnumSet.noneOf(Orb.class);
		assertTrue("nothing happens: it waits", framesUntilRunIsBack(none, g -> { }) > 60);
		int frames = framesUntilRunIsBack(none, g -> g.plugin.onConfigChanged(saved));
		assertTrue("" + frames, frames <= 3);
	}

	/** The run orb was refused at this very layout while these rings were covered; now none is, and something happens. */
	@SuppressWarnings("unchecked")
	private static int framesUntilRunIsBack(java.util.Set<Orb> covered, java.util.function.Consumer<GameToScreen> happens) throws Exception
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		try
		{
			for (int i = 0; i < 5; i++)
			{
				g.frame();
			}
			var signature = SuperOrbsPlugin.class.getDeclaredMethod("layoutSignature", com.superorbs.nativeorbs.NativeOrbs.class,
				java.util.Map.class, com.superorbs.render.OrbShape.class);
			signature.setAccessible(true);
			g.setPlugin("coveredNow", covered);
			int now = (Integer) signature.invoke(g.plugin, g.get("nativeOrbs"), g.get("plannedFaces"), g.get("appliedShape"));
			g.setPlugin("coveredNow", java.util.EnumSet.noneOf(Orb.class));
			((java.util.Map<Orb, Integer>) g.get("failedSig")).put(Orb.RUN, now);
			((java.util.Map<Orb, Long>) g.get("failedAt")).put(Orb.RUN, (Long) g.get("frameNo"));
			assertTrue("waits", !g.frame().painted.contains(Orb.RUN));
			happens.accept(g);
			int n = 1;
			while (n < 700 && !g.frame().painted.contains(Orb.RUN))
			{
				n++;
			}
			return n;
		}
		finally
		{
			g.shutDown();
		}
	}
}
