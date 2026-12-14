package com.superorbs.overhead;

import static org.junit.Assert.*;

import com.superorbs.overhead.OverheadCleaner.Lane;
import com.superorbs.overhead.OverheadMasks.Mask;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.imageio.ImageIO;
import net.runelite.api.HeadIcon;
import org.junit.Assume;
import org.junit.Test;

public class OverheadMasksTest
{
	@Test
	public void pinnedFrames()
	{
		OverheadMasks all = OverheadMasks.load();
		assertArrayEquals(HeadIcon.values(), all.masks.keySet().toArray());
		int[] badges = {298,406,306,133,133,106,241,229,177,191,102,158,292,375,322};
		int[] symbols = {239,89,209,414,414,391,284,314,386,330,420,351,247,136,215};
		int[] crc = {0xfaf52d51,0xc62a538d,0x20d3fbb8,0xea283c3b,0x2f3cc937,0x79a3037e,0x291db3ce,
			0x8312ddb8,0xf3c8dcd6,0x547ed629,0xa23b11b3,0x13bf8d72,0xf630e22d,0x1d53ec75,0xfd22f962};
		int i = 0;
		for (Mask m : all.masks.values())
		{
			assertEquals(i, m.frame);
			assertEquals(crc[i], m.crc);
			int badge = 0;
			for (byte k : m.kind)
			{
				assertTrue(k >= 0 && k <= 2);
				badge += k == 2 ? 1 : 0;
			}
			assertEquals(badges[i], badge);
			assertEquals(symbols[i++], m.opaque - badge);
		}
		assertEquals(15, i);
	}

	@Test
	public void crcAndFootprint()
	{
		assertEquals(0x61d6094e, OverheadMasks.fingerprint(new int[]{0,1,0xffffff,0x123456}));
		assertEquals(0x61d6094e, OverheadMasks.fingerprint(new int[]{0,0xff000000,0xffffffff,0xff123456}));
		int[] pixels = new int[625];
		pixels[0] = 10;
		String[] rows = new String[25];
		Arrays.fill(rows, ".".repeat(25));
		rows[0] = "#" + ".".repeat(24);
		Mask mask = new Mask(HeadIcon.MELEE, OverheadMasks.fingerprint(pixels), rows);
		assertTrue(mask.fits(pixels, 25, 25));
		assertFalse(mask.fits(pixels, 24, 25));
		pixels[0]++;
		assertFalse(mask.fits(pixels, 25, 25));
		pixels[0] = 0;
		assertFalse(mask.fits(pixels, 25, 25));
		pixels[0] = pixels[1] = 10;
		assertFalse(mask.fits(pixels, 25, 25));
	}

	@Test
	public void damagedResource() throws Exception
	{
		String text = new String(getClass().getResourceAsStream("/com/superorbs/overhead-masks.txt").readAllBytes(),
			StandardCharsets.US_ASCII);
		for (String bad : new String[]{text.replace("RANGED", "UNKNOWN"), text.replace("faf52d51", "zzzzzzzz"),
			text.replaceFirst("oooo", "ooo")})
		{
			assertTrue(OverheadMasks.parse(new ByteArrayInputStream(bad.getBytes(StandardCharsets.US_ASCII))).masks.isEmpty());
		}
	}

	@Test
	public void realSprites() throws Exception
	{
		String dir = System.getProperty("superorbs.sprites");
		Assume.assumeNotNull(dir);
		for (Mask mask : OverheadMasks.load().masks.values())
		{
			String name = "440-" + mask.frame + ".png";
			int[] art = ImageIO.read(new File(dir, name)).getRGB(0, 0, 25, 25, null, 0, 25);
			assertTrue(name, mask.fits(art, 25, 25));
			int[] clean = ImageIO.read(new File("../clean-overheads/reference-clean", name))
				.getRGB(0, 0, 25, 25, null, 0, 25);
			int[] buf = new int[29 * 40], saved = new int[5800];
			Lane lane = OverheadCleaner.capture(buf, 29, 40, 14, 32, saved, 0);
			lane.mask = mask;
			lane.sprite = Arrays.stream(art).map(OverheadMasks::normalize).toArray();
			for (int i = 0; i < 625; i++)
			{
				buf[(2 + i / 25) * 29 + 2 + i % 25] = art[i];
			}
			assertTrue(lane.find(buf, saved, new int[201]));
			lane.erase(buf, saved);
			int[] expected = new int[buf.length];
			for (int i = 0; i < 625; i++)
			{
				expected[(2 + i / 25) * 29 + 2 + i % 25] = clean[i];
			}
			assertArrayEquals(name, expected, buf);
			lane.shadow(buf, saved);
			for (int q = 30; q < expected.length - 30; q++)
			{
				boolean adjacent = cleanAt(clean, q - 1) || cleanAt(clean, q + 1)
					|| cleanAt(clean, q - 29) || cleanAt(clean, q + 29);
				boolean diagonal = cleanAt(clean, q - 30) || cleanAt(clean, q - 28)
					|| cleanAt(clean, q + 28) || cleanAt(clean, q + 30);
				assertEquals(name, expected[q] != 0 ? expected[q] : adjacent ? 0x99000000
					: diagonal ? 0x4d000000 : 0, buf[q]);
			}
		}
	}

	private boolean cleanAt(int[] clean, int q)
	{
		int x = q % 29 - 2, y = q / 29 - 2;
		return x >= 0 && x < 25 && y >= 0 && y < 25 && clean[y * 25 + x] != 0;
	}
}
