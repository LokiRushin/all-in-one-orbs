package com.superorbs.panel;

import com.superorbs.SuperOrbsConfig;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.components.ColorJButton;

/**
 * Ties panel controls to config keys. Every control that writes registers one {@link Binding} (key, type, getter,
 * range), so a test can check the whole panel against {@link SuperOrbsConfig}. Values are read through the config
 * interface (defaults included) and written through {@link Store#set}, which is ConfigManager in the client; the
 * plugin's own ConfigChanged handling does the rest. A refresh never writes: listeners check {@link #refreshing}, and
 * a write that equals the saved value is dropped.
 */
public final class Binder
{
	/** Where values come from and go to. */
	public interface Store
	{
		SuperOrbsConfig config();

		void set(String key, Object value);
	}

	/** Opens a colour picker and hands back the chosen colour (RuneLite's own picker in the client). */
	public interface ColourPicker
	{
		void pick(Component owner, Color initial, String title, Consumer<Color> done);
	}

	/** One config key a control writes. */
	public static final class Binding
	{
		public final String key;
		public final Class<?> type;
		public final Function<SuperOrbsConfig, ?> getter;
		/** Range the control allows, for ints; 0/0 otherwise. */
		public final int min;
		public final int max;
		/** The control, for tests. */
		JComponent control;

		Binding(String key, Class<?> type, Function<SuperOrbsConfig, ?> getter, int min, int max)
		{
			this.key = key;
			this.type = type;
			this.getter = getter;
			this.min = min;
			this.max = max;
		}

		public JComponent control()
		{
			return control;
		}
	}

	private final Store store;
	private final ColourPicker picker;
	private final Function<String, String> tooltips;
	private final java.util.Map<String, Binding> bindings = new java.util.LinkedHashMap<>();
	private final List<Consumer<SuperOrbsConfig>> refreshers = new ArrayList<>();
	private boolean refreshing;

	public Binder(Store store, ColourPicker picker, Function<String, String> tooltips)
	{
		this.store = store;
		this.picker = picker;
		this.tooltips = tooltips == null ? k -> null : tooltips;
	}

	public List<Binding> bindings()
	{
		return List.copyOf(bindings.values());
	}

	Binding binding(String key)
	{
		return Objects.requireNonNull(bindings.get(key), key);
	}

	/** Reads every control back from the config. Never writes. */
	public void refresh()
	{
		SuperOrbsConfig c = store.config();
		refreshing = true;
		try
		{
			for (Consumer<SuperOrbsConfig> r : refreshers)
			{
				r.accept(c);
			}
		}
		finally
		{
			refreshing = false;
		}
	}

	void onRefresh(Consumer<SuperOrbsConfig> r)
	{
		refreshers.add(r);
	}

	Binding bind(String key, Class<?> type, Function<SuperOrbsConfig, ?> getter, int min, int max, JComponent control)
	{
		Binding b = new Binding(key, type, getter, min, max);
		b.control = control;
		if (bindings.putIfAbsent(key, b) != null)
		{
			throw new IllegalArgumentException("Duplicate panel setting " + key);
		}
		String tip = tooltips.apply(key);
		if (tip != null && control != null)
		{
			control.setToolTipText(tip);
		}
		return b;
	}

	/** Writes unless a refresh is running or the value is what is saved already. */
	void write(Binding b, Object value)
	{
		if (refreshing)
		{
			return;
		}
		if (Objects.equals(b.getter.apply(store.config()), value))
		{
			return;
		}
		store.set(b.key, value);
	}

	// ---- controls ----

	/** A label on the left and a tick box on the right; the whole row toggles it. */
	JComponent check(String key, String label, Function<SuperOrbsConfig, Boolean> get, Predicate<SuperOrbsConfig> enabled)
	{
		JCheckBox box = new JCheckBox();
		box.setOpaque(false);
		JLabel l = PanelStyle.label(label);
		JPanel row = row(l, box);
		Binding b = bind(key, boolean.class, get, 0, 0, box);
		l.setToolTipText(box.getToolTipText());
		box.addActionListener(e -> write(b, box.isSelected()));
		MouseAdapter click = new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (box.isEnabled() && javax.swing.SwingUtilities.isLeftMouseButton(e))
				{
					box.doClick();
				}
			}
		};
		row.addMouseListener(click);
		l.addMouseListener(click);
		onRefresh(c ->
		{
			box.setSelected(Boolean.TRUE.equals(get.apply(c)));
			boolean on = enabled == null || enabled.test(c);
			box.setEnabled(on);
			l.setForeground(on ? PanelStyle.LABEL : PanelStyle.DISABLED);
		});
		return row;
	}

	/** A drop-down of an enum key; labels are the enum's own toString. */
	<E extends Enum<E>> JComponent combo(String key, String label, E[] values, Function<SuperOrbsConfig, E> get,
		Predicate<SuperOrbsConfig> enabled, int comboWidth)
	{
		JComboBox<E> box = new JComboBox<>(values);
		box.setFont(PanelStyle.small());
		box.setPreferredSize(new Dimension(comboWidth, 22));
		JLabel l = PanelStyle.label(label);
		Binding b = bind(key, values[0].getDeclaringClass(), get, 0, 0, box);
		box.addActionListener(e ->
		{
			Object v = box.getSelectedItem();
			if (v != null)
			{
				write(b, v);
			}
		});
		onRefresh(c ->
		{
			box.setSelectedItem(get.apply(c));
			boolean on = enabled == null || enabled.test(c);
			box.setEnabled(on);
			l.setForeground(on ? PanelStyle.LABEL : PanelStyle.DISABLED);
		});
		return row(l, box);
	}

	/**
	 * Segments or picture tiles for a key with a few values; exactly one lit when the saved value is one of them,
	 * none otherwise (Features on Custom).
	 */
	<T> JComponent segments(String key, Class<?> type, Function<SuperOrbsConfig, T> get, List<T> values,
		List<String> labels, List<Icon> icons, boolean tiles, Predicate<SuperOrbsConfig> enabled)
	{
		JPanel p = new JPanel(new GridLayout(1, values.size(), 3, 0));
		p.setOpaque(false);
		List<PanelStyle.Toggle> toggles = new ArrayList<>();
		Binding b = bind(key, type, get, 0, 0, p);
		for (int i = 0; i < values.size(); i++)
		{
			T v = values.get(i);
			PanelStyle.Toggle t = new PanelStyle.Toggle(labels.get(i), icons == null ? null : icons.get(i), tiles);
			t.setToolTipText(p.getToolTipText());
			t.addActionListener(e ->
			{
				// a lit segment stays lit: there is no "nothing" choice
				t.setSelected(true);
				for (PanelStyle.Toggle o : toggles)
				{
					if (o != t)
					{
						o.setSelected(false);
					}
				}
				write(b, v);
			});
			toggles.add(t);
			p.add(t);
		}
		onRefresh(c ->
		{
			T now = get.apply(c);
			boolean on = enabled == null || enabled.test(c);
			for (int i = 0; i < toggles.size(); i++)
			{
				toggles.get(i).setSelected(Objects.equals(values.get(i), now));
				toggles.get(i).setEnabled(on);
			}
		});
		return p;
	}

	/** A Show chip: lit and a filled dot = the plugin draws it; hollow = the game's own; struck = hidden. */
	PanelStyle.Toggle chip(String key, String label, Color dot, Function<SuperOrbsConfig, Boolean> get,
		Function<SuperOrbsConfig, Boolean> hidden)
	{
		PanelStyle.Toggle t = new PanelStyle.Toggle(label, null, false);
		t.dot(dot);
		Binding b = bind(key, boolean.class, get, 0, 0, t);
		t.addActionListener(e -> write(b, t.isSelected()));
		onRefresh(c ->
		{
			boolean on = Boolean.TRUE.equals(get.apply(c));
			t.setSelected(on);
			boolean gone = hidden != null && Boolean.TRUE.equals(hidden.apply(c));
			t.dotShape(gone ? PanelStyle.Dot.STRUCK : on ? PanelStyle.Dot.FILLED : PanelStyle.Dot.HOLLOW);
		});
		return t;
	}

	/** A slider with a spinner for an int key; the slider writes once on release. */
	JComponent slider(String key, String label, Function<SuperOrbsConfig, Integer> get, int min, int max, String unit,
		Predicate<SuperOrbsConfig> enabled)
	{
		JSlider slider = new JSlider(min, max, min);
		slider.setOpaque(false);
		slider.setPreferredSize(new Dimension(80, 22));
		JSpinner spinner = spinner(min, max, unit);
		JLabel l = PanelStyle.label(label);
		Binding b = bind(key, int.class, get, min, max, spinner);
		slider.setToolTipText(spinner.getToolTipText());
		boolean[] syncing = {false};
		slider.addChangeListener(e ->
		{
			if (syncing[0])
			{
				return;
			}
			syncing[0] = true;
			try
			{
				spinner.setValue(slider.getValue());
			}
			finally
			{
				syncing[0] = false;
			}
			if (!slider.getValueIsAdjusting())
			{
				write(b, slider.getValue());
			}
		});
		spinner.addChangeListener(e ->
		{
			if (syncing[0])
			{
				return;
			}
			int v = (Integer) spinner.getValue();
			syncing[0] = true;
			try
			{
				slider.setValue(v);
			}
			finally
			{
				syncing[0] = false;
			}
			write(b, v);
		});
		onRefresh(c ->
		{
			int v = clamp(get.apply(c), min, max);
			syncing[0] = true;
			try
			{
				slider.setValue(v);
				spinner.setValue(v);
			}
			finally
			{
				syncing[0] = false;
			}
			boolean on = enabled == null || enabled.test(c);
			slider.setEnabled(on);
			spinner.setEnabled(on);
			l.setForeground(on ? PanelStyle.LABEL : PanelStyle.DISABLED);
		});
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		row.setBorder(new EmptyBorder(2, 0, 2, 0));
		row.add(l, BorderLayout.WEST);
		row.add(slider, BorderLayout.CENTER);
		row.add(spinner, BorderLayout.EAST);
		return row;
	}

	/** A spinner for an int key. */
	JComponent number(String key, String label, Function<SuperOrbsConfig, Integer> get, int min, int max, String unit,
		Predicate<SuperOrbsConfig> enabled)
	{
		JSpinner spinner = spinner(min, max, unit);
		JLabel l = PanelStyle.label(label);
		Binding b = bind(key, int.class, get, min, max, spinner);
		spinner.addChangeListener(e -> write(b, spinner.getValue()));
		onRefresh(c ->
		{
			spinner.setValue(clamp(get.apply(c), min, max));
			boolean on = enabled == null || enabled.test(c);
			spinner.setEnabled(on);
			l.setForeground(on ? PanelStyle.LABEL : PanelStyle.DISABLED);
		});
		return row(l, spinner);
	}

	/**
	 * A colour with its "use it" tick: tick + swatch. With the tick off the swatch reads "game"; clicking a swatch opens
	 * the picker, and choosing a colour also turns the tick on.
	 */
	JComponent colour(String toggleKey, String colourKey, String label, Function<SuperOrbsConfig, Boolean> getToggle,
		Function<SuperOrbsConfig, Color> getColour)
	{
		JCheckBox box = new JCheckBox();
		box.setOpaque(false);
		ColorJButton swatch = new ColorJButton("game", Color.GRAY);
		swatch.setFont(PanelStyle.small());
		swatch.setPreferredSize(new Dimension(70, 20));
		swatch.setFocusPainted(false);
		Binding tb = bind(toggleKey, boolean.class, getToggle, 0, 0, box);
		Binding cb = bind(colourKey, Color.class, getColour, 0, 0, swatch);
		box.addActionListener(e -> write(tb, box.isSelected()));
		swatch.addActionListener(e ->
		{
			if (picker == null)
			{
				return;
			}
			Color start = getColour.apply(store.config());
			picker.pick(swatch, start, label, chosen ->
			{
				if (chosen != null)
				{
					write(cb, chosen);
					write(tb, true);
				}
			});
		});
		JLabel l = PanelStyle.label(label);
		l.setToolTipText(box.getToolTipText());
		onRefresh(c ->
		{
			boolean on = Boolean.TRUE.equals(getToggle.apply(c));
			box.setSelected(on);
			Color col = getColour.apply(c);
			swatch.setColor(on && col != null ? col : ColorScheme.MEDIUM_GRAY_COLOR);
			swatch.setText(on && col != null ? hex(col) : "game");
		});
		JPanel east = new JPanel(new BorderLayout(4, 0));
		east.setOpaque(false);
		east.add(swatch, BorderLayout.CENTER);
		east.add(box, BorderLayout.EAST);
		return row(l, east);
	}

	/** A colour key without its own tick (the number colours). */
	JComponent colourOnly(String key, String label, Function<SuperOrbsConfig, Color> get, Predicate<SuperOrbsConfig> enabled)
	{
		ColorJButton swatch = new ColorJButton("", Color.GRAY);
		swatch.setFont(PanelStyle.small());
		swatch.setPreferredSize(new Dimension(70, 20));
		swatch.setFocusPainted(false);
		Binding b = bind(key, Color.class, get, 0, 0, swatch);
		swatch.addActionListener(e ->
		{
			if (picker != null)
			{
				picker.pick(swatch, get.apply(store.config()), label, chosen ->
				{
					if (chosen != null)
					{
						write(b, chosen);
					}
				});
			}
		});
		JLabel l = PanelStyle.label(label);
		onRefresh(c ->
		{
			Color col = get.apply(c);
			swatch.setColor(col == null ? Color.GRAY : col);
			swatch.setText(col == null ? "" : hex(col));
			boolean on = enabled == null || enabled.test(c);
			swatch.setEnabled(on);
			l.setForeground(on ? PanelStyle.LABEL : PanelStyle.DISABLED);
		});
		return row(l, swatch);
	}

	/** A plain button for an action the plugin already has (not a key). */
	static JButton button(String text, Runnable action)
	{
		JButton b = new JButton(text);
		b.setFont(PanelStyle.small());
		b.setFocusPainted(false);
		b.setPreferredSize(new Dimension(10, 24));
		b.addActionListener(e -> action.run());
		return b;
	}

	/** A grey line that only shows while {@code when} holds (why a control is disabled). */
	JComponent hintWhen(String text, Predicate<SuperOrbsConfig> when)
	{
		JLabel l = PanelStyle.hint(text);
		onRefresh(c -> l.setVisible(when.test(c)));
		return l;
	}

	static JPanel row(JComponent left, JComponent right)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		row.setBorder(new EmptyBorder(1, 0, 1, 0));
		row.add(left, BorderLayout.CENTER);
		row.add(right, BorderLayout.EAST);
		row.setPreferredSize(new Dimension(10, Math.max(22, right.getPreferredSize().height + 2)));
		return row;
	}

	private static JSpinner spinner(int min, int max, String unit)
	{
		JSpinner s = new JSpinner(new SpinnerNumberModel(min, min, max, 1));
		s.setFont(PanelStyle.small());
		JComponent editor = s.getEditor();
		if (editor instanceof JSpinner.DefaultEditor && unit != null)
		{
			JSpinner.NumberEditor ne = new JSpinner.NumberEditor(s, "#'" + unit + "'");
			s.setEditor(ne);
		}
		s.setPreferredSize(new Dimension(unit != null && unit.length() > 1 ? 66 : 56, 22));
		return s;
	}

	private static int clamp(Integer v, int min, int max)
	{
		int x = v == null ? min : v;
		return Math.max(min, Math.min(max, x));
	}

	static String hex(Color c)
	{
		return String.format("#%06X", c.getRGB() & 0xFFFFFF);
	}
}
