package com.superorbs.nativeorbs;

import com.superorbs.Failsafe;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.util.ImageUtil;

/** Removes the compass surround for as long as the replacement owns the native operation. */
final class CompassFrame
{
	private final Client client;
	private final SpriteManager sprites;
	private final List<Widget> hidden = new ArrayList<>();
	private final Map<Widget, Override> applied = new IdentityHashMap<>();
	private final Map<Widget, Override> cache = new IdentityHashMap<>();

	CompassFrame(Client client, SpriteManager sprites)
	{
		this.client = client;
		this.sprites = sprites;
	}

	boolean suppress(Widget face, Widget minimap, int[] candidates)
	{
		Rectangle cut = WidgetGeometry.bounds(face);
		cut.grow(6, 6);
		Rectangle map = minimap == null ? new Rectangle() : WidgetGeometry.bounds(minimap);
		if (!map.isEmpty())
		{
			map.grow(5, 5);
		}
		Map<Widget, Boolean> checked = new IdentityHashMap<>();
		for (int id : candidates)
		{
			if (!suppress(client.getWidget(id), cut, map, checked))
			{
				return false;
			}
		}
		Widget parent = face.getParent();
		for (int depth = 0; parent != null && depth < 2; depth++, parent = parent.getParent())
		{
			for (Widget[] children : new Widget[][]{parent.getStaticChildren(), parent.getDynamicChildren(), parent.getNestedChildren()})
			{
				if (children == null)
				{
					continue;
				}
				for (Widget child : children)
				{
					if (!suppress(child, cut, map, checked))
					{
						return false;
					}
				}
			}
		}
		cache.keySet().retainAll(applied.keySet());
		return true;
	}

	void remember(LayoutState state)
	{
		hidden.forEach(state::remember);
	}

	private boolean suppress(Widget widget, Rectangle cut, Rectangle map, Map<Widget, Boolean> checked)
	{
		if (widget == null || widget.isHidden() || checked.put(widget, true) != null)
		{
			return true;
		}
		int sprite = widget.getSpriteId();
		boolean standalone = sprite == SpriteID.COMPASS_OUTLINE || sprite == SpriteID.BORDER_MAP_COMPASS;
		boolean combined = sprite == SpriteID.OSRS_STRETCH_MAPSURROUND || sprite == SpriteID.FIXED_MINIMAP_COVER;
		if (!standalone && !combined)
		{
			return true;
		}
		Rectangle bounds = WidgetGeometry.bounds(widget);
		if (!bounds.intersects(cut))
		{
			return true;
		}
		if (standalone)
		{
			hidden.add(widget);
			WidgetWrites.write(widget).setHidden(true);
			return true;
		}
		Map<Integer, SpritePixels> overrides = client.getWidgetSpriteOverrides();
		if (overrides == null || sprites == null)
		{
			return false;
		}
		SpritePixels previous = overrides.get(widget.getId());
		SpritePixels sourceOverride = previous;
		if (sourceOverride == null && client.getSpriteOverrides() != null)
		{
			sourceOverride = client.getSpriteOverrides().get(sprite);
		}
		Rectangle localCut = new Rectangle(cut);
		Rectangle localMap = new Rectangle(map);
		localCut.translate(-bounds.x, -bounds.y);
		localMap.translate(-bounds.x, -bounds.y);
		Override entry = cache.get(widget);
		if (entry == null || entry.sprite != sprite || entry.previous != previous || entry.source != sourceOverride
			|| entry.width != bounds.width || entry.height != bounds.height
			|| !entry.cut.equals(localCut) || !entry.map.equals(localMap))
		{
			BufferedImage source = sourceOverride == null ? sprites.getSprite(sprite, 0) : sourceOverride.toBufferedImage();
			if (source == null)
			{
				return false;
			}
			BufferedImage image = withoutCompass(source, bounds, localCut, localMap);
			SpritePixels cropped = ImageUtil.getImageSpritePixels(image, client);
			if (cropped == null)
			{
				return false;
			}
			entry = new Override(sprite, previous, sourceOverride, cropped, bounds.width, bounds.height, localCut, localMap);
			cache.put(widget, entry);
		}
		applied.put(widget, entry);
		overrides.put(widget.getId(), entry.replacement);
		return true;
	}

	private static BufferedImage withoutCompass(BufferedImage source, Rectangle bounds, Rectangle cut, Rectangle map)
	{
		int width = source.getWidth();
		int height = source.getHeight();
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < height; y++)
		{
			for (int x = 0; x < width; x++)
			{
				double px = (x + 0.5) * bounds.width / width;
				double py = (y + 0.5) * bounds.height / height;
				if (!insideEllipse(cut, px, py) || insideEllipse(map, px, py))
				{
					image.setRGB(x, y, source.getRGB(x, y));
				}
			}
		}
		return image;
	}

	private static boolean insideEllipse(Rectangle box, double x, double y)
	{
		double dx = (x - box.getCenterX()) / (box.width / 2.0);
		double dy = (y - box.getCenterY()) / (box.height / 2.0);
		return dx * dx + dy * dy < 1;
	}

	void restore()
	{
		for (Widget widget : hidden)
		{
			Failsafe.quietly(() -> WidgetWrites.write(widget).setHidden(false));
		}
		hidden.clear();
		if (!applied.isEmpty())
		{
			Map<Integer, SpritePixels> overrides = client.getWidgetSpriteOverrides();
			for (Map.Entry<Widget, Override> entry : overrides == null ? java.util.Collections.<Widget, Override>emptyMap().entrySet()
				: applied.entrySet())
			{
				Override frame = entry.getValue();
				Failsafe.quietly(() ->
				{
					int id = entry.getKey().getId();
					if (frame.previous == null)
					{
						overrides.remove(id, frame.replacement);
					}
					else
					{
						overrides.replace(id, frame.replacement, frame.previous);
					}
				});
			}
			applied.clear();
		}
	}

	private static final class Override
	{
		final int sprite, width, height;
		final SpritePixels previous, source, replacement;
		final Rectangle cut, map;

		Override(int sprite, SpritePixels previous, SpritePixels source, SpritePixels replacement,
			int width, int height, Rectangle cut, Rectangle map)
		{
			this.sprite = sprite;
			this.previous = previous;
			this.source = source;
			this.replacement = replacement;
			this.width = width;
			this.height = height;
			this.cut = cut;
			this.map = map;
		}
	}
}
