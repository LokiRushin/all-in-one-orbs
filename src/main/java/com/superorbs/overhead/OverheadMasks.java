package com.superorbs.overhead;

import com.superorbs.Failsafe;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.zip.CRC32;
import net.runelite.api.HeadIcon;
import org.slf4j.LoggerFactory;

final class OverheadMasks
{
	final EnumMap<HeadIcon, Mask> masks = new EnumMap<>(HeadIcon.class);

	static OverheadMasks load()
	{
		return parse(OverheadMasks.class.getResourceAsStream("/com/superorbs/overhead-masks.txt"));
	}

	static OverheadMasks parse(InputStream stream)
	{
		OverheadMasks result = new OverheadMasks();
		try (BufferedReader in = new BufferedReader(new InputStreamReader(stream, StandardCharsets.US_ASCII)))
		{
			String line;
			while ((line = in.readLine()) != null)
			{
				if (line.isEmpty() || line.startsWith("# "))
				{
					continue;
				}
				String[] fields = line.split(" ");
				HeadIcon icon = HeadIcon.valueOf(fields[1]);
				int frame = Integer.parseInt(fields[2]);
				if (fields.length != 4 || !fields[0].equals("icon") || frame != icon.ordinal()
					|| frame != result.masks.size() || !fields[3].matches("[a-fA-F0-9]{8}"))
				{
					throw new IllegalArgumentException(line);
				}
				String[] rows = new String[25];
				for (int y = 0; y < 25; y++)
				{
					rows[y] = in.readLine();
				}
				result.masks.put(icon, new Mask(icon, Integer.parseUnsignedInt(fields[3], 16), rows));
			}
			if (result.masks.size() != 15)
			{
				throw new IllegalArgumentException("Incomplete overhead masks");
			}
			return result;
		}
		catch (Exception e)
		{
			Failsafe.report(LoggerFactory.getLogger(OverheadMasks.class), "the overhead masks", e);
			return new OverheadMasks();
		}
	}

	static int normalize(int p)
	{
		return p == 0 ? 0 : Math.max(1, p & 0xffffff);
	}

	static int fingerprint(int[] pixels)
	{
		CRC32 crc = new CRC32();
		for (int pixel : pixels)
		{
			int p = normalize(pixel);
			crc.update(0);
			crc.update(p >>> 16);
			crc.update(p >>> 8);
			crc.update(p);
		}
		return (int) crc.getValue();
	}

	static final class Mask
	{
		final HeadIcon icon;
		final int frame;
		final int crc;
		final byte[] kind = new byte[625];
		final int opaque;
		// Padded coordinates include the one-pixel rim outside the original sprite.
		final int[] edge;

		Mask(HeadIcon icon, int crc, String[] rows)
		{
			this.icon = icon;
			frame = icon.ordinal();
			this.crc = crc;
			int count = 0;
			for (int y = 0; y < 25; y++)
			{
				if (!rows[y].matches("[.#o]{25}"))
				{
					throw new IllegalArgumentException("Invalid overhead row");
				}
				for (int x = 0; x < 25; x++)
				{
					kind[y * 25 + x] = (byte) ".#o".indexOf(rows[y].charAt(x));
					if (kind[y * 25 + x] != 0)
					{
						count++;
					}
				}
			}
			opaque = count;
			List<Integer> rim = new ArrayList<>();
			for (int y = -1; y <= 25; y++)
			{
				for (int x = -1; x <= 25; x++)
				{
					if (!symbol(x, y) && (symbol(x - 1, y) || symbol(x + 1, y)
						|| symbol(x, y - 1) || symbol(x, y + 1)))
					{
						rim.add((y + 1) * 27 + x + 1);
					}
				}
			}
			edge = rim.stream().mapToInt(Integer::intValue).toArray();
		}

		boolean symbol(int x, int y)
		{
			return x >= 0 && x < 25 && y >= 0 && y < 25 && kind[y * 25 + x] == 1;
		}

		boolean fits(int[] pixels, int width, int height)
		{
			if (width != 25 || height != 25 || pixels == null || pixels.length != 625)
			{
				return false;
			}
			for (int i = 0; i < 625; i++)
			{
				if ((pixels[i] == 0) != (kind[i] == 0))
				{
					return false;
				}
			}
			return fingerprint(pixels) == crc;
		}
	}
}
