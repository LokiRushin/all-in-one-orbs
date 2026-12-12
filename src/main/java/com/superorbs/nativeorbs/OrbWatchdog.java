package com.superorbs.nativeorbs;

import com.superorbs.model.Orb;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Compares the reading behind our number with the game's own orb text, every frame (spec R1 / R2, the live version of
 * "test against the game orb's own text widget"). A difference that holds for {@value #TRIP_MS} ms means our reading is
 * wrong (a game update moved a varp, a read is stuck): that orb is handed back to the game, until the two agree again
 * for {@value #RESUME_MS} ms. The rule counts game time, not frames, so the game writing its own text a client cycle
 * (20 ms) or two after a change never trips it at any frame rate. Text that is not plain digits (another plugin changed
 * it, the orb is hidden) proves nothing. It checks the reading, not the pixels (the pixel checks live in the tests).
 */
public final class OrbWatchdog
{
	/** The game may write its text up to this long after the stat changed (a few client cycles; measure live). */
	static final long TRIP_MS = 300;
	/** Agreement for this long before a handed-back orb is taken again. */
	static final long RESUME_MS = 1500;
	/** ... and at least this many samples in a row: one long frame (a scene load) is two samples, not a fault. */
	static final int TRIP_SAMPLES = 5;

	private final Map<Orb, Long> badSince = new EnumMap<>(Orb.class);
	private final Map<Orb, Integer> badSamples = new EnumMap<>(Orb.class);
	private final Map<Orb, Long> goodSince = new EnumMap<>(Orb.class);
	private final Set<Orb> tripped = EnumSet.noneOf(Orb.class);

	/**
	 * @param ours the number our orb stands for this frame
	 * @param gameText the game's own text for the same orb, or null when it is not plain digits
	 * @param nowMs the time source of the plugin (milliseconds)
	 * @return true while this orb must be left to the game
	 */
	public boolean check(Orb o, int ours, String gameText, long nowMs)
	{
		if (gameText != null)
		{
			if (gameText.equals(Integer.toString(ours)))
			{
				badSince.remove(o);
				badSamples.remove(o);
				if (tripped.contains(o))
				{
					long since = goodSince.computeIfAbsent(o, k -> nowMs);
					if (nowMs - since >= RESUME_MS)
					{
						tripped.remove(o);
						goodSince.remove(o);
					}
				}
			}
			else
			{
				long since = badSince.computeIfAbsent(o, k -> nowMs);
				int n = badSamples.merge(o, 1, Integer::sum);
				if (tripped.contains(o))
				{
					// a short disagreement (the game's text a frame late after a change) does not restart the count;
					// only one that has itself lasted as long as a trip does
					if (nowMs - since >= TRIP_MS)
					{
						goodSince.remove(o);
					}
				}
				else if (nowMs - since >= TRIP_MS && n >= TRIP_SAMPLES)
				{
					tripped.add(o);
					goodSince.remove(o);
				}
			}
		}
		return tripped.contains(o);
	}

	public boolean isTripped(Orb o)
	{
		return tripped.contains(o);
	}

	public void reset()
	{
		badSince.clear();
		badSamples.clear();
		goodSince.clear();
		tripped.clear();
	}
}
