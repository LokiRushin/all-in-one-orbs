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
import com.superorbs.*;
import com.superorbs.model.*;
import com.superorbs.render.*;
import java.awt.*;
import java.util.function.*;
import net.runelite.client.ui.overlay.*;
import static java.util.Collections.*;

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
		frameBars = bars();
		frameScale = scaleNow(frameBars);
		frameHasLabel = !frameBars && StateBuilder.maySecondLine(config, orb);
		frameFoot = footprint(frameBars, frameScale);
		setResizable(frameBars && isMovable() && !fixed);
		setMinimumSize(8); // RuneLite's 32 px would stop a thin bar from being resized
		Rectangle last = planned.get(orb);
		if (last == null)
		{
			return Collections.emptyMap();
		}
		return Collections.singletonMap(orb, frameFoot.faceAtBox(requestedX, requestedY));
	}

	private volatile java.util.function.Supplier<com.superorbs.model.OrbLook> look;

	@Override
	public void useLook(java.util.function.Supplier<com.superorbs.model.OrbLook> frameLook)
	{
		look = frameLook;
	}

	/** True while this status orb is drawn as a bar (the Bars look). */
	public boolean bars()
	{
		java.util.function.Supplier<com.superorbs.model.OrbLook> l = look;
		return !orb.isMapControl() && (l == null ? config.look() : l.get()) == com.superorbs.model.OrbLook.BARS;
	}

	private double scaleNow(boolean asBar)
	{
		return asBar ? com.superorbs.BarSizes.scale(config) : OrbPainter.scaleOf(com.superorbs.OrbSizes.percent(config, orb));
	}

	/**
	 * The bar's length and width (settings, pixels at normal scale) that RuneLite's own resize (Alt-drag an edge) asks
	 * for now, or null when the bar has no such size (no resize, or not a bar). The plugin saves them as the settings.
	 */
	public int[] resizedSettings()
	{
		java.awt.Dimension asked = getPreferredSize();
		if (asked == null || !bars())
		{
			return null;
		}
		return com.superorbs.render.BarGeometry.settingsFor(orb, asked, com.superorbs.BarSizes.scale(config),
			com.superorbs.BarSizes.MIN_LENGTH, com.superorbs.BarSizes.MAX_LENGTH, com.superorbs.BarSizes.MIN_WIDTH,
			com.superorbs.BarSizes.MAX_WIDTH, com.superorbs.BarSizes.length(config, orb),
			com.superorbs.BarSizes.width(config, orb));
	}

	/** What this orb takes up now: an orb at its own size, or the bar (its resize while one is under way). */
	private Footprint footprint(boolean asBar, double scale)
	{
		if (!asBar)
		{
			return Footprint.orb(scale);
		}
		int[] resized = resizedSettings();
		java.awt.Dimension face = resized == null ? com.superorbs.BarSizes.face(config, orb, scale)
			: com.superorbs.render.BarGeometry.face(orb, resized[0], resized[1], scale);
		return Footprint.bar(face, scale);
	}

	/** The footprint this overlay uses now (tests and the plugin's settle pass). */
	public Footprint footprintNow()
	{
		boolean asBar = bars();
		return footprint(asBar, scaleNow(asBar));
	}

	private int requestedX;
	private int requestedY;
	private long layoutFrame = Long.MIN_VALUE;
	private double frameScale;
	private boolean frameHasLabel;
	private boolean frameBars;
	private Footprint frameFoot = Footprint.orb(1.0);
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
		boolean manual = saved != null;
		displayLocation = null;
		if (saved == null)
		{
			if (!isMovable() || next.isEmpty())
			{
				return next;
			}
			saved = new Point(requestedX, requestedY);
		}
		Footprint f = frameFoot;
		int heightWithLabel = f.boxHeight + (frameHasLabel ? OrbPainter.labelStrip(frameScale) : 0);
		int x = f.clampBoxX(saved.x, width, manual);
		int y = f.clampBoxY(saved.y, height, heightWithLabel - f.boxHeight, manual);
		displayLocation = new Point(x, y);
		return Collections.singletonMap(orb, f.faceAtBox(x, y));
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
		Footprint f = footprintNow();
		return OrbBounds.at(new java.awt.Point(f.centreX, f.centreY), canvasCentre);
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
		boolean asBar = useLayout ? frameBars : bars();
		double scale = useLayout ? frameScale : scaleNow(asBar);
		boolean label = useLayout ? frameHasLabel : !asBar && StateBuilder.maySecondLine(config, orb);
		return pixels.prepare(frame, source, clock.getAsLong(), scale, label, config.reducedMotion(), hover, plan);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		long frame = frames.getAsLong();
		boolean useLayout = layoutFrame == frame;
		boolean asBar = useLayout ? frameBars : bars();
		double scale = useLayout ? frameScale : scaleNow(asBar);
		boolean label = useLayout ? frameHasLabel : !asBar && StateBuilder.maySecondLine(config, orb);
		Footprint foot = useLayout ? frameFoot : footprint(asBar, scale);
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
		Rectangle previous = planned.get(orb);
		if (previous == null || requestedX != bounds.x || requestedY != bounds.y || plannedScale != scale
			|| !foot.equals(plannedFoot))
		{
			requestedX = bounds.x;
			requestedY = bounds.y;
			plannedScale = scale;
			plannedFoot = foot;
			planned = Collections.singletonMap(orb, foot.faceAtBox(requestedX, requestedY));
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
				: new Point(target.x + target.width / 2 - foot.centreX, target.y + target.height / 2 - foot.centreY));
		}
		return new Dimension(foot.boxWidth, foot.boxHeight + (label ? OrbPainter.labelStrip(scale) : 0));
	}

	public void dragPreview(boolean preview)
	{
		dragPreview = preview;
	}

	public void saveDrag(Point centre, int width, int height)
	{
		if (canvasPlacement != null)
		{
			Footprint f = frameFoot;
			Dimension size = new Dimension(f.boxWidth, f.boxHeight + (frameHasLabel ? OrbPainter.labelStrip(frameScale) : 0));
			canvasPlacement.saveDrag(new Point(centre.x - f.centreX, centre.y - f.centreY), size, width, height);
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
	private Footprint plannedFoot;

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
