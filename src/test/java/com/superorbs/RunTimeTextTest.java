package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.superorbs.data.*;
import com.superorbs.model.*;
import java.util.*;
import net.runelite.api.*;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.runenergy.RunEnergyPlugin;
import org.junit.Test;

/** "Run orb text": the time left while run energy goes down, the percentage while it does not. */
public class RunTimeTextTest
{
	private static GameToScreen game(Object... settings)
	{
		var g = new GameToScreen(Cfg.preset(Preset.MINIMAL, settings));
		when(g.client.getWeight()).thenReturn(20);
		g.energy(6000, true).tick().frame();
		return g;
	}

	/** The orb's number and second line after a tick with this energy. */
	private static String text(GameToScreen g, int energy)
	{
		g.energy(energy, true).tick().frame();
		var s = g.lastState(Orb.RUN);
		return s.text + "|" + s.secondLine;
	}

	@Test
	public void theTimeShowsOnlyWhileEnergyGoesDownInEveryLook()
	{
		for (OrbLook look : OrbLook.values())
			for (RunTextMode mode : RunTextMode.values())
			{
				String now = look + " " + mode;
				boolean only = mode == RunTextMode.TIME_ONLY;
				boolean line = mode == RunTextMode.TIME_LEFT;
				var g = game("look", look, "runTextMode", mode);
				assertEquals(now + " run switched on, standing", "60|", text(g, 6000));
				// 20 kg, agility 99: 53 units a tick, 112 ticks = 67.2 s
				assertEquals(now + " running", only ? "1:07|" : line ? "59|1:07" : "59|", text(g, 5920));
				assertEquals(now + " one tick without a loss", only ? "1:07|" : line ? "59|1:07" : "59|", text(g, 5920));
				assertEquals(now + " standing", "59|", text(g, 5920));
				text(g, 5840);
				assertEquals(now + " recovering", "58|", text(g, 5855));
				assertEquals(now + " empty", "0|", text(g, 0));
				g.shutDown();
				var off = game("look", look, "runTextMode", mode, "showNumber_RUN", false);
				assertEquals(now + " number off", "|", text(off, 5920));
				off.shutDown();
			}
	}

	@Test
	public void timeOnlyKeepsThePercentageOnHover()
	{
		for (RunTextMode mode : RunTextMode.values())
		{
			var g = game("runTextMode", mode, "runTooltip", false);
			text(g, 5920);
			var tips = g.hoverOn(Orb.RUN).frame().tooltips;
			assertEquals(mode + " " + tips, mode == RunTextMode.TIME_ONLY, !tips.isEmpty() && tips.get(0).startsWith("Run energy: 59%</br>Run to empty: 1:07 "));
			g.shutDown();
		}
	}

	@Test
	public void aFlatBarShowsTheTimeBesideThePercentageWhenItFits()
	{
		for (int length : new int[] {100, 34})
		{
			var pictures = new int[2][];
			for (int i = 0; i < 2; i++)
			{
				var g = game("look", OrbLook.BARS, "barLength_RUN", length, "runTextMode", i == 0 ? RunTextMode.PERCENTAGE : RunTextMode.TIME_LEFT);
				text(g, 5920);
				var s = g.lastState(Orb.RUN);
				var image = new java.awt.image.BufferedImage(length, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB);
				com.superorbs.render.BarPainter.paint(image.createGraphics(), s, new java.awt.Rectangle(0, 0, length, 16), 1, 0, true, false);
				pictures[i] = image.getRGB(0, 0, length, 16, null, 0, length);
				g.shutDown();
			}
			assertEquals("length " + length, length == 34, Arrays.equals(pictures[0], pictures[1]));
		}
	}

	/** RuneLite's own Run Energy plugin, asked for the same state. */
	@Test
	public void theTimeIsRuneLitesOwn() throws Exception
	{
		var core = new RunEnergyPlugin();
		var client = mock(Client.class);
		var saved = mock(ConfigManager.class);
		var worn = mock(ItemContainer.class);
		for (Object[] f : new Object[][] {{"client", client}, {"configManager", saved}})
		{
			var field = RunEnergyPlugin.class.getDeclaredField((String) f[0]);
			field.setAccessible(true);
			field.set(core, f[1]);
		}
		var ask = RunEnergyPlugin.class.getDeclaredMethod("getEstimatedRunTimeRemaining", boolean.class);
		ask.setAccessible(true);
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
		var r = new Random(1);
		for (int i = 0; i < 2000; i++)
		{
			int energy = 1 + r.nextInt(10000), weight = r.nextInt(120) - 30, agility = 1 + r.nextInt(104);
			boolean stamina = r.nextInt(3) == 0, ring = r.nextBoolean();
			Integer charges = r.nextInt(4) == 0 ? null : (Integer) (r.nextInt(3) * 499 + r.nextInt(3));
			when(client.getEnergy()).thenReturn(energy);
			when(client.getWeight()).thenReturn(weight);
			when(client.getBoostedSkillLevel(Skill.AGILITY)).thenReturn(agility);
			when(client.getVarbitValue(VarbitID.STAMINA_ACTIVE)).thenReturn(stamina ? 1 : 0);
			when(worn.count(ItemID.RING_OF_ENDURANCE)).thenReturn(ring ? 1 : 0);
			when(saved.getRSProfileConfiguration(any(), any(), any(java.lang.reflect.Type.class))).thenReturn(charges);
			when(saved.getRSProfileConfiguration(any(), any(), eq(Integer.class))).thenReturn(charges);
			String state = energy + " " + weight + " kg agility " + agility + " stamina " + stamina + " ring " + ring + " " + charges;
			String theirs = (String) ask.invoke(core, false);
			assertEquals(state, theirs, CentreText.runTime(VitalsCollector.runTicks(energy, weight, agility, stamina, ring, charges)));
		}
	}

	@Test
	public void anUnknownRingNeverMakesUpATime()
	{
		for (RunTextMode mode : RunTextMode.values())
		{
			var g = game("runTextMode", mode);
			g.wear(ItemID.DRAGON_DAGGER, -1);
			var worn = g.client.getItemContainer(InventoryID.WORN);
			when(worn.count(ItemID.RING_OF_ENDURANCE)).thenReturn(1);
			assertEquals(mode + "", mode == RunTextMode.TIME_LEFT ? "59|?" : "59|", text(g, 5920));
			g.shutDown();
		}
	}

	/** The run orb as the overlays get it. */
	private static com.superorbs.render.OrbState shown(GameToScreen g) throws Exception
	{
		return ((com.superorbs.overlay.OrbStateSource) g.get("overlaySource")).state(Orb.RUN, 0).get();
	}

	/** "Hide orbs when idle", the time and the "Restore preview" on one run orb. */
	@Test
	public void aHiddenOrbShowsNoTimeAndAHoveredPotionShowsBandAndTime() throws Exception
	{
		for (OrbLook look : OrbLook.values())
			for (RunTextMode mode : RunTextMode.values())
				for (boolean group : new boolean[] {true, false})
				{
					String now = look + " " + mode + (group ? " group" : " separate");
					var g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "look", look, "runTextMode", mode, "groupOrbs", group,
						"hideWhenIdle", HideIdle.OUT_OF_COMBAT, "restorePreview", true));
					g.frameImageWidth = 1000;
					g.frameImageHeight = 300;
					when(g.client.getWeight()).thenReturn(20);
					g.hp(60, 99).prayer(50, 99).spec(40).energy(6000, true).ticks(20);
					String text = mode == RunTextMode.TIME_ONLY ? "1:07|" : mode == RunTextMode.TIME_LEFT ? "59|1:07" : "59|";
					g.energy(5920, true).tick().frame();
					var f = g.frame();
					assertTrue(now + " hidden", shown(g).hidden);
					assertEquals(now + " nothing painted, no time under it either", 0,
						Arrays.stream(f.img.getRGB(0, 0, 1000, 300, null, 0, 1000)).filter(p -> p >>> 24 != 0).count());
					var place = f.canvas.get(Orb.RUN);
					f = g.hoverItem(ItemID._4DOSE1ENERGY, net.runelite.api.gameval.InterfaceID.Inventory.ITEMS).frame();
					var s = shown(g);
					assertEquals(now + " time and band", text + " 0.59 0.74", s.text + "|" + s.secondLine + " " + s.restoreFrom + " " + s.ghostLevel.getAsDouble());
					assertTrue(now + " the band is seen", !s.hidden);
					assertEquals(now + " same place", place, f.canvas.get(Orb.RUN));
					g.hoverItem(-1, 0).frame();
					assertTrue(now + " hidden again", shown(g).hidden);
					g.shutDown();
				}
	}
}
