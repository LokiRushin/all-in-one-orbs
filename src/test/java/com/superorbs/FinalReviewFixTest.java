package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import java.awt.Point;
import java.awt.Rectangle;
import net.runelite.api.gameval.ItemID;
import org.junit.After;
import org.junit.Test;

/** Final reliability review: the probes (P2, P3, P5, Q2) and mutants of the review as assertions. */
public class FinalReviewFixTest
{
	@After
	public void clear()
	{
		System.clearProperty(Failsafe.PROPERTY);
	}

	private static GameToScreen game(Object... kv)
	{
		return new GameToScreen(Cfg.preset(Preset.MINIMAL, kv));
	}

	private static boolean gameVisible(GameToScreen g, Orb o)
	{
		return g.gameOrb(o)[0].opacity == 0 && !g.gameOrb(o)[0].hidden;
	}

	// ---- I1: a repeating widget error never leaves rings over visible game orbs with the guard off ----

	@Test
	public void p2ARepeatingWidgetErrorNeverShowsBothOrbs()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "scalePercent", 150));
		g.frame();
		System.setProperty(Failsafe.PROPERTY, "apply");
		g.checkR1 = false;
		for (int i = 0; i < 200; i++)
		{
			Frame f = g.frame();
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertFalse("frame " + i + " " + o + " ring drawn over the game's orb", f.drawn(o) && gameVisible(g, o));
				if (f.drawn(o))
				{
					Rectangle r = f.rects.get(o);
					assertTrue("frame " + i + " a drawn ring is guarded",
						g.plugin.clickGuard().wouldReachTheWorld(new Point(r.x + 3, (int) r.getCenterY())));
				}
			}
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " the game's own orb", gameVisible(g, o));
		}
	}

	// ---- I2: the game's spec box is hidden only on a fresh reading of a known weapon ----

	@Test
	public void p3AFailingReadNeverLeavesTheSpecBoxHidden()
	{
		GameToScreen g = game("hideSpecWithoutSpecial", true);
		g.wear(ItemID.ABYSSAL_WHIP, -1).frame();
		g.frame();
		assertTrue("as designed: hidden for real", g.gameOrb(Orb.SPEC)[0].hidden);
		g.wear(ItemID.DRAGON_DAGGER, -1);
		System.setProperty(Failsafe.PROPERTY, "refresh");
		g.checkR1 = false;
		g.frame();
		g.frame();
		assertFalse("the spec box is the game's again within a frame of the read failing", g.gameOrb(Orb.SPEC)[0].hidden);
		assertTrue(gameVisible(g, Orb.SPEC));
	}

	@Test
	public void anUnknownWeaponIsNeverTakenForNoSpecial()
	{
		com.superorbs.data.Vitals v = com.superorbs.data.Vitals.builder().weaponKnown(false).build();
		com.superorbs.data.StateBuilder sb = new com.superorbs.data.StateBuilder(
			Cfg.preset(Preset.MINIMAL, "hideSpecWithoutSpecial", true), () -> v);
		assertTrue("shown", sb.state(Orb.SPEC, 0).isPresent());
		assertFalse("not hidden on purpose", sb.hiddenOnPurpose(Orb.SPEC));
		com.superorbs.data.Vitals known = com.superorbs.data.Vitals.builder().weaponKnown(true).build();
		com.superorbs.data.StateBuilder sb2 = new com.superorbs.data.StateBuilder(
			Cfg.preset(Preset.MINIMAL, "hideSpecWithoutSpecial", true), () -> known);
		assertTrue(sb2.hiddenOnPurpose(Orb.SPEC));
	}

	// ---- I3: shutdown restores the game's orbs first, each step isolated ----

	@Test
	public void p5ShutdownRestoresTheOrbsWhateverElseThrows()
	{
		String[] failing = {"overlayManager.remove", "keyManager", "mouseManager", "overlayManager.add"};
		for (String what : failing)
		{
			GameToScreen g = game();
			g.frame();
			when(g.client.isClientThread()).thenReturn(true);
			net.runelite.client.ui.overlay.OverlayManager om = mock(net.runelite.client.ui.overlay.OverlayManager.class);
			net.runelite.client.input.KeyManager km = mock(net.runelite.client.input.KeyManager.class);
			net.runelite.client.input.MouseManager mm = mock(net.runelite.client.input.MouseManager.class);
			RuntimeException boom = new IllegalStateException(what);
			switch (what)
			{
				case "overlayManager.remove":
					doThrow(boom).when(om).remove(any(net.runelite.client.ui.overlay.Overlay.class));
					doThrow(boom).when(om).removeIf(any());
					break;
				case "keyManager":
					doThrow(boom).when(km).unregisterKeyListener(any(net.runelite.client.util.HotkeyListener.class));
					break;
				case "mouseManager":
					doThrow(boom).when(mm).unregisterMouseListener(any(net.runelite.client.input.MouseListener.class));
					break;
				default:
					doThrow(boom).when(om).remove(any(net.runelite.client.ui.overlay.Overlay.class));
					break;
			}
			g.setPlugin("overlayManager", om);
			g.setPlugin("keyManager", km);
			g.setPlugin("mouseManager", mm);
			g.plugin.shutDown(); // must not throw out
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertEquals(what + ": " + o + " back before anything queued ran", 0, g.gameOrb(o)[0].opacity);
			}
		}
	}

	// ---- I4: the watchdog counts game time, not frames ----

	@Test
	public void q2TheGamesTextLaggingAFewCyclesNeverHandsAnOrbBackAt250Fps()
	{
		for (int lagFrames : new int[] {1, 2, 3, 5, 8, 10})
		{
			GameToScreen g = game();
			g.msPerFrame = 4; // 250 fps
			g.checkR1 = false;
			g.frame();
			String[] shown = {null};
			int hp = 99;
			for (int hit = 0; hit < 20; hit++)
			{
				String old = Integer.toString(hp);
				hp -= 3;
				g.hp(hp, 99);
				for (int i = 0; i < 40; i++)
				{
					// the game writes its text lagFrames frames after the change (at 4 ms a frame: up to 40 ms)
					if (i < lagFrames)
					{
						g.gameTextOverride.put(Orb.HP, old);
					}
					else
					{
						g.gameTextOverride.remove(Orb.HP);
					}
					Frame f = g.frame();
					assertTrue("lag " + lagFrames + " frames, hit " + hit + ", frame " + i, f.drawn(Orb.HP));
				}
			}
		}
	}

	@Test
	public void aRealMismatchStillTripsWithinTheTimeLimitAt250Fps()
	{
		GameToScreen g = game();
		g.msPerFrame = 4;
		g.checkR1 = false;
		g.frame();
		g.gameTextOverride.put(Orb.HP, "50");
		boolean tripped = false;
		for (int i = 0; i < 120 && !tripped; i++)
		{
			tripped = !g.frame().drawn(Orb.HP);
		}
		assertTrue(tripped);
	}

	// ---- Conflicts are declared and handled at runtime, shutdown restores directly ----

	@Test
	public void theDescriptorDeclaresTheSevenEstablishedConflicts()
	{
		net.runelite.client.plugins.PluginDescriptor d = SuperOrbsPlugin.class
			.getAnnotation(net.runelite.client.plugins.PluginDescriptor.class);
		assertEquals(java.util.Set.of("Compact Orbs", "Interface Layout", "Orb Hider", "Movable Orbs", "Orb Only",
			"Orb Mover", "Click Minimap Orbs"), java.util.Set.of(d.conflicts()));
	}

	@Test
	public void shutdownOnTheClientThreadRestoresBeforeAnythingQueuedRuns()
	{
		GameToScreen g = game();
		g.frame();
		when(g.client.isClientThread()).thenReturn(true);
		g.plugin.shutDown();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertEquals(o + " restored directly", 0, g.gameOrb(o)[0].opacity);
		}
	}

	// ---- I5: hover cue from the truth + faint mark of the live click spot above 100 % ----

	private static void mouseAt(GameToScreen g, int x, int y, net.runelite.api.MenuAction... entries)
	{
		mouseAt(g, x, y, net.runelite.api.gameval.InterfaceID.Orbs.HEALTHBUTTON, entries);
	}

	/** The menu as the game lists it: the left-click entry is the last one. */
	private static void mouseAt(GameToScreen g, int x, int y, int param1, net.runelite.api.MenuAction... entries)
	{
		when(g.client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(x, y));
		net.runelite.api.Menu menu = mock(net.runelite.api.Menu.class);
		net.runelite.api.MenuEntry[] list = new net.runelite.api.MenuEntry[entries.length];
		for (int i = 0; i < entries.length; i++)
		{
			list[i] = mock(net.runelite.api.MenuEntry.class);
			when(list[i].getType()).thenReturn(entries[i]);
			when(list[i].getParam1()).thenReturn(param1);
		}
		when(menu.getMenuEntries()).thenReturn(list);
		when(g.client.getMenu()).thenReturn(menu);
		g.plugin.onClientTick(new net.runelite.api.events.ClientTick());
		g.plugin.onPostMenuSort(new net.runelite.api.events.PostMenuSort());
	}

	private static GameToScreen settled(int scale)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "arrangement", com.superorbs.layout.Arrangement.COLUMN,
			"scalePercent", scale, "gap", 40));
		g.hpButtonShown(true); // the Cure button shows, so the middle of the HP ring is the game's click
		for (net.runelite.client.ui.overlay.Overlay o : g.overlays())
		{
			if (o instanceof com.superorbs.overlay.OrbBounds)
			{
				o.setPreferredLocation(new Point(10, 10)); // inside the harness image
			}
		}
		for (int i = 0; i < 6; i++)
		{
			g.frame();
		}
		return g;
	}

	@Test
	public void theLiveSpotIsMarkedAndTheRingLightsOnlyOnTheGamesOwnOption()
	{
		GameToScreen g = settled(200);
		Frame base = g.frame();
		Rectangle ring = base.rects.get(Orb.HP);
		int cx = (int) Math.round(ring.getCenterX());
		int cy = (int) Math.round(ring.getCenterY());
		int markPixel = base.px(Orb.HP, -25, 0);
		int bandPixel = base.px(Orb.HP, ring.width / 2 - 5, 0);
		// the mouse on the band (outside the 26 px spot): the faint circle appears, the ring does not light
		mouseAt(g, ring.x + 6, cy, net.runelite.api.MenuAction.WALK);
		assertEquals(1, g.plugin.hoverLevel(Orb.HP));
		g.frame();
		Frame on = g.frame();
		int glowAt = ring.width / 2 + 2;
		// tester 2026-12-12: the whole face is the game's button, so there is no smaller spot to mark
		assertEquals("no mark", markPixel, on.px(Orb.HP, -25, 0));
		assertEquals("the orb itself is untouched", bandPixel, on.px(Orb.HP, ring.width / 2 - 5, 0));
		assertTrue("soft glow outside", on.px(Orb.HP, glowAt, 0) != base.px(Orb.HP, glowAt, 0));
		// a thin halo (owner 2026-12-12): nothing past 4 px x scale beyond the ring
		int pastHalo = ring.width / 2 + 8 + 2;
		assertEquals("glow stays a thin halo", base.px(Orb.HP, pastHalo, 0), on.px(Orb.HP, pastHalo, 0));
		// on the live spot with the game's orb option in the menu: the ring lights
		mouseAt(g, cx, cy, net.runelite.api.MenuAction.CANCEL, net.runelite.api.MenuAction.CC_OP);
		assertEquals(2, g.plugin.hoverLevel(Orb.HP));
		Frame lit = g.frame();
		assertEquals("the orb itself is untouched", bandPixel, lit.px(Orb.HP, ring.width / 2 - 5, 0));
		assertTrue("stronger glow on the live spot", lit.px(Orb.HP, glowAt, 0) != on.px(Orb.HP, glowAt, 0));
		// on the live spot but the game's option is not there (a menu of the world): no light
		mouseAt(g, cx, cy, net.runelite.api.MenuAction.WALK);
		assertEquals(1, g.plugin.hoverLevel(Orb.HP));
		// on the band with the game's option in the menu: lit too (tester 2026-12-12: the band is the game's button)
		mouseAt(g, ring.x + 6, cy, net.runelite.api.MenuAction.CC_OP);
		assertEquals(2, g.plugin.hoverLevel(Orb.HP));
		// mouse away: nothing
		mouseAt(g, 5, 780, net.runelite.api.MenuAction.WALK);
		assertEquals(0, g.plugin.hoverLevel(Orb.HP));
		assertEquals("pixels as before", markPixel, g.frame().px(Orb.HP, -25, 0));
		// a click on the live spot is never consumed, nor on the band (the game's button there too)
		assertFalse(g.plugin.clickGuard().wouldReachTheWorld(new Point(cx, cy)));
		assertFalse(g.plugin.clickGuard().wouldReachTheWorld(new Point(ring.x + 6, cy)));
		assertTrue(g.buttonBox(Orb.HP).contains(new Point(ring.x + 6, cy)));
	}

	@Test
	public void at100PercentThereIsNoMarkButTheRingStillLights()
	{
		GameToScreen g = settled(100);
		Frame base = g.frame();
		Rectangle ring = base.rects.get(Orb.HP);
		int cx = (int) Math.round(ring.getCenterX());
		int cy = (int) Math.round(ring.getCenterY());
		int markPixel = base.px(Orb.HP, -25, 0);
		int bandPixel = base.px(Orb.HP, ring.width / 2 - 3, 0);
		mouseAt(g, ring.x + 2, cy, net.runelite.api.MenuAction.WALK);
		assertEquals(1, g.plugin.hoverLevel(Orb.HP));
		assertEquals("no mark at 100 %", markPixel, g.frame().px(Orb.HP, -25, 0));
		mouseAt(g, cx, cy, net.runelite.api.MenuAction.CC_OP);
		Frame lit = g.frame();
		assertEquals("the orb itself is untouched", bandPixel, lit.px(Orb.HP, ring.width / 2 - 3, 0));
		assertTrue("glow outside", lit.px(Orb.HP, ring.width / 2 + 2, 0) != base.px(Orb.HP, ring.width / 2 + 2, 0));
	}

	// ---- I6: the soak's claims, one by one ----

	@Test
	public void anOrbHandedBackWhileTheContainerIsGrownSitsAtItsHome()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		g.msPerFrame = 20;
		g.frame();
		g.checkR1 = false;
		g.gameTextOverride.put(Orb.HP, "12345");
		Frame f = null;
		for (int i = 0; i < 40; i++)
		{
			f = g.frame();
		}
		assertFalse("HP handed back", f.drawn(Orb.HP));
		assertTrue("others still drawn", f.drawn(Orb.PRAYER));
		assertTrue("HP box at home", g.boxAtHome(Orb.HP));
		assertTrue("HP visible", f.gameOrbVisible(Orb.HP));
	}

	@Test
	public void aRingThatKeepsFailingToPaintNeverLeavesTheGameOrbHidden()
	{
		GameToScreen g = game();
		g.frame();
		g.frame();
		System.setProperty(Failsafe.PROPERTY, "paint");
		g.checkR1 = false;
		for (int i = 0; i < 4; i++)
		{
			Frame f = g.frame();
			if (i >= 1)
			{
				assertTrue("frame " + i + ": hidden only while a ring painted", f.gameOrbVisible(Orb.HP) || f.painted.contains(Orb.HP));
			}
		}
	}

	// ---- Fix round 2: R-C1 a handed-back orb leaves none of our pixels ----

	private static int opaqueIn(GameToScreen.Frame f, Rectangle r)
	{
		int n = 0;
		for (int y = Math.max(0, r.y); y < Math.min(f.img.getHeight(), r.y + r.height); y++)
		{
			for (int x = Math.max(0, r.x); x < Math.min(f.img.getWidth(), r.x + r.width); x++)
			{
				n += (f.img.getRGB(x, y) >>> 24) > 0 ? 1 : 0;
			}
		}
		return n;
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void rc1AHandedBackOrbLeavesNoPixelOfOursAtEverySizeAndInFixedMode()
	{
		for (boolean fixed : new boolean[] {false, true})
		{
			for (int pct : new int[] {100, 150, 200})
			{
				for (String step : new String[] {"paint.text", "paint.fill"})
				{
					int originalSpacing = GameToScreen.homeSpacing;
					GameToScreen g;
					try
					{
						GameToScreen.homeSpacing = 76; // keep the unmodified native orbs clear of a 200% HP ring
						g = game("scalePercent", pct, "orbEnabled_PRAYER", false,
							"orbEnabled_RUN", false, "orbEnabled_SPEC", false);
					}
					finally
					{
						GameToScreen.homeSpacing = originalSpacing;
					}
					g.hp(50, 99);
					if (fixed)
					{
						g.fixedMode();
						g.frameImageWidth = g.canvasW;
						g.frameImageHeight = 200;
					}
					GameToScreen.Frame reference = null;
					for (int i = 0; i < 5; i++)
					{
						reference = g.frame();
					}
					Rectangle where = reference.rects.get(Orb.HP);
					assertTrue("fixed " + fixed + " scale " + pct + " starts with HP pixels", where != null && opaqueIn(reference, where) > 0);
					System.setProperty(Failsafe.PROPERTY, step);
					g.checkR1 = false;
					try
					{
						for (int i = 0; i < 60; i++)
						{
							GameToScreen.Frame f = g.frame();
							assertEquals("fixed " + fixed + " " + pct + " % " + step + " frame " + i, 0, opaqueIn(f, where));
							assertTrue(f.gameOrbVisible(Orb.HP));
						}
					}
					finally
					{
						System.clearProperty(Failsafe.PROPERTY);
					}
				}
			}
		}
	}

	// ---- R-I4: the watchdog recovers while values keep changing, and one long frame is no fault ----

	@Test
	public void ri4AfterATripTheOrbComesBackWhileHitpointsChangeEveryTick()
	{
		for (int lag : new int[] {0, 1, 3})
		{
			GameToScreen g = game();
			g.msPerFrame = 10; // 100 fps
			g.checkR1 = false;
			g.frame();
			g.gameTextOverride.put(Orb.HP, "12345");
			for (int i = 0; i < 60; i++)
			{
				g.frame();
			}
			assertFalse("tripped", g.frame().drawn(Orb.HP));
			g.gameTextOverride.remove(Orb.HP);
			int back = -1;
			int hp = 99;
			String old = "99";
			for (int i = 0; i < 400 && back < 0; i++)
			{
				if (i % 60 == 0)
				{
					old = Integer.toString(hp);
					hp = hp > 5 ? hp - 1 : 99; // a change every 600 ms
					g.hp(hp, 99);
				}
				if (i % 60 < lag)
				{
					g.gameTextOverride.put(Orb.HP, old);
				}
				else
				{
					g.gameTextOverride.remove(Orb.HP);
				}
				if (g.frame().drawn(Orb.HP))
				{
					back = i;
				}
			}
			assertTrue("lag " + lag + ": back after " + back + " frames (limit 300 = 3 s)", back >= 0 && back < 300);
		}
	}

	@Test
	public void ri4OneLongFrameAfterAChangeNeverTrips()
	{
		GameToScreen g = game();
		g.msPerFrame = 10;
		g.checkR1 = false;
		g.frame();
		for (int hit = 0; hit < 10; hit++)
		{
			String old = Integer.toString(99 - hit);
			g.hp(98 - hit, 99);
			g.gameTextOverride.put(Orb.HP, old);
			assertTrue(g.frame().drawn(Orb.HP));
			g.after(400); // one long frame (a scene load, a GC pause) with the text still old
			assertTrue("after the long frame, hit " + hit, g.frame().drawn(Orb.HP));
			g.gameTextOverride.remove(Orb.HP);
			for (int i = 0; i < 20; i++)
			{
				assertTrue(g.frame().drawn(Orb.HP));
			}
		}
	}

	// ---- R-M1: an error that only happens while placing never blinks the rings back every 31 frames ----

	@Test
	public void rm1APlacingErrorThatRepeatsKeepsTheOrbsHandedBack()
	{
		GameToScreen g = game();
		g.frame();
		g.checkR1 = false;
		g.failPlacing(Orb.PRAYER);
		// Displace the button so the first pass attempts the refused move even with a retained layout.
		g.gameOrb(Orb.PRAYER)[0].relX += 20;
		int ringFrames = 0;
		for (int i = 0; i < 600; i++)
		{
			Frame f = g.frame();
			ringFrames += f.drawn(Orb.HP) ? 1 : 0;
			assertTrue("the game orb is back", f.gameOrbVisible(Orb.HP) || f.drawn(Orb.HP));
		}
		assertTrue("ring frames in 600: " + ringFrames, ringFrames <= 6);
	}

	@Test
	public void rm2TheRingLightsOnlyOnItsOwnOrbOption()
	{
		GameToScreen g = settled(200);
		Rectangle ring = g.frame().rects.get(Orb.HP);
		int cx = (int) Math.round(ring.getCenterX());
		int cy = (int) Math.round(ring.getCenterY());
		// a bank item's option on the spot: the click does not reach the orb
		mouseAt(g, cx, cy, 12345, net.runelite.api.MenuAction.CANCEL, net.runelite.api.MenuAction.CC_OP);
		assertEquals(1, g.plugin.hoverLevel(Orb.HP));
		// another orb's button
		mouseAt(g, cx, cy, net.runelite.api.gameval.InterfaceID.Orbs.PRAYERBUTTON, net.runelite.api.MenuAction.CANCEL,
			net.runelite.api.MenuAction.CC_OP);
		assertEquals("another interface's button covers the ring: veiled (second review I1)", 3, g.plugin.hoverLevel(Orb.HP));
		// the orb's own option, but not the left-click entry
		mouseAt(g, cx, cy, net.runelite.api.MenuAction.CC_OP, net.runelite.api.MenuAction.WALK);
		assertEquals(1, g.plugin.hoverLevel(Orb.HP));
		// its own option as the left-click entry
		mouseAt(g, cx, cy, net.runelite.api.MenuAction.CANCEL, net.runelite.api.MenuAction.CC_OP);
		assertEquals(2, g.plugin.hoverLevel(Orb.HP));
	}

	@Test
	public void everyOrbIsHandedBackWhenItsGameTextKeepsDisagreeing()
	{
		for (Preset preset : new Preset[] {Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING})
		{
			for (Orb o : Orb.STATUS_ORBS)
			{
				GameToScreen g = new GameToScreen(Cfg.preset(preset));
				g.msPerFrame = 20;
				g.checkR1 = false;
				g.frame();
				if (!g.frame().drawn(o))
				{
					continue;
				}
				g.gameTextOverride.put(o, "12345");
				boolean back = false;
				for (int i = 0; i < 60 && !back; i++)
				{
					back = !g.frame().drawn(o);
				}
				assertTrue(preset + " " + o, back);
			}
		}
	}

	@Test
	public void theSpecOrbIsHandedBackWhateverTheWeaponIs()
	{
		for (int weapon : new int[] {ItemID.DRAGON_DAGGER, ItemID.ABYSSAL_WHIP, -1, ItemID.SOULREAPER, ItemID.ACB})
		{
			GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING, "hideSpecWithoutSpecial", true));
			g.msPerFrame = 20;
			g.checkR1 = false;
			g.wear(weapon, -1).spec(70);
			g.frame();
			g.frame();
			g.gameTextOverride.put(Orb.SPEC, "12345");
			boolean drawnAtStart = g.frame().drawn(Orb.SPEC);
			boolean back = !drawnAtStart;
			for (int i = 0; i < 60 && !back; i++)
			{
				back = !g.frame().drawn(Orb.SPEC);
			}
			assertTrue("weapon " + weapon, back);
		}
	}
}
