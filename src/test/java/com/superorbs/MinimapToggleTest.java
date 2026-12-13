package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.util.Collections;
import java.util.function.Consumer;
import javax.swing.JPanel;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Point;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.Keybind;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

public class MinimapToggleTest
{
	private Client client;
	private Menu menu;
	private MenuEntry created;
	private int flips;
	private boolean menuOn;
	private int keyCode;
	private int mods;
	private MinimapToggle t;

	@Before
	public void setUp()
	{
		client = mock(Client.class);
		menu = mock(Menu.class);
		created = mock(MenuEntry.class, RETURNS_SELF);
		when(client.getMenu()).thenReturn(menu);
		when(menu.getMenuEntries()).thenReturn(new MenuEntry[0]);
		when(menu.createMenuEntry(anyInt())).thenReturn(created);
		ClientThread ct = mock(ClientThread.class);
		org.mockito.Mockito.doAnswer(i ->
		{
			((Runnable) i.getArgument(0)).run();
			return null;
		}).when(ct).invokeLater(any(Runnable.class));
		menuOn = true;
		keyCode = KeyEvent.VK_F9;
		mods = 0;
		t = new MinimapToggle(client, ct, () -> new Keybind(keyCode, mods), () -> menuOn,
			() -> Collections.singletonList(new Rectangle(100, 100, 32, 32)), () -> flips++);
	}

	private static KeyEvent key(int id, int code, char c, int modsEx)
	{
		// a synthetic KeyEvent has no extended key code (the real ones do): supply it
		return new KeyEvent(new JPanel(), id, 0, modsEx, code, c)
		{
			@Override
			public int getExtendedKeyCode()
			{
				return code;
			}
		};
	}

	/** Press and release; returns the pressed event so a test can ask whether it was consumed. */
	private KeyEvent press(int code, char c, int modsEx)
	{
		KeyEvent down = key(KeyEvent.KEY_PRESSED, code, c, modsEx);
		t.sample(); // a client tick reads the typing state before the key arrives (Fable review m7)
		t.hotkey().keyPressed(down);
		t.hotkey().keyReleased(key(KeyEvent.KEY_RELEASED, code, c, modsEx));
		return down;
	}

	private KeyEvent pressF9()
	{
		return press(KeyEvent.VK_F9, KeyEvent.CHAR_UNDEFINED, 0);
	}

	private KeyEvent pressLetter()
	{
		keyCode = KeyEvent.VK_K;
		return press(KeyEvent.VK_K, 'k', 0);
	}

	private Widget widget(int id, boolean selfHidden, String text)
	{
		Widget w = mock(Widget.class);
		when(w.isSelfHidden()).thenReturn(selfHidden);
		when(w.getText()).thenReturn(text);
		when(client.getWidget(id)).thenReturn(w);
		return w;
	}

	@Test
	public void functionKeyFlipsTheSettingAndIsConsumed()
	{
		KeyEvent e = pressF9();
		assertEquals(1, flips);
		assertTrue(e.isConsumed());
	}

	@Test
	public void otherKeyDoesNothing()
	{
		press(KeyEvent.VK_F8, KeyEvent.CHAR_UNDEFINED, 0);
		assertEquals(0, flips);
	}

	@Test
	public void chatLineWithTextNeitherFlipsNorEatsTheKey()
	{
		when(client.getVarcStrValue(VarClientID.CHATINPUT)).thenReturn("hello");
		KeyEvent e = pressF9();
		assertEquals(0, flips);
		assertFalse(e.isConsumed());
		KeyEvent letter = pressLetter();
		assertEquals(0, flips);
		assertFalse(letter.isConsumed());
	}

	@Test
	public void plainLetterWithAnEmptyChatLinePassesThroughUntouched()
	{
		KeyEvent e = pressLetter();
		assertEquals(0, flips);
		assertFalse("the letter must reach the chat", e.isConsumed());
	}

	@Test
	public void plainLetterFiresOnlyWhileKeyRemappingsLockShows()
	{
		widget(InterfaceID.Chatbox.INPUT, false, "<col=0000ff>Bob</col>: Press Enter to Chat...");
		KeyEvent e = pressLetter();
		assertEquals(1, flips);
		assertTrue(e.isConsumed());
	}

	@Test
	public void letterWithCtrlOrAltFiresWithoutTheLock()
	{
		keyCode = KeyEvent.VK_K;
		mods = java.awt.event.InputEvent.CTRL_DOWN_MASK;
		press(KeyEvent.VK_K, (char) 11, java.awt.event.InputEvent.CTRL_DOWN_MASK);
		assertEquals(1, flips);
	}

	@Test
	public void digitWithAltFiresWithoutTheLock()
	{
		keyCode = KeyEvent.VK_5;
		mods = java.awt.event.InputEvent.ALT_DOWN_MASK;
		press(KeyEvent.VK_5, '5', java.awt.event.InputEvent.ALT_DOWN_MASK);
		assertEquals(1, flips);
	}

	@Test
	public void chatBoxDialogOpenNeitherFlipsNorEatsTheKey()
	{
		widget(InterfaceID.Chatbox.MES_LAYER_HIDE, true, null);
		KeyEvent e = pressF9();
		assertEquals(0, flips);
		assertFalse(e.isConsumed());
	}

	@Test
	public void chatDisplayHiddenCountsAsADialogToo()
	{
		widget(InterfaceID.Chatbox.CHATDISPLAY, true, null);
		KeyEvent e = pressF9();
		assertEquals(0, flips);
		assertFalse(e.isConsumed());
	}

	@Test
	public void bankPinKeypadOpenBlocks()
	{
		widget(InterfaceID.BankpinKeypad.UNIVERSE, false, null);
		pressF9();
		assertEquals(0, flips);
	}

	@Test
	public void worldMapSearchBlocks()
	{
		widget(InterfaceID.Worldmap.MAPLIST_DISPLAY, false, null);
		when(client.getVarcIntValue(VarClientID.WORLDMAP_SEARCHING)).thenReturn(1);
		KeyEvent e = pressF9();
		assertEquals(0, flips);
		assertFalse(e.isConsumed());
	}

	@Test
	public void worldMapOpenButNotSearchingStillFires()
	{
		widget(InterfaceID.Worldmap.MAPLIST_DISPLAY, false, null);
		pressF9();
		assertEquals(1, flips);
	}

	@Test
	public void ctrlPlusADigitFiresWithoutTheLock()
	{
		keyCode = KeyEvent.VK_5;
		mods = java.awt.event.InputEvent.CTRL_DOWN_MASK;
		press(KeyEvent.VK_5, '5', java.awt.event.InputEvent.CTRL_DOWN_MASK);
		assertEquals(1, flips);
	}

	@Test
	public void metaPlusADigitFiresWithoutTheLock()
	{
		keyCode = KeyEvent.VK_5;
		mods = java.awt.event.InputEvent.META_DOWN_MASK;
		press(KeyEvent.VK_5, '5', java.awt.event.InputEvent.META_DOWN_MASK);
		assertEquals(1, flips);
	}

	@Test
	public void reportAbuseOpenBlocks()
	{
		widget(InterfaceID.Reportabuse.UNIVERSE, false, null);
		pressF9();
		assertEquals(0, flips);
	}

	@Test
	public void displayNameInputBlocks()
	{
		widget(InterfaceID.DisplaynameMenu.ENTERNAME, false, null);
		when(client.getVarcIntValue(VarClientID.DISPLAYNAME_INPUT_LISTENING)).thenReturn(1);
		pressF9();
		assertEquals(0, flips);
	}

	@Test
	public void displayNameBoxOpenButNotListeningStillFires()
	{
		widget(InterfaceID.DisplaynameMenu.ENTERNAME, false, null);
		pressF9();
		assertEquals(1, flips);
	}

	@Test
	public void staleWorldMapSearchFlagWithTheMapClosedStillFires()
	{
		when(client.getVarcIntValue(VarClientID.WORLDMAP_SEARCHING)).thenReturn(1);
		pressF9();
		assertEquals(1, flips);
	}

	/** Fable review m7: before the first sample the key is ignored, and the AWT thread reads no widget itself. */
	@Test
	public void beforeAnySampleTheKeyIsIgnoredWithoutReadingWidgets()
	{
		KeyEvent down = key(KeyEvent.KEY_PRESSED, KeyEvent.VK_F9, KeyEvent.CHAR_UNDEFINED, 0);
		t.hotkey().keyPressed(down);
		t.hotkey().keyReleased(key(KeyEvent.KEY_RELEASED, KeyEvent.VK_F9, KeyEvent.CHAR_UNDEFINED, 0));
		assertEquals(0, flips);
		assertFalse(down.isConsumed());
		org.mockito.Mockito.verify(client, org.mockito.Mockito.never()).getWidget(anyInt());
		org.mockito.Mockito.verify(client, org.mockito.Mockito.never()).getVarcStrValue(anyInt());
		assertEquals("the next key after a tick works", 1, flipsAfterSample());
	}

	private int flipsAfterSample()
	{
		pressF9();
		return flips;
	}

	@Test
	public void anUnsetKeyDoesNotEvenLookAtTheClient()
	{
		keyCode = KeyEvent.VK_UNDEFINED;
		t = new MinimapToggle(client, null, () -> Keybind.NOT_SET, () -> true, Collections::emptyList, () -> flips++);
		t.hotkey().keyPressed(key(KeyEvent.KEY_PRESSED, KeyEvent.VK_F9, KeyEvent.CHAR_UNDEFINED, 0));
		org.mockito.Mockito.verifyNoInteractions(client);
	}

	@Test
	public void focusedInputFieldBlocks()
	{
		when(client.getFocusedInputFieldWidget()).thenReturn(mock(Widget.class));
		KeyEvent e = pressF9();
		assertEquals(0, flips);
		assertFalse(e.isConsumed());
	}

	@Test
	public void healthyChatBoxWithAllDialogPartsShownFires()
	{
		widget(InterfaceID.Chatbox.MES_LAYER_HIDE, false, null);
		widget(InterfaceID.Chatbox.CHATDISPLAY, false, null);
		pressF9();
		assertEquals(1, flips);
	}

	private void mouseAt(int x, int y)
	{
		when(client.getMouseCanvasPosition()).thenReturn(new Point(x, y));
	}

	private MenuEntry gameEntry(String option, MenuAction type)
	{
		MenuEntry e = mock(MenuEntry.class);
		when(e.getOption()).thenReturn(option);
		when(e.getType()).thenReturn(type);
		return e;
	}

	@Test
	public void menuEntryOverARingIsAddedAboveCancelAsARuneLiteEntryAndFlips()
	{
		MenuEntry c0 = gameEntry("Cancel", MenuAction.CANCEL);
		MenuEntry r0 = gameEntry("Toggle Run", MenuAction.CC_OP);
		when(menu.getMenuEntries()).thenReturn(new MenuEntry[] {c0, r0});
		mouseAt(110, 110);
		t.onMenuOpened();
		verify(menu).createMenuEntry(1);
		verify(created).setOption("Hide minimap");
		verify(created).setType(MenuAction.RUNELITE);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Consumer<MenuEntry>> click = ArgumentCaptor.forClass(Consumer.class);
		verify(created).onClick(click.capture());
		assertEquals(0, flips);
		click.getValue().accept(created);
		assertEquals(1, flips);
	}

	/** Owner 2026-12-12 ("easily unhidable for others"): the entry says what it does. */
	@Test
	public void theEntrySaysShowMinimapWhileItIsHidden()
	{
		boolean[] hidden = {true};
		t.minimapHidden(() -> hidden[0]);
		mouseAt(110, 110);
		t.onMenuOpened();
		verify(created).setOption("Show minimap");
	}

	@Test
	public void aHiddenWorldMapOrbGetsItsOwnShowEntry()
	{
		int[] shown = {0};
		boolean[] hidden = {true};
		t.worldMapOrb(() -> hidden[0], () -> shown[0]++);
		mouseAt(110, 110);
		t.onMenuOpened();
		verify(created).setOption("Show world map orb");
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Consumer<MenuEntry>> click = ArgumentCaptor.forClass(Consumer.class);
		verify(created, org.mockito.Mockito.atLeastOnce()).onClick(click.capture());
		for (Consumer<MenuEntry> c : click.getAllValues())
		{
			c.accept(created);
		}
		assertEquals("the world map orb entry shows it", 1, shown[0]);
		assertEquals("the minimap entry flips", 1, flips);
		// not hidden: no world map entry
		org.mockito.Mockito.clearInvocations(created, menu);
		hidden[0] = false;
		t.onMenuOpened();
		verify(created, never()).setOption("Show world map orb");
	}

	@Test
	public void noEntryAwayFromTheRings()
	{
		mouseAt(500, 500);
		t.onMenuOpened();
		verify(menu, never()).createMenuEntry(anyInt());
	}

	@Test
	public void noEntryInTheCornerOfTheRingsSquare()
	{
		// the ring is the 32 px disc at (100,100): its square's corner is the world, not the ring
		mouseAt(101, 101);
		t.onMenuOpened();
		verify(menu, never()).createMenuEntry(anyInt());
	}

	@Test
	public void noEntryWithoutAMousePosition()
	{
		t.onMenuOpened();
		verify(menu, never()).createMenuEntry(anyInt());
	}

	@Test
	public void noEntryWhenTheToggleIsOff()
	{
		menuOn = false;
		mouseAt(110, 110);
		t.onMenuOpened();
		verify(menu, never()).createMenuEntry(anyInt());
	}

	@Test
	public void entryAddedOncePerMenu()
	{
		MenuEntry already = mock(MenuEntry.class);
		when(already.getOption()).thenReturn("Hide minimap");
		when(menu.getMenuEntries()).thenReturn(new MenuEntry[] {already});
		mouseAt(110, 110);
		t.onMenuOpened();
		verify(menu, never()).createMenuEntry(anyInt());
	}


	/** Review 2, item 8: with no key bound (the default) the chat and input widgets are never read. */
	@Test
	public void anUnboundKeySamplesNothing()
	{
		keyCode = KeyEvent.VK_UNDEFINED;
		mods = 0;
		org.mockito.Mockito.clearInvocations(client);
		for (int i = 0; i < 5; i++)
		{
			t.sample();
		}
		verify(client, never()).getWidget(anyInt());
		verify(client, never()).getVarcStrValue(anyInt());
		verify(client, never()).getVarcIntValue(anyInt());
		verify(client, never()).getFocusedInputFieldWidget();
	}

	/** Review 3: a modifier-only key (Ctrl alone) has no key code in RuneLite's Keybind, but it is bound. */
	@Test
	public void aModifierOnlyKeyIsStillSampled()
	{
		keyCode = KeyEvent.VK_UNDEFINED;
		mods = java.awt.event.InputEvent.CTRL_DOWN_MASK;
		org.mockito.Mockito.clearInvocations(client);
		t.sample();
		verify(client, org.mockito.Mockito.atLeastOnce()).getWidget(anyInt());
	}
}
