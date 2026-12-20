package com.superorbs.overlay;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.data.StateBuilder;
import com.superorbs.layout.Arrangement;
import com.superorbs.layout.CanvasPlacement;
import com.superorbs.layout.LayoutMath;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import com.superorbs.layout.*;
import com.superorbs.model.*;
import com.superorbs.render.*;
import java.awt.*;
import java.util.*;
import java.util.function.*;
import net.runelite.client.ui.overlay.*;
import static com.superorbs.render.OrbPainter.*;
import static java.lang.Math.*;
import static java.util.Collections.*;

/** All enabled orbs as one movable group in the chosen arrangement. */
public class OrbGroupOverlay extends Overlay implements OrbBounds
{
	static final int DISC = 32;
	private static final Orb[] ORBS = Orb.values();
	private final SuperOrbsConfig config;
	private final OrbStateSource source;
	private volatile Map<Orb, Rectangle> lastBounds = Collections.emptyMap();

	private final java.util.function.LongSupplier clock;
	private volatile Map<Orb, Rectangle> planned = Collections.emptyMap();
	private final PreparedOrb[] pixels = new PreparedOrb[ORBS.length];

	/** M9: client thread, after this overlay is removed. */
	public void release()
	{
		for (PreparedOrb p : pixels)
		{
			if (p != null)
			{
				p.release();
			}
		}
	}
	private volatile HoverSource hover = o -> 0;
	private volatile java.util.function.LongSupplier frames = () -> 0L;

	public OrbGroupOverlay(SuperOrbsConfig config, OrbStateSource source)
	{
		this(config, source, OrbPainter::monotonicMillis);
	}

	/** The clock is what the state source and the painter see as "now" (the plugin passes its own; tests set it). */
	public OrbGroupOverlay(SuperOrbsConfig config, OrbStateSource source, java.util.function.LongSupplier clock)
	{
		this.config = config;
		this.source = source;
		this.clock = clock;
		for (Orb orb : ORBS)
		{
			pixels[orb.ordinal()] = new PreparedOrb(orb);
		}
		setPosition(OverlayPosition.DETACHED);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(true);
	}

	@Override
	public String getName()
	{
		return "SuperOrbsGroup";
	}

	@Override
	public long drawnFrame(Orb o)
	{
		return pixels[o.ordinal()].drawnFrame();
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

	/** Canvas rectangle of each drawn disc, as of the last frame. */
	@Override
	public Map<Orb, Rectangle> plannedBounds()
	{
		return planned;
	}

	@Override
	public Map<Orb, Rectangle> lastBounds()
	{
		return lastBounds;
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
	public java.awt.Point firstCentreOffset()
	{
		Layout layout = layout();
		return layout.centres.isEmpty() ? null : new Point(layout.centres.get(0));
	}

	@Override
	public boolean placeFirstOrbAt(java.awt.Point canvasCentre)
	{
		return OrbBounds.place(this, this, canvasCentre);
	}

	@Override
	public java.awt.Point defaultLocation(java.awt.Point canvasCentre)
	{
		return OrbBounds.at(firstCentreOffset(), canvasCentre);
	}

	/** Centre-to-centre distance at scale 1. */
	static int spacing(SuperOrbsConfig c)
	{
		double scale = OrbPainter.scaleOf(c.scalePercent());
		int radius = OrbPainter.radius(scale);
		OrbShape shape = OrbShape.forLook(c.look());
		boolean arc = c.arrangement() == Arrangement.ARC;
		int outer = OrbPainter.outerReach(radius);
		double reach = arc ? shape.diagonalReach(radius, outer) : outer;
		int halfWidth = Math.min(radius, GAME_BUTTON_W / 2);
		int halfHeight = Math.min(radius, GAME_BUTTON_H / 2);
		int buttonReach;
		switch (c.arrangement())
		{
			case COLUMN:
				buttonReach = halfHeight;
				break;
			case ARC:
				buttonReach = (int) Math.ceil(Math.hypot(halfWidth, halfHeight));
				break;
			default:
				buttonReach = halfWidth;
				break;
		}
		int gap = Math.max(0, Math.min(100, c.gap()));
		boolean warningRim = c.orbEnabled_HP() && c.lowHpRim()
			|| c.orbEnabled_PRAYER() && (c.lowPrayerRim() || c.quickPrayerReminder() || c.regenPotionReminder())
			|| c.orbEnabled_RUN() && c.lowRunRim();
		// Both buttons need room for centre tolerance. Arc centres can also round toward each other.
		double paintedSpacing = warningRim ? 2 * reach + 2 : 2 * (arc ? shape.diagonalReach(radius, radius) : radius);
		int safeSpacing = (int) Math.ceil(Math.max(reach + buttonReach + 4, paintedSpacing) / scale);
		return Math.max(DISC, safeSpacing) + gap;
	}

	/** Smallest distance between two ring centres, in screen pixels (the game's orb circle is 26 px). */
	public static final int MIN_CENTRE_PX = 37;
	/** The game's click button of an orb (the real widgets, build 1b45ca5): 50 x 26, it does not scale with our size. */
	public static final int GAME_BUTTON_W = 50;
	public static final int GAME_BUTTON_H = 26;

	private int enabledBits()
	{
		int bits = (config.orbEnabled_HP() ? 1 : 0) | (config.orbEnabled_PRAYER() ? 2 : 0)
			| (config.orbEnabled_RUN() ? 4 : 0) | (config.orbEnabled_SPEC() ? 8 : 0);
		for (Orb orb : mapControls)
		{
			bits |= 1 << orb.ordinal();
		}
		return bits;
	}

	private Set<Orb> mapControls = Collections.emptySet();

	public void useMapControls(Set<Orb> controls)
	{
		mapControls = controls;
	}

	private java.util.function.Supplier<Map<Orb, Rectangle>> placement;
	private Point requested;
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
	private long layoutFrame = Long.MIN_VALUE;
	private CanvasPlacement canvasPlacement;
	private Point displayLocation;

	@Override
	public void useCanvasPlacement(CanvasPlacement placement)
	{
		canvasPlacement = placement;
	}

	@Override
	public void usePlacement(java.util.function.Supplier<Map<Orb, Rectangle>> verified)
	{
		placement = verified;
	}

	@Override
	public Map<Orb, Rectangle> nextBounds()
	{
		frameLayout = layout();
		layoutFrame = frames.getAsLong();
		return requested == null ? Collections.emptyMap() : frameLayout.at(requested.x, requested.y);
	}

	@Override
	public Map<Orb, Rectangle> nextBounds(int canvasWidth, int canvasHeight)
	{
		frameLayout = layout();
		layoutFrame = frames.getAsLong();
		Point saved = canvasPlacement == null ? null : canvasPlacement.at(canvasWidth, canvasHeight);
		Point position = saved == null ? requested : saved;
		displayLocation = null;
		if (position == null)
		{
			return Collections.emptyMap();
		}
		int x = CanvasPlacement.clamp(position.x, canvasWidth, frameLayout.size.width);
		int y = CanvasPlacement.clamp(position.y, canvasHeight, frameLayout.size.height);
		if (saved != null)
		{
			displayLocation = new Point(x, y);
		}
		return frameLayout.at(x, y);
	}

	/**
	 * Fable review N1: the rings as they would be drawn with the overlay's top-left at this point, after the same canvas
	 * clamp as {@link #nextBounds(int, int)} and RuneLite. Nothing is moved.
	 */
	public Map<Orb, Rectangle> boundsAt(Point topLeft, int canvasWidth, int canvasHeight)
	{
		Layout l = layout();
		return l.at(CanvasPlacement.clamp(topLeft.x, canvasWidth, l.size.width),
			CanvasPlacement.clamp(topLeft.y, canvasHeight, l.size.height));
	}

	private volatile java.util.function.Supplier<com.superorbs.model.OrbLook> look;

	@Override
	public void useLook(java.util.function.Supplier<com.superorbs.model.OrbLook> frameLook)
	{
		look = frameLook;
	}

	private boolean bars()
	{
		java.util.function.Supplier<com.superorbs.model.OrbLook> l = look;
		return (l == null ? config.look() : l.get()) == com.superorbs.model.OrbLook.BARS;
	}

	private Layout layout()
	{
		if (bars())
		{
			return barLayout();
		}
		double scale = OrbPainter.scaleOf(config.scalePercent());
		int enabled = enabledBits();
		String order = config.order();
		Arrangement arrangement = config.arrangement();
		int spacing = spacing(config);
		boolean strip = false;
		for (Orb orb : ORBS)
		{
			strip |= (enabled & (1 << orb.ordinal())) != 0 && StateBuilder.maySecondLine(config, orb);
		}
		Layout previous = cachedLayout;
		if (previous != null && previous.faces == null && previous.scale == scale && previous.enabled == enabled
			&& previous.arrangement == arrangement && previous.spacing == spacing && previous.strip == strip
			&& Objects.equals(previous.order, order))
		{
			return previous;
		}
		Set<Orb> active = EnumSet.noneOf(Orb.class);
		for (Orb orb : ORBS)
		{
			if ((enabled & (1 << orb.ordinal())) != 0)
			{
				active.add(orb);
			}
		}
		List<Orb> orbs = LayoutMath.order(order, active);
		List<Point> centres = LayoutMath.centres(arrangement, orbs.size(), spacing, scale, new Point(),
			LayoutMath.arcRadius(90, spacing, scale));
		int pad = OrbPainter.pad(scale);
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		for (Point p : centres)
		{
			minX = Math.min(minX, p.x);
			minY = Math.min(minY, p.y);
			maxX = Math.max(maxX, p.x);
			maxY = Math.max(maxY, p.y);
		}
		for (Point p : centres)
		{
			p.translate(pad - minX, pad - minY);
		}
		Dimension size = orbs.isEmpty() ? new Dimension()
			: new Dimension(maxX - minX + 2 * pad, maxY - minY + 2 * pad + (strip ? OrbPainter.labelStrip(scale) : 0));
		cachedLayout = new Layout(orbs, centres, size, scale, enabled, order, arrangement, spacing, strip);
		return cachedLayout;
	}

	/**
	 * The Bars look's group (owner spec 2026-12-12): the upright bars (hitpoints, prayer) side by side, then the compass
	 * and world map, in a row; the flat bars (run, special attack) stacked under it; each part centred. "Order" sets
	 * who comes first within each part; "Arrangement" does not apply. Faces keep their painted margins apart plus
	 * "Gap".
	 */
	private Layout barLayout()
	{
		double scale = OrbPainter.scaleOf(config.scalePercent());
		int enabled = enabledBits();
		String order = config.order();
		int gap = (int) Math.round(Math.max(0, Math.min(100, config.gap())) * scale);
		int[] sizes = new int[8];
		Set<Orb> active = EnumSet.noneOf(Orb.class);
		for (Orb orb : ORBS)
		{
			if ((enabled & (1 << orb.ordinal())) != 0)
			{
				active.add(orb);
				if (!orb.isMapControl())
				{
					sizes[2 * orb.ordinal()] = com.superorbs.BarSizes.length(config, orb);
					sizes[2 * orb.ordinal() + 1] = com.superorbs.BarSizes.width(config, orb);
				}
			}
		}
		Layout previous = cachedLayout;
		if (previous != null && previous.faces != null && previous.scale == scale && previous.enabled == enabled
			&& previous.spacing == gap && java.util.Arrays.equals(previous.barSizes, sizes)
			&& Objects.equals(previous.order, order))
		{
			return previous;
		}
		List<Orb> orbs = LayoutMath.order(order, active);
		List<Orb> row = new java.util.ArrayList<>();
		List<Orb> stack = new java.util.ArrayList<>();
		for (Orb o : orbs)
		{
			(o.isMapControl() || com.superorbs.render.BarGeometry.vertical(o) ? row : stack).add(o);
		}
		List<Orb> placedOrder = new java.util.ArrayList<>(row);
		placedOrder.addAll(stack);
		Map<Orb, Footprint> feet = new EnumMap<>(Orb.class);
		int margin = 0;
		for (Orb o : placedOrder)
		{
			Footprint f = o.isMapControl() ? Footprint.orb(scale)
				: Footprint.bar(com.superorbs.render.BarGeometry.face(o, sizes[2 * o.ordinal()], sizes[2 * o.ordinal() + 1], scale), scale);
			feet.put(o, f);
			margin = Math.max(margin, o.isMapControl() ? OrbPainter.outerMargin(new Rectangle(f.faceWidth, f.faceWidth))
				: OrbPainter.outerMargin(new Rectangle(f.faceWidth, f.faceHeight)));
		}
		int sep = 2 * margin + gap;
		int rowWidth = 0;
		int rowHeight = 0;
		for (Orb o : row)
		{
			rowWidth += (rowWidth == 0 ? 0 : sep) + feet.get(o).faceWidth;
			rowHeight = Math.max(rowHeight, feet.get(o).faceHeight);
		}
		int width = rowWidth;
		for (Orb o : stack)
		{
			width = Math.max(width, feet.get(o).faceWidth);
		}
		Map<Orb, Rectangle> faces = new EnumMap<>(Orb.class);
		int x = (width - rowWidth) / 2;
		for (Orb o : row)
		{
			Footprint f = feet.get(o);
			faces.put(o, new Rectangle(x, 0, f.faceWidth, f.faceHeight));
			x += f.faceWidth + sep;
		}
		int y = row.isEmpty() ? 0 : rowHeight + sep;
		for (Orb o : stack)
		{
			Footprint f = feet.get(o);
			faces.put(o, new Rectangle((width - f.faceWidth) / 2, y, f.faceWidth, f.faceHeight));
			y += f.faceHeight + sep;
		}
		// the box: every face with its own painted margin (and room for its number)
		Rectangle all = null;
		for (Orb o : placedOrder)
		{
			Footprint f = feet.get(o);
			Rectangle face = faces.get(o);
			Rectangle box = new Rectangle(face.x + face.width / 2 - f.centreX, face.y + face.height / 2 - f.centreY,
				f.boxWidth, f.boxHeight);
			all = all == null ? box : all.union(box);
		}
		List<Point> centres = new java.util.ArrayList<>();
		for (Orb o : placedOrder)
		{
			faces.get(o).translate(-all.x, -all.y);
			Rectangle face = faces.get(o);
			centres.add(new Point(face.x + face.width / 2, face.y + face.height / 2));
		}
		Dimension size = placedOrder.isEmpty() ? new Dimension() : all.getSize();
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
			Arrangement arrangement, int spacing, boolean strip)
		{
			this(orbs, centres, size, scale, enabled, order, arrangement, spacing, strip, null, null);
		}

		private Layout(List<Orb> orbs, List<Point> centres, Dimension size, double scale, int enabled, String order,
			Arrangement arrangement, int spacing, boolean strip, Map<Orb, Rectangle> faces, int[] barSizes)
		{
			this.faces = faces;
			this.barSizes = barSizes;
			this.orbs = orbs;
			this.centres = centres;
			this.size = size;
			this.radius = OrbPainter.radius(scale);
			this.scale = scale;
			this.enabled = enabled;
			this.order = order;
			this.arrangement = arrangement;
			this.spacing = spacing;
			this.strip = strip;
		}

		private Map<Orb, Rectangle> at(int x, int y)
		{
			Map<Orb, Rectangle> result = new EnumMap<>(Orb.class);
			if (faces != null)
			{
				for (Map.Entry<Orb, Rectangle> e : faces.entrySet())
				{
					Rectangle r = new Rectangle(e.getValue());
					r.translate(x, y);
					result.put(e.getKey(), r);
				}
				return result;
			}
			for (int i = 0; i < orbs.size(); i++)
			{
				Point p = centres.get(i);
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
		Layout layout = layoutFrame == frame ? frameLayout : layout();
		return pixels[orb.ordinal()].prepare(frame, source, clock.getAsLong(), layout.scale, layout.strip,
			config.reducedMotion(), hover, plan);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		long frame = frames.getAsLong();
		Layout layout = layoutFrame == frame ? frameLayout : layout();
		Rectangle bounds = getBounds();
		int x = bounds.x;
		int y = bounds.y;
		if (requested == null || requested.x != x || requested.y != y || plannedLayout != layout)
		{
			requested = new Point(x, y);
			planned = Collections.unmodifiableMap(layout.at(x, y));
			plannedLayout = layout;
		}
		Map<Orb, Rectangle> verified;
		if (placement == null)
		{
			// The standalone overlay has no native widgets to coordinate.
			verified = planned;
			for (Orb orb : layout.orbs)
			{
				prepare(orb, planned);
			}
		}
		else
		{
			verified = placement.get();
		}
		present(g, verified, frame, x, y, false);
		if (layoutFrame == frame && displayLocation != null)
		{
			bounds.setLocation(displayLocation);
		}
		return layout.orbs.isEmpty() ? null : layout.size;
	}

	@Override
	public void presentMissed(Graphics2D graphics)
	{
		if (placement != null)
		{
			present(graphics, placement.get(), frames.getAsLong(), 0, 0, true);
		}
	}

	private Layout plannedLayout;

	private void present(Graphics2D graphics, Map<Orb, Rectangle> verified, long frame, int x, int y, boolean missedOnly)
	{
		if (verified.isEmpty())
		{
			lastBounds = Collections.emptyMap();
			return;
		}
		Map<Orb, Rectangle> shown = verified;
		for (Orb orb : ORBS)
		{
			Rectangle disc = verified.get(orb);
			PreparedOrb raster = pixels[orb.ordinal()];
			if (disc == null || missedOnly && raster.drawnFrame() == frame || raster.present(graphics, disc, frame, x, y))
			{
				continue;
			}
			if (shown == verified)
			{
				shown = new EnumMap<>(Orb.class);
				shown.putAll(verified);
			}
			shown.remove(orb);
		}
		lastBounds = shown == verified ? verified : Collections.unmodifiableMap(shown);
	}
}
