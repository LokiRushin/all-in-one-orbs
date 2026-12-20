package com.superorbs.overlay;

import com.superorbs.render.GameSprites;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbPainter;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import com.superorbs.render.*;
import java.util.*;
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
		{InterfaceID.Orbs.ORB_HEALTH_HEART_ICON, InterfaceID.OrbsNomap.ORB_HEALTH_HEART_ICON,
			InterfaceID.OrbsOsm.ORB_HEALTH_HEART_ICON, InterfaceID.OrbsOsmNomap.ORB_HEALTH_HEART_ICON},
		{InterfaceID.Orbs.PRAYER_ICON, InterfaceID.OrbsNomap.PRAYER_ICON, InterfaceID.OrbsOsm.PRAYER_ICON,
			InterfaceID.OrbsOsmNomap.PRAYER_ICON},
		{InterfaceID.Orbs.RUNENERGY_ICON, InterfaceID.OrbsNomap.RUNENERGY_ICON, InterfaceID.OrbsOsm.RUNENERGY_ICON,
			InterfaceID.OrbsOsmNomap.RUNENERGY_ICON},
		{InterfaceID.Orbs.SPECENERGY_ICON, InterfaceID.OrbsNomap.SPECENERGY_ICON, InterfaceID.OrbsOsm.SPECENERGY_ICON,
			InterfaceID.OrbsOsmNomap.SPECENERGY_ICON},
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
		int[] ids = ICONS[o.ordinal()];
		// the layout on screen first (both minimap groups can be loaded), then any the game itself does not hide
		for (int pass = 0; pass < 2; pass++)
		{
			for (int id : ids)
			{
				Widget w = client.getWidget(id);
				if (w == null || w.isSelfHidden() || (pass == 0 && w.isHidden()))
				{
					continue;
				}
				int sprite = w.getSpriteId();
				if (sprite >= 0)
				{
					return sprite;
				}
			}
		}
		return -1;
	}

	/** The orb's current icon at the ring's size (fitted inside the disc), or null for none. */
	public synchronized BufferedImage icon(Orb o, int scalePercent)
	{
		int sprite = spriteNow(o);
		if (sprite < 0)
		{
			return null;
		}
		long key = ((long) sprite << 16) | (scalePercent & 0xFFFF);
		BufferedImage img = sprites == null ? null : sprites.get(sprite);
		if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0)
		{
			return null; // not loaded yet: asked again next frame, nothing cached
		}
		BufferedImage[] done = cache.get(key);
		if (done != null && done[0] == img)
		{
			return done[1];
		}
		BufferedImage sized = fit(img, OrbPainter.scaleOf(scalePercent));
		if (cache.size() >= MAX_CACHED)
		{
			cache.clear();
		}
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
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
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
