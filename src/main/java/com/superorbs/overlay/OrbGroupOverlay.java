package com.superorbs.overlay;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.data.StateBuilder;
import com.superorbs.layout.*;
import com.superorbs.model.*;
import com.superorbs.render.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import net.runelite.client.ui.overlay.*;
import static com.superorbs.render.OrbPainter.*;
import static java.lang.Math.*;
import static java.util.Collections.*;

/** All enabled orbs as one movable group in the chosen arrangement. */
public class OrbGroupOverlay extends OrbBounds
{
	static final int DISC = 32;
	private static final Orb[] ORBS = Orb.values();
	private final PreparedOrb[] pixels = new PreparedOrb[ORBS.length];

	@Override
	public void release()
	{
		for (PreparedOrb p : pixels)
			p.release();
	}

	public OrbGroupOverlay(SuperOrbsConfig config, OrbStateSource source)
	{
		this(config, source, OrbPainter::monotonicMillis);
	}

	public OrbGroupOverlay(SuperOrbsConfig config, OrbStateSource source, LongSupplier clock)
	{
		super(config, source, clock);
		for (Orb orb : ORBS)
		{
			pixels[orb.ordinal()] = new PreparedOrb(orb);
			pixels[orb.ordinal()].group = true;
		}
	}

	@Override
	String baseName()
	{
		return "SuperOrbsGroup";
	}

	@Override
	public void takeOver(OrbBounds from)
	{
		super.takeOver(from);
		requested = ((OrbGroupOverlay) from).requested;
		unplaced = ((OrbGroupOverlay) from).unplaced;
	}

	@Override
	public long drawnFrame(Orb o)
	{
		return pixels[o.ordinal()].drawnFrame();
	}

	@Override
	public Orb anchorOrb()
	{
		if ((enabledBits() & 15) == 0)
		{
			return LayoutMath.order(config.order(), mapControls).stream().findFirst().orElse(Orb.HP);
		}
		return Orb.HP;
	}

	/** Where the first ring's centre sits relative to the overlay's top-left corner, or null with no orb enabled. */
	public Point firstCentreOffset()
	{
		var layout = layout();
		return layout.centres.isEmpty() ? null : new Point(layout.centres.get(0));
	}

	@Override
	public Point defaultLocation(Point canvasCentre)
	{
		return at(firstCentreOffset(), canvasCentre);
	}

	/** Centre-to-centre distance at scale 1. */
	static int spacing(SuperOrbsConfig c)
	{
		double scale = scaleOf(c.scalePercent());
		int radius = radius(scale);
		var shape = OrbShape.forLook(c.look());
		boolean arc = c.arrangement() == Arrangement.ARC;
		int outer = outerReach(radius);
		double reach = arc ? shape.diagonalReach(radius, outer) : outer;
		int halfWidth = min(radius, GAME_BUTTON_W / 2);
		int halfHeight = min(radius, GAME_BUTTON_H / 2);
		int buttonReach;
		switch (c.arrangement())
		{
		case COLUMN:
			buttonReach = halfHeight;
			break;
		case ARC:
			buttonReach = (int) ceil(hypot(halfWidth, halfHeight));
			break;
		default:
			buttonReach = halfWidth;
			break;
		}
		int gap = max(0, min(100, c.gap()));
		boolean warningRim = c.orbEnabled_HP() && c.lowHpRim() || c.orbEnabled_PRAYER() && (c.lowPrayerRim() || c.quickPrayerReminder() || c.regenPotionReminder()) || c.orbEnabled_RUN() && c.lowRunRim();
		// Both buttons need room for centre tolerance. Arc centres can also round toward each other.
		double paintedSpacing = warningRim ? 2 * reach + 2 : 2 * (arc ? shape.diagonalReach(radius, radius) : radius);
		int safeSpacing = (int) ceil(max(reach + buttonReach + 4, paintedSpacing) / scale);
		return max(DISC, safeSpacing) + gap;
	}

	/** The game's click button of an orb (the real widgets, build 1b45ca5): 50 x 26, it does not scale with our size. */
	public static final int GAME_BUTTON_W = 50;
	public static final int GAME_BUTTON_H = 26;

	private int enabledBits()
	{
		int bits = (config.orbEnabled_HP() ? 1 : 0) | (config.orbEnabled_PRAYER() ? 2 : 0)
			| (config.orbEnabled_RUN() ? 4 : 0) | (config.orbEnabled_SPEC() ? 8 : 0);
		for (Orb orb : mapControls)
			bits |= 1 << orb.ordinal();
		return bits;
	}

	private Set<Orb> mapControls = emptySet();
	public void useMapControls(Set<Orb> controls)
	{
		mapControls = controls;
	}

	private Point requested;
	/** That spot is RuneLite's own corner, from before the overlay had a location. */
	private boolean unplaced;
	private Layout cachedLayout;

	/**
	 * The layout last worked out (rings' spacing and places, from the look, arrangement, sizes and order); a new object
	 * whenever any of them changed. Reads nothing: the plugin's default spot is recomputed when it changes (Astra
	 * review 5).
	 */
	public Object layoutStamp()
	{
		return cachedLayout;
	}
	private Layout frameLayout;

	@Override
	public Map<Orb, Rectangle> nextBounds(int canvasWidth, int canvasHeight)
	{
		frameLayout = layout();
		layoutFrame = frames.getAsLong();
		var saved = canvasPlacement == null ? null : canvasPlacement.at(canvasWidth, canvasHeight);
		var position = saved != null ? saved : unplaced && getPreferredLocation() != null ? null : requested;
		displayLocation = null;
		if (position == null)
			return emptyMap();
		var at = frameLayout.clamp(position, canvasWidth, canvasHeight);
		if (saved != null)
			displayLocation = at;
		return frameLayout.at(at.x, at.y);
	}

	/**
	 * Fable review N1: the rings as they would be drawn with the overlay's top-left at this point, after the same canvas
	 * clamp as {@link #nextBounds(int, int)} and RuneLite. Nothing is moved. The settings are read once here, not per point
	 * (a search asks for up to 80,000).
	 */
	public Function<Point, Map<Orb, Rectangle>> boundsAt(int canvasWidth, int canvasHeight)
	{
		var l = layout();
		return topLeft -> {
			var at = l.clamp(topLeft, canvasWidth, canvasHeight);
			return l.at(at.x, at.y);
		};
	}

	private Layout layout()
	{
		if (barsLook())
			return barLayout();
		double scale = scaleOf(config.scalePercent());
		int enabled = enabledBits();
		var order = config.order();
		var arrangement = config.arrangement();
		int spacing = spacing(config);
		boolean strip = false;
		for (Orb orb : ORBS)
			strip |= (enabled & (1 << orb.ordinal())) != 0 && StateBuilder.maySecondLine(config, orb);
		var previous = cachedLayout;
		if (previous != null && previous.faces == null && previous.scale == scale && previous.enabled == enabled && previous.arrangement == arrangement && previous.spacing == spacing && previous.strip == strip && Objects.equals(previous.order, order))
		{
			return previous;
		}
		var orbs = LayoutMath.order(order, active(enabled));
		var centres = LayoutMath.centres(arrangement, orbs.size(), spacing, scale, new Point(),
										 LayoutMath.arcRadius(90, spacing, scale));
		int pad = pad(scale);
		var box = new Rectangle(-1, -1); // empty: the first point sets it
		for (Point p : centres)
			box.add(p);
		for (Point p : centres)
			p.translate(pad - box.x, pad - box.y);
		var size = orbs.isEmpty() ? new Dimension()
								  : new Dimension(box.width + 2 * pad, box.height + 2 * pad + (strip ? labelStrip(scale) : 0));
		cachedLayout = new Layout(orbs, centres, size, scale, enabled, order, arrangement, spacing, strip, null, null);
		return cachedLayout;
	}

	private static Set<Orb> active(int enabled)
	{
		Set<Orb> active = EnumSet.allOf(Orb.class);
		active.removeIf(orb -> (enabled & (1 << orb.ordinal())) == 0);
		return active;
	}

	/**
	 * The Bars look's group (owner spec 2026-12-12): the upright bars (hitpoints, prayer) side by side, then the compass
	 * and world map, in a row; the flat bars (run, special attack) stacked under it; each part centred. "Order" sets
	 * who comes first within each part; "Arrangement" does not apply. Faces keep their painted margins apart plus
	 * "Gap".
	 */
	private Layout barLayout()
	{
		double scale = scaleOf(config.scalePercent());
		int enabled = enabledBits();
		var order = config.order();
		int gap = (int) round(max(0, min(100, config.gap())) * scale);
		var sizes = new int[12]; // length and width of each bar, then 1 for one that stands
		var active = active(enabled);
		for (Orb orb : active)
		{
			if (!orb.isMapControl())
			{
				sizes[2 * orb.ordinal()] = com.superorbs.BarSizes.length(config, orb);
				sizes[2 * orb.ordinal() + 1] = com.superorbs.BarSizes.width(config, orb);
				sizes[8 + orb.ordinal()] = com.superorbs.BarSizes.upright(config, orb) ? 1 : 0;
			}
		}
		var previous = cachedLayout;
		if (previous != null && previous.faces != null && previous.scale == scale && previous.enabled == enabled && previous.spacing == gap && java.util.Arrays.equals(previous.barSizes, sizes) && Objects.equals(previous.order, order))
		{
			return previous;
		}
		var orbs = LayoutMath.order(order, active);
		List<Orb> row = new ArrayList<>();
		List<Orb> stack = new ArrayList<>();
		for (Orb o : orbs)
			(o.isMapControl() || sizes[8 + o.ordinal()] == 1 ? row : stack).add(o);
		List<Orb> placedOrder = new ArrayList<>(row);
		placedOrder.addAll(stack);
		Map<Orb, Footprint> feet = new EnumMap<>(Orb.class);
		int margin = 0;
		for (Orb o : placedOrder)
		{
			var f = o.isMapControl() ? Footprint.orb(scale)
									 : Footprint.bar(BarGeometry.face(sizes[8 + o.ordinal()] == 1, sizes[2 * o.ordinal()], sizes[2 * o.ordinal() + 1], scale), scale);
			feet.put(o, f);
			margin = max(margin, outerMargin(new Rectangle(f.faceWidth, f.faceHeight)));
		}
		int sep = 2 * margin + gap;
		int rowWidth = 0;
		int rowHeight = 0;
		for (Orb o : row)
		{
			rowWidth += (rowWidth == 0 ? 0 : sep) + feet.get(o).faceWidth;
			rowHeight = max(rowHeight, feet.get(o).faceHeight);
		}
		int width = rowWidth;
		for (Orb o : stack)
			width = max(width, feet.get(o).faceWidth);
		Map<Orb, Rectangle> faces = new EnumMap<>(Orb.class);
		int x = (width - rowWidth) / 2;
		for (Orb o : row)
		{
			var f = feet.get(o);
			faces.put(o, new Rectangle(x, 0, f.faceWidth, f.faceHeight));
			x += f.faceWidth + sep;
		}
		int y = row.isEmpty() ? 0 : rowHeight + sep;
		for (Orb o : stack)
		{
			var f = feet.get(o);
			faces.put(o, new Rectangle((width - f.faceWidth) / 2, y, f.faceWidth, f.faceHeight));
			y += f.faceHeight + sep;
		}
		// the box: every face with its own painted margin (and room for its number)
		Rectangle all = null;
		for (Orb o : placedOrder)
		{
			var f = feet.get(o);
			var face = faces.get(o);
			var box = new Rectangle(face.x + face.width / 2 - f.centreX, face.y + face.height / 2 - f.centreY,
									f.boxWidth, f.boxHeight);
			all = all == null ? box : all.union(box);
		}
		List<Point> centres = new ArrayList<>();
		for (Orb o : placedOrder)
		{
			faces.get(o).translate(-all.x, -all.y);
			var face = faces.get(o);
			centres.add(new Point(face.x + face.width / 2, face.y + face.height / 2));
		}
		var size = placedOrder.isEmpty() ? new Dimension() : all.getSize();
		cachedLayout = new Layout(placedOrder, centres, size, scale, enabled, order, Arrangement.ROW, gap, false, faces, sizes);
		return cachedLayout;
	}

	private static final class Layout
	{
		private final List<Orb> orbs;
		/** The Bars look: each face (relative to the overlay's top-left), and the bar settings it was built from. */
		private final Map<Orb, Rectangle> faces;
		private final int[] barSizes;
		private final List<Point> centres;
		private final Dimension size;
		private final int radius;
		private final double scale;
		private final int enabled;
		private final String order;
		private final Arrangement arrangement;
		private final int spacing;
		private final boolean strip;

		private Layout(List<Orb> orbs, List<Point> centres, Dimension size, double scale, int enabled, String order,
			Arrangement arrangement, int spacing, boolean strip, Map<Orb, Rectangle> faces, int[] barSizes)
		{
			this.faces = faces;
			this.barSizes = barSizes;
			this.orbs = orbs;
			this.centres = centres;
			this.size = size;
			this.radius = radius(scale);
			this.scale = scale;
			this.enabled = enabled;
			this.order = order;
			this.arrangement = arrangement;
			this.spacing = spacing;
			this.strip = strip;
		}

		/** This top-left, moved so that the whole box is on the canvas. */
		private Point clamp(Point topLeft, int width, int height)
		{
			return new Point(CanvasPlacement.clamp(topLeft.x, width, size.width), CanvasPlacement.clamp(topLeft.y, height, size.height));
		}

		private Map<Orb, Rectangle> at(int x, int y)
		{
			Map<Orb, Rectangle> result = new EnumMap<>(Orb.class);
			if (faces != null)
			{
				for (Map.Entry<Orb, Rectangle> e : faces.entrySet())
				{
					var r = new Rectangle(e.getValue());
					r.translate(x, y);
					result.put(e.getKey(), r);
				}
				return result;
			}
			for (int i = 0; i < orbs.size(); i++)
			{
				var p = centres.get(i);
				result.put(orbs.get(i), new Rectangle(x + p.x - radius, y + p.y - radius, 2 * radius, 2 * radius));
			}
			return result;
		}
	}

	@Override
	public Rectangle labelBounds(Orb orb, long frame)
	{
		return pixels[orb.ordinal()].labelBounds(lastBounds.get(orb), frame);
	}

	@Override
	public boolean prepare(Orb orb, Map<Orb, Rectangle> plan)
	{
		long frame = frames.getAsLong();
		var layout = layoutFrame == frame ? frameLayout : layout();
		return pixels[orb.ordinal()].prepare(frame, source, clock.getAsLong(), layout.scale, layout.strip,
			config.reducedMotion(), hover, plan);
	}

	@Override
	Dimension draw(Graphics2D g, long frame)
	{
		var layout = layoutFrame == frame ? frameLayout : layout();
		var bounds = getBounds();
		int x = bounds.x;
		int y = bounds.y;
		unplaced = getPreferredLocation() == null;
		if (requested == null || requested.x != x || requested.y != y || plannedLayout != layout)
		{
			requested = new Point(x, y);
			planned = unmodifiableMap(layout.at(x, y));
			plannedLayout = layout;
		}
		Map<Orb, Rectangle> verified;
		if (placement == null)
		{
			// The standalone overlay has no native widgets to coordinate.
			verified = planned;
			for (Orb orb : layout.orbs)
				prepare(orb, planned);
		}
		else
		{
			verified = placement.get();
		}
		present(g, verified, frame, x, y, false);
		if (layoutFrame == frame && displayLocation != null)
			bounds.setLocation(displayLocation);
		return layout.orbs.isEmpty() ? null : layout.size;
	}

	private Layout plannedLayout;

	@Override
	void present(Graphics2D graphics, Map<Orb, Rectangle> verified, long frame, int x, int y, boolean missedOnly)
	{
		if (verified.isEmpty())
		{
			lastBounds = emptyMap();
			return;
		}
		var shown = verified;
		for (Orb orb : ORBS)
		{
			var disc = verified.get(orb);
			var raster = pixels[orb.ordinal()];
			if (disc == null || missedOnly && raster.drawnFrame() == frame || raster.present(graphics, disc, frame, x, y))
			{
				continue;
			}
			if (shown == verified)
				shown = new EnumMap<>(verified);
			shown.remove(orb);
		}
		lastBounds = shown == verified ? verified : unmodifiableMap(shown);
	}
}
