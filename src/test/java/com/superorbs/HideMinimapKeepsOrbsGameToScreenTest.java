package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import java.awt.Canvas;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.EnumMap;
import java.util.Map;
import org.junit.Test;

/**
 * Tester 2026-12-12: with "Move orbs as a group" off, clicking the minimap eye (Hide minimap) moved the orbs. In
 * Bars the default spots kept off the visible minimap, so hiding it let them slide into its place. Hiding or showing
 * the minimap now moves nothing, placed or not, in every look, with and without Detached minimap.
 */
public class HideMinimapKeepsOrbsGameToScreenTest
{
	private static MouseEvent mouse(int type, Point at)
	{
		return new MouseEvent(new Canvas(), type, 0, type == MouseEvent.MOUSE_RELEASED ? 0 : MouseEvent.BUTTON1_DOWN_MASK,
			at.x, at.y, 1, false, type == MouseEvent.MOUSE_DRAGGED ? MouseEvent.NOBUTTON : MouseEvent.BUTTON1);
	}

	@Test
	public void hidingAndShowingTheMinimapMovesNoOrb()
	{
		for (OrbLook look : OrbLook.values())
		{
			for (boolean detached : new boolean[] {false, true})
			{
				String what = look + " detached=" + detached;
				GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "look", look,
					"detachedMinimap", detached, "minimapToggleButton", true));
				game.writesStick = true;
				try
				{
					new MapControlsGameToScreenTest.Controls(game, false);
					GameToScreen.Frame f = null;
					for (int i = 0; i < 20; i++)
					{
						f = game.frame();
					}
					// one orb placed by hand, the rest on their default spots
					Rectangle hp = f.canvas.get(Orb.HP);
					Point from = new Point((int) hp.getCenterX(), (int) hp.getCenterY());
					Point to = new Point(300, 300);
					game.plugin.singleDrag().hotkey().hotkeyPressed();
					game.plugin.singleDrag().mousePressed(mouse(MouseEvent.MOUSE_PRESSED, from));
					game.plugin.singleDrag().mouseDragged(mouse(MouseEvent.MOUSE_DRAGGED, to));
					game.plugin.singleDrag().mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, to));
					game.plugin.singleDrag().hotkey().hotkeyReleased();
					for (int i = 0; i < 20; i++)
					{
						f = game.frame();
					}
					Map<Orb, Rectangle> before = new EnumMap<>(f.canvas);
					assertTrue(what + " drawn " + before, before.size() >= 4);
					for (boolean hide : new boolean[] {true, false, true})
					{
						game.written.put("hideMinimap", hide);
						game.configChanged("hideMinimap", String.valueOf(hide));
						for (int i = 0; i < 30; i++)
						{
							f = game.frame();
						}
						assertEquals(what + " hideMinimap=" + hide, before, new EnumMap<>(f.canvas));
					}
				}
				finally
				{
					game.shutDown();
				}
			}
		}
	}
}
