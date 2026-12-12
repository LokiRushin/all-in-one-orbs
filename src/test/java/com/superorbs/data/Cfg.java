package com.superorbs.data;

import com.superorbs.Preset;
import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.PrayerTextMode;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

/** A config that answers every item with its real default unless the test overrides it by key. */
public final class Cfg
{
	private Cfg()
	{
	}

	public static SuperOrbsConfig with(Object... keyValues)
	{
		Map<String, Object> over = new HashMap<>();
		for (int i = 0; i < keyValues.length; i += 2)
		{
			over.put((String) keyValues[i], keyValues[i + 1]);
		}
		return (SuperOrbsConfig) Proxy.newProxyInstance(SuperOrbsConfig.class.getClassLoader(),
			new Class<?>[]{SuperOrbsConfig.class}, (proxy, m, a) ->
			{
				if (over.containsKey(m.getName()))
				{
					return over.get(m.getName());
				}
				if (m.isDefault())
				{
					return MethodHandles.privateLookupIn(SuperOrbsConfig.class, MethodHandles.lookup())
						.unreflectSpecial(m, SuperOrbsConfig.class).bindTo(proxy).invokeWithArguments(a == null ? new Object[0] : a);
				}
				if (m.getName().equals("hashCode"))
				{
					return System.identityHashCode(proxy);
				}
				if (m.getName().equals("equals"))
				{
					return proxy == a[0];
				}
				return null;
			});
	}

	/** Every tick box set as the preset sets it, plus overrides. */
	public static SuperOrbsConfig preset(Preset p, Object... keyValues)
	{
		Map<String, String> v = Preset.values(p);
		Object[] all = new Object[v.size() * 2 + keyValues.length];
		int i = 0;
		for (Map.Entry<String, String> e : v.entrySet())
		{
			all[i++] = e.getKey();
			all[i++] = "prayerTextMode".equals(e.getKey()) ? PrayerTextMode.valueOf(e.getValue()) : Boolean.valueOf(e.getValue());
		}
		System.arraycopy(keyValues, 0, all, i, keyValues.length);
		return with(all);
	}
}
