package com.superorbs.overlay;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.data.Vitals;
import com.superorbs.model.HpCondition;
import com.superorbs.model.Orb;
import com.superorbs.render.ClassicOrbArt;
import java.awt.image.BufferedImage;
import java.util.function.Supplier;
import net.runelite.api.SpriteID;
import net.runelite.client.game.SpriteManager;

/** The live icon and stock gauge sprites, with a circular frame made from the game frame's right edge. */
public final class ClassicOrbSprites
{
	private static final int[] DEFAULT_ICONS = {SpriteID.MINIMAP_ORB_HITPOINTS_ICON, SpriteID.MINIMAP_ORB_PRAYER_ICON,
		SpriteID.MINIMAP_ORB_WALK_ICON, SpriteID.MINIMAP_ORB_SPECIAL_ICON};
	private final OrbIcons icons;
	private final SuperOrbsConfig config;
	private final Supplier<SpriteManager> sprites;
	private static final int VARIANTS_PER_ORB = 8;
	private final ClassicOrbArt[][] artByOrb = new ClassicOrbArt[Orb.values().length][VARIANTS_PER_ORB];
	private final int[][] fillByOrb = new int[artByOrb.length][VARIANTS_PER_ORB];
	private final int[][] iconByOrb = new int[artByOrb.length][VARIANTS_PER_ORB];
	private final int[] nextVariant = new int[artByOrb.length];
	private BufferedImage frame;
	private BufferedImage empty;

	public ClassicOrbSprites(OrbIcons icons, Supplier<SpriteManager> sprites, SuperOrbsConfig config)
	{
		this.icons = icons;
		this.sprites = sprites;
		this.config = config;
	}

	public ClassicOrbArt art(Orb orb, Vitals vitals)
	{
		int index = orb.ordinal();
		int fillId = fillId(orb, vitals);
		int iconId = icons.spriteNow(orb);
		if (iconId < 0)
		{
			iconId = DEFAULT_ICONS[index];
		}
		for (int slot = 0; slot < VARIANTS_PER_ORB; slot++)
		{
			ClassicOrbArt cached = artByOrb[index][slot];
			if (cached != null && fillByOrb[index][slot] == fillId && iconByOrb[index][slot] == iconId)
			{
				return cached;
			}
		}
		SpriteManager manager = sprites.get();
		if (manager == null)
		{
			return null;
		}
		if (frame == null)
		{
			BufferedImage nativeFrame = manager.getSprite(SpriteID.MINIMAP_ORB_FRAME, 0);
			if (nativeFrame != null)
			{
				frame = circularFrame(nativeFrame);
			}
		}
		if (empty == null)
		{
			empty = manager.getSprite(SpriteID.MINIMAP_ORB_EMPTY, 0);
		}
		BufferedImage fill = manager.getSprite(fillId, 0);
		BufferedImage icon = manager.getSprite(iconId, 0);
		if (frame == null || empty == null || fill == null || icon == null)
		{
			return null;
		}
		ClassicOrbArt art = new ClassicOrbArt(frame, empty, fill, icon);
		int slot = nextVariant[index];
		fillByOrb[index][slot] = fillId;
		iconByOrb[index][slot] = iconId;
		artByOrb[index][slot] = art;
		nextVariant[index] = (slot + 1) % VARIANTS_PER_ORB;
		return art;
	}

	/** Retain the circular rim without the game's rectangular number panel. */
	static BufferedImage circularFrame(BufferedImage source)
	{
		int size = Math.min(source.getWidth(), source.getHeight());
		BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < size; y++)
		{
			for (int x = 0; x < size; x++)
			{
				double dx = x + 0.5 - size / 2.0;
				double dy = y + 0.5 - size / 2.0;
				double centreHole = size * 12.5 / 34;
				if (dx * dx + dy * dy >= centreHole * centreHole)
				{
					int rimX = source.getWidth() - 1 - Math.min(x, size - 1 - x);
					result.setRGB(x, y, source.getRGB(rimX, y));
				}
			}
		}
		return result;
	}

	private int fillId(Orb orb, Vitals v)
	{
		switch (orb)
		{
			case HP:
				switch (HpCondition.from(v.poisonVarp, v.diseaseVarp))
				{
					case POISON:
						return config.poisonColour() ? SpriteID.MINIMAP_ORB_HITPOINTS_POISON : SpriteID.MINIMAP_ORB_HITPOINTS;
					case VENOM:
						return config.venomColour() ? SpriteID.MINIMAP_ORB_HITPOINTS_VENOM : SpriteID.MINIMAP_ORB_HITPOINTS;
					case DISEASE:
						return config.diseaseColour() ? SpriteID.MINIMAP_ORB_HITPOINTS_DISEASE : SpriteID.MINIMAP_ORB_HITPOINTS;
					default:
						return SpriteID.MINIMAP_ORB_HITPOINTS;
				}
			case PRAYER:
				boolean lit = v.anyPrayerOn || v.prayer > 0 && config.steadyFlickHighlight() && v.steadyQuickPrayer;
				return lit ? SpriteID.MINIMAP_ORB_PRAYER_ACTIVATED : SpriteID.MINIMAP_ORB_PRAYER;
			case RUN:
				return v.running ? SpriteID.MINIMAP_ORB_RUN_ACTIVATED : SpriteID.MINIMAP_ORB_RUN;
			default:
				return SpriteID.MINIMAP_ORB_SPECIAL;
		}
	}
}
