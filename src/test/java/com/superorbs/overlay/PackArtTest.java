package com.superorbs.overlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.render.GameSprites;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.SpriteManager;
import org.junit.Test;

/** Owner live play: a resource pack's art reaches the orb icons and the quick-prayer icons too, even when set late. */
public class PackArtTest
{
	private static BufferedImage solid(Color c)
	{
		BufferedImage img = new BufferedImage(12, 12, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 12; y++)
		{
			for (int x = 0; x < 12; x++)
			{
				img.setRGB(x, y, c.getRGB());
			}
		}
		return img;
	}

	private static SpritePixels pack(BufferedImage art)
	{
		SpritePixels p = mock(SpritePixels.class);
		when(p.toBufferedImage()).thenReturn(art);
		return p;
	}

	@Test
	public void orbAndQuickPrayerIconsFollowAPackSetAfterTheFirstFrame()
	{
		Client client = mock(Client.class);
		Map<Integer, SpritePixels> overrides = new HashMap<>();
		when(client.getSpriteOverrides()).thenReturn(overrides);
		Widget icon = mock(Widget.class);
		when(icon.getSpriteId()).thenReturn(1061);
		when(client.getWidget(anyInt())).thenReturn(icon);
		SpriteManager manager = mock(SpriteManager.class);
		when(manager.getSprite(anyInt(), anyInt())).thenReturn(solid(Color.RED));
		GameSprites sprites = new GameSprites(client, () -> manager);
		OrbIcons orbIcons = new OrbIcons(client, sprites);
		QuickPrayerIcons prayers = new QuickPrayerIcons(sprites);

		BufferedImage before = orbIcons.icon(Orb.HP, 100);
		assertNotNull(before);
		assertSame("kept while nothing changes", before, orbIcons.icon(Orb.HP, 100));
		assertEquals(Color.RED.getRGB(), centre(before));
		assertEquals(Color.RED.getRGB(), centre(prayers.icon(1061)));

		overrides.put(1061, pack(solid(Color.GREEN)));
		assertEquals("the pack's orb icon", Color.GREEN.getRGB(), centre(orbIcons.icon(Orb.HP, 100)));
		assertEquals("the pack's prayer icon", Color.GREEN.getRGB(), centre(prayers.icon(1061)));
		overrides.clear();
		assertEquals(Color.RED.getRGB(), centre(orbIcons.icon(Orb.HP, 100)));
	}

	private static int centre(BufferedImage img)
	{
		return img.getRGB(img.getWidth() / 2, img.getHeight() / 2);
	}
}
