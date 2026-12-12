package com.superorbs;

import java.util.Set;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;

/**
 * Helpers for the fail-safe rule (spec R2): errors are caught where they happen, logged once per place, and the game's
 * own orbs are handed back. Also the developer-only error switch (R8): no config key, no UI; a test or a live shim sets
 * the system property {@value #PROPERTY} to a comma list of places (state, paint, refresh, apply, restore, tick, or
 * all) and that place throws on its next call.
 */
public final class Failsafe
{
	public static final String PROPERTY = "superorbs.forceError";
	/** M8: the forced-error switch exists only in the test build (Gradle sets this); players never pay for it. */
	private static final boolean HOOKS = Boolean.getBoolean("superorbs.testHooks");

	/** True when a forced error is armed (test build only). */
	public static boolean forcing()
	{
		return HOOKS && System.getProperty(PROPERTY) != null;
	}
	private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();
	private static final BugReport.History HISTORY = new BugReport.History();

	private Failsafe()
	{
	}

	/** Throws {@link IllegalStateException} when the developer switch names this place. */
	public static void force(String place)
	{
		if (!HOOKS)
		{
			return;
		}
		String v = System.getProperty(PROPERTY);
		if (v != null && !v.isEmpty() && (v.equals("all") || ("," + v + ",").contains("," + place + ",")))
		{
			throw new IllegalStateException("forced error at " + place);
		}
	}

	/** Logs a caught error with its stack the first time for this place, one line afterwards (debug). */
	public static void report(Logger log, String place, Throwable t)
	{
		HISTORY.add(place, "caught an error");
		if (LOGGED.add(place))
		{
			log.warn("All-in-One Orbs caught an error in {}; the game's own orbs are used for what failed", place, t);
		}
		else
		{
			log.debug("All-in-One Orbs error again in {}: {}", place, t.toString());
		}
	}

	/** Like {@link #report}, for a step whose failure only skips itself (the orbs and the game's orbs are untouched). */
	public static void reportAlone(Logger log, String place, Throwable t)
	{
		HISTORY.add(place, "caught an error and skipped this step");
		if (LOGGED.add(place))
		{
			log.warn("All-in-One Orbs caught an error in {}; that part is skipped, the orbs carry on", place, t);
		}
		else
		{
			log.debug("All-in-One Orbs error again in {}: {}", place, t.toString());
		}
	}

	/** Forgets which places were logged (a new start of the plugin logs again). */
	public static void resetLog()
	{
		LOGGED.clear();
		HISTORY.clear();
	}

	static void noteFallback(String place, String reason)
	{
		HISTORY.add(place, reason);
	}

	static List<String> recentWarnings()
	{
		return HISTORY.snapshot();
	}

	/** Runs a best-effort step: whatever it throws is swallowed (restore code must never throw out). */
	/** Like {@link #quietly}, telling whether it went through (a step that failed can be tried again later). */
	public static boolean attempt(Runnable r)
	{
		try
		{
			r.run();
			return true;
		}
		catch (RuntimeException | LinkageError ignored)
		{
			return false;
		}
	}

	public static void quietly(Runnable r)
	{
		try
		{
			r.run();
		}
		catch (RuntimeException | LinkageError ignored)
		{
			// best effort: the next widget is still restored
		}
	}
}
