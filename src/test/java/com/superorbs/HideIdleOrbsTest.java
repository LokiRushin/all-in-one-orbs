package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.*;
import java.awt.event.MouseEvent;
import java.util.*;
import net.runelite.api.*;
import net.runelite.api.events.HitsplatApplied;
import org.junit.Test;

/** "Hide orbs when idle": only the picture goes; the orb keeps its place, its game button and its saved spot. */
public class HideIdleOrbsTest
{
	private static final Set<Orb> ALL = EnumSet.copyOf(Orb.STATUS_ORBS);

	private static GameToScreen game(HideIdle mode, Object... more)
	{
		var kv = new ArrayList<Object>(List.of("hideWhenIdle", mode, "minimapToggleButton", false));
		kv.addAll(Arrays.asList(more));
		var g = GameToScreen.positioned(Cfg.with(kv.toArray()));
		g.frameImageWidth = 1000;
		g.frameImageHeight = 300;
		g.hp(99, 99).prayer(99, 99).energy(10000, false).spec(100).ticks(20);
		return g;
	}

	/** The status orbs with a painted pixel in this frame. */
	private static Set<Orb> seen(GameToScreen g)
	{
		var f = g.frame();
		var out = EnumSet.noneOf(Orb.class);
		boolean blank = Arrays.stream(f.img.getRGB(0, 0, f.img.getWidth(), f.img.getHeight(), null, 0, f.img.getWidth())).allMatch(p -> p >>> 24 == 0);
		assertEquals("every orb keeps its place", ALL, f.rects.keySet());
		for (Orb o : ALL)
		{
			var img = f.orbImage(o, 0);
			for (int i = 0; i < img.getWidth() * img.getHeight(); i++)
				if (img.getRGB(i % img.getWidth(), i / img.getWidth()) >>> 24 != 0)
					out.add(o);
		}
		assertEquals("nothing is left beside an unseen orb", out.isEmpty(), blank);
		return out;
	}

	private static void hit(GameToScreen g, boolean onMe)
	{
		var splat = mock(Hitsplat.class);
		when(splat.getHitsplatType()).thenReturn(onMe ? HitsplatID.BLOCK_ME : HitsplatID.DAMAGE_ME);
		when(splat.isMine()).thenReturn(!onMe);
		var e = new HitsplatApplied();
		e.setActor(onMe ? g.client.getLocalPlayer() : mock(NPC.class));
		e.setHitsplat(splat);
		g.plugin.onHitsplatApplied(e);
	}

	@Test
	public void eachOrbHidesWhileFullAndNothingElseChanges()
	{
		assertEquals(ALL, seen(game(HideIdle.NEVER)));
		for (OrbLook look : new OrbLook[] {OrbLook.RINGS, OrbLook.BARS, OrbLook.CLASSIC, null})
		{
			// null: the default look with every orb on its own
			Object[] kv = {"look", look == null ? OrbLook.RINGS : look, "groupOrbs", look != null};
			var g = game(HideIdle.FULL, kv);
			var shown = game(HideIdle.NEVER, kv);
			assertEquals(EnumSet.noneOf(Orb.class), seen(g));
			var f = g.frame();
			assertEquals("same places, same game buttons", shown.frame().canvas + shown.frame().widgets, f.canvas + f.widgets);
			assertEquals("no widget is written", 0, g.plugin.frameWrites);
			g.hp(98, 99).energy(9900, false).tick();
			assertEquals(EnumSet.of(Orb.HP, Orb.RUN), seen(g));
			g.hp(99, 99).pray(Prayer.PIETY).spec(90).energy(10000, false).ticks(11);
			assertEquals("a prayer is on", EnumSet.of(Orb.PRAYER, Orb.SPEC), seen(g));
			g.varp(net.runelite.api.gameval.VarPlayerID.POISON, 6).pray().spec(100).ticks(2);
			assertTrue("poisoned", seen(g).contains(Orb.HP));
		}
	}

	@Test
	public void afterAFightTheyStayForTheDelayAndWarningsAlwaysShow()
	{
		for (boolean onMe : new boolean[] {true, false})
		{
			var g = game(HideIdle.OUT_OF_COMBAT, "hideIdleDelay", 15);
			g.hp(60, 99).prayer(50, 99).energy(5000, false).spec(40).ticks(11);
			assertEquals(EnumSet.noneOf(Orb.class), seen(g));
			hit(g, onMe);
			assertEquals("a fight, also when only attacked", ALL, seen(g));
			g.ticks(14);
			assertEquals(ALL, seen(g));
			g.ticks(2);
			assertEquals(EnumSet.noneOf(Orb.class), seen(g));
			g.hp(10, 99).prayer(5, 99).energy(1000, false).varp(net.runelite.api.gameval.VarPlayerID.SA_ATTACK, 1).ticks(1);
			assertEquals("low, low, low, special attack on", ALL, seen(g));
		}
		var lost = game(HideIdle.OUT_OF_COMBAT);
		assertEquals(EnumSet.noneOf(Orb.class), seen(lost));
		lost.hp(80, 99).tick();
		assertEquals("hitpoints lost without a hit", EnumSet.of(Orb.HP), seen(lost));
		lost.ticks(9);
		assertEquals(EnumSet.of(Orb.HP), seen(lost));
		lost.tick();
		assertEquals(EnumSet.noneOf(Orb.class), seen(lost));
		var both = game(HideIdle.FULL_OUT_OF_COMBAT);
		assertEquals(EnumSet.noneOf(Orb.class), seen(both));
		both.hp(98, 99).tick();
		assertEquals(EnumSet.of(Orb.HP), seen(both));
		hit(both, false);
		assertEquals(ALL, seen(both));
	}

	@Test
	public void theMouseOrAltBringsItBackAndAnUnseenOrbIsNeverClicked()
	{
		var g = game(HideIdle.FULL);
		var face = g.frame().canvas.get(Orb.PRAYER);
		int x = (int) face.getCenterX();
		int y = (int) face.getCenterY();
		assertTrue("pressed before it was seen: nothing happens", press(g, x, y));
		g.mouseAt(x, y, net.runelite.api.gameval.InterfaceID.Orbs.PRAYERBUTTON);
		assertEquals(EnumSet.of(Orb.PRAYER), seen(g));
		assertFalse("seen: the game's own button", press(g, x, y));
		when(g.client.isMenuOpen()).thenReturn(true);
		g.mouseAt(5, 5, 0);
		assertEquals("its menu is open", EnumSet.of(Orb.PRAYER), seen(g));
		when(g.client.isMenuOpen()).thenReturn(false);
		assertEquals(EnumSet.noneOf(Orb.class), seen(g));
		g.plugin.singleDrag().hotkey().hotkeyPressed();
		assertEquals("Alt shows all, to move them", ALL, seen(g));
	}

	@Test
	public void aPassThatEndsEarlyKeepsNoOrbHidden() throws Exception
	{
		var g = game(HideIdle.FULL);
		assertEquals(EnumSet.noneOf(Orb.class), seen(g));
		var source = (com.superorbs.overlay.OrbStateSource) g.get("overlaySource");
		assertTrue(source.state(Orb.HP, 0).get().hidden);
		g.set("idleFrame", (long) g.get("frameNo") - 1);
		assertFalse("not decided in this frame", source.state(Orb.HP, 0).get().hidden);
	}

	@Test
	public void aReminderShowsTheOrbAndItWorks()
	{
		var g = game(HideIdle.FULL, "regenPotionReminder", true);
		assertEquals(EnumSet.noneOf(Orb.class), seen(g));
		g.carry(net.runelite.api.gameval.ItemID._3DOSE1PRAYER_REGENERATION).tick();
		assertEquals(EnumSet.of(Orb.PRAYER), seen(g));
		var face = g.frame().canvas.get(Orb.PRAYER);
		assertFalse(press(g, (int) face.getCenterX(), (int) face.getCenterY()));
	}

	private static boolean press(GameToScreen g, int x, int y)
	{
		return g.plugin.clickGuard().mousePressed(new MouseEvent(new java.awt.Canvas(), MouseEvent.MOUSE_PRESSED, 0, MouseEvent.BUTTON1_DOWN_MASK, x, y, 1, false, 1)).isConsumed();
	}
}
