package com.superorbs.panel;

import com.superorbs.Preset;
import com.superorbs.SuperOrbsConfig;
import com.superorbs.data.OrbColours;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.Palette;
import com.superorbs.model.RimStyle;
import com.superorbs.model.RingThickness;
import java.awt.Color;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.ui.components.ColorJButton;

/** Setup: how the orbs look and how much they show. Fits the smallest client without scrolling. */
final class SetupTab
{
	static final List<OrbLook> LOOKS = Arrays.asList(OrbLook.RINGS, OrbLook.CLASSIC, OrbLook.SQUARE,
		OrbLook.ROUNDED_SQUARE, OrbLook.BARS);
	private static final EnumSet<OrbLook> RING_LOOKS = EnumSet.of(OrbLook.RINGS, OrbLook.SQUARE, OrbLook.ROUNDED_SQUARE);

	private SetupTab()
	{
	}

	static JComponent build(Binder b)
	{
		JPanel p = new StackPanel(2);

		p.add(PanelStyle.section("Look", null));
		List<Icon> pictures = new ArrayList<>();
		for (OrbLook l : LOOKS)
		{
			pictures.add(PanelStyle.lookPicture(l));
		}
		JComponent tiles = b.segments("look", OrbLook.class, SuperOrbsConfig::look, LOOKS,
			Arrays.asList("Rings", "Classic", "Square", "Round", "Bars"), pictures, true, null);
		tiles.getComponent(4).setName("bars");
		((JComponent) tiles.getComponent(4)).setToolTipText("<html>Bars<br>With Together in fixed mode the plugin draws Square there.</html>");
		p.add(tiles);
		JPanel ringRim = new JPanel(new GridLayout(1, 2, 8, 0));
		ringRim.setOpaque(false);
		ringRim.add(b.combo("ringThickness", "Ring", RingThickness.values(), SuperOrbsConfig::ringThickness,
			c -> RING_LOOKS.contains(c.look()), 68));
		ringRim.add(b.combo("rim", "Rim", RimStyle.values(), SuperOrbsConfig::rim, null, 68));
		p.add(ringRim);

		p.add(PanelStyle.section("Features", null));
		p.add(b.segments("preset", Preset.class, SuperOrbsConfig::preset,
			Arrays.asList(Preset.MINIMAL, Preset.PVM, Preset.EVERYTHING),
			Arrays.asList("Minimal", "PvM", "Everything"), null, false, null));
		JLabel what = PanelStyle.hint(" ");
		b.onRefresh(c -> what.setText(featuresLine(c.preset())));
		p.add(what);

		p.add(PanelStyle.section("Show", "click to switch"));
		JPanel four = new JPanel(new GridLayout(1, 4, 3, 0));
		four.setOpaque(false);
		four.add(b.chip("orbEnabled_HP", "HP", PanelStyle.HP, SuperOrbsConfig::orbEnabled_HP, null));
		four.add(b.chip("orbEnabled_PRAYER", "Prayer", PanelStyle.PRAYER, SuperOrbsConfig::orbEnabled_PRAYER, null));
		four.add(b.chip("orbEnabled_RUN", "Run", PanelStyle.RUN, SuperOrbsConfig::orbEnabled_RUN, null));
		four.add(b.chip("orbEnabled_SPEC", "Spec", PanelStyle.SPEC, SuperOrbsConfig::orbEnabled_SPEC, null));
		p.add(four);
		JPanel three = new JPanel(new GridLayout(1, 1, 3, 0));
		three.setOpaque(false);
		three.add(b.chip("orbEnabled_COMPASS", "Compass", PanelStyle.MAP, SuperOrbsConfig::orbEnabled_COMPASS,
			SuperOrbsConfig::hideCompass));
		p.add(three);
		p.add(PanelStyle.hint("Off = game orb. Struck = hidden (Orbs)."));

		p.add(PanelStyle.section("Size", null));
		p.add(b.slider("scalePercent", "UI scale", SuperOrbsConfig::scalePercent, 60, 200, "%", null));
		p.add(PanelStyle.section("Colours", "ring colours"));
		JPanel colours = new JPanel(new GridLayout(1, 4, 3, 0));
		Color[] defaults = {Palette.HP, Palette.PRAYER, Palette.RUN, Palette.SPEC};
		for (Orb orb : Orb.STATUS_ORBS)
		{
			OrbColours keys = OrbColours.valueOf(orb.name());
			JButton source = (JButton) b.binding(keys.ringColourKey).control();
			ColorJButton swatch = new ColorJButton(OrbsTab.PICKS[orb.ordinal() + 1], defaults[orb.ordinal()]);
			swatch.setFont(PanelStyle.small());
			swatch.setBorder(null);
			swatch.setPreferredSize(new java.awt.Dimension(10, 24));
			swatch.setToolTipText(source.getToolTipText());
			swatch.addActionListener(e -> source.doClick(0));
			b.onRefresh(c -> swatch.setColor(keys.ringEnabled.test(c) ? keys.ringColour.apply(c) : defaults[orb.ordinal()]));
			colours.add(swatch);
		}
		p.add(colours);
		return p;
	}

	static String featuresLine(Preset p)
	{
		switch (p)
		{
			case MINIMAL:
				return "Rings, timers, low flashes, flick line";
			case PVM:
				return "Adds flick dot, dose ghost, spec cost, hover";
			case EVERYTHING:
				return "Adds time left, prayer alerts, reminders";
			default:
				return "Custom: your own mix of features";
		}
	}
}
