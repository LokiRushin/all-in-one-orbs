package com.superorbs.panel;

import com.superorbs.OrbSizes;
import com.superorbs.SuperOrbsConfig;
import com.superorbs.data.OrbColours;
import com.superorbs.model.CompassFace;
import com.superorbs.model.IconPlace;
import com.superorbs.model.OverheadStyle;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.Palette;
import com.superorbs.model.PrayerTextMode;
import com.superorbs.model.RunRingMode;
import com.superorbs.render.BarPainter;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbState;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;

/** Orbs: pick one orb and see only its settings ("my prayer orb should..."). */
final class OrbsTab
{
	/** The eight picker buttons. */
	static final String[] PICKS = {"All", "HP", "Prayer", "Run", "Spec", "Compass", "Map", "XP"};

	private final Binder b;
	private final JPanel holder = new JPanel(new BorderLayout());
	private final List<JComponent> cards = new ArrayList<>();
	private final List<PanelStyle.Toggle> picks = new ArrayList<>();
	private int shown = -1;

	private OrbsTab(Binder b)
	{
		this.b = b;
		holder.setOpaque(false);
	}

	static OrbsTab build(Binder b)
	{
		OrbsTab t = new OrbsTab(b);
		t.cards.add(t.all());
		t.cards.add(t.hp());
		t.cards.add(t.prayer());
		t.cards.add(t.run());
		t.cards.add(t.spec());
		t.cards.add(t.compass());
		t.cards.add(t.map());
		t.cards.add(t.xp());
		t.show(1);
		return t;
	}

	JComponent component()
	{
		JPanel p = new StackPanel(2);
		JPanel grid = new JPanel(new GridLayout(2, 4, 3, 3));
		grid.setOpaque(false);
		grid.setBorder(new EmptyBorder(6, 0, 4, 0));
		for (int i = 0; i < PICKS.length; i++)
		{
			int index = i;
			PanelStyle.Toggle t = new PanelStyle.Toggle(PICKS[i], null, false);
			t.setSelected(i == shown);
			t.addActionListener(e -> show(index));
			picks.add(t);
			grid.add(t);
		}
		p.add(grid);
		p.add(holder);
		return p;
	}

	/** Panel state only: which orb's card shows. */
	void show(int index)
	{
		if (index == shown)
		{
			if (index < picks.size())
			{
				picks.get(index).setSelected(true);
			}
			return;
		}
		shown = index;
		holder.removeAll();
		holder.add(cards.get(index), BorderLayout.CENTER);
		for (int i = 0; i < picks.size(); i++)
		{
			picks.get(i).setSelected(i == index);
		}
		holder.revalidate();
		holder.repaint();
	}

	int shown()
	{
		return shown;
	}

	// ---- cards ----

	private JComponent all()
	{
		JPanel p = card("All orbs", null);
		p.add(b.check("numberLevelColours", "Number colours by level", SuperOrbsConfig::numberLevelColours, null));
		p.add(b.colourOnly("numberColourFull", "Full colour", SuperOrbsConfig::numberColourFull,
			SuperOrbsConfig::numberLevelColours));
		p.add(b.colourOnly("numberColourLow", "Low colour", SuperOrbsConfig::numberColourLow,
			SuperOrbsConfig::numberLevelColours));
		p.add(b.check("showPercent", "Percent instead of number", SuperOrbsConfig::showPercent, null));
		p.add(b.combo("iconPlace", "Icons", IconPlace.values(), SuperOrbsConfig::iconPlace, null, 110));
		p.add(b.combo("overheadIcons", "Overheads", OverheadStyle.values(), SuperOrbsConfig::overheadIcons, null, 110));
		p.add(b.check("dimWhenOff", "Dim when switched off", SuperOrbsConfig::dimWhenOff, null));
		p.add(b.check("reducedMotion", "Reduced motion", SuperOrbsConfig::reducedMotion, null));
		p.add(b.check("alwaysUseMyColours", "Always use my colours", SuperOrbsConfig::alwaysUseMyColours, null));
		// "Reset colours" is a tick box that acts as a button; the plugin clears it again after resetting
		Binder.Binding reset = b.bind("resetColours", boolean.class, SuperOrbsConfig::resetColours, 0, 0, null);
		javax.swing.JButton button = Binder.button("Reset colours", () -> b.write(reset, true));
		reset.control = button;
		button.setToolTipText("Switches every custom colour off and keeps the saved picks.");
		p.add(button);
		return p;
	}

	private JComponent hp()
	{
		JPanel p = card("Hitpoints", Orb.HP);
		header(p, "HP", "Hp", 0);
		p.add(b.check("showNumber_HP", "Number", SuperOrbsConfig::showNumber_HP, null));
		p.add(PanelStyle.subheading("Timers"));
		p.add(b.check("hpRegenLine", "Hitpoint regen ring", SuperOrbsConfig::hpRegenLine, null));
		p.add(b.check("poisonHitLine", "Next poison/venom hit line", SuperOrbsConfig::poisonHitLine, null));
		p.add(PanelStyle.subheading("Status colours"));
		p.add(b.check("poisonColour", "Poison", SuperOrbsConfig::poisonColour, null));
		p.add(b.check("venomColour", "Venom", SuperOrbsConfig::venomColour, null));
		p.add(b.check("diseaseColour", "Disease", SuperOrbsConfig::diseaseColour, null));
		p.add(b.check("hpColourRamp", "Colour by health", SuperOrbsConfig::hpColourRamp, null));
		p.add(PanelStyle.subheading("Warnings"));
		p.add(b.number("lowHpPercent", "Low hitpoints at", SuperOrbsConfig::lowHpPercent, 1, 99, "%", null));
		p.add(b.check("lowHpFlash", "Flash the orb", SuperOrbsConfig::lowHpFlash, null));
		p.add(b.check("lowHpRim", "Pulse the rim", SuperOrbsConfig::lowHpRim, null));
		p.add(PanelStyle.subheading("Hover"));
		p.add(b.check("hpTooltip", "Hover box", SuperOrbsConfig::hpTooltip, null));
		colours(p, "Hp", SuperOrbsConfig::customHpRingColour, SuperOrbsConfig::ringColourHp,
			SuperOrbsConfig::customHpInnerColour, SuperOrbsConfig::innerColourHp);
		return p;
	}

	private JComponent prayer()
	{
		JPanel p = card("Prayer", Orb.PRAYER);
		header(p, "PRAYER", "Prayer", 1);
		p.add(b.check("showNumber_PRAYER", "Number", SuperOrbsConfig::showNumber_PRAYER, null));
		p.add(b.combo("prayerTextMode", "Second line", PrayerTextMode.values(), SuperOrbsConfig::prayerTextMode, null, 110));
		p.add(PanelStyle.subheading("Timers"));
		p.add(b.check("drainLine", "Drain progress ring", SuperOrbsConfig::drainLine, null));
		p.add(b.check("flickLine", "Flick line", SuperOrbsConfig::flickLine, null));
		p.add(b.check("flickDot", "Flick dot", SuperOrbsConfig::flickDot, c -> c.look() != OrbLook.BARS));
		p.add(b.hintWhen("The flick dot needs a ring look", c -> c.look() == OrbLook.BARS));
		p.add(b.check("doseGhost", "Dose ghost line", SuperOrbsConfig::doseGhost, null));
		p.add(b.check("regenPotionLine", "Regen-potion interval line", SuperOrbsConfig::regenPotionLine, null));
		p.add(PanelStyle.subheading("Warnings"));
		p.add(b.number("lowPrayerAt", "Low prayer at", SuperOrbsConfig::lowPrayerAt, 1, 99, " pts", null));
		p.add(b.check("lowPrayerFlash", "Flash the orb", SuperOrbsConfig::lowPrayerFlash, null));
		p.add(b.check("lowPrayerRim", "Pulse the rim", SuperOrbsConfig::lowPrayerRim, null));
		p.add(b.check("lowPrayerNotify", "Notification", SuperOrbsConfig::lowPrayerNotify, null));
		p.add(b.check("quickPrayerReminder", "Quick-prayers-off reminder", SuperOrbsConfig::quickPrayerReminder, null));
		p.add(b.check("regenPotionReminder", "Regen-potion reminder rim", SuperOrbsConfig::regenPotionReminder, null));
		p.add(PanelStyle.subheading("Hover"));
		p.add(b.check("prayerTooltip", "Hover box", SuperOrbsConfig::prayerTooltip, null));
		p.add(b.check("quickPrayerPreview", "Quick prayer preview", SuperOrbsConfig::quickPrayerPreview, null));
		colours(p, "Prayer", SuperOrbsConfig::customPrayerRingColour, SuperOrbsConfig::ringColourPrayer,
			SuperOrbsConfig::customPrayerInnerColour, SuperOrbsConfig::innerColourPrayer);
		p.add(wrap("Flick trainer, metronome and prayer bar: in the settings list, Prayer and Alerts & sounds."));
		return p;
	}

	private JComponent run()
	{
		JPanel p = card("Run", Orb.RUN);
		header(p, "RUN", "Run", 2);
		p.add(b.check("showNumber_RUN", "Number", SuperOrbsConfig::showNumber_RUN, null));
		p.add(PanelStyle.subheading("Timers"));
		p.add(b.combo("runRingMode", "Run ring", RunRingMode.values(), SuperOrbsConfig::runRingMode, null, 120));
		p.add(b.check("staminaLine", "Stamina time ring", SuperOrbsConfig::staminaLine, null));
		p.add(PanelStyle.subheading("Warnings"));
		p.add(b.number("lowRunAt", "Low run at", SuperOrbsConfig::lowRunAt, 1, 99, "%", null));
		p.add(b.check("lowRunFlash", "Flash the orb", SuperOrbsConfig::lowRunFlash, null));
		p.add(b.check("lowRunRim", "Pulse the rim", SuperOrbsConfig::lowRunRim, null));
		p.add(PanelStyle.subheading("Hover"));
		p.add(b.check("runTooltip", "Hover box", SuperOrbsConfig::runTooltip, null));
		colours(p, "Run", SuperOrbsConfig::customRunRingColour, SuperOrbsConfig::ringColourRun,
			SuperOrbsConfig::customRunInnerColour, SuperOrbsConfig::innerColourRun);
		return p;
	}

	private JComponent spec()
	{
		JPanel p = card("Spec", Orb.SPEC);
		header(p, "SPEC", "Spec", 3);
		p.add(b.check("showNumber_SPEC", "Number", SuperOrbsConfig::showNumber_SPEC, null));
		p.add(PanelStyle.subheading("Timers"));
		p.add(b.check("specRegenLine", "Spec regen ring", SuperOrbsConfig::specRegenLine, null));
		p.add(PanelStyle.subheading("Special attack"));
		p.add(b.check("specNotch", "Spec cost mark", SuperOrbsConfig::specNotch, null));
		p.add(b.check("specDimBelowCost", "Dim below cost", SuperOrbsConfig::specDimBelowCost, null));
		p.add(b.check("armedHalo", "Highlight when spec is on", SuperOrbsConfig::armedHalo, null));
		p.add(b.check("hideSpecWithoutSpecial", "Hide when no special", SuperOrbsConfig::hideSpecWithoutSpecial, null));
		p.add(PanelStyle.subheading("Hover"));
		p.add(b.check("specTooltip", "Hover box", SuperOrbsConfig::specTooltip, null));
		colours(p, "Spec", SuperOrbsConfig::customSpecRingColour, SuperOrbsConfig::ringColourSpec,
			SuperOrbsConfig::customSpecInnerColour, SuperOrbsConfig::innerColourSpec);
		return p;
	}

	private JComponent compass()
	{
		JPanel p = card("Compass", Orb.COMPASS);
		header(p, "COMPASS", "Compass", -1);
		p.add(b.combo("compassFace", "Face", CompassFace.values(), SuperOrbsConfig::compassFace,
			c -> c.look() == OrbLook.SQUARE || c.look() == OrbLook.ROUNDED_SQUARE, 110));
		p.add(b.hintWhen("The face needs the Square or Round look",
			c -> c.look() != OrbLook.SQUARE && c.look() != OrbLook.ROUNDED_SQUARE));
		p.add(b.check("compassWedges", "Click a wedge to face it", SuperOrbsConfig::compassWedges, null));
		p.add(b.check("compassAllLetters", "All four letters", SuperOrbsConfig::compassAllLetters, null));
		colours(p, "Compass", SuperOrbsConfig::customCompassRingColour, SuperOrbsConfig::ringColourCompass,
			SuperOrbsConfig::customCompassInnerColour, SuperOrbsConfig::innerColourCompass);
		p.add(wrap("Wedge lines, shade and letter colours: in the settings list, Compass."));
		return p;
	}

	private JComponent map()
	{
		JPanel p = card("World map", Orb.WORLD_MAP);
		header(p, "WORLD_MAP", "WorldMap", -1);
		return p;
	}

	private JComponent xp()
	{
		JPanel p = card("XP", Orb.XP_ORB);
		header(p, "XP_ORB", "XpOrb", -1);
		return p;
	}

	// ---- shared pieces ----

	/** Title line with the orb's state: drawn by the plugin, the game's own, or hidden. */
	private JPanel card(String title, Orb orb)
	{
		JPanel p = new StackPanel(1);
		JPanel head = new JPanel(new BorderLayout());
		head.setOpaque(false);
		head.setBorder(new EmptyBorder(4, 0, 2, 0));
		JLabel t = new JLabel(title);
		t.setFont(PanelStyle.bold());
		t.setForeground(Color.WHITE);
		head.add(t, BorderLayout.CENTER);
		if (orb != null)
		{
			if (orb != Orb.WORLD_MAP && orb != Orb.XP_ORB)
			{
				b.onRefresh(c -> t.setIcon(sample(c, orb)));
			}
			head.add(visibility(orb), BorderLayout.EAST);
		}
		p.add(head);
		JPanel line = new JPanel();
		line.setBackground(ColorScheme.MEDIUM_GRAY_COLOR);
		line.setPreferredSize(new java.awt.Dimension(10, 1));
		p.add(line);
		return p;
	}

	/** Shares the Setup chip binding. Hiding a map control preserves its previous replacement setting. */
	private JComponent visibility(Orb orb)
	{
		if (orb == Orb.WORLD_MAP || orb == Orb.XP_ORB)
		{
			return orb == Orb.WORLD_MAP ? b.check("hideWorldMap", "Hidden", SuperOrbsConfig::hideWorldMap, null)
				: b.check("hideXpOrb", "Hidden", SuperOrbsConfig::hideXpOrb, null);
		}
		JComboBox<String> state = new JComboBox<>(new String[]{"Shown", "Game's own"});
		state.setFont(PanelStyle.small());
		state.setPreferredSize(new java.awt.Dimension(88, 22));
		Binder.Binding hide;
		switch (orb)
		{
			case COMPASS:
				hide = b.bind("hideCompass", boolean.class, SuperOrbsConfig::hideCompass, 0, 0, state);
				break;
			default:
				hide = null;
		}
		if (hide != null)
		{
			state.addItem("Hidden");
		}
		String key = "orbEnabled_" + orb.name();
		state.addActionListener(e ->
		{
			int index = state.getSelectedIndex();
			if (index != 2)
			{
				b.write(b.binding(key), index == 0);
			}
			if (hide != null)
			{
				b.write(hide, index == 2);
			}
		});
		b.onRefresh(c ->
		{
			if (hide == null)
			{
				state.setToolTipText(b.binding(key).control().getToolTipText());
			}
			state.setSelectedIndex(LayoutTab.hidden(c, orb) ? 2 : LayoutTab.enabled(c, orb) ? 0 : 1);
		});
		JPanel wrapper = new JPanel(new java.awt.GridBagLayout());
		wrapper.setOpaque(false);
		wrapper.add(state);
		return wrapper;
	}

	// The live map painter expects game sprites. Keep the panel independent of the client and login state.
	private static BufferedImage compassArt()
	{
		BufferedImage art = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = art.createGraphics();
		g.setColor(PanelStyle.HP);
		g.fillPolygon(new int[]{10, 6, 14}, new int[]{1, 10, 10}, 3);
		g.setColor(Color.WHITE);
		g.fillPolygon(new int[]{10, 6, 14}, new int[]{19, 10, 10}, 3);
		g.dispose();
		return art;
	}

	private static javax.swing.Icon sample(SuperOrbsConfig c, Orb orb)
	{
		Color[] colours = {Palette.HP, Palette.PRAYER, Palette.RUN_ON, Palette.SPEC, PanelStyle.MAP, PanelStyle.MAP, PanelStyle.MAP};
		Color colour = colours[orb.ordinal()];
		double scale = OrbSizes.percent(c, orb) / 100.0;
		boolean bars = c.look() == OrbLook.BARS && !orb.isMapControl();
		OrbState.Builder sample = OrbState.builder().orb(orb).look(c.look()).rim(c.rim()).ringThickness(c.ringThickness())
			.level(.62).fraction(.62).ringColour(colour).discColour(colour).text(orb.isMapControl() ? "" : "62");
		if (orb.isMapControl())
		{
			sample.solidBorder(true).icon(compassArt()).compassDiameter(20)
				.compassLetters(c.compassFace() == CompassFace.LETTERS).compassGameImage(c.compassFace() == CompassFace.GAME);
		}
		OrbState state = OrbColours.apply(c, orb, sample, null).build();
		int size = Math.min(40, (int) Math.ceil(38 * scale));
		return new PanelStyle.Picture(size, size)
		{
			@Override
			void paint(java.awt.Graphics2D g, boolean enabled)
			{
				double fit = Math.min(1, size / (38 * scale));
				g.scale(fit, fit);
				int side = (int) Math.round(size / fit);
				if (bars)
				{
					boolean tall = orb == Orb.HP || orb == Orb.PRAYER;
					int w = tall ? side / 2 : side;
					int h = tall ? side : side / 2;
					BarPainter.paint(g, state, new java.awt.Rectangle((side - w) / 2, (side - h) / 2, w, h), scale, 0, true, false);
				}
				else
				{
					OrbPainter.paint(g, state, side / 2, side / 2, scale, 0, true);
				}
			}
		};
	}

	/** Size (needs Separate) and, for the four status orbs, the bar length and width (need the Bars look). */
	private void header(JPanel p, String orb, String camel, int bar)
	{
		Function<SuperOrbsConfig, Integer> size;
		switch (orb)
		{
			case "HP":
				size = SuperOrbsConfig::size_HP;
				break;
			case "PRAYER":
				size = SuperOrbsConfig::size_PRAYER;
				break;
			case "RUN":
				size = SuperOrbsConfig::size_RUN;
				break;
			case "SPEC":
				size = SuperOrbsConfig::size_SPEC;
				break;
			case "COMPASS":
				size = SuperOrbsConfig::size_COMPASS;
				break;
			case "WORLD_MAP":
				size = SuperOrbsConfig::size_WORLD_MAP;
				break;
			default:
				size = SuperOrbsConfig::size_XP_ORB;
				break;
		}
		p.add(b.slider("size_" + orb, orb.equals("WORLD_MAP") || orb.equals("XP_ORB") ? "Layout size" : "Size", size, 50, 200, "%", c -> !c.groupOrbs()));
		p.add(b.hintWhen("Own sizes need Separate (Layout tab)", SuperOrbsConfig::groupOrbs));
		if (bar >= 0)
		{
			Function<SuperOrbsConfig, Integer> length;
			Function<SuperOrbsConfig, Integer> width;
			switch (bar)
			{
				case 0:
					length = SuperOrbsConfig::barLength_HP;
					width = SuperOrbsConfig::barWidth_HP;
					break;
				case 1:
					length = SuperOrbsConfig::barLength_PRAYER;
					width = SuperOrbsConfig::barWidth_PRAYER;
					break;
				case 2:
					length = SuperOrbsConfig::barLength_RUN;
					width = SuperOrbsConfig::barWidth_RUN;
					break;
				default:
					length = SuperOrbsConfig::barLength_SPEC;
					width = SuperOrbsConfig::barWidth_SPEC;
					break;
			}
			JPanel bars = new JPanel(new GridLayout(1, 2, 6, 0));
			bars.setOpaque(false);
			bars.add(b.number("barLength_" + orb, "Length", length, 30, 400, null, c -> c.look() == OrbLook.BARS));
			bars.add(b.number("barWidth_" + orb, "Width", width, 6, 80, null, c -> c.look() == OrbLook.BARS));
			p.add(bars);
			p.add(b.hintWhen("Bar sizes need the Bars look", c -> c.look() != OrbLook.BARS));
		}
	}

	private void colours(JPanel p, String camel, Function<SuperOrbsConfig, Boolean> ringOn,
		Function<SuperOrbsConfig, Color> ring, Function<SuperOrbsConfig, Boolean> innerOn,
		Function<SuperOrbsConfig, Color> inner)
	{
		p.add(PanelStyle.subheading("Colours"));
		p.add(b.colour("custom" + camel + "RingColour", "ringColour" + camel, "Ring", ringOn, ring));
		p.add(b.colour("custom" + camel + "InnerColour", "innerColour" + camel, "Inside", innerOn, inner));
	}

	private static JComponent wrap(String text)
	{
		JLabel l = PanelStyle.hint("<html>" + text.replace("&", "&amp;") + "</html>");
		l.setBorder(new EmptyBorder(6, 0, 0, 0));
		return l;
	}
}
