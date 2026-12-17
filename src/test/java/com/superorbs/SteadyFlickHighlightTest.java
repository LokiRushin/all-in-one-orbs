package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.render.OrbState;
import net.runelite.api.GameState;
import net.runelite.api.Prayer;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

public class SteadyFlickHighlightTest
{
	/**
	 * A 1-tick flick is "off, then on again before the tick is over" (OSRS Wiki, Prayer): the prayer is on at every
	 * tick and off only between ticks. Once flicking is established the orb stays lit through the off moments, and
	 * it dims within two ticks after the flicking stops.
	 */
	@Test
	public void onceEstablishedFiftyTicksOfFlickingStayLitAndStoppingDimsWithinTwoTicks()
	{
		for (OrbLook look : OrbLook.values())
		{
			GameToScreen game = game(look);
			try
			{
				switchQuickPrayers(game, true);
				assertFalse(state(game).dimmed);
				switchQuickPrayers(game, false);
				assertTrue("one short pulse must not count", state(game).dimmed);
				switchQuickPrayers(game, true);
				nextTick(game);
				for (int i = 0; i < 50; i++)
				{
					OrbState active = state(game);
					assertFalse(active.dimmed);
					switchQuickPrayers(game, false);
					for (int frame = 0; frame < 4; frame++)
					{
						game.now += 20;
						OrbState off = state(game);
						if (i == 0)
						{
							continue; // the first flick has no earlier start yet
						}
						assertFalse(look + " flick " + i + ", frame " + frame, off.dimmed);
						assertSame("Classic keeps its active sprite", active.classicArt, off.classicArt);
						assertEquals("63", off.text);
						assertEquals("between-tick switches hold drain", active.fraction, off.fraction, 0.0);
						assertFalse("the dot reads off", off.flickLit);
						assertTrue("trainer stays timed", Double.isFinite(off.trainerHand));
						game.written.put("steadyFlickHighlight", false);
						OrbState unsteady = state(game);
						assertTrue(unsteady.dimmed);
						assertTrue("only the on/off appearance changes",
							unsteady.toBuilder().dimmed(false).lit(off.lit).classicArt(off.classicArt).build().sameVisuals(off));
						game.written.remove("steadyFlickHighlight");
					}
					switchQuickPrayers(game, true);
					nextTick(game);
				}
				switchQuickPrayers(game, false);
				assertFalse(state(game).dimmed);
				nextTick(game);
				assertFalse(state(game).dimmed);
				nextTick(game);
				assertTrue(state(game).dimmed);
			}
			finally
			{
				game.shutDown();
			}
		}
	}

	/** Lazy flicking: on across one tick, off across the next. Steady once established. */
	@Test
	public void everyOtherTickCountsEvenWhenBothTransitionsFallBetweenFrames()
	{
		GameToScreen game = game(OrbLook.ROUNDED_SQUARE);
		try
		{
			lazy(game);
			assertTrue(state(game).dimmed);
			nextTick(game);
			for (int i = 0; i < 8; i++)
			{
				lazy(game);
				assertFalse(state(game).dimmed);
				nextTick(game);
				assertFalse(state(game).dimmed);
			}
			nextTick(game);
			assertTrue(state(game).dimmed);
		}
		finally
		{
			game.shutDown();
		}
	}

	/**
	 * Live test 2026-12-08: "on, then off" before the tick leaves the prayer off at every tick (it never drained, so
	 * it never protected): that is no flick and the orb stays dim.
	 */
	@Test
	public void onThenOffBeforeTheTickIsNoFlick()
	{
		GameToScreen game = game(OrbLook.ROUNDED_SQUARE);
		try
		{
			for (int i = 0; i < 10; i++)
			{
				switchQuickPrayers(game, true);
				switchQuickPrayers(game, false);
				assertTrue("flick " + i, state(game).dimmed);
				nextTick(game);
				assertTrue("tick " + i, state(game).dimmed);
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void aSingleLongActivationAndNewSessionsDoNotInheritFlicking()
	{
		GameToScreen game = game(OrbLook.CLASSIC);
		try
		{
			switchQuickPrayers(game, true);
			game.ticks(5);
			switchQuickPrayers(game, false);
			assertTrue(state(game).dimmed);
			for (GameState leaving : new GameState[] {GameState.HOPPING, GameState.LOGIN_SCREEN, GameState.CONNECTION_LOST})
			{
				nextTick(game);
				lazy(game);
				lazy(game);
				assertFalse(state(game).dimmed);
				game.gameState(leaving).gameState(GameState.LOGGED_IN);
				assertTrue(state(game).dimmed);
				lazy(game);
				assertTrue("the prior session does not qualify the first flick", state(game).dimmed);
				game.ticks(3);
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	/** On across a tick, then off. */
	private static void lazy(GameToScreen game)
	{
		switchQuickPrayers(game, true);
		nextTick(game);
		switchQuickPrayers(game, false);
	}

	private static GameToScreen game(OrbLook look)
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "look", look, "dimWhenOff", true,
			"flickLine", true, "flickDot", true, "flickTrainer", true, "drainLine", true)).prayer(63, 99);
		game.keep = false;
		game.writesStick = true;
		return game;
	}

	private static void nextTick(GameToScreen game)
	{
		game.now += 600;
		game.tick();
	}

	private static OrbState state(GameToScreen game)
	{
		game.frame();
		return game.lastState(Orb.PRAYER);
	}

	private static void switchQuickPrayers(GameToScreen game, boolean on)
	{
		game.quickPrayers(on).pray(on ? new Prayer[] {Prayer.PROTECT_FROM_MELEE} : new Prayer[0]);
		VarbitChanged changed = new VarbitChanged();
		changed.setVarbitId(VarbitID.QUICKPRAYER_ACTIVE);
		changed.setValue(on ? 1 : 0);
		game.plugin.onVarbitChanged(changed);
	}
}
