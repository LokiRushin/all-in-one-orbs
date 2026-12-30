package com.superorbs.render;

import com.superorbs.model.*;
import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.geom.*;
import java.awt.image.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;
import net.runelite.client.ui.FontManager;
import static com.superorbs.Failsafe.*;
import static com.superorbs.model.Palette.*;
import static java.awt.Color.*;
import static java.awt.RenderingHints.*;
import static java.lang.Math.*;

/**
 * Draws one ring-style orb (spec section 4, "Look v2"): a flat solid disc and every ring layer rasterised by our own anti-aliased coverage
 * test (Java2D only does the text and the flick line); near-black outline, track + value ring, outer lane, markers and centre
 * text. Shapes are smooth (coverage anti-aliasing); the numbers stay pixel-exact in the game's own font with text
 * anti-aliasing off. What bars share with the rings (steps, text, colours, glow) is here too.
 * Radii and widths are in 1x units, snapped to whole pixels by {@link #radius}, {@link #outline} and
 * {@link #ringWidth}. The orb occupies the 2R square centred on (cx, cy).
 */
public final class OrbPainter
{
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(OrbPainter.class);
	static final Color OUTLINE = new Color(0x0B, 0x0B, 0x0B, round(255 * 0.85f));
	static final Color SILVER_OUTLINE = new Color(0xC7, 0xCC, 0xD2);
	private static final FontRenderContext FRC = new FontRenderContext(null, false, false);
	/** White text drops under 4.5:1 contrast on a fill brighter than this (of the defaults run's white and stamina's yellow). */
	private static final double LIGHT_LUMINANCE = 0.175;
	static final Color FLICK_EDGE = new Color(0x0B0B0B);
	private static final Color NOTCH = new Color(0x101614);

	private final Graphics2D g;
	private final OrbState s;
	private final int cx, cy;
	private final double scale;
	private final Predicate<Rectangle> labelRoom;
	/** The breathing rim's colour at this moment. */
	private final int rimColour;
	private final boolean classic;
	/** The face's radius and the outline's width; the ring lies between {@code inner}, the disc's radius, and {@code outer}. */
	private final int rad, o, outer, inner;
	/** The layers' own picture while they are drawn, centred on the orb. */
	private int[] px;
	private int size;
	/** The second text line goes in the disc with the number, or here under the ring (null: not there). */
	private boolean both;
	private Rectangle label;

	private OrbPainter(Graphics2D g, OrbState s, int cx, int cy, double scale, long nowMs, boolean reducedMotion, Predicate<Rectangle> labelRoom)
	{
		this.g = g;
		this.s = s;
		this.cx = cx;
		this.cy = cy;
		this.scale = scale;
		this.labelRoom = labelRoom;
		rimColour = rimColour(s, nowMs, reducedMotion);
		classic = s.classicArt != null;
		rad = radius(scale);
		o = outline(scale);
		outer = rad - (classic ? o : rimWidth(scale, s.rim));
		inner = discRadius(s, scale);
	}

	/** Radius of the ring's centre line. */
	private double middle()
	{
		return outer - (classic ? ringWidth(scale) : outer - inner) / 2.0;
	}

	/** Where the outer lane starts and ends. */
	private int laneInner()
	{
		return rad + o + 1;
	}

	private int laneOuter()
	{
		return laneInner() + o + LANE_EXTRA;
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

	/** Outline band [R-o, R) and empty-track band [R-o-w, R-o), anti-aliased. */
	private static BufferedImage drawFrame(int rad, int o, int w, Color outline, Color trackColour, OrbShape shape)
	{
		int size = 2 * rad;
		var frame = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		var f = pixels(frame);
		if (o > 0)
			band(f, size, shape, rad, rad - o, rad, outline.getRGB(), 1, false);
		var track = new int[f.length];
		band(track, size, shape, rad, rad - o - w, rad - o, trackColour.getRGB(), 1, false);
		for (int i = 0; i < f.length; i++)
		{
			int trackAlpha = track[i] >>> 24;
			if (trackAlpha == 0)
				continue;
			// Track and outline occupy disjoint subpixels. Add their coverage and weight each colour
			// by its contribution so an inner-edge track pixel cannot erase part of the outline.
			int outlineAlpha = f[i] >>> 24;
			int alpha = outlineAlpha + trackAlpha;
			int argb = alpha << 24;
			for (int shift = 0; shift <= 16; shift += 8)
				argb |= (((outline.getRGB() >> shift & 255) * outlineAlpha + (trackColour.getRGB() >> shift & 255) * trackAlpha + alpha / 2) / alpha) << shift;
			f[i] = argb;
		}
		return frame;
	}

	/** The outer lane is o + 1 wide (variant E2), the breathing rim sits one pixel further out. */
	private static final int LANE_EXTRA = 1;
	private static final Cache<Long, BufferedImage> FRAMES = new Cache<>(64);

	/** Drops every cached picture (plugin switched off); they are rebuilt on demand. */
	public static void clearCaches()
	{
		Cache.clearAll();
		SCRATCH.remove();
		zone = null;
	}

	/**
	 * Fable review O5: one scratch image per size (orbs of different own sizes repaint in turn), at most
	 * {@link #SCRATCH_SIZES} sizes per thread, the least recently used dropped first.
	 */
	private static final int SCRATCH_SIZES = 8;
	private static final ThreadLocal<Map<Integer, BufferedImage>> SCRATCH = ThreadLocal.withInitial(() -> new LinkedHashMap<Integer, BufferedImage>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Integer, BufferedImage> eldest)
		{
			return size() > SCRATCH_SIZES;
		}
	});
	private static BufferedImage frame(int rad, int o, int w, RimStyle rim, OrbShape shape, Color customColour)
	{
		long colourKey = customColour == null ? 0 : (1L << 24) | (customColour.getRGB() & 0xFFFFFFL);
		long key = ((long) shape.ordinal() << 56) | ((long) rim.ordinal() << 54) | ((long) rad << 45) | ((long) o << 35) | ((long) w << 25) | colourKey;
		var cached = FRAMES.get(key);
		if (cached != null)
			return cached;
		var outline = w == 0 && customColour != null ? customColour : rim == RimStyle.SILVER ? SILVER_OUTLINE : OUTLINE;
		var track = w > 0 && customColour != null ? customColour : TRACK;
		return FRAMES.keep(key, drawFrame(rad, o, w, outline, track, shape));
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

	private static final Cache<Long, BufferedImage> GLOWS = new Cache<>(128);

	/**
	 * The hover cue just outside a face (a ring's square or a bar): 1 = the mouse is on it, 2 = on the game's live spot
	 * (brighter), in the ring's colour (or the custom inner colour when only that one is set).
	 */
	public static void paintHoverGlow(Graphics2D g, OrbState s, Rectangle face, double scale, int level)
	{
		if (level > 0 && !s.orb.isMapControl() && (level < 3 || s.shape != OrbShape.BAR))
			paintGlow(g, s, face, scale, level == 2 ? 1f : 0.72f);
	}

	static void paintGlow(Graphics2D graphics, OrbState s, Rectangle face, double scale, float alpha)
	{
		int spread = BarGeometry.glowSpread(face.getSize(), scale);
		int rgb = (s.customDisc && !s.customRing ? s.discColour : s.ringColour).getRGB() & 0xFFFFFF;
		long key = ((long) s.shape.ordinal() << 58) | ((long) face.width << 44) | ((long) face.height << 30) | ((long) spread << 24) | rgb;
		var glow = GLOWS.get(key);
		if (glow == null)
			glow = GLOWS.keep(key, glow(s.shape, face.width, face.height, spread, rgb));
		var g = (Graphics2D) graphics.create();
		g.setComposite(AlphaComposite.SrcOver.derive(alpha));
		g.drawImage(glow, face.x - spread, face.y - spread, null);
		g.dispose();
	}

	private static BufferedImage glow(OrbShape shape, int w, int h, int spread, int rgb)
	{
		int width = w + 2 * spread;
		var image = new BufferedImage(width, h + 2 * spread, BufferedImage.TYPE_INT_ARGB);
		var argb = pixels(image);
		double corner = shape == OrbShape.CIRCLE ? w / 2.0 : shape.corner(w / 2.0, w / 2.0);
		double sigma = spread / 1.9;
		for (int i = 0; i < argb.length; i++)
		{
			double dx = max(0, abs(i % width + 0.5 - spread - w / 2.0) - (w / 2.0 - corner));
			double dy = max(0, abs(i / width + 0.5 - spread - h / 2.0) - (h / 2.0 - corner));
			double distance = hypot(dx, dy) - corner;
			if (distance > 0 && distance <= spread)
			{
				double fade = min(1, (spread - distance) / (spread / 6.0));
				argb[i] = ((int) round(130 * fade * exp(-0.5 * (distance / sigma) * (distance / sigma))) << 24) | rgb;
			}
		}
		return image;
	}

	/** Over an orb another interface covers. Dark only: the white cross it once had read as an unknown "X icon" (tester 2026-12-12). */
	static final Color VEIL = new Color(0, 0, 0, 150);

	/** Hover level 3: another interface is over the ring, so it is veiled dark (its click does nothing). */
	public static void paintCoveredVeil(Graphics2D graphics, int cx, int cy, double scale, OrbShape shape)
	{
		int rad = radius(scale);
		var g = cut(graphics, cx, cy, shape.outline(rad, rad));
		g.setColor(VEIL);
		g.fillRect(-rad, -rad, 2 * rad, 2 * rad);
		g.dispose();
	}

	/** The outermost {@code t} pixels of a rectangle. */
	static void border(Graphics2D g, int x, int y, int w, int h, int t)
	{
		g.fillRect(x, y, w, t);
		g.fillRect(x, y + h - t, w, t);
		g.fillRect(x, y + t, t, h - 2 * t);
		g.fillRect(x + w - t, y + t, t, h - 2 * t);
	}

	/** A quiet marker for the game's 50 × 26 spot on enlarged status orbs. */
	public static void paintLiveSpot(Graphics2D graphics, int cx, int cy, double scale, int level, OrbShape shape)
	{
		if (level <= 0 || scale <= 1.0)
			return;
		int rad = radius(scale);
		var g = cut(graphics, cx, cy, shape.outline(rad, rad));
		g.setColor(new Color(255, 255, 255, 40));
		border(g, -LIVE_SPOT_W / 2, -LIVE_SPOT_H / 2, LIVE_SPOT_W, LIVE_SPOT_H, 1);
		g.dispose();
	}

	/** Draws the game's icon fainter in a dimmed orb (M4), and most of all behind a number, which is read first. */
	static AlphaComposite iconStrength(OrbState s)
	{
		return (!s.iconTop || s.classicArt != null) && !s.text.isEmpty() ? BEHIND_NUMBER : s.dimmed ? DIMMED : AlphaComposite.SrcOver;
	}

	private static final AlphaComposite DIMMED = AlphaComposite.SrcOver.derive(0.55f), BEHIND_NUMBER = AlphaComposite.SrcOver.derive(0.45f);

	/**
	 * Paints into a raster context the caller owns: the context's drawing attributes may change.
	 *
	 * @param labelRoom answers whether an extra line drawn as a label under the ring (when it does not fit inside the
	 *                  disc) may take this box, in the same coordinates as cx, cy; false = the label is skipped
	 * @param coveredVeil hover level 3 (another interface is over the ring): the veil goes under the number, so it
	 *                    dims the orb but never the number (Fable review m2). Map controls have no number:
	 *                    their caller veils them afterwards.
	 */
	public static void paintInto(Graphics2D g, OrbState s, int cx, int cy, double scale, long nowMs,
								 boolean reducedMotion, Predicate<Rectangle> labelRoom, boolean coveredVeil)
	{
		if (s.orb == Orb.COMPASS)
			paintCompass(g, s, cx, cy, scale);
		else if (!s.orb.isMapControl())
			new OrbPainter(g, s, cx, cy, scale, nowMs, reducedMotion, labelRoom).paint(coveredVeil);
	}

	/**
	 * Draws one part of an orb or a bar on its own (spec R4): a part that fails is logged once and left out, the others
	 * still draw.
	 *
	 * @return what it threw, or null
	 */
	static <T> RuntimeException step(String part, T painter, Consumer<T> draw)
	{
		try
		{
			force(part);
			draw.accept(painter);
			return null;
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, part, e);
			return e instanceof RuntimeException ? (RuntimeException) e : new IllegalStateException(e);
		}
	}

	/** Whole pixels for shapes and text, and round clips cut where the shape is. */
	static void crisp(Graphics2D g)
	{
		g.setRenderingHint(KEY_STROKE_CONTROL, VALUE_STROKE_PURE);
		g.setRenderingHint(KEY_ANTIALIASING, VALUE_ANTIALIAS_OFF);
		g.setRenderingHint(KEY_TEXT_ANTIALIASING, VALUE_TEXT_ANTIALIAS_OFF);
		g.setRenderingHint(KEY_FRACTIONALMETRICS, VALUE_FRACTIONALMETRICS_OFF);
		g.setComposite(AlphaComposite.SrcOver);
	}

	/**
	 * The fill and the number are the orb: when either fails the others still draw, but the failure is raised at the end so
	 * the overlay does not count the orb as drawn and the game's own orb is handed back (R2).
	 */
	private void paint(boolean coveredVeil)
	{
		crisp(g);
		if (s.prayerGlow)
			paintHoverGlow(g, s, new Rectangle(cx - rad, cy - rad, 2 * rad, 2 * rad), scale, 1);
		var noFill = step("paint.fill", this, OrbPainter::paintFill);
		if (s.condition != HpCondition.NONE)
			step("paint.pattern", this, OrbPainter::paintPattern);
		step("paint.flick", this, OrbPainter::paintFlickLine);
		step("the ring", this, OrbPainter::paintLayers);
		if (!classic && s.icon != null)
			step("paint.icon", this, OrbPainter::paintIcon);
		if (coveredVeil)
			step("the hover cue", this, p -> paintCoveredVeil(p.g, p.cx, p.cy, p.scale, p.s.shape));
		fade(g, s);
		var noText = step("paint.text", this, OrbPainter::paintText);
		if (noFill != null || noText != null)
			throw noFill != null ? noFill : noText;
	}

	private void paintFill()
	{
		if (!classic)
		{
			g.drawImage(flatDisc(s, rad, inner), cx - inner, cy - inner, null);
			return;
		}
		g.setRenderingHint(KEY_INTERPOLATION, VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		s.classicArt.paintGauge(g, cx, cy, rad, s);
		if (!s.solidBorder && (s.flashBright || s.armedHalo))
			g.drawImage(flatDisc(s, rad, inner), cx - inner, cy - inner, null);
		s.classicArt.paintFrameAndIcon(g, cx, cy, rad, s);
	}

	/** The game's icon in the disc, behind the number and never over the ring. */
	private void paintIcon()
	{
		var ig = cut(g, cx, cy, s.shape.outline(rad, inner));
		ig.setComposite(iconStrength(s));
		int w = s.icon.getWidth();
		int h = s.icon.getHeight();
		if (s.iconTop)
		{
			// "Inside at the top": a smaller icon in the disc's upper part, the number below it
			var top = iconTopBox(inner);
			double fit = min(1.0, min((double) top.width / w, (double) top.height / h));
			w = max(1, (int) round(w * fit));
			h = max(1, (int) round(h * fit));
			ig.setRenderingHint(KEY_INTERPOLATION, VALUE_INTERPOLATION_BILINEAR); // whole pixels drop a small icon's thin points
			ig.drawImage(s.icon, top.x + (top.width - w) / 2, top.y + (top.height - h) / 2, w, h, null);
		}
		else
		{
			ig.drawImage(s.icon, -w / 2, -h / 2, null);
		}
		ig.dispose();
	}

	/** A copy of these graphics centred on (x, y) that draws only inside this outline. */
	private static Graphics2D cut(Graphics2D graphics, int x, int y, Shape outline)
	{
		var g = (Graphics2D) graphics.create();
		g.translate(x, y);
		g.clip(outline);
		return g;
	}

	private static void paintCompass(Graphics2D g, OrbState s, int cx, int cy, double scale)
	{
		force("paint.fill");
		if (s.icon == null)
		{
			// the game's own compass lies under this picture: a rim round it, whatever our size, and the wedges over it
			int around = (s.compassDiameter + 1) / 2 + 1;
			int edge = s.customRing || s.rim != RimStyle.NONE ? 2 : 0;
			if (around <= pad(scale))
				paintCompassRim(g, s, cx, cy, around, edge);
			paintCompassWedges(g, s, cx, cy, scale, around, around - 2, edge);
			return;
		}
		int radius = radius(scale);
		int rimWidth = s.customRing ? outline(scale) : rimWidth(scale, s.rim);
		int inner = radius - rimWidth;
		g.drawImage(flatDisc(s, radius, inner), cx - inner, cy - inner, null);
		paintCompassRim(g, s, cx, cy, radius, rimWidth);
		force("paint.icon");
		var art = cut(g, cx, cy, s.shape.outline(radius, inner));
		paintCompassFace(art, s, inner, scale);
		art.dispose();
		paintCompassWedges(g, s, cx, cy, scale, radius, inner, rimWidth);
		fade(g, s);
	}

	private static void paintCompassRim(Graphics2D g, OrbState s, int cx, int cy, int radius, int width)
	{
		if (width > 0)
			g.drawImage(frame(radius, width, 0, s.rim, s.shape, s.customRing ? s.ringColour : null), cx - radius, cy - radius, null);
	}

	/** The compass's face, on graphics centred on it and cut to it. */
	private static void paintCompassFace(Graphics2D g, OrbState s, int inner, double scale)
	{
		// whole pixels on a quarter turn; at the angles between they would tear the needle into loose pixels
		g.setRenderingHint(KEY_INTERPOLATION, abs(IEEEremainder(s.iconRotation, PI / 2)) < 1e-6 ? VALUE_INTERPOLATION_NEAREST_NEIGHBOR : VALUE_INTERPOLATION_BILINEAR);
		if (s.mapBackground != null && !s.customDisc)
			g.drawImage(s.mapBackground, -inner, -inner, 2 * inner, 2 * inner, null);
		if (s.shape != OrbShape.CIRCLE && !s.customDisc)
		{
			// the square looks' own face, under "Game image" too
			g.setColor(NEEDLE_FACE);
			g.fillRect(-inner, -inner, 2 * inner, 2 * inner);
		}
		if (!gameArt(s))
		{
			// a flat face that matches the number squares (owner pick A, 2026-12-08)
			g.setRenderingHint(KEY_ANTIALIASING, VALUE_ANTIALIAS_ON);
			g.setRenderingHint(KEY_STROKE_CONTROL, VALUE_STROKE_PURE);
			if (s.compassLetters)
				paintLettersFace(g, s, inner, scale);
			else // with all four letters from the wedges, the needle's own N gives way to them
				paintNeedleFace(g, s, inner, scale, s.compassWedges == null || !s.compassWedges.allLetters);
			return;
		}
		// The native widget uses a circular mask and rotates the texture around (25, 25) in its source.
		int artRadius = s.customDisc ? max(1, inner - outline(scale)) : inner;
		double zoom = (double) artRadius / max(1, s.compassDiameter / 2);
		if (s.shape != OrbShape.CIRCLE || artRadius != inner)
			g.clip(OrbShape.CIRCLE.outline(artRadius, artRadius));
		g.rotate(s.iconRotation);
		g.scale(zoom, zoom);
		g.drawImage(s.icon, -s.icon.getWidth() / 2, -s.icon.getHeight() / 2, null);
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
		if (w == null)
			return;
		force("paint.wedges");
		if (gameArt(s) || !s.compassLetters) // the Letters face paints them under its own letters
		{
			var face = cut(g, cx, cy, s.shape.outline(radius, inner));
			w.paintFace(face, inner);
			if (w.allLetters)
				paintWedgeLetters(face, s, w, inner, scale);
			face.dispose();
		}
		if (w.followFace)
			return;
		var rim = new Area(s.shape.outline(radius, radius));
		rim.subtract(new Area(s.shape.outline(radius, inner)));
		var mark = (Graphics2D) g.create();
		mark.translate(cx, cy);
		w.paintNorthMark(mark, rim, radius, max(rimWidth, outline(scale)));
		mark.dispose();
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
			var letter = kit.letter(k, edge, dark ? (k == 0 ? LETTER_NORTH : LETTER) : k == 0 ? w.northLetter : w.otherLetter);
			letter.paint(g, letter.at(w.wedgeRotation() + k * PI / 2, ring));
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
			north = needle(-28 * u, 4 * u);
			south = needle(30 * u, -4 * u);
		}

		/** Half of the needle: its tip, its sides and its notch at the hub. */
		private Path2D needle(double tip, double notch)
		{
			var p = new Path2D.Double();
			p.moveTo(0, tip);
			p.lineTo(11 * u, 0);
			p.lineTo(0, notch);
			p.lineTo(-11 * u, 0);
			p.closePath();
			return p;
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
			// no smoothing, a whole-pixel black outline on all eight sides, then the fill
			var g = image.createGraphics();
			g.setColor(BLACK);
			for (int i = 0; edge > 0 && i < 9; i++)
				g.fill(glyph.getOutline(i % 3 * edge - box.x, i / 3 * edge - box.y));
			g.setColor(fill);
			g.fill(glyph.getOutline(edge - box.x, edge - box.y));
			g.dispose();
		}

		/** The letter's box when centred at this angle and radius, on whole pixels (half a pixel off, its thin strokes fade). */
		Rectangle at(double angle, double radius)
		{
			double cx = sin(angle) * radius, cy = -cos(angle) * radius;
			// a hair more, so the noise of a sine never decides an exact half
			return new Rectangle(box.x + (int) round(cx - x + 1e-9), box.y + (int) round(cy - y + 1e-9), box.width, box.height);
		}

		void paint(Graphics2D g, Rectangle at)
		{
			g.drawImage(image, at.x - edge, at.y - edge, null);
		}
	}

	private static final Cache<Integer, CompassKit> COMPASS_KITS = new Cache<>(32);

	static CompassKit compassKit(double scale, int inner)
	{
		Font base = gameFont(scale);
		var kit = COMPASS_KITS.get(inner);
		return kit != null && kit.base == base ? kit : COMPASS_KITS.keep(inner, new CompassKit(base, inner));
	}

	private static final Color HUB = new Color(25, 25, 25);
	private static final Color LETTER_RING = new Color(90, 95, 100);
	private static final Color NEEDLE_FACE = new Color(35, 39, 44);
	private static final Color NEEDLE_NORTH = new Color(205, 30, 35);
	private static final Color NEEDLE_SOUTH = new Color(230, 225, 210);
	private static final Color NEEDLE_TICK = new Color(200, 190, 160);

	/**
	 * The square looks' compass: four tick marks, a red (north) and white needle and an "N" at the north tip, all turned by
	 * the camera's yaw like the game's compass.
	 */
	private static void paintNeedleFace(Graphics2D g, OrbState s, int inner, double scale, boolean northLetter)
	{
		var kit = compassKit(scale, inner);
		var r = (Graphics2D) g.create();
		r.rotate(s.iconRotation);
		r.setColor(NEEDLE_TICK);
		r.setStroke(kit.tickStroke);
		for (Line2D tick : kit.ticks)
		{
			if (northLetter)
				r.draw(tick);
		}
		r.setStroke(kit.needleEdge);
		filled(r, kit.south, NEEDLE_SOUTH, BLACK);
		filled(r, kit.north, NEEDLE_NORTH, BLACK);
		filled(r, circle(4.5 * kit.u), HUB, NEEDLE_TICK);
		r.dispose();
		if (!northLetter)
			return;
		// the N sits past the north tip and stays upright while it circles; whole inside the face at the small in-game sizes
		var letter = kit.letter(0, 1, WHITE);
		letter.paint(g, letter.at(s.iconRotation, min(39 * kit.u, inner - letter.half - kit.crispEdge - max(1, kit.u))));
	}

	private static void filled(Graphics2D g, Shape shape, Color fill, Color edge)
	{
		g.setColor(fill);
		g.fill(shape);
		g.setColor(edge);
		g.draw(shape);
	}

	private static Shape circle(double radius)
	{
		return OrbShape.CIRCLE.outline(radius, radius);
	}

	private static final Color LETTER = new Color(220, 215, 200);
	private static final Color LETTER_NORTH = new Color(255, 70, 70);

	/**
	 * The square looks' "Letters ring" compass: a thin ring with N E S W on it (N red), a short needle and a hub, all turned
	 * by the camera's yaw; the letters stay upright.
	 */
	private static void paintLettersFace(Graphics2D g, OrbState s, int inner, double scale)
	{
		var w = s.compassWedges;
		if (w != null)
			w.paintFace(g, inner); // under this face's letters, as Compass Quadrants draws its letters last
		var kit = compassKit(scale, inner);
		double u = kit.u;
		double half = kit.half + kit.crispEdge;
		// the letters sit on the ring and must stay whole inside the face at the small in-game sizes too
		double ring = min(36 * u, inner - half - max(1, u));
		boolean chosen = w != null && w.customLetters;
		// held-still wedges keep the letters with them (N at the top); the needle still shows true north
		double letterTurn = w == null ? s.iconRotation : w.wedgeRotation();
		var letters = new Letter[letters(inner)];
		var at = new Rectangle[letters.length];
		var clear = new Area(new Rectangle(-inner, -inner, 2 * inner, 2 * inner));
		for (int k = 0; k < letters.length; k++)
		{
			letters[k] = kit.letter(k, 1, chosen ? (k == 0 ? w.northLetter : w.otherLetter) : k == 0 ? LETTER_NORTH : LETTER);
			at[k] = letters[k].at(letterTurn + k * PI / 2, ring);
			var b = new Rectangle(at[k]);
			b.grow(kit.crispEdge + 1, kit.crispEdge + 1);
			clear.subtract(new Area(b));
		}
		// ring and needle stop at the letters: nothing of them shows between a letter's strokes
		var under = (Graphics2D) g.create();
		under.setClip(clear);
		under.setColor(LETTER_RING);
		under.setStroke(kit.ringStroke);
		under.draw(circle(ring));
		under.rotate(s.iconRotation);
		under.setStroke(kit.armStroke);
		under.setColor(NEEDLE_SOUTH);
		double arm = max(0.3 * inner, min(22 * u, ring - half - 1));
		under.draw(new Line2D.Double(0, 0, 0, arm));
		under.setColor(NEEDLE_NORTH);
		under.draw(new Line2D.Double(0, 0, 0, -arm));
		under.setColor(LETTER);
		under.fill(circle(5 * u));
		under.dispose();
		for (int k = 0; k < letters.length; k++)
			letters[k].paint(g, at[k]);
	}

	/** How many letters a compass face takes: four run into each other on one this small (about 75 % and below), so N alone. */
	private static int letters(int inner)
	{
		return inner < 12 ? 1 : 4;
	}

	/** The game font's native size (RuneLite's small RuneScape font); a multiple of it draws whole pixels. */
	private static final float BASE_FONT_SIZE = 16f;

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
		Arrays.fill(pixels(image), 0);
		return image;
	}

	/** The ring and everything around it, each layer alone. */
	private void paintLayers()
	{
		if (!classic || s.customRing)
			g.drawImage(frame(rad, rad - outer, outer - inner, s.rim, s.shape, s.customRing ? mix(s.ringColour, BLACK, 0.70) : null), cx - rad, cy - rad, null);
		int pad = rimEnd(scale);
		size = 2 * pad;
		var layers = scratch(size);
		px = pixels(layers);
		step("paint.ghost", this, OrbPainter::paintDoseGhost);
		step("paint.ring", this, OrbPainter::paintRing);
		step("paint.cost", this, OrbPainter::paintCostMark); // after the ring, which would cut the tick on its filled side
		step("paint.lanes", this, OrbPainter::paintLane);
		step("paint.trainer", this, OrbPainter::paintTrainer);
		step("paint.halo", this, OrbPainter::paintHalo);
		step("paint.rim", this, OrbPainter::paintRim);
		g.drawImage(layers, cx - pad, cy - pad, null);
	}

	private void paintPattern()
	{
		int filled = (int) round(clamp(s.level) * 2 * inner);
		var disc = cut(g, cx, cy, s.shape.outline(rad, inner));
		paintPattern(disc, s, -inner, inner - filled, 2 * inner, filled, multiple(scale));
		disc.dispose();
	}

	private static final Cache<Integer, BufferedImage> PATTERNS = new Cache<>(16);

	/** Poison in stripes, venom in dots, disease in lines on this fill, so they differ without their colours. */
	static void paintPattern(Graphics2D g, OrbState s, int left, int top, int w, int h, int m)
	{
		int n = 32 * m;
		int key = 8 * m + s.condition.ordinal();
		var tile = PATTERNS.get(key);
		if (tile == null)
		{
			tile = PATTERNS.keep(key, new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB));
			for (int i = 0; i < n * n; i++)
			{
				int x = i % n / m % 4;
				int y = (n - 1 - i / n) / m % 4;
				if (s.condition == HpCondition.POISON ? x == y : s.condition == HpCondition.VENOM ? x < 2 && y < 2 : y == 3)
					tile.setRGB(i % n, i / n, 110 << 24);
			}
		}
		for (int y = h; y > 0; y -= n)
			for (int x = 0; x < w; x += n)
			{
				int across = min(n, w - x);
				int down = min(n, y);
				g.drawImage(tile, left + x, top + y - down, left + x + across, top + y, 0, n - down, across, n, null);
			}
	}

	/** An anti-aliased band round the orb from the top clockwise to this fraction, between two radii. */
	private void band(int from, int to, int argb, double fraction, boolean sharpCut)
	{
		band(px, size, s.shape, rad, from, to, argb, fraction >= 0.9999 ? 1 : fraction, sharpCut);
	}

	private int ringColour()
	{
		// dim means off: the ring too (x0.55)
		var ring = s.dimmed ? mix(s.ringColour, BLACK, 0.45) : s.ringColour;
		return (s.pulse > 0 ? mix(ring, WHITE, s.pulse) : ring).getRGB() | 0xFF000000;
	}

	private void paintRing()
	{
		double progress = s.solidBorder ? 1 : clamp(s.fraction);
		if ((!classic || s.classicRing || s.customRing) && progress > 0)
			band(classic && !s.customRing ? max(inner, outer - o) : inner, outer, ringColour(), progress, true);
	}

	private void paintHalo()
	{
		if (s.armedHalo)
			band(inner - max(2, o), inner, mix(s.customRing ? s.ringColour : SPEC, WHITE, 0.65).getRGB(), 1, false);
		if (s.flickLit)
			disc(px, size, 0, -round(middle()), max(2, round(2.5 * scale)), ringColour(), size / 2.0);
	}

	private void paintRim()
	{
		if (s.breathing != OrbState.Breathing.NONE)
			band(laneOuter() + 1, size / 2, rimColour, 1, false);
	}

	private static final Cache<Long, BufferedImage> FLAT = new Cache<>(1024);

	/** How many times the disc cache was emptied because it was full (not by clearDiscCache). */
	public static long discWipes()
	{
		return FLAT.wipes;
	}

	/** How many discs were built since the start (the budget test counts the rebuilds it times). */
	public static long discRebuilds()
	{
		return FLAT.made;
	}

	/** Forgets the built discs, so the next frames pay for rebuilding them (the budget test times that). */
	public static void clearDiscCache()
	{
		FLAT.clear();
	}
	private static final int FLAT_SUB = 8;
	static final Color COST_MARK = new Color(0xF2, 0xF2, 0xF2, 0xD9);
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

	/** The dark disc above the fill level. A warning and the armed special light all of the disc: this part in a dark tint of the orb's colour. */
	static Color emptyColour(OrbState s)
	{
		if (s.flashBright || s.armedHalo)
			return mix(s.customDisc ? s.discColour : s.armedHalo ? SPEC : s.orb == Orb.RUN ? FLASH_RED : s.discColour, BLACK, 0.66);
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
	static BufferedImage flatDisc(OrbState s, int base, int inner)
	{
		int rad = inner; // the disc stops at the ring's inner edge: nothing under the outline or the seams
		var col = discColour(s);
		double level = s.orb.isMapControl() && s.customDisc ? 1 : s.solidBorder ? 0 : s.level;
		int steps = levelSteps(level, inner);
		long colours = col.getRGB() & 0xFFFFFFFFL;
		if (s.customDisc)
		{
			int effects = (s.dimmed ? 1 : 0) | (s.flashBright ? 2 : 0) | (s.armedHalo ? 4 : 0);
			colours = (1L << 61) | round(s.pulse * 30) << 27 | ((long) effects << 24) | (s.discColour.getRGB() & 0xFFFFFFL);
		}
		long key = ((long) s.shape.ordinal() << 62) | ((long) base << 48) | ((long) rad << 42)
			| ((long) steps << 32) | colours;
		var cached = FLAT.get(key);
		return cached != null ? cached : FLAT.keep(key, drawDisc(s, base, rad, col, steps));
	}

	private static BufferedImage drawDisc(OrbState s, int base, int rad, Color col, int steps)
	{
		int size = 2 * rad;
		var img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		var px = pixels(img);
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
				int beside = n * n;
				for (int sy = 0; sy < n; sy++)
				{
					int cnt = cover[sample + sy];
					if (cnt == 0)
						continue;
					beside -= cnt;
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
					if (!s.orb.isMapControl())
					{
						// the rest of an edge pixel is the ring's: left open, the game shines through where the two soft edges meet
						sumA += beside;
						sumR += beside * TRACK.getRed();
						sumG += beside * TRACK.getGreen();
						sumB += beside * TRACK.getBlue();
					}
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

	private static final Cache<Integer, byte[]> COVER = new Cache<>(256);

	/** Per pixel and sub-row of a disc of radius rad: the sub-samples (of 8 per row) inside it. Level independent. */
	private static byte[] coverage(OrbShape shape, int base, int rad)
	{
		int key = (shape.ordinal() << 16) | ((shape == OrbShape.CIRCLE ? 0 : base) << 8) | rad;
		var out = COVER.get(key);
		if (out != null)
			return out;
		int size = 2 * rad;
		int n = FLAT_SUB;
		out = new byte[size * size * n];
		for (int i = 0; i < out.length; i++)
		{
			double dy = i / n / size + (i % n + 0.5) / n - rad;
			for (int sx = 0; sx < n; sx++)
			{
				if (shape.contains(i / n % size + (sx + 0.5) / n - rad, dy, base, rad))
					out[i]++;
			}
		}
		return COVER.keep(key, out);
	}

	/**
	 * The spec cost mark (spec "Look v2.1"): a short light tick on the disc edge, both sides, at height cost / 100 like
	 * a level mark on a glass. Whole pixels, one row (the font multiple tall), clipped to the disc.
	 */
	private void paintCostMark()
	{
		s.costMark.ifPresent(this::paintMark);
		for (double level : s.marks)
			if (level > 0)
				paintMark(level);
	}

	private void paintMark(double at)
	{
		double level = clamp(at);
		int m = multiple(scale);
		double len = max(2, round(2 * scale));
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
	private static final Color RESTORE_LINE = new Color(255, 255, 255, 230);
	private static final Color RESTORE_CLASSIC = new Color(255, 255, 255, 120);
	private static final Color GHOST_BAND = new Color(255, 255, 255, 56), GHOST_LINE = new Color(255, 255, 255, 150);
	/** Dim means off: the ghost dims with the orb (x0.55), so it never outshines the fill's own level. */
	private static final Color GHOST_BAND_DIM = new Color(255, 255, 255, 31), GHOST_LINE_DIM = new Color(255, 255, 255, 83);

	/** The band of the restore preview (the orb's own liquid, much lighter; Classic: over the game's art) or the dose ghost, and its top edge. */
	static Color ghostColour(OrbState s, boolean edge)
	{
		if (!Double.isNaN(s.restoreFrom))
			return edge ? RESTORE_LINE : s.classicArt == null ? mix(shadeDisc(s.discColour), WHITE, 0.5) : RESTORE_CLASSIC;
		return edge ? s.dimmed ? GHOST_LINE_DIM : GHOST_LINE : s.dimmed ? GHOST_BAND_DIM : GHOST_BAND;
	}

	/**
	 * The dose ghost on the fill (spec "Prayer dose fits"; Look v2.1 makes the ring a timer, so it moved off the ring
	 * like the cost mark): a faint band over the dark part of the disc from the points up to where one dose would
	 * reach, topped by a light line one font multiple tall. Under the number; whole pixels, clipped to the disc.
	 */
	private void paintDoseGhost()
	{
		boolean restore = !Double.isNaN(s.restoreFrom);
		double gl = clamp(s.ghostLevel.orElse(0));
		double lv = clamp(restore ? s.restoreFrom : s.level);
		if (!(gl > lv) || restore && s.solidBorder)
			return;
		int m = multiple(scale);
		int c = size / 2;
		int bottom = max(c - inner + 1, (int) floor(c + inner - lv * 2 * inner) + (restore ? 1 : 0)); // first row of the fill's top pixel, or past it
		int top = min(bottom - 1, (int) floor(c + inner - gl * 2 * inner)); // one pixel at least
		int line = ghostColour(s, true).getRGB();
		int band = ghostColour(s, false).getRGB();
		// the flick line (drawn under this layer) keeps its columns clear: the ghost never washes it out
		int fx0 = Integer.MIN_VALUE;
		int fx1 = Integer.MIN_VALUE;
		if (flickLineActive(s))
		{
			fx0 = flickLeft(c) - 1;
			fx1 = fx0 + o + 1;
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
	private void paintFlickLine()
	{
		if (!flickLineActive(s))
			return;
		double t = min(s.flickLineProgress, 1.0);
		int x0 = flickLeft(cx);
		int h = s.shape == OrbShape.CIRCLE ? (int) floor(inner * sin(PI * t)) : t > 0 && t < 1 ? inner : 0;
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
				boolean in = y < cy + h && s.shape.contains(dx, y + 0.5 - cy, rad, inner);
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

	/** Left column of the flick line, o wide round its place so that t and 1-t mirror exactly, for a disc centred at x. */
	private int flickLeft(int x)
	{
		int left = (int) floor(x - inner * cos(PI * min(s.flickLineProgress, 1.0)) - o / 2.0 + 0.5);
		return max(x - inner, min(x + inner - o, left));
	}

	/** True when the state asks for a flick line (the text then gets the 4-side outline). */
	static boolean flickLineActive(OrbState s)
	{
		return !Double.isNaN(s.flickLineProgress) && s.flickLineProgress >= 0;
	}

	private void paintLane()
	{
		var c = s.lane == Lane.POISON_HIT ? s.discColour : s.lane == Lane.REGEN_POTION ? REGEN_CUE : s.ringColour;
		double p = clamp(s.laneProgress);
		if (s.lane != Lane.NONE && p > 0)
			band(laneInner(), laneOuter(), c.getRGB() | 0xFF000000, p, false);
		if (classic || !s.costNotch.isPresent())
			return;
		double from = middle() - 3 * scale;
		double to = middle() + 3 * scale;
		if (s.shape == OrbShape.CIRCLE)
			radial(clamp(s.costNotch.getAsDouble()), from, to, outer - inner, NOTCH.getRGB(), true);
		else
			mark(clamp(s.costNotch.getAsDouble()), from, min(rad, to), outer - inner, NOTCH.getRGB());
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
	private void paintTrainer()
	{
		double hand = s.trainerHand;
		if (Double.isNaN(hand))
			return;
		double zs = s.trainerZoneStart;
		double ze = s.trainerZoneEnd;
		boolean zone = !Double.isNaN(zs) && !Double.isNaN(ze) && ze > zs;
		if (zone && s.lane == Lane.NONE)
		{
			if (s.shape == OrbShape.CIRCLE)
			{
				arc(zs, ze);
			}
			else
			{
				SquareBands.paint(px, size, s.shape, rad, laneInner(), laneOuter(), TRAINER_ZONE, zs, ze, false);
			}
		}
		for (double c : s.trainerClicks)
		{
			boolean hit = zone && c >= zs - 1e-9 && c <= ze + 1e-9;
			mark(clamp(c), inner, rad - o, o, hit ? TRAINER_HIT : TRAINER_MISS);
		}
		mark(clamp(hand), inner, laneOuter(), o, TRAINER_HAND);
	}

	/** A whole-pixel mark across the ring between two radii, at this fraction clockwise from the top. */
	private void mark(double fraction, double from, double to, int width, int argb)
	{
		if (s.shape == OrbShape.CIRCLE)
		{
			radial(fraction, from, to, width, argb, false);
			return;
		}
		var shape = s.shape;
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

	/** {@link #mark} on a round ring: its ends follow the ring, or are cut {@code straight} and kept inside the face. */
	private void radial(double fraction, double from, double to, int width, int argb, boolean straight)
	{
		double a = 2 * PI * fraction;
		double ux = sin(a);
		double uy = -cos(a);
		double c = size / 2.0;
		int lo = (int) max(0, floor(c - to) - 1);
		int hi = (int) min(size - 1, ceil(c + to) + 1);
		for (int y = lo; y <= hi; y++)
		{
			for (int x = lo; x <= hi; x++)
			{
				double dx = x + 0.5 - c;
				double dy = y + 0.5 - c;
				double along = dx * ux + dy * uy;
				double dd = sqrt(dx * dx + dy * dy);
				boolean in = straight ? along >= from && along < to && dd < rad : along > 0 && dd >= from && dd < to;
				if (in && abs(-dx * uy + dy * ux) <= width / 2.0)
					px[y * size + x] = argb;
			}
		}
	}

	/** The trainer's last zone on a round ring (it only changes with the settings or the size). */
	private static volatile Zone zone;

	/** What a zone was built for, and its pixels: always replaced together. */
	private static final class Zone
	{
		final double[] of;
		final int[] pixels;

		Zone(double[] of, int[] pixels)
		{
			this.of = of;
			this.pixels = pixels;
		}
	}

	/** The trainer's zone in the outer lane of a round ring, between two tick fractions clockwise from the top, anti-aliased. */
	private void arc(double start, double end)
	{
		var of = new double[] {size, rad, start, end};
		var last = zone;
		if (last == null || !Arrays.equals(of, last.of))
			zone = last = new Zone(of, buildArc(size, laneInner(), laneOuter(), start, end));
		for (int i = 0; i < last.pixels.length; i++)
		{
			if (last.pixels[i] != 0)
				px[i] = last.pixels[i];
		}
	}

	private static int[] buildArc(int size, double r0, double r1, double f0, double f1)
	{
		var px = new int[size * size];
		double c = size / 2.0;
		for (int i = 0; i < px.length; i++)
		{
			double cx = i % size + 0.5 - c;
			double cy = i / size + 0.5 - c;
			double dd = sqrt(cx * cx + cy * cy);
			if (dd < r0 - 1.0 || dd > r1 + 1.0)
				continue;
			int n = 0;
			for (int j = 0; j < 16; j++)
			{
				double dx = cx + (j % 4 - 1.5) / 4;
				double dy = cy + (j / 4 - 1.5) / 4;
				double d2 = dx * dx + dy * dy;
				double f = atan2(dx, -dy) / (2 * PI);
				if (f < 0)
					f += 1;
				if (d2 >= r0 * r0 && d2 < r1 * r1 && f >= f0 && f <= f1)
					n++;
			}
			if (n > 0)
				px[i] = (TRAINER_ZONE & 0xFFFFFF) | ((int) round((TRAINER_ZONE >>> 24) * n / 16.0) << 24);
		}
		return px;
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
	static Font numberFont(OrbState s, double scale, Predicate<Rectangle> fits)
	{
		if (s.numberSize == NumberSize.NORMAL)
			return gameFont(scale);
		var fonts = numberFonts(s, scale);
		int i = 0;
		while (i < fonts.length - 1 && !fits.test(numberRoom(fonts[i], s, s.orb)))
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
		drawText(g, s.text, cx, box.y + m - b.y, numberColour(s, BLACK), true, true);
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
		return 0.2126 * linear(c.getRed()) + 0.7152 * linear(c.getGreen()) + 0.0722 * linear(c.getBlue());
	}

	private static double linear(int channel)
	{
		double srgb = channel / 255.0;
		return srgb <= 0.04045 ? srgb / 12.92 : pow((srgb + 0.055) / 1.055, 2.4);
	}

	/** What the number sits on: the fill when it reaches the middle of the disc, the dark disc otherwise. */
	static Color behindNumber(OrbState s)
	{
		return (!s.solidBorder || s.shape == OrbShape.BAR) && s.level >= 0.5 ? discColour(s) : emptyColour(s);
	}

	private static final Cache<Font, Map<String, Rectangle>> SHAPED = new Cache<>(64);

	/**
	 * The pixel bounds of the text drawn with the widest digit for every digit (so a number never jumps), remembered per
	 * font and text: the glyph work is not repeated every frame. The returned rectangle is shared: do not change it.
	 */
	static Rectangle shapedBounds(Font font, String text)
	{
		var m = SHAPED.get(font);
		if (m == null)
			m = SHAPED.keep(font, new ConcurrentHashMap<>());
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

	/** The text gets an outline on all four sides instead of the single shadow where something busy or light is behind it. */
	private static boolean outlined(OrbState s, Color behind)
	{
		return s.textOutline || flickLineActive(s) || luminance(behind) > LIGHT_LUMINANCE || s.icon != null || s.classicArt != null || s.ghostLevel.isPresent();
	}

	/** Pixels between the two text lines: the shadow's row and a clear one. */
	static int lineGap(OrbState s, double scale)
	{
		return s.text.isEmpty() ? 0 : outline(scale) + 1;
	}

	/** True when the second text line (time left, ticks) fits the disc at this scale. */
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
		boolean outlined = outlined(s, behindNumber(s));
		Font font = gameFont(scale);
		var b1 = shapedBounds(font, s.text);
		var b2 = shapedBounds(font, s.secondLine);
		int gap = lineGap(s, scale);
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

	private void paintText()
	{
		if (s.text.isEmpty() && s.secondLine.isEmpty())
			return;
		g.setFont(gameFont(scale));
		if (!s.secondLine.isEmpty())
			step("paint.second", this, OrbPainter::placeSecondLine);
		var behind = behindNumber(s);
		boolean outlined = outlined(s, behind);
		if (both)
		{
			drawBoth(g, s, cx, cy, scale, behind, outlined);
			return;
		}
		int shift = textShift();
		// a Large number may touch the ring, never its rim
		var font = numberFont(s, scale, b -> fits(b, -b.width / 2, shift - b.height / 2, o, true, s.shape, rad, rad - o));
		boolean large = font != g.getFont();
		g.setFont(font);
		var b = shapedBounds(font, s.text);
		drawText(g, s.text, cx, cy + shift - b.height / 2 - b.y, numberColour(s, behind), large || outlined, contrast(s, behind));
		if (label != null)
			step("paint.label", this, OrbPainter::paintLabel);
	}

	/**
	 * Both lines in the disc; when they do not fit there, or an icon at the top leaves room for one, the second goes under
	 * the ring; with something in the way there, both go in the orb, over its icon or a little of its ring.
	 */
	private void placeSecondLine()
	{
		boolean fit = twoLinesFit(s, scale, inner);
		var under = fit && textShift() == 0 ? null : labelBox(s, cx, cy, scale);
		if (under != null && labelRoom.test(under))
			label = under;
		else
			both = fit || twoLinesFit(s, scale, rad);
	}

	private void paintLabel()
	{
		var behind = behindNumber(s);
		g.setFont(gameFont(scale));
		drawText(g, s.secondLine, cx, label.y + o - shapedBounds(g.getFont(), s.secondLine).y, secondColour(s, behind), outlined(s, behind), true);
	}

	/** A low red number is not dimmed with its orb: darker it would count as dark and get a white edge. */
	static Color numberColour(OrbState s, Color behind)
	{
		var dim = mix(behind, s.textColour, s.dimmed ? 0.80 : 1);
		return darkText(dim) && !darkText(s.textColour) ? s.textColour : dim;
	}

	private static Color secondColour(OrbState s, Color behind)
	{
		return mix(behind, WHITE, s.dimmed ? 0.72 : 0.9);
	}

	/** The number with the second line beneath it, centred on (cx, cy). */
	static void drawBoth(Graphics2D g, OrbState s, int cx, int cy, double scale, Color behind, boolean outlined)
	{
		var b1 = shapedBounds(g.getFont(), s.text);
		var b2 = shapedBounds(g.getFont(), s.secondLine);
		int gap = lineGap(s, scale);
		int top = cy - (b1.height + gap + b2.height) / 2;
		drawText(g, s.text, cx, top - b1.y, numberColour(s, behind), outlined, contrast(s, behind));
		drawText(g, s.secondLine, cx, top + b1.height + gap - b2.y, secondColour(s, behind), outlined, contrast(s, behind));
	}

	/** "Inside at the top": where the icon goes, relative to the disc centre (inner = the disc's radius). */
	static Rectangle iconTopBox(int inner)
	{
		int side = max(4, (int) round(inner * 0.7));
		int bottom = -(int) round(inner * 0.12);
		return new Rectangle(-side / 2, bottom - side, side, side);
	}

	/** How far the number moves down when the icon is at the top. */
	private int textShift()
	{
		return !classic && s.icon != null && s.iconTop ? (int) round(inner * 0.3) : 0;
	}

	/** Text in the graphics' font, centred on cx; {@code contrast}: a dark colour gets a white outline. */
	static void drawText(Graphics2D g, String text, int cx, int baseline, Color colour, boolean outlined, boolean contrast)
	{
		// the outline and the shadow hug the digits: offset by the font multiple m (1 px strokes = 1 px away)
		int m = multiple(g.getFont());
		var fm = g.getFontMetrics();
		int x = cx - round(fm.stringWidth(text) / 2f);
		g.setColor(contrast && darkText(colour) ? WHITE : BLACK);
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
	static boolean contrast(OrbState s, Color behind)
	{
		return s.customDisc || darkText(behind);
	}

	private static boolean darkText(Color colour)
	{
		return luminance(colour) < 0.179;
	}

	// helpers

	/** 0..1; not a number is 0. */
	static double clamp(double v)
	{
		return v > 0 ? min(1, v) : 0;
	}

	static Color opaque(Color c)
	{
		return new Color(c.getRGB());
	}

	static Color mix(Color a, Color b, double t)
	{
		return new Color(
			(int) round(a.getRed() + (b.getRed() - a.getRed()) * t),
			(int) round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
			(int) round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
	}
}
