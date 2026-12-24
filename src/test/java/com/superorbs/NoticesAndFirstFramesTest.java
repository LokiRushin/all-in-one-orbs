package com.superorbs;

import static org.junit.Assert.assertEquals;

import com.superorbs.data.Cfg;
import com.superorbs.model.*;
import com.superorbs.overlay.OrbBounds;
import java.awt.*;
import java.util.*;
import net.runelite.api.GameState;
import net.runelite.client.events.ConfigChanged;
import org.junit.Test;

/** Low prayer notices after a change of character, bars while a size changes, and the very first frames. */
public class NoticesAndFirstFramesTest
{
	/** The notice belongs to one character's prayer; the next one logging in low is told too. */
	@Test
	public void anotherCharacterWithLowPrayerIsToldToo()
	{
		var g = new GameToScreen(Cfg.with("lowPrayerNotify", true));
		g.prayer(40, 99);
		play(g, 4);
		g.prayer(5, 99);
		play(g, 4);
		assertEquals("[Your prayer points are low (5).]", g.notifications.toString());
		g.gameState(GameState.LOGIN_SCREEN);
		for (int i = 0; i < 4; i++)
			g.frame();
		g.prayer(6, 70);
		g.gameState(GameState.LOGGING_IN);
		g.gameState(GameState.LOGGED_IN);
		play(g, 8);
		assertEquals("[Your prayer points are low (5)., Your prayer points are low (6).]", g.notifications.toString());
	}

	private static void play(GameToScreen g, int ticks)
	{
		for (int i = 0; i < ticks; i++)
		{
			g.tick();
			g.frame();
		}
	}

	/** Separate bars stay on the screen in every frame while "UI scale" or a map button's size changes. */
	@Test
	public void separateBarsDoNotBlinkWhenASizeChanges()
	{
		var blinks = new StringBuilder();
		for (String key : new String[] {"scalePercent", "size_WORLD_MAP"})
		{
			var g = GameToScreen.positioned(Cfg.with("look", OrbLook.BARS, "groupOrbs", false));
			g.productionOrder = true;
			g.writesStick = true;
			g.checkR1 = false;
			g.wear(net.runelite.api.gameval.ItemID.DRAGON_DAGGER, -1);
			new MapControlsGameToScreenTest.Controls(g, false);
			GameToScreen.Frame f = null;
			for (int i = 0; i < 60; i++)
				f = g.frame();
			var all = EnumSet.copyOf(f.canvas.keySet());
			for (int value : new int[] {105, 110, 115})
			{
				g.written.put(key, value);
				var e = new ConfigChanged();
				e.setGroup("superorbs");
				e.setKey(key);
				e.setNewValue("" + value);
				g.plugin.onConfigChanged(e);
				for (int i = 0; i < 40; i++)
				{
					var gone = EnumSet.copyOf(all);
					gone.removeAll(g.frame().canvas.keySet());
					if (!gone.isEmpty())
						blinks.append(key).append("=").append(value).append(" frame ").append(i).append(" without ").append(gone).append("; ");
				}
			}
			g.shutDown();
		}
		assertEquals("", blinks.toString());
	}

	/** Never dragged orbs are not drawn in the window's top-left corner first (start, login, group switched on). */
	@Test
	public void theFirstFramesDoNotShowTheRowInTheCorner() throws Exception
	{
		var corner = new StringBuilder();
		boolean[] group = {true};
		var g = new LiveGame()
		{
			@Override
			SuperOrbsConfig config()
			{
				var one = Cfg.with();
				var other = Cfg.with("groupOrbs", false);
				return (SuperOrbsConfig) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {SuperOrbsConfig.class},
					(p, m, a) -> m.invoke(group[0] ? one : other, a));
			}
		};
		g.start();
		watch(g, "start", corner);
		for (boolean to : new boolean[] {false, true})
		{
			group[0] = to;
			g.put("superorbs", "groupOrbs", "" + to);
			watch(g, "group " + to, corner);
		}
		g.p.onGameStateChanged(state(GameState.LOGIN_SCREEN));
		g.p.onGameStateChanged(state(GameState.LOGGED_IN));
		watch(g, "login", corner);
		assertEquals("", corner.toString());
	}

	private static net.runelite.api.events.GameStateChanged state(GameState s)
	{
		var e = new net.runelite.api.events.GameStateChanged();
		e.setGameState(s);
		return e;
	}

	private static void watch(LiveGame g, String when, StringBuilder corner)
	{
		for (int i = 0; i < 40; i++)
		{
			g.frame();
			for (var o : g.managed)
				if (o instanceof OrbBounds)
					for (Map.Entry<Orb, Rectangle> e : ((OrbBounds) o).lastBounds().entrySet())
						if (e.getValue().x < 200 && e.getValue().y < 60)
							corner.append(when).append(" frame ").append(i).append(" ").append(e.getKey()).append(" ").append(e.getValue().x).append(",").append(e.getValue().y).append("; ");
		}
	}
}
