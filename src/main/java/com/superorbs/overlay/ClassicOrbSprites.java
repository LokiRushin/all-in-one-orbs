package com.superorbs.overlay;

import com.superorbs.render.GameSprites;
import com.superorbs.SuperOrbsConfig;
import com.superorbs.data.Vitals;
import com.superorbs.model.HpCondition;
import com.superorbs.model.Orb;
import com.superorbs.render.ClassicOrbArt;
import java.awt.image.BufferedImage;
import net.runelite.api.SpriteID;
import com.superorbs.model.*;
import com.superorbs.render.*;
import static net.runelite.api.SpriteID.*;

/** The live icon and stock gauge sprites, with a circular frame made from the game frame's right edge. */
public final class ClassicOrbSprites
{
	private static final int[] DEFAULT_ICONS = {SpriteID.MINIMAP_ORB_HITPOINTS_ICON, SpriteID.MINIMAP_ORB_PRAYER_ICON,
		SpriteID.MINIMAP_ORB_WALK_ICON, SpriteID.MINIMAP_ORB_SPECIAL_ICON};
	private final OrbIcons icons;
	private final SuperOrbsConfig config;
	private final GameSprites sprites;
	private static final int VARIANTS_PER_ORB = 8;
	private final ClassicOrbArt[][] artByOrb = new ClassicOrbArt[Orb.values().length][VARIANTS_PER_ORB];
	private final int[][] fillByOrb = new int[artByOrb.length][VARIANTS_PER_ORB];
	private final int[][] iconByOrb = new int[artByOrb.length][VARIANTS_PER_ORB];
	private final int[] nextVariant = new int[artByOrb.length];
	private BufferedImage frame;
	private BufferedImage frameSource;

	public ClassicOrbSprites(OrbIcons icons, GameSprites sprites, SuperOrbsConfig config)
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
		if (sprites == null)
		{
			return null;
		}
		// the art as the game shows it now (a resource pack may replace any of it): kept art is reused only while
		// every source image is still the same one
		BufferedImage nativeFrame = sprites.get(SpriteID.MINIMAP_ORB_FRAME);
		if (nativeFrame != null && nativeFrame != frameSource)
		{
			frame = circularFrame(nativeFrame);
			frameSource = nativeFrame;
		}
		BufferedImage empty = sprites.get(SpriteID.MINIMAP_ORB_EMPTY);
		BufferedImage fill = sprites.get(fillId);
		BufferedImage icon = sprites.get(iconId);
		if (nativeFrame == null || frame == null || empty == null || fill == null || icon == null)
		{
			return null;
		}
		for (int slot = 0; slot < VARIANTS_PER_ORB; slot++)
		{
			ClassicOrbArt cached = artByOrb[index][slot];
			if (cached != null && fillByOrb[index][slot] == fillId && iconByOrb[index][slot] == iconId
				&& cached.madeFrom(frame, empty, fill, icon))
			{
				return cached;
			}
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
