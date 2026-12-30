package com.superorbs.data;

import java.util.OptionalInt;

/**
 * One reading of everything the orbs show: raw game values (read on the client thread by
 * {@link VitalsCollector}) plus the timers' outputs at that moment. Only its {@link Builder} writes it, before
 * anyone else sees it.
 */
public final class Vitals
{
	/** Not logged in: nothing is drawn. */
	public static final Vitals LOGGED_OUT = builder().loggedIn(false).build();

	public boolean loggedIn = true;
	/** The frame (BeforeRender counter) this reading was taken in; -1 for a reading made outside a frame. */
	public long frame = -1;
	/** Boosted and real hitpoints. */
	public int hp = 99;
	public int hpMax = 99;
	/** Hitpoints before the hit of the last game tick; 0 without one. */
	public int hpBeforeHit;
	/** Boosted and real prayer. */
	public int prayer = 99;
	public int prayerMax = 99;
	public boolean warming;
	/** Run energy 0..100 (the game's 0..10000 divided by 100, as the game's own orb shows it). */
	public int runEnergy = 100;
	/** Run energy as the client reports it, 0..10000 (the run ring shows the hundredths). */
	public int runEnergyRaw = -1;
	public boolean running;
	public boolean stamina;
	/** Ticks of running left while run energy goes down; 0 = it does not, -1 = unknown (see {@link VitalsCollector#runTicks}). */
	public int runTicksLeft;
	/** Stamina time left as a fraction of the longest time seen since it started, 0..1. */
	public double staminaProgress;
	/** Ticks left of the potion; 0 = none. */
	public int staminaTicks, potionTicks;
	/** Special attack energy 0..100. */
	public int specEnergy = 100;
	public boolean specArmed;
	public int weaponId = -1;
	/** The worn items were read at least once since login: an unknown weapon is never taken for "no special". */
	public boolean weaponKnown = true;
	/** The game's own spec item list (enum 906) has the weapon. */
	public boolean weaponHasSpecial;
	/** Energy cost of the weapon's special, from the cost table; empty when unknown. */
	public OptionalInt weaponCost = OptionalInt.empty();
	/** Special attack energy in tenths of a percent. */
	public int specRaw = 1000;
	/** Liquid adrenaline (Tombs of Amascut): a special costs half. */
	public boolean halfCost;
	public boolean soulreaperWielded;
	public int soulStacks;
	public boolean rondacheWorn;
	public int rondacheCharges;
	public boolean anyPrayerOn;
	/** Game ticks since the last prayer turned off: 0 on the first tick without one; 999 = none seen. */
	public int prayerOffTicks = 999;
	public int poisonVarp;
	public int diseaseVarp;
	public boolean poisonActive;
	public double poisonHitProgress;
	public boolean poisonExact;
	public double hpRegenProgress;
	public boolean hpRegenExact;
	/** A worn Hitpoints or max cape also heals, on a clock of its own that nothing shows. */
	public boolean capeHeals;
	/** Hitpoints at which each of these, worn or active, triggers; 0 = not there. */
	public int redemptionAt, lifeAt, phoenixAt;
	public double specRegenProgress;
	public boolean specRegenExact;
	public double drainProgress;
	public OptionalInt prayerSeconds = OptionalInt.empty();
	public OptionalInt prayerTicks = OptionalInt.empty();
	public boolean regenPotionActive;
	public double regenPotionProgress;
	/** Points one dose of the best carried prayer restore gives (0 = none carried); for the dose ghost. */
	public int doseRestore;
	public String doseName;
	/** A prayer regeneration potion is in the inventory. */
	public boolean regenPotionCarried;
	/** The game's quick-prayers switch is on (read every frame). */
	public boolean quickPrayersOn;
	public boolean steadyQuickPrayer;
	/** Game ticks in a row the quick prayers have been off (0 while on). */
	public int quickPrayerOffTicks;
	/** Map region the player stands in (the template region in an instance); -1 = unknown. */
	public int region = -1;
	/** Task 11 (hover boxes): game ticks to the next hitpoint change, spec +10 % and poison hit; 0 = not known. */
	public int hpRegenTicks;
	public int specRegenTicks;
	/** Ticks between two spec regenerations (50, 25 with Lightbearer). */
	public int specRegenPeriod = 50;
	public int poisonTicks;
	/** Equipment prayer bonus (as the drain counter uses it). */
	public int prayerBonus;
	/** False when a worn item has no stats in RuneLite (it counts 0 in the sum). */
	public boolean prayerBonusKnown = true;

	private Vitals()
	{
	}

	/** What one special costs now, in tenths of a percent; 0 = unknown, or paid with something else. */
	public int specCost()
	{
		return weaponHasSpecial && !soulreaperWielded ? weaponCost.orElse(0) * (halfCost ? 5 : 10) : 0;
	}

	/** Ticks until the energy reaches the target in +10 % steps: the step pending now, then whole periods. */
	public int ticksToReach(int target)
	{
		int steps = (target - specRaw + 99) / 100;
		return steps <= 0 ? 0 : Math.max(1, specRegenTicks) + (steps - 1) * specRegenPeriod;
	}

	/** How many specials the energy pays for. The dragon hasta (the only 5 %) uses the whole bar at once. */
	public int specials(int energy)
	{
		int cost = specCost();
		return cost <= 0 ? 0 : weaponCost.getAsInt() == 5 ? Math.min(1, energy / cost) : energy / cost;
	}

	/** Defaults: logged in, everything full, nothing on, unarmed. */
	public static Builder builder()
	{
		return new Builder();
	}

	/** Fills one reading; nothing writes to it after {@link #build()}. */
	public static final class Builder
	{
		final Vitals v = new Vitals();

		public Builder frame(long value)
		{
			v.frame = value;
			return this;
		}

		public Builder loggedIn(boolean value)
		{
			v.loggedIn = value;
			return this;
		}

		public Builder hp(int current, int max)
		{
			v.hp = current;
			v.hpMax = max;
			return this;
		}

		public Builder prayer(int current, int max)
		{
			v.prayer = current;
			v.prayerMax = max;
			return this;
		}

		public Builder run(int energy, boolean isRunning)
		{
			v.runEnergy = energy;
			v.running = isRunning;
			return this;
		}

		/** The client's 0..10000 energy; without it the whole-percent value times 100 is used. */
		public Builder runRaw(int raw)
		{
			v.runEnergyRaw = raw;
			return this;
		}

		public Builder stamina(boolean active, double progress)
		{
			v.stamina = active;
			v.staminaProgress = progress;
			return this;
		}

		public Builder spec(int energy, boolean armed)
		{
			v.specEnergy = energy;
			v.specRaw = energy * 10;
			v.specArmed = armed;
			return this;
		}

		public Builder weaponKnown(boolean value)
		{
			v.weaponKnown = value;
			return this;
		}

		public Builder weapon(int id, boolean hasSpecial, OptionalInt cost)
		{
			v.weaponId = id;
			v.weaponHasSpecial = hasSpecial;
			v.weaponCost = cost == null ? OptionalInt.empty() : cost;
			return this;
		}

		public Builder soulreaper(boolean wielded, int stacks)
		{
			v.soulreaperWielded = wielded;
			v.soulStacks = stacks;
			return this;
		}

		public Builder rondache(boolean worn, int charges)
		{
			v.rondacheWorn = worn;
			v.rondacheCharges = charges;
			return this;
		}

		public Builder prayerOffTicks(int value)
		{
			v.prayerOffTicks = value;
			return this;
		}

		public Builder anyPrayerOn(boolean value)
		{
			v.anyPrayerOn = value;
			return this;
		}

		public Builder conditions(int poison, int disease)
		{
			v.poisonVarp = poison;
			v.diseaseVarp = disease;
			return this;
		}

		public Builder poisonTimer(boolean active, double progress, boolean exact)
		{
			v.poisonActive = active;
			v.poisonHitProgress = progress;
			v.poisonExact = exact;
			return this;
		}

		public Builder hpRegen(double progress, boolean exact)
		{
			v.hpRegenProgress = progress;
			v.hpRegenExact = exact;
			return this;
		}

		public Builder capeHeals(boolean value)
		{
			v.capeHeals = value;
			return this;
		}

		public Builder specRegen(double progress, boolean exact)
		{
			v.specRegenProgress = progress;
			v.specRegenExact = exact;
			return this;
		}

		public Builder drain(double progress, OptionalInt seconds, OptionalInt ticks)
		{
			v.drainProgress = progress;
			v.prayerSeconds = seconds == null ? OptionalInt.empty() : seconds;
			v.prayerTicks = ticks == null ? OptionalInt.empty() : ticks;
			return this;
		}

		public Builder regenPotion(boolean active, double progress)
		{
			v.regenPotionActive = active;
			v.regenPotionProgress = progress;
			return this;
		}

		/** What the inventory holds for prayer: one dose's restore (0 = none) and whether a regen potion is there. */
		public Builder carried(int restorePerDose, boolean regenPotion)
		{
			v.doseRestore = restorePerDose;
			v.regenPotionCarried = regenPotion;
			return this;
		}

		public Builder quickPrayers(boolean on, int ticksOff)
		{
			v.quickPrayersOn = on;
			v.quickPrayerOffTicks = ticksOff;
			return this;
		}

		public Builder steadyQuickPrayer(boolean value)
		{
			v.steadyQuickPrayer = value;
			return this;
		}

		public Builder region(int value)
		{
			v.region = value;
			return this;
		}

		/** Task 11: ticks left on the regeneration and poison clocks (for the hover boxes). */
		public Builder ticksLeft(int hpRegen, int specRegen, int specPeriod, int poison)
		{
			v.hpRegenTicks = hpRegen;
			v.specRegenTicks = specRegen;
			v.specRegenPeriod = specPeriod;
			v.poisonTicks = poison;
			return this;
		}

		public Builder prayerBonus(int value, boolean known)
		{
			v.prayerBonus = value;
			v.prayerBonusKnown = known;
			return this;
		}

		public Vitals build()
		{
			if (v.runEnergyRaw < 0)
				v.runEnergyRaw = v.runEnergy * 100;
			return v;
		}
	}
}
