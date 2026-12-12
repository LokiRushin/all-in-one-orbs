package com.superorbs.nativeorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.EnumSet;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import org.junit.Test;

public class GamePartsTest
{
	@Test
	public void gamePartsToggle()
	{
		Client client = mock(Client.class);
		Widget minimap = mock(Widget.class);
		Widget wiki = mock(Widget.class);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(minimap);
		when(client.getWidget(InterfaceID.Orbs.WIKI)).thenReturn(wiki);
		GameParts g = new GameParts(client);
		g.apply(EnumSet.of(GameParts.Part.MINIMAP));
		verify(minimap).setHidden(true);
		verify(wiki, never()).setHidden(true);
		g.apply(EnumSet.noneOf(GameParts.Part.class));
		verify(minimap).setHidden(false);
		g.apply(EnumSet.of(GameParts.Part.WIKI));
		g.restoreAll();
		verify(wiki).setHidden(false);
		verify(minimap, times(1)).setHidden(false);
	}

	@Test
	public void missingPartsAreSkipped()
	{
		GameParts g = new GameParts(mock(Client.class));
		g.apply(EnumSet.allOf(GameParts.Part.class));
		g.restoreAll();
	}

	@Test
	public void compassAndLogoutXHideAndRestore()
	{
		Client client = mock(Client.class);
		int[] ids = {InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6, InterfaceID.ToplevelOsrsStretch.COMPASSCLICK,
			InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, InterfaceID.ToplevelPreEoc.COMPASSCLICK,
			InterfaceID.ToplevelPreEoc.STONE10, InterfaceID.ToplevelPreEoc.ICON10};
		Widget[] w = new Widget[ids.length];
		for (int i = 0; i < ids.length; i++)
		{
			w[i] = mock(Widget.class);
			when(client.getWidget(ids[i])).thenReturn(w[i]);
		}
		GameParts g = new GameParts(client);
		g.apply(EnumSet.of(GameParts.Part.COMPASS));
		for (int i = 0; i < 4; i++)
		{
			verify(w[i]).setHidden(true);
		}
		verify(w[4], never()).setHidden(true);
		g.apply(EnumSet.of(GameParts.Part.LOGOUT_X));
		for (int i = 0; i < 4; i++)
		{
			verify(w[i]).setHidden(false);
		}
		verify(w[4]).setHidden(true);
		verify(w[5]).setHidden(true);
		g.restoreAll();
		verify(w[4]).setHidden(false);
		verify(w[5]).setHidden(false);
	}

	@Test
	public void aPartTheGameHadHiddenStaysHidden()
	{
		Client client = mock(Client.class);
		Widget compass = mock(Widget.class);
		when(compass.isSelfHidden()).thenReturn(true);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6)).thenReturn(compass);
		GameParts g = new GameParts(client);
		g.apply(EnumSet.of(GameParts.Part.COMPASS));
		g.restoreAll();
		verify(compass, never()).setHidden(false);
	}

	/** A widget mock whose hidden flag follows setHidden, like the game's. */
	private static Widget live(boolean hidden)
	{
		Widget w = mock(Widget.class);
		boolean[] h = {hidden};
		when(w.isSelfHidden()).thenAnswer(i -> h[0]);
		when(w.isHidden()).thenAnswer(i -> h[0]);
		org.mockito.Mockito.doAnswer(i ->
		{
			h[0] = i.getArgument(0);
			return w;
		}).when(w).setHidden(org.mockito.ArgumentMatchers.anyBoolean());
		return w;
	}

	/**
	 * Review 2 (release blocker), the game's later wish wins in both directions: a part the game showed while we held
	 * it (it was hidden when we took it) comes back shown; and while the game restricts the minimap (Barrows and the
	 * like: its minimap state is not 0) the minimap is never given back from a frame pass, only in the pre-layout hook
	 * where the game's layout runs right after.
	 */
	@Test
	public void restoreFollowsTheGameInBothDirections()
	{
		Client client = mock(Client.class);
		Widget wiki = live(true);
		when(client.getWidget(InterfaceID.Orbs.WIKI)).thenReturn(wiki);
		GameParts g = new GameParts(client);
		g.apply(EnumSet.of(GameParts.Part.WIKI));
		wiki.setHidden(false); // a game script shows it
		g.apply(EnumSet.of(GameParts.Part.WIKI)); // we hide it again and note the game now wants it shown
		assertTrue(wiki.isSelfHidden());
		g.apply(EnumSet.noneOf(GameParts.Part.class));
		assertFalse("the game's later wish wins", wiki.isSelfHidden());

		Widget minimap = live(false);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(minimap);
		boolean[] restricted = {false};
		g.gameMayHideMinimap(() -> restricted[0]);
		g.apply(EnumSet.of(GameParts.Part.MINIMAP));
		restricted[0] = true; // e.g. entering the Barrows crypt
		g.apply(EnumSet.noneOf(GameParts.Part.class));
		assertTrue("not given back from a frame pass while the game may hide it", minimap.isSelfHidden());
		// review 3: nor from a hand-back, a logout or a hop (restoreAll outside the layout hook)
		g.restoreAll();
		assertTrue("not given back outside the layout hook while the game may hide it", minimap.isSelfHidden());
		g.restoreBeforeLayout(); // pre-layout hook: the game's layout runs right after
		assertFalse(minimap.isSelfHidden());
		// with the game not restricting it, any restore gives it back
		restricted[0] = false;
		g.apply(EnumSet.of(GameParts.Part.MINIMAP));
		assertTrue(minimap.isSelfHidden());
		g.restoreAll();
		assertFalse(minimap.isSelfHidden());
	}

	/** Review 2: the record stays until setHidden succeeds, so a throwing setter is retried at the next restore. */
	@Test
	public void aFailedRestoreIsRetried()
	{
		Client client = mock(Client.class);
		Widget minimap = mock(Widget.class);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(minimap);
		GameParts g = new GameParts(client);
		g.apply(EnumSet.of(GameParts.Part.MINIMAP));
		org.mockito.Mockito.doThrow(new IllegalStateException("not now")).when(minimap).setHidden(false);
		g.restoreAll();
		org.mockito.Mockito.doReturn(minimap).when(minimap).setHidden(false);
		g.restoreAll();
		verify(minimap, times(2)).setHidden(false);
		g.restoreAll();
		verify(minimap, times(2)).setHidden(false);
	}

	@Test
	public void orbBoxesHideAndRestoreInBothGroups()
	{
		Client client = mock(Client.class);
		int[] ids = {InterfaceID.Orbs.ORB_HEALTH, InterfaceID.Orbs.ORB_PRAYER, InterfaceID.Orbs.ORB_RUNENERGY,
			InterfaceID.Orbs.ORB_SPECENERGY, InterfaceID.OrbsNomap.ORB_HEALTH, InterfaceID.OrbsNomap.ORB_PRAYER,
			InterfaceID.OrbsNomap.ORB_RUNENERGY, InterfaceID.OrbsNomap.ORB_SPECENERGY};
		Widget[] w = new Widget[ids.length];
		for (int i = 0; i < ids.length; i++)
		{
			w[i] = mock(Widget.class);
			when(client.getWidget(ids[i])).thenReturn(w[i]);
		}
		GameParts g = new GameParts(client);
		g.apply(EnumSet.of(GameParts.Part.ORB_BOXES));
		for (Widget x : w)
		{
			verify(x).setHidden(true);
		}
		g.restoreAll();
		for (Widget x : w)
		{
			verify(x).setHidden(false);
		}
	}

	/** Review 2, item 8: with nothing hidden and nothing to give back, a pass reads only the four minimap masks. */
	@Test
	public void anIdlePassReadsOnlyTheMinimapMasks()
	{
		Client client = mock(Client.class);
		Widget minimap = mock(Widget.class);
		Widget wiki = mock(Widget.class);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(minimap);
		when(client.getWidget(InterfaceID.Orbs.WIKI)).thenReturn(wiki);
		GameParts g = new GameParts(client);
		g.apply(java.util.EnumSet.noneOf(GameParts.Part.class));
		org.mockito.Mockito.verify(client, org.mockito.Mockito.times(4)).getWidget(org.mockito.ArgumentMatchers.anyInt());
		assertEquals(java.util.List.of(minimap), g.minimaps());
		// a part hidden and then given back: the full pass runs until nothing is left to give back
		g.apply(java.util.EnumSet.of(GameParts.Part.WIKI));
		org.mockito.Mockito.verify(wiki).setHidden(true);
		when(wiki.isSelfHidden()).thenReturn(true);
		g.apply(java.util.EnumSet.noneOf(GameParts.Part.class));
		org.mockito.Mockito.verify(wiki).setHidden(false);
		org.mockito.Mockito.clearInvocations(client);
		g.apply(java.util.EnumSet.noneOf(GameParts.Part.class));
		org.mockito.Mockito.verify(client, org.mockito.Mockito.times(4)).getWidget(org.mockito.ArgumentMatchers.anyInt());
	}
}
