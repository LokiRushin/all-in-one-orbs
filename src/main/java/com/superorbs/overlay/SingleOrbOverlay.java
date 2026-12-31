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
public class SingleOrbOverlay extends OrbBounds
{
	private final Orb orb;
	private final PreparedOrb pixels;

	@Override
	public void release()
	{
		pixels.release();
	}
	/** After a paint failure this orb draws nothing for a while: no half-painted orb over the game's own, every frame. */
	public static final int PAINT_FAILED_SKIP_FRAMES = 30;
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

	/** The settings of this frame, read once: the look, the size and the room for a label. */
	private void measure()
	{
		frameBars = bars();
		frameScale = scaleNow(frameBars);
		frameHasLabel = !frameBars && StateBuilder.maySecondLine(config, orb);
		frameFoot = footprint(frameBars, frameScale);
	}

	private Map<Orb, Rectangle> nextBounds()
	{
		layoutFrame = frames.getAsLong();
		measure();
		setResizable(frameBars && isMovable() && beside == null);
		setMinimumSize(8); // RuneLite's 32 px would stop a thin bar from being resized
		return planned.containsKey(orb) ? singletonMap(orb, frameFoot.faceAt(requestedX, requestedY)) : emptyMap();
	}

	/** True while this status orb is drawn as a bar (the Bars look). */
	public boolean bars()
	{
		return !orb.isMapControl() && barsLook();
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
		return BarGeometry.settingsForFace(BarSizes.upright(config, orb), asked, BarSizes.scale(config),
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
			size.width = settle.resizeSpan(orb, previous, faces, true, left, size.width, width, BarSizes.upright(config, orb) ? null : config);
		}
		if (size.height != previous.height)
		{
			size.height = settle.resizeSpan(orb, previous, faces, false, top, size.height, height, BarSizes.upright(config, orb) ? config : null);
		}
		var values = settings(size);
		var actual = BarGeometry.face(BarSizes.upright(config, orb), values[0], values[1],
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
		if (beside != null)
			return Footprint.bar(beside.getSize(), scale);
		var resized = resizedSettings();
		var face = resized == null ? BarSizes.face(config, orb, scale)
								   : BarGeometry.face(BarSizes.upright(config, orb), resized[0], resized[1], scale);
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
	private double frameScale;
	private boolean frameHasLabel;
	private boolean frameBars;
	private Footprint frameFoot = Footprint.orb(1.0);
	private boolean dragPreview;

	public boolean hasLegacyDrag()
	{
		return beside == null && resizeFace == null && canvasPlacement != null && canvasPlacement.hasLegacyDrag();
	}

	/** {@link CanvasPlacement#dragEdge}; -1 as well while the bar is being resized. */
	public int dragEdge(boolean vertical)
	{
		return beside != null || resizeFace != null || canvasPlacement == null ? -1 : canvasPlacement.dragEdge(vertical);
	}

	public boolean savedAt(int size, boolean vertical)
	{
		return canvasPlacement != null && canvasPlacement.savedAt(size, vertical);
	}

	public void reanchor(boolean vertical, int edge, int width, int height)
	{
		canvasPlacement.reanchor(vertical, edge, width, height);
	}

	/** The bar's place beside the inventory while it keeps to it, else null. Its saved place and size stay as they are. */
	private volatile Rectangle beside;
	private boolean turned;
	private final OrbStateSource besideSource = (o, now) -> source.state(o, now).map(s -> s.turned == turned ? s : s.toBuilder().turned(turned).build());

	public void beside(Map<Orb, Rectangle> faces, Map<Orb, InventorySide> sides)
	{
		beside = faces.get(orb);
		turned = BarGeometry.vertical(orb) == (sides.get(orb) == InventorySide.ABOVE);
	}

	public boolean beside()
	{
		return beside != null;
	}

	public Point savedLocation(int width, int height)
	{
		if (beside != null)
			return beside.getLocation();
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

	public SingleOrbOverlay(Orb orb, SuperOrbsConfig config, OrbStateSource source)
	{
		this(orb, config, source, OrbPainter::monotonicMillis);
	}

	public SingleOrbOverlay(Orb orb, SuperOrbsConfig config, OrbStateSource source,
							LongSupplier clock)
	{
		super(config, source, clock);
		this.orb = orb;
		this.pixels = new PreparedOrb(orb);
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
	String baseName()
	{
		return "SuperOrbs" + orb;
	}

	@Override
	public void takeOver(OrbBounds from)
	{
		super.takeOver(from);
		var other = (SingleOrbOverlay) from;
		rendered = other.rendered;
		requestedX = other.requestedX;
		requestedY = other.requestedY;
	}

	@Override
	public Orb anchorOrb()
	{
		return orb;
	}

	@Override
	public Point defaultLocation(Point canvasCentre)
	{
		// a bar beside the inventory goes back to its own size here
		var f = beside == null ? footprintNow() : Footprint.bar(BarSizes.face(config, orb, BarSizes.scale(config)), 1);
		return at(new Point(f.faceWidth / 2, f.faceHeight / 2), canvasCentre);
	}

	@Override
	public long drawnFrame(Orb o)
	{
		return o == orb ? pixels.drawnFrame() : -1;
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
		if (layoutFrame != frame)
			measure();
		return pixels.prepare(frame, beside == null ? source : besideSource, clock.getAsLong(), frameScale, frameHasLabel, config.reducedMotion(), hover, plan);
	}

	@Override
	Dimension draw(Graphics2D g, long frame)
	{
		boolean useLayout = layoutFrame == frame;
		if (!useLayout)
			measure();
		var foot = frameFoot;
		var bounds = getBounds();
		var pref = getPreferredLocation();
		var was = rendered;
		// owner of the spot is RuneLite: after a change of size it clamped this frame with the size before it
		var size = frameSize();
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
		if (previous == null || requestedX != bounds.x || requestedY != bounds.y || plannedScale != frameScale || !foot.equals(plannedFoot))
		{
			requestedX = bounds.x;
			requestedY = bounds.y;
			plannedScale = frameScale;
			plannedFoot = foot;
			planned = singletonMap(orb, foot.faceAt(requestedX, requestedY));
		}
		if (placement == null)
			prepare(orb, planned);
		var verified = placement == null ? planned : placement.get();
		var target = verified.get(orb);
		// Free placements can be above widgets drawn after the normal orb overlay pass.
		if (target == null || (!dragPreview && (beside == null && (canvasPlacement == null || !canvasPlacement.hasDrag()) || menuOpen.getAsBoolean())))
		{
			present(g, verified, frame, requestedX, requestedY, false);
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

	/** RuneLite's box: the face, with the label strip under it. */
	private Dimension frameSize()
	{
		var f = frameFoot;
		return new Dimension(f.faceWidth, f.faceHeight + (frameHasLabel ? f.marginBelow() + OrbPainter.labelStrip(frameScale) : 0));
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
			canvasPlacement.saveDrag(new Point(centre.x - f.faceWidth / 2, centre.y - f.faceHeight / 2), frameSize(), width, height);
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
	void present(Graphics2D graphics, Map<Orb, Rectangle> verified, long frame, int x, int y, boolean missedOnly)
	{
		var target = verified.get(orb);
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
