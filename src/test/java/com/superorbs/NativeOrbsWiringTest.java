package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.overlay.OrbGroupOverlay;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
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
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Before;
import org.junit.Test;

public class NativeOrbsWiringTest
{
	private Client client;
	private SuperOrbsConfig cfg;
	private OverlayManager om;
	private ClientThread clientThread;
	private final List<Runnable> queued = new ArrayList<>();
	private Fake root;
	private Fake container;
	private Fake hpBox;
	private Fake hpButton;
	private SuperOrbsPlugin p;

	private static void set(Object o, String name, Object v) throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, v);
	}

	@Before
	public void setUp() throws Exception
	{
		cfg = mock(SuperOrbsConfig.class, org.mockito.Mockito.CALLS_REAL_METHODS);
		when(cfg.groupOrbs()).thenReturn(true);
		when(cfg.scalePercent()).thenReturn(100);
		when(cfg.gap()).thenReturn(8);
		when(cfg.orbEnabled_HP()).thenReturn(true);
		when(cfg.orbEnabled_PRAYER()).thenReturn(true);
		when(cfg.orbEnabled_RUN()).thenReturn(true);
		when(cfg.orbEnabled_SPEC()).thenReturn(true);
		when(cfg.order()).thenReturn("HP,PRAYER,RUN,SPEC");
		client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getCanvasWidth()).thenReturn(1000);
		when(client.getCanvasHeight()).thenReturn(800);
		when(client.isResized()).thenReturn(true);
		root = new Fake(null, 0, 0, 1000, 800);
		container = new Fake(root, 880, 20, 100, 100);
		hpBox = new Fake(container, 900, 40, 57, 34);
		hpButton = new Fake(hpBox, 902, 42, 30, 30);
		hpBox.children = new Widget[] {hpButton.w};
		container.children = new Widget[] {hpBox.w};
		when(client.getWidget(InterfaceID.Orbs.ORB_HEALTH)).thenReturn(hpBox.w);
		when(client.getWidget(InterfaceID.Orbs.HEALTHBUTTON)).thenReturn(hpButton.w);
		om = mock(OverlayManager.class);
		clientThread = mock(ClientThread.class);
		org.mockito.Mockito.doAnswer(i ->
		{
			queued.add(i.getArgument(0));
			return null;
		}).when(clientThread).invokeLater(org.mockito.ArgumentMatchers.any(Runnable.class));
		p = new SuperOrbsPlugin();
		set(p, "config", cfg);
		set(p, "overlayManager", om);
		set(p, "configManager", mock(ConfigManager.class));
		set(p, "client", client);
		set(p, "clientThread", clientThread);
		Injected.rest(p).startUp();
		onlyHpHasAState(p);
	}

	private static void onlyHpHasAState(SuperOrbsPlugin plugin) throws Exception
	{
		set(plugin, "stateSource", (com.superorbs.overlay.OrbStateSource) (orb, time) -> orb == Orb.HP
			? java.util.Optional.of(com.superorbs.render.OrbState.builder().orb(orb)
				.ringColour(java.awt.Color.RED).discColour(java.awt.Color.RED).text("1").build())
			: java.util.Optional.empty());
	}

	private OrbGroupOverlay overlay()
	{
		org.mockito.ArgumentCaptor<Overlay> cap = org.mockito.ArgumentCaptor.forClass(Overlay.class);
		// The ring, its two presentation fallbacks (on top; before RuneLite's tooltips, 2026-12-13), the hover box, the shield over RuneLite's grown minimap overlay and the
		// minimap's drag handle (Detached minimap is on by default since 2026-12-13).
		verify(om, org.mockito.Mockito.times(6)).add(cap.capture());
		assertEquals(1, cap.getAllValues().stream().filter(o -> o instanceof com.superorbs.overlay.MinimapBlockOverlay).count());
		assertEquals(1, cap.getAllValues().stream().filter(o -> o instanceof OrbGroupOverlay).count());
		assertEquals(1, cap.getAllValues().stream().filter(o -> o instanceof com.superorbs.overlay.OrbTooltips).count());
		return (OrbGroupOverlay) cap.getAllValues().stream().filter(o -> o instanceof OrbGroupOverlay).findFirst().get();
	}

	@Test
	public void firstFramePlacesRingsOnTheGamesOwnOrbAndLeavesNativeOrbsAlone()
	{
		OrbGroupOverlay ov = overlay();
		assertNull(ov.getPreferredLocation());
		p.updateNativeWidgets();
		assertNull("one sighting is not enough", ov.getPreferredLocation());
		p.updateNativeWidgets();
		assertNotNull(ov.getPreferredLocation());
		java.awt.Point off = ov.firstCentreOffset();
		assertEquals(917, ov.getPreferredLocation().x + off.x);
		assertEquals(57, ov.getPreferredLocation().y + off.y);
		// no rings drawn yet: the game's own orb is not made invisible
		assertEquals(0, hpBox.opacity);
		p.shutDown();
	}

	@Test
	public void m9DefaultFollowsTheNativeOrbButADraggedPositionWins()
	{
		OrbGroupOverlay ov = overlay();
		p.updateNativeWidgets();
		p.updateNativeWidgets();
		java.awt.Point first = ov.getPreferredLocation();
		// window resized: the game moves its orbs; the rings never dragged follow
		hpBox.relX -= 100;
		p.updateNativeWidgets();
		p.updateNativeWidgets();
		assertEquals(first.x - 100, ov.getPreferredLocation().x);
		// dragged by the player: RuneLite sets a new location, ours no longer moves it
		ov.setPreferredLocation(new java.awt.Point(5, 5));
		hpBox.relX -= 50;
		p.updateNativeWidgets();
		p.updateNativeWidgets();
		assertEquals(new java.awt.Point(5, 5), ov.getPreferredLocation());
	}

	@Test
	public void sixHideTogglesWireToTheirParts()
	{
		Fake[] parts = new Fake[6];
		int[] ids = {InterfaceID.ToplevelPreEoc.MINIMAP, InterfaceID.Orbs.XP_DROPS, InterfaceID.Orbs.ORB_WORLDMAP,
			InterfaceID.Orbs.ORB_STORE, InterfaceID.Orbs.ORB_CONTENTRECOM, InterfaceID.Orbs.WIKI};
		for (int i = 0; i < 6; i++)
		{
			parts[i] = new Fake(root, 10 * i, 0, 10, 10);
			when(client.getWidget(ids[i])).thenReturn(parts[i].w);
		}
		p.updateNativeWidgets();
		for (Fake f : parts)
		{
			assertFalse(f.hidden);
		}
		when(cfg.hideMinimap()).thenReturn(true);
		p.updateNativeWidgets();
		assertTrue(parts[0].hidden);
		assertFalse(parts[1].hidden);
		when(cfg.hideMinimap()).thenReturn(false);
		when(cfg.hideXpOrb()).thenReturn(true);
		p.updateNativeWidgets();
		assertFalse("feature disappears when its toggle is off", parts[0].hidden);
		assertTrue(parts[1].hidden);
		when(cfg.hideXpOrb()).thenReturn(false);
		when(cfg.hideWorldMap()).thenReturn(true);
		when(cfg.hideStore()).thenReturn(true);
		when(cfg.hideActivityAdviser()).thenReturn(true);
		when(cfg.hideWiki()).thenReturn(true);
		p.updateNativeWidgets();
		assertFalse(parts[1].hidden);
		for (int i = 2; i < 6; i++)
		{
			assertTrue("part " + i, parts[i].hidden);
		}
		when(cfg.hideWorldMap()).thenReturn(false);
		when(cfg.hideStore()).thenReturn(false);
		when(cfg.hideActivityAdviser()).thenReturn(false);
		when(cfg.hideWiki()).thenReturn(false);
		p.updateNativeWidgets();
		for (Fake f : parts)
		{
			assertFalse(f.hidden);
		}
	}

	@Test
	public void shutDownRestoresOnTheClientThread() throws Exception
	{
		OrbGroupOverlay ov = overlay();
		drawHpRing(p, ov);
		assertEquals(255, hpBox.opacity);
		assertTrue(hpBox.noClickThrough);
		p.shutDown();
		assertEquals("nothing happens off the client thread", 255, hpBox.opacity);
		assertEquals(1, queued.size());
		queued.get(0).run();
		assertEquals(0, hpBox.opacity);
		assertFalse(hpBox.noClickThrough);
		assertEquals(hpBox.homeRelX, hpBox.relX);
		assertEquals(100, container.width);
	}

	@Test
	public void c1LeavingLoggedInRestoresAndForgets()
	{
		p.updateNativeWidgets();
		p.updateNativeWidgets();
		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
		p.onGameStateChanged(new GameStateChanged());
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		// homes were forgotten: one sighting does not place again
		OrbGroupOverlay ov = overlay();
		ov.setPreferredLocation(null);
		p.updateNativeWidgets();
		assertNull(ov.getPreferredLocation());
	}

	@Test
	public void layoutScriptsAreBracketed()
	{
		p.updateNativeWidgets();
		p.updateNativeWidgets();
		p.onScriptPreFired(new ScriptPreFired(907));
		p.onScriptPostFired(new ScriptPostFired(907));
		// an unrelated script does nothing at all
		int mid = org.mockito.Mockito.mockingDetails(client).getInvocations().size();
		p.onScriptPostFired(new ScriptPostFired(1234));
		assertEquals(mid, org.mockito.Mockito.mockingDetails(client).getInvocations().size());
	}

	private void drawHpRing(SuperOrbsPlugin plugin, OrbGroupOverlay ov)
	{
		plugin.updateNativeWidgets();
		plugin.updateNativeWidgets();
		ov.setBounds(new java.awt.Rectangle(100, 100, 0, 0));
		java.awt.Graphics2D graphics = new java.awt.image.BufferedImage(400, 200,
			java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			ov.render(graphics);
			plugin.onBeforeRender(new net.runelite.api.events.BeforeRender());
			ov.render(graphics);
		}
		finally
		{
			graphics.dispose();
		}
	}

	@Test
	public void n1NestedLayoutScriptDoesNotRegrowUntilTheOuterOneEnds() throws Exception
	{
		OrbGroupOverlay ov = overlay();
		drawHpRing(p, ov);
		assertEquals(1128, container.width);
		p.onScriptPreFired(new ScriptPreFired(907));
		assertEquals("Pre restores", 100, container.width);
		p.onScriptPreFired(new ScriptPreFired(908));
		p.onScriptPostFired(new ScriptPostFired(908));
		assertEquals("inner script ended, outer still running", 100, container.width);
		p.onScriptPostFired(new ScriptPostFired(907));
		assertEquals("outer ended", 1128, container.width);
	}

	@Test
	public void n1PreHandlerRestoresLayoutAndParts() throws Exception
	{
		OrbGroupOverlay ov = overlay();
		Fake minimap = new Fake(root, 0, 0, 10, 10);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(minimap.w);
		when(cfg.hideMinimap()).thenReturn(true);
		drawHpRing(p, ov);
		assertTrue(minimap.hidden);
		assertEquals(1128, container.width);
		assertTrue(hpBox.noClickThrough);
		p.onScriptPreFired(new ScriptPreFired(907));
		assertFalse("part shown again for the game's script", minimap.hidden);
		assertEquals(100, container.width);
		assertEquals(hpBox.homeRelX, hpBox.relX);
		assertFalse(hpBox.noClickThrough);
		p.onScriptPostFired(new ScriptPostFired(907));
		assertTrue(minimap.hidden);
		assertEquals(1128, container.width);
	}

	@Test
	public void n5DefaultStillFollowsAfterALoadingScreen()
	{
		OrbGroupOverlay ov = overlay();
		p.updateNativeWidgets();
		p.updateNativeWidgets();
		java.awt.Point first = ov.getPreferredLocation();
		GameStateChanged loading = new GameStateChanged();
		loading.setGameState(GameState.LOADING);
		when(client.getGameState()).thenReturn(GameState.LOADING);
		p.onGameStateChanged(loading);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		hpBox.relX -= 100;
		for (int i = 0; i < 5; i++)
		{
			p.updateNativeWidgets();
		}
		assertEquals(first.x - 100, ov.getPreferredLocation().x);
	}

	/**
	 * Review 2, item 7 (Fable A4): a scene load (region border, teleport) keeps the widgets, so the orbs' homes stay
	 * known; clearing them made the game's orbs flash until each home was sighted twice. A hop still forgets them.
	 */
	@Test
	public void aSceneLoadKeepsTheHomesAHopForgetsThem() throws Exception
	{
		overlay();
		p.updateNativeWidgets();
		p.updateNativeWidgets();
		Field f = SuperOrbsPlugin.class.getDeclaredField("nativeOrbs");
		f.setAccessible(true);
		com.superorbs.nativeorbs.NativeOrbs n = (com.superorbs.nativeorbs.NativeOrbs) f.get(p);
		assertNotNull(n.homeCentre(Orb.HP));
		GameStateChanged change = new GameStateChanged();
		change.setGameState(GameState.LOADING);
		p.onGameStateChanged(change);
		assertNotNull("kept over a scene load", n.homeCentre(Orb.HP));
		change.setGameState(GameState.HOPPING);
		p.onGameStateChanged(change);
		assertNull("forgotten on a hop", n.homeCentre(Orb.HP));
	}

	@Test
	public void n3FirstCallDoesNotConfirmAHome() throws Exception
	{
		overlay();
		p.updateNativeWidgets();
		Field f = SuperOrbsPlugin.class.getDeclaredField("nativeOrbs");
		f.setAccessible(true);
		assertNull(((com.superorbs.nativeorbs.NativeOrbs) f.get(p)).homeCentre(Orb.HP));
	}

	@Test
	public void m5RebuiltOverlaysShowTheGameOrbsUntilTheNewRingsDrew() throws Exception
	{
		OrbGroupOverlay ov = overlay();
		drawHpRing(p, ov);
		assertEquals(255, hpBox.opacity);
		p.registerOverlays();
		p.updateNativeWidgets(); // places the new overlay
		// the new overlay has not drawn: no frame of "no orbs at all", ours or the game's
		for (int i = 0; i < 3; i++)
		{
			p.updateNativeWidgets();
			assertEquals("frame " + i, 0, hpBox.opacity);
		}
		p.onScriptPostFired(new ScriptPostFired(446));
		assertEquals(0, hpBox.opacity);
	}

	private int depth() throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField("layoutDepth");
		f.setAccessible(true);
		return f.getInt(p);
	}

	private com.superorbs.nativeorbs.NativeOrbs natives() throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField("nativeOrbs");
		f.setAccessible(true);
		return (com.superorbs.nativeorbs.NativeOrbs) f.get(p);
	}

	@Test
	public void r1LostPostIsHealedByTheNextFrame() throws Exception
	{
		OrbGroupOverlay ov = overlay();
		Fake minimap = new Fake(root, 0, 0, 10, 10);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(minimap.w);
		when(cfg.hideMinimap()).thenReturn(true);
		drawHpRing(p, ov);
		p.onScriptPreFired(new ScriptPreFired(907)); // its Post never comes
		assertEquals(100, container.width);
		assertFalse(minimap.hidden);
		p.onBeforeRender(null);
		assertEquals(0, depth());
		assertEquals(1128, container.width);
		assertTrue(minimap.hidden);
		assertTrue(hpBox.noClickThrough);
	}

	@Test
	public void r3aHomeFollowsOnTheFirstFrameAndTheOverlayOnTheSecondWhileRingsAreDrawn() throws Exception
	{
		OrbGroupOverlay ov = overlay();
		drawHpRing(p, ov);
		java.awt.Point before = natives().homeCentre(Orb.HP);
		java.awt.Point loc = ov.getPreferredLocation();
		p.onScriptPreFired(new ScriptPreFired(907));
		container.homeRelX -= 100;
		container.relX -= 100;
		p.onScriptPostFired(new ScriptPostFired(907)); // first sighting of the new home
		p.updateNativeWidgets(); // second sighting: the home follows
		assertEquals(before.x - 100, natives().homeCentre(Orb.HP).x);
		assertEquals(loc, ov.getPreferredLocation());
		p.updateNativeWidgets(); // and the overlay one frame later
		assertEquals(loc.x - 100, ov.getPreferredLocation().x);
	}

	@Test
	public void r3bEverySettingTheDefaultSpotDependsOnIsInTheKey()
	{
		java.awt.Point home = new java.awt.Point(10, 10);
		SuperOrbsPlugin.DefaultKey base = p.defaultKey(home);
		assertEquals(base, p.defaultKey(new java.awt.Point(10, 10)));
		assertFalse(base.equals(p.defaultKey(new java.awt.Point(11, 10))));
		when(cfg.scalePercent()).thenReturn(150);
		assertFalse("scale", base.equals(p.defaultKey(home)));
		when(cfg.scalePercent()).thenReturn(100);
		when(cfg.gap()).thenReturn(20);
		assertFalse("gap", base.equals(p.defaultKey(home)));
		when(cfg.gap()).thenReturn(8);
		when(cfg.order()).thenReturn("SPEC,RUN,PRAYER,HP");
		assertFalse("order", base.equals(p.defaultKey(home)));
		when(cfg.order()).thenReturn("HP,PRAYER,RUN,SPEC");
		when(cfg.arrangement()).thenReturn(com.superorbs.layout.Arrangement.COLUMN);
		assertFalse("arrangement", base.equals(p.defaultKey(home)));
		when(cfg.arrangement()).thenReturn(com.superorbs.layout.Arrangement.ROW);
		SuperOrbsPlugin.DefaultKey row = p.defaultKey(home);
		for (int i = 0; i < 4; i++)
		{
			SuperOrbsPlugin.DefaultKey before = p.defaultKey(home);
			switch (i)
			{
				case 0:
					when(cfg.orbEnabled_HP()).thenReturn(false);
					break;
				case 1:
					when(cfg.orbEnabled_PRAYER()).thenReturn(false);
					break;
				case 2:
					when(cfg.orbEnabled_RUN()).thenReturn(false);
					break;
				default:
					when(cfg.orbEnabled_SPEC()).thenReturn(false);
			}
			assertFalse("enabled flag " + i, before.equals(p.defaultKey(home)));
		}
		assertNotNull(row);
	}

	@Test
	public void r3cDepthIsResetByStartUpAndByLeavingLoggedIn() throws Exception
	{
		p.onScriptPreFired(new ScriptPreFired(907));
		assertEquals(1, depth());
		p.shutDown();
		queued.forEach(Runnable::run);
		Injected.rest(p).startUp();
		assertEquals(0, depth());
		p.onScriptPreFired(new ScriptPreFired(907));
		assertEquals(1, depth());
		GameStateChanged loading = new GameStateChanged();
		loading.setGameState(GameState.LOADING);
		when(client.getGameState()).thenReturn(GameState.LOADING);
		p.onGameStateChanged(loading);
		assertEquals(0, depth());
	}

	@Test
	public void r3dOrbUpdateScriptsDoNothingInsideALayoutScript() throws Exception
	{
		OrbGroupOverlay ov = overlay();
		drawHpRing(p, ov);
		p.onScriptPreFired(new ScriptPreFired(907));
		assertEquals(100, container.width);
		p.onScriptPostFired(new ScriptPostFired(446));
		assertEquals(100, container.width);
		p.onScriptPostFired(new ScriptPostFired(907));
		assertEquals(1128, container.width);
	}

	@Test
	public void r3eLayoutPostsNeverHideTheGameOrbsOfARingThatDidNotDraw() throws Exception
	{
		OrbGroupOverlay ov = overlay();
		drawHpRing(p, ov);
		p.registerOverlays();
		p.updateNativeWidgets();
		for (int i = 0; i < 6; i++)
		{
			p.onScriptPreFired(new ScriptPreFired(907));
			p.onScriptPostFired(new ScriptPostFired(907));
			assertEquals("post " + i, 0, hpBox.opacity);
		}
	}

	// ---- Task 7b: Compact Orbs parity -------------------------------------------------------------------------

	private Fake[] part(int... ids)
	{
		Fake[] f = new Fake[ids.length];
		for (int i = 0; i < ids.length; i++)
		{
			f[i] = new Fake(root, 10 * i, 300, 10, 10);
			when(client.getWidget(ids[i])).thenReturn(f[i].w);
		}
		return f;
	}

	private static void assertHidden(boolean want, Fake[] fs, String msg)
	{
		for (Fake f : fs)
		{
			assertEquals(msg, want, f.hidden);
		}
	}

	private static final int[] COMPASS_IDS = {InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6,
		InterfaceID.ToplevelOsrsStretch.COMPASSCLICK, InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6,
		InterfaceID.ToplevelPreEoc.COMPASSCLICK};
	private static final int[] LOGOUT_IDS = {InterfaceID.ToplevelPreEoc.STONE10, InterfaceID.ToplevelPreEoc.ICON10};

	@Test
	public void compassIsHiddenAndRestoredOnOffAndShutDown()
	{
		Fake[] compass = part(COMPASS_IDS);
		Fake[] other = part(InterfaceID.Orbs.WIKI);
		p.updateNativeWidgets();
		assertHidden(false, compass, "default");
		when(cfg.hideCompass()).thenReturn(true);
		p.updateNativeWidgets();
		assertHidden(true, compass, "on");
		assertHidden(false, other, "other parts untouched");
		when(cfg.hideCompass()).thenReturn(false);
		p.updateNativeWidgets();
		assertHidden(false, compass, "toggle off puts it back");
		when(cfg.hideCompass()).thenReturn(true);
		p.updateNativeWidgets();
		assertHidden(true, compass, "on again");
		p.shutDown();
		queued.get(0).run();
		assertHidden(false, compass, "plugin off puts it back");
	}

	@Test
	public void logoutXIsHiddenAndRestoredOnOffAndShutDown()
	{
		Fake[] x = part(LOGOUT_IDS);
		Fake[] compass = part(COMPASS_IDS);
		when(cfg.hideLogoutX()).thenReturn(true);
		p.updateNativeWidgets();
		assertHidden(true, x, "on");
		assertHidden(false, compass, "compass untouched");
		when(cfg.hideLogoutX()).thenReturn(false);
		p.updateNativeWidgets();
		assertHidden(false, x, "off");
		when(cfg.hideLogoutX()).thenReturn(true);
		p.updateNativeWidgets();
		p.shutDown();
		queued.get(0).run();
		assertHidden(false, x, "shutdown");
	}

	@Test
	public void hiddenWidgetsComeBackWhenTheGameLaysTheInterfaceOutAgain()
	{
		Fake[] x = part(LOGOUT_IDS);
		when(cfg.hideLogoutX()).thenReturn(true);
		p.updateNativeWidgets();
		p.onScriptPreFired(new ScriptPreFired(907));
		assertHidden(false, x, "put back before the layout script");
		p.onScriptPostFired(new ScriptPostFired(907));
		assertHidden(true, x, "hidden again after it");
	}

	private static final int[] BOX_IDS = {InterfaceID.Orbs.ORB_HEALTH, InterfaceID.Orbs.ORB_PRAYER,
		InterfaceID.Orbs.ORB_RUNENERGY, InterfaceID.Orbs.ORB_SPECENERGY};

	private void modernPanel(boolean modern, int panel)
	{
		when(cfg.hideWithSidePanel()).thenReturn(true);
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(modern ? 1 : 0);
		setPanel(panel);
	}

	private void setPanel(int panel)
	{
		when(client.getVarcIntValue(VarClientID.TOPLEVEL_PANEL)).thenReturn(panel);
	}

	/** A real close in normal play: hides on the very next frame. */
	private void settleClosed()
	{
		p.updateNativeWidgets();
	}

	private void state(GameState st)
	{
		when(client.getGameState()).thenReturn(st);
		GameStateChanged e = new GameStateChanged();
		e.setGameState(st);
		p.onGameStateChanged(e);
	}

	private void ticks(int n)
	{
		for (int i = 0; i < n; i++)
		{
			p.onGameTick(new net.runelite.api.events.GameTick());
		}
	}

	private boolean hiddenWithSidePanel()
	{
		try
		{
			Field f = SuperOrbsPlugin.class.getDeclaredField("hiddenWithSidePanel");
			f.setAccessible(true);
			return (boolean) f.get(p);
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
	}

	@Test
	public void sidePanelClosedHidesTheRingsAndTheGameOrbBoxesAndOpenPlacesThemAgain() throws Exception
	{
		modernPanel(true, 3);
		OrbGroupOverlay ov = overlay();
		drawHpRing(p, ov);
		assertEquals("placed while the panel is open", 255, hpBox.opacity);
		assertTrue(hpBox.noClickThrough);
		setPanel(-1);
		settleClosed();
		assertTrue("game orb box hidden: nothing shown, nothing clickable", hpBox.hidden);
		assertEquals("our changes are taken back", 0, hpBox.opacity);
		assertFalse(hpBox.noClickThrough);
		assertEquals(hpBox.homeRelX, hpBox.relX);
		assertEquals(100, container.width);
		// the overlays drew nothing while it was closed
		Field lb = com.superorbs.overlay.OrbBounds.class.getDeclaredField("lastBounds");
		lb.setAccessible(true);
		lb.set(ov, java.util.Collections.emptyMap());
		setPanel(3);
		p.updateNativeWidgets();
		assertFalse("box shown again", hpBox.hidden);
		drawHpRing(p, ov);
		assertEquals("placed again once the current ring is ready", 255, hpBox.opacity);
		assertTrue(hpBox.noClickThrough);
	}

	@Test
	public void gameOrbBoxesTheGameHadHiddenStayHidden()
	{
		modernPanel(true, 3);
		hpBox.hidden = true;
		setPanel(-1);
		settleClosed();
		setPanel(3);
		p.updateNativeWidgets();
		assertTrue(hpBox.hidden);
	}

	@Test
	public void unTickingOrFixedModeOrPluginOffBringTheGameOrbBoxesBack()
	{
		modernPanel(true, -1);
		settleClosed();
		assertTrue(hpBox.hidden);
		when(cfg.hideWithSidePanel()).thenReturn(false);
		p.updateNativeWidgets();
		assertFalse("untick", hpBox.hidden);
		when(cfg.hideWithSidePanel()).thenReturn(true);
		settleClosed();
		assertTrue(hpBox.hidden);
		when(client.isResized()).thenReturn(false);
		p.updateNativeWidgets();
		assertFalse("fixed mode", hpBox.hidden);
		when(client.isResized()).thenReturn(true);
		settleClosed();
		assertTrue(hpBox.hidden);
		p.shutDown();
		queued.get(queued.size() - 1).run();
		assertFalse("plugin stop", hpBox.hidden);
	}

	@Test
	public void aLayoutScriptTakesTheHideBackAndPutsItAgain()
	{
		modernPanel(true, -1);
		settleClosed();
		p.onScriptPreFired(new ScriptPreFired(907));
		assertFalse(hpBox.hidden);
		p.onScriptPostFired(new ScriptPostFired(907));
		assertTrue(hpBox.hidden);
	}

	@Test
	public void aRealCloseInNormalPlayHidesOnTheNextFrame()
	{
		modernPanel(true, 3);
		p.updateNativeWidgets();
		assertFalse(hiddenWithSidePanel());
		setPanel(-1);
		p.updateNativeWidgets();
		assertTrue(hiddenWithSidePanel());
		assertTrue(hpBox.hidden);
	}

	@Test
	public void aClosedFlagInTheGraceAfterAHopDoesNotDropTheRings()
	{
		modernPanel(true, 3);
		p.updateNativeWidgets();
		state(GameState.HOPPING);
		state(GameState.LOADING);
		state(GameState.LOGGED_IN);
		setPanel(-1);
		p.updateNativeWidgets();
		assertFalse("grace: flag not believed", hiddenWithSidePanel());
		assertFalse(hpBox.hidden);
		ticks(1);
		p.updateNativeWidgets();
		assertFalse("one tick is not enough", hiddenWithSidePanel());
		ticks(1);
		p.updateNativeWidgets();
		assertTrue("after the grace the flag counts", hiddenWithSidePanel());
		assertTrue(hpBox.hidden);
	}

	@Test
	public void flagSeenBeforeAHopDoesNotSurviveIt()
	{
		modernPanel(true, 3);
		p.updateNativeWidgets();
		setPanel(-1);
		p.updateNativeWidgets();
		assertTrue(hiddenWithSidePanel());
		state(GameState.HOPPING);
		assertFalse("reset on leaving the world", hiddenWithSidePanel());
		assertFalse("boxes given back first", hpBox.hidden);
		state(GameState.LOADING);
		state(GameState.LOGGED_IN);
		p.updateNativeWidgets();
		assertFalse("flag still -1 on the first frame back: not believed", hiddenWithSidePanel());
		assertFalse(hpBox.hidden);
	}

	@Test
	public void flagSeenBeforeALogoutDoesNotSurviveIt()
	{
		modernPanel(true, -1);
		p.updateNativeWidgets();
		assertTrue(hiddenWithSidePanel());
		state(GameState.LOGIN_SCREEN);
		assertFalse(hiddenWithSidePanel());
		assertFalse(hpBox.hidden);
		state(GameState.LOGGED_IN);
		p.updateNativeWidgets();
		assertFalse(hiddenWithSidePanel());
		ticks(2);
		p.updateNativeWidgets();
		assertTrue(hiddenWithSidePanel());
	}

	@Test
	public void aSceneLoadDoesNotStartTheGraceOrFlashTheRings()
	{
		modernPanel(true, -1);
		p.updateNativeWidgets();
		assertTrue(hiddenWithSidePanel());
		state(GameState.LOADING);
		state(GameState.LOGGED_IN);
		p.updateNativeWidgets();
		assertTrue("still away at once after a region load", hiddenWithSidePanel());
		assertTrue(hpBox.hidden);
	}

	@Test
	public void cutsceneIgnoresTheRule()
	{
		modernPanel(true, -1);
		when(client.getVarbitValue(VarbitID.CUTSCENE_STATUS)).thenReturn(1);
		settleClosed();
		assertFalse(hiddenWithSidePanel());
		assertFalse(hpBox.hidden);
	}

	@Test
	public void sidePanelClosedStopsTheOverlaysFromDrawing() throws Exception
	{
		modernPanel(true, 3);
		OrbGroupOverlay ov = overlay();
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(300, 300, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		drawHpRing(p, ov);
		assertFalse("draws while the panel is open", ov.lastBounds().isEmpty());
		setPanel(-1);
		settleClosed();
		ov.render(img.createGraphics());
		assertTrue("draws nothing while the panel is closed", ov.lastBounds().isEmpty());
		setPanel(3);
		drawHpRing(p, ov);
		assertFalse("draws again when it opens", ov.lastBounds().isEmpty());
	}

	@Test
	public void sidePanelRuleOnlyAppliesToResizableModernWhenTickedAndClosed() throws Exception
	{
		OrbGroupOverlay ov = overlay();
		drawHpRing(p, ov);
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		setPanel(-1);
		settleClosed();
		assertEquals("setting off", 255, hpBox.opacity);
		assertFalse(hiddenWithSidePanel());
		modernPanel(false, -1);
		settleClosed();
		assertEquals("classic resizable", 255, hpBox.opacity);
		assertFalse(hpBox.hidden);
		modernPanel(true, -1);
		when(client.isResized()).thenReturn(false);
		settleClosed();
		assertFalse("fixed mode: the rule is off", hiddenWithSidePanel());
		when(client.isResized()).thenReturn(true);
		settleClosed();
		assertTrue("modern, resizable, closed", hiddenWithSidePanel());
		assertTrue(hpBox.hidden);
	}

	private SuperOrbsPlugin plugin2(ConfigManager cm, net.runelite.client.input.KeyManager km) throws Exception
	{
		SuperOrbsPlugin q = new SuperOrbsPlugin();
		set(q, "config", cfg);
		set(q, "overlayManager", om);
		set(q, "configManager", cm);
		set(q, "client", client);
		set(q, "clientThread", clientThread);
		set(q, "keyManager", km);
		return q;
	}

	/** RuneLite fires ConfigChanged synchronously from setConfiguration. */
	private static void wireChangeEvents(ConfigManager cm, SuperOrbsPlugin q)
	{
		org.mockito.Mockito.doAnswer(i ->
		{
			net.runelite.client.events.ConfigChanged c = new net.runelite.client.events.ConfigChanged();
			c.setGroup(SuperOrbsConfig.GROUP);
			c.setKey(i.getArgument(1));
			c.setNewValue(String.valueOf((Object) i.getArgument(2)));
			q.onConfigChanged(c);
			return null;
		}).when(cm).setConfiguration(org.mockito.ArgumentMatchers.eq(SuperOrbsConfig.GROUP),
			org.mockito.ArgumentMatchers.eq("hideMinimap"), org.mockito.ArgumentMatchers.any(Object.class));
	}

	@Test
	public void hotkeyFlipsHideMinimapWithoutSwitchingThePreset() throws Exception
	{
		ConfigManager cm = mock(ConfigManager.class);
		net.runelite.client.input.KeyManager km = mock(net.runelite.client.input.KeyManager.class);
		SuperOrbsPlugin q = plugin2(cm, km);
		wireChangeEvents(cm, q);
		when(cfg.preset()).thenReturn(Preset.MINIMAL);
		when(cfg.minimapToggleKey()).thenReturn(new net.runelite.client.config.Keybind(java.awt.event.KeyEvent.VK_F9, 0));
		Injected.rest(q).startUp();
		org.mockito.ArgumentCaptor<net.runelite.client.input.KeyListener> l =
			org.mockito.ArgumentCaptor.forClass(net.runelite.client.input.KeyListener.class);
		verify(km, org.mockito.Mockito.times(2)).registerKeyListener(l.capture());
		net.runelite.client.input.KeyListener minimap = l.getAllValues().stream()
			.filter(listener -> listener != q.singleDrag().hotkey()).findFirst().orElseThrow();
		q.onClientTick(new net.runelite.api.events.ClientTick()); // samples the typing state (Fable review m7)
		minimap.keyPressed(new java.awt.event.KeyEvent(new javax.swing.JPanel(), java.awt.event.KeyEvent.KEY_PRESSED,
			0, 0, java.awt.event.KeyEvent.VK_F9, java.awt.event.KeyEvent.CHAR_UNDEFINED)
		{
			@Override
			public int getExtendedKeyCode()
			{
				return java.awt.event.KeyEvent.VK_F9;
			}
		});
		queued.get(queued.size() - 1).run();
		verify(cm).setConfiguration(SuperOrbsConfig.GROUP, "hideMinimap", true);
		verify(cm, org.mockito.Mockito.never()).setConfiguration(SuperOrbsConfig.GROUP, "preset", Preset.CUSTOM);
		q.shutDown();
		verify(km).unregisterKeyListener(minimap);
		verify(km).unregisterKeyListener(q.singleDrag().hotkey());
	}

	// the menu entry through the plugin

	private net.runelite.api.Menu menu;
	private net.runelite.api.MenuEntry created;
	private SuperOrbsPlugin menuPlugin;
	private ConfigManager menuCm;
	private OrbGroupOverlay menuOverlay;

	private void menuSetUp() throws Exception
	{
		menu = mock(net.runelite.api.Menu.class);
		created = mock(net.runelite.api.MenuEntry.class, org.mockito.Mockito.RETURNS_SELF);
		when(client.getMenu()).thenReturn(menu);
		net.runelite.api.MenuEntry opt = mock(net.runelite.api.MenuEntry.class);
		when(menu.getMenuEntries()).thenReturn(new net.runelite.api.MenuEntry[] {opt});
		when(menu.createMenuEntry(org.mockito.ArgumentMatchers.anyInt())).thenReturn(created);
		menuCm = mock(ConfigManager.class);
		when(cfg.preset()).thenReturn(Preset.MINIMAL);
		when(cfg.minimapToggleMenu()).thenReturn(true);
		p.shutDown();
		org.mockito.Mockito.reset(om);
		menuPlugin = plugin2(menuCm, null);
		wireChangeEvents(menuCm, menuPlugin);
		Injected.rest(menuPlugin).startUp();
		onlyHpHasAState(menuPlugin);
		org.mockito.ArgumentCaptor<Overlay> cap = org.mockito.ArgumentCaptor.forClass(Overlay.class);
		verify(om, org.mockito.Mockito.times(6)).add(cap.capture());
		assertEquals(1, cap.getAllValues().stream().filter(o -> o instanceof com.superorbs.overlay.MinimapBlockOverlay).count());
		assertEquals(1, cap.getAllValues().stream().filter(o -> o instanceof com.superorbs.overlay.OrbTooltips).count());
		menuOverlay = (OrbGroupOverlay) cap.getAllValues().stream().filter(o -> o instanceof OrbGroupOverlay).findFirst().get();
		drawHpRing(menuPlugin, menuOverlay);
		when(client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(125, 125));
	}

	private void openMenu()
	{
		menuPlugin.onMenuOpened(mock(net.runelite.api.events.MenuOpened.class));
	}

	@Test
	public void menuEntryThroughThePluginOverTheHpRingFlipsHideMinimapWithoutCustom() throws Exception
	{
		menuSetUp();
		openMenu();
		verify(menu, org.mockito.Mockito.atLeastOnce()).createMenuEntry(0);
		verify(created).setOption("Hide minimap");
		verify(created, org.mockito.Mockito.atLeastOnce()).setType(net.runelite.api.MenuAction.RUNELITE);
		@SuppressWarnings("unchecked")
		org.mockito.ArgumentCaptor<java.util.function.Consumer<net.runelite.api.MenuEntry>> click =
			org.mockito.ArgumentCaptor.forClass(java.util.function.Consumer.class);
		verify(created, org.mockito.Mockito.atLeastOnce()).onClick(click.capture());
		click.getValue().accept(created); // the last entry added is the minimap one (the bug report entry comes first)
		verify(menuCm).setConfiguration(SuperOrbsConfig.GROUP, "hideMinimap", true);
		verify(menuCm, org.mockito.Mockito.never()).setConfiguration(SuperOrbsConfig.GROUP, "preset", Preset.CUSTOM);
	}

	@Test
	public void menuEntryIsAbsentWithTheTickBoxOff() throws Exception
	{
		menuSetUp();
		when(cfg.minimapToggleMenu()).thenReturn(false);
		openMenu();
		verify(created, org.mockito.Mockito.never()).setOption("Hide minimap"); // our "Copy bug report" may still be added
	}

	@Test
	public void menuEntryIsAbsentOverAnOrbThatIsSwitchedOff() throws Exception
	{
		menuSetUp();
		// a switched-off orb has no ring: the overlay's rectangles are empty
		Field lb = com.superorbs.overlay.OrbBounds.class.getDeclaredField("lastBounds");
		lb.setAccessible(true);
		lb.set(menuOverlay, java.util.Collections.emptyMap());
		openMenu();
		verify(menu, org.mockito.Mockito.never()).createMenuEntry(org.mockito.ArgumentMatchers.anyInt());
	}

	@Test
	public void menuEntryIsAbsentWhileTheSidePanelHidesTheOrbs() throws Exception
	{
		menuSetUp();
		Field f = SuperOrbsPlugin.class.getDeclaredField("stateSource");
		f.setAccessible(true);
		f.set(menuPlugin, (com.superorbs.overlay.OrbStateSource) (o, t) -> java.util.Optional.of(
			com.superorbs.render.OrbState.builder().orb(o).fraction(0.5).ringColour(java.awt.Color.RED)
				.discColour(java.awt.Color.RED).build()));
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(300, 300, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		when(cfg.hideWithSidePanel()).thenReturn(true);
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		setPanel(3);
		menuPlugin.updateNativeWidgets();
		menuOverlay.render(img.createGraphics());
		java.awt.Rectangle ring = menuOverlay.lastBounds().get(Orb.HP);
		when(client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(ring.x + 5, ring.y + 5));
		openMenu();
		verify(menu, org.mockito.Mockito.atLeastOnce()).createMenuEntry(0);
		org.mockito.Mockito.clearInvocations(menu);
		setPanel(-1);
		menuPlugin.updateNativeWidgets();
		menuOverlay.render(img.createGraphics());
		openMenu();
		verify(menu, org.mockito.Mockito.never()).createMenuEntry(org.mockito.ArgumentMatchers.anyInt());
	}
}
