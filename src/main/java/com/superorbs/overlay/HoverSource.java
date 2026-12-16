package com.superorbs.overlay;

import com.superorbs.model.Orb;

/** What the mouse is doing over an orb's ring: 0 nothing, 1 on the ring, 2 on the game's live click spot,
 * 3 on a ring another interface covers (its click does nothing). */
public interface HoverSource
{
	int level(Orb o);

	default boolean marksLiveSpot(Orb o)
	{
		return true;
	}

	/** Visible game tooltips in canvas coordinates. */
	default java.util.List<java.awt.Rectangle> keepOut()
	{
		return java.util.Collections.emptyList();
	}
}
