package com.superorbs;

/**
 * The registry of preset-owned tick boxes. Each constant carries a config key, a section id,
 * and which presets switch it on (three characters for Minimal / PvM / Everything: x = on, - = off).
 */
public enum Feature
{
	GROUP_ORBS("groupOrbs", "", "xxx"),
	ORB_ENABLED_HP("orbEnabled_HP", "layout", "xxx"),
	ORB_ENABLED_PRAYER("orbEnabled_PRAYER", "layout", "xxx"),
	ORB_ENABLED_RUN("orbEnabled_RUN", "layout", "xxx"),
	ORB_ENABLED_SPEC("orbEnabled_SPEC", "layout", "xxx"),
	ORB_ENABLED_COMPASS("orbEnabled_COMPASS", "layout", "xxx"),
	ORB_ENABLED_WORLD_MAP("orbEnabled_WORLD_MAP", "layout", "xxx"),
	ORB_ENABLED_XP_ORB("orbEnabled_XP_ORB", "layout", "xxx"),
	NO_CLICK_THROUGH("noClickThrough", "layout", "xxx"),
	MINIMAP_TOGGLE_MENU("minimapToggleMenu", "minimap", "xxx"),
	MINIMAP_TOGGLE_BUTTON("minimapToggleButton", "minimap", "---"),
	HIDE_WITH_SIDE_PANEL("hideWithSidePanel", "layout", "---"),
	DETACHED_MINIMAP("detachedMinimap", "minimap", "xxx"),
	DIM_WHEN_OFF("dimWhenOff", "look", "xxx"),
	SHOW_NUMBER_HP("showNumber_HP", "look", "xxx"),
	SHOW_NUMBER_PRAYER("showNumber_PRAYER", "look", "xxx"),
	SHOW_NUMBER_RUN("showNumber_RUN", "look", "xxx"),
	SHOW_NUMBER_SPEC("showNumber_SPEC", "look", "xxx"),
	SHOW_PERCENT("showPercent", "look", "---"),
	RESTORE_PREVIEW("restorePreview", "look", "---"),
	NUMBER_LEVEL_COLOURS("numberLevelColours", "look", "xxx"),
	REDUCED_MOTION("reducedMotion", "look", "---"),
	HP_COLOUR_RAMP("hpColourRamp", "hitpoints", "---"),
	CONDITION_PATTERNS("conditionPatterns", "look", "---"),
	POISON_COLOUR("poisonColour", "hitpoints", "xxx"),
	VENOM_COLOUR("venomColour", "hitpoints", "xxx"),
	DISEASE_COLOUR("diseaseColour", "hitpoints", "xxx"),
	POISON_HIT_LINE("poisonHitLine", "hitpoints", "xxx"),
	HP_REGEN_LINE("hpRegenLine", "hitpoints", "xxx"),
	LOW_HP_FLASH("lowHpFlash", "alerts", "xxx"),
	LOW_HP_RIM("lowHpRim", "alerts", "---"),
	LAST_HIT("lastHit", "hitpoints", "---"),
	SAFETY_MARKS("safetyMarks", "hitpoints", "---"),
	HP_TOOLTIP("hpTooltip", "hitpoints", "-xx"),
	DRAIN_LINE("drainLine", "prayer", "xxx"),
	REGEN_POTION_LINE("regenPotionLine", "prayer", "xxx"),
	FLICK_LINE("flickLine", "prayer", "xxx"),
	FLICK_DOT("flickDot", "prayer", "-xx"),
	DOSE_GHOST("doseGhost", "prayer", "-xx"),
	LOW_PRAYER_FLASH("lowPrayerFlash", "alerts", "xxx"),
	LOW_PRAYER_PULSE("lowPrayerPulse", "alerts", "---"),
	LOW_PRAYER_RIM("lowPrayerRim", "alerts", "---"),
	LOW_HP_NOTIFY("lowHpNotify", "alerts", "---"),
	LOW_RUN_NOTIFY("lowRunNotify", "alerts", "---"),
	PRAYER_DOSE_PREVIEW("prayerDosePreview", "prayer", "---"),
	LOW_PRAYER_NOTIFY("lowPrayerNotify", "alerts", "--x"),
	QUICK_PRAYER_REMINDER("quickPrayerReminder", "alerts", "--x"),
	REMINDER_TINT("reminderTint", "alerts", "---"),
	REGEN_POTION_REMINDER("regenPotionReminder", "alerts", "-xx"),
	REGEN_POTION_BANNER("regenPotionBanner", "alerts", "---"),
	PRAYER_TOOLTIP("prayerTooltip", "prayer", "-xx"),
	QUICK_PRAYER_PREVIEW("quickPrayerPreview", "prayer", "-xx"),
	FLICK_TRAINER("flickTrainer", "prayer", "---"),
	METRONOME_TICK("metronomeTick", "alerts", "---"),
	METRONOME_TOCK("metronomeTock", "alerts", "---"),
	PRAYER_BAR("prayerBar", "prayer", "---"),
	STAMINA_LINE("staminaLine", "run", "xxx"),
	LOW_RUN_FLASH("lowRunFlash", "alerts", "xxx"),
	LOW_RUN_RIM("lowRunRim", "alerts", "---"),
	RUN_TOOLTIP("runTooltip", "run", "-xx"),
	SPEC_NOTCH("specNotch", "special", "-xx"),
	SPEC_DIM_BELOW_COST("specDimBelowCost", "special", "xxx"),
	ARMED_HALO("armedHalo", "special", "xxx"),
	SPEC_REGEN_LINE("specRegenLine", "special", "xxx"),
	SPEC_SOUL_STACKS("specSoulStacks", "special", "xxx"),
	SPEC_RONDACHE("specRondache", "special", "xxx"),
	NEXT_SPECIAL("nextSpecial", "special", "---"),
	HIDE_SPEC_WITHOUT_SPECIAL("hideSpecWithoutSpecial", "special", "---"),
	SPEC_TOOLTIP("specTooltip", "special", "-xx"),
	HIDE_MINIMAP("hideMinimap", "minimap", "---"),
	OWN_PLACES_WHILE_HIDDEN("ownPlacesWhileHidden", "minimap", "---"),
	HIDE_XP_ORB("hideXpOrb", "hide", "---"),
	HIDE_WORLD_MAP("hideWorldMap", "hide", "---"),
	HIDE_STORE("hideStore", "hide", "---"),
	HIDE_ACTIVITY_ADVISER("hideActivityAdviser", "hide", "---"),
	HIDE_WIKI("hideWiki", "hide", "---"),
	HIDE_COMPASS("hideCompass", "hide", "---"),
	HIDE_LOGOUT_X("hideLogoutX", "hide", "---");

	private final String key;
	private final String section;
	private final String onIn;

	Feature(String key, String section, String onIn)
	{
		this.key = key;
		this.section = section;
		this.onIn = onIn;
	}

	public String key()
	{
		return key;
	}

	/** Id of the config section this toggle lives in (see {@link SuperOrbsConfig}); "" = above the sections. */
	public String section()
	{
		return section;
	}

	/**
	 * Whether Minimal / PvM / Everything write this tick box. A preset only
	 * means "which features the orbs have": the feature sections (Hitpoints, Prayer, Run, Special attack, Alerts and
	 * sounds) are owned; placement (Together/Separate), which orbs show, the hide boxes, the minimap toggles, the number
	 * look and Reduced motion are the player's own and a preset click never changes them.
	 */
	public boolean presetOwned()
	{
		if (this == LOW_HP_NOTIFY || this == LOW_RUN_NOTIFY)
			return false; // keep custom notification settings
		switch (section)
		{
		case "layout":
		case "minimap":
		case "hide":
		case "look":
		case "":
			return false;
		default:
			return true;
		}
	}

	public boolean defaultIn(Preset p)
	{
		switch (p)
		{
			case MINIMAL:
				return onIn.charAt(0) == 'x';
			case PVM:
				return onIn.charAt(1) == 'x';
			case EVERYTHING:
				return onIn.charAt(2) == 'x';
			default:
				return false;
		}
	}
}
