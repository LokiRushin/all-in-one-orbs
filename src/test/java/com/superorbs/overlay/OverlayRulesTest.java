package com.superorbs.overlay;

import static org.junit.Assert.*;

import com.superorbs.data.Vitals;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbShape;
import java.awt.*;
import java.util.*;
import java.util.List;
import org.junit.Test;

/** The hover box's run and special attack words, where settled orbs may stand, and the glow cut beside a neighbour. */
public class OverlayRulesTest
{
	/** Wiki "Energy" (Run Energy Changes, 8 January 2025): floor(agility / 10) + 15 units a tick. */
	@Test
	public void restToFullUsesTheCurrentFormula()
	{
		StringBuilder off = new StringBuilder();
		for (int[] c : new int[][] {{1, 0}, {19, 0}, {50, 0}, {69, 0}, {99, 0}, {99, 30}})
		{
			int perTick = (int) ((c[0] / 10 + 15) * (100 + c[1]) / 100.0);
			int real = (int) Math.ceil(10000.0 / perTick * 0.6);
			String t = OrbTooltips.runText(0, new OrbTooltips.RunInputs(0, c[0], false, false, null, c[1]));
			String shown = t.replaceAll("(?s).*Rest to full: (\\S+) .*", "$1");
			String[] ms = shown.split(":");
			int s = Integer.parseInt(ms[0]) * 60 + Integer.parseInt(ms[1]);
			if (Math.abs(s - real) > 2)
				off.append(" agility ").append(c[0]).append("+").append(c[1]).append("%: shown ").append(s).append(" s, game ").append(real).append(" s;");
		}
		assertEquals("", off.toString());
	}

	/** Wiki "Dragon hasta": Unleash "drains the player's special attack bar" (all of it); enum 906 says 50 (5 %). */
	@Test
	public void dragonHastaIsOneSpecialNotTwenty()
	{
		Vitals v = Vitals.builder().spec(100, false).weapon(net.runelite.api.gameval.ItemID.BRUT_DRAGON_SPEAR, true, OptionalInt.of(5)).build();
		assertEquals("Energy for 1 special attack", OrbTooltips.specText(v));
	}

	/** The words: labelled once, with the time (known) or the question mark (not known); a boost is not affected. */
	@Test
	public void capeWords()
	{
		for (boolean exact : new boolean[] {true, false})
		{
			for (int hp : new int[] {50, 110})
			{
				var on = Vitals.builder().hp(hp, 99).hpRegen(0.3, exact).ticksLeft(70, 1, 50, 30).capeHeals(true).build();
				boolean label = hp < 99 || !exact;
				assertEquals((hp < 99 ? "Next hitpoint in " : "Boost drops by 1 in ") + (exact ? "0:42" : "?") + (label ? " (estimate)" : ""),
					OrbTooltips.hpText(on));
			}
		}
	}

	/** Settled faces never overlap while a free spot exists, stay on the canvas, and are repeatable. */
	@Test
	public void settledFacesNeverOverlapAndStayOnTheCanvas()
	{
		Random r = new Random(7);
		int bad = 0;
		String first = null;
		for (int n = 0; n < 300; n++)
		{
			int cw = 500 + r.nextInt(1500);
			int ch = 400 + r.nextInt(1000);
			boolean bars = r.nextBoolean();
			Map<Orb, Footprint> feet = new EnumMap<>(Orb.class);
			Map<Orb, Point> want = new EnumMap<>(Orb.class);
			Map<Orb, List<Dimension>> buttons = new EnumMap<>(Orb.class);
			Set<Orb> manual = EnumSet.noneOf(Orb.class);
			List<Orb> order = new ArrayList<>(Orb.STATUS_ORBS);
			Collections.shuffle(order, r);
			for (Orb o : order)
			{
				double scale = 0.6 + r.nextDouble() * 1.2;
				boolean tall = o == Orb.HP || o == Orb.PRAYER;
				int len = 40 + r.nextInt(120);
				int wid = 10 + r.nextInt(30);
				feet.put(o, bars ? Footprint.bar(tall ? new Dimension(wid, len) : new Dimension(len, wid), scale) : Footprint.orb(scale));
				want.put(o, new Point(r.nextInt(cw + 200) - 100, r.nextInt(ch + 200) - 100));
				if (r.nextInt(3) == 0)
					want.put(o, new Point(cw - 40 + r.nextInt(20), ch - 40 + r.nextInt(20)));
				buttons.put(o, bars ? List.of() : List.of(new Dimension(50, 26)));
				if (r.nextBoolean())
					manual.add(o);
			}
			var out = SingleSpots.settleFootprints(order, want, buttons, feet, Map.of(), cw, ch, bars ? OrbShape.BAR : OrbShape.CIRCLE, 1,
				List.of(), List.of(), List.of(), manual, List.of());
			assertEquals(out, SingleSpots.settleFootprints(order, want, buttons, feet, Map.of(), cw, ch, bars ? OrbShape.BAR : OrbShape.CIRCLE, 1,
				List.of(), List.of(), List.of(), manual, List.of()));
			var canvas = new Rectangle(0, 0, cw, ch);
			for (Orb a : order)
			{
				var fa = feet.get(a).face(out.get(a));
				if (!canvas.contains(fa))
				{
					bad++;
					first = first == null ? "off canvas " + a + fa + canvas : first;
				}
				for (Orb b : order)
				{
					if (a != b && bars && fa.intersects(feet.get(b).face(out.get(b))))
					{
						bad++;
						first = first == null ? "overlap " + a + fa + b + feet.get(b).face(out.get(b)) + manual + canvas : first;
					}
				}
			}
		}
		assertEquals(first, 0, bad);
	}

	/** Measurement, not a pass/fail claim: one settle with no free spot anywhere near (everything reserved). */
	@Test
	public void costWhenNothingIsFree()
	{
		Map<Orb, Footprint> feet = new EnumMap<>(Orb.class);
		Map<Orb, Point> want = new EnumMap<>(Orb.class);
		Map<Orb, List<Dimension>> buttons = new EnumMap<>(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
		{
			feet.put(o, Footprint.orb(1));
			want.put(o, new Point(400, 300));
			buttons.put(o, List.of(new Dimension(50, 26)));
		}
		var all = List.of(new Rectangle(0, 0, 800, 600));
		for (int pass = 0; pass < 12; pass++)
		{
			long t = System.nanoTime();
			SingleSpots.settleFootprints(new ArrayList<>(Orb.STATUS_ORBS), want, buttons, feet, Map.of(), 800, 600, OrbShape.CIRCLE, 1,
				List.of(), all, List.of(), Set.of(), List.of());
			if (pass > 8)
				System.out.println("R1COST nothing free, 4 orbs: " + (System.nanoTime() - t) / 1e6 + " ms");
		}
	}

	/** The hover box is on the canvas and covers no orb. */
	@Test
	public void hoverBoxStaysOnTheCanvasAndOffTheOrbs()
	{
		Random r = new Random(3);
		for (int n = 0; n < 20000; n++)
		{
			var canvas = new Rectangle(0, 0, 300 + r.nextInt(1600), 200 + r.nextInt(1000));
			List<Rectangle> keep = new ArrayList<>();
			for (int i = 0; i < 4; i++)
				keep.add(new Rectangle(r.nextInt(canvas.width), r.nextInt(canvas.height), 32, 32));
			var size = new Dimension(60 + r.nextInt(200), 20 + r.nextInt(100));
			var at = OrbTooltips.place(size, keep, OrbTooltips.MOUSE_OVER_TEXT, keep.get(0), canvas);
			if (at == null)
				continue;
			assertTrue(canvas.contains(at));
			for (Rectangle k : keep)
				assertFalse(at.intersects(k));
		}
	}

	/** Measurement: an unchanged ring's frame (prepare and present) alone and with neighbours whose side its glow is cut from. */
	@Test
	public void costOfTheGlowCutPerFrame()
	{
		var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
		long id = Thread.currentThread().getId();
		var g = new java.awt.image.BufferedImage(800, 600, java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics();
		for (int[] c : new int[][] {{0, 8}, {1, 8}, {2, 8}, {2, 19}})
		{
			var me = new Rectangle(400, 300, 32, 32);
			Map<Orb, Rectangle> plan = new EnumMap<>(Orb.class);
			plan.put(Orb.HP, me);
			if (c[0] > 0)
				plan.put(Orb.PRAYER, new Rectangle(432 + c[1], 300, 32, 32));
			if (c[0] > 1)
				plan.put(Orb.RUN, new Rectangle(368 - c[1], 300, 32, 32));
			var p = new PreparedOrb(Orb.HP);
			var state = Optional.of(com.superorbs.render.OrbState.builder().orb(Orb.HP).fraction(1).level(1).text("99").build());
			long bytes = 0;
			long ns = 0;
			for (int f = 0; f < 60000; f++)
			{
				if (f == 40000)
				{
					bytes = bean.getThreadAllocatedBytes(id);
					ns = System.nanoTime();
				}
				assertTrue(p.prepare(f, (o, now) -> state, 0, 1, false, false, o -> 0, plan));
				assertTrue(p.present(g, me, f, 0, 0));
			}
			ns = System.nanoTime() - ns;
			bytes = bean.getThreadAllocatedBytes(id) - bytes;
			System.out.println("R1COST " + c[0] + " neighbours at " + c[1] + " px: " + ns / 20000 + " ns, " + bytes / 20000 + " bytes a frame");
			assertEquals("an unchanged picture is not painted again", 1, p.repaints);
		}
	}

	/** A neighbour that moves closer, away or goes: an otherwise unchanged ring shows the same as one painted afresh. */
	@Test
	public void movedNeighboursCutTheUnchangedRing()
	{
		var state = Optional.of(com.superorbs.render.OrbState.builder().orb(Orb.HP).fraction(1).level(1).text("99")
			.breathing(com.superorbs.render.OrbState.Breathing.RED).armedHalo(true).build());
		var me = new Rectangle(60, 60, 32, 32);
		var kept = new PreparedOrb(Orb.HP);
		int frame = 0;
		for (int gap : new int[] {20, 2, 5, 5, -4, 13, 0, 1000})
		{
			Map<Orb, Rectangle> plan = Map.of(Orb.HP, me, Orb.PRAYER, new Rectangle(92 + gap, 60, 32, 32));
			// the move happens in a frame without a reading
			assertFalse(kept.prepare(frame++, (o, now) -> Optional.empty(), 0, 1, false, true, o -> 0, plan));
			assertArrayEquals("gap " + gap, picture(new PreparedOrb(Orb.HP), state, me, plan, 0), picture(kept, state, me, plan, frame++));
		}
	}

	private static int[] picture(PreparedOrb p, Optional<com.superorbs.render.OrbState> state, Rectangle me, Map<Orb, Rectangle> plan, int frame)
	{
		var img = new java.awt.image.BufferedImage(200, 200, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		assertTrue(p.prepare(frame, (o, now) -> state, 0, 1, false, true, o -> 0, plan));
		assertTrue(p.present(img.createGraphics(), me, frame, 0, 0));
		return img.getRGB(0, 0, 200, 200, null, 0, 200);
	}

	/** Prints one checksum over many cut pictures: gaps, sides, hover levels, kept-out boxes, rings and bars. */
	@Test
	public void pixelsOfTheGlowCut()
	{
		var crc = new java.util.zip.CRC32();
		int pictures = 0;
		for (var look : com.superorbs.model.OrbLook.values())
		{
			for (int gap : new int[] {-6, 0, 1, 2, 5, 8, 11, 12, 13, 20})
			{
				for (int side = 0; side < 5; side++)
				{
					for (int level = 0; level <= 3; level++)
					{
						for (int keep = 0; keep < 2; keep++)
						{
							boolean bar = look == com.superorbs.model.OrbLook.BARS;
							var me = new Rectangle(60, 60, bar ? 16 : 32, bar ? 70 : 32);
							Map<Orb, Rectangle> plan = new EnumMap<>(Orb.class);
							plan.put(Orb.HP, me);
							if (side == 0 || side == 4)
								plan.put(Orb.PRAYER, new Rectangle(me.x + me.width + gap, me.y + 3, me.width, me.height));
							if (side == 1 || side == 4)
								plan.put(Orb.RUN, new Rectangle(me.x - me.width - gap, me.y, me.width, me.height));
							if (side == 2)
								plan.put(Orb.SPEC, new Rectangle(me.x, me.y + me.height + gap, me.width, me.height));
							if (side == 3)
								plan.put(Orb.SPEC, new Rectangle(me.x + me.width + gap, me.y - me.height - gap, me.width, me.height));
							final int lv = level;
							final Rectangle[] out = keep == 0 ? new Rectangle[0] : new Rectangle[] {new Rectangle(70, 50, 40, 20)};
							HoverSource hover = new HoverSource()
							{
								@Override
								public int level(Orb o)
								{
									return lv;
								}

								@Override
								public Rectangle[] keepOut()
								{
									return out;
								}
							};
							var picture = new java.awt.image.BufferedImage(200, 200, java.awt.image.BufferedImage.TYPE_INT_ARGB);
							var g = picture.createGraphics();
							var p = new PreparedOrb(Orb.HP);
							var state = com.superorbs.render.OrbState.builder().orb(Orb.HP).look(look).fraction(.6).level(.6).text("61")
								.breathing(com.superorbs.render.OrbState.Breathing.RED).armedHalo(true).build();
							for (int f = 0; f < 2; f++)
							{
								assertTrue(p.prepare(f, (o, now) -> Optional.of(state), 400, 1, false, true, hover, plan));
								assertTrue(p.present(g, me, f, 7, 5));
							}
							for (int rgb : picture.getRGB(0, 0, 200, 200, null, 0, 200))
							{
								crc.update(rgb);
								crc.update(rgb >> 8);
								crc.update(rgb >> 16);
								crc.update(rgb >> 24);
							}
							pictures++;
						}
					}
				}
			}
		}
		System.out.println("R1PIXELS " + pictures + " pictures, checksum " + Long.toHexString(crc.getValue()));
	}
}
