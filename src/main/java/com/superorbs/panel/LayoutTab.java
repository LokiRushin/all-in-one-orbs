package com.superorbs.panel;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.layout.Arrangement;
import com.superorbs.layout.LayoutMath;
import com.superorbs.model.Orb;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.ui.components.DragAndDropReorderPane;

final class LayoutTab
{
	private LayoutTab()
	{
	}

	static JComponent build(Binder b, Runnable report)
	{
		JPanel p = new StackPanel(2);
		p.add(PanelStyle.section("Placement", null));
		p.add(b.segments("groupOrbs", boolean.class, SuperOrbsConfig::groupOrbs, List.of(true, false),
			List.of("Together", "Separate"), null, false, null));
		List<Arrangement> arrangements = Arrays.asList(Arrangement.values());
		List<Icon> pictures = arrangements.stream().map(PanelStyle::arrangementPicture).collect(Collectors.toList());
		JComponent choices = b.segments("arrangement", Arrangement.class, SuperOrbsConfig::arrangement,
			arrangements, List.of("", "", "", ""), pictures, false, SuperOrbsConfig::groupOrbs);
		String[] names = {"Row", "Column", "2 by 2", "Arc"};
		for (int i = 0; i < names.length; i++)
		{
			JComponent choice = (JComponent) choices.getComponent(i);
			choice.getAccessibleContext().setAccessibleName(names[i]);
			choice.setToolTipText(names[i] + " (resizable mode)");
		}
		p.add(choices);
		p.add(b.hintWhen("Arrangement and order need Together", c -> !c.groupOrbs()));
		p.add(b.slider("gap", "Gap", SuperOrbsConfig::gap, 0, 100, " px", null));
		p.add(PanelStyle.section("Order", "drag to reorder"));
		p.add(new Order(b));
		p.add(PanelStyle.section("Minimap", null));
		p.add(b.check("hideMinimap", "Hide minimap", SuperOrbsConfig::hideMinimap, null));
		p.add(b.check("detachedMinimap", "Detached minimap", SuperOrbsConfig::detachedMinimap, null));
		p.add(b.check("minimapToggleButton", "Minimap eye button", SuperOrbsConfig::minimapToggleButton, null));
		p.add(PanelStyle.section("Hide game buttons", null));
		p.add(b.check("hideStore", "Store", SuperOrbsConfig::hideStore, null));
		p.add(b.check("hideActivityAdviser", "Activity adviser", SuperOrbsConfig::hideActivityAdviser, null));
		p.add(b.check("hideWiki", "Wiki", SuperOrbsConfig::hideWiki, null));
		p.add(b.check("hideLogoutX", "Logout X", SuperOrbsConfig::hideLogoutX, null));
		p.add(Binder.button("Copy bug report", report));
		return p;
	}

	static boolean enabled(SuperOrbsConfig c, Orb orb)
	{
		switch (orb)
		{
			case HP: return c.orbEnabled_HP();
			case PRAYER: return c.orbEnabled_PRAYER();
			case RUN: return c.orbEnabled_RUN();
			case SPEC: return c.orbEnabled_SPEC();
			case COMPASS: return c.orbEnabled_COMPASS();
			case WORLD_MAP: return c.orbEnabled_WORLD_MAP();
			default: return c.orbEnabled_XP_ORB();
		}
	}

	static boolean hidden(SuperOrbsConfig c, Orb orb)
	{
		return orb == Orb.COMPASS && c.hideCompass() || orb == Orb.WORLD_MAP && c.hideWorldMap()
			|| orb == Orb.XP_ORB && c.hideXpOrb();
	}

	static final class Order extends DragAndDropReorderPane
	{
		private static final String[] LABELS = {"Hitpoints", "Prayer", "Run", "Special attack", "Compass", "World map", "XP"};
		private static final Color[] DOTS = {PanelStyle.HP, PanelStyle.PRAYER, PanelStyle.RUN, PanelStyle.SPEC,
			PanelStyle.MAP, PanelStyle.MAP, PanelStyle.MAP};
		private List<Orb> full;
		private List<Orb> shown;

		Order(Binder b)
		{
			Binder.Binding key = b.bind("order", String.class, SuperOrbsConfig::order, 0, 0, this);
			b.onRefresh(this::refresh);
			addDragListener(component ->
			{
				List<Orb> moved = Arrays.stream(getComponents()).map(c -> Orb.valueOf(c.getName())).collect(Collectors.toList());
				if (isEnabled() && !moved.equals(shown) && moved.size() == shown.size() && moved.containsAll(shown))
				{
					b.write(key, merge(full, moved));
				}
			});
		}

		static String merge(List<Orb> all, List<Orb> moved)
		{
			List<Orb> result = new ArrayList<>(all);
			int next = 0;
			for (int i = 0; i < all.size(); i++)
			{
				if (moved.contains(all.get(i)))
				{
					result.set(i, moved.get(next++));
				}
			}
			return result.stream().map(Orb::name).collect(Collectors.joining(","));
		}

		private void refresh(SuperOrbsConfig c)
		{
			full = LayoutMath.order(c.order(), EnumSet.allOf(Orb.class));
			List<Orb> visible = full.stream().filter(o -> enabled(c, o) && !hidden(c, o)).collect(Collectors.toList());
			if (visible.equals(shown) && isEnabled() == c.groupOrbs())
			{
				return;
			}
			shown = visible;
			setEnabled(c.groupOrbs());
			removeAll();
			for (Orb orb : shown)
			{
				JLabel row = PanelStyle.label(LABELS[orb.ordinal()]);
				row.setName(orb.name());
				row.setEnabled(isEnabled());
				row.setOpaque(true);
				row.setBackground(PanelStyle.TILE);
				row.setPreferredSize(new Dimension(10, 22));
				row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
				row.setIcon(new PanelStyle.Picture(28, 12)
				{
					@Override
					void paint(Graphics2D g, boolean enabled)
					{
						g.setColor(PanelStyle.HINT);
						for (int y = 3; y <= 9; y += 3)
						{
							g.drawLine(6, y, 14, y);
						}
						g.setColor(enabled ? DOTS[orb.ordinal()] : PanelStyle.DISABLED);
						g.fillOval(21, 3, 7, 7);
					}
				});
				add(row);
			}
			revalidate();
			repaint();
		}

		@Override
		protected void processMouseMotionEvent(java.awt.event.MouseEvent e)
		{
			if (isEnabled())
			{
				super.processMouseMotionEvent(e);
			}
		}
	}
}
