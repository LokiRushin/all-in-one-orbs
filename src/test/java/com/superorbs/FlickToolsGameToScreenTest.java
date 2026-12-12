package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.overlay.PrayerBarOverlay;
import com.superorbs.prayer.Metronome;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbState;
import com.superorbs.render.OrbState.Breathing;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import net.runelite.api.MenuAction;
import net.runelite.api.Prayer;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import org.junit.After;
import org.junit.Test;

/**
 * Task 10 (flick trainer, metronome, prayer bar; all off by default), game to screen: game ticks, clicks and client
 * ticks go in through the real plugin; pixels and recorded sounds come out. None of them hides, delays or changes the
 * real numbers, moves or takes a click, and each fails alone.
 */
public class FlickToolsGameToScreenTest
{
	@After
	public void clearForcedErrors()
	{
		System.clearProperty(Failsafe.PROPERTY);
	}

	private static GameToScreen trainer(Object... kv)
	{
		Object[] all = new Object[kv.length + 2];
		all[0] = "flickTrainer";
		all[1] = true;
		System.arraycopy(kv, 0, all, 2, kv.length);
		return new GameToScreen(Cfg.preset(Preset.MINIMAL, all));
	}

	/** Pixels of the prayer orb's disc (inside the ring) of a frame, row by row. */
	private static int[] disc(GameToScreen.Frame f)
	{
		Rectangle r = f.rects.get(Orb.PRAYER);
		int cx = r.x + r.width / 2;
		int cy = r.y + r.height / 2;
		int in = OrbPainter.discRadius(1.0);
		int[] out = new int[4 * in * in];
		int i = 0;
		for (int y = cy - in; y < cy + in; y++)
		{
			for (int x = cx - in; x < cx + in; x++)
			{
				double dx = x + 0.5 - cx;
				double dy = y + 0.5 - cy;
				out[i++] = dx * dx + dy * dy < (in - 1) * (in - 1) ? f.img.getRGB(x, y) : 0;
			}
		}
		return out;
	}

	private static boolean same(BufferedImage a, BufferedImage b)
	{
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

	// ---- flick trainer ----

	@Test
	public void twoGreenClicksMakeACombo_shownAsSmallTextUnderThePoints()
	{
		GameToScreen g = trainer();
		Scenarios.flicking(g);
		OrbState s = g.lastState(Orb.PRAYER);
		assertEquals("the number is the game's points", "43", s.text);
		assertEquals(43 / 99.0, s.level, 1e-12);
		assertEquals("combo 1 after a perfect flick", "x1", s.secondLine);
		assertEquals("hand 200 ms into the tick", 200 / 600.0, s.trainerHand, 1e-9);
		assertEquals(0.0, s.trainerZoneStart, 1e-9);
		assertEquals("default zone end 500 ms", 500 / 600.0, s.trainerZoneEnd, 1e-9);
		assertEquals("this tick's one click", 1, s.trainerClicks.length);
		assertEquals(50 / 600.0, s.trainerClicks[0], 1e-9);
		g.shutDown();
	}

	@Test
	public void comboTextFitsTheDiscAtDefaultSize()
	{
		GameToScreen g = trainer();
		Scenarios.flicking(g);
		assertTrue("x1 under 43 fits at 100 %", OrbPainter.showsSecondLine(g.lastState(Orb.PRAYER), 1.0));
		g.shutDown();
	}

	@Test
	public void trainerDrawsOnTheRingOnly_discAndNumberPixelIdentical()
	{
		GameToScreen on = trainer();
		GameToScreen off = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		for (GameToScreen g : new GameToScreen[] {on, off})
		{
			// one click only: no combo text, so the disc must be untouched
			g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
			g.after(100).clickQuickPrayers();
			g.after(200).frame();
		}
		GameToScreen.Frame a = on.frames.get(on.frames.size() - 1);
		GameToScreen.Frame b = off.frames.get(off.frames.size() - 1);
		assertTrue("disc + number identical", java.util.Arrays.equals(disc(a), disc(b)));
		assertFalse("the ring shows the trainer", same(a.orbImage(Orb.PRAYER, 0), b.orbImage(Orb.PRAYER, 0)));
		for (Orb o : new Orb[] {Orb.HP, Orb.RUN, Orb.SPEC})
		{
			assertTrue(o + " untouched", same(a.orbImage(o, 4), b.orbImage(o, 4)));
		}
		assertEquals("same click boxes", a.widgets, b.widgets);
		on.shutDown();
		off.shutDown();
	}

	@Test
	public void lowPrayerFlashAndRimUnchangedWithTheTrainer()
	{
		GameToScreen on = trainer("lowPrayerRim", true);
		GameToScreen off = new GameToScreen(Cfg.preset(Preset.MINIMAL, "lowPrayerRim", true));
		for (GameToScreen g : new GameToScreen[] {on, off})
		{
			g.prayer(5, 99).pray(Prayer.PIETY).at(100_000).tick();
			g.after(100).frame();
		}
		OrbState s = on.lastState(Orb.PRAYER);
		assertEquals("5", s.text);
		assertTrue(s.flashBright);
		assertEquals(Breathing.RED, s.breathing);
		GameToScreen.Frame a = on.frames.get(on.frames.size() - 1);
		GameToScreen.Frame b = off.frames.get(off.frames.size() - 1);
		assertTrue("flashed disc identical", java.util.Arrays.equals(disc(a), disc(b)));
		// the breathing rim is the outermost band: a pixel on it straight below the centre is the same
		Rectangle r = a.rects.get(Orb.PRAYER);
		int cx = r.x + r.width / 2;
		int cy = r.y + r.height / 2;
		int rim = OrbPainter.rimEnd(1.0) - 1;
		assertEquals(b.img.getRGB(cx, cy + rim), a.img.getRGB(cx, cy + rim));
		assertEquals(b.img.getRGB(cx - rim, cy), a.img.getRGB(cx - rim, cy));
		on.shutDown();
		off.shutDown();
	}

	@Test
	public void zoneSettingDrawsItsArcAndColoursTheMarks_handIsWhite()
	{
		GameToScreen g = trainer("flickZoneStartMs", 200, "flickZoneEndMs", 400);
		g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
		g.after(100).clickQuickPrayers(); // 60 degrees: outside the zone
		g.after(200).clickQuickPrayers(); // 180 degrees: inside
		GameToScreen.Frame f = g.after(150).frame(); // hand at 450 ms = 270 degrees (9 o'clock)
		OrbState s = g.lastState(Orb.PRAYER);
		assertEquals(200 / 600.0, s.trainerZoneStart, 1e-9);
		assertEquals(400 / 600.0, s.trainerZoneEnd, 1e-9);
		Rectangle r = f.rects.get(Orb.PRAYER);
		int cx = r.x + r.width / 2;
		int cy = r.y + r.height / 2;
		// scale 1: ring band [12, 15), lane [18, 20)
		int lane = f.img.getRGB(cx - 1, cy + 18);
		assertEquals("lane green inside the zone (6 o'clock)", 0x22E35A, lane & 0xFFFFFF);
		assertTrue(lane >>> 24 > 0x80);
		assertEquals("lane empty outside the zone (3 o'clock)", 0, f.img.getRGB(cx + 18, cy) >>> 24);
		assertEquals("in-zone click mark green", 0xFF22E35A, f.img.getRGB(cx, cy + 13));
		assertEquals("out-of-zone click mark red", 0xFFFF3030, f.img.getRGB(cx + 11, cy - 7));
		assertEquals("hand white", 0xFFFFFFFF, f.img.getRGB(cx - 17, cy));
		// the tick scores: one click outside the zone breaks the combo
		g.at(100_600).tick();
		g.after(10).frame();
		assertFalse("no combo", g.lastState(Orb.PRAYER).secondLine.startsWith("x"));
		g.shutDown();
	}

	@Test
	public void clicksAreReadNeverConsumed()
	{
		GameToScreen g = trainer();
		g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
		MenuOptionClicked a = g.after(100).click(InterfaceID.Orbs.PRAYERBUTTON, MenuAction.CC_OP);
		MenuOptionClicked b = g.after(50).click(InterfaceID.Prayerbook.PRAYER1 + 5, MenuAction.CC_OP);
		assertFalse(a.isConsumed());
		assertFalse(b.isConsumed());
		g.frame();
		assertEquals("the orb and a prayer in the book both count", 2, g.lastState(Orb.PRAYER).trainerClicks.length);
		g.shutDown();
	}

	@Test
	public void otherClicksDoNotCount()
	{
		GameToScreen g = trainer();
		g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
		g.after(100).click(InterfaceID.Orbs.RUNBUTTON, MenuAction.CC_OP);
		g.click(InterfaceID.Orbs.PRAYERBUTTON, MenuAction.WALK);
		g.click(InterfaceID.Prayerbook.PRAYER30 + 1, MenuAction.CC_OP);
		g.frame();
		assertEquals(0, g.lastState(Orb.PRAYER).trainerClicks.length);
		// minimised minimap's own prayer button counts too
		g.click(InterfaceID.OrbsNomap.PRAYERBUTTON, MenuAction.CC_OP_LOW_PRIORITY);
		g.frame();
		assertEquals(1, g.lastState(Orb.PRAYER).trainerClicks.length);
		g.shutDown();
	}

	@Test
	public void latencySettingMovesTheMarkAndRollsIntoTheNextTick()
	{
		GameToScreen g = trainer("clickLatencyMs", 120);
		g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
		g.after(100).clickQuickPrayers();
		g.frame();
		assertEquals(220 / 600.0, g.lastState(Orb.PRAYER).trainerClicks[0], 1e-9);
		g.after(400).clickQuickPrayers(); // 500 + 120 = 620: the next tick
		g.frame();
		assertEquals(1, g.lastState(Orb.PRAYER).trainerClicks.length);
		g.at(100_600).tick();
		g.after(10).frame();
		assertEquals(20 / 600.0, g.lastState(Orb.PRAYER).trainerClicks[0], 1e-9);
		g.shutDown();
	}

	@Test
	public void trainerOffShowsNothingAndForgets()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		Scenarios.flicking(g);
		OrbState s = g.lastState(Orb.PRAYER);
		assertTrue(Double.isNaN(s.trainerHand));
		assertEquals(0, s.trainerClicks.length);
		assertFalse("no combo text", s.secondLine.startsWith("x"));
		g.shutDown();
	}

	@Test
	public void aFailingTrainerLeavesTheOrbs()
	{
		for (String place : new String[] {"trainer", "paint.trainer", "trainerClick", "flickTick"})
		{
			System.setProperty(Failsafe.PROPERTY, place);
			GameToScreen g = trainer("lowPrayerRim", true);
			g.prayer(5, 99).pray(Prayer.PIETY).at(100_000).tick();
			g.after(100).clickQuickPrayers();
			g.after(50).clickQuickPrayers();
			g.at(100_600).tick();
			GameToScreen.Frame f = g.after(100).frame();
			OrbState s = g.lastState(Orb.PRAYER);
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(place + ": " + o + " still drawn", f.drawn(o));
			}
			assertEquals(place, "5", s.text);
			assertTrue(place, s.flashBright);
			assertEquals(place, Breathing.RED, s.breathing);
			g.shutDown();
			System.clearProperty(Failsafe.PROPERTY);
		}
	}

	// ---- metronome ----

	@Test
	public void tickAt85AndTockAt515WithTheirVolumes()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "metronomeTick", true, "metronomeTock", true,
			"tickVolume", 100, "tockVolume", 50));
		g.at(100_000).tick();
		g.clientTicksFor(580);
		assertEquals(2, g.sounds.size());
		long[] tick = g.sounds.get(0);
		long[] tock = g.sounds.get(1);
		assertEquals(Metronome.TICK_SOUND, tick[0]);
		assertEquals(127, tick[1]);
		assertTrue("tick at +85 (next client tick)", tick[2] >= 100_085 && tick[2] < 100_105);
		assertEquals(Metronome.TOCK_SOUND, tock[0]);
		assertEquals(64, tock[1]);
		assertTrue("tock at +515", tock[2] >= 100_515 && tock[2] < 100_535);
		g.shutDown();
	}

	@Test
	public void oneTickAndOneTockPerGameTick()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "metronomeTick", true, "metronomeTock", true,
			"tockVolume", 40));
		g.at(100_000);
		for (int i = 0; i < 5; i++)
		{
			g.tick();
			g.clientTicksFor(600);
		}
		assertEquals(10, g.sounds.size());
		g.shutDown();
	}

	@Test
	public void offOrMutedPlaysNothing()
	{
		Object[][] cases = {
			{"metronomeTick", false, "metronomeTock", false, "tockVolume", 50},
			{"metronomeTick", true, "tickVolume", 0},
			{"metronomeTock", true},
		};
		for (Object[] c : cases)
		{
			GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, c));
			g.at(100_000).tick();
			g.clientTicksFor(600).frame();
			assertEquals(java.util.Arrays.toString(c), 0, g.sounds.size());
			g.shutDown();
		}
	}

	@Test
	public void noCatchUpBurstAfterAStall()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "metronomeTick", true));
		g.at(100_000).tick();
		g.after(1000).clientTick();
		assertEquals(0, g.sounds.size());
		g.shutDown();
	}

	@Test
	public void aFailingMetronomeLeavesTheOrbs()
	{
		System.setProperty(Failsafe.PROPERTY, "metronome");
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "metronomeTick", true));
		g.prayer(43, 99).at(100_000).tick();
		GameToScreen.Frame f = g.clientTicksFor(600).frame();
		assertEquals(0, g.sounds.size());
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " still drawn", f.drawn(o));
		}
		g.shutDown();
	}

	@Test
	public void logoutSilencesTheMetronomeAndClearsTheTrainer()
	{
		for (net.runelite.api.GameState left : new net.runelite.api.GameState[] {net.runelite.api.GameState.LOGIN_SCREEN,
			net.runelite.api.GameState.CONNECTION_LOST, net.runelite.api.GameState.HOPPING})
		{
			GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "metronomeTick", true, "metronomeTock", true,
				"tockVolume", 50));
			g.at(100_000).tick();
			g.after(40).gameState(left);
			g.clientTicksFor(600);
			assertEquals(left + ": no sound once out of the game", 0, g.sounds.size());
			g.shutDown();
		}
	}

	@Test
	public void noStaleComboOrMarksAfterAHop()
	{
		GameToScreen g = trainer();
		Scenarios.flicking(g);
		assertEquals("x1", g.lastState(Orb.PRAYER).secondLine);
		g.gameState(net.runelite.api.GameState.HOPPING);
		g.gameState(net.runelite.api.GameState.LOADING);
		g.gameState(net.runelite.api.GameState.LOGGED_IN);
		g.after(100).frame();
		OrbState s = g.lastState(Orb.PRAYER);
		assertFalse("no combo after the hop", s.secondLine.startsWith("x"));
		assertEquals("no click marks after the hop", 0, s.trainerClicks.length);
		assertEquals("43", s.text);
		// review 2, item 7 (Astra A4): the old world's tick clock is gone too; no hand or line until the new world ticks
		assertTrue("no tick yet on the new world: " + s.trainerHand, Double.isNaN(s.trainerHand));
		g.shutDown();
	}

	/** Review 2, item 7: a scene load (region border, teleport) is no hop; the clock and the combo carry on. */
	@Test
	public void aSceneLoadKeepsTheClockAndTheCombo()
	{
		GameToScreen g = trainer();
		Scenarios.flicking(g);
		g.gameState(net.runelite.api.GameState.LOADING);
		g.gameState(net.runelite.api.GameState.LOGGED_IN);
		g.after(10).frame();
		OrbState s = g.lastState(Orb.PRAYER);
		assertEquals("x1", s.secondLine);
		assertFalse("the hand keeps going", Double.isNaN(s.trainerHand));
		g.shutDown();
	}

	/** Review 2, item 7 (Astra A5): a click another plugin consumed never reached the game, so it never counts. */
	@Test
	public void aConsumedClickDoesNotCount()
	{
		GameToScreen g = trainer();
		g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
		g.after(100).clickConsumed(InterfaceID.Orbs.PRAYERBUTTON, MenuAction.CC_OP);
		g.frame();
		assertEquals(0, g.lastState(Orb.PRAYER).trainerClicks.length);
		g.shutDown();
	}

	// ---- prayer bar ----

	private static PrayerBarOverlay bar(GameToScreen g)
	{
		for (Overlay o : g.overlays())
		{
			if (o instanceof PrayerBarOverlay)
			{
				return (PrayerBarOverlay) o;
			}
		}
		return null;
	}

	@Test
	public void prayerBarShowsTheGamesPointsOverThePlayer()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "prayerBar", true));
		PrayerBarOverlay b = bar(g);
		assertNotNull(b);
		assertEquals("under the interface: never over the orbs", OverlayLayer.ABOVE_SCENE, b.getLayer());
		GameToScreen.Frame f = g.prayer(43, 99).frame();
		int x0 = g.barAnchor.getX() - PrayerBarOverlay.WIDTH / 2;
		int y = g.barAnchor.getY() + 2;
		int fill = (int) Math.ceil(PrayerBarOverlay.WIDTH * 43 / 99.0);
		assertEquals(new java.awt.Color(0, 149, 151).getRGB(), f.img.getRGB(x0 + fill - 1, y));
		assertEquals(java.awt.Color.BLACK.getRGB(), f.img.getRGB(x0 + fill, y));
		g.shutDown();
		assertTrue("removed at shutdown", bar(g) == null);
	}

	@Test
	public void prayerBarFollowsItsTickBoxAndOffRegistersNothing()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		assertTrue("off by default: nothing registered", bar(g) == null);
		g.writesStick = true;
		g.written.put("prayerBar", true);
		g.configChanged("prayerBar", "true");
		assertNotNull(bar(g));
		g.configChanged("prayerBar", "true");
		assertEquals("no duplicate", 1, g.overlays().stream().filter(o -> o instanceof PrayerBarOverlay).count());
		g.written.put("prayerBar", false);
		g.configChanged("prayerBar", "false");
		assertTrue(bar(g) == null);
		g.shutDown();
	}

	@Test
	public void prayerBarShowsTheTickLineAndTheTrainersClicks()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "prayerBar", true, "flickTrainer", true));
		g.prayer(99, 99).pray(Prayer.PIETY).at(100_000).tick();
		g.after(100).clickQuickPrayers();
		GameToScreen.Frame f = g.after(200).frame();
		int x0 = g.barAnchor.getX() - PrayerBarOverlay.WIDTH / 2;
		int y = g.barAnchor.getY() + 2;
		assertEquals("click mark at 100 ms", new java.awt.Color(0xFFC21A).getRGB(), f.img.getRGB(x0 + 5, y));
		assertEquals("tick line at 300 ms", java.awt.Color.WHITE.getRGB(), f.img.getRGB(x0 + 15, y));
		g.shutDown();
	}

	@Test
	public void prayerBarOffScreenOrFailingLeavesTheOrbs()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "prayerBar", true));
		g.barAnchor = null;
		GameToScreen.Frame f = g.prayer(43, 99).frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(f.drawn(o));
		}
		System.setProperty(Failsafe.PROPERTY, "prayerBar");
		g.barAnchor = new net.runelite.api.Point(330, 170);
		f = g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " still drawn", f.drawn(o));
		}
		assertEquals(0, f.img.getRGB(330, 172) >>> 24);
		// the tick line fails alone: the bar and the trainer stay
		System.setProperty(Failsafe.PROPERTY, "prayerBarLine");
		g.pray(Prayer.PIETY).at(200_000).tick();
		f = g.after(300).frame();
		assertEquals("bar still drawn, no line", new java.awt.Color(0, 149, 151).getRGB(), f.img.getRGB(330 - 15, 172));
		assertTrue("no tick line", f.img.getRGB(330, 172) != java.awt.Color.WHITE.getRGB());
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " still drawn", f.drawn(o));
		}
		assertTrue("the orb's flick line is not touched", !Double.isNaN(g.lastState(Orb.PRAYER).flickLineProgress));
		g.shutDown();
	}
}
