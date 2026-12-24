package com.superorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.data.SpecCosts;
import com.superorbs.nativeorbs.ClickGuard;
import com.superorbs.render.OrbShape;
import com.superorbs.timer.PrayerDrain;
import java.awt.Canvas;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.OptionalInt;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import org.junit.Test;

/** Fixes from the final pre-release review (2026-12-08). */
public class FinalReview2Test
{
	private static final Canvas SOURCE = new Canvas();

	private static MenuEntry entry(MenuAction type, int param1)
	{
		MenuEntry e = mock(MenuEntry.class);
		when(e.getType()).thenReturn(type);
		when(e.getParam1()).thenReturn(param1);
		return e;
	}

	/** I1: the left click goes to another interface only for a widget entry that is not the orb's own button. */
	@Test
	public void leftClickOnAnotherInterfaceIsRecognised()
	{
		int inventory = (149 << 16) | 0;
		int orbButton = (160 << 16) | 20;
		java.util.function.IntPredicate own = id -> id == orbButton;
		assertTrue(SuperOrbsPlugin.leftClickIsAnotherInterface(new MenuEntry[] {entry(MenuAction.CC_OP, inventory)}, own));
		assertTrue(SuperOrbsPlugin.leftClickIsAnotherInterface(new MenuEntry[] {entry(MenuAction.WIDGET_TARGET, inventory)}, own));
		assertFalse("the orb's own option", SuperOrbsPlugin.leftClickIsAnotherInterface(
			new MenuEntry[] {entry(MenuAction.CC_OP, inventory), entry(MenuAction.CC_OP, orbButton)}, own));
		assertFalse("walking is the guard's job", SuperOrbsPlugin.leftClickIsAnotherInterface(
			new MenuEntry[] {entry(MenuAction.WALK, 0)}, own));
		assertFalse("another plugin's entry", SuperOrbsPlugin.leftClickIsAnotherInterface(
			new MenuEntry[] {entry(MenuAction.RUNELITE, inventory)}, own));
		assertFalse("a ground item (scene coordinates, no widget)", SuperOrbsPlugin.leftClickIsAnotherInterface(
			new MenuEntry[] {entry(MenuAction.GROUND_ITEM_THIRD_OPTION, 52)}, own));
		assertFalse(SuperOrbsPlugin.leftClickIsAnotherInterface(new MenuEntry[0], own));
	}

	/** I1: a press on a covered ring face is swallowed (with its release); elsewhere nothing changes. */
	@Test
	public void aPressOnACoveredRingDoesNothing()
	{
		Client client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		ClickGuard guard = new ClickGuard(client);
		Rectangle face = new Rectangle(100, 100, 40, 40);
		guard.covered(java.util.Map.of(com.superorbs.model.Orb.PRAYER, face), OrbShape.CIRCLE);
		MouseEvent press = new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, 0, 120, 120, 1, false, MouseEvent.BUTTON1);
		assertTrue(guard.mousePressed(press).isConsumed());
		MouseEvent release = new MouseEvent(SOURCE, MouseEvent.MOUSE_RELEASED, 0, 0, 120, 120, 1, false, MouseEvent.BUTTON1);
		assertTrue(guard.mouseReleased(release).isConsumed());
		MouseEvent away = new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, 0, 300, 300, 1, false, MouseEvent.BUTTON1);
		assertFalse(guard.mousePressed(away).isConsumed());
		MouseEvent right = new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, 0, 120, 120, 1, false, MouseEvent.BUTTON3);
		assertFalse("right click still opens the menu", guard.mousePressed(right).isConsumed());
		when(client.isMenuOpen()).thenReturn(true);
		MouseEvent onMenu = new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, 0, 120, 120, 1, false, MouseEvent.BUTTON1);
		assertFalse("a menu click is the game's", guard.mousePressed(onMenu).isConsumed());
		when(client.isMenuOpen()).thenReturn(false);
		guard.covered(java.util.Map.of(), OrbShape.CIRCLE);
		MouseEvent uncovered = new MouseEvent(SOURCE, MouseEvent.MOUSE_PRESSED, 0, 0, 120, 120, 1, false, MouseEvent.BUTTON1);
		assertFalse(guard.mousePressed(uncovered).isConsumed());
	}

	/** M3: with a prayer bonus the countdown is never later than the server, from any hidden starting counter. */
	@Test
	public void prayerCountdownIsNeverLateWithABonus()
	{
		for (int bonus : new int[] {0, 20, 45})
		{
			int r = 60 + 2 * bonus;
			for (int e : new int[] {3, 12, 24})
			{
				for (int start = 0; start <= r; start++)
				{
					PrayerDrain d = new PrayerDrain();
					int points = 1000;
					int c = start;
					d.tick(e, bonus, points);
					for (int t = 0; t < 400; t++)
					{
						c += e;
						if (c > r)
						{
							points--;
							c -= r;
						}
						d.tick(e, bonus, points);
						OptionalInt shown = d.ticksToNextPoint(e);
						if (shown.isPresent())
						{
							int actual = (r - c) / e + 1;
							assertTrue("bonus " + bonus + " e " + e + " start " + start + " tick " + t + ": shown "
								+ shown.getAsInt() + " > actual " + actual, shown.getAsInt() <= actual);
						}
					}
				}
			}
		}
	}

	/** M5: a weapon read while the special-attack list was not loaded stays unknown and is asked again. */
	@Test
	public void specListNotLoadedLeavesTheWeaponUnknown()
	{
		Client client = mock(Client.class);
		SpecCosts costs = new SpecCosts();
		assertTrue(costs.known(-1));
		costs.value(client, 4151);
		assertFalse(costs.known(4151));
		net.runelite.api.EnumComposition list = mock(net.runelite.api.EnumComposition.class);
		when(list.getIntValue(4151)).thenReturn(500);
		when(client.getEnum(org.mockito.ArgumentMatchers.anyInt())).thenReturn(list);
		costs.value(client, 4151);
		assertTrue(costs.known(4151));
	}
}
