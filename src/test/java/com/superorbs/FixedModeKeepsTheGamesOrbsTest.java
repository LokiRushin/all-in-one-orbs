package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import java.util.Map;
import net.runelite.api.events.ResizeableChanged;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

/** Fixed mode is the game's own: no orb of ours is drawn, not one widget is written, and nothing stays moved. */
public class FixedModeKeepsTheGamesOrbsTest extends LiveGame
{
	private String game()
	{
		var out = new StringBuilder();
		byId.forEach((id, w) -> out.append(id).append(w.bounds()).append(w.w.getOpacity()).append(w.hidden).append(w.w.getNoClickThrough()).append('\n'));
		return out.toString();
	}

	private void layout(boolean resizable, int topLevel, boolean event)
	{
		when(client.isResized()).thenReturn(resizable);
		when(client.getTopLevelInterfaceId()).thenReturn(topLevel);
		if (event)
		{
			var changed = new ResizeableChanged();
			changed.setResized(resizable);
			p.onResizeableChanged(changed);
		}
	}

	private void check(boolean group, com.superorbs.model.OrbLook look, boolean event) throws Exception
	{
		when(cfg.groupOrbs()).thenReturn(group);
		when(cfg.look()).thenReturn(look);
		start();
		var own = game();
		for (int topLevel : new int[] {InterfaceID.TOPLEVEL, InterfaceID.TOPLEVEL_DISPLAY, InterfaceID.TOPLEVEL_PRE_EOC, -1})
		{
			String when = group + " " + look + " top level " + topLevel;
			layout(true, InterfaceID.TOPLEVEL_PRE_EOC, event);
			frames();
			assertEquals("ours in resizable, " + when, 255, boxes.get(Orb.HP).w.getOpacity());
			layout(false, topLevel, event);
			for (int i = 0; i < 40; i++)
			{
				frame();
				assertEquals("the game's own, " + when, own, game());
				assertTrue("no orb of ours, " + when, ((Map<?, ?>) field("appliedRings")).isEmpty());
				if (i == 0)
					continue;
				assertEquals("nothing written, " + when, 0, p.frameWrites);
				orbScript();
				gameLayout();
				p.onWidgetClosed(new net.runelite.api.events.WidgetClosed(InterfaceID.BANKMAIN, 0, true));
			}
		}
	}

	@Test
	public void groupedRings() throws Exception
	{
		check(true, com.superorbs.model.OrbLook.RINGS, true);
	}

	@Test
	public void singleRingsWithoutTheEvent() throws Exception
	{
		check(false, com.superorbs.model.OrbLook.RINGS, false);
	}

	@Test
	public void groupedBars() throws Exception
	{
		check(true, com.superorbs.model.OrbLook.BARS, false);
	}

	@Test
	public void singleBars() throws Exception
	{
		check(false, com.superorbs.model.OrbLook.BARS, true);
	}
}
