package com.superorbs.timer;

/**
 * Hitpoint or special-attack regeneration timer. HP base is 100 ticks (halved by Rapid Heal),
 * special attack base is 50 ticks (halved by Lightbearer). Until a reset or regeneration is observed
 * the phase is only an estimate ({@link #exact()} is false).
 */
public final class RegenTimer
{
	private final int baseTicks;
	private int elapsed;
	private boolean exact;
	private boolean lastHalved;

	public RegenTimer(int baseTicks)
	{
		this.baseTicks = baseTicks;
	}

	/** Advances one game tick. While not active (nothing to regenerate) the phase holds. */
	public void tick(boolean halved, boolean active)
	{
		if (!active)
		{
			return;
		}
		elapsed++;
		if (elapsed >= period(halved))
		{
			elapsed = 0;
		}
		lastHalved = halved;
	}

	private int period(boolean halved)
	{
		return Math.max(1, halved ? baseTicks / 2 : baseTicks);
	}

	/** The real regeneration was seen this tick: resync the phase. */
	public void observedRegen()
	{
		restart(0, lastHalved);
	}

	/** Starts a known clock, including the login offset used by RuneLite's Regeneration Meter. */
	public void restart(int elapsed, boolean halved)
	{
		this.elapsed = elapsed;
		lastHalved = halved;
		exact = true;
	}

	/** Fraction 0..1 of the way to the next regeneration. */
	public double progress()
	{
		return Math.max(0.0, Math.min(1.0, (double) elapsed / period(lastHalved)));
	}

	public boolean exact()
	{
		return exact;
	}

	/** Game ticks until the next regeneration (1..period), at the period of the last tick. */
	public int ticksLeft()
	{
		return Math.max(1, period(lastHalved) - elapsed);
	}

	/** Ticks between two regenerations, as of the last tick. */
	public int period()
	{
		return period(lastHalved);
	}

	/**
	 * The clock starts again from 0 without losing exactness: the game restarts it (Rapid Heal switched, special
	 * attack energy full). From core RuneLite's RegenMeterPlugin.
	 */
	public void zero(boolean halved)
	{
		elapsed = 0;
		lastHalved = halved;
	}

	/**
	 * Moves the clock back by {@code ticks}, never below 0: switching Lightbearer keeps the time to the next
	 * regeneration if fewer than 25 ticks remain (core RuneLite's RegenMeterPlugin: max(0, ticksSince - 25)).
	 */
	public void rebase(int ticks, boolean halved)
	{
		elapsed = Math.max(0, elapsed - ticks);
		lastHalved = halved;
	}

	public void reset()
	{
		elapsed = 0;
		exact = false;
		lastHalved = false;
	}
}
