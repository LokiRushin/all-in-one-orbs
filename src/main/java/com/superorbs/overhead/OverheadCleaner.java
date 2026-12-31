package com.superorbs.overhead;

import com.superorbs.overhead.OverheadMasks.Mask;
import static java.lang.Math.*;

/**
 * Only restore copied scene pixels over unchanged badge colours. The sole addition is
 * a soft shadow beside a verified symbol, on restored badge or untouched scene.
 */
final class OverheadCleaner
{
	static final int SIZE = 25, HALF = 12, FIRST_TOP = 30, SKULL_STEP = 25, X_SLACK = 2;
	static final int LANE_UP = 196, LANE_DOWN = 4, MIN_EQUAL = 24, MAX_ICONS = 64;
	static final int CAPACITY = (SIZE + 2 * X_SLACK) * (LANE_UP + LANE_DOWN);
	static Lane capture(int[] buf, int bw, int bh, int ax, int ay, int[] scratch, int offset)
	{
		int x = max(0, ax - HALF - X_SLACK);
		int y = max(0, ay - LANE_UP);
		int right = min(bw, ax + HALF + X_SLACK + 1);
		int bottom = min(bh, ay + LANE_DOWN);
		if (right <= x || bottom <= y)
			return null;
		for (int row = y; row < bottom; row++)
		{
			System.arraycopy(buf, row * bw + x, scratch, offset + (row - y) * (right - x), right - x);
		}
		return new Lane(x, y, right, bottom, ax - HALF, ay - FIRST_TOP, bw, offset);
	}

	static final class Lane
	{
		final int x, y, right, bottom, baseX, baseY, stride, offset;
		int left, top, best;
		Mask mask;
		int[] sprite;
		Lane(int x, int y, int right, int bottom, int baseX, int baseY, int stride, int offset)
		{
			this.x = x;
			this.y = y;
			this.right = right;
			this.bottom = bottom;
			this.baseX = baseX;
			this.baseY = baseY;
			this.stride = stride;
			this.offset = offset;
		}

		int saved(int col, int row)
		{
			return offset + (row - y) * (right - x) + col - x;
		}

		boolean find(int[] buf, int[] scratch, int[] prefix)
		{
			best = 0;
			if (candidate(buf, scratch, baseX, baseY, null) || candidate(buf, scratch, baseX, baseY - SKULL_STEP, null))
			{
				return true;
			}
			prefix[0] = 0;
			for (int row = y; row < bottom; row++)
			{
				int changed = prefix[row - y];
				int s = saved(x, row);
				for (int col = x; col < right; col++)
				{
					if (buf[row * stride + col] != scratch[s++])
						changed++;
				}
				prefix[row - y + 1] = changed;
			}
			for (int t = y - SIZE + 1; t < bottom; t++)
			{
				int changes = prefix[min(bottom, t + SIZE) - y] - prefix[max(y, t) - y];
				if (changes >= max(MIN_EQUAL, best))
				{
					for (int l = baseX - X_SLACK; l <= baseX + X_SLACK; l++)
						candidate(buf, scratch, l, t, prefix);
				}
			}
			return best > 0;
		}

		private boolean candidate(int[] buf, int[] scratch, int l, int t, int[] prefix)
		{
			int equal = 0, covered = 0, visible = 0;
			int start = max(x, l), end = min(right, l + SIZE);
			for (int row = max(y, t); row < min(bottom, t + SIZE); row++)
			{
				int s = saved(start, row), i = (row - t) * SIZE + start - l;
				for (int col = start; col < end; col++, i++, s++)
				{
					if (sprite[i] == 0)
						continue;
					visible++;
					int b = buf[row * stride + col];
					if (b != scratch[s])
					{
						if ((b & 0xffffff) == sprite[i])
						{
							equal++;
						}
						else
						{
							covered++;
						}
					}
				}
				// Even if every remaining changed pixel matched, could this placement win?
				if (prefix != null)
				{
					int possible = equal + prefix[min(bottom, t + SIZE) - y] - prefix[row + 1 - y];
					if (possible < MIN_EQUAL || possible < best || 2 * possible < covered)
						return false;
				}
			}
			if (equal < MIN_EQUAL || 2 * equal < covered)
				return false;
			int dy = abs(t - baseY), previous = abs(top - baseY);
			if (equal > best || equal == best && (dy < previous || dy == previous && abs(l - baseX) < abs(left - baseX)))
			{
				best = equal;
				left = l;
				top = t;
			}
			return equal == visible;
		}

		void erase(int[] buf, int[] scratch)
		{
			for (int row = max(y, top); row < min(bottom, top + SIZE); row++)
			{
				for (int col = max(x, left); col < min(right, left + SIZE); col++)
				{
					int i = (row - top) * SIZE + col - left;
					int q = row * stride + col;
					if (mask.kind[i] == 2 && (buf[q] & 0xffffff) == sprite[i])
					{
						int scene = scratch[saved(col, row)];
						if (buf[q] != scene)
							buf[q] = scene;
					}
				}
			}
		}

		// Visit sides first so they take precedence over diagonals. Only visible
		// symbol pixels cast shadows, and each destination must still be scene.
		void shadow(int[] buf, int[] scratch)
		{
			for (int k = 4; k <= 7; k += 3)
			{
				for (int i = 0; i < 625; i++)
				{
					if (mask.kind[i] != 1)
						continue;
					int c = left + i % 25, r = top + i / 25;
					if (c < x || c >= right || r < y || r >= bottom)
						continue;
					int b = buf[r * stride + c];
					if (b == scratch[saved(c, r)] || (b & 0xffffff) != sprite[i])
						continue;
					for (int dx = -1; dx <= 1; dx++)
					{
						for (int dy = -1; dy <= 1; dy++)
						{
							int col = c + dx, row = r + dy;
							if (abs(dx) + abs(dy) != (k == 4 ? 1 : 2) || col < x || col >= right || row < y || row >= bottom || mask.symbol(col - left, row - top))
								continue;
							int q = row * stride + col, p = buf[q];
							if (p == scratch[saved(col, row)])
								buf[q] = shade(p, k);
						}
					}
				}
			}
		}

		// Premultiplied GPU buffers may have a transparent scene behind the UI.
		private int shade(int p, int k)
		{
			int a = 255 - (255 - (p >>> 24)) * k / 10;
			return a << 24 | (p >> 16 & 255) * k / 10 << 16 | (p >> 8 & 255) * k / 10 << 8 | (p & 255) * k / 10;
		}
	}
}
