package com.superorbs.nativeorbs;

import com.superorbs.Failsafe;
import com.superorbs.model.Orb;
import com.superorbs.render.OrbShape;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.client.game.SpriteManager;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetType;

/** Moves the original map actions. Only the compass has overlay art. */
final class MapOrbWidgets
{
	private static final int COMPASS_CONTENT = 1339;
	private static final int[][] COMPASSES = {
		{InterfaceID.Toplevel.MAPCONTAINER_GRAPHIC5, InterfaceID.Toplevel.COMPASSCLICK},
		{InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC6, InterfaceID.ToplevelOsrsStretch.COMPASSCLICK},
		{InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC6, InterfaceID.ToplevelPreEoc.COMPASSCLICK},
		{InterfaceID.ToplevelOsm.MAP_MINIMAP_GRAPHIC1, InterfaceID.ToplevelOsm.COMPASSCLICK}
	};
	private static final int[] MINIMAPS = {InterfaceID.Toplevel.MINIMAP, InterfaceID.ToplevelOsrsStretch.MINIMAP,
		InterfaceID.ToplevelPreEoc.MINIMAP, InterfaceID.ToplevelOsm.MINIMAP};
	private static final int[][] SURROUNDS = {
		{InterfaceID.Toplevel.MAPCONTAINER_GRAPHIC0, InterfaceID.Toplevel.MAPCONTAINER_GRAPHIC1,
			InterfaceID.Toplevel.MAPCONTAINER_GRAPHIC2, InterfaceID.Toplevel.MAPCONTAINER_GRAPHIC3},
		{InterfaceID.ToplevelOsrsStretch.MAP_MINIMAP_GRAPHIC9},
		{InterfaceID.ToplevelPreEoc.MAP_MINIMAP_GRAPHIC9},
		{InterfaceID.ToplevelOsm.MAP_MINIMAP_GRAPHIC4}
	};
	private static final int[][] GLOBES = {
		{InterfaceID.Orbs.WORLDMAP, InterfaceID.Orbs.ORB_WORLDMAP, InterfaceID.Orbs.WORLDMAP_BACKING},
		{InterfaceID.OrbsNomap.WORLDMAP, InterfaceID.OrbsNomap.ORB_WORLDMAP, InterfaceID.OrbsNomap.WORLDMAP_BACKING},
		{InterfaceID.OrbsOsm.WORLDMAP, InterfaceID.OrbsOsm.ORB_WORLDMAP, InterfaceID.OrbsOsm.WORLDMAP_BACKING},
		{InterfaceID.OrbsOsmNomap.WORLDMAP, InterfaceID.OrbsOsmNomap.ORB_WORLDMAP, InterfaceID.OrbsOsmNomap.WORLDMAP_BACKING}
	};
	/** Owner: the XP drops button, one widget (its art and its click) in each orbs layout, in the GLOBES order. */
	private static final int[][] XP_BUTTONS = {
		{InterfaceID.Orbs.XP_DROPS}, {InterfaceID.OrbsNomap.XP_DROPS}, {InterfaceID.OrbsOsm.XP_DROPS},
		{InterfaceID.OrbsOsmNomap.XP_DROPS}
	};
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
			Rectangle b = WidgetGeometry.bounds(art);
			home = new Point(b.x + b.width / 2, b.y + b.height / 2);
		}
	}

	private final Client client;
	private final WidgetBoundsExpander expander;
	private final CompassFrame compassFrame;
	private int compassLayout;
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
			{
				return false;
			}
		}
		for (Map.Entry<Orb, Control> e : controls.entrySet())
		{
			Widget button = e.getValue().button;
			if (button.isHidden() || (e.getKey() != Orb.COMPASS && !hasActions(button)))
			{
				return false;
			}
		}
		return true;
	}

	void readHomes()
	{
		candidates.clear();
		controls.clear();
		int layout = !client.isResized() ? 0 : client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) == 0 ? 1 : 2;
		if (!readCompass(layout) && client.isResized())
		{
			readCompass(3);
		}
		boolean noMap = client.getVarbitValue(VarbitID.MINIMAP_TOGGLE) == 1;
		for (int i : noMap ? NO_MAP_FIRST : MAP_FIRST)
		{
			int[] globe = GLOBES[i];
			Widget art = visible(globe[0]);
			if (art == null)
			{
				continue;
			}
			Widget box = visible(globe[1]);
			Widget button = hasActions(art) ? art : hasActions(box) ? box : null;
			if (button != null)
			{
				controls.put(Orb.WORLD_MAP, new Control(button, art, visible(globe[2]), box, globe));
				break;
			}
		}
		for (int i : noMap ? NO_MAP_FIRST : MAP_FIRST)
		{
			Widget xp = visible(XP_BUTTONS[i][0]);
			if (hasActions(xp))
			{
				controls.put(Orb.XP_ORB, new Control(xp, xp, null, null, XP_BUTTONS[i]));
				break;
			}
		}
	}

	private boolean readCompass(int layout)
	{
		int[] ids = COMPASSES[layout];
		Widget face = visible(ids[0]);
		Widget button = visible(ids[1]);
		if (face == null || face.getContentType() != COMPASS_CONTENT || button == null)
		{
			return false;
		}
		compassLayout = layout;
		controls.put(Orb.COMPASS, new Control(button, face, null, null, ids));
		return true;
	}

	boolean isButton(Orb orb, int id)
	{
		Control control = controls.get(orb);
		return control != null && control.button.getId() == id;
	}

	int compassDiameter()
	{
		Control compass = controls.get(Orb.COMPASS);
		return compass == null ? 0 : Math.min(compass.art.getWidth(), compass.art.getHeight());
	}

	private Widget visible(int id)
	{
		Widget w = client.getWidget(id);
		candidates.put(id, w);
		return w != null && w.getParent() != null && !w.isHidden() && w.getWidth() > 0 && w.getHeight() > 0 ? w : null;
	}

	private static boolean hasActions(Widget w)
	{
		if (w == null)
		{
			return false;
		}
		if (w.getOnOpListener() != null || (w.getClickMask() & 0x7FE) != 0)
		{
			return true;
		}
		String[] actions = w.getActions();
		if (actions != null)
		{
			for (String action : actions)
			{
				if (action != null && !action.isEmpty())
				{
					return true;
				}
			}
		}
		return false;
	}

	Point home(Orb orb)
	{
		Control control = controls.get(orb);
		return control == null ? null : new Point(control.home);
	}

	int sprite(Orb orb)
	{
		Control c = controls.get(orb);
		if (c == null)
		{
			return -1;
		}
		return orb == Orb.COMPASS ? net.runelite.api.gameval.SpriteID.COMPASS : -1;
	}

	List<Dimension> buttonSizes(Orb orb, int radius, OrbShape shape)
	{
		if (!controls.containsKey(orb))
		{
			return Collections.emptyList();
		}
		int side = shape.sharpCorners() ? 2 * radius : (int) Math.floor(Math.sqrt(2) * radius);
		return Collections.singletonList(new Dimension(side, side));
	}

	Set<Integer> replacedIds(Set<Orb> orbs)
	{
		Set<Integer> ids = Collections.emptySet();
		for (Orb orb : Orb.MAP_CONTROLS)
		{
			Control c = controls.get(orb);
			if (c != null && orbs.contains(orb))
			{
				if (ids.isEmpty())
				{
					ids = new HashSet<>();
				}
				for (int id : c.ids)
				{
					ids.add(id);
				}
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
		Control c = controls.get(orb);
		List<Dimension> sizes = buttonSizes(orb, disc.width / 2, shape);
		if (c == null || sizes.isEmpty())
		{
			return false;
		}
		Rectangle target = NativeOrbs.clickBoxesAt(disc, sizes).get(0);
		Widget w = c.button;
		Placement saved = new Placement(c);
		placed.put(orb, saved);
		if (orb != Orb.COMPASS)
		{
			// Keep the layout slot for snapping. The game's widgets retain their own sizes and sprites.
			for (Widget part : saved.homes.keySet())
			{
				expander.allowCanvasPosition(part);
			}
			for (Widget part : saved.homes.keySet())
			{
				Rectangle bounds = WidgetGeometry.bounds(part);
				bounds.setLocation(disc.x + disc.width / 2 - bounds.width / 2, disc.y + disc.height / 2 - bounds.height / 2);
				force(part, bounds.getLocation());
				if (part.isHidden() || !bounds.equals(WidgetGeometry.bounds(part)) || !insideParents(part, bounds))
				{
					restore(orb, true);
					return false;
				}
			}
			WidgetWrites.write(w).setNoClickThrough(true);
			return true;
		}
		expander.allowCanvasPosition(w);
		WidgetWrites.write(w).setWidthMode(WidgetSizeMode.ABSOLUTE);
		WidgetWrites.write(w).setHeightMode(WidgetSizeMode.ABSOLUTE);
		WidgetWrites.write(w).setOriginalWidth(target.width);
		WidgetWrites.write(w).setOriginalHeight(target.height);
		force(w, target.getLocation());
		if (w.isHidden() || !target.equals(WidgetGeometry.bounds(w)) || !insideParents(w, target))
		{
			restore(orb, true);
			return false;
		}
		saved.art.hidePaint(w);
		if (!compassFrame.suppress(c.art, client.getWidget(MINIMAPS[compassLayout]), SURROUNDS[compassLayout]))
		{
			restore(orb, true);
			return false;
		}
		WidgetWrites.write(w).setNoClickThrough(true);
		return true;
	}

	Rectangle target(Orb orb)
	{
		Placement placement = placed.get(orb);
		return placement == null ? null : WidgetGeometry.bounds(placement.control.button);
	}

	private static boolean insideParents(Widget child, Rectangle bounds)
	{
		int depth = 0;
		for (Widget parent = child.getParent(); parent != null && depth < 16; parent = parent.getParent(), depth++)
		{
			if (!WidgetGeometry.bounds(parent).contains(bounds))
			{
				return false;
			}
		}
		return depth < 16;
	}

	private static void force(Widget w, Point point)
	{
		Widget parent = w.getParent();
		Point location = WidgetGeometry.location(parent);
		WidgetWrites.write(w).setForcedPosition(point.x - location.x + parent.getScrollX(), point.y - location.y + parent.getScrollY());
		WidgetWrites.write(w).revalidate();
	}

	void restore()
	{
		for (Orb orb : Orb.MAP_CONTROLS)
		{
			Failsafe.quietly(() -> restore(orb, false));
		}
	}

	void restore(Orb orb, boolean keepCanvasHome)
	{
		Placement p = placed.remove(orb);
		if (p == null)
		{
			return;
		}
		Widget w = p.control.button;
		Failsafe.quietly(() -> WidgetWrites.write(w).setNoClickThrough(p.noClickThrough));
		if (orb != Orb.COMPASS)
		{
			p.homes.forEach((part, home) -> Failsafe.quietly(() -> restorePosition(part, home, keepCanvasHome)));
			return;
		}
		Failsafe.quietly(p.art::restorePaint);
		Failsafe.quietly(compassFrame::restore);
		Failsafe.quietly(() -> WidgetWrites.write(w).setOriginalWidth(p.width));
		Failsafe.quietly(() -> WidgetWrites.write(w).setOriginalHeight(p.height));
		Failsafe.quietly(() -> WidgetWrites.write(w).setWidthMode(p.widthMode));
		Failsafe.quietly(() -> WidgetWrites.write(w).setHeightMode(p.heightMode));
		restorePosition(w, p.canvasHome, keepCanvasHome);
	}

	private static void restorePosition(Widget w, Point home, boolean keepCanvasHome)
	{
		if (keepCanvasHome)
		{
			Failsafe.quietly(() -> force(w, home));
		}
		else
		{
			Failsafe.quietly(() -> WidgetWrites.write(w).setForcedPosition(-1, -1));
			Failsafe.quietly(() -> WidgetWrites.write(w).revalidate());
		}
	}

	private static final class Placement
	{
		final Control control;
		final int width, height, widthMode, heightMode;
		final boolean noClickThrough;
		final Point canvasHome;
		final Paint art;
		final Map<Widget, Point> homes = new java.util.LinkedHashMap<>();

		Placement(Control control)
		{
			this.control = control;
			Widget w = control.button;
			width = w.getOriginalWidth();
			height = w.getOriginalHeight();
			widthMode = w.getWidthMode();
			heightMode = w.getHeightMode();
			noClickThrough = w.getNoClickThrough();
			canvasHome = WidgetGeometry.location(w);
			art = new Paint(control.art);
			// A globe can have a parent box and a separate backing. Move parents first.
			for (Widget part : new Widget[]{control.box, control.backing, control.art})
			{
				if (part != null)
				{
					homes.put(part, WidgetGeometry.location(part));
				}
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
			for (Widget w = button; w != null; w = w.getParent())
			{
				if (w == widget)
				{
					// A graphic can also be the operation widget. Keep its listeners live.
					if (content == COMPASS_CONTENT)
					{
						WidgetWrites.write(widget).setContentType(0);
					}
					if (widget.getType() == WidgetType.GRAPHIC)
					{
						WidgetWrites.write(widget).setSpriteId(-1);
					}
					WidgetWrites.write(widget).setOpacity(255);
					return;
				}
			}
			WidgetWrites.write(widget).setHidden(true);
		}

		void restorePaint()
		{
			if (changed)
			{
				Failsafe.quietly(() -> WidgetWrites.write(widget).setContentType(content));
				Failsafe.quietly(() -> WidgetWrites.write(widget).setSpriteId(sprite));
				Failsafe.quietly(() -> WidgetWrites.write(widget).setOpacity(opacity));
				Failsafe.quietly(() -> WidgetWrites.write(widget).setHidden(hidden));
			}
		}
	}
}
