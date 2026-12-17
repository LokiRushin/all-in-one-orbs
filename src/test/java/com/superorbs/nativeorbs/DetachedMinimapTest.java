package com.superorbs.nativeorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.overlay.MinimapBlockOverlay;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import org.junit.Before;
import org.junit.Test;

/** The detached minimap block inside the native orbs' cycle, with widgets that behave like the game's. */
public class DetachedMinimapTest
{
	Client client;
	Fake root;
	/** the resizable minimap container (211x207 in the game) */
	Fake map;
	Fake mask;
	Fake compass;
	Fake orbsLayer;
	Fake hpBox;
	Fake hpButton;
	Fake worldMap;
	NativeOrbs n;
	DetachedMinimap b;
	MinimapBlockOverlay handle;

	@Before
	public void setUp()
	{
		client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getCanvasWidth()).thenReturn(1000);
		when(client.getCanvasHeight()).thenReturn(800);
		when(client.isResized()).thenReturn(true);
		root = new Fake(null, 0, 0, 1000, 800);
		map = new Fake(root, 789, 0, 211, 207);
		mask = new Fake(map, 840, 10, 152, 152);
		compass = new Fake(map, 800, 5, 35, 35);
		orbsLayer = new Fake(map, 789, 10, 207, 197);
		hpBox = new Fake(orbsLayer, 795, 50, 57, 34);
		hpButton = new Fake(hpBox, 797, 52, 30, 30);
		worldMap = new Fake(orbsLayer, 950, 160, 40, 40);
		root.children = new Widget[] {map.w};
		map.children = new Widget[] {mask.w, compass.w, orbsLayer.w};
		orbsLayer.children = new Widget[] {hpBox.w, worldMap.w};
		hpBox.children = new Widget[] {hpButton.w};
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(map.w);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP)).thenReturn(mask.w);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.COMPASSCLICK)).thenReturn(compass.w);
		when(client.getWidget(InterfaceID.Orbs.ORB_HEALTH)).thenReturn(hpBox.w);
		when(client.getWidget(InterfaceID.Orbs.HEALTHBUTTON)).thenReturn(hpButton.w);
		when(client.getWidget(InterfaceID.Orbs.ORB_WORLDMAP)).thenReturn(worldMap.w);
		n = new NativeOrbs(client);
		b = new DetachedMinimap(client);
		n.setDetachedMinimap(b);
		handle = new MinimapBlockOverlay(b::size);
		b.setHandle(handle);
		b.setWanted(true);
	}

	private void frame()
	{
		n.apply(Collections.<Orb, Rectangle>emptyMap(), EnumSet.noneOf(Orb.class));
	}

	/**
	 * What RuneLite does when the player Alt-drags the handle to a spot near the top-left (origin stays top-left, so
	 * the saved location is the canvas spot) and then draws it there. Drops elsewhere: {@code DetachedMinimapDragTest}.
	 */
	private void drag(int x, int y)
	{
		handle.setPreferredLocation(new Point(x, y));
		drawAt(x, y);
	}

	/** RuneLite's renderer: sets the bounds' location to the drawn (clamped, absolute) spot, then calls render. */
	private void drawAt(int x, int y)
	{
		handle.getBounds().setLocation(x, y);
		handle.render(null);
	}

	@Test
	public void detachedBlockReclaimsAShownContainerAndThenStopsWriting()
	{
		map.hidden = true;
		frame();
		frame();
		assertFalse(b.isApplied());
		assertNull("hidden: nothing to drag", b.shownAt());
		map.hidden = false;
		frame();
		assertFalse("never moved: the game's own minimap, not taken over", b.isApplied());
		assertEquals(new Rectangle(789, 0, 211, 207), b.shownAt());
		drag(100, 200);
		frame();
		assertEquals(100, map.canvasX());
		int before = WidgetWrites.count();
		frame();
		assertEquals(before, WidgetWrites.count());
	}

	@Test
	public void firstFrameKeepsTheBlockInTheGamesOwnPlace()
	{
		frame();
		assertEquals("handle starts on the block: no jump", new Point(789, 0), handle.getPreferredLocation());
		assertEquals(map.homeRelX, map.relX);
		assertEquals(map.homeRelY, map.relY);
		assertEquals(new Dimension(211, 207), b.size());
		assertEquals(new Dimension(211, 207), handle.render(null));
		// owner 2026-12-13 (the option is on by default now): a never-moved block is the game's own minimap, untouched
		assertFalse(b.isApplied());
		assertFalse("the game's own click flag", mask.noClickThrough);
		int before = WidgetWrites.count();
		frame();
		frame();
		assertEquals("never moved: not one widget write per frame", before, WidgetWrites.count());
		assertEquals(map.homeRelX, map.relX);
	}

	@Test
	public void followsTheHandleAndNothingClicksThrough()
	{
		frame();
		drag(100, 200);
		frame();
		assertEquals(100, map.canvasX());
		assertEquals(200, map.canvasY());
		assertEquals("minimap moves with the block", 151, mask.canvasX());
		assertEquals(210, mask.canvasY());
		assertEquals(261, worldMap.canvasX());
		assertTrue(mask.noClickThrough);
		assertTrue(compass.noClickThrough);
		assertTrue(worldMap.noClickThrough);
		// the next frames stay put (restored and placed again every time)
		frame();
		frame();
		assertEquals(100, map.canvasX());
		assertEquals(151, mask.canvasX());
	}

	@Test
	public void alternateGlobeAndExternalCompassTrackTheSameDragAcrossHideAndRebuild()
	{
		Fake separate = new Fake(root, 789, 0, 211, 207);
		Fake face = new Fake(separate, 800, 5, 35, 35);
		Fake globe = new Fake(separate, 950, 160, 40, 40);
		separate.children = new Widget[] {face.w, globe.w};
		root.children = new Widget[] {map.w, separate.w};
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6)).thenReturn(face.w);
		when(client.getWidget(InterfaceID.OrbsNomap.ORB_WORLDMAP)).thenReturn(globe.w);
		worldMap.hidden = true;
		GameParts parts = new GameParts(client);
		frame();
		for (int x : new int[] {100, 650, 210})
		{
			parts.apply(EnumSet.of(GameParts.Part.WORLD_MAP));
			drag(x, 200);
			frame();
			assertEquals(x + 11, face.canvasX());
			parts.apply(EnumSet.noneOf(GameParts.Part.class));
			frame();
			assertEquals(x + 11, face.canvasX());
			assertEquals(x + 161, globe.canvasX());
			assertEquals(360, globe.canvasY());
		}
		b.setWanted(false);
		for (int x : new int[] {650, 100})
		{
			b.setRuneLiteSpots(DetachedMinimap.SavedSpot.of(new Point(x, 200), null, null, null), null);
			frame();
			assertEquals(x + 11, face.canvasX());
			assertEquals(x + 161, globe.canvasX());
		}
		n.restoreAll();
		assertEquals(800, face.canvasX());
		assertEquals(950, globe.canvasX());
		assertEquals(211, separate.width);
		assertFalse(globe.noClickThrough);
		assertTrue(worldMap.hidden);
	}

	@Test
	public void turnedOffGoesBackAndGivesTheClickFlagsBack()
	{
		frame();
		drag(100, 200);
		frame();
		b.setWanted(false);
		frame();
		assertEquals(map.homeRelX, map.relX);
		assertEquals(map.homeRelY, map.relY);
		assertEquals(840, mask.canvasX());
		assertFalse(mask.noClickThrough);
		assertFalse(compass.noClickThrough);
		assertFalse(worldMap.noClickThrough);
		assertNull("handle disappears", b.size());
		assertNull(handle.render(null));
		assertFalse(b.isApplied());
	}

	@Test
	public void aClickFlagTheGameHadSetIsKept()
	{
		mask.noClickThrough = true;
		frame();
		drag(100, 200);
		frame();
		b.setWanted(false);
		frame();
		assertTrue(mask.noClickThrough);
		assertFalse(compass.noClickThrough);
	}

	@Test
	public void ringsKeepTheirOwnPlaceAndTheOrbFollowsItsRing()
	{
		Rectangle ring = new Rectangle(300, 300, 32, 32);
		Map<Orb, Rectangle> rings = Collections.singletonMap(Orb.HP, ring);
		n.apply(rings, EnumSet.of(Orb.HP));
		n.apply(rings, EnumSet.of(Orb.HP));
		Point home = n.homeCentre(Orb.HP);
		assertEquals(new Point(812, 67), home);
		drag(100, 200);
		n.apply(rings, EnumSet.of(Orb.HP));
		n.apply(rings, EnumSet.of(Orb.HP));
		assertEquals("a never-dragged ring does not follow the minimap", home, n.homeCentre(Orb.HP));
		// the orb's own click area still sits under its ring
		assertEquals(316, hpButton.canvasX() + 16); // the button is the 32 px face
		assertEquals(316, hpButton.canvasY() + 16);
		// the orbs' container was grown to the canvas; the block's parts kept their moved spots
		assertEquals(151, mask.canvasX());
		assertEquals(210, mask.canvasY());
		assertEquals(261, worldMap.canvasX());
		assertTrue(mask.noClickThrough);
		assertTrue(worldMap.noClickThrough);
		// the game's layout scripts see the game's own layout
		n.restoreLayout();
		assertEquals(map.homeRelX, map.relX);
		assertEquals(211, map.width);
		assertEquals(840, mask.canvasX());
		assertFalse(mask.noClickThrough);
		assertFalse(worldMap.noClickThrough);
		n.apply(rings, EnumSet.of(Orb.HP));
		assertEquals(151, mask.canvasX());
	}

	@Test
	public void aDraggedSpotIsKeptInsideTheWindow()
	{
		frame();
		drag(950, 700);
		frame();
		assertEquals(789, map.canvasX());
		assertEquals(593, map.canvasY());
		drag(-50, -50);
		frame();
		assertEquals(0, map.canvasX());
		assertEquals(0, map.canvasY());
	}

	@Test
	public void aNeverDraggedHandleFollowsTheGameWhenTheWindowIsResized()
	{
		frame();
		// the game lays the window out again: its own place moves
		map.homeRelX -= 100;
		map.relX -= 100;
		frame();
		assertEquals(new Point(689, 0), handle.getPreferredLocation());
		assertEquals(689, map.canvasX());
		// once dragged, a resize no longer moves it
		drag(300, 300);
		frame();
		map.homeRelX -= 50;
		frame();
		assertEquals(new Point(300, 300), handle.getPreferredLocation());
		assertEquals(300, map.canvasX());
	}

	@Test
	public void aPartTheGameKeepsOutsideTheContainerMovesTheSameAmount()
	{
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(map.w);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(mask.w);
		Fake stone = new Fake(root, 960, 0, 30, 30);
		Fake icon = new Fake(stone, 965, 5, 20, 20);
		stone.children = new Widget[] {icon.w};
		root.children = new Widget[] {map.w, stone.w};
		when(client.getWidget(InterfaceID.ToplevelPreEoc.STONE10)).thenReturn(stone.w);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.ICON10)).thenReturn(icon.w);
		frame();
		drag(589, 100);
		frame();
		assertEquals(760, stone.canvasX());
		assertEquals(100, stone.canvasY());
		assertEquals("the icon rides on its stone, not moved twice", 765, icon.canvasX());
		assertEquals(105, icon.canvasY());
		assertTrue(stone.noClickThrough);
		b.setWanted(false);
		frame();
		assertEquals(960, stone.canvasX());
		assertEquals(965, icon.canvasX());
		assertFalse(stone.noClickThrough);
	}

	@Test
	public void aLayoutSwitchPutsTheOldContainerBack()
	{
		frame();
		drag(100, 200);
		frame();
		// the new layout mounts the orbs interface in its own container
		Fake modernMap = new Fake(root, 700, 0, 211, 207);
		Fake modernWorldMap = new Fake(modernMap, 860, 160, 40, 40);
		modernMap.children = new Widget[] {modernWorldMap.w};
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(modernMap.w);
		when(client.getWidget(InterfaceID.Orbs.ORB_WORLDMAP)).thenReturn(modernWorldMap.w);
		frame();
		assertEquals("old container back in its place", map.homeRelX, map.relX);
		assertEquals(map.homeRelY, map.relY);
		assertEquals(840, mask.canvasX());
		assertFalse("old parts get their click flags back", mask.noClickThrough);
		assertFalse(worldMap.noClickThrough);
		assertEquals(100, modernMap.canvasX());
		assertEquals(200, modernMap.canvasY());
		assertEquals(260, modernWorldMap.canvasX());
		assertTrue(modernWorldMap.noClickThrough);
	}

	@Test
	public void hiddenMinimapStaysHiddenAndTheBlockStillMoves()
	{
		mask.hidden = true;
		frame();
		drag(100, 200);
		frame();
		assertTrue(mask.hidden);
		assertFalse("a hidden part is left alone", mask.noClickThrough);
		assertEquals(100, map.canvasX());
		assertTrue(compass.noClickThrough);
	}

	@Test
	public void resetPutsEverythingBackAndForgetsTheSize()
	{
		frame();
		drag(100, 200);
		frame();
		n.reset();
		assertEquals(map.homeRelX, map.relX);
		assertFalse(mask.noClickThrough);
		assertNull(b.size());
		assertFalse(b.isApplied());
	}

	@Test
	public void noContainerDoesNothing()
	{
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(null);
		frame();
		assertNull(b.size());
		assertFalse(b.isApplied());
		assertFalse(mask.noClickThrough);
	}

	@Test
	public void notLoggedInDoesNothing()
	{
		frame();
		drag(100, 200);
		frame();
		n.reset();
		when(client.getGameState()).thenReturn(GameState.LOADING);
		// called directly: NativeOrbs itself does nothing while not logged in
		b.restore();
		b.apply();
		assertEquals(map.homeRelX, map.relX);
		assertNull(b.size());
		assertFalse(b.isApplied());
		assertFalse(mask.noClickThrough);
	}

	@Test
	public void aNeverDraggedHandleStillFollowsTheGameAfterALoadingScreen()
	{
		frame();
		n.reset();
		map.homeRelX -= 100;
		map.relX -= 100;
		frame();
		assertEquals(new Point(689, 0), handle.getPreferredLocation());
		assertEquals("not forced to the old spot", map.homeRelX, map.relX);
	}

	@Test
	public void wantedOnlyInResizableWithTheMinimapShown()
	{
		assertTrue(DetachedMinimap.wantedFor(client, true));
		assertFalse("option off", DetachedMinimap.wantedFor(client, false));
		when(client.isResized()).thenReturn(false);
		assertFalse("fixed mode", DetachedMinimap.wantedFor(client, true));
		when(client.isResized()).thenReturn(true);
		when(client.getVarbitValue(VarbitID.MINIMAP_TOGGLE)).thenReturn(1);
		assertFalse("minimised minimap", DetachedMinimap.wantedFor(client, true));
	}

	@Test
	public void activeWhileDetachedSoTheCycleKeepsRunning()
	{
		assertFalse(n.isActive());
		frame();
		assertFalse("never moved: nothing of the game's is held", n.isActive());
		drag(100, 200);
		frame();
		assertTrue(n.isActive());
		b.setWanted(false);
		frame();
		assertFalse(n.isActive());
	}

	@Test
	public void runeLitesSavedSpotIsReadWithItsOwnOrigins()
	{
		Dimension real = new Dimension(1000, 800);
		assertEquals("the owner's spot: from the top-right", new Point(642, 146),
			DetachedMinimap.SavedSpot.of(new Point(-358, 146), "AUTO", "RIGHT", "TOP").at(real));
		assertEquals(new Point(10, 500), DetachedMinimap.SavedSpot.of(new Point(10, -300), "MANUAL", "LEFT", "BOTTOM").at(real));
		assertEquals(new Point(400, 350), DetachedMinimap.SavedSpot.of(new Point(-100, -50), "AUTO", "CENTER", "CENTER").at(real));
		assertEquals("no origin saved: RuneLite's top-left default", new Point(1029, 206),
			DetachedMinimap.SavedSpot.of(new Point(1029, 206), null, null, null).at(real));
		assertNull("tied to a widget: left alone", DetachedMinimap.SavedSpot.of(new Point(5, 5), "INVENTORY", "LEFT", "TOP").at(real));
		assertNull("side panel origin: left alone",
			DetachedMinimap.SavedSpot.of(new Point(5, 5), "AUTO", "HUD_CONTAINER_LEFT", "TOP").at(real));
		assertNull("never moved", DetachedMinimap.SavedSpot.of(null, "AUTO", "RIGHT", "TOP"));
	}

	@Test
	public void offWithRuneLitesOwnSpotOnlyTheContainerGoesThere()
	{
		b.setWanted(false);
		b.setRuneLiteSpots(DetachedMinimap.SavedSpot.of(new Point(500, 300), null, null, null), null);
		frame();
		assertEquals(500, map.canvasX());
		assertEquals(300, map.canvasY());
		assertEquals(551, mask.canvasX());
		assertNull("no handle while off", b.size());
		assertFalse("click flags are the game's", mask.noClickThrough);
		assertTrue("kept up every frame", n.isActive());
		frame();
		assertEquals(500, map.canvasX());
		// reset in RuneLite: the game's place
		b.setRuneLiteSpots(null, null);
		frame();
		assertEquals(map.homeRelX, map.relX);
		assertFalse(n.isActive());
	}

	@Test
	public void theOtherLayoutsSpotIsNotUsed()
	{
		b.setWanted(false);
		b.setRuneLiteSpots(null, DetachedMinimap.SavedSpot.of(new Point(500, 300), null, null, null));
		frame();
		assertEquals("classic container, modern spot: game's place", map.homeRelX, map.relX);
	}

	/**
	 * Fable review m10: only this layout's saved spot makes the block follow RuneLite (and the orbs' grow margin 0);
	 * a spot saved in the other layout does not.
	 */
	@Test
	public void followsRuneLiteOnlyForThisLayoutsSpot()
	{
		b.setWanted(false);
		b.setRuneLiteSpots(null, DetachedMinimap.SavedSpot.of(new Point(500, 300), null, null, null));
		assertFalse("classic layout, only a modern spot", b.followsRuneLite());
		b.setRuneLiteSpots(DetachedMinimap.SavedSpot.of(new Point(500, 300), null, null, null), null);
		assertTrue("classic layout, a classic spot", b.followsRuneLite());
		b.setWanted(true);
		assertFalse("detached by the plugin: the handle leads", b.followsRuneLite());
	}

	@Test
	public void switchedOnItStartsOnRuneLitesSpotButADraggedHandleWins()
	{
		b.setRuneLiteSpots(DetachedMinimap.SavedSpot.of(new Point(500, 300), null, null, null), null);
		frame();
		assertEquals(new Point(500, 300), handle.getPreferredLocation());
		assertEquals(500, map.canvasX());
		assertEquals(new Dimension(211, 207), b.size());
		drag(100, 200);
		frame();
		assertEquals(100, map.canvasX());
		frame();
		assertEquals(100, map.canvasX());
	}

	@Test
	public void theVarbitAndTheShownLayoutDisagreeingStillFindsTheMinimap()
	{
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		frame();
		assertEquals(new Dimension(211, 207), b.size());
		drag(100, 200);
		frame();
		assertEquals(100, map.canvasX());
		assertTrue(mask.noClickThrough);
	}

	@Test
	public void runeLitesSpotPastTheWindowEdgeIsKeptInside()
	{
		// saved in a bigger window
		b.setRuneLiteSpots(DetachedMinimap.SavedSpot.of(new Point(950, 700), null, null, null), null);
		b.setWanted(false);
		frame();
		assertEquals(new Point(789, 593), new Point(map.canvasX(), map.canvasY()));
		b.setWanted(true);
		frame();
		assertEquals(new Point(789, 593), handle.getPreferredLocation());
		assertEquals(new Point(789, 593), new Point(map.canvasX(), map.canvasY()));
	}
	/**
	 * Astra review 4: one widget that throws while the block is put back must not stop the rest (click flags, the
	 * other parts), and what failed is tried again next time.
	 */
	@Test
	public void aThrowingRestoreStillPutsTheRestBack()
	{
		frame();
		drag(100, 200);
		frame();
		assertTrue(mask.noClickThrough);
		boolean[] fail = {true};
		org.mockito.Mockito.doAnswer(i ->
		{
			int x = i.getArgument(0);
			int y = i.getArgument(1);
			if (x == -1 && y == -1)
			{
				if (fail[0])
				{
					throw new IllegalStateException("test: the container cannot be put back");
				}
				map.relX = map.homeRelX;
				map.relY = map.homeRelY;
			}
			else
			{
				map.relX = x;
				map.relY = y;
			}
			return null;
		}).when(map.w).setForcedPosition(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
		com.superorbs.Failsafe.quietly(b::restore);
		assertFalse("the minimap's own click flag is back", mask.noClickThrough);
		assertFalse("the compass's too", compass.noClickThrough);
		assertFalse("the globe's too", worldMap.noClickThrough);
		fail[0] = false;
		com.superorbs.Failsafe.quietly(b::restore);
		assertEquals("the container is put back on the retry", map.homeRelX, map.relX);
		assertEquals(map.homeRelY, map.relY);
	}

	/** Hotfix 2026-12-16: RuneLite's snap corner applies in resizable mode only; Fixed keeps the game's own minimap. */
	@Test
	public void aMovedSnapCornerIsIgnoredInFixedMode()
	{
		b.setWanted(false);
		b.setCorner(new Point(-300, 0));
		assertTrue("resizable: RuneLite places the container", b.followsRuneLite());
		when(client.isResized()).thenReturn(false);
		assertFalse("fixed: no corner", b.followsRuneLite());
		frame();
		assertEquals(map.homeRelX, map.relX);
		assertEquals(map.homeRelY, map.relY);
	}
}
