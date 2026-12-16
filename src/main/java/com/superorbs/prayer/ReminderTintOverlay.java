package com.superorbs.prayer;

import com.superorbs.Failsafe;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.function.BooleanSupplier;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * "Quick-prayers-off screen tint" (spec section 6, Prayer Reminder's full-screen colour; off by default, a loud
 * option). A steady amber wash over the game view while the quick-prayers reminder shows. It sits under every
 * interface ({@link OverlayLayer#UNDER_WIDGETS}), so it never covers the orbs, the game's own orbs or any number, and
 * it takes no clicks. Steady (no pulsing): a changing full-screen picture costs RuneMod's Crisp time. Idea from Prayer
 * Reminder by 1Defence (BSD 2-Clause, copyright (c) 2026 1Defence), which cuts the quick-prayer button out of its tint;
 * drawing under the interface makes that unnecessary. No code is copied.
 */
public final class ReminderTintOverlay extends Overlay implements ScreenCue
{
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(ReminderTintOverlay.class);
	/** The reminder's amber (the rim's colour) at about 15 %. */
	static final Color TINT = new Color(0xFF, 0xC2, 0x1A, 38);

	private final Client client;
	private final BooleanSupplier due;

	public ReminderTintOverlay(Client client, BooleanSupplier due)
	{
		this.client = client;
		this.due = due;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.UNDER_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		try
		{
			if (!due.getAsBoolean())
			{
				return null;
			}
			Color old = g.getColor();
			g.setColor(TINT);
			g.fillRect(0, 0, client.getCanvasWidth(), client.getCanvasHeight());
			g.setColor(old);
		}
		catch (RuntimeException | LinkageError e)
		{
			// a cue only: the orbs are drawn by their own overlays and never depend on this
			Failsafe.report(LOG, "the reminder tint", e);
		}
		return null;
	}
}
