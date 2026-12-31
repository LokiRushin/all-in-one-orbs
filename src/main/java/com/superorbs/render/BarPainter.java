package com.superorbs.render;

import static com.superorbs.render.BarGeometry.*;
import static com.superorbs.render.OrbPainter.*;
import com.superorbs.model.*;
import java.awt.*;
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
	/** How strongly the prayer bar's glow shows while a prayer is on (the hover glow uses 0.72 and 1). */
	static final float LIT_GLOW_ALPHA = 0.85f;

	private final Graphics2D g;
	private final OrbState s;
	private final Rectangle face, body;
	/** The body inside its outline: what the fill, the marks and the lines stay in. */
	private final Rectangle in;
	private final double scale;
	/** The breathing rim's colour at this moment. */
	private final int rimColour;
	/** The body's outline (0: none), and whether the bar fills upward. */
	private final int o;
	private final boolean up;

	private BarPainter(Graphics2D g, OrbState s, Rectangle face, double scale, long nowMs, boolean reducedMotion)
	{
		this.g = g;
		this.s = s;
		this.face = face;
		this.scale = scale;
		rimColour = rimColour(s, nowMs, reducedMotion);
		o = s.rim == RimStyle.NONE ? 0 : outline(scale);
		up = vertical(s);
		body = body(s, face, scale);
		in = inside(body, o);
	}

	/**
	 * Paints the bar whose face is {@code face} (in the graphics' coordinates). The fill and the number are the bar:
	 * when either fails the rest still draws, and the failure is raised at the end (R2), as {@link OrbPainter} does.
	 */
	public static void paint(Graphics2D g, OrbState s, Rectangle face, double scale, long nowMs, boolean reducedMotion,
		boolean coveredVeil)
	{
		crisp(g);
		var p = new BarPainter(g, s, face, scale, nowMs, reducedMotion);
		step("paint.rim", p, BarPainter::paintRim);
		if (s.lit && s.orb == Orb.PRAYER)
			step("paint.halo", p, bar -> paintGlow(bar.g, bar.s, bar.face, bar.scale, LIT_GLOW_ALPHA));
		var noFill = step("paint.fill", p, BarPainter::paintBody);
		step("paint.layers", p, BarPainter::paintLayers);
		if (s.icon != null)
			step("paint.icon", p, BarPainter::paintIcon);
		if (coveredVeil)
			step("the hover cue", p, bar -> bar.fill(VEIL, bar.body));
		fade(g, s);
		var noText = step("paint.text", p, BarPainter::paintText);
		if (noFill != null || noText != null)
			throw noFill != null ? noFill : noText;
	}

	private void paintLayers()
	{
		paintDoseGhost();
		paintRail();
		paintLane();
		if (s.costMark.isPresent())
			paintMark(in, up, max(1, o), s.costMark.getAsDouble()); // "specNotch", as the cost notch is drawn
		paintFlickLine();
	}

	private void fill(Color c, Rectangle r)
	{
		g.setColor(c);
		g.fillRect(r.x, r.y, r.width, r.height);
	}

	/** Fills a part of a fill, rail or line: {@code length} pixels from {@code from} on, counted from the bottom or the left. */
	private void fill(Color c, Rectangle of, boolean up, int from, int length)
	{
		g.setColor(c);
		if (up)
			g.fillRect(of.x, of.y + of.height - from - length, of.width, length);
		else
			g.fillRect(of.x + from, of.y, length, of.height);
	}

	private static int length(Rectangle of, boolean up)
	{
		return up ? of.height : of.width;
	}

	/**
	 * The share of the body that is filled, as the round fill does it (warnings and the armed special fill it all).
	 * "Run ring: None" leaves out the rail only: a bar has no solid border to show instead of its fill.
	 */
	static double fillLevel(OrbState s)
	{
		return s.flashBright || s.armedHalo ? 1 : clamp(s.level);
	}

	/** The body inside its outline. */
	private static Rectangle inside(Rectangle body, int o)
	{
		return new Rectangle(body.x + o, body.y + o, max(0, body.width - 2 * o), max(0, body.height - 2 * o));
	}

	private void paintBody()
	{
		g.setColor(s.rim == RimStyle.SILVER ? SILVER_OUTLINE : OUTLINE);
		border(g, body.x, body.y, body.width, body.height, o);
		fill(emptyColour(s), in);
		fill(discColour(s), in, up, 0, (int) round(fillLevel(s) * length(in, up)));
	}

	/** The timing rail: its dark track and the ring's progress along it, from the same end as the fill. */
	private void paintRail()
	{
		var rail = rail(s, face, scale);
		if (rail == null)
			return;
		fill(Color.BLACK, rail);
		int edge = outline(scale);
		rail.grow(-edge, -edge);
		if (s.railGap == 0)
			trim(rail, opposite(side(s)), -edge); // up to the body
		fill(s.customRing ? mix(s.ringColour, Color.BLACK, 0.70) : Palette.TRACK, rail);
		boolean upright = rail.height > rail.width;
		var ring = s.dimmed ? mix(s.ringColour, Color.BLACK, 0.45) : s.ringColour;
		fill(opaque(ring), rail, upright, 0, (int) round(clamp(s.fraction) * length(rail, upright)));
		if (s.costNotch.isPresent())
			paintMark(rail, upright, edge, s.costNotch.getAsDouble());
	}

	/**
	 * The prayer flick line on a bar (owner, live 2026-12-12): the ring's line, from the same state (colour, tick phase),
	 * as a thin line across the bar that sweeps along it over the tick, from the end the fill starts at, with the ring's
	 * timing (core RuneLite PrayerFlickOverlay's cosine sweep, BSD 2-Clause) and a near-black edge each side.
	 */
	private void paintFlickLine()
	{
		if (!flickLineActive(s) || in.isEmpty())
			return;
		double p = (1 - cos(PI * min(s.flickLineProgress, 1.0))) / 2;
		int w = outline(scale);
		int length = length(in, up);
		int from = max(0, min(length - w, (int) round(p * length) - (up ? w : w / 2)));
		int edge = max(0, from - 1);
		fill(FLICK_EDGE, in, up, edge, min(length, from + w + 1) - edge);
		fill(opaque(s.flickLineColour), in, up, from, w);
	}

	/** Settings audit 2026-12-12: the dose ghost on a bar, as on the ring (a faint band up to one dose, a light top). */
	private void paintDoseGhost()
	{
		boolean restore = !Double.isNaN(s.restoreFrom);
		if (!s.ghostLevel.isPresent() || !restore && s.flashBright)
			return;
		int length = length(in, up);
		int from = (int) round((restore ? s.restoreFrom : fillLevel(s)) * length);
		int to = (int) round(clamp(s.ghostLevel.getAsDouble()) * length);
		int edge = max(from, to - max(1, o));
		if (to <= from)
			return;
		fill(ghostColour(s, false), in, up, from, to - from);
		fill(ghostColour(s, true), in, up, edge, to - edge);
	}

	/**
	 * Settings audit 2026-12-12: the outer lane timer (poison hit, regen potion) on a bar: a thin line along the inside
	 * of the body's long edge away from the rail, growing from the end the fill starts at, in the ring's lane colour. Inside
	 * the face, so a bar touching this one is never painted on.
	 */
	private void paintLane()
	{
		int w = trackWidth(scale);
		if (s.lane == Lane.NONE || in.width <= w || in.height <= w)
			return;
		// along the long side away from the rail: the right of an upright bar, the top of a flat one, unless the rail is there
		var rail = side(s);
		var line = up ? strip(in, rail == RailSide.RIGHT ? RailSide.LEFT : RailSide.RIGHT, w)
			: strip(in, rail == RailSide.TOP ? RailSide.BOTTOM : RailSide.TOP, w);
		var c = s.lane == Lane.REGEN_POTION ? REGEN_CUE : s.discColour;
		fill(opaque(c), line, up, 0, (int) round(clamp(s.laneProgress) * length(in, up)));
	}

	/** A mark {@code t} pixels thick across this fill or rail at {@code level} of its length. */
	private void paintMark(Rectangle of, boolean up, int t, double level)
	{
		int at = (int) round(clamp(level) * length(of, up));
		fill(COST_MARK, of, up, up ? max(0, at - t) : min(at, of.width - t), t);
	}

	/** The low warning (and the regen-potion reminder): a breathing band just outside the face, as the rings' rim. */
	private void paintRim()
	{
		if (s.breathing == OrbState.Breathing.NONE)
			return;
		int band = max(1, min(margin(face.getSize()) - 1, (int) round(2 * scale) + 1));
		g.setColor(new Color(rimColour, true));
		border(g, face.x - band, face.y - band, face.width + 2 * band, face.height + 2 * band, band);
	}

	private void paintIcon()
	{
		var at = iconBounds(s, body, o);
		if (at.height < min(10, s.icon.getHeight()))
			return; // shrunk to a speck: the number alone reads better
		var ig = (Graphics2D) g.create();
		ig.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); // a thin bar shrinks it
		ig.clip(in);
		if (s.dimmed)
			ig.setComposite(AlphaComposite.SrcOver.derive(ICON_DIM_ALPHA));
		ig.drawImage(s.icon, at.x, at.y, at.width, at.height, null);
		ig.dispose();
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

	/** Where a text this wide has its middle: in the fill, or in the whole bar when it is wider than the fill. */
	private int middle(int width)
	{
		return (int) round((width + 2 * multiple(g.getFont()) > body.width ? face : body).getCenterX());
	}

	/** The number (and in an upright bar the second line beneath it, when both fit) in the middle of the body. */
	private void paintText()
	{
		if (s.text.isEmpty())
			return;
		var font = gameFont(scale);
		g.setFont(font);
		int cy = (int) round(body.getCenterY());
		var behind = behindNumber(s);
		var text = s.text;
		if (!s.secondLine.isEmpty() && up)
		{
			var b1 = shapedBounds(font, text);
			var b2 = shapedBounds(font, s.secondLine);
			int m = 2 * multiple(font);
			if (b1.height + lineGap(s, scale) + b2.height + m <= body.height - 2 * o && max(b1.width, b2.width) + m <= face.width + 4 * m) // it may reach over the sides as the number does
			{
				drawBoth(g, s, middle(max(b1.width, b2.width)), cy, scale, behind, true);
				return;
			}
		}
		else if (!s.secondLine.isEmpty() && s.orb != Orb.SPEC && shapedBounds(font, text + "  " + s.secondLine).width + 2 <= in.width)
		{
			text += "  " + s.secondLine; // a flat bar has no room under its number: the time goes beside it
		}
		if (text.equals(s.text))
			g.setFont(numberFont(s, scale, b -> b.width + 2 <= body.width && b.height <= body.height));
		var b = shapedBounds(g.getFont(), text);
		// the digits fit: their outline stops at the bar's rim instead of biting into it (a thin bar's number overlaps it all)
		var clip = g.getClip();
		if (b.height <= in.height && b.width + 2 <= in.width)
			g.clip(in);
		drawText(g, text, middle(b.width), cy - b.height / 2 - b.y, numberColour(s, behind), true, contrast(s, behind));
		g.setClip(clip);
	}
}
