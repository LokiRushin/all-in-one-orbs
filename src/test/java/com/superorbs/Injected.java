package com.superorbs;

import static org.mockito.Mockito.*;

import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;

/** RuneLite fills in every injected field before it starts the plugin; here a mock stands in for each one a test left out. */
public final class Injected
{
	private Injected()
	{
	}

	public static SuperOrbsPlugin rest(SuperOrbsPlugin p)
	{
		try
		{
			for (var f : SuperOrbsPlugin.class.getDeclaredFields())
			{
				f.setAccessible(true);
				if (f.isAnnotationPresent(Inject.class) && f.get(p) == null)
				{
					// asked in every frame: a mock would count in the allocation budget
					f.set(p, f.getType() == TooltipManager.class ? new TooltipManager() : mock(f.getType(), withSettings().stubOnly()));
					if (f.getType() == Client.class)
						when(((Client) f.get(p)).isClientThread()).thenReturn(true);
				}
			}
			return p;
		}
		catch (IllegalAccessException e)
		{
			throw new AssertionError(e);
		}
	}
}
