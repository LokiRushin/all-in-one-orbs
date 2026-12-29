package com.superorbs.render;

import static com.superorbs.render.BarGeometry.*;
import static com.superorbs.render.OrbPainter.*;
import com.superorbs.model.*;
import java.awt.*;
import java.awt.image.*;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import static com.superorbs.Failsafe.*;
import static java.awt.RenderingHints.*;
import static java.lang.Math.*;

/**
 * Draws one status orb as a bar, the Bars look's style A "Fine rails" (owner pick, 2026-12-12): a continuous fill from
 * the bottom (upright bars) or the left (flat bars), the game's exact number in the middle, and a slim timing rail on
 * the outer side showing what the ring shows in the other looks (hitpoint regeneration, prayer drain, the run and
 * special attack timers). No symbols above the bars; the game's icon only with "Show orb icons".
 *
 * <p>The same state as the rings ({@link OrbState}): the fill is {@code level}, the rail {@code fraction}, the fill
 * colour {@link OrbPainter#discColour} (poison, venom, disease, low flash, dimming), the warning rim
 * {@code breathing}. The prayer bar dims with the orb's "Dim when switched off" and lights up with a thin edge glow
 * while a prayer is in use ({@code lit}). The outer lanes run along the inside of the bar; the flick dot and the trainer
 * are ring-only.
 */
public final class BarPainter
{
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(BarPainter.class);
	private static final BasicStroke PIXEL_STROKE = new BasicStroke(1f);
	private static final Color COST_MARK = new Color(0xF2, 0xF2, 0xF2, 0xD9);
	/** How strongly the prayer bar's glow shows while a prayer is on (the hover glow uses 0.72 and 1). */
	static final float LIT_GLOW_ALPHA = 0.85f;

	private BarPainter()
	{
	}

	/**
	 * Paints the bar whose face is {@code face} (in the graphics' coordinates). The fill and the number are the bar:
	 * when either fails the rest still draws, and the failure is raised at the end (R2), as {@link OrbPainter} does.
	 */
	public static void paint(Graphics2D g, OrbState s, Rectangle face, double scale, long nowMs, boolean reducedMotion,
		boolean coveredVeil)
	{
		g.setRenderingHint(KEY_ANTIALIASING, VALUE_ANTIALIAS_OFF);
		g.setRenderingHint(KEY_TEXT_ANTIALIASING, VALUE_TEXT_ANTIALIAS_OFF);
		g.setRenderingHint(KEY_FRACTIONALMETRICS, VALUE_FRACTIONALMETRICS_OFF);
		g.setStroke(PIXEL_STROKE);
		g.setComposite(AlphaComposite.SrcOver);
		var body = body(s, face, scale);
		int o = s.rim == RimStyle.NONE ? 0 : outline(scale);
		RuntimeException essential = null;
		try
		{
			force("paint.rim");
			paintRim(g, s, face, scale, nowMs, reducedMotion);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.rim", e);
		}
		try
		{
			if (s.lit && s.orb == Orb.PRAYER)
			{
				paintGlow(g, s, face, scale, LIT_GLOW_ALPHA, glowSpread(face.getSize(), scale));
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.halo", e);
		}
		try
		{
			force("paint.fill");
			paintBody(g, s, body, o);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.fill", e);
			essential = e instanceof RuntimeException ? (RuntimeException) e : new IllegalStateException(e);
		}
		try
		{
			force("paint.layers");
			paintDoseGhost(g, s, body, o);
			paintRail(g, s, face, scale);
			paintLane(g, s, body, o, scale);
			paintCostMark(g, s, body, o);
			paintFlickLine(g, s, body, scale, o);
		}
		catch (RuntimeException | LinkageError e)
		{
			report(LOG, "paint.layers", e);
		}
		if (s.icon != null)
		{
			try
			{
				force("paint.icon");
				paintIcon(g, s, body, o);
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
				paintCoveredVeil(g, body, scale);
			}
			catch (RuntimeException | LinkageError e)
			{
				report(LOG, "the hover cue", e);
			}
		}
		fade(g, s);
		try
		{
			force("paint.text");
			paintText(g, s, body, scale, o);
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

	/**
	 * The share of the body that is filled, as the round fill does it (warnings and the armed special fill it all).
	 * "Run ring: None" leaves out the rail only: a bar has no solid border to show instead of its fill.
	 */
	static double fillLevel(OrbState s)
	{
		if (s.flashBright || s.armedHalo)
			return 1;
		double l = s.level;
		return Double.isNaN(l) ? 0 : max(0, min(1, l));
	}

	/** The body inside its outline. */
	private static Rectangle inside(Rectangle body, int o)
	{
		return new Rectangle(body.x + o, body.y + o, max(0, body.width - 2 * o), max(0, body.height - 2 * o));
	}

	/** The filled part of the body (inside its outline): from the bottom of an upright bar, from the left of a flat one. */
	public static Rectangle fillRect(OrbState s, Rectangle body, int o)
	{
		var inside = inside(body, o);
		double level = fillLevel(s);
		if (vertical(s))
		{
			int h = (int) round(level * inside.height);
			return new Rectangle(inside.x, inside.y + inside.height - h, inside.width, h);
		}
		int w = (int) round(level * inside.width);
		return new Rectangle(inside.x, inside.y, w, inside.height);
	}

	private static void paintBody(Graphics2D g, OrbState s, Rectangle body, int o)
	{
		if (o > 0)
		{
			g.setColor(s.rim == RimStyle.SILVER ? SILVER_OUTLINE : OUTLINE);
			g.fillRect(body.x, body.y, body.width, o);
			g.fillRect(body.x, body.y + body.height - o, body.width, o);
			g.fillRect(body.x, body.y + o, o, body.height - 2 * o);
			g.fillRect(body.x + body.width - o, body.y + o, o, body.height - 2 * o);
		}
		g.setColor(emptyColour(s));
		g.fillRect(body.x + o, body.y + o, body.width - 2 * o, body.height - 2 * o);
		var fill = fillRect(s, body, o);
		if (fill.width > 0 && fill.height > 0)
		{
			g.setColor(discColour(s));
			g.fillRect(fill.x, fill.y, fill.width, fill.height);
		}
	}

	/** The timing rail: its dark track and the ring's progress along it, from the same end as the fill. */
	private static void paintRail(Graphics2D g, OrbState s, Rectangle face, double scale)
	{
		var rail = rail(s, face, scale);
		if (rail == null)
			return;
		g.setColor(Color.BLACK);
		g.fillRect(rail.x, rail.y, rail.width, rail.height);
		int edge = outline(scale);
		rail.grow(-edge, -edge);
		if (s.railGap == 0)
		{
			switch (side(s))
			{
			case RIGHT:
				rail.x -= edge;
				rail.width += edge;
				break;
			case LEFT:
				rail.width += edge;
				break;
			case BOTTOM:
				rail.y -= edge;
				rail.height += edge;
				break;
			case TOP:
				rail.height += edge;
				break;
			}
		}
		var track = s.customRing ? mix(s.ringColour, Color.BLACK, 0.70) : Palette.TRACK;
		g.setColor(track);
		g.fillRect(rail.x, rail.y, rail.width, rail.height);
		double f = Double.isNaN(s.fraction) ? 0 : max(0, min(1, s.fraction));
		var ring = s.dimmed ? mix(s.ringColour, Color.BLACK, 0.45) : s.ringColour;
		g.setColor(new Color(ring.getRGB() | 0xFF000000));
		if (rail.height > rail.width)
		{
			// an upright rail fills from the bottom, a flat one from the left (as the fills do)
			int h = (int) round(f * rail.height);
			g.fillRect(rail.x, rail.y + rail.height - h, rail.width, h);
		}
		else
		{
			int w = (int) round(f * rail.width);
			g.fillRect(rail.x, rail.y, w, rail.height);
		}
		if (s.costNotch.isPresent())
			paintMark(g, rail, rail.height > rail.width, edge, s.costNotch.getAsDouble());
	}

	/**
	 * The prayer flick line on a bar (owner, live 2026-12-12): the ring's line, from the same state (colour, tick phase),
	 * as a thin line across the bar that sweeps along it over the tick, from the end the fill starts at, with the ring's
	 * timing (core RuneLite PrayerFlickOverlay's cosine sweep, BSD 2-Clause) and a near-black edge each side.
	 */
	private static void paintFlickLine(Graphics2D g, OrbState s, Rectangle body, double scale, int o)
	{
		if (!flickLineActive(s))
			return;
		double t = min(s.flickLineProgress, 1.0);
		double p = (1 - cos(PI * t)) / 2;
		int w = max(1, outline(scale));
		var in = inside(body, o);
		if (in.width <= 0 || in.height <= 0)
			return;
		var line = new Color(s.flickLineColour.getRGB() | 0xFF000000, true);
		g.setComposite(AlphaComposite.SrcOver);
		if (vertical(s))
		{
			int y = in.y + in.height - (int) round(p * in.height);
			y = max(in.y, min(in.y + in.height - w, y));
			g.setColor(FLICK_EDGE);
			if (y - 1 >= in.y)
				g.fillRect(in.x, y - 1, in.width, 1);
			if (y + w < in.y + in.height)
				g.fillRect(in.x, y + w, in.width, 1);
			g.setColor(line);
			g.fillRect(in.x, y, in.width, w);
		}
		else
		{
			int x = in.x + (int) round(p * in.width) - w / 2;
			x = max(in.x, min(in.x + in.width - w, x));
			g.setColor(FLICK_EDGE);
			if (x - 1 >= in.x)
				g.fillRect(x - 1, in.y, 1, in.height);
			if (x + w < in.x + in.width)
				g.fillRect(x + w, in.y, 1, in.height);
			g.setColor(line);
			g.fillRect(x, in.y, w, in.height);
		}
	}

	/** Settings audit 2026-12-12: the dose ghost on a bar, as on the ring (a faint band up to one dose, a light top). */
	private static void paintDoseGhost(Graphics2D g, OrbState s, Rectangle body, int o)
	{
		boolean restore = !Double.isNaN(s.restoreFrom);
		if (!s.ghostLevel.isPresent() || !restore && s.flashBright)
			return;
		double gl = max(0, min(1, s.ghostLevel.getAsDouble()));
		double lv = restore ? s.restoreFrom : fillLevel(s);
		if (gl <= lv)
			return;
		var in = inside(body, o);
		if (in.width <= 0 || in.height <= 0)
			return;
		int line = max(1, o);
		var band = restore ? restoreColour(s) : s.dimmed ? GHOST_BAND_DIM : GHOST_BAND;
		var top = restore ? RESTORE_LINE : s.dimmed ? GHOST_LINE_DIM : GHOST_LINE;
		if (vertical(s))
		{
			int from = in.y + in.height - (int) round(lv * in.height);
			int to = in.y + in.height - (int) round(gl * in.height);
			if (from <= to)
				return;
			g.setColor(band);
			g.fillRect(in.x, to, in.width, from - to);
			g.setColor(top);
			g.fillRect(in.x, to, in.width, min(line, from - to));
		}
		else
		{
			int from = in.x + (int) round(lv * in.width);
			int to = in.x + (int) round(gl * in.width);
			if (to <= from)
				return;
			g.setColor(band);
			g.fillRect(from, in.y, to - from, in.height);
			g.setColor(top);
			g.fillRect(to - min(line, to - from), in.y, min(line, to - from), in.height);
		}
	}

	private static final Color GHOST_BAND = new Color(255, 255, 255, 56);
	private static final Color GHOST_LINE = new Color(255, 255, 255, 150);
	private static final Color GHOST_BAND_DIM = new Color(255, 255, 255, (int) round(56 * 0.55));
	private static final Color GHOST_LINE_DIM = new Color(255, 255, 255, (int) round(150 * 0.55));
	/** Settings audit 2026-12-12: the special attack cost mark ("specNotch") on a bar, as the cost notch is drawn. */
	private static void paintCostMark(Graphics2D g, OrbState s, Rectangle body, int o)
	{
		if (!s.costMark.isPresent())
			return;
		paintMark(g, inside(body, o), vertical(s), max(1, o), s.costMark.getAsDouble());
	}

	/**
	 * Settings audit 2026-12-12: the outer lane timer (poison hit, regen potion) on a bar: a thin line along the inside
	 * of the body's long edge away from the rail, growing from the end the fill starts at, in the ring's lane colour. Inside
	 * the face, so a bar touching this one is never painted on.
	 */
	private static void paintLane(Graphics2D g, OrbState s, Rectangle body, int o, double scale)
	{
		if (s.lane == null || s.lane == Lane.NONE)
			return;
		double p = Double.isNaN(s.laneProgress) ? 0 : max(0, min(1, s.laneProgress));
		if (p <= 0)
			return;
		var c = s.lane == Lane.REGEN_POTION ? REGEN_CUE : s.discColour;
		int w = trackWidth(scale);
		var in = inside(body, o);
		if (in.width <= w || in.height <= w)
			return;
		g.setColor(new Color(c.getRGB() | 0xFF000000));
		// along the long side away from the rail (the right of an upright bar, the top of a flat one, unless the rail
		// is there)
		var rail = side(s);
		if (vertical(s))
		{
			int h = (int) round(p * in.height);
			int x = rail == RailSide.RIGHT ? in.x : in.x + in.width - w;
			g.fillRect(x, in.y + in.height - h, w, h);
		}
		else
		{
			int len = (int) round(p * in.width);
			int y = rail == RailSide.TOP ? in.y + in.height - w : in.y;
			g.fillRect(in.x, y, len, w);
		}
	}

	/** A mark {@code t} pixels thick across this fill or rail at {@code level} of its length. */
	private static void paintMark(Graphics2D g, Rectangle in, boolean up, int t, double level)
	{
		double f = max(0, min(1, level));
		g.setColor(COST_MARK);
		if (up)
			g.fillRect(in.x, in.y + min(in.height - (int) round(f * in.height), in.height - t), in.width, t);
		else
			g.fillRect(in.x + min((int) round(f * in.width), in.width - t), in.y, t, in.height);
	}

	/** The low warning (and the regen-potion reminder): a breathing band just outside the face, as the rings' rim. */
	private static void paintRim(Graphics2D g, OrbState s, Rectangle face, double scale, long nowMs, boolean reducedMotion)
	{
		if (s.breathing == OrbState.Breathing.NONE)
			return;
		int band = max(1, min(margin(face.getSize()) - 1, (int) round(2 * scale) + 1));
		g.setColor(new Color(rimColour(s, nowMs, reducedMotion), true));
		int x0 = face.x - band;
		int y0 = face.y - band;
		int w = face.width + 2 * band;
		int h = face.height + 2 * band;
		g.fillRect(x0, y0, w, band);
		g.fillRect(x0, face.y + face.height, w, band);
		g.fillRect(x0, face.y, band, face.height);
		g.fillRect(face.x + face.width, face.y, band, face.height);
	}

	private static void paintIcon(Graphics2D g, OrbState s, Rectangle body, int o)
	{
		var at = iconBounds(s, body, o);
		if (at.height < min(10, s.icon.getHeight()))
			return; // shrunk to a speck: the number alone reads better
		var ig = (Graphics2D) g.create();
		try
		{
			ig.clip(inside(body, o));
			if (s.dimmed)
				ig.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, ICON_DIM_ALPHA));
			ig.drawImage(s.icon, at.x, at.y, at.width, at.height, null);
		}
		finally
		{
			ig.dispose();
		}
	}

	/**
	 * Where the game's icon goes: in the middle of the body (behind the number), or with "Inside at the top" at the top
	 * of an upright bar or the left end of a flat one, one outline in from the edge. A flat bar thinner than the
	 * icon is tall, or a turned bar thinner than it is wide, makes it smaller, never cut off.
	 */
	public static Rectangle iconBounds(OrbState s, Rectangle body, int o)
	{
		double fit = min(1, (body.height - 2.0 * o) / s.icon.getHeight());
		if (s.turned && vertical(s))
			fit = min(fit, (body.width - 2.0 * o) / s.icon.getWidth()); // run's and special attack's icons are the wide ones
		int w = max(1, (int) round(s.icon.getWidth() * fit));
		int h = max(1, (int) round(s.icon.getHeight() * fit));
		int inset = o + max(1, o);
		int y = body.y + (body.height - h + 1) / 2;
		if (!s.iconTop)
		{
			return new Rectangle((int) round(body.getCenterX()) - w / 2, y, w, h);
		}
		if (vertical(s))
			return new Rectangle((int) round(body.getCenterX()) - w / 2, body.y + inset, w, h);
		return new Rectangle(body.x + inset, y, w, h);
	}

	/** Hover level 3: another interface is over the bar: veiled dark, under the number. */
	private static void paintCoveredVeil(Graphics2D graphics, Rectangle body, double scale)
	{
		var g = (Graphics2D) graphics.create();
		try
		{
			g.clip(body);
			g.setColor(new Color(0, 0, 0, 150));
			// dark only: no cross (it read as an unknown "X icon", tester 2026-12-12)
			g.fillRect(body.x, body.y, body.width, body.height);
		}
		finally
		{
			g.dispose();
		}
	}

	/** The number (and in an upright bar the second line beneath it, when both fit) in the middle of the body. */
	private static void paintText(Graphics2D g, OrbState s, Rectangle body, double scale, int o)
	{
		if (s.text.isEmpty())
			return;
		Font font = gameFont(scale);
		int m = max(1, (int) floor(scale + 1e-9));
		int shadow = max(1, outline(scale));
		g.setFont(font);
		var bg = behindNumber(s);
		boolean dim = s.dimmed;
		var c1 = mix(bg, s.textColour, dim ? 0.80 : 1.0);
		var c2 = mix(bg, Color.WHITE, (dim ? 0.80 : 1.0) * 0.9);
		var text = s.text;
		var b1 = shapedBounds(font, text);
		if (!vertical(s) && s.orb != Orb.SPEC && !s.secondLine.isEmpty())
		{
			// a flat bar has no room under its number: the time goes beside it, when both fit
			var both = shapedBounds(font, text + "  " + s.secondLine);
			if (both.width + 2 <= inside(body, o).width)
			{
				text += "  " + s.secondLine;
				b1 = both;
			}
		}
		int cx = (int) round(body.getCenterX());
		int cy = (int) round(body.getCenterY());
		int gap = shadow + 1;
		boolean two = false;
		Rectangle b2 = null;
		if (!s.secondLine.isEmpty() && vertical(s))
		{
			b2 = shapedBounds(font, s.secondLine);
			int total = b1.height + gap + b2.height + 2 * m;
			two = total <= body.height - 2 * o && max(b1.width, b2.width) + 2 * m <= body.width - 2 * o;
		}
		boolean contrast = contrast(s);
		if (two)
		{
			int total = b1.height + gap + b2.height;
			int top = cy - total / 2;
			drawText(g, s.text, cx, top - b1.y, m, c1, true, contrast);
			drawText(g, s.secondLine, cx, top + b1.height + gap - b2.y, m, c2, true, contrast);
		}
		else
		{
			if (text.equals(s.text))
			{
				font = numberFont(s, scale, d -> d.width + 2 <= body.width && d.height <= body.height);
				m = font == g.getFont() ? m : multiple(font);
				g.setFont(font);
				b1 = shapedBounds(font, text);
			}
			int top = cy - b1.height / 2;
			// the digits fit: their outline stops at the bar's rim instead of biting into it (a thin bar's number overlaps it all)
			var clip = g.getClip();
			var in = inside(body, o);
			if (b1.height <= in.height && b1.width + 2 <= in.width)
				g.clip(in);
			drawText(g, text, cx, top - b1.y, m, c1, true, contrast);
			g.setClip(clip);
		}
	}

	/** Where the number is drawn (its glyph box, outline excluded), in the same coordinates as the face. */
	public static Rectangle numberBounds(OrbState s, Rectangle face, double scale)
	{
		var body = body(s, face, scale);
		var b1 = shapedBounds(gameFont(scale), s.text);
		int cx = (int) round(body.getCenterX());
		int cy = (int) round(body.getCenterY());
		return new Rectangle(cx - b1.width / 2, cy - b1.height / 2, b1.width, b1.height);
	}

	// ---- the glows: the thin halo of paintHoverGlow, round a rectangle ----
	private static final Map<Long, BufferedImage> GLOWS = new ConcurrentHashMap<>();

	/**
	 * The hover cue round a bar: 1 = the mouse is on the bar, 2 = on the game's live spot (brighter). Drawn just
	 * outside the face, in the ring's colour (or the custom inner colour when only that one is set).
	 */
	public static void paintHoverGlow(Graphics2D graphics, OrbState s, Rectangle face, double scale, int level)
	{
		if (level <= 0 || level > 2)
			return;
		paintGlow(graphics, s, face, scale, level == 2 ? 1f : 0.72f, glowSpread(face.getSize(), scale));
	}

	private static void paintGlow(Graphics2D graphics, OrbState s, Rectangle around, double scale, float alpha, int spread)
	{
		var colour = s.customDisc && !s.customRing ? s.discColour : s.ringColour;
		int rgb = colour.getRGB() & 0xFFFFFF;
		long key = ((long) around.width << 48) | ((long) around.height << 36) | ((long) spread << 28) | rgb;
		var glow = GLOWS.get(key);
		if (glow == null)
		{
			if (GLOWS.size() >= 128)
				GLOWS.clear();
			glow = GLOWS.computeIfAbsent(key, k -> glow(around.width, around.height, spread, rgb));
		}
		var g = (Graphics2D) graphics.create();
		try
		{
			g.setComposite(AlphaComposite.SrcOver.derive(alpha));
			g.drawImage(glow, around.x - spread, around.y - spread, null);
		}
		finally
		{
			g.dispose();
		}
	}

	private static BufferedImage glow(int w, int h, int spread, int rgb)
	{
		int iw = w + 2 * spread;
		int ih = h + 2 * spread;
		var image = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
		var argb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		double sigma = spread / 1.9;
		for (int y = 0; y < ih; y++)
		{
			double dy = max(0, max(spread - (y + 0.5), y + 0.5 - (spread + h)));
			for (int x = 0; x < iw; x++)
			{
				double dx = max(0, max(spread - (x + 0.5), x + 0.5 - (spread + w)));
				double distance = hypot(dx, dy);
				if (distance > 0 && distance <= spread)
				{
					double fade = min(1, (spread - distance) / (spread / 6.0));
					int alpha = (int) round(130 * fade * exp(-0.5 * (distance / sigma) * (distance / sigma)));
					argb[y * iw + x] = (alpha << 24) | rgb;
				}
			}
		}
		return image;
	}
}
