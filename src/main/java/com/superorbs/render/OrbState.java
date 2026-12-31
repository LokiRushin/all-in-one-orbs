package com.superorbs.render;

import com.superorbs.model.*;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.*;

/**
 * Everything the painter needs for one orb. Immutable; the painter never reads config.
 */
public final class OrbState
{
	/** The outer rim cue: RED low value, AMBER quick prayers off where asked, SOFT a regen potion to drink (fainter). */
	public enum Breathing
	{
		NONE, RED, AMBER, SOFT
	}

	public final Orb orb;
	public final double fraction;
	/** How full the disc is, 0..1 (the value: hitpoints, points, energy, stacks); drawn flat from the bottom up. */
	public final double level, pulse;
	/** "Opacity", 0..1: how solid the picture is, its number excepted; never see-through while it {@link #tells} something. */
	public final double opacity;
	public final Color ringColour;
	/** The orb colour the disc is drawn from (darkened by the painter); a condition colour while poisoned etc. */
	public final Color discColour;
	public final boolean customRing, customDisc;
	public final boolean dimmed;
	/** "Hide orbs when idle": the orb keeps its place and its button, nothing of it is painted. */
	public final boolean hidden;
	/** The bright phase of the low-value inner flash is showing (the fill is drawn bright; run's white fill turns red). */
	public final boolean flashBright;
	public final String text;
	public final String secondLine;
	public final Color textColour;
	public final boolean textOutline;
	/** What the settings ask for; where there is no room the number is drawn Normal, or inside. */
	public final NumberSize numberSize;
	public final NumberPlace numberPlace;
	/** The widest text each orb's number can have with these settings, where that is not three digits. */
	public final java.util.Map<Orb, String> widest;
	public final Lane lane;
	public final double laneProgress;
	public final boolean classicRing;
	public final boolean solidBorder;
	/** A bar pointing the other way than its own ("bar direction"). */
	public final boolean turned;
	/** A bar's timer rail side (null: the bar's own, {@link BarGeometry#defaultSide}). */
	public final RailSide railSide;
	/** Clear pixels between a bar's rail and its body at normal scale (negative: the default, 1). */
	public final int railGap;
	/** The compass in the square looks: the N E S W ring face instead of the needle. */
	public final boolean compassLetters;
	/** The square looks show the game's (or a resource pack's) compass art instead of their own face. */
	public final boolean compassGameImage;
	/** The compass ring's click wedges and letters (Compass Quadrants features); null = none. */
	public final CompassWedges compassWedges;
	public final Breathing breathing;
	public final boolean flickLit;
	/** Poison, venom or disease marked with a pattern on the fill ("Condition patterns"), not by colour alone. */
	public final HpCondition condition;
	public final OptionalDouble costNotch;
	/** Spec cost mark on the fill: height 0..1 of a short light tick on the disc edge. */
	public final OptionalDouble costMark;
	/** Safety marks on the hitpoints fill, drawn as the cost mark; 0 = none. */
	public final double[] marks;
	public final boolean armedHalo;
	public final OptionalDouble ghostLevel;
	/** Restore preview: where the gained part up to {@link #ghostLevel} starts, 0..1 (NaN: the dose ghost, or none). */
	public final double restoreFrom;
	/** Tick progress 0..1 of the flick line; NaN or negative = no line. */
	public final double flickLineProgress;
	public final Color flickLineColour;
	// Task 10 flick trainer (prayer orb only): the hand's tick progress 0..1 (NaN = no trainer), the target zone as
	// tick fractions (NaN = no zone) and this tick's clicks as tick fractions (never changed once built).
	public final double trainerHand;
	public final double trainerZoneStart;
	public final double trainerZoneEnd;
	public final double[] trainerClicks;
	/** The game's current icon for this orb, already at the ring's size (null = no icon). */
	public final BufferedImage icon;
	public final double iconRotation;
	public final int compassDiameter;
	public final BufferedImage mapBackground;
	public final ClassicOrbArt classicArt;
	public final RingThickness ringThickness;
	public final RimStyle rim;
	public final OrbShape shape;
	/** Bars glow when lit. Other looks glow when retaining the off colour. */
	public final boolean lit, prayerGlow;
	/** "Show orb icons" is "Inside at the top": the icon sits at the top (a long bar: its left end), not the middle. */
	public final boolean iconTop;

	private static final double[] NO_CLICKS = new double[0];

	private OrbState(Builder b)
	{
		orb = b.orb;
		fraction = b.fraction;
		level = b.level;
		pulse = Math.round(b.pulse * 30) / 30.0; // steps too small to see, so the discs are reused
		ringColour = b.ringColour;
		discColour = b.discColour;
		customRing = b.customRing;
		customDisc = b.customDisc;
		dimmed = b.dimmed;
		hidden = b.hidden;
		flashBright = b.flashBright;
		text = b.text;
		secondLine = b.secondLine;
		textColour = b.textColour;
		textOutline = b.textOutline;
		numberSize = b.numberSize;
		numberPlace = b.numberPlace;
		widest = b.widest;
		lane = b.lane;
		laneProgress = b.laneProgress;
		classicRing = b.classicRing;
		solidBorder = b.solidBorder;
		turned = b.turned;
		railSide = b.railSide;
		railGap = b.railGap;
		compassLetters = b.compassLetters;
		compassGameImage = b.compassGameImage;
		compassWedges = b.compassWedges;
		breathing = b.breathing;
		flickLit = b.flickLit;
		condition = b.condition;
		costNotch = b.costNotch;
		costMark = b.costMark;
		marks = b.marks;
		armedHalo = b.armedHalo;
		ghostLevel = b.ghostLevel;
		restoreFrom = b.restoreFrom;
		opacity = tells() ? 1 : b.opacity;
		flickLineProgress = b.flickLineProgress;
		flickLineColour = b.flickLineColour;
		trainerHand = b.trainerHand;
		trainerZoneStart = b.trainerZoneStart;
		trainerZoneEnd = b.trainerZoneEnd;
		trainerClicks = b.trainerClicks;
		icon = b.icon;
		iconRotation = b.iconRotation;
		compassDiameter = b.compassDiameter;
		mapBackground = b.mapBackground;
		classicArt = b.classicArt;
		ringThickness = b.ringThickness;
		rim = b.rim;
		shape = classicArt == null ? b.shape : OrbShape.CIRCLE;
		lit = b.lit;
		prayerGlow = b.prayerGlow;
		iconTop = b.iconTop;
	}

	/** A reminder or a warning on the rim, or a restore preview: shown in full, whatever hides or fades orbs. */
	public boolean tells()
	{
		return breathing != Breathing.NONE || restoreFrom >= 0;
	}

	/** Compares freshly read values for raster reuse. The painter's breathing phase is checked by the caller. */
	public boolean sameVisuals(OrbState other)
	{
		return this == other || other != null && orb == other.orb && hidden == other.hidden && turned == other.turned && numberSize == other.numberSize && numberPlace == other.numberPlace && widest.equals(other.widest) && opacity == other.opacity && same(fraction, other.fraction) && same(level, other.level) && pulse == other.pulse && Objects.equals(ringColour, other.ringColour) && Objects.equals(discColour, other.discColour) && customRing == other.customRing && customDisc == other.customDisc && dimmed == other.dimmed && flashBright == other.flashBright && Objects.equals(text, other.text) && Objects.equals(secondLine, other.secondLine) && Objects.equals(textColour, other.textColour) && textOutline == other.textOutline && lane == other.lane && same(laneProgress, other.laneProgress) && classicRing == other.classicRing && solidBorder == other.solidBorder && compassLetters == other.compassLetters && railSide == other.railSide && railGap == other.railGap && compassGameImage == other.compassGameImage && Objects.equals(compassWedges, other.compassWedges) && breathing == other.breathing && flickLit == other.flickLit && condition == other.condition && costNotch.equals(other.costNotch) && costMark.equals(other.costMark) && armedHalo == other.armedHalo && ghostLevel.equals(other.ghostLevel) && same(restoreFrom, other.restoreFrom) && same(flickLineProgress, other.flickLineProgress) && Objects.equals(flickLineColour, other.flickLineColour) && same(trainerHand, other.trainerHand) && same(trainerZoneStart, other.trainerZoneStart) && same(trainerZoneEnd, other.trainerZoneEnd) && java.util.Arrays.equals(trainerClicks, other.trainerClicks) && icon == other.icon && iconRotation == other.iconRotation && compassDiameter == other.compassDiameter && mapBackground == other.mapBackground && classicArt == other.classicArt && ringThickness == other.ringThickness && shape == other.shape && (classicArt != null && !customRing || rim == other.rim) && lit == other.lit && prayerGlow == other.prayerGlow && iconTop == other.iconTop && Arrays.equals(marks, other.marks);
	}

	private static boolean same(double left, double right)
	{
		return Double.doubleToLongBits(left) == Double.doubleToLongBits(right);
	}

	/** A builder holding every field of this state (change one thing, keep the rest). */
	public Builder toBuilder()
	{
		var b = new Builder();
		b.orb = orb;
		b.fraction = fraction;
		b.level = level;
		b.pulse = pulse;
		b.ringColour = ringColour;
		b.discColour = discColour;
		b.customRing = customRing;
		b.customDisc = customDisc;
		b.dimmed = dimmed;
		b.hidden = hidden;
		b.opacity = opacity;
		b.flashBright = flashBright;
		b.text = text;
		b.secondLine = secondLine;
		b.textColour = textColour;
		b.textOutline = textOutline;
		b.number(numberSize, numberPlace, widest);
		b.lane = lane;
		b.laneProgress = laneProgress;
		b.classicRing = classicRing;
		b.solidBorder = solidBorder;
		b.turned = turned;
		b.railSide = railSide;
		b.railGap = railGap;
		b.compassLetters = compassLetters;
		b.compassGameImage = compassGameImage;
		b.compassWedges = compassWedges;
		b.breathing = breathing;
		b.flickLit = flickLit;
		b.condition = condition;
		b.costNotch = costNotch;
		b.costMark = costMark;
		b.marks = marks;
		b.armedHalo = armedHalo;
		b.ghostLevel = ghostLevel;
		b.restoreFrom = restoreFrom;
		b.flickLineProgress = flickLineProgress;
		b.flickLineColour = flickLineColour;
		b.trainerHand = trainerHand;
		b.trainerZoneStart = trainerZoneStart;
		b.trainerZoneEnd = trainerZoneEnd;
		b.trainerClicks = trainerClicks;
		b.icon = icon;
		b.iconRotation = iconRotation;
		b.compassDiameter = compassDiameter;
		b.mapBackground = mapBackground;
		b.classicArt = classicArt;
		b.ringThickness = ringThickness;
		b.rim = rim;
		b.shape = shape;
		b.lit = lit;
		b.prayerGlow = prayerGlow;
		b.iconTop = iconTop;
		return b;
	}

	public static Builder builder()
	{
		return new Builder();
	}

	public static final class Builder
	{
		private Orb orb = Orb.HP;
		private double fraction;
		private double level = 1.0, pulse, opacity = 1;
		private Color ringColour = Palette.HP_HIGH;
		private Color discColour = Palette.HP_HIGH;
		private boolean customRing, customDisc;
		private boolean dimmed;
		private boolean hidden;
		private boolean flashBright;
		private String text = "";
		private String secondLine = "";
		private Color textColour = Color.WHITE;
		private boolean textOutline;
		private NumberSize numberSize = NumberSize.NORMAL;
		private NumberPlace numberPlace = NumberPlace.INSIDE;
		private java.util.Map<Orb, String> widest = java.util.Map.of();
		private Lane lane = Lane.NONE;
		private double laneProgress;
		private boolean classicRing;
		private boolean solidBorder;
		private boolean turned;
		private RailSide railSide;
		private int railGap = -1;
		private boolean compassLetters;
		private boolean compassGameImage;
		private CompassWedges compassWedges;
		private Breathing breathing = Breathing.NONE;
		private boolean flickLit;
		private HpCondition condition = HpCondition.NONE;
		private OptionalDouble costNotch = OptionalDouble.empty();
		private OptionalDouble costMark = OptionalDouble.empty();
		private double[] marks = NO_CLICKS;
		private boolean armedHalo;
		private OptionalDouble ghostLevel = OptionalDouble.empty();
		private double restoreFrom = Double.NaN;
		private double flickLineProgress = Double.NaN;
		private Color flickLineColour = Color.WHITE;
		private double trainerHand = Double.NaN;
		private double trainerZoneStart = Double.NaN;
		private double trainerZoneEnd = Double.NaN;
		private double[] trainerClicks = NO_CLICKS;
		private BufferedImage icon;
		private double iconRotation;
		private int compassDiameter;
		private BufferedImage mapBackground;
		private ClassicOrbArt classicArt;
		private RingThickness ringThickness = RingThickness.NORMAL;
		private RimStyle rim = RimStyle.DARK;
		private OrbShape shape = OrbShape.CIRCLE;
		private boolean lit, prayerGlow;
		private boolean iconTop;
		public Builder prayerGlow(boolean v)
		{
			prayerGlow = v;
			return this;
		}
		public Builder lit(boolean v)
		{
			lit = v;
			return this;
		}

		public Builder iconTop(boolean v)
		{
			iconTop = v;
			return this;
		}

		public Builder look(OrbLook value)
		{
			shape = OrbShape.forLook(value);
			return this;
		}

		public Builder rim(RimStyle value)
		{
			rim = value == null ? RimStyle.DARK : value;
			return this;
		}

		public Builder ringThickness(RingThickness value)
		{
			ringThickness = value == null ? RingThickness.NORMAL : value;
			return this;
		}

		public Builder classicArt(ClassicOrbArt art)
		{
			classicArt = art;
			return this;
		}


		/** The game's icon for this orb at the ring's size, or null for none. */
		public Builder icon(BufferedImage v)
		{
			icon = v;
			return this;
		}

		public Builder iconRotation(double radians)
		{
			iconRotation = radians;
			return this;
		}

		public Builder compassDiameter(int diameter)
		{
			compassDiameter = diameter;
			return this;
		}
		public Builder mapBackground(BufferedImage art)
		{
			mapBackground = art;
			return this;
		}

		public Builder orb(Orb v)
		{
			orb = v;
			return this;
		}

		public Builder fraction(double v)
		{
			fraction = v;
			return this;
		}
		public Builder pulse(double v)
		{
			pulse = v;
			return this;
		}
		public Builder level(double v)
		{
			level = v;
			return this;
		}

		public Builder ringColour(Color v)
		{
			ringColour = v;
			return this;
		}

		public Builder customRingColour(Color colour)
		{
			customRing = true;
			return ringColour(colour);
		}

		public Builder customDiscColour(Color colour)
		{
			customDisc = true;
			return discColour(colour);
		}

		public Builder discColour(Color v)
		{
			discColour = v;
			return this;
		}

		public Builder flashBright(boolean v)
		{
			flashBright = v;
			return this;
		}

		public Builder opacity(double v)
		{
			opacity = v;
			return this;
		}

		public Builder hidden(boolean v)
		{
			hidden = v;
			return this;
		}

		public Builder dimmed(boolean v)
		{
			dimmed = v;
			return this;
		}

		public Builder text(String v)
		{
			text = v == null ? "" : v;
			return this;
		}

		/** Colour of the first text line (second line stays white). */
		public Builder textColour(Color v)
		{
			textColour = v == null ? Color.WHITE : v;
			return this;
		}

		/** Draw a black outline on all four sides instead of the single shadow. */
		public Builder textOutline(boolean v)
		{
			textOutline = v;
			return this;
		}

		public Builder number(NumberSize size, NumberPlace place, java.util.Map<Orb, String> widestTexts)
		{
			numberSize = size == null ? NumberSize.NORMAL : size;
			numberPlace = place == null ? NumberPlace.INSIDE : place;
			widest = widestTexts;
			return this;
		}

		public Builder secondLine(String v)
		{
			secondLine = v == null ? "" : v;
			return this;
		}

		public Builder lane(Lane v)
		{
			lane = v;
			return this;
		}

		public Builder laneProgress(double v)
		{
			laneProgress = v;
			return this;
		}



		public Builder classicRing(boolean show)
		{
			classicRing = show;
			return this;
		}

		public Builder compassWedges(CompassWedges wedges)
		{
			compassWedges = wedges;
			return this;
		}

		public Builder compassGameImage(boolean game)
		{
			compassGameImage = game;
			return this;
		}
		public Builder compassLetters(boolean letters)
		{
			compassLetters = letters;
			return this;
		}

		public Builder solidBorder(boolean show)
		{
			solidBorder = show;
			return this;
		}
		public Builder turned(boolean v)
		{
			turned = v;
			return this;
		}

		public Builder railSide(RailSide side)
		{
			railSide = side;
			return this;
		}
		public Builder railGap(int pixels)
		{
			railGap = pixels;
			return this;
		}
		public Builder breathing(Breathing v)
		{
			breathing = v;
			return this;
		}

		public Builder flickLit(boolean v)
		{
			flickLit = v;
			return this;
		}

		public Builder condition(HpCondition v)
		{
			condition = v;
			return this;
		}

		public Builder costMark(OptionalDouble v)
		{
			costMark = v;
			return this;
		}

		public Builder marks(double... v)
		{
			marks = v;
			return this;
		}

		public Builder costNotch(OptionalDouble v)
		{
			costNotch = v;
			return this;
		}

		public Builder armedHalo(boolean v)
		{
			armedHalo = v;
			return this;
		}

		public Builder restoreFrom(double v)
		{
			restoreFrom = v;
			return this;
		}

		public Builder ghostLevel(OptionalDouble v)
		{
			ghostLevel = v;
			return this;
		}




		/** Tick progress t in [0,1) for the flick line; NaN or negative draws no line. */
		public Builder flickLineProgress(double v)
		{
			flickLineProgress = v;
			return this;
		}

		public Builder flickLineColour(Color v)
		{
			flickLineColour = v == null ? Color.WHITE : v;
			return this;
		}

		/** Task 10: the flick trainer on the prayer ring (hand 0..1, zone fractions or NaN, click fractions). */
		public Builder trainer(double hand, double zoneStart, double zoneEnd, double[] clicks)
		{
			trainerHand = hand;
			trainerZoneStart = zoneStart;
			trainerZoneEnd = zoneEnd;
			trainerClicks = clicks == null ? NO_CLICKS : clicks;
			return this;
		}

		public OrbState build()
		{
			return new OrbState(this);
		}
	}
}
