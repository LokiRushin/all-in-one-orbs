package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.overlay.MinimapBlockOverlay;
import com.superorbs.overlay.OrbGroupOverlay;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Before;
import org.junit.Test;
import static org.mockito.Mockito.verify;

/**
 * The owner's live profile (Task 7c live test): modern resizable layout, rings drawn away from the minimap (so the orb
 * code grows the minimap container), and RuneLite's own movable minimap moved to -358:146 from the top-right.
 * RuneLite's own minimap overlay is modelled as it renders (after our BeforeRender work): while it is registered and
 * has a saved spot it forces the container there, clamped into the parent, with the container's current size.
 */
public class DetachedMinimapLiveProfileTest
{
	private static final String CORE = "RESIZABLE_MINIMAP_WIDGET";
	/** where RuneLite's own minimap draws the container: 1000 - 358, 146 */
	private static final Point RUNELITE_SPOT = new Point(642, 146);

	private Client client;
	private SuperOrbsConfig cfg;
	private ConfigManager cm;
	private OverlayManager om;
	private Fake root;
	private Fake map;
	private Fake mask;
	private Fake hpBox;
	private SuperOrbsPlugin p;
	private static final String SNAP = "snapcorner_CANVAS_TOP_RIGHT_location";
	private Point corner;
	private final List<Overlay> managed = new ArrayList<>();
	private Overlay core;
	private boolean detached;
	/** RuneLite's saved spot for its modern minimap overlay (relative to the top-right), null = never moved */
	private Point saved = new Point(-358, 146);

	private static void set(Object o, String name, Object v) throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, v);
	}

	@Before
	@SuppressWarnings("unchecked")
	public void setUp() throws Exception
	{
		cfg = mock(SuperOrbsConfig.class, org.mockito.Mockito.CALLS_REAL_METHODS);
		when(cfg.groupOrbs()).thenReturn(true);
		when(cfg.scalePercent()).thenReturn(100);
		when(cfg.gap()).thenReturn(8);
		when(cfg.orbEnabled_HP()).thenReturn(true);
		when(cfg.order()).thenReturn("HP,PRAYER,RUN,SPEC");
		when(cfg.detachedMinimap()).thenAnswer(i -> detached);
		client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getCanvasWidth()).thenReturn(1000);
		when(client.getCanvasHeight()).thenReturn(800);
		when(client.getRealDimensions()).thenReturn(new Dimension(1000, 800));
		when(client.isResized()).thenReturn(true);
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		root = new Fake(null, 0, 0, 1000, 800);
		map = new Fake(root, 789, 0, 211, 207);
		mask = new Fake(map, 840, 10, 152, 152);
		hpBox = new Fake(map, 800, 40, 57, 34);
		Fake hpButton = new Fake(hpBox, 802, 42, 30, 30);
		hpBox.children = new Widget[] {hpButton.w};
		when(client.getWidget(InterfaceID.Orbs.HEALTHBUTTON)).thenReturn(hpButton.w);
		root.children = new Widget[] {map.w};
		map.children = new Widget[] {mask.w, hpBox.w};
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(map.w);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(mask.w);
		when(client.getWidget(InterfaceID.Orbs.ORB_HEALTH)).thenReturn(hpBox.w);
		cm = mock(ConfigManager.class);
		when(cm.getConfiguration(eq("runelite"), eq(CORE + "_preferredLocation"), eq(Point.class)))
			.thenAnswer(i -> saved);
		when(cm.getConfiguration("runelite", CORE + "_origin")).thenReturn("AUTO");
		when(cm.getConfiguration("runelite", CORE + "_originX")).thenReturn("RIGHT");
		when(cm.getConfiguration("runelite", CORE + "_originY")).thenReturn("TOP");
		om = mock(OverlayManager.class);
		when(cm.getConfiguration("runelite", SNAP, Point.class)).thenAnswer(i -> corner);
		core = named(CORE);
		managed.add(core);
		managed.add(named("RESIZABLE_MINIMAP_STONES_WIDGET"));
		when(om.removeIf(any(Predicate.class))).thenAnswer(i -> managed.removeIf(i.getArgument(0)));
		when(om.add(any(Overlay.class))).thenAnswer(i -> managed.add(i.getArgument(0)));
		when(om.remove(any(Overlay.class))).thenAnswer(i -> managed.remove((Overlay) i.getArgument(0)));
		p = new SuperOrbsPlugin();
		set(p, "config", cfg);
		set(p, "overlayManager", om);
		set(p, "configManager", cm);
		set(p, "client", client);
		set(p, "clientThread", mock(ClientThread.class));
		p.startUp();
		// the rings are drawn on the left of the screen: the orb code moves the game's HP orb there and grows the
		// minimap container (its ancestor) to the canvas
		OrbGroupOverlay rings = rings();
		rings.setPreferredLocation(new Point(300, 400));
		rings.setBounds(new Rectangle(300, 400, 0, 0));
		set(p, "stateSource", (com.superorbs.overlay.OrbStateSource) (orb, time) -> orb == Orb.HP
			? java.util.Optional.of(com.superorbs.render.OrbState.builder().orb(orb).text("1").build())
			: java.util.Optional.empty());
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

	private OrbGroupOverlay rings()
	{
		for (Overlay o : managed)
		{
			if (o instanceof OrbGroupOverlay)
			{
				return (OrbGroupOverlay) o;
			}
		}
		throw new AssertionError("no rings");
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

	/** One client frame: our BeforeRender work, then the overlays render (RuneLite's minimap overlay, our handle). */
	private void frame()
	{
		p.onBeforeRender(new net.runelite.api.events.BeforeRender());
		if (managed.contains(core) && (saved != null || corner != null))
		{
			// WidgetOverlays.WidgetOverlay.render with a saved spot: bounds = spot clamped into the parent with the
			// widget's current size, then the widget is forced there
			Rectangle parent = map.parent.w.getBounds();
			Point at = saved != null ? saved : new Point(corner.x - map.width, corner.y);
			int x = Math.max(parent.x, Math.min(1000 + at.x, parent.x + parent.width - map.width));
			int y = Math.max(parent.y, Math.min(at.y, parent.y + parent.height - map.height));
			map.w.setForcedPosition(x - parent.x, y - parent.y);
		}
		Graphics2D graphics = new java.awt.image.BufferedImage(1000, 800, java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			graphics.translate(300, 400);
			rings().render(graphics);
		}
		finally
		{
			graphics.dispose();
		}

		MinimapBlockOverlay h = handle();
		if (h != null)
		{
			// the renderer: a location set by code while the origin is the top-left is a canvas spot
			Point at = h.getPreferredLocation() == null ? new Point() : h.getPreferredLocation();
			h.getBounds().setLocation(at);
			Dimension d = h.render(null);
			h.getBounds().setSize(d == null ? new Dimension() : d);
		}
	}

	private void frames()
	{
		for (int i = 0; i < 4; i++)
		{
			frame();
		}
	}

	private static ConfigChanged change(String group, String key)
	{
		ConfigChanged e = new ConfigChanged();
		e.setGroup(group);
		e.setKey(key);
		return e;
	}

	private void assertMinimapAt(Point spot)
	{
		// the round map keeps its place inside the block
		assertEquals(new Point(spot.x + 51, spot.y + 10), new Point(mask.canvasX(), mask.canvasY()));
	}

	@Test
	public void ringsPlacedAndOptionOffTheMinimapStaysWhereRuneLitePutsIt()
	{
		frames();
		assertTrue("the orb code did grow the minimap container", map.width > 211);
		assertTrue("the game's HP orb is under the ring", hpBox.canvasX() < 400);
		assertMinimapAt(RUNELITE_SPOT);
		frame();
		assertMinimapAt(RUNELITE_SPOT);
		// the game's layout scripts still see the game's own layout
		p.onScriptPreFired(new ScriptPreFired(907));
		assertEquals(211, map.width);
		p.onScriptPostFired(new ScriptPostFired(907));
		assertMinimapAt(RUNELITE_SPOT);
	}

	@Test
	public void neverMovedInRuneLiteTheMinimapStaysInTheGamesPlace()
	{
		saved = null;
		p.onConfigChanged(change("runelite", CORE + "_preferredLocation"));
		frames();
		assertMinimapAt(new Point(789, 0));
	}

	@Test
	public void movedInRuneLiteWhileRunningIsFollowed()
	{
		saved = null;
		p.onConfigChanged(change("runelite", CORE + "_preferredLocation"));
		frames();
		saved = new Point(-358, 146);
		p.onConfigChanged(change("runelite", CORE + "_preferredLocation"));
		frames();
		assertMinimapAt(RUNELITE_SPOT);
	}

	@Test
	public void switchedOnLiveTheHandleIsThereWithinOneFrameAndStartsWhereTheMinimapIs()
	{
		saved = null; // review 2: detaching works while RuneLite's own minimap has no saved spot
		p.onConfigChanged(change("runelite", CORE + "_preferredLocation"));
		frames();
		assertNull(handle());
		detached = true;
		p.onConfigChanged(change(SuperOrbsConfig.GROUP, "detachedMinimap"));
		assertNotNull("handle registered", handle());
		frame();
		assertTrue("review 2: RuneLite's own minimap overlay stays", managed.contains(core));
		Rectangle b = handle().getBounds();
		assertEquals("the handle has the block's size (Alt shows its box)", new Dimension(211, 207), b.getSize());
		assertEquals("starts where the player sees the minimap: no jump", new Point(789, 0), b.getLocation());
		assertMinimapAt(new Point(789, 0));
		assertTrue("nothing clicks through to the world", mask.noClickThrough);
		// Alt-drag from the middle of the minimap
		handle().setPreferredLocation(new Point(100, 300));
		frames();
		assertMinimapAt(new Point(100, 300));
	}

	/**
	 * Review 2 (Plugin Hub: no changes to RuneLite's own overlays): RuneLite's movable minimap stays registered. With
	 * a saved spot it places the container every frame and wins, so a chat note says how to reset it; once reset, the
	 * detached block follows its own handle, and switched off again the game's own place is back.
	 */
	@Test
	public void switchedOffAgainRuneLitesSpotIsBack()
	{
		java.util.List<String> chat = chat();
		detached = true;
		p.onConfigChanged(change(SuperOrbsConfig.GROUP, "detachedMinimap"));
		frames();
		assertTrue(managed.contains(core));
		assertEquals(java.util.List.of(SuperOrbsPlugin.CORE_MINIMAP_NOTE), chat);
		handle().setPreferredLocation(new Point(100, 300));
		frames();
		assertMinimapAt(RUNELITE_SPOT); // detaching waits while RuneLite's spot is saved, as the note says
		saved = null; // the player resets RuneLite's minimap spot
		p.onConfigChanged(change("runelite", CORE + "_preferredLocation"));
		handle().setPreferredLocation(new Point(100, 300));
		frames();
		assertMinimapAt(new Point(100, 300));
		assertEquals("no second note while nothing is saved", 1, chat.size());
		detached = false;
		p.onConfigChanged(change(SuperOrbsConfig.GROUP, "detachedMinimap"));
		frames();
		assertTrue(managed.contains(core));
		assertMinimapAt(new Point(789, 0));
	}

	private java.util.List<String> chat()
	{
		java.util.List<String> chat = new java.util.ArrayList<>();
		when(client.addChatMessage(eq(net.runelite.api.ChatMessageType.GAMEMESSAGE), eq(""), any(String.class),
			org.mockito.ArgumentMatchers.isNull())).thenAnswer(call ->
			{
				chat.add(call.getArgument(2));
				return null;
			});
		return chat;
	}

	/**
	 * Review 3: only the current layout's RuneLite spot places this container (the modern layout here); a spot saved for
	 * the classic layout never makes detaching wait.
	 */
	@Test
	public void aSavedSpotOfTheOtherLayoutDoesNotMakeDetachingWait()
	{
		java.util.List<String> chat = chat();
		saved = null;
		when(cm.getConfiguration(eq("runelite"), eq("RESIZABLE_MINIMAP_STONES_WIDGET_preferredLocation"),
			eq(Point.class))).thenReturn(new Point(500, 300));
		p.onConfigChanged(change("runelite", "RESIZABLE_MINIMAP_STONES_WIDGET_preferredLocation"));
		detached = true;
		p.onConfigChanged(change(SuperOrbsConfig.GROUP, "detachedMinimap"));
		frames();
		assertMinimapAt(new Point(789, 0));
		assertEquals(java.util.List.of(), chat);
	}

	@Test
	public void aProfileSwitchReadsRuneLitesSpotAgain()
	{
		saved = null;
		p.onConfigChanged(change("runelite", CORE + "_preferredLocation"));
		frames();
		saved = new Point(-358, 146);
		p.onProfileChanged(new ProfileChanged());
		frames();
		assertMinimapAt(RUNELITE_SPOT);
	}

	@Test
	public void movedSnapCornerUsesTheNativeWidthEvenWhenTheContainerGrows()
	{
		saved = null;
		corner = new Point(-100, 62);
		p.onConfigChanged(change("runelite", CORE + "_preferredLocation"));
		p.onConfigChanged(change("runelite", SNAP));
		frames();
		assertTrue(map.width > 211);
		assertMinimapAt(new Point(689, 62));
		corner = new Point(-180, 80);
		p.onConfigChanged(change("runelite", SNAP));
		frames();
		assertMinimapAt(new Point(609, 80));
	}

	@Test
	public void failedCornerReloadIsMarkedBeforeItRunsAndNeverRetried()
	{
		corner = new Point(-900, 0);
		org.mockito.Mockito.doThrow(new IllegalStateException()).when(om).onProfileChanged(any(ProfileChanged.class));
		frames();
		var order = org.mockito.Mockito.inOrder(cm, om);
		order.verify(cm).setConfiguration(SuperOrbsConfig.GROUP, "minimapCornerChecked", "3");
		order.verify(om).onProfileChanged(any(ProfileChanged.class));
		verify(om).onProfileChanged(any(ProfileChanged.class));
	}

	@Test
	public void staleHandleCleanupLeavesLaterManualMovesAlone()
	{
		String handle = "CornerOverlay_CANVAS_TOP_RIGHT";
		when(cm.getConfiguration("runelite", handle + "_origin")).thenReturn("MANUAL");
		when(cm.getConfiguration("runelite", handle + "_originX")).thenReturn("RIGHT");
		when(cm.getConfiguration("runelite", handle + "_originY")).thenReturn("TOP");
		when(cm.getConfiguration("runelite", handle + "_preferredLocation")).thenReturn("-200:0");
		when(cm.getConfiguration(SuperOrbsConfig.GROUP, "minimapCornerChecked")).thenReturn("3");
		frames();
		verify(cm).setConfiguration(SuperOrbsConfig.GROUP, "minimapCornerChecked", "4");
		verify(cm).unsetConfiguration("runelite", handle + "_preferredLocation");
		when(cm.getConfiguration("runelite", handle + "_preferredLocation")).thenReturn("-300:0");
		when(cm.getConfiguration(SuperOrbsConfig.GROUP, "minimapCornerChecked")).thenReturn("4");
		p.onProfileChanged(new ProfileChanged());
		frames();
		verify(cm).unsetConfiguration("runelite", handle + "_preferredLocation");
	}

	@Test
	public void unreadableCornerStopsFrameChecks()
	{
		when(cm.getConfiguration("runelite", SNAP)).thenReturn("broken");
		org.mockito.Mockito.clearInvocations(cm); // exclude startup
		frames();
		verify(cm).getConfiguration("runelite", SNAP);
	}

	@Test
	public void repairWaitsForStableCanvasAndRespectsCheckedProfiles()
	{
		var messages = chat();
		saved = null;
		corner = new Point(-900, 0);
		org.mockito.Mockito.doAnswer(i -> corner = null).when(cm).unsetConfiguration("runelite", SNAP);
		p.onProfileChanged(new ProfileChanged());
		frame();
		assertTrue(messages.isEmpty());
		when(client.getRealDimensions()).thenReturn(new Dimension(1001, 800));
		frame();
		assertTrue(messages.isEmpty());
		frames();
		assertEquals(1, messages.size());
		assertMinimapAt(new Point(789, 0));
		assertTrue(messages.get(0).contains("moved the minimap corner back"));
		org.mockito.Mockito.verify(cm).setConfiguration("runelite", SNAP, "0:0");
		org.mockito.Mockito.verify(cm).unsetConfiguration("runelite", SNAP);
		org.mockito.Mockito.verify(cm).setConfiguration(SuperOrbsConfig.GROUP, "minimapCornerChecked", "3");
		// A deliberate move after repair survives the next profile load.
		corner = new Point(-700, 0);
		when(cm.getConfiguration(SuperOrbsConfig.GROUP, "minimapCornerChecked")).thenReturn("3");
		p.onProfileChanged(new ProfileChanged());
		frames();
		assertEquals(1, messages.size());
		assertMinimapAt(new Point(90, 0));
	}
}
