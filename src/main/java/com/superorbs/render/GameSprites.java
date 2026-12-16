package com.superorbs.render;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import net.runelite.client.game.SpriteManager;

/**
 * Every game sprite the plugin draws comes from here (owner live play: a resource pack's compass did not show). A
 * client sprite override (what resource pack plugins set) wins over the cache sprite; it is converted once per
 * override object, so nothing is converted per frame. Without an override the cache sprite is used.
 *
 * <p>Client thread only (the override map is the client's).
 */
public final class GameSprites
{
	private static final class Converted
	{
		final SpritePixels pixels;
		final BufferedImage image;

		Converted(SpritePixels pixels, BufferedImage image)
		{
			this.pixels = pixels;
			this.image = image;
		}
	}

	private final Client client;
	private final Supplier<SpriteManager> manager;
	private final Map<Integer, Converted> overrides = new HashMap<>();

	public GameSprites(Client client, Supplier<SpriteManager> manager)
	{
		this.client = client;
		this.manager = manager;
	}

	/** A resource pack (or another plugin) has replaced this sprite with its own art. */
	public boolean overridden(int spriteId)
	{
		Map<Integer, SpritePixels> packs = client == null ? null : client.getSpriteOverrides();
		return packs != null && packs.get(spriteId) != null;
	}

	/** The sprite as the game shows it now (frame 0), or null while it is not loaded. */
	public synchronized BufferedImage get(int spriteId)
	{
		if (spriteId < 0)
		{
			return null;
		}
		Map<Integer, SpritePixels> packs = client == null ? null : client.getSpriteOverrides();
		SpritePixels pack = packs == null ? null : packs.get(spriteId);
		if (pack != null)
		{
			Converted done = overrides.get(spriteId);
			if (done == null || done.pixels != pack)
			{
				BufferedImage image = pack.toBufferedImage();
				if (image != null && image.getWidth() > 0 && image.getHeight() > 0)
				{
					done = new Converted(pack, image);
					overrides.put(spriteId, done);
				}
				else
				{
					done = null;
				}
			}
			if (done != null)
			{
				return done.image;
			}
		}
		else
		{
			overrides.remove(spriteId);
		}
		// the SpriteManager keeps loaded sprites itself (the same image each time)
		SpriteManager m = manager == null ? null : manager.get();
		return m == null ? null : m.getSprite(spriteId, 0);
	}
}
