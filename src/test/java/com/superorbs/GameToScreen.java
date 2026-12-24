package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbBounds;
import com.superorbs.overlay.OrbStateSource;
import com.superorbs.render.OrbState;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Prayer;
import net.runelite.api.Skill;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.input.MouseManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import com.superorbs.nativeorbs.Fake;

/**
 * The end-to-end harness (wiring audit, section 6): a fake {@link Client} backed by maps, the REAL
 * {@link SuperOrbsPlugin} with a recording config proxy and the real overlays, a settable clock, and every frame
 * rendered into a {@link BufferedImage}. Nothing here builds a {@code Vitals} or an {@code OrbState} by hand: the game
 * state goes in, pixels (and widget calls, notifications) come out.
 *
 * Reliability hooks (spec section 0): every frame checks R1 (our number equals the game orb's own text, rounded as the
 * game rounds it); {@link #failState} / {@link #breakPainter} make our code throw for one orb (R2/R6, the fail-safe
 * itself is a later round); {@link Frame#gameOrbVisible} says whether the game's own orb is showing (R2).
 */
public final class GameToScreen
{
	/** A mock; during a long run (Fake.stubOnly) one that does not record its calls. */
	private static <T> T m(Class<T> c)
	{
		return Fake.stubOnly ? mock(c, org.mockito.Mockito.withSettings().stubOnly()) : mock(c);
	}

	public static final int W = 400;
	public static final int H = 200;

	// ---- the fake game ----
	public final Client client = mock(Client.class, org.mockito.Mockito.withSettings().stubOnly());
	public final Map<Skill, Integer> boosted = new HashMap<>();
	public final Map<Skill, Integer> real = new HashMap<>();
	public final Map<Integer, Integer> varps = new HashMap<>();
	public final Map<Integer, Integer> varbits = new HashMap<>();
	public final Map<Integer, Integer> varcs = new HashMap<>();
	public final Set<Prayer> prayers = EnumSet.noneOf(Prayer.class);
	public long tickCount;
	public long hitTick = Long.MIN_VALUE / 2;
	public boolean resized = true;
	public int canvasW = 1000;
	public int canvasH = 800;

	/** The window is resized: the game's interface root always covers the canvas. */
	public GameToScreen resizeCanvas(int w, int h)
	{
		canvasW = w;
		canvasH = h;
		root.width = w;
		root.height = h;
		return this;
	}
	public int energy = 10000;
	public boolean running;
	private final Map<Integer, Integer> specEnum = new HashMap<>();
	private int weapon = -1;
	private int shield = -1;
	private GameState state = GameState.LOGGED_IN;
	private final net.runelite.api.Player me = mock(net.runelite.api.Player.class, org.mockito.Mockito.withSettings().stubOnly());

	// ---- the plugin under test ----
	public final SuperOrbsPlugin plugin = new SuperOrbsPlugin();
	public final SuperOrbsConfig config;
	public final Set<String> reads = new HashSet<>();
	private final Map<Method, Object> answers = new HashMap<>();
	/** Only for a test whose config never changes (the budget test): reads cost no garbage. */
	public boolean cacheConfig;
	public final Notifier notifier = m(Notifier.class);
	/** What the plugin wrote into the settings (the hotkey / menu toggle, presets). */
	public final ConfigManager configManager = m(ConfigManager.class);
	/** Give every overlay the bounds the renderer would: its preferred location (needed where the spot matters). */
	public boolean positionOverlays;
	private Fake root;
	private Fake container;
	public final List<String> notifications = new ArrayList<>();
	/** Task 10: every client.playSoundEffect(id, volume) the plugin made, as {id, volume, time}. */
	public final List<long[]> sounds = new ArrayList<>();
	/** Task 10: where the prayer bar goes (the harness has no 3D scene); null = off screen. */
	public net.runelite.api.Point barAnchor = new net.runelite.api.Point(330, 170);
	private final Map<Orb, Fake[]> boxes = new EnumMap<>(Orb.class);
	private final Map<Orb, java.awt.Point> homes = new EnumMap<>(Orb.class);
	private final List<Overlay> overlays = new ArrayList<>();
	private final List<Runnable> queued = new ArrayList<>();
	private final Set<Orb> failing = EnumSet.noneOf(Orb.class);
	private final Set<Orb> brokenPainter = EnumSet.noneOf(Orb.class);
	private final Map<Orb, OrbState> lastState = new EnumMap<>(Orb.class);
	/** Every state our code produced for the screen, in order (read by the field-coverage guard). */
	public final List<OrbState> produced = new ArrayList<>();
	public final List<Frame> frames = new ArrayList<>();
	public long now = 100_000;
	/** Game time that passes in every frame (0 = time only moves when a test moves it). */
	public long msPerFrame;
	/** Set false for a scenario that deliberately compares texts itself. */
	public boolean checkR1 = true;
	/** False for long runs: frames and produced states are not kept (memory). */
	public boolean keep = true;

	/** Where the orb circle sits in the game's orb box; flipped by the click-box tests, restored after. */
	public static boolean circleOnTheRight = true; // kept for the old tests: the real button is not a circle any more
	/** The hitpoints click button shows (the Cure action while poisoned); hidden otherwise, as in the game. */
	public void hpButtonShown(boolean shown)
	{
		boxes.get(Orb.HP)[1].hidden = !shown;
	}

	/** The game's own click button of this orb is visible (Cure while poisoned, spec with a special, always for the rest). */
	public boolean buttonVisible(Orb o)
	{
		return !boxes.get(o)[1].hidden;
	}

	/** The spec button shows (the game hides it without a special). */
	public void specButtonShown(boolean shown)
	{
		boxes.get(Orb.SPEC)[1].hidden = !shown;
	}

	/** The game's sprites: each one a plain square whose colour is its id (so a box's icons can be read back). */
	public final net.runelite.client.game.SpriteManager spriteManager = spriteManager();

	private static net.runelite.client.game.SpriteManager spriteManager()
	{
		net.runelite.client.game.SpriteManager sm = mock(net.runelite.client.game.SpriteManager.class);
		// like RuneLite's SpriteManager: a loaded sprite is kept, so each id answers the same image
		Map<Integer, BufferedImage> loaded = new HashMap<>();
		when(sm.getSprite(anyInt(), anyInt())).thenAnswer(i -> loaded.computeIfAbsent(i.<Integer>getArgument(0), id ->
		{
			BufferedImage img = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
			java.awt.Graphics2D g = img.createGraphics();
			g.setColor(new java.awt.Color(0xFF000000 | id, true));
			g.fillRect(0, 0, 20, 20);
			g.dispose();
			return img;
		}));
		return sm;
	}

	/** Task 11: the hover box overlay (null outside a logged-in start). */
	public com.superorbs.overlay.OrbTooltips tooltips()
	{
		return (com.superorbs.overlay.OrbTooltips) get("tooltips");
	}

	/** The player presses a mouse button (the box watches presses; the click itself goes to the game as always). */
	public GameToScreen press()
	{
		java.awt.event.MouseEvent e = new java.awt.event.MouseEvent(new java.awt.Canvas(), java.awt.event.MouseEvent.MOUSE_PRESSED,
			0, 0, mouse == null ? 0 : mouse.getX(), mouse == null ? 0 : mouse.getY(), 1, false, java.awt.event.MouseEvent.BUTTON1);
		java.awt.event.MouseEvent back = tooltips().presses().mousePressed(e);
		assertTrue("a press is never consumed", back == e && !e.isConsumed());
		return this;
	}

	/** Where the harness mouse is (null before any move). */
	public java.awt.Point mouse()
	{
		return mouse == null ? null : new java.awt.Point(mouse.getX(), mouse.getY());
	}

	/**
	 * The mouse moves onto the middle of this orb's drawn ring (as of the last frame) with the game's own orb option as
	 * the left-click entry, and a client tick runs the plugin's hover test (fails loudly when the ring is not hovered);
	 * then one frame and the box's wait pass, so the next frame may show the box.
	 */
	public GameToScreen hoverOn(Orb o)
	{
		Frame last = frames.isEmpty() ? frame() : frames.get(frames.size() - 1);
		Rectangle r = last.canvas.get(o);
		assertTrue(o + " ring drawn, so it can be hovered", r != null);
		mouseAt((int) Math.round(r.getCenterX()), (int) Math.round(r.getCenterY()), ids(o)[1]);
		assertTrue(o + " ring hovered", plugin.hoverLevel(o) >= 1);
		// the mouse rests on it: the box's wait starts in this frame and is over by the next one
		frame();
		now += com.superorbs.overlay.OrbTooltips.DWELL_MS;
		return this;
	}

	/** The mouse at a canvas point, the game's menu with Cancel and one widget option (param1), and a client tick. */
	public GameToScreen mouseAt(int x, int y, int param1)
	{
		stubMouse();
		// the client's order: the menu is built for the new pointer (MenuEntryAdded), then ClientTick, then it is sorted
		// (PostMenuSort), then input is processed
		mouse = new net.runelite.api.Point(x, y);
		menuParam1 = param1;
		plugin.onClientTick(new net.runelite.api.events.ClientTick());
		plugin.onPostMenuSort(new net.runelite.api.events.PostMenuSort());
		return this;
	}

	/** A right-click menu is open (true) or closed. */
	public GameToScreen menuOpen(boolean open)
	{
		stubMouse();
		menuIsOpen = open;
		return this;
	}

	private net.runelite.api.Point mouse;
	private int menuParam1;
	private boolean menuIsOpen;
	private boolean mouseStubbed;

	/** Stubbed once (a long soak moves the mouse thousands of times; each new stub would be kept by the mock). */
	private void stubMouse()
	{
		if (mouseStubbed)
		{
			return;
		}
		mouseStubbed = true;
		net.runelite.api.Menu menu = mock(net.runelite.api.Menu.class, org.mockito.Mockito.withSettings().stubOnly());
		net.runelite.api.MenuEntry cancel = mock(net.runelite.api.MenuEntry.class, org.mockito.Mockito.withSettings().stubOnly());
		when(cancel.getType()).thenReturn(net.runelite.api.MenuAction.CANCEL);
		net.runelite.api.MenuEntry op = mock(net.runelite.api.MenuEntry.class, org.mockito.Mockito.withSettings().stubOnly());
		when(op.getType()).thenReturn(net.runelite.api.MenuAction.CC_OP);
		when(op.getParam1()).thenAnswer(i -> menuParam1);
		when(menu.getMenuEntries()).thenReturn(new net.runelite.api.MenuEntry[] {cancel, op});
		when(client.getMenu()).thenReturn(menu);
		when(client.getMouseCanvasPosition()).thenAnswer(i -> mouse);
		when(client.isMenuOpen()).thenAnswer(i -> menuIsOpen);
	}

	/** Opt-in: what the plugin writes through the config manager is what the config answers afterwards. */
	public boolean writesStick;
	/** RuneLite's saveOverlay writes the overlay's spot to the profile (and posts its ConfigChanged). */
	public boolean saveWritesSpots;
	/** RuneLite's overlay manager mock (its reset is modelled). */
	public OverlayManager overlayManager;
	/** Overlays that are not ours (RuneLite's own widget overlays), seen through the overlay manager. */
	public final List<Overlay> foreignOverlays = new java.util.ArrayList<>();
	public final Map<String, Object> written = new HashMap<>();

	public GameToScreen(SuperOrbsConfig base)
	{
		this(base, game -> { });
	}

	/**
	 * Fable review S0: overlays positioned the way RuneLite's renderer does from the very first frame. Setting
	 * {@link #positionOverlays} after construction leaves the constructor's two frames unpositioned, which a separate
	 * ring's settle reads as a move that "did not land" (a stuck ring no real client produces).
	 */
	static GameToScreen positioned(SuperOrbsConfig base)
	{
		return new GameToScreen(base, game -> game.positionOverlays = true);
	}

	static MouseManager mouseManager() throws ReflectiveOperationException
	{
		Constructor<MouseManager> constructor = MouseManager.class.getDeclaredConstructor(RuneLiteConfig.class);
		constructor.setAccessible(true);
		return constructor.newInstance(mock(RuneLiteConfig.class));
	}

	GameToScreen(SuperOrbsConfig base, java.util.function.Consumer<GameToScreen> beforeStartup)
	{
		config = (SuperOrbsConfig) Proxy.newProxyInstance(SuperOrbsConfig.class.getClassLoader(),
			new Class<?>[]{SuperOrbsConfig.class}, (proxy, m, a) ->
			{
				reads.add(m.getName());
				if (writesStick && written.containsKey(m.getName()))
				{
					Object v = written.get(m.getName());
					// the plugin writes text (as RuneLite stores it); the config answers in the setting's own type
					if (v instanceof String && m.getReturnType() == int.class)
					{
						return Integer.parseInt((String) v);
					}
					if (v instanceof String && m.getReturnType().isEnum())
					{
						return Enum.valueOf(m.getReturnType().asSubclass(Enum.class), (String) v);
					}
					return v;
				}
				try
				{
					if (cacheConfig && (a == null || a.length == 0))
					{
						// the answers never change: remembered, so a frame's config reads cost no garbage here
						Object v = answers.get(m);
						if (v == null)
						{
							v = m.invoke(base);
							answers.put(m, v);
						}
						return v;
					}
					return m.invoke(base, a);
				}
				catch (java.lang.reflect.InvocationTargetException e)
				{
					throw e.getCause();
				}
			});
		varps.put(net.runelite.api.gameval.VarPlayerID.SA_ENERGY, 1000);
		when(client.getGameState()).thenAnswer(i -> state);
		when(client.getBoostedSkillLevel(any(Skill.class))).thenAnswer(i -> boosted.getOrDefault(i.<Skill>getArgument(0), 99));
		when(client.getRealSkillLevel(any(Skill.class))).thenAnswer(i -> real.getOrDefault(i.<Skill>getArgument(0), 99));
		when(client.getVarpValue(anyInt())).thenAnswer(i ->
		{
			int id = i.getArgument(0);
			if (id == net.runelite.api.gameval.VarPlayerID.OPTION_RUN)
			{
				return running ? 1 : 0;
			}
			return varps.getOrDefault(id, 0);
		});
		when(client.getVarcIntValue(anyInt())).thenAnswer(i -> varcs.getOrDefault(i.<Integer>getArgument(0), 0));
		when(client.getVarbitValue(anyInt())).thenAnswer(i -> varbits.getOrDefault(i.<Integer>getArgument(0), 0));
		when(client.isPrayerActive(any(Prayer.class))).thenAnswer(i -> prayers.contains(i.<Prayer>getArgument(0)));
		when(client.getEnergy()).thenAnswer(i -> energy);
		when(client.getLocalPlayer()).thenReturn(me);
		when(client.isResized()).thenAnswer(i -> resized);
		when(client.getCanvasWidth()).thenAnswer(i -> canvasW);
		when(client.getCanvasHeight()).thenAnswer(i -> canvasH);
		EnumComposition e = mock(EnumComposition.class);
		when(e.getIntValue(anyInt())).thenAnswer(i -> specEnum.getOrDefault(i.<Integer>getArgument(0), -1));
		when(client.getEnum(906)).thenReturn(e);
		specEnum.put(ItemID.DRAGON_DAGGER, 250);
		specEnum.put(ItemID.ACB, 500);
		specEnum.put(ItemID.SOULREAPER, 1);
		specEnum.put(ItemID.RONDACHE, 10);

		root = new Fake(null, 0, 0, 1000, 800);
		container = new Fake(root, 880, 20, 100, 200);
		List<Widget> kids = new ArrayList<>();
		int row = 0;
		for (Orb o : Orb.STATUS_ORBS)
		{
			Fake box = new Fake(container, 900, 40 + homeSpacing * row, 57, 34);
			// the orb circle (26 px, the click target) inside the 57 x 34 box; which side the number tab is on is not
			// known for certain, so tests run both (spec C4)
			// the real widgets (live dump, build 1b45ca5): the click button is nearly the whole box, 50 x 26 at box+(3,5)
			// (prayer 49 wide, spec 25 high); the text is 23 x 13 at box+(4,16)
			Fake button = new Fake(box, 903, 45 + homeSpacing * row, o == Orb.PRAYER ? 49 : 50, o == Orb.SPEC ? 25 : 26);
			// the hitpoints button is hidden unless poisoned (the Cure action), the spec button without a special
			button.hidden = o == Orb.HP || o == Orb.SPEC;
			if (relativePrayerButton != null && o == Orb.PRAYER)
			{
				button.relativeWidth(relativePrayerButton); // the game sizes it as box width minus this
			}
			Fake text = new Fake(box, 904, 56 + homeSpacing * row, 23, 13);
			box.children = new Widget[] {button.w, text.w};
			kids.add(box.w);
			int[] ids = ids(o);
			when(client.getWidget(ids[0])).thenReturn(box.w);
			when(client.getWidget(ids[1])).thenReturn(button.w);
			boxes.put(o, new Fake[] {box, button, text});
			homes.put(o, new java.awt.Point(box.canvasX(), box.canvasY()));
			when(client.getWidget(textId(o))).thenReturn(text.w);
			row++;
		}
		container.children = kids.toArray(new Widget[0]);

		ClientThread ct = m(ClientThread.class);
		org.mockito.Mockito.doAnswer(i ->
		{
			queued.add(i.getArgument(0));
			return null;
		}).when(ct).invokeLater(any(Runnable.class));
		OverlayManager om = m(OverlayManager.class);
		overlayManager = om;
		org.mockito.Mockito.doAnswer(i ->
		{
			overlays.add(i.getArgument(0));
			return null;
		}).when(om).add(any(Overlay.class));
		// OverlayManager.anyMatch: our overlays and other plugins' / RuneLite's own (foreignOverlays)
		when(om.anyMatch(any())).thenAnswer(i ->
		{
			java.util.function.Predicate<Overlay> test = i.getArgument(0);
			List<Overlay> all = new java.util.ArrayList<>(overlays);
			all.addAll(foreignOverlays);
			return all.stream().anyMatch(test);
		});
		org.mockito.Mockito.doAnswer(i ->
		{
			overlays.remove(i.<Overlay>getArgument(0));
			return null;
		}).when(om).remove(any(Overlay.class));
		org.mockito.Mockito.doAnswer(i ->
			overlays.removeIf(i.<java.util.function.Predicate<Overlay>>getArgument(0)))
			.when(om).removeIf(any());
		org.mockito.Mockito.doAnswer(i ->
		{
			Overlay saved = i.getArgument(0);
			savedOverlays.add(saved);
			if (saveWritesSpots && saved.getPreferredLocation() != null)
			{
				// RuneLite's saveOverlay writes the spot, and its ConfigChanged comes on the same thread
				java.awt.Point at = new java.awt.Point(saved.getPreferredLocation());
				org.mockito.Mockito.doReturn(at).when(configManager).getConfiguration("runelite",
					saved.getName() + "_preferredLocation", java.awt.Point.class);
				net.runelite.client.events.ConfigChanged written1 = new net.runelite.client.events.ConfigChanged();
				written1.setGroup("runelite");
				written1.setKey(saved.getName() + "_preferredLocation");
				written1.setNewValue(at.x + ":" + at.y);
				plugin.onConfigChanged(written1);
			}
			return null;
		}).when(om).saveOverlay(any(Overlay.class));
		// RuneLite's OverlayManager.resetOverlay: Overlay.reset() (no saved spot, size or position), then saveOverlay,
		// whose unset of the saved keys posts ConfigChanged (group runelite) on the same thread
		org.mockito.Mockito.doAnswer(i ->
		{
			Overlay o = i.getArgument(0);
			o.setPreferredPosition(null);
			o.setPreferredSize(null);
			o.setPreferredLocation(null);
			savedOverlays.add(o);
			for (String suffix : new String[]{"_preferredPosition", "_preferredSize", "_preferredLocation", "_origin",
				"_originX", "_originY"})
			{
				net.runelite.client.events.ConfigChanged unset = new net.runelite.client.events.ConfigChanged();
				unset.setGroup("runelite");
				unset.setKey(o.getName() + suffix);
				unset.setNewValue(null);
				plugin.onConfigChanged(unset);
			}
			return null;
		}).when(om).resetOverlay(any(Overlay.class));
		org.mockito.Mockito.doAnswer(i ->
		{
			notifications.add(i.getArgument(0));
			return null;
		}).when(notifier).notify(any(String.class));
		org.mockito.Mockito.doAnswer(i -> { notifications.add(i.getArgument(1)); return null; })
			.when(notifier).notify(any(net.runelite.client.config.Notification.class), any(String.class));
		org.mockito.Mockito.doAnswer(i ->
		{
			if (writesStick)
			{
				written.put(i.getArgument(1), i.getArgument(2));
			}
			return null;
		}).when(configManager).setConfiguration(any(String.class), any(String.class), any(String.class));
		// a profile from after RuneLite's box became the face (a test of an earlier profile answers null)
		when(configManager.getConfiguration(org.mockito.ArgumentMatchers.eq("superorbs"),
			org.mockito.ArgumentMatchers.endsWith("FaceBox"))).thenReturn("1");
		set("config", config);
		set("overlayManager", om);
		set("configManager", configManager);
		set("client", client);
		set("clientThread", ct);
		set("notifier", notifier);
		org.mockito.Mockito.doAnswer(i ->
		{
			sounds.add(new long[] {i.<Integer>getArgument(0), i.<Integer>getArgument(1), now});
			return null;
		}).when(client).playSoundEffect(anyInt(), anyInt());
		plugin.usePrayerBarAnchor(p -> barAnchor);
		set("spriteManager", spriteManager);
		set("itemStats", (com.google.inject.Provider<net.runelite.client.plugins.itemstats.ItemStatChanges>) () -> ITEM_STATS);
		plugin.useClock(() -> now);
		beforeStartup.accept(this);
		Injected.rest(plugin).startUp();
		afterStartup.accept(this);
		// every state our code builds goes through here: recorded, and the failure hooks live here
		OrbStateSource inner = (OrbStateSource) get("stateSource");
		set("stateSource", (OrbStateSource) (o, t) ->
		{
			if (failing.contains(o))
			{
				throw new IllegalStateException("test: state failure for " + o);
			}
			Optional<OrbState> s = inner.state(o, t);
			if (s.isPresent() && brokenPainter.contains(o))
			{
				s = Optional.of(s.get().toBuilder().discColour(null).ringColour(null).build());
			}
			s.ifPresent(x ->
			{
				produced.add(x);
				lastState.put(o, x);
			});
			return s;
		});
		// two quiet frames so the rings are placed over the game's orbs, as in the first seconds of a real session
		frame();
		frame();
		frames.clear();
		produced.clear();
		notifications.clear();
	}

	private static int textId(Orb o)
	{
		switch (o)
		{
			case HP:
				return InterfaceID.Orbs.HEALTH_TEXT;
			case PRAYER:
				return InterfaceID.Orbs.PRAYER_TEXT;
			case RUN:
				return InterfaceID.Orbs.RUNENERGY_TEXT;
			default:
				return InterfaceID.Orbs.SPECENERGY_TEXT;
		}
	}

	/** What the game's own orb text widgets say instead of the true value (a game update, another plugin). */
	public final Map<Orb, String> gameTextOverride = new EnumMap<>(Orb.class);

	/** The game's script writes its orb texts from the game state. */
	public void gameWritesItsTexts()
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			boxes.get(o)[2].text = gameTextOverride.getOrDefault(o, gameText(o));
		}
	}

	private static int[] ids(Orb o)
	{
		switch (o)
		{
			case HP:
				return new int[] {InterfaceID.Orbs.ORB_HEALTH, InterfaceID.Orbs.HEALTHBUTTON};
			case PRAYER:
				return new int[] {InterfaceID.Orbs.ORB_PRAYER, InterfaceID.Orbs.PRAYERBUTTON};
			case RUN:
				return new int[] {InterfaceID.Orbs.ORB_RUNENERGY, InterfaceID.Orbs.RUNBUTTON};
			default:
				return new int[] {InterfaceID.Orbs.ORB_SPECENERGY, InterfaceID.Orbs.SPECBUTTON};
		}
	}

	/** Sets a field of the plugin (a service RuneLite would inject). */
	public void setPlugin(String name, Object v)
	{
		set(name, v);
	}

	void set(String name, Object v)
	{
		try
		{
			Field f = SuperOrbsPlugin.class.getDeclaredField(name);
			f.setAccessible(true);
			f.set(plugin, v);
		}
		catch (ReflectiveOperationException e)
		{
			throw new IllegalStateException(e);
		}
	}

	public Object get(String name)
	{
		try
		{
			Field f = SuperOrbsPlugin.class.getDeclaredField(name);
			f.setAccessible(true);
			return f.get(plugin);
		}
		catch (ReflectiveOperationException e)
		{
			throw new IllegalStateException(e);
		}
	}

	// ---- game state ----

	public GameToScreen hp(int boostedLevel, int realLevel)
	{
		boosted.put(Skill.HITPOINTS, boostedLevel);
		real.put(Skill.HITPOINTS, realLevel);
		return this;
	}

	public GameToScreen prayer(int boostedLevel, int realLevel)
	{
		boosted.put(Skill.PRAYER, boostedLevel);
		real.put(Skill.PRAYER, realLevel);
		return this;
	}

	public GameToScreen varp(int id, int value)
	{
		varps.put(id, value);
		return this;
	}

	public GameToScreen varbit(int id, int value)
	{
		varbits.put(id, value);
		return this;
	}

	public GameToScreen varc(int id, int value)
	{
		varcs.put(id, value);
		return this;
	}

	public GameToScreen pray(Prayer... on)
	{
		prayers.clear();
		prayers.addAll(Arrays.asList(on));
		return this;
	}

	public GameToScreen energy(int raw, boolean isRunning)
	{
		energy = raw;
		running = isRunning;
		return this;
	}

	/** Spec energy in percent. */
	public GameToScreen spec(int percent)
	{
		varps.put(net.runelite.api.gameval.VarPlayerID.SA_ENERGY, percent * 10);
		return this;
	}

	public GameToScreen wear(int weaponId, int shieldId)
	{
		weapon = weaponId;
		shield = shieldId;
		ItemContainer worn = mock(ItemContainer.class);
		Item[] items = new Item[14];
		items[EquipmentInventorySlot.WEAPON.getSlotIdx()] = new Item(weaponId, 1);
		items[EquipmentInventorySlot.SHIELD.getSlotIdx()] = new Item(shieldId, 1);
		when(worn.getItems()).thenReturn(items);
		when(worn.getItem(anyInt())).thenAnswer(i ->
		{
			int s = i.getArgument(0);
			return s >= 0 && s < items.length ? items[s] : null;
		});
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
		// the game hides the spec button of a weapon without a special
		boxes.get(Orb.SPEC)[1].hidden = !(specEnum.getOrDefault(weaponId, -1) > 0 || weaponId == ItemID.SOULREAPER
			|| shieldId == ItemID.RONDACHE);
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.WORN, worn));
		return this;
	}

	/** The player stands in this map region (no instance: the plain world location). */
	public GameToScreen standIn(int region)
	{
		when(me.getWorldLocation()).thenReturn(new net.runelite.api.coords.WorldPoint(((region >> 8) << 6) + 20, ((region & 0xFF) << 6) + 20, 0));
		return this;
	}

	/** The game's quick-prayers switch. */
	public GameToScreen quickPrayers(boolean on)
	{
		varbits.put(VarbitID.QUICKPRAYER_ACTIVE, on ? 1 : 0);
		return this;
	}

	/** The inventory holds these items (and the game sends its change event). */
	/** RuneLite's food and potion table, made as the plugin gets it: without its Item Stats plugin. */
	private static final net.runelite.client.plugins.itemstats.ItemStatChanges ITEM_STATS =
		com.google.inject.Guice.createInjector().getInstance(net.runelite.client.plugins.itemstats.ItemStatChanges.class);

	/** One client tick with the pointer on this item of this interface (0: on nothing), as the client rebuilds its menu. */
	public GameToScreen hoverItem(int itemId, int widgetId)
	{
		if (itemId > 0)
		{
			Widget w = mock(Widget.class);
			when(w.getItemId()).thenReturn(itemId);
			net.runelite.api.MenuEntry e = mock(net.runelite.api.MenuEntry.class);
			when(e.getWidget()).thenReturn(w);
			when(e.getParam1()).thenReturn(widgetId);
			plugin.onMenuEntryAdded(new net.runelite.api.events.MenuEntryAdded(e));
		}
		plugin.onClientTick(new net.runelite.api.events.ClientTick());
		return this;
	}

	public GameToScreen carry(int... itemIds)
	{
		ItemContainer inv = mock(ItemContainer.class);
		Item[] items = new Item[28];
		java.util.Arrays.fill(items, new Item(-1, 0)); // the client's empty slots
		for (int i = 0; i < itemIds.length && i < items.length; i++)
		{
			items[i] = new Item(itemIds[i], 1);
		}
		when(inv.getItems()).thenReturn(items);
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inv);
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, inv));
		return this;
	}

	/** A poison / venom / ordinary hitsplat on the player (net.runelite.api.HitsplatID type). */
	public GameToScreen hitsplat(int type)
	{
		if (SuperOrbsPlugin.isAttackSplat(type))
		{
			hitTick = tickCount; // second review m12: poison, venom, disease and heals are no danger
		}
		net.runelite.api.Hitsplat h = mock(net.runelite.api.Hitsplat.class);
		when(h.getHitsplatType()).thenReturn(type);
		net.runelite.api.events.HitsplatApplied e = new net.runelite.api.events.HitsplatApplied();
		e.setActor(me);
		e.setHitsplat(h);
		plugin.onHitsplatApplied(e);
		return this;
	}

	/** The player (or a profile switch) changed a setting: the plugin's ConfigChanged handler runs. */
	public GameToScreen configChanged(String key, String newValue)
	{
		net.runelite.client.events.ConfigChanged e = new net.runelite.client.events.ConfigChanged();
		e.setGroup(SuperOrbsConfig.GROUP);
		e.setKey(key);
		e.setNewValue(newValue);
		plugin.onConfigChanged(e);
		return this;
	}

	// ---- time and frames ----

	/** One game tick at the current clock time. */
	public GameToScreen tick()
	{
		tickCount++;
		plugin.onGameTick(new GameTick());
		return this;
	}

	/** One client tick (every 20 ms in the game): the metronome plays what is due. */
	public GameToScreen clientTick()
	{
		plugin.onClientTick(new net.runelite.api.events.ClientTick());
		plugin.onPostMenuSort(new net.runelite.api.events.PostMenuSort());
		return this;
	}

	/** Client ticks every 20 ms for this long (the clock moves with them). */
	public GameToScreen clientTicksFor(long ms)
	{
		for (long t = 0; t < ms; t += 20)
		{
			now += 20;
			clientTick();
		}
		return this;
	}

	/** The player left-clicks a widget button (the game's click event; the plugin may only read it). */
	public net.runelite.api.events.MenuOptionClicked click(int widgetId, net.runelite.api.MenuAction action)
	{
		return click(widgetId, action, false);
	}

	/** A click another plugin consumed before ours saw it (it never reaches the game). */
	public net.runelite.api.events.MenuOptionClicked clickConsumed(int widgetId, net.runelite.api.MenuAction action)
	{
		return click(widgetId, action, true);
	}

	private net.runelite.api.events.MenuOptionClicked click(int widgetId, net.runelite.api.MenuAction action, boolean consumed)
	{
		net.runelite.api.MenuEntry me = mock(net.runelite.api.MenuEntry.class);
		when(me.getParam1()).thenReturn(widgetId);
		when(me.getType()).thenReturn(action);
		// the game labels a prayer toggle by what it does: Deactivate while the prayer is on
		boolean on = false;
		for (net.runelite.api.Prayer p : net.runelite.api.Prayer.values())
		{
			on |= client.isPrayerActive(p);
		}
		when(me.getOption()).thenReturn(on ? "Deactivate" : "Activate");
		net.runelite.api.events.MenuOptionClicked e = new net.runelite.api.events.MenuOptionClicked(me);
		if (consumed)
		{
			e.consume(); // another plugin, earlier in the event's order
		}
		plugin.onMenuOptionClicked(e);
		return e;
	}

	/** A left click on the game's quick-prayer orb. */
	public GameToScreen clickQuickPrayers()
	{
		click(InterfaceID.Orbs.PRAYERBUTTON, net.runelite.api.MenuAction.CC_OP);
		return this;
	}

	/** n ticks 600 ms apart, a frame after each one (the clock ends at the last tick). */
	public GameToScreen ticks(int n)
	{
		for (int i = 0; i < n; i++)
		{
			now += 600;
			tick();
			frame();
		}
		return this;
	}

	public GameToScreen at(long ms)
	{
		now = ms;
		return this;
	}

	public GameToScreen after(long ms)
	{
		now += ms;
		return this;
	}

	/** How many game state changes were sent (a hop or a loading resets the watchdog's samples). */
	public int stateChanges;

	public GameToScreen gameState(GameState s)
	{
		stateChanges++;
		state = s;
		net.runelite.api.events.GameStateChanged e = new net.runelite.api.events.GameStateChanged();
		e.setGameState(s);
		plugin.onGameStateChanged(e);
		return this;
	}

	public void failState(Orb o)
	{
		failing.add(o);
	}

	/** The orb's state is built again (undoes {@link #failState}). */
	public void healState(Orb o)
	{
		failing.remove(o);
	}

	public void breakPainter(Orb o)
	{
		brokenPainter.add(o);
	}

	public OrbState lastState(Orb o)
	{
		return lastState.get(o);
	}

	// ---- one frame ----

	public static final class Frame
	{
		public final BufferedImage img;
		public final Map<Orb, Rectangle> rects;
		/** The ring rectangles in canvas coordinates (rects are shifted for the picture). */
		public final Map<Orb, Rectangle> canvas = new EnumMap<>(Orb.class);
		public final Map<Orb, Boolean> gameOrbVisible;
		public final String widgets;
		public final long at;
		/** Task 11: the hover boxes RuneLite would draw this frame, as text ({@link GameToScreen#describe}). */
		public final List<String> tooltips = new ArrayList<>();
		/** Where the box was drawn (canvas), or null. */
		public Rectangle tooltipBox;
		/** The quick prayer preview's icons ("[icon id]..."), "" when none; where it was drawn, or null. */
		public String preview = "";
		public Rectangle previewBox;
		/** The orbs whose ring really painted (the ledger stamp) in this frame or the one before. */
		public final java.util.Set<Orb> painted = java.util.EnumSet.noneOf(Orb.class);

		Frame(BufferedImage img, Map<Orb, Rectangle> rects, Map<Orb, Boolean> vis, String widgets, long at)
		{
			this.img = img;
			this.rects = rects;
			this.gameOrbVisible = vis;
			this.widgets = widgets;
			this.at = at;
		}

		public boolean drawn(Orb o)
		{
			return rects.containsKey(o);
		}

		public boolean gameOrbVisible(Orb o)
		{
			return gameOrbVisible.get(o);
		}

		/** Pixel at an offset from the orb's centre. */
		public int px(Orb o, int dx, int dy)
		{
			Rectangle r = rects.get(o);
			return img.getRGB((int) Math.round(r.getCenterX()) + dx, (int) Math.round(r.getCenterY()) + dy);
		}

		/** The orb's square (ring and a little around it). */
		public BufferedImage orbImage(Orb o, int pad)
		{
			Rectangle r = rects.get(o);
			int x = Math.max(0, r.x - pad);
			int y = Math.max(0, r.y - pad);
			int w = Math.min(img.getWidth() - x, r.width + 2 * pad);
			int h = Math.min(img.getHeight() - y, r.height + 2 * pad);
			return img.getSubimage(x, y, w, h);
		}

		public int hash()
		{
			int h = 1;
			for (int y = 0; y < img.getHeight(); y++)
			{
				for (int x = 0; x < img.getWidth(); x++)
				{
					h = 31 * h + img.getRGB(x, y);
				}
			}
			return 31 * h + widgets.hashCode();
		}
	}

	/** A frame as the game draws it: before-render (reads the game), our overlays draw, the next before-render places. */
	/** M-7: the game's own order (before-render, our draw, what the player sees): no widget work after the draw. */
	public boolean productionOrder;
	public boolean skipRingOverlayRender;
	public int frameImageWidth = W;
	public int frameImageHeight = H;
	public Runnable afterBeforeRender = () -> { };
	public java.util.function.Consumer<Graphics2D> lateWidgets = graphics -> { };

	/** The game's item list (enum 906) gets this entry. */
	public void specEnumPut(int item, int value)
	{
		specEnum.put(item, value);
	}
	/** Pixels between the game's orb boxes (the harness default 40; the review's real fixed-mode figure is 34). */
	public static int homeSpacing = 40;
	/** When set, the prayer button is sized relative to its box (mode MINUS, this original width) from the start. */
	public static Integer relativePrayerButton;

	/**
	 * RuneLite's overlay origins: an overlay listed here keeps its preferred location relative to this canvas point
	 * (RIGHT/BOTTOM = the canvas size); every other one is relative to the top-left.
	 */
	public final Map<Overlay, java.util.function.Supplier<java.awt.Point>> origin = new java.util.IdentityHashMap<>();
	/** Overlays RuneLite was asked to save (only a drag or a reset may do that). */
	public final List<Overlay> savedOverlays = new ArrayList<>();

	/**
	 * RuneLite's OverlayRenderer.clampOverlayLocation: before rendering, the overlay's top-left is pushed back inside the
	 * canvas using the size its previous render returned (1.13.9 renderOverlays). On unless a test turns it off.
	 */
	public boolean clampToCanvas = true;
	/** The size each overlay's last render returned (RuneLite keeps it in the overlay's bounds). */
	public final Map<Overlay, java.awt.Dimension> lastSize = new java.util.IdentityHashMap<>();

	/** Where RuneLite draws the overlay this frame: its origin point plus location, clamped into the canvas. */
	public java.awt.Point placed(Overlay ov)
	{
		java.awt.Point at = absolute(ov);
		java.awt.Dimension d = lastSize.get(ov);
		if (at == null || !clampToCanvas || d == null)
		{
			return at;
		}
		int x = at.x;
		int y = at.y;
		if (x + d.width > canvasW)
		{
			x = canvasW - d.width;
		}
		if (y + d.height > canvasH)
		{
			y = canvasH - d.height;
		}
		return new java.awt.Point(Math.max(0, x), Math.max(0, y));
	}

	/** Canvas top-left of an overlay, as RuneLite's convertOriginToAbsolute puts it, or null. */
	public java.awt.Point absolute(Overlay ov)
	{
		java.awt.Point pref = ov.getPreferredLocation();
		if (pref == null)
		{
			return null;
		}
		java.util.function.Supplier<java.awt.Point> o = origin.get(ov);
		java.awt.Point base = o == null ? new java.awt.Point(0, 0) : o.get();
		return new java.awt.Point(base.x + pref.x, base.y + pref.y);
	}

	public Frame frame()
	{
		now += msPerFrame;
		gameWritesItsTexts();
		lastState.clear();
		plugin.onBeforeRender(new BeforeRender());
		afterBeforeRender.run();
		BufferedImage img = new BufferedImage(frameImageWidth, frameImageHeight, BufferedImage.TYPE_INT_ARGB);
		Map<Orb, Rectangle> rects = new EnumMap<>(Orb.class);
		Map<Orb, Rectangle> canvasRaw = new EnumMap<>(Orb.class);
		// the optional screen cues draw under the interface, so before (under) the orb overlays, at the canvas origin
		for (Overlay ov : overlays)
		{
			if (ov instanceof com.superorbs.prayer.ScreenCue)
			{
				Graphics2D g = img.createGraphics();
				ov.render(g);
				g.dispose();
			}
		}
		// Task 10: the prayer bar draws in the scene (under the interface), at its anchor
		for (Overlay ov : overlays)
		{
			if (ov instanceof com.superorbs.overlay.PrayerBarOverlay)
			{
				Graphics2D g = img.createGraphics();
				ov.render(g);
				g.dispose();
			}
		}
		int dx = 0;
		for (Overlay ov : overlays)
		{
			if (!(ov instanceof OrbBounds))
			{
				continue;
			}
			if (skipRingOverlayRender)
			{
				continue;
			}
			java.awt.Point at = positionOverlays ? placed(ov) : null;
			if (at != null)
			{
				java.awt.Dimension was = lastSize.get(ov);
				ov.setBounds(new Rectangle(at.x, at.y, was == null ? 0 : was.width, was == null ? 0 : was.height));
				dx = 0;
			}
			Graphics2D g = img.createGraphics();
			g.translate(dx, 0);
			if (at != null)
			{
				// RuneLite translates the graphics to the overlay's bounds before it renders
				g.translate(at.x, at.y);
			}
			java.awt.Dimension d = ov.render(g);
			g.dispose();
			if (d != null)
			{
				lastSize.put(ov, d);
			}
			for (Map.Entry<Orb, Rectangle> r : ((OrbBounds) ov).lastBounds().entrySet())
			{
				Rectangle b = new Rectangle(r.getValue());
				b.translate(dx, 0);
				rects.put(r.getKey(), b);
				canvasRaw.put(r.getKey(), new Rectangle(r.getValue()));
			}
			dx += positionOverlays ? 0 : (d == null ? 0 : d.width + 10);
		}
		Graphics2D top = img.createGraphics();
		// RuneLite's ABOVE_WIDGETS overlays drawn after ours, then its tooltips (the late widgets stand for both)
		overlays.stream().filter(o -> "SuperOrbsTipPresentation".equals(o.getName())).forEach(o -> o.render(top));
		lateWidgets.accept(top);
		overlays.stream().filter(o -> "SuperOrbsPresentation".equals(o.getName())).forEach(o -> o.render(top));
		top.dispose();
		for (Overlay ov : overlays)
		{
			if (ov instanceof OrbBounds)
			{
				for (Map.Entry<Orb, Rectangle> entry : ((OrbBounds) ov).lastBounds().entrySet())
				{
					if (!entry.getValue().equals(canvasRaw.put(entry.getKey(), entry.getValue())))
					{
						rects.put(entry.getKey(), entry.getValue());
					}
				}
			}
		}
		// the widget work right after our overlays drew (not a new frame: the frame counter and the read stay)
		if (!productionOrder)
		{
			plugin.updateNativeWidgetsBetweenFrames();
		}
		Map<Orb, Boolean> vis = new EnumMap<>(Orb.class);
		StringBuilder w = new StringBuilder();
		for (Orb o : Orb.STATUS_ORBS)
		{
			Fake box = boxes.get(o)[0];
			vis.put(o, box.opacity != 255 && !box.hidden);
			w.append(o).append(':').append(box.opacity).append(',').append(box.relX).append(',').append(box.relY)
				.append(',').append(box.noClickThrough).append(';');
		}
		w.append("notes=").append(notifications.size()).append(";sounds=").append(sounds.size());
		// the hover box draws last (RuneLite's always-on-top layer), at canvas coordinates
		List<String> tips = new ArrayList<>();
		Rectangle tipBox = null;
		com.superorbs.overlay.OrbTooltips tipOverlay = null;
		for (Overlay ov : overlays)
		{
			if (ov instanceof com.superorbs.overlay.OrbTooltips)
			{
				tipOverlay = (com.superorbs.overlay.OrbTooltips) ov;
				Graphics2D g = img.createGraphics();
				ov.render(g);
				g.dispose();
			}
		}
		if (tipOverlay != null && tipOverlay.shownText() != null)
		{
			tips.add(tipOverlay.shownText());
			StringBuilder ic = new StringBuilder();
			for (int id : tipOverlay.shownIcons())
			{
				ic.append("[icon ").append(id).append(']');
			}
			if (ic.length() > 0)
			{
				tips.add(ic.toString());
			}
			tipBox = tipOverlay.shownBox();
		}
		if (!tips.isEmpty())
		{
			w.append(";tooltips=").append(String.join("|", tips));
		}
		Frame f = new Frame(img, rects, vis, w.toString(), now);
		f.tooltips.addAll(tips);
		f.tooltipBox = tipBox;
		if (tipOverlay != null)
		{
			StringBuilder pv = new StringBuilder();
			for (int id : tipOverlay.shownPreview())
			{
				pv.append("[icon ").append(id).append(']');
			}
			f.preview = pv.toString();
			f.previewBox = tipOverlay.shownPreviewBox();
		}
		long frameNow = ((Number) get("frameNo")).longValue();
		for (Overlay ov : overlays)
		{
			if (ov instanceof OrbBounds)
			{
				for (Orb o : Orb.STATUS_ORBS)
				{
					if (((OrbBounds) ov).drawnFrame(o) == frameNow)
					{
						f.painted.add(o);
					}
				}
			}
		}
		f.canvas.putAll(canvasRaw);
		if (keep)
		{
			frames.add(f);
		}
		else
		{
			produced.clear();
		}
		if (checkR1)
		{
			assertR1(f);
		}
		return f;
	}

	/** A frame in which RuneLite never calls our overlays' render (taken out, another top level, a RuneLite change). */
	public void frameWithoutRender()
	{
		now += msPerFrame;
		gameWritesItsTexts();
		plugin.onBeforeRender(new BeforeRender());
		plugin.updateNativeWidgetsBetweenFrames();
		plugin.verifyPresentation(((Number) get("frameNo")).longValue());
		Map<Orb, Boolean> vis = new EnumMap<>(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
		{
			Fake box = boxes.get(o)[0];
			vis.put(o, box.opacity != 255 && !box.hidden);
		}
		lastVisible = vis;
	}

	private Map<Orb, Boolean> lastVisible = new EnumMap<>(Orb.class);

	public boolean visibleAfterNoRender(Orb o)
	{
		return lastVisible.get(o);
	}

	/** The overlays RuneLite would draw now. */
	public List<Overlay> overlays()
	{
		return overlays;
	}

	// ---- reliability checks ----

	/** What the game's own orb text says for this state (the game's rounding: whole levels, energy and spec floored). */
	public String gameText(Orb o)
	{
		switch (o)
		{
			case HP:
				return Integer.toString(boosted.getOrDefault(Skill.HITPOINTS, 99));
			case PRAYER:
				return Integer.toString(boosted.getOrDefault(Skill.PRAYER, 99));
			case RUN:
				return Integer.toString(energy / 100);
			default:
				return Integer.toString(varps.getOrDefault(net.runelite.api.gameval.VarPlayerID.SA_ENERGY, 0) / 10);
		}
	}

	private static boolean timeLike(String t)
	{
		return t.matches("\\d+:\\d\\d|\\d+m|\\d+s|\\d+t|\\?");
	}

	/** R1: every number we drew is the game's own text for the same state (the exceptions are the spec'd ones). */
	public void assertR1(Frame f)
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			OrbState s = lastState.get(o);
			if (s == null || !f.drawn(o) || s.text.isEmpty() || config.showPercent())
			{
				continue;
			}
			if ((o == Orb.PRAYER && config.prayerTextMode() == com.superorbs.model.PrayerTextMode.TIME_ONLY
				|| o == Orb.RUN && config.runTextMode() == com.superorbs.model.RunTextMode.TIME_ONLY) && timeLike(s.text))
			{
				continue;
			}
			String game = gameText(o);
			assertEquals("R1 " + o + " drawn number vs the game's own text", game, s.text);
		}
	}

	private boolean specWeapon()
	{
		return specEnum.getOrDefault(weapon, -1) > 0;
	}

	/** Canvas position of the centre of the game's orb circle (the button) as the widgets are now. */
	/** The orb's click button on the canvas. */
	public Rectangle buttonBox(Orb o)
	{
		Fake b = boxes.get(o)[1];
		return new Rectangle(b.canvasX(), b.canvasY(), b.width, b.height);
	}

	public java.awt.Point buttonCentre(Orb o)
	{
		Fake b = boxes.get(o)[1];
		return new java.awt.Point(b.canvasX() + b.width / 2, b.canvasY() + b.height / 2);
	}

	/** Another plugin pins the orb's click circle {@code dx} px off its place (or lets it go again with null). */
	public void pinButton(Orb o, Integer dx)
	{
		Fake b = boxes.get(o)[1];
		b.stuck = false;
		if (dx == null)
		{
			b.relX = b.homeRelX;
			return;
		}
		b.relX += dx;
		b.stuck = true;
	}

	/** The widget refuses a forced position with an exception (a game or plugin fault only the placing hits). */
	public void failPlacing(Orb o)
	{
		org.mockito.Mockito.doThrow(new IllegalStateException("refused")).when(boxes.get(o)[0].w).setForcedPosition(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
	}

	/** Canvas place of the orbs' container as the widgets are now. */
	public java.awt.Point containerCanvas()
	{
		Fake c = boxes.get(Orb.HP)[0].parent;
		return new java.awt.Point(c.canvasX(), c.canvasY());
	}

	/** The game's orb is visible right now (opacity and hidden flag as the widgets are). */
	public boolean gameOrbVisibleNow(Orb o)
	{
		Fake b = boxes.get(o)[0];
		return b.opacity != 255 && !b.hidden;
	}

	/** True while the game's box for this orb is at the place the game gave it. */
	public boolean boxAtHome(Orb o)
	{
		// where the game put it on the canvas (a grown container moves the parent and pins the children, so compare the
		// canvas place, not the offset inside the parent)
		Fake b = boxes.get(o)[0];
		java.awt.Point home = homes.get(o);
		return b.canvasX() == home.x && b.canvasY() == home.y;
	}

	/** The game's own flags say the side panel is closed in the resizable modern layout. */
	public boolean sidePanelClosed()
	{
		return resized && varbits.getOrDefault(VarbitID.RESIZABLE_STONE_ARRANGEMENT, 0) != 0
			&& varbits.getOrDefault(VarbitID.CUTSCENE_STATUS, 0) != 1
			&& varcs.getOrDefault(net.runelite.api.gameval.VarClientID.TOPLEVEL_PANEL, 0) == -1;
	}

	/** The ruling for hide-with-side-panel: low hitpoints or a hit on the player within 10 ticks. */
	public boolean inDanger()
	{
		int max = real.getOrDefault(Skill.HITPOINTS, 99);
		return tickCount - hitTick < 10 || (max > 0 && boosted.getOrDefault(Skill.HITPOINTS, 99) * 100 <= config.lowHpPercent() * max);
	}

	public boolean hiddenOnPurposeNow()
	{
		com.superorbs.data.StateBuilder sb = (com.superorbs.data.StateBuilder) get("builder");
		return sb != null && sb.hiddenOnPurpose(Orb.SPEC);
	}

	public String widgetsNow()
	{
		StringBuilder b = new StringBuilder();
		for (Orb o : Orb.STATUS_ORBS)
		{
			Fake bx = boxes.get(o)[0];
			Fake bt = boxes.get(o)[1];
			b.append(o).append("[box ").append(bx.canvasX()).append(',').append(bx.canvasY()).append(" op").append(bx.opacity)
				.append(bx.hidden ? " hid" : "").append(" btn ").append(bt.canvasX()).append(',').append(bt.canvasY()).append("] ");
		}
		return b.toString();
	}

	public boolean boxHidden(Orb o)
	{
		return boxes.get(o)[0].hidden;
	}

	/** The one state R3 forbids: a box that cannot be seen (opacity 255) yet still takes clicks. */
	public boolean boxInvisibleButClickable(Orb o)
	{
		Fake b = boxes.get(o)[0];
		return b.opacity == 255 && !b.hidden;
	}

	/** R2 probe: for every orb that ours did not draw, the game's own orb is visible. */
	public void assertGameOrbsVisibleWhenOursDidNot(Frame f)
	{
		for (Orb o : Orb.STATUS_ORBS)
		{
			if (!f.drawn(o))
			{
				assertTrue("R2: " + o + " not drawn by us and the game's orb is hidden", f.gameOrbVisible(o));
			}
		}
	}

	/** Frame signature of everything a scenario produced (pixels, widget state, notifications). */
	public String signature()
	{
		StringBuilder b = new StringBuilder();
		for (Frame f : frames)
		{
			b.append(f.hash()).append('/');
		}
		// sounds (the metronome) are part of what the player gets
		for (long[] snd : sounds)
		{
			b.append("snd").append(snd[0]).append(':').append(snd[1]).append('/');
		}
		return b.toString();
	}

	public void shutDown()
	{
		plugin.shutDown();
		runQueued();
	}

	/** The things the plugin queued on the client thread (shutdown restores, equipment reads). */
	public void runQueued()
	{
		List<Runnable> now = new ArrayList<>(queued);
		queued.clear();
		now.forEach(Runnable::run);
	}

	/** A game widget under the root, registered under this id (the frame pieces, the compass, ...). */
	public Fake addWidget(int id, int x, int y, int w, int h)
	{
		return addWidget(root, id, x, y, w, h);
	}

	public Fake addWidget(Fake parent, int id, int x, int y, int w, int h)
	{
		Fake f = new Fake(parent, x, y, w, h);
		when(client.getWidget(id)).thenReturn(f.w);
		return f;
	}

	/** The game's own orb box (index 0) and its button (index 1). */
	public Fake[] gameOrb(Orb o)
	{
		return boxes.get(o);
	}

	/**
	 * Live-like geometry (call before startup, from {@link #GameToScreen(SuperOrbsConfig, java.util.function.Consumer)}):
	 * the orbs' container and each orb box's home on the canvas, the button and text keeping their place in the box.
	 */
	public java.util.function.Consumer<GameToScreen> afterStartup = game -> { };

	public void layOutHomes(Rectangle containerBounds, Map<Orb, java.awt.Point> boxHomes)
	{
		container.homeRelX = container.relX = containerBounds.x - root.canvasX();
		container.homeRelY = container.relY = containerBounds.y - root.canvasY();
		container.width = containerBounds.width;
		container.height = containerBounds.height;
		for (Map.Entry<Orb, java.awt.Point> e : boxHomes.entrySet())
		{
			Fake box = boxes.get(e.getKey())[0];
			box.homeRelX = box.relX = e.getValue().x - container.canvasX();
			box.homeRelY = box.relY = e.getValue().y - container.canvasY();
			homes.put(e.getKey(), new java.awt.Point(box.canvasX(), box.canvasY()));
		}
	}

	/** Fixed mode: not resizable. The orbs sit inside the minimap area. */
	public GameToScreen fixedMode()
	{
		when(client.isResized()).thenReturn(false);
		positionOverlays = true;
		return this;
	}
}
