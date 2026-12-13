package com.superorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.Fake;
import java.awt.Canvas;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

/**
 * Review 2, item 4 (Fable A1): the rings draw above the game's widgets, so an interface opened over one (bank, Grand
 * Exchange, world map) was painted over and its clicks swallowed. A ring under an open interface is not drawn and its
 * click guard lets go; the game's orb shows at home meanwhile, as without the plugin.
 */
public class CoveredByInterfaceTest
{
	private static final Canvas SOURCE = new Canvas();

	private static MouseEvent press(int x, int y)
	{
		return new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
	}

	@Test
	public void aRingUnderAnOpenInterfaceIsNotDrawnAndLetsItsClicksThrough()
	{
		for (boolean grouped : new boolean[]{false, true})
		{
			GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", grouped));
			try
			{
				GameToScreen.Frame f = null;
				for (int i = 0; i < 5; i++)
				{
					f = g.frame();
				}
				// moved away from the game's orbs (as a drag leaves it), over where the bank will open
				for (net.runelite.client.ui.overlay.Overlay o : g.overlays())
				{
					if (o instanceof com.superorbs.overlay.OrbBounds && ((com.superorbs.overlay.OrbBounds) o).anchorOrb() == Orb.HP)
					{
						o.setPreferredLocation(new java.awt.Point(300, 300));
						if (o instanceof com.superorbs.overlay.SingleOrbOverlay)
						{
							((com.superorbs.overlay.SingleOrbOverlay) o).saveDrag(new java.awt.Point(330, 330), g.canvasW, g.canvasH);
						}
					}
				}
				for (int i = 0; i < 30; i++)
				{
					f = g.frame();
				}
				Rectangle hp = f.canvas.get(Orb.HP);
				assertNotNull(grouped + ": HP drawn", hp);
				when(g.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
				Fake modal = g.addWidget(InterfaceID.ToplevelOsrsStretch.MAINMODAL, 0, 0, 1200, 800);
				when(modal.w.getNestedChildren()).thenReturn(new Widget[0]);
				for (int i = 0; i < 3; i++)
				{
					f = g.frame();
				}
				assertTrue(grouped + ": an empty modal layer covers nothing", f.drawn(Orb.HP));
				// the bank opens over the HP ring
				Fake bank = g.addWidget(modal, InterfaceID.Bankmain.UNIVERSE, hp.x - 20, hp.y - 20, 300, 200);
				when(modal.w.getNestedChildren()).thenReturn(new Widget[]{bank.w});
				for (int i = 0; i < 3; i++)
				{
					f = g.frame();
				}
				assertFalse(grouped + ": not drawn over the bank", f.drawn(Orb.HP));
				// review 3: the game's orb goes home, never to the ring's (last free) spot inside the bank
				Rectangle box = g.gameOrb(Orb.HP)[0].w.getBounds();
				assertTrue("game HP visible again", f.gameOrbVisible(Orb.HP));
				assertTrue("settled bank layout", g.plugin.frameWrites == 0);
				Rectangle bankAt = bank.w.getBounds();
				assertFalse(grouped + ": game orb " + box + " inside the bank " + bankAt, bankAt.intersects(box));
				int x = (int) hp.getCenterX();
				int y = (int) hp.getCenterY();
				assertFalse(grouped + ": the bank gets the press", g.plugin.clickGuard().mousePressed(press(x, y)).isConsumed());
				// closed again: the ring comes back
				when(modal.w.getNestedChildren()).thenReturn(new Widget[0]);
				for (int i = 0; i < 40; i++)
				{
					f = g.frame();
				}
				assertTrue(grouped + ": back once the bank closed", f.drawn(Orb.HP));
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	/** Review 3: the world map mounts on the floater layer (161.18), not the main modal one; it covers rings too. */
	@Test
	public void theWorldMapOnTheFloaterLayerCoversARing()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false));
		try
		{
			GameToScreen.Frame f = null;
			for (int i = 0; i < 30; i++)
			{
				f = g.frame();
			}
			Rectangle hp = f.canvas.get(Orb.HP);
			assertNotNull(hp);
			when(g.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
			Fake floater = g.addWidget(InterfaceID.ToplevelOsrsStretch.FLOATER, 0, 0, 1000, 800);
			Fake map = g.addWidget(floater, InterfaceID.Worldmap.UNIVERSE, 0, 0, 1000, 800);
			when(map.w.getId()).thenReturn(InterfaceID.Worldmap.UNIVERSE);
			// the full-screen map: its window fills the screen
			g.addWidget(map, InterfaceID.Worldmap.WINDOW, 0, 0, 1000, 800);
			when(floater.w.getNestedChildren()).thenReturn(new Widget[]{map.w});
			for (int i = 0; i < 3; i++)
			{
				f = g.frame();
			}
			assertFalse("not drawn over the world map", f.drawn(Orb.HP));
		}
		finally
		{
			g.shutDown();
		}
	}

	/**
	 * Tester 2026-12-12 (clip F): the floating world map is a window inside a root that fills the floater layer. A map
	 * window away from the orbs leaves every ring drawn and in place, the game's orbs hidden, nothing rewritten.
	 */
	@Test
	public void aFloatingWorldMapAwayFromTheOrbsLeavesThemPut()
	{
		for (boolean grouped : new boolean[]{false, true})
		{
			GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", grouped));
			try
			{
				GameToScreen.Frame f = null;
				for (int i = 0; i < 30; i++)
				{
					f = g.frame();
				}
				java.util.Map<Orb, Rectangle> before = new java.util.EnumMap<>(f.canvas);
				assertTrue(grouped + ": rings drawn", before.size() >= 3);
				when(g.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
				Fake floater = g.addWidget(InterfaceID.ToplevelOsrsStretch.FLOATER, 0, 0, 1000, 800);
				Fake map = g.addWidget(floater, InterfaceID.Worldmap.UNIVERSE, 0, 0, 1000, 800);
				when(map.w.getId()).thenReturn(InterfaceID.Worldmap.UNIVERSE);
				Fake window = g.addWidget(map, InterfaceID.Worldmap.WINDOW, 20, 20, 500, 400);
				when(floater.w.getNestedChildren()).thenReturn(new Widget[]{map.w});
				for (int i = 0; i < 5; i++)
				{
					f = g.frame();
					for (Orb o : before.keySet())
					{
						assertTrue(grouped + " frame " + i + ": " + o + " still drawn", f.drawn(o));
						assertTrue(grouped + " frame " + i + ": " + o + " in place", before.get(o).equals(f.canvas.get(o)));
						assertFalse(grouped + " frame " + i + ": " + o + " game orb hidden", f.gameOrbVisible(o));
					}
				}
				assertTrue("settled: nothing rewritten", g.plugin.frameWrites == 0);
				// dragged over the HP ring: that ring lets go, as for any interface
				Rectangle hp = before.get(Orb.HP);
				when(window.w.getBounds()).thenReturn(new Rectangle(hp.x - 10, hp.y - 10, 300, 200));
				for (int i = 0; i < 3; i++)
				{
					f = g.frame();
				}
				assertFalse(grouped + ": not drawn under the map window", f.drawn(Orb.HP));
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	/**
	 * Owner live test 2026-12-12 (C): the open side panel (inventory) never hides a ring; the rings we place ourselves
	 * settle clear of it, a ring the player put there stays.
	 */
	@Test
	public void theSidePanelMovesOurRingsAsideAndHidesNone()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false));
		try
		{
			GameToScreen.Frame f = null;
			for (int i = 0; i < 30; i++)
			{
				f = g.frame();
			}
			Rectangle hp = f.canvas.get(Orb.HP);
			assertNotNull(hp);
			when(g.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
			// the inventory open, its panel over where our HP ring sits, mounted in the side modal layer too
			Fake panel = g.addWidget(InterfaceID.ToplevelOsrsStretch.SIDE_PANELS, hp.x - 10, hp.y - 10, 200, 260);
			Fake side = g.addWidget(InterfaceID.ToplevelOsrsStretch.SIDEMODAL, hp.x - 10, hp.y - 10, 200, 260);
			Fake inv = g.addWidget(side, InterfaceID.Inventory.ITEMS, hp.x - 10, hp.y - 10, 200, 260);
			when(side.w.getNestedChildren()).thenReturn(new Widget[]{inv.w});
			Rectangle panelAt = panel.w.getBounds();
			for (int i = 0; i < 40; i++)
			{
				f = g.frame();
				assertTrue(i + ": never hidden", f.drawn(Orb.HP));
			}
			Rectangle now = f.canvas.get(Orb.HP);
			assertFalse("settled clear of the side panel " + now + " " + panelAt, panelAt.intersects(now));
			assertFalse(f.gameOrbVisible(Orb.HP));
		}
		finally
		{
			g.shutDown();
		}
	}
}
