package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import java.awt.Point;
import java.awt.Rectangle;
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

	private Map<?, ?> faces() throws Exception
	{
		return new java.util.TreeMap<>((Map<?, ?>) field("appliedRings"));
	}

	/** RuneLite offers a movable overlay with a size to an Alt-drag: ours have none in fixed mode, and all is back after it. */
	private void noAltBox(boolean group, com.superorbs.model.OrbLook look, boolean event) throws Exception
	{
		when(cfg.groupOrbs()).thenReturn(group);
		when(cfg.look()).thenReturn(look);
		start();
		frames();
		if (group)
			group().setPreferredLocation(new Point(cw - 20, ch - 20));
		else
		{
			for (Orb o : new Orb[] {Orb.HP, Orb.SPEC})
			{
				var ring = (Rectangle) faces().get(o);
				altMouse(new Point((int) ring.getCenterX(), (int) ring.getCenterY()), o == Orb.HP ? new Point(cw - 1, ch - 1) : new Point(200, 300), 1);
			}
		}
		for (int i = 0; i < 80; i++)
			frame();
		var faces = faces();
		var hp = (Rectangle) faces.get(Orb.HP);
		String saved = new java.util.TreeMap<>(store).toString();
		String spots = spots();
		for (int size = 0; size < 2; size++)
		{
			int w = cw, h = ch;
			cw = size == 0 ? w : 765;
			ch = size == 0 ? h : 503;
			layout(false, InterfaceID.TOPLEVEL, event);
			frames();
			for (var o : managed)
				if (o.getName().startsWith("SuperOrbs"))
					assertTrue("Alt box of " + o.getName() + " " + o.getBounds(), !o.isMovable() || o.getBounds().isEmpty());
			for (var o : managed)
				if (o instanceof com.superorbs.overlay.OrbBounds)
					assertEquals("no ring is left behind for the mouse", Map.of(), ((com.superorbs.overlay.OrbBounds) o).lastBounds());
			altMouse(new Point((int) hp.getCenterX(), (int) hp.getCenterY()), new Point(300, 200), 1);
			cw = w;
			ch = h;
			layout(true, InterfaceID.TOPLEVEL_PRE_EOC, event);
			for (int i = 0; i < 5; i++)
				frame();
			assertEquals("the same places", faces, faces());
			assertEquals("saved spots", saved, new java.util.TreeMap<>(store).toString());
			assertEquals("overlay spots", spots, spots());
		}
	}

	private String spots()
	{
		var out = new StringBuilder();
		for (var o : managed)
			out.append(o.getName()).append(o.getPreferredLocation()).append(o.getPreferredSize()).append(' ');
		return out.toString();
	}

	@Test
	public void groupedRingsOfferNoAltBox() throws Exception
	{
		noAltBox(true, com.superorbs.model.OrbLook.RINGS, true);
	}

	@Test
	public void singleRingsOfferNoAltBox() throws Exception
	{
		noAltBox(false, com.superorbs.model.OrbLook.RINGS, false);
	}

	@Test
	public void groupedBarsOfferNoAltBox() throws Exception
	{
		noAltBox(true, com.superorbs.model.OrbLook.BARS, false);
	}

	@Test
	public void singleBarsOfferNoAltBox() throws Exception
	{
		noAltBox(false, com.superorbs.model.OrbLook.BARS, true);
	}
}
