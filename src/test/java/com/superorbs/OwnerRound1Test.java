package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbBounds;
import com.superorbs.render.OrbPainter;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.EnumMap;
import java.util.Map;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.After;
import org.junit.Test;

/** Owner play-test round 1 (2026-12-07). */
public class OwnerRound1Test
{
	/** The owner's canvas (RuneMod, laptop) and saved single spots, RIGHT/BOTTOM origin. */
	static final int CW = 1131;
	static final int CH = 607;
	static final Map<Orb, Point> SAVED = new EnumMap<>(Orb.class);

	static
	{
		SAVED.put(Orb.HP, new Point(-242, -281));
		SAVED.put(Orb.PRAYER, new Point(-244, -257));
		SAVED.put(Orb.RUN, new Point(-176, -312));
		SAVED.put(Orb.SPEC, new Point(-210, -312));
	}

	/** RuneLite's convertOriginToAbsolute for RIGHT/BOTTOM. */
	static Point canvas(Point saved)
	{
		return new Point(CW + saved.x, CH + saved.y);
	}

	@After
	public void tearDown()
	{
		System.clearProperty(Failsafe.PROPERTY);
	}

	static Overlay single(GameToScreen g, Orb o)
	{
		for (Overlay ov : g.overlays())
		{
			if (ov instanceof OrbBounds && ((OrbBounds) ov).anchorOrb() == o && ov.getName().equals("SuperOrbs" + o))
			{
				return ov;
			}
		}
		return null;
	}

	/** The owner's singles: RuneLite loaded the saved spots as they are (relative to the bottom-right corner). */
	static GameToScreen ownerSingles(Map<Orb, Point> saved)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.EVERYTHING, "groupOrbs", false, "scalePercent", 100,
			"gap", 1));
		g.resizeCanvas(CW, CH);
		g.checkR1 = false;
		for (Orb o : Orb.STATUS_ORBS)
		{
			Overlay ov = single(g, o);
			assertNotNull(o + " single overlay", ov);
			g.origin.put(ov, () -> new Point(g.canvasW, g.canvasH));
			ov.setPreferredLocation(new Point(saved.get(o)));
		}
		g.hpButtonShown(true);
		g.specButtonShown(true);
		// (the harness's first two frames drew every single at 0,0 before the spots were set: all but HP were handed
		// back then, and come back once the dry run has passed for RETRY_AFTER_FRAMES frames)
		for (int i = 0; i < SuperOrbsPlugin.RETRY_AFTER_FRAMES + 10; i++)
		{
			g.frame();
		}
		return g;
	}

	static Point centre(Rectangle r)
	{
		return new Point((int) Math.round(r.getCenterX()), (int) Math.round(r.getCenterY()));
	}

	static void assertApart(Frame f)
	{
		int r = OrbPainter.radius(1.0);
		for (Orb a : Orb.STATUS_ORBS)
		{
			for (Orb b : Orb.STATUS_ORBS)
			{
				if (a.ordinal() < b.ordinal() && f.canvas.containsKey(a) && f.canvas.containsKey(b))
				{
					double d = centre(f.canvas.get(a)).distance(centre(f.canvas.get(b)));
					assertTrue(a + " and " + b + " rings overlap: " + d + " px apart", d > 2 * r);
				}
			}
		}
	}

	static void assertAllOurs(GameToScreen g, Frame f)
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " ring drawn", f.painted.contains(o) && f.drawn(o));
			assertFalse(o + " game orb hidden (ours)", f.gameOrbVisible(o));
			// the click button sits on the ring as drawn
			Point c = centre(f.canvas.get(o));
			Point b = g.buttonCentre(o);
			assertTrue(o + " button " + b + " on ring " + c, Math.abs(b.x - c.x) <= 1 && Math.abs(b.y - c.y) <= 1);
		}
	}

	/** A1: with the owner's spots all four rings are ours within a few frames, prayer just under HP, nothing saved. */
	@Test
	public void a1OwnerSpotsDrawAllFourRings()
	{
		GameToScreen g = ownerSingles(SAVED);
		Frame f = null;
		for (int i = 0; i < 5; i++)
		{
			f = g.frame();
		}
		assertAllOurs(g, f);
		assertApart(f);
		int pad = OrbPainter.radius(1.0); // RuneLite's box is the face: its corner is the centre less the radius
		for (Orb o : new Orb[] {Orb.HP, Orb.RUN, Orb.SPEC})
		{
			Point tl = canvas(SAVED.get(o));
			assertEquals(o + " stays on its own spot", new Point(tl.x + pad, tl.y + pad), centre(f.canvas.get(o)));
			assertEquals(o + " location untouched", SAVED.get(o), single(g, o).getPreferredLocation());
		}
		Point want = canvas(SAVED.get(Orb.PRAYER));
		want.translate(pad, pad);
		Point at = centre(f.canvas.get(Orb.PRAYER));
		assertTrue("prayer moved only to the nearest free spot: " + at + " vs " + want, at.distance(want) <= 12);
		assertTrue("prayer below HP, as the owner put it", at.y > centre(f.canvas.get(Orb.HP)).y);
		assertTrue("RuneLite saved nothing (the saved spot is unchanged)", g.savedOverlays.isEmpty());
		// and it stays that way: no blinking, no hand-back later
		for (int i = 0; i < 300; i++)
		{
			f = g.frame();
			assertAllOurs(g, f);
		}
	}

	/** Control: the same setup with prayer at a clear spot draws all four with nothing moved (what the fix leaves). */
	@Test
	public void a1ControlPrayerAtAClearSpotIsLeftAlone()
	{
		Map<Orb, Point> clear = new EnumMap<>(SAVED);
		clear.put(Orb.PRAYER, new Point(-244, -200));
		GameToScreen g = ownerSingles(clear);
		Frame f = null;
		for (int i = 0; i < 40; i++)
		{
			f = g.frame();
		}
		assertAllOurs(g, f);
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertEquals(o + " location untouched", clear.get(o), single(g, o).getPreferredLocation());
		}
	}

	/** A1: a drag that ends on another ring settles the dragged ring at the nearest free spot, the other one stays. */
	@Test
	public void a1DragOntoAnotherRingSettlesTheDraggedRing()
	{
		GameToScreen g = ownerSingles(SAVED);
		Frame f = null;
		for (int i = 0; i < 5; i++)
		{
			f = g.frame();
		}
		Point prayerAt = centre(f.canvas.get(Orb.PRAYER));
		Point hpAt = centre(f.canvas.get(Orb.HP));
		// the player Alt-drags RUN and lets go right on top of prayer (RuneLite sets the location in its own terms)
		Overlay run = single(g, Orb.RUN);
		int pad = OrbPainter.radius(1.0); // RuneLite's box is the face: its corner is the centre less the radius
		Point drop = new Point(prayerAt.x - pad - CW, prayerAt.y - pad - CH + 3);
		run.setPreferredLocation(drop);
		for (int i = 0; i < 5; i++)
		{
			f = g.frame();
		}
		assertAllOurs(g, f);
		assertApart(f);
		assertEquals("prayer stays where it was", prayerAt, centre(f.canvas.get(Orb.PRAYER)));
		assertEquals("HP stays where it was", hpAt, centre(f.canvas.get(Orb.HP)));
		Point dropped = new Point(drop.x + CW + pad, drop.y + CH + pad);
		assertTrue("run settled next to where it was dropped", centre(f.canvas.get(Orb.RUN)).distance(dropped) <= 40);
		assertTrue(g.savedOverlays.isEmpty());
		// prayer was not the one moved: dragging RUN away again leaves prayer exactly where it is
		run.setPreferredLocation(new Point(-100, -100));
		for (int i = 0; i < 5; i++)
		{
			f = g.frame();
		}
		assertEquals(prayerAt, centre(f.canvas.get(Orb.PRAYER)));
		assertEquals("run on its new spot", new Point(CW - 100 + pad, CH - 100 + pad), centre(f.canvas.get(Orb.RUN)));
	}

	/** A1: "Move orbs as a group" off with no saved single spots: each ring starts where it sat in the group. */
	@Test
	public void a1GroupOffStartsEachRingWhereItSatInTheGroup()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.EVERYTHING, "scalePercent", 100, "gap", 12));
		g.checkR1 = false;
		g.writesStick = true;
		for (Overlay o : g.overlays())
		{
			if (o instanceof OrbBounds)
			{
				o.setPreferredLocation(new Point(500, 400));
			}
		}
		Frame f = null;
		for (int i = 0; i < 10; i++)
		{
			f = g.frame();
		}
		Map<Orb, Point> inGroup = new EnumMap<>(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " drawn in the group", f.drawn(o));
			inGroup.put(o, centre(f.canvas.get(o)));
		}
		g.written.put("groupOrbs", false);
		g.configChanged("groupOrbs", "false");
		g.runQueued();
		for (int i = 0; i < 10; i++)
		{
			f = g.frame();
		}
		assertAllOurs(g, f);
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertEquals(o + " starts where it sat in the group", inGroup.get(o), centre(f.canvas.get(o)));
			assertTrue(o + " spot saved", g.savedOverlays.contains(single(g, o)));
		}
	}

	/** The hypothesis on its own: the dry run of the click boxes at the owner's spots fails prayer and only prayer. */
	@Test
	public void a1HypothesisPrayerFailsTheDryRunAtTheOwnersSpots()
	{
		int pad = OrbPainter.pad(1.0);
		int r = OrbPainter.radius(1.0);
		Map<Orb, Rectangle> planned = new EnumMap<>(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
		{
			Point tl = canvas(SAVED.get(o));
			planned.put(o, new Rectangle(tl.x + pad - r, tl.y + pad - r, 2 * r, 2 * r));
		}
		java.util.Map<Orb, java.util.List<java.awt.Dimension>> buttons = new EnumMap<>(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
		{
			// the game's buttons (live dump): 50 x 26, prayer 49 wide, spec 25 high
			buttons.put(o, java.util.Collections.singletonList(new java.awt.Dimension(o == Orb.PRAYER ? 49 : 50,
				o == Orb.SPEC ? 25 : 26)));
		}
		assertEquals(java.util.EnumSet.of(Orb.PRAYER),
			com.superorbs.nativeorbs.NativeOrbs.overlapFailures(com.superorbs.render.OrbShape.CIRCLE, planned, buttons));
	}

	/** The layout on its own: deterministic, inside the canvas, the first ring keeps its spot. */
	@Test
	public void a1SingleSpotsIsDeterministicAndStaysInsideTheCanvas()
	{
		java.util.List<java.awt.Dimension> b = java.util.Collections.singletonList(new java.awt.Dimension(50, 26));
		Map<Orb, java.util.List<java.awt.Dimension>> sizes = new EnumMap<>(Orb.class);
		Map<Orb, Point> want = new EnumMap<>(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
		{
			sizes.put(o, b);
			want.put(o, new Point(40, 40)); // all four on one spot in the top-left corner
		}
		java.util.List<Orb> order = Orb.STATUS_ORBS;
		Map<Orb, com.superorbs.overlay.Footprint> feet = new EnumMap<>(Orb.class);
		for (Orb o : order)
		{
			feet.put(o, com.superorbs.overlay.Footprint.orb(16, 36));
		}
		Map<Orb, Point> a = com.superorbs.overlay.SingleSpots.settleFootprints(order, want, sizes, feet, Map.of(), 400, 300,
			com.superorbs.render.OrbShape.CIRCLE, 1, java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Set.of(), java.util.List.of());
		Map<Orb, Point> again = com.superorbs.overlay.SingleSpots.settleFootprints(order, want, sizes, feet, Map.of(), 400, 300,
			com.superorbs.render.OrbShape.CIRCLE, 1, java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Set.of(), java.util.List.of());
		assertEquals(a, again);
		assertEquals("HP keeps its spot", new Point(40, 40), a.get(Orb.HP));
		for (Orb o : Orb.STATUS_ORBS)
		{
			Point p = a.get(o);
			assertTrue(o + " inside: " + p, p.x >= 36 && p.y >= 36 && p.x <= 400 - 36 && p.y <= 300 - 36);
			for (Orb q : Orb.STATUS_ORBS)
			{
				assertTrue(o + "/" + q, o == q || p.distance(a.get(q)) > 32);
			}
		}
	}

	// ---- A2: the extra line as a label under the ring where it does not fit inside the disc ----

	static GameToScreen prayerLine(com.superorbs.model.PrayerTextMode mode, com.superorbs.layout.Arrangement a)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "prayerTextMode", mode, "scalePercent", 100,
			"arrangement", a, "orbEnabled_HP", true, "orbEnabled_PRAYER", true, "orbEnabled_RUN", true,
			"orbEnabled_SPEC", true, "numberLevelColours", false));
		g.checkR1 = false;
		for (Overlay o : g.overlays())
		{
			if (o instanceof OrbBounds)
			{
				o.setPreferredLocation(new Point(20, 20));
			}
		}
		Scenarios.praying(g);
		return g;
	}

	static int inked(java.awt.image.BufferedImage img, Rectangle box)
	{
		int n = 0;
		for (int y = Math.max(0, box.y); y < Math.min(img.getHeight(), box.y + box.height); y++)
		{
			for (int x = Math.max(0, box.x); x < Math.min(img.getWidth(), box.x + box.width); x++)
			{
				n += (img.getRGB(x, y) >>> 24) != 0 ? 1 : 0;
			}
		}
		return n;
	}

	/** A2, game data to screen: at 100 % the time line does not fit the disc and is drawn as a label under the ring. */
	@Test
	public void a2TimeLineAt100IsALabelUnderThePrayerRing()
	{
		GameToScreen g = prayerLine(com.superorbs.model.PrayerTextMode.TIME_LEFT, com.superorbs.layout.Arrangement.ROW);
		Frame f = g.frame();
		com.superorbs.render.OrbState st = g.lastState(Orb.PRAYER);
		assertEquals("the points stay the number (R1)", "43", st.text);
		assertFalse("a time line is built", st.secondLine.isEmpty());
		assertFalse("it does not fit inside the disc at 100 %", OrbPainter.showsSecondLine(st, 1.0));
		Point c = centre(f.rects.get(Orb.PRAYER));
		Rectangle box = OrbPainter.labelBox(st, c.x, c.y, 1.0);
		assertTrue("the label lies under the ring", box.y > c.y + OrbPainter.radius(1.0));
		int ink = inked(f.img, box);
		GameToScreen none = prayerLine(com.superorbs.model.PrayerTextMode.POINTS, com.superorbs.layout.Arrangement.ROW);
		Frame nf = none.frame();
		assertEquals("Points: no line", 0, inked(nf.img, box));
		assertTrue("the label is drawn: " + ink + " pixels", ink > 10);
		// the same everywhere else: the ring and the number are untouched by the label
		java.awt.image.BufferedImage a = f.img;
		java.awt.image.BufferedImage b = nf.img;
		int diff = 0;
		for (int y = 0; y < a.getHeight(); y++)
		{
			for (int x = 0; x < a.getWidth(); x++)
			{
				if (!box.contains(x, y) && a.getRGB(x, y) != b.getRGB(x, y))
				{
					diff++;
				}
			}
		}
		assertEquals("pixels changed outside the label", 0, diff);
	}

	/** A2: a label that would lie on another ring (rings in a column) is skipped; the line goes in its own orb instead. */
	@Test
	public void a2LabelIsSkippedWhereItWouldLieOnAnotherRing()
	{
		GameToScreen g = prayerLine(com.superorbs.model.PrayerTextMode.TIME_LEFT, com.superorbs.layout.Arrangement.COLUMN);
		Frame f = g.frame();
		assertFalse(g.lastState(Orb.PRAYER).secondLine.isEmpty());
		assertFalse("too big for the disc", OrbPainter.showsSecondLine(g.lastState(Orb.PRAYER), 1.0));
		GameToScreen none = prayerLine(com.superorbs.model.PrayerTextMode.POINTS, com.superorbs.layout.Arrangement.COLUMN);
		Frame nf = none.frame();
		int diff = 0;
		int inside = 0;
		for (int y = 0; y < f.img.getHeight(); y++)
		{
			for (int x = 0; x < f.img.getWidth(); x++)
			{
				boolean changed = f.img.getRGB(x, y) != nf.img.getRGB(x, y);
				boolean own = f.rects.get(Orb.PRAYER).contains(x, y);
				diff += changed && !own ? 1 : 0;
				inside += changed && own ? 1 : 0;
			}
		}
		assertTrue("the line is in the prayer orb: " + inside, inside > 40);
		assertEquals("no label over the run ring below", 0, diff);
	}

	// ---- fix round 1, I1: the overlay's size never follows the game, so RuneLite's edge clamp never moves a ring ----

	/** Rings flush with the bottom edge of a 400 x 200 canvas (RuneLite's clamp holds them there), prayer in Time left. */
	static GameToScreen atTheBottomEdge(boolean group)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "prayerTextMode",
			com.superorbs.model.PrayerTextMode.TIME_LEFT, "scalePercent", 100, "groupOrbs", group,
			"arrangement", com.superorbs.layout.Arrangement.ROW, "orbEnabled_HP", true, "orbEnabled_PRAYER", true,
			"orbEnabled_RUN", true, "orbEnabled_SPEC", true, "numberLevelColours", false));
		g.resizeCanvas(GameToScreen.W, GameToScreen.H);
		g.checkR1 = false;
		assertTrue("the clamp is modelled", g.clampToCanvas);
		int x = 10;
		for (Overlay o : g.overlays())
		{
			if (o instanceof OrbBounds)
			{
				// far below the canvas: RuneLite's clamp puts the overlay's bottom on the canvas's bottom edge
				o.setPreferredLocation(new Point(x, 5000));
				x += 90;
			}
		}
		g.hpButtonShown(true);
		g.specButtonShown(true);
		for (int i = 0; i < SuperOrbsPlugin.RETRY_AFTER_FRAMES + 10; i++)
		{
			g.frame();
		}
		return g;
	}

	static void prayerOnOffOnStaysPut(GameToScreen g)
	{
		assertTrue("a label strip is needed at 100 %", OrbPainter.labelStrip(1.0) > 0);
		Rectangle[] first = new Rectangle[2];
		int labelled = 0;
		int points = 70;
		for (int phase = 0; phase < 3; phase++)
		{
			if (phase == 1)
			{
				g.pray(); // off
			}
			else
			{
				g.pray(net.runelite.api.Prayer.PIETY); // on
			}
			for (int i = 0; i < 12; i++)
			{
				g.at(200_000L * (phase + 1) + 600L * i).tick();
				if (phase != 1 && i % 3 == 2)
				{
					g.prayer(--points, 99); // drains: the time left becomes known
				}
				Frame f = g.frame();
				String at = "phase " + phase + " frame " + i;
				assertTrue(at + ": prayer ring drawn", f.drawn(Orb.PRAYER) && f.painted.contains(Orb.PRAYER));
				assertFalse(at + ": prayer game orb hidden", f.gameOrbVisible(Orb.PRAYER));
				Rectangle r = f.canvas.get(Orb.PRAYER);
				Rectangle b = g.buttonBox(Orb.PRAYER);
				if (first[0] == null)
				{
					first[0] = r;
					first[1] = b;
				}
				assertEquals(at + ": the ring never moves", first[0], r);
				assertEquals(at + ": the click button never moves", first[1], b);
				Point c = centre(r);
				assertEquals(at + ": the button sits on the ring", c, centre(b));
				com.superorbs.render.OrbState st = g.lastState(Orb.PRAYER);
				if (!st.secondLine.isEmpty() && !OrbPainter.showsSecondLine(st, 1.0))
				{
					Rectangle box = OrbPainter.labelBox(st, c.x, c.y, 1.0);
					assertTrue(at + ": the label fits the canvas", box.y + box.height <= GameToScreen.H);
					labelled += inked(f.img, box) > 10 ? 1 : 0;
				}
			}
		}
		assertTrue("the label is drawn at the edge: " + labelled + " frames", labelled >= 6);
	}

	/** I1, grouped: prayer on, off, on at the bottom edge; the rings and buttons stay exactly where they were. */
	@Test
	public void i1GroupAtTheBottomEdgeNeverMovesWhenTheLabelComesAndGoes()
	{
		prayerOnOffOnStaysPut(atTheBottomEdge(true));
	}

	/** I1, single rings: the same, and no ring is marked stuck (nothing moved, nothing settled). */
	@Test
	public void i1SinglesAtTheBottomEdgeNeverMoveWhenTheLabelComesAndGoes()
	{
		GameToScreen g = atTheBottomEdge(false);
		prayerOnOffOnStaysPut(g);
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertEquals(o + " location untouched", 5000, single(g, o).getPreferredLocation().y);
		}
	}

	/** I1: the size an overlay reports depends on the settings only. */
	@Test
	public void i1MaySecondLineCoversEveryExtraLine()
	{
		for (com.superorbs.model.PrayerTextMode m : com.superorbs.model.PrayerTextMode.values())
		{
			GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "prayerTextMode", m,
				"orbEnabled_PRAYER", true));
			g.checkR1 = false;
			Scenarios.praying(g);
			g.frame();
			boolean has = !g.lastState(Orb.PRAYER).secondLine.isEmpty();
			boolean may = com.superorbs.data.StateBuilder.maySecondLine(g.config, Orb.PRAYER);
			assertTrue(m + ": a line the settings did not reserve room for", !has || may);
			assertEquals(m.toString(), m != com.superorbs.model.PrayerTextMode.TIME_ONLY
				&& m != com.superorbs.model.PrayerTextMode.POINTS, may);
		}
		assertFalse(com.superorbs.data.StateBuilder.maySecondLine(Cfg.preset(Preset.EVERYTHING), Orb.HP));
		assertFalse(com.superorbs.data.StateBuilder.maySecondLine(Cfg.preset(Preset.EVERYTHING), Orb.RUN));
	}

	// ---- A3: the game's icons in the orbs ----

	static int countColour(java.awt.image.BufferedImage img, Rectangle box, int rgb)
	{
		int n = 0;
		for (int y = Math.max(0, box.y); y < Math.min(img.getHeight(), box.y + box.height); y++)
		{
			for (int x = Math.max(0, box.x); x < Math.min(img.getWidth(), box.x + box.width); x++)
			{
				n += (img.getRGB(x, y) & 0xFFFFFF) == rgb && (img.getRGB(x, y) >>> 24) == 255 ? 1 : 0;
			}
		}
		return n;
	}

	static GameToScreen icons(boolean on)
	{
		return icons(on ? com.superorbs.model.IconPlace.INSIDE : com.superorbs.model.IconPlace.OFF);
	}

	static GameToScreen icons(com.superorbs.model.IconPlace place, Object... more)
	{
		Object[] kv = new Object[6 + more.length];
		System.arraycopy(new Object[] {"iconPlace", place, "scalePercent", 100, "numberLevelColours", false}, 0, kv, 0, 6);
		System.arraycopy(more, 0, kv, 6, more.length);
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, kv));
		g.checkR1 = true;
		return g;
	}

	/** A3, game data to screen: the heart widget's sprite is drawn in the disc, from the game every frame. */
	@Test
	public void a3TheGamesIconIsDrawnInTheDiscAndFollowsTheGame()
	{
		GameToScreen g = icons(true);
		com.superorbs.nativeorbs.Fake heart = Scenarios.gameIcon(g, net.runelite.api.gameval.InterfaceID.Orbs.ORB_HEALTH_HEART_ICON, 0x00A0B0);
		Frame f = g.hp(42, 99).frame();
		com.superorbs.render.OrbState st = g.lastState(Orb.HP);
		assertNotNull("the icon reaches the drawn state", st.icon);
		assertEquals("42", st.text);
		Rectangle disc = f.rects.get(Orb.HP);
		int a = countColour(f.img, disc, 0x00A0B0);
		assertTrue("the heart sprite is drawn in the disc: " + a, a > 20);
		// poisoned: the game swaps the heart's sprite; the ring follows the next frame, opacity never read
		org.mockito.Mockito.when(heart.w.getSpriteId()).thenReturn(0x00C0D0);
		f = g.frame();
		assertTrue("the new sprite is drawn", countColour(f.img, disc, 0x00C0D0) > 20);
		assertEquals("the old one is gone", 0, countColour(f.img, disc, 0x00A0B0));
		// the game hides its icon: none in ours
		heart.hidden = true;
		f = g.frame();
		assertEquals(null, g.lastState(Orb.HP).icon);
		assertEquals(0, countColour(f.img, disc, 0x00C0D0));
	}

	/** A3: off by default and when off, nothing of the icon is read into the state or drawn. */
	@Test
	public void a3IconsOffDrawNothing()
	{
		GameToScreen g = icons(false);
		Scenarios.gameIcon(g, net.runelite.api.gameval.InterfaceID.Orbs.ORB_HEALTH_HEART_ICON, 0x00A0B0);
		Frame f = g.hp(42, 99).frame();
		assertEquals(null, g.lastState(Orb.HP).icon);
		assertEquals(0, countColour(f.img, f.rects.get(Orb.HP), 0x00A0B0));
		assertEquals(com.superorbs.model.IconPlace.OFF, new SuperOrbsConfig()
		{
		}.iconPlace());
	}

	/** Owner 2026-12-12: "Inside at the top" puts the game's icon in the upper part of the orb, the number below it. */
	@Test
	public void a3IconAtTheTopSitsAboveTheNumber()
	{
		for (com.superorbs.model.OrbLook look : new com.superorbs.model.OrbLook[] {com.superorbs.model.OrbLook.RINGS,
			com.superorbs.model.OrbLook.SQUARE})
		{
			GameToScreen middle = icons(com.superorbs.model.IconPlace.INSIDE, "look", look);
			GameToScreen top = icons(com.superorbs.model.IconPlace.INSIDE_TOP, "look", look);
			int[] mid = iconRows(middle);
			int[] up = iconRows(top);
			assertTrue(look + " the icon is drawn: " + mid[2] + " " + up[2], mid[2] > 5 && up[2] > 5);
			Rectangle disc = top.frames.get(top.frames.size() - 1).rects.get(Orb.HP);
			int cy = disc.y + disc.height / 2;
			assertTrue(look + " at the top: the icon's lowest row " + up[1] + " is above the middle " + cy, up[1] < cy);
			assertTrue(look + " the middle icon crosses the middle", mid[0] < cy && mid[1] > cy);
			assertTrue(top.lastState(Orb.HP).iconTop);
			assertFalse(middle.lastState(Orb.HP).iconTop);
		}
	}

	/** {first row, last row, count} of the icon's colour in the hitpoints orb. */
	static int[] iconRows(GameToScreen g)
	{
		Scenarios.gameIcon(g, net.runelite.api.gameval.InterfaceID.Orbs.ORB_HEALTH_HEART_ICON, 0x00A0B0);
		Frame f = g.hp(42, 99).frame();
		Rectangle disc = f.rects.get(Orb.HP);
		int first = Integer.MAX_VALUE;
		int last = -1;
		int n = 0;
		for (int y = disc.y; y < disc.y + disc.height; y++)
		{
			for (int x = disc.x; x < disc.x + disc.width; x++)
			{
				if ((f.img.getRGB(x, y) & 0xFFFFFF) == 0x00A0B0 && (f.img.getRGB(x, y) >>> 24) == 255)
				{
					first = Math.min(first, y);
					last = Math.max(last, y);
					n++;
				}
			}
		}
		return new int[] {first, last, n};
	}

	/** A3: the minimised-minimap layout's icon is used when the normal one is not loaded; failures mean no icon. */
	@Test
	public void a3OtherLayoutsAndFailures()
	{
		net.runelite.api.Client c = org.mockito.Mockito.mock(net.runelite.api.Client.class);
		net.runelite.api.widgets.Widget w = org.mockito.Mockito.mock(net.runelite.api.widgets.Widget.class);
		org.mockito.Mockito.when(w.getSpriteId()).thenReturn(77);
		org.mockito.Mockito.when(w.getOpacity()).thenReturn(255);
		org.mockito.Mockito.when(c.getWidget(net.runelite.api.gameval.InterfaceID.OrbsNomap.PRAYER_ICON)).thenReturn(w);
		com.superorbs.overlay.OrbIcons icons = new com.superorbs.overlay.OrbIcons(c, new com.superorbs.render.GameSprites(c, () -> null));
		assertEquals(77, icons.spriteNow(Orb.PRAYER));
		assertEquals(-1, icons.spriteNow(Orb.RUN));
		assertEquals("no sprite manager: no icon", null, icons.icon(Orb.PRAYER, 100));
		// a painter given a state with an icon still draws the number over it, outlined
		java.awt.image.BufferedImage icon = new java.awt.image.BufferedImage(18, 18, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D ig = icon.createGraphics();
		ig.setColor(new java.awt.Color(0x12, 0x34, 0x56));
		ig.fillRect(0, 0, 18, 18);
		ig.dispose();
		com.superorbs.render.OrbState st = com.superorbs.render.OrbState.builder().orb(Orb.PRAYER).text("43").icon(icon).build();
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(80, 80, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D gr = img.createGraphics();
		OrbPainter.paint(gr, st, 40, 40, 1.0, 0, true);
		gr.dispose();
		Rectangle disc = new Rectangle(40 - 9, 40 - 9, 18, 18);
		int shown = countColour(img, disc, 0x123456);
		assertTrue("the icon is drawn in the disc: " + shown, shown > 20);
		assertTrue("the number is drawn over it", shown < 18 * 18);
		// dimmed (M4): the icon is dimmed with the orb, never at full strength
		java.awt.image.BufferedImage dim = new java.awt.image.BufferedImage(80, 80, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		gr = dim.createGraphics();
		OrbPainter.paint(gr, st.toBuilder().dimmed(true).build(), 40, 40, 1.0, 0, true);
		gr.dispose();
		assertEquals("dimmed: no icon pixel at full strength", 0, countColour(dim, disc, 0x123456));
	}

	@Test
	public void aSettledPrayerAndItsButtonReturnTogether()
	{
		GameToScreen game = ownerSingles(SAVED);
		game.productionOrder = true;
		Rectangle settled = game.frame().canvas.get(Orb.PRAYER);
		Overlay hp = single(game, Orb.HP);
		hp.setPreferredLocation(new Point(-440, -360));
		game.afterBeforeRender = () ->
		{
			int script = net.runelite.api.ScriptID.TOPLEVEL_REDRAW;
			game.plugin.onScriptPreFired(new net.runelite.api.events.ScriptPreFired(script));
			game.plugin.onScriptPostFired(new net.runelite.api.events.ScriptPostFired(script));
		};
		Rectangle returned = null;
		for (int i = 0; i < 6; i++)
		{
			Frame frame = game.frame();
			assertAllOurs(game, frame);
			returned = frame.canvas.get(Orb.PRAYER);
		}
		assertFalse(settled.equals(returned));
		assertEquals(SAVED.get(Orb.PRAYER), single(game, Orb.PRAYER).getPreferredLocation());
	}

	@Test
	public void groupButtonsFollowTheClampAfterASettingChangesOverlayHeight()
	{
		GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "prayerTextMode", com.superorbs.model.PrayerTextMode.POINTS,
			"specSoulStacks", false, "specRondache", false));
		game.productionOrder = true;
		Overlay group = game.overlays().stream().filter(o -> o instanceof OrbBounds).findFirst().get();
		group.setPreferredLocation(new Point(60, game.canvasH));
		game.hpButtonShown(true);
		game.specButtonShown(true);
		game.frame();
		game.frame();
		Frame before = game.frame();
		assertAllOurs(game, before);
		game.writesStick = true;
		game.written.put("prayerTextMode", com.superorbs.model.PrayerTextMode.TIME_LEFT);
		Frame after = null;
		for (int i = 0; i < 5; i++)
		{
			after = game.frame();
			assertAllOurs(game, after);
		}
		assertTrue(after.canvas.get(Orb.PRAYER).y < before.canvas.get(Orb.PRAYER).y);
	}

	@Test
	public void onScreenResizeAndRearrangeWaitForTheNextWidgetPass()
	{
		for (boolean grouped : new boolean[] {true, false})
		{
			GameToScreen game = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", grouped));
			game.productionOrder = true;
			if (!grouped)
			{
				for (Orb orb : Orb.STATUS_ORBS)
				{
					single(game, orb).setPreferredLocation(new Point(100 + orb.ordinal() * 120, 100));
				}
			}
			game.writesStick = true;
			game.hpButtonShown(true);
			game.specButtonShown(true);
			for (int i = 0; i < SuperOrbsPlugin.RETRY_AFTER_FRAMES + 3; i++)
			{
				game.frame();
			}
			Frame before = game.frame();
			game.afterBeforeRender = () ->
			{
				game.written.put("scalePercent", 150);
				game.written.put("arrangement", com.superorbs.layout.Arrangement.COLUMN);
			};
			Frame during = game.frame();
			assertAllOurs(game, during);
			assertEquals(before.canvas, during.canvas);
			Frame after = game.frame();
			assertAllOurs(game, after);
			assertEquals(48, after.canvas.get(Orb.HP).width);
		}
	}

	/** M2/M10: a settle move RuneLite never draws holds the game's orb back for two frames at most. */
	@Test
	public void aSettleMoveThatIsNeverDrawnGivesTheGameOrbBack()
	{
		GameToScreen g = ownerSingles(SAVED);
		Overlay prayer = single(g, Orb.PRAYER);
		Point moved = prayer.getPreferredLocation();
		assertFalse("prayer was moved aside", moved.equals(SAVED.get(Orb.PRAYER)));
		// RuneLite resolves the dropped position in its render; the next BeforeRender settles it.
		prayer.setPreferredLocation(new Point(SAVED.get(Orb.PRAYER)));
		g.frame();
		g.frameWithoutRender();
		assertFalse("moved aside again", prayer.getPreferredLocation().equals(SAVED.get(Orb.PRAYER)));
		// RuneLite stops rendering our overlays: the move is never drawn
		for (int i = 0; i < 4; i++)
		{
			g.frameWithoutRender();
		}
		assertTrue("prayer's game orb is back: " + g.widgetsNow(), g.boxAtHome(Orb.PRAYER) && g.gameOrbVisibleNow(Orb.PRAYER));
	}
}
