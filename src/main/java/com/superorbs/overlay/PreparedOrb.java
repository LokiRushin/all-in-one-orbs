package com.superorbs.overlay;

import com.superorbs.Failsafe;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import com.superorbs.render.OrbState;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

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
		if (drawnFrame != frame || disc == null || label == null || barFace != null)
		{
			return null;
		}
		Rectangle bounds = new Rectangle(label);
		bounds.translate(disc.x + disc.width / 2 - pad, disc.y + disc.height / 2 - pad);
		return bounds;
	}

	boolean prepare(long frame, OrbStateSource source, long now, double scale, boolean labelStrip,
		boolean reducedMotion, HoverSource hover, Map<Orb, Rectangle> plan)
	{
		readyFrame = -1;
		if (frame < retryAt)
		{
			return false;
		}
		Rectangle disc = plan.get(orb);
		if (disc == null)
		{
			return false;
		}
		boolean painting = false;
		try
		{
			Failsafe.force("state");
			Optional<OrbState> state = source.state(orb, now);
			if (!state.isPresent())
			{
				return false;
			}
			painting = true;
			Failsafe.force("paint");
			OrbState st = state.get();
			int hoverLevel = 0;
			boolean markSpot = true;
			try
			{
				hoverLevel = hover.level(orb);
				markSpot = hover.marksLiveSpot(orb);
				glows = hover.glows();
			}
			catch (RuntimeException | LinkageError failure)
			{
				Failsafe.report(LOG, "the hover cue", failure);
			}
			java.awt.Dimension bar = st.shape == OrbShape.BAR && !orb.isMapControl() ? disc.getSize() : null;
			Map<Orb, Rectangle> labelPlan = st.secondLine.isEmpty() || bar != null ? null : plan;
			// Fable review O6: with reduced motion the rim does not breathe (its alpha is fixed), so the picture is still
			boolean still = st.breathing == OrbState.Breathing.NONE || reducedMotion;
			if (still && lastScale == scale && lastHover == hoverLevel && lastMarkSpot == markSpot && lastReducedMotion == reducedMotion
				&& lastLabelStrip == labelStrip && st.sameVisuals(lastState)
				&& java.util.Objects.equals(labelPlan, lastLabelPlan) && java.util.Objects.equals(bar, lastBarFace)
				&& !Failsafe.forcing())
			{
				readyFrame = frame;
				return true;
			}
			lastState = null;
			label = null;
			repaints++;
			pad = OrbPainter.pad(scale);
			int width = 2 * pad;
			int height = width + (labelStrip ? OrbPainter.labelStrip(scale) : 0);
			barFace = bar;
			if (bar != null)
			{
				java.awt.Dimension box = com.superorbs.render.BarGeometry.box(bar, scale);
				barInset = com.superorbs.render.BarGeometry.inset(bar, scale);
				width = box.width;
				height = box.height;
			}
			if (image == null || image.getWidth() != width || image.getHeight() != height)
			{
				if (pixels != null)
				{
					pixels.dispose();
				}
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
			if (bar != null)
			{
				// the whole bar clicks (the game's button follows the pointer on it): no spot to mark, the halo says live
				Rectangle face = new Rectangle(barInset.x, barInset.y, bar.width, bar.height);
				com.superorbs.render.BarPainter.paint(pixels, st, face, scale, now, reducedMotion, hoverLevel == 3);
			}
			else
			{
				// Fable review m2: a status orb's veil is painted under its number; a map control's (no number) after
				OrbPainter.paintInto(pixels, st, pad, pad, scale, now, reducedMotion, labelRoom, hoverLevel == 3);
			}
			try
			{
				if (bar != null)
				{
					// drawn with the bar above
				}
				else if (hoverLevel == 3)
				{
					// the world map and XP buttons are the game's own art: no plugin pixels on them, the veil included
					if (orb == Orb.COMPASS)
					{
						OrbPainter.paintCoveredVeil(pixels, pad, pad, scale, st.shape);
					}
				}
				else if (!orb.isMapControl() && markSpot)
				{
					OrbPainter.paintLiveSpot(pixels, pad, pad, scale, hoverLevel, st.shape);
				}
			}
			catch (RuntimeException | LinkageError failure)
			{
				Failsafe.report(LOG, "the hover cue", failure);
			}
			preparedState = st;
			lastState = !Failsafe.forcing() ? st : null;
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
			Failsafe.report(LOG, "the " + orb + " ring", failure);
			if (painting)
			{
				retryAt = frame + SingleOrbOverlay.PAINT_FAILED_SKIP_FRAMES;
			}
			return false;
		}
		finally
		{
			this.plan = null;
		}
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
			{
				continue;
			}
			Rectangle other = entry.getValue();
			int reach = OrbPainter.outerReach(other.width / 2);
			if (shape.intersects(other, left, top, label.width, label.height, reach))
			{
				return false;
			}
		}
		this.label = label;
		return true;
	}

	/** The hover level for the glow: none on a plain hover with "Hover glow" off (a covered orb keeps its cue). */
	private int glowLevel()
	{
		return lastHover == 3 || glows ? lastHover : 0;
	}

	boolean present(Graphics2D graphics, Rectangle target, long frame, int originX, int originY)
	{
		if (target == null || readyFrame != frame)
		{
			return false;
		}
		try
		{
			if (barFace != null)
			{
				Rectangle face = new Rectangle(target.x - originX, target.y - originY, target.width, target.height);
				try
				{
					com.superorbs.render.BarPainter.paintHoverGlow(graphics, preparedState, face, lastScale, glowLevel());
				}
				catch (RuntimeException | LinkageError failure)
				{
					Failsafe.report(LOG, "the hover cue", failure);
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
				OrbPainter.paintHoverGlow(graphics, preparedState, cx, cy, lastScale, glowLevel());
			}
			catch (RuntimeException | LinkageError failure)
			{
				Failsafe.report(LOG, "the hover cue", failure);
			}
			if (graphics.drawImage(image, cx - pad, cy - pad, null))
			{
				drawnFrame = frame;
				return true;
			}
		}
		catch (RuntimeException | LinkageError failure)
		{
			Failsafe.report(LOG, "presenting the " + orb + " ring", failure);
		}
		return false;
	}
}
