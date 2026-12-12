package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import net.runelite.api.MenuAction;
import net.runelite.api.gameval.InterfaceID;
import org.junit.Test;

/**
 * Astra review 2: the click guard pairs the pointer with the menu the game built for that pointer (after the menu is
 * rebuilt and sorted, not at ClientTick), and the actual clicked action is checked again before an action of another
 * interface hidden under a ring goes through.
 */
public class AstraClickMenuTest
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

	private static GameToScreen settled()
	{
		GameToScreen g = GameToScreen.positioned(Cfg.preset(Preset.MINIMAL, "groupOrbs", false, "look", OrbLook.SQUARE, "size_HP", 200));
		g.hpButtonShown(true); // the Cure button shows, so the middle of the HP ring is the game's click
		for (int i = 0; i < 30; i++)
		{
			g.frame();
		}
		return g;
	}

	/** From an inventory slot onto a clear ring: the old item entry never swallows the ring's own click. */
	@Test
	public void movingOntoAClearRingIsNotSwallowedByTheOldMenu()
	{
		GameToScreen g = settled();
		List<String> chat = captureChat(g);
		Rectangle hp = g.frame().canvas.get(Orb.HP);
		int x = (int) hp.getCenterX();
		int y = (int) hp.getCenterY();
		g.mouseAt(5, 5, InterfaceID.Inventory.ITEMS);
		g.mouseAt(x, y, InterfaceID.Orbs.HEALTHBUTTON);
		assertEquals("live, not veiled", 2, g.plugin.hoverLevel(Orb.HP));
		assertFalse("the ring's own click goes through", g.plugin.clickGuard().mousePressed(press(x, y)).isConsumed());
		assertFalse(g.plugin.clickGuard().mouseReleased(release(x, y)).isConsumed());
		g.runQueued();
		assertEquals(List.of(), chat);
		g.shutDown();
	}

	/** From the clear ring onto a band over an item: the item's action, not the ring's, is under the pointer now. */
	@Test
	public void movingOntoACoveredBandIsSwallowedAtOnce()
	{
		GameToScreen g = settled();
		Rectangle hp = g.frame().canvas.get(Orb.HP);
		int x = hp.x - 4;
		int y = (int) hp.getCenterY();
		g.mouseAt((int) hp.getCenterX(), y, InterfaceID.Orbs.HEALTHBUTTON);
		g.mouseAt(x, y, InterfaceID.Inventory.ITEMS);
		assertEquals("veiled", 3, g.plugin.hoverLevel(Orb.HP));
		assertTrue(g.plugin.clickGuard().mousePressed(press(x, y)).isConsumed());
		g.plugin.clickGuard().mouseReleased(release(x, y));
		g.shutDown();
	}

	/**
	 * Whatever the guard last saw, the clicked action decides: another interface's widget action from a left press on a
	 * ring is dropped (with the note); the orb's own action, a menu choice or an action with no fresh press is not.
	 */
	@Test
	public void theClickedActionIsCheckedAgain()
	{
		GameToScreen g = settled();
		List<String> chat = captureChat(g);
		Rectangle hp = g.frame().canvas.get(Orb.HP);
		int x = (int) hp.getCenterX();
		int y = (int) hp.getCenterY();
		g.mouseAt(x, y, InterfaceID.Orbs.HEALTHBUTTON);
		assertFalse(g.plugin.clickGuard().mousePressed(press(x, y)).isConsumed());
		g.plugin.clickGuard().mouseReleased(release(x, y));
		g.clientTick();
		assertTrue("an item action hidden under the ring is dropped",
			g.click(InterfaceID.Inventory.ITEMS, MenuAction.CC_OP).isConsumed());
		g.runQueued();
		assertEquals(1, chat.size());

		// an item's action runs on the release: a press held for a while is still checked
		g.plugin.clickGuard().mousePressed(press(x, y));
		for (int i = 0; i < 10; i++)
		{
			g.clientTick();
		}
		g.plugin.clickGuard().mouseReleased(release(x, y));
		g.clientTick();
		assertTrue("a held click's item action is dropped too",
			g.click(InterfaceID.Inventory.ITEMS, MenuAction.CC_OP).isConsumed());

		g.plugin.clickGuard().mousePressed(press(x, y));
		g.plugin.clickGuard().mouseReleased(release(x, y));
		g.clientTick();
		assertFalse("the orb's own action", g.click(InterfaceID.Orbs.HEALTHBUTTON, MenuAction.CC_OP).isConsumed());

		g.plugin.clickGuard().mousePressed(press(x, y));
		g.plugin.clickGuard().mouseReleased(release(x, y));
		g.clientTick();
		g.clientTick();
		g.clientTick();
		assertFalse("no fresh press: not a left click on the ring",
			g.click(InterfaceID.Inventory.ITEMS, MenuAction.CC_OP).isConsumed());

		g.plugin.clickGuard().mousePressed(press(5, 5));
		g.plugin.clickGuard().mouseReleased(release(5, 5));
		g.clientTick();
		assertFalse("a press away from the rings", g.click(InterfaceID.Inventory.ITEMS, MenuAction.CC_OP).isConsumed());

		g.menuOpen(true);
		g.plugin.clickGuard().mousePressed(press(x, y));
		g.clientTick();
		assertFalse("a choice from an open menu", g.click(InterfaceID.Inventory.ITEMS, MenuAction.CC_OP).isConsumed());
		g.menuOpen(false);
		g.shutDown();
	}

	/**
	 * Review 2, item 3 (Astra A1): the menu can change between the hover and the press (the game's orb button moved,
	 * an interface closed). A left press that landed on a ring's face never walks or acts on the scene behind it; an
	 * explicit choice from the right-click menu still goes through.
	 */
	@Test
	public void aLeftPressOnAFaceNeverReachesTheWorld()
	{
		GameToScreen g = settled();
		Rectangle hp = g.frame().canvas.get(Orb.HP);
		int x = (int) hp.getCenterX();
		int y = (int) hp.getCenterY();
		g.mouseAt(x, y, InterfaceID.Orbs.HEALTHBUTTON);
		assertFalse(g.plugin.clickGuard().mousePressed(press(x, y)).isConsumed());
		g.plugin.clickGuard().mouseReleased(release(x, y));
		g.clientTick();
		assertTrue("Walk here from a press on the face", g.click(0, MenuAction.WALK).isConsumed());

		g.plugin.clickGuard().mousePressed(press(x, y));
		g.plugin.clickGuard().mouseReleased(release(x, y));
		g.clientTick();
		assertTrue("a scene action from a press on the face", g.click(52, MenuAction.GAME_OBJECT_FIRST_OPTION).isConsumed());

		g.menuOpen(true);
		g.plugin.clickGuard().mousePressed(press(x, y));
		g.clientTick();
		assertFalse("Walk here chosen from the open menu", g.click(0, MenuAction.WALK).isConsumed());
		g.menuOpen(false);

		g.plugin.clickGuard().mousePressed(press(5, 5));
		g.plugin.clickGuard().mouseReleased(release(5, 5));
		g.clientTick();
		assertFalse("a press away from the rings walks", g.click(0, MenuAction.WALK).isConsumed());
		g.shutDown();
	}
}
