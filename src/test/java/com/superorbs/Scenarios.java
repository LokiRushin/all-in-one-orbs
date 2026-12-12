package com.superorbs;

import com.superorbs.model.Orb;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.runelite.api.HitsplatID;
import net.runelite.api.Prayer;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;

/**
 * One game situation per feature: fake game state in, frames out (see {@link GameToScreen}). The situation is the
 * smallest one in which the feature has something to show; the matrix test flips only that feature's tick box.
 */
public final class Scenarios
{
	private Scenarios()
	{
	}

	public static final class Scenario
	{
		public final String what;
		public final Map<String, Object> overrides;
		public final Consumer<GameToScreen> run;

		Scenario(String what, Map<String, Object> overrides, Consumer<GameToScreen> run)
		{
			this.what = what;
			this.overrides = overrides;
			this.run = run;
		}
	}

	public static Scenario s(String what, Consumer<GameToScreen> run)
	{
		return new Scenario(what, Collections.emptyMap(), run);
	}

	public static Scenario s(String what, Map<String, Object> overrides, Consumer<GameToScreen> run)
	{
		return new Scenario(what, overrides, run);
	}

	public static Map<String, Object> with(Object... kv)
	{
		Map<String, Object> m = new HashMap<>();
		for (int i = 0; i < kv.length; i += 2)
		{
			m.put((String) kv[i], kv[i + 1]);
		}
		return m;
	}

	/** Task 10: a perfect flick (two clicks at 100 and 250 ms), the next tick, one click at 50 ms, a frame at 200 ms. */
	static void flicking(GameToScreen g)
	{
		g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
		g.after(100).clickQuickPrayers().after(150).clickQuickPrayers();
		g.after(350).tick();
		g.after(50).clickQuickPrayers();
		g.after(150).frame();
	}

	/** Prayer 43/99 with a prayer on and the drain clock calibrated by one observed point lost. */
	/** The game's own icon widget of an orb, showing this sprite (made see-through, as our orb work does). */
	static com.superorbs.nativeorbs.Fake gameIcon(GameToScreen g, int widgetId, int sprite)
	{
		com.superorbs.nativeorbs.Fake f = g.addWidget(widgetId, 0, 0, 20, 20);
		f.opacity = 255;
		org.mockito.Mockito.when(f.w.getSpriteId()).thenReturn(sprite);
		return f;
	}

	static void praying(GameToScreen g)
	{
		// the 24-drain melee prayer: Zeal in its slot once unlocked (Piety's bit is not counted then, as in core RuneLite)
		boolean zeal = g.varbits.getOrDefault(net.runelite.api.gameval.VarbitID.PRAYER_ZEAL_UNLOCKED, 0) != 0;
		g.prayer(44, 99).pray(zeal ? Prayer.ZEAL : Prayer.PIETY).at(100_000).tick();
		g.frame();
		g.ticks(2);
		g.prayer(43, 99).ticks(1);
		g.ticks(2);
	}

	/** Lumbridge (region 12850), quick prayers off for 4 game ticks. */
	static void quickPrayersOffInASavedRegion(GameToScreen g)
	{
		g.standIn(12850).quickPrayers(false).at(100_000).tick();
		g.ticks(4);
	}

	public static final Map<Feature, Scenario> BY_FEATURE = new java.util.EnumMap<>(Feature.class);

	static
	{
		Map<Feature, Scenario> m = BY_FEATURE;
		m.put(Feature.GROUP_ORBS, s("four orbs: one group overlay or four single ones", g -> g.frame()));
		for (Orb o : Orb.STATUS_ORBS)
		{
			m.put(Feature.valueOf("ORB_ENABLED_" + o.name()), s(o + " orb drawn or not", g -> g.frame()));
		}
		m.put(Feature.NO_CLICK_THROUGH, s("the game's orb boxes block clicks or keep their own flag", g -> g.frame()));
		m.put(Feature.DIM_WHEN_OFF, s("prayer off: dim, prayer on: bright", g -> g.prayer(43, 99).frame()));
		m.put(Feature.SHOW_NUMBER_HP, s("HP 42/99", g -> g.hp(42, 99).frame()));
		m.put(Feature.SHOW_NUMBER_PRAYER, s("prayer 43/99", g -> g.prayer(43, 99).frame()));
		m.put(Feature.SHOW_NUMBER_RUN, s("run 60 %", g -> g.energy(6000, true).frame()));
		m.put(Feature.SHOW_NUMBER_SPEC, s("dagger, 40 %", g -> g.wear(ItemID.DRAGON_DAGGER, -1).spec(40).frame()));
		m.put(Feature.SHOW_PERCENT, s("HP 42/99", g -> g.hp(42, 99).frame()));
		m.put(Feature.SHOW_ICONS, s("HP 42/99, the game's heart icon is sprite 1234", g ->
		{
			gameIcon(g, net.runelite.api.gameval.InterfaceID.Orbs.ORB_HEALTH_HEART_ICON, 1234);
			g.hp(42, 99).frame();
		}));
		m.put(Feature.NUMBER_LEVEL_COLOURS, s("HP 30/99", g -> g.hp(30, 99).frame()));
		m.put(Feature.REDUCED_MOTION, s("HP 15/99 flash, 200 ms in", g ->
		{
			g.hp(15, 99).frame();
			g.after(200).frame();
		}));
		m.put(Feature.HP_COLOUR_RAMP, s("HP 50/99", g -> g.hp(50, 99).frame()));
		m.put(Feature.POISON_COLOUR, s("poisoned", g -> g.varp(VarPlayerID.POISON, 6).frame()));
		m.put(Feature.VENOM_COLOUR, s("venomed", g -> g.varp(VarPlayerID.POISON, 1000000).frame()));
		m.put(Feature.DISEASE_COLOUR, s("diseased", g -> g.varp(VarPlayerID.DISEASE, 1).frame()));
		m.put(Feature.POISON_HIT_LINE, s("poisoned, 4 ticks, a poison hit", g ->
		{
			g.varp(VarPlayerID.POISON, 6).at(100_000).tick();
			g.hitsplat(HitsplatID.POISON);
			g.ticks(4);
		}));
		m.put(Feature.HP_REGEN_LINE, s("HP 50/99, 20 ticks of regen", g ->
		{
			g.hp(50, 99).at(100_000).tick();
			g.ticks(20);
		}));
		m.put(Feature.LOW_HP_FLASH, s("HP 15/99, first frame of the flash", g -> g.hp(15, 99).frame()));
		m.put(Feature.LOW_HP_RIM, s("HP 15/99", g -> g.hp(15, 99).frame()));
		m.put(Feature.DRAIN_LINE, s("praying, drain ticks", Scenarios::praying));
		m.put(Feature.REGEN_POTION_LINE, s("regeneration potion, 3 ticks, no prayer", g ->
		{
			g.varbit(VarbitID.PRAYER_REGENERATION_POTION_TIMER, 30).at(100_000).tick();
			g.ticks(3);
		}));
		m.put(Feature.FLICK_LINE, s("praying, 300 ms into a tick", g ->
		{
			g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
			g.after(300).frame();
		}));
		m.put(Feature.FLICK_DOT, s("praying, 50 ms into a tick", g ->
		{
			g.prayer(43, 99).pray(Prayer.PIETY).at(100_000).tick();
			g.after(50).frame();
		}));
		m.put(Feature.DOSE_GHOST, s("prayer 43/99, a prayer potion carried", g ->
			g.prayer(43, 99).carry(ItemID._4DOSEPRAYERRESTORE).frame()));
		m.put(Feature.QUICK_PRAYER_REMINDER, s("quick prayers off 4 ticks in a saved region", with("reminderRegions", "12850"),
			Scenarios::quickPrayersOffInASavedRegion));
		m.put(Feature.REGEN_POTION_REMINDER, s("a prayer regeneration potion carried, none active", g ->
			g.carry(ItemID._3DOSE1PRAYER_REGENERATION).frame()));
		m.put(Feature.REMINDER_TINT, s("quick prayers off 4 ticks in a saved region, reminder rim on",
			with("reminderRegions", "12850", "quickPrayerReminder", true), Scenarios::quickPrayersOffInASavedRegion));
		m.put(Feature.REGEN_POTION_BANNER, s("a prayer regeneration potion carried, none active", g ->
			g.carry(ItemID._3DOSE1PRAYER_REGENERATION).frame()));
		m.put(Feature.LOW_PRAYER_FLASH, s("prayer 5/99", g -> g.prayer(5, 99).frame()));
		m.put(Feature.LOW_PRAYER_RIM, s("prayer 5/99", g -> g.prayer(5, 99).frame()));
		m.put(Feature.LOW_PRAYER_NOTIFY, s("prayer 50 then 5", g ->
		{
			g.prayer(50, 99).frame();
			g.prayer(5, 99).frame();
		}));
		m.put(Feature.STAMINA_LINE, s("stamina potion active, 3 ticks", g ->
		{
			g.energy(6000, true).varbit(VarbitID.STAMINA_ACTIVE, 1).varbit(VarbitID.STAMINA_DURATION, 20).at(100_000).tick();
			g.ticks(3);
		}));
		m.put(Feature.LOW_RUN_FLASH, s("run 10 %", g -> g.energy(1000, true).frame()));
		m.put(Feature.LOW_RUN_RIM, s("run 10 %", g -> g.energy(1000, true).frame()));
		m.put(Feature.SPEC_NOTCH, s("dagger, 60 %", g -> g.wear(ItemID.DRAGON_DAGGER, -1).spec(60).frame()));
		m.put(Feature.SPEC_DIM_BELOW_COST, s("dagger, 20 % (cost 25 %)", g -> g.wear(ItemID.DRAGON_DAGGER, -1).spec(20).frame()));
		m.put(Feature.ARMED_HALO, s("dagger, special armed", g ->
			g.wear(ItemID.DRAGON_DAGGER, -1).spec(60).varp(VarPlayerID.SA_ATTACK, 1).frame()));
		m.put(Feature.SPEC_REGEN_LINE, s("dagger, 40 %, 10 ticks", g ->
		{
			g.wear(ItemID.DRAGON_DAGGER, -1).spec(40).at(100_000).tick();
			g.ticks(10);
		}));
		m.put(Feature.SPEC_SOUL_STACKS, s("soulreaper axe, 3 stacks", g ->
			g.wear(ItemID.SOULREAPER, -1).varp(VarPlayerID.SOULREAPER_STACKS, 3).spec(40).frame()));
		m.put(Feature.SPEC_RONDACHE, s("rondache, 14 charges", g ->
			g.wear(ItemID.ABYSSAL_WHIP, ItemID.RONDACHE).varbit(VarbitID.RONDACHE_CHARGES, 14).spec(70).frame()));
		// Task 10
		m.put(Feature.FLICK_TRAINER, s("praying, two quick-prayer clicks in the zone, a tick, one more click", Scenarios::flicking));
		m.put(Feature.METRONOME_TICK, s("one game tick, then client ticks for 600 ms", g ->
		{
			g.at(100_000).tick();
			g.clientTicksFor(600).frame();
		}));
		m.put(Feature.METRONOME_TOCK, s("one game tick, then client ticks for 600 ms, tock volume 60 %", with("tockVolume", 60), g ->
		{
			g.at(100_000).tick();
			g.clientTicksFor(600).frame();
		}));
		m.put(Feature.PRAYER_BAR, s("prayer 43/99", g -> g.prayer(43, 99).frame()));
		// Task 11: the hover boxes (the mouse on the ring, then a frame)
		m.put(Feature.HP_TOOLTIP, s("HP 50/99, the mouse on the hitpoints ring", g ->
		{
			g.hp(50, 99).frame();
			g.hoverOn(Orb.HP).frame();
		}));
		m.put(Feature.PRAYER_TOOLTIP, s("praying, the mouse on the prayer ring", g ->
		{
			praying(g);
			g.hoverOn(Orb.PRAYER).frame();
		}));
		m.put(Feature.QUICK_PRAYER_PREVIEW, s("Protect from Melee + Piety chosen, the mouse on the prayer ring",
			with("prayerTooltip", true), g ->
			{
				g.varbit(VarbitID.QUICKPRAYER_SELECTED, (1 << 14) | (1 << 26)).prayer(43, 99).frame();
				g.hoverOn(Orb.PRAYER).frame();
			}));
		m.put(Feature.RUN_TOOLTIP, s("run 60 %, the mouse on the run ring", g ->
		{
			g.energy(6000, true).frame();
			g.hoverOn(Orb.RUN).frame();
		}));
		m.put(Feature.SPEC_TOOLTIP, s("dagger, 40 %, the mouse on the spec ring", g ->
		{
			g.wear(ItemID.DRAGON_DAGGER, -1).spec(40).frame();
			g.hoverOn(Orb.SPEC).frame();
		}));
		m.put(Feature.HIDE_SPEC_WITHOUT_SPECIAL, s("whip: no special", g -> g.wear(ItemID.ABYSSAL_WHIP, -1).spec(60).frame()));
	}
}
