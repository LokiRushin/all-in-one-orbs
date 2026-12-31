package com.superorbs.overlay;

import com.superorbs.model.Orb;

/** What the mouse is doing over an orb's ring: 0 nothing, 1 on the ring, 2 on the game's live click spot,
 * 3 on a ring another interface covers (its click does nothing). */
public interface HoverSource
{
	int level(Orb o);
	/** False while the orb's whole face is the game's button: no smaller live spot to mark. */
	default boolean marksLiveSpot(Orb o)
	{
		return true;
	}

	/** The glow round a hovered orb (the "Hover glow" setting); the covered shade is drawn either way. */
	default boolean glows()
	{
		return true;
	}

	/** Where a number beside its orb may stand: the canvas, then the open interfaces and side panel it must keep off; empty: anywhere. */
	default java.util.List<java.awt.Rectangle> numberRoom()
	{
		return java.util.List.of();
	}

	/** Canvas areas no orb may draw over this frame: the game's open tooltips. */
	default java.awt.Rectangle[] keepOut()
	{
		return new java.awt.Rectangle[0];
	}
}
