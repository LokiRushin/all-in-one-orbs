package com.superorbs.overlay;

import com.superorbs.*;
import com.superorbs.data.StateBuilder;
import com.superorbs.layout.CanvasPlacement;
import com.superorbs.model.*;
import com.superorbs.render.*;
import java.awt.*;
import java.util.Map;
import java.util.function.*;
import net.runelite.client.ui.overlay.*;
import static java.util.Collections.*;

/** One orb as its own movable overlay (used when grouping is off). */
public class SingleOrbOverlay extends Overlay implements OrbBounds
{
	private final Orb orb;
	private final SuperOrbsConfig config;
	private final OrbStateSource source;
	private volatile Map<Orb, Rectangle> lastBounds = emptyMap();
	private final LongSupplier clock;
	private volatile LongSupplier frames = () -> 0L;
	private final PreparedOrb pixels;

	/** M9: client thread, after this overlay is removed. */
	public void release()
	{
		pixels.release();
	}
	/** After a paint failure this orb draws nothing for a while: no half-painted orb over the game's own, every frame. */
	public static final int PAINT_FAILED_SKIP_FRAMES = 30;
	private volatile Map<Orb, Rectangle> planned = emptyMap();
	/** {preferred location, canvas top-left} as RuneLite placed this overlay for its latest render, or null. */
	private volatile Point[] rendered;
	/**
	 * The preferred location (in RuneLite's own origin terms) and the canvas top-left it was drawn at in the latest
	 * render, or null before the first one. While the preferred location is still the same, a canvas move of d pixels
	 * is a preferred-location move of d pixels (RuneLite's origins only translate).
	 */
	public Point[] rendered()
	{
		return rendered;
	}

	@Override
	public Map<Orb, Rectangle> plannedBounds()
	{
		return planned;
	}
	private Supplier<Map<Orb, Rectangle>> placement;
	@Override
	public void usePlacement(Supplier<Map<Orb, Rectangle>> verified)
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
		setResizable(frameBars && isMovable());
		setMinimumSize(8); // RuneLite's 32 px would stop a thin bar from being resized
		var last = planned.get(orb);
		if (last == null)
			return emptyMap();
		return singletonMap(orb, frameFoot.faceAt(requestedX, requestedY));
	}

	private volatile Supplier<OrbLook> look;
	@Override
	public void useLook(Supplier<OrbLook> frameLook)
	{
		look = frameLook;
	}

	/** True while this status orb is drawn as a bar (the Bars look). */
	public boolean bars()
	{
		var l = look;
		return !orb.isMapControl() && (l == null ? config.look() : l.get()) == OrbLook.BARS;
	}

	private double scaleNow(boolean asBar)
	{
		return asBar ? BarSizes.scale(config) : OrbPainter.scaleOf(com.superorbs.OrbSizes.percent(config, orb));
	}

	/**
	 * The bar's length and width (settings, pixels at normal scale) that RuneLite's own resize (Alt-drag an edge) asks
	 * for now, or null when the bar has no such size (no resize, or not a bar). The plugin saves them as the settings.
	 */
	public int[] resizedSettings()
	{
		return settings(resizeFace == null ? getPreferredSize() : resizeFace.getSize());
	}

	private int[] settings(Dimension asked)
	{
		if (asked == null || !bars())
			return null;
		return BarGeometry.settingsForFace(orb, asked, BarSizes.scale(config),
										   BarSizes.MIN_LENGTH, BarSizes.MAX_LENGTH, BarSizes.MIN_WIDTH,
										   BarSizes.MAX_WIDTH, BarSizes.length(config, orb),
										   BarSizes.width(config, orb));
	}

	// RuneLite translates the preferred Point in place after setting the size. Compare with the
	// previous render, but measure the fixed edges on the actual face (a drag anchor may differ).
	private Rectangle resizeFace;
	private Dimension lastRequest;
	private boolean left, top;
	public void updateResize(Rectangle previous, int width, int height, SingleSettle settle,
							 Map<Orb, Rectangle> faces)
	{
		var request = getPreferredSize();
		var pref = getPreferredLocation();
		var last = rendered;
		if (request == null || !bars() || pref == null || last == null || previous == null)
		{
			resizeFace = null;
			lastRequest = null;
			return;
		}
		if (request.equals(lastRequest) && last[0].equals(pref))
			return;
		if (lastRequest == null || request.width != lastRequest.width)
			left = pref.x != last[0].x;
		if (lastRequest == null || request.height != lastRequest.height)
			top = pref.y != last[0].y;
		lastRequest = new Dimension(request);
		var size = new Dimension(request);
		if (size.width != previous.width)
		{
			size.width = settle.resizeSpan(orb, previous, faces, true, left, size.width, width);
		}
		if (size.height != previous.height)
		{
			size.height = settle.resizeSpan(orb, previous, faces, false, top, size.height, height);
		}
		var values = settings(size);
		var actual = BarGeometry.face(orb, values[0], values[1],
									  BarSizes.scale(config));
		resizeFace = new Rectangle(previous.x + (left ? previous.width - actual.width : 0),
								   previous.y + (top ? previous.height - actual.height : 0), actual.width, actual.height);
	}

	public void finishResize(int width, int height)
	{
		if (resizeFace != null && canvasPlacement != null)
			canvasPlacement.saveResize(resizeFace, width, height);
		resizeFace = null;
		lastRequest = null;
	}

	/** What this orb takes up now: an orb at its own size, or the bar (its resize while one is under way). */
	private Footprint footprint(boolean asBar, double scale)
	{
		if (!asBar)
			return Footprint.orb(scale);
		var resized = resizedSettings();
		var face = resized == null ? BarSizes.face(config, orb, scale)
								   : BarGeometry.face(orb, resized[0], resized[1], scale);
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
	private boolean dragPreview;

	@Override
	public void useCanvasPlacement(CanvasPlacement placement)
	{
		canvasPlacement = placement;
	}

	public boolean hasLegacyDrag()
	{
		return resizeFace == null && canvasPlacement != null && canvasPlacement.hasLegacyDrag();
	}

	/** {@link CanvasPlacement#dragEdge}; -1 as well while the bar is being resized. */
	public int dragEdge(boolean vertical)
	{
		return resizeFace != null || canvasPlacement == null ? -1 : canvasPlacement.dragEdge(vertical);
	}

	public boolean savedAt(int size, boolean vertical)
	{
		return canvasPlacement != null && canvasPlacement.savedAt(size, vertical);
	}

	public void reanchor(boolean vertical, int edge, int width, int height)
	{
		canvasPlacement.reanchor(vertical, edge, width, height);
	}

	public Point savedLocation(int width, int height)
	{
		if (resizeFace != null)
			return resizeFace.getLocation();
		return canvasPlacement == null ? null : canvasPlacement.at(width, height);
	}

	@Override
	public Map<Orb, Rectangle> nextBounds(int width, int height)
	{
		var next = nextBounds();
		var saved = savedLocation(width, height);
		boolean manual = saved != null;
		displayLocation = null;
		if (saved == null)
		{
			if (!isMovable() || next.isEmpty())
				return next;
			saved = new Point(requestedX, requestedY);
		}
		var f = frameFoot;
		int x = f.clampFaceX(saved.x, width, manual);
		int y = f.clampFaceY(saved.y, height, frameHasLabel ? OrbPainter.labelStrip(frameScale) : 0, manual);
		displayLocation = new Point(x, y);
		return singletonMap(orb, f.faceAt(x, y));
	}

	private volatile HoverSource hover = o -> 0;

	public SingleOrbOverlay(Orb orb, SuperOrbsConfig config, OrbStateSource source)
	{
		this(orb, config, source, OrbPainter::monotonicMillis);
	}

	public SingleOrbOverlay(Orb orb, SuperOrbsConfig config, OrbStateSource source,
							LongSupplier clock)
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

	@Override
	public String getName()
	{
		return "SuperOrbs" + orb;
	}

	@Override
	public Orb anchorOrb()
	{
		return orb;
	}

	@Override
	public boolean placeFirstOrbAt(Point canvasCentre)
	{
		return OrbBounds.place(this, this, canvasCentre);
	}

	@Override
	public Point defaultLocation(Point canvasCentre)
	{
		var f = footprintNow();
		return OrbBounds.at(new Point(f.faceWidth / 2, f.faceHeight / 2), canvasCentre);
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
	public void useFrames(LongSupplier f)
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
			return false;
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
		if (placement != null && placement.get() == null)
		{
			lastBounds = emptyMap();
			return null; // fixed mode: no size, so RuneLite offers no box to Alt-drag
		}
		long frame = frames.getAsLong();
		boolean useLayout = layoutFrame == frame;
		boolean asBar = useLayout ? frameBars : bars();
		double scale = useLayout ? frameScale : scaleNow(asBar);
		boolean label = useLayout ? frameHasLabel : !asBar && StateBuilder.maySecondLine(config, orb);
		var foot = useLayout ? frameFoot : footprint(asBar, scale);
		var bounds = getBounds();
		var pref = getPreferredLocation();
		var was = rendered;
		// owner of the spot is RuneLite: after a change of size it clamped this frame with the size before it
		var size = new Dimension(foot.faceWidth, foot.faceHeight + (label ? foot.marginBelow() + OrbPainter.labelStrip(scale) : 0));
		boolean resized = !bounds.isEmpty() && getPreferredSize() == null && !bounds.getSize().equals(size);
		if (pref == null || resized)
		{
			rendered = null;
		}
		else if (was == null || !was[0].equals(pref) || was[1].x != bounds.x || was[1].y != bounds.y)
		{
			rendered = new Point[] {new Point(pref), bounds.getLocation()};
		}
		var previous = planned.get(orb);
		if (previous == null || requestedX != bounds.x || requestedY != bounds.y || plannedScale != scale || !foot.equals(plannedFoot))
		{
			requestedX = bounds.x;
			requestedY = bounds.y;
			plannedScale = scale;
			plannedFoot = foot;
			planned = singletonMap(orb, foot.faceAt(requestedX, requestedY));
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
		if (resized && target != null)
		{
			// its spot is only known again after the next draw: until then it stays where it is, clear of the others
			requestedX = target.x;
			requestedY = target.y;
			planned = singletonMap(orb, target);
		}
		if (useLayout && displayLocation != null)
		{
			bounds.setLocation(target == null ? displayLocation : target.getLocation());
		}
		// owner live 2026-12-12: RuneLite's box is the face (its clamp and alignment then work on the face); the rim
		// and halo are painted outside it (RuneLite clips a layer to the canvas only), a ring's second line is inside
		return size;
	}

	/** How far the face lies inside the painted box: spots saved before the box became the face (see CanvasPlacement). */
	public Point legacyInset()
	{
		// this frame's footprint (no settings read on a steady frame); a change of size moves a legacy spot with it
		return frameFoot.inset();
	}

	public void dragPreview(boolean preview)
	{
		dragPreview = preview;
	}

	public void saveDrag(Point centre, int width, int height)
	{
		if (canvasPlacement != null)
		{
			var f = frameFoot;
			var size = new Dimension(f.faceWidth, f.faceHeight + (frameHasLabel ? f.marginBelow() + OrbPainter.labelStrip(frameScale) : 0));
			canvasPlacement.saveDrag(new Point(centre.x - f.faceWidth / 2, centre.y - f.faceHeight / 2), size, width,
									 height);
		}
	}

	public void resetDrag()
	{
		if (canvasPlacement != null)
			canvasPlacement.resetDrag();
	}

	private double plannedScale;
	private Footprint plannedFoot;

	@Override
	public void presentMissed(Graphics2D graphics)
	{
		if (placement != null && placement.get() != null)
			present(graphics, placement.get().get(orb), frames.getAsLong(), 0, 0, true);
	}

	private void present(Graphics2D graphics, Rectangle target, long frame, int x, int y, boolean missedOnly)
	{
		if (target != null && (missedOnly && pixels.drawnFrame() == frame || pixels.present(graphics, target, frame, x, y)))
		{
			if (!target.equals(lastBounds.get(orb)))
				lastBounds = singletonMap(orb, target);
		}
		else
		{
			lastBounds = emptyMap();
		}
	}
}
