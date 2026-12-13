package com.superorbs;

import com.superorbs.model.PrayerTextMode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public enum Preset
{
	MINIMAL("Minimal"),
	PVM("PvM"),
	EVERYTHING("Everything"),
	CUSTOM("Custom");

	private final String label;

	Preset(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}

	/** Saved value by config key for every setting the preset owns (see {@link Feature#presetOwned}); CUSTOM owns nothing. */
	public static Map<String, String> values(Preset p)
	{
		if (p == CUSTOM)
		{
			return Collections.emptyMap();
		}
		Map<String, String> m = new LinkedHashMap<>();
		for (Feature f : Feature.values())
		{
			if (!f.presetOwned())
			{
				continue;
			}
			m.put(f.key(), String.valueOf(f.defaultIn(p)));
		}
		m.put("prayerTextMode", (p == EVERYTHING ? PrayerTextMode.TIME_LEFT : PrayerTextMode.POINTS).name());
		return m;
	}
}
