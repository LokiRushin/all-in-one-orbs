package com.superorbs.nativeorbs;

import com.superorbs.model.Orb;
import com.superorbs.render.*;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.input.MouseListener;
import static com.superorbs.render.OrbShape.*;
import static java.util.Collections.*;
import static javax.swing.SwingUtilities.*;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;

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
	 * Final review I1: the faces of rings whose left click, in the menu the game last built (Astra review 2: worked out
	 * at PostMenuSort), belonged to another interface
	 * drawn over the orb's own button (bank, inventory, chatbox). A press there is swallowed: it does nothing rather
	 * than something the player cannot see.
	 */
	private volatile Map<Orb, Rectangle> covered = emptyMap();
	private volatile OrbShape coveredShape = CIRCLE;
	/** Second review Important 1: told (AWT thread) which orb's covered face just swallowed a press. */
	private volatile Consumer<Orb> onCoveredClick = o ->
	{
	};
	/**
	 * Astra review 2: the last left press that went to the game (menu closed, not consumed). The game runs its action
	 * on the press, or on the release for a draggable item; MenuOptionClicked checks that action against the rings.
	 */
	private final AtomicReference<Press> lastPress = new AtomicReference<>();
	/** Client ticks a press stays fresh after its release: the action runs in the frame after it. */
	static final int PRESS_TICKS = 2;
	/** Client ticks a held press stays fresh at most (about 10 s): a lost release never keeps it forever. */
	static final int HELD_TICKS = 500;

	private static final class Press
	{
		final Point at;
		final boolean released;
		final int age;
		final int held;

		Press(Point at, boolean released, int age, int held)
		{
			this.at = at;
			this.released = released;
			this.age = age;
			this.held = held;
		}
	}

	/** Client thread, each client tick: a press ages once released (or after a very long hold), then is dropped. */
	public void agePress()
	{
		lastPress.updateAndGet(p ->
		{
			if (p == null)
				return null;
			if (!p.released && p.held + 1 <= HELD_TICKS)
				return new Press(p.at, false, p.age, p.held + 1);
			return p.age + 1 > PRESS_TICKS ? null : new Press(p.at, p.released, p.age + 1, p.held);
		});
	}

	/** Client thread: the fresh left press that reached the game (null = none); taken once. */
	public Point takePress()
	{
		var p = lastPress.getAndSet(null);
		return p == null ? null : p.at;
	}

	private static final class Snapshot
	{
		static final Snapshot EMPTY = new Snapshot(List.of(), List.of(), OrbShape.CIRCLE, List.of(), List.of());
		final List<Rectangle> rings;
		final List<Rectangle> targets;
		final OrbShape shape;
		final List<Rectangle> compass;
		/** The faces whose game button covers the whole face (only these lose their off-face corners). */
		final List<Rectangle> fullFaces;

		Snapshot(List<Rectangle> rings, List<Rectangle> targets, OrbShape shape, List<Rectangle> compass,
			List<Rectangle> fullFaces)
		{
			this.rings = rings;
			this.targets = targets;
			this.shape = shape;
			this.compass = compass;
			this.fullFaces = fullFaces;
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
		update(drawn, clickTargets, CIRCLE);
	}

	public void update(Collection<Rectangle> drawn, Collection<Rectangle> clickTargets, OrbShape shape)
	{
		update(drawn, clickTargets, shape, emptyList());
	}

	public void update(Collection<Rectangle> drawn, Collection<Rectangle> clickTargets, OrbShape shape,
		List<Rectangle> compass)
	{
		snap = new Snapshot(new ArrayList<>(drawn), new ArrayList<>(clickTargets), shape, compass, List.of());
	}

	/** As above, with the faces whose game button covers the whole face read from the orbs. */
	public void update(Map<Orb, Rectangle> drawn, NativeOrbs orbs, OrbShape shape, List<Rectangle> compass)
	{
		List<Rectangle> fullFaces = new ArrayList<>();
		drawn.forEach((orb, face) -> { if(orbs.coversWholeFace(orb)) fullFaces.add(face); });
		snap = new Snapshot(new ArrayList<>(drawn.values()), new ArrayList<>(orbs.clickTargets()), shape, compass, fullFaces);
	}

	/** Where the rings drawn right now come from (the overlays' last bounds). */
	public void useDrawn(java.util.function.Supplier<Collection<Rectangle>> source)
	{
		drawnNow = source;
	}

	public void clear()
	{
		lastPress.set(null);
		snap = Snapshot.EMPTY;
		covered = emptyMap();
	}

	public void onCoveredClick(Consumer<Orb> listener)
	{
		onCoveredClick = listener == null ? o -> { } : listener;
	}

	/** Client thread, once per frame after the menu is sorted: the ring faces another interface covers right now. */
	public void covered(Map<Orb, Rectangle> faces, OrbShape shape)
	{
		coveredShape = shape;
		covered = faces == null || faces.isEmpty() ? emptyMap() : new java.util.EnumMap<>(faces);
	}

	boolean onCoveredFace(Point p)
	{
		return coveredOrb(p) != null;
	}

	/** The orb whose covered ring (face and painted outer bands, second review m3) is at p; null = none. */
	Orb coveredOrb(Point p)
	{
		var shape = coveredShape;
		for (Map.Entry<Orb, Rectangle> e : covered.entrySet())
		{
			var r = e.getValue();
			if (shape.containsPixel(r, p.x, p.y, OrbPainter.outerReach(r.width / 2)))
				return e.getKey();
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
		var sn = snap;
		for (Rectangle face : sn.compass)
		{
			if (CIRCLE.containsPixel(face, p.x, p.y, Math.min(face.width, face.height) / 2.0))
				return false;
		}
		List<Rectangle> rings = sn.rings;
		Collection<Rectangle> now = drawnNow.get();
		boolean inOuter = false;
		boolean onFace = false;
		boolean onShape = false;
		boolean inFullFace = false;
		for (Rectangle r : concat(rings, now))
		{
			onShape |= sn.shape.containsPixel(r, p.x, p.y, r.width / 2.0);
			inFullFace |= r.contains(p) && sn.fullFaces.contains(r);
			if (sn.shape == CIRCLE)
			{
				onFace |= r.contains(p); // retain the native rectangular live spot for Rings and Classic
				inOuter |= sn.shape.containsPixel(r, p.x, p.y, OrbPainter.outerReach(r.width / 2));
			}
			else
			{
				onFace |= sn.shape.containsPixel(r, p.x, p.y, r.width / 2.0);
			}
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
		if (onTarget && inFullFace && !onShape)
		{
			// tester 2026-12-12: a whole-face button covers the face's bounding box; its corners off the painted face (a
			// ring's, a rounded square's) are never the orb. Only such a button (as dropOffFaceOrbEntries): a game-sized
			// button on a clipped or crowded face keeps its corner clicks
			return true;
		}
		if (sn.shape != CIRCLE && !onFace)
			return false;
		if (sn.shape != CIRCLE)
			return !onTarget;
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
		return isLeftMouseButton(e) && client.getGameState() == GameState.LOGGED_IN && !client.isMenuOpen() && (wouldReachTheWorld(e.getPoint()) || onCoveredFace(e.getPoint()));
	}

	@Override
	public MouseEvent mousePressed(MouseEvent e)
	{
		if (isLeftMouseButton(e))
		{
			// Astra review 7: every left press decides afresh. A consumed press whose release was lost (focus lost
			// mid-click) must not make the next, unrelated press lose its release.
			pressConsumed = false;
		}
		lastPress.set(null);
		if (applies(e))
		{
			pressConsumed = true;
			e.consume();
			var orb = wouldReachTheWorld(e.getPoint()) ? null : coveredOrb(e.getPoint());
			if (orb != null)
				onCoveredClick.accept(orb);
		}
		else if (!e.isConsumed() && isLeftMouseButton(e) && client.getGameState() == GameState.LOGGED_IN && !client.isMenuOpen())
		{
			lastPress.set(new Press(e.getPoint(), false, 0, 0));
		}
		return e;
	}

	@Override
	public MouseEvent mouseReleased(MouseEvent e)
	{
		if (isLeftMouseButton(e))
			lastPress.updateAndGet(p -> p == null ? null : new Press(p.at, true, 0, p.held));
		if (pressConsumed && isLeftMouseButton(e))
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
			e.consume();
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
