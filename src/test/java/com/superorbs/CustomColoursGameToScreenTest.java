package com.superorbs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import com.superorbs.data.Cfg;
import com.superorbs.data.OrbColours;
import com.superorbs.data.StateBuilder;
import com.superorbs.data.Vitals;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.Palette;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbState;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import org.junit.Test;

public class CustomColoursGameToScreenTest
{
	private static final Color RING = new Color(0x19F08F);
	private static final Color INNER = new Color(0xEF23B9);

	@Test
	public void prayerColourOnRings() { checkPrayerColour(OrbLook.RINGS); }

	@Test
	public void prayerColourOnBars() { checkPrayerColour(OrbLook.BARS); }

	private static void checkPrayerColour(OrbLook look)
	{
		OrbColours c = OrbColours.PRAYER;
		for (boolean keep : new boolean[]{false, true})
		{
			for (boolean custom : new boolean[]{true, false})
			{
				SuperOrbsConfig cfg = Cfg.with("look", look, "prayerKeepColourWhenOn", keep,
					c.ringToggleKey, custom, c.ringColourKey, RING, c.innerToggleKey, custom, c.innerColourKey, INNER,
					"alwaysUseMyColours", false, "dimWhenOff", true, "flickLine", false, "drainLine", false);
				OrbState off = new StateBuilder(cfg, () -> vitals().build()).state(Orb.PRAYER, 0).orElseThrow();
				OrbState on = new StateBuilder(cfg, () -> vitals().anyPrayerOn(true).quickPrayers(true, 0).build())
					.state(Orb.PRAYER, 0).orElseThrow();
				assertTrue(on.lit);
				assertEquals(keep ? off.ringColour : Palette.PRAYER, on.ringColour);
				assertEquals(keep ? off.discColour : Palette.PRAYER, on.discColour);
				assertEquals(off.textColour, on.textColour);
				BufferedImage a = prayerImage(look, off), b = prayerImage(look, on);
				assertEquals(keep, a.getRGB(35, 48) == b.getRGB(35, 48));
				if (keep)
				{
					int x = look == OrbLook.BARS ? 52 : 40 + OrbPainter.radius(1) + 1;
					assertEquals(0, a.getRGB(x, 40));
					Color glow = new Color(b.getRGB(x, 40), true);
					assertTrue(glow.getAlpha() > 25);
					assertEquals(off.ringColour.getRed(), glow.getRed(), 3.0);
					assertEquals(off.ringColour.getGreen(), glow.getGreen(), 3.0);
					assertEquals(off.ringColour.getBlue(), glow.getBlue(), 3.0);
				}
			}
		}
	}

	private static BufferedImage prayerImage(OrbLook look, OrbState state)
	{
		BufferedImage image = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		if (look == OrbLook.BARS)
			com.superorbs.render.BarPainter.paint(g, state, new java.awt.Rectangle(28, 10, 24, 60), 1, 0, true, false);
		else
			OrbPainter.paint(g, state, 40, 40, 1, 0, true);
		g.dispose();
		return image;
	}

	@Test
	public void ringAndInnerCanEachBeUsedAloneOrTogetherAcrossAllLooks()
	{
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "scalePercent", 125, "dimWhenOff", false,
			"hpRegenLine", false, "drainLine", false, "runRingMode", com.superorbs.model.RunRingMode.ENERGY_LEVEL,
			"showNumber_HP", false, "showNumber_PRAYER", false, "showNumber_RUN", false, "showNumber_SPEC", false));
		try
		{
			game.keep = false;
			game.frameImageWidth = 1000;
			game.frameImageHeight = 400;
			game.writesStick = true;
			game.productionOrder = true;
			new MapControlsGameToScreenTest.Controls(game, false);
			game.hp(75, 99).prayer(75, 99).energy(7500, true).spec(75);
			game.overlays().stream().filter(o -> o instanceof com.superorbs.overlay.OrbGroupOverlay)
				.findFirst().orElseThrow().setPreferredLocation(new Point(100, 150));
			for (OrbLook look : OrbLook.values())
			{
				game.written.put("look", look);
				GameToScreen.Frame normal = settled(game);
				for (Orb orb : Orb.values())
				{
					if (orb == Orb.WORLD_MAP || orb == Orb.XP_ORB)
					{
						continue; // the game's own art: no colour choices (their keys are retired, see WiringMatrixTest)
					}
					OrbColours colours = OrbColours.valueOf(orb.name());
					game.written.put(colours.ringColourKey, RING);
					game.written.put(colours.innerColourKey, INNER);
					String context = look + " " + orb;
					assertArrayEquals(context + " saved choices with toggles off", pixels(normal, orb), pixels(game.frame(), orb));
					game.written.put(colours.ringToggleKey, true);
					GameToScreen.Frame ring = game.frame();
					assertEquals(RING, game.lastState(orb).ringColour);
					assertFalse(game.lastState(orb).customDisc);
					game.written.remove(colours.ringToggleKey);
					game.written.put(colours.innerToggleKey, true);
					GameToScreen.Frame inner = game.frame();
					assertEquals(INNER, game.lastState(orb).discColour);
					assertFalse(game.lastState(orb).customRing);
					game.written.put(colours.ringToggleKey, true);
					GameToScreen.Frame both = game.frame();
					assertEquals(RING, game.lastState(orb).ringColour);
					assertEquals(INNER, game.lastState(orb).discColour);
					assertDifferent(context + " ring", normal, ring, orb);
					assertDifferent(context + " inner", normal, inner, orb);
					assertDifferent(context + " both include the inner", ring, both, orb);
					assertDifferent(context + " both include the ring", inner, both, orb);
					for (Orb other : Orb.values())
					{
						if (other != orb)
						{
							assertArrayEquals(context + " keeps " + other, pixels(normal, other), pixels(both, other));
						}
					}
					game.written.remove(colours.ringToggleKey);
					game.written.remove(colours.innerToggleKey);
				}
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void warningColoursTakePriorityUntilThePlayerOverridesThem()
	{
		for (OrbLook look : OrbLook.values())
		{
			assertStatus(look, Orb.HP, vitals().conditions(6, 0), Palette.POISON);
			assertStatus(look, Orb.HP, vitals().conditions(1_000_000, 0), Palette.VENOM);
			assertStatus(look, Orb.HP, vitals().conditions(0, 5), Palette.DISEASE);
			assertStatus(look, Orb.HP, vitals().hp(11, 99), Palette.HP);
			assertStatus(look, Orb.PRAYER, vitals().prayer(4, 99), Palette.PRAYER);
			assertStatus(look, Orb.PRAYER, vitals().anyPrayerOn(true).quickPrayers(true, 0), Palette.PRAYER);
			assertStatus(look, Orb.RUN, vitals().run(8, true), Palette.RUN_ON);
			assertStatus(look, Orb.RUN, vitals().stamina(true, 0.7), Palette.RUN_STAMINA);
			assertStatus(look, Orb.SPEC, vitals().spec(75, true), Palette.SPEC);
		}
		OrbState run = OrbState.builder().orb(Orb.RUN).customDiscColour(INNER).build();
		assertNotEquals(OrbPainter.discColour(run), OrbPainter.discColour(run.toBuilder().flashBright(true).build()));
	}

	@Test
	public void resetRestoresGamePixelsAndKeepsSavedPicks()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		try
		{
			game.writesStick = true;
			doAnswer(call ->
			{
				game.written.remove(call.getArgument(1));
				return null;
			}).when(game.configManager).unsetConfiguration(anyString(), anyString());
			GameToScreen.Frame normal = settled(game);
			for (OrbColours colours : OrbColours.values())
			{
				game.written.put(colours.ringColourKey, RING);
				game.written.put(colours.innerColourKey, INNER);
				game.written.put(colours.ringToggleKey, true);
				game.written.put(colours.innerToggleKey, true);
			}
			assertDifferent("custom HP", normal, game.frame(), Orb.HP);
			game.written.put("resetColours", true);
			game.configChanged("resetColours", "true");
			assertFalse(game.config.resetColours());
			for (OrbColours colours : OrbColours.values())
			{
				assertFalse(colours.ringEnabled.test(game.config));
				assertFalse(colours.innerEnabled.test(game.config));
				assertEquals(RING, colours.ringColour.apply(game.config));
				assertEquals(INNER, colours.innerColour.apply(game.config));
			}
			GameToScreen.Frame reset = game.frame();
			for (Orb orb : Orb.STATUS_ORBS)
			{
				assertArrayEquals(pixels(normal, orb), pixels(reset, orb));
			}
			Map<String, String> report = BugReport.settings(game.config);
			for (OrbColours colours : OrbColours.values())
			{
				assertTrue(report.containsKey(colours.ringToggleKey));
				assertTrue(report.containsKey(colours.ringColourKey));
				assertTrue(report.containsKey(colours.innerToggleKey));
				assertTrue(report.containsKey(colours.innerColourKey));
			}
			assertTrue(report.containsKey("alwaysUseMyColours"));
			assertTrue(report.containsKey("resetColours"));
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void darkLevelColourRetainsWhiteOutlineAndGlowUsesCustomRingColour()
	{
		SuperOrbsConfig config = Cfg.with("customHpRingColour", true, "ringColourHp", RING, "customHpInnerColour", true,
			"innerColourHp", Color.BLACK, "numberLevelColours", true, "numberColourFull", Color.BLACK);
		OrbState state = new StateBuilder(config, () -> vitals().hp(99, 99).build()).state(Orb.HP, 0).orElseThrow();
		assertEquals(Color.BLACK, state.textColour);
		assertTrue(state.textOutline);
		BufferedImage screen = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = screen.createGraphics();
		OrbPainter.paintHoverGlow(g, state, 40, 40, 1, 2);
		OrbPainter.paint(g, state, 40, 40, 1, 0, true);
		g.dispose();
		Color glow = new Color(screen.getRGB(40 + OrbPainter.radius(1) + 2, 40), true);
		assertTrue(glow.getAlpha() > 25);
		assertEquals(RING.getGreen(), glow.getGreen(), 3.0);
		assertEquals(RING.getRed(), glow.getRed(), 3.0);
		assertTrue(IntStream.range(32, 48).anyMatch(y -> IntStream.range(32, 48)
			.anyMatch(x -> screen.getRGB(x, y) == Color.WHITE.getRGB())));
	}

	private static GameToScreen.Frame settled(GameToScreen game)
	{
		for (int i = 0; i < 4; i++)
		{
			game.frame();
		}
		return game.frame();
	}

	private static int[] pixels(GameToScreen.Frame frame, Orb orb)
	{
		assertTrue("drawn " + orb, frame.drawn(orb));
		BufferedImage image = frame.orbImage(orb, 0);
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}

	private static void assertDifferent(String label, GameToScreen.Frame first, GameToScreen.Frame second, Orb orb)
	{
		assertFalse(label, java.util.Arrays.equals(pixels(first, orb), pixels(second, orb)));
	}

	private static Vitals.Builder vitals()
	{
		return Vitals.builder().loggedIn(true).hp(75, 99).prayer(75, 99).run(75, true).spec(75, false)
			.weapon(1215, true, OptionalInt.of(25));
	}

	private static void assertStatus(OrbLook look, Orb orb, Vitals.Builder vitals, Color gameColour)
	{
		OrbColours c = OrbColours.valueOf(orb.name());
		Object[] settings = {"look", look, c.ringToggleKey, true, c.ringColourKey, RING, c.innerToggleKey, true,
			c.innerColourKey, INNER, "lowHpRim", true, "lowPrayerRim", true, "lowRunRim", true, "armedHalo", true,
			"alwaysUseMyColours", false};
		OrbState safe = new StateBuilder(Cfg.with(settings), vitals::build).state(orb, 0).orElseThrow();
		assertEquals(look + " " + orb, gameColour, safe.ringColour);
		assertFalse(safe.customDisc);
		assertFalse(safe.customRing);
		settings[settings.length - 1] = true;
		OrbState custom = new StateBuilder(Cfg.with(settings), vitals::build).state(orb, 0).orElseThrow();
		assertEquals(RING, custom.ringColour);
		assertEquals(INNER, custom.discColour);
		assertEquals(safe.text, custom.text);
		assertEquals(safe.breathing, custom.breathing);
		assertEquals(safe.armedHalo, custom.armedHalo);
		assertEquals(safe.flashBright, custom.flashBright);
		assertEquals(safe.lane, custom.lane);
	}
}
