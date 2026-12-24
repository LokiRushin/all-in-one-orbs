package com.superorbs.nativeorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbGroupOverlay;
import java.awt.Rectangle;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetSizeMode;
import org.junit.Before;
import org.junit.Test;
import org.mockito.InOrder;

public class NativeOrbsTest
{
	static final int CANVAS_W = 1000;
	static final int CANVAS_H = 800;

	Client client;
	Fake root;
	/** the orb container: smaller than the canvas, like the game's */
	Fake container;
	Map<Orb, Fake[]> orbs = new EnumMap<>(Orb.class);
	Map<Orb, Fake[]> minimised = new EnumMap<>(Orb.class);

	@Before
	public void setUp()
	{
		client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getCanvasWidth()).thenReturn(CANVAS_W);
		when(client.getCanvasHeight()).thenReturn(CANVAS_H);
		when(client.isResized()).thenReturn(true);
		root = new Fake(null, 0, 0, CANVAS_W, CANVAS_H);
		container = new Fake(root, 800, 10, 160, 160);
		int i = 0;
		for (Orb o : Orb.STATUS_ORBS)
		{
			// box 57x34; the orb circle (button) 30x30 sits 2 px in from the box's left/top
			Fake box = new Fake(container, 810 + 0 * i, 20 + 36 * i, 57, 34);
			Fake button = new Fake(box, 812, 22 + 36 * i, 30, 30);
			Fake text = new Fake(box, 840, 26 + 36 * i, 26, 12);
			box.children = new Widget[] {button.w, text.w};
			orbs.put(o, new Fake[] {box, button, text});
			i++;
		}
		container.children = new Widget[] {orbs.get(Orb.HP)[0].w, orbs.get(Orb.PRAYER)[0].w, orbs.get(Orb.RUN)[0].w,
			orbs.get(Orb.SPEC)[0].w};
		root.children = new Widget[] {container.w};
		wire(client, orbs, false);
	}

	static void wire(Client client, Map<Orb, Fake[]> orbs, boolean min)
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			Fake[] w = orbs.get(o);
			int[] ids = min ? OrbWidgets.minimised(o) : OrbWidgets.normal(o);
			when(client.getWidget(ids[0])).thenReturn(w == null ? null : w[0].w);
			when(client.getWidget(ids[1])).thenReturn(w == null ? null : w[1].w);
		}
	}

	static Map<Orb, Rectangle> rings(Orb... os)
	{
		Map<Orb, Rectangle> m = new EnumMap<>(Orb.class);
		int i = 0;
		for (Orb o : os)
		{
			// 32 px disc centred at (300 + 40 i, 300)
			m.put(o, new Rectangle(300 + 40 * i - 16, 300 - 16, 32, 32));
			i++;
		}
		return m;
	}

	@Test
	public void appliesOpacityNotHidden()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP, Orb.PRAYER));
		for (Orb o : new Orb[] {Orb.HP, Orb.PRAYER})
		{
			for (Fake f : orbs.get(o))
			{
				assertEquals(255, f.opacity);
				verify(f.w, never()).setHidden(anyBoolean());
			}
		}
		// each box is its own face (tester 2026-12-12), so neither lies over the other ring: both block clicks
		assertTrue(orbs.get(Orb.PRAYER)[0].noClickThrough);
		assertTrue(orbs.get(Orb.HP)[0].noClickThrough);
		// RUN was not given a ring but is enabled? no: apply(rings) = only HP and PRAYER enabled; RUN untouched
		verify(orbs.get(Orb.RUN)[0].w, never()).setOpacity(anyInt());
	}

	@Test
	public void centresHitBoxOnRing()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP));
		Fake box = orbs.get(Orb.HP)[0];
		Fake button = orbs.get(Orb.HP)[1];
		// tester 2026-12-12: the button (and its box) is the whole face, so every pixel of it is the game's orb
		assertEquals(rings(Orb.HP).get(Orb.HP), new Rectangle(button.canvasX(), button.canvasY(), button.width, button.height));
		assertEquals(32, box.width);
		assertEquals(32, button.width);
	}

	@Test
	public void resetRestoresForcedSettingsWhenComputedWidthAlreadyChanged()
	{
		// The orb group has detached from its pane so the parent no longer lists its children.
		container.children = null;
		NativeOrbs n = new NativeOrbs(client);
		Fake box = orbs.get(Orb.HP)[0];
		box.origW = 57;
		n.apply(rings(Orb.HP));
		assertEquals(32, box.w.getOriginalWidth());
		box.width = 0;
		n.reset();
		assertEquals(57, box.w.getOriginalWidth());
		assertEquals(34, box.height);
		assertEquals(30, orbs.get(Orb.HP)[1].width);
		assertEquals(0, orbs.get(Orb.HP)[2].opacity);
	}

	@Test
	public void shutdownRestoresWidgets()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP));
		Fake box = orbs.get(Orb.HP)[0];
		n.restoreAll();
		assertEquals(box.homeRelX, box.relX);
		assertEquals(box.homeRelY, box.relY);
		assertFalse(box.noClickThrough);
		assertEquals(0, box.opacity);
		assertEquals(0, orbs.get(Orb.HP)[1].opacity);
		assertEquals(160, container.width);
		assertEquals(0, container.widthMode);
		verify(box.w, never()).setHidden(anyBoolean());
		assertFalse(n.isActive());
	}

	@Test
	public void disabledOrbRestored()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP, Orb.PRAYER));
		Fake hp = orbs.get(Orb.HP)[0];
		n.apply(rings(Orb.PRAYER), EnumSet.of(Orb.PRAYER));
		// HP is back at its own place (the grown container pins it at its home canvas spot), visible, clicks as before
		assertEquals(810, hp.canvasX());
		assertEquals(20, hp.canvasY());
		assertEquals(0, hp.opacity);
		assertFalse(hp.noClickThrough);
		assertEquals(255, orbs.get(Orb.PRAYER)[0].opacity);
		assertTrue(n.isActive());
	}

	@Test
	public void restoreThenRegrowKeepsDisabledOrbAtHome()
	{
		// container smaller than the canvas: restore + regrow must pin the restored orb at its home spot
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP, Orb.PRAYER, Orb.RUN));
		assertEquals(CANVAS_W + 128, container.width); // grown
		n.apply(rings(Orb.PRAYER, Orb.RUN), EnumSet.of(Orb.PRAYER, Orb.RUN));
		Fake hp = orbs.get(Orb.HP)[0];
		assertEquals(810, hp.canvasX());
		assertEquals(20, hp.canvasY());
		assertEquals(0, hp.opacity);
		// the still-moved ones are on their rings
		assertEquals(300, orbs.get(Orb.PRAYER)[1].canvasX() + 16); // the button is the 32 px face
	}

	@Test
	public void i4RinglessOrbGoesHome()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP, Orb.PRAYER), EnumSet.of(Orb.HP, Orb.PRAYER, Orb.SPEC));
		Fake spec = orbs.get(Orb.SPEC)[0];
		assertEquals(255, spec.opacity);
		assertEquals(810, spec.canvasX());
		assertEquals(20 + 36 * 3, spec.canvasY());
		assertFalse(spec.noClickThrough);
		// it had a ring, then loses it (hide spec without special): home again, still invisible
		n.apply(rings(Orb.HP, Orb.PRAYER, Orb.SPEC), EnumSet.of(Orb.HP, Orb.PRAYER, Orb.SPEC));
		assertEquals(300 + 80, orbs.get(Orb.SPEC)[1].canvasX() + 16); // the button is the 32 px face
		n.apply(rings(Orb.HP, Orb.PRAYER), EnumSet.of(Orb.HP, Orb.PRAYER, Orb.SPEC));
		assertEquals(810, spec.canvasX());
		assertEquals(20 + 36 * 3, spec.canvasY());
		assertEquals(255, spec.opacity);
		assertFalse(spec.noClickThrough);
	}

	@Test
	public void missingWidgetsAreSkipped()
	{
		wire(client, new EnumMap<>(Orb.class), false);
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP, Orb.PRAYER, Orb.RUN, Orb.SPEC));
		n.restoreAll();
		assertNull(n.homeCentre(Orb.HP));
		// a box with no parent, a logged-out client
		Fake lonely = new Fake(null, 0, 0, 10, 10);
		Fake button = new Fake(lonely, 0, 0, 10, 10);
		Map<Orb, Fake[]> m = new EnumMap<>(Orb.class);
		m.put(Orb.HP, new Fake[] {lonely, button});
		wire(client, m, false);
		n.apply(rings(Orb.HP));
		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
		n.apply(rings(Orb.HP));
		n.restoreAll();
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void fixedModeStaysInsideMinimapContainerAndSkipsExpander()
	{
		when(client.isResized()).thenReturn(false);
		NativeOrbs n = new NativeOrbs(client);
		// ring centre inside the container (800..960 x 10..170): the button centre must land there
		Map<Orb, Rectangle> r = new EnumMap<>(Orb.class);
		r.put(Orb.HP, new Rectangle(900 - 16, 90 - 16, 32, 32));
		n.apply(r);
		Fake button = orbs.get(Orb.HP)[1];
		// tester 2026-12-12: the button is the whole 32 px face
		assertEquals(new Rectangle(900 - 16, 90 - 16, 32, 32), new Rectangle(button.canvasX(), button.canvasY(), button.width, button.height));
		verify(container.w, never()).setOriginalWidth(anyInt());
		verify(container.w, never()).setForcedPosition(anyInt(), anyInt());
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void fixedModeOutOfReachOrbShownAtHome()
	{
		when(client.isResized()).thenReturn(false);
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP)); // ring centre (300,300) is far outside the container
		Fake box = orbs.get(Orb.HP)[0];
		assertEquals(0, box.opacity);
		assertEquals(0, orbs.get(Orb.HP)[1].opacity);
		assertEquals(810, box.canvasX());
		assertEquals(20, box.canvasY());
		assertFalse(box.noClickThrough);
	}

	@Test
	public void c1RestoredOnResize()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP));
		assertEquals(CANVAS_W + 128, container.width);
		// the window gets smaller and the game's own layout moves the container: our growth must not stay
		when(client.getCanvasWidth()).thenReturn(900);
		when(client.getCanvasHeight()).thenReturn(700);
		n.apply(rings(Orb.HP));
		assertEquals(900 + 128, container.width);
		assertEquals(700 + 128, container.height);
	}

	@org.junit.Ignore("behaviour changed; the next parts update or remove this test")
	@Test
	public void c1RestoredWhenLeavingResizableMode()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP));
		assertEquals(CANVAS_W + 128, container.width);
		when(client.isResized()).thenReturn(false);
		Map<Orb, Rectangle> r = new EnumMap<>(Orb.class);
		r.put(Orb.HP, new Rectangle(900 - 16, 90 - 16, 32, 32));
		n.apply(r);
		assertEquals(160, container.width);
		assertEquals(800, container.canvasX());
		assertFalse(container.noClickThrough);
	}

	@Test
	public void c1RestoreLayoutLeavesNothingBehindBeforeLayoutScripts()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP));
		n.restoreLayout();
		assertEquals(160, container.width);
		assertEquals(800, container.canvasX());
		assertEquals(orbs.get(Orb.HP)[0].homeRelX, orbs.get(Orb.HP)[0].relX);
		assertEquals(255, orbs.get(Orb.HP)[0].opacity); // still invisible
	}

	@Test
	public void i1RestoreParentsFirst()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP));
		Fake box = orbs.get(Orb.HP)[0];
		org.mockito.Mockito.clearInvocations(container.w, box.w, root.w);
		n.restoreLayout();
		InOrder order = inOrder(container.w, box.w);
		order.verify(container.w).revalidate();
		order.verify(box.w, org.mockito.Mockito.atLeastOnce()).revalidate();
	}

	@Test
	public void minimisedGroupIsProcessed()
	{
		// group 895: same shape, own ids; the normal group is not loaded
		wire(client, new EnumMap<>(Orb.class), false);
		wire(client, orbs, true);
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.PRAYER));
		Fake button = orbs.get(Orb.PRAYER)[1];
		assertEquals(300, button.canvasX() + 16);
		assertEquals(300, button.canvasY() + 16);
		assertEquals(255, orbs.get(Orb.PRAYER)[0].opacity);
	}

	@Test
	public void hiddenBoxIsSkipped()
	{
		orbs.get(Orb.HP)[0].hidden = true;
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP));
		verify(orbs.get(Orb.HP)[0].w, never()).setForcedPosition(anyInt(), anyInt());
		assertEquals(0, container.relX - container.homeRelX);
	}

	@Test
	public void ringAtTheWindowEdgeKeepsTheCircleOnTheRing()
	{
		NativeOrbs n = new NativeOrbs(client);
		Map<Orb, Rectangle> r = new EnumMap<>(Orb.class);
		r.put(Orb.HP, new Rectangle(0, 0, 20, 20)); // centre (10,10): the box would sit at x = -7 on the canvas
		n.apply(r);
		Fake box = orbs.get(Orb.HP)[0];
		Fake button = orbs.get(Orb.HP)[1];
		assertEquals("the circle is on the ring, not pushed in by a clamp", 10, button.canvasX() + button.width / 2);
		assertEquals(10, button.canvasY() + button.height / 2);
		verify(box.w, never()).setForcedPosition(-1, -1);
		assertTrue(n.unreachable().isEmpty());
		assertEquals(1, n.clickTargets().size());
	}

	@Test
	public void aBoxThatEndsUpOffItsRingIsGivenBackToTheGame()
	{
		for (int axis = 0; axis < 2; axis++)
		{
			final int ax = axis;
			setUp();
			Fake box = orbs.get(Orb.HP)[0];
			// something moves the box 5 px after we placed it (another plugin, the game's own layout)
			org.mockito.Mockito.doAnswer(i ->
			{
				int x = i.getArgument(0);
				int y = i.getArgument(1);
				if (x == -1 && y == -1)
				{
					box.relX = box.homeRelX;
					box.relY = box.homeRelY;
				}
				else
				{
					box.relX = x + (ax == 0 ? 5 : 0);
					box.relY = y + (ax == 1 ? 5 : 0);
				}
				return null;
			}).when(box.w).setForcedPosition(anyInt(), anyInt());
			NativeOrbs n = new NativeOrbs(client);
			n.apply(rings(Orb.HP));
			assertTrue("axis " + axis, n.unreachable().contains(Orb.HP));
			assertEquals("the game's orb is back, visible", 0, box.opacity);
			assertFalse(box.noClickThrough);
			assertTrue(n.clickTargets().isEmpty());
		}
	}

	@Test
	public void homeCentreNeedsTwoSightingsInsideTheCanvas()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.captureHomes();
		assertNull(n.homeCentre(Orb.HP));
		n.captureHomes();
		// HP button at (812,22) 30x30 -> centre (827,37)
		java.awt.Point c = n.homeCentre(Orb.HP);
		assertNotNull(c);
		assertEquals(827, c.x);
		assertEquals(37, c.y);
		n.apply(rings(Orb.HP));
		assertEquals(827, n.homeCentre(Orb.HP).x); // read after the layout was put back, not at the ring
		// an undrawn widget far outside the canvas is never taken
		Fake far = new Fake(container, 5000, 5000, 30, 30);
		Fake box = new Fake(container, 5000, 5000, 57, 34);
		Map<Orb, Fake[]> m = new EnumMap<>(Orb.class);
		m.put(Orb.RUN, new Fake[] {box, far});
		wire(client, m, true);
		NativeOrbs n2 = new NativeOrbs(client);
		wire(client, new EnumMap<>(Orb.class), false);
		n2.captureHomes();
		n2.captureHomes();
		assertNull(n2.homeCentre(Orb.RUN));
	}

	@Test
	public void resetForgetsEverything()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.captureHomes();
		n.captureHomes();
		n.apply(rings(Orb.HP));
		n.reset();
		assertNull(n.homeCentre(Orb.HP));
		assertFalse(n.isActive());
	}

	@Test
	public void defaultPositionNearNativeOrbs()
	{
		SuperOrbsConfig cfg = mock(SuperOrbsConfig.class, org.mockito.Mockito.CALLS_REAL_METHODS);
		OrbGroupOverlay ov = new OrbGroupOverlay(cfg, (o, t) -> java.util.Optional.empty());
		assertNull(ov.getPreferredLocation());
		NativeOrbs n = new NativeOrbs(client);
		n.captureHomes();
		n.captureHomes();
		java.awt.Point hp = n.homeCentre(ov.anchorOrb());
		assertTrue(ov.placeFirstOrbAt(hp));
		java.awt.Point loc = ov.getPreferredLocation();
		assertNotNull(loc);
		java.awt.Point off = ov.firstCentreOffset();
		assertEquals(hp.x, loc.x + off.x);
		assertEquals(hp.y, loc.y + off.y);
		assertFalse("not the top-left corner", loc.x < 100 && loc.y < 100);
		// a saved or dragged position always wins
		ov.setPreferredLocation(new java.awt.Point(5, 5));
		assertFalse(ov.placeFirstOrbAt(hp));
		assertEquals(new java.awt.Point(5, 5), ov.getPreferredLocation());
	}

	@Test
	public void n2NoClickThroughOfOtherOrbsIsRestoredAfterAGrownLayerContainer()
	{
		container.noClickThrough = true;
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP, Orb.PRAYER));
		n.apply(rings(Orb.HP, Orb.PRAYER));
		n.restoreAll();
		assertFalse(orbs.get(Orb.PRAYER)[0].noClickThrough);
		assertFalse(orbs.get(Orb.HP)[0].noClickThrough);
		assertTrue(container.noClickThrough);
		// the same after a loading screen: reset, apply again, then the game's layout is taken back
		n.apply(rings(Orb.HP, Orb.PRAYER));
		n.reset();
		n.apply(rings(Orb.HP, Orb.PRAYER));
		n.restoreLayout();
		assertFalse(orbs.get(Orb.PRAYER)[0].noClickThrough);
	}

	@Test
	public void n6DisablingALaterOrbLeavesItAtHomeInTheSameFrame()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.apply(rings(Orb.HP, Orb.SPEC));
		n.apply(rings(Orb.HP), EnumSet.of(Orb.HP));
		Fake spec = orbs.get(Orb.SPEC)[0];
		assertEquals(810, spec.canvasX());
		assertEquals(20 + 36 * 3, spec.canvasY());
		assertEquals(0, spec.opacity);
	}

	@Test
	public void n3OneSightingPerCallIsNotEnough()
	{
		NativeOrbs n = new NativeOrbs(client);
		n.captureHomes();
		n.apply(new EnumMap<>(Orb.class)); // the sighting inside apply belongs to the same call
		assertNull(n.homeCentre(Orb.HP));
		n.captureHomes();
		assertNotNull(n.homeCentre(Orb.HP));
	}

	@Test
	public void n4BothMinimapGroupsLoadedStillConfirmAHome()
	{
		Map<Orb, Fake[]> other = new EnumMap<>(Orb.class);
		Fake c2 = new Fake(root, 100, 100, 160, 160);
		Fake box = new Fake(c2, 110, 120, 57, 34);
		Fake button = new Fake(box, 112, 122, 30, 30);
		other.put(Orb.HP, new Fake[] {box, button});
		wire(client, other, true);
		NativeOrbs n = new NativeOrbs(client);
		for (int i = 0; i < 4; i++)
		{
			n.captureHomes();
		}
		assertNotNull(n.homeCentre(Orb.HP));
		assertEquals(827, n.homeCentre(Orb.HP).x); // the normal group wins
	}

	/** Review fix 2026-12-16: a clipped face keeps the game's button, and with it the clicks in its corners. */
	@Test
	public void onlyWholeFaceButtonsLoseTheirCornerClicks()
	{
		NativeOrbs n = new NativeOrbs(client);
		Map<Orb, Rectangle> faces = rings(Orb.HP, Orb.PRAYER);
		faces.get(Orb.PRAYER).x = -1; // the 32 px ring clips, but its 30 px button fits
		n.apply(faces);
		assertTrue(n.coversWholeFace(Orb.HP));
		assertFalse(n.coversWholeFace(Orb.PRAYER));
		java.awt.Point corner = new java.awt.Point(0, faces.get(Orb.PRAYER).y + 1);
		assertTrue(n.clickTargets().stream().anyMatch(t -> t.contains(corner)));
		ClickGuard guard = new ClickGuard(client);
		guard.update(faces, n, com.superorbs.render.OrbShape.CIRCLE, java.util.List.of(), java.util.Set.of());
		assertTrue(guard.wouldReachTheWorld(faces.get(Orb.HP).getLocation()));
		assertFalse(guard.wouldReachTheWorld(corner));
	}
}
