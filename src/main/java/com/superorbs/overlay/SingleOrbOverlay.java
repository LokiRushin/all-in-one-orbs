package com.superorbs.overlay;

import com.superorbs.data.StateBuilder;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.layout.CanvasPlacement;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbPainter;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Collections;
import java.util.Map;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** One orb as its own movable overlay (used when grouping is off). */
public class SingleOrbOverlay extends Overlay implements OrbBounds
{
	private final Orb orb;
	private final SuperOrbsConfig config;
	private final OrbStateSource source;
	private volatile Map<Orb, Rectangle> lastBounds = Collections.emptyMap();

	private final java.util.function.LongSupplier clock;
	private volatile java.util.function.LongSupplier frames = () -> 0L;
	private final PreparedOrb pixels;

	/** M9: client thread, after this overlay is removed. */
	public void release()
	{
		pixels.release();
	}
	/** After a paint failure this orb draws nothing for a while: no half-painted orb over the game's own, every frame. */
	public static final int PAINT_FAILED_SKIP_FRAMES = 30;
	private volatile Map<Orb, Rectangle> planned = Collections.emptyMap();
	/** {preferred location, canvas top-left} as RuneLite placed this overlay for its latest render, or null. */
	private volatile java.awt.Point[] rendered;

	/**
	 * The preferred location (in RuneLite's own origin terms) and the canvas top-left it was drawn at in the latest
	 * render, or null before the first one. While the preferred location is still the same, a canvas move of d pixels
	 * is a preferred-location move of d pixels (RuneLite's origins only translate).
	 */
	public java.awt.Point[] rendered()
	{
		return rendered;
	}

	@Override
	public Map<Orb, Rectangle> plannedBounds()
	{
		return planned;
	}
	private java.util.function.Supplier<Map<Orb, Rectangle>> placement;

	@Override
	public void usePlacement(java.util.function.Supplier<Map<Orb, Rectangle>> verified)
	{
		placement = verified;
	}

	@Override
	public Map<Orb, Rectangle> nextBounds()
	{
		layoutFrame = frames.getAsLong();
		frameScale = OrbPainter.scaleOf(com.superorbs.OrbSizes.percent(config, orb));
		frameHasLabel = StateBuilder.maySecondLine(config, orb);
		Rectangle last = planned.get(orb);
		if (last == null)
		{
			return Collections.emptyMap();
		}
		int pad = OrbPainter.pad(frameScale);
		int radius = OrbPainter.radius(frameScale);
		return Collections.singletonMap(orb, new Rectangle(requestedX + pad - radius,
			requestedY + pad - radius, 2 * radius, 2 * radius));
	}

	private int requestedX;
	private int requestedY;
	private long layoutFrame = Long.MIN_VALUE;
	private double frameScale;
	private boolean frameHasLabel;
	private CanvasPlacement canvasPlacement;
	private Point displayLocation;
	private boolean fixed;
	private boolean dragPreview;

	@Override
	public void useCanvasPlacement(CanvasPlacement placement)
	{
		canvasPlacement = placement;
	}

	public Point savedLocation(int width, int height)
	{
		return canvasPlacement == null ? null : canvasPlacement.at(width, height);
	}

	@Override
	public Map<Orb, Rectangle> nextBounds(int width, int height)
	{
		Map<Orb, Rectangle> next = nextBounds();
		Point saved = savedLocation(width, height);
		displayLocation = null;
		if (saved == null)
		{
			if (!isMovable() || next.isEmpty())
			{
				return next;
			}
			saved = new Point(requestedX, requestedY);
		}
		int pad = OrbPainter.pad(frameScale);
		int heightWithLabel = 2 * pad + (frameHasLabel ? OrbPainter.labelStrip(frameScale) : 0);
		int x = CanvasPlacement.clamp(saved.x, width, 2 * pad);
		int y = CanvasPlacement.clamp(saved.y, height, heightWithLabel);
		displayLocation = new Point(x, y);
		return Collections.singletonMap(orb, SingleSpots.ring(new Point(x + pad, y + pad), OrbPainter.radius(frameScale)));
	}

	private volatile HoverSource hover = o -> 0;

	public SingleOrbOverlay(Orb orb, SuperOrbsConfig config, OrbStateSource source)
	{
		this(orb, config, source, OrbPainter::monotonicMillis);
	}

	public SingleOrbOverlay(Orb orb, SuperOrbsConfig config, OrbStateSource source,
		java.util.function.LongSupplier clock)
	{
		this.orb = orb;
		this.pixels = new PreparedOrb(orb);
		this.config = config;
		this.source = source;
		this.clock = clock;
		setPosition(OverlayPosition.DETACHED);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(true);
	}

	/**
	 * While the game's right-click menu is open, rings are presented in the normal pass so the game draws its menu
	 * over them (final review C1): the always-on-top presenter would cover menu entries.
	 */
	private java.util.function.BooleanSupplier menuOpen = () -> false;

	public SingleOrbOverlay menuOpen(java.util.function.BooleanSupplier open)
	{
		menuOpen = open == null ? () -> false : open;
		return this;
	}

	public SingleOrbOverlay fixed(boolean movable)
	{
		fixed = true;
		setMovable(movable);
		return this;
	}

	@Override
	public String getName()
	{
		return (fixed ? "SuperOrbsFixed" : "SuperOrbs") + orb;
	}

	@Override
	public Orb anchorOrb()
	{
		return orb;
	}

	@Override
	public boolean placeFirstOrbAt(java.awt.Point canvasCentre)
	{
		return OrbBounds.place(this, this, canvasCentre);
	}

	@Override
	public java.awt.Point defaultLocation(java.awt.Point canvasCentre)
	{
		int pad = OrbPainter.pad(OrbPainter.scaleOf(com.superorbs.OrbSizes.percent(config, orb)));
		return OrbBounds.at(new java.awt.Point(pad, pad), canvasCentre);
	}

	@Override
	public long drawnFrame(Orb o)
	{
		return o == orb ? pixels.drawnFrame() : -1;
	}

	@Override
	public void useHover(HoverSource h)
	{
		hover = h;
	}

	@Override
	public void useFrames(java.util.function.LongSupplier f)
	{
		frames = f;
	}

	@Override
	public Map<Orb, Rectangle> lastBounds()
	{
		return lastBounds;
	}

	@Override
	public Rectangle labelBounds(Orb o, long frame)
	{
		return o == orb ? pixels.labelBounds(lastBounds.get(o), frame) : null;
	}

	@Override
	public boolean prepare(Orb o, Map<Orb, Rectangle> plan)
	{
		if (o != orb)
		{
			return false;
		}
		long frame = frames.getAsLong();
		boolean useLayout = layoutFrame == frame;
		double scale = useLayout ? frameScale : OrbPainter.scaleOf(com.superorbs.OrbSizes.percent(config, orb));
		boolean label = useLayout ? frameHasLabel : StateBuilder.maySecondLine(config, orb);
		return pixels.prepare(frame, source, clock.getAsLong(), scale, label, config.reducedMotion(), hover, plan);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		long frame = frames.getAsLong();
		boolean useLayout = layoutFrame == frame;
		double scale = useLayout ? frameScale : OrbPainter.scaleOf(com.superorbs.OrbSizes.percent(config, orb));
		boolean label = useLayout ? frameHasLabel : StateBuilder.maySecondLine(config, orb);
		int pad = OrbPainter.pad(scale);
		Rectangle bounds = getBounds();
		java.awt.Point pref = getPreferredLocation();
		java.awt.Point[] was = rendered;
		if (pref == null)
		{
			rendered = null;
		}
		else if (was == null || !was[0].equals(pref) || was[1].x != bounds.x || was[1].y != bounds.y)
		{
			rendered = new java.awt.Point[] {new java.awt.Point(pref), bounds.getLocation()};
		}
		int radius = OrbPainter.radius(scale);
		Rectangle previous = planned.get(orb);
		if (previous == null || requestedX != bounds.x || requestedY != bounds.y || plannedScale != scale)
		{
			requestedX = bounds.x;
			requestedY = bounds.y;
			plannedScale = scale;
			planned = Collections.singletonMap(orb, new Rectangle(requestedX + pad - radius, requestedY + pad - radius,
				2 * radius, 2 * radius));
		}
		Rectangle target;
		if (placement == null)
		{
			prepare(orb, planned);
			target = planned.get(orb);
		}
		else
		{
			target = placement.get().get(orb);
		}
		// Free placements can be above widgets drawn after the normal orb overlay pass.
		if (target == null || (!dragPreview && (canvasPlacement == null || !canvasPlacement.hasDrag() || menuOpen.getAsBoolean())))
		{
			present(g, target, frame, requestedX, requestedY, false);
		}
		if (useLayout && displayLocation != null)
		{
			bounds.setLocation(target == null ? displayLocation
				: new Point((int) target.getCenterX() - pad, (int) target.getCenterY() - pad));
		}
		return new Dimension(2 * pad, 2 * pad + (label ? OrbPainter.labelStrip(scale) : 0));
	}

	public void dragPreview(boolean preview)
	{
		dragPreview = preview;
	}

	public void saveDrag(Point centre, int width, int height)
	{
		if (canvasPlacement != null)
		{
			int pad = OrbPainter.pad(frameScale);
			Dimension size = new Dimension(2 * pad, 2 * pad + (frameHasLabel ? OrbPainter.labelStrip(frameScale) : 0));
			canvasPlacement.saveDrag(new Point(centre.x - pad, centre.y - pad), size, width, height);
		}
	}

	public void resetDrag()
	{
		if (canvasPlacement != null)
		{
			canvasPlacement.resetDrag();
		}
	}

	private double plannedScale;

	@Override
	public void presentMissed(Graphics2D graphics)
	{
		if (placement != null)
		{
			present(graphics, placement.get().get(orb), frames.getAsLong(), 0, 0, true);
		}
	}

	private void present(Graphics2D graphics, Rectangle target, long frame, int x, int y, boolean missedOnly)
	{
		if (target != null && (missedOnly && pixels.drawnFrame() == frame || pixels.present(graphics, target, frame, x, y)))
		{
			if (!target.equals(lastBounds.get(orb)))
			{
				lastBounds = Collections.singletonMap(orb, target);
			}
		}
		else
		{
			lastBounds = Collections.emptyMap();
		}
	}
}
