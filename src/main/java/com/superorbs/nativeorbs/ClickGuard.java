package com.superorbs.nativeorbs;

import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.ArrayList;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.input.MouseListener;

/**
 * Spec R3: a left click on a ring that would reach the game world (the player walks away) is consumed instead, so a
 * miss does nothing. A click is left alone when it lands on one of the game's own orb circles (the game handles it),
 * while a menu is open or with any other button.
 *
 * <p>Uses RuneLite's {@code MouseManager} like many hub plugins do: it consumes the event, nothing is rebuilt or
 * reflected. The rings and click targets are snapshots set on the client thread each frame; the events come from the
 * AWT thread.
 */
public final class ClickGuard implements MouseListener
{
	private final Client client;
	/** One immutable snapshot: both lists change together (no half-updated state between two writes). */
	private volatile Snapshot snap = Snapshot.EMPTY;
	/** The rings drawn right now (client thread writes them in render): a ring is guarded from its first frame. */
	private volatile java.util.function.Supplier<Collection<Rectangle>> drawnNow = Collections::emptyList;
	private boolean pressConsumed;
	/**
	 * Final review I1: the faces of rings whose left click, at the last client tick, belonged to another interface
	 * drawn over the orb's own button (bank, inventory, chatbox). A press there is swallowed: it does nothing rather
	 * than something the player cannot see.
	 */
	private volatile java.util.Map<com.superorbs.model.Orb, Rectangle> covered = Collections.emptyMap();
	private volatile OrbShape coveredShape = OrbShape.CIRCLE;
	/** Second review Important 1: told (AWT thread) which orb's covered face just swallowed a press. */
	private volatile java.util.function.Consumer<com.superorbs.model.Orb> onCoveredClick = o -> { };

	private static final class Snapshot
	{
		static final Snapshot EMPTY = new Snapshot(Collections.emptyList(), Collections.emptyList(), OrbShape.CIRCLE, Collections.emptyList());
		final List<Rectangle> rings;
		final List<Rectangle> targets;
		final OrbShape shape;
		final List<Rectangle> compass;

		Snapshot(List<Rectangle> rings, List<Rectangle> targets, OrbShape shape, List<Rectangle> compass)
		{
			this.rings = rings;
			this.targets = targets;
			this.shape = shape;
			this.compass = compass;
		}
	}

	public ClickGuard(Client client)
	{
		this.client = client;
	}

	/**
	 * The rings drawn this frame (and verified) and the game's visible click buttons under them. A hidden button is
	 * never a target (a press there would fire nothing the player can see).
	 */
	public void update(Collection<Rectangle> drawn, Collection<Rectangle> clickTargets)
	{
		update(drawn, clickTargets, OrbShape.CIRCLE);
	}

	public void update(Collection<Rectangle> drawn, Collection<Rectangle> clickTargets, OrbShape shape)
	{
		update(drawn, clickTargets, shape, Collections.emptyList());
	}

	public void update(Collection<Rectangle> drawn, Collection<Rectangle> clickTargets, OrbShape shape,
		List<Rectangle> compass)
	{
		snap = new Snapshot(new ArrayList<>(drawn), new ArrayList<>(clickTargets), shape, compass);
	}

	/** Where the rings drawn right now come from (the overlays' last bounds). */
	public void useDrawn(java.util.function.Supplier<Collection<Rectangle>> source)
	{
		drawnNow = source;
	}

	public void clear()
	{
		snap = Snapshot.EMPTY;
		covered = Collections.emptyMap();
	}

	public void onCoveredClick(java.util.function.Consumer<com.superorbs.model.Orb> listener)
	{
		onCoveredClick = listener == null ? o -> { } : listener;
	}

	/** Client thread, once per tick: the ring faces another interface covers right now. */
	public void covered(java.util.Map<com.superorbs.model.Orb, Rectangle> faces, OrbShape shape)
	{
		coveredShape = shape;
		covered = faces == null || faces.isEmpty() ? Collections.emptyMap() : new java.util.EnumMap<>(faces);
	}

	boolean onCoveredFace(Point p)
	{
		return coveredOrb(p) != null;
	}

	/** The orb whose covered ring (face and painted outer bands, second review m3) is at p; null = none. */
	com.superorbs.model.Orb coveredOrb(Point p)
	{
		OrbShape shape = coveredShape;
		for (java.util.Map.Entry<com.superorbs.model.Orb, Rectangle> e : covered.entrySet())
		{
			Rectangle r = e.getValue();
			if (shape.containsPixel(r, p.x, p.y, OrbPainter.outerReach(r.width / 2)))
			{
				return e.getKey();
			}
		}
		return null;
	}

	/**
	 * True when a left press at this canvas point would reach the world (or a hidden action) through our rings and is
	 * therefore consumed. The circular looks also guard their outer bands. The square looks guard their base
	 * silhouettes, leaving the surrounding canvas alone. RuneLite handles any press on a visible native target.
	 */
	public boolean wouldReachTheWorld(Point p)
	{
		Snapshot sn = snap;
		for (Rectangle face : sn.compass)
		{
			if (OrbShape.CIRCLE.containsPixel(face, p.x, p.y, Math.min(face.width, face.height) / 2.0))
			{
				return false;
			}
		}
		List<Rectangle> rings = sn.rings;
		Collection<Rectangle> now = drawnNow.get();
		boolean inOuter = false;
		boolean onFace = false;
		for (Rectangle r : concat(rings, now))
		{
			if (sn.shape == OrbShape.CIRCLE)
			{
				onFace |= r.contains(p); // retain the native rectangular live spot for Rings and Classic
				inOuter |= sn.shape.containsPixel(r, p.x, p.y, OrbPainter.outerReach(r.width / 2));
			}
			else
			{
				onFace |= sn.shape.containsPixel(r, p.x, p.y, r.width / 2.0);
			}
		}
		if (sn.shape != OrbShape.CIRCLE && !onFace)
		{
			return false;
		}
		boolean onTarget = false;
		for (Rectangle t : sn.targets)
		{
			if (t.contains(p))
			{
				onTarget = true;
				break;
			}
		}
		if (sn.shape != OrbShape.CIRCLE)
		{
			return !onTarget;
		}
		if (onTarget && !onFace)
		{
			return true; // a button with no ring over it: dead, never a hidden action
		}
		return inOuter && !(onTarget && onFace);
	}

	private static List<Rectangle> concat(List<Rectangle> a, Collection<Rectangle> b)
	{
		if (b == null || b.isEmpty())
		{
			return a;
		}
		List<Rectangle> all = new ArrayList<>(a.size() + b.size());
		all.addAll(a);
		all.addAll(b);
		return all;
	}

	private boolean applies(MouseEvent e)
	{
		return SwingUtilities.isLeftMouseButton(e) && client.getGameState() == GameState.LOGGED_IN
			&& !client.isMenuOpen() && (wouldReachTheWorld(e.getPoint()) || onCoveredFace(e.getPoint()));
	}

	@Override
	public MouseEvent mousePressed(MouseEvent e)
	{
		if (applies(e))
		{
			pressConsumed = true;
			e.consume();
			com.superorbs.model.Orb orb = wouldReachTheWorld(e.getPoint()) ? null : coveredOrb(e.getPoint());
			if (orb != null)
			{
				onCoveredClick.accept(orb);
			}
		}
		return e;
	}

	@Override
	public MouseEvent mouseReleased(MouseEvent e)
	{
		if (pressConsumed && SwingUtilities.isLeftMouseButton(e))
		{
			pressConsumed = false;
			e.consume();
		}
		return e;
	}

	@Override
	public MouseEvent mouseClicked(MouseEvent e)
	{
		if (applies(e))
		{
			e.consume();
		}
		return e;
	}

	@Override
	public MouseEvent mouseEntered(MouseEvent e)
	{
		return e;
	}

	@Override
	public MouseEvent mouseExited(MouseEvent e)
	{
		return e;
	}

	@Override
	public MouseEvent mouseDragged(MouseEvent e)
	{
		return e;
	}

	@Override
	public MouseEvent mouseMoved(MouseEvent e)
	{
		return e;
	}
}
