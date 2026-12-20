package com.superorbs.overhead;

import static org.junit.Assert.*;

import com.superorbs.overhead.OverheadCleaner.Lane;
import com.superorbs.overhead.OverheadMasks.Mask;
import java.util.Arrays;
import java.util.Random;
import net.runelite.api.HeadIcon;
import org.junit.Test;

public class OverheadCleanerTest
{
	private final Random random = new Random(440);
	private final int[] saved = new int[5800], prefix = new int[201];
	private final int[] buf = new int[60 * 210];
	private final int[] sprite = new int[625];
	private Mask mask;
	private Lane lane;

	public OverheadCleanerTest()
	{
		icon(12);
	}

	private void icon(int center)
	{
		String[] rows = new String[25];
		for (int y = 0; y < 25; y++)
		{
			StringBuilder row = new StringBuilder();
			for (int x = 0; x < 25; x++)
			{
				int i = y * 25 + x;
				boolean disc = Math.hypot(x - 12, y - 12) <= 12;
				boolean symbol = Math.abs(x - center) <= 1;
				row.append(!disc ? '.' : symbol ? '#' : 'o');
				sprite[i] = !disc ? 0 : (symbol ? 0xaa0000 + center * 1000 : 0x888800) + i;
			}
			rows[y] = row.toString();
		}
		mask = new Mask(HeadIcon.MELEE, OverheadMasks.fingerprint(sprite), rows);
	}

	private Lane capture(int x, int y)
	{
		Lane l = OverheadCleaner.capture(buf, 60, 210, x, y, saved, 0);
		l.sprite = sprite.clone();
		l.mask = mask;
		return l;
	}

	private void draw(int left, int top, int cover, boolean gpu)
	{
		for (int i = 0; i < 625; i++)
		{
			int x = left + i % 25, y = top + i / 25;
			if (x >= 0 && x < 60 && y >= 0 && y < 210 && sprite[i] != 0)
			{
				buf[y * 60 + x] = i / 25 < cover ? 0x13579 : sprite[i] | (gpu ? 0xff000000 : 0);
			}
		}
	}

	private void check(int ax, int ay, int dx, int extra, int cover, boolean gpu, boolean match)
	{
		Arrays.setAll(buf, i -> gpu ? 0 : random.nextInt());
		int[] expected = buf.clone();
		lane = capture(ax, ay);
		int left = ax - 12 + dx, top = ay - 30 - extra;
		draw(left, top, cover, gpu);
		int[] drawn = buf.clone();
		assertEquals(match, lane.find(buf, saved, prefix));
		if (match)
		{
			assertEquals(left, lane.left);
			assertEquals(top, lane.top);
			lane.erase(buf, saved);
			for (int i = 0; i < 625; i++)
			{
				int x = left + i % 25, y = top + i / 25;
				if (x >= 0 && x < 60 && y >= 0 && y < 210 && (mask.kind[i] == 1 || i / 25 < cover))
				{
					expected[60 * y + x] = drawn[60 * y + x];
				}
			}
			assertArrayEquals(expected, buf);
			lane.shadow(buf, saved);
			for (int y = top; y < top + cover; y++)
			{
				for (int x = left; x < left + 25; x++)
				{
					int q = 60 * y + x;
					if (drawn[q] == 0x13579)
					{
						assertEquals(drawn[q], buf[q]);
					}
				}
			}
		}
		else
		{
			assertArrayEquals(drawn, buf);
		}
	}

	@Test
	public void shadowOnScene()
	{
		Arrays.fill(buf, 0xffc86432);
		lane = capture(30, 200);
		draw(18, 170, 0, false);
		assertTrue(lane.find(buf, saved, prefix));
		lane.erase(buf, saved);
		lane.shadow(buf, saved);
		assertEquals(0xff502814, buf[169 * 60 + 30]);
		assertEquals(0xff8c4623, buf[169 * 60 + 29]);
	}

	@Test
	public void softwareGpuAndShifts()
	{
		for (int k : new int[]{0,7,25,43,120})
		{
			for (int dx = -2; dx <= 2; dx++)
			{
				check(30, 200, dx, k, 0, false, true);
			}
		}
		check(30, 200, 0, 0, 0, true, true);
		check(30, 200, 3, 0, 0, false, false);
	}

	@Test
	public void occludedAndClipped()
	{
		check(30, 200, 0, 0, 10, false, true);
		check(30, 200, 0, 0, 14, false, true);
		check(30, 200, 0, 0, 20, false, false);
		check(30, 16, 0, 0, 0, false, true);
		check(1, 200, 0, 0, 0, false, true);
		check(59, 200, 0, 0, 0, false, true);
	}

	@Test
	public void absentAndBlended()
	{
		Arrays.setAll(buf, i -> random.nextInt());
		lane = capture(30, 200);
		int[] scene = buf.clone();
		assertFalse(lane.find(buf, saved, prefix));
		assertArrayEquals(scene, buf);
		draw(18, 170, 0, false);
		Arrays.setAll(buf, i -> buf[i] == scene[i] ? buf[i] : ((scene[i] & 0xfefefe) + (buf[i] & 0xfefefe)) >>> 1);
		int[] blended = buf.clone();
		assertFalse(lane.find(buf, saved, prefix));
		assertArrayEquals(blended, buf);
	}

	@Test
	public void sameBadgeAndRepeatedRegions()
	{
		for (int center : new int[]{4,8,12,16,20})
		{
			Arrays.fill(buf, 0);
			icon(12);
			lane = capture(30, 200);
			Lane duplicate = capture(30, 200);
			icon(center);
			draw(18, 170, 0, false);
			assertTrue(lane.find(buf, saved, prefix));
			assertTrue(duplicate.find(buf, saved, prefix));
			int[] first = null;
			for (Lane l : new Lane[]{lane, duplicate, lane})
			{
				l.erase(buf, saved);
				l.shadow(buf, saved);
				if (first == null)
				{
					first = buf.clone();
				}
				assertArrayEquals(first, buf);
			}
			for (int i = 0; i < 625; i++)
			{
				if (mask.kind[i] == 1)
				{
					assertEquals(sprite[i], buf[(170 + i / 25) * 60 + 18 + i % 25]);
				}
			}
		}
	}

	@Test
	public void fuzzAgainstExhaustiveSearch()
	{
		for (int trial = 0; trial < 500; trial++)
		{
			icon(random.nextInt(21) + 2);
			Arrays.setAll(buf, i -> random.nextInt());
			lane = capture(random.nextInt(60), random.nextInt(210));
			draw(lane.baseX + random.nextInt(7) - 3, lane.baseY - random.nextInt(166), random.nextInt(16), false);
			lane.find(buf, saved, prefix);
			int best = 0, distance = Integer.MAX_VALUE, left = 0, top = 0;
			for (int t = lane.y - 24; t < lane.bottom; t++)
			{
				for (int l = lane.baseX - 2; l <= lane.baseX + 2; l++)
				{
					int equal = 0, covered = 0;
					for (int i = 0; i < 625; i++)
					{
						int x = l + i % 25, y = t + i / 25;
						if (sprite[i] == 0 || x < lane.x || x >= lane.right || y < lane.y || y >= lane.bottom)
						{
							continue;
						}
						int b = buf[y * 60 + x];
						if (b != saved[lane.saved(x, y)])
						{
							equal += (b & 0xffffff) == sprite[i] ? 1 : 0;
							covered += (b & 0xffffff) == sprite[i] ? 0 : 1;
						}
					}
					int d = Math.abs(t - lane.baseY) * 3 + Math.abs(l - lane.baseX);
					if (equal >= 24 && 2 * equal >= covered && (equal > best || equal == best && d < distance))
					{
						best = equal;
						distance = d;
						left = l;
						top = t;
					}
				}
			}
			assertEquals(best, lane.best);
			assertEquals(left, lane.left);
			assertEquals(top, lane.top);
		}
	}

	@Test
	public void crowdBudget()
	{
		int[] screen = new int[1920 * 1080], copy = new int[5800 * 64];
		Lane[] lanes = new Lane[64];
		long[] times = new long[400];
		for (int n = -100; n < times.length; n++)
		{
			Arrays.fill(screen, 0);
			long start = System.nanoTime();
			for (int j = 0; j < 64; j++)
			{
				Lane l = lanes[j] = OverheadCleaner.capture(screen, 1920, 1080, 30 + j * 29, 500, copy, j * 5800);
				l.mask = mask;
				l.sprite = sprite;
				for (int y = 0; y < 25; y++)
				{
					System.arraycopy(sprite, y * 25, screen, (470 + y) * 1920 + l.baseX, 25);
				}
			}
			for (Lane l : lanes)
			{
				assertTrue(l.find(screen, copy, prefix));
				l.erase(screen, copy);
				l.shadow(screen, copy);
			}
			if (n >= 0)
			{
				times[n] = System.nanoTime() - start;
			}
		}
		Arrays.sort(times);
		System.out.println("64 overheads median us " + times[200] / 1000);
		assertTrue(times[200] < 5_000_000);
	}
}
