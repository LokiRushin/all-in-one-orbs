package com.superorbs.prayer;

/**
 * The game-tick clock behind the prayer orb's flick line: fed with the time of every GameTick, it answers where the
 * 600 ms tick is (0..1) and whether the tick has just happened. Pure; the caller supplies the time, so tests inject it.
 * Not thread-safe by itself: the plugin writes it on the client thread and reads it from the same thread's frames.
 */
public final class FlickClock
{
	static final long TICK_MS = 600;
	static final long LIT_MS = 120;

	private volatile long lastTickMs;
	private volatile boolean ticked;
	private static final long MIN_SAMPLE_MS = 540;
	private static final long MAX_SAMPLE_MS = 700;
	private final long[] samples = new long[16];
	private int next;
	private int count;
	private volatile double tickMs = TICK_MS;

	/** A game tick happened at this time. */
	public void onTick(long nowMs)
	{
		if (ticked)
		{
			long interval = nowMs - lastTickMs;
			// a real tick: the server's ticks run 0.606 to 0.618 s on busy worlds (OSRS Wiki, Game tick); lag
			// stalls and missed ticks are left out of the average
			if (interval >= MIN_SAMPLE_MS && interval <= MAX_SAMPLE_MS)
			{
				samples[next] = interval;
				next = (next + 1) % samples.length;
				count = Math.min(samples.length, count + 1);
				long sum = 0;
				for (int i = 0; i < count; i++)
				{
					sum += samples[i];
				}
				tickMs = sum / (double) count;
			}
		}
		lastTickMs = nowMs;
		ticked = true;
	}

	/** Forget the ticks (a hop, a logout, a lost connection: the next world keeps its own time). Not for a scene load. */
	public void reset()
	{
		ticked = false;
		lastTickMs = 0;
		next = 0;
		count = 0;
		tickMs = TICK_MS;
	}

	/** The world's real tick length in ms: the average of the last ticks, 600 until there are any. */
	public double tickMs()
	{
		return tickMs;
	}

	/** Tick progress, 0 at the tick to 1 after 600 ms (held at 1 if the next tick is late); NaN before any tick. */
	public double phase(long nowMs)
	{
		if (!ticked)
		{
			return Double.NaN;
		}
		double p = (nowMs - lastTickMs) / tickMs;
		return Math.max(0, Math.min(1, p));
	}

	/**
	 * Milliseconds since the last tick, not held at the tick length (the flick trainer rolls a late click into the next
	 * tick); -1 before any tick.
	 */
	public long sinceTick(long nowMs)
	{
		return ticked ? nowMs - lastTickMs : -1;
	}

	/** True in the first 120 ms after a tick. */
	public boolean lit(long nowMs)
	{
		long t = nowMs - lastTickMs;
		return ticked && t >= 0 && t < LIT_MS;
	}
}
