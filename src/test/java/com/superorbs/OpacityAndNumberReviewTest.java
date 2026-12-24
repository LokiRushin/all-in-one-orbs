package com.superorbs;

import static org.junit.Assert.*;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.*;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.overlay.*;
import java.awt.*;
import java.util.*;
import net.runelite.api.gameval.*;
import net.runelite.api.widgets.Widget;
import org.junit.*;

/** Review of "Opacity" and "Number place". */
public class OpacityAndNumberReviewTest
{
	private GameToScreen g;

	@After
	public void close()
	{
		if (g != null)
			g.shutDown();
	}

	private void game(Object... settings)
	{
		close();
		g = GameToScreen.positioned(Cfg.with(settings));
		g.keep = false;
		g.frameImageWidth = 1000;
		g.frameImageHeight = 700;
		g.hp(84, 99).prayer(34, 99).energy(6000, false).spec(50).ticks(3);
	}

	private void at(Orb orb, int x, int y)
	{
		for (var o : g.overlays())
			if (o instanceof SingleOrbOverlay && ((SingleOrbOverlay) o).anchorOrb() == orb)
				o.setPreferredLocation(new Point(x, y));
	}

	private GameToScreen.Frame settled()
	{
		for (int i = 0; i < 40; i++)
			g.frame();
		return g.frame();
	}

	private Rectangle number(Orb orb)
	{
		for (var o : g.overlays())
			if (o instanceof OrbBounds)
			{
				var l = ((OrbBounds) o).labelBounds(orb, ((OrbBounds) o).drawnFrame(orb));
				if (l != null)
					return l;
			}
		return null;
	}

	private double opacity(Orb orb)
	{
		return ((OrbStateSource) g.get("overlaySource")).state(orb, 0).get().opacity;
	}

	/** The orbs draw above the game's interfaces: a number must stand clear of an open one, as the orb itself does. */
	@Test
	public void aNumberIsNotPaintedOnAnOpenBank()
	{
		game("numberPlace", NumberPlace.RIGHT, "groupOrbs", false);
		at(Orb.HP, 300, 300);
		var hp = settled().canvas.get(Orb.HP);
		var clear = new Rectangle(hp);
		clear.grow(com.superorbs.render.OrbPainter.outerMargin(hp), 0);
		when(g.client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
		Fake modal = g.addWidget(InterfaceID.ToplevelOsrsStretch.MAINMODAL, 0, 0, 1200, 800);
		Fake bank = g.addWidget(modal, InterfaceID.Bankmain.UNIVERSE, clear.x + clear.width + 1, 150, 480, 330);
		when(modal.w.getNestedChildren()).thenReturn(new Widget[] {bank.w});
		assertTrue("the orb is beside the bank", settled().drawn(Orb.HP));
		var n = number(Orb.HP);
		assertTrue("number " + n + " bank " + bank.w.getBounds(), n == null || !n.intersects(bank.w.getBounds()));
	}

	/** What "Hide orbs when idle" always shows is important: it must not be faint either. */
	@Test
	public void lowWithoutAFlashIsNotFaint()
	{
		game("opacity", 20, "lowHpFlash", false, "lowRunFlash", false);
		g.hp(9, 99).energy(300, false).tick().frame();
		assertEquals("hitpoints 9 of 99", 1, opacity(Orb.HP), 0);
		assertEquals("run energy 3%", 1, opacity(Orb.RUN), 0);
	}

	@Test
	public void anArmedSpecialAttackIsNotFaint()
	{
		game("opacity", 20);
		g.varp(VarPlayerID.SA_ATTACK, 1).tick().frame();
		assertEquals(1, opacity(Orb.SPEC), 0);
	}

	@Test
	public void theRestorePreviewIsNotFaint()
	{
		game("opacity", 20, "restorePreview", true);
		g.hoverItem(ItemID.SHARK, InterfaceID.Inventory.ITEMS).frame();
		assertEquals(1, opacity(Orb.HP), 0);
	}

	/** "Hide orbs when idle" keeps the orb its menu was opened on; here it turns faint under its own menu. */
	@Test
	public void anOrbStaysSolidWhileItsMenuIsOpen()
	{
		game("opacity", 20);
		var c = settled().canvas.get(Orb.PRAYER);
		g.mouseAt((int) c.getCenterX(), (int) c.getCenterY(), InterfaceID.Orbs.PRAYERBUTTON).frame();
		assertEquals("under the mouse", 1, opacity(Orb.PRAYER), 0);
		g.menuOpen(true).clientTick().frame();
		assertEquals("its menu is open", 1, opacity(Orb.PRAYER), 0);
	}

	/** README: "Grouped orbs do this together". */
	@Test
	public void aGroupsNumbersStandOutsideOrInsideTogether()
	{
		game("groupOrbs", true, "numberPlace", NumberPlace.LEFT, "gap", 30, "showPercent", true, "arrangement", com.superorbs.layout.Arrangement.ROW);
		for (var o : g.overlays())
			o.setPreferredLocation(new Point(300, 300));
		g.spec(100).tick();
		settled();
		var outside = EnumSet.noneOf(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
			if (number(o) != null)
				outside.add(o);
		assertTrue("outside " + outside, outside.isEmpty() || outside.size() == 4);
	}

	/** Hovering clips the picture at the half-way line to a neighbour; the number beside it must stay whole. */
	@Test
	public void hoveringDoesNotCutTheNumberBelow()
	{
		game("look", OrbLook.BARS, "numberPlace", NumberPlace.BELOW, "groupOrbs", false, "barWidth_HP", 8, "opacity", 100, "hpRegenLine", false);
		at(Orb.HP, 300, 300);
		var hp = settled().canvas.get(Orb.HP);
		for (var o : g.overlays())
			if (o instanceof SingleOrbOverlay && ((SingleOrbOverlay) o).anchorOrb() == Orb.HP)
				((SingleOrbOverlay) o).saveDrag(new Point((int) hp.getCenterX(), (int) hp.getCenterY()), g.canvasW, g.canvasH);
			else if (o instanceof SingleOrbOverlay && ((SingleOrbOverlay) o).anchorOrb() == Orb.SPEC)
				((SingleOrbOverlay) o).saveDrag(new Point(hp.x + hp.width + 2 + 50, hp.y + 8), g.canvasW, g.canvasH);
		var f = settled();
		var n = number(Orb.HP);
		assertNotNull(n);
		assertTrue("placed close " + f.canvas, f.canvas.get(Orb.SPEC).x - hp.x - hp.width < 8);
		var before = f.img.getRGB(n.x, n.y, n.width, n.height, null, 0, n.width);
		g.mouseAt((int) hp.getCenterX(), (int) hp.getCenterY(), InterfaceID.Orbs.HEALTHBUTTON);
		f = g.frame();
		assertTrue(g.plugin.hoverLevel(Orb.HP) > 0);
		assertArrayEquals("the number's pixels", before, f.img.getRGB(n.x, n.y, n.width, n.height, null, 0, n.width));
	}
}
