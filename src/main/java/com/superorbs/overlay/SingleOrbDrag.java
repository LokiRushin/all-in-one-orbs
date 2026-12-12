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

	private final Function<Point, SingleOrbOverlay> pick;
	private final HotkeyListener hotkey;
	private volatile boolean modifier;
	private Motion motion;
	private Point offset;
	private boolean captured;
	private boolean consumeClick;
	private SingleOrbOverlay reset;

	public SingleOrbDrag(Function<Point, SingleOrbOverlay> pick, Supplier<Keybind> key)
	{
		this.pick = pick;
		hotkey = new HotkeyListener(key)
		{
			@Override
			public void hotkeyPressed()
			{
				modifier = true;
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
		Motion current = motion;
		if (current != null && current.dropped)
		{
			motion = null;
		}
		return current;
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
		if (!modifier)
		{
			return event;
		}
		Point pointer = event.getPoint();
		SingleOrbOverlay overlay = pick.apply(pointer);
		if (overlay == null)
		{
			return event;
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
		return event;
	}

	@Override
	public synchronized MouseEvent mouseDragged(MouseEvent event)
	{
		if (captured)
		{
			move(event, false);
		}
		return event;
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
		return event;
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
		Point centre = event.getPoint();
		centre.translate(offset.x, offset.y);
		motion = new Motion(motion.overlay, centre, dropped);
		event.consume();
	}
}
