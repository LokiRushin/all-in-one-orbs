package com.superorbs;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.*;
import java.util.*;
import java.util.function.Consumer;
import net.runelite.api.gameval.*;
import org.junit.Test;

/** "Opacity": the finished picture of an orb or bar fades as one, its number and every warning stay at full strength. */
public class OpacityGameToScreenTest
{
	private static GameToScreen game(int opacity, OrbLook look, boolean number, Object... more)
	{
		var kv = new ArrayList<Object>(List.of("opacity", opacity, "look", look, "flickLine", false));
		for (Orb o : Orb.STATUS_ORBS)
			kv.addAll(List.of("showNumber_" + o, number));
		kv.addAll(Arrays.asList(more));
		var g = GameToScreen.positioned(Cfg.with(kv.toArray()));
		g.frameImageWidth = 1000;
		g.frameImageHeight = 300;
		g.hp(60, 99).prayer(50, 99).energy(6000, true).spec(40).ticks(2);
		return g;
	}

	private static int[] pixels(GameToScreen g)
	{
		return g.frame().img.getRGB(0, 0, 1000, 300, null, 0, 1000);
	}

	@Test
	public void thePictureFadesAsOneAndItsNumberStaysSolid()
	{
		for (OrbLook look : OrbLook.values())
		{
			var full = pixels(game(100, look, false));
			var faded = pixels(game(40, look, false));
			var numbers = pixels(game(40, look, true));
			int solid = 0;
			for (int i = 0; i < full.length; i++)
			{
				assertEquals(look + " no part shows through another", (full[i] >>> 24) * 0.4, faded[i] >>> 24, 1.01);
				if (numbers[i] != faded[i])
				{
					solid++;
					assertEquals(look + " number", 255, numbers[i] >>> 24);
				}
			}
			assertTrue(look + " " + solid, solid > 100);
		}
	}

	private static void same(String what, boolean same, Consumer<GameToScreen> then, Orb orb, Object... more)
	{
		for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.BARS})
		{
			var part = new int[2][];
			for (int i = 0; i < 2; i++)
			{
				var g = game(i == 0 ? 100 : 40, look, true, more);
				then.accept(g);
				var image = g.frame().orbImage(orb, 0);
				part[i] = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
			}
			assertEquals(what + " " + look, same, Arrays.equals(part[0], part[1]));
		}
	}

	@Test
	public void ourCompassFollowsTheGamesOwnPartsDoNot() throws Exception
	{
		for (CompassFace face : CompassFace.values())
		{
			var g = game(40, OrbLook.RINGS, true, "compassFace", face);
			new MapControlsGameToScreenTest.Controls(g, false);
			for (int i = 0; i < 5; i++)
				g.frame();
			var source = (com.superorbs.overlay.OrbStateSource) g.get("overlaySource");
			assertEquals(face + "", face == CompassFace.OWN ? 1 : 0.4, source.state(Orb.COMPASS, 0).get().opacity, 0);
			assertEquals(1, source.state(Orb.WORLD_MAP, 0).get().opacity, 0);
		}
	}

	private static void longLow(GameToScreen g)
	{
		g.hp(10, 99).tick().frame();
		g.after(5000).tick();
	}

	@Test
	public void warningsTheMouseAndAltShowItAtFullStrength()
	{
		same("nothing special", false, g -> g.tick(), Orb.HP);
		same("low hitpoints", true, g -> g.hp(10, 99).tick(), Orb.HP);
		same("still low when the flash is over", true, OpacityGameToScreenTest::longLow, Orb.HP);
		same("others stay", false, g -> g.hp(10, 99).tick(), Orb.RUN);
		same("poison", true, g -> g.varp(VarPlayerID.POISON, 12).tick(), Orb.HP);
		same("low prayer pulse", true, g -> g.prayer(5, 99).tick(), Orb.PRAYER, "lowPrayerPulse", true, "lowPrayerFlash", false);
		same("reminder", true, g -> g.carry(ItemID._3DOSE1PRAYER_REGENERATION).tick(), Orb.PRAYER, "regenPotionReminder", true);
		same("low run", true, g -> g.energy(500, true).tick(), Orb.RUN);
		same("mouse", true, g -> g.hoverOn(Orb.SPEC), Orb.SPEC);
		same("Alt", true, g -> g.plugin.singleDrag().hotkey().hotkeyPressed(), Orb.RUN);
	}

	@Test
	public void aSteadyOrbIsNotPaintedAgainAndTheSettingWorksAtOnce() throws Exception
	{
		var g = game(100, OrbLook.RINGS, true, "groupOrbs", true);
		var full = pixels(g);
		g.writesStick = true;
		g.written.put("opacity", 40);
		var e = new net.runelite.client.events.ConfigChanged();
		e.setGroup("superorbs");
		e.setKey("opacity");
		e.setNewValue("40");
		g.plugin.onConfigChanged(e);
		var faded = pixels(g);
		assertTrue(!Arrays.equals(full, faded));
		assertArrayEquals(pixels(game(40, OrbLook.RINGS, true, "groupOrbs", true)), faded);
		int before = repaints(g);
		for (int i = 0; i < 20; i++)
			g.frame();
		assertEquals(before, repaints(g));
	}

	private static int repaints(GameToScreen g) throws Exception
	{
		var group = g.overlays().stream().filter(com.superorbs.overlay.OrbGroupOverlay.class::isInstance).findFirst().get();
		var field = group.getClass().getDeclaredField("pixels");
		field.setAccessible(true);
		int sum = 0;
		for (Object p : (Object[]) field.get(group))
		{
			var n = p.getClass().getDeclaredField("repaints");
			n.setAccessible(true);
			sum += n.getInt(p);
		}
		return sum;
	}
}
