package com.superorbs.render;

import com.superorbs.model.HpCondition;
import com.superorbs.model.Lane;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.Palette;
import com.superorbs.model.RingThickness;
import com.superorbs.model.RimStyle;
import java.awt.Color;
import java.util.OptionalDouble;
import com.superorbs.model.*;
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
	public final double level;
	public final Color ringColour;
	/** The orb colour the disc is drawn from (darkened by the painter); a condition colour while poisoned etc. */
	public final Color discColour;
	public final boolean customRing, customDisc;
	public final boolean dimmed;
	/** The bright phase of the low-value inner flash is showing (the fill is drawn bright; run's white fill turns red). */
	public final boolean flashBright;
	public final String text;
	public final String secondLine;
	public final Color textColour;
	public final boolean textOutline;
	public final Lane lane;
	public final double laneProgress;
	public final boolean classicRing;
	public final boolean solidBorder;
	/** The compass in the square looks: the N E S W ring face instead of the needle. */
	public final boolean compassLetters;
	/** The square looks show the game's (or a resource pack's) compass art instead of their own face. */
	public final boolean compassGameImage;
	/** The XP control's own "XP" lettering in this colour (null: the game's or a resource pack's art is drawn). */
	public final java.awt.Color xpLetters;
	/** XP drops are on: the lettering at full strength (dimmed while off, as the game's button darkens). */
	public final boolean xpOn;
	/** The compass ring's click wedges and letters (Compass Quadrants features); null = none. */
	public final CompassWedges compassWedges;
	public final Breathing breathing;
	public final boolean flickLit;
	public final OptionalDouble costNotch;
	/** Spec cost mark on the fill: height 0..1 of a short light tick on the disc edge. */
	public final OptionalDouble costMark;
	public final boolean armedHalo;
	public final OptionalDouble ghostLevel;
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
	public final java.awt.image.BufferedImage icon;
	public final double iconRotation;
	public final int compassDiameter;
	public final java.awt.image.BufferedImage mapBackground;

	public final ClassicOrbArt classicArt;
	public final RingThickness ringThickness;
	public final RimStyle rim;
	public final OrbShape shape;
	/** A prayer is in use (the prayer bar lights up and glows at its edge; the rings ignore it). */
	public final boolean lit;
	/** "Show orb icons" is "Inside at the top": the icon sits at the top (a long bar: its left end), not the middle. */
	public final boolean iconTop;

	private static final double[] NO_CLICKS = new double[0];

	private OrbState(Builder b)
	{
		orb = b.orb;
		fraction = b.fraction;
		level = b.level;
		ringColour = b.ringColour;
		discColour = b.discColour;
		customRing = b.customRing;
		customDisc = b.customDisc;
		dimmed = b.dimmed;
		flashBright = b.flashBright;
		text = b.text;
		secondLine = b.secondLine;
		textColour = b.textColour;
		textOutline = b.textOutline;
		lane = b.lane;
		laneProgress = b.laneProgress;
		classicRing = b.classicRing;
		solidBorder = b.solidBorder;
		compassLetters = b.compassLetters;
		compassGameImage = b.compassGameImage;
		xpLetters = b.xpLetters;
		xpOn = b.xpOn;
		compassWedges = b.compassWedges;
		breathing = b.breathing;
		flickLit = b.flickLit;
		costNotch = b.costNotch;
		costMark = b.costMark;
		armedHalo = b.armedHalo;
		ghostLevel = b.ghostLevel;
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
		iconTop = b.iconTop;
	}

	/** Compares freshly read values for raster reuse. The painter's breathing phase is checked by the caller. */
	public boolean sameVisuals(OrbState other)
	{
		return this == other || other != null && orb == other.orb
			&& same(fraction, other.fraction) && same(level, other.level)
			&& java.util.Objects.equals(ringColour, other.ringColour) && java.util.Objects.equals(discColour, other.discColour)
			&& customRing == other.customRing && customDisc == other.customDisc
			&& dimmed == other.dimmed && flashBright == other.flashBright
			&& java.util.Objects.equals(text, other.text) && java.util.Objects.equals(secondLine, other.secondLine)
			&& java.util.Objects.equals(textColour, other.textColour) && textOutline == other.textOutline
			&& lane == other.lane && same(laneProgress, other.laneProgress) && classicRing == other.classicRing
			&& solidBorder == other.solidBorder && compassLetters == other.compassLetters
			&& compassGameImage == other.compassGameImage
			&& java.util.Objects.equals(xpLetters, other.xpLetters) && xpOn == other.xpOn
			&& java.util.Objects.equals(compassWedges, other.compassWedges)
			&& breathing == other.breathing && flickLit == other.flickLit
			&& costNotch.equals(other.costNotch) && costMark.equals(other.costMark) && armedHalo == other.armedHalo
			&& ghostLevel.equals(other.ghostLevel) && same(flickLineProgress, other.flickLineProgress)
			&& java.util.Objects.equals(flickLineColour, other.flickLineColour)
			&& same(trainerHand, other.trainerHand) && same(trainerZoneStart, other.trainerZoneStart)
			&& same(trainerZoneEnd, other.trainerZoneEnd) && java.util.Arrays.equals(trainerClicks, other.trainerClicks)
			&& icon == other.icon && iconRotation == other.iconRotation && compassDiameter == other.compassDiameter
			&& mapBackground == other.mapBackground
			&& classicArt == other.classicArt && ringThickness == other.ringThickness && shape == other.shape
			&& (classicArt != null && !customRing || rim == other.rim)
			&& lit == other.lit && iconTop == other.iconTop;
	}

	private static boolean same(double left, double right)
	{
		return Double.doubleToLongBits(left) == Double.doubleToLongBits(right);
	}

	/** A builder holding every field of this state (change one thing, keep the rest). */
	public Builder toBuilder()
	{
		Builder b = new Builder();
		b.orb = orb;
		b.fraction = fraction;
		b.level = level;
		b.ringColour = ringColour;
		b.discColour = discColour;
		b.customRing = customRing;
		b.customDisc = customDisc;
		b.dimmed = dimmed;
		b.flashBright = flashBright;
		b.text = text;
		b.secondLine = secondLine;
		b.textColour = textColour;
		b.textOutline = textOutline;
		b.lane = lane;
		b.laneProgress = laneProgress;
		b.classicRing = classicRing;
		b.solidBorder = solidBorder;
		b.compassLetters = compassLetters;
		b.compassGameImage = compassGameImage;
		b.xpLetters = xpLetters;
		b.xpOn = xpOn;
		b.compassWedges = compassWedges;
		b.breathing = breathing;
		b.flickLit = flickLit;
		b.costNotch = costNotch;
		b.costMark = costMark;
		b.armedHalo = armedHalo;
		b.ghostLevel = ghostLevel;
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
		private double level = 1.0;
		private Color ringColour = Palette.HP_HIGH;
		private Color discColour = Palette.HP_HIGH;
		private boolean customRing, customDisc;
		private boolean dimmed;
		private boolean flashBright;
		private String text = "";
		private String secondLine = "";
		private Color textColour = Color.WHITE;
		private boolean textOutline;
		private Lane lane = Lane.NONE;
		private double laneProgress;
		private boolean classicRing;
		private boolean solidBorder;
		private boolean compassLetters;
		private boolean compassGameImage;
		private java.awt.Color xpLetters;
		private boolean xpOn;
		private CompassWedges compassWedges;
		private Breathing breathing = Breathing.NONE;
		private boolean flickLit;
		private OptionalDouble costNotch = OptionalDouble.empty();
		private OptionalDouble costMark = OptionalDouble.empty();
		private boolean armedHalo;
		private OptionalDouble ghostLevel = OptionalDouble.empty();
		private double flickLineProgress = Double.NaN;
		private Color flickLineColour = Color.WHITE;
		private double trainerHand = Double.NaN;
		private double trainerZoneStart = Double.NaN;
		private double trainerZoneEnd = Double.NaN;
		private double[] trainerClicks = NO_CLICKS;
		private java.awt.image.BufferedImage icon;
		private double iconRotation;
		private int compassDiameter;
		private java.awt.image.BufferedImage mapBackground;
		private ClassicOrbArt classicArt;
		private RingThickness ringThickness = RingThickness.NORMAL;
		private RimStyle rim = RimStyle.DARK;
		private OrbShape shape = OrbShape.CIRCLE;
		private boolean lit;
		private boolean iconTop;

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
		public Builder icon(java.awt.image.BufferedImage v)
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

		public Builder mapBackground(java.awt.image.BufferedImage art)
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

		public Builder xpLetters(java.awt.Color colour, boolean on)
		{
			xpLetters = colour;
			xpOn = on;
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

		public Builder costMark(OptionalDouble v)
		{
			costMark = v;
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

		/** Convenience for the common HP-condition case: the disc takes the condition colour. */
		public Builder condition(HpCondition c)
		{
			switch (c)
			{
				case POISON:
					discColour = Palette.POISON;
					break;
				case VENOM:
					discColour = Palette.VENOM;
					break;
				case DISEASE:
					discColour = Palette.DISEASE;
					break;
				default:
					break;
			}
			return this;
		}

		public OrbState build()
		{
			return new OrbState(this);
		}
	}
}
