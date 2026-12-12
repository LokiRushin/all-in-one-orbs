package com.superorbs.nativeorbs;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;

/**
 * A detached minimap block that is already moved: its visible parts are fixed canvas rectangles (the live modern
 * layout with the minimap dragged down beside the orbs). Nothing in the widget tree is touched.
 */
public final class StubMinimapBlock extends DetachedMinimap
{
	private final List<Rectangle> parts;

	public StubMinimapBlock(Client client, List<Rectangle> parts)
	{
		super(client);
		this.parts = parts;
	}

	@Override
	public void apply()
	{
	}

	@Override
	public void restore()
	{
	}

	@Override
	public void reset()
	{
	}

	@Override
	public boolean isApplied()
	{
		return isWanted();
	}

	@Override
	public boolean followsRuneLite()
	{
		return false;
	}

	@Override
	List<Rectangle> visiblePartBounds()
	{
		return new ArrayList<>(parts);
	}

	/** Puts this block in the plugin's widget pass, in place of the real one. */
	public static void install(Object plugin, NativeOrbs n, StubMinimapBlock block) throws ReflectiveOperationException
	{
		java.lang.reflect.Field f = plugin.getClass().getDeclaredField("minimapBlock");
		f.setAccessible(true);
		f.set(plugin, block);
		n.setDetachedMinimap(block);
	}
}
