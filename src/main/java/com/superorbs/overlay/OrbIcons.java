package com.superorbs.overlay;

import com.superorbs.model.Orb;
import com.superorbs.render.*;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.*;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID.*;

/**
 * The game's own icon of each orb ("Show orb icons"), read from the game's icon widget every frame so every state
 * follows the game (poison or venom heart, quick prayers on, stamina boot, the weapon's special icon). Only the sprite
 * id is read, never the opacity: our own orb work (and other plugins) make those widgets see-through. Images are
 * cached per sprite and size. Client thread.
 */
public final class OrbIcons
{
	/** Icon widget per orb: normal minimap, minimised minimap, and the two other orb layouts (897, 898). */
	static final int[][] ICONS = {
		{Orbs.ORB_HEALTH_HEART_ICON, OrbsNomap.ORB_HEALTH_HEART_ICON,
		 OrbsOsm.ORB_HEALTH_HEART_ICON, OrbsOsmNomap.ORB_HEALTH_HEART_ICON},
		{Orbs.PRAYER_ICON, OrbsNomap.PRAYER_ICON, OrbsOsm.PRAYER_ICON,
		 OrbsOsmNomap.PRAYER_ICON},
		{Orbs.RUNENERGY_ICON, OrbsNomap.RUNENERGY_ICON, OrbsOsm.RUNENERGY_ICON,
		 OrbsOsmNomap.RUNENERGY_ICON},
		{Orbs.SPECENERGY_ICON, OrbsNomap.SPECENERGY_ICON, OrbsOsm.SPECENERGY_ICON,
		 OrbsOsmNomap.SPECENERGY_ICON},
	};
	private static final int MAX_CACHED = 64;

	private final Client client;
	private final GameSprites sprites;
	/** Sized icons with the art they were sized from: a resource pack swapping the art sizes it again. */
	private final Map<Long, BufferedImage[]> cache = new HashMap<>();

	public OrbIcons(Client client, GameSprites sprites)
	{
		this.client = client;
		this.sprites = sprites;
	}

	/** The game's sprite id for this orb's icon now, or -1 (no icon widget, or the game hides it). */
	public int spriteNow(Orb o)
	{
		var ids = ICONS[o.ordinal()];
		// the layout on screen first (both minimap groups can be loaded), then any the game itself does not hide
		for (int pass = 0; pass < 2; pass++)
		{
			for (int id : ids)
			{
				var w = client.getWidget(id);
				if (w == null || w.isSelfHidden() || (pass == 0 && w.isHidden()))
					continue;
				int sprite = w.getSpriteId();
				if (sprite >= 0)
					return sprite;
			}
		}
		return -1;
	}

	/** The orb's current icon at the ring's size (fitted inside the disc), or null for none. */
	public synchronized BufferedImage icon(Orb o, int scalePercent)
	{
		int sprite = spriteNow(o);
		if (sprite < 0)
			return null;
		long key = ((long) sprite << 16) | (scalePercent & 0xFFFF);
		var img = sprites == null ? null : sprites.get(sprite);
		if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0)
		{
			return null; // not loaded yet: asked again next frame, nothing cached
		}
		var done = cache.get(key);
		if (done != null && done[0] == img)
			return done[1];
		var sized = fit(img, OrbPainter.scaleOf(scalePercent));
		if (cache.size() >= MAX_CACHED)
			cache.clear();
		cache.put(key, new BufferedImage[] {img, sized});
		return sized;
	}

	/** Scaled with the ring (whole pixels, no blur), never wider than the disc. */
	static BufferedImage fit(BufferedImage img, double scale)
	{
		int room = 2 * OrbPainter.discRadius(scale) - 2;
		double f = Math.min(scale, room / (double) Math.max(img.getWidth(), img.getHeight()));
		int w = Math.max(1, (int) Math.round(img.getWidth() * f));
		int h = Math.max(1, (int) Math.round(img.getHeight() * f));
		var out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		var g = out.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			g.drawImage(img, 0, 0, w, h, null);
		}
		finally
		{
			g.dispose();
		}
		return out;
	}
}
