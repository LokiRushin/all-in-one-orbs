package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.Fake;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.TreeMap;
import net.runelite.api.Prayer;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.Widget;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * Fable review S5 / O1-O4: what one steady BeforeRender costs (Everything preset, four status orbs, nothing changing),
 * counted on the harness's fake widget tree. The bounds pin the counts after the review's optimizations, so a change
 * that brings the repeated reads back fails here. The writes the game sees (forced positions, revalidates) are pinned
 * at zero once the layout has settled.
 */
public class FrameCostTest
{
	static final class Cost
	{
		final Map<String, Integer> widget = new TreeMap<>();
		final Map<String, Integer> client = new TreeMap<>();
		final Map<String, Integer> config = new TreeMap<>();

		int widget(String m)
		{
			return widget.getOrDefault(m, 0);
		}

		int widgetTotal()
		{
			return widget.values().stream().mapToInt(Integer::intValue).sum();
		}

		int configTotal()
		{
			return config.values().stream().mapToInt(Integer::intValue).sum();
		}

		@Override
		public String toString()
		{
			return "widget " + widgetTotal() + " " + widget + " client " + client + " config " + configTotal();
		}
	}

	static Cost steadyFrame(Object... kv)
	{
		Map<String, Integer> cfg = new TreeMap<>();
		SuperOrbsConfig base = Cfg.preset(Preset.EVERYTHING, kv);
		SuperOrbsConfig counting = (SuperOrbsConfig) Proxy.newProxyInstance(SuperOrbsConfig.class.getClassLoader(),
			new Class<?>[] {SuperOrbsConfig.class}, (proxy, m, a) ->
			{
				cfg.merge(m.getName(), 1, Integer::sum);
				try
				{
					return m.invoke(base, a);
				}
				catch (java.lang.reflect.InvocationTargetException e)
				{
					throw e.getCause();
				}
			});
		GameToScreen g = GameToScreen.positioned(counting);
		try
		{
			// the game's varbit definitions: every prayer switch is a bit of one varp (review 2, item 8)
			net.runelite.api.VarbitComposition bit = Mockito.mock(net.runelite.api.VarbitComposition.class);
			when(bit.getIndex()).thenReturn(net.runelite.api.gameval.VarPlayerID.PRAYER0);
			when(g.client.getVarbit(anyInt())).thenReturn(bit);
			g.varps.put(net.runelite.api.gameval.VarPlayerID.PRAYER0, 1 << 26);
			g.hp(55, 99).prayer(40, 99).pray(Prayer.PIETY).energy(6000, true).wear(ItemID.DRAGON_DAGGER, -1).spec(60);
			g.at(1_000_000).tick();
			GameToScreen.Frame settled = null;
			for (int i = 0; i < 40; i++)
			{
				settled = g.frame();
			}
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(o + " drawn before counting: " + settled.canvas.keySet() + " " + Failsafe.recentWarnings(), settled.drawn(o));
			}
			Map<Widget, String> widgets = new IdentityHashMap<>();
			for (Orb o : Orb.STATUS_ORBS)
			{
				Fake[] f = g.gameOrb(o);
				for (Fake x : f)
				{
					widgets.put(x.w, o.name());
				}
				widgets.put(f[0].parent.w, "container");
			}
			Map<Integer, Widget> byId = new HashMap<>();
			for (int group : new int[] {160, 895, 161, 164, 548, 378, 162, 595})
			{
				for (int child = 0; child < 120; child++)
				{
					int id = (group << 16) | child;
					Widget w = g.client.getWidget(id);
					if (w != null)
					{
						byId.put(id, w);
					}
				}
			}
			Cost cost = new Cost();
			when(g.client.getWidget(anyInt())).thenAnswer(i ->
			{
				cost.client.merge("getWidget", 1, Integer::sum);
				return byId.get(i.<Integer>getArgument(0));
			});
			when(g.client.isPrayerActive(any(Prayer.class))).thenAnswer(i ->
			{
				cost.client.merge("isPrayerActive", 1, Integer::sum);
				return g.prayers.contains(i.<Prayer>getArgument(0));
			});
			GameToScreen.Frame last = null;
			for (int i = 0; i < 5; i++)
			{
				last = g.frame();
			}
			for (Orb o : Orb.STATUS_ORBS)
			{
				// counted in the steady state: every ring drawn by us
				assertTrue(o + " drawn in the counted set-up: " + last.canvas.keySet(), last.drawn(o));
			}
			for (Widget w : widgets.keySet())
			{
				Mockito.clearInvocations(w);
			}
			cost.client.clear();
			cfg.clear();
			g.gameWritesItsTexts();
			g.plugin.onBeforeRender(new BeforeRender());
			assertEquals(0, g.plugin.frameWrites);
			for (Widget w : widgets.keySet())
			{
				for (org.mockito.invocation.Invocation inv : Mockito.mockingDetails(w).getInvocations())
				{
					cost.widget.merge(inv.getMethod().getName(), 1, Integer::sum);
				}
			}
			cost.config.putAll(cfg);
			return cost;
		}
		finally
		{
			g.shutDown();
		}
	}

	private static void pin(String label, Cost c, int widgets, int getWidget, int prayers, int config)
	{
		System.out.println("FRAMECOST " + label + " " + c);
		// A steady pass used to force and revalidate 26 times each.
		assertEquals(label + " revalidate", 0, c.widget("revalidate"));
		assertEquals(label + " setForcedPosition", 0, c.widget("setForcedPosition"));
		// the see-through walk is cached (O2): no tree walk and no opacity write on a steady frame
		assertTrue(label + " child walks " + c, c.widget("getStaticChildren") + c.widget("getDynamicChildren")
			+ c.widget("getNestedChildren") <= 3);
		assertEquals(label + " opacity writes", 0, c.widget("setOpacity"));
		assertTrue(label + " widget calls " + c, c.widgetTotal() <= widgets);
		assertTrue(label + " getWidget " + c, c.client.getOrDefault("getWidget", 0) <= getWidget);
		assertTrue(label + " isPrayerActive " + c, c.client.getOrDefault("isPrayerActive", 0) <= prayers);
		assertTrue(label + " config reads " + c, c.configTotal() <= config);
	}

	@Test
	public void aSteadyFrameStaysCheap()
	{
		// before the review, this test on a81d3d0: group 1058 widget calls (39 child walks, 12 opacity writes), 289
		// getWidget, 84 isPrayerActive, 180 config reads; separate 1130 / 337 / 84 / 294
		// owner 2026-12-12, XP orb ring (on by default): +8 getWidget (its button looked up in the four orbs layouts)
		// and +3/+4 config reads (its switch); widget calls unchanged
		// review 2, item 8: the prayers are read from their varps, 30 switches only when those change (was 56); with no
		// game part hidden, GameParts reads only the four minimap masks (getWidget 175 / 197 -> 121 / 143)
		// owner 2026-12-13, Detached minimap on by default: +2 getWidget (the minimap container looked up for the
		// layout cache's inputs, both layouts while none is shown, as in this harness); widget calls unchanged
		// owner 2026-12-13, no orb over the game's tooltips: +12 getWidget (the 12 tooltip widgets, once per frame)
		pin("GROUP", steadyFrame(), 760, 135, 0, 170);
		// owner 2026-12-15, Snap when dragging: +1 config read on the single-orb frame (its switch)
		pin("SINGLE", steadyFrame("groupOrbs", false), 820, 157, 0, 172);
	}

	@Test
	public void gameLayoutIsRepairedOnceAndShutdownReleasesTheTree()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		Fake box = g.gameOrb(Orb.PRAYER)[0];
		try
		{
			for (int i = 0; i < 12; i++)
			{
				g.frame();
			}
			assertEquals(0, g.plugin.frameWrites);
			int x = box.relX;
			box.relX += 17;
			g.frame();
			assertTrue(g.plugin.frameWrites > 0);
			assertEquals(x, box.relX);
			g.frame();
			assertEquals(0, g.plugin.frameWrites);
			g.plugin.onScriptPreFired(new net.runelite.api.events.ScriptPreFired(907));
			assertEquals(box.homeRelX, box.relX);
			g.plugin.onScriptPostFired(new net.runelite.api.events.ScriptPostFired(907));
			assertEquals(x, box.relX);
			g.frame();
			assertEquals(0, g.plugin.frameWrites);
		}
		finally
		{
			g.shutDown();
		}
		assertEquals(100, box.parent.width);
		assertEquals(200, box.parent.height);
		for (Orb o : Orb.STATUS_ORBS)
		{
			for (Fake w : g.gameOrb(o))
			{
				assertEquals(w.homeRelX, w.relX);
				assertEquals(w.homeRelY, w.relY);
				assertEquals(0, w.opacity);
			}
			assertEquals(o == Orb.PRAYER ? 49 : 50, g.gameOrb(o)[1].width);
		}
	}

	@Test
	public void onlyTheHoveredBarMoves()
	{
		GameToScreen g = BarsGameToScreenTest.bars("barLength_PRAYER", 200);
		try
		{
			java.awt.Rectangle face = BarsGameToScreenTest.settle(g).canvas.get(Orb.PRAYER);
			Fake box = g.gameOrb(Orb.PRAYER)[0];
			for (int y : new int[] {face.y + 3, face.y + face.height - 4})
			{
				// tester 2026-12-12: the button is the whole bar, so nothing has to follow the pointer: no write at all
				Mockito.clearInvocations(box.w);
				g.mouseAt((int) face.getCenterX(), y, 0);
				g.frame();
				assertEquals(0, g.plugin.frameWrites);
				Mockito.verify(box.w, Mockito.never()).setForcedPosition(anyInt(), anyInt());
				assertTrue(g.gameOrb(Orb.PRAYER)[1].w.getBounds().contains((int) face.getCenterX(), y));
				g.frame();
				assertEquals(0, g.plugin.frameWrites);
			}
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void mapControlsStayStillAndGiveBackTheirArtwork()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "hideMinimap", true));
		MapControlsGameToScreenTest.Controls controls = new MapControlsGameToScreenTest.Controls(g, false);
		try
		{
			GameToScreen.Frame frame = BarsGameToScreenTest.settle(g);
			for (Orb orb : Orb.MAP_CONTROLS)
			{
				assertTrue(orb.name(), frame.drawn(orb));
			}
			assertEquals(0, g.plugin.frameWrites);
		}
		finally
		{
			g.shutDown();
		}
		controls.assertNative();
	}

	// ported from the fixes-only release (hotfix 2026-12-16)
	@Test
	public void hoveringABarLeavesItsButtonInPlace()
	{
		GameToScreen g = BarsGameToScreenTest.bars("barLength_PRAYER", 200);
		try
		{
			java.awt.Rectangle face = BarsGameToScreenTest.settle(g).canvas.get(Orb.PRAYER);
			Fake box = g.gameOrb(Orb.PRAYER)[0];
			for (int y : new int[] {face.y + 3, face.y + face.height - 4})
			{
				// tester 2026-12-12: the button is the whole bar, so nothing has to follow the pointer: no write at all
				Mockito.clearInvocations(box.w);
				g.mouseAt((int) face.getCenterX(), y, 0);
				g.frame();
				assertEquals(0, g.plugin.frameWrites);
				Mockito.verify(box.w, Mockito.never()).setForcedPosition(anyInt(), anyInt());
				assertTrue(g.gameOrb(Orb.PRAYER)[1].w.getBounds().contains((int) face.getCenterX(), y));
				g.frame();
				assertEquals(0, g.plugin.frameWrites);
			}
		}
		finally
		{
			g.shutDown();
		}
	}
}
