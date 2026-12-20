package com.superorbs.render;

import java.awt.geom.Point2D;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.*;
import static java.lang.Math.*;

/** Cached coverage and clockwise perimeter position of the samples in a square band. */
final class SquareBands
{
	private static final int SAMPLES = 16;
	private static final Map<Integer, Mask> MASKS = new ConcurrentHashMap<>();

	static void clearCache()
	{
		MASKS.clear();
	}

	private SquareBands()
	{
	}

	static void paint(int[] pixels, int size, OrbShape shape, int base, int inner, int outer, int argb,
		double start, double end, boolean sharpCut)
	{
		// All these dimensions are under 128 at the supported scales. Bands have whole-pixel edges.
		int key = (shape.ordinal() << 28) | (size << 21) | (base << 14) | (inner << 7) | outer;
		Mask mask = MASKS.get(key);
		if (mask == null)
		{
			if (MASKS.size() >= 160)
			{
				MASKS.clear();
			}
			mask = MASKS.computeIfAbsent(key, k -> new Mask(size, shape, base, inner, outer));
		}
		boolean full = start == 0 && end == 1;
		int alpha = argb >>> 24;
		int centre = size / 2;
		for (int i = 0; i < mask.indices.length; i++)
		{
			int index = mask.indices[i];
			int count = mask.coverage[i];
			if (!full && (mask.first[i] < start || mask.last[i] > end))
			{
				if (mask.first[i] > end || mask.last[i] < start)
				{
					continue;
				}
				if (sharpCut)
				{
					double x = index % size + 0.5 - centre;
					double y = index / size + 0.5 - centre;
					double fraction = mask.perimeter.fraction(x, y);
					if (fraction < start || fraction > end)
					{
						continue;
					}
				}
				else
				{
					count = 0;
					for (int j = 0; j < SAMPLES; j++)
					{
						float fraction = mask.fractions[i * SAMPLES + j];
						if (fraction >= start && fraction <= end)
						{
							count++;
						}
					}
				}
			}
			if (count > 0)
			{
				pixels[index] = (argb & 0xFFFFFF) | (((alpha * count + SAMPLES / 2) / SAMPLES) << 24);
			}
		}
	}

	/** The tip travels by distance along a centreline that starts at the top midpoint. */
	static final class Perimeter
	{
		final double radius;
		private final double straight;
		private final double corner;
		private final double cornerLength;
		private final double quadrant;

		Perimeter(OrbShape shape, int base, double radius)
		{
			this.radius = radius;
			corner = shape.corner(base, radius);
			straight = radius - corner;
			cornerLength = Math.PI / 2 * corner;
			quadrant = 2 * straight + cornerLength;
		}

		float fraction(double x, double y)
		{
			// Rotate each quadrant to the top-right one, where u grows right and v grows up.
			if (y <= 0)
			{
				return x >= 0 ? step(x, -y, 0) : step(-y, -x, 3);
			}
			return x >= 0 ? step(y, x, 1) : step(-x, y, 2);
		}

		private float step(double u, double v, int quarter)
		{
			double along;
			if (corner == 0)
			{
				along = u <= v ? radius * u / v : 2 * radius - radius * v / u;
			}
			else if (u <= straight && u <= v)
			{
				along = u;
			}
			else if (v <= straight && v <= u)
			{
				along = quadrant - v;
			}
			else
			{
				along = straight + corner * Math.atan2(u - straight, v - straight);
			}
			return (float) ((quarter + along / quadrant) / 4);
		}

		Point2D point(double fraction)
		{
			double quarter = fraction * 4;
			int turn = (int) quarter;
			double distance = (quarter - turn) * quadrant;
			double u;
			double v;
			if (distance <= straight)
			{
				u = distance;
				v = radius;
			}
			else if (distance >= straight + cornerLength)
			{
				u = radius;
				v = quadrant - distance;
			}
			else
			{
				double angle = (distance - straight) / corner;
				u = straight + corner * Math.sin(angle);
				v = straight + corner * Math.cos(angle);
			}
			switch (turn)
			{
				case 1: return new Point2D.Double(v, u);
				case 2: return new Point2D.Double(-u, v);
				case 3: return new Point2D.Double(-v, -u);
				default: return new Point2D.Double(u, -v);
			}
		}
	}

	private static final class Mask
	{
		final Perimeter perimeter;
		final int[] indices;
		final byte[] coverage;
		final float[] first;
		final float[] last;
		final float[] fractions;

		Mask(int size, OrbShape shape, int base, int inner, int outer)
		{
			perimeter = new Perimeter(shape, base, (inner + outer) / 2.0);
			int capacity = 4 * outer * outer;
			int[] indices = new int[capacity];
			byte[] coverage = new byte[capacity];
			float[] first = new float[capacity];
			float[] last = new float[capacity];
			float[] fractions = new float[capacity * SAMPLES];
			int n = 0;
			int centre = size / 2;
			for (int y = -outer; y < outer; y++)
			{
				for (int x = -outer; x < outer; x++)
				{
					// Skip a pixel entirely inside the inset before looking at its samples.
					if (shape.contains(Math.max(-x, x + 1), Math.max(-y, y + 1), base, inner))
					{
						continue;
					}
					float low = 1;
					float high = 0;
					int count = 0;
					for (int j = 0; j < SAMPLES; j++)
					{
						double sx = x + (j % 4 + 0.5) / 4;
						double sy = y + (j / 4 + 0.5) / 4;
						float fraction = -1;
						if (shape.contains(sx, sy, base, outer) && !shape.contains(sx, sy, base, inner))
						{
							fraction = perimeter.fraction(sx, sy);
							low = Math.min(low, fraction);
							high = Math.max(high, fraction);
							count++;
						}
						fractions[n * SAMPLES + j] = fraction;
					}
					if (count > 0)
					{
						indices[n] = (y + centre) * size + x + centre;
						coverage[n] = (byte) count;
						first[n] = low;
						last[n] = high;
						n++;
					}
				}
			}
			this.indices = Arrays.copyOf(indices, n);
			this.coverage = Arrays.copyOf(coverage, n);
			this.first = Arrays.copyOf(first, n);
			this.last = Arrays.copyOf(last, n);
			this.fractions = Arrays.copyOf(fractions, n * SAMPLES);
		}
	}
}
