package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.Fake;
import java.awt.Rectangle;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

/**
 * Reviews of 4ff7838 / 9a034ad: the game's world map globe beside the group's hitpoints slot (live-like geometry) made
 * the dry run fail. A hold that moved the layout made the rings jump every ~32 frames; the group's default spot now
 * keeps clear of the globe up front, so the layout moves once (when the globe appears) and holds stay out of it.
 */
public class HoldOscillationTest
{
	private static GameToScreen groupWithGlobeBesideHp(Rectangle[] before, Fake[] globe)
	{
		GameToScreen g = LiveModernSpecOffTest.liveWith(true, false, new java.util.HashMap<>());
		GameToScreen.Frame f = g.frame();
		Rectangle hp = f.canvas.get(Orb.HP);
		before[0] = hp;
		globe[0] = g.addWidget(InterfaceID.Orbs.WORLDMAP, (int) hp.getCenterX() + 17, (int) hp.getCenterY() - 5, 10, 10);
		return g;
	}

	@Test
	public void theGlobeMovesTheGroupOnce()
	{
		Rectangle[] before = new Rectangle[1];
		Fake[] globe = new Fake[1];
		GameToScreen g = groupWithGlobeBesideHp(before, globe);
		Map<Orb, Set<Rectangle>> seen = new EnumMap<>(Orb.class);
		boolean held = false;
		Map<Orb, Rectangle> settled = null;
		for (int i = 0; i < 300; i++)
		{
			GameToScreen.Frame f = g.frame();
			LiveModernSpecOffTest.assertClean(g, f, "frame " + i);
			held |= !f.drawn(Orb.HP);
			for (Map.Entry<Orb, Rectangle> e : f.canvas.entrySet())
			{
				seen.computeIfAbsent(e.getKey(), k -> new HashSet<>()).add(e.getValue());
			}
			if (i >= 100)
			{
				for (Orb o : Orb.STATUS_ORBS)
				{
					assertTrue("frame " + i + ": " + o + " ours", f.drawn(o));
				}
				if (settled == null)
				{
					settled = new EnumMap<>(f.canvas);
				}
				assertEquals("frame " + i + ": the rings stay put", settled, new EnumMap<>(f.canvas));
			}
		}
		assertTrue("the globe appearing beside the slot was felt (one frame made room)", held);
		for (Map.Entry<Orb, Set<Rectangle>> e : seen.entrySet())
		{
			assertTrue(e.getKey() + " moved more than once: " + e.getValue(), e.getValue().size() <= 2);
		}
	}

	/** A region load forgets the kept-clear room: the default spot is worked out again (here: back where it was). */
	@Test
	public void aRegionLoadRecomputesTheDefaultSpot()
	{
		Rectangle[] before = new Rectangle[1];
		Fake[] globe = new Fake[1];
		GameToScreen g = groupWithGlobeBesideHp(before, globe);
		GameToScreen.Frame f = null;
		for (int i = 0; i < 120; i++)
		{
			f = g.frame();
		}
		assertTrue("dodged the globe", !before[0].equals(f.canvas.get(Orb.HP)));
		globe[0].hidden = true;
		g.gameState(GameState.LOADING);
		g.gameState(GameState.LOGGED_IN);
		for (int i = 0; i < 60; i++)
		{
			f = g.frame();
			LiveModernSpecOffTest.assertClean(g, f, "after the load, frame " + i);
		}
		assertEquals("back on the default spot", before[0], f.canvas.get(Orb.HP));
	}
	/**
	 * Review of 9a034ad: with the globe still beside the hitpoints slot after a region load, nothing moves and the
	 * hitpoints ring is never handed to the game: the default spot keeps clear of the globe up front.
	 */
	@Test
	public void theGlobeStillThereAfterALoadMovesNothing()
	{
		Rectangle[] before = new Rectangle[1];
		Fake[] globe = new Fake[1];
		GameToScreen g = groupWithGlobeBesideHp(before, globe);
		GameToScreen.Frame f = null;
		for (int i = 0; i < 60; i++)
		{
			f = g.frame();
		}
		Map<Orb, Rectangle> settled = new EnumMap<>(f.canvas);
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " ours before the load", f.drawn(o));
		}
		for (int load = 0; load < 3; load++)
		{
			g.gameState(GameState.LOADING);
			g.gameState(GameState.LOGGED_IN);
			for (int i = 0; i < 60; i++)
			{
				f = g.frame();
				LiveModernSpecOffTest.assertClean(g, f, "load " + load + ", frame " + i);
				if (!f.canvas.isEmpty())
				{
					assertTrue("load " + load + ", frame " + i + ": HP handed to the game " + f.canvas.keySet(), f.drawn(Orb.HP));
					for (Map.Entry<Orb, Rectangle> e : f.canvas.entrySet())
					{
						assertEquals("load " + load + ", frame " + i + ": " + e.getKey() + " moved", settled.get(e.getKey()),
							e.getValue());
					}
				}
			}
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(o + " ours after load " + load, f.drawn(o));
			}
		}
	}
}
