package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.layout.Arrangement;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.PrayerTextMode;
import com.superorbs.nativeorbs.ClickGuard;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.nativeorbs.OrbWidgets;
import com.superorbs.render.OrbShape;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.MenuAction;
import net.runelite.api.events.MenuOptionClicked;
import org.junit.After;
import org.junit.Test;

/**
 * GitHub issue 1 ("Prayer orb"): "It shows tooltip, no matter if it on or not. And half the top right of the orb,
 * isn't clickable".
 *
 * <p>Click area, the whole way a left click takes: the game picks the widget under the pointer (the orb's button,
 * clipped by its box and every container above it, as the game clips), the plugin's click guard sees the press, and
 * the plugin's click check sees the action. Just inside the face's edge in all eight compass directions the click must
 * be the orb's own action; just outside it must never be an orb's action.
 *
 * <p>On the build the Plugin Hub served when the report came in (3c9449d by the project's notes; the reporter's own
 * build is not known) the click tests here fail: the game's button was its own 26-pixel-high rectangle in the middle of
 * the 32-pixel face, so the top and bottom rows of every face did nothing (more at other sizes and looks), and its
 * corners clicked outside a round face. Since "Every pixel of a status orb's face is the game's button" (da3b4d6) they
 * pass. The report's exact shape ("top right") was not reproduced.
 *
 * <p>Tooltip: every path that can put a box on the prayer orb, and switching each off while the mouse rests on it.
 */
public class Issue1ClickAreaTest
{
	private static final javax.swing.JPanel CANVAS = new javax.swing.JPanel();
	private static final double[][] COMPASS = {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}};
	private static final String[] NAMES = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

	@After
	public void restore()
	{
		GameToScreen.relativePrayerButton = null;
	}

	private static Rectangle rect(Fake f)
	{
		return new Rectangle(f.canvasX(), f.canvasY(), f.width, f.height);
	}

	/** What the game shows of a widget: its rectangle cut by every layer above it. */
	private static Rectangle visible(Fake f)
	{
		Rectangle r = rect(f);
		for (Fake p = f.parent; p != null; p = p.parent)
		{
			r = r.intersection(rect(p));
		}
		return r;
	}

	/** The orb button the game's left click goes to at a canvas point (the last one drawn wins); 0 = the world. */
	private static int gameTarget(GameToScreen g, int x, int y)
	{
		int hit = 0;
		for (Orb o : Orb.STATUS_ORBS)
		{
			Fake[] w = g.gameOrb(o);
			if (!w[0].w.isHidden() && !w[1].w.isHidden() && visible(w[1]).contains(x, y))
			{
				hit = OrbWidgets.normal(o)[1];
			}
		}
		return hit;
	}

	/** The orb button whose game action a left click at the point runs; 0 = none (swallowed, dropped, or the world's). */
	private static int routed(GameToScreen g, int x, int y)
	{
		// the pointer arrives (a bar's button follows it in the next widget pass), then the game builds its menu
		g.mouseAt(x, y, 0);
		if (g.config.look() == OrbLook.BARS)
		{
			g.frame();
		}
		int target = gameTarget(g, x, y);
		g.mouseAt(x, y, target);
		ClickGuard guard = g.plugin.clickGuard();
		MouseEvent press = new MouseEvent(CANVAS, MouseEvent.MOUSE_PRESSED, 0, InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false,
			MouseEvent.BUTTON1);
		guard.mousePressed(press);
		guard.mouseReleased(new MouseEvent(CANVAS, MouseEvent.MOUSE_RELEASED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1));
		if (press.isConsumed())
		{
			return 0; // the plugin swallowed it: nothing happens
		}
		MenuOptionClicked e = g.click(target, target == 0 ? MenuAction.WALK : MenuAction.CC_OP);
		return e.isConsumed() ? 0 : target;
	}

	private static GameToScreen settled(int w, int h, Object... kv)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, kv));
		g.resizeCanvas(w, h);
		g.keep = false;
		// every orb has its action (the hitpoints button shows only with Cure, the special one with a special attack)
		g.hpButtonShown(true);
		g.specButtonShown(true);
		for (int i = 0; i < 10; i++)
		{
			g.frame();
		}
		// many frames follow: their picture is not looked at
		g.frameImageWidth = g.frameImageHeight = 8;
		return g;
	}

	/** The last face pixel and the first pixel off the face, from the middle outwards in one direction. */
	private static int[] edge(OrbShape shape, Rectangle face, double[] dir)
	{
		double len = Math.hypot(dir[0], dir[1]);
		int inX = (int) Math.floor(face.getCenterX());
		int inY = (int) Math.floor(face.getCenterY());
		for (double t = 0; t < face.width + face.height; t += 0.25)
		{
			int x = (int) Math.floor(face.getCenterX() + t * dir[0] / len);
			int y = (int) Math.floor(face.getCenterY() + t * dir[1] / len);
			if (!shape.containsPixel(face, x, y, face.width / 2.0))
			{
				return new int[]{inX, inY, x, y};
			}
			inX = x;
			inY = y;
		}
		throw new AssertionError("no edge of " + face);
	}

	/** Checks the eight directions of every drawn status orb; returns what went wrong ("" = nothing). */
	private static List<String> check(GameToScreen g, OrbLook look, String what, int[] drawnOut)
	{
		List<String> wrong = new ArrayList<>();
		OrbShape shape = OrbShape.forLook(look);
		Frame f = g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!f.drawn(o) || g.gameOrb(o)[0].opacity != 255)
			{
				continue; // not ours this frame (no room): the game's own orb is on show
			}
			drawnOut[0]++;
			Rectangle face = new Rectangle(f.canvas.get(o));
			for (int d = 0; d < COMPASS.length; d++)
			{
				int[] p = edge(shape, face, COMPASS[d]);
				if (p[0] < 0 || p[1] < 0 || p[0] >= g.canvasW || p[1] >= g.canvasH)
				{
					continue;
				}
				if (routed(g, p[0], p[1]) != OrbWidgets.normal(o)[1])
				{
					wrong.add(what + ": " + o + " " + NAMES[d] + " just inside " + p[0] + "," + p[1] + " of face " + face
						+ " is not its action (button " + rect(g.gameOrb(o)[1]) + " shown " + visible(g.gameOrb(o)[1]) + ")");
				}
				if (p[2] >= 0 && p[3] >= 0 && p[2] < g.canvasW && p[3] < g.canvasH && routed(g, p[2], p[3]) != 0)
				{
					// a neighbour's own face may lie there (touching rings): that is the neighbour's click, rightly
					boolean neighbour = false;
					for (Orb n : Orb.STATUS_ORBS)
					{
						Rectangle nf = n == o ? null : f.canvas.get(n);
						neighbour |= nf != null && shape.containsPixel(nf, p[2], p[3], nf.width / 2.0);
					}
					if (!neighbour)
					{
						wrong.add(what + ": " + o + " " + NAMES[d] + " just outside " + p[2] + "," + p[3] + " of face " + face
							+ " still runs an orb action");
					}
				}
			}
		}
		return wrong;
	}

	@Test
	public void theWholeFaceIsTheOrbsActionInEveryLookSizeAndWindow()
	{
		List<String> wrong = new ArrayList<>();
		int[] drawn = {0};
		// 1273 x 672 is the canvas of the live check of this issue
		for (int[] canvas : new int[][]{{1273, 672}, {1200, 1000}})
		{
			for (OrbLook look : OrbLook.values())
			{
				for (boolean grouped : new boolean[]{true, false})
				{
					for (int scale : new int[]{60, 100, 137, 200})
					{
						GameToScreen g = settled(canvas[0], canvas[1], "look", look, "groupOrbs", grouped, "scalePercent", scale);
						wrong.addAll(check(g, look, canvas[0] + "x" + canvas[1] + " " + look + (grouped ? " group " : " single ")
							+ scale + "%", drawn));
						g.shutDown();
					}
				}
			}
		}
		assertTrue("orbs checked: " + drawn[0], drawn[0] > 250);
		assertTrue(wrong.size() + " wrong: " + wrong, wrong.isEmpty());
	}

	/** The game sizes the prayer button from its box (box width minus 8): still the whole prayer face. */
	@Test
	public void thePrayerButtonTheGameSizesFromItsBoxCoversTheWholeFace()
	{
		GameToScreen.relativePrayerButton = 8;
		List<String> wrong = new ArrayList<>();
		int[] drawn = {0};
		for (OrbLook look : OrbLook.values())
		{
			for (int scale : new int[]{60, 100, 200})
			{
				GameToScreen g = settled(1273, 672, "look", look, "scalePercent", scale);
				wrong.addAll(check(g, look, look + " " + scale + "%", drawn));
				g.shutDown();
			}
		}
		assertTrue(wrong.size() + " wrong: " + wrong, wrong.isEmpty());
	}

	/** Grouped orbs in every arrangement and gap, touching ones included. */
	@Test
	public void theWholeFaceIsTheOrbsActionInEveryArrangementAndGap()
	{
		List<String> wrong = new ArrayList<>();
		int[] drawn = {0};
		for (OrbLook look : new OrbLook[]{OrbLook.RINGS, OrbLook.CLASSIC, OrbLook.SQUARE, OrbLook.ROUNDED_SQUARE})
		{
			for (Arrangement a : Arrangement.values())
			{
				for (int gap : new int[]{0, 1, 8})
				{
					GameToScreen g = settled(1273, 672, "look", look, "arrangement", a, "gap", gap);
					wrong.addAll(check(g, look, look + " " + a + " gap " + gap, drawn));
					g.shutDown();
				}
			}
		}
		assertTrue(wrong.size() + " wrong: " + wrong, wrong.isEmpty());
	}

	private static GameToScreen praying(Object... kv)
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, kv));
		g.writesStick = true;
		Scenarios.praying(g);
		return g;
	}

	private static void set(GameToScreen g, String key, Object value)
	{
		g.written.put(key, value);
		g.configChanged(key, String.valueOf(value));
	}

	@Test
	public void thePrayerBoxGoesTheMomentItsSettingIsSwitchedOff()
	{
		GameToScreen g = praying("prayerTooltip", true);
		Frame on = g.hoverOn(Orb.PRAYER).frame();
		assertEquals("the box shows while the setting is on: " + on.tooltips, 1, on.tooltips.size());
		// switched off with the mouse still resting on the orb: gone in the next frame, and it stays gone
		set(g, "prayerTooltip", false);
		assertTrue("no box once switched off", g.frame().tooltips.isEmpty());
		assertTrue("still none", g.frame().tooltips.isEmpty());
		// away and back, and after a second switch on and off
		g.mouseAt(0, 0, 0);
		g.frame();
		assertTrue("none after hovering again", g.hoverOn(Orb.PRAYER).frame().tooltips.isEmpty());
		set(g, "prayerTooltip", true);
		assertEquals(1, g.hoverOn(Orb.PRAYER).frame().tooltips.size());
		set(g, "prayerTooltip", false);
		assertTrue("none after the second switch off", g.frame().tooltips.isEmpty());
		g.shutDown();
	}

	/**
	 * The plugin's other boxes on the prayer orb do not belong to "Prayer hover tooltip": each has its own setting and
	 * goes when that one is switched off. With all three off the plugin draws nothing on a hovered prayer orb.
	 */
	@Test
	public void withTheTooltipOffOnlyItsOwnOtherSettingsShowABox()
	{
		// "Prayer time line: Time only" shows the points while a prayer is on (the orb shows time then)
		GameToScreen time = praying("prayerTextMode", PrayerTextMode.TIME_ONLY);
		Frame f = time.hoverOn(Orb.PRAYER).frame();
		assertEquals("the points box of Time only: " + f.tooltips, 1, f.tooltips.size());
		assertTrue(f.tooltips.get(0), f.tooltips.get(0).startsWith("Prayer points: 43/99"));
		set(time, "prayerTextMode", PrayerTextMode.POINTS);
		assertTrue("gone with Time only", time.frame().tooltips.isEmpty());
		time.shutDown();
		// "Quick prayer preview" in the hover box
		GameToScreen quick = praying("quickPrayerPreview", true, "quickPrayerPreviewPlace",
			com.superorbs.model.QuickPreviewPlace.IN_HOVER_BOX);
		assertEquals("the quick prayer box", 1, quick.hoverOn(Orb.PRAYER).frame().tooltips.size());
		set(quick, "quickPrayerPreview", false);
		assertTrue("gone with the preview", quick.frame().tooltips.isEmpty());
		quick.shutDown();
		// everything off (the defaults): nothing of ours on a hovered prayer orb
		GameToScreen off = praying();
		Frame none = off.hoverOn(Orb.PRAYER).frame();
		assertTrue("no box: " + none.tooltips, none.tooltips.isEmpty());
		assertEquals("no preview", "", none.preview);
		off.shutDown();
	}
}
