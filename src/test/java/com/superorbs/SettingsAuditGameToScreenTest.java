package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.layout.Arrangement;
import com.superorbs.model.Orb;
import com.superorbs.model.PrayerTextMode;
import java.awt.Color;
import java.awt.Rectangle;
import org.junit.Test;

public class SettingsAuditGameToScreenTest
{
	@Test
	public void arrangementOrderGapAndScaleApplyAndRestoreWithoutRestart()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		g.writesStick = true;
		try
		{
			GameToScreen.Frame defaults = settled(g);
			assertTrue(defaults.canvas.get(Orb.HP).x < defaults.canvas.get(Orb.RUN).x);
			set(g, "arrangement", Arrangement.COLUMN);
			set(g, "order", "RUN,HP,PRAYER,SPEC");
			GameToScreen.Frame column = settled(g);
			Rectangle run = column.canvas.get(Orb.RUN);
			Rectangle hp = column.canvas.get(Orb.HP);
			assertEquals(run.x, hp.x);
			assertTrue(run.y < hp.y);

			set(g, "gap", 24);
			GameToScreen.Frame spaced = settled(g);
			assertTrue(spaced.canvas.get(Orb.HP).y - spaced.canvas.get(Orb.RUN).y > hp.y - run.y);
			set(g, "scalePercent", 80);
			assertTrue(settled(g).canvas.get(Orb.RUN).width < run.width);

			set(g, "arrangement", Arrangement.ROW);
			set(g, "order", "HP,PRAYER,RUN,SPEC");
			set(g, "gap", 8);
			set(g, "scalePercent", 100);
			assertEquals(defaults.canvas, settled(g).canvas);
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void numberOptionsAndPrayerTimeFormatChangeWhileTheOrbsAreVisible()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		g.writesStick = true;
		try
		{
			g.hp(99, 99).frame();
			set(g, "numberColourFull", Color.CYAN);
			assertColour(g, Color.CYAN);
			g.hp(30, 100).frame();
			set(g, "numberColourLow", Color.MAGENTA);
			g.frame();
			Color faded = g.lastState(Orb.HP).textColour;
			set(g, "numberColourFade", false);
			g.frame();
			assertNotEquals(faded, g.lastState(Orb.HP).textColour);
			set(g, "numberLevelColours", false);
			assertColour(g, Color.WHITE);

			Scenarios.praying(g);
			set(g, "prayerTextMode", PrayerTextMode.TICKS);
			g.frame();
			assertTrue(g.lastState(Orb.PRAYER).secondLine.endsWith("t"));
			set(g, "prayerTextMode", PrayerTextMode.TIME_LEFT);
			g.frame();
			assertTrue(g.lastState(Orb.PRAYER).secondLine.matches("\\d+:\\d\\d|\\d+[sm]"));
			set(g, "prayerTextMode", PrayerTextMode.TIME_ONLY);
			g.frame();
			// second review m7: never "118:48" on the disc; from 10 minutes on it reads "118m"
			assertTrue(g.lastState(Orb.PRAYER).text, g.lastState(Orb.PRAYER).text.matches("\\d:\\d\\d|\\d+m"));
			g.checkR1 = false;
			set(g, "showNumber_PRAYER", false);
			g.frame();
			assertEquals("", g.lastState(Orb.PRAYER).secondLine);
			set(g, "showNumber_PRAYER", true);
			set(g, "prayerTextMode", PrayerTextMode.POINTS);
			g.frame();
			assertEquals("", g.lastState(Orb.PRAYER).secondLine);
			assertEquals("43", g.lastState(Orb.PRAYER).text);
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void warningLevelsChangeLiveAtTheDisplayedThresholdAndUndo()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "lowPrayerNotify", true));
		g.writesStick = true;
		try
		{
			g.hp(21, 100).prayer(11, 99).energy(1699, true).frame();
			for (Orb orb : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN})
			{
				assertFalse(g.lastState(orb).flashBright);
			}
			set(g, "lowHpPercent", 21);
			set(g, "lowPrayerAt", 11);
			set(g, "lowRunAt", 16);
			g.frame();
			for (Orb orb : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN})
			{
				assertTrue(g.lastState(orb).flashBright);
			}
			assertEquals(java.util.List.of("Your prayer points are low (11)."), g.notifications);
			set(g, "lowHpPercent", 20);
			set(g, "lowPrayerAt", 10);
			set(g, "lowRunAt", 15);
			g.frame();
			for (Orb orb : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN})
			{
				assertFalse(g.lastState(orb).flashBright);
			}
			assertEquals(1, g.notifications.size());
		}
		finally
		{
			g.shutDown();
		}
	}

	private static GameToScreen.Frame settled(GameToScreen g)
	{
		g.frame();
		return g.frame();
	}

	private static void assertColour(GameToScreen g, Color colour)
	{
		GameToScreen.Frame frame = g.frame();
		assertTrue(frame.drawn(Orb.HP));
		assertEquals(colour, g.lastState(Orb.HP).textColour);
	}

	private static void set(GameToScreen g, String key, Object value)
	{
		g.written.put(key, value);
		g.configChanged(key, String.valueOf(value));
	}
}
