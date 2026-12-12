package com.superorbs.render;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import net.runelite.client.game.SpriteManager;
import org.junit.Test;

/** Owner live play: every game sprite we draw prefers a resource pack's override over the cache sprite. */
public class GameSpritesTest
{
	@Test
	public void anOverrideWinsIsConvertedOnceAndTheCacheSpriteComesBack()
	{
		Client client = mock(Client.class);
		Map<Integer, SpritePixels> overrides = new HashMap<>();
		when(client.getSpriteOverrides()).thenReturn(overrides);
		SpriteManager manager = mock(SpriteManager.class);
		BufferedImage cache = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
		when(manager.getSprite(7, 0)).thenReturn(cache);
		GameSprites sprites = new GameSprites(client, () -> manager);

		assertSame(cache, sprites.get(7));

		BufferedImage packArt = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		SpritePixels pack = mock(SpritePixels.class);
		when(pack.toBufferedImage()).thenReturn(packArt);
		overrides.put(7, pack);
		assertSame(packArt, sprites.get(7));
		assertSame(packArt, sprites.get(7));
		verify(pack, times(1)).toBufferedImage();

		BufferedImage newArt = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		SpritePixels newPack = mock(SpritePixels.class);
		when(newPack.toBufferedImage()).thenReturn(newArt);
		overrides.put(7, newPack);
		assertSame("a new pack is converted again", newArt, sprites.get(7));

		overrides.clear();
		assertSame(cache, sprites.get(7));
	}

	@Test
	public void notLoadedYetIsNotCached()
	{
		Client client = mock(Client.class);
		SpriteManager manager = mock(SpriteManager.class);
		GameSprites sprites = new GameSprites(client, () -> manager);
		assertNull(sprites.get(9));
		BufferedImage later = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
		when(manager.getSprite(anyInt(), anyInt())).thenReturn(later);
		assertSame(later, sprites.get(9));
		assertNull(sprites.get(-1));
		assertNull(new GameSprites(client, () -> null).get(9));
	}
}
