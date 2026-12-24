package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.layout.Arrangement;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.overlay.OrbTooltips;
import java.awt.Rectangle;
import java.util.Map;
import java.util.Arrays;
import java.util.Collections;
import net.runelite.api.HitsplatID;
import net.runelite.api.Prayer;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.After;
import org.junit.Test;

/**
 * Task 11 (hover boxes), game to screen: fake game state and the mouse position go in, the real plugin runs its hover
 * test and hands the box to RuneLite's tooltip list, which the harness reads each frame. The boxes never change the
 * orbs' numbers, need the mouse on a drawn ring, stay away while a right-click menu is open, and fail alone.
 */
public class TooltipsGameToScreenTest
{
	@After
	public void clearForcedErrors()
	{
		System.clearProperty(Failsafe.PROPERTY);
	}

	private static GameToScreen pvm(Object... kv)
	{
		return new GameToScreen(Cfg.preset(Preset.PVM, kv));
	}

	@Test
	public void hoveringTheSpecRingShowsTheNextSpecFromTheGame()
	{
		GameToScreen g = pvm();
		// dragon dagger (25 %), 40 %: one regeneration seen, then 30 ticks into the next 50-tick step
		g.wear(ItemID.DRAGON_DAGGER, -1).spec(30).at(100_000).tick();
		g.frame();
		g.spec(40).ticks(1);
		g.ticks(30);
		Frame f = g.hoverOn(Orb.SPEC).frame();
		// 20 ticks to 50 %: one ready now (40 / 25), the second at 50; full after five more 50-tick steps
		assertEquals(Collections.singletonList("Energy for 1 special attack</br>Energy for another in 0:12</br>Full energy in 2:42"), f.tooltips);
		assertEquals("the orb's own number is untouched", "40", g.lastState(Orb.SPEC).text);
	}

	@Test
	public void hpBoxFromPoisonAndRegenTimers()
	{
		GameToScreen g = pvm();
		g.hp(50, 99).varp(VarPlayerID.POISON, 6).at(100_000).tick();
		g.frame();
		Frame guess = g.hoverOn(Orb.HP).frame();
		assertEquals(Collections.singletonList("Next poison hit: 2 in ? (estimate)</br>Poison wears off in ? (estimate)"
			+ "</br>Next hitpoint in ? (estimate)"), guess.tooltips);
		// a poison hit is seen: from then on the poison clock is timed (21 ticks = 12.6 s, shown rounded up)
		g.hitsplat(HitsplatID.POISON);
		g.ticks(10);
		Frame timed = g.hoverOn(Orb.HP).frame();
		assertTrue(timed.tooltips.toString(), timed.tooltips.get(0).startsWith("Next poison hit: 2 in 0:13</br>"));
	}

	@Test
	public void prayerBoxWithQuickPrayerIconsFromTheGameSprites()
	{
		GameToScreen g = pvm("quickPrayerPreviewPlace", com.superorbs.model.QuickPreviewPlace.IN_HOVER_BOX);
		g.varbit(VarbitID.QUICKPRAYER_SELECTED, (1 << 14) | (1 << 26)).varbit(VarbitID.PRAYER_ZEAL_UNLOCKED, 1);
		Scenarios.praying(g);
		Frame f = g.hoverOn(Orb.PRAYER).frame();
		assertEquals(2, f.tooltips.size());
		assertTrue(f.tooltips.get(0), f.tooltips.get(0).startsWith("Time left: ") && f.tooltips.get(0).contains("(estimate)"));
		assertTrue(f.tooltips.get(0), f.tooltips.get(0).endsWith("Prayer bonus: +0"));
		assertEquals("[icon " + SpriteID.Prayeron.PROTECT_FROM_MELEE + "][icon " + SpriteID.Prayeron.ZEAL + "]", f.tooltips.get(1));
		assertEquals("43", g.lastState(Orb.PRAYER).text);
		// another prayer book: its selection is never shown as standard prayers
		g.varbit(VarbitID.PRAYERBOOK, 1);
		assertEquals(1, g.hoverOn(Orb.PRAYER).frame().tooltips.size());
		// icons off: only the words
		GameToScreen off = pvm("quickPrayerPreview", false, "quickPrayerPreviewPlace",
			com.superorbs.model.QuickPreviewPlace.IN_HOVER_BOX);
		off.varbit(VarbitID.QUICKPRAYER_SELECTED, 1 << 14);
		Scenarios.praying(off);
		assertEquals(1, off.hoverOn(Orb.PRAYER).frame().tooltips.size());
	}

	@Test
	public void runBoxReadsWeightAndAgility()
	{
		GameToScreen g = pvm();
		org.mockito.Mockito.when(g.client.getWeight()).thenReturn(20);
		g.boosted.put(net.runelite.api.Skill.AGILITY, 70);
		g.energy(5000, true).frame();
		Frame f = g.hoverOn(Orb.RUN).frame();
		assertEquals(Collections.singletonList("Run to empty: 0:49 (estimate)</br>Rest to full: 2:17 (estimate)</br>Weight: 20 kg"),
			f.tooltips);
	}

	@Test
	public void nothingWithoutTheMouseOnARingOrWithTheMenuOpen()
	{
		GameToScreen g = pvm();
		g.hp(50, 99).frame();
		assertTrue("no hover, no box", g.frame().tooltips.isEmpty());
		g.hoverOn(Orb.HP);
		assertEquals(1, g.frame().tooltips.size());
		// a right-click menu opens over it: the box goes (the menu would sit under it otherwise)
		g.menuOpen(true);
		assertTrue(g.frame().tooltips.isEmpty());
		g.menuOpen(false);
		// the mouse leaves the ring: a box-free frame
		g.mouseAt(5, 780, 0);
		assertTrue(g.frame().tooltips.isEmpty());
	}

	@Test
	public void minimalHasNoBoxesAndEachToggleOwnsItsOrb()
	{
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		g.hp(50, 99).frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertTrue(o + " has no box in Minimal", g.hoverOn(o).frame().tooltips.isEmpty());
		}
		GameToScreen hpOnly = new GameToScreen(Cfg.preset(Preset.MINIMAL, "hpTooltip", true));
		hpOnly.hp(50, 99).frame();
		assertEquals(1, hpOnly.hoverOn(Orb.HP).frame().tooltips.size());
		assertTrue(hpOnly.hoverOn(Orb.SPEC).frame().tooltips.isEmpty());
	}

	@Test
	public void aFailingBoxFailsAloneRingsAndGameOrbsStay()
	{
		GameToScreen g = pvm();
		g.hp(50, 99).frame();
		g.hoverOn(Orb.HP);
		Frame before = g.frame();
		System.setProperty(Failsafe.PROPERTY, "tooltip");
		for (int i = 0; i < 3; i++)
		{
			Frame f = g.frame();
			assertTrue(f.tooltips.isEmpty());
			for (Orb o : Orb.STATUS_ORBS)
			{
				assertTrue(o + " still drawn", f.drawn(o));
				assertEquals(o + " game orb not handed back", before.gameOrbVisible(o), f.gameOrbVisible(o));
			}
			assertEquals("50", g.lastState(Orb.HP).text);
		}
		System.clearProperty(Failsafe.PROPERTY);
		assertEquals(1, g.frame().tooltips.size());
	}

	@Test
	public void quickPrayerIconsNeedThePrayerBox()
	{
		GameToScreen g = pvm("prayerTooltip", false);
		g.varbit(VarbitID.QUICKPRAYER_SELECTED, 1 << 14);
		g.prayer(43, 99).pray(Prayer.PIETY).frame();
		assertEquals(Arrays.asList(), g.hoverOn(Orb.PRAYER).frame().tooltips);
	}

	@Test
	public void theBriefsCaseEndToEndWithACostFiftyWeapon()
	{
		// armadyl crossbow (50 %), 40 % after a seen regeneration, then 30 ticks into the 50-tick step: 20 ticks = 0:12
		GameToScreen g = pvm();
		g.wear(ItemID.ACB, -1).spec(30).at(100_000).tick();
		g.frame();
		g.spec(40).ticks(1);
		g.ticks(30);
		assertEquals(Collections.singletonList("Energy for 0 special attacks</br>Energy for another in 0:12</br>Full energy in 2:42"),
			g.hoverOn(Orb.SPEC).frame().tooltips);
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void singleRingsAndFixedModeHaveTheirBoxesToo()
	{
		GameToScreen single = GameToScreen.positioned(Cfg.preset(Preset.EVERYTHING, "groupOrbs", false));
		int k = 0;
		java.awt.Point[] spots = {new java.awt.Point(100, 600), new java.awt.Point(300, 300), new java.awt.Point(500, 300),
			new java.awt.Point(700, 600)};
		for (net.runelite.client.ui.overlay.Overlay ov : single.overlays())
		{
			if (ov instanceof com.superorbs.overlay.OrbBounds)
			{
				ov.setPreferredLocation(spots[k++]); // four rings apart on the canvas
			}
		}
		single.hp(50, 99).spec(40); // spec below full: its box has something to say
		for (int i = 0; i < 60; i++) // single rings are placed one after another: give them time
		{
			single.frame();
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			assertEquals(o + " box with single rings", 1, single.hoverOn(o).frame().tooltips.size());
		}
		int spacing = GameToScreen.homeSpacing;
		GameToScreen.homeSpacing = 34;
		try
		{
			GameToScreen fixed = new GameToScreen(Cfg.preset(Preset.EVERYTHING, "scalePercent", 100)).fixedMode();
			fixed.checkR1 = false;
			fixed.hpButtonShown(true);
			fixed.specButtonShown(true);
			fixed.hp(50, 99).spec(40);
			for (int i = 0; i < 12; i++)
			{
				fixed.frame();
			}
			fixed.writesStick = true;
			for (OrbLook look : OrbLook.values())
			{
				set(fixed, "look", look);
				fixed.frame();
				for (Orb o : Orb.STATUS_ORBS)
				{
					assertEquals(look + " " + o + " box in fixed mode", 1, fixed.hoverOn(o).frame().tooltips.size());
				}
			}
		}
		finally
		{
			GameToScreen.homeSpacing = spacing;
		}
	}

	// ---- fix round 1: C1 (never over an orb, dwell, clicks, danger), I1 (prayer bonus), I2 (drawn this frame) ----

	@Test
	public void flickingNeverShowsABox()
	{
		GameToScreen g = pvm();
		g.prayer(60, 99).frame();
		g.hoverOn(Orb.PRAYER);
		g.press(); // the first flick lands before the wait is over
		for (int t = 0; t < 30; t++)
		{
			g.after(300).press();
			Frame f = g.frame();
			assertTrue("tick " + t + ": no box while clicking", f.tooltips.isEmpty());
			g.ticks(1);
		}
		// resting without a click on the same ring still shows nothing until the mouse leaves it
		g.after(2000);
		assertTrue(g.frame().tooltips.isEmpty());
		g.mouseAt(5, 780, 0);
		g.frame();
		assertEquals("back on the ring after leaving it: the box after the wait", 1, g.hoverOn(Orb.PRAYER).frame().tooltips.size());
	}

	@Test
	public void theBoxWaitsForTheMouseToRest()
	{
		GameToScreen g = pvm();
		g.prayer(60, 99).frame();
		Rectangle r = g.frame().canvas.get(Orb.PRAYER);
		g.mouseAt((int) r.getCenterX(), (int) r.getCenterY(), 0);
		assertTrue(g.frame().tooltips.isEmpty());
		g.after(OrbTooltips.DWELL_MS - 1);
		assertTrue("not before the wait", g.frame().tooltips.isEmpty());
		g.after(1);
		assertEquals(1, g.frame().tooltips.size());
	}

	/**
	 * Fable review m6: click a ring, right-click it, pick an entry with the pointer still on the ring: the click is
	 * not forgotten across the menu, so no box appears while the pointer never left.
	 */
	@Test
	public void aClickIsRememberedAcrossARightClickMenu()
	{
		GameToScreen g = pvm();
		try
		{
			Rectangle orb = g.frame().canvas.get(Orb.PRAYER);
			int x = (int) orb.getCenterX();
			int y = (int) orb.getCenterY();
			g.mouseAt(x, y, net.runelite.api.gameval.InterfaceID.Orbs.PRAYERBUTTON).press().frame();
			g.menuOpen(true);
			g.mouseAt(x, y, net.runelite.api.gameval.InterfaceID.Orbs.PRAYERBUTTON).frame();
			g.after(OrbTooltips.DWELL_MS).frame();
			g.menuOpen(false);
			g.mouseAt(x, y, net.runelite.api.gameval.InterfaceID.Orbs.PRAYERBUTTON).frame();
			assertTrue("no box after the menu", g.after(OrbTooltips.DWELL_MS * 2).frame().tooltips.isEmpty());
			g.mouseAt(1, 1, 0).frame();
			assertEquals("after leaving, the box works again", 1, g.hoverOn(Orb.PRAYER).frame().tooltips.size());
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void aClickBeforeTheFirstHoverFrameSuppressesTheBoxUntilLeaving()
	{
		GameToScreen g = pvm();
		try
		{
			Rectangle orb = g.frame().canvas.get(Orb.PRAYER);
			g.mouseAt((int) orb.getCenterX(), (int) orb.getCenterY(),
				net.runelite.api.gameval.InterfaceID.Orbs.PRAYERBUTTON).press().frame();
			assertTrue(g.after(OrbTooltips.DWELL_MS).frame().tooltips.isEmpty());
			g.mouseAt(1, 1, 0).frame();
			assertEquals(1, g.hoverOn(Orb.PRAYER).frame().tooltips.size());
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void toolsStayLiveAcrossLooksAndHiddenMinimapInGroupedAndIndividualLayouts()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.PVM));
		g.writesStick = true;
		g.productionOrder = true;
		com.superorbs.nativeorbs.Fake map = g.addWidget(net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch.MINIMAP,
			800, 0, 170, 170);
		try
		{
			for (boolean grouped : new boolean[] {true, false})
			{
				set(g, "groupOrbs", grouped);
				for (boolean hidden : new boolean[] {false, true})
				{
					set(g, "hideMinimap", hidden);
					for (OrbLook look : OrbLook.values())
					{
						String when = look + ", grouped=" + grouped + ", map hidden=" + hidden;
						set(g, "look", look);
						set(g, "runTooltip", true);
						g.energy(4700, false).frame();
						g.frame();
						g.frame(); // a look of another size: RuneLite places the group by its last size, one frame late
						assertEquals(when, hidden, map.w.isHidden());
						Frame f = g.hoverOn(Orb.RUN).frame();
						assertEquals(when, 1, f.tooltips.size());
						assertCoversNoOrb(g, f, when);
						g.energy(3300, false);
						assertTrue(when, !f.tooltips.equals(g.frame().tooltips));
						assertTrue(when, g.menuOpen(true).frame().tooltips.isEmpty());
						g.menuOpen(false);
						set(g, "runTooltip", false);
						assertTrue(when, g.frame().tooltips.isEmpty());
					}
				}
			}
		}
		finally
		{
			g.shutDown();
		}
	}

	private static void set(GameToScreen g, String key, Object value)
	{
		g.written.put(key, value);
		g.configChanged(key, String.valueOf(value));
	}

	@Test
	public void tipUsesTheLogicalCanvasAndKeepsTheExtraPrayerLabelVisible()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.PVM, "groupOrbs", false, "orbEnabled_HP", false,
			"orbEnabled_RUN", false, "orbEnabled_SPEC", false, "prayerTextMode", com.superorbs.model.PrayerTextMode.TIME_LEFT));
		try
		{
			g.productionOrder = true;
			Scenarios.praying(g);
			net.runelite.client.ui.overlay.Overlay prayer = g.overlays().stream()
				.filter(overlay -> "SuperOrbsPRAYER".equals(overlay.getName())).findFirst().get();
			prayer.setPreferredLocation(new java.awt.Point(395, 240));
			g.frame();
			g.frame();
			// The physical canvas is 1000 by 800. A box placed beneath this orb would be clipped at logical y=300.
			org.mockito.Mockito.when(g.client.getRealDimensions()).thenReturn(new java.awt.Dimension(565, 300));
			Frame f = g.hoverOn(Orb.PRAYER).frame();
			assertTrue("tip is inside the smaller drawing area", f.tooltipBox != null
				&& new Rectangle(565, 300).contains(f.tooltipBox));

			int width = f.tooltipBox.width + 30;
			org.mockito.Mockito.when(g.client.getRealDimensions()).thenReturn(new java.awt.Dimension(width, 310));
			prayer.setPreferredLocation(new java.awt.Point(width / 2 - 20, 0));
			g.frame();
			g.frame();
			Frame narrow = g.hoverOn(Orb.PRAYER).frame();
			Rectangle disc = narrow.canvas.get(Orb.PRAYER);
			Rectangle label = com.superorbs.render.OrbPainter.labelBox(g.lastState(Orb.PRAYER),
				(int) disc.getCenterX(), (int) disc.getCenterY(), 1.0);
			assertTrue("it does not fit the orb", !com.superorbs.render.OrbPainter.showsSecondLine(g.lastState(Orb.PRAYER), 1.0));
			assertTrue("a prayer label is drawn outside the orb", label != null);
			assertTrue("the tip appears below the label when there is room", narrow.tooltipBox != null
				&& narrow.tooltipBox.y >= label.y + label.height);
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void poisonChangeAndSpecialResourcesUpdateUnderAStationaryMouse()
	{
		GameToScreen g = pvm();
		try
		{
			g.hp(60, 99).varp(VarPlayerID.POISON, 6).tick().hitsplat(HitsplatID.POISON).ticks(11);
			Frame poison = g.hoverOn(Orb.HP).frame();
			assertTrue(poison.tooltips.toString(), poison.tooltips.get(0).startsWith("Next poison hit: 2 in 0:"));
			g.varp(VarPlayerID.POISON, 1_000_000);
			Frame venom = g.frame();
			assertTrue(venom.tooltips.toString(), venom.tooltips.get(0).startsWith("Next venom hit: 6 in ? (estimate)"));

			g.wear(ItemID.SOULREAPER, ItemID.RONDACHE).varp(VarPlayerID.SOULREAPER_STACKS, 3)
				.varbit(VarbitID.RONDACHE_CHARGES, 12).frame();
			assertEquals(Collections.singletonList("Soulreaper stacks: 3/5</br>Rondache charges: 12/20 (10 per attack)"),
				g.hoverOn(Orb.SPEC).frame().tooltips);
			g.varp(VarPlayerID.SOULREAPER_STACKS, 2).varbit(VarbitID.RONDACHE_CHARGES, 9);
			assertEquals(Collections.singletonList("Soulreaper stacks: 2/5</br>Rondache charges: 9/20 (10 per attack)"),
				g.frame().tooltips);
		}
		finally
		{
			g.shutDown();
		}
	}

	@Test
	public void noBoxAtLowHitpointsOrJustAfterAHit()
	{
		GameToScreen low = pvm();
		low.hp(15, 99).frame();
		assertTrue("low hitpoints", low.hoverOn(Orb.HP).frame().tooltips.isEmpty());
		GameToScreen hit = pvm();
		hit.hp(60, 99).at(100_000).tick();
		hit.frame();
		hit.hoverOn(Orb.HP);
		assertEquals(1, hit.frame().tooltips.size());
		hit.hitsplat(HitsplatID.DAMAGE_ME);
		for (int t = 0; t < 9; t++)
		{
			hit.ticks(1);
			assertTrue("tick " + t + " after the hit", hit.frame().tooltips.isEmpty());
		}
		hit.ticks(1);
		assertEquals("10 ticks later", 1, hit.frame().tooltips.size());
	}

	@Test
	public void prayerBonusFromTheWornGearAndLabelledWhenAnItemIsUnknown()
	{
		net.runelite.client.game.ItemManager items = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);
		org.mockito.Mockito.when(items.getItemStats(ItemID.DRAGON_DAGGER)).thenReturn(stats(4));
		org.mockito.Mockito.when(items.getItemStats(ItemID.RONDACHE)).thenReturn(stats(2));
		GameToScreen g = pvm();
		g.setPlugin("itemManager", items);
		g.wear(ItemID.DRAGON_DAGGER, ItemID.RONDACHE).at(100_000).tick();
		g.frame();
		String t = g.hoverOn(Orb.PRAYER).frame().tooltips.get(0);
		assertTrue(t, t.endsWith("Prayer bonus: +6"));
		// an item without stats in RuneLite: counted 0, and the line says it is not exact
		g.wear(ItemID.ABYSSAL_WHIP, ItemID.RONDACHE).tick();
		g.frame();
		t = g.hoverOn(Orb.PRAYER).frame().tooltips.get(0);
		assertTrue(t, t.endsWith("Prayer bonus: +2 (estimate)"));
	}

	private static net.runelite.client.game.ItemStats stats(int prayer)
	{
		return new net.runelite.client.game.ItemStats(true, 1.0, 0,
			net.runelite.client.game.ItemEquipmentStats.builder().prayer(prayer).build());
	}

	@Test
	public void noBoxForARingThatIsNotDrawnThisFrame()
	{
		for (String kind : new String[] {"apply", "paint", "state"})
		{
			GameToScreen g = pvm();
			g.hp(50, 99).frame();
			g.hoverOn(Orb.HP);
			assertEquals(1, g.frame().tooltips.size());
			System.setProperty(Failsafe.PROPERTY, kind);
			try
			{
				for (int i = 0; i < 4; i++)
				{
					Frame f = g.frame();
					if (!f.drawn(Orb.HP))
					{
						assertTrue(kind + " frame " + i + ": a box over a ring that is not drawn", f.tooltips.isEmpty());
					}
				}
			}
			finally
			{
				System.clearProperty(Failsafe.PROPERTY);
			}
		}
	}

	/** Every orb we draw (out to its outermost band) and every game orb on show: the box covers none of them. */
	static void assertCoversNoOrb(GameToScreen g, Frame f, String when)
	{
		if (f.tooltipBox == null)
		{
			return;
		}
		assertTrue(when + ": the box has its real size " + f.tooltipBox, f.tooltipBox.width > 40 && f.tooltipBox.height > 12);
		for (Map.Entry<Orb, Rectangle> e : f.canvas.entrySet())
		{
			assertTrue(when + ": box " + f.tooltipBox + " over the " + e.getKey() + " ring " + e.getValue(),
				!f.tooltipBox.intersects(OrbTooltips.ringReach(e.getValue())));
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (g.gameOrbVisibleNow(o))
			{
				net.runelite.api.widgets.Widget box = g.gameOrb(o)[0].w;
				assertTrue(when + ": box over the game's " + o + " orb", !f.tooltipBox.intersects(box.getBounds()));
			}
		}
		assertTrue(when + ": box off the canvas", new Rectangle(0, 0, g.canvasW, g.canvasH).contains(f.tooltipBox));
	}

	@Test
	public void theBoxNeverCoversAnOrbInAnyLayoutOrSize()
	{
		int shown = 0;
		for (Arrangement a : Arrangement.values())
		{
			for (int pct : new int[] {60, 100, 150, 200})
			{
				GameToScreen g = new GameToScreen(Cfg.preset(Preset.EVERYTHING, "arrangement", a, "scalePercent", pct));
				g.checkR1 = false;
				g.hp(50, 99).spec(40).frame();
				shown += hoverAll(g, a + " " + pct + " %");
			}
		}
		int[][] spots = {{100, 600}, {300, 300}, {500, 300}, {700, 600}};
		int[][] stacked = {{900, 20}, {900, 60}, {900, 100}, {900, 140}};
		for (int[][] at : new int[][][] {spots, stacked})
		{
			for (int pct : new int[] {60, 100, 200})
			{
				GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.EVERYTHING, "groupOrbs", false, "scalePercent", pct));
				g.checkR1 = false;
				int k = 0;
				for (net.runelite.client.ui.overlay.Overlay ov : g.overlays())
				{
					if (ov instanceof com.superorbs.overlay.OrbBounds)
					{
						ov.setPreferredLocation(new java.awt.Point(at[k][0], at[k][1]));
						k++;
					}
				}
				g.hp(50, 99).spec(40);
				for (int i = 0; i < 60; i++)
				{
					g.frame();
				}
				shown += hoverAll(g, "single rings " + pct + " %");
			}
		}
		int spacing = GameToScreen.homeSpacing;
		GameToScreen.homeSpacing = 34;
		try
		{
			for (int pct : new int[] {60, 100})
			{
				GameToScreen fixed = new GameToScreen(Cfg.preset(Preset.EVERYTHING, "scalePercent", pct)).fixedMode();
				fixed.checkR1 = false;
				fixed.hpButtonShown(true);
				fixed.specButtonShown(true);
				fixed.hp(50, 99).spec(40);
				for (int i = 0; i < 12; i++)
				{
					fixed.frame();
				}
				shown += hoverAll(fixed, "fixed " + pct + " %");
			}
		}
		finally
		{
			GameToScreen.homeSpacing = spacing;
		}
		assertTrue("boxes were shown and checked: " + shown, shown > 60);
	}

	/** Hovers every drawn ring and checks the box; the number of boxes shown. */
	private static int hoverAll(GameToScreen g, String when)
	{
		int shown = 0;
		Frame last = g.frame();
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!last.drawn(o))
			{
				continue;
			}
			Frame f = g.hoverOn(o).frame();
			assertCoversNoOrb(g, f, when + " " + o);
			shown += f.tooltipBox != null ? 1 : 0;
		}
		return shown;
	}

	@Test
	public void aGameOrbOnShowBesideTheRingsIsNeverCovered()
	{
		// spec orb off: the game's own spec orb shows at its home (x 900, y 160); the other rings stand in a column just
		// right of it, so the roomiest side of the group (left) would put the box on that game orb
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.EVERYTHING, "orbEnabled_SPEC", false, "arrangement",
			Arrangement.COLUMN));
		g.checkR1 = false;
		g.resizeCanvas(1200, 800);
		for (net.runelite.client.ui.overlay.Overlay ov : g.overlays())
		{
			if (ov instanceof com.superorbs.overlay.OrbBounds)
			{
				ov.setPreferredLocation(new java.awt.Point(1000, 100));
			}
		}
		g.hp(50, 99);
		// Fable review S0: positioned from the first frame, the column starts at its default spot, where prayer and run
		// reach the game's spec orb and are held as the game's orbs; after the move they come back once the dry run
		// has passed for 30 frames (by design), so wait that hold out
		for (int i = 0; i < 60; i++)
		{
			g.frame();
		}
		assertTrue("the game's spec orb is on show", g.gameOrbVisibleNow(Orb.SPEC));
		int shown = 0;
		for (Orb o : new Orb[] {Orb.HP, Orb.PRAYER, Orb.RUN})
		{
			Frame f = g.hoverOn(o).frame();
			assertTrue(o + " ring drawn", f.drawn(o));
			assertCoversNoOrb(g, f, "game orb beside the rings, " + o);
			shown += f.tooltipBox != null ? 1 : 0;
		}
		assertTrue("boxes shown", shown > 0);
	}

	@Test
	public void theBoxKeepsItsBackgroundOnEveryFrame()
	{
		GameToScreen g = pvm();
		g.varbit(VarbitID.QUICKPRAYER_SELECTED, (1 << 14) | (1 << 26));
		Scenarios.praying(g);
		g.hoverOn(Orb.PRAYER);
		int first = 0;
		for (int i = 0; i < 4; i++)
		{
			Frame f = g.frame();
			Rectangle b = f.tooltipBox;
			assertTrue("box on frame " + i, b != null);
			// 3 px inside the bottom-right corner: the box's own background, never bare game behind the words
			int px = f.img.getRGB(b.x + b.width - 3, b.y + b.height - 3);
			assertTrue("background on frame " + i + ": " + Integer.toHexString(px), (px >>> 24) != 0);
			if (i == 0)
			{
				first = px;
			}
			assertEquals("same background on frame " + i, first, px);
		}
	}

	@Test
	public void aSpriteThatLoadsLateGrowsTheBoxAndItStaysOffEveryOrb()
	{
		GameToScreen g = pvm("quickPrayerPreviewPlace", com.superorbs.model.QuickPreviewPlace.IN_HOVER_BOX);
		g.varbit(VarbitID.QUICKPRAYER_SELECTED, (1 << 14) | (1 << 26));
		Scenarios.praying(g);
		java.util.concurrent.atomic.AtomicBoolean loaded = new java.util.concurrent.atomic.AtomicBoolean();
		org.mockito.stubbing.Answer<?> real = i ->
		{
			java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(20, 20, java.awt.image.BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D gr = img.createGraphics();
			gr.setColor(new java.awt.Color(0xFF000000 | i.<Integer>getArgument(0), true));
			gr.fillRect(0, 0, 20, 20);
			gr.dispose();
			return img;
		};
		org.mockito.Mockito.when(g.spriteManager.getSprite(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
			.thenAnswer(i -> loaded.get() ? real.answer(i) : null);
		Frame before = g.hoverOn(Orb.PRAYER).frame();
		assertEquals("no icons yet " + before.tooltips, 1, before.tooltips.size());
		assertTrue(before.tooltipBox != null);
		assertCoversNoOrb(g, before, "sprite not loaded");
		loaded.set(true);
		Frame after = g.frame();
		assertEquals("icons once the sprite loads", 2, after.tooltips.size());
		assertTrue("the box grew to hold the icon row: " + before.tooltipBox + " -> " + after.tooltipBox,
			after.tooltipBox.height > before.tooltipBox.height);
		assertCoversNoOrb(g, after, "sprite loaded late");
		int px = after.img.getRGB(after.tooltipBox.x + after.tooltipBox.width - 3, after.tooltipBox.y + after.tooltipBox.height - 3);
		assertTrue("the icon row is inside the background", (px >>> 24) != 0);
	}
}
