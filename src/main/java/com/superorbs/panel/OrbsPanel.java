package com.superorbs.panel;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;

final class OrbsPanel extends PluginPanel
{
	final Binder binder;
	final JPanel body = new JPanel(new BorderLayout());
	final MaterialTabGroup tabs = new MaterialTabGroup(body);
	final OrbsTab orbs;

	OrbsPanel(Binder binder, BufferedImage icon, Runnable report)
	{
		super(false);
		this.binder = binder;
		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		JPanel header = new JPanel(new BorderLayout());
		header.setOpaque(false);
		header.setBorder(new EmptyBorder(4, 6, 0, 6));
		JLabel title = new JLabel("All-in-One Orbs", new ImageIcon(icon), JLabel.LEFT);
		title.setForeground(Color.WHITE);
		title.setFont(PanelStyle.bold());
		JButton help = Binder.button("?", () -> JOptionPane.showMessageDialog(this,
			"Use Setup to show or replace game orbs.\nChoose an orb under Orbs to fine-tune it.\n"
			+ "In Layout, choose Separate to move individual orbs.\nHold Alt and drag to move, or Alt-right-click to reset one.\n"
			+ "In fixed mode, grouped orbs stay in the game’s positions.", "All-in-One Orbs", JOptionPane.INFORMATION_MESSAGE));
		help.setPreferredSize(new Dimension(24, 24));
		help.setBorder(null);
		header.add(title, BorderLayout.CENTER);
		header.add(help, BorderLayout.EAST);
		header.add(tabs, BorderLayout.SOUTH);
		add(header, BorderLayout.NORTH);
		add(body, BorderLayout.CENTER);
		JLabel footer = PanelStyle.hint("Hold Alt and drag an orb");
		footer.setHorizontalAlignment(JLabel.CENTER);
		footer.setBorder(new EmptyBorder(6, 0, 6, 0));
		add(footer, BorderLayout.SOUTH);

		orbs = OrbsTab.build(binder);
		tab("Setup", SetupTab.build(binder));
		tab("Orbs", orbs.component());
		tab("Layout", LayoutTab.build(binder, report));
		tabs.setLayout(new java.awt.GridLayout(1, 3));
		tabs.select(tabs.getTab(0));
		binder.refresh();
	}

	private void tab(String name, JComponent page)
	{
		page.setBorder(new EmptyBorder(0, 6, 6, 6));
		JScrollPane scroll = new JScrollPane(page, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
			JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.setBorder(null);
		scroll.getViewport().setBackground(ColorScheme.DARK_GRAY_COLOR);
		scroll.getVerticalScrollBar().setPreferredSize(new Dimension(7, 0));
		MaterialTab tab = new MaterialTab(name, tabs, scroll);
		tab.setFont(PanelStyle.small());
		tabs.addTab(tab);
	}
}
