package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.overlay.SingleOrbOverlay;
import java.awt.Point;
import java.awt.Rectangle;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

/** GitHub issue 3 replayed: separate square orbs in a row beside the globe, the game's own globe and wiki button. */
public class Issue3ReplayTest extends LiveGame
{
	private void setup() throws Exception
	{
		when(cfg.groupOrbs()).thenReturn(false);
		when(cfg.look()).thenReturn(com.superorbs.model.OrbLook.SQUARE);
		when(cfg.hideMinimap()).thenReturn(true);
		when(cfg.orbEnabled_WORLD_MAP()).thenReturn(false);
		when(cfg.orbEnabled_XP_ORB()).thenReturn(false);
		int x = -208;
		for (String o : new String[] {"HP", "PRAYER", "SPEC", "RUN", "COMPASS"})
		{
			store.put("superorbs.SuperOrbs" + o + "DragAnchor", "END,START," + x + ",124,F");
			store.put("superorbs.SuperOrbs" + o + "FaceBox", "1");
			store.put("runelite.SuperOrbs" + o + "_preferredLocation", (W + x) + ":124");
			x += 35;
		}
		start();
		for (Overlay o : managed)
			if (o instanceof SingleOrbOverlay)
				o.setPreferredLocation(point(store.get("runelite." + o.getName() + "_preferredLocation")));
	}

	@SuppressWarnings("unchecked")
	private String shown() throws Exception
	{
		var ours = (java.util.Map<Orb, Rectangle>) field("appliedRings");
		return "globe " + globe.bounds() + " wiki " + wiki.bounds() + " map " + mask.bounds() + " ours " + ours;
	}

	/** Orb scripts (a gear switch), the game's own layout and closed interfaces, in any order: nothing on screen moves. */
	private void nothingMoves() throws Exception
	{
		frames();
		var before = shown();
		for (int round = 0; round < 3; round++)
		{
			orbScript();
			assertEquals("orb script", before, shown());
			for (int i = 0; i < 3; i++)
			{
				frame();
				assertEquals("frame " + i + " after the orb script", before, shown());
			}
			gameLayout();
			for (int i = 0; i < 3; i++)
			{
				frame();
				assertEquals("frame " + i + " after the game's layout", before, shown());
			}
			p.onWidgetClosed(new net.runelite.api.events.WidgetClosed(InterfaceID.BANKMAIN, 0, true));
			for (int i = 0; i < 3; i++)
			{
				frame();
				assertEquals("frame " + i + " after an interface closed", before, shown());
			}
		}
		assertEquals("a steady frame writes nothing", 0, p.frameWrites);
	}

	/** The compass sprang aside for one frame (the reporter's first video). */
	@Test
	public void compassHoldsStillOnAGearSwitch() throws Exception
	{
		setup();
		nothingMoves();
	}

	/** The globe and the wiki button jumped to the middle and back (the second video): RuneLite's corner moved left. */
	@Test
	public void globeAndWikiHoldStillWithTheMinimapCornerMoved() throws Exception
	{
		store.put("superorbs.minimapCornerChecked", "4");
		store.put("runelite.snapcorner_CANVAS_TOP_RIGHT_location", "-744:0");
		corner = new Point(-744, 0);
		setup();
		nothingMoves();
	}

	@Test
	public void globeAndWikiHoldStillWithRuneLitesMinimapMoved() throws Exception
	{
		store.put("runelite.RESIZABLE_MINIMAP_WIDGET_preferredLocation", "0:0");
		store.put("runelite.RESIZABLE_MINIMAP_WIDGET_origin", "AUTO");
		store.put("runelite.RESIZABLE_MINIMAP_WIDGET_originX", "LEFT");
		store.put("runelite.RESIZABLE_MINIMAP_WIDGET_originY", "TOP");
		setup();
		core.setPreferredLocation(new Point());
		nothingMoves();
	}
}
