package com.superorbs.render;

import com.superorbs.model.*;
import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.geom.*;
import java.awt.image.*;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import net.runelite.client.ui.FontManager;
import static com.superorbs.Failsafe.*;
import static com.superorbs.model.Palette.*;
import static java.awt.Color.*;
import static java.awt.RenderingHints.*;
import static java.lang.Math.*;

/**
 * Draws one ring-style orb (spec section 4, "Look v2"): a flat solid disc and every ring layer rasterised by our own anti-aliased coverage test (Java2D only does the text and the flick line); near-black outline, track + value ring,
 * outer lane, markers and centre text. Shapes are smooth (coverage anti-aliasing); the numbers stay pixel-exact in
 * the game's own font with text anti-aliasing off.
 * Radii and widths are in 1x units, snapped to whole pixels by {@link #radius}, {@link #outline} and
 * {@link #ringWidth}. The orb occupies the 2R square centred on (cx, cy).
 */
public final class OrbPainter
{
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(OrbPainter.class);
	static final Color OUTLINE = new Color(0x0B, 0x0B, 0x0B, round(255 * 0.85f));
	static final Color SILVER_OUTLINE = new Color(0xC7, 0xCC, 0xD2);
	private static final Color SHADOW = BLACK;
	private static final FontRenderContext FRC = new FontRenderContext(null, false, false);
	private static final double LIGHT_LUMINANCE = 0.175; // white text drops under 4.5:1 contrast on a fill brighter than this
	static final Color FLICK_EDGE = new Color(0x0B0B0B);
	private static final BasicStroke PIXEL_STROKE = new BasicStroke(1f);
	private static final Color NOTCH = new Color(0x101614);

	private OrbPainter()
	{
	}

	/** Orb radius R in pixels (half the box side). */
	public static int radius(double scale)
	{
		return (int) round(16 * scale);
	}

	/** Outline width o. */
	public static int outline(double scale)
	{
		return (int) max(1, round(scale));
	}

	private static int rimWidth(double scale, RimStyle rim)
	{
		return rim == RimStyle.NONE ? 0 : outline(scale);
	}

	/** Ring width w (variant E2: 1 px thicker than 2 s). */
	public static int ringWidth(double scale)
	{
		return ringWidth(scale, RingThickness.NORMAL);
	}

	private static int ringWidth(double scale, RingThickness thickness)
	{
		int change = thickness == null ? 0 : thickness.pixels();
		return max(1, (int) round(2 * scale) + 1 + (int) round(change * scale));
	}

	/** Radius of the flat disc area (inside the ring). */
	public static int discRadius(double scale)
	{
		return radius(scale) - outline(scale) - ringWidth(scale);
	}

	private static int discRadius(OrbState state, double scale)
	{
		int radius = radius(scale);
		return state.classicArt != null ? ClassicOrbArt.gaugeRadius(radius)
			: radius - rimWidth(scale, state.rim) - ringWidth(scale, state.ringThickness);
	}

	/** Outline band [R-o, R) and empty-track band [R-o-w, R-o), anti-aliased, cached per (R, o, w). */
	private static final class Frame
	{
		final BufferedImage frame;

		Frame(int rad, int o, int w, Color outline, Color trackColour, OrbShape shape)
		{
			int size = 2 * rad;
			frame = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
			var f = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
			if (o > 0)
				band(f, size, shape, rad, rad - o, rad, outline.getRGB(), 1, false);
			var track = new int[f.length];
			band(track, size, shape, rad, rad - o - w, rad - o, trackColour.getRGB(), 1, false);
			for (int i = 0; i < f.length; i++)
			{
				int trackAlpha = track[i] >>> 24;
				if (trackAlpha == 0)
					continue;
				int outlineAlpha = f[i] >>> 24;
				// Track and outline occupy disjoint subpixels. Add their coverage and weight each colour
				// by its contribution so an inner-edge track pixel cannot erase part of the outline.
				int alpha = outlineAlpha + trackAlpha;
				int red = channelAtSeam(outline.getRed(), outlineAlpha, trackColour.getRed(), trackAlpha, alpha);
				int green = channelAtSeam(outline.getGreen(), outlineAlpha, trackColour.getGreen(), trackAlpha, alpha);
				int blue = channelAtSeam(outline.getBlue(), outlineAlpha, trackColour.getBlue(), trackAlpha, alpha);
				f[i] = (alpha << 24) | (red << 16) | (green << 8) | blue;
			}
		}

		private static int channelAtSeam(int outline, int outlineAlpha, int track, int trackAlpha, int alpha)
		{
			return (outline * outlineAlpha + track * trackAlpha + alpha / 2) / alpha;
		}
	}

	/** The outer lane is o + 1 wide (variant E2), the breathing rim sits one pixel further out. */
	private static final int LANE_EXTRA = 1;
	private static final Map<Long, Frame> FRAMES = new ConcurrentHashMap<>();

	/** M7: drops every cached picture (plugin switched off); they are rebuilt on demand. */
	public static void clearCaches()
	{
		FRAMES.clear();
		HOVER_GLOWS.clear();
		FLAT.clear();
		SHAPED.clear();
		COVER.clear();
		COMPASS_KITS.clear();
		SquareBands.clearCache();
	}
	/**
	 * Fable review O5: one scratch image per size (orbs of different own sizes repaint in turn), at most
	 * {@link #SCRATCH_SIZES} sizes per thread, the least recently used dropped first.
	 */
	private static final int SCRATCH_SIZES = 8;
	private static final ThreadLocal<Map<Integer, BufferedImage>> SCRATCH = ThreadLocal.withInitial(() -> new java.util.LinkedHashMap<Integer, BufferedImage>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Integer, BufferedImage> eldest)
		{
			return size() > SCRATCH_SIZES;
		}
	});
	private static Frame frame(int rad, int o, int w, RimStyle rim, OrbShape shape, Color customColour)
	{
		if (FRAMES.size() > 64)
			FRAMES.clear();
		long colourKey = customColour == null ? 0 : (1L << 24) | (customColour.getRGB() & 0xFFFFFFL);
		long key = ((long) shape.ordinal() << 56) | ((long) rim.ordinal() << 54) | ((long) rad << 45) | ((long) o << 35) | ((long) w << 25) | colourKey;
		var cached = FRAMES.get(key);
		if (cached != null)
			return cached;
		var outline = w == 0 && customColour != null ? customColour : rim == RimStyle.SILVER ? SILVER_OUTLINE
																							 : OUTLINE;
		var track = w > 0 && customColour != null ? customColour : TRACK;
		return FRAMES.computeIfAbsent(key, k -> new Frame(rad, o, w, outline, track, shape));
	}

	/** The scale for a size setting in percent; a hand-edited or foreign profile value outside 60-200 is clamped (M2). */
	public static double scaleOf(int percent)
	{
		return max(60, min(200, percent)) / 100.0;
	}

	/** Milliseconds from a clock that never steps (a wall clock change must not end or restart a flash, M1). */
	public static long monotonicMillis()
	{
		return System.nanoTime() / 1_000_000L;
	}

	/** Reach of the outermost warning band. The decorative rim style keeps the same outer ring radius. */
	public static int outerReach(int radiusPx)
	{
		return rimEnd(radiusPx / 16.0);
	}

	/**
	 * Pixels an orb's painted bands reach past its face rectangle: the same as {@code outerReach(width / 2) - width / 2}
	 * for a round or square orb; a bar's follow its thickness (the shorter side), never its length.
	 */
	public static int outerMargin(Rectangle face)
	{
		int half = min(face.width, face.height) / 2;
		return outerReach(half) - half;
	}

	/** Overlay pad: pixels from an orb centre to the outermost band (the breathing rim). */
	public static int rimEnd(double scale)
	{
		return radius(scale) + 2 * outline(scale) + 2 + LANE_EXTRA + max(1, (int) round(2 * scale));
	}

	/**
	 * Pad an overlay must keep round an orb centre: the outermost band, or half of the widest text shape (five
	 * widest digits, outline included) when that is wider (small scales), plus one pixel of air.
	 */
	public static int pad(double scale)
	{
		var c = padAt;
		if (c != null && c.scale == scale)
			return c.pad;
		Font font = gameFont(scale);
		var b = shapedBounds(font, "88888");
		int half = (b.width + 1) / 2 + outline(scale) + 1;
		int pad = max(outerReach(radius(scale)), half) + 1;
		padAt = new PadAt(scale, pad);
		return pad;
	}

	private static final class PadAt
	{
		final double scale;
		final int pad;

		PadAt(double scale, int pad)
		{
			this.scale = scale;
			this.pad = pad;
		}
	}

	private static volatile PadAt padAt;

	private static void band(int[] px, int size, OrbShape shape, int base, int inner, int outer, int argb,
		double fraction, boolean sharpCut)
	{
		if (shape == OrbShape.CIRCLE)
		{
			band(px, size, inner, outer, argb, fraction, sharpCut);
		}
		else
		{
			SquareBands.paint(px, size, shape, base, inner, outer, argb, 0, fraction, sharpCut);
		}
	}

	private static boolean inSweep(double x, double y, double end, double sin, double cos)
	{
		boolean before = sin * -y - cos * x > 0;
		return end <= PI ? x > 0 && before : x > 0 || before;
	}

	/** Anti-alias the circular edges with subpixel coverage. Primary gauges have a whole-pixel cut. */
	private static void band(int[] px, int size, double r0, double r1, int argb, double frac, boolean sharpCut)
	{
		double c = size / 2.0;
		double a0 = r0 * r0;
		double a1 = r1 * r1;
		double endA = 2 * PI * frac;
		double sinE = sin(endA);
		double cosE = cos(endA);
		int lo = (int) max(0, floor(c - r1) - 2);
		int hi = (int) min(size - 1, ceil(c + r1) + 2);
		int baseA = argb >>> 24;
		for (int y = lo; y <= hi; y++)
		{
			double dy = y + 0.5 - c;
			for (int x = lo; x <= hi; x++)
			{
				double dx = x + 0.5 - c;
				double dd = sqrt(dx * dx + dy * dy);
				if (dd < r0 - 1.0 || dd > r1 + 1.0 || sharpCut && frac < 1 && !inSweep(dx, dy, endA, sinE, cosE))
				{
					continue;
				}
				double cov;
				if ((sharpCut || frac >= 1) && dd >= r0 + 0.75 && dd <= r1 - 0.75)
				{
					cov = 1;
				}
				else
				{
					int n = 0;
					for (int sy = 0; sy < 4; sy++)
					{
						for (int sx = 0; sx < 4; sx++)
						{
							double xSample = dx + (sx - 1.5) / 4;
							double ySample = dy + (sy - 1.5) / 4;
							double distance = xSample * xSample + ySample * ySample;
							if (distance >= a0 && distance < a1
								&& (sharpCut || frac >= 1 || inSweep(xSample, ySample, endA, sinE, cosE)))
							{
								n++;
							}
						}
					}
					if (n == 0)
						continue;
					cov = n / 16.0;
				}
				int col = argb;
				if (cov < 1)
					col = (col & 0xFFFFFF) | ((int) round(baseA * cov) << 24);
				px[y * size + x] = col;
			}
		}
	}

	private static void disc(int[] px, int size, double ccx, double ccy, double r, int argb, double limit)
	{
		double c = size / 2.0;
		for (int y = 0; y < size; y++)
		{
			for (int x = 0; x < size; x++)
			{
				double dx = x + 0.5 - c;
				double dy = y + 0.5 - c;
				double ex = x + 0.5 - c - ccx;
				double ey = y + 0.5 - c - ccy;
				if (ex * ex + ey * ey <= r * r && dx * dx + dy * dy < limit * limit)
					px[y * size + x] = argb;
			}
		}
	}

	/** The breathing rim's colour now (rings and bars). */
	static int rimColour(OrbState s, long nowMs, boolean reducedMotion)
	{
		double a = reducedMotion ? 0.40 : 0.375 - 0.175 * cos(2 * PI * nowMs / 1800.0);
		// the regen-potion reminder: the regen line's lighter cyan, fainter than the warnings
		return s.breathing == OrbState.Breathing.SOFT ? argb(REGEN_CUE, a * 0.7) : argb(s.breathing == OrbState.Breathing.RED ? HP_LOW : HP_MID, a);
	}

	private static int argb(Color c, double alpha)
	{
		return (((int) round(255 * clamp(alpha)) & 255) << 24) | (c.getRGB() & 0xFFFFFF);
	}

	/** The game's click area of an orb is a 50 x 26 button (the real widgets) that cannot grow. */
	public static final int LIVE_SPOT_W = 50;
	public static final int LIVE_SPOT_H = 26;

	/** The hover raster extends past the orb's placement bounds. */
	private static final Map<Long, BufferedImage> HOVER_GLOWS = new ConcurrentHashMap<>();

	public static void paintHoverGlow(Graphics2D graphics, OrbState state, int cx, int cy, double scale, int level)
	{
		if (level <= 0 || state.orb.isMapControl())
			return;
		int radius = radius(scale);
		// a thin halo (owner 2026-12-12: the 8 px glow was too big)
		int spread = max(2, (int) round(4 * scale));
		var colour = state.customDisc && !state.customRing ? state.discColour : state.ringColour;
		int rgb = colour.getRGB() & 0xFFFFFF;
		long key = ((long) state.shape.ordinal() << 40) | ((long) radius << 32) | ((long) spread << 24) | rgb;
		var glow = HOVER_GLOWS.get(key);
		if (glow == null)
		{
			if (HOVER_GLOWS.size() >= 128)
				HOVER_GLOWS.clear();
			glow = HOVER_GLOWS.computeIfAbsent(key, k -> hoverGlow(state.shape, radius, spread, rgb));
		}
		var g = (Graphics2D) graphics.create();
		try
		{
			g.setComposite(AlphaComposite.SrcOver.derive(level == 2 ? 1f : 0.72f));
			g.drawImage(glow, cx - radius - spread, cy - radius - spread, null);
		}
		finally
		{
			g.dispose();
		}
	}

	private static BufferedImage hoverGlow(OrbShape shape, int radius, int spread, int rgb)
	{
		int pad = radius + spread;
		int size = 2 * pad;
		var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		var argb = pixels(image);
		double corner = shape == OrbShape.CIRCLE ? radius : shape.corner(radius, radius);
		double straight = radius - corner;
		double sigma = spread / 1.9;
		for (int y = 0; y < size; y++)
		{
			double dy = max(0, abs(y + 0.5 - pad) - straight);
			for (int x = 0; x < size; x++)
			{
				double dx = max(0, abs(x + 0.5 - pad) - straight);
				double distance = hypot(dx, dy) - corner;
				if (distance > 0 && distance <= spread)
				{
					double fade = min(1, (spread - distance) / (spread / 6.0));
					int alpha = (int) round(130 * fade * exp(-0.5 * (distance / sigma) * (distance / sigma)));
					argb[y * size + x] = (alpha << 24) | rgb;
				}
			}
		}
		return image;
	}

	/** Hover level 3: another interface is over the ring, so it is veiled dark and crossed (its click does nothing). */
	public static void paintCoveredVeil(Graphics2D graphics, int cx, int cy, double scale, OrbShape shape)
	{
		var g = (Graphics2D) graphics.create();
		try
		{
			int rad = radius(scale);
			g.translate(cx, cy);
			g.clip(shape.outline(rad, rad));
			g.setColor(new Color(0, 0, 0, 150));
			// dark only: the white cross it once had read as an unknown "X icon" on the face (tester 2026-12-12)
			g.fillRect(-rad, -rad, 2 * rad, 2 * rad);
		}
		finally
		{
			g.dispose();
		}
	}

	/** A quiet marker for the game's 50 × 26 spot on enlarged status orbs. */
	public static void paintLiveSpot(Graphics2D graphics, int cx, int cy, double scale, int level, OrbShape shape)
	{
		if (level <= 0 || scale <= 1.0)
			return;
		var g = (Graphics2D) graphics.create();
		try
		{
			int rad = radius(scale);
			g.translate(cx, cy);
			g.clip(shape.outline(rad, rad));
			g.setColor(new Color(255, 255, 255, 40));
			int left = -LIVE_SPOT_W / 2;
			int top = -LIVE_SPOT_H / 2;
			g.fillRect(left, top, LIVE_SPOT_W, 1);
			g.fillRect(left, top + LIVE_SPOT_H - 1, LIVE_SPOT_W, 1);
			g.fillRect(left, top + 1, 1, LIVE_SPOT_H - 2);
			g.fillRect(left + LIVE_SPOT_W - 1, top + 1, 1, LIVE_SPOT_H - 2);
		}
		finally
		{
			g.dispose();
		}
	}

	public static void paint(Graphics2D g0, OrbState s, int cx, int cy, double scale, long nowMs,
		boolean reducedMotion)
	{
		paint(g0, s, cx, cy, scale, nowMs, reducedMotion, NOWHERE);
	}

	/** Opacity of the game's icon in a dimmed orb. */
	static final float ICON_DIM_ALPHA = 0.55f;

	/** No other ring nearby: an under-ring label may go anywhere. */
	public static final Predicate<Rectangle> ANYWHERE = r -> true;
	/** The caller did not say where there is room: no under-ring label (the 7-argument paint). */
	public static final Predicate<Rectangle> NOWHERE = r -> false;
	/**
	 * @param labelRoom answers whether an extra line drawn as a label under the ring (when it does not fit inside the
	 *                  disc) may take this box, in the same coordinates as cx, cy; false = the label is skipped
	 */
	public static void paint(Graphics2D g0, OrbState s, int cx, int cy, double scale, long nowMs,
							 boolean reducedMotion, Predicate<Rectangle> labelRoom)
	{
		var g = (Graphics2D) g0.create();
		try
		{
			paintInto(g, s, cx, cy, scale, nowMs, reducedMotion, labelRoom);
		}
		finally
		{
			g.dispose();
		}
	}

	/** Paint into a dedicated raster context owned by the caller. The context's drawing attributes may change. */
	public static void paintInto(Graphics2D g, OrbState s, int cx, int cy, double scale, long nowMs,
								 boolean reducedMotion, Predicate<Rectangle> labelRoom)
	{
		paintInto(g, s, cx, cy, scale, nowMs, reducedMotion, labelRoom, false);
	}

	/**
	 * @param coveredVeil hover level 3 (another interface is over the ring): the veil goes under the number, so it
	 *                    dims and crosses the orb but never the number (Fable review m2). Map controls have no number:
	 *                    their caller veils them afterwards.
	 */
	public static void paintInto(Graphics2D g, OrbState s, int cx, int cy, double scale, long nowMs,
								 boolean reducedMotion, Predicate<Rectangle> labelRoom, boolean coveredVeil)
	{
		if (s.orb.isMapControl())
		{
			if (s.orb == Orb.COMPASS)
				paintCompass(g, s, cx, cy, scale);
			return;
		}
		g.setRenderingHint(KEY_ANTIALIASING, VALUE_ANTIALIAS_OFF);
		g.setRenderingHint(KEY_STROKE_CONTROL, VALUE_STROKE_PURE);
		g.setRenderingHint(KEY_TEXT_ANTIALIASING, VALUE_TEXT_ANTIALIAS_OFF);
		g.setRenderingHint(KEY_FRACTIONALMETRICS, VALUE_FRACTIONALMETRICS_OFF);
		// nothing may leak in from the caller's graphics
		g.setStroke(PIXEL_STROKE);
		g.setComposite(AlphaComposite.SrcOver);
		g.setPaint(BLACK);
		double f = clamp(s.fraction);
		int rad = radius(scale);
		int o = outline(scale);
		boolean classic = s.classicArt != null;
		int w = ringWidth(scale, classic ? RingThickness.NORMAL : s.ringThickness);
		int trackOuter = rad - (classic ? o : rimWidth(scale, s.rim));
		int inner = classic ? ClassicOrbArt.gaugeRadius(rad) : trackOuter - w;
		double rc = trackOuter - w / 2.0; // ring centre line
		if (s.prayerGlow)
			paintHoverGlow(g, s, cx, cy, scale, 1);
		var track = s.customRing ? mix(s.ringColour, BLACK, 0.70) : null;
		var fr = classic && !s.customRing ? null : frame(rad, rad - trackOuter, trackOuter - inner, s.rim, s.shape, track);
		// Order of importance (spec R4): fill + flash and the number first and each on its own; every other step
		// (cost mark, flick line, ring timer, lanes, notch, halo, dot, rim, second line) is cosmetic and a throw
		// in one of them is logged once and cannot stop the others.
		// the fill and the number are the orb: when either fails the others still draw, but the failure is raised at
		// the end so the overlay does not count the orb as drawn and the game's own orb is handed back (R2)
		RuntimeException essential = null;
		try
		{
			force("paint.fill");
			if (classic)
			{
				g.setRenderingHint(KEY_INTERPOLATION, VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
				s.classicArt.paintGauge(g, cx, cy, rad, s);
				if (!s.solidBorder && (s.flashBright || s.armedHalo))
					g.drawImage(flatDisc(s, inner), cx - inner, cy - inner, null);
				s.classicArt.paintFrameAndIcon(g, cx, cy, rad);
			}
			else
			{
				g.drawImage(flatDisc(s, rad, inner), cx - inner, cy - inner, null);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.fill", e);
			essential = e instanceof RuntimeException ? (RuntimeException) e : new IllegalStateException(e);
		}
		try
		{
			force("paint.flick");
			paintFlickLine(g, s, cx, cy, scale);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.flick", e);
		}
		g.setStroke(PIXEL_STROKE);
		g.setPaint(BLACK);
		try
		{
			if (fr != null)
				g.drawImage(fr.frame, cx - rad, cy - rad, null);
			int pad = rimEnd(scale);
			int size = 2 * pad;
			var dyn = scratch(size);
			paintLayers(pixels(dyn), size, s, f, rad, o, w, inner, trackOuter, rc, pad, scale, nowMs, reducedMotion);
			g.drawImage(dyn, cx - pad, cy - pad, null);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.layers", e);
		}
		if (!classic && s.icon != null)
		{
			try
			{
				// the game's icon, centred in the disc, behind the number (cosmetic: a failure leaves it out)
				force("paint.icon");
				var ig = (Graphics2D) g.create();
				try
				{
					// kept inside the disc: never over the ring
					ig.translate(cx, cy);
					ig.clip(s.shape.outline(rad, inner));
					if (s.dimmed)
					{
						// dimmed like the rest of the orb (M4)
						ig.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, ICON_DIM_ALPHA));
					}
					if (s.iconTop)
					{
						// "Inside at the top": a smaller icon in the disc's upper part, the number below it
						var top = iconTopBox(inner);
						double fit = min(1.0, min((double) top.width / s.icon.getWidth(),
												  (double) top.height / s.icon.getHeight()));
						int iw = max(1, (int) round(s.icon.getWidth() * fit));
						int ih = max(1, (int) round(s.icon.getHeight() * fit));
						ig.drawImage(s.icon, top.x + (top.width - iw) / 2, top.y + (top.height - ih) / 2, iw, ih, null);
					}
					else
					{
						ig.drawImage(s.icon, -s.icon.getWidth() / 2, -s.icon.getHeight() / 2, null);
					}
				}
				finally
				{
					ig.dispose();
				}
			}
			catch (RuntimeException | LinkageError e)
			{
				report(LOG, "paint.icon", e);
			}
		}
		if (coveredVeil)
		{
			try
			{
				paintCoveredVeil(g, cx, cy, scale, s.shape);
			}
			catch (RuntimeException | LinkageError e)
			{
				report(LOG, "the hover cue", e);
			}
			g.setStroke(PIXEL_STROKE);
			g.setPaint(BLACK);
		}
		fade(g, s);
		try
		{
			force("paint.text");
			paintText(g, s, cx, cy, scale, inner, o, labelRoom);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.text", e);
			if (essential == null)
			{
				essential = e instanceof RuntimeException ? (RuntimeException) e : new IllegalStateException(e);
			}
		}
		if (essential != null)
			throw essential;
	}

	private static void paintCompass(Graphics2D g, OrbState s, int cx, int cy, double scale)
	{
		force("paint.fill");
		if (s.icon == null)
		{
			// the game's own compass lies under this picture: a rim round it, whatever our size, and the wedges over it
			int own = (s.compassDiameter + 1) / 2;
			int edge = s.customRing || s.rim != RimStyle.NONE ? 2 : 0;
			if (edge > 0 && own < pad(scale))
				g.drawImage(frame(own + 1, edge, 0, s.rim, s.shape, s.customRing ? s.ringColour : null).frame, cx - own - 1, cy - own - 1, null);
			if (s.compassWedges != null)
				paintCompassWedges(g, s, cx, cy, scale, own + 1, own - 1, edge);
			return;
		}
		int radius = radius(scale);
		int rimWidth = s.customRing ? outline(scale) : rimWidth(scale, s.rim);
		int inner = radius - rimWidth;
		g.drawImage(flatDisc(s, radius, inner), cx - inner, cy - inner, null);
		if (rimWidth > 0)
		{
			g.drawImage(frame(radius, rimWidth, 0, s.rim, s.shape, s.customRing ? s.ringColour : null).frame, cx - radius, cy - radius, null);
		}
		force("paint.icon");
		var art = (Graphics2D) g.create();
		try
		{
			art.translate(cx, cy);
			art.clip(s.shape.outline(radius, inner));
			// whole pixels on a quarter turn; at the angles between they would tear the needle into loose pixels
			art.setRenderingHint(KEY_INTERPOLATION, abs(IEEEremainder(s.iconRotation, PI / 2)) < 1e-6 ? VALUE_INTERPOLATION_NEAREST_NEIGHBOR : VALUE_INTERPOLATION_BILINEAR);
			if (s.mapBackground != null && !s.customDisc)
			{
				art.drawImage(s.mapBackground, -inner, -inner, 2 * inner, 2 * inner, null);
			}
			if (!gameArt(s))
			{
				// the square looks: a flat needle face that matches the number squares (owner pick A, 2026-12-08)
				if (s.compassLetters)
				{
					paintLettersFace(art, s, inner, scale);
				}
				else
				{
					// with all four letters from the wedges, the needle's own N gives way to them
					paintNeedleFace(art, s, inner, scale, s.compassWedges == null || !s.compassWedges.allLetters);
				}
			}
			else
			{
				if (s.shape != OrbShape.CIRCLE && !s.customDisc)
				{
					// "Game image" in the square looks: the round art on the square face's own fill
					art.setColor(NEEDLE_FACE);
					art.fillRect(-inner, -inner, 2 * inner, 2 * inner);
				}
				// The native widget uses a circular mask and rotates the texture around (25, 25) in its source.
				int sourceRadius = max(1, s.compassDiameter / 2);
				int artRadius = s.customDisc ? max(1, inner - outline(scale)) : inner;
				if (s.shape != OrbShape.CIRCLE || artRadius != inner)
					art.clip(OrbShape.CIRCLE.outline(artRadius, artRadius));
				art.rotate(s.iconRotation);
				art.scale((double) artRadius / sourceRadius, (double) artRadius / sourceRadius);
				art.drawImage(s.icon, -s.icon.getWidth() / 2, -s.icon.getHeight() / 2, null);
			}
		}
		finally
		{
			art.dispose();
		}
		if (s.compassWedges != null)
		{
			paintCompassWedges(g, s, cx, cy, scale, radius, inner, rimWidth);
		}
		fade(g, s);
	}

	/** "Opacity": everything painted so far fades as one picture. The number is painted after it, so it stays solid. */
	static void fade(Graphics2D g, OrbState s)
	{
		if (s.opacity >= 1)
			return;
		g.setComposite(AlphaComposite.DstIn.derive((float) s.opacity));
		g.setPaint(BLACK);
		g.fillRect(-4096, -4096, 8192, 8192);
		g.setComposite(AlphaComposite.SrcOver);
	}

	/** The compass shows the game's (or a resource pack's) art: always on Rings and Classic, by choice on the squares. */
	static boolean gameArt(OrbState s)
	{
		return s.shape == OrbShape.CIRCLE || s.compassGameImage;
	}

	/**
	 * Compass Quadrants' features on our compass ring: the hovered wedge's shade and the guide lines over the face,
	 * all four letters (the Letters face has its own and only takes the colours), then the true-north rim mark.
	 */
	private static void paintCompassWedges(Graphics2D g, OrbState s, int cx, int cy, double scale, int radius,
		int inner, int rimWidth)
	{
		var w = s.compassWedges;
		force("paint.wedges");
		var face = (Graphics2D) g.create();
		try
		{
			face.translate(cx, cy);
			face.clip(s.shape.outline(radius, inner));
			boolean lettersFace = !gameArt(s) && s.compassLetters;
			if (!lettersFace)
			{
				w.paintFace(face, inner); // the Letters face paints it under its own letters
			}
			if (w.allLetters && !lettersFace)
				paintWedgeLetters(face, s, w, inner, scale);
		}
		finally
		{
			face.dispose();
		}
		if (w.followFace)
			return;
		var rim = (Graphics2D) g.create();
		try
		{
			rim.translate(cx, cy);
			var band = new Area(s.shape.outline(radius, radius));
			band.subtract(new Area(s.shape.outline(radius, inner)));
			w.paintNorthMark(rim, band, radius, max(rimWidth, outline(scale)));
		}
		finally
		{
			rim.dispose();
		}
	}

	/**
	 * N, E, S and W at Compass Quadrants' radius, circling with the wedges and always upright and pixel-crisp, as on the
	 * Letters face (tilted or smoothed one-pixel strokes fade away). On the game's art they take the chosen colours; on
	 * the dark square faces the light letters stay until the colours are changed.
	 */
	private static void paintWedgeLetters(Graphics2D g, OrbState s, CompassWedges w, int inner, double scale)
	{
		boolean dark = !gameArt(s) && !w.customLetters;
		int edge = dark ? 1 : 0;
		var kit = compassKit(scale, inner);
		double ring = min(gameArt(s) ? inner * CompassWedges.LETTER_RADIUS : 39 * kit.u, inner - kit.half - edge * kit.crispEdge - max(1, kit.u));
		for (int k = 0; k < letters(inner); k++)
		{
			double a = w.wedgeRotation() + k * PI / 2;
			var letter = kit.letter(k, edge, dark ? (k == 0 ? LETTER_NORTH : LETTER) : k == 0 ? w.northLetter : w.otherLetter);
			letter.paint(g, letter.at(sin(a) * ring, -cos(a) * ring));
		}
	}

	/**
	 * Fable review O7: everything of a compass face that depends only on the game font and the face size (fonts,
	 * strokes, the needle and tick shapes at yaw 0), built once per size instead of on every repaint while the camera
	 * turns. Only the yaw-dependent parts (rotation, letter placement) are made per repaint.
	 */
	static final class CompassKit
	{
		final Font base;
		final int inner;
		final double u;
		/** The control faces' letters: the game font at a whole multiple of its size, so every pixel is whole. */
		final Font crisp;
		/** Their outline, whole pixels wide. */
		final int crispEdge;
		/** Half of the widest letter's longer side. */
		final double half;
		private final Map<Long, Letter> letters = new ConcurrentHashMap<>();
		final BasicStroke tickStroke;
		final BasicStroke needleEdge;
		final BasicStroke ringStroke;
		final BasicStroke armStroke;
		final Line2D[] ticks = new Line2D[3];
		final Path2D north;
		final Path2D south;
		CompassKit(Font base, int inner)
		{
			this.base = base;
			this.inner = inner;
			u = inner / 50.0;
			int times = max(1, (int) round(15 * u / base.getSize2D()));
			crisp = times == 1 ? base : base.deriveFont(base.getSize2D() * times);
			crispEdge = times * max(1, (int) round(base.getSize2D() / BASE_FONT_SIZE));
			half = letter(3, 1, LETTER).half;
			tickStroke = new BasicStroke((float) max(1, 3 * u), BasicStroke.CAP_ROUND,
										 BasicStroke.JOIN_ROUND);
			needleEdge = new BasicStroke((float) max(1, 1.5 * u));
			ringStroke = new BasicStroke((float) max(1, 2 * u));
			armStroke = new BasicStroke((float) max(1.5, 5 * u), BasicStroke.CAP_ROUND,
										BasicStroke.JOIN_ROUND);
			for (int k = 1; k < 4; k++)
			{
				double a = k * PI / 2;
				double sx = sin(a), cy = -cos(a);
				ticks[k - 1] = new Line2D.Double(sx * 34 * u, cy * 34 * u, sx * 41 * u, cy * 41 * u);
			}
			north = new Path2D.Double();
			north.moveTo(0, -28 * u);
			north.lineTo(11 * u, 0);
			north.lineTo(0, 4 * u);
			north.lineTo(-11 * u, 0);
			north.closePath();
			south = new Path2D.Double();
			south.moveTo(0, 30 * u);
			south.lineTo(11 * u, 0);
			south.lineTo(0, -4 * u);
			south.lineTo(-11 * u, 0);
			south.closePath();
		}

		/** N, E, S or W (0 to 3) in this colour, with ({@code edge} 1) or without its outline. */
		Letter letter(int k, int edge, Color fill)
		{
			long key = ((long) fill.getRGB() << 8) | k << 1 | edge;
			var letter = letters.get(key);
			if (letter == null)
			{
				if (letters.size() > 32)
					letters.clear(); // a colour being picked
				letter = new Letter(crisp, CompassWedges.LETTERS[k], edge * crispEdge, fill);
				letters.put(key, letter);
			}
			return letter;
		}
	}

	/** A crisp letter, painted once: it is upright and on whole pixels wherever it goes, so then it is only copied. */
	static final class Letter
	{
		private final BufferedImage image;
		private final Rectangle box;
		private final int edge;
		private final double x, y;
		final double half;
		Letter(Font font, String text, int edge, Color fill)
		{
			this.edge = edge;
			var glyph = font.createGlyphVector(FRC, text);
			var bounds = glyph.getVisualBounds();
			x = bounds.getCenterX();
			y = bounds.getCenterY();
			half = max(bounds.getWidth(), bounds.getHeight()) / 2;
			box = glyph.getOutline().getBounds();
			image = new BufferedImage(box.width + 2 * edge, box.height + 2 * edge, BufferedImage.TYPE_INT_ARGB);
			var g = image.createGraphics();
			paintCrisp(g, glyph.getOutline(edge - box.x, edge - box.y), edge, fill);
			g.dispose();
		}

		/** The letter's box when centred here, on whole pixels (half a pixel off, its thin strokes fade). */
		Rectangle at(double cx, double cy)
		{
			// a hair more, so the noise of a sine never decides an exact half
			return new Rectangle(box.x + (int) round(cx - x + 1e-9), box.y + (int) round(cy - y + 1e-9), box.width, box.height);
		}

		void paint(Graphics2D g, Rectangle at)
		{
			g.drawImage(image, at.x - edge, at.y - edge, null);
		}
	}

	private static final Map<Integer, CompassKit> COMPASS_KITS = new ConcurrentHashMap<>();

	static CompassKit compassKit(double scale, int inner)
	{
		Font base = gameFont(scale);
		var kit = COMPASS_KITS.get(inner);
		if (kit == null || kit.base != base)
		{
			if (COMPASS_KITS.size() > 32)
				COMPASS_KITS.clear();
			kit = new CompassKit(base, inner);
			COMPASS_KITS.put(inner, kit);
		}
		return kit;
	}

	private static final Color HUB = new Color(25, 25, 25);
	private static final Color LETTER_RING = new Color(90, 95, 100);
	private static final Color NEEDLE_FACE = new Color(35, 39, 44);
	private static final Color NEEDLE_NORTH = new Color(205, 30, 35);
	private static final Color NEEDLE_SOUTH = new Color(230, 225, 210);
	private static final Color NEEDLE_TICK = new Color(200, 190, 160);

	/**
	 * The square looks' compass: dark face, four tick marks, a red (north) and white needle and an "N" at the north
	 * tip, all turned by the camera's yaw like the game's compass. Graphics are already centred and clipped.
	 */
	private static void paintNeedleFace(Graphics2D g, OrbState s, int inner, double scale, boolean northLetter)
	{
		g.setRenderingHint(KEY_ANTIALIASING, VALUE_ANTIALIAS_ON);
		g.setRenderingHint(KEY_STROKE_CONTROL, VALUE_STROKE_PURE);
		if (!s.customDisc)
		{
			g.setColor(NEEDLE_FACE);
			g.fillRect(-inner, -inner, 2 * inner, 2 * inner);
		}
		var r = (Graphics2D) g.create();
		try
		{
			r.rotate(s.iconRotation);
			var kit = compassKit(scale, inner);
			double u = kit.u;
			r.setColor(NEEDLE_TICK);
			r.setStroke(kit.tickStroke);
			for (Line2D tick : kit.ticks)
			{
				if (northLetter)
					r.draw(tick);
			}
			var north = kit.north;
			var south = kit.south;
			r.setStroke(kit.needleEdge);
			r.setColor(NEEDLE_SOUTH);
			r.fill(south);
			r.setColor(BLACK);
			r.draw(south);
			r.setColor(NEEDLE_NORTH);
			r.fill(north);
			r.setColor(BLACK);
			r.draw(north);
			double hub = 4.5 * u;
			r.setColor(HUB);
			r.fill(new Ellipse2D.Double(-hub, -hub, 2 * hub, 2 * hub));
			r.setColor(NEEDLE_TICK);
			r.draw(new Ellipse2D.Double(-hub, -hub, 2 * hub, 2 * hub));
			if (!northLetter)
				return;
			// the N sits past the north tip and stays upright while it circles
			var letter = kit.letter(0, 1, WHITE);
			// in-game sizes are small: keep the whole letter inside the face (live check 2026-12-08)
			double ring = min(39 * u, inner - letter.half - kit.crispEdge - max(1, u));
			letter.paint(g, letter.at(sin(s.iconRotation) * ring, -cos(s.iconRotation) * ring));
		}
		finally
		{
			r.dispose();
		}
	}

	private static final Color LETTER = new Color(220, 215, 200);
	private static final Color LETTER_NORTH = new Color(255, 70, 70);

	/**
	 * The square looks' "Letters ring" compass: a thin ring with N E S W on it (N red and larger), a short needle and a
	 * hub, all turned by the camera's yaw; the letters stay upright.
	 */
	private static void paintLettersFace(Graphics2D g, OrbState s, int inner, double scale)
	{
		g.setRenderingHint(KEY_ANTIALIASING, VALUE_ANTIALIAS_ON);
		g.setRenderingHint(KEY_STROKE_CONTROL, VALUE_STROKE_PURE);
		if (!s.customDisc)
		{
			g.setColor(NEEDLE_FACE);
			g.fillRect(-inner, -inner, 2 * inner, 2 * inner);
		}
		if (s.compassWedges != null)
		{
			// the wedge shade and lines sit under this face's letters, as Compass Quadrants draws its letters last
			s.compassWedges.paintFace(g, inner);
		}
		var r = (Graphics2D) g.create();
		try
		{
			var kit = compassKit(scale, inner);
			double u = kit.u;
			double half = kit.half + kit.crispEdge;
			// the letters sit on the ring and must stay whole inside the face at the small in-game sizes too
			double ring = min(36 * u, inner - half - max(1, u));
			var w = s.compassWedges;
			boolean chosen = w != null && w.customLetters;
			// held-still wedges keep the letters with them (N at the top); the needle still shows true north
			double letterTurn = w == null ? s.iconRotation : w.wedgeRotation();
			var letters = new Letter[letters(inner)];
			var at = new Rectangle[letters.length];
			var clear = new Area(new Rectangle(-inner, -inner, 2 * inner, 2 * inner));
			for (int k = 0; k < letters.length; k++)
			{
				double a = letterTurn + k * PI / 2;
				letters[k] = kit.letter(k, 1, chosen ? (k == 0 ? w.northLetter : w.otherLetter) : k == 0 ? LETTER_NORTH : LETTER);
				at[k] = letters[k].at(sin(a) * ring, -cos(a) * ring);
				var b = new Rectangle(at[k]);
				b.grow(kit.crispEdge + 1, kit.crispEdge + 1);
				clear.subtract(new Area(b));
			}
			// ring and needle stop at the letters: nothing of them shows between a letter's strokes
			var under = (Graphics2D) r.create();
			try
			{
				under.setClip(clear);
				under.setColor(LETTER_RING);
				under.setStroke(kit.ringStroke);
				under.draw(new Ellipse2D.Double(-ring, -ring, 2 * ring, 2 * ring));
				under.rotate(s.iconRotation);
				under.setStroke(kit.armStroke);
				under.setColor(NEEDLE_SOUTH);
				double arm = max(0.3 * inner, min(22 * u, ring - half - 1));
				under.draw(new Line2D.Double(0, 0, 0, arm));
				under.setColor(NEEDLE_NORTH);
				under.draw(new Line2D.Double(0, 0, 0, -arm));
				double hub = 5 * u;
				under.setColor(LETTER);
				under.fill(new Ellipse2D.Double(-hub, -hub, 2 * hub, 2 * hub));
			}
			finally
			{
				under.dispose();
			}
			for (int k = 0; k < letters.length; k++)
				letters[k].paint(r, at[k]);
		}
		finally
		{
			r.dispose();
		}
	}

	/** How many letters a compass face takes: four run into each other on one this small (about 75 % and below), so N alone. */
	private static int letters(int inner)
	{
		return inner < 12 ? 1 : 4;
	}

	/** The game font's native size (RuneLite's small RuneScape font); a multiple of it draws whole pixels. */
	private static final float BASE_FONT_SIZE = 16f;

	/** A crisp letter: no smoothing, a whole-pixel black outline on all eight sides, then the fill. */
	private static void paintCrisp(Graphics2D g, Shape letter, int edge, Color fill)
	{
		var t = (Graphics2D) g.create();
		try
		{
			t.setRenderingHint(KEY_ANTIALIASING, VALUE_ANTIALIAS_OFF);
			t.setRenderingHint(KEY_TEXT_ANTIALIASING, VALUE_TEXT_ANTIALIAS_OFF);
			t.setRenderingHint(KEY_STROKE_CONTROL, VALUE_STROKE_NORMALIZE);
			t.setColor(BLACK);
			for (int dy = -edge; edge > 0 && dy <= edge; dy += edge)
			{
				for (int dx = -edge; dx <= edge; dx += edge)
				{
					if (dx != 0 || dy != 0)
					{
						t.translate(dx, dy);
						t.fill(letter);
						t.translate(-dx, -dy);
					}
				}
			}
			t.setColor(fill);
			t.fill(letter);
		}
		finally
		{
			t.dispose();
		}
	}

	private static int[] pixels(BufferedImage image)
	{
		return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
	}

	static BufferedImage scratch(int size)
	{
		var images = SCRATCH.get();
		var image = images.get(size);
		if (image == null)
		{
			image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
			images.put(size, image);
		}
		java.util.Arrays.fill(pixels(image), 0);
		return image;
	}

	/** The ring and everything around it, each layer alone: a failing layer is logged once and skipped. */
	private static void paintLayers(int[] px, int size, OrbState s, double f, int rad, int o, int w, int inner,
		int trackOuter, double rc, int pad, double scale, long nowMs, boolean reducedMotion)
	{
		var ring = s.ringColour;
		if (s.dimmed)
		{
			ring = mix(ring, BLACK, 0.45); // dim means off: the ring too (x0.55)
		}
		try
		{
			force("paint.ghost");
			paintDoseGhost(px, size, s, inner, scale);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.ghost", e);
		}
		try
		{
			force("paint.ring");
			if (s.pulse > 0)
				ring = mix(ring, WHITE, s.pulse);
			double progress = s.solidBorder ? 1 : f;
			if ((s.classicArt == null || s.classicRing || s.customRing) && progress > 0)
			{
				int bandInner = s.classicArt == null || s.customRing ? inner : max(inner, trackOuter - o);
				band(px, size, s.shape, rad, bandInner, trackOuter, ring.getRGB() | 0xFF000000,
					progress >= 0.9999 ? 1 : progress, true);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.ring", e);
		}
		// after the ring, which would cut the tick on its filled side
		try
		{
			force("paint.cost");
			paintCostMark(px, size, s, inner, scale);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.cost", e);
		}
		try
		{
			force("paint.lanes");
			paintLane(px, size, s, o, rad);
			if (s.classicArt == null && s.costNotch.isPresent())
			{
				double fraction = clamp(s.costNotch.getAsDouble());
				if (s.shape == OrbShape.CIRCLE)
				{
					paintNotch(px, size, fraction, rc, scale, w, rad);
				}
				else
				{
					squareMarker(px, size, s.shape, rad, fraction, rc - 3 * scale, min(rad, rc + 3 * scale),
								 w, NOTCH.getRGB());
				}
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.lanes", e);
		}
		try
		{
			force("paint.trainer");
			paintTrainer(px, size, s, o, rad, inner);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.trainer", e);
		}
		try
		{
			force("paint.halo");
			if (s.armedHalo)
			{
				var border = mix(s.customRing ? s.ringColour : SPEC, WHITE, 0.65);
				band(px, size, s.shape, rad, inner - max(2, o), inner, border.getRGB(), 1, false);
			}
			if (s.flickLit)
			{
				int r = (int) max(2, round(2.5 * scale));
				disc(px, size, 0, -round(rc), r, ring.getRGB() | 0xFF000000, pad);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.halo", e);
		}
		try
		{
			force("paint.rim");
			if (s.breathing != OrbState.Breathing.NONE)
			{
				band(px, size, s.shape, rad, rad + 2 * o + 2 + LANE_EXTRA, pad, rimColour(s, nowMs, reducedMotion), 1, false);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.rim", e);
		}
	}

	private static final Map<Long, BufferedImage> FLAT = new ConcurrentHashMap<>();
	private static final AtomicLong REBUILDS = new AtomicLong();
	private static final AtomicLong WIPES = new AtomicLong();
	/** How many times the disc cache was emptied because it was full (not by clearDiscCache). */
	public static long discWipes()
	{
		return WIPES.get();
	}

	/** How many discs were built since the start (the budget test counts the rebuilds it times). */
	public static long discRebuilds()
	{
		return REBUILDS.get();
	}

	/** Forgets the built discs, so the next frames pay for rebuilding them (the budget test times that). */
	public static void clearDiscCache()
	{
		FLAT.clear();
	}
	private static final int FLAT_SUB = 8;
	private static final Color COST_MARK = new Color(0xF2, 0xF2, 0xF2, 0xD9);
	/** Run's white fill flashes this colour (spec "Low warnings v2.1"). */
	static final Color FLASH_RED = new Color(0xFF1F1F);
	/** #1A1A1A at alpha 0.85: the disc above the fill level (spec "Look v2.1"). */
	private static final Color EMPTY = new Color(0x1A, 0x1A, 0x1A, round(255 * 0.85f));
	/**
	 * The fill colour as drawn (spec "Look v2.1"): the orb colour darkened 42 %, x0.55 when dimmed. One flat colour, no
	 * gradient.
	 */
	public static Color discColour(OrbState s)
	{
		if (s.armedHalo)
			return mix(s.customDisc ? s.discColour : SPEC, WHITE, 0.25);
		var c = shadeDisc(s.discColour);
		c = s.dimmed ? mix(c, BLACK, 0.45) : c;
		if (s.flashBright)
		{
			// the low-value flash: the fill 60 % toward white; the run orb flashes red instead
			return s.orb == Orb.RUN && !s.customDisc ? FLASH_RED : mix(c, WHITE, 0.60);
		}
		return s.pulse > 0 ? mix(c, WHITE, s.pulse) : c;
	}

	static Color shadeDisc(Color colour)
	{
		return mix(colour, BLACK, 0.42);
	}

	/** The dark disc above the fill level. */
	static Color emptyColour(OrbState s)
	{
		if (!s.customDisc)
			return EMPTY;
		var shaded = mix(s.discColour, BLACK, 0.90);
		return new Color(shaded.getRed(), shaded.getGreen(), shaded.getBlue(), EMPTY.getAlpha());
	}

	/** Disc level in 1/FLAT_SUB pixel steps, 0 .. 2 * inner * FLAT_SUB. */
	static int levelSteps(double level, int inner)
	{
		double l = max(0, min(1, Double.isNaN(level) ? 0 : level));
		return (int) round(l * 2 * inner * FLAT_SUB);
	}

	/**
	 * The disc: a dark flat disc with a flat solid fill from the bottom up to the level (measured over the visible
	 * disc, radius inner), an anti-aliased round edge and an anti-aliased straight top line (8x8 sub-samples). Cached
	 * per (R, inner, colour, level step).
	 */
	static BufferedImage flatDisc(OrbState s, int inner)
	{
		return flatDisc(s, inner, inner);
	}

	private static BufferedImage flatDisc(OrbState s, int base, int inner)
	{
		int rad = inner; // the disc stops at the ring's inner edge: nothing under the outline or the seams
		var col = discColour(s);
		// Warnings and armed special light the whole inner disc.
		double level = s.orb.isMapControl() && s.customDisc ? 1
			: s.solidBorder ? 0 : s.flashBright || s.armedHalo ? 1 : s.level;
		int steps = levelSteps(level, inner);
		long colours = col.getRGB() & 0xFFFFFFFFL;
		if (s.customDisc)
		{
			int effects = (s.dimmed ? 1 : 0) | (s.flashBright ? 2 : 0) | (s.armedHalo ? 4 : 0);
			colours = (1L << 61) | round(s.pulse * 30) << 27 | ((long) effects << 24) | (s.discColour.getRGB() & 0xFFFFFFL);
		}
		long key = ((long) s.shape.ordinal() << 62) | ((long) base << 48) | ((long) rad << 42)
			| ((long) steps << 32) | colours;
		if (FLAT.size() > 1024)
		{
			WIPES.incrementAndGet();
			FLAT.clear();
		}
		var cached = FLAT.get(key);
		return cached != null ? cached : FLAT.computeIfAbsent(key, k -> drawDisc(s, base, rad, col, steps));
	}

	private static BufferedImage drawDisc(OrbState s, int base, int rad, Color col, int steps)
	{
		REBUILDS.incrementAndGet();
		int size = 2 * rad;
		var img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		var px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
		int n = FLAT_SUB;
		var empty = emptyColour(s);
		// y (in sprite pixels from the top) where the fill starts
		double top = 2 * rad - steps / (double) FLAT_SUB;
		double ea = empty.getAlpha() / 255.0;
		double fa = col.getAlpha() / 255.0;
		var cover = coverage(s.shape, base, rad);
		for (int y = 0; y < size; y++)
		{
			for (int x = 0; x < size; x++)
			{
				double sumA = 0, sumR = 0, sumG = 0, sumB = 0;
				int sample = (y * size + x) * n;
				for (int sy = 0; sy < n; sy++)
				{
					int cnt = cover[sample + sy];
					if (cnt == 0)
						continue;
					boolean filled = y + (sy + 0.5) / n >= top;
					var c = filled ? col : empty;
					double a = (filled ? fa : ea) * cnt;
					sumA += a;
					sumR += a * c.getRed();
					sumG += a * c.getGreen();
					sumB += a * c.getBlue();
				}
				if (sumA > 0)
				{
					int a = (int) round(255.0 * sumA / (n * n));
					int r = (int) round(sumR / sumA);
					int g = (int) round(sumG / sumA);
					int bl = (int) round(sumB / sumA);
					px[y * size + x] = (a << 24) | (r << 16) | (g << 8) | bl;
				}
			}
		}
		return img;
	}

	private static final Map<Integer, byte[]> COVER = new ConcurrentHashMap<>();

	/** Per pixel and sub-row of a disc of radius rad: the sub-samples (of 8 per row) inside it. Level independent. */
	private static byte[] coverage(OrbShape shape, int base, int rad)
	{
		int key = (shape.ordinal() << 16) | ((shape == OrbShape.CIRCLE ? 0 : base) << 8) | rad;
		return COVER.computeIfAbsent(key, unused ->
		{
			int r = rad;
			int size = 2 * r;
			int n = FLAT_SUB;
			var out = new byte[size * size * n];
			for (int y = 0; y < size; y++)
			{
				for (int x = 0; x < size; x++)
				{
					for (int sy = 0; sy < n; sy++)
					{
						double dy = y + (sy + 0.5) / n - r;
						int c = 0;
						for (int sx = 0; sx < n; sx++)
						{
							double dx = x + (sx + 0.5) / n - r;
							if (shape.contains(dx, dy, base, r))
								c++;
						}
						out[(y * size + x) * n + sy] = (byte) c;
					}
				}
			}
			return out;
		});
	}

	/**
	 * The spec cost mark (spec "Look v2.1"): a short light tick on the disc edge, both sides, at height cost / 100 like
	 * a level mark on a glass. Whole pixels, one row (the font multiple tall), clipped to the disc.
	 */
	private static void paintCostMark(int[] px, int size, OrbState s, int inner, double scale)
	{
		if (!s.costMark.isPresent())
			return;
		double level = clamp(s.costMark.getAsDouble());
		int m = max(1, (int) floor(scale + 1e-9));
		double len = max(2, round(2 * scale));
		int rad = radius(scale);
		int c = size / 2; // the orb's centre in the scratch image
		int row = (int) floor(c + inner - level * 2 * inner);
		int argb = COST_MARK.getRGB();
		for (int dy = 0; dy < m; dy++)
		{
			int y = row + dy;
			if (y < 0 || y >= size)
				continue;
			double ddy = y + 0.5 - c;
			double side = s.shape == OrbShape.CIRCLE ? 0 : s.shape.halfWidth(ddy, rad, inner);
			for (int x = c - inner; x < c + inner; x++)
			{
				double ddx = x + 0.5 - c;
				boolean nearEdge = s.shape == OrbShape.CIRCLE ? !s.shape.contains(ddx, ddy, rad, inner - len)
															  : abs(ddx) >= side - len;
				if (nearEdge && s.shape.contains(ddx, ddy, rad, inner))
					px[y * size + x] = argb;
			}
		}
	}

	/** The regen-potion reminder rim: the same lighter cyan as the regen-potion line. */
	static final Color REGEN_CUE = mix(PRAYER, WHITE, 0.45);
	/** The top edge of the restore preview's band, and the band: the orb's own liquid, much lighter (Classic: over the game's art). */
	static final Color RESTORE_LINE = new Color(255, 255, 255, 230);
	private static final Color RESTORE_CLASSIC = new Color(255, 255, 255, 120);
	static Color restoreColour(OrbState s)
	{
		return s.classicArt == null ? mix(shadeDisc(s.discColour), WHITE, 0.5) : RESTORE_CLASSIC;
	}

	private static final int GHOST_BAND = new Color(255, 255, 255, 56).getRGB();
	private static final int GHOST_LINE = new Color(255, 255, 255, 150).getRGB();
	private static final int GHOST_BAND_DIM = new Color(255, 255, 255, (int) round(56 * 0.55)).getRGB();
	private static final int GHOST_LINE_DIM = new Color(255, 255, 255, (int) round(150 * 0.55)).getRGB();
	/**
	 * The dose ghost on the fill (spec "Prayer dose fits"; Look v2.1 makes the ring a timer, so it moved off the ring
	 * like the cost mark): a faint band over the dark part of the disc from the points up to where one dose would
	 * reach, topped by a light line one font multiple tall. Under the number; whole pixels, clipped to the disc.
	 */
	private static void paintDoseGhost(int[] px, int size, OrbState s, int inner, double scale)
	{
		// the low flash lights the whole disc on purpose (no level-like line may sit on it: review M1)
		boolean restore = !Double.isNaN(s.restoreFrom);
		if (!s.ghostLevel.isPresent() || (restore ? s.solidBorder : s.flashBright))
			return;
		double gl = clamp(s.ghostLevel.getAsDouble());
		double lv = clamp(restore ? s.restoreFrom : s.level);
		if (gl <= lv)
			return;
		int m = max(1, (int) floor(scale + 1e-9));
		int c = size / 2;
		int rad = radius(scale);
		int top = (int) floor(c + inner - gl * 2 * inner);
		int bottom = (int) floor(c + inner - lv * 2 * inner) + (restore ? 1 : 0); // first row of the fill's top pixel, or past it
		// dim means off: the ghost dims with the orb (x0.55), so it never outshines the fill's own level
		int line = restore ? RESTORE_LINE.getRGB() : s.dimmed ? GHOST_LINE_DIM : GHOST_LINE;
		int band = restore ? restoreColour(s).getRGB() : s.dimmed ? GHOST_BAND_DIM : GHOST_BAND;
		// the flick line (drawn under this layer) keeps its columns clear: the ghost never washes it out
		int fx0 = Integer.MIN_VALUE;
		int fx1 = Integer.MIN_VALUE;
		if (flickLineActive(s))
		{
			int fo = outline(scale);
			fx0 = flickX0(s, c, inner, fo) - 1;
			fx1 = fx0 + fo + 1;
		}
		for (int y = max(0, top); y < min(size, bottom); y++)
		{
			int argb = y < top + m ? line : band;
			double ddy = y + 0.5 - c;
			for (int x = c - inner; x < c + inner; x++)
			{
				double ddx = x + 0.5 - c;
				if (x >= fx0 && x <= fx1)
					continue;
				if (s.shape.contains(ddx, ddy, rad, inner))
					px[y * size + x] = argb;
			}
		}
	}

	/**
	 * The tick-flick helper line. Sweep formula credit: core RuneLite PrayerFlickOverlay (BSD 2-Clause), which draws
	 * a vertical line at x = cx - r cos(pi t) with half-height r sin(pi t); here snapped to the pixel grid: width o,
	 * clipped to the disc circle (r = R-o-w) by a pixel-centre test, opaque, over the disc, under the text.
	 */
	private static void paintFlickLine(Graphics2D g, OrbState s, int cx, int cy, double scale)
	{
		if (!flickLineActive(s))
			return;
		double t = min(s.flickLineProgress, 1.0);
		int r = discRadius(s, scale);
		int rad = radius(scale);
		int o = outline(scale);
		// x is the line's centre: the o-wide band is centred on it, so t and 1-t mirror exactly
		int x0 = flickX0(s, cx, r, o);
		int h = s.shape == OrbShape.CIRCLE ? (int) floor(r * sin(PI * t)) : (t > 0 && t < 1 ? r : 0);
		if (h <= 0)
			return;
		g.setComposite(AlphaComposite.SrcOver);
		var line = new Color(s.flickLineColour.getRGB() | 0xFF000000, true);
		// 1 px near-black edge each side (inside the disc clip) so the line reads on any disc colour
		for (int x = x0 - 1; x <= x0 + o; x++)
		{
			g.setColor(x < x0 || x >= x0 + o ? FLICK_EDGE : line);
			double dx = x + 0.5 - cx;
			// Fable review O10: one fillRect per run of pixels inside the shape (same pixels as one call per pixel)
			int run = Integer.MIN_VALUE;
			for (int y = cy - h; y <= cy + h; y++)
			{
				boolean in = y < cy + h && s.shape.contains(dx, y + 0.5 - cy, rad, r);
				if (in && run == Integer.MIN_VALUE)
				{
					run = y;
				}
				else if (!in && run != Integer.MIN_VALUE)
				{
					g.fillRect(x, run, 1, y - run);
					run = Integer.MIN_VALUE;
				}
			}
		}
	}

	/** Left column of the flick line's o-wide band for a disc centred at cx (shared by the line and the ghost). */
	private static int flickX0(OrbState s, int cx, int r, int o)
	{
		double t = min(s.flickLineProgress, 1.0);
		int x0 = (int) floor(cx - r * cos(PI * t) - o / 2.0 + 0.5);
		return max(cx - r, min(cx + r - o, x0));
	}

	/** True when the state asks for a flick line (the text then gets the 4-side outline). */
	static boolean flickLineActive(OrbState s)
	{
		return !Double.isNaN(s.flickLineProgress) && s.flickLineProgress >= 0;
	}

	private static void paintLane(int[] px, int size, OrbState s, int o, int rad)
	{
		Lane lane = s.lane;
		int r0 = rad + o + 1;
		int r1 = rad + 2 * o + 1 + LANE_EXTRA;
		if (lane == Lane.NONE)
			return;
		Color c;
		switch (lane)
		{
		case POISON_HIT:
			c = s.discColour;
			break;
		case REGEN_POTION:
			c = REGEN_CUE;
			break;
		default:
			c = s.ringColour;
			break;
		}
		double p = clamp(s.laneProgress);
		if (p > 0)
		{
			int argb = c.getRGB() | 0xFF000000;
			band(px, size, s.shape, rad, r0, r1, argb, p >= 0.9999 ? 1 : p, false);
		}
	}

	// ---- Task 10: flick trainer (idea from One Tick Flick by Million Pies, BSD 2-Clause; drawn our own way) ----

	private static final int TRAINER_ZONE = new Color(0x22, 0xE3, 0x5A, 0xD9).getRGB();
	private static final int TRAINER_HIT = new Color(0x22E35A).getRGB() | 0xFF000000;
	private static final int TRAINER_MISS = new Color(0xFF3030).getRGB() | 0xFF000000;
	private static final int TRAINER_HAND = 0xFFFFFFFF;

	/**
	 * The flick trainer on the prayer ring: the target zone as an arc in the outer lane (only while the lane is free:
	 * the lane's own line wins), a radial mark across the ring for each click this tick (green inside the zone, red
	 * outside) and a white hand from the ring's inner edge to the lane's outer edge, sweeping clockwise from 12 o'clock
	 * once per tick. Nothing is drawn inside the disc, so the fill and the number are untouched.
	 */
	private static void paintTrainer(int[] px, int size, OrbState s, int o, int rad, int inner)
	{
		double hand = s.trainerHand;
		if (Double.isNaN(hand))
			return;
		int r0 = rad + o + 1;
		int r1 = rad + 2 * o + 1 + LANE_EXTRA;
		double zs = s.trainerZoneStart;
		double ze = s.trainerZoneEnd;
		boolean zone = !Double.isNaN(zs) && !Double.isNaN(ze) && ze > zs;
		if (zone && s.lane == Lane.NONE)
		{
			if (s.shape == OrbShape.CIRCLE)
			{
				arc(px, size, r0, r1, TRAINER_ZONE, zs, ze);
			}
			else
			{
				SquareBands.paint(px, size, s.shape, rad, r0, r1, TRAINER_ZONE, zs, ze, false);
			}
		}
		for (double c : s.trainerClicks)
		{
			boolean hit = zone && c >= zs - 1e-9 && c <= ze + 1e-9;
			trainerMark(px, size, s.shape, rad, clamp(c), inner, rad - o, o, hit ? TRAINER_HIT : TRAINER_MISS);
		}
		trainerMark(px, size, s.shape, rad, clamp(hand), inner, r1, o, TRAINER_HAND);
	}

	private static void trainerMark(int[] px, int size, OrbShape shape, int rad, double fraction,
		int from, int to, int width, int argb)
	{
		if (shape == OrbShape.CIRCLE)
		{
			radial(px, size, fraction, from, to, width, argb);
		}
		else
		{
			squareMarker(px, size, shape, rad, fraction, from, to, width, argb);
		}
	}

	private static void squareMarker(int[] px, int size, OrbShape shape, int rad, double fraction,
		double from, double to, int width, int argb)
	{
		var a = new SquareBands.Perimeter(shape, rad, from).point(fraction);
		var b = new SquareBands.Perimeter(shape, rad, to).point(fraction);
		double ux = b.getX() - a.getX();
		double uy = b.getY() - a.getY();
		double half = width / 2.0;
		double limit = half * hypot(ux, uy);
		int c = size / 2;
		int x0 = max(0, (int) floor(c + min(a.getX(), b.getX()) - half - 1));
		int x1 = min(size, (int) ceil(c + max(a.getX(), b.getX()) + half + 1));
		int y0 = max(0, (int) floor(c + min(a.getY(), b.getY()) - half - 1));
		int y1 = min(size, (int) ceil(c + max(a.getY(), b.getY()) + half + 1));
		for (int y = y0; y < y1; y++)
		{
			for (int x = x0; x < x1; x++)
			{
				double dx = x + 0.5 - c;
				double dy = y + 0.5 - c;
				double across = ux * (dy - a.getY()) - uy * (dx - a.getX());
				if (abs(across) <= limit && shape.contains(dx, dy, rad, to) && !shape.contains(dx, dy, rad, from))
				{
					px[y * size + x] = argb;
				}
			}
		}
	}

	/** A radial bar at tick fraction frac (clockwise from 12 o'clock), whole pixels whose centre is in [from, to). */
	private static void radial(int[] px, int size, double frac, double from, double to, int width, int argb)
	{
		double a = 2 * PI * frac;
		double ux = sin(a);
		double uy = -cos(a);
		double c = size / 2.0;
		int lo = (int) max(0, floor(c - to) - 1);
		int hi = (int) min(size - 1, ceil(c + to) + 1);
		double half = max(1, width) / 2.0;
		for (int y = lo; y <= hi; y++)
		{
			for (int x = lo; x <= hi; x++)
			{
				double dx = x + 0.5 - c;
				double dy = y + 0.5 - c;
				double along = dx * ux + dy * uy;
				double perp = abs(-dx * uy + dy * ux);
				double dd = sqrt(dx * dx + dy * dy);
				if (along > 0 && perp <= half && dd >= from && dd < to)
					px[y * size + x] = argb;
			}
		}
	}

	/** The last zone arc built (it only changes with the settings or the size): pixel index / colour pairs. */
	private static final class ArcCache
	{
		final int size;
		final double r0;
		final double r1;
		final int argb;
		final double f0;
		final double f1;
		final int[] pairs;

		ArcCache(int size, double r0, double r1, int argb, double f0, double f1, int[] pairs)
		{
			this.size = size;
			this.r0 = r0;
			this.r1 = r1;
			this.argb = argb;
			this.f0 = f0;
			this.f1 = f1;
			this.pairs = pairs;
		}

		boolean is(int size, double r0, double r1, int argb, double f0, double f1)
		{
			return this.size == size && this.r0 == r0 && this.r1 == r1 && this.argb == argb && this.f0 == f0 && this.f1 == f1;
		}
	}

	private static volatile ArcCache arcCache;

	/** Anti-aliased arc (r0 .. r1) between two tick fractions, clockwise from 12 o'clock; built once per zone and size. */
	private static void arc(int[] px, int size, double r0, double r1, int argb, double f0, double f1)
	{
		var c = arcCache;
		if (c == null || !c.is(size, r0, r1, argb, f0, f1))
		{
			var tmp = new int[size * size];
			java.util.Arrays.fill(tmp, 0);
			buildArc(tmp, size, r0, r1, argb, f0, f1);
			int n = 0;
			for (int v : tmp)
				n += v != 0 ? 1 : 0;
			var pairs = new int[2 * n];
			int k = 0;
			for (int i = 0; i < tmp.length; i++)
			{
				if (tmp[i] != 0)
				{
					pairs[k++] = i;
					pairs[k++] = tmp[i];
				}
			}
			c = new ArcCache(size, r0, r1, argb, f0, f1, pairs);
			arcCache = c;
		}
		var p = c.pairs;
		for (int i = 0; i < p.length; i += 2)
			px[p[i]] = p[i + 1];
	}

	private static void buildArc(int[] px, int size, double r0, double r1, int argb, double f0, double f1)
	{
		double c = size / 2.0;
		int lo = (int) max(0, floor(c - r1) - 1);
		int hi = (int) min(size - 1, ceil(c + r1) + 1);
		int baseA = argb >>> 24;
		double a0 = r0 * r0;
		double a1 = r1 * r1;
		for (int y = lo; y <= hi; y++)
		{
			for (int x = lo; x <= hi; x++)
			{
				double cx = x + 0.5 - c;
				double cy = y + 0.5 - c;
				double dd = sqrt(cx * cx + cy * cy);
				if (dd < r0 - 1.0 || dd > r1 + 1.0)
					continue;
				int n = 0;
				for (int sy = 0; sy < 4; sy++)
				{
					for (int sx = 0; sx < 4; sx++)
					{
						double dx = cx + (sx - 1.5) / 4;
						double dy = cy + (sy - 1.5) / 4;
						double d2 = dx * dx + dy * dy;
						if (d2 < a0 || d2 >= a1)
							continue;
						double f = atan2(dx, -dy) / (2 * PI);
						if (f < 0)
							f += 1;
						if (f >= f0 && f <= f1)
							n++;
					}
				}
				if (n > 0)
					px[y * size + x] = (argb & 0xFFFFFF) | ((int) round(baseA * n / 16.0) << 24);
			}
		}
	}

	/** Cost notch: a radial bar w wide across the ring (whole pixels, kept inside the disc). */
	private static void paintNotch(int[] px, int size, double frac, double rc, double scale, int w, int rad)
	{
		double a = 2 * PI * frac;
		double ux = sin(a);
		double uy = -cos(a);
		double c = size / 2.0;
		double lo = rc - 3 * scale;
		double hi = rc + 3 * scale;
		for (int y = 0; y < size; y++)
		{
			for (int x = 0; x < size; x++)
			{
				double dx = x + 0.5 - c;
				double dy = y + 0.5 - c;
				double along = dx * ux + dy * uy;
				double perp = abs(-dx * uy + dy * ux);
				if (along >= lo && along < hi && perp <= w / 2.0 && dx * dx + dy * dy < (double) rad * rad)
				{
					px[y * size + x] = NOTCH.getRGB() | 0xFF000000;
				}
			}
		}
	}

	private static final Map<Font, Map<Integer, Font>> FONT_CACHE = new ConcurrentHashMap<>();
	private static final Map<Font, Character> WIDEST = new ConcurrentHashMap<>();
	private static final Font FALLBACK = new Font(Font.SANS_SERIF, Font.PLAIN, 12);

	/** Game font at whole multiple m = max(1, floor(scale)), derived once per m. */
	static Font gameFont(double scale)
	{
		Font base = FontManager.getRunescapeSmallFont();
		if (base == null)
			base = FALLBACK;
		return times(base, multiple(scale));
	}

	private static int multiple(double scale)
	{
		return max(1, (int) floor(scale + 1e-9));
	}

	private static Font times(Font base, int m)
	{
		return m == 1 ? base : FONT_CACHE.computeIfAbsent(base, b -> new ConcurrentHashMap<>()).computeIfAbsent(m, kk -> base.deriveFont(base.getSize2D() * kk));
	}

	/**
	 * The fonts for a number of this size, the best first; whole pixels all of them. Large: twice the smallest, or
	 * RuneLite's bold one, a little taller and twice as thick. Small: the multiple below, where there is one.
	 */
	private static Font[] numberFonts(OrbState s, double scale)
	{
		var own = gameFont(scale);
		int m = multiple(scale);
		var bold = FontManager.getRunescapeBoldFont();
		return s.numberSize == NumberSize.NORMAL || bold == null ? new Font[] {own}
			: s.numberSize == NumberSize.SMALL ? new Font[] {gameFont(m - 1), own}
			: new Font[] {gameFont(m + 1), times(bold, m), own};
	}

	static int multiple(Font font)
	{
		return max(1, (int) round(font.getSize2D() / BASE_FONT_SIZE));
	}

	/** The room for that orb's number: always for its widest text, so its font and place do not change with what it says. */
	private static Rectangle numberRoom(Font font, OrbState s, Orb o)
	{
		return shapedBounds(font, s.widest.getOrDefault(o, "888"));
	}

	/** The first of the fonts whose number fits inside; the last one, the normal, always does. */
	static Font numberFont(OrbState s, double scale, Predicate<Dimension> fits)
	{
		var fonts = numberFonts(s, scale);
		int i = 0;
		while (i < fonts.length - 1 && !fits.test(numberRoom(fonts[i], s, s.orb).getSize()))
			i++;
		return fonts[i];
	}

	/** What a picture needs on every side for a number beside its face, past the pad. */
	public static int besideRoom(OrbState s, double scale)
	{
		var font = numberFonts(s, scale)[0];
		return shapedBounds(font, "88888").width + 2 * multiple(font) + 1;
	}

	/** "Number place": where the number goes beside this orb's face, clear of its rim and lanes; one box per font, the best first. */
	public static Rectangle[] numberBoxes(OrbState s, Orb o, Rectangle face, double scale)
	{
		var place = s.numberPlace;
		// a bar has only its warning band out there (BarPainter), a ring its lanes too
		int margin = s.shape == OrbShape.BAR ? (int) round(2 * scale) + 2 : outerMargin(face) + 1;
		var fonts = numberFonts(s, scale);
		var boxes = new Rectangle[fonts.length];
		for (int i = 0; i < fonts.length; i++)
		{
			int m = multiple(fonts[i]);
			var size = numberRoom(fonts[i], s, o);
			int w = size.width + 2 * m;
			int h = size.height + 2 * m;
			var box = boxes[i] = new Rectangle(face.x + (face.width - w) / 2, face.y + (face.height - h) / 2, w, h);
			if (place == NumberPlace.ABOVE || place == NumberPlace.BELOW)
				box.y = place == NumberPlace.ABOVE ? face.y - margin - h : face.y + face.height + margin;
			else
				box.x = place == NumberPlace.LEFT ? face.x - margin - w : face.x + face.width + margin;
		}
		return boxes;
	}

	/** Draws the number in the box of its font {@code i}. */
	public static void paintBeside(Graphics2D g, OrbState s, Rectangle box, int i, double scale)
	{
		var font = numberFonts(s, scale)[i];
		int m = multiple(font);
		g.setFont(font);
		// at the side a short number stands close to the orb, not in the middle of the room for three digits
		var b = shapedBounds(font, s.text);
		int half = m + (b.width + 1) / 2;
		int cx = s.numberPlace == NumberPlace.LEFT ? box.x + box.width - half : s.numberPlace == NumberPlace.RIGHT ? box.x + half : box.x + box.width / 2;
		drawText(g, s.text, cx, box.y + m - b.y, m, mix(BLACK, s.textColour, s.dimmed ? 0.80 : 1), true, true);
	}

	/**
	 * This orb once its number stands beside it. With the number below, a time or count takes the number's place inside, at
	 * any width: it never pushes the number back in. Else it is where it always is; in a bar, inside where it fits.
	 */
	public static OrbState numberGone(OrbState s, Dimension bar, double scale)
	{
		var b = s.toBuilder().text("").number(null, null, s.widest);
		if (bar == null ? s.numberPlace == NumberPlace.BELOW : shapedBounds(gameFont(scale), s.secondLine).width + 2 * outline(scale) + 2 <= bar.width)
			b.text(s.secondLine).secondLine("").textColour(WHITE);
		return b.build();
	}

	/** The widest digit of the font (advance), used to measure every number by its shape. */
	private static char widestDigit(Font font)
	{
		return WIDEST.computeIfAbsent(font, f ->
		{
			char best = '0';
			double bw = -1;
			for (char ch = '0'; ch <= '9'; ch++)
			{
				double adv = f.createGlyphVector(FRC, String.valueOf(ch)).getGlyphMetrics(0).getAdvance();
				if (adv > bw)
				{
					bw = adv;
					best = ch;
				}
			}
			return best;
		});
	}

	/** Text with every digit replaced by the widest digit: the size it takes depends only on its shape. */
	private static String shape(Font font, String text)
	{
		char d = widestDigit(font);
		var sb = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++)
		{
			char ch = text.charAt(i);
			sb.append(ch >= '0' && ch <= '9' ? d : ch);
		}
		return sb.toString();
	}

	/** WCAG relative luminance 0..1. */
	static double luminance(Color c)
	{
		double[] v = {c.getRed() / 255.0, c.getGreen() / 255.0, c.getBlue() / 255.0};
		for (int i = 0; i < 3; i++)
			v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : pow((v[i] + 0.055) / 1.055, 2.4);
		return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
	}

	/**
	 * Light disc (spec "Look v2"): the drawn fill colour is lighter than {@link #LIGHT_LUMINANCE}; the number then gets
	 * the 4-side outline. Of the default fills that is the run white and the stamina yellow (and the flash bright).
	 */
	private static boolean lightDisc(OrbState s)
	{
		return luminance(behindNumber(s)) > LIGHT_LUMINANCE;
	}

	/** What the number sits on: the fill when it reaches the middle of the disc, the dark disc otherwise. */
	static Color behindNumber(OrbState s)
	{
		return (!s.solidBorder || s.shape == OrbShape.BAR) && (s.armedHalo || s.flashBright || s.level >= 0.5) ? discColour(s) : emptyColour(s);
	}

	private static final Map<Font, Map<String, Rectangle>> SHAPED = new ConcurrentHashMap<>();

	/**
	 * The pixel bounds of the text drawn with the widest digit for every digit (so a number never jumps), remembered per
	 * font and text: the glyph work is not repeated every frame. The returned rectangle is shared: do not change it.
	 */
	static Rectangle shapedBounds(Font font, String text)
	{
		Map<String, Rectangle> m = SHAPED.computeIfAbsent(font, f -> new ConcurrentHashMap<>());
		var r = m.get(text);
		if (r == null)
		{
			if (m.size() > 4000)
				m.clear();
			r = bounds(font, shape(font, text));
			m.put(text, r);
		}
		return r;
	}

	/** Glyph pixel bounds of text relative to its baseline origin. */
	private static Rectangle bounds(Font font, String text)
	{
		return font.createGlyphVector(FRC, text).getPixelBounds(FRC, 0, 0);
	}

	/**
	 * True if the box (shape bounds b at left/top) with its shadow or outline margins fits inside the fill.
	 */
	private static boolean fits(Rectangle b, int left, int top, int o, boolean outlined, OrbShape shape, int rad, double r)
	{
		int ml = outlined ? o : 0;
		int x = max(abs(left - ml), abs(left + b.width + o));
		int y = max(abs(top - ml), abs(top + b.height + o));
		return shape.contains(x, y, rad, r + 0.5);
	}

	/** True when the second text line (time left, ticks) fits the disc at this scale: the numbers behind the tooltips. */
	public static boolean showsSecondLine(OrbState s, double scale)
	{
		return twoLinesFit(s, scale, discRadius(s, scale));
	}

	/** Both text lines, centred, stay within this radius. */
	private static boolean twoLinesFit(OrbState s, double scale, int reach)
	{
		if (s.secondLine.isEmpty())
			return false;
		int o = outline(scale);
		boolean outlined = s.textOutline || flickLineActive(s) || lightDisc(s) || s.icon != null || s.classicArt != null;
		Font font = gameFont(scale);
		var b1 = shapedBounds(font, s.text);
		var b2 = shapedBounds(font, s.secondLine);
		int gap = s.text.isEmpty() ? 0 : o + 1;
		int total = b1.height + gap + b2.height;
		int top = -total / 2;
		int rad = radius(scale);
		return fits(b1, -b1.width / 2, top, o, outlined, s.shape, rad, reach)
			&& fits(b2, -b2.width / 2, top + b1.height + gap, o, outlined, s.shape, rad, reach);
	}

	/**
	 * Where an extra line that does not fit inside the disc is drawn: a label just under the ring (below its outermost
	 * band), centred, outline included. Null when there is no extra line.
	 */
	public static Rectangle labelBox(OrbState s, int cx, int cy, double scale)
	{
		if (s.secondLine.isEmpty())
			return null;
		int o = outline(scale);
		var b2 = shapedBounds(gameFont(scale), s.secondLine);
		int top = cy + rimEnd(scale) + 1;
		return new Rectangle(cx - b2.width / 2 - o - 1, top - o, b2.width + 2 * o + 2, b2.height + 2 * o);
	}

	/** Every character an extra line can hold (time, ticks, unknown, combo, counts): the tallest label's height. */
	private static final String LABEL_CHARS = "0123456789:st?x+%";

	/**
	 * Pixels an overlay keeps below its ring's pad box for an under-ring label (0 when the label fits in the pad). An
	 * overlay that may ever show a label reserves this strip all the time: its size never follows the game, so
	 * RuneLite's edge clamp never moves the ring when a label comes or goes.
	 */
	public static int labelStrip(double scale)
	{
		int o = outline(scale);
		var b = shapedBounds(gameFont(scale), LABEL_CHARS);
		return max(0, rimEnd(scale) + 1 + o + b.height - pad(scale));
	}

	private static void paintText(Graphics2D g, OrbState s, int cx, int cy, double scale, int inner, int o,
								  Predicate<Rectangle> labelRoom)
	{
		if (s.text.isEmpty() && s.secondLine.isEmpty())
			return;
		boolean dim = s.dimmed;
		var bg = behindNumber(s);
		boolean outlined = s.textOutline || flickLineActive(s) || lightDisc(s) || s.icon != null || s.classicArt != null;
		Font font = gameFont(scale);
		int m = max(1, (int) floor(scale + 1e-9)); // font multiple
		g.setFont(font);
		var b1 = shapedBounds(font, s.text);
		int gap = s.text.isEmpty() ? 0 : o + 1; // shadow row + one clear row
		int shift = textShift(s, inner);
		Rectangle b2 = null;
		boolean two = false;
		Rectangle label = null;
		if (!s.secondLine.isEmpty())
		{
			try
			{
				force("paint.second");
				b2 = shapedBounds(font, s.secondLine);
				// both lines in the disc; when they do not fit there, or an icon at the top leaves room for one, the second
				// goes under the ring; with something in the way there, both go in the orb, over its icon or a little of its ring
				boolean inside = showsSecondLine(s, scale);
				if (!inside || shift != 0)
				{
					label = labelBox(s, cx, cy, scale);
					if (!labelRoom.test(label))
						label = null;
				}
				two = label == null && (inside || twoLinesFit(s, scale, radius(scale)));
			}
			catch (RuntimeException | LinkageError e)
			{
				report(LOG, "paint.second", e);
				two = false;
			}
		}
		var c1 = mix(bg, s.textColour, dim ? 0.80 : 1.0);
		var c2 = mix(bg, WHITE, (dim ? 0.80 : 1.0) * 0.9);
		if (two)
		{
			int total = b1.height + gap + b2.height;
			int top = cy - total / 2;
			drawText(g, s.text, cx, top - b1.y, m, c1, outlined, contrast(s));
			drawText(g, s.secondLine, cx, top + b1.height + gap - b2.y, m, c2, outlined, contrast(s));
		}
		else
		{
			// a Large number may touch the ring, never its rim
			var big = numberFont(s, scale, d -> fits(new Rectangle(d), -d.width / 2, shift - d.height / 2, o, true, s.shape, radius(scale), radius(scale) - o));
			g.setFont(big);
			b1 = shapedBounds(big, s.text);
			int top = cy + shift - b1.height / 2;
			drawText(g, s.text, cx, top - b1.y, big == font ? m : multiple(big), c1, outlined || big != font, contrast(s));
			g.setFont(font);
			if (label != null)
			{
				try
				{
					force("paint.label");
					drawText(g, s.secondLine, cx, label.y + o - b2.y, m, c2, outlined, true);
				}
				catch (RuntimeException | LinkageError e)
				{
					report(LOG, "paint.label", e);
				}
			}
		}
	}

	/** "Inside at the top": where the icon goes, relative to the disc centre (inner = the disc's radius). */
	static Rectangle iconTopBox(int inner)
	{
		int side = max(4, (int) round(inner * 0.7));
		int bottom = -(int) round(inner * 0.12);
		return new Rectangle(-side / 2, bottom - side, side, side);
	}

	/** How far the number moves down when the icon is at the top. */
	private static int textShift(OrbState s, int inner)
	{
		return s.classicArt == null && s.icon != null && s.iconTop ? (int) round(inner * 0.3) : 0;
	}

	static void drawText(Graphics2D g, String text, int cx, int baseline, int m, Color colour, boolean outlined, boolean contrast)
	{
		// the outline and the shadow hug the digits: offset by the font multiple m (1 px strokes = 1 px away)
		var fm = g.getFontMetrics();
		int x = cx - round(fm.stringWidth(text) / 2f);
		g.setColor(contrast && darkText(colour) ? WHITE : SHADOW);
		if (outlined)
		{
			g.drawString(text, x + m, baseline);
			g.drawString(text, x - m, baseline);
			g.drawString(text, x, baseline + m);
			g.drawString(text, x, baseline - m);
		}
		else
		{
			g.drawString(text, x + m, baseline + m);
		}
		g.setColor(colour);
		g.drawString(text, x, baseline);
	}

	/**
	 * Second review m8: a dark number gets a white outline on a custom disc (as before) and on anything dark behind it,
	 * so a dark "low" number colour stays readable on the default disc exactly when hitpoints are low.
	 */
	static boolean contrast(OrbState s)
	{
		return s.customDisc || darkText(behindNumber(s));
	}

	private static boolean darkText(Color colour)
	{
		return 0.2126 * linearChannel(colour.getRed()) + 0.7152 * linearChannel(colour.getGreen())
			+ 0.0722 * linearChannel(colour.getBlue()) < 0.179;
	}

	private static double linearChannel(int channel)
	{
		double srgb = channel / 255.0;
		return srgb <= 0.04045 ? srgb / 12.92 : pow((srgb + 0.055) / 1.055, 2.4);
	}

	// helpers

	private static double clamp(double v)
	{
		return max(0, min(1, v));
	}

	static Color mix(Color a, Color b, double t)
	{
		return new Color(
			(int) round(a.getRed() + (b.getRed() - a.getRed()) * t),
			(int) round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
			(int) round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
	}
}
