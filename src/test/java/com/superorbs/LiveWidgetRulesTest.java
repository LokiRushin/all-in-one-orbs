package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayPosition;
import org.junit.Test;

/**
 * What the player should see of the moved minimap, the globe, the wiki button and the orbs, over widgets that follow the
 * real client's layout rules ({@link LiveGame}).
 */
public class LiveWidgetRulesTest extends LiveGame
{
	@Test
	public void globeAndWikiStayPutWhenAnInterfaceCloses() throws Exception
	{
		start();
		group().setPreferredLocation(new Point(300, 300));
		frames();
		closeAnInterface();
		assertEquals("wiki", WIKI, wiki.bounds());
		assertTrue("globe on the canvas " + globe.bounds(), globe.bounds().x + 30 <= W);
	}

	@Test
	public void pluginOffGivesTheGlobeAndWikiBack() throws Exception
	{
		start();
		group().setPreferredLocation(new Point(300, 300));
		frames();
		p.shutDown();
		assertEquals("wiki", WIKI, wiki.bounds());
		assertEquals("globe", GLOBE, globe.bounds());
		assertEquals(new Rectangle(744, 10, 207, 197), universe.bounds());
	}

	/** The map's dark frame, 22 px wider on the left and 10 px higher, stops at the edge; it never jumps to the right side. */
	@Test
	public void minimapCanBeDroppedFlushAgainstTheLeftEdge() throws Exception
	{
		start();
		frames();
		dragMinimapTo(300, 200);
		assertEquals("a drop in the middle works", new Point(300, 200), mask.bounds().getLocation());
		dragMinimapTo(0, 200);
		assertEquals(new Point(22, 200), mask.bounds().getLocation());
		dragMinimapTo(400, 0);
		assertEquals("and flush with the top", new Point(400, 10), mask.bounds().getLocation());
		p.shutDown();
		assertEquals(MAP_HOME, mask.bounds().getLocation());
		assertEquals(new Rectangle(744, 0, 211, 207), container.bounds());
	}

	/**
	 * 117 HD's brightness box as it answers while it is not shown: movable, 300 x 100 in the middle of the canvas. A press
	 * there on the minimap went to RuneLite, which moved our handle and not the minimap: it could be dragged only once.
	 */
	private static final class HiddenCentredOverlay extends Overlay
	{
		HiddenCentredOverlay()
		{
			setPosition(OverlayPosition.DYNAMIC);
			setMovable(true);
		}

		@Override
		public Rectangle getBounds()
		{
			return new Rectangle((W - 300) / 2, (H - 100) / 2, 300, 100);
		}

		@Override
		public Dimension render(java.awt.Graphics2D graphics)
		{
			return null;
		}
	}

	@Test
	public void theMinimapCanBeDraggedAgainAndAgain() throws Exception
	{
		start();
		managed.add(new HiddenCentredOverlay());
		frames();
		for (Point to : new Point[] {new Point(400, 100), new Point(500, 200), new Point(200, 60), new Point(400, 200)})
		{
			dragMinimapTo(to.x, to.y);
			assertEquals(to, mask.bounds().getLocation());
		}
	}

	/** The game's orb of a switched-off orb stands at home, whether the moved minimap shows or is hidden. */
	@Test
	public void aSwitchedOffOrbStaysAtHomeWhileTheMovedMinimapIsHidden() throws Exception
	{
		when(cfg.orbEnabled_HP()).thenReturn(false);
		start();
		frames();
		var home = new Rectangle(744, 47, 57, 34);
		assertEquals(home, boxes.get(Orb.HP).bounds());
		dragMinimapTo(300, 200);
		assertEquals("minimap shown", home, boxes.get(Orb.HP).bounds());
		put("superorbs", "hideMinimap", "true");
		frames();
		assertTrue(mask.w.isHidden());
		assertEquals("minimap hidden", home, boxes.get(Orb.HP).bounds());
		assertEquals(0, p.frameWrites);
	}

	@Test
	public void clearingTheSpotSettingGivesTheGamesPlaceBack() throws Exception
	{
		start();
		frames();
		dragMinimapTo(400, 100);
		put("superorbs", "minimapSpot", null);
		frames();
		assertEquals(MAP_HOME, mask.bounds().getLocation());
	}

	@Test
	public void orbsCanSitAtTheTopEdge() throws Exception
	{
		start();
		var group = group();
		group.setPreferredLocation(new Point(300, 100));
		frames();
		assertEquals("ours in the middle", 255, boxes.get(Orb.HP).w.getOpacity());
		group.setPreferredLocation(new Point(300, 0));
		frames();
		assertEquals("still ours at the top edge", 255, boxes.get(Orb.HP).w.getOpacity());
	}

	/** RuneLite saves _preferredPosition when the minimap was let go over one of its snap corners (any Alt-click there). */
	private void snapped(OverlayPosition corner) throws Exception
	{
		start();
		group().setPreferredLocation(new Point(300, 300));
		put("runelite", "RESIZABLE_MINIMAP_WIDGET_preferredPosition", corner.name());
		core.setPreferredPosition(corner);
		frames();
		assertEquals("the click box lies under the orb", new Rectangle(308, 308, 32, 32), byId.get(InterfaceID.Orbs.HEALTHBUTTON).bounds());
		assertEquals("the minimap is on the screen", MAP_HOME, mask.bounds().getLocation());
		dragMinimapTo(500, 60);
		assertEquals("the minimap can be dragged", new Point(500, 60), mask.bounds().getLocation());
	}

	@Test
	public void minimapSnappedTopRightCanBeDragged() throws Exception
	{
		snapped(OverlayPosition.TOP_RIGHT);
	}

	@Test
	public void minimapSnappedTopLeftCanBeDragged() throws Exception
	{
		snapped(OverlayPosition.TOP_LEFT);
	}

	private int writes(int frames)
	{
		int sum = 0;
		for (int i = 0; i < frames; i++)
		{
			frame();
			sum += p.frameWrites;
		}
		return sum;
	}

	/** The compass cannot be placed yet: the game keeps it, the frames cost next to nothing, and it is taken back later. */
	@Test
	public void anOrbThatCannotBePlacedCostsNothingWhileItIsGivenBack() throws Exception
	{
		start();
		frameReady = false;
		group().setPreferredLocation(new Point(300, 300));
		frames();
		var home = compass.bounds();
		assertEquals("the other orbs are ours", 255, boxes.get(Orb.HP).w.getOpacity());
		assertEquals("the game shows its compass", 0, compass.w.getOpacity());
		writes(200);
		int cost = writes(200);
		assertTrue("200 frames wrote " + cost, cost < 2000);
		assertEquals(home, compass.bounds());
		frameReady = true;
		writes(70);
		assertTrue("taken back once it can be placed", ((java.util.Map<?, ?>) field("appliedRings")).containsKey(Orb.COMPASS));
		assertEquals(0, writes(100));
	}
}
