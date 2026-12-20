/*
 * Bar size, colours and the over-head anchor follow core RuneLite's PrayerBarOverlay (Copyright (c) 2018, Tomas Slusny,
 * Copyright (c) 2018, Chdata); the tick line and click marks follow One Tick Flick's PrayerBarOverlay (Copyright (c)
 * 2025, Million Pies). Both BSD 2-Clause License. All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without modification, are permitted provided that the
 * following conditions are met:
 * 1. Redistributions of source code must retain the above copyright notice, this list of conditions and the following
 *    disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the
 *    following disclaimer in the documentation and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES,
 * INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 * WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.superorbs.overlay;

import com.superorbs.Failsafe;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.LongToDoubleFunction;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import java.awt.*;
import java.util.function.*;
import net.runelite.api.*;
import net.runelite.client.ui.overlay.*;
import static java.lang.Math.*;

/**
 * "Prayer bar above player" (spec section 6; off by default, registered only while ticked): core Prayer's 30 x 5 bar
 * over the player's head, filled by the game's own prayer points read in this frame, with the tick line (while the
 * flick line or the trainer shows) and this tick's clicks (trainer on). Drawn in the scene, under the interface, so it
 * never covers the orbs; takes no clicks; an error leaves it out for that frame and touches nothing else.
 */
public final class PrayerBarOverlay extends Overlay
{
	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(PrayerBarOverlay.class);
	static final Color BAR_FILL = new Color(0, 149, 151);
	static final Color BAR_BACK = Color.BLACK;
	static final Color LINE = Color.WHITE;
	static final Color CLICK = new Color(0xFFC21A);
	public static final int WIDTH = 30;
	public static final int HEIGHT = 5;
	private static final double[] NONE = new double[0];

	private final Client client;
	private final Function<Player, Point> anchor;
	private final java.util.function.LongSupplier clock;
	private final LongToDoubleFunction sweep;
	private final LongFunction<double[]> clicks;

	/**
	 * @param anchor where the bar's top centre goes for the player (null = off screen)
	 * @param sweep  the tick line's position 0..1 at a time, NaN = no line
	 * @param clicks this tick's clicks as tick fractions (empty = none)
	 */
	public PrayerBarOverlay(Client client, Function<Player, Point> anchor, java.util.function.LongSupplier clock,
		LongToDoubleFunction sweep, LongFunction<double[]> clicks)
	{
		this.client = client;
		this.anchor = anchor;
		this.clock = clock;
		this.sweep = sweep;
		this.clicks = clicks;
		setPosition(OverlayPosition.DYNAMIC);
		setPriority(PRIORITY_HIGH);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		try
		{
			Failsafe.force("prayerBar");
			Player me = client.getLocalPlayer();
			if (me == null)
			{
				return null;
			}
			Point at = anchor.apply(me);
			if (at == null)
			{
				return null;
			}
			int real = client.getRealSkillLevel(Skill.PRAYER);
			int points = client.getBoostedSkillLevel(Skill.PRAYER);
			double ratio = real <= 0 ? 0 : Math.max(0, points) / (double) real;
			int x = at.getX() - WIDTH / 2;
			int y = at.getY();
			// restricted to the width while boosted above the real level (core does the same)
			int fill = (int) Math.ceil(Math.min(WIDTH * ratio, WIDTH));
			g.setColor(BAR_BACK);
			g.fillRect(x, y, WIDTH, HEIGHT);
			g.setColor(BAR_FILL);
			g.fillRect(x, y, fill, HEIGHT);
			long now = clock.getAsLong();
			double[] marks = clicks.apply(now);
			g.setColor(CLICK);
			for (double c : marks == null ? NONE : marks)
			{
				g.fillRect(x + Math.min(WIDTH - 1, (int) (WIDTH * Math.max(0, c))), y, 1, HEIGHT);
			}
			double t = sweep.applyAsDouble(now);
			if (!Double.isNaN(t))
			{
				g.setColor(LINE);
				g.fillRect(x + Math.min(WIDTH - 1, (int) (WIDTH * Math.max(0, t))), y, 1, HEIGHT);
			}
			return null;
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.report(LOG, "the prayer bar", e);
			return null;
		}
	}

	/** Over the player's head, as core Prayer places its bar; null when the spot is off screen. */
	public static Point overHead(Client client, Player me)
	{
		LocalPoint coord = me.getLocalLocation();
		if (coord == null || me.getWorldView() == null)
		{
			return null;
		}
		int height = me.getLogicalHeight() + me.getAnimationHeightOffset() + 10;
		int floor = Perspective.getFootprintTileHeight(client, coord, me.getWorldView().getPlane(), me.getFootprintSize());
		return Perspective.localToCanvas(client, me.getWorldView().getId(), coord.getX(), coord.getY(), floor - height);
	}
}
