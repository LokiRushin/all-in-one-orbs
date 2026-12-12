package com.superorbs.nativeorbs;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.render.OrbShape;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import org.junit.Test;

/** Astra review of f839e0b: the findings confirmed in the code, one test each. */
public class AstraReviewTest
{
	private static final java.awt.Component SOURCE = new java.awt.Canvas();

	private static MouseEvent mouse(int id, int x, int y)
	{
		return new MouseEvent(SOURCE, id, 0, MouseEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1);
	}

	/**
	 * Finding 7: a consumed press whose release is lost (focus lost mid-click) must not make the guard swallow the
	 * release of the next, unrelated press (an inventory drag would be left half done).
	 */
	@Test
	public void aLostReleaseDoesNotEatTheNextOne()
	{
		Client client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		ClickGuard guard = new ClickGuard(client);
		guard.covered(Map.of(Orb.PRAYER, new Rectangle(100, 100, 40, 40)), OrbShape.CIRCLE);
		assertTrue(guard.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, 120, 120)).isConsumed());
		// the release of that press never comes; the next press is elsewhere (the inventory)
		assertFalse(guard.mousePressed(mouse(MouseEvent.MOUSE_PRESSED, 400, 400)).isConsumed());
		assertFalse("the inventory drag's release reaches the game",
			guard.mouseReleased(mouse(MouseEvent.MOUSE_RELEASED, 420, 400)).isConsumed());
	}
}
