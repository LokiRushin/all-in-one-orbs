package com.superorbs.overlay;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import net.runelite.client.config.Keybind;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.util.HotkeyListener;

/** Takes over a drag that starts on a single orb. Mouse events arrive in RuneLite's logical canvas coordinates. */
public final class SingleOrbDrag extends MouseAdapter
{
	public static final class Motion
	{
		public final SingleOrbOverlay overlay;
		public final Point centre;
		public final boolean dropped;

		private Motion(SingleOrbOverlay overlay, Point centre, boolean dropped)
		{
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
	private Runnable minimapReset = () -> {};
	private final HotkeyListener hotkey;
	private volatile boolean modifier;
	private final Supplier<Keybind> key;
	private Runnable onHotkey;

	public void onHotkey(Runnable action)
	{
		onHotkey = action;
	}

	private java.util.function.BiConsumer<MouseEvent, String> trace;

	public void trace(java.util.function.BiConsumer<MouseEvent, String> trace)
	{
		this.trace = trace;
	}

	private MouseEvent decision(MouseEvent event, String reason)
	{
		if (trace != null && (modifier || event.isAltDown() || event.isConsumed()))
		{
			trace.accept(event, (event.isConsumed() ? "ours " : "pass ") + reason + " keyHeld=" + modifier);
		}
		return event;
	}
	private Motion motion;
	private int attempts;
	private static final int MAX_ATTEMPTS = 3;
	private Point offset;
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
		{
			return false;
		}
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
		hotkey = new HotkeyListener(key)
		{
			@Override
			public void hotkeyPressed()
			{
				modifier = true;
				if (onHotkey != null)
				{
					onHotkey.run();
				}
			}

			@Override
			public void hotkeyReleased()
			{
				modifier = false;
			}
		};
	}

	public HotkeyListener hotkey()
	{
		return hotkey;
	}

	public synchronized Motion motion()
	{
		return motion;
	}

	/** Only the layout pass consumes an attempt. Input observers can inspect motion without spending one. */
	public synchronized Motion nextFrame()
	{
		if (motion != null && motion.dropped && ++attempts > MAX_ATTEMPTS)
		{
			motion = null;
		}
		return motion;
	}

	/** A reset, profile switch or subsequent press supersedes even an in-flight placement. */
	public synchronized boolean complete(Motion release)
	{
		if (release == null || motion != release || !release.dropped)
		{
			return false;
		}
		motion = null;
		return true;
	}

	public synchronized SingleOrbOverlay resetRequest()
	{
		SingleOrbOverlay current = reset;
		reset = null;
		return current;
	}

	public synchronized void cancel()
	{
		motion = null;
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
			return decision(event, "already captured");
		}
		if (!modifier && !(event.isAltDown() && Keybind.ALT.equals(key.get())))
		{
			return decision(event, "hotkey mismatch");
		}
		motion = null;
		minimapMotion = null;
		attempts = 0;
		Point pointer = canvasPoint.apply(event.getPoint());
		SingleOrbOverlay overlay = pick.apply(pointer);
		Point block = overlay == null ? minimapPick.apply(pointer) : null;
		if (block != null && SwingUtilities.isRightMouseButton(event))
		{
			minimapReset.run();
			event.consume();
			return decision(event, "minimap reset");
		}
		if (block != null && SwingUtilities.isLeftMouseButton(event))
		{
			offset = new Point(block.x - pointer.x, block.y - pointer.y);
			minimapMotion = new MinimapMotion(new Point(block), new Point(block), false);
			captured = true;
			event.consume();
			return decision(event, "minimap capture");
		}
		if (overlay == null)
		{
			// not ours: RuneLite's own overlay handling (and the game) get the press untouched
			boolean right = SwingUtilities.isRightMouseButton(event);
			if ((right || SwingUtilities.isLeftMouseButton(event)) && notOurs.test(pointer, right))
			{
				event.consume();
			}
			return decision(event, event.isConsumed() ? "core reset" : block == null ? "no target" : "unsupported button");
		}
		if (SwingUtilities.isRightMouseButton(event))
		{
			reset = overlay;
			event.consume();
		}
		else if (SwingUtilities.isLeftMouseButton(event))
		{
			Rectangle ring = overlay.lastBounds().get(overlay.anchorOrb());
			if (ring != null)
			{
				Point centre = new Point((int) ring.getCenterX(), (int) ring.getCenterY());
				offset = new Point(centre.x - pointer.x, centre.y - pointer.y);
				motion = new Motion(overlay, centre, false);
				captured = true;
				event.consume();
			}
		}
		return decision(event, "orb press");
	}

	@Override
	public synchronized MouseEvent mouseDragged(MouseEvent event)
	{
		if (captured)
		{
			move(event, false);
		}
		return decision(event, captured ? (motion == null ? "minimap drag" : "orb drag") : "no capture");
	}

	/**
	 * Fable review m8: a plain move with no button held while still captured means the left release never reached us
	 * (another listener consumed it): end the capture like a focus loss, so presses reach the game again.
	 */
	@Override
	public synchronized MouseEvent mouseMoved(MouseEvent event)
	{
		if (captured && (event.getModifiersEx() & (MouseEvent.BUTTON1_DOWN_MASK | MouseEvent.BUTTON2_DOWN_MASK
			| MouseEvent.BUTTON3_DOWN_MASK)) == 0)
		{
			cancel();
		}
		return event;
	}

	@Override
	public synchronized MouseEvent mouseReleased(MouseEvent event)
	{
		if (captured && SwingUtilities.isLeftMouseButton(event))
		{
			move(event, true);
			captured = false;
			consumeClick = true;
		}
		return decision(event, event.isConsumed() ? (motion == null ? "minimap drop" : "orb drop")
			: captured ? "other button" : "no capture");
	}

	@Override
	public synchronized MouseEvent mouseClicked(MouseEvent event)
	{
		if (consumeClick && SwingUtilities.isLeftMouseButton(event))
		{
			consumeClick = false;
			event.consume();
		}
		return event;
	}

	private void move(MouseEvent event, boolean dropped)
	{
		Point centre = new Point(canvasPoint.apply(event.getPoint()));
		centre.translate(offset.x, offset.y);
		if (minimapMotion != null && motion == null)
		{
			minimapMotion = new MinimapMotion(minimapMotion.start, centre, dropped);
		}
		else if (motion != null)
		{
			motion = new Motion(motion.overlay, centre, dropped);
		}
		event.consume();
	}
}
