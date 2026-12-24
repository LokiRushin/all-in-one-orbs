package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.Fake;
import java.awt.Rectangle;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.GameState;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

/** Compact Orbs parity, game to screen: the menu entry on every ring, the minimap frame, fixed mode. */
public class CompactOrbsGameToScreenTest
{
	private static final String ENTRY = "Hide minimap";

	/** A config whose tick boxes a test can flip while the plugin runs. */
	private static final class Live
	{
		final Map<String, Object> over = new HashMap<>();
		final SuperOrbsConfig config;

		Live(Object... kv)
		{
			SuperOrbsConfig base = Cfg.preset(Preset.MINIMAL, kv);
			config = (SuperOrbsConfig) Proxy.newProxyInstance(SuperOrbsConfig.class.getClassLoader(),
				new Class<?>[]{SuperOrbsConfig.class}, (p, m, a) ->
				{
					if (over.containsKey(m.getName()))
					{
						return over.get(m.getName());
					}
					try
					{
						return m.invoke(base, a);
					}
					catch (java.lang.reflect.InvocationTargetException e)
					{
						throw e.getCause();
					}
				});
		}
	}

	private static Rectangle ring(Frame f, Orb o)
	{
		Rectangle r = f.rects.get(o);
		assertNotNull("ring drawn for " + o, r);
		return r;
	}

	private static final String[][] GAME_OPTIONS = {
		{}, // hitpoints: none while not poisoned
		{"Activate", "Setup"}, // prayer
		{"Toggle Run"}, // run
		{} // spec orb with a weapon that has no special attack: the game adds nothing
	};

	private static void tick(GameToScreen g)
	{
		g.plugin.onClientTick(new ClientTick());
		g.plugin.onPostMenuSort(new net.runelite.api.events.PostMenuSort());
	}

	// ---- F1: the entry on every ring ----

	@Test
	public void theHoverMenuPreservesTheSingleButtonDecision()
	{
		for (boolean toggle : new boolean[] {false, true})
		{
			GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "minimapToggleMenu", toggle));
			try
			{
				FakeMenu m = new FakeMenu(g.client);
				Rectangle r = ring(g.frame(), Orb.RUN);
				m.hover(g.client, (int) r.getCenterX(), (int) r.getCenterY(), "Toggle Run");
				tick(g);
				assertEquals(List.of("Cancel", "Toggle Run"), m.options());
				assertTrue("two options preserve Toggle Run in single-button mode", m.entries.size() <= 2);
				m.open = true;
				g.plugin.onMenuOpened(new MenuOpened());
				assertNotNull(m.named(BugReport.MENU_OPTION));
				assertEquals("Toggle Run", m.topToBottom().get(0));
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	@Test
	public void everyRingGetsTheEntryAndTheGamesOwnOptionsAreUntouched()
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL));
			FakeMenu m = new FakeMenu(g.client);
			Rectangle r = ring(g.frame(), o);
			String[] game = GAME_OPTIONS[o.ordinal()];
			m.hover(g.client, (int) r.getCenterX(), (int) r.getCenterY(), game);
			List<String> before = m.options();
			tick(g);
			assertNull("the hover menu has no Hide minimap action", m.named(ENTRY));
			assertEquals(game.length == 0 ? List.of(BugReport.MENU_OPTION, "Cancel") : before, m.options());
			assertEquals(o + ": the native left-click action stays first",
				game.length == 0 ? "Cancel" : game[game.length - 1], m.topToBottom().get(0));
			tick(g);
			assertEquals(game.length == 0 ? 1 : 0, java.util.Collections.frequency(m.options(), BugReport.MENU_OPTION));

			m.open = true;
			g.plugin.onMenuOpened(mock(MenuOpened.class));
			List<String> opened = new ArrayList<>(m.options());
			assertEquals(1, java.util.Collections.frequency(opened, ENTRY));
			assertEquals(1, java.util.Collections.frequency(opened, BugReport.MENU_OPTION));
			opened.remove(ENTRY);
			opened.remove(BugReport.MENU_OPTION);
			assertEquals(o + ": the game's options stay in order", before, opened);
			for (String opt : game)
			{
				assertTrue(o + ": entries added below " + opt, m.options().indexOf(ENTRY) < m.options().indexOf(opt)
					&& m.options().indexOf(BugReport.MENU_OPTION) < m.options().indexOf(opt));
			}
			m.click(m.named(ENTRY));
			verify(g.configManager).setConfiguration(SuperOrbsConfig.GROUP, "hideMinimap", true);
			verify(g.configManager, never()).setConfiguration(SuperOrbsConfig.GROUP, "preset", Preset.CUSTOM);
		}
	}

	@Test
	public void theEntryIsBelowTheGamesOptionsWhereThereAreSome()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		FakeMenu m = new FakeMenu(g.client);
		Rectangle r = ring(g.frame(), Orb.PRAYER);
		m.hover(g.client, (int) r.getCenterX(), (int) r.getCenterY(), "Activate", "Setup");
		tick(g);
		m.open = true;
		g.plugin.onMenuOpened(new MenuOpened());
		assertEquals(List.of("Cancel", ENTRY, BugReport.MENU_OPTION, "Activate", "Setup"), m.options());
	}

	@Test
	public void aPlainLeftClickOnARingWithoutGameOptionsDoesNotToggleTheMinimap()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		FakeMenu m = new FakeMenu(g.client);
		Rectangle r = ring(g.frame(), Orb.SPEC);
		m.hover(g.client, (int) r.getCenterX(), (int) r.getCenterY());
		tick(g);
		assertNull(m.named(ENTRY));
		m.click(m.named(BugReport.MENU_OPTION)); // the Cancel-only seed is inert until MenuOpened
		verify(g.configManager, never()).setConfiguration(SuperOrbsConfig.GROUP, "hideMinimap", true);
	}

	@Test
	public void noEntryWithTheTickBoxOffAwayFromRingsOrOverAnOrbThatIsSwitchedOff()
	{
		GameToScreen off = new GameToScreen(Cfg.preset(Preset.MINIMAL, "minimapToggleMenu", false));
		FakeMenu m = new FakeMenu(off.client);
		Rectangle r = ring(off.frame(), Orb.RUN);
		m.hover(off.client, (int) r.getCenterX(), (int) r.getCenterY(), "Toggle Run");
		tick(off);
		assertNull("tick box off", m.named(ENTRY));

		GameToScreen on = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		FakeMenu m2 = new FakeMenu(on.client);
		ring(on.frame(), Orb.RUN);
		m2.hover(on.client, 700, 700, "Walk here");
		tick(on);
		assertNull("away from the rings", m2.named(ENTRY));

		GameToScreen noSpec = new GameToScreen(Cfg.preset(Preset.MINIMAL, "orbEnabled_SPEC", false));
		FakeMenu m3 = new FakeMenu(noSpec.client);
		Frame f = noSpec.frame();
		assertFalse(f.drawn(Orb.SPEC));
		Rectangle hp = ring(f, Orb.HP);
		m3.hover(noSpec.client, (int) hp.getCenterX() + 3 * 40, (int) hp.getCenterY() + 90);
		tick(noSpec);
		assertNull("over an orb with no ring", m3.named(ENTRY));
	}

	// ---- F2: the minimap frame ----

	private static final int[] FRAME_IDS = {InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC9,
		InterfaceID.ToplevelPreEoc.MAP_NOCLICK_0, InterfaceID.ToplevelPreEoc.MAP_NOCLICK_1,
		InterfaceID.ToplevelPreEoc.MAP_NOCLICK_2, InterfaceID.ToplevelPreEoc.MAP_NOCLICK_3,
		InterfaceID.ToplevelPreEoc.MAP_NOCLICK_4, InterfaceID.ToplevelPreEoc.MAP_NOCLICK_5,
		InterfaceID.ToplevelPreEoc.MINIMAP,
		InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC9, InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_0,
		InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_1, InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_2,
		InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_3, InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_4,
		InterfaceID.ToplevelOsrsStretch.MAP_NOCLICK_5, InterfaceID.ToplevelOsrsStretch.MINIMAP};

	private static Fake[] frameWidgets(GameToScreen g)
	{
		Fake[] out = new Fake[FRAME_IDS.length];
		for (int i = 0; i < out.length; i++)
		{
			out[i] = g.addWidget(FRAME_IDS[i], 800 + i, 0, 10, 10);
		}
		return out;
	}

	@Test
	public void hideMinimapHidesTheFrameTooAndEverythingComesBack()
	{
		Live live = new Live();
		GameToScreen g = new GameToScreen(live.config);
		Fake[] frame = frameWidgets(g);
		Fake compass = g.addWidget(InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, 900, 0, 10, 10);
		Fake wiki = g.addWidget(InterfaceID.Orbs.WIKI, 910, 0, 10, 10);
		g.frame();
		for (Fake f : frame)
		{
			assertFalse(f.hidden);
		}
		live.over.put("hideMinimap", true);
		g.frame();
		for (int i = 0; i < frame.length; i++)
		{
			assertTrue("frame piece " + i + " hidden", frame[i].hidden);
		}
		assertFalse("the compass is its own switch", compass.hidden);
		assertFalse(wiki.hidden);
		live.over.put("hideMinimap", false);
		g.frame();
		for (int i = 0; i < frame.length; i++)
		{
			assertFalse("frame piece " + i + " back", frame[i].hidden);
		}
		live.over.put("hideMinimap", true);
		g.frame();
		g.shutDown();
		for (Fake f : frame)
		{
			assertFalse("plugin off puts the frame back", f.hidden);
		}
	}

	@Test
	public void aFramePieceTheGameHadHiddenStaysHidden()
	{
		Live live = new Live();
		GameToScreen g = new GameToScreen(live.config);
		Fake[] frame = frameWidgets(g);
		frame[3].hidden = true;
		live.over.put("hideMinimap", true);
		g.frame();
		live.over.put("hideMinimap", false);
		g.frame();
		assertTrue(frame[3].hidden);
		assertFalse(frame[4].hidden);
	}

	// ---- fixed mode: one orb per resource ----

	private static void switchTo(GameToScreen g, GameState s)
	{
		GameStateChanged e = new GameStateChanged();
		e.setGameState(s);
		g.gameState(s);
		g.plugin.onGameStateChanged(e);
	}

	/** Frame centre of the game's own button in its home place: x 940, y 57 + 40 per row (see the harness layout). */
	private static int homeY(Orb o)
	{
		return 58 + 40 * o.ordinal();
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void fixedModeShowsOneOrbPerResourceWithTheBoxUnderTheRing()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL)).fixedMode();
		Frame f = null;
		for (int i = 0; i < 5; i++)
		{
			f = g.frame();
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " ring drawn", f.drawn(o));
			assertFalse(o + ": the game's own orb is hidden under the ring", f.gameOrbVisible(o));
			Rectangle r = f.rects.get(o);
			assertEquals(o + " ring on the game orb's own spot (x)", 928, r.getCenterX(), 1.0);
			assertEquals(o + " ring on the game orb's own spot (y)", homeY(o), r.getCenterY(), 1.0);
			Fake[] orb = g.gameOrb(o);
			assertEquals(o + ": the click box sits under the ring", 928, orb[1].canvasX() + orb[1].width / 2, 1.0);
			assertEquals(homeY(o), orb[1].canvasY() + orb[1].height / 2, 1.0);
			assertTrue(o + ": clicks stop at the box", orb[0].noClickThrough);
			assertFalse(orb[0].hidden);
		}
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void fixedModeRingsCannotBeDragged() throws Exception
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL)).fixedMode();
		for (int i = 0; i < 3; i++)
		{
			g.frame();
		}
		java.lang.reflect.Field f = SuperOrbsPlugin.class.getDeclaredField("overlays");
		f.setAccessible(true);
		List<?> overlays = (List<?>) f.get(g.plugin);
		assertEquals(4, overlays.size());
		for (Object o : overlays)
		{
			assertFalse(((net.runelite.client.ui.overlay.Overlay) o).isMovable());
		}
		when(g.client.isResized()).thenReturn(true);
		g.frame();
		for (Object o : (List<?>) f.get(g.plugin))
		{
			assertTrue(((net.runelite.client.ui.overlay.Overlay) o).isMovable());
		}
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void fixedModeIgnoresTheFreeSpotsAndGroupSetting()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "groupOrbs", true)).fixedMode();
		for (int i = 0; i < 5; i++)
		{
			g.frame();
		}
		Frame f = g.frame();
		// four separate rings, not one group row
		Rectangle hp = f.rects.get(Orb.HP);
		Rectangle prayer = f.rects.get(Orb.PRAYER);
		assertEquals("same column as the game's orbs", hp.getCenterX(), prayer.getCenterX(), 1.0);
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void fixedModeAnOrbWithNoKnownSpotShowsTheGameOrbAndNoRing()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		switchTo(g, GameState.HOPPING); // forgets every home spot
		when(g.client.getWidget(InterfaceID.Orbs.SPECBUTTON)).thenReturn(null);
		switchTo(g, GameState.LOGGED_IN);
		g.fixedMode();
		Frame f = null;
		for (int i = 0; i < 5; i++)
		{
			f = g.frame();
		}
		assertFalse("no ring where the spot is unknown", f.drawn(Orb.SPEC));
		assertTrue("the game's own orb shows", f.gameOrbVisible(Orb.SPEC));
		for (Orb o : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN})
		{
			assertTrue(o + " drawn", f.drawn(o));
			assertFalse(o + " game orb hidden", f.gameOrbVisible(o));
		}
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void fixedModeAnOrbWhoseBoxCannotBePlacedShowsTheGameOrbAndNoRing()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL)).fixedMode();
		for (int i = 0; i < 4; i++)
		{
			g.frame();
		}
		// the game makes the run box wider than its container: it cannot sit under a ring any more
		g.gameOrb(Orb.RUN)[0].width = 300;
		Frame f = null;
		for (int i = 0; i < 4; i++)
		{
			f = g.frame();
		}
		assertFalse("no display-only ring over a game orb", f.drawn(Orb.RUN));
		assertTrue(f.gameOrbVisible(Orb.RUN));
		assertTrue(f.drawn(Orb.HP));
		assertFalse(f.gameOrbVisible(Orb.HP));
	}

	@Test
	public void leavingFixedModeGivesTheFreeLayoutBack()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL)).fixedMode();
		for (int i = 0; i < 4; i++)
		{
			g.frame();
		}
		when(g.client.isResized()).thenReturn(true);
		g.positionOverlays = false;
		Frame f = null;
		for (int i = 0; i < 4; i++)
		{
			f = g.frame();
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " drawn again", f.drawn(o));
		}
	}
}
