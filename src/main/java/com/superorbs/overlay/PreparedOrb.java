package com.superorbs.overlay;

import com.superorbs.model.*;
import com.superorbs.render.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.Predicate;
import static com.superorbs.Failsafe.*;
import static com.superorbs.render.OrbPainter.*;

/** A client-thread raster. A failed or partial paint never becomes eligible for presentation. */
final class PreparedOrb
{
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(PreparedOrb.class);

	private final Orb orb;
	private final Predicate<Rectangle> labelRoom = this::labelFits;
	private BufferedImage image;
	private Graphics2D pixels;

	/** M9: client thread, after the overlay is gone: gives back the drawing surface (rebuilt if it is used again). */
	public void release()
	{
		if (pixels != null)
		{
			pixels.dispose();
			pixels = null;
		}
		image = null;
		lastState = null;
	}
	private int pad;
	/** A bar (the Bars look): its face size and where the face's top-left lies in the picture; null for an orb. */
	private java.awt.Dimension barFace;
	private java.awt.Point barInset;
	private java.awt.Dimension lastBarFace;
	private int x;
	private int y;
	private Rectangle label;
	private Map<Orb, Rectangle> plan;
	private OrbShape shape;
	private Map<Orb, Rectangle> lastLabelPlan;
	private OrbState lastState;
	private OrbState preparedState;
	private double lastScale;
	private boolean lastReducedMotion;
	private boolean lastLabelStrip;
	private int lastHover;
	/** The "Hover glow" setting as the last preparation read it. */
	private boolean glows = true;
	private boolean lastMarkSpot = true;
	private long readyFrame = -1;
	private long retryAt;
	private volatile long drawnFrame = -1;
	/** How many times the picture was painted (tests check that an unchanged orb reuses it). */
	int repaints;

	/** One of the orbs that stand and move as a group. */
	boolean group;

	PreparedOrb(Orb orb)
	{
		this.orb = orb;
	}

	long drawnFrame()
	{
		return drawnFrame;
	}

	Rectangle labelBounds(Rectangle disc, long frame)
	{
		if (drawnFrame != frame || disc == null || label == null)
			return null;
		var bounds = new Rectangle(label);
		bounds.translate(disc.x - faceNow.x, disc.y - faceNow.y);
		return bounds;
	}

	boolean prepare(long frame, OrbStateSource source, long now, double scale, boolean labelStrip,
		boolean reducedMotion, HoverSource hover, Map<Orb, Rectangle> plan)
	{
		readyFrame = -1;
		if (frame < retryAt)
			return false;
		var disc = plan.get(orb);
		if (disc == null)
			return false;
		var was = cuts;
		cuts = cuts(disc, plan);
		if (!java.util.Arrays.equals(was, cuts))
			lastState = null; // the picture holds the old cuts
		boolean painting = false;
		try
		{
			force("state");
			var state = source.state(orb, now);
			if (!state.isPresent())
				return false;
			painting = true;
			force("paint");
			var st = state.get();
			int hoverLevel = 0;
			boolean markSpot = true;
			try
			{
				hoverLevel = st.hidden ? 0 : hover.level(orb);
				markSpot = hover.marksLiveSpot(orb);
				glows = hover.glows();
				keepOut = hover.keepOut();
			}
			catch (RuntimeException | LinkageError failure)
			{
				report(LOG, "the hover cue", failure);
			}
			var bar = st.shape == OrbShape.BAR && !orb.isMapControl() ? disc.getSize() : null;
			boolean beside = st.numberPlace != NumberPlace.INSIDE && !st.hidden && !st.text.isEmpty();
			var labelPlan = !beside && (st.secondLine.isEmpty() || bar != null) ? null : plan;
			var room = beside ? hover.numberRoom() : null;
			// Fable review O6: with reduced motion the rim does not breathe (its alpha is fixed), so the picture is still
			boolean still = st.breathing == OrbState.Breathing.NONE || reducedMotion;
			if (still && lastScale == scale && lastHover == hoverLevel && lastMarkSpot == markSpot && lastReducedMotion == reducedMotion && lastLabelStrip == labelStrip && st.sameVisuals(lastState) && java.util.Objects.equals(labelPlan, lastLabelPlan) && java.util.Objects.equals(bar, lastBarFace) && java.util.Objects.equals(room, lastRoom) && !forcing())
			{
				readyFrame = frame;
				return true;
			}
			lastState = null;
			label = null;
			repaints++;
			pad = pad(scale);
			int width = 2 * pad;
			int height = width + (labelStrip ? labelStrip(scale) : 0);
			// room in the picture for a number beside the face; the face stays its middle
			int more = beside ? besideRoom(st, scale) : 0;
			pad += more;
			width += 2 * more;
			height += 2 * more;
			barFace = bar;
			if (bar != null)
			{
				var box = BarGeometry.box(bar, scale);
				barInset = BarGeometry.inset(bar, scale);
				barInset.translate(more, more);
				width = box.width + 2 * more;
				height = box.height + 2 * more;
			}
			if (image == null || image.getWidth() != width || image.getHeight() != height)
			{
				if (pixels != null)
					pixels.dispose();
				image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
				pixels = image.createGraphics();
			}
			pixels.setClip(null);
			pixels.setComposite(AlphaComposite.Clear);
			pixels.fillRect(0, 0, width, height);
			pixels.setComposite(AlphaComposite.SrcOver);
			x = disc.x + disc.width / 2 - pad;
			y = disc.y + disc.height / 2 - pad;
			this.plan = plan;
			shape = st.shape;
			faceNow = bar != null ? new Rectangle(barInset.x, barInset.y, bar.width, bar.height) : new Rectangle(pad - disc.width / 2, pad - disc.height / 2, disc.width, disc.height);
			// measured first (a place without room keeps the number inside), painted last: over the cuts, and never faded
			int font = beside ? besideFont(st, room, scale) : -1;
			var number = font < 0 ? null : numberBoxes(st, orb, faceNow, scale)[font];
			var all = st;
			if (number != null)
				st = numberGone(st, bar, scale);
			if (st.hidden)
			{
				// the picture stays empty
			}
			else if (bar != null)
			{
				// the whole bar clicks (the game's button follows the pointer on it): no spot to mark, the halo says live
				BarPainter.paint(pixels, st, faceNow, scale, now, reducedMotion, hoverLevel == 3);
			}
			else
			{
				// Fable review m2: a status orb's veil is painted under its number; a map control's (no number) after
				paintInto(pixels, st, pad, pad, scale, now, reducedMotion, labelRoom, hoverLevel == 3);
			}
			try
			{
				if (bar != null || st.hidden)
				{
					// drawn with the bar above
				}
				else if (hoverLevel == 3)
				{
					// the world map and XP buttons are the game's own art: no plugin pixels on them, the veil included
					if (orb == Orb.COMPASS)
						paintCoveredVeil(pixels, pad, pad, scale, st.shape);
				}
				else if (!orb.isMapControl() && markSpot)
				{
					paintLiveSpot(pixels, pad, pad, scale, hoverLevel, st.shape);
				}
			}
			catch (RuntimeException | LinkageError failure)
			{
				report(LOG, "the hover cue", failure);
			}
			// the neighbours' side of the gap is cleared here once, not clipped away again in every frame
			pixels.setComposite(AlphaComposite.Clear);
			int left = bar != null ? barInset.x : pad - disc.width / 2;
			int top = bar != null ? barInset.y : pad - disc.height / 2;
			for (var c : cuts)
				pixels.fillRect(c.x + left, c.y + top, c.width, c.height);
			if (number != null)
			{
				pixels.setComposite(AlphaComposite.SrcOver);
				paintBeside(pixels, all, number, font, scale);
				label = label == null ? number : label.union(number);
			}
			preparedState = all;
			lastState = !forcing() ? all : null;
			lastRoom = room;
			lastScale = scale;
			lastReducedMotion = reducedMotion;
			lastLabelStrip = labelStrip;
			lastHover = hoverLevel;
			lastMarkSpot = markSpot;
			lastLabelPlan = labelPlan;
			lastBarFace = bar;
			readyFrame = frame;
			return true;
		}
		catch (RuntimeException | LinkageError failure)
		{
			report(LOG, "the " + orb + " ring", failure);
			if (painting)
				retryAt = frame + SingleOrbOverlay.PAINT_FAILED_SKIP_FRAMES;
			return false;
		}
		finally
		{
			this.plan = null;
		}
	}

	private List<Rectangle> lastRoom;
	private Rectangle faceNow;

	/**
	 * The font for a number beside the face, the biggest with room for it; -1: inside. The orbs of a group do it together:
	 * all their numbers are outside in one size, or all inside; of a group of bars, those with room for the smallest.
	 */
	private int besideFont(OrbState s, List<Rectangle> room, double scale)
	{
		Map<Orb, Rectangle[]> boxes = new java.util.EnumMap<>(Orb.class);
		plan.forEach((o, face) -> boxes.put(o, numberBoxes(s, o, face, scale)));
		int last = boxes.get(orb).length - 1;
		for (int i = 0; i <= last; i++)
		{
			boolean all = besideFits(orb, boxes, i, room, scale);
			for (Orb o : boxes.keySet())
				all = all && (!group || o == orb || o.isMapControl() || besideFits(o, boxes, i, room, scale) || barFace != null && !besideFits(o, boxes, last, room, scale));
			if (all)
				return i;
		}
		return -1;
	}

	/** That orb's number in this font: on the canvas, off open interfaces and every other orb, and off where a number stands beside them. */
	private boolean besideFits(Orb o, Map<Orb, Rectangle[]> boxes, int font, List<Rectangle> room, double scale)
	{
		var at = boxes.get(o)[font];
		for (int i = 0; i < room.size(); i++)
		{
			if (i == 0 ? !room.get(0).contains(at) : room.get(i).intersects(at))
				return false;
		}
		for (var e : plan.entrySet())
		{
			if (e.getKey() == o)
				continue;
			var reach = new Rectangle(e.getValue());
			boolean isBar = barFace != null && !e.getKey().isMapControl();
			// beside a bar there is only its warning glow; a ring has its lanes there, and its time may stand under it
			int margin = isBar ? 2 : outerMargin(reach);
			reach.grow(margin, margin);
			if (barFace == null && !e.getKey().isMapControl())
				reach.height += pad(scale) + labelStrip(scale) - rimEnd(scale);
			if (reach.intersects(at) || boxes.get(e.getKey())[font].intersects(at))
				return false;
		}
		return true;
	}

	private boolean labelFits(Rectangle label)
	{
		if (label.x < 0 || label.y < 0 || label.x + label.width > image.getWidth() || label.y + label.height > image.getHeight())
		{
			return false;
		}
		int left = x + label.x;
		int top = y + label.y;
		for (Map.Entry<Orb, Rectangle> entry : plan.entrySet())
		{
			if (entry.getKey() == orb)
				continue;
			var other = entry.getValue();
			int reach = outerReach(other.width / 2);
			if (shape.intersects(other, left, top, label.width, label.height, reach))
				return false;
		}
		this.label = label;
		return true;
	}

	/** The hover level for the glow: none on a plain hover with "Hover glow" off (a covered orb keeps its cue). */
	private int glowLevel()
	{
		return lastHover == 3 || glows ? lastHover : 0;
	}

	private static final int B = 1 << 15;
	private Rectangle[] cuts = {}, keepOut = {};
	/**
	 * Owner 2026-12-13 ("the outer glow extends to other orbs"): past the half-way line of the gap to a neighbour within
	 * this orb's painted margin nothing of it is drawn, beside the neighbour too. Relative to the face.
	 */
	private static Rectangle[] cuts(Rectangle f, Map<Orb, Rectangle> plan)
	{
		int m = outerMargin(f);
		var out = new java.util.ArrayList<Rectangle>();
		for (var n : plan.values())
		{
			var x = span(f.x, f.width, n.x, n.width, m);
			var y = span(f.y, f.height, n.y, n.height, m);
			if (x != null && y != null && x[1] - x[0] + y[1] - y[0] < 4 * B)
				out.add(new Rectangle(x[0], y[0], x[1] - x[0], y[1] - y[0]));
		}
		return out.toArray(new Rectangle[0]);
	}

	/** Along one axis: the neighbour's side of the half-way line, everything when they overlap, null when out of reach. */
	private static int[] span(int a, int al, int b, int bl, int m)
	{
		if (b >= a + al)
		{
			int mid = (a + al + b + 1) / 2;
			return mid - a - al < m ? new int[] {mid - a, B} : null;
		}
		if (b + bl <= a)
		{
			int mid = (b + bl + a) / 2;
			return a - mid < m ? new int[] {-B, mid - a} : null;
		}
		return new int[] {-B, B};
	}

	/** The graphics without the game's tooltips and, for the hover glow, the cuts (the picture has them already, but for its number). */
	private Graphics2D clip(Graphics2D g, Rectangle[] cuts, int fx, int fy, int ox, int oy)
	{
		if (cuts.length + keepOut.length == 0)
			return g;
		var a = new java.awt.geom.Area(new Rectangle(-B, -B, 2 * B, 2 * B));
		for (var c : cuts)
			a.subtract(new java.awt.geom.Area(new Rectangle(c.x + fx, c.y + fy, c.width, c.height)));
		for (var k : keepOut)
			a.subtract(new java.awt.geom.Area(new Rectangle(k.x - ox, k.y - oy, k.width, k.height)));
		g = (Graphics2D) g.create();
		g.clip(a);
		return g;
	}

	boolean present(Graphics2D g0, Rectangle target, long frame, int originX, int originY)
	{
		if (target == null || readyFrame != frame)
			return false;
		var graphics = clip(g0, new Rectangle[0], target.x - originX, target.y - originY, originX, originY);
		var glow = glowLevel() == 0 ? graphics : clip(graphics, cuts, target.x - originX, target.y - originY, originX, originY);
		try
		{
			if (barFace != null)
			{
				var face = new Rectangle(target.x - originX, target.y - originY, target.width, target.height);
				try
				{
					BarPainter.paintHoverGlow(glow, preparedState, face, lastScale, glowLevel());
				}
				catch (RuntimeException | LinkageError failure)
				{
					report(LOG, "the hover cue", failure);
				}
				if (graphics.drawImage(image, face.x - barInset.x, face.y - barInset.y, null))
				{
					drawnFrame = frame;
					return true;
				}
				return false;
			}
			int cx = target.x + target.width / 2 - originX;
			int cy = target.y + target.height / 2 - originY;
			try
			{
				paintHoverGlow(glow, preparedState, cx, cy, lastScale, glowLevel());
			}
			catch (RuntimeException | LinkageError failure)
			{
				report(LOG, "the hover cue", failure);
			}
			if (graphics.drawImage(image, cx - pad, cy - pad, null))
			{
				drawnFrame = frame;
				return true;
			}
		}
		catch (RuntimeException | LinkageError failure)
		{
			report(LOG, "presenting the " + orb + " ring", failure);
		}
		finally
		{
			if (glow != graphics)
				glow.dispose();
			if (graphics != g0)
				graphics.dispose();
		}
		return false;
	}
}
