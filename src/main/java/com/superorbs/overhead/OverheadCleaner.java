package com.superorbs.overhead;

import com.superorbs.overhead.OverheadMasks.Mask;

/**
 * Only restore copied scene pixels over unchanged badge colours. The sole addition is
 * a one-pixel edge beside a verified symbol, on restored badge or untouched scene.
 */
final class OverheadCleaner
{
	static final int SIZE = 25, HALF = 12, FIRST_TOP = 30, SKULL_STEP = 25, X_SLACK = 2;
	static final int LANE_UP = 196, LANE_DOWN = 4, MIN_EQUAL = 24, MAX_ICONS = 64;
	static final int CAPACITY = (SIZE + 2 * X_SLACK) * (LANE_UP + LANE_DOWN);

	static Lane capture(int[] buf, int bw, int bh, int ax, int ay, int[] scratch, int offset)
	{
		int x = Math.max(0, ax - HALF - X_SLACK);
		int y = Math.max(0, ay - LANE_UP);
		int right = Math.min(bw, ax + HALF + X_SLACK + 1);
		int bottom = Math.min(bh, ay + LANE_DOWN);
		if (right <= x || bottom <= y)
		{
			return null;
		}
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
			if (candidate(buf, scratch, baseX, baseY, null)
				|| candidate(buf, scratch, baseX, baseY - SKULL_STEP, null))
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
					{
						changed++;
					}
				}
				prefix[row - y + 1] = changed;
			}
			for (int t = y - SIZE + 1; t < bottom; t++)
			{
				int changes = prefix[Math.min(bottom, t + SIZE) - y] - prefix[Math.max(y, t) - y];
				if (changes >= Math.max(MIN_EQUAL, best))
				{
					for (int l = baseX - X_SLACK; l <= baseX + X_SLACK; l++)
					{
						candidate(buf, scratch, l, t, prefix);
					}
				}
			}
			return best > 0;
		}

		private boolean candidate(int[] buf, int[] scratch, int l, int t, int[] prefix)
		{
			int equal = 0, covered = 0, visible = 0;
			int start = Math.max(x, l), end = Math.min(right, l + SIZE);
			for (int row = Math.max(y, t); row < Math.min(bottom, t + SIZE); row++)
			{
				int s = saved(start, row), i = (row - t) * SIZE + start - l;
				for (int col = start; col < end; col++, i++, s++)
				{
					if (sprite[i] == 0)
					{
						continue;
					}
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
					int possible = equal + prefix[Math.min(bottom, t + SIZE) - y] - prefix[row + 1 - y];
					if (possible < MIN_EQUAL || possible < best || 2 * possible < 3 * covered)
					{
						return false;
					}
				}
			}
			if (equal < MIN_EQUAL || 2 * equal < 3 * covered)
			{
				return false;
			}
			int dy = Math.abs(t - baseY), previous = Math.abs(top - baseY);
			if (equal > best || equal == best && (dy < previous
				|| dy == previous && Math.abs(l - baseX) < Math.abs(left - baseX)))
			{
				best = equal;
				left = l;
				top = t;
			}
			return equal == visible;
		}

		void erase(int[] buf, int[] scratch)
		{
			for (int row = Math.max(y, top); row < Math.min(bottom, top + SIZE); row++)
			{
				for (int col = Math.max(x, left); col < Math.min(right, left + SIZE); col++)
				{
					int i = (row - top) * SIZE + col - left;
					int q = row * stride + col;
					if (mask.kind[i] == 2 && (buf[q] & 0xffffff) == sprite[i])
					{
						int scene = scratch[saved(col, row)];
						if (buf[q] != scene)
						{
							buf[q] = scene;
						}
					}
				}
			}
		}

		void outline(int[] buf, int[] scratch)
		{
			for (int index : mask.edge)
			{
				int col = left + index % 27 - 1, row = top + index / 27 - 1;
				if (inside(col, row) && buf[row * stride + col] == scratch[saved(col, row)]
					&& (symbol(buf, scratch, col - 1, row) || symbol(buf, scratch, col + 1, row)
					|| symbol(buf, scratch, col, row - 1) || symbol(buf, scratch, col, row + 1)))
				{
					buf[row * stride + col] = 0xff000001;
				}
			}
		}

		private boolean inside(int col, int row)
		{
			return col >= x && col < right && row >= y && row < bottom;
		}

		private boolean symbol(int[] buf, int[] scratch, int col, int row)
		{
			if (!inside(col, row) || !mask.symbol(col - left, row - top))
			{
				return false;
			}
			int b = buf[row * stride + col];
			return b != scratch[saved(col, row)] && (b & 0xffffff) == sprite[(row - top) * SIZE + col - left];
		}
	}
}
