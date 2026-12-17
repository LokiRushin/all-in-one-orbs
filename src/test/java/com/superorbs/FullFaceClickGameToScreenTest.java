package com.superorbs;

import static org.junit.Assert.assertTrue;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.nativeorbs.ClickGuard;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.render.OrbShape;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import org.junit.Test;

/**
 * Tester feedback 2026-12-12 (clip G, clip E): a click on the edge of a face (the ring's border, a square's bottom
 * rows) did nothing, because the game's button was the native 50 x 26 spot (or the inscribed square of a single
 * ring) and the rest of the face was only "consumed". Now every pixel of every painted face lies on its own orb's
 * game button (so the first click there is the game's own action), the button is never clipped by its box, and a
 * button pixel outside the face (a ring's corners) is consumed, never the orb.
 */
public class FullFaceClickGameToScreenTest
{
	private static final javax.swing.JPanel CANVAS = new javax.swing.JPanel();

	private static Rectangle rect(Fake f)
	{
		return new Rectangle(f.canvasX(), f.canvasY(), f.width, f.height);
	}

	private static GameToScreen settled(OrbLook look, boolean grouped, int scale)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "look", look, "groupOrbs", grouped,
			"scalePercent", scale));
		g.resizeCanvas(1200, 1000);
		g.hpButtonShown(true);
		g.specButtonShown(true);
		for (int i = 0; i < 10; i++)
		{
			g.frame();
		}
		return g;
	}

	/** Returns the face pixels checked. */
	private static int check(GameToScreen g, Frame f, OrbLook look, String what)
	{
		OrbShape shape = OrbShape.forLook(look);
		ClickGuard guard = g.plugin.clickGuard();
		int pixels = 0;
		int drawn = 0;
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!f.drawn(o) || g.gameOrb(o)[0].opacity != 255)
			{
				continue;
			}
			drawn++;
			Rectangle face = f.canvas.get(o);
			Rectangle btn = rect(g.gameOrb(o)[1]);
			Rectangle box = rect(g.gameOrb(o)[0]);
			assertTrue(what + ": " + o + " button " + btn + " inside its box " + box + " (never clipped)", box.contains(btn));
			for (int y = face.y; y < face.y + face.height; y++)
			{
				for (int x = face.x; x < face.x + face.width; x++)
				{
					if (!shape.containsPixel(face, x, y, face.width / 2.0))
					{
						continue;
					}
					pixels++;
					if (!btn.contains(x, y))
					{
						throw new AssertionError(what + ": " + o + " face pixel " + x + "," + y + " (face " + face
							+ ") is not on the game's button " + btn);
					}
					for (Orb p : Orb.STATUS_ORBS)
					{
						if (p != o && g.gameOrb(p)[0].opacity == 255 && rect(g.gameOrb(p)[1]).contains(x, y))
						{
							throw new AssertionError(what + ": " + p + "'s button lies on the " + o + " face at " + x + "," + y);
						}
					}
				}
			}
			// a button pixel off the face (the corners of a ring's square) is never the orb: the press is consumed
			for (int y = btn.y; y < btn.y + btn.height; y++)
			{
				for (int x = btn.x; x < btn.x + btn.width; x++)
				{
					if (shape.containsPixel(face, x, y, face.width / 2.0))
					{
						continue;
					}
					MouseEvent e = new MouseEvent(CANVAS, MouseEvent.MOUSE_PRESSED, 0, InputEvent.BUTTON1_DOWN_MASK, x, y,
						1, false, MouseEvent.BUTTON1);
					guard.mousePressed(e);
					guard.mouseReleased(new MouseEvent(CANVAS, MouseEvent.MOUSE_RELEASED, 0, 0, x, y, 1, false,
						MouseEvent.BUTTON1));
					if (!e.isConsumed())
					{
						throw new AssertionError(what + ": a press at " + x + "," + y + " off the " + o + " face " + face
							+ " reaches its button " + btn);
					}
				}
			}
		}
		// separate bars at 200 % do not fit the test canvas beside the minimap (nothing drawn, as before this fix)
		assertTrue(what + ": orbs drawn " + drawn, drawn >= 3 || what.startsWith("Bars single 200"));
		return pixels;
	}

	@Test
	public void everyFacePixelOfEveryLookIsTheGamesButton()
	{
		int total = 0;
		for (OrbLook look : OrbLook.values())
		{
			for (boolean grouped : new boolean[] {true, false})
			{
				for (int scale : new int[] {60, 100, 137, 200})
				{
					GameToScreen g = settled(look, grouped, scale);
					total += check(g, g.frame(), look, look + (grouped ? " group" : " single") + " " + scale + "%");
				}
			}
		}
		assertTrue("face pixels checked", total > 50_000);
	}

	@Test
	public void theSquaresBottomEdgeIsTheOrbNotTheTabBelow()
	{
		// clip E: the bottom rows of the run square showed the side panel's tab (and the covered veil) instead of
		// Toggle Run
		GameToScreen g = settled(OrbLook.SQUARE, false, 100);
		Frame f = g.frame();
		Rectangle face = f.canvas.get(Orb.RUN);
		Rectangle btn = rect(g.gameOrb(Orb.RUN)[1]);
		Point bottom = new Point((int) face.getCenterX(), face.y + face.height - 1);
		assertTrue("bottom row " + bottom + " on the run button " + btn, btn.contains(bottom));
		Point top = new Point((int) face.getCenterX(), face.y);
		assertTrue("top row " + top + " on the run button " + btn, btn.contains(top));
	}

	/**
	 * Nothing outside the face is the orb, for the right-click menu too: where the face's box corner lies off a round
	 * or rounded face (on the game's button now), the game's entries of that orb's button leave the menu; on the face
	 * they stay.
	 */
	@Test
	public void offTheFaceTheMenuHasNoOrbEntry()
	{
		for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.CLASSIC, OrbLook.ROUNDED_SQUARE, OrbLook.SQUARE})
		{
			GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "look", look,
				"scalePercent", 200));
			try
			{
				net.runelite.client.eventbus.EventBus events = new net.runelite.client.eventbus.EventBus();
				events.register(g.plugin);
				Frame f = null;
				for (int i = 0; i < 10; i++)
				{
					f = g.frame();
				}
				Orb orb = null;
				for (Orb o : Orb.STATUS_ORBS)
				{
					if (orb == null && f.drawn(o) && g.buttonBox(o).equals(f.canvas.get(o)))
					{
						orb = o;
					}
				}
				assertTrue(look + ": an orb whose button is its face " + f.canvas, orb != null);
				Rectangle face = f.canvas.get(orb);
				int buttonId = orb == Orb.HP ? net.runelite.api.gameval.InterfaceID.Orbs.HEALTHBUTTON
					: orb == Orb.PRAYER ? net.runelite.api.gameval.InterfaceID.Orbs.PRAYERBUTTON
					: orb == Orb.RUN ? net.runelite.api.gameval.InterfaceID.Orbs.RUNBUTTON
					: net.runelite.api.gameval.InterfaceID.Orbs.SPECBUTTON;
				FakeMenu menu = new FakeMenu(g.client);
				OrbShape shape = OrbShape.forLook(look);
				for (Point p : new Point[] {new Point(face.x, face.y), new Point((int) face.getCenterX(), (int) face.getCenterY())})
				{
					menu.hover(g.client, p.x, p.y, "Activate", "Activate");
					for (net.runelite.api.MenuEntry e : menu.entries)
					{
						if (e.getType() == net.runelite.api.MenuAction.CC_OP)
						{
							org.mockito.Mockito.when(e.getParam1()).thenReturn(buttonId);
						}
					}
					events.post(new net.runelite.api.events.ClientTick());
					events.post(new net.runelite.api.events.PostMenuSort());
					boolean onFace = shape.containsPixel(face, p.x, p.y, face.width / 2.0);
					boolean orbEntry = menu.entries.stream().anyMatch(e -> e.getType() == net.runelite.api.MenuAction.CC_OP
						&& e.getParam1() == buttonId);
					assertTrue(look + " at " + p + " (on the face " + onFace + "): orb entry " + orbEntry, orbEntry == onFace);
				}
				assertTrue(look + ": the corner case is tested", look == OrbLook.SQUARE
					|| !shape.containsPixel(face, face.x, face.y, face.width / 2.0));
			}
			finally
			{
				g.shutDown();
			}
		}
	}
}
