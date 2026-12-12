package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.RimStyle;
import com.superorbs.model.RingThickness;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbState;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import org.junit.Test;

public class RimStyleTest
{
	@Test
	public void allThreeRimsKeepTheRingThicknessAndClickPlacement()
	{
		GameToScreen game = ReviewFrameFixture.productionGame(Cfg.preset(Preset.MINIMAL, "hpRegenLine", false), 150, 160);
		game.hpButtonShown(true);
		game.writesStick = true;
		try
		{
			game.frame();
			Rectangle bounds = null;
			Rectangle button = null;
			for (RimStyle rim : RimStyle.values())
			{
				game.written.put("rim", rim);
				int lastCount = -1;
				for (RingThickness thickness : RingThickness.values())
				{
					game.written.put("ringThickness", thickness);
					GameToScreen.Frame frame = game.hp(99, 99).frame();
					Rectangle ring = frame.canvas.get(Orb.HP);
					assertTrue(frame.drawn(Orb.HP));
					Rectangle liveButton = game.buttonBox(Orb.HP);
					if (bounds != null)
					{
						assertEquals(bounds, ring);
						assertEquals(button, liveButton);
					}
					bounds = ring;
					button = liveButton;
					assertEquals(rim, game.lastState(Orb.HP).rim);
					int pixels = OwnerRound1Test.countColour(frame.img, ring, game.lastState(Orb.HP).ringColour.getRGB() & 0xffffff);
					assertTrue(rim + " " + thickness, pixels > lastCount);
					lastCount = pixels;
				}
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void theRimChangesOuterPixelsAndLeavesTheWarningReachIntact()
	{
		assertEquals(RimStyle.DARK, Cfg.with().rim());
		OrbState hp = OrbState.builder().orb(Orb.HP).fraction(1).ringColour(Color.GREEN)
			.breathing(OrbState.Breathing.RED).ringThickness(RingThickness.THICK).build();
		int outsideTrack = 50 + OrbPainter.radius(2.0) - 2;
		int warning = 50 + OrbPainter.outerReach(OrbPainter.radius(2.0)) - 2;
		BufferedImage dark = paint(hp);
		BufferedImage silver = paint(hp.toBuilder().rim(RimStyle.SILVER).build());
		BufferedImage none = paint(hp.toBuilder().rim(RimStyle.NONE).build());
		assertNotEquals(dark.getRGB(outsideTrack, 50), silver.getRGB(outsideTrack, 50));
		assertEquals(0xc7ccd2, silver.getRGB(outsideTrack, 50) & 0xffffff);
		assertEquals(Color.GREEN.getRGB(), none.getRGB(outsideTrack, 50));
		assertTrue((dark.getRGB(warning, 50) >>> 24) > 0);
		assertEquals(dark.getRGB(warning, 50), silver.getRGB(warning, 50));
		assertEquals(dark.getRGB(warning, 50), none.getRGB(warning, 50));
		assertEquals(0, none.getRGB(warning + 2, 50));
	}

	private static BufferedImage paint(OrbState state)
	{
		BufferedImage image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = image.createGraphics();
		OrbPainter.paint(graphics, state, 50, 50, 2.0, 0, true);
		graphics.dispose();
		return image;
	}
}
