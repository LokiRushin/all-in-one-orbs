package com.superorbs.panel;

import com.superorbs.SuperOrbsConfig;
import com.superorbs.model.Orb;
import com.superorbs.model.OverheadStyle;
import com.superorbs.model.OrbLook;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PanelTest
{
	private OverheadStyle overhead = OverheadStyle.GAME;
	private boolean enabled = true;
	private int scale = 137;
	private OrbLook look = OrbLook.RINGS;
	private final SuperOrbsConfig config = new SuperOrbsConfig()
	{
		@Override
		public OverheadStyle overheadIcons()
		{
			return overhead;
		}

		@Override
		public OrbLook look()
		{
			return look;
		}

		@Override
		public boolean sidebarButton()
		{
			return enabled;
		}

		@Override
		public int scalePercent()
		{
			return scale;
		}
	};
	private final ConfigManager manager = mock(ConfigManager.class);
	private final ClientToolbar toolbar = mock(ClientToolbar.class);
	private final Sidebar sidebar = new Sidebar(config, manager, toolbar, null);
	private OrbsPanel panel;

	@Before
	public void setup() throws Exception
	{
		doCallRealMethod().when(manager).getConfigDescriptor(config);
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
		sidebar.start(() -> {});
		SwingUtilities.invokeAndWait(() ->
		{
			ArgumentCaptor<NavigationButton> nav = ArgumentCaptor.forClass(NavigationButton.class);
			verify(toolbar).addNavigation(nav.capture());
			panel = (OrbsPanel) nav.getValue().getPanel();
		});
	}

	@Test
	public void bindingsMatchConfigAndLoadingWritesNothing() throws Exception
	{
		Map<String, ConfigItemDescriptor> descriptors = manager.getConfigDescriptor(config).getItems().stream()
			.collect(Collectors.toMap(d -> d.getItem().keyName(), Function.identity()));
		SwingUtilities.invokeAndWait(() ->
		{
			Set<String> seen = new HashSet<>();
			for (Binder.Binding binding : panel.binder.bindings())
			{
				assertTrue(binding.key, seen.add(binding.key));
				ConfigItemDescriptor d = descriptors.get(binding.key);
				assertNotNull(binding.key, d);
				assertEquals(binding.key, d.getType(), binding.type);
				assertNotNull(binding.key, binding.control());
				if (binding.type == int.class)
				{
					assertEquals(binding.key, d.getRange().min(), binding.min);
					assertEquals(binding.key, d.getRange().max(), binding.max);
				}
			}
			assertTrue(seen.containsAll(Arrays.asList("railGap_HP", "railGap_PRAYER", "railGap_RUN", "railGap_SPEC")));
			assertEquals(118, seen.size());
			for (String key : descriptors.keySet())
			{
				if (key.matches("orbEnabled_(WORLD_MAP|XP_ORB)|.*(WorldMap|XpOrb).*Colour.*|.*Colour(WorldMap|XpOrb)"))
				{
					assertFalse(key, seen.contains(key));
					assertTrue(key, descriptors.get(key).getItem().hidden());
				}
			}
			assertTrue(seen.containsAll(Arrays.asList("hideWorldMap", "hideXpOrb", "orbEnabled_COMPASS")));
			assertTrue(seen.contains("overheadIcons"));
			panel.binder.refresh();
		});
		verify(manager, times(2)).getConfigDescriptor(config);
		verifyNoMoreInteractions(manager);
	}

	private Component control(String key)
	{
		return panel.binder.bindings().stream().filter(b -> key.equals(b.key)).findFirst().orElseThrow().control();
	}

	@Test
	public void changesWriteOnceAndConfigChangedReadsBack() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			((JSpinner) control("scalePercent")).setValue(140);
			((JCheckBox) control("hideWiki")).doClick(0);
		});
		verify(manager).setConfiguration(SuperOrbsConfig.GROUP, "scalePercent", (Object) 140);
		verify(manager).setConfiguration(SuperOrbsConfig.GROUP, "hideWiki", (Object) true);
		verify(manager).getConfigDescriptor(config);
		scale = 165;
		change("scalePercent");
		SwingUtilities.invokeAndWait(() -> assertEquals(165, ((JSpinner) control("scalePercent")).getValue()));
		verifyNoMoreInteractions(manager);
	}

	@Test
	public void overheadChoice() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			panel.tabs.select(panel.tabs.getTab(1));
			panel.orbs.show(0);
			javax.swing.JComboBox<?> box = (javax.swing.JComboBox<?>) control("overheadIcons");
			assertEquals(OverheadStyle.GAME, box.getSelectedItem());
			box.setSelectedItem(OverheadStyle.CLEAN);
		});
		verify(manager).setConfiguration(SuperOrbsConfig.GROUP, "overheadIcons", (Object) OverheadStyle.CLEAN);
		verify(manager).getConfigDescriptor(config);
		change("overheadIcons");
		SwingUtilities.invokeAndWait(() -> assertEquals(OverheadStyle.GAME,
			((javax.swing.JComboBox<?>) control("overheadIcons")).getSelectedItem()));
		verifyNoMoreInteractions(manager);
	}

	private void change(String key)
	{
		ConfigChanged event = new ConfigChanged();
		event.setGroup(SuperOrbsConfig.GROUP);
		event.setKey(key);
		sidebar.onConfigChanged(event);
	}

	@Test
	public void sidebarFollowsSettingProfileAndShutdown() throws Exception
	{
		assertTrue(new SuperOrbsConfig() {}.sidebarButton());
		enabled = false;
		change("sidebarButton");
		SwingUtilities.invokeAndWait(() -> verify(toolbar).removeNavigation(any()));
		enabled = true;
		sidebar.profileChanged();
		sidebar.stop();
		SwingUtilities.invokeAndWait(() ->
		{
			verify(toolbar, times(2)).addNavigation(any());
			verify(toolbar, times(2)).removeNavigation(any());
		});
	}

	@Test
	public void selectedPresetAndRefreshingNonDefaultValuesDoNotWrite() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Container presets = (Container) control("preset");
			((PanelStyle.Toggle) presets.getComponent(0)).doClick(0);
			panel.binder.refresh();
		});
		verify(manager).getConfigDescriptor(config);
		verifyNoMoreInteractions(manager);
	}

	@Test
	public void draggingFirstOrbBelowPrayerWritesFullOrder() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			LayoutTab.Order order = (LayoutTab.Order) control("order");
			order.setSize(206, order.getPreferredSize().height);
			order.doLayout();
			mouse(order, MouseEvent.MOUSE_PRESSED, 10);
			mouse(order, MouseEvent.MOUSE_DRAGGED, 17);
			mouse(order, MouseEvent.MOUSE_DRAGGED, 32);
			mouse(order, MouseEvent.MOUSE_RELEASED, 32);
		});
		verify(manager).setConfiguration(SuperOrbsConfig.GROUP, "order",
			(Object) "PRAYER,HP,RUN,SPEC,COMPASS,WORLD_MAP,XP_ORB");
	}

	private static void mouse(Component source, int event, int y)
	{
		source.dispatchEvent(new MouseEvent(source, event, 0, MouseEvent.BUTTON1_DOWN_MASK,
			10, y, 1, false, MouseEvent.BUTTON1));
	}

	@Test
	public void arrangementGreysOutForBarsLookAndComesBackLive() throws Exception
	{
		for (OrbLook choice : new OrbLook[]{OrbLook.BARS, OrbLook.RINGS, OrbLook.BARS, OrbLook.CLASSIC})
		{
			look = choice;
			change("look");
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() ->
			{
				boolean bars = look == OrbLook.BARS;
				Container arrangement = (Container) control("arrangement");
				for (Component toggle : arrangement.getComponents())
				{
					assertEquals(look.name(), !bars, toggle.isEnabled());
				}
				JLabel hint = barsHint(arrangement.getParent());
				assertNotNull(hint);
				assertEquals(look.name(), bars, hint.isVisible());
			});
		}
	}

	private static JLabel barsHint(Container root)
	{
		for (Component c : root.getComponents())
		{
			if (c instanceof JLabel && String.valueOf(((JLabel) c).getText()).contains("Bars look"))
			{
				return (JLabel) c;
			}
			if (c instanceof Container)
			{
				JLabel found = barsHint((Container) c);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	@Test
	public void hiddenOrbsKeepTheirSlots()
	{
		assertEquals("RUN,PRAYER,HP,SPEC,COMPASS,WORLD_MAP,XP_ORB",
			LayoutTab.Order.merge(Arrays.asList(Orb.values()), List.of(Orb.RUN, Orb.HP)));
	}

	@Test
	public void switchingLooksAndOpeningEveryCardIsReadOnly() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			panel.setSize(PluginPanel.PANEL_WIDTH, 503);
			panel.tabs.select(panel.tabs.getTab(1));
			BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
			for (OrbLook choice : OrbLook.values())
			{
				look = choice;
				scale = choice == OrbLook.BARS ? 200 : 100;
				panel.binder.refresh();
				for (int i = 0; i < OrbsTab.PICKS.length; i++)
				{
					panel.orbs.show(i);
					layout(panel);
					Graphics2D graphics = image.createGraphics();
					panel.printAll(graphics);
					graphics.dispose();
				}
			}
		});
		verify(manager).getConfigDescriptor(config);
		verifyNoMoreInteractions(manager);
	}

	@Test
	public void renderTabs() throws Exception
	{
		scale = 100;
		SwingUtilities.invokeAndWait(() ->
		{
			panel.binder.refresh();
			panel.orbs.show(2);
			panel.setSize(PluginPanel.PANEL_WIDTH, 503);
			int i = 0;
			for (String tab : List.of("setup", "orbs", "layout"))
			{
				panel.tabs.select(panel.tabs.getTab(i++));
				layout(panel);
				BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
				Graphics2D g = image.createGraphics();
				panel.printAll(g);
				g.dispose();
				File file = new File("build/renders/panel1-render-" + tab + ".png");
				file.getParentFile().mkdirs();
				try
				{
					ImageIO.write(image, "png", file);
				}
				catch (IOException ex)
				{
					throw new UncheckedIOException(ex);
				}
				if (tab.equals("setup"))
				{
					JScrollPane scroll = (JScrollPane) panel.body.getComponent(0);
					assertFalse(scroll.getVerticalScrollBar().isVisible());
				}
			}
		});
	}

	private static void layout(Container parent)
	{
		parent.doLayout();
		for (Component child : parent.getComponents())
		{
			if (child instanceof Container)
			{
				layout((Container) child);
			}
		}
	}
}
