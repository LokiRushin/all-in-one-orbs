package com.superorbs.nativeorbs;

import static com.superorbs.nativeorbs.WidgetWrites.*;
import static com.superorbs.nativeorbs.WidgetGeometry.*;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbShape;
import java.awt.*;
import java.util.*;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.*;
import net.runelite.client.game.SpriteManager;
import net.runelite.api.gameval.InterfaceID.*;
import static com.superorbs.Failsafe.*;

/** Moves the original map actions. Only the compass has overlay art. */
final class MapOrbWidgets
{
	private static final int COMPASS_CONTENT = 1339;
	private static final int[][] COMPASSES = {
		{ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6, ToplevelOsrsStretch.COMPASSCLICK},
		{ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, ToplevelPreEoc.COMPASSCLICK},
		{ToplevelOsm.MAP_MINIMAP_GRAPHIC1, ToplevelOsm.COMPASSCLICK}};
	private static final int[] MINIMAPS = {ToplevelOsrsStretch.MINIMAP, ToplevelPreEoc.MINIMAP, ToplevelOsm.MINIMAP};
	private static final int[][] SURROUNDS = {
		{ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC9},
		{ToplevelPreEoc.MAP_MINIMAP_GRAPHIC9},
		{ToplevelOsm.MAP_MINIMAP_GRAPHIC4}};
	private static final int[][] GLOBES = {
		{Orbs.WORLDMAP, Orbs.ORB_WORLDMAP, Orbs.WORLDMAP_BACKING},
		{OrbsNomap.WORLDMAP, OrbsNomap.ORB_WORLDMAP, OrbsNomap.WORLDMAP_BACKING},
		{OrbsOsm.WORLDMAP, OrbsOsm.ORB_WORLDMAP, OrbsOsm.WORLDMAP_BACKING},
		{OrbsOsmNomap.WORLDMAP, OrbsOsmNomap.ORB_WORLDMAP, OrbsOsmNomap.WORLDMAP_BACKING}};
	/** Owner: the XP drops button, one widget (its art and its click) in each orbs layout, in the GLOBES order. */
	private static final int[][] XP_BUTTONS = {
		{Orbs.XP_DROPS}, {OrbsNomap.XP_DROPS}, {OrbsOsm.XP_DROPS}, {OrbsOsmNomap.XP_DROPS}};
	private static final int[] MAP_FIRST = {0, 1, 2, 3};
	private static final int[] NO_MAP_FIRST = {1, 0, 3, 2};

	private static final class Control
	{
		final Widget button;
		final Widget art;
		final Widget backing, box;
		final int[] ids;
		final Point home;

		Control(Widget button, Widget art, Widget backing, Widget box, int[] ids)
		{
			this.button = button;
			this.art = art;
			this.backing = backing;
			this.box = box;
			this.ids = ids;
			var b = bounds(art);
			home = new Point(b.x + b.width / 2, b.y + b.height / 2);
		}
	}

	private final Client client;
	private final WidgetBoundsExpander expander;
	private final CompassFrame compassFrame;
	private int compassLayout;
	/** "Compass face: Game's own": the game's face moves into the orb instead of being hidden. */
	boolean gameFace;
	// Include missing candidates. The game can create a control without changing the canvas or the status orbs.
	private final Map<Integer, Widget> candidates = new java.util.HashMap<>();
	private final Map<Orb, Control> controls = new EnumMap<>(Orb.class);
	private final Map<Orb, Placement> placed = new EnumMap<>(Orb.class);

	MapOrbWidgets(Client client, WidgetBoundsExpander expander, SpriteManager sprites)
	{
		this.client = client;
		this.expander = expander;
		compassFrame = new CompassFrame(client, sprites);
	}

	void remember(LayoutState state)
	{
		candidates.values().forEach(state::remember);
		compassFrame.remember(state);
	}

	boolean intact()
	{
		for (Map.Entry<Integer, Widget> e : candidates.entrySet())
		{
			if (client.getWidget(e.getKey()) != e.getValue())
				return false;
		}
		for (Map.Entry<Orb, Control> e : controls.entrySet())
		{
			var button = e.getValue().button;
			if (button.isHidden() || (e.getKey() != Orb.COMPASS && !hasActions(button)))
				return false;
		}
		return true;
	}

	void forgetHomes()
	{
		candidates.clear();
		controls.clear();
	}

	void readHomes()
	{
		forgetHomes();
		if (!readCompass(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) == 0 ? 0 : 1))
			readCompass(2);
		boolean noMap = client.getVarbitValue(VarbitID.MINIMAP_TOGGLE) == 1;
		for (int i : noMap ? NO_MAP_FIRST : MAP_FIRST)
		{
			var globe = GLOBES[i];
			var art = visible(globe[0]);
			if (art == null)
				continue;
			var box = visible(globe[1]);
			var button = hasActions(art) ? art : hasActions(box) ? box
																 : null;
			if (button != null)
			{
				controls.put(Orb.WORLD_MAP, new Control(button, art, visible(globe[2]), box, globe));
				break;
			}
		}
		for (int i : noMap ? NO_MAP_FIRST : MAP_FIRST)
		{
			var xp = visible(XP_BUTTONS[i][0]);
			if (hasActions(xp))
			{
				controls.put(Orb.XP_ORB, new Control(xp, xp, null, null, XP_BUTTONS[i]));
				break;
			}
		}
	}

	private boolean readCompass(int layout)
	{
		var ids = COMPASSES[layout];
		var face = visible(ids[0]);
		var button = visible(ids[1]);
		if (face == null || face.getContentType() != COMPASS_CONTENT || button == null)
			return false;
		compassLayout = layout;
		controls.put(Orb.COMPASS, new Control(button, face, null, null, ids));
		return true;
	}

	boolean isButton(Orb orb, int id)
	{
		var control = controls.get(orb);
		return control != null && control.button.getId() == id;
	}

	int compassDiameter()
	{
		var compass = controls.get(Orb.COMPASS);
		return compass == null ? 0 : Math.min(compass.art.getWidth(), compass.art.getHeight());
	}

	private Widget visible(int id)
	{
		var w = client.getWidget(id);
		candidates.put(id, w);
		return w != null && w.getParent() != null && !w.isHidden() && w.getWidth() > 0 && w.getHeight() > 0 ? w : null;
	}

	private static boolean hasActions(Widget w)
	{
		if (w == null)
			return false;
		if (w.getOnOpListener() != null || (w.getClickMask() & 0x7FE) != 0)
			return true;
		var actions = w.getActions();
		if (actions != null)
		{
			for (String action : actions)
			{
				if (action != null && !action.isEmpty())
					return true;
			}
		}
		return false;
	}

	Point home(Orb orb)
	{
		var control = controls.get(orb);
		return control == null ? null : new Point(control.home);
	}

	int sprite(Orb orb)
	{
		var c = controls.get(orb);
		if (c == null)
			return -1;
		return orb == Orb.COMPASS ? net.runelite.api.gameval.SpriteID.COMPASS : -1;
	}

	List<Dimension> buttonSizes(Orb orb, int radius, OrbShape shape)
	{
		if (!controls.containsKey(orb))
			return Collections.emptyList();
		int side = shape.sharpCorners() ? 2 * radius : (int) Math.floor(Math.sqrt(2) * radius);
		return Collections.singletonList(new Dimension(side, side));
	}

	/** The XP or world map button's own size, which it keeps when it is placed: more than a small ring. */
	List<Dimension> ownSize(Orb orb)
	{
		var c = controls.get(orb);
		return c == null ? Collections.emptyList() : Collections.singletonList(new Dimension(c.button.getWidth(), c.button.getHeight()));
	}

	Set<Integer> replacedIds(Set<Orb> orbs)
	{
		Set<Integer> ids = Collections.emptySet();
		for (Orb orb : Orb.MAP_CONTROLS)
		{
			var c = controls.get(orb);
			if (c != null && orbs.contains(orb))
			{
				if (ids.isEmpty())
					ids = new HashSet<>();
				for (int id : c.ids)
					ids.add(id);
			}
		}
		return ids;
	}

	Set<Orb> placed()
	{
		return placed.keySet();
	}

	boolean place(Orb orb, Rectangle disc, OrbShape shape)
	{
		var c = controls.get(orb);
		var sizes = buttonSizes(orb, disc.width / 2, shape);
		if (c == null || sizes.isEmpty())
			return false;
		var target = NativeOrbs.clickBoxesAt(disc, sizes).get(0);
		var w = c.button;
		var saved = new Placement(c);
		placed.put(orb, saved);
		if (orb != Orb.COMPASS)
		{
			// Keep the layout slot for snapping. The game's widgets retain their own sizes and sprites.
			for (Widget part : saved.homes.keySet())
				expander.allowCanvasPosition(part);
			for (Widget part : saved.homes.keySet())
			{
				var bounds = bounds(part);
				bounds.setLocation(disc.x + disc.width / 2 - bounds.width / 2, disc.y + disc.height / 2 - bounds.height / 2);
				force(part, bounds.getLocation());
				if (part.isHidden() || !bounds.equals(bounds(part)) || !insideParents(part, bounds))
				{
					restore(orb, true);
					return false;
				}
			}
			write(w).setNoClickThrough(true);
			return true;
		}
		expander.allowCanvasPosition(w);
		size(w, target.width, target.height);
		force(w, target.getLocation());
		if (w.isHidden() || !target.equals(bounds(w)) || !insideParents(w, target))
		{
			restore(orb, true);
			return false;
		}
		saved.faceMoved = gameFace && moveFace(c, disc);
		if (!saved.faceMoved)
			saved.art.hidePaint(w);
		if (!compassFrame.suppress(c.art, client.getWidget(MINIMAPS[compassLayout]), SURROUNDS[compassLayout]))
		{
			restore(orb, true);
			return false;
		}
		write(w).setNoClickThrough(true);
		return true;
	}

	/** The game's own compass face, at its own size, on the orb's centre; false (and back home) when it cannot be there. */
	private boolean moveFace(Control c, Rectangle disc)
	{
		if (c.art == c.button || inside(c.button, Collections.singleton(c.art)))
			return false;
		var home = location(c.art);
		var target = bounds(c.art);
		target.setLocation(disc.x + disc.width / 2 - target.width / 2, disc.y + disc.height / 2 - target.height / 2);
		expander.allowCanvasPosition(c.art);
		force(c.art, target.getLocation());
		if (!c.art.isHidden() && target.equals(bounds(c.art)) && insideParents(c.art, target))
			return true;
		restorePosition(c.art, home, true);
		return false;
	}

	/** The game's own face is showing in the compass orb. */
	boolean faceShown()
	{
		var p = placed.get(Orb.COMPASS);
		return p != null && p.faceMoved;
	}

	Rectangle target(Orb orb)
	{
		var placement = placed.get(orb);
		return placement == null ? null : bounds(placement.control.button);
	}

	private static boolean insideParents(Widget child, Rectangle bounds)
	{
		int depth = 0;
		for (var parent = child.getParent(); parent != null && depth < 16; parent = parent.getParent(), depth++)
		{
			if (!bounds(parent).contains(bounds))
				return false;
		}
		return depth < 16;
	}

	private static void force(Widget w, Point point)
	{
		var parent = w.getParent();
		var location = location(parent);
		write(w).setForcedPosition(point.x - location.x + parent.getScrollX(), point.y - location.y + parent.getScrollY());
		write(w).revalidate();
	}

	void restore()
	{
		for (Orb orb : Orb.MAP_CONTROLS)
			quietly(() -> restore(orb, false));
	}

	void restore(Orb orb, boolean keepCanvasHome)
	{
		var p = placed.remove(orb);
		if (p == null)
			return;
		var w = p.control.button;
		quietly(() -> write(w).setNoClickThrough(p.noClickThrough));
		if (orb != Orb.COMPASS)
		{
			p.homes.forEach((part, home) -> quietly(() -> restorePosition(part, home, keepCanvasHome)));
			return;
		}
		quietly(p.art::restorePaint);
		if (p.faceMoved)
			restorePosition(p.control.art, p.homes.get(p.control.art), keepCanvasHome);
		quietly(compassFrame::restore);
		quietly(() -> size(w, p.width, p.height, p.widthMode, p.heightMode));
		restorePosition(w, p.canvasHome, keepCanvasHome);
	}

	private static void restorePosition(Widget w, Point home, boolean keepCanvasHome)
	{
		if (keepCanvasHome)
		{
			quietly(() -> force(w, home));
		}
		else
		{
			quietly(() -> write(w).setForcedPosition(-1, -1));
			quietly(() -> write(w).revalidate());
		}
	}

	private static boolean inside(Widget part, Set<Widget> moved)
	{
		for (var p = part; p != null; p = p.getParent())
		{
			if (moved.contains(p))
				return true;
		}
		return false;
	}

	private static final class Placement
	{
		final Control control;
		final int width, height, widthMode, heightMode;
		final boolean noClickThrough;
		final Point canvasHome;
		final Paint art;
		final Map<Widget, Point> homes = new java.util.LinkedHashMap<>();
		boolean faceMoved;
		Placement(Control control)
		{
			this.control = control;
			var w = control.button;
			width = w.getOriginalWidth();
			height = w.getOriginalHeight();
			widthMode = w.getWidthMode();
			heightMode = w.getHeightMode();
			noClickThrough = w.getNoClickThrough();
			canvasHome = location(w);
			art = new Paint(control.art);
			// A globe can have a parent box and a separate backing. What lies in a moved box moves with it.
			for (Widget part : new Widget[] {control.box, control.backing, control.art})
			{
				if (part != null && !inside(part, homes.keySet()))
					homes.put(part, location(part));
			}
		}
	}

	private static final class Paint
	{
		final Widget widget;
		final boolean hidden;
		final int opacity, content, sprite;
		boolean changed;
		Paint(Widget widget)
		{
			this.widget = widget;
			hidden = widget.isSelfHidden();
			opacity = widget.getOpacity();
			content = widget.getContentType();
			sprite = widget.getSpriteId();
		}

		void hidePaint(Widget button)
		{
			changed = true;
			for (var w = button; w != null; w = w.getParent())
			{
				if (w == widget)
				{
					// A graphic can also be the operation widget. Keep its listeners live.
					if (content == COMPASS_CONTENT)
						write(widget).setContentType(0);
					if (widget.getType() == WidgetType.GRAPHIC)
						write(widget).setSpriteId(-1);
					write(widget).setOpacity(255);
					return;
				}
			}
			write(widget).setHidden(true);
		}

		void restorePaint()
		{
			if (changed)
			{
				quietly(() -> write(widget).setContentType(content));
				quietly(() -> write(widget).setSpriteId(sprite));
				quietly(() -> write(widget).setOpacity(opacity));
				quietly(() -> write(widget).setHidden(hidden));
			}
		}
	}
}
