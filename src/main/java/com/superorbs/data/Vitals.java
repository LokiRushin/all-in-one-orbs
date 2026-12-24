package com.superorbs.data;

import java.util.OptionalInt;

/**
 * One immutable reading of everything the orbs show: raw game values (read on the client thread by
 * {@link VitalsCollector}) plus the timers' outputs at that moment. The state builder only ever reads this.
 */
public final class Vitals
{
	/** Not logged in: nothing is drawn. */
	public static final Vitals LOGGED_OUT = builder().loggedIn(false).build();

	public final boolean loggedIn;
	/** The frame (BeforeRender counter) this reading was taken in; -1 for a reading made outside a frame. */
	public final long frame;
	/** Boosted and real hitpoints. */
	public final int hp;
	public final int hpMax;
	/** Boosted and real prayer. */
	public final int prayer;
	public final int prayerMax;
	public final boolean warming;
	/** Run energy 0..100 (the game's 0..10000 divided by 100, as the game's own orb shows it). */
	public final int runEnergy;
	/** Run energy as the client reports it, 0..10000 (the run ring shows the hundredths). */
	public final int runEnergyRaw;
	public final boolean running;
	public final boolean stamina;
	/** Ticks of running left while run energy goes down; 0 = it does not, -1 = unknown (see {@link VitalsCollector#runTicks}). */
	public final int runTicksLeft;
	/** Stamina time left as a fraction of the longest time seen since it started, 0..1. */
	public final double staminaProgress;
	/** Special attack energy 0..100. */
	public final int specEnergy;
	public final boolean specArmed;
	public final int weaponId;
	/** The worn items were read at least once since login: an unknown weapon is never taken for "no special". */
	public final boolean weaponKnown;
	/** The game's own spec item list (enum 906) has the weapon. */
	public final boolean weaponHasSpecial;
	/** Energy cost of the weapon's special, from the cost table; empty when unknown. */
	public final OptionalInt weaponCost;
	public final boolean soulreaperWielded;
	public final int soulStacks;
	public final boolean rondacheWorn;
	public final int rondacheCharges;
	public final boolean anyPrayerOn;
	/** Game ticks since the last prayer turned off: 0 on the first tick without one; 999 = none seen. */
	public final int prayerOffTicks;
	public final int poisonVarp;
	public final int diseaseVarp;
	public final boolean poisonActive;
	public final double poisonHitProgress;
	public final boolean poisonExact;
	public final double hpRegenProgress;
	public final boolean hpRegenExact;
	/** A worn Hitpoints or max cape also heals, on a clock of its own that nothing shows. */
	public final boolean capeHeals;
	public final double specRegenProgress;
	public final boolean specRegenExact;
	public final double drainProgress;
	public final OptionalInt prayerSeconds;
	public final OptionalInt prayerTicks;
	public final boolean regenPotionActive;
	public final double regenPotionProgress;
	/** Points one dose of the best carried prayer restore gives (0 = none carried); for the dose ghost. */
	public final int doseRestore;
	public final String doseName;
	/** A prayer regeneration potion is in the inventory. */
	public final boolean regenPotionCarried;
	/** The game's quick-prayers switch is on (read every frame). */
	public final boolean quickPrayersOn;
	public final boolean steadyQuickPrayer;
	/** Game ticks in a row the quick prayers have been off (0 while on). */
	public final int quickPrayerOffTicks;
	/** Map region the player stands in (the template region in an instance); -1 = unknown. */
	public final int region;
	/** Task 11 (hover boxes): game ticks to the next hitpoint change, spec +10 % and poison hit; 0 = not known. */
	public final int hpRegenTicks;
	public final int specRegenTicks;
	/** Ticks between two spec regenerations (50, 25 with Lightbearer). */
	public final int specRegenPeriod;
	public final int poisonTicks;
	/** Equipment prayer bonus (as the drain counter uses it). */
	public final int prayerBonus;
	/** False when a worn item has no stats in RuneLite (it counts 0 in the sum). */
	public final boolean prayerBonusKnown;

	private Vitals(Builder b)
	{
		loggedIn = b.loggedIn;
		frame = b.frame;
		hp = b.hp;
		hpMax = b.hpMax;
		prayer = b.prayer;
		prayerMax = b.prayerMax;
		warming = b.warming;
		runEnergy = b.runEnergy;
		runEnergyRaw = b.runEnergyRaw >= 0 ? b.runEnergyRaw : b.runEnergy * 100;
		running = b.running;
		runTicksLeft = b.runTicksLeft;
		stamina = b.stamina;
		staminaProgress = b.staminaProgress;
		specEnergy = b.specEnergy;
		specArmed = b.specArmed;
		weaponId = b.weaponId;
		weaponKnown = b.weaponKnown;
		weaponHasSpecial = b.weaponHasSpecial;
		weaponCost = b.weaponCost;
		soulreaperWielded = b.soulreaperWielded;
		soulStacks = b.soulStacks;
		rondacheWorn = b.rondacheWorn;
		rondacheCharges = b.rondacheCharges;
		anyPrayerOn = b.anyPrayerOn;
		prayerOffTicks = b.prayerOffTicks;
		poisonVarp = b.poisonVarp;
		diseaseVarp = b.diseaseVarp;
		poisonActive = b.poisonActive;
		poisonHitProgress = b.poisonHitProgress;
		poisonExact = b.poisonExact;
		hpRegenProgress = b.hpRegenProgress;
		hpRegenExact = b.hpRegenExact;
		capeHeals = b.capeHeals;
		specRegenProgress = b.specRegenProgress;
		specRegenExact = b.specRegenExact;
		drainProgress = b.drainProgress;
		prayerSeconds = b.prayerSeconds;
		prayerTicks = b.prayerTicks;
		regenPotionActive = b.regenPotionActive;
		regenPotionProgress = b.regenPotionProgress;
		doseRestore = b.doseRestore;
		doseName = b.doseName;
		regenPotionCarried = b.regenPotionCarried;
		quickPrayersOn = b.quickPrayersOn;
		steadyQuickPrayer = b.steadyQuickPrayer;
		quickPrayerOffTicks = b.quickPrayerOffTicks;
		region = b.region;
		hpRegenTicks = b.hpRegenTicks;
		specRegenTicks = b.specRegenTicks;
		specRegenPeriod = b.specRegenPeriod;
		poisonTicks = b.poisonTicks;
		prayerBonus = b.prayerBonus;
		prayerBonusKnown = b.prayerBonusKnown;
	}

	/** Defaults: logged in, everything full, nothing on, unarmed. */
	public static Builder builder()
	{
		return new Builder();
	}

	public static final class Builder
	{
		private boolean loggedIn = true;
		private long frame = -1;
		private int hp = 99;
		private int hpMax = 99;
		private int prayer = 99;
		boolean warming;
		private int prayerMax = 99;
		private int runEnergy = 100;
		private int runEnergyRaw = -1;
		private boolean running;
		int runTicksLeft;
		private boolean stamina;
		private double staminaProgress;
		private int specEnergy = 100;
		private boolean specArmed;
		private int weaponId = -1;
		private boolean weaponKnown = true;
		private boolean weaponHasSpecial;
		private OptionalInt weaponCost = OptionalInt.empty();
		private boolean soulreaperWielded;
		private int soulStacks;
		private boolean rondacheWorn;
		private int rondacheCharges;
		private boolean anyPrayerOn;
		private int prayerOffTicks = 999;
		private int poisonVarp;
		private int diseaseVarp;
		private boolean poisonActive;
		private double poisonHitProgress;
		private boolean poisonExact;
		private double hpRegenProgress;
		private boolean hpRegenExact;
		private boolean capeHeals;
		private double specRegenProgress;
		private boolean specRegenExact;
		private double drainProgress;
		private OptionalInt prayerSeconds = OptionalInt.empty();
		private OptionalInt prayerTicks = OptionalInt.empty();
		private boolean regenPotionActive;
		private double regenPotionProgress;
		private int doseRestore;
		String doseName;
		private boolean regenPotionCarried;
		private boolean quickPrayersOn;
		private boolean steadyQuickPrayer;
		private int quickPrayerOffTicks;
		private int region = -1;
		private int hpRegenTicks;
		private int specRegenTicks;
		private int specRegenPeriod = 50;
		private int poisonTicks;
		private int prayerBonus;
		private boolean prayerBonusKnown = true;

		public Builder frame(long v)
		{
			frame = v;
			return this;
		}

		public Builder loggedIn(boolean v)
		{
			loggedIn = v;
			return this;
		}

		public Builder hp(int current, int max)
		{
			hp = current;
			hpMax = max;
			return this;
		}

		public Builder prayer(int current, int max)
		{
			prayer = current;
			prayerMax = max;
			return this;
		}

		public Builder run(int energy, boolean isRunning)
		{
			runEnergy = energy;
			running = isRunning;
			return this;
		}

		/** The client's 0..10000 energy; without it the whole-percent value times 100 is used. */
		public Builder runRaw(int raw)
		{
			runEnergyRaw = raw;
			return this;
		}

		public Builder stamina(boolean active, double progress)
		{
			stamina = active;
			staminaProgress = progress;
			return this;
		}

		public Builder spec(int energy, boolean armed)
		{
			specEnergy = energy;
			specArmed = armed;
			return this;
		}

		public Builder weaponKnown(boolean v)
		{
			weaponKnown = v;
			return this;
		}

		public Builder weapon(int id, boolean hasSpecial, OptionalInt cost)
		{
			weaponId = id;
			weaponHasSpecial = hasSpecial;
			weaponCost = cost == null ? OptionalInt.empty() : cost;
			return this;
		}

		public Builder soulreaper(boolean wielded, int stacks)
		{
			soulreaperWielded = wielded;
			soulStacks = stacks;
			return this;
		}

		public Builder rondache(boolean worn, int charges)
		{
			rondacheWorn = worn;
			rondacheCharges = charges;
			return this;
		}

		public Builder prayerOffTicks(int v)
		{
			prayerOffTicks = v;
			return this;
		}

		public Builder anyPrayerOn(boolean v)
		{
			anyPrayerOn = v;
			return this;
		}

		public Builder conditions(int poison, int disease)
		{
			poisonVarp = poison;
			diseaseVarp = disease;
			return this;
		}

		public Builder poisonTimer(boolean active, double progress, boolean exact)
		{
			poisonActive = active;
			poisonHitProgress = progress;
			poisonExact = exact;
			return this;
		}

		public Builder hpRegen(double progress, boolean exact)
		{
			hpRegenProgress = progress;
			hpRegenExact = exact;
			return this;
		}

		public Builder capeHeals(boolean v)
		{
			capeHeals = v;
			return this;
		}

		public Builder specRegen(double progress, boolean exact)
		{
			specRegenProgress = progress;
			specRegenExact = exact;
			return this;
		}

		public Builder drain(double progress, OptionalInt seconds, OptionalInt ticks)
		{
			drainProgress = progress;
			prayerSeconds = seconds == null ? OptionalInt.empty() : seconds;
			prayerTicks = ticks == null ? OptionalInt.empty() : ticks;
			return this;
		}

		public Builder regenPotion(boolean active, double progress)
		{
			regenPotionActive = active;
			regenPotionProgress = progress;
			return this;
		}

		/** What the inventory holds for prayer: one dose's restore (0 = none) and whether a regen potion is there. */
		public Builder carried(int restorePerDose, boolean regenPotion)
		{
			doseRestore = restorePerDose;
			regenPotionCarried = regenPotion;
			return this;
		}

		public Builder quickPrayers(boolean on, int ticksOff)
		{
			quickPrayersOn = on;
			quickPrayerOffTicks = ticksOff;
			return this;
		}

		public Builder steadyQuickPrayer(boolean value)
		{
			steadyQuickPrayer = value;
			return this;
		}

		public Builder region(int v)
		{
			region = v;
			return this;
		}

		/** Task 11: ticks left on the regeneration and poison clocks (for the hover boxes). */
		public Builder ticksLeft(int hpRegen, int specRegen, int specPeriod, int poison)
		{
			hpRegenTicks = hpRegen;
			specRegenTicks = specRegen;
			specRegenPeriod = specPeriod;
			poisonTicks = poison;
			return this;
		}

		public Builder prayerBonus(int v, boolean known)
		{
			prayerBonus = v;
			prayerBonusKnown = known;
			return this;
		}

		public Vitals build()
		{
			return new Vitals(this);
		}
	}
}
