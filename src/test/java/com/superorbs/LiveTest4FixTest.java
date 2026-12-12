package com.superorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import net.runelite.api.GameState;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/** Live test 4 L2: the spec orb is dimmed while a weapon without a special (Tumeken's shadow) is wielded. */
public class LiveTest4FixTest
{
	// the harness starts the plugin with the player logged in and the worn items present: a mid-session enable
	@Test
	public void theSpecOrbIsDimmedWithTumekensShadow()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		g.wear(ItemID.TUMEKENS_SHADOW, -1);
		for (int i = 0; i < 4; i++)
		{
			g.frame();
		}
		assertTrue("dimmed: " + g.lastState(Orb.SPEC), g.lastState(Orb.SPEC) != null && g.lastState(Orb.SPEC).dimmed);
	}

	/** The item list (enum 906) lists a powered staff with a value, the game hides the spec button: the game wins. */
	@Test
	public void theGamesHiddenSpecButtonDimsAWeaponTheListCalledSpecial()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		g.specEnumPut(ItemID.TUMEKENS_SHADOW, 250); // wrongly listed
		g.wear(ItemID.TUMEKENS_SHADOW, -1);
		g.specButtonShown(false); // the game hides it
		for (int i = 0; i < 40; i++)
		{
			g.frame();
		}
		assertTrue("dimmed: " + g.lastState(Orb.SPEC), g.lastState(Orb.SPEC).dimmed);
	}

	/** A weapon with a real special keeps its button and is not dimmed. */
	@Test
	public void aDaggerIsNotDimmed()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		g.wear(ItemID.DRAGON_DAGGER, -1);
		for (int i = 0; i < 40; i++)
		{
			g.frame();
		}
		assertTrue("not dimmed", !g.lastState(Orb.SPEC).dimmed);
	}

	private static net.runelite.api.widgets.Widget loaded(GameToScreen g, int boxId, int buttonId, boolean containerHidden, boolean buttonHidden)
	{
		net.runelite.api.widgets.Widget parent = org.mockito.Mockito.mock(net.runelite.api.widgets.Widget.class);
		org.mockito.Mockito.when(parent.isHidden()).thenReturn(containerHidden);
		net.runelite.api.widgets.Widget box = org.mockito.Mockito.mock(net.runelite.api.widgets.Widget.class);
		org.mockito.Mockito.when(box.getParent()).thenReturn(parent);
		org.mockito.Mockito.when(box.isHidden()).thenReturn(containerHidden); // a box in an unused group is hidden too
		net.runelite.api.widgets.Widget button = org.mockito.Mockito.mock(net.runelite.api.widgets.Widget.class);
		org.mockito.Mockito.when(button.getParent()).thenReturn(box);
		org.mockito.Mockito.when(button.isSelfHidden()).thenReturn(buttonHidden);
		org.mockito.Mockito.when(g.client.getWidget(boxId)).thenReturn(box);
		org.mockito.Mockito.when(g.client.getWidget(buttonId)).thenReturn(button);
		return button;
	}

	/** The spec orb is there (not hidden for "no special") and not dimmed. */
	private static boolean undimmedAfter(GameToScreen g, int frames)
	{
		for (int i = 0; i < frames; i++)
		{
			g.frame();
		}
		return g.lastState(Orb.SPEC) != null && !g.lastState(Orb.SPEC).dimmed;
	}

	private static boolean dimmedAfter(GameToScreen g, int frames)
	{
		for (int i = 0; i < frames; i++)
		{
			g.frame();
		}
		return g.lastState(Orb.SPEC) != null && g.lastState(Orb.SPEC).dimmed;
	}

	/** R7-A: a stale hidden button of the group NOT in use (or of one group only) never dims a weapon with a special. */
	@Test
	public void theUnusedGroupsHiddenButtonDoesNotDimASpecialWeapon()
	{
		for (boolean unusedContainerHidden : new boolean[] {true})
		{
			GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
			g.wear(ItemID.DRAGON_DAGGER, -1); // the button of the normal group is shown
			loaded(g, net.runelite.api.gameval.InterfaceID.OrbsNomap.ORB_SPECENERGY,
				net.runelite.api.gameval.InterfaceID.OrbsNomap.SPECBUTTON, unusedContainerHidden, true);
			assertTrue("unused group hidden=" + unusedContainerHidden, undimmedAfter(g, 60));
		}
	}

	/** The 20-frame dwell: a short hide (a reload) never dims, a lasting one does. */
	@Test
	public void aShortHideDoesNotDimALongOneDoes()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		g.specEnumPut(ItemID.TUMEKENS_SHADOW, 250);
		g.wear(ItemID.TUMEKENS_SHADOW, -1);
		g.specButtonShown(true);
		for (int i = 0; i < 5; i++)
		{
			g.frame();
		}
		g.specButtonShown(false);
		assertTrue("19 frames", undimmedAfter(g, 19));
		g.specButtonShown(true);
		assertTrue("shown again", undimmedAfter(g, 3));
		g.specButtonShown(false);
		assertTrue("lasting", dimmedAfter(g, 25));
	}

	@Test
	public void aSpecialReturnsBeforeTheGameRefreshesTheOldWeaponsButton()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "hideSpecWithoutSpecial", true));
		try
		{
			g.wear(ItemID.DRAGON_DAGGER, -1);
			assertTrue(g.frame().drawn(Orb.SPEC));
			g.wear(ItemID.ABYSSAL_WHIP, -1).ticks(2);
			for (int i = 0; i < 25; i++)
			{
				assertFalse(g.frame().drawn(Orb.SPEC));
			}
			assertTrue(g.boxHidden(Orb.SPEC));
			// The worn-items event comes first. The button still reflects the old weapon for this render.
			g.wear(ItemID.DRAGON_DAGGER, -1).specButtonShown(false);
			assertTrue("the replacement returns on the equipment tick", g.frame().drawn(Orb.SPEC));
			g.specButtonShown(true);
			assertTrue(g.frame().drawn(Orb.SPEC));
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void hiddenSpecialRecoversDuringRapidSwapsAndAfterRelog()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "hideSpecWithoutSpecial", true));
		try
		{
			g.productionOrder = true;
			int[][] specials = {{ItemID.DRAGON_DAGGER, -1}, {ItemID.ABYSSAL_WHIP, ItemID.RONDACHE}, {ItemID.SOULREAPER, -1}};
			for (int[] gear : specials)
			{
				g.wear(-1, -1);
				assertFalse(g.frame().drawn(Orb.SPEC));
				g.wear(gear[0], gear[1]).specButtonShown(false);
				assertTrue("shown on the equipment frame", g.frame().drawn(Orb.SPEC));
				g.specButtonShown(true);
				assertTrue(g.frame().drawn(Orb.SPEC));
			}
			g.wear(ItemID.ABYSSAL_WHIP, -1);
			assertFalse(g.frame().drawn(Orb.SPEC));
			g.gameState(GameState.LOGIN_SCREEN).frame();
			g.gameState(GameState.LOGGED_IN);
			g.wear(ItemID.DRAGON_DAGGER, -1).specButtonShown(false);
			assertTrue("fresh equipment on relog", g.frame().drawn(Orb.SPEC));
		}
		finally
		{
			g.shutDown();
		}
	}

	/** Worn items not read yet (just after a login): the game's button alone never decides. */
	@Test
	public void withTheWornItemsNotReadYetTheButtonDoesNotDecide()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		g.wear(ItemID.DRAGON_DAGGER, -1);
		g.varp(net.runelite.api.gameval.VarPlayerID.SA_ATTACK, 1); // armed: the halo shows for a weapon with a special
		for (int i = 0; i < 10; i++)
		{
			g.frame();
		}
		assertTrue("the armed halo", g.lastState(Orb.SPEC).armedHalo);
		org.mockito.Mockito.when(g.client.getItemContainer(net.runelite.api.gameval.InventoryID.WORN)).thenReturn(null);
		g.specButtonShown(false);
		g.gameState(net.runelite.api.GameState.LOGGED_IN);
		for (int i = 0; i < 40; i++)
		{
			g.frame();
		}
		assertTrue("still the armed halo", g.lastState(Orb.SPEC).armedHalo);
	}

	/** The axe and the Rondache are never read as "none" from the button (StateBuilder keeps them as having a special too). */
	@Test
	public void theAxeAndTheRondacheStayUndimmedWithAHiddenButton()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		g.wear(ItemID.SOULREAPER, -1);
		g.specButtonShown(false);
		assertTrue("axe", undimmedAfter(g, 40));
		GameToScreen h = new GameToScreen(Cfg.preset(Preset.EVERYTHING));
		h.wear(-1, ItemID.RONDACHE);
		h.specButtonShown(false);
		assertTrue("rondache", undimmedAfter(h, 40));
	}
}
