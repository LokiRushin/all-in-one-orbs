package com.superorbs.overlay;

import java.awt.Point;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.function.*;
import net.runelite.client.config.Keybind;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.util.HotkeyListener;
import static javax.swing.SwingUtilities.*;

/** Takes over a drag that starts on a single orb. Mouse events arrive in RuneLite's logical canvas coordinates. */
public final class SingleOrbDrag extends MouseAdapter
{
	public static final class Motion
	{
		public final SingleOrbOverlay overlay;
		public final Point centre;
		public final boolean dropped;
		/** False from the press until the mouse moves; a drop without it is the arrow keys' and goes exactly there. */
		public final boolean moved;

		private Motion(SingleOrbOverlay overlay, Point centre, boolean dropped, boolean moved)
		{
			this.moved = moved;
			this.overlay = overlay;
			this.centre = centre;
			this.dropped = dropped;
		}
	}

	/**
	 * Alt-drag of the minimap block (owner 2026-12-13, player reports: the minimap jumped to the top-left corner and
	 * could not be moved). Taken here, ahead of RuneLite's overlay handling, so RuneLite never drags its own grown
	 * minimap overlay: {@code topLeft} is where the dragged block's container goes.
	 */
	public static final class MinimapMotion
	{
		/** the container's top-left when the press started */
		public final Point start;
		public final Point topLeft;
		public final boolean dropped;
		private MinimapMotion(Point start, Point topLeft, boolean dropped)
		{
			this.start = start;
			this.topLeft = topLeft;
			this.dropped = dropped;
		}

		/** A press released (nearly) where it started: an Alt-click, which never moves the minimap. */
		public boolean click()
		{
			return Math.abs(topLeft.x - start.x) <= CLICK_SLOP && Math.abs(topLeft.y - start.y) <= CLICK_SLOP;
		}
	}

	/** Pixels a hand may wobble during an Alt-click on the minimap. */
	public static final int CLICK_SLOP = 2;
	private final Function<Point, SingleOrbOverlay> pick;
	/** The minimap block's container top-left when this canvas point may start a minimap drag, else null. */
	private Function<Point, Point> minimapPick = p -> null;
	private MinimapMotion minimapMotion;
	private Runnable minimapReset = () ->
	{
	};
	private final HotkeyListener hotkey;
	private volatile boolean modifier;
	/** Shift is down. With Alt, X11 can report it as Meta, and the next key without it. */
	private boolean shift;
	private final Supplier<Keybind> key;
	private Runnable onHotkey;
	public void onHotkey(Runnable action)
	{
		onHotkey = action;
	}

	private Motion motion;
	public volatile MinimapEyeOverlay eye;
	private volatile MinimapEyeOverlay movingEye;
	public boolean eyeDrag()
	{
		return movingEye != null;
	}
	/** The orb pressed while Alt is held: until it is let go of the arrow keys move it, but for text being entered. */
	public volatile SingleOrbOverlay pressed;
	public volatile boolean typing;
	private int attempts;
	private static final int MAX_ATTEMPTS = 3;
	private Point offset;
	/** The orb's centre at the press: let go there again, nothing was dragged. */
	private Point start;
	/** It leaves the inventory and gets its own size back: held in its middle. */
	private boolean besideInventory;
	private boolean captured;
	private boolean consumeClick;
	private SingleOrbOverlay reset;
	/**
	 * The event's point on RuneLite's logical canvas. This listener sits first, ahead of Stretched Mode's translator
	 * (owner 2026-12-12: at a fixed index behind another listener at the front it got the window's pixels, missed every
	 * face), so it translates for itself.
	 */
	private java.util.function.UnaryOperator<Point> canvasPoint = p -> p;
	public void canvasPoint(java.util.function.UnaryOperator<Point> canvasPoint)
	{
		this.canvasPoint = canvasPoint;
	}

	/**
	 * Told of an Alt-press that is none of ours (point, right button); true when it handled the press itself (it is
	 * then consumed), false to let it go on untouched.
	 */
	private java.util.function.BiPredicate<Point, Boolean> notOurs = (p, right) -> false;
	public void notOurs(java.util.function.BiPredicate<Point, Boolean> notOurs)
	{
		this.notOurs = notOurs;
	}

	public void minimapPick(Function<Point, Point> minimapPick)
	{
		this.minimapPick = minimapPick == null ? p -> null : minimapPick;
	}

	/** The minimap drag in progress or just dropped (client thread reads it each frame). */
	public synchronized MinimapMotion minimapMotion()
	{
		return minimapMotion;
	}

	/** The dropped motion was handled: forget it (a newer press supersedes it). */
	public synchronized boolean completeMinimap(MinimapMotion release)
	{
		if (release == null || minimapMotion != release || !release.dropped)
			return false;
		minimapMotion = null;
		return true;
	}

	/** Persist a reset on the press, before focus loss or a profile reload can cancel input. */
	public void onMinimapReset(Runnable action)
	{
		minimapReset = action;
	}

	public SingleOrbDrag(Function<Point, SingleOrbOverlay> pick, Supplier<Keybind> key)
	{
		this.pick = pick;
		this.key = key;
		hotkey = new HotkeyListener(key) {
			@Override
			public void hotkeyPressed()
			{
				modifier = true;
				if (onHotkey != null)
					onHotkey.run();
			}

			@Override
			public void hotkeyReleased()
			{
				modifier = shift = false;
				pressed = null;
			}

			@Override
			public void keyPressed(KeyEvent event)
			{
				super.keyPressed(event);
				shift(event, true);
				int held = event.getModifiersEx();
				// `modifier` knows the drag key is down; an arrow can come without its mark (seen live), only another one blocks
				held |= (held & KeyEvent.META_DOWN_MASK) << 1; // Alt, with Shift, can be Meta on X11
				if (modifier && !typing && (held & ~key.get().getModifiers() & (KeyEvent.CTRL_DOWN_MASK | KeyEvent.ALT_DOWN_MASK)) == 0 && nudge(event.getKeyCode() - KeyEvent.VK_LEFT, shift || event.isShiftDown() ? 10 : 1))
					event.consume();
			}

			@Override
			public void keyReleased(KeyEvent event)
			{
				super.keyReleased(event);
				shift(event, false);
			}

			private void shift(KeyEvent event, boolean down)
			{
				int code = event.getKeyCode();
				// Key Remapping can make Shift another key: its press still carries the mark
				if (code == KeyEvent.VK_SHIFT || code == KeyEvent.VK_META || code == KeyEvent.VK_CONTROL && (!down || event.isShiftDown()))
					shift = down;
			}
		};
	}

	/** One step to the left, up, right or down (0 to 3): from where the step before it goes, when no frame came between. */
	private synchronized boolean nudge(int way, int step)
	{
		var ring = pressed == null ? null : pressed.lastBounds().get(pressed.anchorOrb());
		if (way < 0 || way > 3 || ring == null || captured || pressed.beside())
			return false;
		var to = new Point(motion != null ? motion.centre : new Point((int) ring.getCenterX(), (int) ring.getCenterY()));
		to.translate(way % 2 == 0 ? (way - 1) * step : 0, way % 2 == 1 ? (way - 2) * step : 0);
		motion = new Motion(pressed, to, true, false);
		attempts = 0;
		return true;
	}

	public HotkeyListener hotkey()
	{
		return hotkey;
	}
	public boolean modifierHeld()
	{
		return modifier;
	}

	public synchronized Motion motion()
	{
		return motion;
	}

	/** Only the layout pass consumes an attempt. Input observers can inspect motion without spending one. */
	public synchronized Motion nextFrame()
	{
		if (motion != null && motion.dropped && ++attempts > MAX_ATTEMPTS)
			motion = null;
		return motion;
	}

	/** A reset, profile switch or subsequent press supersedes even an in-flight placement. */
	public synchronized boolean complete(Motion release)
	{
		if (release == null || motion != release || !release.dropped)
			return false;
		motion = null;
		return true;
	}

	public synchronized boolean resetWaits()
	{
		return reset != null;
	}

	public synchronized SingleOrbOverlay resetRequest()
	{
		var current = reset;
		reset = null;
		return current;
	}

	public synchronized void cancel()
	{
		pressed = null;
		motion = null;
		movingEye = null;
		minimapMotion = null;
		reset = null;
		offset = null;
		captured = false;
		consumeClick = false;
	}

	@Override
	public synchronized MouseEvent mousePressed(MouseEvent event)
	{
		consumeClick = false;
		if (captured)
		{
			// second review m1: another button during an Alt-drag would open the game menu over the moving ring
			event.consume();
			return event;
		}
		if (!modifier && !(event.isAltDown() && Keybind.ALT.equals(key.get())))
			return event;
		pressed = null;
		motion = null;
		movingEye = null;
		minimapMotion = null;
		attempts = 0;
		var pointer = canvasPoint.apply(event.getPoint());
		var e = eye;
		if (e != null && isLeftMouseButton(event) && e.getBounds().contains(pointer))
		{
			movingEye = e;
			e.begin();
			offset = e.getBounds().getLocation();
			offset.translate(-pointer.x, -pointer.y);
			captured = true;
			event.consume();
			return event;
		}
		var overlay = pick.apply(pointer);
		var block = overlay == null ? minimapPick.apply(pointer) : null;
		if (block != null && isRightMouseButton(event))
		{
			minimapReset.run();
			event.consume();
			return event;
		}
		if (block != null && isLeftMouseButton(event))
		{
			offset = new Point(block.x - pointer.x, block.y - pointer.y);
			minimapMotion = new MinimapMotion(new Point(block), new Point(block), false);
			captured = true;
			event.consume();
			return event;
		}
		if (overlay == null)
		{
			// not ours: RuneLite's own overlay handling (and the game) get the press untouched
			boolean right = isRightMouseButton(event);
			if ((right || isLeftMouseButton(event)) && notOurs.test(pointer, right))
				event.consume();
			return event;
		}
		if (isRightMouseButton(event))
		{
			reset = overlay;
			event.consume();
		}
		else if (isLeftMouseButton(event))
		{
			var ring = overlay.lastBounds().get(overlay.anchorOrb());
			if (ring != null)
			{
				var centre = new Point((int) ring.getCenterX(), (int) ring.getCenterY());
				offset = new Point(centre.x - pointer.x, centre.y - pointer.y);
				motion = new Motion(overlay, centre, false, false);
				pressed = overlay;
				besideInventory = overlay.beside();
				start = centre;
				captured = true;
				event.consume();
			}
		}
		return event;
	}

	@Override
	public synchronized MouseEvent mouseDragged(MouseEvent event)
	{
		if (captured)
			move(event, false);
		return event;
	}

	/**
	 * Fable review m8: a plain move with no button held while still captured means the left release never reached us
	 * (another listener consumed it): end the capture like a focus loss, so presses reach the game again.
	 */
	@Override
	public synchronized MouseEvent mouseMoved(MouseEvent event)
	{
		if (captured && (event.getModifiersEx() & (MouseEvent.BUTTON1_DOWN_MASK | MouseEvent.BUTTON2_DOWN_MASK | MouseEvent.BUTTON3_DOWN_MASK)) == 0)
		{
			cancel();
		}
		return event;
	}

	@Override
	public synchronized MouseEvent mouseReleased(MouseEvent event)
	{
		if (captured && isLeftMouseButton(event))
		{
			move(event, true);
			captured = false;
			consumeClick = true;
		}
		return event;
	}

	@Override
	public synchronized MouseEvent mouseClicked(MouseEvent event)
	{
		if (consumeClick && isLeftMouseButton(event))
		{
			consumeClick = false;
			event.consume();
		}
		return event;
	}

	private void move(MouseEvent event, boolean dropped)
	{
		var centre = new Point(canvasPoint.apply(event.getPoint()));
		centre.translate(offset.x, offset.y);
		if (movingEye != null)
		{
			if (movingEye == eye)
				movingEye.move(centre, dropped);
			if (dropped)
				movingEye = null;
		}
		else if (minimapMotion != null && motion == null)
		{
			minimapMotion = new MinimapMotion(minimapMotion.start, centre, dropped);
		}
		else if (motion != null)
		{
			boolean click = dropped && centre.equals(start);
			if (besideInventory)
				centre.translate(-offset.x, -offset.y);
			motion = click ? null : new Motion(motion.overlay, centre, dropped, true);
		}
		event.consume();
	}
}
