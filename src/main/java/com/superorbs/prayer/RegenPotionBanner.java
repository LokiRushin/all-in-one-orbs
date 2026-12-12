package com.superorbs.prayer;

import com.superorbs.Failsafe;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.util.function.BooleanSupplier;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * "Regen-potion reminder text" (spec section 6, Prayer Regeneration Helper's reminder box; off by default, a loud
 * option): one line of text at the top of the game view while a prayer regeneration potion is carried and none is
 * active. Movable with Alt like RuneLite's own boxes; under the interface, so it never covers the orbs. Idea and
 * wording from Prayer Regeneration Helper by Supalosa (BSD 2-Clause, copyright (c) 2021 Supalosa). No code is copied.
 */
public final class RegenPotionBanner extends Overlay implements ScreenCue
{
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(RegenPotionBanner.class);
	static final String TEXT = "Sip a prayer regeneration potion";
	private static final Color BACK = new Color(0, 0, 0, 160);
	/** The regen-potion line's lighter cyan. */
	private static final Color TEXT_COLOUR = new Color(0x8C, 0xEB, 0xFF);
	private static final int PAD = 4;

	private final BooleanSupplier due;
	private final Dimension size = new Dimension();

	public RegenPotionBanner(BooleanSupplier due)
	{
		this.due = due;
		setPosition(OverlayPosition.TOP_CENTER);
		setLayer(OverlayLayer.UNDER_WIDGETS);
		setMovable(true);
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
			g.setFont(FontManager.getRunescapeFont());
			FontMetrics fm = g.getFontMetrics();
			int w = fm.stringWidth(TEXT) + 2 * PAD;
			int h = fm.getHeight() + 2 * PAD;
			g.setColor(BACK);
			g.fillRect(0, 0, w, h);
			g.setColor(Color.BLACK);
			g.drawString(TEXT, PAD + 1, PAD + fm.getAscent() + 1);
			g.setColor(TEXT_COLOUR);
			g.drawString(TEXT, PAD, PAD + fm.getAscent());
			size.setSize(w, h);
			return size;
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "the regen-potion text", e);
			return null;
		}
	}
}
