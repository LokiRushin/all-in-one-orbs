package com.superorbs.render;

import java.util.*;
import java.util.concurrent.*;

/** Pictures and measures worth keeping: each cache empties itself when it is full, and all of them when the plugin stops (M7). */
final class Cache<K, V>
{
	private static final List<Cache<?, ?>> ALL = new CopyOnWriteArrayList<>();
	private final Map<K, V> kept = new ConcurrentHashMap<>();
	private final int most;
	/** How much was made for this cache, and how often it was full (the budget tests count them). */
	volatile long made, wipes;

	Cache(int most)
	{
		this.most = most;
		ALL.add(this);
	}

	/** What is kept under this key, or null. */
	V get(K key)
	{
		return kept.get(key);
	}

	V keep(K key, V value)
	{
		if (kept.size() >= most)
		{
			wipes++;
			kept.clear();
		}
		made++;
		kept.put(key, value);
		return value;
	}

	void clear()
	{
		kept.clear();
	}

	static void clearAll()
	{
		ALL.forEach(Cache::clear);
	}
}
