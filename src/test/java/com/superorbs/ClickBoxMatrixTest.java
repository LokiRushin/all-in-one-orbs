package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.layout.Arrangement;
import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.ClickGuard;
import com.superorbs.nativeorbs.Fake;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import net.runelite.api.GameState;
import org.junit.After;
import org.junit.Test;

/**
 * Reliability round A, item 3 (C4, spec R3): clicks on a ring are never lost and never go to the wrong orb or the
 * world. Every arrangement x gap x scale, with the orb circle on either side of the game's 57 x 34 box (the real side
 * is not known for certain), and rings at the window edges.
 */
public class ClickBoxMatrixTest
{
	@After
	public void restore()
	{
		GameToScreen.circleOnTheRight = true;
	}

	private static final javax.swing.JPanel CANVAS = new javax.swing.JPanel();

	private static MouseEvent press(int button, int mods, Point p)
	{
		return new MouseEvent(CANVAS, MouseEvent.MOUSE_PRESSED, 0, mods, p.x, p.y, 1, false, button);
	}

	private static Rectangle box(GameToScreen g, Orb o)
	{
		Fake b = g.gameOrb(o)[0];
		return new Rectangle(b.canvasX(), b.canvasY(), b.width, b.height);
	}

	private static Rectangle button(GameToScreen g, Orb o)
	{
		Fake b = g.gameOrb(o)[1];
		return new Rectangle(b.canvasX(), b.canvasY(), b.width, b.height);
	}

	private static boolean inDisc(Rectangle ring, int x, int y)
	{
		double dx = x + 0.5 - ring.getCenterX();
		double dy = y + 0.5 - ring.getCenterY();
		return dx * dx + dy * dy <= ring.width * ring.width / 4.0;
	}

	/** Everything R3 asks of one settled frame; returns the number of ring pixels checked. */
	private static int check(GameToScreen g, Frame f, String what)
	{
		int pixels = 0;
		ClickGuard guard = g.plugin.clickGuard();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(what + ": " + o + " ring drawn", f.drawn(o));
			Rectangle ring = f.rects.get(o);
			Rectangle btn = button(g, o);
			assertEquals(what + ": " + o + " click target on the ring (x)", ring.getCenterX(), btn.getCenterX(), 1.0);
			assertEquals(what + ": " + o + " click target on the ring (y)", ring.getCenterY(), btn.getCenterY(), 1.0);
			assertEquals(what + ": " + o + " game orb invisible", 255, g.gameOrb(o)[0].opacity);
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			Rectangle ring = f.rects.get(o);
			for (int y = ring.y; y < ring.y + ring.height; y++)
			{
				for (int x = ring.x; x < ring.x + ring.width; x++)
				{
					if (!inDisc(ring, x, y))
					{
						continue;
					}
					pixels++;
					// 0 % foreign box: no other orb's blocking box lies over this ring pixel
					for (Orb p : Orb.STATUS_ORBS)
					{
						if (p != o && g.gameOrb(p)[0].noClickThrough && box(g, p).contains(x, y))
						{
							throw new AssertionError(what + ": the " + p + " box blocks the " + o + " ring at " + x + "," + y);
						}
					}
					// a left click here goes to an orb circle, is blocked by this orb's own box, or is consumed
					boolean handled = false;
					for (Orb p : Orb.STATUS_ORBS)
					{
						handled |= button(g, p).contains(x, y);
					}
					if (!handled)
					{
						MouseEvent e = press(MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK, new Point(x, y));
						guard.mousePressed(e);
						guard.mouseReleased(e);
						handled = e.isConsumed();
					}
					if (!handled)
					{
						throw new AssertionError(what + ": a click on the " + o + " ring at " + x + "," + y
							+ " would walk");
					}
				}
			}
		}
		return pixels;
	}

	private static GameToScreen settled(Arrangement a, int gap, int scale)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "arrangement", a, "gap", gap, "scalePercent", scale));
		// The largest column exceeds an 800-pixel canvas. This matrix tests placements that can fit.
		g.resizeCanvas(1000, 1000);
		for (int i = 0; i < 6; i++)
		{
			g.frame();
		}
		return g;
	}

	@Test
	public void everyArrangementGapAndScaleKeepsEveryRingClickable()
	{
		int total = 0;
		for (boolean right : new boolean[] {true, false})
		{
			GameToScreen.circleOnTheRight = right;
			for (Arrangement a : Arrangement.values())
			{
				for (int gap : new int[] {0, 8, 25, 60, 100})
				{
					for (int scale : new int[] {60, 80, 100, 150, 200})
					{
						GameToScreen g = settled(a, gap, scale);
						total += check(g, g.frame(), (right ? "right " : "left ") + a + " gap " + gap + " scale " + scale);
					}
				}
			}
		}
		assertTrue("pixels were checked", total > 100_000);
	}

	@Test
	public void ringsAtEveryWindowEdgeStillHaveTheirCircleUnderThem()
	{
		for (boolean right : new boolean[] {true, false})
		{
			GameToScreen.circleOnTheRight = right;
			for (int[] at : new int[][] {{0, 0}, {900, 0}, {0, 700}, {900, 700}, {0, 300}, {450, 0}})
			{
				GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "arrangement", Arrangement.ROW, "gap", 25));
				for (com.superorbs.overlay.OrbBounds b : orbOverlays(g))
				{
					((net.runelite.client.ui.overlay.Overlay) b).setPreferredLocation(new Point(at[0], at[1]));
				}
				for (int i = 0; i < 6; i++)
				{
					g.frame();
				}
				// the canvas is 1000 x 800 and RuneLite keeps an overlay on it: clamp as it does
				check(g, g.frame(), (right ? "right" : "left") + " edge " + at[0] + "," + at[1]);
			}
		}
	}

	private static java.util.List<com.superorbs.overlay.OrbBounds> orbOverlays(GameToScreen g)
	{
		java.util.List<com.superorbs.overlay.OrbBounds> out = new java.util.ArrayList<>();
		for (net.runelite.client.ui.overlay.Overlay o : g.overlays())
		{
			if (o instanceof com.superorbs.overlay.OrbBounds)
			{
				out.add((com.superorbs.overlay.OrbBounds) o);
			}
		}
		return out;
	}

	@Test
	public void theGuardLeavesEverythingButAPlainLeftClickOnARing()
	{
		GameToScreen g = settled(Arrangement.COLUMN, 8, 200);
		g.hpButtonShown(true);
		g.frame();
		Frame f = g.frame();
		Rectangle ring = f.rects.get(Orb.HP);
		Rectangle btn = button(g, Orb.HP);
		// tester 2026-12-12: the whole face is the game's button now; a corner of its box off the ring is what the
		// guard still takes
		assertTrue("the face is on the button", btn.contains(new Point(ring.x + 4, (int) ring.getCenterY())));
		Point miss = new Point(ring.x + 1, ring.y + 1);
		ClickGuard guard = g.plugin.clickGuard();
		assertTrue(guard.wouldReachTheWorld(miss));
		MouseEvent left = press(MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK, miss);
		guard.mousePressed(left);
		assertTrue("a left click that would walk is consumed", left.isConsumed());
		MouseEvent release = new MouseEvent(CANVAS, MouseEvent.MOUSE_RELEASED, 0, 0, miss.x, miss.y, 1, false,
			MouseEvent.BUTTON1);
		guard.mouseReleased(release);
		assertTrue("and so is its release", release.isConsumed());
		// the circle itself belongs to the game
		MouseEvent circle = press(MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK,
			new Point((int) btn.getCenterX(), (int) btn.getCenterY()));
		guard.mousePressed(circle);
		assertFalse(circle.isConsumed());
		// right click (the menu), Alt (RuneLite's overlay move), a click outside the ring: all untouched
		MouseEvent right = press(MouseEvent.BUTTON3, InputEvent.BUTTON3_DOWN_MASK, miss);
		guard.mousePressed(right);
		assertFalse(right.isConsumed());
		// Alt is no exemption any more (RuneLite takes a managed overlay drag before our listener does)
		MouseEvent alt = press(MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK | InputEvent.ALT_DOWN_MASK, miss);
		guard.mousePressed(alt);
		assertTrue(alt.isConsumed());
		guard.mouseReleased(new MouseEvent(CANVAS, MouseEvent.MOUSE_RELEASED, 0, 0, miss.x, miss.y, 1, false,
			MouseEvent.BUTTON1)); // its release pairs with that press
		MouseEvent away = press(MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK, new Point(5, 790));
		guard.mousePressed(away);
		assertFalse(away.isConsumed());
		MouseEvent unpaired = new MouseEvent(CANVAS, MouseEvent.MOUSE_RELEASED, 0, 0, 5, 790, 1, false,
			MouseEvent.BUTTON1);
		guard.mouseReleased(unpaired);
		assertFalse("a release whose press was not ours is left alone", unpaired.isConsumed());
		// a menu is open: the click picks an entry
		when(g.client.isMenuOpen()).thenReturn(true);
		MouseEvent open = press(MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK, miss);
		guard.mousePressed(open);
		assertFalse(open.isConsumed());
		when(g.client.isMenuOpen()).thenReturn(false);
		// not logged in: nothing
		g.gameState(GameState.LOGIN_SCREEN);
		MouseEvent out = press(MouseEvent.BUTTON1, InputEvent.BUTTON1_DOWN_MASK, miss);
		guard.mousePressed(out);
		assertFalse(out.isConsumed());
	}

	@Test
	public void anOrbHandedBackIsNoLongerGuarded()
	{
		GameToScreen g = settled(Arrangement.COLUMN, 8, 200);
		Frame f = g.frame();
		Point inRing = new Point(f.rects.get(Orb.HP).x + 4, (int) f.rects.get(Orb.HP).getCenterY());
		assertTrue(g.plugin.clickGuard().wouldReachTheWorld(inRing));
		System.setProperty(Failsafe.PROPERTY, "apply");
		try
		{
			g.frame();
			g.frame();
		}
		finally
		{
			System.clearProperty(Failsafe.PROPERTY);
		}
		assertFalse("the game's own orb is back: no guard over where the ring was",
			g.plugin.clickGuard().wouldReachTheWorld(inRing));
	}

	@Test
	public void twoOrbCirclesNeverLieOnTopOfEachOther()
	{
		// single rings dragged on top of each other: the later rings are drawn at the nearest free spot (owner round 1,
		// A1), so every ring keeps its own click target and no two targets touch
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false));
		for (int i = 0; i < 25; i++)
		{
			g.frame();
		}
		for (com.superorbs.overlay.OrbBounds b : orbOverlays(g))
		{
			((net.runelite.client.ui.overlay.Overlay) b).setPreferredLocation(new Point(300, 300));
		}
		Frame f = null;
		for (int i = 0; i < 6; i++)
		{
			f = g.frame();
		}
		int ours = 0;
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (f.drawn(o) && g.gameOrb(o)[0].opacity == 255)
			{
				ours++;
			}
		}
		assertEquals("every ring keeps its click target", orbOverlays(g).size(), ours);
		java.util.List<java.awt.Rectangle> targets = new java.util.ArrayList<>();
		for (Orb o : Orb.STATUS_ORBS)
		{
			com.superorbs.nativeorbs.Fake b = g.gameOrb(o)[1];
			targets.add(new java.awt.Rectangle(b.canvasX(), b.canvasY(), b.width, b.height));
		}
		for (int i = 0; i < targets.size(); i++)
		{
			for (int j = i + 1; j < targets.size(); j++)
			{
				assertFalse("click targets " + targets.get(i) + " and " + targets.get(j) + " overlap",
					targets.get(i).intersects(targets.get(j)));
			}
		}
	}

	// ported from the fixes-only release (hotfix 2026-12-16)
	@Test
	public void wholeStatusFaceClicksAndRoundedCornersDoNot()
	{
		for (var look : com.superorbs.model.OrbLook.values())
		{
			for (int scale : new int[]{100, 60, 137, 200})
			{
				GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "look", look, "scalePercent", scale));
				try
				{
					g.resizeCanvas(1273, 1000);
					g.hpButtonShown(true);
					g.specButtonShown(true);
					for (int i = 0; i < 8; i++) g.frame();
					var frame = g.frame();
					var shape = com.superorbs.render.OrbShape.forLook(look);
					for (Orb o : Orb.STATUS_ORBS)
					{
						String context = look + " " + scale + "% " + o;
						assertTrue(context, frame.drawn(o));
						Rectangle face = frame.canvas.get(o);
						Rectangle visible = button(g, o);
						for (Fake p = g.gameOrb(o)[0]; p != null; p = p.parent)
						{
							visible = visible.intersection(new Rectangle(p.canvasX(), p.canvasY(), p.width, p.height));
						}
						assertEquals(context, face, visible);
						for (int y = face.y; y < face.getMaxY(); y++)
						{
							for (int x = face.x; x < face.getMaxX(); x++)
							{
								boolean inside = shape.containsPixel(face, x, y, face.width / 2.0);
								assertEquals(context, !inside, g.plugin.clickGuard().wouldReachTheWorld(new Point(x, y)));
							}
						}
					}
				}
				finally
				{
					g.shutDown();
				}
			}
		}
	}

	@Test
	public void redrawAfterSettingChangeRetriesRunButton()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false));
		try
		{
			g.writesStick = true;
			for (int i = 0; i < 8; i++) g.frame();
			assertTrue(g.frame().drawn(Orb.RUN));
			for (String key : new String[]{"hideWorldMap", "prayerTooltip"})
			{
				g.written.put(key, true);
				g.configChanged(key, "true");
				for (int i = 0; i < 3; i++) g.frame();
				int id = net.runelite.api.ScriptID.TOPLEVEL_REDRAW;
				g.plugin.onScriptPreFired(new net.runelite.api.events.ScriptPreFired(id));
				g.gameOrb(Orb.RUN)[0].stuck = true;
				g.plugin.onScriptPostFired(new net.runelite.api.events.ScriptPostFired(id));
				g.gameOrb(Orb.RUN)[0].stuck = false;
				g.frame();
				Frame f = g.frame();
				assertTrue(key, f.drawn(Orb.RUN) && f.canvas.get(Orb.RUN).contains(g.buttonCentre(Orb.RUN)));
			}
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void prayerTooltipDisappearsWhileStillHovering()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "prayerTooltip", true));
		try
		{
			g.writesStick = true;
			Scenarios.praying(g);
			assertEquals(1, g.hoverOn(Orb.PRAYER).frame().tooltips.size());
			g.written.put("prayerTooltip", false);
			g.configChanged("prayerTooltip", "false");
			assertTrue(g.frame().tooltips.isEmpty());
			assertTrue(g.hoverOn(Orb.PRAYER).frame().tooltips.isEmpty());
		}
		finally
		{
			g.shutDown();
		}
	}
}
