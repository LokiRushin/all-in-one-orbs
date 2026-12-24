package com.superorbs;

import com.superorbs.data.Cfg;
import com.superorbs.layout.Arrangement;
import com.superorbs.model.*;
import com.superorbs.overlay.*;
import com.superorbs.render.OrbPainter;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import org.junit.*;
import static org.junit.Assert.*;

/** "Number size" and "Number place": where the number goes, what stays where it is, and when it falls back. */
public class NumberPlaceTest
{
	private static final List<NumberPlace> OUTSIDE = List.of(NumberPlace.ABOVE, NumberPlace.BELOW, NumberPlace.LEFT, NumberPlace.RIGHT);
	private final List<GameToScreen> games = new ArrayList<>();

	@After
	public void close()
	{
		games.forEach(GameToScreen::shutDown);
		games.clear();
	}

	/** The status orbs, separate and far apart unless the settings group them; still pictures only. */
	private GameToScreen game(Object... settings)
	{
		List<Object> kv = new ArrayList<>(Arrays.asList("groupOrbs", false, "flickLine", false, "lowPrayerFlash", false,
			"hpRegenLine", false, "orbEnabled_COMPASS", false));
		kv.addAll(Arrays.asList(settings));
		var g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, kv.toArray()));
		games.add(g);
		g.frameImageWidth = 1000;
		g.frameImageHeight = 800;
		g.keep = false;
		for (var o : g.overlays())
			if (o instanceof SingleOrbOverlay)
			{
				int i = ((SingleOrbOverlay) o).anchorOrb().ordinal();
				((SingleOrbOverlay) o).setPreferredLocation(new Point(i % 2 == 0 ? 120 : 600, i < 2 ? 260 : 600));
			}
			else if (o instanceof OrbBounds)
				((net.runelite.client.ui.overlay.Overlay) o).setPreferredLocation(new Point(300, 300));
		g.hp(84, 99).prayer(34, 99).energy(6000, true).spec(50).frame();
		return g;
	}

	private GameToScreen.Frame settled(Object... settings)
	{
		return settled(game(settings));
	}

	private static GameToScreen.Frame settled(GameToScreen g)
	{
		for (int i = 0; i < 8; i++)
			g.tick().frame();
		for (int i = 0; i < 60 && g.frame().canvas.size() < 4; i++)
			g.frame();
		return g.frame();
	}

	private static Rectangle changed(BufferedImage a, BufferedImage b, Rectangle where, boolean inside)
	{
		var box = new Rectangle(-1, -1);
		for (int y = 0; y < a.getHeight(); y++)
			for (int x = 0; x < a.getWidth(); x++)
				if (a.getRGB(x, y) != b.getRGB(x, y) && where.contains(x, y) == inside)
					box.add(new Rectangle(x, y, 1, 1));
		return box;
	}

	private static Rectangle bounds(GameToScreen g, Orb orb)
	{
		for (var o : g.overlays())
			if (o instanceof SingleOrbOverlay && ((SingleOrbOverlay) o).anchorOrb() == orb)
				return ((SingleOrbOverlay) o).labelBounds(orb, ((SingleOrbOverlay) o).drawnFrame(orb));
		return null;
	}

	private static int differing(BufferedImage a, BufferedImage b)
	{
		int n = 0;
		for (int y = 0; y < a.getHeight(); y++)
			for (int x = 0; x < a.getWidth(); x++)
				if (a.getRGB(x, y) != b.getRGB(x, y))
					n++;
		return n;
	}

	/** Pictures to look at (folder in NUMBER_SHEETS); nothing without it. */
	private static void keep(String name, GameToScreen.Frame f, Orb... orbs)
	{
		String dir = System.getenv("NUMBER_SHEETS");
		if (dir == null)
			return;
		Rectangle all = null;
		for (Orb o : orbs)
			all = all == null ? grown(f.canvas.get(o), 45) : all.union(grown(f.canvas.get(o), 45));
		all = all.intersection(new Rectangle(f.img.getWidth(), f.img.getHeight()));
		try
		{
			javax.imageio.ImageIO.write(f.img.getSubimage(all.x, all.y, all.width, all.height), "png", new java.io.File(dir, name + ".png"));
		}
		catch (java.io.IOException e)
		{
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static Rectangle grown(Rectangle r, int by)
	{
		var g = new Rectangle(r);
		g.grow(by, by);
		return g;
	}

	/** Every look, place and orb: the number is gone from the orb, stands clear of it on the right side, nothing moved. */
	@Test
	public void theNumberStandsBesideEveryOrb()
	{
		int checked = 0;
		for (OrbLook look : OrbLook.values())
			for (int percent : new int[] {60, 100, 200})
			{
				close();
				var plain = game("look", look, "scalePercent", percent);
				var before = settled(plain);
				var none = settled("look", look, "scalePercent", percent, "showNumber_HP", false, "showNumber_PRAYER", false,
					"showNumber_RUN", false, "showNumber_SPEC", false);
				for (NumberPlace place : OUTSIDE)
				{
					var g = game("look", look, "scalePercent", percent, "numberPlace", place, "numberSize", percent == 100 ? NumberSize.LARGE : NumberSize.NORMAL);
					var f = settled(g);
					assertEquals("nothing moves", before.canvas, f.canvas);
					keep("one-" + look + "-" + percent + "-" + place, f, f.canvas.keySet().iterator().next());
					for (Orb o : Orb.STATUS_ORBS)
					{
						String now = look + " " + percent + " " + place + " " + o;
						assertEquals(now + ": the click box", plain.buttonBox(o), g.buttonBox(o));
						Rectangle face = f.canvas.get(o);
						checked++;
						assertTrue(now + ": no number left inside", changed(none.img, f.img, face, true).isEmpty());
						var room = grown(face, 85);
						var n = changed(none.img.getSubimage(room.x, room.y, room.width, room.height),
							f.img.getSubimage(room.x, room.y, room.width, room.height), new Rectangle(), false);
						assertFalse(now + ": a number", n.isEmpty());
						n.translate(room.x, room.y);
						int margin = look == OrbLook.BARS ? (int) Math.round(percent / 50.0) + 1 : OrbPainter.outerMargin(face);
						assertTrue(now + ": clear of the rim " + n + face, !n.intersects(grown(face, margin)));
						assertEquals(now, place == NumberPlace.ABOVE ? -1 : place == NumberPlace.BELOW ? 1 : 0, Integer.compare(n.y + n.height / 2, face.y + face.height / 2) * (n.y >= face.y && n.getMaxY() <= face.getMaxY() ? 0 : 1));
						assertEquals(now, place == NumberPlace.LEFT, n.getMaxX() <= face.x);
						assertEquals(now, place == NumberPlace.RIGHT, n.x >= face.getMaxX());
					}
				}
			}
		assertTrue("numbers looked at: " + checked, checked >= 240);
	}

	/** At the canvas edge the number goes inside, exactly as with the default setting. */
	@Test
	public void withoutRoomItStaysInside()
	{
		for (OrbLook look : List.of(OrbLook.RINGS, OrbLook.BARS))
		{
			var pictures = new ArrayList<BufferedImage>();
			for (NumberPlace place : List.of(NumberPlace.INSIDE, NumberPlace.LEFT, NumberPlace.ABOVE, NumberPlace.BELOW))
			{
				var g = game("look", look, "numberPlace", place);
				for (var o : g.overlays())
					if (o instanceof SingleOrbOverlay && ((SingleOrbOverlay) o).anchorOrb() == Orb.HP)
						((net.runelite.client.ui.overlay.Overlay) o).setPreferredLocation(new Point(3, place == NumberPlace.BELOW ? 900 : 3));
				var f = settled(g);
				var hp = f.canvas.get(Orb.HP);
				assertTrue(hp + "", hp.x < 10 && (hp.y < 10 || hp.getMaxY() > 780));
				pictures.add(f.orbImage(Orb.HP, 0));
				assertEquals(look + " " + place, 0, differing(pictures.get(0), f.orbImage(Orb.HP, 0)));
			}
		}
	}

	/** A tight group keeps its places; a number never touches another orb, and one without room is inside. */
	@Test
	public void inAGroupNothingMovesAndNoNumberTouchesAnother()
	{
		for (OrbLook look : OrbLook.values())
			for (Arrangement a : Arrangement.values())
				for (int gap : new int[] {0, 8, 30})
				{
					Object[] base = {"groupOrbs", true, "look", look, "arrangement", a, "gap", gap, "orbEnabled_COMPASS", true, "numberSize", NumberSize.LARGE};
					close();
					var before = settled(base);
					for (NumberPlace place : OUTSIDE)
					{
						var kv = new ArrayList<>(Arrays.asList(base));
						kv.addAll(Arrays.asList("numberPlace", place));
						var g = game(kv.toArray());
						var f = settled(g);
						String now = look + " " + a + " " + gap + " " + place;
						assertEquals(now, before.canvas, f.canvas);
						var numbers = new EnumMap<Orb, Rectangle>(Orb.class);
						for (Orb o : Orb.STATUS_ORBS)
							for (var ov : g.overlays())
							{
								if (!(ov instanceof OrbBounds))
									continue;
								var n = ((OrbBounds) ov).labelBounds(o, ((OrbBounds) ov).drawnFrame(o));
								if (n == null)
									continue;
								for (var other : f.canvas.entrySet())
									assertFalse(now + " " + o + " on " + other.getKey(), other.getValue().intersects(n));
								for (var other : numbers.entrySet())
									assertFalse(now + " " + o + " on the number of " + other.getKey(), other.getValue().intersects(n));
								numbers.put(o, n);
							}
						keep("group-" + look + "-" + a + "-" + gap + "-" + place, f, Orb.STATUS_ORBS.toArray(new Orb[0]));
						if (look != OrbLook.BARS)
							assertTrue(now + ": all or none " + numbers, numbers.isEmpty() || numbers.size() == 4);
						if (gap == 30)
							assertFalse(now + ": outside", numbers.isEmpty());
						assertTrue(now + ": one size " + numbers, numbers.values().stream().map(r -> r.height).distinct().count() < 2);
						if (gap == 8 && look == OrbLook.BARS && (place == NumberPlace.ABOVE || place == NumberPlace.BELOW))
							assertEquals(now + ": a smaller number outside, not one inside " + numbers + f.canvas, 4, numbers.size());
						if (gap == 8 && a == Arrangement.ROW && look == OrbLook.BARS && place == NumberPlace.ABOVE)
							assertEquals(now + ": the bold one", 12, numbers.get(Orb.SPEC).height);
						if (gap == 0 && a == Arrangement.ROW && look != OrbLook.BARS)
							assertEquals(now, place == NumberPlace.LEFT || place == NumberPlace.RIGHT, numbers.isEmpty());
					}
				}
	}

	/** The run time keeps its place in or under the orb; with the number below as well they do not touch. */
	@Test
	public void theTimeStaysWithTheOrb()
	{
		for (OrbLook look : OrbLook.values())
			for (NumberPlace place : NumberPlace.values())
				for (int percent : new int[] {60, 100, 200})
				{
					close();
					var g = game("look", look, "numberPlace", place, "runTextMode", RunTextMode.TIME_LEFT, "scalePercent", percent);
					org.mockito.Mockito.when(g.client.getWeight()).thenReturn(20);
					g.energy(6000, true).tick().frame();
					var f = g.energy(5920, true).tick().frame();
					assertEquals("1:07", g.lastState(Orb.RUN).secondLine);
					assertEquals("59", g.lastState(Orb.RUN).text);
					Orb orb = f.canvas.containsKey(Orb.RUN) ? Orb.RUN : null;
					if (orb != null)
					{
						var noTime = g.energy(5920, false).ticks(4).frame();
						assertEquals("", g.lastState(orb).secondLine);
						var room = grown(f.canvas.get(orb), 60);
						assertTrue(look + " " + place + " " + percent + ": the time shows", differing(noTime.img.getSubimage(room.x, room.y, room.width, room.height),
							f.img.getSubimage(room.x, room.y, room.width, room.height)) > 25);
					}
					var standing = bounds(g, orb);
					g.energy(5840, true).tick().frame();
					assertEquals("1:06", g.lastState(Orb.RUN).secondLine);
					var running = bounds(g, orb);
					if (place == NumberPlace.BELOW)
					{
						assertNotNull(standing);
						assertEquals("the number does not jump when the time comes", standing, running);
					}
					keep("time-" + look + "-" + percent + "-" + place, f, f.canvas.containsKey(Orb.RUN) ? Orb.RUN : Orb.HP);
				}
	}

	/** A hidden orb has no number either, and one under the mouse keeps all of it. */
	@Test
	public void hiddenAndHovered()
	{
		for (OrbLook look : OrbLook.values())
		{
			var hidden = game("look", look, "numberPlace", NumberPlace.LEFT, "hideWhenIdle", HideIdle.OUT_OF_COMBAT);
			var f = hidden.hp(99, 99).prayer(99, 99).energy(10000, false).spec(100).ticks(20).frame();
			var r = grown(f.canvas.get(Orb.HP), 50);
			for (int y = r.y; y < r.y + r.height; y++)
				for (int x = r.x; x < r.x + r.width; x++)
					assertEquals(look + " " + x + "," + y, 0, f.img.getRGB(x, y));
			Object[] row = {"look", look, "numberPlace", NumberPlace.ABOVE, "numberSize", NumberSize.LARGE, "groupOrbs", true, "gap", 0, "orbEnabled_COMPASS", true};
			var g = game(row);
			var still = settled(g);
			var hp = still.canvas.get(Orb.HP);
			var over = g.hoverOn(Orb.HP).frame();
			var above = new Rectangle(hp.x - 10, hp.y - 30, hp.width + 20, 30 - OrbPainter.outerMargin(hp) - 1);
			assertEquals(look + "", 0, differing(still.img.getSubimage(above.x, above.y, above.width, above.height), over.img.getSubimage(above.x, above.y, above.width, above.height)));
			assertTrue(look + "", differing(still.img, over.img) > 0);
		}
	}

	/** Separate orbs close together: the one without room keeps its number inside. A dimmed number is darker outside too. */
	@Test
	public void separateNeighboursAndDimmed()
	{
		var pictures = new EnumMap<NumberPlace, GameToScreen.Frame>(NumberPlace.class);
		for (NumberPlace place : List.of(NumberPlace.INSIDE, NumberPlace.LEFT))
		{
			var g = game("numberPlace", place);
			for (var o : g.overlays())
				if (o instanceof SingleOrbOverlay && ((SingleOrbOverlay) o).anchorOrb() == Orb.PRAYER)
					((SingleOrbOverlay) o).setPreferredLocation(new Point(165, 260));
			pictures.put(place, settled(g));
			if (place == NumberPlace.LEFT)
			{
				assertNull(bounds(g, Orb.PRAYER));
				assertNotNull(bounds(g, Orb.HP));
			}
		}
		assertEquals(0, differing(pictures.get(NumberPlace.INSIDE).orbImage(Orb.PRAYER, 0), pictures.get(NumberPlace.LEFT).orbImage(Orb.PRAYER, 0)));
		int[] light = new int[2];
		for (int i = 0; i < 2; i++)
		{
			var g = game("numberPlace", NumberPlace.LEFT, "dimWhenOff", i == 1);
			var f = settled(g.energy(6000, false));
			assertEquals(i == 1, g.lastState(Orb.RUN).dimmed);
			var n = bounds(g, Orb.RUN);
			for (int y = n.y; y < n.y + n.height; y++)
				for (int x = n.x; x < n.x + n.width; x++)
					light[i] = Math.max(light[i], f.img.getRGB(x, y) >> 8 & 0xFF);
		}
		assertTrue(light[0] + " " + light[1], light[1] < light[0] * 0.9 && light[1] > light[0] * 0.7);
	}

	/** A separate orb between two others: the number is on the same side, in the same size, whatever it says. */
	@Test
	public void theNumberStaysPutWhateverItSays()
	{
		for (NumberSize size : NumberSize.values())
			for (int x = 175; x < 230; x += 6)
			{
				close();
				var g = game("numberPlace", NumberPlace.LEFT, "showPercent", true, "numberSize", size);
				for (var o : g.overlays())
					if (o instanceof SingleOrbOverlay && ((SingleOrbOverlay) o).anchorOrb() == Orb.SPEC)
						((SingleOrbOverlay) o).setPreferredLocation(new Point(x, 260));
				var boxes = new HashSet<Rectangle>();
				for (int percent : new int[] {5, 50, 100})
				{
					settled(g.spec(percent));
					assertEquals(percent + "%", g.lastState(Orb.SPEC).text);
					boxes.add(bounds(g, Orb.SPEC));
				}
				assertEquals(size + " " + x + " " + boxes, 1, boxes.size());
			}
	}

	/** Large is bigger where it fits, Small only where the font has a smaller step; the orb itself stays the same. */
	@Test
	public void sizesAreWholePixelFontsOrTheNormalOne()
	{
		for (OrbLook look : OrbLook.values())
			for (int percent : new int[] {60, 100, 150, 200})
			{
				close();
				var normal = settled("look", look, "scalePercent", percent);
				Orb orb = normal.canvas.containsKey(Orb.HP) ? Orb.HP : normal.canvas.keySet().iterator().next();
				for (NumberSize size : List.of(NumberSize.SMALL, NumberSize.LARGE))
				{
					var f = settled("look", look, "scalePercent", percent, "numberSize", size);
					int d = differing(normal.orbImage(orb, 9), f.orbImage(orb, 9));
					String now = look + " " + percent + " " + size + " " + d;
					if (size == NumberSize.SMALL)
						assertEquals(now, percent == 200, d > 0);
					else if (percent >= 100 && look != OrbLook.BARS)
						assertTrue(now, d > 20);
					keep("size-" + look + "-" + percent + "-" + size, f, orb);
				}
			}
	}
}
