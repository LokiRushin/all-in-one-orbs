package com.superorbs.model;

import java.awt.Color;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PaletteTest
{
	private static void assertChannelsWithin1(Color expected, Color actual)
	{
		assertTrue("red " + actual, Math.abs(expected.getRed() - actual.getRed()) <= 1);
		assertTrue("green " + actual, Math.abs(expected.getGreen() - actual.getGreen()) <= 1);
		assertTrue("blue " + actual, Math.abs(expected.getBlue() - actual.getBlue()) <= 1);
	}

	@Test
	public void hpRampStops()
	{
		assertEquals(Palette.HP_HIGH, Palette.hp(0.80));
		assertEquals(Palette.HP_HIGH, Palette.hp(1.0));
		assertEquals(Palette.HP_MID, Palette.hp(0.50));
		assertEquals(Palette.HP_LOW, Palette.hp(0.25));
		assertEquals(Palette.HP_LOW, Palette.hp(0.10));
	}

	@Test
	public void hpRampMidpointBetweenMidAndHigh()
	{
		Color expected = new Color(
			(Palette.HP_MID.getRed() + Palette.HP_HIGH.getRed()) / 2,
			(Palette.HP_MID.getGreen() + Palette.HP_HIGH.getGreen()) / 2,
			(Palette.HP_MID.getBlue() + Palette.HP_HIGH.getBlue()) / 2);
		assertChannelsWithin1(expected, Palette.hp(0.65));
	}

	@Test
	public void hpRampMidpointBetweenLowAndMid()
	{
		Color expected = new Color(
			(Palette.HP_LOW.getRed() + Palette.HP_MID.getRed()) / 2,
			(Palette.HP_LOW.getGreen() + Palette.HP_MID.getGreen()) / 2,
			(Palette.HP_LOW.getBlue() + Palette.HP_MID.getBlue()) / 2);
		assertChannelsWithin1(expected, Palette.hp(0.375));
	}

	@Test
	public void hpIsPureRedWithoutRamp()
	{
		assertEquals(new Color(0xFF0000), Palette.HP);
		assertEquals(Palette.HP, Palette.hp(0.62, false));
		assertEquals(Palette.HP, Palette.hp(0.1, false));
	}

	@Test
	public void hpRampWhenOn()
	{
		assertEquals(Palette.HP_HIGH, Palette.hp(0.9, true));
		assertEquals(Palette.HP_MID, Palette.hp(0.5, true));
	}

	@Test
	public void dimMultipliesAlphaByPoint55()
	{
		Color dimmed = Palette.dim(new Color(0x12, 0xD8, 0xFF, 200));
		assertEquals(0x12, dimmed.getRed());
		assertEquals(0xD8, dimmed.getGreen());
		assertEquals(0xFF, dimmed.getBlue());
		assertEquals(Math.round(200 * 0.55), dimmed.getAlpha());
	}

	@Test
	public void fixedColoursMatchSpec()
	{
		assertEquals(new Color(0x22E35A), Palette.HP_HIGH);
		assertEquals(new Color(0xFFC21A), Palette.HP_MID);
		assertEquals(new Color(0xFF3030), Palette.HP_LOW);
		assertEquals(new Color(0x12D8FF), Palette.PRAYER);
		assertEquals(new Color(0xF4F4F4), Palette.RUN);
		assertEquals(new Color(0xA45CFF), Palette.SPEC);
		assertEquals(new Color(0x5EE016), Palette.POISON);
		assertEquals(new Color(0x00B386), Palette.VENOM);
		assertEquals(new Color(0xE89A1C), Palette.DISEASE);
		assertEquals(new Color(0x45514C), Palette.TRACK);
		assertEquals(new Color(0x10, 0x16, 0x14, Math.round(255 * 0.90f)), Palette.DISC);
	}

	@Test
	public void runStaminaIsGameGold()
	{
		assertEquals(new Color(0xFF8A1F), Palette.RUN_STAMINA);
		assertEquals(new Color(0xFFCC00), Palette.RUN_ON);
		assertEquals(0xFF8A1F, Palette.RUN_STAMINA.getRGB() & 0xFFFFFF);
		assertEquals(255, Palette.RUN_STAMINA.getAlpha());
	}

	@Test
	public void runColourFollowsStamina()
	{
		assertEquals(Palette.RUN, Palette.run(false, false));
		assertEquals(Palette.RUN_ON, Palette.run(true, false));
		assertEquals(Palette.RUN_STAMINA, Palette.run(true, true));
		assertEquals(Palette.RUN_STAMINA, Palette.run(false, true));
	}
}
