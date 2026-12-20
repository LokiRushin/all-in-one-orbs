package com.superorbs.overlay;

import com.superorbs.Failsafe;
import com.superorbs.SuperOrbsConfig;
import com.superorbs.data.Vitals;
import com.superorbs.model.Orb;
import com.superorbs.model.PrayerTextMode;
import com.superorbs.nativeorbs.OrbWidgets;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.runelite.api.Client;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.ItemVariationMapping;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.ComponentConstants;
import net.runelite.client.ui.overlay.components.ComponentOrientation;
import net.runelite.client.ui.overlay.components.ImageComponent;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.PanelComponent;
import com.superorbs.*;
import com.superorbs.model.*;
import com.superorbs.render.*;
import java.awt.*;
import java.util.*;
import java.util.function.*;
import net.runelite.api.*;
import net.runelite.client.ui.overlay.*;
import net.runelite.client.ui.overlay.components.*;
import static java.lang.Math.*;
import static net.runelite.api.gameval.ItemID.*;

/**
 * Task 11: the hover boxes of the rings, drawn by this overlay (not RuneLite's tooltip list, which puts the box at the
 * mouse, over the neighbouring rings). Lead ruling C1 (2026-12-07): the box never covers any drawn ring (disc, number,
 * bands) or a game orb in use; it goes on the side of the orb group with room (then beside the ring), or not at all.
 * It shows only after the mouse has rested {@value #DWELL_MS} ms on a drawn ring, never after a click on it until
 * the mouse leaves the ring (flicking never shows one), never while a right-click menu is open, and never while
 * hitpoints are at or below the low level or within 10 ticks of a hit on the player.
 *
 * <p>Reliability (spec section 0): the boxes only show; the orb's number, fill, warnings and clicks never read them
 * (R1, R3, R4); mouse presses are only watched, never consumed. Everything predicted says "(estimate)", and a clock
 * with nothing observed yet shows "?" rather than a made-up time (R5). The plugin catches any failure here for this box
 * alone.
 */
public final class OrbTooltips extends Overlay
{
	static final String BR = "</br>";
	static final String EST = " (estimate)";
	private static final int VENOM = 1_000_000;
	private static final int POISON_CYCLE = 30;
	/** How long the mouse rests on a ring before its box shows. */
	public static final long DWELL_MS = 500;
	/** Gap between the box and the orbs. */
	static final int GAP = 6;
	private static final java.util.List<Orb> ORBS = Orb.STATUS_ORBS;

	private final SuperOrbsConfig config;
	private final Client client;
	private final ToIntFunction<Orb> hover;
	private final java.util.function.Function<Orb, Rectangle> drawnNow;
	private final Supplier<Collection<Rectangle>> occupied;
	private final Supplier<OrbShape> shape;
	private final BooleanSupplier danger;
	private final LongSupplier clock;
	private final Supplier<Vitals> vitals;
	private final QuickPrayerIcons icons;
	private final Supplier<Integer> enduranceCharges;
	private final Runnable step;

	/** The game's mouse-over action text in the top-left corner ("Activate Quick-prayers / 2 more options"). */
	static final List<Rectangle> MOUSE_OVER_TEXT = java.util.Collections.singletonList(new Rectangle(0, 0, 400, 22));

	private Orb dwellOrb;
	private long dwellStart;
	private boolean clicked;
	private final AtomicReference<java.awt.Point> pressed = new AtomicReference<>();
	/** What the last frame showed (tests and the soak read it): the words, the icons' sprite ids, the box. */
	private volatile String shownText;
	private volatile int[] shownIcons = new int[0];
	private volatile Rectangle shownBox;
	/** The quick prayer preview the last frame showed (its sprite ids; where, or null when handed to RuneLite). */
	private volatile int[] shownPreview = new int[0];
	private volatile Rectangle shownPreviewBox;
	private volatile BooleanSupplier runeLiteUnderCursor = () -> true;
	private volatile Supplier<java.awt.Color> previewBackground = () -> ComponentConstants.STANDARD_BACKGROUND_COLOR;
	private volatile java.util.function.Predicate<PanelComponent> withOtherTooltips = p -> false;

	/** Watches presses only (never consumes one): a click on a ring hides its box until the mouse leaves it. */
	private final MouseAdapter presses = new MouseAdapter()
	{
		@Override
		public MouseEvent mousePressed(MouseEvent e)
		{
			pressed.set(e.getPoint());
			return e;
		}
	};

	public OrbTooltips(SuperOrbsConfig config, Client client, ToIntFunction<Orb> hover, java.util.function.Function<Orb, Rectangle> drawnNow,
		Supplier<Collection<Rectangle>> occupied, BooleanSupplier danger, LongSupplier clock, Supplier<Vitals> vitals,
		QuickPrayerIcons icons, Supplier<Integer> enduranceCharges, Runnable step, Supplier<OrbShape> shape)
	{
		this.config = config;
		this.client = client;
		this.hover = hover;
		this.drawnNow = drawnNow;
		this.occupied = occupied;
		this.shape = shape;
		this.danger = danger;
		this.clock = clock;
		this.vitals = vitals;
		this.icons = icons;
		this.enduranceCharges = enduranceCharges;
		this.step = step;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
		setPriority(PRIORITY_HIGH);
	}

	@Override
	public String getName()
	{
		return "SuperOrbsTooltips";
	}

	/** The press watcher the plugin registers with RuneLite's mouse manager. */
	public MouseAdapter presses()
	{
		return presses;
	}

	public String shownText()
	{
		return shownText;
	}

	public int[] shownIcons()
	{
		return shownIcons;
	}

	public Rectangle shownBox()
	{
		return shownBox;
	}

	public int[] shownPreview()
	{
		return shownPreview;
	}

	public Rectangle shownPreviewBox()
	{
		return shownPreviewBox;
	}

	/**
	 * RuneLite's side of the quick prayer preview: whether its tooltips go under the mouse, its overlay colour, and
	 * a way to add a box to its tooltips (false when there is none; the preview is then drawn as Opposite).
	 */
	public void usePreview(BooleanSupplier underCursor, Supplier<java.awt.Color> background,
		java.util.function.Predicate<PanelComponent> withOthers)
	{
		runeLiteUnderCursor = underCursor;
		previewBackground = background;
		withOtherTooltips = withOthers;
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		shownText = null;
		shownIcons = new int[0];
		shownBox = null;
		shownPreview = new int[0];
		shownPreviewBox = null;
		try
		{
			step.run(); // the plugin's fail switch for this box
			draw(g);
		}
		catch (RuntimeException | LinkageError e)
		{
			Failsafe.reportAlone(log, "the hover box", e);
			shownText = null;
			shownBox = null;
		}
		return null;
	}

	private void draw(Graphics2D g)
	{
		Orb orb = hovered();
		java.awt.Point press = pressed.getAndSet(null);
		if (client.isMenuOpen())
		{
			// Fable review m6: the hover map is empty while a menu is open; keep the orb and its click, so picking an
			// entry with the pointer still on the ring does not bring the box back. The wait starts again afterwards.
			dwellStart = clock.getAsLong();
			return;
		}
		if (orb != dwellOrb)
		{
			dwellOrb = orb;
			dwellStart = clock.getAsLong();
			clicked = false;
		}
		if (orb == null)
		{
			return;
		}
		Rectangle ring = drawnNow.apply(orb);
		if (ring == null)
		{
			return;
		}
		clicked |= press != null && shape.get().containsPixel(ring, press.x, press.y, ring.width / 2.0);
		if (orb == Orb.PRAYER && config.quickPrayerPreview()
			&& config.quickPrayerPreviewPlace() != com.superorbs.model.QuickPreviewPlace.IN_HOVER_BOX)
		{
			try
			{
				drawPreview(g);
			}
			catch (RuntimeException | LinkageError e)
			{
				Failsafe.reportAlone(log, "the quick prayer preview", e);
				shownPreview = new int[0];
				shownPreviewBox = null;
			}
		}
		if (client.isMenuOpen() || danger.getAsBoolean())
		{
			dwellStart = clock.getAsLong(); // second review m12: the box waits its dwell again once this lifts
			return;
		}
		if (clicked || clock.getAsLong() - dwellStart < DWELL_MS)
		{
			return;
		}
		Vitals v = vitals.get();
		if (v == null || !v.loggedIn)
		{
			return;
		}
		String text = null;
		int[] quick = new int[0];
		switch (orb)
		{
			case HP:
				text = config.hpTooltip() ? hpText(v) : null;
				break;
			case PRAYER:
				boolean timeOnly = config.prayerTextMode() == PrayerTextMode.TIME_ONLY
					&& config.showNumber_PRAYER() && v.anyPrayerOn && v.prayerSeconds.isPresent();
				if (config.prayerTooltip() || timeOnly)
				{
					text = prayerText(v);
					if (timeOnly)
					{
						text = "Prayer points: " + v.prayer + "/" + v.prayerMax + BR + text;
					}
				}
				if (config.quickPrayerPreview()
					&& config.quickPrayerPreviewPlace() == com.superorbs.model.QuickPreviewPlace.IN_HOVER_BOX)
				{
					// the quick prayer preview joins this box (one box, never a second one beside it)
					String words = text == null ? "Quick prayers" : text;
					if (QuickPrayerIcons.ruinous(client))
					{
						text = words + BR + "Quick-prayer icons are unavailable for Ruinous Powers";
					}
					else
					{
						quick = QuickPrayerIcons.chosen(client);
						text = quick.length == 0 && text == null ? words + BR + "None chosen" : words;
					}
				}
				break;
			case RUN:
				text = config.runTooltip() ? runText(v.runEnergyRaw, runInputs(v)) : null;
				break;
			default:
				text = config.specTooltip() ? specText(v) : null;
				break;
		}
		if (text == null)
		{
			return;
		}
		PanelComponent panel = new PanelComponent();
		panel.setBackgroundColor(ComponentConstants.STANDARD_BACKGROUND_COLOR);
		for (String line : text.split(BR))
		{
			panel.getChildren().add(LineComponent.builder().left(line).build());
		}
		List<Integer> drawnIcons = new ArrayList<>();
		if (quick.length > 0)
		{
			PanelComponent row = new PanelComponent();
			row.setOrientation(ComponentOrientation.HORIZONTAL);
			row.setBorder(new Rectangle());
			row.setBackgroundColor(null);
			for (int id : quick)
			{
				BufferedImage img = icons.icon(id);
				if (img != null)
				{
					row.getChildren().add(new ImageComponent(img));
					drawnIcons.add(id);
				}
			}
			if (!drawnIcons.isEmpty())
			{
				panel.getChildren().add(row);
			}
		}
		// laid out on scratch every frame: the panel sizes its background from its previous layout, and the icons
		// actually drawn (a sprite can load late) decide the size
		Dimension size = measure(panel, g);
		List<Rectangle> keepClear = keepClear();
		Dimension canvas = client.getRealDimensions();
		Rectangle viewport = canvas == null
			? new Rectangle(0, 0, client.getCanvasWidth(), client.getCanvasHeight())
			: new Rectangle(canvas);
		Rectangle at = place(size, keepClear, MOUSE_OVER_TEXT, ring, viewport);
		if (at == null)
		{
			return; // no room anywhere without covering an orb: no box
		}
		panel.setPreferredLocation(at.getLocation());
		panel.render(g);
		shownText = text;
		int[] ids = new int[drawnIcons.size()];
		for (int i = 0; i < ids.length; i++)
		{
			ids[i] = drawnIcons.get(i);
		}
		shownIcons = ids;
		shownBox = at;
	}

	/**
	 * The quick prayer preview (Quick Prayer Preview by Enriath / Hydrox6): the chosen quick prayers at once, no wait,
	 * placed opposite RuneLite's tooltips or added to them. Nothing on the Ruinous Powers book or with none chosen.
	 */
	private void drawPreview(Graphics2D g)
	{
		Vitals v = vitals.get();
		if (v == null || !v.loggedIn || QuickPrayerIcons.ruinous(client))
		{
			return;
		}
		List<Integer> drawn = new ArrayList<>();
		PanelComponent panel = QuickPrayerPreview.panel(QuickPrayerIcons.chosen(client), icons, previewBackground.get(), drawn);
		if (drawn.isEmpty())
		{
			return;
		}
		int[] ids = new int[drawn.size()];
		for (int i = 0; i < ids.length; i++)
		{
			ids[i] = drawn.get(i);
		}
		if (config.quickPrayerPreviewPlace() == com.superorbs.model.QuickPreviewPlace.WITH_OTHERS
			&& withOtherTooltips.test(panel))
		{
			shownPreview = ids;
			return;
		}
		net.runelite.api.Point m = client.getMouseCanvasPosition();
		if (m == null)
		{
			return;
		}
		Dimension size = measure(panel, g);
		java.awt.Point at = QuickPrayerPreview.opposite(size, m.getX(), m.getY(), client.getCanvasWidth(),
			client.getCanvasHeight(), runeLiteUnderCursor.getAsBoolean());
		panel.setPreferredLocation(at);
		panel.render(g);
		shownPreview = ids;
		shownPreviewBox = new Rectangle(at, size);
	}

	/** The box's size, laid out on a scratch picture with the same font (nothing reaches the screen). */
	private static Dimension measure(PanelComponent panel, Graphics2D like)
	{
		BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
		Graphics2D s = scratch.createGraphics();
		try
		{
			s.setFont(like.getFont());
			s.setRenderingHints(like.getRenderingHints());
			// a panel reports the size of its previous layout, one pass late per level of nesting (the icon row is a
			// panel inside the panel): lay it out until the answer stops changing
			Dimension d = panel.render(s);
			for (int pass = 0; pass < 4; pass++)
			{
				Dimension next = panel.render(s);
				if (next != null && next.equals(d))
				{
					break;
				}
				d = next;
			}
			return d == null ? new Dimension(0, 0) : d;
		}
		finally
		{
			s.dispose();
		}
	}

	/** Everything the box must not cover: each drawn ring out to its outermost band, and every game orb on show. */
	private List<Rectangle> keepClear()
	{
		List<Rectangle> out = new ArrayList<>(occupied.get());
		for (Orb o : ORBS)
		{
			addIfShown(out, OrbWidgets.normal(o)[0]);
			addIfShown(out, OrbWidgets.minimised(o)[0]);
		}
		return out;
	}

	/** A drawn ring's disc square grown to its outermost painted band, plus a pixel. */
	public static Rectangle ringReach(Rectangle disc)
	{
		int half = Math.min(disc.width, disc.height) / 2; // a bar's bands follow its thickness
		// the outermost band, or the number's own box where it reaches further (small sizes)
		int reach = Math.max(OrbPainter.outerReach(half), OrbPainter.pad(half / 16.0));
		int grow = Math.max(0, reach - half) + 1;
		Rectangle r = new Rectangle(disc);
		r.grow(grow, grow);
		return r;
	}

	private void addIfShown(List<Rectangle> out, int widgetId)
	{
		Widget w = client.getWidget(widgetId);
		if (w != null && !w.isHidden() && w.getOpacity() < 255)
		{
			Rectangle b = w.getBounds();
			if (b != null && b.width > 0 && b.height > 0)
			{
				out.add(b);
			}
		}
	}

	/**
	 * Where the box goes: beside the whole orb group on the side with the most room first, then beside the hovered
	 * ring; the first spot inside the canvas that covers no orb ({@code keepClear}, which also makes the group) and
	 * nothing else to keep clear ({@code alsoClear}: the game's mouse-over text) wins. Null = no such spot (no box).
	 */
	public static Rectangle place(Dimension size, List<Rectangle> keepClear, List<Rectangle> alsoClear, Rectangle ring, Rectangle canvas)
	{
		if (keepClear.isEmpty() || size.width <= 0 || size.height <= 0)
		{
			return null;
		}
		Rectangle group = new Rectangle(keepClear.get(0));
		for (Rectangle r : keepClear)
		{
			group.add(r);
		}
		Rectangle near = ring != null ? ring : group;
		// the hovered ring with what hangs on it (its label strip under the ring): the box goes beside both
		Rectangle reach = ringReach(near);
		Rectangle own = new Rectangle(reach);
		for (Rectangle r : keepClear)
		{
			if (gap(r, reach) <= 2)
			{
				own.add(r);
			}
		}
		for (Rectangle around : new Rectangle[] {group, own})
		{
			int[][] sides = {
				{canvas.x + canvas.width - (around.x + around.width), 0},
				{around.x - canvas.x, 1},
				{canvas.y + canvas.height - (around.y + around.height), 2},
				{around.y - canvas.y, 3},
			};
			java.util.Arrays.sort(sides, (a, b) -> Integer.compare(b[0], a[0]));
			for (int[] side : sides)
			{
				Rectangle at = beside(side[1], around, near, size, canvas);
				if (at != null && canvas.contains(at) && clear(at, keepClear) && clear(at, alsoClear)
					&& (around != group || gap(at, ringReach(near)) <= Math.max(near.width, near.height)))
				{
					return at;
				}
			}
		}
		return null;
	}

	/** Second review m11: pixels between two boxes (0 when they touch or overlap). */
	public static int gap(Rectangle a, Rectangle b)
	{
		int dx = Math.max(0, Math.max(a.x - (b.x + b.width), b.x - (a.x + a.width)));
		int dy = Math.max(0, Math.max(a.y - (b.y + b.height), b.y - (a.y + a.height)));
		return Math.max(dx, dy);
	}

	private static Rectangle beside(int side, Rectangle around, Rectangle near, Dimension size, Rectangle canvas)
	{
		int x;
		int y;
		switch (side)
		{
			case 0: // right
				x = around.x + around.width + GAP;
				y = clamp((int) near.getCenterY() - size.height / 2, canvas.y, canvas.y + canvas.height - size.height);
				break;
			case 1: // left
				x = around.x - GAP - size.width;
				y = clamp((int) near.getCenterY() - size.height / 2, canvas.y, canvas.y + canvas.height - size.height);
				break;
			case 2: // below
				y = around.y + around.height + GAP;
				x = clamp((int) near.getCenterX() - size.width / 2, canvas.x, canvas.x + canvas.width - size.width);
				break;
			default: // above
				y = around.y - GAP - size.height;
				x = clamp((int) near.getCenterX() - size.width / 2, canvas.x, canvas.x + canvas.width - size.width);
				break;
		}
		return new Rectangle(x, y, size.width, size.height);
	}

	private static int clamp(int v, int lo, int hi)
	{
		return Math.max(lo, Math.min(v, hi));
	}

	private static boolean clear(Rectangle box, List<Rectangle> keepClear)
	{
		for (Rectangle r : keepClear)
		{
			if (box.intersects(r))
			{
				return false;
			}
		}
		return true;
	}

	/**
	 * The ring under the mouse: the plugin's hover test (client tick) agrees, and the mouse is inside the disc of that
	 * ring as painted in this frame (a ring that moved or was not painted since the last client tick has no box).
	 */
	private Orb hovered()
	{
		net.runelite.api.Point m = null;
		OrbShape drawnShape = shape.get();
		for (Orb o : ORBS)
		{
			int level = hover.applyAsInt(o);
			if (level < 1 || level == 3) // 3: another interface covers the ring, no box over it
			{
				continue;
			}
			Rectangle r = drawnNow.apply(o);
			if (r == null)
			{
				continue;
			}
			if (m == null)
			{
				m = client.getMouseCanvasPosition();
				if (m == null)
				{
					return null;
				}
			}
			if (drawnShape.containsPixel(r, m.getX(), m.getY(), r.width / 2.0))
			{
				return o;
			}
		}
		return null;
	}

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(OrbTooltips.class);

	// ---- the words ----

	/** Game ticks as m:ss, rounded up (a pending event never reads 0:00). */
	static String clock(int ticks)
	{
		return seconds((Math.max(0, ticks) * 6 + 9) / 10);
	}

	static String seconds(int s)
	{
		int m = s / 60;
		int r = s % 60;
		return m + ":" + (r < 10 ? "0" : "") + r;
	}

	/** One rule for every clock: a time when it is timed from something seen, "?" (labelled) otherwise or when unknown. */
	private static String timed(String before, int ticks, boolean exact)
	{
		return exact && ticks > 0 ? before + clock(ticks) : before + "?" + EST;
	}

	/** Hitpoints: the next poison or venom hit (damage, when, when it wears off) and the next hitpoint change. */
	static String hpText(Vitals v)
	{
		StringBuilder b = new StringBuilder();
		if (v.poisonVarp > 0 && v.poisonActive)
		{
			boolean venom = v.poisonVarp >= VENOM;
			int damage = venom ? Math.min(20, (v.poisonVarp - (VENOM - 3)) * 2) : (v.poisonVarp + 4) / 5;
			line(b, timed("Next " + (venom ? "venom" : "poison") + " hit: " + damage + " in ", v.poisonTicks, v.poisonExact));
			if (!venom)
			{
				// each hit lowers the value by one; the last hit is at value 1
				line(b, timed("Poison wears off in ", (v.poisonVarp - 1) * POISON_CYCLE + v.poisonTicks, v.poisonExact));
			}
		}
		if (v.hp < v.hpMax)
		{
			line(b, timed("Next hitpoint in ", v.hpRegenTicks, v.hpRegenExact));
		}
		else if (v.hp > v.hpMax)
		{
			line(b, timed("Boost drops by 1 in ", v.hpRegenTicks, v.hpRegenExact));
		}
		return b.length() == 0 ? null : b.toString();
	}

	/** Prayer: time left at the current drain (always an estimate: a restore or a switch changes it) and the bonus. */
	static String prayerText(Vitals v)
	{
		StringBuilder b = new StringBuilder();
		if (v.prayer == 0)
		{
			line(b, "No prayer points left");
		}
		else if (!v.anyPrayerOn)
		{
			line(b, "No prayer on");
		}
		else
		{
			OptionalInt s = v.prayerSeconds;
			line(b, "Time left: " + (s.isPresent() ? seconds(s.getAsInt()) : "?") + EST);
			if (v.regenPotionActive)
			{
				line(b, "Drain only. Potion restores extra points.");
			}
		}
		// an item RuneLite has no stats for counts 0 here: the sum is then labelled, never shown as exact (R5)
		line(b, "Prayer bonus: " + (v.prayerBonus >= 0 ? "+" : "") + v.prayerBonus + (v.prayerBonusKnown ? "" : EST));
		return b.toString();
	}

	/** Special attack: stacked resources, what the current energy covers, and the time to full energy. */
	static String specText(Vitals v)
	{
		StringBuilder b = new StringBuilder();
		int e = v.specEnergy;
		int period = Math.max(1, v.specRegenPeriod);
		boolean exact = v.specRegenExact;
		if (v.soulreaperWielded)
		{
			line(b, "Soulreaper stacks: " + v.soulStacks + "/5");
		}
		if (v.rondacheWorn)
		{
			line(b, "Rondache charges: " + v.rondacheCharges + "/20 (10 per attack)");
		}
		OptionalInt costOf = v.weaponHasSpecial && !v.soulreaperWielded ? v.weaponCost : OptionalInt.empty();
		if (costOf.isPresent() && costOf.getAsInt() > 0)
		{
			int cost = costOf.getAsInt();
			int ready = e / cost;
			int most = 100 / cost;
			line(b, "Energy for " + ready + (ready == 1 ? " special attack" : " special attacks"));
			if (e < 100 && ready < most)
			{
				int ticks = ticksToReach(e, cost * (ready + 1), v.specRegenTicks, period);
				line(b, timed("Energy for another in ", ticks, exact));
			}
		}
		if (e < 100)
		{
			line(b, timed("Full energy in ", ticksToReach(e, 100, v.specRegenTicks, period), exact));
		}
		return b.length() == 0 ? null : b.toString();
	}

	/** Ticks until the energy reaches the target in +10 % steps: the step pending now, then whole periods. */
	private static int ticksToReach(int energy, int target, int ticksLeft, int period)
	{
		int steps = (target - energy + 9) / 10;
		return steps <= 0 ? 0 : Math.max(1, ticksLeft) + (steps - 1) * period;
	}

	/** What the run estimate needs beyond the reading; read from the game only while the run ring is hovered. */
	static final class RunInputs
	{
		final int weight;
		final int agility;
		final boolean stamina;
		final boolean enduranceRing;
		/** The ring's charges as core Run Energy keeps them (RS profile); null = unknown. */
		final Integer enduranceCharges;
		final int gracefulBoost;

		RunInputs(int weight, int agility, boolean stamina, boolean enduranceRing, Integer enduranceCharges, int gracefulBoost)
		{
			this.weight = weight;
			this.agility = agility;
			this.stamina = stamina;
			this.enduranceRing = enduranceRing;
			this.enduranceCharges = enduranceCharges;
			this.gracefulBoost = gracefulBoost;
		}
	}

	private static final int ENDURANCE_PASSIVE = 500;

	/** Run: time to empty while running and to full while resting (core Run Energy's formulas), and the weight. */
	static String runText(int energy, RunInputs in)
	{
		StringBuilder b = new StringBuilder();
		int w = Math.min(Math.max(in.weight, 0), 64);
		int loss = (int) ((60 + (67 * w / 64)) * (1 - in.agility / 300.0));
		if (in.stamina)
		{
			loss *= 0.3;
		}
		else if (in.enduranceRing && in.enduranceCharges != null && in.enduranceCharges >= ENDURANCE_PASSIVE)
		{
			loss *= 0.85; // the ring's passive (not with a stamina), as core Run Energy
		}
		if (energy <= 0)
		{
			line(b, "Run energy empty");
		}
		else if (!in.stamina && in.enduranceRing && in.enduranceCharges == null)
		{
			// the passive needs 500 charges, which only core Run Energy tracks: no number rather than a wrong one
			line(b, "Run to empty: ?" + EST);
		}
		else
		{
			int ticks = (int) Math.ceil(energy / (double) Math.max(1, loss));
			line(b, "Run to empty: " + clock(ticks) + EST);
		}
		if (energy < 10000)
		{
			double rate = (25 + in.agility / 6.0) * (1.0 + in.gracefulBoost / 100.0);
			line(b, "Rest to full: " + seconds((int) Math.ceil((10000 - energy) / rate)) + EST);
		}
		line(b, "Weight: " + in.weight + " kg");
		return b.toString();
	}

	private static void line(StringBuilder b, String s)
	{
		if (b.length() > 0)
		{
			b.append(BR);
		}
		b.append(s);
	}

	// ---- run inputs from the game ----

	private RunInputs runInputs(Vitals v)
	{
		ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		Item[] items = worn == null ? new Item[0] : worn.getItems();
		return new RunInputs(client.getWeight(), client.getBoostedSkillLevel(Skill.AGILITY), v.stamina,
			worn != null && worn.count(ItemID.RING_OF_ENDURANCE) == 1, enduranceCharges.get(), gracefulBoost(items));
	}

	/** Core Run Energy's graceful pieces: slot, boost, base items (all variations count). */
	private static final int[][] GRACEFUL = {
		{EquipmentInventorySlot.HEAD.getSlotIdx(), 3, ItemID.GRACEFUL_HOOD},
		{EquipmentInventorySlot.BODY.getSlotIdx(), 4, ItemID.GRACEFUL_TOP},
		{EquipmentInventorySlot.LEGS.getSlotIdx(), 4, ItemID.GRACEFUL_LEGS},
		{EquipmentInventorySlot.GLOVES.getSlotIdx(), 3, ItemID.GRACEFUL_GLOVES},
		{EquipmentInventorySlot.BOOTS.getSlotIdx(), 3, ItemID.GRACEFUL_BOOTS},
		{EquipmentInventorySlot.CAPE.getSlotIdx(), 3, ItemID.GRACEFUL_CAPE, ItemID.SKILLCAPE_AGILITY, ItemID.SKILLCAPE_MAX_WORN},
	};
	private static final int FULL_SET_BONUS = 10;
	private static volatile Set<Integer>[] gracefulItems;

	@SuppressWarnings("unchecked")
	private static Set<Integer>[] gracefulItems()
	{
		Set<Integer>[] g = gracefulItems;
		if (g == null)
		{
			g = new Set[GRACEFUL.length];
			for (int i = 0; i < GRACEFUL.length; i++)
			{
				g[i] = new HashSet<>();
				for (int k = 2; k < GRACEFUL[i].length; k++)
				{
					g[i].addAll(ItemVariationMapping.getVariations(GRACEFUL[i][k]));
				}
			}
			gracefulItems = g;
		}
		return g;
	}

	static int gracefulBoost(Item[] items)
	{
		Set<Integer>[] sets = gracefulItems();
		int boost = 0;
		int total = 0;
		for (int i = 0; i < GRACEFUL.length; i++)
		{
			int slot = GRACEFUL[i][0];
			total += GRACEFUL[i][1];
			if (slot < items.length && items[slot] != null && sets[i].contains(items[slot].getId()))
			{
				boost += GRACEFUL[i][1];
			}
		}
		return boost == total ? boost + FULL_SET_BONUS : boost;
	}
}
