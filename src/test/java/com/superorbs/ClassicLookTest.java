package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import net.runelite.api.SpriteID;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.Test;

public class ClassicLookTest
{
	@Test
	public void classicReusesBothPrayerArtVariants()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "look", OrbLook.CLASSIC));
		try
		{
			game.pray();
			game.frame();
			com.superorbs.render.ClassicOrbArt inactive = game.lastState(Orb.PRAYER).classicArt;
			game.pray(net.runelite.api.Prayer.PIETY);
			game.frame();
			com.superorbs.render.ClassicOrbArt active = game.lastState(Orb.PRAYER).classicArt;
			org.junit.Assert.assertNotSame(inactive, active);
			game.pray();
			game.frame();
			org.junit.Assert.assertSame(inactive, game.lastState(Orb.PRAYER).classicArt);
			game.pray(net.runelite.api.Prayer.PIETY);
			game.frame();
			org.junit.Assert.assertSame(active, game.lastState(Orb.PRAYER).classicArt);
		}
		finally
		{
			game.shutDown();
		}
	}

	@Test
	public void classicUsesGameSpritesAndTheSameExactColouredNumbersAndClickBoxes()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL, "look", OrbLook.RINGS,
			"numberLevelColours", true, "numberColourLow", Color.RED, "numberColourFade", false, "lowHpFlash", false));
		BufferedImage icon = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
		icon.setRGB(0, 0, 0xffab1234);
		when(game.spriteManager.getSprite(SpriteID.MINIMAP_ORB_HITPOINTS_ICON, 0)).thenReturn(icon);
		game.writesStick = true;
		game.written.put("look", OrbLook.CLASSIC);
		game.hpButtonShown(true);
		game.hp(20, 99);
		GameToScreen.Frame f = game.frame();
		assertNotNull(game.lastState(Orb.HP).classicArt);
		assertEquals("20", game.lastState(Orb.HP).text);
		assertEquals(Color.RED, game.lastState(Orb.HP).textColour);
		assertEquals(f.canvas.get(Orb.HP).getCenterX(), game.buttonBox(Orb.HP).getCenterX(), 1);
		Rectangle hp = f.rects.get(Orb.HP);
		int x = (int) hp.getCenterX();
		int y = (int) hp.getCenterY();
		assertEquals(SpriteID.MINIMAP_ORB_FRAME, f.img.getRGB(x, hp.y + 1) & 0xffffff);
		assertEquals(SpriteID.MINIMAP_ORB_EMPTY, f.img.getRGB(x, y - 9) & 0xffffff);
		assertEquals(SpriteID.MINIMAP_ORB_HITPOINTS, f.img.getRGB(x, y + 9) & 0xffffff);
	}

	@Test
	public void classicKeepsAReadableReplacementWhileItsSpritesAreLoading()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		game.writesStick = true;
		game.written.put("look", OrbLook.CLASSIC);
		when(game.spriteManager.getSprite(SpriteID.MINIMAP_ORB_FRAME, 0)).thenReturn(null);
		GameToScreen.Frame frame = game.hp(43, 99).frame();
		assertTrue(frame.drawn(Orb.HP));
		assertEquals("43", game.lastState(Orb.HP).text);
		assertNull(game.lastState(Orb.HP).classicArt);
		assertEquals(OrbLook.RINGS, new SuperOrbsConfig() { }.look());
	}

	@Test
	public void classicConditionColoursApplyAndUndoLive()
	{
		GameToScreen game = new GameToScreen(Cfg.preset(Preset.MINIMAL));
		game.writesStick = true;
		try
		{
			when(game.spriteManager.getSprite(SpriteID.MINIMAP_ORB_HITPOINTS_ICON, 0))
				.thenReturn(new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB));
			game.written.put("look", OrbLook.CLASSIC);
			game.configChanged("look", "CLASSIC");
			String[] keys = {"poisonColour", "venomColour", "diseaseColour"};
			int[] sprites = {SpriteID.MINIMAP_ORB_HITPOINTS_POISON, SpriteID.MINIMAP_ORB_HITPOINTS_VENOM,
				SpriteID.MINIMAP_ORB_HITPOINTS_DISEASE};
			int[] poisonValues = {6, 1_000_000, 0};
			for (int i = 0; i < keys.length; i++)
			{
				game.hp(90, 99).varp(VarPlayerID.POISON, poisonValues[i]).varp(VarPlayerID.DISEASE, i == 2 ? 5 : 0);
				assertEquals(keys[i], sprites[i], fillSprite(game.frame()));
				game.written.put(keys[i], false);
				game.configChanged(keys[i], "false");
				assertEquals(keys[i], SpriteID.MINIMAP_ORB_HITPOINTS, fillSprite(game.frame()));
				game.written.put(keys[i], true);
				game.configChanged(keys[i], "true");
				assertEquals(keys[i], sprites[i], fillSprite(game.frame()));
			}
		}
		finally
		{
			game.shutDown();
		}
	}

	private static int fillSprite(GameToScreen.Frame frame)
	{
		Rectangle hp = frame.rects.get(Orb.HP);
		return frame.img.getRGB((int) hp.getCenterX(), (int) hp.getCenterY() + 9) & 0xffffff;
	}
}
