package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import java.awt.Rectangle;
import java.util.*;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID.Orbs;
import org.junit.Test;

/** An orb with no free spot near its own gets one anywhere on the screen; a layout that has every orb never changes. */
public class WholeScreenSpotTest extends LiveGame
{
	@Override
	void widgets()
	{
		super.widgets();
		add(Orbs.XP_DROPS, universe, "", 0, 7, 26, 26).actions = new String[] {"Hide"};
		container.parent.gameLayout();
	}

	private static WholeScreenSpotTest game(int width, int height, boolean group, boolean wholeScreen, String... settings) throws Exception
	{
		var g = new WholeScreenSpotTest();
		g.store.put("superorbs.groupOrbs", "" + group);
		for (int i = 0; i < settings.length; i += 2)
			g.store.put("superorbs." + settings[i], settings[i + 1]);
		g.start();
		g.cw = width;
		g.ch = height;
		g.gameLayout();
		for (int i = 0; i < 200; i++)
		{
			if (!wholeScreen)
				g.set("missingFor", -10); // only the search near its own spot
			g.frame();
		}
		return g;
	}

	private Map<Orb, Rectangle> faces() throws Exception
	{
		return (Map<Orb, Rectangle>) field("appliedRings");
	}

	private boolean complete() throws Exception
	{
		var faces = faces();
		return Orb.STATUS_ORBS.stream().allMatch(o -> faces.containsKey(o) || "false".equals(store.get("superorbs.orbEnabled_" + o)));
	}

	@Test
	public void aCompleteLayoutStaysAndAnIncompleteOneIsCompleted() throws Exception
	{
		// the hitpoints bar found no place
		String[] bars = {"look", "BARS", "scalePercent", "112", "orbEnabled_PRAYER", "false"};
		assertTrue("missing before", !game(W, H, true, false, bars).complete());
		assertTrue("there now", game(W, H, true, true, bars).complete());
		for (int seed = 0; seed < 8; seed++)
		{
			var r = new Random(seed);
			String[] s = {"look", seed % 2 == 0 ? "RINGS" : "BARS", "scalePercent", "" + (80 + r.nextInt(80)), "gap", "" + r.nextInt(30), "barLength_HP", "" + (60 + r.nextInt(100))};
			int w = 765 + r.nextInt(500);
			int h = 503 + r.nextInt(400);
			var near = game(w, h, seed < 4, false, s);
			var whole = game(w, h, seed < 4, true, s);
			assertTrue("seed " + seed + whole.faces(), whole.complete());
			if (near.complete())
				assertEquals("seed " + seed, near.faces().toString(), whole.faces().toString());
		}
	}

	/** A bar's new size moves it at once, not at the next region load. */
	@Test
	public void aRegionLoadNeverMovesABar() throws Exception
	{
		var g = game(W, H, false, true, "look", "BARS", "scalePercent", "112", "orbEnabled_SPEC", "false");
		g.put("superorbs", "barWidth_HP", "11");
		g.frames();
		var before = g.faces().toString();
		g.state(GameState.LOADING);
		g.state(GameState.LOGGED_IN);
		g.frames();
		assertEquals(before, g.faces().toString());
	}
}
