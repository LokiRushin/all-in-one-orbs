/*
 * The compass wedges: click a quarter of the compass to face that way, its hover shade, guide lines, the true-north
 * rim mark and the four letters. Ideas, defaults and the wedge maths come from Compass Quadrants by Puzzle-Drops
 * (https://github.com/Puzzle-Drops/compass-quadrants, commit 3e27471); withoutNorthLetter is adapted from its
 * CompassQuadrantsPlugin.withoutNorthLetter (working on our copy of the art instead of the game's sprite).
 *
 * Copyright (c) 2026, Puzzle-Drops
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without modification, are permitted provided that the
 * following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following
 *    disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the
 *    following disclaimer in the documentation and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES,
 * INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 * WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.superorbs.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Objects;
import java.awt.*;
import java.awt.geom.*;
import java.util.*;
import static java.awt.RenderingHints.*;
import static java.lang.Math.*;

/** What the compass ring draws for its click wedges and letters in one frame (immutable, compared for repaints). */
public final class CompassWedges
{
	/** The game's own compass options, indexed clockwise from north (the wedge order). */
	public static final String[] LOOK_OPTIONS = {"Look North", "Look East", "Look South", "Look West"};
	static final String[] LETTERS = {"N", "E", "S", "W"};
	/** Compass Quadrants' proportions: letters at 0.62 of the face radius, a 20 degree north slice on the rim. */
	static final double LETTER_RADIUS = 0.62;
	private static final double MARKER_ARC_DEGREES = 20;

	/** The wedge under the pointer while a click there faces that way (0 = north, clockwise), or -1. */
	public final int hovered;
	public final boolean guides;
	public final boolean highlight;
	/** The wedges (and letters) turn with the face; off keeps north at the top and shows the rim mark. */
	public final boolean followFace;
	/** The face's turn: north's clockwise bearing on screen, radians (the same angle the compass art turns by). */
	public final double faceRotation;
	public final boolean allLetters;
	public final Color guideColour, highlightColour, northLetter, otherLetter, northMark;
	/** The letter colours were changed from their defaults (the dark square faces keep light letters until then). */
	public final boolean customLetters;

	public CompassWedges(int hovered, boolean guides, boolean highlight, boolean followFace, double faceRotation,
		boolean allLetters, Color guideColour, Color highlightColour, Color northLetter, Color otherLetter,
		Color northMark, boolean customLetters)
	{
		this.hovered = hovered;
		this.guides = guides;
		this.highlight = highlight;
		this.followFace = followFace;
		this.faceRotation = faceRotation;
		this.allLetters = allLetters;
		this.guideColour = guideColour;
		this.highlightColour = highlightColour;
		this.northLetter = northLetter;
		this.otherLetter = otherLetter;
		this.northMark = northMark;
		this.customLetters = customLetters;
	}

	/** The same wedges without our letters (a resource pack's compass brings its own). */
	public CompassWedges withoutLetters()
	{
		return allLetters ? new CompassWedges(hovered, guides, highlight, followFace, faceRotation, false, guideColour,
			highlightColour, northLetter, otherLetter, northMark, customLetters) : this;
	}

	/** How far the wedges and letters are turned (radians): the face's turn, or none while they stay still. */
	public double wedgeRotation()
	{
		return followFace ? faceRotation : 0;
	}

	/**
	 * The wedge at this offset from the compass centre (screen pixels, y down), clockwise from north. The wedges are
	 * split on the diagonals, so each direction sits in the middle of its own wedge (Compass Quadrants' quadrantAt).
	 */
	public static int quadrant(double dx, double dy, double wedgeRotation)
	{
		double bearing = Math.toDegrees(Math.atan2(dx, -dy));
		double angle = (bearing - Math.toDegrees(wedgeRotation) + 45) % 360;
		if (angle < 0)
		{
			angle += 360;
		}
		return Math.min(3, (int) (angle / 90));
	}

	/** Shade of the hovered wedge, then the guide lines. Graphics centred on the compass and clipped to its face. */
	void paintFace(Graphics2D g, int inner)
	{
		Graphics2D w = (Graphics2D) g.create();
		try
		{
			w.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			double reach = inner * 1.5; // past the corners of the square faces; the face clip trims it
			double offset = Math.toDegrees(wedgeRotation());
			if (highlight && hovered >= 0)
			{
				double endBearing = hovered * 90 + 45 + offset;
				w.setColor(highlightColour);
				w.fill(new Arc2D.Double(-reach, -reach, 2 * reach, 2 * reach, 90 - endBearing, 90, Arc2D.PIE));
			}
			if (guides)
			{
				w.setColor(guideColour);
				w.setStroke(new BasicStroke(1f));
				for (int i = 0; i < 4; i++)
				{
					double bearing = Math.toRadians(i * 90 + 45 + offset);
					w.draw(new Line2D.Double(0, 0, reach * Math.sin(bearing), -reach * Math.cos(bearing)));
				}
			}
		}
		finally
		{
			w.dispose();
		}
	}

	/** The true-north slice on the rim while the wedges stay still. Graphics centred, unclipped. */
	void paintNorthMark(Graphics2D g, java.awt.Shape rim, int radius, int rimWidth)
	{
		if (followFace)
		{
			return;
		}
		Graphics2D m = (Graphics2D) g.create();
		try
		{
			m.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			m.clip(rim);
			double width = Math.max(2, rimWidth);
			double r = radius - width / 2.0;
			double start = Math.toDegrees(faceRotation) + MARKER_ARC_DEGREES / 2;
			m.setColor(northMark);
			m.setStroke(new BasicStroke((float) (width + 2), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
			m.draw(new Arc2D.Double(-r, -r, 2 * r, 2 * r, 90 - start, MARKER_ARC_DEGREES, Arc2D.OPEN));
		}
		finally
		{
			m.dispose();
		}
	}

	@Override
	public boolean equals(Object o)
	{
		if (this == o)
		{
			return true;
		}
		if (!(o instanceof CompassWedges))
		{
			return false;
		}
		CompassWedges w = (CompassWedges) o;
		return hovered == w.hovered && guides == w.guides && highlight == w.highlight && followFace == w.followFace
			&& Double.doubleToLongBits(faceRotation) == Double.doubleToLongBits(w.faceRotation)
			&& allLetters == w.allLetters && customLetters == w.customLetters
			&& Objects.equals(guideColour, w.guideColour) && Objects.equals(highlightColour, w.highlightColour)
			&& Objects.equals(northLetter, w.northLetter) && Objects.equals(otherLetter, w.otherLetter)
			&& Objects.equals(northMark, w.northMark);
	}

	@Override
	public int hashCode()
	{
		return Objects.hash(hovered, guides, highlight, followFace, faceRotation, allLetters, customLetters, guideColour,
			highlightColour, northLetter, otherLetter, northMark);
	}

	private static final Object ERASED_LOCK = new Object();
	private static BufferedImage erasedFrom;
	private static BufferedImage erased;

	/** The game's compass art without its N (kept for the same source image), so all four letters can be ours. */
	public static BufferedImage withoutNorthLetter(BufferedImage source)
	{
		synchronized (ERASED_LOCK)
		{
			if (source != erasedFrom)
			{
				erased = eraseNorthLetter(source);
				erasedFrom = source;
			}
			return erased;
		}
	}

	private static final double LETTER_INNER_EDGE = 0.35;
	private static final double LETTER_OUTER_EDGE = 0.86;
	private static final double LETTER_SECTOR_DEGREES = 35;
	private static final int LETTER_DIFFERENCE = 60;

	/**
	 * Adapted from Compass Quadrants: the face is a radial gradient, so the median colour at each radius rebuilds the
	 * background behind the letter; anything in the northern sector far enough from that is the letter and is painted
	 * over with it. The needle and the tick marks stay.
	 */
	static BufferedImage eraseNorthLetter(BufferedImage compass)
	{
		int width = compass.getWidth();
		int height = compass.getHeight();
		int[] source = compass.getRGB(0, 0, width, height, null, 0, width);
		int[] pixels = source.clone();
		double cx = (width - 1) / 2.0;
		double cy = (height - 1) / 2.0;
		double half = Math.min(cx, cy);
		int bins = (int) Math.ceil(Math.hypot(cx, cy)) + 1;
		int[] counts = new int[bins];
		for (int y = 0; y < height; y++)
		{
			for (int x = 0; x < width; x++)
			{
				counts[radiusOf(x, y, cx, cy)]++;
			}
		}
		int[][] reds = new int[bins][];
		int[][] greens = new int[bins][];
		int[][] blues = new int[bins][];
		for (int i = 0; i < bins; i++)
		{
			reds[i] = new int[counts[i]];
			greens[i] = new int[counts[i]];
			blues[i] = new int[counts[i]];
		}
		int[] next = new int[bins];
		for (int y = 0; y < height; y++)
		{
			for (int x = 0; x < width; x++)
			{
				int bin = radiusOf(x, y, cx, cy);
				int rgb = source[y * width + x];
				int at = next[bin]++;
				reds[bin][at] = (rgb >> 16) & 0xFF;
				greens[bin][at] = (rgb >> 8) & 0xFF;
				blues[bin][at] = rgb & 0xFF;
			}
		}
		for (int i = 0; i < bins; i++)
		{
			Arrays.sort(reds[i]);
			Arrays.sort(greens[i]);
			Arrays.sort(blues[i]);
		}
		for (int y = 0; y < height; y++)
		{
			for (int x = 0; x < width; x++)
			{
				double dx = x - cx;
				double dy = y - cy;
				double distance = Math.hypot(dx, dy);
				if (distance < half * LETTER_INNER_EDGE || distance > half * LETTER_OUTER_EDGE
					|| Math.abs(Math.toDegrees(Math.atan2(dx, -dy))) > LETTER_SECTOR_DEGREES)
				{
					continue;
				}
				int bin = radiusOf(x, y, cx, cy);
				int middle = counts[bin] / 2;
				int index = y * width + x;
				int rgb = source[index];
				int difference = Math.abs(((rgb >> 16) & 0xFF) - reds[bin][middle])
					+ Math.abs(((rgb >> 8) & 0xFF) - greens[bin][middle])
					+ Math.abs((rgb & 0xFF) - blues[bin][middle]);
				if (difference > LETTER_DIFFERENCE)
				{
					pixels[index] = (rgb & 0xFF000000) | (reds[bin][middle] << 16) | (greens[bin][middle] << 8)
						| blues[bin][middle];
				}
			}
		}
		BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		out.setRGB(0, 0, width, height, pixels, 0, width);
		return out;
	}

	private static int radiusOf(int x, int y, double cx, double cy)
	{
		return (int) Math.round(Math.hypot(x - cx, y - cy));
	}
}
