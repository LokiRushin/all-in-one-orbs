package com.superorbs.prayer;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class ReminderRegionsTest
{
	@Test
	public void regionsRoundTrip()
	{
		String s = ReminderRegions.toggle("", 12850);
		s = ReminderRegions.toggle(s, 13106);
		s = ReminderRegions.toggle(s, 9999);
		assertEquals("12850,13106,9999", s);
		s = ReminderRegions.toggle(s, 9999);
		assertEquals("12850,13106", s);
		assertArrayEquals(new int[] {12850, 13106}, ReminderRegions.parse(s));
	}

	@Test
	public void junkIsSkippedNotFatal()
	{
		assertArrayEquals(new int[] {12850, 13106}, ReminderRegions.parse(" 12850 ,abc,,13106,12850,-4,99999999"));
		assertArrayEquals(new int[0], ReminderRegions.parse(null));
		assertArrayEquals(new int[0], ReminderRegions.parse("[12850]x"));
		assertEquals("a toggle on junk keeps the good ids", "12850,13106,4000", ReminderRegions.toggle("12850,zz,13106", 4000));
	}

	@Test
	public void containsCachesTheParsedList()
	{
		ReminderRegions r = new ReminderRegions();
		assertTrue(r.contains("12850,13106", 13106));
		assertFalse(r.contains("12850,13106", 1));
		assertFalse(r.contains("12850,13106", -1));
		assertFalse("changed list", r.contains("12850", 13106));
		assertFalse(r.contains(null, 12850));
	}

	@Test
	public void currentRegionFromThePlayer()
	{
		Client c = mock(Client.class);
		assertEquals("no player yet", -1, ReminderRegions.currentRegion(c));
		Player p = mock(Player.class);
		when(c.getLocalPlayer()).thenReturn(p);
		assertEquals("no location yet", -1, ReminderRegions.currentRegion(c));
		when(p.getWorldLocation()).thenReturn(new WorldPoint(3222, 3218, 0));
		assertEquals(12850, ReminderRegions.currentRegion(c));
	}

	@Test
	public void instanceGivesTheTemplateRegionOnEveryVisit()
	{
		// review M5: a boss room is an instance; its template region (Zulrah, 9007) must match on every visit
		Client c = mock(Client.class);
		Player p = mock(Player.class);
		when(c.getLocalPlayer()).thenReturn(p);
		net.runelite.api.WorldView wv = mock(net.runelite.api.WorldView.class);
		when(wv.getId()).thenReturn(-1);
		when(wv.isInstance()).thenReturn(true);
		when(wv.getPlane()).thenReturn(0);
		when(c.getWorldView(-1)).thenReturn(wv);
		int template = (35 * 8) << 14 | (47 * 8) << 3; // template chunk at region (35, 47), no rotation
		int[][][] chunks = new int[4][13][13];
		chunks[0][2][3] = template;
		chunks[0][7][8] = template;
		when(wv.getInstanceTemplateChunks()).thenReturn(chunks);
		// the dynamic instance coordinates differ per visit; the plain location would never match a saved region
		when(p.getWorldLocation()).thenReturn(new WorldPoint(9000, 9000, 0));
		net.runelite.api.coords.LocalPoint first = new net.runelite.api.coords.LocalPoint(20 * 128 + 64, 30 * 128 + 64, -1);
		net.runelite.api.coords.LocalPoint second = new net.runelite.api.coords.LocalPoint(60 * 128 + 64, 70 * 128 + 64, -1);
		when(p.getLocalLocation()).thenReturn(first);
		assertEquals(9007, ReminderRegions.currentRegion(c));
		when(p.getLocalLocation()).thenReturn(second);
		assertEquals("second visit, another spot in the scene", 9007, ReminderRegions.currentRegion(c));
	}

	@Test
	public void noWorldViewFallsBackToThePlainLocation()
	{
		Client c = mock(Client.class);
		Player p = mock(Player.class);
		when(c.getLocalPlayer()).thenReturn(p);
		when(p.getLocalLocation()).thenReturn(new net.runelite.api.coords.LocalPoint(64, 64, -1));
		when(p.getWorldLocation()).thenReturn(new WorldPoint(3222, 3218, 0));
		assertEquals("loading moment: no world view, the plain location", 12850, ReminderRegions.currentRegion(c));
	}
}
