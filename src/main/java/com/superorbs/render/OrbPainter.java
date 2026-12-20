package com.superorbs.render;

import com.superorbs.Failsafe;
import com.superorbs.model.RingThickness;
import com.superorbs.model.RimStyle;
import com.superorbs.model.Lane;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.AlphaComposite;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.runelite.client.ui.FontManager;
import com.superorbs.model.*;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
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
	static final Color OUTLINE = new Color(0x0B, 0x0B, 0x0B, Math.round(255 * 0.85f));
	static final Color SILVER_OUTLINE = new Color(0xC7, 0xCC, 0xD2);
	private static final Color SHADOW = Color.BLACK;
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
		return (int) Math.round(16 * scale);
	}

	/** Outline width o. */
	public static int outline(double scale)
	{
		return (int) Math.max(1, Math.round(scale));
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
		return Math.max(1, (int) Math.round(2 * scale) + 1 + (int) Math.round(change * scale));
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
			int[] f = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
			if (o > 0)
			{
				band(f, size, shape, rad, rad - o, rad, outline.getRGB(), 1, false);
			}
			int[] track = new int[f.length];
			band(track, size, shape, rad, rad - o - w, rad - o, trackColour.getRGB(), 1, false);
			for (int i = 0; i < f.length; i++)
			{
				int trackAlpha = track[i] >>> 24;
				if (trackAlpha == 0)
				{
					continue;
				}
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
		SquareBands.clearCache();
	}
	/**
	 * Fable review O5: one scratch image per size (orbs of different own sizes repaint in turn), at most
	 * {@link #SCRATCH_SIZES} sizes per thread, the least recently used dropped first.
	 */
	private static final int SCRATCH_SIZES = 8;
	private static final ThreadLocal<java.util.Map<Integer, BufferedImage>> SCRATCH = ThreadLocal.withInitial(() ->
		new java.util.LinkedHashMap<Integer, BufferedImage>(16, 0.75f, true)
		{
			@Override
			protected boolean removeEldestEntry(java.util.Map.Entry<Integer, BufferedImage> eldest)
			{
				return size() > SCRATCH_SIZES;
			}
		});

	private static Frame frame(int rad, int o, int w, RimStyle rim, OrbShape shape, Color customColour)
	{
		if (FRAMES.size() > 64)
		{
			FRAMES.clear();
		}
		long colourKey = customColour == null ? 0 : (1L << 24) | (customColour.getRGB() & 0xFFFFFFL);
		long key = ((long) shape.ordinal() << 56) | ((long) rim.ordinal() << 54)
			| ((long) rad << 45) | ((long) o << 35) | ((long) w << 25) | colourKey;
		Frame cached = FRAMES.get(key);
		if (cached != null)
		{
			return cached;
		}
		Color outline = w == 0 && customColour != null ? customColour : rim == RimStyle.SILVER ? SILVER_OUTLINE : OUTLINE;
		Color track = w > 0 && customColour != null ? customColour : Palette.TRACK;
		return FRAMES.computeIfAbsent(key, k -> new Frame(rad, o, w, outline, track, shape));
	}

	/** The scale for a size setting in percent; a hand-edited or foreign profile value outside 60-200 is clamped (M2). */
	public static double scaleOf(int percent)
	{
		return Math.max(60, Math.min(200, percent)) / 100.0;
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
		int half = Math.min(face.width, face.height) / 2;
		return outerReach(half) - half;
	}

	/** Overlay pad: pixels from an orb centre to the outermost band (the breathing rim). */
	public static int rimEnd(double scale)
	{
		return radius(scale) + 2 * outline(scale) + 2 + LANE_EXTRA + Math.max(1, (int) Math.round(2 * scale));
	}

	/**
	 * Pad an overlay must keep round an orb centre: the outermost band, or half of the widest text shape (five
	 * widest digits, outline included) when that is wider (small scales), plus one pixel of air.
	 */
	public static int pad(double scale)
	{
		PadAt c = padAt;
		if (c != null && c.scale == scale)
		{
			return c.pad;
		}
		Font font = gameFont(scale);
		Rectangle b = shapedBounds(font, "88888");
		int half = (b.width + 1) / 2 + outline(scale) + 1;
		int pad = Math.max(outerReach(radius(scale)), half) + 1;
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
		return end <= Math.PI ? x > 0 && before : x > 0 || before;
	}

	/** Anti-alias the circular edges with subpixel coverage. Primary gauges have a whole-pixel cut. */
	private static void band(int[] px, int size, double r0, double r1, int argb, double frac, boolean sharpCut)
	{
		double c = size / 2.0;
		double a0 = r0 * r0;
		double a1 = r1 * r1;
		double endA = 2 * Math.PI * frac;
		double sinE = Math.sin(endA);
		double cosE = Math.cos(endA);
		int lo = (int) Math.max(0, Math.floor(c - r1) - 2);
		int hi = (int) Math.min(size - 1, Math.ceil(c + r1) + 2);
		int baseA = argb >>> 24;
		for (int y = lo; y <= hi; y++)
		{
			double dy = y + 0.5 - c;
			for (int x = lo; x <= hi; x++)
			{
				double dx = x + 0.5 - c;
				double dd = Math.sqrt(dx * dx + dy * dy);
				if (dd < r0 - 1.0 || dd > r1 + 1.0
					|| sharpCut && frac < 1 && !inSweep(dx, dy, endA, sinE, cosE))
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
					{
						continue;
					}
					cov = n / 16.0;
				}
				int col = argb;
				if (cov < 1)
				{
					col = (col & 0xFFFFFF) | ((int) Math.round(baseA * cov) << 24);
				}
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
				{
					px[y * size + x] = argb;
				}
			}
		}
	}

	static int argb(Color c, double alpha)
	{
		return (((int) Math.round(255 * clamp(alpha)) & 255) << 24) | (c.getRGB() & 0xFFFFFF);
	}

	/** The game's click area of an orb is a 50 x 26 button (the real widgets) that cannot grow. */
	public static final int LIVE_SPOT_W = 50;
	public static final int LIVE_SPOT_H = 26;

	/** The hover raster extends past the orb's placement bounds. */
	private static final Map<Long, BufferedImage> HOVER_GLOWS = new ConcurrentHashMap<>();

	public static void paintHoverGlow(Graphics2D graphics, OrbState state, int cx, int cy, double scale, int level)
	{
		if (level <= 0)
		{
			return;
		}
		int radius = radius(scale);
		// a thin halo (owner 2026-12-12: the 8 px glow was too big)
		int spread = Math.max(2, (int) Math.round(4 * scale));
		Color colour = state.customDisc && !state.customRing ? state.discColour : state.ringColour;
		int rgb = colour.getRGB() & 0xFFFFFF;
		long key = ((long) state.shape.ordinal() << 40) | ((long) radius << 32) | ((long) spread << 24) | rgb;
		BufferedImage glow = HOVER_GLOWS.get(key);
		if (glow == null)
		{
			if (HOVER_GLOWS.size() >= 128)
			{
				HOVER_GLOWS.clear();
			}
			glow = HOVER_GLOWS.computeIfAbsent(key, k -> hoverGlow(state.shape, radius, spread, rgb));
		}
		Graphics2D g = (Graphics2D) graphics.create();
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
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		int[] argb = pixels(image);
		double corner = shape == OrbShape.CIRCLE ? radius : shape.corner(radius, radius);
		double straight = radius - corner;
		double sigma = spread / 1.9;
		for (int y = 0; y < size; y++)
		{
			double dy = Math.max(0, Math.abs(y + 0.5 - pad) - straight);
			for (int x = 0; x < size; x++)
			{
				double dx = Math.max(0, Math.abs(x + 0.5 - pad) - straight);
				double distance = Math.hypot(dx, dy) - corner;
				if (distance > 0 && distance <= spread)
				{
					double fade = Math.min(1, (spread - distance) / (spread / 6.0));
					int alpha = (int) Math.round(130 * fade * Math.exp(-0.5 * (distance / sigma) * (distance / sigma)));
					argb[y * size + x] = (alpha << 24) | rgb;
				}
			}
		}
		return image;
	}

	/** Hover level 3: another interface is over the ring, so it is veiled dark and crossed (its click does nothing). */
	public static void paintCoveredVeil(Graphics2D graphics, int cx, int cy, double scale, OrbShape shape)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			int rad = radius(scale);
			g.translate(cx, cy);
			g.clip(shape.outline(rad, rad));
			g.setColor(new Color(0, 0, 0, 150));
			g.fillRect(-rad, -rad, 2 * rad, 2 * rad);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(new Color(255, 255, 255, 170));
			g.setStroke(new java.awt.BasicStroke((float) Math.max(1.5, 2 * scale), java.awt.BasicStroke.CAP_ROUND,
				java.awt.BasicStroke.JOIN_ROUND));
			int d = (int) Math.round(rad * 0.45);
			g.drawLine(-d, -d, d, d);
			g.drawLine(-d, d, d, -d);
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
		{
			return;
		}
		Graphics2D g = (Graphics2D) graphics.create();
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
	public static final java.util.function.Predicate<Rectangle> ANYWHERE = r -> true;
	/** The caller did not say where there is room: no under-ring label (the 7-argument paint). */
	public static final java.util.function.Predicate<Rectangle> NOWHERE = r -> false;

	/**
	 * @param labelRoom answers whether an extra line drawn as a label under the ring (when it does not fit inside the
	 *                  disc) may take this box, in the same coordinates as cx, cy; false = the label is skipped
	 */
	public static void paint(Graphics2D g0, OrbState s, int cx, int cy, double scale, long nowMs,
		boolean reducedMotion, java.util.function.Predicate<Rectangle> labelRoom)
	{
		Graphics2D g = (Graphics2D) g0.create();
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
		boolean reducedMotion, java.util.function.Predicate<Rectangle> labelRoom)
	{
		paintInto(g, s, cx, cy, scale, nowMs, reducedMotion, labelRoom, false);
	}

	/**
	 * @param coveredVeil hover level 3 (another interface is over the ring): the veil goes under the number, so it
	 *                    dims and crosses the orb but never the number (Fable review m2). Map controls have no number:
	 *                    their caller veils them afterwards.
	 */
	public static void paintInto(Graphics2D g, OrbState s, int cx, int cy, double scale, long nowMs,
		boolean reducedMotion, java.util.function.Predicate<Rectangle> labelRoom, boolean coveredVeil)
	{
		if (s.orb.isMapControl())
		{
			paintMapControl(g, s, cx, cy, scale);
			return;
		}
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
		// nothing may leak in from the caller's graphics
		g.setStroke(PIXEL_STROKE);
		g.setComposite(AlphaComposite.SrcOver);
		g.setPaint(Color.BLACK);
		double f = clamp(s.fraction);
		int rad = radius(scale);
		int o = outline(scale);
		boolean classic = s.classicArt != null;
		int w = ringWidth(scale, classic ? RingThickness.NORMAL : s.ringThickness);
		int trackOuter = rad - (classic ? o : rimWidth(scale, s.rim));
		int inner = classic ? ClassicOrbArt.gaugeRadius(rad) : trackOuter - w;
		double rc = trackOuter - w / 2.0; // ring centre line
		Color track = s.customRing ? mix(s.ringColour, Color.BLACK, 0.70) : null;
		Frame fr = classic && !s.customRing ? null : frame(rad, rad - trackOuter, trackOuter - inner, s.rim, s.shape, track);

		// Order of importance (spec R4): fill + flash and the number first and each on its own; every other step
		// (cost mark, flick line, ring timer, lanes, notch, halo, dot, rim, second line) is cosmetic and a throw
		// in one of them is logged once and cannot stop the others.
		// the fill and the number are the orb: when either fails the others still draw, but the failure is raised at
		// the end so the overlay does not count the orb as drawn and the game's own orb is handed back (R2)
		RuntimeException essential = null;
		try
		{
			Failsafe.force("paint.fill");
			if (classic)
			{
				g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
				s.classicArt.paintGauge(g, cx, cy, rad, s);
				if (!s.solidBorder && (s.flashBright || s.armedHalo))
				{
					g.drawImage(flatDisc(s, inner), cx - inner, cy - inner, null);
				}
				s.classicArt.paintFrameAndIcon(g, cx, cy, rad);
			}
			else
			{
				g.drawImage(flatDisc(s, rad, inner), cx - inner, cy - inner, null);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.fill", e);
			essential = e instanceof RuntimeException ? (RuntimeException) e : new IllegalStateException(e);
		}
		try
		{
			Failsafe.force("paint.flick");
			paintFlickLine(g, s, cx, cy, scale);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.flick", e);
		}
		g.setStroke(PIXEL_STROKE);
		g.setPaint(Color.BLACK);
		try
		{
			if (fr != null)
			{
				g.drawImage(fr.frame, cx - rad, cy - rad, null);
			}
			int pad = rimEnd(scale);
			int size = 2 * pad;
			BufferedImage dyn = scratch(size);
			paintLayers(pixels(dyn), size, s, f, rad, o, w, inner, trackOuter, rc, pad, scale, nowMs, reducedMotion);
			g.drawImage(dyn, cx - pad, cy - pad, null);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.layers", e);
		}
		if (!classic && s.icon != null)
		{
			try
			{
				// the game's icon, centred in the disc, behind the number (cosmetic: a failure leaves it out)
				Failsafe.force("paint.icon");
				Graphics2D ig = (Graphics2D) g.create();
				try
				{
					// kept inside the disc: never over the ring
					ig.translate(cx, cy);
					ig.clip(s.shape.outline(rad, inner));
					if (s.dimmed)
					{
						// dimmed like the rest of the orb (M4)
						ig.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, ICON_DIM_ALPHA));
					}
					if (s.iconTop)
					{
						// "Inside at the top": a smaller icon in the disc's upper part, the number below it
						Rectangle top = iconTopBox(inner);
						double fit = Math.min(1.0, Math.min((double) top.width / s.icon.getWidth(),
							(double) top.height / s.icon.getHeight()));
						int iw = Math.max(1, (int) Math.round(s.icon.getWidth() * fit));
						int ih = Math.max(1, (int) Math.round(s.icon.getHeight() * fit));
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
				Failsafe.report(LOG, "paint.icon", e);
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
				Failsafe.report(LOG, "the hover cue", e);
			}
			g.setStroke(PIXEL_STROKE);
			g.setPaint(Color.BLACK);
		}
		try
		{
			Failsafe.force("paint.text");
			paintText(g, s, cx, cy + (!classic && s.icon != null && s.iconTop ? iconTopShift(inner) : 0), scale, inner, o,
				labelRoom);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.text", e);
			if (essential == null)
			{
				essential = e instanceof RuntimeException ? (RuntimeException) e : new IllegalStateException(e);
			}
		}
		if (essential != null)
		{
			throw essential;
		}
	}

	private static void paintMapControl(Graphics2D g, OrbState s, int cx, int cy, double scale)
	{
		Failsafe.force("paint.fill");
		int radius = radius(scale);
		int rimWidth = s.customRing ? outline(scale) : rimWidth(scale, s.rim);
		int inner = radius - rimWidth;
		g.drawImage(flatDisc(s, radius, inner), cx - inner, cy - inner, null);
		if (rimWidth > 0)
		{
			g.drawImage(frame(radius, rimWidth, 0, s.rim, s.shape, s.customRing ? s.ringColour : null).frame, cx - radius, cy - radius, null);
		}
		Failsafe.force("paint.icon");
		Graphics2D art = (Graphics2D) g.create();
		try
		{
			art.translate(cx, cy);
			art.clip(s.shape.outline(radius, inner));
			art.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			if (s.mapBackground != null && !s.customDisc)
			{
				art.drawImage(s.mapBackground, -inner, -inner, 2 * inner, 2 * inner, null);
			}
			if (s.orb == Orb.COMPASS && !gameArt(s))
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
			else if (s.orb == Orb.COMPASS)
			{
				if (s.shape != OrbShape.CIRCLE && !s.customDisc)
				{
					// "Game image" in the square looks: the round art on the square face's own fill
					art.setColor(NEEDLE_FACE);
					art.fillRect(-inner, -inner, 2 * inner, 2 * inner);
				}
				// The native widget uses a circular mask and rotates the texture around (25, 25) in its source.
				int sourceRadius = Math.max(1, s.compassDiameter / 2);
				int artRadius = s.customDisc ? Math.max(1, inner - outline(scale)) : inner;
				art.clip(OrbShape.CIRCLE.outline(artRadius, artRadius));
				art.rotate(s.iconRotation);
				art.scale((double) artRadius / sourceRadius, (double) artRadius / sourceRadius);
				art.drawImage(s.icon, -s.icon.getWidth() / 2, -s.icon.getHeight() / 2, null);
			}
			else if (s.orb == Orb.XP_ORB && s.xpLetters != null)
			{
				paintXpFace(art, s, inner, scale);
			}
			else
			{
				int side = Math.max(1, (int) Math.round(inner * 1.5));
				double factor = (double) side / Math.max(s.icon.getWidth(), s.icon.getHeight());
				if (factor >= 1)
				{
					// whole pixels only (owner 2026-12-12: the art looked blurred): a pack's art stays crisp
					factor = Math.floor(factor);
				}
				int width = Math.max(1, (int) Math.round(s.icon.getWidth() * factor));
				int height = Math.max(1, (int) Math.round(s.icon.getHeight() * factor));
				art.drawImage(s.icon, -width / 2, -height / 2, width, height, null);
			}
		}
		finally
		{
			art.dispose();
		}
		if (s.orb == Orb.COMPASS && s.compassWedges != null)
		{
			paintCompassWedges(g, s, cx, cy, scale, radius, inner, rimWidth);
		}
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
		CompassWedges w = s.compassWedges;
		Failsafe.force("paint.wedges");
		Graphics2D face = (Graphics2D) g.create();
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
			{
				paintWedgeLetters(face, s, w, inner, scale);
			}
		}
		finally
		{
			face.dispose();
		}
		Graphics2D rim = (Graphics2D) g.create();
		try
		{
			rim.translate(cx, cy);
			java.awt.geom.Area band = new java.awt.geom.Area(s.shape.outline(radius, radius));
			band.subtract(new java.awt.geom.Area(s.shape.outline(radius, inner)));
			w.paintNorthMark(rim, band, radius, Math.max(rimWidth, outline(scale)));
		}
		finally
		{
			rim.dispose();
		}
	}

	/**
	 * N, E, S and W at Compass Quadrants' radius, turned with the wedges and tilted with them like the game's N. On
	 * the game's art they take the chosen colours; on the dark square faces the light letters stay until the colours
	 * are changed.
	 */
	private static void paintWedgeLetters(Graphics2D g, OrbState s, CompassWedges w, int inner, double scale)
	{
		boolean dark = !gameArt(s) && !w.customLetters;
		CompassKit kit = compassKit(scale, inner);
		double rotation = w.wedgeRotation();
		// on the game's art at Compass Quadrants' radius; on the needle face where its N sat, past the needle's tip
		java.awt.geom.Rectangle2D northBox = kit.northLetter.createGlyphVector(g.getFontRenderContext(), "N").getVisualBounds();
		double ring = gameArt(s) ? inner * CompassWedges.LETTER_RADIUS
			: Math.min(39 * kit.u, inner - Math.max(northBox.getWidth(), northBox.getHeight()) / 2 - Math.max(1, kit.u));
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		for (int k = 0; k < 4; k++)
		{
			Font font = k == 0 ? kit.northLetter : kit.letter;
			java.awt.font.GlyphVector glyph = font.createGlyphVector(g.getFontRenderContext(), CompassWedges.LETTERS[k]);
			java.awt.geom.Rectangle2D box = glyph.getVisualBounds();
			double a = rotation + k * Math.PI / 2;
			java.awt.geom.AffineTransform at = new java.awt.geom.AffineTransform();
			at.translate(Math.sin(a) * ring, -Math.cos(a) * ring);
			at.rotate(rotation);
			java.awt.Shape letter = at.createTransformedShape(glyph.getOutline((float) -box.getCenterX(), (float) -box.getCenterY()));
			Graphics2D t = (Graphics2D) g.create();
			try
			{
				if (s.dimmed)
				{
					t.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, ICON_DIM_ALPHA));
				}
				if (dark)
				{
					t.setColor(Color.BLACK);
					t.setStroke(kit.letterEdge);
					t.draw(letter);
				}
				t.setColor(dark ? (k == 0 ? LETTER_NORTH : LETTER) : k == 0 ? w.northLetter : w.otherLetter);
				t.fill(letter);
			}
			finally
			{
				t.dispose();
			}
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
		final Font needleLetter;
		final Font northLetter;
		final Font letter;
		/** The control faces' letters: the game font at a whole multiple of its size, so every pixel is whole. */
		final Font crisp;
		/** Their outline, whole pixels wide. */
		final int crispEdge;
		final java.awt.BasicStroke tickStroke;
		final java.awt.BasicStroke needleEdge;
		final java.awt.BasicStroke letterEdge;
		final java.awt.BasicStroke ringStroke;
		final java.awt.BasicStroke armStroke;
		final java.awt.geom.Line2D[] ticks = new java.awt.geom.Line2D[3];
		final java.awt.geom.Path2D north;
		final java.awt.geom.Path2D south;

		CompassKit(Font base, int inner)
		{
			this.base = base;
			this.inner = inner;
			u = inner / 50.0;
			needleLetter = base.deriveFont((float) Math.max(base.getSize2D(), 17 * u));
			northLetter = base.deriveFont((float) Math.max(base.getSize2D(), 19 * u));
			letter = base.deriveFont((float) Math.max(base.getSize2D(), 15 * u));
			int times = Math.max(1, (int) Math.round(15 * u / base.getSize2D()));
			crisp = times == 1 ? base : base.deriveFont(base.getSize2D() * times);
			crispEdge = times * Math.max(1, (int) Math.round(base.getSize2D() / BASE_FONT_SIZE));
			tickStroke = new java.awt.BasicStroke((float) Math.max(1, 3 * u), java.awt.BasicStroke.CAP_ROUND,
				java.awt.BasicStroke.JOIN_ROUND);
			needleEdge = new java.awt.BasicStroke((float) Math.max(1, 1.5 * u));
			letterEdge = new java.awt.BasicStroke((float) Math.max(1.5, 2.5 * u), java.awt.BasicStroke.CAP_ROUND,
				java.awt.BasicStroke.JOIN_ROUND);
			ringStroke = new java.awt.BasicStroke((float) Math.max(1, 2 * u));
			armStroke = new java.awt.BasicStroke((float) Math.max(1.5, 5 * u), java.awt.BasicStroke.CAP_ROUND,
				java.awt.BasicStroke.JOIN_ROUND);
			for (int k = 1; k < 4; k++)
			{
				double a = k * Math.PI / 2;
				double sx = Math.sin(a), cy = -Math.cos(a);
				ticks[k - 1] = new java.awt.geom.Line2D.Double(sx * 34 * u, cy * 34 * u, sx * 41 * u, cy * 41 * u);
			}
			north = new java.awt.geom.Path2D.Double();
			north.moveTo(0, -28 * u);
			north.lineTo(11 * u, 0);
			north.lineTo(0, 4 * u);
			north.lineTo(-11 * u, 0);
			north.closePath();
			south = new java.awt.geom.Path2D.Double();
			south.moveTo(0, 30 * u);
			south.lineTo(11 * u, 0);
			south.lineTo(0, -4 * u);
			south.lineTo(-11 * u, 0);
			south.closePath();
		}
	}

	private static final Map<Integer, CompassKit> COMPASS_KITS = new ConcurrentHashMap<>();

	static CompassKit compassKit(double scale, int inner)
	{
		Font base = gameFont(scale);
		CompassKit kit = COMPASS_KITS.get(inner);
		if (kit == null || kit.base != base)
		{
			if (COMPASS_KITS.size() > 32)
			{
				COMPASS_KITS.clear();
			}
			kit = new CompassKit(base, inner);
			COMPASS_KITS.put(inner, kit);
		}
		return kit;
	}

	private static final Color HUB = new Color(25, 25, 25);
	private static final String[] COMPASS_NAMES = {"N", "E", "S", "W"};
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
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		if (!s.customDisc)
		{
			g.setColor(NEEDLE_FACE);
			g.fillRect(-inner, -inner, 2 * inner, 2 * inner);
		}
		Graphics2D r = (Graphics2D) g.create();
		try
		{
			if (s.dimmed)
			{
				r.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, ICON_DIM_ALPHA));
			}
			r.rotate(s.iconRotation);
			CompassKit kit = compassKit(scale, inner);
			double u = kit.u;
			r.setColor(NEEDLE_TICK);
			r.setStroke(kit.tickStroke);
			for (java.awt.geom.Line2D tick : kit.ticks)
			{
				r.draw(tick);
			}
			java.awt.geom.Path2D north = kit.north;
			java.awt.geom.Path2D south = kit.south;
			r.setStroke(kit.needleEdge);
			r.setColor(NEEDLE_SOUTH);
			r.fill(south);
			r.setColor(Color.BLACK);
			r.draw(south);
			r.setColor(NEEDLE_NORTH);
			r.fill(north);
			r.setColor(Color.BLACK);
			r.draw(north);
			double hub = 4.5 * u;
			r.setColor(HUB);
			r.fill(new java.awt.geom.Ellipse2D.Double(-hub, -hub, 2 * hub, 2 * hub));
			r.setColor(NEEDLE_TICK);
			r.draw(new java.awt.geom.Ellipse2D.Double(-hub, -hub, 2 * hub, 2 * hub));
			if (!northLetter)
			{
				return;
			}
			// the N sits past the north tip and stays upright while it circles
			java.awt.font.GlyphVector glyph = kit.needleLetter.createGlyphVector(r.getFontRenderContext(), "N");
			java.awt.geom.Rectangle2D box = glyph.getVisualBounds();
			// in-game sizes are small: keep the whole letter inside the face (live check 2026-12-08)
			double nx = 0, ny = -Math.min(39 * u, inner - Math.max(box.getWidth(), box.getHeight()) / 2 - Math.max(1, u));
			java.awt.geom.AffineTransform at = r.getTransform();
			at.translate(nx, ny);
			at.rotate(-s.iconRotation);
			Graphics2D t = (Graphics2D) g.create();
			try
			{
				if (s.dimmed)
				{
					t.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, ICON_DIM_ALPHA));
				}
				t.setTransform(at);
				java.awt.Shape letter = glyph.getOutline((float) -box.getCenterX(), (float) -box.getCenterY());
				t.setColor(Color.BLACK);
				t.setStroke(kit.letterEdge);
				t.draw(letter);
				t.setColor(Color.WHITE);
				t.fill(letter);
			}
			finally
			{
				t.dispose();
			}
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
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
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
		Graphics2D r = (Graphics2D) g.create();
		try
		{
			if (s.dimmed)
			{
				r.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, ICON_DIM_ALPHA));
			}
			CompassKit kit = compassKit(scale, inner);
			double u = kit.u;
			Font font = kit.crisp;
			java.awt.geom.Rectangle2D letterBox = font.createGlyphVector(r.getFontRenderContext(), "W").getVisualBounds();
			double half = Math.max(letterBox.getWidth(), letterBox.getHeight()) / 2 + kit.crispEdge;
			// the letters sit on the ring and must stay whole inside the face at the small in-game sizes too
			double ring = Math.min(36 * u, inner - half - Math.max(1, u));
			String[] names = COMPASS_NAMES;
			// held-still wedges keep the letters with them (N at the top); the needle still shows true north
			double letterTurn = s.compassWedges == null ? s.iconRotation : s.compassWedges.wedgeRotation();
			java.awt.Shape[] letters = new java.awt.Shape[4];
			java.awt.geom.Area clear = new java.awt.geom.Area(new Rectangle(-2 * inner, -2 * inner, 4 * inner, 4 * inner));
			for (int k = 0; k < 4; k++)
			{
				double a = letterTurn + k * Math.PI / 2;
				letters[k] = crispGlyph(r, font, names[k], Math.sin(a) * ring, -Math.cos(a) * ring);
				Rectangle b = letters[k].getBounds();
				int e = kit.crispEdge + 1;
				clear.subtract(new java.awt.geom.Area(new Rectangle(b.x - e, b.y - e, b.width + 2 * e, b.height + 2 * e)));
			}
			// ring and needle stop at the letters: nothing of them shows between a letter's strokes
			Graphics2D under = (Graphics2D) r.create();
			try
			{
				under.clip(clear);
				under.setColor(LETTER_RING);
				under.setStroke(kit.ringStroke);
				under.draw(new java.awt.geom.Ellipse2D.Double(-ring, -ring, 2 * ring, 2 * ring));
				under.rotate(s.iconRotation);
				under.setStroke(kit.armStroke);
				under.setColor(NEEDLE_SOUTH);
				double arm = Math.max(0.3 * inner, Math.min(22 * u, ring - half - 1));
				under.draw(new java.awt.geom.Line2D.Double(0, 0, 0, arm));
				under.setColor(NEEDLE_NORTH);
				under.draw(new java.awt.geom.Line2D.Double(0, 0, 0, -arm));
				double hub = 5 * u;
				under.setColor(LETTER);
				under.fill(new java.awt.geom.Ellipse2D.Double(-hub, -hub, 2 * hub, 2 * hub));
			}
			finally
			{
				under.dispose();
			}
			CompassWedges w = s.compassWedges;
			boolean chosen = w != null && w.customLetters;
			for (int k = 0; k < 4; k++)
			{
				paintCrisp(r, letters[k], kit.crispEdge, chosen ? (k == 0 ? w.northLetter : w.otherLetter)
					: k == 0 ? LETTER_NORTH : LETTER);
			}
		}
		finally
		{
			r.dispose();
		}
	}

	/** The game font's native size (RuneLite's small RuneScape font); a multiple of it draws whole pixels. */
	private static final float BASE_FONT_SIZE = 16f;

	/** The colour of the control faces' letters (the compass's E S W, the XP control's "XP") until one is chosen. */
	public static final Color CONTROL_LETTER = LETTER;

	/**
	 * The text's outline centred on (cx, cy) in this graphics' space, its origin on a whole device pixel (owner
	 * 2026-12-12: only the E, which happened to sit on whole pixels, looked crisp).
	 */
	static java.awt.Shape crispGlyph(Graphics2D g, Font font, String text, double cx, double cy)
	{
		java.awt.font.GlyphVector glyph = font.createGlyphVector(g.getFontRenderContext(), text);
		java.awt.geom.Rectangle2D box = glyph.getVisualBounds();
		java.awt.geom.AffineTransform t = g.getTransform();
		double tx = t.getTranslateX(), ty = t.getTranslateY();
		float ox = (float) (Math.round(tx + cx - box.getCenterX()) - tx);
		float oy = (float) (Math.round(ty + cy - box.getCenterY()) - ty);
		return glyph.getOutline(ox, oy);
	}

	/** A crisp letter: no smoothing, a whole-pixel black outline on all eight sides, then the fill. */
	static void paintCrisp(Graphics2D g, java.awt.Shape letter, int edge, Color fill)
	{
		Graphics2D t = (Graphics2D) g.create();
		try
		{
			t.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
			t.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
			t.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_NORMALIZE);
			t.setColor(Color.BLACK);
			for (int dy = -edge; dy <= edge; dy += edge)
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

	/**
	 * The XP control's own face (owner 2026-12-12: the game's round button scaled into the tile looked "jank"): the
	 * compass face's fill with "XP" in the compass letters' font, dimmed while XP drops are off. Graphics are centred and
	 * clipped to the shape.
	 */
	private static void paintXpFace(Graphics2D g, OrbState s, int inner, double scale)
	{
		if (!s.customDisc)
		{
			g.setColor(NEEDLE_FACE);
			g.fillRect(-inner, -inner, 2 * inner, 2 * inner);
		}
		CompassKit kit = compassKit(scale, inner);
		Graphics2D t = (Graphics2D) g.create();
		try
		{
			if (s.dimmed || !s.xpOn)
			{
				t.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, ICON_DIM_ALPHA));
			}
			paintCrisp(t, crispGlyph(t, kit.crisp, "XP", 0, 0), kit.crispEdge, s.xpLetters);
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
		java.util.Map<Integer, BufferedImage> images = SCRATCH.get();
		BufferedImage image = images.get(size);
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
		Color ring = s.ringColour;
		if (s.dimmed)
		{
			ring = mix(ring, Color.BLACK, 0.45); // dim means off: the ring too (x0.55)
		}
		try
		{
			Failsafe.force("paint.cost");
			paintCostMark(px, size, s, inner, scale);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.cost", e);
		}
		try
		{
			Failsafe.force("paint.ghost");
			paintDoseGhost(px, size, s, inner, scale);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.ghost", e);
		}
		try
		{
			Failsafe.force("paint.ring");
			double progress = s.solidBorder ? 1 : f;
			if ((s.classicArt == null || s.classicRing || s.customRing) && progress > 0)
			{
				int bandInner = s.classicArt == null || s.customRing ? inner : Math.max(inner, trackOuter - o);
				band(px, size, s.shape, rad, bandInner, trackOuter, ring.getRGB() | 0xFF000000,
					progress >= 0.9999 ? 1 : progress, true);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.ring", e);
		}
		try
		{
			Failsafe.force("paint.lanes");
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
					squareMarker(px, size, s.shape, rad, fraction, rc - 3 * scale, Math.min(rad, rc + 3 * scale),
						w, NOTCH.getRGB());
				}
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.lanes", e);
		}
		try
		{
			Failsafe.force("paint.trainer");
			paintTrainer(px, size, s, o, rad, inner);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.trainer", e);
		}
		try
		{
			Failsafe.force("paint.halo");
			if (s.armedHalo)
			{
				Color border = mix(s.customRing ? s.ringColour : Palette.SPEC, Color.WHITE, 0.65);
				band(px, size, s.shape, rad, inner - Math.max(2, o), inner, border.getRGB(), 1, false);
			}
			if (s.flickLit)
			{
				int r = (int) Math.max(2, Math.round(2.5 * scale));
				disc(px, size, 0, -Math.round(rc), r, ring.getRGB() | 0xFF000000, pad);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.halo", e);
		}
		try
		{
			Failsafe.force("paint.rim");
			if (s.breathing != OrbState.Breathing.NONE)
			{
				double a = reducedMotion ? 0.40 : 0.375 - 0.175 * Math.cos(2 * Math.PI * nowMs / 1800.0);
				Color base = s.breathing == OrbState.Breathing.RED ? Palette.HP_LOW : Palette.HP_MID;
				if (s.breathing == OrbState.Breathing.SOFT)
				{
					// the regen-potion reminder: the regen line's lighter cyan, fainter than the warnings
					base = REGEN_CUE;
					a *= 0.7;
				}
				band(px, size, s.shape, rad, rad + 2 * o + 2 + LANE_EXTRA, pad, argb(base, a), 1, false);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.rim", e);
		}
	}

	private static final Map<Long, BufferedImage> FLAT = new ConcurrentHashMap<>();
	private static final java.util.concurrent.atomic.AtomicLong REBUILDS = new java.util.concurrent.atomic.AtomicLong();

	private static final java.util.concurrent.atomic.AtomicLong WIPES = new java.util.concurrent.atomic.AtomicLong();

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
	private static final Color EMPTY = new Color(0x1A, 0x1A, 0x1A, Math.round(255 * 0.85f));

	/**
	 * The fill colour as drawn (spec "Look v2.1"): the orb colour darkened 42 %, x0.55 when dimmed. One flat colour, no
	 * gradient.
	 */
	public static Color discColour(OrbState s)
	{
		if (s.armedHalo)
		{
			return mix(s.customDisc ? s.discColour : Palette.SPEC, Color.WHITE, 0.25);
		}
		Color c = shadeDisc(s.discColour);
		c = s.dimmed ? mix(c, Color.BLACK, 0.45) : c;
		if (s.flashBright)
		{
			// the low-value flash: the fill 60 % toward white; the run orb flashes red instead
			return s.orb == Orb.RUN && !s.customDisc ? FLASH_RED : mix(c, Color.WHITE, 0.60);
		}
		return c;
	}

	static Color shadeDisc(Color colour)
	{
		return mix(colour, Color.BLACK, 0.42);
	}

	/** The dark disc above the fill level. */
	public static Color emptyColour()
	{
		return EMPTY;
	}

	static Color emptyColour(OrbState s)
	{
		if (!s.customDisc)
		{
			return EMPTY;
		}
		Color shaded = mix(s.discColour, Color.BLACK, 0.90);
		return new Color(shaded.getRed(), shaded.getGreen(), shaded.getBlue(), EMPTY.getAlpha());
	}

	/** Disc level in 1/FLAT_SUB pixel steps, 0 .. 2 * inner * FLAT_SUB. */
	static int levelSteps(double level, int inner)
	{
		double l = Math.max(0, Math.min(1, Double.isNaN(level) ? 0 : level));
		return (int) Math.round(l * 2 * inner * FLAT_SUB);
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
		Color col = discColour(s);
		// Warnings and armed special light the whole inner disc.
		double level = s.orb.isMapControl() && s.customDisc ? 1
			: s.solidBorder ? 0 : s.flashBright || s.armedHalo ? 1 : s.level;
		int steps = levelSteps(level, inner);
		long colours = col.getRGB() & 0xFFFFFFFFL;
		if (s.customDisc)
		{
			int effects = (s.dimmed ? 1 : 0) | (s.flashBright ? 2 : 0) | (s.armedHalo ? 4 : 0);
			colours = (1L << 61) | ((long) effects << 24) | (s.discColour.getRGB() & 0xFFFFFFL);
		}
		long key = ((long) s.shape.ordinal() << 62) | ((long) base << 48) | ((long) rad << 42)
			| ((long) steps << 32) | colours;
		if (FLAT.size() > 1024)
		{
			WIPES.incrementAndGet();
			FLAT.clear();
		}
		BufferedImage cached = FLAT.get(key);
		return cached != null ? cached : FLAT.computeIfAbsent(key, k ->
		{
			REBUILDS.incrementAndGet();
			int size = 2 * rad;
			BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
			int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
			int n = FLAT_SUB;
			Color empty = emptyColour(s);
			// y (in sprite pixels from the top) where the fill starts
			double top = 2 * inner - steps / (double) FLAT_SUB;
			double ea = empty.getAlpha() / 255.0;
			double fa = col.getAlpha() / 255.0;
			byte[] cover = coverage(s.shape, base, rad);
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
						{
							continue;
						}
						boolean filled = y + (sy + 0.5) / n >= top;
						Color c = filled ? col : empty;
						double a = (filled ? fa : ea) * cnt;
						sumA += a;
						sumR += a * c.getRed();
						sumG += a * c.getGreen();
						sumB += a * c.getBlue();
					}
					if (sumA > 0)
					{
						int a = (int) Math.round(255.0 * sumA / (n * n));
						int r = (int) Math.round(sumR / sumA);
						int g = (int) Math.round(sumG / sumA);
						int bl = (int) Math.round(sumB / sumA);
						px[y * size + x] = (a << 24) | (r << 16) | (g << 8) | bl;
					}
				}
			}
			return img;
		});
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
			byte[] out = new byte[size * size * n];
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
							{
								c++;
							}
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
		{
			return;
		}
		double level = clamp(s.costMark.getAsDouble());
		int m = Math.max(1, (int) Math.floor(scale + 1e-9));
		double len = Math.max(2, Math.round(2 * scale));
		int rad = radius(scale);
		int c = size / 2; // the orb's centre in the scratch image
		int row = (int) Math.floor(c + inner - level * 2 * inner);
		int argb = COST_MARK.getRGB();
		for (int dy = 0; dy < m; dy++)
		{
			int y = row + dy;
			if (y < 0 || y >= size)
			{
				continue;
			}
			double ddy = y + 0.5 - c;
			double side = s.shape == OrbShape.CIRCLE ? 0 : s.shape.halfWidth(ddy, rad, inner);
			for (int x = c - inner; x < c + inner; x++)
			{
				double ddx = x + 0.5 - c;
				boolean nearEdge = s.shape == OrbShape.CIRCLE ? !s.shape.contains(ddx, ddy, rad, inner - len)
					: Math.abs(ddx) >= side - len;
				if (nearEdge && s.shape.contains(ddx, ddy, rad, inner))
				{
					px[y * size + x] = argb;
				}
			}
		}
	}

	/** The regen-potion reminder rim: the same lighter cyan as the regen-potion line. */
	static final Color REGEN_CUE = mix(Palette.PRAYER, Color.WHITE, 0.45);
	private static final int GHOST_BAND = new Color(255, 255, 255, 56).getRGB();
	private static final int GHOST_LINE = new Color(255, 255, 255, 150).getRGB();
	private static final int GHOST_BAND_DIM = new Color(255, 255, 255, (int) Math.round(56 * 0.55)).getRGB();
	private static final int GHOST_LINE_DIM = new Color(255, 255, 255, (int) Math.round(150 * 0.55)).getRGB();

	/**
	 * The dose ghost on the fill (spec "Prayer dose fits"; Look v2.1 makes the ring a timer, so it moved off the ring
	 * like the cost mark): a faint band over the dark part of the disc from the points up to where one dose would
	 * reach, topped by a light line one font multiple tall. Under the number; whole pixels, clipped to the disc.
	 */
	private static void paintDoseGhost(int[] px, int size, OrbState s, int inner, double scale)
	{
		// the low flash lights the whole disc on purpose (no level-like line may sit on it: review M1)
		if (!s.ghostLevel.isPresent() || s.flashBright)
		{
			return;
		}
		double gl = clamp(s.ghostLevel.getAsDouble());
		double lv = clamp(s.level);
		if (gl <= lv)
		{
			return;
		}
		int m = Math.max(1, (int) Math.floor(scale + 1e-9));
		int c = size / 2;
		int rad = radius(scale);
		int top = (int) Math.floor(c + inner - gl * 2 * inner);
		int bottom = (int) Math.floor(c + inner - lv * 2 * inner); // first row of the fill's top pixel
		// dim means off: the ghost dims with the orb (x0.55), so it never outshines the fill's own level
		int line = s.dimmed ? GHOST_LINE_DIM : GHOST_LINE;
		int band = s.dimmed ? GHOST_BAND_DIM : GHOST_BAND;
		// the flick line (drawn under this layer) keeps its columns clear: the ghost never washes it out
		int fx0 = Integer.MIN_VALUE;
		int fx1 = Integer.MIN_VALUE;
		if (flickLineActive(s))
		{
			int fo = outline(scale);
			fx0 = flickX0(s, c, inner, fo) - 1;
			fx1 = fx0 + fo + 1;
		}
		for (int y = Math.max(0, top); y < Math.min(size, bottom); y++)
		{
			int argb = y < top + m ? line : band;
			double ddy = y + 0.5 - c;
			for (int x = c - inner; x < c + inner; x++)
			{
				double ddx = x + 0.5 - c;
				if (x >= fx0 && x <= fx1)
				{
					continue;
				}
				if (s.shape.contains(ddx, ddy, rad, inner))
				{
					px[y * size + x] = argb;
				}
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
		{
			return;
		}
		double t = Math.min(s.flickLineProgress, 1.0);
		int r = discRadius(s, scale);
		int rad = radius(scale);
		int o = outline(scale);
		// x is the line's centre: the o-wide band is centred on it, so t and 1-t mirror exactly
		int x0 = flickX0(s, cx, r, o);
		int h = s.shape == OrbShape.CIRCLE ? (int) Math.floor(r * Math.sin(Math.PI * t)) : (t > 0 && t < 1 ? r : 0);
		if (h <= 0)
		{
			return;
		}
		g.setComposite(AlphaComposite.SrcOver);
		Color line = new Color(s.flickLineColour.getRGB() | 0xFF000000, true);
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
		double t = Math.min(s.flickLineProgress, 1.0);
		int x0 = (int) Math.floor(cx - r * Math.cos(Math.PI * t) - o / 2.0 + 0.5);
		return Math.max(cx - r, Math.min(cx + r - o, x0));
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
		{
			return;
		}
		Color c;
		switch (lane)
		{
			case POISON_HIT:
				c = s.discColour;
				break;
			case REGEN_POTION:
				c = mix(Palette.PRAYER, Color.WHITE, 0.45);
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
		{
			return;
		}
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
		java.awt.geom.Point2D a = new SquareBands.Perimeter(shape, rad, from).point(fraction);
		java.awt.geom.Point2D b = new SquareBands.Perimeter(shape, rad, to).point(fraction);
		double ux = b.getX() - a.getX();
		double uy = b.getY() - a.getY();
		double half = width / 2.0;
		double limit = half * Math.hypot(ux, uy);
		int c = size / 2;
		int x0 = Math.max(0, (int) Math.floor(c + Math.min(a.getX(), b.getX()) - half - 1));
		int x1 = Math.min(size, (int) Math.ceil(c + Math.max(a.getX(), b.getX()) + half + 1));
		int y0 = Math.max(0, (int) Math.floor(c + Math.min(a.getY(), b.getY()) - half - 1));
		int y1 = Math.min(size, (int) Math.ceil(c + Math.max(a.getY(), b.getY()) + half + 1));
		for (int y = y0; y < y1; y++)
		{
			for (int x = x0; x < x1; x++)
			{
				double dx = x + 0.5 - c;
				double dy = y + 0.5 - c;
				double across = ux * (dy - a.getY()) - uy * (dx - a.getX());
				if (Math.abs(across) <= limit && shape.contains(dx, dy, rad, to) && !shape.contains(dx, dy, rad, from))
				{
					px[y * size + x] = argb;
				}
			}
		}
	}

	/** A radial bar at tick fraction frac (clockwise from 12 o'clock), whole pixels whose centre is in [from, to). */
	private static void radial(int[] px, int size, double frac, double from, double to, int width, int argb)
	{
		double a = 2 * Math.PI * frac;
		double ux = Math.sin(a);
		double uy = -Math.cos(a);
		double c = size / 2.0;
		int lo = (int) Math.max(0, Math.floor(c - to) - 1);
		int hi = (int) Math.min(size - 1, Math.ceil(c + to) + 1);
		double half = Math.max(1, width) / 2.0;
		for (int y = lo; y <= hi; y++)
		{
			for (int x = lo; x <= hi; x++)
			{
				double dx = x + 0.5 - c;
				double dy = y + 0.5 - c;
				double along = dx * ux + dy * uy;
				double perp = Math.abs(-dx * uy + dy * ux);
				double dd = Math.sqrt(dx * dx + dy * dy);
				if (along > 0 && perp <= half && dd >= from && dd < to)
				{
					px[y * size + x] = argb;
				}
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
		ArcCache c = arcCache;
		if (c == null || !c.is(size, r0, r1, argb, f0, f1))
		{
			int[] tmp = new int[size * size];
			java.util.Arrays.fill(tmp, 0);
			buildArc(tmp, size, r0, r1, argb, f0, f1);
			int n = 0;
			for (int v : tmp)
			{
				n += v != 0 ? 1 : 0;
			}
			int[] pairs = new int[2 * n];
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
		int[] p = c.pairs;
		for (int i = 0; i < p.length; i += 2)
		{
			px[p[i]] = p[i + 1];
		}
	}

	private static void buildArc(int[] px, int size, double r0, double r1, int argb, double f0, double f1)
	{
		double c = size / 2.0;
		int lo = (int) Math.max(0, Math.floor(c - r1) - 1);
		int hi = (int) Math.min(size - 1, Math.ceil(c + r1) + 1);
		int baseA = argb >>> 24;
		double a0 = r0 * r0;
		double a1 = r1 * r1;
		for (int y = lo; y <= hi; y++)
		{
			for (int x = lo; x <= hi; x++)
			{
				double cx = x + 0.5 - c;
				double cy = y + 0.5 - c;
				double dd = Math.sqrt(cx * cx + cy * cy);
				if (dd < r0 - 1.0 || dd > r1 + 1.0)
				{
					continue;
				}
				int n = 0;
				for (int sy = 0; sy < 4; sy++)
				{
					for (int sx = 0; sx < 4; sx++)
					{
						double dx = cx + (sx - 1.5) / 4;
						double dy = cy + (sy - 1.5) / 4;
						double d2 = dx * dx + dy * dy;
						if (d2 < a0 || d2 >= a1)
						{
							continue;
						}
						double f = Math.atan2(dx, -dy) / (2 * Math.PI);
						if (f < 0)
						{
							f += 1;
						}
						if (f >= f0 && f <= f1)
						{
							n++;
						}
					}
				}
				if (n > 0)
				{
					px[y * size + x] = (argb & 0xFFFFFF) | ((int) Math.round(baseA * n / 16.0) << 24);
				}
			}
		}
	}

	/** Cost notch: a radial bar w wide across the ring (whole pixels, kept inside the disc). */
	private static void paintNotch(int[] px, int size, double frac, double rc, double scale, int w, int rad)
	{
		double a = 2 * Math.PI * frac;
		double ux = Math.sin(a);
		double uy = -Math.cos(a);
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
				double perp = Math.abs(-dx * uy + dy * ux);
				if (along >= lo && along < hi && perp <= w / 2.0 && dx * dx + dy * dy < (double) rad * rad)
				{
					px[y * size + x] = NOTCH.getRGB() | 0xFF000000;
				}
			}
		}
	}

	private static final Map<Integer, Font> FONT_CACHE = new ConcurrentHashMap<>();
	private static final Map<Font, Character> WIDEST = new ConcurrentHashMap<>();
	private static volatile Font cachedBase;
	private static final Font FALLBACK = new Font(Font.SANS_SERIF, Font.PLAIN, 12);

	/** Game font at whole multiple m = max(1, floor(scale)), derived once per m. */
	static Font gameFont(double scale)
	{
		Font base = FontManager.getRunescapeSmallFont();
		if (base == null)
		{
			base = FALLBACK;
		}
		int m = Math.max(1, (int) Math.floor(scale + 1e-9));
		if (m == 1)
		{
			return base;
		}
		if (cachedBase != base)
		{
			FONT_CACHE.clear();
			cachedBase = base;
		}
		final Font b = base;
		return FONT_CACHE.computeIfAbsent(m, kk -> b.deriveFont(b.getSize2D() * kk));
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
		StringBuilder sb = new StringBuilder(text.length());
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
		{
			v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
		}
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
		return !s.solidBorder && (s.armedHalo || s.flashBright || s.level >= 0.5) ? discColour(s) : emptyColour(s);
	}

	private static final Map<Font, Map<String, Rectangle>> SHAPED = new ConcurrentHashMap<>();

	/**
	 * The pixel bounds of the text drawn with the widest digit for every digit (so a number never jumps), remembered per
	 * font and text: the glyph work is not repeated every frame. The returned rectangle is shared: do not change it.
	 */
	static Rectangle shapedBounds(Font font, String text)
	{
		Map<String, Rectangle> m = SHAPED.computeIfAbsent(font, f -> new ConcurrentHashMap<>());
		Rectangle r = m.get(text);
		if (r == null)
		{
			if (m.size() > 4000)
			{
				m.clear();
			}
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
		int x = Math.max(Math.abs(left - ml), Math.abs(left + b.width + o));
		int y = Math.max(Math.abs(top - ml), Math.abs(top + b.height + o));
		return shape.contains(x, y, rad, r + 0.5);
	}

	/** True when the second text line (time left, ticks) fits the disc at this scale: the numbers behind the tooltips. */
	public static boolean showsSecondLine(OrbState s, double scale)
	{
		if (s.secondLine.isEmpty())
		{
			return false;
		}
		int o = outline(scale);
		int inner = discRadius(s, scale);
		boolean outlined = s.textOutline || flickLineActive(s) || lightDisc(s) || s.icon != null || s.classicArt != null;
		Font font = gameFont(scale);
		Rectangle b1 = shapedBounds(font, s.text);
		Rectangle b2 = shapedBounds(font, s.secondLine);
		int gap = o + 1;
		int total = b1.height + gap + b2.height;
		int top = -total / 2;
		int rad = radius(scale);
		return fits(b1, -b1.width / 2, top, o, outlined, s.shape, rad, inner)
			&& fits(b2, -b2.width / 2, top + b1.height + gap, o, outlined, s.shape, rad, inner);
	}

	/**
	 * Where an extra line that does not fit inside the disc is drawn: a label just under the ring (below its outermost
	 * band), centred, outline included. Null when there is no extra line.
	 */
	public static Rectangle labelBox(OrbState s, int cx, int cy, double scale)
	{
		if (s.secondLine.isEmpty())
		{
			return null;
		}
		int o = outline(scale);
		Rectangle b2 = shapedBounds(gameFont(scale), s.secondLine);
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
		Rectangle b = shapedBounds(gameFont(scale), LABEL_CHARS);
		return Math.max(0, rimEnd(scale) + 1 + o + b.height - pad(scale));
	}

	/**
	 * The box of the under-ring label as it is drawn for this state (the extra line does not fit the disc and the label
	 * has room), or null: an overlay's reported size includes it, so nothing is drawn outside its box.
	 */
	public static Rectangle labelDrawn(OrbState s, int cx, int cy, double scale,
		java.util.function.Predicate<Rectangle> labelRoom)
	{
		if (s.secondLine.isEmpty() || showsSecondLine(s, scale))
		{
			return null;
		}
		Rectangle box = labelBox(s, cx, cy, scale);
		return box != null && labelRoom.test(box) ? box : null;
	}

	/** True when the box lies clear of every ring here (each ring's square; its outermost band counts). */
	public static boolean clearOfRings(Rectangle box, Iterable<Rectangle> rings)
	{
		return clearOfRings(box, rings, OrbShape.CIRCLE);
	}

	public static boolean clearOfRings(Rectangle box, Iterable<Rectangle> rings, OrbShape shape)
	{
		for (Rectangle r : rings)
		{
			if (shape.intersects(r, box, outerReach(r.width / 2)))
			{
				return false;
			}
		}
		return true;
	}

	private static void paintText(Graphics2D g, OrbState s, int cx, int cy, double scale, int inner, int o,
		java.util.function.Predicate<Rectangle> labelRoom)
	{
		if (s.text.isEmpty())
		{
			return;
		}
		boolean dim = s.dimmed;
		Color bg = behindNumber(s);
		boolean outlined = s.textOutline || flickLineActive(s) || lightDisc(s) || s.icon != null || s.classicArt != null;
		Font font = gameFont(scale);
		int m = Math.max(1, (int) Math.floor(scale + 1e-9)); // font multiple
		g.setFont(font);
		Rectangle b1 = shapedBounds(font, s.text);
		int gap = o + 1; // shadow row + one clear row
		Rectangle b2 = null;
		boolean two = !s.secondLine.isEmpty();
		if (two)
		{
			try
			{
				Failsafe.force("paint.second");
				b2 = shapedBounds(font, s.secondLine);
				int total = b1.height + gap + b2.height;
				int top = -total / 2;
				int rad = radius(scale);
				two = fits(b1, -b1.width / 2, top, o, outlined, s.shape, rad, inner)
					&& fits(b2, -b2.width / 2, top + b1.height + gap, o, outlined, s.shape, rad, inner);
			}
			catch (RuntimeException | LinkageError e)
			{
				Failsafe.report(LOG, "paint.second", e);
				two = false;
			}
		}
		Color c1 = mix(bg, s.textColour, dim ? 0.80 : 1.0);
		Color c2 = mix(bg, Color.WHITE, (dim ? 0.80 : 1.0) * 0.9);
		if (two)
		{
			int total = b1.height + gap + b2.height;
			int top = cy - total / 2;
			drawText(g, s.text, cx, top - b1.y, o, m, c1, outlined, contrast(s));
			drawText(g, s.secondLine, cx, top + b1.height + gap - b2.y, o, m, c2, outlined, contrast(s));
		}
		else
		{
			int top = cy - b1.height / 2;
			drawText(g, s.text, cx, top - b1.y, o, m, c1, outlined, contrast(s));
			if (!s.secondLine.isEmpty())
			{
				// too big for the disc at this size: a small label just under the ring instead (never over another ring)
				try
				{
					Failsafe.force("paint.label");
					Rectangle box = labelBox(s, cx, cy, scale);
					if (box != null && labelRoom.test(box))
					{
						Rectangle lb = shapedBounds(font, s.secondLine);
						drawText(g, s.secondLine, cx, box.y + o - lb.y, o, m, c2, outlined, true);
					}
				}
				catch (RuntimeException | LinkageError e)
				{
					Failsafe.report(LOG, "paint.label", e);
				}
			}
		}
	}

	/** "Inside at the top": where the icon goes, relative to the disc centre (inner = the disc's radius). */
	static Rectangle iconTopBox(int inner)
	{
		int side = Math.max(4, (int) Math.round(inner * 0.7));
		int bottom = -(int) Math.round(inner * 0.12);
		return new Rectangle(-side / 2, bottom - side, side, side);
	}

	/** How far the number moves down when the icon is at the top. */
	static int iconTopShift(int inner)
	{
		return (int) Math.round(inner * 0.3);
	}

		static void drawText(Graphics2D g, String text, int cx, int baseline, int o, int m, Color colour, boolean outlined, boolean contrast)
	{
		FontMetrics fm = g.getFontMetrics();
		int x = cx - Math.round(fm.stringWidth(text) / 2f);
		g.setColor(contrast && darkText(colour) ? Color.WHITE : SHADOW);
		if (outlined)
		{
			// the outline hugs the digits: offset by the font multiple (1 px font = 1 px outline), not by o
			g.drawString(text, x + m, baseline);
			g.drawString(text, x - m, baseline);
			g.drawString(text, x, baseline + m);
			g.drawString(text, x, baseline - m);
		}
		else
		{
			g.drawString(text, x + o, baseline + o);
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
		return srgb <= 0.04045 ? srgb / 12.92 : Math.pow((srgb + 0.055) / 1.055, 2.4);
	}

	// helpers

	private static double clamp(double v)
	{
		return Math.max(0, Math.min(1, v));
	}

	static Color mix(Color a, Color b, double t)
	{
		return new Color(
			(int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
			(int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
			(int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
	}
}
