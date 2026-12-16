/*
 * Click timing, roll-over and combo rules adapted from One Tick Flick (OneTickFlickPlugin.java:128-195, 250-257),
 * BSD 2-Clause License, Copyright (c) 2025, Million Pies. All rights reserved.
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
package com.superorbs.prayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntSupplier;

/**
 * "Flick trainer" (spec section 6, from One Tick Flick; off by default): remembers when in the 600 ms game tick each
 * prayer click landed and counts a combo of ticks with exactly two clicks, both inside the target zone (one flick =
 * off and on again in the same tick). Clicks are read from the game's click event only; nothing here touches a menu
 * or a click. Pure: the plugin feeds it on the client thread, the painter reads the marks in the same thread.
 */
public final class FlickTrainer
{
	private static final int TICK_MS = (int) FlickClock.TICK_MS;

	/** The world's measured tick length (ticks are 606 to 618 ms on busy worlds, not exactly 600). */
	private double tickMs()
	{
		return clock.tickMs();
	}
	private static final double[] NONE = new double[0];

	private final FlickClock clock;
	private final IntSupplier zoneStartMs;
	private final IntSupplier zoneEndMs;
	private final IntSupplier latencyMs;

	/** One prayer click: ms into its tick, which prayer button, whether it was on, and the prayers on at the time. */
	private static final class Click
	{
		final int offset;
		final int target;
		final boolean targetWasOn;
		final long activeBefore;

		Click(int offset, int target, boolean targetWasOn, long activeBefore)
		{
			this.offset = offset;
			this.target = target;
			this.targetWasOn = targetWasOn;
			this.activeBefore = activeBefore;
		}
	}

	/** This tick's clicks, and the clicks a latency pushed into the next tick. */
	private final List<Click> current = new ArrayList<>();
	private final List<Click> next = new ArrayList<>();
	private volatile int combo;
	/** this tick's clicks as tick fractions; replaced, never changed, so the painter can keep the reference */
	private volatile double[] marks = NONE;

	public FlickTrainer(FlickClock clock, IntSupplier zoneStartMs, IntSupplier zoneEndMs, IntSupplier latencyMs)
	{
		this.clock = clock;
		this.zoneStartMs = zoneStartMs;
		this.zoneEndMs = zoneEndMs;
		this.latencyMs = latencyMs;
	}

	/** A prayer click with nothing known about its target (tests of the timing alone). */
	public synchronized void onClick(long nowMs)
	{
		onClick(nowMs, 0, true, 1L);
	}

	/**
	 * A prayer click (the quick-prayer orb or a prayer in the book) at this time; ignored before the first tick.
	 * {@code target} names the button, {@code targetWasOn} whether its prayer was on (the game's own label said
	 * Deactivate), {@code activeBefore} the prayers on at the time, as bits.
	 */
	public synchronized void onClick(long nowMs, int target, boolean targetWasOn, long activeBefore)
	{
		long since = clock.sinceTick(nowMs);
		if (since < 0)
		{
			return;
		}
		long offset = since + Math.max(0, latencyMs.getAsInt());
		double tick = tickMs();
		if (offset >= tick)
		{
			// the click reaches the game in the next tick: it counts there (One Tick Flick does the same)
			if (offset < 2 * tick)
			{
				next.add(new Click((int) Math.round(offset - tick), target, targetWasOn, activeBefore));
			}
			return;
		}
		current.add(new Click((int) offset, target, targetWasOn, activeBefore));
		publish();
	}

	/** A game tick: the tick that ended scores the combo, then the rolled-over clicks start the new one. */
	public synchronized void onTick()
	{
		onTick(1L);
	}

	/**
	 * A game tick. {@code activeNow}: the prayers on in the game state this tick brought, as bits. A 1-tick flick is
	 * "off, then on again before the tick is over" (OSRS Wiki, Prayer): two toggles of the same prayer, which was on
	 * when the first click landed and is on again now (the prayers are the same as then). Two clicks on different
	 * prayers, on a prayer that was off, or a tick that ends with the prayers changed protected nothing (review 2).
	 */
	public synchronized void onTick(long activeNow)
	{
		if (current.size() == 2 && isFlick(current.get(0), current.get(1), activeNow))
		{
			combo++;
		}
		else
		{
			combo = 0;
		}
		current.clear();
		current.addAll(next);
		next.clear();
		publish();
	}

	/** Forget everything (the trainer was switched off, or the player left the game). */
	public synchronized void reset()
	{
		current.clear();
		next.clear();
		combo = 0;
		marks = NONE;
	}

	public int combo()
	{
		return combo;
	}

	/** This tick's clicks, as fractions 0..1 of the tick. */
	public synchronized List<Double> clickPhases()
	{
		List<Double> out = new ArrayList<>(current.size());
		for (Click c : current)
		{
			out.add(c.offset / tickMs());
		}
		return Collections.unmodifiableList(out);
	}

	/** The same as {@link #clickPhases()} without allocating: the array changes only when a click or a tick does. */
	public double[] clickMarks()
	{
		return marks;
	}

	/** Start of the target zone as a tick fraction; NaN when the zone is empty (start after end). */
	public double zoneStart()
	{
		int s = zoneStartMs.getAsInt();
		int e = zoneEndMs.getAsInt();
		return s > e ? Double.NaN : clampFrac(s);
	}

	/** End of the target zone as a tick fraction; NaN when the zone is empty. */
	public double zoneEnd()
	{
		int s = zoneStartMs.getAsInt();
		int e = zoneEndMs.getAsInt();
		return s > e ? Double.NaN : clampFrac(e);
	}

	private boolean isFlick(Click a, Click b, long activeNow)
	{
		return inZone(a.offset) && inZone(b.offset) && a.target == b.target && a.targetWasOn
			&& activeNow != 0 && activeNow == a.activeBefore;
	}

	/** True when a click this many ms into the tick is inside the target zone (start and end included). */
	public boolean inZone(int ms)
	{
		int s = zoneStartMs.getAsInt();
		int e = zoneEndMs.getAsInt();
		return s <= e && ms >= s && ms <= e;
	}

	private double clampFrac(int ms)
	{
		double tick = tickMs();
		return Math.max(0, Math.min(tick, ms)) / tick;
	}

	private void publish()
	{
		if (current.isEmpty())
		{
			marks = NONE;
			return;
		}
		double[] m = new double[current.size()];
		for (int i = 0; i < m.length; i++)
		{
			m[i] = current.get(i).offset / tickMs();
		}
		marks = m;
	}
}
