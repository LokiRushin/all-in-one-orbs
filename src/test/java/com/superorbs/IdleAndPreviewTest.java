package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.*;
import com.superorbs.nativeorbs.Fake;
import java.util.EnumSet;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.*;
import net.runelite.api.gameval.*;
import net.runelite.api.widgets.Widget;
import org.junit.Test;

/** "Restore preview" in the client's order of events, and "Hide orbs when idle" under an open bank. */
public class IdleAndPreviewTest
{
	/**
	 * The client's own order in every client tick (ClientTick's javadoc; core Ground Items and Menu Entry Swapper read and
	 * change the finished entries in ClientTick): interface tick with MenuEntryAdded, ClientTick, PostMenuSort, frame.
	 */
	@Test
	public void theHoveredFoodIsStillKnownWhenTheFrameIsDrawn()
	{
		var g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "restorePreview", true));
		try
		{
			g.hp(50, 99).tick().frame();
			var shark = mock(Widget.class);
			when(shark.getItemId()).thenReturn(ItemID.SHARK);
			var e = mock(MenuEntry.class);
			when(e.getWidget()).thenReturn(shark);
			when(e.getParam1()).thenReturn(InterfaceID.Inventory.ITEMS);
			for (int i = 0; i < 3; i++)
			{
				g.plugin.onMenuEntryAdded(new MenuEntryAdded(e));
				g.plugin.onClientTick(new ClientTick());
				g.plugin.onPostMenuSort(new PostMenuSort());
				g.frame();
				assertTrue("the shark's 20 points show", g.lastState(Orb.HP).restoreFrom >= 0);
			}
			when(g.client.isMenuOpen()).thenReturn(true);
			for (int i = 0; i < 3; i++)
			{
				g.plugin.onClientTick(new ClientTick());
				g.frame();
				assertTrue("steady while its menu is open", g.lastState(Orb.HP).restoreFrom >= 0);
			}
			when(g.client.isMenuOpen()).thenReturn(false);
			g.plugin.onClientTick(new ClientTick());
			g.plugin.onPostMenuSort(new PostMenuSort());
			g.frame();
			assertTrue("gone with the pointer", Double.isNaN(g.lastState(Orb.HP).restoreFrom));
		}
		finally
		{
			g.shutDown();
		}
	}

	/** Out of combat every orb is hidden; opening a bank over their places must not bring up the game's own four. */
	@Test
	public void aBankOverHiddenOrbsShowsNoGameOrbs()
	{
		var g = GameToScreen.positioned(Cfg.with("hideWhenIdle", HideIdle.OUT_OF_COMBAT, "minimapToggleButton", false, "groupOrbs", true, "regenPotionReminder", true));
		try
		{
			g.keep = false;
			g.hp(99, 99).prayer(99, 99).energy(10000, false).spec(100).ticks(20);
			for (var o : g.overlays())
				o.setPreferredLocation(new java.awt.Point(300, 300));
			for (int i = 0; i < 40; i++)
				g.frame();
			var hp = g.frame().canvas.get(Orb.HP);
			assertEquals("hidden: no orb of either kind", EnumSet.noneOf(Orb.class), gameOrbs(g));
			when(g.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
			Fake modal = g.addWidget(InterfaceID.ToplevelOsrsStretch.MAINMODAL, 0, 0, 1200, 800);
			Fake bank = g.addWidget(modal, InterfaceID.Bankmain.UNIVERSE, hp.x - 20, hp.y - 20, 600, 500);
			when(modal.w.getNestedChildren()).thenReturn(new Widget[] {bank.w});
			for (int i = 0; i < 5; i++)
				g.frame();
			assertEquals("the bank is open: still nothing to tell", EnumSet.noneOf(Orb.class), gameOrbs(g));
			assertTrue("hidden for real: it takes no click", g.boxHidden(Orb.HP) && g.boxHidden(Orb.PRAYER));
			g.pray(net.runelite.api.Prayer.PIETY).hp(20, 99).tick().frame();
			assertEquals("low, and a prayer on: the game's own at home", EnumSet.of(Orb.HP, Orb.PRAYER), gameOrbs(g));
			g.pray().hp(99, 99).ticks(12).frame();
			assertEquals(EnumSet.noneOf(Orb.class), gameOrbs(g));
			g.carry(ItemID._3DOSE1PRAYER_REGENERATION).tick().frame();
			assertEquals("a reminder", EnumSet.of(Orb.PRAYER), gameOrbs(g));
			g.carry().tick().frame();
			when(modal.w.getNestedChildren()).thenReturn(new Widget[0]);
			for (int i = 0; i < 5; i++)
				g.frame();
			var f = g.frame();
			assertEquals("closed: our four again, placed", EnumSet.copyOf(Orb.STATUS_ORBS), f.painted);
			assertEquals(hp, f.canvas.get(Orb.HP));
		}
		finally
		{
			g.shutDown();
		}
	}

	private static GameToScreen idleUnderABank()
	{
		var g = GameToScreen.positioned(Cfg.with("hideWhenIdle", HideIdle.OUT_OF_COMBAT, "minimapToggleButton", false, "groupOrbs", true));
		g.keep = false;
		g.hp(99, 99).prayer(99, 99).energy(10000, false).spec(100).ticks(20);
		for (var o : g.overlays())
			o.setPreferredLocation(new java.awt.Point(300, 300));
		for (int i = 0; i < 40; i++)
			g.frame();
		var hp = g.frame().canvas.get(Orb.HP);
		when(g.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
		Fake modal = g.addWidget(InterfaceID.ToplevelOsrsStretch.MAINMODAL, 0, 0, 1200, 800);
		Fake bank = g.addWidget(modal, InterfaceID.Bankmain.UNIVERSE, hp.x - 20, hp.y - 20, 600, 500);
		when(modal.w.getNestedChildren()).thenReturn(new Widget[] {bank.w});
		for (int i = 0; i < 5; i++)
			g.frame();
		assertEquals(EnumSet.noneOf(Orb.class), gameOrbs(g));
		return g;
	}

	/** The client gives -1,-1 while the mouse is outside its window. */
	@Test
	public void theMouseOutsideTheWindowBringsNoOrbUpUnderABank()
	{
		var g = idleUnderABank();
		try
		{
			g.mouseAt(-1, -1, 0);
			assertEquals(EnumSet.noneOf(Orb.class), gameOrbs(g));
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void aFaultInOneHiddenOrbUnderABankLeavesTheOthersAlone()
	{
		var g = idleUnderABank();
		try
		{
			g.failState(Orb.HP);
			assertEquals(EnumSet.of(Orb.HP), gameOrbs(g));
		}
		finally
		{
			g.shutDown();
		}
	}

	/** Another character with fewer hitpoints has not lost any. */
	@Test
	public void aLoginIsNoLossOfHitpoints()
	{
		var g = GameToScreen.positioned(Cfg.with("hideWhenIdle", HideIdle.OUT_OF_COMBAT, "minimapToggleButton", false));
		try
		{
			g.hp(99, 99).prayer(99, 99).energy(10000, false).spec(100).ticks(20).frame();
			assertTrue(idle(g).contains(Orb.HP));
			g.gameState(net.runelite.api.GameState.LOGIN_SCREEN).frame();
			g.gameState(net.runelite.api.GameState.LOGGING_IN).hp(50, 60).gameState(net.runelite.api.GameState.LOGGED_IN).ticks(4).frame();
			assertTrue(idle(g).contains(Orb.PRAYER));
			assertTrue("hitpoints hide with the others", idle(g).contains(Orb.HP));
		}
		finally
		{
			g.shutDown();
		}
	}

	private static java.util.Set<?> idle(GameToScreen g)
	{
		return (java.util.Set<?>) g.get("idle");
	}

	private static EnumSet<Orb> gameOrbs(GameToScreen g)
	{
		var f = g.frame();
		var out = EnumSet.noneOf(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
			if (f.gameOrbVisible(o))
				out.add(o);
		return out;
	}
}
