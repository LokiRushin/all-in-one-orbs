package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doThrow;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.Fake;
import java.awt.Rectangle;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.client.events.ProfileChanged;
import org.junit.After;
import org.junit.Test;

/**
 * Reliability round A, item 1 (C1 fail-safe, spec R2 / R8): whatever fails in our code, the game's own orb comes back
 * (visible, at home, clickable as the game had it) within one frame, one orb's failure never blanks the others.
 */
public class ReliabilityRoundATest
{
	@After
	public void clearSwitch()
	{
		System.clearProperty(Failsafe.PROPERTY);
	}

	private static GameToScreen game(Object... kv)
	{
		return new GameToScreen(Cfg.preset(Preset.MINIMAL, kv));
	}

	private static void assertOurs(GameToScreen g, Frame f, Orb o)
	{
		assertTrue(o + " drawn by us", f.drawn(o));
		assertFalse(o + ": the game's orb is under our ring (invisible)", g.gameOrb(o)[0].opacity == 0);
		Fake button = g.gameOrb(o)[1];
		Rectangle ring = f.rects.get(o);
		assertEquals(o + " click target on the ring (x)", ring.getCenterX(), button.canvasX() + button.width / 2, 1.0);
		assertEquals(o + " click target on the ring (y)", ring.getCenterY(), button.canvasY() + button.height / 2, 1.0);
	}

	private static void assertGiven(GameToScreen g, Orb o)
	{
		Fake box = g.gameOrb(o)[0];
		assertEquals(o + " visible", 0, box.opacity);
		// the harness builds the boxes at canvas 900, 40 + 40 * row; a grown container may pin them there
		assertEquals(o + " at home x", 900, box.canvasX());
		assertEquals(o + " at home y", 40 + 40 * o.ordinal(), box.canvasY());
		assertFalse(o + " click-through as the game had it", box.noClickThrough);
	}

	@Test
	public void healthyStartHidesTheGameOrbsUnderOurRings()
	{
		GameToScreen g = game();
		Frame f = g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertOurs(g, f, o);
		}
	}

	@Test
	public void p1aGroupOrbThrowsInItsStateOthersKeepDrawing()
	{
		GameToScreen g = game();
		g.frame();
		g.failState(Orb.SPEC);
		g.frame();
		Frame f = g.frame();
		assertFalse(f.drawn(Orb.SPEC));
		assertGiven(g, Orb.SPEC);
		for (Orb o : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN})
		{
			assertOurs(g, f, o);
		}
		// the first failing frame is the only one in which the game's orb may still be under the missing ring
		g.assertGameOrbsVisibleWhenOursDidNot(f);
	}

	@Test
	public void p1aFirstOrbInTheOrderFailingStillLeavesTheOtherThree()
	{
		GameToScreen g = game();
		g.frame();
		g.failState(Orb.HP);
		g.frame();
		Frame f = g.frame();
		assertGiven(g, Orb.HP);
		for (Orb o : new Orb[] {Orb.PRAYER, Orb.RUN, Orb.SPEC})
		{
			assertOurs(g, f, o);
		}
	}

	/**
	 * Fable review N1: the same with overlays positioned from the first frame, as RuneLite does. The group sits against
	 * the canvas edge here, so the hitpoints orb's home lies under the run ring's slot; the default spot now makes room.
	 */
	@Test
	public void p1aFailingOrbLeavesTheOtherThreeWithOverlaysPositioned()
	{
		for (Orb failing : Orb.STATUS_ORBS)
		{
			GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
			g.frame();
			g.failState(failing);
			Frame f = null;
			for (int i = 0; i < 4; i++)
			{
				// the group makes room once RuneLite draws it at its new spot: a neighbour may be the game's orb for
				// the first two frames, never with neither shown
				f = g.frame();
				g.assertGameOrbsVisibleWhenOursDidNot(f);
			}
			assertGiven(g, failing);
			for (Orb o : Orb.STATUS_ORBS)
			{
				if (o != failing)
				{
					assertOurs(g, f, o);
				}
			}
			g.assertGameOrbsVisibleWhenOursDidNot(f);
		}
	}

	/**
	 * Fable review N1: once a fault is over the room is given back. The faulted orb is ours again and, after its clean
	 * frames, the group returns to the spot it had before the fault (no hold is left behind).
	 */
	@Test
	public void aFaultThatEndsGivesTheRoomBack()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		Frame f = null;
		for (int i = 0; i < 5; i++)
		{
			f = g.frame();
		}
		Rectangle runBefore = f.rects.get(Orb.RUN);
		g.failState(Orb.HP);
		for (int i = 0; i < 10; i++)
		{
			f = g.frame();
			g.assertGameOrbsVisibleWhenOursDidNot(f);
		}
		g.healState(Orb.HP);
		for (int i = 0; i < 120; i++)
		{
			f = g.frame();
			g.assertGameOrbsVisibleWhenOursDidNot(f);
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertOurs(g, f, o);
		}
		assertEquals("run ring back at its spot", runBefore, f.rects.get(Orb.RUN));
	}

	/**
	 * Fable review N1: a fault that comes and goes every other frame. Once the group has made room for the hitpoints
	 * orb's home it stays there (the room is kept while the fault is recent), so the other three are never refused and
	 * do not move with every flip.
	 */
	@Test
	public void anOnOffFaultDoesNotMoveTheOthersBackAndForth()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		g.frame();
		Rectangle runAt = null;
		for (int i = 0; i < 40; i++)
		{
			if (i % 2 == 0)
			{
				g.failState(Orb.HP);
			}
			else
			{
				g.healState(Orb.HP);
			}
			Frame f = g.frame();
			g.assertGameOrbsVisibleWhenOursDidNot(f);
			if (i < 4)
			{
				continue;
			}
			for (Orb o : new Orb[] {Orb.PRAYER, Orb.RUN, Orb.SPEC})
			{
				assertOurs(g, f, o);
			}
			if (runAt == null)
			{
				runAt = f.rects.get(Orb.RUN);
			}
			assertEquals("run ring stays put (frame " + i + ")", runAt, f.rects.get(Orb.RUN));
		}
	}

	/**
	 * Fable review N1: an orb whose number is not the game's is left to the game (shown at home); in the positioned
	 * group the hitpoints orb's home lies under the run ring's slot, and the other three must stay ours.
	 */
	@Test
	public void aDistrustedOrbLeavesTheOtherThreeWithOverlaysPositioned()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		g.msPerFrame = 20;
		g.frame();
		g.checkR1 = false;
		g.gameTextOverride.put(Orb.HP, "12345");
		Frame f = null;
		for (int i = 0; i < 40; i++)
		{
			f = g.frame();
			g.assertGameOrbsVisibleWhenOursDidNot(f);
		}
		assertGiven(g, Orb.HP);
		for (Orb o : new Orb[] {Orb.PRAYER, Orb.RUN, Orb.SPEC})
		{
			assertOurs(g, f, o);
		}
	}

	@Test
	public void p1bSingleOverlayThrows()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false));
		for (int i = 0; i < SuperOrbsPlugin.RETRY_AFTER_FRAMES + 10; i++)
		{
			g.frame(); // the singles start stacked in the corner until they are placed: nothing is hidden meanwhile
		}
		g.failState(Orb.HP);
		g.frame();
		Frame f = g.frame();
		assertGiven(g, Orb.HP);
		for (Orb o : new Orb[] {Orb.PRAYER, Orb.RUN, Orb.SPEC})
		{
			assertOurs(g, f, o);
		}
	}

	@Test
	public void aPainterThatThrowsGivesThatOrbBack()
	{
		GameToScreen g = game();
		g.frame();
		System.setProperty(Failsafe.PROPERTY, "paint");
		g.frame();
		Frame f = g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertFalse(f.drawn(o));
			assertGiven(g, o);
		}
	}

	@Test
	public void p1dRenderNeverCalledGivesAllFourBackWithinOneFrame()
	{
		GameToScreen g = game();
		g.frame();
		g.frameWithoutRender();
		g.frameWithoutRender();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " visible", g.visibleAfterNoRender(o));
			assertGiven(g, o);
		}
	}

	@Test
	public void p1eAWidgetCallThrowingInApplyHandsEverythingBack()
	{
		GameToScreen g = game();
		g.frame();
		System.setProperty(Failsafe.PROPERTY, "apply");
		g.frame();
		g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertGiven(g, o);
		}
	}

	@Test
	public void ourWorkComesBackAfterTheErrorStops()
	{
		GameToScreen g = game();
		g.frame();
		System.setProperty(Failsafe.PROPERTY, "apply");
		g.frame();
		System.clearProperty(Failsafe.PROPERTY);
		for (int i = 0; i < 5; i++)
		{
			g.frame();
			assertGiven(g, Orb.HP);
		}
		Frame f = null;
		for (int i = 0; i < SuperOrbsPlugin.HOLD_OFF_FRAMES + 3; i++)
		{
			f = g.frame();
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertOurs(g, f, o);
		}
	}

	@Test
	public void aFailingBoxStillLetsTheOtherThreeBeRestoredOnShutdown()
	{
		GameToScreen g = game();
		g.frame();
		doThrow(new IllegalStateException("stale widget")).when(g.gameOrb(Orb.PRAYER)[0].w).setNoClickThrough(anyBoolean());
		g.shutDown();
		for (Orb o : new Orb[] {Orb.HP, Orb.RUN, Orb.SPEC})
		{
			assertGiven(g, o);
		}
		assertEquals("the failing box at least shows again", 0, g.gameOrb(Orb.PRAYER)[0].opacity);
	}

	@Test
	public void aRestoreThatFailsHalfWayStillEndsWithAllOrbsVisible()
	{
		GameToScreen g = game();
		g.frame();
		System.setProperty(Failsafe.PROPERTY, "restore");
		g.shutDown();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertEquals(o + " visible", 0, g.gameOrb(o)[0].opacity);
		}
	}

	@Test
	public void p1fProfileSwitchRebuildsTheOverlays()
	{
		// profile A: grouped, profile B: single rings; the switch posts ProfileChanged only (no per-key ConfigChanged)
		java.util.concurrent.atomic.AtomicBoolean grouped = new java.util.concurrent.atomic.AtomicBoolean(true);
		SuperOrbsConfig base = Cfg.preset(Preset.MINIMAL);
		SuperOrbsConfig live = (SuperOrbsConfig) java.lang.reflect.Proxy.newProxyInstance(
			SuperOrbsConfig.class.getClassLoader(), new Class<?>[] {SuperOrbsConfig.class}, (p, m, a) ->
			{
				if (m.getName().equals("groupOrbs"))
				{
					return grouped.get();
				}
				try
				{
					return m.invoke(base, a);
				}
				catch (java.lang.reflect.InvocationTargetException e)
				{
					throw e.getCause();
				}
			});
		GameToScreen g = GameToScreen.positioned(live);
		g.frame();
		assertEquals(1, g.overlays().stream().filter(o -> o instanceof com.superorbs.overlay.OrbGroupOverlay).count());
		grouped.set(false);
		g.plugin.onProfileChanged(new ProfileChanged());
		g.runQueued();
		g.frame();
		Frame f = g.frame();
		assertEquals(0, g.overlays().stream().filter(o -> o instanceof com.superorbs.overlay.OrbGroupOverlay).count());
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertOurs(g, f, o);
		}
	}

	@Test
	public void scriptPostsBetweenGoodFramesKeepTheGameOrbsHiddenUnderTheRings()
	{
		GameToScreen g = game();
		g.frame();
		for (int id : new int[] {446, 447, 2069})
		{
			g.plugin.onScriptPostFired(new ScriptPostFired(id));
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertEquals(id + " " + o, 255, g.gameOrb(o)[0].opacity);
			}
		}
		g.plugin.onScriptPreFired(new ScriptPreFired(907));
		g.plugin.onScriptPostFired(new ScriptPostFired(907));
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertEquals(o + " after a layout script", 255, g.gameOrb(o)[0].opacity);
		}
	}

	@Test
	public void theDeveloperSwitchForcesEachPath()
	{
		for (String place : new String[] {"state", "paint", "refresh", "apply", "restore", "tick"})
		{
			System.setProperty(Failsafe.PROPERTY, place);
			boolean threw = false;
			try
			{
				Failsafe.force(place);
			}
			catch (IllegalStateException e)
			{
				threw = true;
			}
			assertTrue(place, threw);
		}
		System.setProperty(Failsafe.PROPERTY, "state");
		Failsafe.force("paint");
	}

	// ---- item 2 (C2): one failing source cannot freeze the others; never an old number as current ----

	@Test
	public void p2TheSafetyReadFailingNeverLeavesTheOldHitpointsOnScreen()
	{
		GameToScreen g = game();
		g.hp(42, 99).frame();
		assertEquals("42", g.lastState(Orb.HP).text);
		g.hp(7, 99);
		System.setProperty(Failsafe.PROPERTY, "refresh");
		g.checkR1 = false;
		for (int i = 0; i < 5; i++)
		{
			Frame f = g.frame();
			assertFalse("frame " + i + ": the old reading is not drawn as current", f.drawn(Orb.HP));
			assertTrue(g.gameOrb(Orb.HP)[0].opacity == 0 || i == 0);
		}
		assertGiven(g, Orb.HP);
		assertGiven(g, Orb.PRAYER);
		System.clearProperty(Failsafe.PROPERTY);
		g.checkR1 = true;
		Frame back = g.frame();
		assertEquals("7", g.lastState(Orb.HP).text);
		assertTrue(back.drawn(Orb.HP));
	}

	@Test
	public void everyCosmeticSourceFailingKeepsTheNumbersExact()
	{
		int[] varbits = {net.runelite.api.gameval.VarbitID.STAMINA_ACTIVE,
			net.runelite.api.gameval.VarbitID.PRAYER_REGENERATION_POTION_TIMER,
			net.runelite.api.gameval.VarbitID.RONDACHE_CHARGES};
		for (int id : varbits)
		{
			GameToScreen g = game();
			org.mockito.Mockito.when(g.client.getVarbitValue(id)).thenThrow(new IndexOutOfBoundsException("gone"));
			g.hp(7, 99).prayer(13, 99).energy(4550, true).spec(35).frame();
			Frame f = g.frame();
			assertEquals("varbit " + id, "7", g.lastState(Orb.HP).text);
			assertEquals("45", g.lastState(Orb.RUN).text);
			assertEquals("35", g.lastState(Orb.SPEC).text);
			assertTrue(f.drawn(Orb.HP));
		}
		int[] varps = {net.runelite.api.gameval.VarPlayerID.SA_ATTACK, net.runelite.api.gameval.VarPlayerID.OPTION_RUN,
			net.runelite.api.gameval.VarPlayerID.POISON, net.runelite.api.gameval.VarPlayerID.SOULREAPER_STACKS};
		for (int id : varps)
		{
			GameToScreen g = game();
			org.mockito.Mockito.when(g.client.getVarpValue(id)).thenThrow(new IllegalStateException("gone"));
			g.hp(7, 99).energy(4550, true).spec(35);
			g.frame();
			assertEquals("varp " + id, "7", g.lastState(Orb.HP).text);
			assertEquals("45", g.lastState(Orb.RUN).text);
		}
		GameToScreen g = game();
		org.mockito.Mockito.when(g.client.isPrayerActive(org.mockito.ArgumentMatchers.any()))
			.thenThrow(new IllegalStateException("gone"));
		g.hp(7, 99).frame();
		assertEquals("7", g.lastState(Orb.HP).text);
	}

	@Test
	public void aReadingFromAnotherFrameIsNeverDrawnAsCurrent()
	{
		java.util.concurrent.atomic.AtomicLong frame = new java.util.concurrent.atomic.AtomicLong(5);
		com.superorbs.data.Vitals v = com.superorbs.data.Vitals.builder().frame(5).hp(7, 99).build();
		com.superorbs.data.StateBuilder sb = new com.superorbs.data.StateBuilder(Cfg.preset(Preset.MINIMAL), () -> v)
			.frames(frame::get);
		assertTrue(sb.state(Orb.HP, 0).isPresent());
		frame.set(6);
		assertFalse(sb.state(Orb.HP, 0).isPresent());
	}

	@Test
	public void theWatchdogHandsAnOrbBackWhenOursDisagreesWithTheGamesOwnText()
	{
		GameToScreen g = game();
		g.msPerFrame = 20;
		g.frame();
		g.gameTextOverride.put(Orb.HP, "50");
		g.checkR1 = false;
		Frame f = null;
		for (int i = 0; i < 25; i++)
		{
			f = g.frame();
		}
		assertFalse(f.drawn(Orb.HP));
		assertGiven(g, Orb.HP);
		assertOurs(g, f, Orb.PRAYER);
		// agreement again for a while: ours comes back
		g.gameTextOverride.clear();
		for (int i = 0; i < 10; i++)
		{
			f = g.frame();
		}
		assertFalse("a few agreeing frames are not enough to trust it again", f.drawn(Orb.HP));
		for (int i = 0; i < 100; i++)
		{
			f = g.frame();
		}
		assertTrue(f.drawn(Orb.HP));
	}

	@Test
	public void aShortDisagreementOrAnUnreadableTextDoesNotTheWatchdog()
	{
		GameToScreen g = game();
		g.msPerFrame = 20;
		g.gameTextOverride.put(Orb.HP, "50");
		g.checkR1 = false;
		g.frame();
		g.frame();
		g.gameTextOverride.clear();
		Frame f = g.frame();
		assertTrue("two frames of lag are not a failure", f.drawn(Orb.HP));
		g.gameTextOverride.put(Orb.PRAYER, "Pray");
		for (int i = 0; i < 40; i++)
		{
			f = g.frame();
		}
		assertTrue("a text that is not plain digits proves nothing", f.drawn(Orb.PRAYER));
		assertOurs(g, f, Orb.PRAYER);
	}

	// ---- item 4 (I7): the widgets are what we think they are, else the game's orb is left alone ----

	@Test
	public void aBoxOfTheWrongSizeIsLeftAlone()
	{
		GameToScreen g = game();
		Frame f = null;
		for (int i = 0; i < 3; i++)
		{
			// the game lays the box out at its new size every time (our restore of an old size must not mask it)
			g.gameOrb(Orb.RUN)[0].width = 200;
			f = g.frame();
		}
		assertFalse(f.drawn(Orb.RUN));
		assertGiven(g, Orb.RUN);
		assertOurs(g, f, Orb.HP);
	}

	@Test
	public void aButtonThatIsNoLongerInsideItsBoxIsLeftAlone()
	{
		GameToScreen g = game();
		org.mockito.Mockito.when(g.gameOrb(Orb.SPEC)[1].w.getParent()).thenReturn(g.gameOrb(Orb.HP)[0].w);
		g.frame();
		Frame f = g.frame();
		assertFalse(f.drawn(Orb.SPEC));
		assertGiven(g, Orb.SPEC);
	}

	@Test
	public void aNumberTextThatIsNotPartOfTheOrbIsLeftAlone()
	{
		GameToScreen g = game();
		org.mockito.Mockito.when(g.gameOrb(Orb.PRAYER)[2].w.getParent()).thenReturn(null);
		g.frame();
		Frame f = g.frame();
		assertFalse(f.drawn(Orb.PRAYER));
		assertGiven(g, Orb.PRAYER);
	}

	// ---- item 5 (I2): declared conflicts, and a runtime check ----

	@net.runelite.client.plugins.PluginDescriptor(name = "Compact Orbs")
	private static class FakeCompactOrbs extends net.runelite.client.plugins.Plugin
	{
	}

	@Test
	public void runtimeChecksTheOrbPluginsThatMoveTheSameWidgets()
	{
		net.runelite.client.plugins.PluginDescriptor d = SuperOrbsPlugin.class
			.getAnnotation(net.runelite.client.plugins.PluginDescriptor.class);
		java.util.List<String> conflicts = java.util.Arrays.asList(SuperOrbsPlugin.CONFLICTS);
		for (String name : new String[] {"Compact Orbs", "Interface Layout", "Orb Hider", "Movable Orbs", "Orb Only",
			"Orb Mover", "Click Minimap Orbs"})
		{
			assertTrue(name, conflicts.contains(name));
		}
		assertFalse("not itself", conflicts.contains(d.name()));
	}

	@Test
	public void anEnabledConflictingPluginMakesUsLeaveTheGameOrbsAlone()
	{
		GameToScreen g = game();
		g.frame();
		net.runelite.client.plugins.PluginManager pm = org.mockito.Mockito.mock(net.runelite.client.plugins.PluginManager.class);
		FakeCompactOrbs other = new FakeCompactOrbs();
		org.mockito.Mockito.when(pm.getPlugins()).thenReturn(java.util.Collections.singletonList(other));
		org.mockito.Mockito.when(pm.isPluginEnabled(other)).thenReturn(true);
		g.setPlugin("pluginManager", pm);
		Frame f = null;
		for (int i = 0; i < SuperOrbsPlugin.CONFLICT_CHECK_FRAMES + 3; i++)
		{
			f = g.frame();
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertFalse(f.drawn(o));
			assertGiven(g, o);
		}
		// it is switched off again: ours come back
		org.mockito.Mockito.when(pm.isPluginEnabled(other)).thenReturn(false);
		for (int i = 0; i < SuperOrbsPlugin.CONFLICT_CHECK_FRAMES + SuperOrbsPlugin.RETRY_AFTER_FRAMES; i++)
		{
			f = g.frame();
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertOurs(g, f, o);
		}
	}

	// ---- final review I3: Orb Mover and Click Minimap Orbs move / hide the same orb widgets ----

	@net.runelite.client.plugins.PluginDescriptor(name = "Orb Mover")
	private static class FakeOrbMover extends net.runelite.client.plugins.Plugin
	{
	}

	@net.runelite.client.plugins.PluginDescriptor(name = "Click Minimap Orbs")
	private static class FakeClickMinimapOrbs extends net.runelite.client.plugins.Plugin
	{
	}

	private void stepsAsideFor(net.runelite.client.plugins.Plugin other)
	{
		GameToScreen g = game();
		Frame f = g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertOurs(g, f, o);
		}
		net.runelite.client.plugins.PluginManager pm = org.mockito.Mockito.mock(net.runelite.client.plugins.PluginManager.class);
		org.mockito.Mockito.when(pm.getPlugins()).thenReturn(java.util.Collections.singletonList(other));
		org.mockito.Mockito.when(pm.isPluginEnabled(other)).thenReturn(true);
		g.setPlugin("pluginManager", pm);
		for (int i = 0; i < SuperOrbsPlugin.CONFLICT_CHECK_FRAMES + 3; i++)
		{
			f = g.frame();
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertFalse(other.getName() + ": " + o + " not drawn", f.drawn(o));
			assertGiven(g, o);
		}
	}

	@Test
	public void anEnabledOrbMoverMakesUsLeaveTheGameOrbsAlone()
	{
		stepsAsideFor(new FakeOrbMover());
	}

	@Test
	public void anEnabledClickMinimapOrbsMakesUsLeaveTheGameOrbsAlone()
	{
		stepsAsideFor(new FakeClickMinimapOrbs());
	}
}
