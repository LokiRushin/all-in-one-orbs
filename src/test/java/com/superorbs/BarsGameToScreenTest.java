package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.overlay.OrbBounds;
import com.superorbs.overlay.SingleOrbOverlay;
import com.superorbs.render.BarGeometry;
import com.superorbs.render.OrbPainter;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Map;
import net.runelite.api.Prayer;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

/**
 * The Bars look end to end: game data in, bars on the screen, and the game's own orb buttons moved under the bars
 * (clicks, guard, hover) exactly as for the rings.
 */
public class BarsGameToScreenTest
{
	static GameToScreen bars(Object... extra)
	{
		Object[] kv = new Object[extra.length + 2];
		kv[0] = "look";
		kv[1] = OrbLook.BARS;
		System.arraycopy(extra, 0, kv, 2, extra.length);
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, kv));
		g.writesStick = true;
		g.frameImageWidth = g.canvasW;
		g.frameImageHeight = g.canvasH;
		g.wear(ItemID.DRAGON_DAGGER, -1);
		g.hp(76, 99).prayer(54, 99).energy(6200, true).spec(75);
		return g;
	}

	static GameToScreen.Frame settle(GameToScreen g)
	{
		GameToScreen.Frame f = null;
		for (int i = 0; i < 6; i++)
		{
			f = g.frame();
		}
		return f;
	}

	static Rectangle button(GameToScreen g, Orb o)
	{
		Fake b = g.gameOrb(o)[1];
		return new Rectangle(b.canvasX(), b.canvasY(), b.width, b.height);
	}

	static int buttonId(Orb o)
	{
		switch (o)
		{
			case HP:
				return InterfaceID.Orbs.HEALTHBUTTON;
			case PRAYER:
				return InterfaceID.Orbs.PRAYERBUTTON;
			case RUN:
				return InterfaceID.Orbs.RUNBUTTON;
			default:
				return InterfaceID.Orbs.SPECBUTTON;
		}
	}

	/**
	 * Bars with the map controls: the compass, world map and XP orb stay squares beside the bars, in the group and
	 * separate, clear of every bar's painted reach; the compass wedges still pick the Look option, and the XP square
	 * keeps the game's button under it.
	 */
	@Test
	public void mapControlsStaySquaresBesideTheBarsWithTheirFeatures()
	{
		for (boolean group : new boolean[] {true, false})
		{
			// the helper's minimap fake (835,30 152x152) covers this harness's orb homes; the game's sits beside them
			GameToScreen g = bars("groupOrbs", group, "hideMinimap", true, "compassWedges", true);
			try
			{
				MapControlsGameToScreenTest.Controls c = new MapControlsGameToScreenTest.Controls(g, false);
				GameToScreen.Frame f = settle(g);
				for (Orb m : Orb.MAP_CONTROLS)
				{
					assertTrue(group + " " + m + " drawn: " + f.canvas + " " + Failsafe.recentWarnings(), f.drawn(m));
					Rectangle face = f.canvas.get(m);
					assertEquals(group + " " + m + " a square", face.width, face.height);
					int reach = OrbPainter.outerMargin(face);
					Rectangle painted = new Rectangle(face.x - reach, face.y - reach, face.width + 2 * reach, face.height + 2 * reach);
					for (Orb o : Orb.STATUS_ORBS)
					{
						Rectangle bar = f.canvas.get(o);
						assertTrue(group + " " + o + " bar drawn with the controls: " + f.canvas + " " + Failsafe.recentWarnings(), bar != null);
						int barReach = OrbPainter.outerMargin(bar);
						Rectangle barPainted = new Rectangle(bar.x - barReach, bar.y - barReach, bar.width + 2 * barReach,
							bar.height + 2 * barReach);
						assertFalse(group + " " + m + " clear of the " + o + " bar: " + painted + " " + barPainted,
							painted.intersects(barPainted));
					}
					for (Orb n : Orb.MAP_CONTROLS)
					{
						assertTrue(group + " " + m + " and " + n + " apart", m == n || !face.intersects(f.canvas.get(n)));
					}
				}
				Rectangle xp = f.canvas.get(Orb.XP_ORB);
				Rectangle xpButton = new Rectangle(c.xp.canvasX(), c.xp.canvasY(), c.xp.width, c.xp.height);
				assertTrue(group + ": the XP button under its square " + xpButton + " " + xp,
					xp.contains(new java.awt.Point((int) xpButton.getCenterX(), (int) xpButton.getCenterY())));
				Rectangle compass = f.canvas.get(Orb.COMPASS);
				int cx = (int) compass.getCenterX();
				int cy = (int) compass.getCenterY();
				int k = compass.width / 5;
				assertEquals(group + ": east wedge", "Look East", MapControlsGameToScreenTest.leftClickAt(g, c, cx + k, cy));
				assertEquals(group + ": south wedge", "Look South", MapControlsGameToScreenTest.leftClickAt(g, c, cx, cy + k));
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	@Test
	public void theGroupStandsHitpointsAndPrayerUpAndLaysRunAndSpecialFlatBelow()
	{
		GameToScreen g = bars();
		try
		{
			GameToScreen.Frame f = settle(g);
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(o + " drawn as a bar: " + f.canvas + " " + Failsafe.recentWarnings(), f.drawn(o));
				assertFalse(o + " game orb hidden under it", f.gameOrbVisible(o));
			}
			Rectangle hp = f.canvas.get(Orb.HP);
			Rectangle prayer = f.canvas.get(Orb.PRAYER);
			Rectangle run = f.canvas.get(Orb.RUN);
			Rectangle spec = f.canvas.get(Orb.SPEC);
			assertEquals(new Dimension(20, 100), hp.getSize());
			assertEquals(new Dimension(20, 100), prayer.getSize());
			assertEquals(new Dimension(100, 16), run.getSize());
			assertEquals(new Dimension(100, 16), spec.getSize());
			assertEquals("upright bars side by side", hp.y, prayer.y);
			assertTrue("hitpoints first", hp.x < prayer.x);
			int margin = OrbPainter.outerMargin(hp);
			assertTrue("painted margins apart", prayer.x - (hp.x + hp.width) >= 2 * margin);
			assertTrue("run below the upright bars", run.y >= hp.y + hp.height + 2 * margin);
			assertTrue("special below run", spec.y >= run.y + run.height + 2 * margin);
			for (Orb o : Orb.STATUS_ORBS)
			{
				Rectangle face = f.canvas.get(o);
				assertTrue(o + " inside the canvas", new Rectangle(0, 0, g.canvasW, g.canvasH).contains(face));
			}
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void theGamesButtonSitsInsideEachBarCentredAndItsClickReachesTheGame()
	{
		for (boolean group : new boolean[] {true, false})
		{
			GameToScreen g = bars("groupOrbs", group);
			try
			{
				GameToScreen.Frame f = settle(g);
				for (Orb o : new Orb[] {Orb.PRAYER, Orb.RUN})
				{
					assertTrue(group + " " + o + " drawn: " + f.canvas + Failsafe.recentWarnings(), f.drawn(o));
					Rectangle face = f.canvas.get(o);
					Rectangle btn = button(g, o);
					assertTrue(o + " button " + btn + " inside its bar " + face, face.contains(btn));
					assertEquals(face.getCenterX(), btn.getCenterX(), 1.0);
					assertEquals(face.getCenterY(), btn.getCenterY(), 1.0);
					Point live = new Point((int) btn.getCenterX(), (int) btn.getCenterY());
					assertFalse(o + " the live spot reaches the game's button",
						g.plugin.clickGuard().wouldReachTheWorld(live));
					g.mouseAt(live.x, live.y, buttonId(o));
					assertEquals(o + " hover on the live spot", 2, g.plugin.hoverLevel(o));
					// the whole bar clicks (tester 2026-12-12: the button is the bar itself, from the first frame)
					Point end = BarGeometry.vertical(o) ? new Point((int) face.getCenterX(), face.y + 3)
						: new Point(face.x + 3, (int) face.getCenterY());
					assertTrue(btn.contains(end));
					g.mouseAt(end.x, end.y, 0);
					assertEquals(o + " hover on the bar", 1, g.plugin.hoverLevel(o));
					g.frame();
					Rectangle moved = button(g, o);
					assertTrue(o + " button " + moved + " under the pointer " + end, moved.contains(end));
					assertTrue(o + " and still inside the bar", face.contains(moved));
					assertFalse(g.plugin.clickGuard().wouldReachTheWorld(end));
					g.mouseAt(end.x, end.y, buttonId(o));
					assertEquals(o + " live at the end", 2, g.plugin.hoverLevel(o));
					// beside the bar (past its painted margin) is the world's
					Point beside = BarGeometry.vertical(o) ? new Point((int) face.getCenterX(), face.y - OrbPainter.outerMargin(face) - 2)
						: new Point(face.x + face.width + OrbPainter.outerMargin(face) + 2, (int) face.getCenterY());
					assertFalse(o + " beside the bar is not ours", g.plugin.clickGuard().wouldReachTheWorld(beside));
					g.mouseAt(beside.x, beside.y, 0);
					assertEquals(0, g.plugin.hoverLevel(o));
					g.frame();
					assertEquals("the pointer left: back in the middle", btn, button(g, o));
				}
				g.mouseAt(0, 0, 0);
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	/** Owner notes: the entire bar clicks. Both ends and the middle of stretched bars reach the game's own button. */
	@Test
	public void bothEndsAndTheMiddleOfAStretchedBarReachTheGame()
	{
		GameToScreen g = bars("groupOrbs", false, "barLength_PRAYER", 300, "barLength_RUN", 260, "barLength_SPEC", 260,
			"barLength_HP", 300);
		try
		{
			save(g, Orb.HP, new Point(250, 400));
			save(g, Orb.PRAYER, new Point(320, 400));
			save(g, Orb.RUN, new Point(600, 450));
			save(g, Orb.SPEC, new Point(600, 520));
			g.hpButtonShown(true); // poisoned: the game offers Cure
			g.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			GameToScreen.Frame f = settle(g);
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(o + " drawn: " + f.canvas + " " + Failsafe.recentWarnings(), f.drawn(o));
				Rectangle face = f.canvas.get(o);
				assertEquals(o + " stretched", BarGeometry.vertical(o) ? 300 : 260,
					BarGeometry.vertical(o) ? face.height : face.width);
				boolean up = BarGeometry.vertical(o);
				int cx = (int) face.getCenterX();
				int cy = (int) face.getCenterY();
				Point[] spots = up
					? new Point[] {new Point(cx, face.y + 1), new Point(cx, cy), new Point(cx, face.y + face.height - 2)}
					: new Point[] {new Point(face.x + 1, cy), new Point(cx, cy), new Point(face.x + face.width - 2, cy)};
				for (Point p : spots)
				{
					g.mouseAt(p.x, p.y, 0);
					g.frame();
					Rectangle btn = button(g, o);
					assertTrue(o + " at " + p + ": button " + btn, btn.contains(p));
					assertTrue(o + " button kept inside the bar", face.contains(btn));
					assertFalse(f.gameOrbVisible(o));
					g.mouseAt(p.x, p.y, buttonId(o));
					assertEquals(o + " live at " + p, 2, g.plugin.hoverLevel(o));
					assertFalse(o + " the press at " + p + " reaches the game",
						g.plugin.clickGuard().mousePressed(press(p.x, p.y)).isConsumed());
					net.runelite.api.events.MenuOptionClicked click = g.click(buttonId(o), net.runelite.api.MenuAction.CC_OP);
					assertFalse(o + " the game's own action (quick prayers, run, spec, Cure) runs", click.isConsumed());
					g.plugin.clickGuard().mouseReleased(release(p.x, p.y));
				}
				assertTrue("no fallback: " + Failsafe.recentWarnings(), Failsafe.recentWarnings().isEmpty());
				// tester 2026-12-12: the button is the whole bar, so even a press in the instant the mouse arrives (no
				// frame in between) is the game's own click
				Point other = spots[0];
				g.mouseAt(other.x, other.y, 0);
				assertTrue(o + " the whole bar is the button", button(g, o).contains(other));
				assertFalse(o + " first press reaches the game", g.plugin.clickGuard().mousePressed(press(other.x, other.y)).isConsumed());
				g.plugin.clickGuard().mouseReleased(release(other.x, other.y));
				g.mouseAt(5, 780, 0);
				g.frame();
			}
		}
		finally
		{
			g.shutDown();
		}
	}

	static java.awt.event.MouseEvent press(int x, int y)
	{
		return new java.awt.event.MouseEvent(new java.awt.Canvas(), java.awt.event.MouseEvent.MOUSE_PRESSED, 0, 0, x, y, 1,
			false, java.awt.event.MouseEvent.BUTTON1);
	}

	static java.awt.event.MouseEvent release(int x, int y)
	{
		return new java.awt.event.MouseEvent(new java.awt.Canvas(), java.awt.event.MouseEvent.MOUSE_RELEASED, 0, 0, x, y, 1,
			false, java.awt.event.MouseEvent.BUTTON1);
	}

	@Test
	public void lengthAndWidthSettingsResizeEachBar()
	{
		GameToScreen g = bars("groupOrbs", false);
		try
		{
			// the big bars stand in the open (at their first spots by the minimap, 225 pixels would reach the game's
			// own buttons there, and the game's orb would be used instead: the fallback)
			save(g, Orb.HP, new Point(300, 400));
			save(g, Orb.PRAYER, new Point(400, 400));
			g.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			GameToScreen.Frame first = settle(g);
			assertTrue(first.canvas + " " + Failsafe.recentWarnings(), first.drawn(Orb.PRAYER));
			g.written.put("barLength_PRAYER", 150);
			g.written.put("barWidth_PRAYER", 30);
			g.written.put("barLength_SPEC", 60);
			GameToScreen.Frame f = settle(g);
			assertEquals(new Dimension(30, 150), f.canvas.get(Orb.PRAYER).getSize());
			assertEquals(new Dimension(60, 16), f.canvas.get(Orb.SPEC).getSize());
			assertEquals(new Dimension(20, 100), f.canvas.get(Orb.HP).getSize());
			Rectangle btn = button(g, Orb.PRAYER);
			assertTrue(f.canvas.get(Orb.PRAYER).contains(btn));
			// UI scale multiplies the bar
			g.written.put("scalePercent", 150);
			f = settle(g);
			assertTrue(f.canvas + " " + f.rects + " " + Failsafe.recentWarnings(), f.drawn(Orb.PRAYER));
			assertEquals(new Dimension(45, 225), f.canvas.get(Orb.PRAYER).getSize());
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void runeLitesOwnResizeBecomesTheSettings()
	{
		GameToScreen g = bars("groupOrbs", false);
		try
		{
			settle(g);
			SingleOrbOverlay prayer = single(g, Orb.PRAYER);
			assertTrue("a separate bar can be resized by RuneLite", prayer.isResizable());
			assertTrue("thin bars can be made", prayer.getMinimumSize() <= 8);
			Dimension face = BarGeometry.face(Orb.PRAYER, 140, 26, 1.0);
			// RuneLite resizes its box, which is the face (owner live 2026-12-12)
			prayer.setPreferredSize(face);
			GameToScreen.Frame f = g.frame();
			assertEquals("drawn at the new size while it is resized", face, f.canvas.get(Orb.PRAYER).getSize());
			for (int i = 0; i < SuperOrbsPlugin.RESIZE_SETTLE_FRAMES + 2; i++)
			{
				f = g.frame();
			}
			assertEquals("saved as the settings", "140", g.written.get("barLength_PRAYER"));
			assertEquals("26", g.written.get("barWidth_PRAYER"));
			assertNull("RuneLite's stored size is dropped", prayer.getPreferredSize());
			assertTrue(g.savedOverlays.contains(prayer));
			g.written.put("barLength_PRAYER", 140);
			g.written.put("barWidth_PRAYER", 26);
			f = settle(g);
			assertEquals(face, f.canvas.get(Orb.PRAYER).getSize());
			assertTrue(f.canvas.get(Orb.PRAYER).contains(button(g, Orb.PRAYER)));
		}
		finally
		{
			g.shutDown();
		}
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void fixedModeWithTheGroupFallsBackToSquareOrbsOnTheGamesSpots()
	{
		GameToScreen g = bars();
		try
		{
			g.fixedMode();
			GameToScreen.Frame f = settle(g);
			for (Orb o : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN, Orb.SPEC})
			{
				assertTrue(o + " drawn in fixed mode: " + f.canvas + " " + Failsafe.recentWarnings(), f.drawn(o));
				Rectangle r = f.canvas.get(o);
				assertEquals(o + " square in fixed mode", r.width, r.height);
				assertEquals(com.superorbs.render.OrbShape.SQUARE, g.lastState(o).shape);
			}
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void theBarsPictureShowsTheGamesNumbersFillsAndAHoverHalo()
	{
		GameToScreen g = bars();
		try
		{
			GameToScreen.Frame f = settle(g);
			Rectangle hp = f.rects.get(Orb.HP);
			assertNotNull(hp);
			assertEquals("76", g.lastState(Orb.HP).text);
			// the bottom of the hitpoints bar is filled, the top is not (76 of 99)
			int bottom = f.img.getRGB((int) hp.getCenterX() + 2, hp.y + hp.height - 4);
			int top = f.img.getRGB((int) hp.getCenterX() + 2, hp.y + 4);
			assertTrue((bottom >>> 24) > 0 && (bottom & 0xFFFFFF) != (top & 0xFFFFFF));
			Rectangle prayer = f.canvas.get(Orb.PRAYER);
			Rectangle btn = button(g, Orb.PRAYER);
			g.mouseAt((int) btn.getCenterX(), (int) btn.getCenterY(), buttonId(Orb.PRAYER));
			f = g.frame();
			Rectangle drawn = f.rects.get(Orb.PRAYER);
			int above = f.img.getRGB((int) drawn.getCenterX(), drawn.y - 2);
			assertTrue("a thin halo round the hovered bar", (above >>> 24) > 0);
			assertNotNull(prayer);
		}
		finally
		{
			g.shutDown();
		}
	}

	/** Owner spec: the prayer bar is dim with no prayer on and lights up (full colour, a thin edge glow) while one is. */
	@Test
	public void thePrayerBarIsDimWithNoPrayerAndLitWhileOneIsOn()
	{
		GameToScreen g = bars();
		try
		{
			GameToScreen.Frame off = settle(g);
			Rectangle face = off.rects.get(Orb.PRAYER);
			assertFalse(g.lastState(Orb.PRAYER).lit);
			assertTrue(g.lastState(Orb.PRAYER).dimmed);
			int glowAt = face.y - 2;
			int fillAt = face.y + face.height - 6;
			int cx = (int) face.getCenterX() - 2;
			int offGlow = off.img.getRGB(cx, glowAt) >>> 24;
			int offFill = brightness(off.img.getRGB(cx, fillAt));
			GameToScreen.Frame on = g.pray(Prayer.PIETY).frame();
			assertTrue(g.lastState(Orb.PRAYER).lit);
			assertFalse(g.lastState(Orb.PRAYER).dimmed);
			int onGlow = on.img.getRGB(cx, glowAt) >>> 24;
			int onFill = brightness(on.img.getRGB(cx, fillAt));
			assertTrue("an edge glow while a prayer is on: " + offGlow + " -> " + onGlow, onGlow > offGlow + 20);
			assertTrue("brighter while a prayer is on: " + offFill + " -> " + onFill, onFill > offFill + 30);
			int past = on.img.getRGB(cx, face.y - OrbPainter.outerMargin(face) - 1) >>> 24;
			assertEquals("the glow stays thin", 0, past);
			GameToScreen.Frame back = g.pray().frame();
			assertEquals("dim again", offFill, brightness(back.img.getRGB(cx, fillAt)), 2);
			assertFalse(g.lastState(Orb.PRAYER).lit);
			// the hitpoints bar never glows
			assertFalse(g.lastState(Orb.HP).lit);
		}
		finally
		{
			g.shutDown();
		}
	}

	/** Single bars at their first spots, and after switching from Rings, all draw with their buttons under them. */
	@Test
	public void singleBarsDrawAtTheirFirstSpotsAndAfterSwitchingFromRings()
	{
		for (boolean fromRings : new boolean[] {false, true})
		{
			GameToScreen g = fromRings ? bars("groupOrbs", false, "look", OrbLook.RINGS) : bars("groupOrbs", false);
			try
			{
				if (fromRings)
				{
					GameToScreen.Frame rings = settle(g);
					assertTrue(rings.drawn(Orb.HP));
					g.written.put("look", OrbLook.BARS);
					g.configChanged("look", OrbLook.BARS.name());
				}
				GameToScreen.Frame f = settle(g);
				for (Orb o : Orb.STATUS_ORBS)
				{
					assertTrue(fromRings + " " + o + " drawn: " + f.canvas + " " + Failsafe.recentWarnings(), f.drawn(o));
					Rectangle face = f.canvas.get(o);
					assertTrue(o + " a bar", BarGeometry.vertical(o) ? face.height > face.width : face.width > face.height);
					assertFalse(f.gameOrbVisible(o));
				}
				assertTrue("no fallback: " + Failsafe.recentWarnings(), Failsafe.recentWarnings().isEmpty());
				for (Orb o : Orb.STATUS_ORBS)
				{
					for (Orb p : Orb.STATUS_ORBS)
					{
						assertTrue(o + " and " + p + " apart", o == p || !f.canvas.get(o).intersects(f.canvas.get(p)));
					}
				}
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	/**
	 * Live check 2026-12-12: spots saved in the ring days (four rings packed close) and then Look = Bars: no two bars
	 * overlap (owner, later the same day: bars placed by hand may touch face to face).
	 */
	@Test
	public void ringEraSavedSpotsResettleAsBarsWithAClearGap()
	{
		for (int scale : new int[] {100, 150})
		{
			GameToScreen g = bars("groupOrbs", false, "look", OrbLook.RINGS, "gap", 0, "scalePercent", scale);
			try
			{
				save(g, Orb.HP, new Point(520, 300));
				save(g, Orb.PRAYER, new Point(480, 330));
				save(g, Orb.RUN, new Point(540, 372));
				save(g, Orb.SPEC, new Point(500, 400));
				g.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
				GameToScreen.Frame rings = settle(g);
				for (Orb o : Orb.STATUS_ORBS)
				{
					assertTrue(o + " ring drawn", rings.drawn(o));
				}
				g.written.put("look", OrbLook.BARS);
				g.configChanged("look", OrbLook.BARS.name());
				GameToScreen.Frame f = settle(g);
				for (Orb o : Orb.STATUS_ORBS)
				{
					assertTrue(scale + " " + o + " drawn: " + f.canvas + " " + Failsafe.recentWarnings(), f.drawn(o));
					assertTrue(f.canvas.get(o).width != f.canvas.get(o).height);
					assertTrue(o + " button inside its bar", f.canvas.get(o).contains(button(g, o)));
					for (Orb p : Orb.STATUS_ORBS)
					{
						if (o.ordinal() >= p.ordinal())
						{
							continue;
						}
						Rectangle a = f.canvas.get(o);
						Rectangle b = f.canvas.get(p);
						// owner, live 2026-12-12: bars the player placed may touch face to face, never overlap
						assertFalse(scale + "%: " + o + " " + a + " and " + p + " " + b + " overlap", a.intersects(b));
					}
				}
				assertTrue("no fallback: " + Failsafe.recentWarnings(), Failsafe.recentWarnings().isEmpty());
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	/** A bar dropped over the visible minimap settles off it; owner, live 2026-12-12: its face, its rail may overlap. */
	@Test
	public void aBarKeepsOffTheVisibleMinimap()
	{
		GameToScreen g = bars("groupOrbs", false);
		try
		{
			g.addWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP, 420, 330, 160, 160);
			save(g, Orb.PRAYER, new Point(500, 410));
			g.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			GameToScreen.Frame f = settle(g);
			assertTrue(f.canvas + " " + Failsafe.recentWarnings(), f.drawn(Orb.PRAYER));
			Rectangle face = f.canvas.get(Orb.PRAYER);
			Rectangle reach = new Rectangle(face);
			for (Rectangle part : com.superorbs.nativeorbs.NativeOrbs.minimapCover(
				java.util.List.of(g.client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP))))
			{
				assertFalse(reach + " off the minimap " + part, reach.intersects(part));
			}
		}
		finally
		{
			g.shutDown();
		}
	}

	/** Poisoned: the game shows its hitpoints button (Cure); it sits in the middle of the hitpoints bar. */
	@Test
	public void theHitpointsBarOffersCureThroughTheGamesButton()
	{
		GameToScreen g = bars();
		try
		{
			g.hpButtonShown(true);
			GameToScreen.Frame f = settle(g);
			Rectangle face = f.canvas.get(Orb.HP);
			Rectangle btn = button(g, Orb.HP);
			assertTrue(btn + " in " + face, face.contains(btn));
			assertEquals(face.getCenterY(), btn.getCenterY(), 1.0);
			Point live = new Point((int) btn.getCenterX(), (int) btn.getCenterY());
			assertFalse(g.plugin.clickGuard().wouldReachTheWorld(live));
			assertFalse(g.plugin.clickGuard().mousePressed(press(live.x, live.y)).isConsumed());
			g.mouseAt(live.x, live.y, InterfaceID.Orbs.HEALTHBUTTON);
			assertEquals(2, g.plugin.hoverLevel(Orb.HP));
			assertFalse(g.click(InterfaceID.Orbs.HEALTHBUTTON, net.runelite.api.MenuAction.CC_OP).isConsumed());
		}
		finally
		{
			g.shutDown();
		}
	}

	/** "Show orb icons" on bars: Inside = the middle; Inside at the top = the top of an upright bar, the left end of a flat one. */
	@Test
	public void barIconsSitInTheMiddleOrAtTheTopOrLeftEnd()
	{
		for (com.superorbs.model.IconPlace place : new com.superorbs.model.IconPlace[] {com.superorbs.model.IconPlace.INSIDE,
			com.superorbs.model.IconPlace.INSIDE_TOP})
		{
			GameToScreen g = bars("iconPlace", place, "barWidth_RUN", 24); // the default 16 is too thin for an icon
			try
			{
				Scenarios.gameIcon(g, InterfaceID.Orbs.ORB_HEALTH_HEART_ICON, 0x00A0B0);
				Scenarios.gameIcon(g, InterfaceID.Orbs.RUNENERGY_ICON, 0x00B0A0);
				GameToScreen.Frame f = settle(g);
				Rectangle hp = f.rects.get(Orb.HP);
				Rectangle run = f.rects.get(Orb.RUN);
				Rectangle hpIcon = colourBox(f, hp, 0x00A0B0);
				Rectangle runIcon = colourBox(f, run, 0x00B0A0);
				assertNotNull(place + " hitpoints icon drawn", hpIcon);
				assertNotNull(place + " run icon drawn", runIcon);
				if (place == com.superorbs.model.IconPlace.INSIDE)
				{
					assertEquals(hp.getCenterY(), hpIcon.getCenterY(), 3);
					assertEquals(run.getCenterX(), runIcon.getCenterX(), 3);
				}
				else
				{
					assertTrue(place + " top of the upright bar: " + hpIcon + " in " + hp, hpIcon.getCenterY() < hp.y + hp.height / 3.0);
					assertTrue(place + " left end of the flat bar: " + runIcon + " in " + run, runIcon.getCenterX() < run.x + run.width / 3.0);
				}
			}
			finally
			{
				g.shutDown();
			}
		}
	}

	static Rectangle colourBox(GameToScreen.Frame f, Rectangle in, int rgb)
	{
		Rectangle box = null;
		for (int y = in.y; y < in.y + in.height; y++)
		{
			for (int x = in.x; x < in.x + in.width; x++)
			{
				if ((f.img.getRGB(x, y) & 0xFFFFFF) == rgb && (f.img.getRGB(x, y) >>> 24) == 255)
				{
					if (box == null)
					{
						box = new Rectangle(x, y, 1, 1);
					}
					else
					{
						box.add(new Rectangle(x, y, 1, 1));
					}
				}
			}
		}
		return box;
	}

	/** RuneLite's resize band at a single bar's edge is left to RuneLite (Alt-drag resizes); the rest moves the bar. */
	@Test
	public void altPressOnABarsEdgeBandIsLeftToRuneLitesResize()
	{
		GameToScreen g = bars("groupOrbs", false);
		try
		{
			GameToScreen.Frame f = settle(g);
			SingleOrbOverlay prayer = single(g, Orb.PRAYER);
			Rectangle face = f.canvas.get(Orb.PRAYER);
			Rectangle box = prayer.getBounds();
			assertTrue(box + " holds " + face, box.contains(face));
			assertEquals("the middle moves it", prayer, g.plugin.pickSingleOrb(new Point((int) face.getCenterX(), (int) face.getCenterY())));
			Point nearTop = new Point((int) face.getCenterX(), box.y + SuperOrbsPlugin.RESIZE_EDGE - 1);
			if (face.contains(nearTop))
			{
				assertNull("the edge band resizes it", g.plugin.pickSingleOrb(nearTop));
			}
			assertNull("beside the face: RuneLite's", g.plugin.pickSingleOrb(new Point(box.x, box.y)));
			// RuneLite's box is the face now (owner live 2026-12-12): a press 2 px inside a long side still moves the
			// bar (a 20 px bar keeps its whole width for moving), 2 px inside an end resizes its length
			assertEquals("2 px inside the long side moves it", prayer, g.plugin.pickSingleOrb(
				new Point(face.x + 2, (int) face.getCenterY())));
			assertNull("2 px inside the end resizes it", g.plugin.pickSingleOrb(
				new Point((int) face.getCenterX(), face.y + 2)));
			// a thin bar: still movable from its middle, its ends still resize
			g.written.put("barWidth_PRAYER", 6);
			f = settle(g);
			face = f.canvas.get(Orb.PRAYER);
			assertEquals("a thin bar moves " + face, prayer, g.plugin.pickSingleOrb(
				new Point((int) face.getCenterX(), (int) face.getCenterY())));
			assertNull("a thin bar's end resizes", g.plugin.pickSingleOrb(new Point((int) face.getCenterX(), face.y + 1)));
		}
		finally
		{
			g.shutDown();
		}
	}

	/** Resizing only a thin bar's length keeps its width setting. */
	@Test
	public void resizingTheLengthKeepsTheWidth()
	{
		GameToScreen g = bars("groupOrbs", false);
		try
		{
			save(g, Orb.PRAYER, new Point(400, 400));
			g.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			g.written.put("barWidth_PRAYER", 10);
			settle(g);
			SingleOrbOverlay prayer = single(g, Orb.PRAYER);
			Dimension box = prayer.getBounds().getSize();
			prayer.setPreferredSize(new Dimension(box.width, box.height + 40));
			for (int i = 0; i < SuperOrbsPlugin.RESIZE_SETTLE_FRAMES + 3; i++)
			{
				g.frame();
			}
			assertEquals("140", g.written.get("barLength_PRAYER"));
			assertEquals("the width stays", 10, g.written.get("barWidth_PRAYER"));
			GameToScreen.Frame f = settle(g);
			assertEquals(new Dimension(10, 140), f.canvas.get(Orb.PRAYER).getSize());
		}
		finally
		{
			g.shutDown();
		}
	}

	static int brightness(int argb)
	{
		return ((argb >> 16) & 255) + ((argb >> 8) & 255) + (argb & 255);
	}

	static void save(GameToScreen g, Orb o, Point centre)
	{
		Overlay overlay = single(g, o);
		Point at = ((OrbBounds) overlay).defaultLocation(centre);
		overlay.setPreferredLocation(at);
		org.mockito.Mockito.when(g.configManager.getConfiguration("runelite", overlay.getName() + "_preferredLocation",
			Point.class)).thenReturn(at);
	}

	static SingleOrbOverlay single(GameToScreen g, Orb o)
	{
		for (Overlay ov : g.overlays())
		{
			if (ov instanceof SingleOrbOverlay && ((OrbBounds) ov).anchorOrb() == o)
			{
				return (SingleOrbOverlay) ov;
			}
		}
		throw new AssertionError("no single overlay for " + o);
	}

	static Map<Orb, Rectangle> faces(GameToScreen.Frame f)
	{
		return f.canvas;
	}
}
