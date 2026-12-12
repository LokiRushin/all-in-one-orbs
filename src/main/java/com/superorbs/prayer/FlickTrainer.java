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

	/** Offsets (ms into the tick) of this tick's clicks, and the clicks a latency pushed into the next tick. */
	private final List<Integer> current = new ArrayList<>();
	private final List<Integer> next = new ArrayList<>();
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

	/** A prayer click (the quick-prayer orb or a prayer in the book) at this time; ignored before the first tick. */
	public synchronized void onClick(long nowMs)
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
				next.add((int) Math.round(offset - tick));
			}
			return;
		}
		current.add((int) offset);
		publish();
	}

	/** A game tick: the tick that ended scores the combo, then the rolled-over clicks start the new one. */
	public synchronized void onTick()
	{
		onTick(true);
	}

	/**
	 * A game tick. {@code prayerOnNow}: a prayer is on in the game state this tick brought. A 1-tick flick is "off,
	 * then on again before the tick is over" (OSRS Wiki, Prayer), so it always ends with the prayer on; two clicks that
	 * leave it off (on, then off) protected nothing and break the combo.
	 */
	public synchronized void onTick(boolean prayerOnNow)
	{
		if (prayerOnNow && current.size() == 2 && inZone(current.get(0)) && inZone(current.get(1)))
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
		for (int ms : current)
		{
			out.add(ms / tickMs());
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
			m[i] = current.get(i) / tickMs();
		}
		marks = m;
	}
}
