package com.superorbs.timer;

/**
 * Poison and venom hit timer: a hit every 30 ticks. The poison varp is positive while poisoned
 * (1..999999 poison, 1000000 and above venom); 0 or negative (immunity) is inactive.
 */
public final class PoisonTimer
{
	private static final int CYCLE = 30;

	private int elapsed;
	private boolean exact;
	private int lastPoison;

	public void tick(int poisonVarp)
	{
		if (poisonVarp <= 0)
		{
			reset();
			return;
		}
		if (lastPoison != poisonVarp)
		{
			lastPoison = poisonVarp;
			elapsed = 0;
			exact = false;
		}
		elapsed++;
		if (elapsed >= CYCLE)
		{
			// due now: without a hit (an open interface holds it back) the phase is not known any more
			elapsed = 0;
			exact = false;
		}
	}

	/** Login, hop or death: forget the phase (an estimate again until the next hit). */
	public void reset()
	{
		lastPoison = 0;
		elapsed = 0;
		exact = false;
	}

	/** A poison hit was seen, its splat {@code ago} ticks back: resync the phase. */
	public void observedPoisonHit(int ago)
	{
		if (active())
		{
			elapsed = ago;
			exact = true;
		}
	}

	public double progress()
	{
		return (double) elapsed / CYCLE;
	}

	public boolean exact()
	{
		return exact;
	}

	/** Game ticks until the next poison or venom hit (1..30). */
	public int ticksLeft()
	{
		return CYCLE - elapsed;
	}

	public boolean active()
	{
		return lastPoison > 0;
	}

	public boolean timedFor(int poisonVarp)
	{
		return exact && lastPoison == poisonVarp;
	}
}
