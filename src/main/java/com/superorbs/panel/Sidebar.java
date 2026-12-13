package com.superorbs.panel;

import com.superorbs.SuperOrbsConfig;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.util.ImageUtil;

/** Only the queued flag is accessed outside the EDT after injection. */
public final class Sidebar implements Binder.Store
{
	private final SuperOrbsConfig config;
	private final ConfigManager manager;
	private final ClientToolbar toolbar;
	private final ColorPickerManager colours;
	private final AtomicBoolean queued = new AtomicBoolean();
	private Runnable report;
	private NavigationButton button;
	private OrbsPanel panel;
	private RuneliteColorPicker picker;

	@Inject
	public Sidebar(SuperOrbsConfig config, ConfigManager manager, ClientToolbar toolbar, ColorPickerManager colours)
	{
		this.config = config;
		this.manager = manager;
		this.toolbar = toolbar;
		this.colours = colours;
	}

	@Override
	public SuperOrbsConfig config()
	{
		return config;
	}

	@Override
	public void set(String key, Object value)
	{
		manager.setConfiguration(SuperOrbsConfig.GROUP, key, value);
	}

	public void start(Runnable copyReport)
	{
		SwingUtilities.invokeLater(() ->
		{
			report = copyReport;
			sync();
		});
	}

	public void stop()
	{
		SwingUtilities.invokeLater(() ->
		{
			report = null;
			remove();
		});
	}

	public void profileChanged()
	{
		SwingUtilities.invokeLater(() ->
		{
			closePicker();
			sync();
		});
	}

	public void onConfigChanged(ConfigChanged event)
	{
		if (SuperOrbsConfig.GROUP.equals(event.getGroup()) && queued.compareAndSet(false, true))
		{
			SwingUtilities.invokeLater(() ->
			{
				queued.set(false);
				sync();
			});
		}
	}

	private void sync()
	{
		if (report == null || !config.sidebarButton())
		{
			remove();
			return;
		}
		if (panel != null)
		{
			panel.binder.refresh();
			return;
		}
		Map<String, String> tips = new HashMap<>();
		for (ConfigItemDescriptor descriptor : manager.getConfigDescriptor(config).getItems())
		{
			ConfigItem item = descriptor.getItem();
			tips.put(item.keyName(), "<html><b>" + item.name() + "</b><br>" + item.description() + "</html>");
		}
		Binder binder = new Binder(this, (owner, initial, title, done) ->
		{
			closePicker();
			RuneliteColorPicker dialog = colours.create(panel, initial, title, true);
			picker = dialog;
			dialog.setOnClose(value ->
			{
				if (picker == dialog)
				{
					picker = null;
					done.accept(value);
				}
			});
			dialog.setLocationRelativeTo(panel);
			dialog.setVisible(true);
		}, tips::get);
		BufferedImage icon = ImageUtil.loadImageResource(SuperOrbsConfig.class, "panel_icon.png");
		panel = new OrbsPanel(binder, icon, report);
		button = NavigationButton.builder().tooltip("All-in-One Orbs").priority(7).icon(icon).panel(panel).build();
		toolbar.addNavigation(button);
	}

	private void closePicker()
	{
		RuneliteColorPicker old = picker;
		picker = null;
		if (old != null)
		{
			old.dispatchEvent(new java.awt.event.WindowEvent(old, java.awt.event.WindowEvent.WINDOW_CLOSING));
		}
	}

	private void remove()
	{
		closePicker();
		if (button != null)
		{
			toolbar.removeNavigation(button);
			button = null;
			panel = null;
		}
	}
}
