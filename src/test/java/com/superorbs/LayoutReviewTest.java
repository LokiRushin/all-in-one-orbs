package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.endsWith;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.overlay.Footprint;
import com.superorbs.overlay.SingleOrbDrag;
import com.superorbs.overlay.SingleOrbOverlay;
import com.superorbs.overlay.SingleSettle;
import com.superorbs.overlay.SingleSpots;
import com.superorbs.render.OrbShape;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Test;

public class LayoutReviewTest
{
	private GameToScreen game;

	@After
	public void close()
	{
		if (game != null)
		{
			game.shutDown();
		}
	}

	private SingleOrbOverlay hp()
	{
		return game.overlays().stream().filter(o -> o instanceof SingleOrbOverlay)
			.map(SingleOrbOverlay.class::cast).filter(o -> o.anchorOrb() == Orb.HP).findFirst().get();
	}

	@Test
	public void firstUngroupKeepsFaceAfterReload()
	{
		game = GameToScreen.positioned(Cfg.with("groupOrbs", true, "look", OrbLook.BARS, "barWidth_HP", 29));
		game.writesStick = game.saveWritesSpots = true;
		when(game.configManager.getConfiguration(eq("superorbs"), endsWith("FaceBox")))
			.thenAnswer(i -> game.written.get(i.getArgument(1)));
		Rectangle face = game.frame().canvas.get(Orb.HP);
		game.written.put("groupOrbs", false);
		game.plugin.registerOverlays();
		game.frame();
		String name = hp().getName();
		assertEquals(face.getLocation(), game.configManager.getConfiguration("runelite",
			name + "_preferredLocation", Point.class));
		assertEquals("1", game.written.get(name + "FaceBox"));

		Point saved = game.configManager.getConfiguration("runelite", name + "_preferredLocation", Point.class);
		game.shutDown();
		game = new GameToScreen(Cfg.with("groupOrbs", false, "look", OrbLook.BARS, "barWidth_HP", 29), fresh ->
		{
			fresh.positionOverlays = true;
			when(fresh.configManager.getConfiguration("runelite", name + "_preferredLocation", Point.class))
				.thenReturn(saved);
			fresh.afterStartup = started -> started.overlays().stream().filter(o -> name.equals(o.getName())).findFirst().get()
				.setPreferredLocation(saved);
		});
		assertEquals(face.getLocation(), hp().getPreferredLocation());
	}

	@Test
	public void oldOverlayCannotMarkNewProfile()
	{
		game = GameToScreen.positioned(Cfg.with("groupOrbs", false));
		game.writesStick = game.saveWritesSpots = true;
		String name = hp().getName();
		Point legacy = new Point(320, 210);
		when(game.configManager.getConfiguration("superorbs", name + "FaceBox")).thenReturn(null);
		when(game.configManager.getConfiguration("runelite", name + "_preferredLocation", Point.class))
			.thenReturn(legacy);
		game.plugin.onProfileChanged(null);
		game.plugin.onBeforeRender(new net.runelite.api.events.BeforeRender());
		assertNull(game.written.get(name + "FaceBox"));
		game.runQueued();
		game.frame();
		assertNull(game.written.get(name + "FaceBox"));
		hp().setPreferredLocation(legacy);
		game.frame();
		Point inset = hp().footprintNow().inset();
		assertEquals(new Point(320 + inset.x, 210 + inset.y), game.configManager.getConfiguration(
			"runelite", name + "_preferredLocation", Point.class));
	}

	private final SingleSettle settle = new SingleSettle();
	private final SingleOrbOverlay bar = control(Orb.HP);
	private final SingleOrbOverlay compass = control(Orb.COMPASS);
	private final Footprint wide = Footprint.bar(new Dimension(100, 20), 2);

	private static SingleOrbOverlay control(Orb orb)
	{
		SingleOrbOverlay overlay = mock(SingleOrbOverlay.class);
		when(overlay.anchorOrb()).thenReturn(orb);
		when(overlay.getPreferredLocation()).thenReturn(new Point(200, 200));
		when(overlay.rendered()).thenReturn(new Point[]{new Point(200, 200), new Point(200, 200)});
		return overlay;
	}

	private static MouseEvent mouse(int type, Point p)
	{
		return new MouseEvent(new java.awt.Canvas(), type, 0, 0, p.x, p.y, 1, false, MouseEvent.BUTTON1);
	}

	private static SingleOrbDrag.Motion release(SingleOrbOverlay overlay, Point to)
	{
		return droppedGesture(overlay, to).motion();
	}

	private static SingleOrbDrag droppedGesture(SingleOrbOverlay overlay, Point to)
	{
		Orb orb = overlay.anchorOrb();
		when(overlay.lastBounds()).thenReturn(Map.of(orb, new Rectangle(0, 0, 32, 32)));
		SingleOrbDrag drag = new SingleOrbDrag(p -> overlay, () -> null);
		drag.hotkey().hotkeyPressed();
		drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, new Point(16, 16)));
		drag.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, to));
		return drag;
	}

	private void layout(SingleOrbDrag.Motion motion)
	{
		settle.settleFootprints(List.of(bar, compass), o -> List.of(), o -> 0,
			o -> o == Orb.HP ? wide : Footprint.bar(new Dimension(32, 32), 1),
			900, 600, OrbShape.BAR, 0, List.of(), List.of(), motion);
	}

	@Test
	public void savedCompassHasPriorityAfterReleaseAndReset()
	{
		layout(release(compass, new Point(500, 400)));
		when(compass.savedLocation(900, 600)).thenReturn(new Point(200, 200));
		layout(null);
		assertEquals(new Point(216, 216), settle.moveCentre(Orb.COMPASS));
		settle.reset();
		layout(null);
		assertEquals(new Point(216, 216), settle.moveCentre(Orb.COMPASS));
	}

	@Test
	public void compassRetriesOneFailedPlacementAtPocket() throws Exception
	{
		java.util.Properties keys = OwnerMainGoldenTest.keys();
		game = OwnerMainGoldenTest.game(keys, 1260, 700);
		MapControlsGameToScreenTest.Controls controls = new MapControlsGameToScreenTest.Controls(game, false);
		game.plugin.onProfileChanged(null);
		game.runQueued();
		OwnerMainGoldenTest.runeLiteLoads(game, keys);
		for (int i = 0; i < 30; i++)
		{
			game.frame();
		}
		Rectangle start = game.frame().canvas.get(Orb.COMPASS);
		SingleOrbDrag drag = game.plugin.singleDrag();
		drag.hotkey().hotkeyPressed();
		Point to = new Point(1042, 396);
		assertTrue(drag.mousePressed(mouse(MouseEvent.MOUSE_PRESSED,
			new Point(start.x + 16, start.y + 16))).isConsumed());
		drag.mouseDragged(mouse(MouseEvent.MOUSE_DRAGGED, to));
		game.frame();
		drag.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, to));
		controls.compassButton.stuck = true;
		Map<String, Object> before = new java.util.HashMap<>(game.written);
		game.frame();
		assertEquals(before, game.written);
		controls.compassButton.stuck = false;
		game.frame();
		assertEquals(new Rectangle(1026, 380, 32, 32), game.frame().canvas.get(Orb.COMPASS));
	}

	@Test
	public void compassSnapsToDisplacedAutomaticBar()
	{
		settle.autoAvoid(List.of(new Rectangle(150, 180, 200, 45)));
		when(compass.savedLocation(900, 600)).thenReturn(new Point(600, 400));
		layout(null);
		Point visible = settle.moveCentre(Orb.HP);
		assertTrue(visible.y > 230);
		Point flush = new Point(visible.x + 34, visible.y - 26);
		layout(release(compass, new Point(flush.x, flush.y - 3)));
		assertEquals(flush, settle.moveCentre(Orb.COMPASS));
	}

	@Test
	public void manualBarClearsGlobeWithPaintedMargin()
	{
		List<Rectangle> globe = List.of(new Rectangle(301, 190, 40, 40));
		Point at = SingleSpots.settleFootprints(List.of(Orb.HP),
			Map.of(Orb.HP, new Point(250, 210)), Map.of(), Map.of(Orb.HP, wide), Map.of(),
			900, 600, OrbShape.BAR, 0, List.of(), globe, List.of(), java.util.Set.of(Orb.HP), List.of()).get(Orb.HP);
		assertTrue(SingleSpots.clearOf(OrbShape.BAR, wide.face(at), List.of(), globe));
		assertEquals(210, at.y);
	}

	@Test
	public void doubleScaleBarStopsSnappingPastTwelveScreenPixels()
	{
		settle.screenScale(1.5);
		layout(release(bar, new Point(59, 400)));
		assertEquals(59, settle.moveCentre(Orb.HP).x);
		layout(release(bar, new Point(58, 400)));
		assertEquals(50, settle.moveCentre(Orb.HP).x);
		settle.screenScale(1.5, 3);
		layout(release(bar, new Point(59, 15)));
		assertEquals(new Point(59, 15), settle.moveCentre(Orb.HP));
	}

	@Test
	public void publishedFacesMatchExactly() throws Exception
	{
		for (int[] dims : OwnerMainGoldenTest.CANVASES)
		{
			String prefix = dims[0] + "x" + dims[1] + " ";
			Map<String, String> faces = OwnerMainGoldenTest.faces(dims[0], dims[1]);
			for (String expected : OwnerMainGoldenTest.GOLDEN)
			{
				if (expected.startsWith(prefix))
				{
					String[] parts = expected.split(" ", 3);
					assertEquals(expected, parts[2], faces.get(parts[1]));
				}
			}
		}
	}

	@Test
	public void retryExpiresAndCannotOutliveResetOrNewPress()
	{
		Point at = new Point(16, 16);
		SingleOrbDrag drag = droppedGesture(compass, at);
		SingleOrbDrag.Motion release = drag.motion();
		for (int i = 0; i < 3; i++)
		{
			assertEquals(release, drag.nextFrame());
		}
		assertNull(drag.nextFrame());
		assertTrue(!drag.complete(release));
		for (int button : new int[]{MouseEvent.BUTTON1, MouseEvent.BUTTON3})
		{
			drag = droppedGesture(compass, at);
			release = drag.nextFrame();
			drag.mousePressed(new MouseEvent(new java.awt.Canvas(), MouseEvent.MOUSE_PRESSED,
				0, 0, 16, 16, 1, false, button));
			assertTrue(!drag.complete(release));
		}
	}
}
