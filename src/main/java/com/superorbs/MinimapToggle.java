package com.superorbs;

import com.superorbs.render.OrbShape;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.util.Collection;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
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
import net.runelite.client.util.HotkeyListener;

/**
 * Compact Orbs parity: show or hide the game minimap with a hotkey and with a right-click entry on the orb rings. Both
 * only call {@code flip}, which flips the "Hide minimap" setting (so it syncs and survives restarts).
 *
 * <p>The idea (a hotkey plus a "toggle" entry with a click handler) follows Compact Orbs (BSD-2, copyright (c) 2025
 * cue / its-cue): {@code CompactOrbsPlugin.keyPressed}, {@code CompactOrbsManager.addCustomMenuEntries}. The typing
 * guard follows RuneLite's Key Remapping plugin (BSD-2, Copyright (c) 2018 Abex, Adam and RuneLite contributors; Key Remapping plugin header: "Adam, Abexlry and RuneLite contributors"): {@code chatboxFocused} and
 * {@code isDialogOpen} (focused input field, chat-box dialog, world map search) and its "Press Enter to Chat..." lock.
 */
public class MinimapToggle
{
	/** Owner 2026-12-12 ("easily unhidable for others"): the entries say what they do. */
	static final String SHOW = "Show minimap";
	static final String HIDE = "Hide minimap";
	static final String SHOW_WORLD_MAP = "Show world map orb";
	/**
	 * Owner live 2026-12-12 ("when I click hide on the XP orb it doesn't hide"): the game's own Hide there hides the XP
	 * drops. Our entries on the XP orb and the world map orb (ours or the game's) hide the orb itself; the compass
	 * and the rings offer the Show entries while one is hidden.
	 */
	static final String HIDE_WORLD_MAP = "Hide world map orb";
	static final String HIDE_XP = "Hide XP orb";
	static final String SHOW_XP = "Show XP orb";
	private BooleanSupplier minimapHidden = () -> false;
	private BooleanSupplier worldMapHidden = () -> false;
	private Runnable showWorldMap = () -> { };
	private Runnable hideWorldMap = () -> { };
	private Supplier<Collection<Rectangle>> worldMapAreas = java.util.Collections::emptyList;
	private BooleanSupplier xpHidden = () -> false;
	private java.util.function.Consumer<Boolean> setXpHidden = b -> { };
	private Supplier<Collection<Rectangle>> xpAreas = java.util.Collections::emptyList;

	/** Whether the minimap is hidden now: the entry reads "Show minimap", else "Hide minimap". */
	public void minimapHidden(BooleanSupplier hidden)
	{
		minimapHidden = hidden;
	}

	/** While the world map orb is hidden, a "Show world map orb" entry runs {@code show}. */
	public void worldMapOrb(BooleanSupplier hidden, Runnable show)
	{
		worldMapHidden = hidden;
		showWorldMap = show;
	}
	/** "Hide world map orb" on the world map orb: {@code areas} are its face and the game's globe where shown. */
	public void hideWorldMap(Runnable hide, Supplier<Collection<Rectangle>> areas)
	{
		hideWorldMap = hide;
		worldMapAreas = areas;
	}

	/** "Hide XP orb" on the XP orb ({@code areas}: its face and the game's button), "Show XP orb" while hidden. */
	public void xpOrb(BooleanSupplier hidden, java.util.function.Consumer<Boolean> setHidden,
		Supplier<Collection<Rectangle>> areas)
	{
		xpHidden = hidden;
		setXpHidden = setHidden;
		xpAreas = areas;
	}

	private static final String PRESS_ENTER = "press enter to chat";

	private final Client client;
	private final ClientThread clientThread;
	private final BooleanSupplier menuEnabled;
	private final Supplier<Collection<Rectangle>> rings;
	private final Supplier<OrbShape> shape;
	private final Runnable flip;
	private final HotkeyListener hotkey;

	public MinimapToggle(Client client, ClientThread clientThread, Supplier<Keybind> key, BooleanSupplier menuEnabled,
		Supplier<Collection<Rectangle>> rings, Runnable flip)
	{
		this(client, clientThread, key, menuEnabled, rings, flip, () -> OrbShape.CIRCLE);
	}

	public MinimapToggle(Client client, ClientThread clientThread, Supplier<Keybind> key, BooleanSupplier menuEnabled,
		Supplier<Collection<Rectangle>> rings, Runnable flip, Supplier<OrbShape> shape)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.menuEnabled = menuEnabled;
		this.rings = rings;
		this.shape = shape;
		this.flip = flip;
		this.key = key;
		this.hotkey = new HotkeyListener(key)
		{
			@Override
			public void keyPressed(KeyEvent e)
			{
				// text is being entered: the listener never sees the key (so it is neither used nor consumed)
				if (!key.get().matches(e))
				{
					return;
				}
				Sample now = sampled;
				Boolean typingNow = now == null ? null : now.typing;
				Boolean lockedNow = now == null ? null : now.locked;
				// Fable review m7: no sample yet (before the first client tick, or the last one failed) counts as
				// typing: the key is left alone rather than reading widgets here on the AWT thread
				if (typingNow == null || lockedNow == null || typingNow || (plainPrintable(e) && !lockedNow))
				{
					return;
				}
				super.keyPressed(e);
			}

			@Override
			public void hotkeyPressed()
			{
				onHotkey();
			}
		};
	}

	/** M10: what the key handler (AWT thread) reads, one pair from one client tick; sampled on the client thread. */
	private static final class Sample
	{
		final boolean typing;
		final boolean locked;

		Sample(boolean typing, boolean locked)
		{
			this.typing = typing;
			this.locked = locked;
		}
	}

	private volatile Sample sampled;
	private final Supplier<Keybind> key;

	/**
	 * Client thread, every client tick: reads the widgets and varcs where they belong. Review 2, item 8: nothing while
	 * no key is bound (the default), and the pair is published together so the key handler never mixes two ticks.
	 */
	public void sample()
	{
		try
		{
			Keybind k = key.get();
			if (k == null || Keybind.NOT_SET.equals(k))
			{
				sampled = null;
				return;
			}
			sampled = new Sample(typing(), chatLocked());
		}
		catch (RuntimeException e)
		{
			sampled = null;
		}
	}

	public HotkeyListener hotkey()
	{
		return hotkey;
	}

	/** Key pressed (AWT thread): the flip happens on the client thread. */
	void onHotkey()
	{
		if (clientThread != null)
		{
			clientThread.invokeLater(flip);
		}
		else
		{
			flip.run();
		}
	}

	/** An unmodified letter, digit, symbol or space: the kind of key that starts a chat message. */
	static boolean plainPrintable(KeyEvent e)
	{
		char c = e.getKeyChar();
		return c != KeyEvent.CHAR_UNDEFINED && !Character.isISOControl(c)
			&& !e.isControlDown() && !e.isAltDown() && !e.isMetaDown();
	}

	/** Key Remapping's lock is on and showing "Press Enter to Chat...": plain keys are free for hotkeys. */
	boolean chatLocked()
	{
		Widget input = client.getWidget(InterfaceID.Chatbox.INPUT);
		String text = input == null ? null : input.getText();
		return text != null && text.toLowerCase(java.util.Locale.ROOT).contains(PRESS_ENTER);
	}

	/** True while text is being entered somewhere (the key belongs to the text). */
	boolean typing()
	{
		if (client.getFocusedInputFieldWidget() != null)
		{
			return true;
		}
		// text already in the chat line
		String line = client.getVarcStrValue(VarClientID.CHATINPUT);
		if (line != null && !line.isEmpty())
		{
			return true;
		}
		// a chat-box dialog (bank / GE search, Enter amount, names ...), as Key Remapping's isDialogOpen
		if (selfHidden(InterfaceID.Chatbox.MES_LAYER_HIDE) || selfHidden(InterfaceID.Chatbox.CHATDISPLAY)
			|| shown(InterfaceID.BankpinKeypad.UNIVERSE))
		{
			return true;
		}
		// report abuse and the display-name box, as Key Remapping's chatboxFocused
		if (client.getWidget(InterfaceID.Reportabuse.UNIVERSE) != null
			|| (client.getWidget(InterfaceID.DisplaynameMenu.ENTERNAME) != null
			&& client.getVarcIntValue(VarClientID.DISPLAYNAME_INPUT_LISTENING) == 1))
		{
			return true;
		}
		// world map search box
		return client.getWidget(InterfaceID.Worldmap.MAPLIST_DISPLAY) != null
			&& client.getVarcIntValue(VarClientID.WORLDMAP_SEARCHING) == 1;
	}

	private boolean selfHidden(int id)
	{
		Widget w = client.getWidget(id);
		return w != null && w.isSelfHidden();
	}

	private boolean shown(int id)
	{
		Widget w = client.getWidget(id);
		return w != null && !w.isSelfHidden();
	}

	/** True while the mouse is over one of our drawn rings. */
	private boolean overRing()
	{
		Point m = client.getMouseCanvasPosition();
		if (m == null)
		{
			return false;
		}
		OrbShape drawnShape = shape.get();
		for (Rectangle r : rings.get())
		{
			if (drawnShape.containsPixel(r, m.getX(), m.getY(), r.width / 2.0))
			{
				return true;
			}
		}
		return false;
	}

	/** Adds the toggle after the game has made its left-click decision. */
	public void onMenuOpened()
	{
		// "Right-click Show/Hide minimap" is about the minimap entry; the XP and world map orbs' own Hide / Show
		// entries are there either way (owner live 2026-12-12: that setting off, his XP orb offered no Hide)
		boolean minimapEntry = menuEnabled.getAsBoolean();
		boolean onXp = over(xpAreas.get());
		boolean onWorldMap = over(worldMapAreas.get());
		if (!overRing() && !onXp && !onWorldMap)
		{
			return;
		}
		Menu menu = client.getMenu();
		if (worldMapHidden.getAsBoolean())
		{
			add(menu, SHOW_WORLD_MAP, showWorldMap);
		}
		else if (onWorldMap)
		{
			add(menu, HIDE_WORLD_MAP, hideWorldMap);
		}
		if (xpHidden.getAsBoolean())
		{
			add(menu, SHOW_XP, () -> setXpHidden.accept(false));
		}
		else if (onXp)
		{
			add(menu, HIDE_XP, () -> setXpHidden.accept(true));
		}
		if (minimapEntry)
		{
			add(menu, minimapHidden.getAsBoolean() ? SHOW : HIDE, flip);
		}
	}

	/** The mouse is inside one of these (a face or a game button). */
	private boolean over(Collection<Rectangle> areas)
	{
		Point m = client.getMouseCanvasPosition();
		if (m == null || areas == null)
		{
			return false;
		}
		for (Rectangle r : areas)
		{
			if (r != null && r.contains(m.getX(), m.getY()))
			{
				return true;
			}
		}
		return false;
	}

	private static void add(Menu menu, String option, Runnable action)
	{
		MenuEntry[] entries = menu.getMenuEntries();
		boolean minimapEntry = SHOW.equals(option) || HIDE.equals(option);
		for (MenuEntry entry : entries)
		{
			String o = entry.getOption();
			if (option.equals(o) || (minimapEntry && (SHOW.equals(o) || HIDE.equals(o))))
			{
				return;
			}
		}
		menu.createMenuEntry(entries.length > 1 && entries[0].getType() == MenuAction.CANCEL ? 1 : 0)
			.setOption(option)
			.setTarget("")
			.setType(MenuAction.RUNELITE)
			.onClick(c -> action.run());
	}
}
