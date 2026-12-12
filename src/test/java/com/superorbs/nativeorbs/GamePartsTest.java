package com.superorbs.nativeorbs;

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
}
