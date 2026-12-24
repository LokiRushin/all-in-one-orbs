package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.model.Lane;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.Palette;
import com.superorbs.model.PrayerTextMode;
import com.superorbs.model.RunRingMode;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbState;
import java.awt.Color;
import net.runelite.api.GameState;
import net.runelite.api.HitsplatID;
import net.runelite.api.Prayer;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.Notification;
import org.junit.Test;

/** Per-feature checks from the wiring audit: fake game state in, pixels / states / notifications out. */
public class GameToScreenTest
{
	/** Number colours by level are switched off unless a test asks: the pixel helpers look for white digits. */
	private static GameToScreen game(Preset p, Object... kv)
	{
		boolean asked = java.util.Arrays.asList(kv).contains("numberLevelColours");
		Object[] all = asked ? kv : java.util.Arrays.copyOf(kv, kv.length + 2);
		if (!asked)
		{
			all[kv.length] = "numberLevelColours";
			all[kv.length + 1] = false;
		}
		return new GameToScreen(Cfg.preset(p, all));
	}

	private static GameToScreen game(Object... kv)
	{
		return game(Preset.MINIMAL, kv);
	}

	private static boolean near(int argb, int rgb, int tol)
	{
		return (argb >>> 24) > 200 && Math.abs(((argb >> 16) & 255) - ((rgb >> 16) & 255)) <= tol
			&& Math.abs(((argb >> 8) & 255) - ((rgb >> 8) & 255)) <= tol && Math.abs((argb & 255) - (rgb & 255)) <= tol;
	}

	/** The fill colour the game state should produce: the orb colour darkened 42 %. */
	private static int fill(Color c)
	{
		return new Color(Math.round(c.getRed() * 0.58f), Math.round(c.getGreen() * 0.58f), Math.round(c.getBlue() * 0.58f))
			.getRGB() & 0xFFFFFF;
	}

	private static final int RING_Y = -(OrbPainter.radius(1.0) - OrbPainter.outline(1.0) - 1);

	// ---- hitpoints ----

	@Test
	public void hpNumberFillAndRingFollowHitpoints()
	{
		GameToScreen g = game();
		Frame f = g.hp(42, 99).frame();
		assertEquals("42", g.lastState(Orb.HP).text);
		assertTrue("fill at the bottom is the dark red", near(f.px(Orb.HP, 0, 8), 0x940000, 6));
		assertFalse("the top of the disc is empty (42 % fill)", near(f.px(Orb.HP, 0, -9), 0x940000, 20));
		Frame full = game("hpRegenLine", false).hp(99, 99).frame();
		assertTrue("with the timer off, full HP fills the ring", near(full.px(Orb.HP, 0, RING_Y), 0xFF0000, 6));
	}

	@Test
	public void hpClockRunsAtFullHealthAndThroughAnglerfishDecayInEveryLook()
	{
		for (OrbLook look : OrbLook.values())
		{
			GameToScreen g = game("look", look, "hpRegenLine", true, "overhealArc", true);
			try
			{
				g.hp(99, 99).at(100_000).ticks(25);
				assertEquals(0.25, g.lastState(Orb.HP).fraction, 1e-9);
				Frame boosted = g.hp(121, 99).frame();
				assertEquals("121", g.lastState(Orb.HP).text);
				assertEquals(0.75, g.lastState(Orb.HP).fraction, 1e-9);
				assertEquals(Lane.NONE, g.lastState(Orb.HP).lane);
				assertTrue(boosted.drawn(Orb.HP));
				for (int tick = 0; tick < 74; tick++)
				{
					g.tick();
				}
				g.frame();
				assertEquals("advances before the first decay", 0.01, g.lastState(Orb.HP).fraction, 1e-9);
				g.hp(120, 99).ticks(1);
				assertEquals("120", g.lastState(Orb.HP).text);
				assertEquals("wraps on the 100th tick", 1.0, g.lastState(Orb.HP).fraction, 1e-9);
				g.hp(85, 99).pray(Prayer.RAPID_HEAL).ticks(1);
				assertEquals(1 / 50.0, g.lastState(Orb.HP).fraction, 1e-9);
				g.pray().ticks(1);
				assertEquals(1 / 100.0, g.lastState(Orb.HP).fraction, 1e-9);
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	@Test
	public void poisonVenomDiseaseTintTheDiscAndTheRingStaysRed()
	{
		int[][] cases = {{VarPlayerID.POISON, 6, 0x5EE016}, {VarPlayerID.POISON, 1000000, 0x00B386}, {VarPlayerID.DISEASE, 1, 0xE89A1C}};
		for (int[] c : cases)
		{
			GameToScreen g = game();
			Frame f = g.hp(70, 99).varp(c[0], c[1]).frame();
			assertTrue("disc " + Integer.toHexString(c[2]), near(f.px(Orb.HP, 0, 8), fill(new Color(c[2])), 8));
			assertTrue("ring stays red", near(f.px(Orb.HP, 0, RING_Y), 0xFF0000, 8) || near(f.px(Orb.HP, 0, RING_Y), 0x45514C, 12));
		}
	}

	@Test
	public void poisonHitLineGrowsPerTickAndResyncsOnTheHit()
	{
		GameToScreen g = game();
		g.varp(VarPlayerID.POISON, 6).at(100_000).tick();
		g.hitsplat(HitsplatID.POISON);
		g.ticks(2);
		OrbState a = g.lastState(Orb.HP);
		assertEquals(Lane.POISON_HIT, a.lane);
		g.ticks(6);
		assertTrue("grows per tick", g.lastState(Orb.HP).laneProgress > a.laneProgress);
	}

	@Test
	public void lowHpFlashesThreeSecondsAndAgainOnTheNextHit()
	{
		GameToScreen g = game();
		g.hp(19, 99).at(100_000).frame();
		assertTrue("bright at the start", g.lastState(Orb.HP).flashBright);
		g.after(200).frame();
		assertFalse("normal 200 ms later", g.lastState(Orb.HP).flashBright);
		g.after(2900).frame();
		assertFalse("steady after 3 s", g.lastState(Orb.HP).flashBright);
		g.hp(12, 99).after(10).frame();
		assertTrue("a further drop restarts it", g.lastState(Orb.HP).flashBright);
		// prayer and run flash once on crossing and do not restart
		g.prayer(10, 99).frame();
		assertTrue(g.lastState(Orb.PRAYER).flashBright);
		g.after(5000).prayer(9, 99).frame();
		assertFalse("prayer does not restart", g.lastState(Orb.PRAYER).flashBright);
		g.energy(1400, true).frame();
		assertTrue(g.lastState(Orb.RUN).flashBright);
		g.after(5000).energy(1300, true).frame();
		assertFalse("run does not restart", g.lastState(Orb.RUN).flashBright);
	}

	@Test
	public void lowRunFlashesRedAndTheNumberIsExact()
	{
		GameToScreen g = game();
		Frame f = g.energy(1000, true).frame();
		assertEquals("10", g.lastState(Orb.RUN).text);
		assertTrue("bright phase: the fill is #FF1F1F", near(f.px(Orb.RUN, 0, 8), 0xFF1F1F, 6));
	}

	@Test
	public void lowWarningsNeedPointsBelowTheMaximum()
	{
		GameToScreen g = game("lowPrayerRim", true);
		g.prayer(5, 5).frame();
		OrbState s = g.lastState(Orb.PRAYER);
		assertFalse("full prayer is not low (flash)", s.flashBright);
		assertEquals("nor the rim", OrbState.Breathing.NONE, s.breathing);
		g.prayer(4, 5).frame();
		assertTrue(g.lastState(Orb.PRAYER).flashBright);
		assertEquals(OrbState.Breathing.RED, g.lastState(Orb.PRAYER).breathing);
	}

	// ---- prayer ----

	@Test
	public void prayerOnIsBrightOffIsDimWithAFullRing()
	{
		GameToScreen off = game();
		off.prayer(43, 99).frame();
		assertEquals(0, off.lastState(Orb.PRAYER).fraction, 0);
		off.pray(Prayer.PROTECT_FROM_MELEE).ticks(5);
		Frame f = off.pray().frame();
		OrbState s = off.lastState(Orb.PRAYER);
		assertTrue(s.dimmed);
		assertEquals("five active ticks stay visible while off", 1.0, s.fraction, 1e-9);
		assertTrue("the ring is dimmed too", near(f.px(Orb.PRAYER, 0, RING_Y), (0x12 * 55 / 100 << 16) | (0xD8 * 55 / 100 << 8) | (0xFF * 55 / 100), 14));
		GameToScreen on = game();
		Frame g2 = on.prayer(43, 99).pray(Prayer.PIETY).frame();
		assertFalse(on.lastState(Orb.PRAYER).dimmed);
	}

	@Test
	public void prayerRingIsARealFractionAndTheNumberIsThePointsWhilePraying()
	{
		GameToScreen g = game();
		Scenarios.praying(g);
		OrbState s = g.lastState(Orb.PRAYER);
		assertEquals("43", s.text);
		assertTrue(s.fraction >= 0 && s.fraction <= 1);
	}

	private static String gameTextOf(GameToScreen g, Orb o)
	{
		return g.gameText(o);
	}

	@Test
	public void flickLineSweepsWhilePrayingAndFinishesAtTheNextTick()
	{
		GameToScreen g = game();
		g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
		Frame early = g.after(100).frame();
		Frame mid = g.after(200).frame();
		Frame late = g.after(250).frame();
		int white = 0xFFFFFF;
		int d = OrbPainter.discRadius(1.0);
		// x = cx - r cos(pi t): t = 0 at the left edge, 0.5 in the middle, 1 at the right
		assertTrue("line at the middle at 300 ms", countWhiteColumn(mid, 0, d) > 15);
		assertTrue("not yet at the middle early", countWhiteColumn(early, 0, d) < countWhiteColumn(mid, 0, d));
		assertTrue("past the middle late", countWhiteColumn(late, 0, d) < countWhiteColumn(mid, 0, d));
		g.pray().frame();
		assertFalse("the current sweep remains", Double.isNaN(g.lastState(Orb.PRAYER).flickLineProgress));
		g.at(100_600).tick();
		g.after(300).frame();
		assertTrue("tail over", Double.isNaN(g.lastState(Orb.PRAYER).flickLineProgress));
	}

	private static int countWhiteColumn(Frame f, int dx, int d)
	{
		int n = 0;
		for (int y = -d; y <= d; y++)
		{
			for (int x = dx - 1; x <= dx + 1; x++)
			{
				n += (f.px(Orb.PRAYER, x, y) & 0xFFFFFF) == 0xFFFFFF ? 1 : 0;
			}
		}
		return n;
	}

	private static int leftmostWhite(Frame f, int d)
	{
		for (int x = -d; x <= d; x++)
		{
			for (int y = -d; y <= d; y++)
			{
				if ((f.px(Orb.PRAYER, x, y) & 0xFFFFFF) == 0xFFFFFF && f.px(Orb.PRAYER, x, y) >>> 24 == 255)
				{
					return x;
				}
			}
		}
		return Integer.MAX_VALUE;
	}

	@Test
	public void flickLineToggleAlwaysAndColour()
	{
		GameToScreen off = game("flickLine", false);
		off.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
		off.after(300).frame();
		assertTrue(Double.isNaN(off.lastState(Orb.PRAYER).flickLineProgress));
		GameToScreen always = game("flickLineAlways", true, "flickLineColour", Color.CYAN);
		always.at(100_000).tick();
		always.after(300).frame();
		OrbState s = always.lastState(Orb.PRAYER);
		assertEquals("no prayer on, still there", 0.5, s.flickLineProgress, 1e-9);
		assertEquals(Color.CYAN, s.flickLineColour);
	}

	@Test
	public void flickDotLightsAtTheStartOfATickOnly()
	{
		GameToScreen g = game(Preset.PVM);
		g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
		g.after(50).frame();
		assertTrue(g.lastState(Orb.PRAYER).flickLit);
		g.after(100).frame();
		assertFalse("after 120 ms it is out", g.lastState(Orb.PRAYER).flickLit);
		GameToScreen idle = game(Preset.PVM);
		idle.at(100_000).tick();
		idle.after(50).frame();
		assertFalse("only while praying", idle.lastState(Orb.PRAYER).flickLit);
	}

	@Test
	public void regenPotionLaneShowsWithNoPrayerOn()
	{
		GameToScreen g = game();
		g.varbit(VarbitID.PRAYER_REGENERATION_POTION_TIMER, 30).at(100_000).tick();
		g.ticks(3);
		assertEquals(Lane.REGEN_POTION, g.lastState(Orb.PRAYER).lane);
		g.pray(Prayer.PIETY).frame();
		assertEquals("hidden while praying", Lane.NONE, g.lastState(Orb.PRAYER).lane);
	}

	@Test
	public void secondLineShowsTheTimeAtItsScaleAndIsHiddenWhereItCannotFit()
	{
		java.util.List<Integer> shown = new java.util.ArrayList<>();
		for (int scale : new int[] {60, 80, 100, 125, 150, 175, 200})
		{
			GameToScreen g = game(Preset.EVERYTHING, "scalePercent", scale, "prayerTextMode", com.superorbs.model.PrayerTextMode.TIME_LEFT);
			Scenarios.praying(g);
			assertEquals("43", g.lastState(Orb.PRAYER).text);
			assertFalse(g.lastState(Orb.PRAYER).secondLine.isEmpty());
			if (rowsOfText(g.frame(), g) >= 2)
			{
				shown.add(scale);
			}
		}
		assertTrue("drawn at 150 %: " + shown, shown.contains(150));
		assertFalse("not at 100 %: " + shown, shown.contains(100));
	}

	/** C3: points readable in every case: mode x praying x scale (the number is drawn, whatever else fits). */
	@Test
	public void prayerPointsAreReadableInEveryModeStateAndScale()
	{
		for (com.superorbs.model.PrayerTextMode m : com.superorbs.model.PrayerTextMode.values())
		{
			for (boolean praying : new boolean[] {false, true})
			{
				for (int scale : new int[] {60, 100, 130, 150, 200})
				{
					GameToScreen g = game(Preset.EVERYTHING, "prayerTextMode", m, "scalePercent", scale);
					if (praying)
					{
						Scenarios.praying(g);
					}
					else
					{
						g.prayer(43, 99).frame();
					}
					Frame f = g.frame();
					if (m == com.superorbs.model.PrayerTextMode.TIME_ONLY && praying)
					{
						assertTrue(g.lastState(Orb.PRAYER).text.matches("[0-9]+:[0-9]{2}"));
					}
					else
					{
						assertEquals("43", g.lastState(Orb.PRAYER).text);
					}
					GameToScreen blank = game(Preset.EVERYTHING, "prayerTextMode", m, "scalePercent", scale,
						"showNumber_PRAYER", false);
					if (praying)
					{
						Scenarios.praying(blank);
					}
					else
					{
						blank.prayer(43, 99).frame();
					}
					assertTrue(m + " " + praying + " " + scale + ": the digits are on screen",
						differs(f.orbImage(Orb.PRAYER, 0), blank.frame().orbImage(Orb.PRAYER, 0)));
				}
			}
		}
	}

	@Test
	public void prayerModesPickTheExtraLineOnly()
	{
		String[] extra = new String[4];
		int i = 0;
		for (com.superorbs.model.PrayerTextMode m : com.superorbs.model.PrayerTextMode.values())
		{
			if (m == com.superorbs.model.PrayerTextMode.TIME_ONLY)
			{
				continue;
			}
			GameToScreen a = game("prayerTextMode", m, "scalePercent", 150);
			Scenarios.praying(a);
			assertEquals("43", a.lastState(Orb.PRAYER).text);
			extra[i++] = a.lastState(Orb.PRAYER).secondLine;
		}
		assertEquals("", extra[0]);
		assertTrue(extra[1].matches("\\d+:\\d\\d|\\d+m|\\d+s"));
		assertTrue(extra[2].endsWith("t"));
		assertEquals(extra[1], extra[3]);
	}

	@Test
	public void savedTimeOnlyShowsTheMainCountdownAndKeepsPrayerPointsOnHover() throws Exception
	{
		java.lang.reflect.Method encode = net.runelite.client.config.ConfigManager.class.getDeclaredMethod("objectToString", Object.class);
		java.lang.reflect.Method decode = net.runelite.client.config.ConfigManager.class.getDeclaredMethod("stringToObject", String.class, java.lang.reflect.Type.class);
		encode.setAccessible(true);
		decode.setAccessible(true);
		net.runelite.client.config.ConfigManager manager = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class,
			org.mockito.Mockito.CALLS_REAL_METHODS);
		String saved = (String) encode.invoke(manager, PrayerTextMode.TIME_ONLY);
		assertEquals("TIME_ONLY", saved);
		assertEquals(PrayerTextMode.TIME_ONLY, decode.invoke(manager, saved, PrayerTextMode.class));
		for (OrbLook look : OrbLook.values())
		{
			GameToScreen g = game(Preset.EVERYTHING, "look", look, "prayerTextMode", PrayerTextMode.TIME_ONLY,
				"showPercent", true, "prayerTooltip", false, "flickTrainer", true);
			try
			{
				g.prayer(44, 99).pray(Prayer.PIETY).at(100_000).tick();
				g.frame();
				assertEquals("unknown drain still shows points", "44", g.lastState(Orb.PRAYER).text);
				Scenarios.praying(g);
				assertTrue(g.lastState(Orb.PRAYER).text.matches("1:[0-9]{2}"));
				assertEquals("", g.lastState(Orb.PRAYER).secondLine);
				assertFalse("trainer still paints", Double.isNaN(g.lastState(Orb.PRAYER).trainerHand));
				g.prayer(20, 99).frame();
				assertTrue(g.lastState(Orb.PRAYER).text.matches("0:[0-9]{2}"));
				assertTrue(g.hoverOn(Orb.PRAYER).frame().tooltips.get(0).startsWith("Prayer points: 20/99"));
				g.pray().frame();
				assertEquals("20", g.lastState(Orb.PRAYER).text);
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	@Test
	public void secondLineShowsAtEverySizeAndItsTooltipNamesNoSizeLimit() throws Exception
	{
		// owner round 1 (A2): where the line does not fit the disc it is a label under the ring, so it shows at every size
		for (int scale = 60; scale <= 200; scale += 20)
		{
			GameToScreen on = game(Preset.EVERYTHING, "scalePercent", scale);
			Scenarios.praying(on);
			GameToScreen off = game(Preset.EVERYTHING, "scalePercent", scale, "prayerTextMode", com.superorbs.model.PrayerTextMode.POINTS);
			Scenarios.praying(off);
			assertTrue("the time line is drawn at " + scale + " %", differs(on.frame().img, off.frame().img));
		}
		String d = SuperOrbsConfig.class.getMethod("prayerTextMode").getAnnotation(net.runelite.client.config.ConfigItem.class).description();
		assertFalse("no size limit named any more: " + d, d.contains("130%") || d.contains("195%"));
	}

	private static boolean differs(java.awt.image.BufferedImage a, java.awt.image.BufferedImage b)
	{
		for (int y = 0; y < Math.min(a.getHeight(), b.getHeight()); y++)
		{
			for (int x = 0; x < Math.min(a.getWidth(), b.getWidth()); x++)
			{
				if (a.getRGB(x, y) != b.getRGB(x, y))
				{
					return true;
				}
			}
		}
		return false;
	}

	/** Text rows: groups of rows with light pixels in the middle of the orb. */
	private static int rowsOfText(Frame f, GameToScreen g)
	{
		int rows = 0;
		boolean in = false;
		int d = (int) (OrbPainter.discRadius(g.config.scalePercent() / 100.0) * 0.8);
		for (int y = -d; y <= d; y++)
		{
			boolean light = false;
			for (int x = -d / 2; x <= d / 2; x++)
			{
				int p = f.px(Orb.PRAYER, x, y);
				light |= (p >>> 24) == 255 && ((p >> 16) & 255) > 230 && ((p >> 8) & 255) > 230 && (p & 255) > 230;
			}
			if (light && !in)
			{
				rows++;
			}
			in = light;
		}
		return rows;
	}

	// ---- run ----

	@Test
	public void runOnIsYellowWalkingIsDimWhiteStaminaIsOrange()
	{
		GameToScreen on = game();
		Frame f = on.energy(6000, true).frame();
		assertTrue("ring yellow", near(f.px(Orb.RUN, 0, RING_Y), 0xFFCC00, 8) || on.lastState(Orb.RUN).fraction < 0.05);
		assertTrue("fill from #FFCC00", near(f.px(Orb.RUN, 0, 8), fill(new Color(0xFFCC00)), 8));
		GameToScreen walk = game();
		Frame w = walk.energy(6000, false).frame();
		assertTrue(walk.lastState(Orb.RUN).dimmed);
		assertTrue("dim white fill", near(w.px(Orb.RUN, 0, 8), 0x4E4E4E, 14));
		GameToScreen st = game();
		Frame s = st.energy(6000, true).varbit(VarbitID.STAMINA_ACTIVE, 1).varbit(VarbitID.STAMINA_DURATION, 20).frame();
		assertTrue("stamina fill from #FF8A1F", near(s.px(Orb.RUN, 0, 8), fill(new Color(0xFF8A1F)), 8));
	}

	@Test
	public void runRingIsTheHundredthsAndStaminaReplacesIt()
	{
		GameToScreen g = game();
		g.energy(6042, true).frame();
		assertEquals(0.42, g.lastState(Orb.RUN).fraction, 1e-9);
		assertEquals(0.60, g.lastState(Orb.RUN).level, 1e-9);
		GameToScreen s = game();
		s.energy(6042, true).varbit(VarbitID.STAMINA_ACTIVE, 1).varbit(VarbitID.STAMINA_DURATION, 20).at(100_000).tick();
		s.frame();
		assertEquals("a full dose = a full ring", 1.0, s.lastState(Orb.RUN).fraction, 1e-9);
		s.varbit(VarbitID.STAMINA_DURATION, 19).ticks(10);
		assertTrue("then it shrinks", s.lastState(Orb.RUN).fraction < 1.0);
	}

	// ---- special attack ----

	@Test
	public void runRingChoicesWorkWithAndWithoutStaminaInEveryLook()
	{
		for (OrbLook look : OrbLook.values())
		{
			if (look == OrbLook.BARS)
			{
				continue; // ring geometry; the bars have their own: BarsGameToScreenTest
			}
			for (RunRingMode mode : RunRingMode.values())
			{
				for (boolean staminaLine : new boolean[] {false, true})
				{
					GameToScreen g = game("look", look, "runRingMode", mode, "staminaLine", staminaLine,
						"showNumber_RUN", false);
					try
					{
						Frame before = g.energy(6042, true).frame();
						double base = mode == RunRingMode.NONE ? 0 : mode == RunRingMode.ENERGY_LEVEL ? 0.60 : 0.42;
						assertEquals(base, g.lastState(Orb.RUN).fraction, 1e-9);
						assertEquals(mode == RunRingMode.NONE, g.lastState(Orb.RUN).solidBorder);
						assertTrue("the border is painted", (before.px(Orb.RUN, 0, RING_Y) >>> 24) > 100);
						Frame changed = g.energy(8025, true).frame();
						assertEquals(mode != RunRingMode.NONE, differs(before.orbImage(Orb.RUN, 0), changed.orbImage(Orb.RUN, 0)));
						if (mode == RunRingMode.NONE)
						{
							g.energy(700, true).frame();
							Frame low = g.after(200).frame();
							assertFalse("the empty centre stays empty through the low-energy flash",
								differs(before.orbImage(Orb.RUN, 0), low.orbImage(Orb.RUN, 0)));
						}
						g.energy(6042, true).varbit(VarbitID.STAMINA_ACTIVE, 1).varbit(VarbitID.STAMINA_DURATION, 20).ticks(1);
						assertEquals(mode != RunRingMode.NONE && staminaLine ? 1.0 : base, g.lastState(Orb.RUN).fraction, 1e-9);
						g.varbit(VarbitID.STAMINA_DURATION, 10).ticks(1);
						assertEquals(mode != RunRingMode.NONE && staminaLine ? 0.5 : base, g.lastState(Orb.RUN).fraction, 1e-9);
					}
					finally
					{
						g.shutDown();
					}
				}
			}
		}
	}

	@Test
	public void specNumberFillAndRegenRing()
	{
		GameToScreen g = game();
		g.wear(ItemID.DRAGON_DAGGER, -1).spec(30).at(100_000).tick();
		g.ticks(2);
		assertEquals("the estimate advances before the first observed recharge", 3 / 50.0, g.lastState(Orb.SPEC).fraction, 1e-9);
		g.spec(40).ticks(1);
		g.ticks(9);
		OrbState s = g.lastState(Orb.SPEC);
		assertEquals("40", s.text);
		assertEquals(0.4, s.level, 1e-9);
		assertEquals("ring = ticks / 50", 0.2, s.fraction, 0.03);
		GameToScreen full = game();
		full.wear(ItemID.DRAGON_DAGGER, -1).spec(100).frame();
		assertEquals(1.0, full.lastState(Orb.SPEC).fraction, 1e-9);
	}

	@Test
	public void specBelowCostDims()
	{
		GameToScreen g = game();
		g.wear(ItemID.DRAGON_DAGGER, -1).spec(20).frame();
		assertTrue(g.lastState(Orb.SPEC).dimmed);
	}

	@Test
	public void specCostMarkShowsInPvmAndEverythingUntouched()
	{
		for (Preset p : new Preset[] {Preset.PVM, Preset.EVERYTHING})
		{
			GameToScreen g = game(p);
			Frame f = g.wear(ItemID.DRAGON_DAGGER, -1).spec(60).frame();
			assertEquals(0.25, g.lastState(Orb.SPEC).costMark.getAsDouble(), 1e-9);
			int d = OrbPainter.discRadius(1.0);
			int y = (int) Math.floor(d - 0.25 * 2 * d);
			boolean light = false;
			for (int x = -d; x <= d; x++)
			{
				int px = f.px(Orb.SPEC, x, y);
				light |= (px >>> 24) > 150 && ((px >> 16) & 255) > 200 && ((px >> 8) & 255) > 200;
			}
			assertTrue(p + ": the tick is on screen", light);
		}
		GameToScreen minimal = game(Preset.MINIMAL);
		minimal.wear(ItemID.DRAGON_DAGGER, -1).spec(60).frame();
		assertFalse("off in Minimal", minimal.lastState(Orb.SPEC).costMark.isPresent());
	}

	@Test
	public void noSpecialWeaponAndUnarmedStillShowTheDimmedEnergy()
	{
		for (int weapon : new int[] {ItemID.ABYSSAL_WHIP, -1})
		{
			GameToScreen g = game();
			Frame f = g.wear(weapon, -1).spec(60).at(100_000).tick().frame();
			OrbState s = g.lastState(Orb.SPEC);
			assertEquals("60", s.text);
			assertEquals(0.6, s.level, 1e-9);
			assertTrue(s.dimmed);
			assertTrue("drawn", f.drawn(Orb.SPEC));
		}
		GameToScreen hide = game("hideSpecWithoutSpecial", true);
		Frame f = hide.wear(ItemID.ABYSSAL_WHIP, -1).spec(60).frame();
		assertFalse("hidden", f.drawn(Orb.SPEC));
		// by design the game's own spec orb stays hidden too (R2 needs an "intentionally hidden" exception here)
		assertFalse(f.gameOrbVisible(Orb.SPEC));
	}

	@Test
	public void soulreaperAndRondacheKeepTheEnergyNumber()
	{
		GameToScreen g = game("scalePercent", 150);
		g.wear(ItemID.SOULREAPER, -1).varp(VarPlayerID.SOULREAPER_STACKS, 3).spec(40).frame();
		OrbState s = g.lastState(Orb.SPEC);
		assertEquals("40", s.text);
		assertEquals("3", s.secondLine);
		assertEquals(0.6, s.fraction, 1e-9);
		assertEquals(0.4, s.level, 1e-9);
		GameToScreen r = game("scalePercent", 150);
		r.wear(ItemID.ABYSSAL_WHIP, ItemID.RONDACHE).varbit(VarbitID.RONDACHE_CHARGES, 14).spec(70).frame();
		OrbState c = r.lastState(Orb.SPEC);
		assertEquals("70", c.text);
		assertEquals("14", c.secondLine);
		assertEquals(0.7, c.fraction, 1e-9);
		assertTrue(c.costNotch.isPresent());
		assertFalse("energy not dimmed", c.dimmed);
		r.varbit(VarbitID.RONDACHE_CHARGES, 7).frame();
		assertNotEquals("ring dims below 10", Palette.SPEC, r.lastState(Orb.SPEC).ringColour);
	}

	/** I5: every weapon state x spec 0..100: the energy digits are the number; the hide option really hides the box. */
	@Test
	public void specNumberIsAlwaysTheEnergyAndTheHideOptionHidesTheGameBoxForReal()
	{
		int[][] gear = {{ItemID.DRAGON_DAGGER, -1}, {ItemID.ABYSSAL_WHIP, -1}, {-1, -1}, {ItemID.SOULREAPER, -1},
			{ItemID.ABYSSAL_WHIP, ItemID.RONDACHE}, {ItemID.DRAGON_DAGGER, ItemID.RONDACHE}};
		for (int[] w : gear)
		{
			GameToScreen g = game();
			g.wear(w[0], w[1]);
			for (int e = 0; e <= 100; e += 5)
			{
				g.spec(e).frame(); // frame() checks R1 on every orb, spec included
				assertEquals(Integer.toString(e), g.lastState(Orb.SPEC).text);
			}
		}
		GameToScreen h = game("hideSpecWithoutSpecial", true);
		Frame f = h.wear(ItemID.ABYSSAL_WHIP, -1).spec(60).frame();
		assertFalse(f.drawn(Orb.SPEC));
		assertTrue("the game's spec box is hidden for real", h.boxHidden(Orb.SPEC));
		assertFalse("never invisible-but-clickable", h.boxInvisibleButClickable(Orb.SPEC));
		h.wear(ItemID.DRAGON_DAGGER, -1);
		Frame again = h.frame();
		assertTrue(again.drawn(Orb.SPEC));
		assertFalse("shown again with the ring", h.boxHidden(Orb.SPEC));
		h.wear(ItemID.ABYSSAL_WHIP, -1).frame();
		assertTrue(h.boxHidden(Orb.SPEC));
		h.shutDown();
		assertFalse("shutdown gives the box back", h.boxHidden(Orb.SPEC));
	}

	// ---- numbers ----

	@Test
	public void numberColoursFollowTheLevelOnEveryOrb()
	{
		GameToScreen g = game("numberLevelColours", true);
		g.hp(30, 99).prayer(80, 99).energy(5000, true).wear(ItemID.DRAGON_DAGGER, -1).spec(90).frame();
		Color hp = g.lastState(Orb.HP).textColour;
		Color prayer = g.lastState(Orb.PRAYER).textColour;
		assertNotEquals("30 % and 80 % read differently", hp, prayer);
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " outlined", g.lastState(o).textOutline);
		}
		GameToScreen custom = game("numberLevelColours", true, "numberColourFull", Color.GREEN, "numberColourLow", Color.MAGENTA,
			"numberColourFade", false);
		custom.hp(99, 99).frame();
		assertEquals(Color.GREEN, custom.lastState(Orb.HP).textColour);
		custom.hp(5, 99).frame();
		assertEquals(Color.MAGENTA, custom.lastState(Orb.HP).textColour);
	}

	@Test
	public void numbersAreTheGamesOwnForEveryValue()
	{
		GameToScreen g = game();
		g.wear(ItemID.DRAGON_DAGGER, -1);
		for (int v = 0; v <= 99; v++)
		{
			g.hp(v, 99).prayer(v, 99).energy(v * 100 + (v % 100), v % 2 == 0).spec(v).frame(); // frame() checks R1
		}
		for (int e = 0; e <= 10000; e += 137)
		{
			g.energy(e, true).frame();
			assertEquals(Integer.toString(e / 100), g.lastState(Orb.RUN).text);
		}
		for (int s = 0; s <= 100; s++)
		{
			g.spec(s).frame();
			assertEquals(Integer.toString(s), g.lastState(Orb.SPEC).text);
		}
	}

	// ---- layout / clicks / low prayer notification / fail safe hooks ----

	@Test
	public void everyOrbCanBeSwitchedOffAndTheGameOrbComesBack()
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			GameToScreen g = game("orbEnabled_" + o.name(), false);
			Frame f = g.frame();
			assertFalse(o + " not drawn", f.drawn(o));
			assertTrue(o + " game orb visible", f.gameOrbVisible(o));
			g.assertGameOrbsVisibleWhenOursDidNot(f);
			for (Orb other : Orb.STATUS_ORBS)
			{
				if (other != o)
				{
					assertTrue(other + " still drawn", f.drawn(other));
					assertFalse(other + ": the game's orb is hidden under our ring", f.gameOrbVisible(other));
				}
			}
		}
	}

	/**
	 * Fable review N1: the same with overlays positioned from the first frame (as RuneLite does), held for 120 frames,
	 * in a row and in a column, on the harness canvas (the row is pushed back in from the right edge) and on a wide one
	 * (nothing clamped). Before the fix the switched-off orb's game orb, shown at home, lay under a remaining ring: the
	 * check after placing gave that ring up and the hold kept it the game's (row, HP off: run, or prayer when not
	 * clamped; column, spec off: run, then prayer).
	 */
	@Test
	public void everyOrbCanBeSwitchedOffWithOverlaysPositioned()
	{
		for (com.superorbs.layout.Arrangement arrangement : new com.superorbs.layout.Arrangement[] {
			com.superorbs.layout.Arrangement.ROW, com.superorbs.layout.Arrangement.COLUMN})
		{
			for (int width : new int[] {1000, 1400})
			{
				for (Orb o : Orb.STATUS_ORBS)
				{
					String c = arrangement + " " + width + " " + o + " off: ";
					GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "orbEnabled_" + o.name(), false,
						"numberLevelColours", false, "arrangement", arrangement), x ->
					{
						x.positionOverlays = true;
						x.resizeCanvas(width, 800);
					});
					for (int i = 0; i < 120; i++)
					{
						Frame f = g.frame();
						assertFalse(c + "not drawn", f.drawn(o));
						assertTrue(c + "game orb visible", f.gameOrbVisible(o));
						g.assertGameOrbsVisibleWhenOursDidNot(f);
						for (Orb other : Orb.STATUS_ORBS)
						{
							if (other != o)
							{
								assertTrue(c + other + " drawn (frame " + i + ")", f.drawn(other));
								assertFalse(c + other + ": the game's orb is hidden under our ring", f.gameOrbVisible(other));
								assertFalse(c + other + "'s ring covers the game orb", f.canvas.get(other).intersects(g.buttonBox(o)));
							}
						}
					}
				}
			}
		}
	}

	/**
	 * Fable review N1, separate rings: at 200 % the rings settle beside each other, and the settle must keep clear of a
	 * switched-off orb's game orb at home too (before, the check after placing gave up the ring that reached it, and
	 * the hold kept it the game's).
	 */
	@Test
	public void separateRingsKeepClearOfASwitchedOffOrb()
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false,
				"orbEnabled_" + o.name(), false, "scalePercent", 200));
			Frame f = null;
			for (int i = 0; i < 100; i++)
			{
				f = g.frame();
				g.assertGameOrbsVisibleWhenOursDidNot(f);
			}
			assertTrue(o + " off: game orb visible", f.gameOrbVisible(o));
			for (Orb other : Orb.STATUS_ORBS)
			{
				if (other != o)
				{
					assertTrue(o + " off: " + other + " drawn", f.drawn(other));
					assertFalse(o + " off: " + other + "'s game orb hidden under our ring", f.gameOrbVisible(other));
				}
			}
		}
	}

	@Test
	public void noClickThroughOffLeavesTheGameFlagAlone()
	{
		assertTrue(game("noClickThrough", true).frame().widgets.contains("true"));
		assertFalse(game("noClickThrough", false).frame().widgets.contains("true"));
	}

	@Test
	public void lowPrayerNotificationFiresOnceOnCrossingAndRearms()
	{
		GameToScreen g = game(Preset.EVERYTHING);
		g.prayer(50, 99).frame();
		assertEquals(0, g.notifications.size());
		g.prayer(10, 99).frame();
		assertEquals("on crossing into low", 1, g.notifications.size());
		g.prayer(9, 99).frame();
		g.prayer(8, 99).frame();
		assertEquals("not again on a further drop", 1, g.notifications.size());
		g.prayer(60, 99).frame();
		g.prayer(10, 99).frame();
		assertEquals("re-armed above the level", 2, g.notifications.size());
		GameToScreen off = game(Preset.MINIMAL);
		off.prayer(5, 99).frame();
		assertEquals("off by default outside Everything", 0, off.notifications.size());
		GameToScreen fullLow = game(Preset.EVERYTHING);
		fullLow.prayer(5, 5).frame();
		assertEquals("no notification at full prayer (M12)", 0, fullLow.notifications.size());
	}

	@Test
	public void loggedOutDrawsNothing()
	{
		GameToScreen g = game();
		g.gameState(GameState.LOGIN_SCREEN);
		Frame f = g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertFalse(f.drawn(o));
		}
	}

	@Test
	public void reliabilityHooksWork()
	{
		GameToScreen g = game();
		g.failState(Orb.HP);
		Frame f = g.frame();
		assertFalse("the failing orb is not drawn", f.drawn(Orb.HP));
		assertTrue("the others are", f.drawn(Orb.PRAYER));
	}

	// ---- reliability round B ----

	private static int[] centrePixels(Frame f, Orb o, int d)
	{
		int[] out = new int[(2 * d + 1) * (2 * d + 1)];
		int k = 0;
		for (int y = -d; y <= d; y++)
		{
			for (int x = -d; x <= d; x++)
			{
				out[k++] = f.px(o, x, y);
			}
		}
		return out;
	}

	/** Painter tail (R4): a throw in any cosmetic step cannot stop the number, the fill or the low warning. */
	@Test
	public void aThrowInACosmeticPaintStepLeavesTheNumberTheFillAndTheLowWarning()
	{
		String[] cosmetic = {"paint.cost", "paint.flick", "paint.ring", "paint.lanes", "paint.halo", "paint.rim", "paint.second"};
		for (Orb o : new Orb[] {Orb.HP, Orb.PRAYER})
		{
			GameToScreen base = game(Preset.EVERYTHING, "scalePercent", 150, "lowHpRim", true, "lowPrayerRim", true, "prayerTextMode", com.superorbs.model.PrayerTextMode.TIME_LEFT, "hpRegenLine", false, "drainLine", false);
			Frame ref = lowScene(base, o);
			int d = OrbPainter.discRadius(1.5) - 2;
			int[] want = centrePixels(ref, o, d);
			for (String place : cosmetic)
			{
				System.setProperty(Failsafe.PROPERTY, place);
				try
				{
					GameToScreen g = game(Preset.EVERYTHING, "scalePercent", 150, "lowHpRim", true, "lowPrayerRim", true, "prayerTextMode", com.superorbs.model.PrayerTextMode.TIME_LEFT, "hpRegenLine", false, "drainLine", false);
					Frame f = lowScene(g, o);
					assertTrue(o + " " + place + ": drawn", f.drawn(o));
					int[] got = centrePixels(f, o, d);
					int same = 0;
					for (int i = 0; i < got.length; i++)
					{
						same += got[i] == want[i] ? 1 : 0;
					}
					// the fill and the number are identical (only a hidden second line may differ in the middle rows)
					assertTrue(o + " " + place + ": fill and number untouched, " + same + "/" + got.length, same > got.length * 0.80);
					int brightWant = bright(want);
					assertTrue(o + ": the scene has digits", brightWant > 8);
					assertTrue(o + " " + place + ": the digits are drawn (" + bright(got) + " of " + brightWant + ")", bright(got) >= brightWant * 0.4);
					assertEquals(o + " " + place + ": text", g.gameText(o), g.lastState(o).text);
					int rim = -(OrbPainter.radius(1.5) + 2 * OrbPainter.outline(1.5) + 4);
					int rimPx = f.px(o, 0, rim);
					int ringY = -(OrbPainter.radius(1.5) - OrbPainter.outline(1.5) - OrbPainter.ringWidth(1.5) / 2);
					int ringPx = f.px(o, 0, ringY);
					if (place.equals("paint.ring"))
					{
						assertNotEquals(o + ": the ring is the one thing missing", ref.px(o, 0, ringY), ringPx);
					}
					else
					{
						assertEquals(o + " " + place + ": the ring is still drawn", ref.px(o, 0, ringY), ringPx);
					}
					if (place.equals("paint.rim"))
					{
						assertEquals(o + ": the rim is the one thing missing", 0, rimPx >>> 24);
					}
					else
					{
						assertTrue(o + " " + place + ": the low-warning rim is still drawn", (rimPx >>> 24) > 20);
					}
				}
				finally
				{
					System.clearProperty(Failsafe.PROPERTY);
				}
			}
		}
	}

	private static int bright(int[] px)
	{
		int n = 0;
		for (int p : px)
		{
			n += (p >>> 24) > 200 && ((p >> 16) & 255) > 225 && ((p >> 8) & 255) > 225 && (p & 255) > 225 ? 1 : 0;
		}
		return n;
	}

	private static Frame lowScene(GameToScreen g, Orb o)
	{
		g.hp(12, 99).prayer(5, 99).pray(Prayer.PIETY).at(100_000).tick();
		g.frame();
		g.ticks(3);
		g.prayer(4, 99).hp(11, 99);
		g.varp(VarPlayerID.POISON, 6);
		g.at(100_000 + 5000);
		return g.frame();
	}

	@Test
	public void aThrowInTheFillOrNumberStepHandsTheOrbBack()
	{
		// R2 / R4: the fill and the number are the orb; when either fails the game's own orb comes back
		for (String step : new String[] {"paint.fill", "paint.text"})
		{
			System.setProperty(Failsafe.PROPERTY, step);
			try
			{
				GameToScreen g = game("scalePercent", 150);
				g.checkR1 = false;
				g.hp(42, 99).frame();
				Frame f = g.frame();
				assertFalse(step + ": not counted as drawn", f.drawn(Orb.HP));
				assertTrue(step + ": the game's HP orb is visible", f.gameOrbVisible(Orb.HP));
			}
			finally
			{
				System.clearProperty(Failsafe.PROPERTY);
			}
		}
	}

	@Test
	public void aThrowInACosmeticStepStillDrawsTheOrb()
	{
		for (String step : new String[] {"paint.flick", "paint.layers"})
		{
			System.setProperty(Failsafe.PROPERTY, step);
			try
			{
				GameToScreen g = game();
				Frame f = g.hp(42, 99).frame();
				assertTrue(step, f.drawn(Orb.HP));
				assertFalse(step, f.gameOrbVisible(Orb.HP));
			}
			finally
			{
				System.clearProperty(Failsafe.PROPERTY);
			}
		}
	}

	/** I6: the side panel never hides the orbs in danger (low HP, or 10 ticks after a hit on the player). */
	@Test
	public void sidePanelNeverHidesTheOrbsInDanger()
	{
		GameToScreen g = game("hideWithSidePanel", true);
		g.varbit(VarbitID.RESIZABLE_STONE_ARRANGEMENT, 1).varc(net.runelite.api.gameval.VarClientID.TOPLEVEL_PANEL, -1);
		g.hp(99, 99).at(100_000).tick();
		g.ticks(12);
		assertFalse("healthy and quiet: the panel takes the orbs", g.frame().drawn(Orb.HP));
		g.hp(15, 99);
		assertTrue("low hitpoints: never hidden", g.frame().drawn(Orb.HP));
		g.hp(99, 99).hitsplat(HitsplatID.DAMAGE_ME);
		for (int i = 0; i < 9; i++)
		{
			g.ticks(1);
			assertTrue("tick " + i + " after a hit: still shown", g.frame().drawn(Orb.HP));
		}
		g.ticks(2);
		assertFalse("10 quiet ticks later it hides again", g.frame().drawn(Orb.HP));
		g.hp(20, 99); // 20 of 99 is above 20 %
		assertFalse("above the low level the panel may hide", g.frame().drawn(Orb.HP));
		g.hp(19, 99);
		assertTrue("19 of 99 is below it", g.frame().drawn(Orb.HP));
	}

	/** I3: at the default settings low hitpoints stay marked after the flash, and the last prayer points warn again. */
	@Test
	public void lowHitpointsStayMarkedAndTheLastPrayerPointsFlashAgain()
	{
		GameToScreen healthy = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		healthy.hp(99, 99).at(100_000).frame();
		GameToScreen low = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		low.hp(15, 99).at(100_000).frame();
		low.after(60_000).frame();
		assertFalse("the 3 s flash is long over", low.lastState(Orb.HP).flashBright);
		assertNotEquals("after 60 s the number still reads low", healthy.lastState(Orb.HP).textColour, low.lastState(Orb.HP).textColour);

		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		g.prayer(10, 99).at(100_000).frame();
		assertTrue("crossing the level flashes", g.lastState(Orb.PRAYER).flashBright);
		g.after(10_000).prayer(5, 99).frame();
		assertFalse("not again at 5", g.lastState(Orb.PRAYER).flashBright);
		for (int p = 3; p >= 0; p--)
		{
			g.after(10_000).prayer(p, 99).frame();
			assertTrue("each of the last points flashes again: " + p, g.lastState(Orb.PRAYER).flashBright);
		}
	}

	/** M2: a size outside 60-200 % from a foreign profile is clamped, the orbs still draw. M1: the clock never steps. */
	@Test
	public void aForeignSizeIsClampedAndTheDefaultClockIsMonotonic()
	{
		for (int bad : new int[] {-50, 0, 1, 500})
		{
			Frame f = game("scalePercent", bad).hp(50, 99).frame();
			assertTrue(bad + " draws", f.drawn(Orb.HP));
		}
		assertEquals(0.6, OrbPainter.scaleOf(0), 1e-9);
		assertEquals(2.0, OrbPainter.scaleOf(500), 1e-9);
		long a = OrbPainter.monotonicMillis();
		assertTrue(OrbPainter.monotonicMillis() >= a);
		assertTrue("not the wall clock", Math.abs(a - System.currentTimeMillis()) > 1_000_000L);
	}

	/**
	 * Review 2, item 5: RuneLite writes a setting and posts the change later (on the writer's thread). A frame between
	 * the two sees "Move orbs as a group" off while the group overlay is still the one built: the pass must follow the
	 * overlays it has, not the live setting (it cast the group to a single and handed the orbs back).
	 */
	@Test
	public void aFrameBetweenTheGroupSettingAndItsEventKeepsTheBuiltGroup()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", true));
		g.writesStick = true;
		try
		{
			Frame f = null;
			for (int i = 0; i < 4; i++)
			{
				f = g.frame();
			}
			assertTrue(f.drawn(Orb.HP));
			Failsafe.resetLog();
			g.written.put("groupOrbs", false); // written, the event not posted yet
			for (int i = 0; i < 3; i++)
			{
				f = g.frame();
			}
			assertTrue("still drawn: " + Failsafe.recentWarnings(), f.drawn(Orb.HP));
			assertTrue("no fault: " + Failsafe.recentWarnings(), Failsafe.recentWarnings().isEmpty());
			g.configChanged("groupOrbs", "false"); // now the event: singles are built
			for (int i = 0; i < 6; i++)
			{
				f = g.frame();
			}
			assertTrue(f.drawn(Orb.HP));
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void lowAlertsRespectRecoveryAndWarmup()
	{
		GameToScreen g = game("lowHpNotify", Notification.ON, "lowRunNotify", Notification.ON);
		g.hp(50, 100).energy(1800, true).frame();
		g.hp(20, 100).energy(1500, true).frame();
		assertEquals(2, g.notifications.size());
		g.configChanged("lowHpNotify", "true");
		g.hp(19, 100).energy(1900, false).frame();
		g.hp(18, 100).energy(1400, true).frame();
		assertEquals(2, g.notifications.size());
		g.hp(21, 100).energy(2500, false).frame();
		g.hp(20, 100).energy(1500, true).frame();
		assertEquals(4, g.notifications.size());
		g.hp(50, 100).energy(9000, false).frame();
		g.hp(0, 0).frame();
		g.gameState(GameState.HOPPING).gameState(GameState.LOGGED_IN);
		g.hp(5, 100).energy(500, true).frame();
		g.tick().tick().frame();
		assertEquals(4, g.notifications.size());
	}

	@Test
	public void bestDosePreview()
	{
		GameToScreen g = game("prayerDosePreview", true);
		g.prayer(90, 99).carry(ItemID._4DOSEPRAYERRESTORE, ItemID._4DOSE2RESTORE, ItemID.SANFEW_SALVE_4_DOSE);
		g.hoverOn(Orb.PRAYER).frame();
		assertEquals("Sanfew serum: +9 points (24 wasted)", g.tooltips().shownText());
		g.carry(ItemID._4DOSE2RESTORE).prayer(20, 99).frame();
		assertEquals("Super restore: +32 points (0 wasted)", g.tooltips().shownText());
		g.carry().frame();
		assertEquals(null, g.tooltips().shownText());
	}
}
