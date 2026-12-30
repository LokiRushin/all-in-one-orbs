package com.superorbs.nativeorbs;

import com.superorbs.model.Orb;
import com.superorbs.render.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.input.MouseAdapter;
import static com.superorbs.render.OrbShape.*;
import static java.util.Collections.*;
import static javax.swing.SwingUtilities.*;

/**
 * A left click on a ring that would reach the game world (the player walks away) is consumed, so a miss does nothing. A
 * click on one of the game's own orb buttons is the game's, as is any other button and any click while a menu is open.
 *
 * <p>The rings and buttons are snapshots set on the client thread each frame; the clicks come from the AWT thread.
 */
public final class ClickGuard extends MouseAdapter
{
	private final Client client;
	/** One immutable snapshot: its lists change together. */
	private volatile Snapshot snap = Snapshot.EMPTY;
	private boolean pressConsumed;
	/**
	 * The faces of rings whose left click, in the menu the game last built, belongs to another interface drawn over the
	 * orb's own button (bank, inventory, chatbox). A press there does nothing rather than something the player cannot see.
	 */
	private volatile Map<Orb, Rectangle> covered = emptyMap();
	private volatile OrbShape coveredShape = CIRCLE;
	/** Told (AWT thread) which orb's covered face just swallowed a press. */
	private volatile Consumer<Orb> onCoveredClick = o -> { };
	/**
	 * The last left press that went to the game. The game runs its action on the press, or on the release for a draggable
	 * item; MenuOptionClicked checks that action against the rings.
	 */
	private final AtomicReference<Press> lastPress = new AtomicReference<>();
	/** Client ticks a press stays fresh after its release: the action runs in the frame after it. */
	private static final int PRESS_TICKS = 2;
	/** Client ticks a held press stays fresh (about 10 s): a lost release never keeps it forever. */
	private static final int HELD_TICKS = 500 + PRESS_TICKS;

	private static final class Press
	{
		final Point at;
		final int ticksLeft;

		Press(Point at, int ticksLeft)
		{
			this.at = at;
			this.ticksLeft = ticksLeft;
		}
	}

	/** Client thread, each client tick. */
	public void agePress()
	{
		lastPress.updateAndGet(p -> p == null || p.ticksLeft == 0 ? null : new Press(p.at, p.ticksLeft - 1));
	}

	/** Client thread: the fresh left press that reached the game (null = none); taken once. */
	public Point takePress()
	{
		var p = lastPress.getAndSet(null);
		return p == null ? null : p.at;
	}

	private static final class Snapshot
	{
		static final Snapshot EMPTY = new Snapshot(emptyList(), emptyList(), CIRCLE, emptyList(), emptyList());
		final List<Rectangle> rings, targets, compass;
		final OrbShape shape;
		/** The faces whose game button covers the whole face (only these lose their off-face corners). */
		final List<Rectangle> fullFaces;

		Snapshot(List<Rectangle> rings, List<Rectangle> targets, OrbShape shape, List<Rectangle> compass, List<Rectangle> fullFaces)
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

	/** The rings drawn this frame (and verified) and the game's visible click buttons under them. */
	public void update(Collection<Rectangle> drawn, Collection<Rectangle> clickTargets, OrbShape shape, List<Rectangle> compass)
	{
		snap = new Snapshot(new ArrayList<>(drawn), new ArrayList<>(clickTargets), shape, compass, emptyList());
	}

	/**
	 * As above, with the faces whose game button covers the whole face read from the orbs. A press on an {@code unseen}
	 * orb does nothing: its button is no target until the orb is painted.
	 */
	public void update(Map<Orb, Rectangle> drawn, NativeOrbs orbs, OrbShape shape, List<Rectangle> compass, Set<Orb> unseen)
	{
		List<Rectangle> fullFaces = new ArrayList<>();
		drawn.forEach((orb, face) -> { if(orbs.coversWholeFace(orb)) fullFaces.add(face); });
		List<Rectangle> targets = new ArrayList<>(orbs.clickTargets());
		for (Orb o : unseen)
			targets.removeIf(t -> drawn.containsKey(o) && drawn.get(o).contains(t.getCenterX(), t.getCenterY()));
		snap = new Snapshot(new ArrayList<>(drawn.values()), targets, shape, compass, fullFaces);
	}

	public void clear()
	{
		lastPress.set(null);
		snap = Snapshot.EMPTY;
		covered = emptyMap();
	}

	public void onCoveredClick(Consumer<Orb> listener)
	{
		onCoveredClick = listener;
	}

	/** Client thread, once per frame after the menu is sorted: the ring faces another interface covers right now. */
	public void covered(Map<Orb, Rectangle> faces, OrbShape shape)
	{
		coveredShape = shape;
		covered = faces == null || faces.isEmpty() ? emptyMap() : new EnumMap<>(faces);
	}

	/** The orb whose covered ring (face and painted outer bands) is at p; null = none. */
	private Orb coveredOrb(Point p)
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
	 * True when a left press here would reach the world (or a hidden action) through our rings and is therefore consumed.
	 * Rings and Classic also guard their outer bands and keep the game's rectangular live spot; the other looks guard
	 * their painted face only.
	 */
	public boolean wouldReachTheWorld(Point p)
	{
		var sn = snap;
		for (Rectangle face : sn.compass)
		{
			if (CIRCLE.containsPixel(face, p.x, p.y, Math.min(face.width, face.height) / 2.0))
				return false;
		}
		boolean inBox = false, inFullFace = false, onShape = false, inOuter = false;
		for (Rectangle r : sn.rings)
		{
			boolean in = r.contains(p);
			inBox |= in;
			inFullFace |= in && sn.fullFaces.contains(r);
			onShape |= sn.shape.containsPixel(r, p.x, p.y, r.width / 2.0);
			inOuter |= sn.shape == CIRCLE && sn.shape.containsPixel(r, p.x, p.y, OrbPainter.outerReach(r.width / 2));
		}
		boolean onTarget = false;
		for (Rectangle t : sn.targets)
			onTarget |= t.contains(p);
		// a whole-face button covers the face's bounding box; its corners off the painted face are never the orb
		if (onTarget && inFullFace && !onShape)
			return true;
		if (sn.shape != CIRCLE)
			return onShape && !onTarget;
		// a button with no ring over it is dead, never a hidden action
		return onTarget ? !inBox : inOuter;
	}

	private boolean leftInGame(MouseEvent e)
	{
		return isLeftMouseButton(e) && client.getGameState() == GameState.LOGGED_IN && !client.isMenuOpen();
	}

	@Override
	public MouseEvent mousePressed(MouseEvent e)
	{
		// every left press decides afresh: a consumed press whose release was lost must not cost the next one its release
		if (isLeftMouseButton(e))
			pressConsumed = false;
		lastPress.set(null);
		if (!leftInGame(e))
			return e;
		var p = e.getPoint();
		boolean world = wouldReachTheWorld(p);
		var orb = world ? null : coveredOrb(p);
		if (world || orb != null)
		{
			pressConsumed = true;
			e.consume();
			if (orb != null)
				onCoveredClick.accept(orb);
		}
		else if (!e.isConsumed())
		{
			lastPress.set(new Press(p, HELD_TICKS));
		}
		return e;
	}

	@Override
	public MouseEvent mouseReleased(MouseEvent e)
	{
		if (!isLeftMouseButton(e))
			return e;
		lastPress.updateAndGet(p -> p == null ? null : new Press(p.at, PRESS_TICKS));
		if (pressConsumed)
		{
			pressConsumed = false;
			e.consume();
		}
		return e;
	}

	@Override
	public MouseEvent mouseClicked(MouseEvent e)
	{
		if (leftInGame(e) && (wouldReachTheWorld(e.getPoint()) || coveredOrb(e.getPoint()) != null))
			e.consume();
		return e;
	}
}
