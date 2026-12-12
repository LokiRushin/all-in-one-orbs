package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.RingThickness;
import java.awt.Rectangle;
import org.junit.Test;

public class RingThicknessTest
{
	@Test
	public void theRingGrowsInwardAndKeepsItsClickBox()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "hpRegenLine", false, "lowHpFlash", false));
		game.hpButtonShown(true);
		game.writesStick = true;
		Rectangle ring = null;
		Rectangle button = null;
		int lastCount = -1;
		for (RingThickness thickness : RingThickness.values())
		{
			game.written.put("ringThickness", thickness);
			GameToScreen.Frame frame = game.hp(99, 99).frame();
			assertTrue(frame.drawn(Orb.HP));
			Rectangle hp = frame.rects.get(Orb.HP);
			Rectangle nativeButton = game.buttonBox(Orb.HP);
			if (ring != null)
			{
				assertEquals(ring, hp);
				assertEquals(button, nativeButton);
			}
			ring = hp;
			button = nativeButton;
			assertEquals(thickness, game.lastState(Orb.HP).ringThickness);
			int count = OwnerRound1Test.countColour(frame.img, hp, game.lastState(Orb.HP).ringColour.getRGB() & 0xffffff);
			assertTrue("more band pixels for " + thickness, count > lastCount);
			lastCount = count;
		}
	}
}
