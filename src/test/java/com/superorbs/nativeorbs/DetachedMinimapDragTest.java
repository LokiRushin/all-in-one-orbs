package com.superorbs.nativeorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.overlay.MinimapBlockOverlay;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Before;
import org.junit.Test;

/**
 * Fable review 7c C1 / I1 / M1 / M2. Drops are saved with RuneLite's own maths (OverlayManager's origin code, the way
 * OverlayRenderer.mouseDragged saves them: relative to a left / centre / right and top / centre / bottom origin) and
 * drawn the way the renderer draws them; the block must sit under the drawn handle. The private RuneLite methods are
 * reached by reflection in this test only.
 */
public class DetachedMinimapDragTest
{
	Client client;
	Fake root;
	Fake map;
	Fake mask;
	NativeOrbs n;
	DetachedMinimap b;
	MinimapBlockOverlay handle;
	OverlayManager om;

	private static Method m(Class<?> c, String name)
	{
		for (Method x : c.getDeclaredMethods())
		{
			if (x.getName().equals(name))
			{
				x.setAccessible(true);
				return x;
			}
		}
		throw new AssertionError("RuneLite has no " + name + " any more: re-check how a drag is saved");
	}

	@Before
	public void setUp() throws Exception
	{
		client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getCanvasWidth()).thenReturn(1000);
		when(client.getCanvasHeight()).thenReturn(800);
		when(client.getRealDimensions()).thenReturn(new Dimension(1000, 800));
		when(client.isResized()).thenReturn(true);
		root = new Fake(null, 0, 0, 1000, 800);
		map = new Fake(root, 789, 0, 211, 207);
		mask = new Fake(map, 840, 10, 152, 152);
		root.children = new Widget[] {map.w};
		map.children = new Widget[] {mask.w};
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MAP_CONTAINER)).thenReturn(map.w);
		when(client.getWidget(InterfaceID.ToplevelOsrsStretch.MINIMAP)).thenReturn(mask.w);
		n = new NativeOrbs(client);
		b = new DetachedMinimap(client);
		n.setDetachedMinimap(b);
		handle = new MinimapBlockOverlay(b::size);
		b.setHandle(handle);
		b.setWanted(true);
		Constructor<?> c = OverlayManager.class.getDeclaredConstructors()[0];
		c.setAccessible(true);
		Object[] args = new Object[c.getParameterCount()];
		Class<?>[] types = c.getParameterTypes();
		for (int i = 0; i < args.length; i++)
		{
			args[i] = types[i] == Client.class ? client : mock(types[i]);
		}
		om = (OverlayManager) c.newInstance(args);
	}

	private void frame()
	{
		n.apply(Collections.<Orb, Rectangle>emptyMap(), EnumSet.noneOf(Orb.class));
	}

	/** OverlayRenderer.mouseDragged: saves the drop relative to the origin RuneLite picks for it. */
	private Point saveDrop(int x, int y) throws Exception
	{
		m(OverlayManager.class, "computeOverlayOrigins").invoke(om, handle, x, y, 211, 207);
		Point rel = (Point) m(OverlayManager.class, "computeOriginPosition").invoke(om, new Point(x, y),
			m(Overlay.class, "getOrigin").invoke(handle), m(Overlay.class, "getOriginX").invoke(handle),
			m(Overlay.class, "getOriginY").invoke(handle));
		handle.setPreferredPosition(null);
		handle.setPreferredLocation(rel);
		return rel;
	}

	/** OverlayRenderer: works out the absolute spot from the saved one, sets the bounds there, then renders. */
	private Point draw() throws Exception
	{
		Point drawn = new Point();
		m(OverlayManager.class, "computeAbsolutePosition").invoke(om, m(Overlay.class, "getOrigin").invoke(handle),
			m(Overlay.class, "getOriginX").invoke(handle), m(Overlay.class, "getOriginY").invoke(handle),
			handle.getPreferredLocation(), drawn);
		handle.getBounds().setLocation(drawn);
		handle.render(null);
		return drawn;
	}

	@Test
	public void theBlockLandsUnderTheDrawnHandleForDropsInEveryZone() throws Exception
	{
		frame();
		draw();
		// left/top, centre/top, right/top, just left of home, right/centre, centre/centre, left/bottom, right/bottom
		int[][] drops = {{100, 200}, {400, 100}, {600, 50}, {760, 20}, {700, 300}, {450, 320}, {300, 500}, {700, 560},
			{50, 580}};
		int relative = 0;
		for (int[] d : drops)
		{
			Point saved = saveDrop(d[0], d[1]);
			Point drawn = draw();
			assertEquals("RuneLite draws it where it was dropped", new Point(d[0], d[1]), drawn);
			if (!saved.equals(drawn))
			{
				relative++;
			}
			frame();
			assertEquals("block under the handle, drop " + d[0] + "," + d[1], drawn.x, map.canvasX());
			assertEquals("block under the handle, drop " + d[0] + "," + d[1], drawn.y, map.canvasY());
		}
		assertTrue("most drops are saved relative to another origin", relative >= 7);
	}

	@Test
	public void afterARestartTheSavedSpotIsTakenOnceTheHandleIsDrawn() throws Exception
	{
		frame();
		draw();
		Point saved = saveDrop(600, 50);
		// a new session: RuneLite loads the saved (relative) spot; nothing drawn yet
		b = new DetachedMinimap(client);
		n.setDetachedMinimap(b);
		MinimapBlockOverlay old = handle;
		handle = new MinimapBlockOverlay(b::size);
		handle.setPreferredLocation(saved);
		for (String f : new String[]{"origin", "originX", "originY"})
		{
			java.lang.reflect.Field fl = Overlay.class.getDeclaredField(f);
			fl.setAccessible(true);
			fl.set(handle, fl.get(old));
		}
		b.setHandle(handle);
		b.setWanted(true);
		n.restoreAll();
		frame();
		assertEquals("not drawn yet: stays in the game's place, never on the saved number", 789, map.canvasX());
		assertEquals(0, map.canvasY());
		draw();
		frame();
		assertEquals(600, map.canvasX());
		assertEquals(50, map.canvasY());
	}

	@Test
	public void aSpotRuneLiteHadForcedBeforeIsNotTakenForTheGamesPlace()
	{
		// RuneLite's own minimap overlay (moved by the player, now taken out) had forced the container
		map.w.setForcedPosition(789, 593);
		frame();
		assertEquals("the block starts in the game's place", 0, map.canvasY());
		assertEquals(new Point(789, 0), handle.getPreferredLocation());
		frame();
		assertEquals(0, map.canvasY());
		// and follows the game when the window shrinks
		map.homeRelX -= 200;
		map.relX -= 200;
		frame();
		assertEquals(new Point(589, 0), handle.getPreferredLocation());
		assertEquals(589, map.canvasX());
	}

	@Test
	public void underAParentThatIsNotTheCanvasTheParentIsGrownAndPutBack()
	{
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		Fake hud = new Fake(root, 500, 0, 500, 300);
		hud.noClickThrough = true;
		Fake map2 = new Fake(hud, 789, 0, 211, 207);
		Fake mask2 = new Fake(map2, 840, 10, 152, 152);
		Fake sibling = new Fake(hud, 520, 20, 50, 50);
		// Logout-X kept outside the container, under a click-blocking layer of its own
		Fake side = new Fake(root, 700, 300, 300, 100);
		side.noClickThrough = true;
		Fake stone = new Fake(side, 960, 310, 30, 30);
		Fake icon = new Fake(side, 965, 315, 20, 20);
		root.children = new Widget[] {hud.w, side.w};
		hud.children = new Widget[] {map2.w, sibling.w};
		map2.children = new Widget[] {mask2.w};
		side.children = new Widget[] {stone.w, icon.w};
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MAP_CONTAINER)).thenReturn(map2.w);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.MINIMAP)).thenReturn(mask2.w);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.STONE10)).thenReturn(stone.w);
		when(client.getWidget(InterfaceID.ToplevelPreEoc.ICON10)).thenReturn(icon.w);
		frame();
		handle.setPreferredLocation(new Point(100, 200));
		handle.getBounds().setLocation(100, 200);
		handle.render(null);
		frame();
		assertEquals(100, map2.canvasX());
		assertEquals(200, map2.canvasY());
		assertEquals(151, mask2.canvasX());
		assertEquals(210, mask2.canvasY());
		assertEquals("a sibling in the grown parent keeps its place", 520, sibling.canvasX());
		assertEquals(20, sibling.canvasY());
		assertEquals("the grown parent no longer blocks the whole window", false, hud.noClickThrough);
		assertEquals(271, stone.canvasX());
		assertEquals(510, stone.canvasY());
		assertTrue(stone.noClickThrough);
		b.setWanted(false);
		frame();
		assertEquals(500, hud.canvasX());
		assertEquals(500, hud.width);
		assertEquals(300, hud.height);
		assertTrue(hud.noClickThrough);
		assertEquals(789, map2.canvasX());
		assertEquals(0, map2.canvasY());
		assertEquals(520, sibling.canvasX());
		assertEquals(50, sibling.width);
		assertFalse(sibling.noClickThrough);
		assertEquals(960, stone.canvasX());
		assertEquals(965, icon.canvasX());
		assertFalse("a flag handed down by a grown parent is not kept", stone.noClickThrough);
		assertFalse(icon.noClickThrough);
		assertEquals(300, side.width);
		assertTrue(side.noClickThrough);
	}

	@Test
	public void theHandleRemembersWhereItWasDrawn()
	{
		assertNull(handle.drawnLocation());
		handle.getBounds().setLocation(10, 20);
		handle.render(null);
		assertEquals(new Point(10, 20), handle.drawnLocation());
		assertNull("nothing to draw before the block is detached", handle.render(null));
	}
}
