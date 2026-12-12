package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.superorbs.nativeorbs.Fake;
import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbBounds;
import com.superorbs.overlay.MinimapBlockOverlay;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

/** "Detached minimap" through the plugin: handle, every way back, hide options, RuneLite's own minimap overlays. */
public class DetachedMinimapWiringTest
{
	private Client client;
	private SuperOrbsConfig cfg;
	private OverlayManager om;
	private ConfigManager cm;
	private final List<Runnable> queued = new ArrayList<>();
	private Fake root;
	private Fake map;
	private Fake mask;
	private SuperOrbsPlugin p;
	/** RuneLite's own overlays as the overlay manager holds them */
	private final List<Overlay> managed = new ArrayList<>();
	private Overlay coreModern;
	private Overlay coreClassic;
	private boolean detached = true;

	private static void set(Object o, String name, Object v) throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, v);
	}

	private static Overlay named(String name)
	{
		return new Overlay()
		{
			@Override
			public String getName()
			{
				return name;
			}

			@Override
			public Dimension render(Graphics2D g)
			{
				return null;
			}
		};
	}

	@Before
	@SuppressWarnings("unchecked")
	public void setUp() throws Exception
	{
		cfg = mock(SuperOrbsConfig.class, org.mockito.Mockito.CALLS_REAL_METHODS);
		when(cfg.groupOrbs()).thenReturn(true);
		when(cfg.scalePercent()).thenReturn(100);
		when(cfg.gap()).thenReturn(8);
		when(cfg.order()).thenReturn("HP,PRAYER,RUN,SPEC");
		when(cfg.detachedMinimap()).thenAnswer(i -> detached);
		client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getCanvasWidth()).thenReturn(1000);
		when(client.getCanvasHeight()).thenReturn(800);
		when(client.isResized()).thenReturn(true);
		root = new Fake(null, 0, 0, 1000, 800);
		map = new Fake(root, 789, 0, 211, 207);
		mask = new Fake(map, 840, 10, 152, 152);
		root.children = new Widget[] {map.w};
		map.children = new Widget[] {mask.w};
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(map.w);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP)).thenReturn(mask.w);
		om = mock(OverlayManager.class);
		coreModern = named("RESIZABLE_MINIMAP_WIDGET");
		coreClassic = named("RESIZABLE_MINIMAP_STONES_WIDGET");
		managed.add(coreModern);
		managed.add(coreClassic);
		managed.add(named("SOMETHING_ELSE"));
		when(om.removeIf(any(Predicate.class))).thenAnswer(i -> managed.removeIf(i.getArgument(0)));
		when(om.add(any(Overlay.class))).thenAnswer(i -> managed.add(i.getArgument(0)));
		when(om.remove(any(Overlay.class))).thenAnswer(i -> managed.remove((Overlay) i.getArgument(0)));
		ClientThread clientThread = mock(ClientThread.class);
		org.mockito.Mockito.doAnswer(i ->
		{
			queued.add(i.getArgument(0));
			return null;
		}).when(clientThread).invokeLater(any(Runnable.class));
		cm = mock(ConfigManager.class);
		p = new SuperOrbsPlugin();
		set(p, "config", cfg);
		set(p, "overlayManager", om);
		set(p, "configManager", cm);
		set(p, "client", client);
		set(p, "clientThread", clientThread);
		p.startUp();
	}

	private MinimapBlockOverlay handle()
	{
		for (Overlay o : managed)
		{
			if (o instanceof MinimapBlockOverlay)
			{
				return (MinimapBlockOverlay) o;
			}
		}
		return null;
	}

	private void dragTo(int x, int y)
	{
		p.updateNativeWidgets();
		handle().setPreferredLocation(new Point(x, y));
		handle().getBounds().setLocation(x, y);
		handle().render(null);
		p.updateNativeWidgets();
	}

	private void assertHome()
	{
		assertEquals(map.homeRelX, map.relX);
		assertEquals(map.homeRelY, map.relY);
		assertFalse(mask.noClickThrough);
	}

	private void assertDetached()
	{
		assertEquals(100, map.canvasX());
		assertEquals(200, map.canvasY());
		assertTrue(mask.noClickThrough);
	}

	private static ConfigChanged change(String key)
	{
		ConfigChanged e = new ConfigChanged();
		e.setGroup(SuperOrbsConfig.GROUP);
		e.setKey(key);
		return e;
	}

	@Test
	public void theBlockFollowsTheHandleWithNoJumpOnFirstEnable()
	{
		assertNotNull("handle registered while the option is on", handle());
		p.updateNativeWidgets();
		assertEquals(new Point(789, 0), handle().getPreferredLocation());
		assertEquals(map.homeRelX, map.relX);
		assertTrue("nothing clicks through to the world", mask.noClickThrough);
		dragTo(100, 200);
		assertDetached();
	}

	@Test
	public void interfaceLayoutAndMinimapCustomizerBothReleaseTheDetachedMinimap()
	{
		net.runelite.client.plugins.PluginManager manager = mock(net.runelite.client.plugins.PluginManager.class);
		p.pluginManager = manager;
		for (String name : new String[] {"Interface Layout", "Minimap Customizer"})
		{
			net.runelite.client.plugins.Plugin other = mock(net.runelite.client.plugins.Plugin.class);
			when(other.getName()).thenReturn(name);
			when(manager.getPlugins()).thenReturn(List.of(other));
			dragTo(100, 200);
			assertDetached();
			when(manager.isPluginEnabled(other)).thenReturn(true);
			p.onPluginChanged(new net.runelite.client.events.PluginChanged(other, true));
			p.updateNativeWidgetsBetweenFrames();
			assertHome();
			assertEquals(null, handle());
			assertTrue(managed.contains(coreModern));
			assertTrue(managed.contains(coreClassic));

			map.relX = 555;
			map.relY = 31;
			p.updateNativeWidgets();
			assertEquals(555, map.relX);
			assertEquals(31, map.relY);
			map.relX = map.homeRelX;
			map.relY = map.homeRelY;
			when(manager.isPluginEnabled(other)).thenReturn(false);
			p.onPluginChanged(new net.runelite.client.events.PluginChanged(other, false));
			p.updateNativeWidgets();
			assertNotNull(handle());
		}
	}

	@Test
	public void savedDetachedMinimapFollowsItsCanvasOriginWithoutWaitingForTheHandleToRender()
	{
		Point saved = new Point(-260, 370);
		when(cm.getConfiguration("runelite", "SuperOrbsMinimap_preferredLocation", Point.class)).thenReturn(saved);
		when(cm.getConfiguration("runelite", "SuperOrbsMinimap_origin")).thenReturn("AUTO");
		when(cm.getConfiguration("runelite", "SuperOrbsMinimap_originX")).thenReturn("RIGHT");
		when(cm.getConfiguration("runelite", "SuperOrbsMinimap_originY")).thenReturn("TOP");
		handle().setPreferredLocation(saved);
		p.updateNativeWidgets();
		assertEquals(740, map.canvasX());
		assertEquals(370, map.canvasY());
		when(client.getRealDimensions()).thenReturn(new Dimension(730, 500));
		p.updateNativeWidgets();
		assertEquals(470, map.canvasX());
		assertEquals(293, map.canvasY());
		assertEquals(saved, handle().getPreferredLocation());
		when(client.getRealDimensions()).thenReturn(new Dimension(1000, 800));
		p.updateNativeWidgets();
		assertEquals(740, map.canvasX());
		assertEquals(370, map.canvasY());
		verify(cm, never()).setConfiguration(org.mockito.ArgumentMatchers.eq("superorbs"),
			org.mockito.ArgumentMatchers.eq("SuperOrbsMinimapCanvasAnchor"), org.mockito.ArgumentMatchers.anyString());
	}

	@Test
	public void theVisibleWorldMapGlobeFollowsTheDetachedBlockAndStaysOnCanvas()
	{
		Fake backing = new Fake(root, 965, 200, 30, 30);
		Fake globe = new Fake(root, 968, 203, 24, 24);
		root.children = new Widget[] {map.w, backing.w, globe.w};
		when(client.getWidget(InterfaceID.Orbs.WORLDMAP_BACKING)).thenReturn(backing.w);
		when(client.getWidget(InterfaceID.Orbs.WORLDMAP)).thenReturn(globe.w);
		dragTo(789, 593);
		assertEquals(map.canvasY() + 203, globe.canvasY());
		assertTrue(backing.canvasY() + backing.height <= 800);
		assertFalse(globe.hidden);

		when(cfg.hideWorldMap()).thenReturn(true);
		p.updateNativeWidgets();
		assertTrue(globe.hidden);
		assertTrue(backing.hidden);
		when(cfg.hideWorldMap()).thenReturn(false);
		p.updateNativeWidgets();
		assertFalse(globe.hidden);
		assertFalse(backing.hidden);
		assertTrue(backing.canvasY() + backing.height <= 800);
		p.shutDown();
		queued.forEach(Runnable::run);
		assertEquals(203, globe.canvasY());
	}

	@Test
	public void aReplacementRingDoesNotCoverTheNativeGlobe()
	{
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		game.productionOrder = true;
		game.overlays().stream().filter(o -> o instanceof OrbBounds).findFirst().get()
			.setPreferredLocation(new Point(80, 160));
		game.frame();
		java.awt.Rectangle ring = game.frame().canvas.get(Orb.HP);
		Fake globe = game.addWidget(InterfaceID.Orbs.WORLDMAP, ring.x, ring.y, 24, 24);
		GameToScreen.Frame frame = game.frame();
		assertFalse(globe.hidden);
		assertTrue("the HP orb is handed back", game.gameOrbVisibleNow(Orb.HP) && game.boxAtHome(Orb.HP));
		assertFalse("the globe remains clear of the HP ring", frame.drawn(Orb.HP));
		assertTrue("the other orbs stay available", frame.drawn(Orb.PRAYER));
	}

	@Test
	public void theHandleExistsOnlyWhileTheOptionIsOn() throws Exception
	{
		detached = false;
		p.onConfigChanged(change("detachedMinimap"));
		assertEquals(null, handle());
		detached = true;
		p.onConfigChanged(change("detachedMinimap"));
		assertNotNull(handle());
		p.onConfigChanged(change("detachedMinimap"));
		verify(om, times(2)).add(any(MinimapBlockOverlay.class));
	}

	@Test
	public void offByDefaultRegistersNothing() throws Exception
	{
		SuperOrbsConfig real = mock(SuperOrbsConfig.class, org.mockito.Mockito.CALLS_REAL_METHODS);
		assertFalse(real.detachedMinimap());
		OverlayManager om2 = mock(OverlayManager.class);
		SuperOrbsPlugin q = new SuperOrbsPlugin();
		set(q, "config", real);
		set(q, "overlayManager", om2);
		set(q, "configManager", cm);
		set(q, "client", client);
		q.startUp();
		verify(om2, never()).add(any(MinimapBlockOverlay.class));
		q.updateNativeWidgets();
		assertHome();
		verify(om2, never()).removeIf(any());
	}

	@Test
	public void optionOffPutsItBack()
	{
		dragTo(100, 200);
		detached = false;
		p.onConfigChanged(change("detachedMinimap"));
		p.updateNativeWidgets();
		assertHome();
		assertEquals(null, handle());
	}

	@Test
	public void fixedModePutsItBackAndResizableDetachesAgain()
	{
		dragTo(100, 200);
		when(client.isResized()).thenReturn(false);
		p.updateNativeWidgets();
		assertHome();
		when(client.isResized()).thenReturn(true);
		p.updateNativeWidgets();
		assertDetached();
	}

	@Test
	public void minimisedMinimapPutsItBack()
	{
		dragTo(100, 200);
		when(client.getVarbitValue(VarbitID.MINIMAP_TOGGLE)).thenReturn(1);
		p.updateNativeWidgets();
		assertHome();
	}

	@Test
	public void logoutPutsItBack()
	{
		dragTo(100, 200);
		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
		GameStateChanged e = new GameStateChanged();
		e.setGameState(GameState.LOGIN_SCREEN);
		p.onGameStateChanged(e);
		assertHome();
		// and back after logging in again, still where the player put it
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		p.updateNativeWidgets();
		assertDetached();
	}

	@Test
	public void aNeverDraggedBlockStillFollowsTheGameAfterALoadingScreen()
	{
		p.updateNativeWidgets();
		assertEquals(new Point(789, 0), handle().getPreferredLocation());
		when(client.getGameState()).thenReturn(GameState.LOADING);
		GameStateChanged e = new GameStateChanged();
		e.setGameState(GameState.LOADING);
		p.onGameStateChanged(e);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		map.homeRelX -= 100;
		map.relX -= 100;
		p.updateNativeWidgets();
		assertEquals(new Point(689, 0), handle().getPreferredLocation());
		assertEquals(map.homeRelX, map.relX);
	}

	@Test
	public void shutDownPutsItBackOnTheClientThread()
	{
		dragTo(100, 200);
		p.shutDown();
		assertDetached();
		assertEquals(1, queued.size());
		queued.get(0).run();
		assertHome();
		assertEquals(null, handle());
	}

	@Test
	public void theGamesLayoutScriptsSeeTheGamesLayout()
	{
		dragTo(100, 200);
		p.onScriptPreFired(new ScriptPreFired(907));
		assertHome();
		p.onScriptPostFired(new ScriptPostFired(907));
		assertDetached();
	}

	@Test
	public void hideMinimapAndTheToggleStillWorkOnTheBlock() throws Exception
	{
		dragTo(100, 200);
		when(cfg.hideMinimap()).thenReturn(true);
		p.updateNativeWidgets();
		assertTrue(mask.hidden);
		assertEquals(100, map.canvasX());
		when(cfg.hideMinimap()).thenReturn(false);
		p.updateNativeWidgets();
		assertFalse(mask.hidden);
		// the hotkey / menu flip writes the same setting
		org.mockito.Mockito.doAnswer(i ->
		{
			when(cfg.hideMinimap()).thenReturn((Boolean) i.getArgument(2));
			return null;
		}).when(cm).setConfiguration(org.mockito.ArgumentMatchers.eq(SuperOrbsConfig.GROUP),
			org.mockito.ArgumentMatchers.eq("hideMinimap"), any(Object.class));
		java.lang.reflect.Method flip = SuperOrbsPlugin.class.getDeclaredMethod("flipMinimap");
		flip.setAccessible(true);
		flip.invoke(p);
		p.updateNativeWidgets();
		assertTrue(mask.hidden);
		assertEquals(100, map.canvasX());
		assertEquals(200, map.canvasY());
	}

	@Test
	public void staysDetachedWhileTheSidePanelHidesTheOrbs()
	{
		when(cfg.hideWithSidePanel()).thenReturn(true);
		when(client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL)).thenReturn(3);
		// the side-panel rule is for the modern layout: its container ids
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(map.w);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(mask.w);
		dragTo(100, 200);
		when(client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL)).thenReturn(-1);
		p.updateNativeWidgets();
		p.updateNativeWidgets();
		assertDetached();
		p.onScriptPreFired(new ScriptPreFired(907));
		assertHome();
		p.onScriptPostFired(new ScriptPostFired(907));
		assertDetached();
	}

	@Test
	public void runeLitesOwnMinimapOverlaysAreTakenOutWhileDetachedAndPutBack()
	{
		p.updateNativeWidgets();
		assertFalse(managed.contains(coreModern));
		assertFalse(managed.contains(coreClassic));
		assertEquals(1, managed.stream().filter(o -> "SOMETHING_ELSE".equals(o.getName())).count());
		p.updateNativeWidgets();
		verify(om, times(1)).removeIf(any());
		// fixed mode: back
		when(client.isResized()).thenReturn(false);
		p.updateNativeWidgets();
		assertTrue(managed.contains(coreModern));
		assertTrue(managed.contains(coreClassic));
		when(client.isResized()).thenReturn(true);
		p.updateNativeWidgets();
		assertFalse(managed.contains(coreModern));
		// plugin stops: back
		p.shutDown();
		assertTrue(managed.contains(coreModern));
		assertTrue(managed.contains(coreClassic));
	}

	@Test
	public void runeLitesOwnMinimapOverlaysComeBackWhenTheOptionIsTurnedOff()
	{
		p.updateNativeWidgets();
		assertFalse(managed.contains(coreModern));
		detached = false;
		p.onConfigChanged(change("detachedMinimap"));
		p.updateNativeWidgets();
		assertTrue(managed.contains(coreModern));
		assertTrue(managed.contains(coreClassic));
	}
}
