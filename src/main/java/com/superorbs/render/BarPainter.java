package com.superorbs.render;

import com.superorbs.Failsafe;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import com.superorbs.model.RimStyle;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import static com.superorbs.render.BarGeometry.*;
import static com.superorbs.render.OrbPainter.*;
import com.superorbs.model.*;
import java.awt.*;
import java.awt.image.*;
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
 * while a prayer is in use ({@code lit}). Ring-only extras (flick line and dot, trainer, dose ghost, outer lanes) are
 * not drawn on bars.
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
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
		g.setStroke(PIXEL_STROKE);
		g.setComposite(AlphaComposite.SrcOver);
		Rectangle body = BarGeometry.body(s.orb, face, scale);
		int o = s.rim == RimStyle.NONE ? 0 : OrbPainter.outline(scale);
		RuntimeException essential = null;
		try
		{
			Failsafe.force("paint.rim");
			paintRim(g, s, face, scale, nowMs, reducedMotion);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.rim", e);
		}
		try
		{
			if (s.lit && s.orb == Orb.PRAYER)
			{
				paintGlow(g, s, body, scale, LIT_GLOW_ALPHA, BarGeometry.glowSpread(face.getSize(), scale));
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.halo", e);
		}
		try
		{
			Failsafe.force("paint.fill");
			paintBody(g, s, body, o);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.fill", e);
			essential = e instanceof RuntimeException ? (RuntimeException) e : new IllegalStateException(e);
		}
		try
		{
			Failsafe.force("paint.layers");
			paintDoseGhost(g, s, body, o);
			paintRail(g, s, face, scale);
			paintLane(g, s, body, o, scale);
			paintCostNotch(g, s, body, o);
			paintCostMark(g, s, body, o);
			paintFlickLine(g, s, body, scale, o);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "paint.layers", e);
		}
		if (s.icon != null)
		{
			try
			{
				Failsafe.force("paint.icon");
				paintIcon(g, s, body, o);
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
				paintCoveredVeil(g, body, scale);
			}
			catch (RuntimeException | LinkageError e)
			{
				Failsafe.report(LOG, "the hover cue", e);
			}
		}
		try
		{
			Failsafe.force("paint.text");
			paintText(g, s, body, scale, o);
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

	/** The share of the body that is filled, as the round fill does it (warnings and the armed special fill it all). */
	static double fillLevel(OrbState s)
	{
		if (s.solidBorder)
		{
			return 0;
		}
		if (s.flashBright || s.armedHalo)
		{
			return 1;
		}
		double l = s.level;
		return Double.isNaN(l) ? 0 : Math.max(0, Math.min(1, l));
	}

	/** The filled part of the body (inside its outline): from the bottom of an upright bar, from the left of a flat one. */
	public static Rectangle fillRect(OrbState s, Rectangle body, int o)
	{
		Rectangle inside = new Rectangle(body.x + o, body.y + o, Math.max(0, body.width - 2 * o),
			Math.max(0, body.height - 2 * o));
		double level = fillLevel(s);
		if (BarGeometry.vertical(s.orb))
		{
			int h = (int) Math.round(level * inside.height);
			return new Rectangle(inside.x, inside.y + inside.height - h, inside.width, h);
		}
		int w = (int) Math.round(level * inside.width);
		return new Rectangle(inside.x, inside.y, w, inside.height);
	}

	private static void paintBody(Graphics2D g, OrbState s, Rectangle body, int o)
	{
		if (o > 0)
		{
			g.setColor(s.rim == RimStyle.SILVER ? OrbPainter.SILVER_OUTLINE : OrbPainter.OUTLINE);
			g.fillRect(body.x, body.y, body.width, o);
			g.fillRect(body.x, body.y + body.height - o, body.width, o);
			g.fillRect(body.x, body.y + o, o, body.height - 2 * o);
			g.fillRect(body.x + body.width - o, body.y + o, o, body.height - 2 * o);
		}
		g.setColor(OrbPainter.emptyColour(s));
		g.fillRect(body.x + o, body.y + o, body.width - 2 * o, body.height - 2 * o);
		Rectangle fill = fillRect(s, body, o);
		if (fill.width > 0 && fill.height > 0)
		{
			g.setColor(OrbPainter.discColour(s));
			g.fillRect(fill.x, fill.y, fill.width, fill.height);
		}
	}

	/** The timing rail: its dark track and the ring's progress along it, from the same end as the fill. */
	private static void paintRail(Graphics2D g, OrbState s, Rectangle face, double scale)
	{
		Rectangle rail = BarGeometry.rail(s.orb, face, scale);
		if (rail == null || s.solidBorder)
		{
			return;
		}
		Color track = s.customRing ? OrbPainter.mix(s.ringColour, Color.BLACK, 0.70) : Palette.TRACK;
		g.setColor(track);
		g.fillRect(rail.x, rail.y, rail.width, rail.height);
		double f = Double.isNaN(s.fraction) ? 0 : Math.max(0, Math.min(1, s.fraction));
		Color ring = s.dimmed ? OrbPainter.mix(s.ringColour, Color.BLACK, 0.45) : s.ringColour;
		g.setColor(new Color(ring.getRGB() | 0xFF000000));
		if (BarGeometry.vertical(s.orb))
		{
			int h = (int) Math.round(f * rail.height);
			g.fillRect(rail.x, rail.y + rail.height - h, rail.width, h);
		}
		else
		{
			int w = (int) Math.round(f * rail.width);
			g.fillRect(rail.x, rail.y, w, rail.height);
		}
	}

	/**
	 * The prayer flick line on a bar (owner, live 2026-12-12): the ring's line, from the same state (colour, tick phase),
	 * as a thin line across the bar that sweeps along it over the tick, from the end the fill starts at, with the ring's
	 * timing (core RuneLite PrayerFlickOverlay's cosine sweep, BSD 2-Clause) and a near-black edge each side.
	 */
	private static void paintFlickLine(Graphics2D g, OrbState s, Rectangle body, double scale, int o)
	{
		if (!OrbPainter.flickLineActive(s))
		{
			return;
		}
		double t = Math.min(s.flickLineProgress, 1.0);
		double p = (1 - Math.cos(Math.PI * t)) / 2;
		int w = Math.max(1, OrbPainter.outline(scale));
		Rectangle in = new Rectangle(body.x + o, body.y + o, body.width - 2 * o, body.height - 2 * o);
		if (in.width <= 0 || in.height <= 0)
		{
			return;
		}
		Color line = new Color(s.flickLineColour.getRGB() | 0xFF000000, true);
		g.setComposite(AlphaComposite.SrcOver);
		if (BarGeometry.vertical(s.orb))
		{
			int y = in.y + in.height - (int) Math.round(p * in.height);
			y = Math.max(in.y, Math.min(in.y + in.height - w, y));
			g.setColor(OrbPainter.FLICK_EDGE);
			if (y - 1 >= in.y)
			{
				g.fillRect(in.x, y - 1, in.width, 1);
			}
			if (y + w < in.y + in.height)
			{
				g.fillRect(in.x, y + w, in.width, 1);
			}
			g.setColor(line);
			g.fillRect(in.x, y, in.width, w);
		}
		else
		{
			int x = in.x + (int) Math.round(p * in.width) - w / 2;
			x = Math.max(in.x, Math.min(in.x + in.width - w, x));
			g.setColor(OrbPainter.FLICK_EDGE);
			if (x - 1 >= in.x)
			{
				g.fillRect(x - 1, in.y, 1, in.height);
			}
			if (x + w < in.x + in.width)
			{
				g.fillRect(x + w, in.y, 1, in.height);
			}
			g.setColor(line);
			g.fillRect(x, in.y, w, in.height);
		}
	}

	/** Settings audit 2026-12-12: the dose ghost on a bar, as on the ring (a faint band up to one dose, a light top). */
	private static void paintDoseGhost(Graphics2D g, OrbState s, Rectangle body, int o)
	{
		if (!s.ghostLevel.isPresent() || s.flashBright)
		{
			return;
		}
		double gl = Math.max(0, Math.min(1, s.ghostLevel.getAsDouble()));
		double lv = fillLevel(s);
		if (gl <= lv)
		{
			return;
		}
		Rectangle in = new Rectangle(body.x + o, body.y + o, body.width - 2 * o, body.height - 2 * o);
		if (in.width <= 0 || in.height <= 0)
		{
			return;
		}
		int line = Math.max(1, o);
		Color band = s.dimmed ? GHOST_BAND_DIM : GHOST_BAND;
		Color top = s.dimmed ? GHOST_LINE_DIM : GHOST_LINE;
		if (BarGeometry.vertical(s.orb))
		{
			int from = in.y + in.height - (int) Math.round(lv * in.height);
			int to = in.y + in.height - (int) Math.round(gl * in.height);
			if (from <= to)
			{
				return;
			}
			g.setColor(band);
			g.fillRect(in.x, to, in.width, from - to);
			g.setColor(top);
			g.fillRect(in.x, to, in.width, Math.min(line, from - to));
		}
		else
		{
			int from = in.x + (int) Math.round(lv * in.width);
			int to = in.x + (int) Math.round(gl * in.width);
			if (to <= from)
			{
				return;
			}
			g.setColor(band);
			g.fillRect(from, in.y, to - from, in.height);
			g.setColor(top);
			g.fillRect(to - Math.min(line, to - from), in.y, Math.min(line, to - from), in.height);
		}
	}

	private static final Color GHOST_BAND = new Color(255, 255, 255, 56);
	private static final Color GHOST_LINE = new Color(255, 255, 255, 150);
	private static final Color GHOST_BAND_DIM = new Color(255, 255, 255, (int) Math.round(56 * 0.55));
	private static final Color GHOST_LINE_DIM = new Color(255, 255, 255, (int) Math.round(150 * 0.55));

	/** Settings audit 2026-12-12: the special attack cost mark ("specNotch") on a bar, as the cost notch is drawn. */
	private static void paintCostMark(Graphics2D g, OrbState s, Rectangle body, int o)
	{
		if (!s.costMark.isPresent())
		{
			return;
		}
		paintMark(g, s, body, o, s.costMark.getAsDouble());
	}

	/**
	 * Settings audit 2026-12-12: the outer lane timer (poison hit, regen potion) on a bar: a thin line along the inside
	 * of the body's edge away from the rail, growing from the end the fill starts at, in the ring's lane colour. Inside
	 * the face, so a bar touching this one is never painted on.
	 */
	private static void paintLane(Graphics2D g, OrbState s, Rectangle body, int o, double scale)
	{
		if (s.lane == null || s.lane == com.superorbs.model.Lane.NONE)
		{
			return;
		}
		double p = Double.isNaN(s.laneProgress) ? 0 : Math.max(0, Math.min(1, s.laneProgress));
		if (p <= 0)
		{
			return;
		}
		Color c = s.lane == com.superorbs.model.Lane.REGEN_POTION ? OrbPainter.REGEN_CUE : s.discColour;
		int w = BarGeometry.railWidth(scale);
		Rectangle in = new Rectangle(body.x + o, body.y + o, body.width - 2 * o, body.height - 2 * o);
		if (in.width <= w || in.height <= w)
		{
			return;
		}
		g.setColor(new Color(c.getRGB() | 0xFF000000));
		if (BarGeometry.vertical(s.orb))
		{
			int h = (int) Math.round(p * in.height);
			g.fillRect(in.x + in.width - w, in.y + in.height - h, w, h);
		}
		else
		{
			int len = (int) Math.round(p * in.width);
			g.fillRect(in.x, in.y, len, w);
		}
	}

	/** The special attack cost: a mark across the bar where the energy for one attack ends. */
	private static void paintCostNotch(Graphics2D g, OrbState s, Rectangle body, int o)
	{
		if (!s.costNotch.isPresent())
		{
			return;
		}
		paintMark(g, s, body, o, s.costNotch.getAsDouble());
	}

	/** A mark across the bar at {@code level} of its inside. */
	private static void paintMark(Graphics2D g, OrbState s, Rectangle body, int o, double level)
	{
		double f = Math.max(0, Math.min(1, level));
		int t = Math.max(1, o);
		g.setColor(COST_MARK);
		if (BarGeometry.vertical(s.orb))
		{
			int inner = body.height - 2 * o;
			int y = body.y + o + inner - (int) Math.round(f * inner);
			g.fillRect(body.x + o, Math.min(y, body.y + body.height - o - t), body.width - 2 * o, t);
		}
		else
		{
			int inner = body.width - 2 * o;
			int x = body.x + o + (int) Math.round(f * inner);
			g.fillRect(Math.min(x, body.x + body.width - o - t), body.y + o, t, body.height - 2 * o);
		}
	}

	/** The low warning (and the regen-potion reminder): a breathing band just outside the face, as the rings' rim. */
	private static void paintRim(Graphics2D g, OrbState s, Rectangle face, double scale, long nowMs, boolean reducedMotion)
	{
		if (s.breathing == OrbState.Breathing.NONE)
		{
			return;
		}
		double a = reducedMotion ? 0.40 : 0.375 - 0.175 * Math.cos(2 * Math.PI * nowMs / 1800.0);
		Color base = s.breathing == OrbState.Breathing.RED ? Palette.HP_LOW : Palette.HP_MID;
		if (s.breathing == OrbState.Breathing.SOFT)
		{
			base = OrbPainter.REGEN_CUE;
			a *= 0.7;
		}
		int band = Math.max(1, Math.min(BarGeometry.margin(face.getSize()) - 1, (int) Math.round(2 * scale) + 1));
		Color c = new Color(OrbPainter.argb(base, a), true);
		g.setColor(c);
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
		Rectangle at = iconBounds(s, body, o);
		Graphics2D ig = (Graphics2D) g.create();
		try
		{
			ig.clip(new Rectangle(body.x + o, body.y + o, body.width - 2 * o, body.height - 2 * o));
			if (s.dimmed)
			{
				ig.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, OrbPainter.ICON_DIM_ALPHA));
			}
			ig.drawImage(s.icon, at.x, at.y, null);
		}
		finally
		{
			ig.dispose();
		}
	}

	/**
	 * Where the game's icon goes: in the middle of the body (behind the number), or with "Inside at the top" at the top
	 * of an upright bar or the left end of a flat one, one outline in from the edge.
	 */
	public static Rectangle iconBounds(OrbState s, Rectangle body, int o)
	{
		int w = s.icon.getWidth();
		int h = s.icon.getHeight();
		int inset = o + Math.max(1, o);
		if (!s.iconTop)
		{
			return new Rectangle((int) Math.round(body.getCenterX()) - w / 2, (int) Math.round(body.getCenterY()) - h / 2, w, h);
		}
		if (BarGeometry.vertical(s.orb))
		{
			return new Rectangle((int) Math.round(body.getCenterX()) - w / 2, body.y + inset, w, h);
		}
		return new Rectangle(body.x + inset, (int) Math.round(body.getCenterY()) - h / 2, w, h);
	}

	/** Hover level 3: another interface is over the bar: veiled dark and crossed, under the number. */
	private static void paintCoveredVeil(Graphics2D graphics, Rectangle body, double scale)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			g.clip(body);
			g.setColor(new Color(0, 0, 0, 150));
			g.fillRect(body.x, body.y, body.width, body.height);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(new Color(255, 255, 255, 170));
			g.setStroke(new BasicStroke((float) Math.max(1.5, 2 * scale), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			int d = (int) Math.round(Math.min(body.width, body.height) * 0.4);
			int cx = (int) Math.round(body.getCenterX());
			int cy = (int) Math.round(body.getCenterY());
			g.drawLine(cx - d, cy - d, cx + d, cy + d);
			g.drawLine(cx - d, cy + d, cx + d, cy - d);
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
		{
			return;
		}
		Font font = OrbPainter.gameFont(scale);
		int m = Math.max(1, (int) Math.floor(scale + 1e-9));
		int shadow = Math.max(1, OrbPainter.outline(scale));
		g.setFont(font);
		Color bg = OrbPainter.behindNumber(s);
		boolean dim = s.dimmed;
		Color c1 = OrbPainter.mix(bg, s.textColour, dim ? 0.80 : 1.0);
		Color c2 = OrbPainter.mix(bg, Color.WHITE, (dim ? 0.80 : 1.0) * 0.9);
		Rectangle b1 = OrbPainter.shapedBounds(font, s.text);
		int cx = (int) Math.round(body.getCenterX());
		int cy = (int) Math.round(body.getCenterY());
		int gap = shadow + 1;
		boolean two = false;
		Rectangle b2 = null;
		if (!s.secondLine.isEmpty() && BarGeometry.vertical(s.orb))
		{
			b2 = OrbPainter.shapedBounds(font, s.secondLine);
			int total = b1.height + gap + b2.height + 2 * m;
			two = total <= body.height - 2 * o && Math.max(b1.width, b2.width) + 2 * m <= body.width - 2 * o;
		}
		boolean contrast = OrbPainter.contrast(s);
		if (two)
		{
			int total = b1.height + gap + b2.height;
			int top = cy - total / 2;
			OrbPainter.drawText(g, s.text, cx, top - b1.y, shadow, m, c1, true, contrast);
			OrbPainter.drawText(g, s.secondLine, cx, top + b1.height + gap - b2.y, shadow, m, c2, true, contrast);
		}
		else
		{
			int top = cy - b1.height / 2;
			OrbPainter.drawText(g, s.text, cx, top - b1.y, shadow, m, c1, true, contrast);
		}
	}

	/** Where the number is drawn (its glyph box, outline excluded), in the same coordinates as the face. */
	public static Rectangle numberBounds(OrbState s, Rectangle face, double scale)
	{
		Rectangle body = BarGeometry.body(s.orb, face, scale);
		Rectangle b1 = OrbPainter.shapedBounds(OrbPainter.gameFont(scale), s.text);
		int cx = (int) Math.round(body.getCenterX());
		int cy = (int) Math.round(body.getCenterY());
		return new Rectangle(cx - b1.width / 2, cy - b1.height / 2, b1.width, b1.height);
	}

	// ---- the glows: the thin halo of OrbPainter.paintHoverGlow, round a rectangle ----

	private static final Map<Long, BufferedImage> GLOWS = new ConcurrentHashMap<>();

	/**
	 * The hover cue round a bar: 1 = the mouse is on the bar, 2 = on the game's live spot (brighter). Drawn just
	 * outside the face, in the ring's colour (or the custom inner colour when only that one is set).
	 */
	public static void paintHoverGlow(Graphics2D graphics, OrbState s, Rectangle face, double scale, int level)
	{
		if (level <= 0 || level > 2)
		{
			return;
		}
		paintGlow(graphics, s, face, scale, level == 2 ? 1f : 0.72f, BarGeometry.glowSpread(face.getSize(), scale));
	}

	private static void paintGlow(Graphics2D graphics, OrbState s, Rectangle around, double scale, float alpha, int spread)
	{
		Color colour = s.customDisc && !s.customRing ? s.discColour : s.ringColour;
		int rgb = colour.getRGB() & 0xFFFFFF;
		long key = ((long) around.width << 48) | ((long) around.height << 36) | ((long) spread << 28) | rgb;
		BufferedImage glow = GLOWS.get(key);
		if (glow == null)
		{
			if (GLOWS.size() >= 128)
			{
				GLOWS.clear();
			}
			glow = GLOWS.computeIfAbsent(key, k -> glow(around.width, around.height, spread, rgb));
		}
		Graphics2D g = (Graphics2D) graphics.create();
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
		BufferedImage image = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
		int[] argb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
		double sigma = spread / 1.9;
		for (int y = 0; y < ih; y++)
		{
			double dy = Math.max(0, Math.max(spread - (y + 0.5), y + 0.5 - (spread + h)));
			for (int x = 0; x < iw; x++)
			{
				double dx = Math.max(0, Math.max(spread - (x + 0.5), x + 0.5 - (spread + w)));
				double distance = Math.hypot(dx, dy);
				if (distance > 0 && distance <= spread)
				{
					double fade = Math.min(1, (spread - distance) / (spread / 6.0));
					int alpha = (int) Math.round(130 * fade * Math.exp(-0.5 * (distance / sigma) * (distance / sigma)));
					argb[y * iw + x] = (alpha << 24) | rgb;
				}
			}
		}
		return image;
	}
}
