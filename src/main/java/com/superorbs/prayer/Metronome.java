/*
 * Timings (tick +85 ms, tock +515 ms after each game tick) and sounds from One Tick Flick Metronome
 * (OneTickFlickPlugin.java:59-60, 80, 91), BSD 2-Clause License, Copyright (c) 2018, SomeoneWithAnInternetConnection,
 * Copyright (c) 2018, oplosthee <https://github.com/oplosthee> (source file header), Copyright (c) 2021, Minh Pham
 * (repository licence). All rights reserved.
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

/**
 * "Metronome tick / tock" (spec section 6; both off by default): a tick sound 85 ms after every game tick and a tock
 * 515 ms after it. Unlike the source there are no timer threads and the game's own sound setting is never changed
 * (spec R7): the plugin arms this on GameTick and polls it every client tick (20 ms) on the client thread. A sound
 * that is more than {@link #LATE_MS} overdue (a stall, a loading screen) is dropped, so there is never a catch-up
 * burst; a new game tick drops whatever the previous one left.
 */
public final class Metronome
{
	public static final int TICK = 1;
	public static final int TOCK = 2;
	/** The sounds One Tick Flick Metronome plays (SoundEffectID.GE_INCREMENT_PLOP / GE_DECREMENT_PLOP). */
	public static final int TICK_SOUND = 3929;
	public static final int TOCK_SOUND = 3930;
	static final long TICK_DELAY_MS = 85;
	static final long TOCK_DELAY_MS = 515;
	static final long LATE_MS = 100;

	private long tickAt;
	private long tockAt;
	private boolean tickArmed;
	private boolean tockArmed;

	/** A game tick happened at this time. */
	public synchronized void onTick(long nowMs)
	{
		tickAt = nowMs + TICK_DELAY_MS;
		tockAt = nowMs + TOCK_DELAY_MS;
		tickArmed = true;
		tockArmed = true;
	}

	/** The sounds due now ({@link #TICK} | {@link #TOCK}), each at most once per game tick. */
	public synchronized int poll(long nowMs)
	{
		int due = 0;
		if (tickArmed && nowMs >= tickAt)
		{
			tickArmed = false;
			if (nowMs - tickAt <= LATE_MS)
			{
				due |= TICK;
			}
		}
		if (tockArmed && nowMs >= tockAt)
		{
			tockArmed = false;
			if (nowMs - tockAt <= LATE_MS)
			{
				due |= TOCK;
			}
		}
		return due;
	}

	/** Forget the armed sounds (switched off, logged out). */
	public synchronized void reset()
	{
		tickArmed = false;
		tockArmed = false;
	}

	/** A volume setting in percent as the game's sound volume, 0 (muted) .. 127. */
	public static int volume(int percent)
	{
		int p = Math.max(0, Math.min(100, percent));
		return (int) Math.round(p * 127 / 100.0);
	}
}
