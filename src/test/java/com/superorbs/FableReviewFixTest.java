package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import java.awt.Canvas;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.ChatMessageType;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

/** Fixes from the Fable pre-release review (2026-12-12). */
public class FableReviewFixTest
{
	private static final Canvas SOURCE = new Canvas();

	private static MouseEvent press(int x, int y)
	{
		return new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
	}

	private static MouseEvent release(int x, int y)
	{
		return new MouseEvent(SOURCE, MouseEvent.MOUSE_RELEASED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
	}

	private static List<String> captureChat(GameToScreen g)
	{
		List<String> chat = new ArrayList<>();
		when(g.client.addChatMessage(org.mockito.ArgumentMatchers.eq(ChatMessageType.GAMEMESSAGE),
			org.mockito.ArgumentMatchers.eq(""), org.mockito.ArgumentMatchers.contains("under another interface"),
			org.mockito.ArgumentMatchers.isNull())).thenAnswer(call ->
			{
				chat.add(call.getArgument(2));
				return null;
			});
		return chat;
	}

	/**
	 * I1: separate orbs, HP at 200 %, gap 0. Every pixel of the prayer orb's own live button (inside the prayer ring)
	 * passes a left press through, HP is never marked covered there, and no chat note blames another interface.
	 */
	private static void neighbourButtonStaysClickable(OrbLook look)
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "look", look, "gap", 0, "size_HP", 200));
		List<String> chat = captureChat(g);
		for (int i = 0; i < 30; i++)
		{
			g.frame();
		}
		GameToScreen.Frame f = g.frame();
		Rectangle hp = f.canvas.get(Orb.HP);
		Rectangle pr = f.canvas.get(Orb.PRAYER);
		assertTrue(look + ": HP and prayer rings drawn", hp != null && pr != null);
		Rectangle b = g.buttonBox(Orb.PRAYER);
		int tested = 0;
		int onHpBand = 0;
		for (int y = b.y; y < b.y + b.height; y++)
		{
			for (int x = b.x; x < b.x + b.width; x++)
			{
				if (!com.superorbs.render.OrbShape.forLook(look).containsPixel(pr, x, y, pr.width / 2.0))
				{
					continue; // tester 2026-12-12: the button is the face's box; its corners off a ring are never the orb
				}
				g.mouseAt(x, y, InterfaceID.Orbs.PRAYERBUTTON);
				tested++;
				if (com.superorbs.render.OrbShape.CIRCLE.containsPixel(hp, x, y,
					com.superorbs.render.OrbPainter.outerReach(hp.width / 2)))
				{
					onHpBand++;
				}
				assertNotEquals(look + ": HP marked covered at " + x + "," + y, 3, g.plugin.hoverLevel(Orb.HP));
				MouseEvent e = press(x, y);
				assertFalse(look + ": prayer button press consumed at " + x + "," + y, g.plugin.clickGuard().mousePressed(e).isConsumed());
				g.plugin.clickGuard().mouseReleased(release(x, y));
			}
		}
		assertTrue(look + ": the prayer button covers the prayer face " + b + " " + pr, b.contains(pr));
		assertTrue(look + ": face pixels tested", tested > 0);
		assertTrue(look + ": the scenario really puts the HP band over the prayer button (" + onHpBand + ")", onHpBand > 0);
		g.frame();
		g.frame();
		assertEquals(look + ": no covered note", List.of(), chat);
		g.shutDown();
	}

	@Test
	public void i1NeighbourButtonUnderABigOrbsBandStaysClickableRings()
	{
		neighbourButtonStaysClickable(OrbLook.RINGS);
	}

	@Test
	public void i1NeighbourButtonUnderABigOrbsBandStaysClickableSquare()
	{
		neighbourButtonStaysClickable(OrbLook.SQUARE);
	}

	/**
	 * I1 must not undo second review m3: in Square, the HP band over a real other interface (an inventory item) still
	 * counts as covered: veiled (hover level 3), the press swallowed, and one chat note names the hitpoints orb.
	 */
	@Test
	public void i1BandOverAnotherInterfaceIsStillCovered()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "look", OrbLook.SQUARE, "size_HP", 200));
		List<String> chat = captureChat(g);
		for (int i = 0; i < 30; i++)
		{
			g.frame();
		}
		GameToScreen.Frame f = g.frame();
		Rectangle hp = f.canvas.get(Orb.HP);
		int x = hp.x - 4;
		int y = (int) hp.getCenterY();
		g.mouseAt(x, y, InterfaceID.Inventory.ITEMS);
		assertEquals(3, g.plugin.hoverLevel(Orb.HP));
		assertTrue(g.plugin.clickGuard().mousePressed(press(x, y)).isConsumed());
		g.plugin.clickGuard().mouseReleased(release(x, y));
		g.runQueued();
		g.frame();
		assertEquals(1, chat.size());
		assertTrue(chat.get(0), chat.get(0).contains("the hitpoints orb is under another interface"));
		g.shutDown();
	}

	private static Object field(Object owner, Class<?> type, String name) throws ReflectiveOperationException
	{
		java.lang.reflect.Field f = type.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(owner);
	}

	private static void setField(Object owner, Class<?> type, String name, Object value) throws ReflectiveOperationException
	{
		java.lang.reflect.Field f = type.getDeclaredField(name);
		f.setAccessible(true);
		f.set(owner, value);
	}

	/**
	 * m1: a scene load (LOADING) keeps the once-per-login state: the covered notes already given, the flick trainer's
	 * combo and the metronome's armed sounds. A hop clears them.
	 */
	@Test
	@SuppressWarnings("unchecked")
	public void m1SceneLoadKeepsTheOncePerLoginState() throws ReflectiveOperationException
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		try
		{
			java.util.Set<Orb> noted = (java.util.Set<Orb>) field(g.plugin, SuperOrbsPlugin.class, "coveredNoted");
			Object trainer = field(g.plugin, SuperOrbsPlugin.class, "flickTrainer");
			Object metronome = field(g.plugin, SuperOrbsPlugin.class, "metronome");
			noted.add(Orb.HP);
			setField(trainer, trainer.getClass(), "combo", 5);
			setField(metronome, metronome.getClass(), "tickArmed", true);
			g.gameState(net.runelite.api.GameState.LOADING);
			g.gameState(net.runelite.api.GameState.LOGGED_IN);
			assertTrue("covered note kept over a scene load", noted.contains(Orb.HP));
			assertEquals("flick combo kept over a scene load", 5, ((com.superorbs.prayer.FlickTrainer) trainer).combo());
			assertEquals("metronome stays armed over a scene load", true, field(metronome, metronome.getClass(), "tickArmed"));
			g.gameState(net.runelite.api.GameState.HOPPING);
			g.gameState(net.runelite.api.GameState.LOGGED_IN);
			assertFalse("a hop forgets the covered notes", noted.contains(Orb.HP));
			assertEquals("a hop resets the combo", 0, ((com.superorbs.prayer.FlickTrainer) trainer).combo());
			assertEquals("a hop disarms the metronome", false, field(metronome, metronome.getClass(), "tickArmed"));
		}
		finally
		{
			g.shutDown();
		}
	}

	/**
	 * m9: a ring the dry run drops for good (here Run, next to a stuck 200 % prayer ring) leaves a line in the bug
	 * report. The stuck state is forced the only way known: positioning switched on after the first frames.
	 */
	@Test
	public void m9ARingDroppedByTheDryRunIsInTheBugReport()
	{
		Failsafe.resetLog();
		GameToScreen g = new GameToScreen(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "size_PRAYER", 200));
		try
		{
			g.positionOverlays = true;
			GameToScreen.Frame f = null;
			for (int i = 0; i < 40; i++)
			{
				f = g.frame();
			}
			// the big prayer ring has no room by the minimap (which ring gives way depends on the exact spots)
			Orb dropped = null;
			for (Orb o : new Orb[]{Orb.PRAYER, Orb.RUN})
			{
				if (!f.drawn(o))
				{
					dropped = o;
				}
			}
			assertNotNull("the scenario drops a ring " + f.canvas, dropped);
			assertTrue("the game's orb is visible", f.gameOrbVisible(dropped));
			String name = dropped + ": ";
			assertTrue(Failsafe.recentWarnings().toString(),
				Failsafe.recentWarnings().stream().anyMatch(l -> l.startsWith(name)));
		}
		finally
		{
			g.shutDown();
		}
	}

	private static GameToScreen bigFrames(Object... kv)
	{
		return new GameToScreen(Cfg.preset(Preset.MINIMAL, kv), x ->
		{
			x.positionOverlays = true;
			x.frameImageWidth = 1000;
			x.frameImageHeight = 300;
		});
	}

	/** m2: the covered veil dims the orb but never the number: the number's pixels are the same as when uncovered. */
	@Test
	public void m2TheCoveredVeilLeavesTheNumberReadable()
	{
		Object[] cfg = {"groupOrbs", false, "look", OrbLook.SQUARE, "size_HP", 200};
		Object[] noNumber = {"groupOrbs", false, "look", OrbLook.SQUARE, "size_HP", 200, "showNumber_HP", false};
		GameToScreen g = bigFrames(cfg);
		GameToScreen blank = bigFrames(noNumber);
		try
		{
			GameToScreen.Frame f = null;
			GameToScreen.Frame b = null;
			for (int i = 0; i < 30; i++)
			{
				f = g.frame();
				b = blank.frame();
			}
			Rectangle hp = f.canvas.get(Orb.HP);
			assertEquals("same spot with and without the number", hp, b.canvas.get(Orb.HP));
			java.util.List<int[]> number = new ArrayList<>();
			for (int y = hp.y; y < hp.y + hp.height; y++)
			{
				for (int x = hp.x; x < hp.x + hp.width; x++)
				{
					if (f.img.getRGB(x, y) != b.img.getRGB(x, y))
					{
						number.add(new int[] {x, y, f.img.getRGB(x, y)});
					}
				}
			}
			assertTrue("the number has pixels", number.size() > 20);
			g.mouseAt(hp.x - 4, (int) hp.getCenterY(), InterfaceID.Inventory.ITEMS);
			assertEquals(3, g.plugin.hoverLevel(Orb.HP));
			GameToScreen.Frame covered = g.frame();
			int veiled = 0;
			int same = 0;
			for (int y = hp.y; y < hp.y + hp.height; y++)
			{
				for (int x = hp.x; x < hp.x + hp.width; x++)
				{
					veiled += covered.img.getRGB(x, y) != f.img.getRGB(x, y) ? 1 : 0;
				}
			}
			for (int[] p : number)
			{
				same += covered.img.getRGB(p[0], p[1]) == p[2] ? 1 : 0;
			}
			assertTrue("the ring is veiled", veiled > hp.width * hp.height / 4);
			assertEquals("every number pixel unchanged under the veil", number.size(), same);
		}
		finally
		{
			g.shutDown();
			blank.shutDown();
		}
	}

	/**
	 * O2: the see-through walk is cached per box, so a child the game adds under an orb box is picked up after the
	 * orb script that made it, and handing the orb back restores it.
	 */
	@Test
	public void o2AChildTheGameAddsAfterAnOrbScriptIsMadeSeeThroughToo()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL));
		try
		{
			for (int i = 0; i < 5; i++)
			{
				g.frame();
			}
			com.superorbs.nativeorbs.Fake[] hp = g.gameOrb(Orb.HP);
			assertEquals("the box is see-through under our ring", 255, hp[0].opacity);
			com.superorbs.nativeorbs.Fake extra = new com.superorbs.nativeorbs.Fake(hp[0], hp[0].canvasX(), hp[0].canvasY(), 10, 10);
			hp[0].children = new net.runelite.api.widgets.Widget[] {hp[1].w, hp[2].w, extra.w};
			g.plugin.onScriptPostFired(new net.runelite.api.events.ScriptPostFired(446));
			GameToScreen.Frame f = g.frame();
			assertTrue(f.drawn(Orb.HP));
			assertEquals("the new child is see-through too", 255, extra.opacity);
			g.configChanged("orbEnabled_HP", "false");
			g.written.put("orbEnabled_HP", false);
			for (int i = 0; i < 3; i++)
			{
				g.frame();
			}
		}
		finally
		{
			g.shutDown();
		}
	}
}
