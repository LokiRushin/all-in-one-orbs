package com.superorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.stretchedmode.StretchedModePlugin;
import net.runelite.client.plugins.stretchedmode.TranslateMouseListener;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

/**
 * Owner live 2026-12-12 (Hub build, standard RuneLite, Main profile): "I can't move the orbs or anything around with
 * Alt now." His keys (owner-main-alt-layout.properties: Bars, single orbs, hidden detached minimap, RuneLite's minimap
 * overlay already dragged to CENTER -549:-339, Stretched Mode on). Mouse events go through RuneLite's real
 * MouseManager with Stretched Mode's translator and another plugin's listener put at the front after it. RuneLite's
 * own Alt handling (OverlayRenderer) is modelled: the smallest overlay under the mouse gets the press, and acts only
 * when it is movable.
 */
public class OwnerAltDragGameToScreenTest
{
	private static final Canvas MOUSE = new Canvas();
	private static final Dimension LOGICAL = new Dimension(1260, 700);
	private static final Dimension DISPLAY = new Dimension(2520, 1400);

	static Properties keys() throws Exception
	{
		Properties p = new Properties();
		try (java.io.InputStream in = OwnerAltDragGameToScreenTest.class.getResourceAsStream("owner-main-alt-layout.properties"))
		{
			p.load(in);
		}
		return p;
	}

	private static MouseEvent event(int type, Point at, int button)
	{
		int x = (int) Math.ceil(at.x * (DISPLAY.width / LOGICAL.getWidth()));
		int y = (int) Math.ceil(at.y * (DISPLAY.height / LOGICAL.getHeight()));
		int mods = button == MouseEvent.BUTTON3 ? MouseEvent.BUTTON3_DOWN_MASK : MouseEvent.BUTTON1_DOWN_MASK;
		return new MouseEvent(MOUSE, type, 0, type == MouseEvent.MOUSE_RELEASED ? 0 : mods, x, y, 1, false,
			type == MouseEvent.MOUSE_DRAGGED ? MouseEvent.NOBUTTON : button);
	}

	/** RuneLite's RESIZABLE_MINIMAP_WIDGET: movable, bounds = its widget's (our orbs' container, grown by us). */
	private static Overlay coreMinimap(Rectangle[] bounds)
	{
		Overlay core = new Overlay()
		{
			{
				setMovable(true);
			}

			@Override
			public String getName()
			{
				return "RESIZABLE_MINIMAP_WIDGET";
			}

			@Override
			public Rectangle getBounds()
			{
				return bounds[0];
			}

			@Override
			public Dimension render(java.awt.Graphics2D g)
			{
				return null;
			}
		};
		return core;
	}

	/** Another plugin's movable overlay. */
	private static Overlay other(Rectangle at)
	{
		Overlay o = new Overlay()
		{
			{
				setMovable(true);
			}

			@Override
			public String getName()
			{
				return "SomeOtherPluginOverlay";
			}

			@Override
			public Rectangle getBounds()
			{
				return at;
			}

			@Override
			public Dimension render(java.awt.Graphics2D g)
			{
				return null;
			}
		};
		return o;
	}

	/** OverlayRenderer: the smallest overlay under the mouse is the hovered one; a press acts on it only if movable. */
	private static Overlay runeLiteActsOn(GameToScreen game, Point p)
	{
		List<Overlay> all = new ArrayList<>(game.overlays());
		all.addAll(game.foreignOverlays);
		Overlay best = null;
		long area = Long.MAX_VALUE;
		for (Overlay o : all)
		{
			Rectangle b = o instanceof com.superorbs.overlay.CoreMinimapShield
				? ((com.superorbs.overlay.CoreMinimapShield) o).area() : o.getBounds();
			if (b != null && !b.isEmpty() && b.contains(p) && (long) b.width * b.height <= area)
			{
				area = (long) b.width * b.height;
				best = o;
			}
		}
		return best != null && best.isMovable() ? best : null;
	}

	/**
	 * One frame, with RuneLite's WidgetOverlay of the minimap at his saved spot (CENTER -549:-339) as it renders: the
	 * spot clamped into the canvas by the overlay's size (OverlayRenderer.clampOverlayLocation), the container forced
	 * there; its bounds are the overlay's bounds.
	 */
	private static GameToScreen.Frame frame(GameToScreen game, Rectangle[] coreBounds)
	{
		com.superorbs.nativeorbs.Fake container = game.gameOrb(Orb.RUN)[0].parent;
		Rectangle b = container.w.getBounds();
		int x = Math.max(0, Math.min(LOGICAL.width / 2 - 549, LOGICAL.width - b.width));
		int y = Math.max(0, Math.min(LOGICAL.height / 2 - 339, LOGICAL.height - b.height));
		Point parent = container.parent == null ? new Point() : container.parent.w.getBounds().getLocation();
		container.w.setForcedPosition(x - parent.x, y - parent.y);
		container.w.revalidate();
		GameToScreen.Frame f = game.frame();
		coreBounds[0] = container.w.getBounds();
		return f;
	}

	@Test
	public void withHisKeysAltDragMovesEachFaceAndLeavesEverythingElseToRuneLite() throws Exception
	{
		Properties keys = keys();
		GameToScreen game = OwnerMainGoldenTest.game(keys, LOGICAL.width, LOGICAL.height);
		Rectangle[] coreBounds = {new Rectangle()};
		Overlay core = coreMinimap(coreBounds);
		game.foreignOverlays.add(core);
		Point free = null;
		try
		{
			new MapControlsGameToScreenTest.Controls(game, false);
			game.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			OwnerMainGoldenTest.runeLiteLoads(game, keys);
			// Stretched Mode first, then another plugin's listener put at the front after it
			MouseManager mouse = game.plugin.mouseManager;
			mouse.registerMouseListener(0, new TranslateMouseListener(game.client));
			mouse.registerMouseListener(0, new net.runelite.client.input.MouseAdapter()
			{
			});
			when(game.client.isStretchedEnabled()).thenReturn(true);
			when(game.client.getStretchedDimensions()).thenReturn(DISPLAY);
			game.plugin.onPluginChanged(new PluginChanged(new StretchedModePlugin(), true));
			GameToScreen.Frame f = null;
			for (int i = 0; i < 30; i++)
			{
				f = frame(game, coreBounds);
			}
			f = frame(game, coreBounds);
			assertTrue("the container is grown by us " + coreBounds[0],
				(long) coreBounds[0].width * coreBounds[0].height >= (long) LOGICAL.width * LOGICAL.height / 4);
			Rectangle shield = game.plugin.coreShield().area();
			assertNotNull("RuneLite's grown minimap overlay is shielded", shield);
			assertTrue("the shield covers its part on the canvas but one column " + shield + " " + coreBounds[0],
				shield.width >= Math.min(coreBounds[0].getMaxX(), LOGICAL.width) - Math.max(coreBounds[0].x, 0) - 1);

			game.plugin.singleDrag().hotkey().hotkeyPressed();
			List<Orb> faces = new ArrayList<>();
			for (Orb o : Orb.values())
			{
				if (f.drawn(o))
				{
					faces.add(o);
				}
			}
			assertTrue("his faces drawn " + faces, faces.size() >= 5);
			for (Orb o : faces)
			{
				Rectangle face = frame(game, coreBounds).canvas.get(o);
				Point from = new Point((int) face.getCenterX(), (int) face.getCenterY());
				Point to = new Point(from.x + (from.x > LOGICAL.width / 2 ? -60 : 60), from.y + (from.y > LOGICAL.height / 2 ? -40 : 40));
				assertTrue(o + " Alt-press on the face taken by us",
					mouse.processMousePressed(event(MouseEvent.MOUSE_PRESSED, from, MouseEvent.BUTTON1)).isConsumed());
				assertTrue(mouse.processMouseDragged(event(MouseEvent.MOUSE_DRAGGED, to, MouseEvent.BUTTON1)).isConsumed());
				assertTrue(mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, to, MouseEvent.BUTTON1)).isConsumed());
				GameToScreen.Frame after = null;
				for (int i = 0; i < 5; i++)
				{
					after = frame(game, coreBounds);
				}
				Rectangle moved = after.canvas.get(o);
				assertNotNull(o + " still drawn", moved);
				Point centre = new Point((int) moved.getCenterX(), (int) moved.getCenterY());
				assertTrue(o + " moved toward the drop: " + from + " -> " + centre + " (dropped at " + to + ")",
					centre.distance(to) < from.distance(to) / 2);
			}

			// an empty spot of the canvas: only RuneLite's grown minimap overlay is under it
			GameToScreen.Frame now = frame(game, coreBounds);
			for (int y = 20; y < LOGICAL.height - 20 && free == null; y += 20)
			{
				for (int x = 20; x < LOGICAL.width - 20 && free == null; x += 20)
				{
					Point p = new Point(x, y);
					boolean ours = false;
					for (Overlay ov : game.overlays())
					{
						Rectangle b = ov.getBounds();
						ours |= !(ov instanceof com.superorbs.overlay.CoreMinimapShield) && b != null && b.contains(p);
					}
					for (Rectangle r : now.canvas.values())
					{
						ours |= r != null && r.contains(p);
					}
					if (!ours && coreBounds[0].contains(p))
					{
						free = p;
					}
				}
			}
			assertNotNull("an empty spot on the grown overlay", free);
			MouseEvent press = event(MouseEvent.MOUSE_PRESSED, free, MouseEvent.BUTTON1);
			assertFalse("Alt-press on empty canvas is not swallowed by us", mouse.processMousePressed(press).isConsumed());
			mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, free, MouseEvent.BUTTON1));
			assertTrue("RuneLite does not drag its grown minimap overlay from there", runeLiteActsOn(game, free) == null);
			MouseEvent right = event(MouseEvent.MOUSE_PRESSED, free, MouseEvent.BUTTON3);
			assertFalse(mouse.processMousePressed(right).isConsumed());
			mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, free, MouseEvent.BUTTON3));
			assertTrue("nor resets it (Alt+right-click)", runeLiteActsOn(game, free) == null);

			// another plugin's overlay on that spot: RuneLite moves it as usual
			Overlay theirs = other(new Rectangle(free.x - 10, free.y - 10, 40, 30));
			game.foreignOverlays.add(theirs);
			assertFalse("Alt-press on another plugin's overlay is not swallowed",
				mouse.processMousePressed(event(MouseEvent.MOUSE_PRESSED, free, MouseEvent.BUTTON1)).isConsumed());
			mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, free, MouseEvent.BUTTON1));
			assertTrue("RuneLite drags the other plugin's overlay", runeLiteActsOn(game, free) == theirs);
			game.plugin.singleDrag().hotkey().hotkeyReleased();
		}
		finally
		{
			game.shutDown();
		}
		assertTrue("RuneLite's minimap overlay is left as it was", core.isMovable());
		assertTrue("no shield after shutdown", game.plugin.coreShield().area() == null);
	}
}
