package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.QuickPreviewPlace;
import java.awt.Rectangle;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.config.TooltipPositionType;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.junit.Test;

/**
 * Quick Prayer Preview (Enriath / Hydrox6) built in: the chosen quick prayers show at once while the mouse is on the
 * prayer orb or bar, opposite RuneLite's tooltips, with them, or in this plugin's prayer box; never twice.
 */
public class QuickPrayerPreviewGameToScreenTest
{
	static final String MELEE_ZEAL = "[icon " + SpriteID.Prayeron.PROTECT_FROM_MELEE + "][icon " + SpriteID.Prayeron.ZEAL + "]";

	static GameToScreen game(Object... kv)
	{
		Object[] all = new Object[kv.length + 4];
		all[0] = "quickPrayerPreview";
		all[1] = true;
		all[2] = "prayerTooltip";
		all[3] = false;
		System.arraycopy(kv, 0, all, 4, kv.length);
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, all));
		g.varbit(VarbitID.QUICKPRAYER_SELECTED, (1 << 14) | (1 << 26)).varbit(VarbitID.PRAYER_ZEAL_UNLOCKED, 1);
		g.prayer(43, 99).frame();
		return g;
	}

	/** The mouse on the prayer ring's middle (its live spot) for one client tick, then a frame: no wait. */
	static Frame pointAtPrayer(GameToScreen g)
	{
		Frame last = g.frame();
		Rectangle r = last.canvas.get(Orb.PRAYER);
		g.mouseAt((int) r.getCenterX(), (int) r.getCenterY(), InterfaceID.Orbs.PRAYERBUTTON);
		return g.frame();
	}

	@Test
	public void oppositeShowsAtOnceAboveTheMouseWhenRuneLitesTooltipsGoUnderIt()
	{
		GameToScreen g = game();
		Frame f = pointAtPrayer(g);
		assertEquals("at once, no wait", MELEE_ZEAL, f.preview);
		assertTrue("not in a hover box", f.tooltips.isEmpty());
		java.awt.Point m = g.mouse();
		assertNotNull(f.previewBox);
		assertEquals("above the mouse (RuneLite's default: tooltips under it)", Math.max(0, m.y - 2 - f.previewBox.height), f.previewBox.y);
		assertEquals(Math.min(g.canvasW - f.previewBox.width, m.x), f.previewBox.x);
		// RuneLite's tooltips above the mouse: the preview goes under it
		RuneLiteConfig core = mock(RuneLiteConfig.class);
		when(core.tooltipPosition()).thenReturn(TooltipPositionType.ABOVE_CURSOR);
		when(g.configManager.getConfig(RuneLiteConfig.class)).thenReturn(core);
		f = g.frame();
		assertEquals(Math.min(g.canvasH - f.previewBox.height, m.y + 24), f.previewBox.y);
		// the mouse leaves: gone
		g.mouseAt(5, 780, 0);
		assertEquals("", g.frame().preview);
		// off: nothing
		GameToScreen off = game("quickPrayerPreview", false);
		assertEquals("", pointAtPrayer(off).preview);
	}

	@Test
	public void noPreviewOnRuinousPowersWithNothingChosenOrWithAMenuOpen()
	{
		GameToScreen g = game();
		g.varbit(VarbitID.PRAYERBOOK, 1);
		assertEquals("", pointAtPrayer(g).preview);
		g.varbit(VarbitID.PRAYERBOOK, 0).varbit(VarbitID.QUICKPRAYER_SELECTED, 0);
		assertEquals("", pointAtPrayer(g).preview);
		g.varbit(VarbitID.QUICKPRAYER_SELECTED, 1 << 14);
		assertEquals("[icon " + SpriteID.Prayeron.PROTECT_FROM_MELEE + "]", pointAtPrayer(g).preview);
		g.menuOpen(true);
		assertEquals("", g.frame().preview);
	}

	@Test
	public void withOtherTooltipsHandsTheRowToRuneLite()
	{
		GameToScreen g = game("quickPrayerPreviewPlace", QuickPreviewPlace.WITH_OTHERS);
		TooltipManager manager = mock(TooltipManager.class);
		g.plugin.tooltipManager = manager;
		Frame f = pointAtPrayer(g);
		assertEquals(MELEE_ZEAL, f.preview);
		assertNull("RuneLite draws it", f.previewBox);
		verify(manager, times(1)).add(org.mockito.ArgumentMatchers.any(Tooltip.class));
		g.mouseAt(5, 780, 0);
		g.frame();
		verify(manager, times(1)).add(org.mockito.ArgumentMatchers.any(Tooltip.class));
	}

	@Test
	public void inTheHoverBoxJoinsThePrayerBoxAndIsNeverShownTwice()
	{
		GameToScreen g = game("quickPrayerPreviewPlace", QuickPreviewPlace.IN_HOVER_BOX, "prayerTooltip", true);
		Scenarios.praying(g);
		Frame f = g.hoverOn(Orb.PRAYER).frame();
		assertEquals("", f.preview);
		assertEquals(2, f.tooltips.size());
		assertTrue(f.tooltips.get(0), f.tooltips.get(0).startsWith("Time left: "));
		assertEquals(MELEE_ZEAL, f.tooltips.get(1));
		// without the prayer box: a box with the icons only
		GameToScreen alone = game("quickPrayerPreviewPlace", QuickPreviewPlace.IN_HOVER_BOX);
		Frame a = alone.hoverOn(Orb.PRAYER).frame();
		assertEquals("Quick prayers", a.tooltips.get(0));
		assertEquals(MELEE_ZEAL, a.tooltips.get(1));
		// Opposite with the prayer box on: the words in the box, the icons once, beside it
		GameToScreen both = game("prayerTooltip", true);
		Scenarios.praying(both);
		Frame b = both.hoverOn(Orb.PRAYER).frame();
		assertEquals(1, b.tooltips.size());
		assertEquals(MELEE_ZEAL, b.preview);
	}

	@Test
	public void theBarsShowItToo()
	{
		GameToScreen g = BarsGameToScreenTest.bars("quickPrayerPreview", true);
		g.varbit(VarbitID.QUICKPRAYER_SELECTED, 1 << 14);
		try
		{
			BarsGameToScreenTest.settle(g);
			Rectangle btn = BarsGameToScreenTest.button(g, Orb.PRAYER);
			g.mouseAt((int) btn.getCenterX(), (int) btn.getCenterY(), InterfaceID.Orbs.PRAYERBUTTON);
			assertEquals("[icon " + SpriteID.Prayeron.PROTECT_FROM_MELEE + "]", g.frame().preview);
			// anywhere on the bar, not only its live spot
			Rectangle face = g.frame().canvas.get(Orb.PRAYER);
			g.mouseAt((int) face.getCenterX(), face.y + 3, 0);
			assertEquals("[icon " + SpriteID.Prayeron.PROTECT_FROM_MELEE + "]", g.frame().preview);
			assertEquals(OrbLook.BARS, g.config.look());
		}
		finally
		{
			g.shutDown();
		}
	}
}
