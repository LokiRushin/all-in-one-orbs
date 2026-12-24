package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.layout.Arrangement;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.overlay.OrbTooltips;
import com.superorbs.overlay.Footprint;
import com.superorbs.overlay.SingleSpots;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.List;
import java.util.Map;
import net.runelite.api.Menu;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuOpened;
import org.junit.Test;

public class SquareLookTest
{
	@Test
	public void changingLooksRefreshesCornersWithoutMovingTheNativeButton()
	{
		GameToScreen game = ReviewFrameFixture.productionGame(Cfg.preset(Preset.MINIMAL, "arrangement", Arrangement.ROW,
			"scalePercent", 200, "minimapToggleMenu", true, "hpTooltip", true), 150, 160);
		game.hpButtonShown(true);
		game.writesStick = true;
		try
		{
			game.hp(33, 99).frame();
			Rectangle bounds = game.frame().canvas.get(Orb.HP);
			Rectangle button = game.buttonBox(Orb.HP);
			Point centre = new Point((int) bounds.getCenterX(), (int) bounds.getCenterY());
			Point corner = new Point(bounds.x, bounds.y);
			Point outside = new Point(centre.x, bounds.y - 1);
			for (OrbLook look : OrbLook.values())
			{
				if (look == OrbLook.BARS)
				{
					continue; // bars change the orb's size and place: BarsGameToScreenTest
				}
				game.written.put("look", look);
				GameToScreen.Frame frame = game.frame();
				assertEquals(look.name(), bounds, frame.canvas.get(Orb.HP));
				assertEquals(look.name(), button, game.buttonBox(Orb.HP));
				assertEquals("33", game.lastState(Orb.HP).text);
				assertFalse(game.plugin.clickGuard().wouldReachTheWorld(centre));
				// tester 2026-12-12: the button is the face's whole box; a corner is the orb on a Square and consumed
				// (never the orb, never a walk) where the face is round
				assertEquals(look != OrbLook.SQUARE, game.plugin.clickGuard().wouldReachTheWorld(corner));
				assertTrue(button.contains(corner));
				assertEquals(look == OrbLook.RINGS || look == OrbLook.CLASSIC, game.plugin.clickGuard().wouldReachTheWorld(outside));

				game.mouseAt(corner.x, corner.y, -1);
				assertEquals(look == OrbLook.SQUARE ? 1 : 0, game.plugin.hoverLevel(Orb.HP));
				game.frame();
				assertEquals(look == OrbLook.SQUARE, !game.after(OrbTooltips.DWELL_MS + 1).frame().tooltips.isEmpty());

				Menu menu = mock(Menu.class);
				MenuEntry entry = mock(MenuEntry.class, RETURNS_SELF);
				when(menu.getMenuEntries()).thenReturn(new MenuEntry[0]);
				when(menu.createMenuEntry(anyInt())).thenReturn(entry);
				when(game.client.getMenu()).thenReturn(menu);
				game.plugin.onMenuOpened(new MenuOpened());
				if (look == OrbLook.SQUARE)
				{
					verify(entry).setOption(MinimapToggle.HIDE);
					verify(entry).setOption(BugReport.MENU_OPTION);
				}
				else
				{
					verify(menu, never()).createMenuEntry(anyInt());
				}
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void roundedCornersKeepAnAlreadyClearDiagonal()
	{
		int radius = 20;
		Point first = new Point(100, 100);
		Point second = new Point(139, 139);
		Map<Orb, Point> requested = Map.of(Orb.HP, first, Orb.PRAYER, second);
		assertEquals(requested, settle(requested, Footprint.orb(radius, 32), OrbShape.ROUNDED_SQUARE, 0));
		assertFalse(requested.equals(settle(requested, Footprint.orb(radius, 32), OrbShape.SQUARE, 0)));
	}

	@Test
	public void diagonallySettledSquaresUseTheBaseFootprint()
	{
		int r = 32;
		int reach = OrbPainter.outerReach(r);
		Map<Orb, Point> requested = Map.of(Orb.HP, new Point(100, 100), Orb.PRAYER, new Point(159, 159));
		for (OrbShape shape : new OrbShape[] {OrbShape.SQUARE, OrbShape.ROUNDED_SQUARE})
		{
			Map<Orb, Point> settled = settle(requested, Footprint.orb(r, reach + 1), shape, 1);
			assertEquals(requested.get(Orb.HP), settled.get(Orb.HP));
			Point other = settled.get(Orb.PRAYER);
			assertFalse(requested.get(Orb.PRAYER).equals(other));
			assertFalse(shape.overlaps(other.x - 100, other.y - 100, r, r, r, 1));
			assertTrue("warning bands reserve no extra spacing", shape.overlaps(other.x - 100, other.y - 100, r, reach, reach, 1));
		}
	}

	private static Map<Orb, Point> settle(Map<Orb, Point> requested, Footprint foot, OrbShape shape, double gap)
	{
		return SingleSpots.settleFootprints(List.of(Orb.HP, Orb.PRAYER), requested, Map.of(), Map.of(Orb.HP, foot, Orb.PRAYER, foot),
			Map.of(), 400, 400, shape, gap, List.of(), List.of(), List.of(), java.util.Set.of(), List.of());
	}
}
