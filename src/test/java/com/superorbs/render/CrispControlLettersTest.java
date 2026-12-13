package com.superorbs.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * Owner live check 2026-12-12: on the Letters compass "E looks great but the others don't", and the XP control showed
 * the game's round button scaled into the square tile. Every letter on a control face is the game font at a whole
 * pixel size, on whole pixels, with a whole-pixel outline: no blended edge pixels, the same size for N E S W, nothing
 * of the art or the needle and ring inside a letter's box.
 */
public class CrispControlLettersTest
{
	private static final Color LETTER = new Color(220, 215, 200);
	private static final Color LETTER_NORTH = new Color(255, 70, 70);
	private static final Color FACE = new Color(35, 39, 44);

	private static BufferedImage art()
	{
		BufferedImage art = new BufferedImage(51, 51, BufferedImage.TYPE_INT_ARGB);
		Graphics2D a = art.createGraphics();
		a.setColor(new Color(0, 220, 0));
		a.fillRect(0, 0, 51, 51);
		a.dispose();
		return art;
	}

	private static BufferedImage paint(OrbState s, double scale)
	{
		int size = (int) (2 * OrbPainter.pad(scale));
		BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		OrbPainter.paint(g, s, size / 2, size / 2, scale, 0, false);
		g.dispose();
		return out;
	}

	private static BufferedImage compass(OrbLook look, double rotation, double scale)
	{
		return paint(OrbState.builder().orb(Orb.COMPASS).look(look).icon(art()).iconRotation(rotation).compassDiameter(51)
			.solidBorder(true).compassLetters(true).build(), scale);
	}

	/** Boxes of the connected areas of exactly this colour (4-neighbours). */
	private static List<Rectangle> blobs(BufferedImage im, int rgb)
	{
		int w = im.getWidth(), h = im.getHeight();
		boolean[] seen = new boolean[w * h];
		List<Rectangle> out = new ArrayList<>();
		for (int y = 0; y < h; y++)
		{
			for (int x = 0; x < w; x++)
			{
				if (seen[y * w + x] || (im.getRGB(x, y) & 0xFFFFFF) != rgb || (im.getRGB(x, y) >>> 24) != 255)
				{
					continue;
				}
				Rectangle r = new Rectangle(x, y, 1, 1);
				java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
				q.add(new int[]{x, y});
				seen[y * w + x] = true;
				while (!q.isEmpty())
				{
					int[] p = q.poll();
					r.add(new Rectangle(p[0], p[1], 1, 1));
					int[][] n = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}};
					for (int[] d : n)
					{
						int nx = p[0] + d[0], ny = p[1] + d[1];
						if (nx >= 0 && ny >= 0 && nx < w && ny < h && !seen[ny * w + nx]
							&& (im.getRGB(nx, ny) & 0xFFFFFF) == rgb && (im.getRGB(nx, ny) >>> 24) == 255)
						{
							seen[ny * w + nx] = true;
							q.add(new int[]{nx, ny});
						}
					}
				}
				out.add(r);
			}
		}
		return out;
	}

	/** Only the letter colour, black (its outline) and the face's own fill inside the letter's box. */
	private static void assertClean(String what, BufferedImage im, Rectangle box, Color letter, Color face)
	{
		for (int y = box.y; y < box.y + box.height; y++)
		{
			for (int x = box.x; x < box.x + box.width; x++)
			{
				int c = im.getRGB(x, y) & 0xFFFFFF;
				assertTrue(what + ": pixel " + x + "," + y + " is " + Integer.toHexString(c) + " in " + box,
					c == (letter.getRGB() & 0xFFFFFF) || c == 0 || c == (face.getRGB() & 0xFFFFFF));
			}
		}
	}

	private static boolean green(int argb)
	{
		Color c = new Color(argb, true);
		return c.getAlpha() > 0 && c.getGreen() > 150 && c.getRed() < 80 && c.getBlue() < 80;
	}

	private static void assertNoArt(String what, BufferedImage im)
	{
		for (int y = 0; y < im.getHeight(); y++)
		{
			for (int x = 0; x < im.getWidth(); x++)
			{
				assertTrue(what + ": art pixel at " + x + "," + y, !green(im.getRGB(x, y)));
			}
		}
	}

	@Test
	public void allFourCompassLettersAreCrispAndAlike()
	{
		for (OrbLook look : new OrbLook[]{OrbLook.SQUARE, OrbLook.BARS})
		{
			for (double scale : new double[]{1, 1.5, 2, 3})
			{
				for (double rotation : new double[]{0, 0.31, 1.07, 2.5, 4.4})
				{
					String at = look + " scale " + scale + " yaw " + rotation;
					BufferedImage im = compass(look, rotation, scale);
					assertNoArt(at, im);
					List<Rectangle> north = blobs(im, LETTER_NORTH.getRGB() & 0xFFFFFF);
					List<Rectangle> others = blobs(im, LETTER.getRGB() & 0xFFFFFF);
					// the hub is the letter colour too: the letters are the blobs away from the centre
					int c = im.getWidth() / 2;
					others.removeIf(r -> r.contains(c, c));
					assertEquals(at + ": one N " + north, 1, north.size());
					List<Rectangle> letters = new ArrayList<>(north);
					// letters can split in pieces (a pixel font has no joined strokes): merge pieces close together
					List<Rectangle> merged = new ArrayList<>();
					for (Rectangle r : others)
					{
						Rectangle grown = new Rectangle(r.x - 2, r.y - 2, r.width + 4, r.height + 4);
						Rectangle hit = merged.stream().filter(m -> m.intersects(grown)).findFirst().orElse(null);
						if (hit != null)
						{
							hit.add(r);
						}
						else
						{
							merged.add(new Rectangle(r));
						}
					}
					assertEquals(at + ": E, S and W " + merged, 3, merged.size());
					letters.addAll(merged);
					int h = letters.get(0).height;
					for (Rectangle r : letters)
					{
						// the same font: heights differ by at most one font pixel (the game font's W is a pixel shorter)
						assertTrue(at + ": letters the same height " + letters,
							Math.abs(r.height - h) <= Math.max(1, (int) Math.floor(scale)));
					}
					assertClean(at + " N", im, grow(north.get(0)), LETTER_NORTH, FACE);
					for (Rectangle r : merged)
					{
						assertClean(at + " letter", im, grow(r), LETTER, FACE);
					}
				}
			}
		}
	}

	private static Rectangle grow(Rectangle r)
	{
		return new Rectangle(r.x - 1, r.y - 1, r.width + 2, r.height + 2);
	}

	private static BufferedImage xp(OrbLook look, double scale, boolean on, BufferedImage packArt)
	{
		OrbState.Builder b = OrbState.builder().orb(Orb.XP_ORB).look(look).icon(packArt != null ? packArt : art())
			.solidBorder(true);
		if (packArt == null)
		{
			b.xpLetters(LETTER, on);
		}
		return paint(b.build(), scale);
	}

	@Test
	public void theXpControlHasItsOwnCrispLettering()
	{
		for (OrbLook look : new OrbLook[]{OrbLook.SQUARE, OrbLook.BARS, OrbLook.RINGS})
		{
			for (double scale : new double[]{1, 2})
			{
				String at = look + " scale " + scale;
				BufferedImage im = xp(look, scale, true, null);
				assertNoArt(at + ": no scaled game button", im);
				List<Rectangle> pieces = blobs(im, LETTER.getRGB() & 0xFFFFFF);
				assertTrue(at + ": XP lettering " + pieces, pieces.size() >= 2);
				Rectangle all = new Rectangle(pieces.get(0));
				pieces.forEach(all::add);
				int c = im.getWidth() / 2;
				assertTrue(at + ": centred " + all, Math.abs(all.getCenterX() - c) <= 2 && Math.abs(all.getCenterY() - c) <= 2);
				assertClean(at, im, grow(all), LETTER, FACE);
				// the compass letters' size: same font, same height
				BufferedImage compass = compass(look == OrbLook.RINGS ? OrbLook.SQUARE : look, 0, scale);
				List<Rectangle> n = blobs(compass, LETTER_NORTH.getRGB() & 0xFFFFFF);
				assertTrue(at + ": as tall as the compass letters " + all + " " + n, Math.abs(all.height - n.get(0).height) <= 1);
				// off (XP drops off): the same lettering, dimmed
				BufferedImage off = xp(look, scale, false, null);
				assertTrue(at + ": dimmed when off", blobs(off, LETTER.getRGB() & 0xFFFFFF).isEmpty());
			}
		}
	}

	@Test
	public void aResourcePacksXpArtIsDrawnAtWholePixelSize()
	{
		// a pack's art (here 4 x 4 blocks of one colour per 2 x 2 pixel): every drawn pixel is one of its colours
		BufferedImage pack = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 20; y++)
		{
			for (int x = 0; x < 20; x++)
			{
				pack.setRGB(x, y, ((x / 2 + y / 2) % 2 == 0) ? 0xFFFF00FF : 0xFF00FFFF);
			}
		}
		BufferedImage im = xp(OrbLook.SQUARE, 1, true, pack);
		int magenta = 0, cyan = 0, blend = 0;
		for (int y = 0; y < im.getHeight(); y++)
		{
			for (int x = 0; x < im.getWidth(); x++)
			{
				Color p = new Color(im.getRGB(x, y), true);
				boolean m = p.getRed() > 250 && p.getBlue() > 250 && p.getGreen() < 5;
				boolean cy = p.getGreen() > 250 && p.getBlue() > 250 && p.getRed() < 5;
				boolean mixed = !m && !cy && p.getBlue() > 120 && (p.getRed() > 60 || p.getGreen() > 60)
					&& Math.abs(p.getRed() - p.getGreen()) > 60;
				magenta += m ? 1 : 0;
				cyan += cy ? 1 : 0;
				blend += mixed ? 1 : 0;
			}
		}
		assertTrue("pack art drawn " + magenta + " " + cyan, magenta > 20 && cyan > 20);
		assertEquals("no smeared pack pixels", 0, blend);
		// whole-pixel scale: the art's 20 px become a whole multiple
		int left = im.getWidth(), right = -1;
		for (int y = 0; y < im.getHeight(); y++)
		{
			for (int x = 0; x < im.getWidth(); x++)
			{
				Color p = new Color(im.getRGB(x, y), true);
				if (p.getBlue() > 250 && (p.getRed() > 250 || p.getGreen() > 250))
				{
					left = Math.min(left, x);
					right = Math.max(right, x);
				}
			}
		}
		assertEquals("art width a whole multiple of 20", 0, (right - left + 1) % 20);
	}
}
