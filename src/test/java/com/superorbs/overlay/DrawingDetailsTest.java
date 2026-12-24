package com.superorbs.overlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.superorbs.model.*;
import com.superorbs.render.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import net.runelite.client.ui.FontManager;
import org.junit.Test;

/** Details of the drawn orbs, bars and compass a player would notice, one test each. */
public class DrawingDetailsTest
{
	private static BufferedImage orb(OrbState s, double scale)
	{
		int c = OrbPainter.pad(scale);
		BufferedImage img = new BufferedImage(2 * c, 2 * c, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		OrbPainter.paint(g, s, c, c, scale, 0, true);
		g.dispose();
		return img;
	}

	private static int count(BufferedImage img, Rectangle in, int argb)
	{
		int n = 0;
		for (int y = in.y; y < in.y + in.height; y++)
		{
			for (int x = in.x; x < in.x + in.width; x++)
			{
				n += img.getRGB(x, y) == argb ? 1 : 0;
			}
		}
		return n;
	}

	/** Pixels of a letter in the game's small font at its own size. */
	private static int glyphPixels(String letter)
	{
		BufferedImage img = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setFont(FontManager.getRunescapeSmallFont());
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
		g.setColor(Color.BLACK);
		g.drawString(letter, 10, 25);
		g.dispose();
		return count(img, new Rectangle(0, 0, 40, 40), 0xFF000000);
	}

	/** Like the game's compass: a radial gradient, a dark N and three red ticks (E, S, W), 51 x 51, middle (25, 25). */
	private static BufferedImage compassArt()
	{
		BufferedImage art = new BufferedImage(51, 51, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 51; y++)
		{
			for (int x = 0; x < 51; x++)
			{
				int v = Math.max(90, 215 - (int) (7 * Math.hypot(x - 25, y - 25)));
				art.setRGB(x, y, 0xFF000000 | v << 16 | (v - 10) << 8 | (v - 30));
			}
		}
		for (int i = 0; i < 2; i++)
		{
			art.setRGB(25 + 13 + i, 25, 0xFFA00A0A);
			art.setRGB(25 - 13 - i, 25, 0xFFA00A0A);
			art.setRGB(25, 25 + 13 + i, 0xFFA00A0A);
		}
		return art;
	}

	private static BufferedImage defaultCompass(OrbLook look, double scale)
	{
		return defaultCompass(look, scale, false);
	}

	private static BufferedImage defaultCompass(OrbLook look, double scale, boolean lettersFace)
	{
		CompassWedges w = new CompassWedges(-1, false, false, true, 0, true, Color.WHITE, Color.WHITE, new Color(0x640000),
			Color.BLACK, Color.RED, false);
		return orb(OrbState.builder().orb(Orb.COMPASS).look(look).icon(CompassWedges.withoutNorthLetter(compassArt()))
			.iconRotation(0).compassDiameter(35).solidBorder(true).compassLetters(lettersFace).compassWedges(w).build(), scale);
	}

	/** The default compass facing north: every letter pixel is the letter's own solid colour. */
	@Test
	public void theCompassLettersAreSolid()
	{
		StringBuilder bad = new StringBuilder();
		for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.SQUARE})
		{
			BufferedImage img = defaultCompass(look, 1);
			int c = img.getWidth() / 2;
			boolean game = look == OrbLook.RINGS;
			int north = game ? 0xFF640000 : 0xFFFF4646;
			int other = game ? 0xFF000000 : 0xFFDCD7C8;
			Rectangle[] boxes = {new Rectangle(c - 6, c - 15, 12, 10), new Rectangle(c + 5, c - 6, 10, 12),
				new Rectangle(c - 6, c + 5, 12, 10), new Rectangle(c - 15, c - 6, 10, 12)};
			String[] names = {"N", "E", "S", "W"};
			for (int k = 0; k < 4; k++)
			{
				int solid = count(img, boxes[k], k == 0 ? north : other);
				int want = glyphPixels(names[k]);
				if (solid < want)
				{
					bad.append(look).append(' ').append(names[k]).append(": ").append(solid).append(" of ").append(want).append(" solid; ");
				}
			}
		}
		assertEquals("", bad.toString());
	}

	/** "All four letters" off in the square looks: the needle's own N is as solid. */
	@Test
	public void theNeedlesOwnNorthLetterIsSolid()
	{
		BufferedImage img = orb(OrbState.builder().orb(Orb.COMPASS).look(OrbLook.SQUARE).icon(compassArt()).iconRotation(0.4)
			.compassDiameter(35).solidBorder(true).build(), 1);
		assertTrue(count(img, new Rectangle(0, 0, img.getWidth(), img.getHeight()), 0xFFFFFFFF) >= glyphPixels("N"));
	}

	/** The game's art stays in one piece while the camera turns (a thin needle tail left loose pixels). */
	@Test
	public void theTurnedNeedleStaysInOnePiece()
	{
		BufferedImage art = compassArt();
		for (int y = 25; y < 32; y++)
		{
			art.setRGB(25, y, 0xFF1010C0);
		}
		for (double turn = 0.1; turn < 6.2; turn += 0.1)
		{
			BufferedImage img = orb(OrbState.builder().orb(Orb.COMPASS).look(OrbLook.RINGS).icon(art).iconRotation(turn).compassDiameter(35)
				.solidBorder(true).build(), 1);
			boolean[][] blue = new boolean[img.getWidth()][img.getHeight()];
			int pieces = 0;
			for (int x = 0; x < blue.length; x++)
			{
				for (int y = 0; y < blue.length; y++)
				{
					Color c = new Color(img.getRGB(x, y));
					blue[x][y] = c.getBlue() > c.getRed();
				}
			}
			for (int x = 0; x < blue.length; x++)
			{
				for (int y = 0; y < blue.length; y++)
				{
					pieces += blue[x][y] ? 1 : 0;
					clear(blue, x, y);
				}
			}
			assertEquals("pieces of the tail at " + turn, 1, pieces);
		}
	}

	private static void clear(boolean[][] on, int x, int y)
	{
		if (x < 0 || y < 0 || x >= on.length || y >= on.length || !on[x][y])
		{
			return;
		}
		on[x][y] = false;
		clear(on, x + 1, y);
		clear(on, x - 1, y);
		clear(on, x, y + 1);
		clear(on, x, y - 1);
	}

	/** A face too small for four letters shows only the N, whole; from about 80 % on all four are back. */
	@Test
	public void aSmallCompassShowsOnlyTheN()
	{
		for (int percent : new int[] {60, 70, 75, 80, 100})
		{
			for (int face = 0; face < 3; face++)
			{
				BufferedImage img = defaultCompass(face == 0 ? OrbLook.RINGS : OrbLook.SQUARE, percent / 100.0, face == 2);
				int c = img.getWidth() / 2;
				Rectangle all = new Rectangle(0, 0, 2 * c, 2 * c);
				String at = percent + " % face " + face;
				assertTrue(at + ": the N", count(img, all, face == 0 ? 0xFF640000 : 0xFFFF4646) >= (percent < 80 ? glyphPixels("N") : 1));
				// left of the middle, clear of the needle: only a W can be there
				int west = count(img, new Rectangle(0, 0, c - 6, 2 * c), face == 0 ? 0xFF000000 : 0xFFDCD7C8);
				assertEquals(at + ": a W", percent >= 80, west > 0);
			}
		}
	}

	/** With our E, S and W on the game's art, the art's own red E/S/W ticks do not show beside or through them. */
	@Test
	public void theArtsOwnTicksGiveWayToTheLetters()
	{
		BufferedImage art = CompassWedges.withoutNorthLetter(compassArt());
		assertEquals("red tick pixels left on the art", 0, count(art, new Rectangle(0, 0, 51, 51), 0xFFA00A0A));
	}

	private static Rectangle label(boolean iconTop)
	{
		BufferedImage icon = new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB);
		OrbState s = OrbState.builder().orb(Orb.PRAYER).look(OrbLook.RINGS).text("44").secondLine("1:48").level(0.4).fraction(0.5)
			.icon(icon).iconTop(iconTop).build();
		Map<Orb, Rectangle> plan = Map.of(Orb.PRAYER, new Rectangle(100, 100, 32, 32));
		PreparedOrb p = new PreparedOrb(Orb.PRAYER);
		assertTrue(p.prepare(1, (o, t) -> Optional.of(s), 0, 1, true, true, o -> 0, plan));
		Graphics2D g = new BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB).createGraphics();
		assertTrue(p.present(g, plan.get(Orb.PRAYER), 1, 0, 0));
		return p.labelBounds(plan.get(Orb.PRAYER), 1);
	}

	/** "Show orb icons: Inside at the top" must not lose the time line under the ring. */
	@Test
	public void theTimeLineStaysWithTheIconAtTheTop()
	{
		assertNotNull("icon in the middle: the time line is drawn", label(false));
		assertNotNull("icon at the top: the time line is drawn", label(true));
	}

	/** In the square looks the two lines stay inside the ring with the icon at the top. */
	@Test
	public void theTwoLinesStayInsideTheSquare()
	{
		BufferedImage icon = new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB);
		OrbState.Builder b = OrbState.builder().orb(Orb.PRAYER).look(OrbLook.SQUARE).text("44").level(0.4).fraction(1)
			.ringColour(Palette.PRAYER).discColour(Palette.PRAYER).icon(icon);
		BufferedImage plain = orb(b.build(), 1);
		BufferedImage two = orb(b.iconTop(true).secondLine("1:48").build(), 1);
		int c = plain.getWidth() / 2;
		int inner = OrbPainter.discRadius(1);
		int over = 0;
		for (int y = c + inner; y < two.getHeight(); y++)
		{
			for (int x = 0; x < two.getWidth(); x++)
			{
				over += plain.getRGB(x, y) != two.getRGB(x, y) ? 1 : 0;
			}
		}
		assertEquals("text pixels over the ring's bottom edge", 0, over);
	}

	/** The run icon (15 x 18, sprite 1069) on a flat bar is shown whole, or not at all where it would be a speck (under 17 wide). */
	@Test
	public void theIconFitsAFlatBar()
	{
		BufferedImage art = new BufferedImage(15, 18, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = art.createGraphics();
		g.setColor(Color.MAGENTA);
		g.fillRect(0, 0, 15, 18);
		g.dispose();
		// the drawn icon must hold the art's top and bottom rows
		g = art.createGraphics();
		g.setColor(Color.GREEN);
		g.fillRect(0, 0, 15, 2);
		g.setColor(Color.ORANGE);
		g.fillRect(0, 16, 15, 2);
		g.dispose();
		BufferedImage icon = OrbIcons.fit(art, 1);
		for (int width : new int[] {16, 17, 20, 30})
		{
			Rectangle face = new Rectangle(20, 20, 100, width);
			BufferedImage img = new BufferedImage(140, 70, BufferedImage.TYPE_INT_ARGB);
			g = img.createGraphics();
			BarPainter.paint(g, OrbState.builder().orb(Orb.RUN).look(OrbLook.BARS).text("").icon(icon).iconTop(true).level(0).build(),
				face, 1, 0, true, false);
			g.dispose();
			Rectangle all = new Rectangle(0, 0, 140, 70);
			assertEquals(width + ": the icon's top row shows", width >= 17, count(img, all, 0xFF00FF00) > 0);
			assertEquals(width + ": the icon's bottom row shows", width >= 17, count(img, all, Color.ORANGE.getRGB()) > 0);
		}
	}

	/** At 150 to 199 % the digits are one pixel wide, so their shadow sits one pixel away, not two. */
	@Test
	public void theShadowHugsTheDigits()
	{
		for (double scale : new double[] {1, 1.5, 1.9, 2})
		{
			BufferedImage img = orb(OrbState.builder().orb(Orb.HP).text("1").level(1).fraction(0).build(), scale);
			BufferedImage none = orb(OrbState.builder().orb(Orb.HP).text("").level(1).fraction(0).build(), scale);
			int m = scale < 2 ? 1 : 2;
			int right = -1;
			int shadow = -1;
			for (int y = 0; y < img.getHeight(); y++)
			{
				for (int x = 0; x < img.getWidth(); x++)
				{
					if (img.getRGB(x, y) != none.getRGB(x, y))
					{
						right = img.getRGB(x, y) == 0xFFFFFFFF ? Math.max(right, y) : right;
						shadow = img.getRGB(x, y) == 0xFF000000 ? Math.max(shadow, y) : shadow;
					}
				}
			}
			assertEquals("scale " + scale + ": rows from the digit's last row to the shadow's", m, shadow - right);
		}
	}

	/** The spec cost mark's two ticks are equally long whatever the regen ring shows (100 %, dagger at 25 %). */
	@Test
	public void theCostMarkIsSymmetrical()
	{
		OrbState.Builder b = OrbState.builder().orb(Orb.SPEC).text("").level(0.6).fraction(0.4).ringColour(Palette.SPEC)
			.discColour(Palette.SPEC);
		BufferedImage plain = orb(b.build(), 1);
		BufferedImage marked = orb(b.costMark(OptionalDouble.of(0.25)).build(), 1);
		int c = plain.getWidth() / 2;
		int left = 0;
		int right = 0;
		for (int y = 0; y < plain.getHeight(); y++)
		{
			for (int x = 0; x < plain.getWidth(); x++)
			{
				if (plain.getRGB(x, y) != marked.getRGB(x, y))
				{
					left += x < c ? 1 : 0;
					right += x >= c ? 1 : 0;
				}
			}
		}
		assertEquals("pixels of the left and right tick", left, right);
	}

	/** The number never paints on a bar's rim (silver rim, default run bar 100 x 16, 100 %). */
	@Test
	public void theNumberLeavesTheBarsRimWhole()
	{
		Rectangle face = new Rectangle(20, 20, 100, 16);
		int[] silver = new int[2];
		for (int i = 0; i < 2; i++)
		{
			BufferedImage img = new BufferedImage(140, 56, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = img.createGraphics();
			BarPainter.paint(g, OrbState.builder().orb(Orb.RUN).look(OrbLook.BARS).rim(RimStyle.SILVER).text(i == 0 ? "" : "54").level(0.5)
				.build(), face, 1, 0, true, false);
			g.dispose();
			silver[i] = count(img, new Rectangle(0, 0, 140, 56), 0xFFC7CCD2);
		}
		assertEquals("silver rim pixels without and with the number", silver[0], silver[1]);
	}

	/** Single orbs at the default 8 px gap: showing an unchanged picture allocates next to nothing per frame. */
	@Test
	public void anUnchangedOrbBesideANeighbourIsCheap()
	{
		Map<Orb, Rectangle> plan = new EnumMap<>(Orb.class);
		int x = 60;
		for (Orb o : Orb.STATUS_ORBS)
		{
			plan.put(o, new Rectangle(x, 100, 32, 32));
			x += 32 + 8;
		}
		OrbState s = OrbState.builder().orb(Orb.PRAYER).text("54").level(0.5).fraction(0.5).build();
		PreparedOrb p = new PreparedOrb(Orb.PRAYER);
		Graphics2D g = new BufferedImage(600, 300, BufferedImage.TYPE_INT_ARGB).createGraphics();
		com.sun.management.ThreadMXBean bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
		long id = Thread.currentThread().getId();
		long bytes = 0;
		for (int i = 0; i < 6000; i++)
		{
			long a = bean.getThreadAllocatedBytes(id);
			p.prepare(i, (o, t) -> Optional.of(s), i, 1, false, true, o -> 0, plan);
			p.present(g, plan.get(Orb.PRAYER), i, 0, 0);
			bytes += i >= 3000 ? bean.getThreadAllocatedBytes(id) - a : 0;
		}
		assertEquals("painted once", 1, p.repaints);
		assertTrue("bytes per frame for one unchanged orb: " + bytes / 3000, bytes / 3000 < 1000);
	}

	/** The soft low-prayer pulse does not build a new disc on every frame. */
	@Test
	public void theSoftPulseReusesItsDiscs()
	{
		PreparedOrb p = new PreparedOrb(Orb.PRAYER);
		Map<Orb, Rectangle> plan = Map.of(Orb.PRAYER, new Rectangle(100, 100, 32, 32));
		long before = 0;
		for (int i = 0; i < 960; i++)
		{
			long now = i * 1000L / 240;
			double pulse = 0.35 * (1 - Math.cos(now % 2000 * Math.PI / 1000));
			OrbState s = OrbState.builder().orb(Orb.PRAYER).text("9").level(0.09).fraction(0.5).pulse(pulse).build();
			if (i == 480)
			{
				before = OrbPainter.discRebuilds();
			}
			p.prepare(i, (o, t) -> Optional.of(s), now, 1, false, false, o -> 0, plan);
		}
		long built = OrbPainter.discRebuilds() - before;
		assertTrue("discs built in the second 2 s pulse (480 frames): " + built, built <= 96);
	}

	/** Reused discs never mix up two pulse steps, with the default and with the player's own inner colour. */
	@Test
	public void everyPulseStepKeepsItsOwnColour()
	{
		for (boolean own : new boolean[] {false, true})
		{
			java.util.Set<Integer> seen = new java.util.HashSet<>();
			for (int k = 0; k <= 21; k++)
			{
				OrbState.Builder b = OrbState.builder().orb(Orb.PRAYER).text("").level(1).fraction(0).discColour(Palette.PRAYER).pulse(k / 30.0);
				BufferedImage img = orb((own ? b.customDiscColour(new Color(0x204060)) : b).build(), 1);
				seen.add(img.getRGB(img.getWidth() / 2, img.getHeight() / 2));
			}
			assertEquals("own colour " + own, 22, seen.size());
		}
	}

	private static BufferedImage bar(OrbState s, Rectangle face)
	{
		BufferedImage img = new BufferedImage(face.x * 2 + face.width, face.y * 2 + face.height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		BarPainter.paint(g, s, face, 1, 0, true, false);
		g.dispose();
		return img;
	}

	private static int differing(BufferedImage a, BufferedImage b, Rectangle in)
	{
		int n = 0;
		for (int y = in.y; y < in.y + in.height; y++)
		{
			for (int x = in.x; x < in.x + in.width; x++)
			{
				n += a.getRGB(x, y) != b.getRGB(x, y) ? 1 : 0;
			}
		}
		return n;
	}

	/** The Rondache's "usable at 10 of 20 charges" mark belongs to the charges (the rail), not to the energy fill. */
	@Test
	public void theChargeMarkSitsOnTheChargeRail()
	{
		Rectangle face = new Rectangle(20, 20, 100, 16);
		OrbState.Builder b = OrbState.builder().orb(Orb.SPEC).look(OrbLook.BARS).text("").level(0.8).fraction(0.35)
			.ringColour(Palette.SPEC).discColour(Palette.SPEC);
		BufferedImage plain = bar(b.build(), face);
		BufferedImage marked = bar(b.costNotch(OptionalDouble.of(0.5)).build(), face);
		assertEquals("pixels of the mark on the energy fill", 0, differing(plain, marked, BarGeometry.body(Orb.SPEC, face, 1)));
		assertTrue("the mark on the rail", differing(plain, marked, BarGeometry.rail(Orb.SPEC, face, 1)) > 0);
	}

	/** What the settings say: the extra line shows on a prayer bar 31 wide at any scale from 100 %, never on a flat bar. */
	@Test
	public void theExtraLineShowsWhereTheSettingsSay() throws Exception
	{
		assertEquals(0, extraLine(Orb.PRAYER, 20, 1));
		assertEquals(0, extraLine(Orb.SPEC, 40, 1));
		assertEquals("no narrower bar fits it at 100 %", 0, extraLine(Orb.PRAYER, 30, 1));
		for (double scale : new double[] {1, 1.25, 1.5, 1.75, 2})
		{
			assertTrue("31 wide at " + scale, extraLine(Orb.PRAYER, 31, scale) > 0);
		}
		java.util.function.Function<String, String> text = name ->
		{
			try
			{
				return com.superorbs.SuperOrbsConfig.class.getMethod(name).getAnnotation(net.runelite.client.config.ConfigItem.class).description();
			}
			catch (NoSuchMethodException e)
			{
				throw new AssertionError(e);
			}
		};
		assertTrue(text.apply("prayerTextMode").contains("on Bars only if wide enough"));
		assertTrue(text.apply("specRondache").contains("not on Bars"));
	}

	private static int extraLine(Orb o, int width, double scale)
	{
		Dimension d = BarGeometry.face(o, 100, width, scale);
		Rectangle face = new Rectangle(20, 20, d.width, d.height);
		BufferedImage[] shots = new BufferedImage[2];
		for (int i = 0; i < 2; i++)
		{
			shots[i] = new BufferedImage(d.width + 40, d.height + 40, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = shots[i].createGraphics();
			BarPainter.paint(g, OrbState.builder().orb(o).look(OrbLook.BARS).text("44").secondLine(i == 0 ? "" : "9:48").level(0.4).build(),
				face, scale, 0, true, false);
			g.dispose();
		}
		return differing(shots[0], shots[1], new Rectangle(0, 0, d.width + 40, d.height + 40));
	}

	/** The "a prayer is on" glow goes round the whole prayer bar, its timer rail included (as the hover glow does). */
	@Test
	public void thePrayerGlowGoesRoundTheWholeBar()
	{
		Rectangle face = new Rectangle(20, 20, 20, 100);
		BufferedImage lit = bar(OrbState.builder().orb(Orb.PRAYER).look(OrbLook.BARS).text("").level(0.5).fraction(0.5).lit(true)
			.ringColour(Palette.PRAYER).discColour(Palette.PRAYER).build(), face);
		int y = face.y + face.height / 2;
		assertTrue("glow right of the bar", lit.getRGB(face.x + face.width + 1, y) >>> 24 > 0);
		assertTrue("glow left of the bar (outside its rail)", lit.getRGB(face.x - 2, y) >>> 24 > 0);
	}

	/** The default compass repaints in every frame while the camera turns, so it must stay cheap (was 37 KB a frame). */
	@Test
	public void theTurningCompassIsCheap() throws Exception
	{
		PreparedOrb p = new PreparedOrb(Orb.COMPASS);
		Map<Orb, Rectangle> plan = Map.of(Orb.COMPASS, new Rectangle(100, 100, 32, 32));
		BufferedImage art = CompassWedges.withoutNorthLetter(compassArt());
		com.sun.management.ThreadMXBean bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
		long id = Thread.currentThread().getId();
		long bytes = 0;
		for (int i = 0; i < 4000; i++)
		{
			double turn = i / 45.0;
			OrbState s = OrbState.builder().orb(Orb.COMPASS).look(OrbLook.RINGS).icon(art).iconRotation(turn).compassDiameter(35).solidBorder(true)
				.compassWedges(new CompassWedges(-1, false, false, true, turn, true, Color.WHITE, Color.WHITE, new Color(0x640000), Color.BLACK,
					Color.RED, false)).build();
			long a = bean.getThreadAllocatedBytes(id);
			assertTrue(p.prepare(i, (o, t) -> Optional.of(s), i, 1, false, true, o -> 0, plan));
			bytes += i >= 2000 ? bean.getThreadAllocatedBytes(id) - a : 0;
		}
		assertTrue("bytes per turned frame: " + bytes / 2000, bytes / 2000 < 12_000);
	}
}
