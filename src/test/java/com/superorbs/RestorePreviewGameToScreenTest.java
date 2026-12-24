package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.*;
import static net.runelite.api.gameval.ItemID.*;

import com.superorbs.data.Cfg;
import com.superorbs.data.RestorePreview;
import com.superorbs.model.*;
import com.superorbs.render.OrbState;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import org.junit.After;
import org.junit.Test;

/** "Restore preview": an inventory item under the pointer shows on the orbs and bars how far it would fill them. */
public class RestorePreviewGameToScreenTest
{
	private GameToScreen g;

	private void game(Object... settings)
	{
		close();
		Object[] kv = java.util.Arrays.copyOf(settings, settings.length + 4);
		kv[settings.length] = "flickLine";
		kv[settings.length + 1] = false;
		kv[settings.length + 2] = "lowPrayerFlash";
		kv[settings.length + 3] = false;
		g = new GameToScreen(Cfg.preset(Preset.MINIMAL, kv));
		g.wear(DRAGON_DAGGER, -1);
		g.hp(99, 99).prayer(34, 99).energy(6000, true).spec(50);
	}

	@After
	public void close()
	{
		if (g != null)
		{
			g.shutDown();
		}
	}

	private GameToScreen.Frame hover(int item, int widgetId)
	{
		return g.hoverItem(item, widgetId).tick().frame();
	}

	private GameToScreen.Frame hover(int item)
	{
		return hover(item, InterfaceID.Inventory.ITEMS);
	}

	/** The band of this orb with this item hovered: "from-to" in points of 99 (or percent), or "none". */
	private String band(Orb orb, int item)
	{
		hover(item);
		OrbState s = g.lastState(orb);
		int of = orb == Orb.HP || orb == Orb.PRAYER ? 99 : 100;
		return Double.isNaN(s.restoreFrom) ? "none" : Math.round(s.restoreFrom * of) + "-" + Math.round(s.ghostLevel.getAsDouble() * of);
	}

	@Test
	public void theNumbersAreWhatTheItemGivesNow()
	{
		game("restorePreview", true);
		assertEquals("super restore: 8 + a quarter", "34-66", band(Orb.PRAYER, _4DOSE2RESTORE));
		assertEquals("a prayer potion does not heal", "none", band(Orb.HP, _4DOSE2RESTORE));
		assertEquals("full hitpoints: a shark gives nothing", "none", band(Orb.HP, SHARK));
		assertEquals("over-heal: 22 more, shown as the top 22 of the full orb", "77-99", band(Orb.HP, ANGLERFISH));
		assertEquals("energy potion", "60-75", band(Orb.RUN, _4DOSE1ENERGY));
		assertEquals("surge potion: a quarter", "50-75", band(Orb.SPEC, _1DOSESURGE));
		g.hp(90, 99).prayer(90, 99).spec(90).energy(9500, true);
		assertEquals("only what still fits", "90-99", band(Orb.HP, SHARK));
		assertEquals("90 + 22 = 112: from the level to the top, never over what is there", "90-99", band(Orb.HP, ANGLERFISH));
		assertEquals("only what still fits", "90-99", band(Orb.PRAYER, _4DOSE2RESTORE));
		assertEquals("only what still fits", "90-100", band(Orb.SPEC, _1DOSESURGE));
		assertEquals("only what still fits", "95-100", band(Orb.RUN, _4DOSE1ENERGY));
		g.hp(121, 99).spec(100);
		assertEquals("already over-healed as far as it goes", "none", band(Orb.HP, ANGLERFISH));
		assertEquals("none", band(Orb.SPEC, _1DOSESURGE));
		assertEquals("rock cake takes hitpoints", "none", band(Orb.HP, HUNDRED_DWARF_COOL_ROCKCAKE));
		assertEquals("not something to eat or drink", "none", band(Orb.PRAYER, DRAGON_DAGGER));
	}

	@Test
	public void theBandShowsTheGainInEveryLookAndGoesAgain()
	{
		for (OrbLook look : OrbLook.values())
		{
			game("restorePreview", true, "look", look, "doseGhost", true, "hpRegenLine", false);
			g.carry(_4DOSE2RESTORE);
			BufferedImage[] before = new BufferedImage[4];
			GameToScreen.Frame none = hover(0);
			for (Orb o : Orb.STATUS_ORBS)
			{
				before[o.ordinal()] = none.orbImage(o, 0);
			}
			assertTrue(look + ": the dose ghost keeps its meaning", g.lastState(Orb.PRAYER).ghostLevel.isPresent());
			GameToScreen.Frame potion = hover(_4DOSE2RESTORE);
			assertTrue(look + ": the prayer changes a lot: " + changed(before[1], potion.orbImage(Orb.PRAYER, 0)), changed(before[1], potion.orbImage(Orb.PRAYER, 0)) > 60);
			assertEquals(look + ": hitpoints stay", 0, changed(before[0], potion.orbImage(Orb.HP, 0)));
			GameToScreen.Frame fish = hover(ANGLERFISH);
			assertTrue(look + ": over-heal shows on a full orb", changed(before[0], fish.orbImage(Orb.HP, 0)) > 40);
			assertEquals(look + ": prayer back", 0, changed(before[1], fish.orbImage(Orb.PRAYER, 0)));
			g.hp(84, 99);
			BufferedImage partly = hover(0).orbImage(Orb.HP, 0);
			BufferedImage top = hover(ANGLERFISH).orbImage(Orb.HP, 0);
			int x = partly.getWidth() - 8; // beside the number
			int low = partly.getHeight() * 3 / 4 - 1;
			int below = (int) (partly.getHeight() * (look == OrbLook.BARS ? 0.19 : 0.31));
			assertTrue(look + ": the empty top fills", changed(partly, top) > 5);
			for (int y = below; y <= low; y++)
			{
				assertEquals(look + ": nothing over the liquid that is there, row " + y, partly.getRGB(x, y), top.getRGB(x, y));
			}
			g.hp(99, 99);
			GameToScreen.Frame gone = hover(0);
			assertEquals(look + ": gone with the pointer", 0, changed(before[0], gone.orbImage(Orb.HP, 0)));
			assertEquals(look + ": only in the inventory", 0, changed(before[0], hover(ANGLERFISH, InterfaceID.Bankside.ITEMS).orbImage(Orb.HP, 0)));
		}
		game("look", OrbLook.RINGS);
		hover(ANGLERFISH);
		assertTrue("off by default", Double.isNaN(g.lastState(Orb.HP).restoreFrom));
	}

	/** Nothing hovered: neither the game nor the table is asked, so it costs nothing. */
	@Test
	public void itCostsNothingWithoutAnItem()
	{
		Client client = mock(Client.class);
		RestorePreview r = new RestorePreview(client, () ->
		{
			throw new AssertionError("the table is not needed");
		});
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertEquals(0, r.gain(o));
		}
		verifyNoInteractions(client);
		assertFalse(new SuperOrbsConfig()
		{
		}.restorePreview());
	}

	private static int changed(BufferedImage a, BufferedImage b)
	{
		int n = 0;
		for (int y = 0; y < a.getHeight(); y++)
		{
			for (int x = 0; x < a.getWidth(); x++)
			{
				n += a.getRGB(x, y) != b.getRGB(x, y) ? 1 : 0;
			}
		}
		return n;
	}
}
