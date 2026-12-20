package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.render.OrbState;
import com.superorbs.render.OrbState.Breathing;
import java.awt.image.BufferedImage;
import net.runelite.api.gameval.ItemID;
import java.util.Arrays;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.gameval.InterfaceID;
import org.junit.After;
import org.junit.Test;

/**
 * Task 9 (prayer features in ring language), game to screen: every cue starts from fake game state (items carried,
 * quick prayers, the player's region) and ends at pixels through the real plugin; none hides, delays or changes the
 * real numbers, and each fails alone.
 */
public class PrayerFeaturesGameToScreenTest
{
	@After
	public void clearForcedErrors()
	{
		System.clearProperty(Failsafe.PROPERTY);
	}

	private static boolean sameImage(BufferedImage a, BufferedImage b)
	{
		if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight())
		{
			return false;
		}
		for (int y = 0; y < a.getHeight(); y++)
		{
			for (int x = 0; x < a.getWidth(); x++)
			{
				if (a.getRGB(x, y) != b.getRGB(x, y))
				{
					return false;
				}
			}
		}
		return true;
	}

	@Test
	public void lowPulseRepaintsBetweenTicksInEveryLook()
	{
		for (OrbLook look : OrbLook.values())
		{
			GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "look", look, "lowPrayerPulse", true,
				"lowPrayerAt", 50, "showNumber_PRAYER", false, "drainLine", false));
			try
			{
				var start = g.prayer(40, 99).at(100_000).frame();
				var rising = g.after(250).frame();
				var peak = g.after(750).frame();
				var end = g.after(1000).frame();
				var base = start.orbImage(Orb.PRAYER, 0);
				assertFalse(look.toString(), sameImage(base, rising.orbImage(Orb.PRAYER, 0)));
				assertFalse(look.toString(), sameImage(rising.orbImage(Orb.PRAYER, 0), peak.orbImage(Orb.PRAYER, 0)));
				assertTrue(look.toString(), sameImage(base, end.orbImage(Orb.PRAYER, 0)));
				assertEquals(look.toString(), start.px(Orb.PRAYER, 0, -5), peak.px(Orb.PRAYER, 0, -5));
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	// ---- dose ghost ----

	@Test
	public void carriedPrayerPotionDrawsTheGhostOnTheFillAndKeepsThePoints()
	{
		GameToScreen on = new GameToScreen(Cfg.preset(Preset.PVM));
		GameToScreen off = new GameToScreen(Cfg.preset(Preset.PVM, "doseGhost", false));
		GameToScreen.Frame a = on.prayer(43, 99).carry(ItemID._4DOSEPRAYERRESTORE).frame();
		GameToScreen.Frame b = off.prayer(43, 99).carry(ItemID._4DOSEPRAYERRESTORE).frame();
		OrbState s = on.lastState(Orb.PRAYER);
		// 99 prayer: one dose gives floor(7 + 24.75) = 31 -> 74/99
		assertEquals(74 / 99.0, s.ghostLevel.getAsDouble(), 1e-12);
		assertEquals("the number stays the game's", "43", s.text);
		assertEquals(43 / 99.0, s.level, 1e-12);
		assertFalse("pixels differ only by the ghost", sameImage(a.orbImage(Orb.PRAYER, 0), b.orbImage(Orb.PRAYER, 0)));
		on.shutDown();
		off.shutDown();
	}

	@Test
	public void noGhostWhenTheDoseWouldPassTheMaximumOrNothingIsCarried()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.PVM));
		g.prayer(70, 99).carry(ItemID._4DOSEPRAYERRESTORE).frame();
		assertFalse("70 + 31 > 99", g.lastState(Orb.PRAYER).ghostLevel.isPresent());
		g.prayer(68, 99).frame();
		assertEquals("68 + 31 = 99 fits", 1.0, g.lastState(Orb.PRAYER).ghostLevel.getAsDouble(), 1e-12);
		g.carry(ItemID.ABYSSAL_WHIP).frame();
		assertFalse("potion drunk / banked", g.lastState(Orb.PRAYER).ghostLevel.isPresent());
		g.shutDown();
	}

	@Test
	public void wornWrenchRaisesTheDose()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.PVM));
		g.wear(ItemID.ABYSSAL_WHIP, -1);
		g.prayer(40, 99).carry(ItemID._4DOSEPRAYERRESTORE).frame();
		assertEquals(71 / 99.0, g.lastState(Orb.PRAYER).ghostLevel.getAsDouble(), 1e-12);
		g.carry(ItemID._4DOSEPRAYERRESTORE, ItemID.DEAL_WRENCH_BLESSED).frame();
		// 7 + floor(99 * 0.27) = 33
		assertEquals(73 / 99.0, g.lastState(Orb.PRAYER).ghostLevel.getAsDouble(), 1e-12);
		g.shutDown();
	}

	@Test
	public void inventoryReadAtStartWithoutAnEvent()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.PVM));
		// the plugin started with a potion already carried: only the container is there, no change event comes
		net.runelite.api.ItemContainer inv = org.mockito.Mockito.mock(net.runelite.api.ItemContainer.class);
		org.mockito.Mockito.when(inv.getItems()).thenReturn(new net.runelite.api.Item[] {new net.runelite.api.Item(ItemID._2DOSE2RESTORE, 1)});
		org.mockito.Mockito.when(g.client.getItemContainer(net.runelite.api.gameval.InventoryID.INV)).thenReturn(inv);
		g.prayer(20, 99).frame();
		// super restore 8 + floor(24.75) = 32
		assertEquals(52 / 99.0, g.lastState(Orb.PRAYER).ghostLevel.getAsDouble(), 1e-12);
		g.shutDown();
	}

	@Test
	public void aFailingCueLeavesThePointsFillFlashAndLowRimAlone()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING, "lowPrayerRim", true));
		System.setProperty(Failsafe.PROPERTY, "cues");
		GameToScreen.Frame f = g.prayer(5, 99).carry(ItemID._4DOSEPRAYERRESTORE).frame();
		OrbState s = g.lastState(Orb.PRAYER);
		assertTrue("the prayer orb still draws", f.drawn(Orb.PRAYER));
		assertEquals("5", s.text);
		assertEquals(5 / 99.0, s.level, 1e-12);
		assertTrue("the low flash still runs", s.flashBright);
		assertEquals("the low rim still shows", Breathing.RED, s.breathing);
		assertFalse("only the cue is missing", s.ghostLevel.isPresent());
		g.shutDown();
	}

	// ---- quick-prayers reminder ----

	private static GameToScreen reminding(Object... more)
	{
		Object[] kv = new Object[2 + more.length];
		kv[0] = "reminderRegions";
		kv[1] = "12850,13106";
		System.arraycopy(more, 0, kv, 2, more.length);
		return new GameToScreen(Cfg.preset(Preset.EVERYTHING, kv));
	}

	@Test
	public void reminderAfterDelayInASavedRegionOnly()
	{
		GameToScreen g = reminding("reminderDelayTicks", 3);
		g.standIn(12850).quickPrayers(true).at(100_000).tick();
		g.frame();
		assertEquals(Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.quickPrayers(false).ticks(2);
		assertEquals("2 of 3 ticks", Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.ticks(1);
		assertEquals("3 ticks off in a saved region", Breathing.AMBER, g.lastState(Orb.PRAYER).breathing);
		assertEquals("the points stay the number", "99", g.lastState(Orb.PRAYER).text);
		g.quickPrayers(true).frame();
		assertEquals("quick prayers back on: gone in the same frame", Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.quickPrayers(false).standIn(10000).ticks(5);
		assertEquals("unsaved region", Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.shutDown();
	}

	@Test
	public void lowPrayerRimOutranksTheReminders()
	{
		GameToScreen g = reminding("lowPrayerRim", true, "reminderDelayTicks", 0);
		g.standIn(12850).quickPrayers(false).carry(ItemID._4DOSE1PRAYER_REGENERATION).prayer(50, 99).at(100_000).tick();
		g.frame();
		assertEquals(Breathing.AMBER, g.lastState(Orb.PRAYER).breathing);
		g.prayer(9, 99).frame();
		assertEquals("R4: the low warning is never hidden by a reminder", Breathing.RED, g.lastState(Orb.PRAYER).breathing);
		g.shutDown();
	}

	private static MenuEntry gameAdds(FakeMenu m, String option, int widget)
	{
		MenuEntry e = m.entry(option, MenuAction.CC_OP);
		org.mockito.Mockito.when(e.getParam1()).thenReturn(widget);
		m.entries.add(e); // the game adds on top
		return e;
	}

	private static void prayerOrbMenu(GameToScreen g, FakeMenu m)
	{
		m.entries.clear();
		m.entries.add(m.entry("Cancel", MenuAction.CANCEL));
		gameAdds(m, "Setup", InterfaceID.Orbs.PRAYERBUTTON);
		gameAdds(m, "Activate", InterfaceID.Orbs.PRAYERBUTTON);
		assertEquals("The game chooses the default action before our entry is added",
			Arrays.asList("Activate", "Setup", "Cancel"), m.topToBottom());
		g.plugin.onMenuOpened(new MenuOpened());
	}

	@Test
	public void rightClickAddsTheRegionAndTheRimFollows()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING, "reminderDelayTicks", 1));
		g.writesStick = true;
		FakeMenu m = new FakeMenu(g.client);
		g.standIn(12850).quickPrayers(false).at(100_000).tick();
		g.ticks(3);
		assertEquals("no region saved yet", Breathing.NONE, g.lastState(Orb.PRAYER).breathing);

		prayerOrbMenu(g, m);
		// R3: the game's options keep their order on top, ours sits just above Cancel, once
		assertEquals(Arrays.asList("Activate", "Setup", com.superorbs.prayer.ReminderMenu.ADD, "Cancel"), m.topToBottom());
		m.click(m.named(com.superorbs.prayer.ReminderMenu.ADD));
		assertEquals("12850", g.written.get("reminderRegions"));
		g.ticks(1);
		assertEquals(Breathing.AMBER, g.lastState(Orb.PRAYER).breathing);

		prayerOrbMenu(g, m);
		assertEquals(Arrays.asList("Activate", "Setup", com.superorbs.prayer.ReminderMenu.REMOVE, "Cancel"), m.topToBottom());
		m.click(m.named(com.superorbs.prayer.ReminderMenu.REMOVE));
		assertEquals("", g.written.get("reminderRegions"));
		g.ticks(1);
		assertEquals(Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.shutDown();
	}

	@Test
	public void noEntryWhenTheReminderIsOffOrOnAnotherOrb()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		FakeMenu m = new FakeMenu(g.client);
		g.standIn(12850);
		prayerOrbMenu(g, m);
		assertEquals("reminder off: the game's menu untouched", Arrays.asList("Activate", "Setup", "Cancel"), m.topToBottom());
		g.shutDown();

		GameToScreen e = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		FakeMenu n = new FakeMenu(e.client);
		e.standIn(12850);
		n.entries.add(n.entry("Cancel", MenuAction.CANCEL));
		gameAdds(n, "Toggle Run", InterfaceID.Orbs.RUNBUTTON);
		gameAdds(n, "Walk here", 0);
		e.plugin.onMenuOpened(new MenuOpened());
		assertEquals(Arrays.asList("Walk here", "Toggle Run", "Cancel"), n.topToBottom());
		e.shutDown();
	}

	@Test
	public void aReminderEntryFromThePreviousAreaDoesNotChangeTheSavedAreas()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		try
		{
			g.writesStick = true;
			FakeMenu menu = new FakeMenu(g.client);
			g.standIn(12850);
			prayerOrbMenu(g, menu);
			MenuEntry add = menu.named(com.superorbs.prayer.ReminderMenu.ADD);
			g.standIn(13106);
			menu.click(add);
			assertFalse(g.written.containsKey("reminderRegions"));
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void aFailingMenuEntryLeavesTheGamesMenu()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		FakeMenu m = new FakeMenu(g.client);
		// no player location yet (loading): no region, no entry, nothing thrown
		prayerOrbMenu(g, m);
		assertEquals(Arrays.asList("Activate", "Setup", "Cancel"), m.topToBottom());
		org.mockito.Mockito.when(g.client.getLocalPlayer()).thenThrow(new IllegalStateException("test"));
		prayerOrbMenu(g, m);
		assertEquals(Arrays.asList("Activate", "Setup", "Cancel"), m.topToBottom());
		g.shutDown();
	}

	// ---- regen-potion reminder ----

	@Test
	public void regenPotionCarriedAndNoneActiveGivesTheSoftRim()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.PVM));
		g.at(100_000).tick();
		g.frame();
		assertEquals(Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.carry(ItemID._2DOSE1PRAYER_REGENERATION).frame();
		assertEquals(Breathing.SOFT, g.lastState(Orb.PRAYER).breathing);
		g.varbit(net.runelite.api.gameval.VarbitID.PRAYER_REGENERATION_POTION_TIMER, 30).ticks(1);
		assertEquals("one is active", Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.varbit(net.runelite.api.gameval.VarbitID.PRAYER_REGENERATION_POTION_TIMER, 0).ticks(1);
		assertEquals("ran out, another carried", Breathing.SOFT, g.lastState(Orb.PRAYER).breathing);
		g.carry().frame();
		assertEquals("none carried", Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.shutDown();
	}

	// ---- the optional screen cues ----

	private static int corner(GameToScreen.Frame f)
	{
		return f.img.getRGB(GameToScreen.W - 1, GameToScreen.H - 1);
	}

	@Test
	public void tintShowsWithTheReminderUnderTheInterfaceAndGoesWithIt()
	{
		GameToScreen g = reminding("reminderTint", true, "reminderDelayTicks", 2);
		GameToScreen plain = reminding("reminderDelayTicks", 2);
		for (GameToScreen x : new GameToScreen[] {g, plain})
		{
			x.standIn(12850).quickPrayers(true).at(100_000).tick();
			x.quickPrayers(false).ticks(1);
		}
		assertEquals("not yet: 1 of 2 ticks", 0, corner(g.frame()));
		g.ticks(1);
		plain.ticks(1);
		GameToScreen.Frame on = g.frame();
		GameToScreen.Frame off = plain.frame();
		assertNotEquals("the game view is tinted", 0, corner(on));
		// under the interface: RuneLite draws UNDER_WIDGETS before ABOVE_WIDGETS, where every orb overlay is
		for (net.runelite.client.ui.overlay.Overlay o : g.overlays())
		{
			if (o instanceof com.superorbs.prayer.ScreenCue)
			{
				assertEquals(net.runelite.client.ui.overlay.OverlayLayer.UNDER_WIDGETS, o.getLayer());
			}
			else if (o instanceof com.superorbs.overlay.OrbBounds)
			{
				assertEquals(net.runelite.client.ui.overlay.OverlayLayer.ABOVE_WIDGETS, o.getLayer());
			}
		}
		// and every solid ring pixel is the same with and without it
		for (Orb o : Orb.STATUS_ORBS)
		{
			BufferedImage a = on.orbImage(o, 0);
			BufferedImage b = off.orbImage(o, 0);
			int solid = 0;
			for (int y = 0; y < a.getHeight(); y++)
			{
				for (int x = 0; x < a.getWidth(); x++)
				{
					if ((b.getRGB(x, y) >>> 24) == 255)
					{
						solid++;
						assertEquals(o + " at " + x + "," + y, b.getRGB(x, y), a.getRGB(x, y));
					}
				}
			}
			assertTrue(solid > 100);
		}
		g.quickPrayers(true);
		assertEquals("quick prayers on: gone in the same frame", 0, corner(g.frame()));
		g.shutDown();
		plain.shutDown();
	}

	@Test
	public void tintNeedsTheReminderRim()
	{
		GameToScreen g = reminding("reminderTint", true, "quickPrayerReminder", false, "reminderDelayTicks", 0);
		g.standIn(12850).quickPrayers(false).at(100_000).tick();
		assertEquals(0, corner(g.frame()));
		g.shutDown();
	}

	@Test
	public void regenPotionTextShowsOnItsOwnAndGoesWhenOneIsActive()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "regenPotionBanner", true));
		GameToScreen none = new GameToScreen(Cfg.preset(Preset.MINIMAL, "regenPotionBanner", true));
		g.at(100_000).tick();
		none.at(100_000).tick();
		GameToScreen.Frame a = g.carry(ItemID._4DOSE1PRAYER_REGENERATION).frame();
		GameToScreen.Frame b = none.frame();
		assertNotEquals("the text shows with the rim reminder off", a.hash(), b.hash());
		assertEquals("the rim reminder stays off", Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.varbit(net.runelite.api.gameval.VarbitID.PRAYER_REGENERATION_POTION_TIMER, 20).ticks(1);
		none.ticks(1);
		assertEquals("one active: no text", g.frames.get(g.frames.size() - 1).hash(), none.frames.get(none.frames.size() - 1).hash());
		g.shutDown();
		none.shutDown();
	}

	@Test
	public void failingCuesDrawNothingAndTheOrbsStay()
	{
		GameToScreen g = reminding("reminderTint", true, "regenPotionBanner", true, "reminderDelayTicks", 0);
		g.standIn(12850).quickPrayers(false).carry(ItemID._4DOSE1PRAYER_REGENERATION).at(100_000).tick();
		System.setProperty(Failsafe.PROPERTY, "cues");
		GameToScreen.Frame f = g.frame();
		assertEquals("no tint", 0, corner(f));
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " still drawn", f.drawn(o));
		}
		assertEquals("99", g.lastState(Orb.PRAYER).text);
		System.clearProperty(Failsafe.PROPERTY);
		assertNotEquals("back next frame", 0, corner(g.frame()));
		g.shutDown();
	}

	// ---- fix round 1 ----

	@Test
	public void manualPrayersAreNotNagged()
	{
		// review I1: a player praying by hand (quick prayers off) is protected and must never get the reminder
		GameToScreen g = reminding("reminderDelayTicks", 2, "reminderTint", true);
		g.standIn(12850).quickPrayers(false).pray(net.runelite.api.Prayer.PROTECT_FROM_MAGIC).at(100_000).tick();
		g.ticks(5);
		assertEquals(Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		assertEquals("no tint either", 0, corner(g.frames.get(g.frames.size() - 1)));
		g.pray().ticks(1);
		assertEquals("1 of 2 ticks with nothing on", Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.ticks(1);
		assertEquals("2 ticks with nothing on", Breathing.AMBER, g.lastState(Orb.PRAYER).breathing);
		assertNotEquals(0, corner(g.frames.get(g.frames.size() - 1)));
		g.pray(net.runelite.api.Prayer.PIETY).frame();
		assertEquals("a prayer on by hand ends it in the same frame", Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.shutDown();
	}

	@Test
	public void noReminderAtZeroPoints()
	{
		// review M2: nothing can be switched on at 0 points; the low flash speaks alone
		GameToScreen g = reminding("reminderDelayTicks", 0);
		g.standIn(12850).quickPrayers(false).prayer(0, 99).at(100_000).tick();
		g.ticks(2);
		assertEquals(Breathing.NONE, g.lastState(Orb.PRAYER).breathing);
		g.prayer(1, 99).frame();
		assertEquals(Breathing.AMBER, g.lastState(Orb.PRAYER).breathing);
		g.shutDown();
	}

	private static long cues(GameToScreen g)
	{
		return g.overlays().stream().filter(o -> o instanceof com.superorbs.prayer.ScreenCue).count();
	}

	private static void flip(GameToScreen g, String key, boolean v)
	{
		g.written.put(key, v);
		g.configChanged(key, String.valueOf(v));
	}

	@Test
	public void screenCuesLeaveOnToggleOffAndShutdown()
	{
		// review M4
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		g.writesStick = true;
		assertEquals("nothing while both are off", 0, cues(g));
		flip(g, "reminderTint", true);
		flip(g, "regenPotionBanner", true);
		assertEquals(2, cues(g));
		flip(g, "regenPotionBanner", true);
		assertEquals("no duplicates on a repeated on", 2, cues(g));
		flip(g, "reminderTint", false);
		assertEquals(1, cues(g));
		assertTrue(g.overlays().stream().anyMatch(o -> o instanceof com.superorbs.prayer.RegenPotionBanner));
		flip(g, "reminderTint", true);
		g.shutDown();
		assertEquals("shutdown takes them all", 0, cues(g));
	}

	@Test
	public void aFailingScreenCueSetupLeavesTheOrbs()
	{
		// review M3
		System.setProperty(Failsafe.PROPERTY, "screenCues");
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING, "reminderTint", true, "regenPotionBanner", true));
		assertEquals(0, cues(g));
		GameToScreen.Frame f = g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " drawn", f.drawn(o));
		}
		System.clearProperty(Failsafe.PROPERTY);
		g.writesStick = true;
		flip(g, "reminderTint", true);
		assertEquals("set up again on the next change", 2, cues(g));
		g.shutDown();
	}
}
