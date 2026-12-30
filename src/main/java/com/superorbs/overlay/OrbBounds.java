package com.superorbs.overlay;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.layout.CanvasPlacement;
import com.superorbs.model.*;
import java.awt.*;
import java.util.Map;
import java.util.function.*;
import net.runelite.client.ui.overlay.*;
import static java.util.Collections.*;

/** What the group and an orb on its own have in common: where their orbs are, a default spot, and what the plugin gives them. */
public abstract class OrbBounds extends Overlay
{
	final SuperOrbsConfig config;
	final OrbStateSource source;
	/** What the state source and the painter see as "now" (the plugin passes its own; tests set it). */
	final LongSupplier clock;
	volatile LongSupplier frames = () -> 0L;
	volatile HoverSource hover = o -> 0;
	private volatile Supplier<OrbLook> look;
	Supplier<Map<Orb, Rectangle>> placement;
	CanvasPlacement canvasPlacement;
	Point displayLocation;
	/** The frame the layout for {@link #nextBounds} was worked out in. */
	long layoutFrame = Long.MIN_VALUE;
	volatile Map<Orb, Rectangle> lastBounds = emptyMap();
	volatile Map<Orb, Rectangle> planned = emptyMap();

	OrbBounds(SuperOrbsConfig config, OrbStateSource source, LongSupplier clock)
	{
		this.config = config;
		this.source = source;
		this.clock = clock;
		setPosition(OverlayPosition.DETACHED);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setMovable(true);
	}

	/** Ends the name of an overlay of the second set of places: RuneLite and the plugin save a spot under the name. */
	public static final String SECOND = "Hidden";
	private boolean second;
	/** Before the overlay is added: it belongs to the second set of places. */
	public void useSecondPlaces(boolean on)
	{
		second = on;
	}

	@Override
	public final String getName()
	{
		return second ? baseName() + SECOND : baseName();
	}

	abstract String baseName();

	/** Drawn from now on in place of the same orb's overlay of the other set: goes on from where that one stands. */
	public void takeOver(OrbBounds from)
	{
		getBounds().setBounds(from.getBounds());
		planned = from.planned;
	}

	/** Canvas rectangle of each drawn disc, as of the last frame. */
	public Map<Orb, Rectangle> lastBounds()
	{
		return lastBounds;
	}

	/**
	 * Where each orb of this overlay's layout would be drawn this frame, drawn or not (an orb handed back has no ring but
	 * keeps its planned place: the plugin checks that the game's click area could sit under it before it lets it back).
	 */
	public Map<Orb, Rectangle> plannedBounds()
	{
		return planned;
	}

	/** Where the hover cue comes from (the plugin); without it nothing is drawn. */
	public void useHover(HoverSource source)
	{
		hover = source;
	}

	/** The look the plugin draws this frame (one per frame, as the setting can change in it); without it the setting is read. */
	public void useLook(Supplier<OrbLook> frameLook)
	{
		look = frameLook;
	}

	boolean barsLook()
	{
		var l = look;
		return (l == null ? config.look() : l.get()) == OrbLook.BARS;
	}

	/** Where the frame number comes from (the plugin); without it nothing is stamped. */
	public void useFrames(LongSupplier source)
	{
		frames = source;
	}

	public void useCanvasPlacement(CanvasPlacement saved)
	{
		canvasPlacement = saved;
	}

	/** Verified native button positions for the frame being drawn; null in fixed mode, where the orbs are the game's. */
	public void usePlacement(Supplier<Map<Orb, Rectangle>> verified)
	{
		placement = verified;
	}

	@Override
	public final Dimension render(Graphics2D g)
	{
		if (placement == null || placement.get() != null)
			return draw(g, frames.getAsLong());
		lastBounds = emptyMap();
		return null; // fixed mode: no size, so RuneLite offers no box to Alt-drag
	}

	abstract Dimension draw(Graphics2D g, long frame);

	/** Frame number in which the orb was last presented, or a negative number when it has never drawn. */
	public abstract long drawnFrame(Orb orb);

	/** Canvas rectangle of a label drawn beneath this orb, when present in this frame. */
	public abstract Rectangle labelBounds(Orb orb, long frame);

	/** Current settings at the last position resolved by RuneLite, within this canvas, ready for the next widget pass. */
	public abstract Map<Orb, Rectangle> nextBounds(int canvasWidth, int canvasHeight);

	/** Builds and paints an orb off-screen. Only a successful raster can take over its native widget. */
	public abstract boolean prepare(Orb orb, Map<Orb, Rectangle> plan);

	/** Presents verified rasters that the regular overlay pass skipped. Coordinates are relative to the canvas. */
	public void presentMissed(Graphics2D graphics)
	{
		if (placement != null && placement.get() != null)
			present(graphics, placement.get(), frames.getAsLong(), 0, 0, true);
	}

	abstract void present(Graphics2D graphics, Map<Orb, Rectangle> verified, long frame, int x, int y, boolean missedOnly);

	/** M9: client thread, after this overlay is removed. */
	public abstract void release();

	/** The native orb whose place is this overlay's default spot (the first ring goes there). */
	public abstract Orb anchorOrb();

	/** Overlay top-left that puts the first ring's centre on the given canvas point, or null. */
	public abstract Point defaultLocation(Point canvasCentre);

	static Point at(Point centreOffset, Point canvasCentre)
	{
		if (centreOffset == null || canvasCentre == null)
			return null;
		return new Point(canvasCentre.x - centreOffset.x, canvasCentre.y - centreOffset.y);
	}
}
