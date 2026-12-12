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
 * exactly: the optimizations must not change them.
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
		// the writes the game sees are the same as before the optimizations
		assertEquals(label + " revalidate", 26, c.widget("revalidate"));
		assertEquals(label + " setForcedPosition", 26, c.widget("setForcedPosition"));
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
		pin("GROUP", steadyFrame(), 962, 121, 0, 170);
		pin("SINGLE", steadyFrame("groupOrbs", false), 1022, 143, 0, 171);
	}
}
