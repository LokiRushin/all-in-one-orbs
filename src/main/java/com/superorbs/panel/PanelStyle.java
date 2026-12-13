package com.superorbs.panel;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Graphics;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** Colours, fonts and the few painted pieces of the side panel (stock ColorScheme and FontManager only). */
final class PanelStyle
{
	/** Labels on the panel background, about 8.6:1. */
	static final Color LABEL = ColorScheme.TEXT_COLOR;
	/** Hint lines, about 6:1. */
	static final Color HINT = ColorScheme.LIGHT_GRAY_COLOR;
	/** Disabled text, about 3.2:1. */
	static final Color DISABLED = new Color(0x767676);
	static final Color TILE = ColorScheme.DARKER_GRAY_COLOR;
	static final Color TILE_ON = ColorScheme.DARK_GRAY_HOVER_COLOR;
	static final Color ORANGE = ColorScheme.BRAND_ORANGE;

	/** The plugin's orb colours as the sidebar icon draws them. */
	static final Color HP = new Color(0xE83434);
	static final Color PRAYER = new Color(0x2FC4F0);
	static final Color RUN = new Color(0xF2C230);
	static final Color SPEC = new Color(0xA070F0);
	static final Color MAP = new Color(0xC8BFA8);

	private PanelStyle()
	{
	}

	static Font small()
	{
		return FontManager.getRunescapeSmallFont();
	}

	static Font bold()
	{
		return FontManager.getRunescapeBoldFont();
	}

	static JLabel label(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(small());
		l.setForeground(LABEL);
		return l;
	}

	static JLabel hint(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(small());
		l.setForeground(HINT);
		return l;
	}

	/** An orange section title, with an optional grey hint on the right. */
	static JPanel section(String title, String rightHint)
	{
		JPanel p = new JPanel(new java.awt.BorderLayout());
		p.setOpaque(false);
		p.setBorder(new EmptyBorder(8, 0, 2, 0));
		JLabel t = new JLabel(title);
		t.setFont(bold());
		t.setForeground(ORANGE);
		p.add(t, java.awt.BorderLayout.WEST);
		if (rightHint != null)
		{
			p.add(hint(rightHint), java.awt.BorderLayout.EAST);
		}
		return p;
	}

	/** A small grey sub-heading with a rule, for groups inside an orb card ("Timers", "Warnings"). */
	static JPanel subheading(String title)
	{
		JPanel p = new JPanel(new java.awt.BorderLayout(6, 0));
		p.setOpaque(false);
		p.setBorder(new EmptyBorder(6, 0, 1, 0));
		p.add(hint(title), java.awt.BorderLayout.WEST);
		JPanel rule = new JPanel()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				g.setColor(ColorScheme.MEDIUM_GRAY_COLOR);
				int y = getHeight() / 2;
				g.drawLine(0, y, getWidth(), y);
			}
		};
		rule.setOpaque(false);
		p.add(rule, java.awt.BorderLayout.CENTER);
		return p;
	}

	/** Dot shapes on the Show chips: never colour alone. */
	enum Dot
	{
		FILLED, HOLLOW, STRUCK
	}

	/**
	 * A flat toggle painted by hand so it looks the same under every look and feel: tiles (icon over text) and
	 * segments / chips (text, optional dot). Selected = lighter fill, white text, orange frame (tiles) or orange
	 * underline (segments).
	 */
	static final class Toggle extends JToggleButton
	{
		private final boolean tile;
		private Color dot;
		private Dot dotShape = Dot.FILLED;

		Toggle(String text, Icon icon, boolean tile)
		{
			super(text, icon);
			this.tile = tile;
			setFont(small());
			setFocusPainted(false);
			setContentAreaFilled(false);
			setBorderPainted(false);
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder());
			setPreferredSize(new Dimension(10, tile ? 46 : 24));
		}

		void dot(Color c)
		{
			dot = c;
		}

		void dotShape(Dot shape)
		{
			if (shape != dotShape)
			{
				dotShape = shape;
				repaint();
			}
		}

		Dot dotShape()
		{
			return dotShape;
		}

		@Override
		protected void paintComponent(Graphics g0)
		{
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			boolean on = isSelected();
			boolean hover = getModel().isRollover() && isEnabled();
			g.setColor(on || hover ? TILE_ON : TILE);
			g.fillRect(0, 0, getWidth(), getHeight());
			if (on)
			{
				g.setColor(ORANGE);
				if (tile)
				{
					g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
				}
				else
				{
					g.fillRect(0, getHeight() - 2, getWidth(), 2);
				}
			}
			Color text = !isEnabled() ? DISABLED : on ? Color.WHITE : LABEL;
			g.setFont(getFont());
			FontMetrics fm = g.getFontMetrics();
			String s = getText() == null ? "" : getText();
			int tw = fm.stringWidth(s);
			Icon icon = getIcon();
			if (tile && icon != null)
			{
				int iy = 5;
				icon.paintIcon(this, g, (getWidth() - icon.getIconWidth()) / 2, iy);
				g.setColor(text);
				g.drawString(s, (getWidth() - tw) / 2, getHeight() - 6);
			}
			else
			{
				int dotW = dot != null ? 10 : 0;
				int iconW = icon != null ? icon.getIconWidth() + (s.isEmpty() ? 0 : 4) : 0;
				int x = (getWidth() - tw - dotW - iconW) / 2;
				int cy = getHeight() / 2;
				if (dot != null)
				{
					paintDot(g, x + 3, cy, 6, !isEnabled() ? DISABLED : dot);
					x += dotW;
				}
				if (icon != null)
				{
					icon.paintIcon(this, g, x, cy - icon.getIconHeight() / 2);
					x += iconW;
				}
				g.setColor(text);
				g.drawString(s, x, cy + fm.getAscent() / 2 - 1);
			}
			g.dispose();
		}

		private void paintDot(Graphics2D g, int x, int cy, int d, Color c)
		{
			Ellipse2D e = new Ellipse2D.Double(x - d / 2.0 + 1, cy - d / 2.0, d, d);
			g.setColor(c);
			switch (dotShape)
			{
				case FILLED:
					g.fill(e);
					break;
				case HOLLOW:
					g.setStroke(new BasicStroke(1.2f));
					g.draw(e);
					break;
				default:
					g.setStroke(new BasicStroke(1.2f));
					g.draw(e);
					g.drawLine(x - d / 2, cy + d / 2, x + d / 2 + 2, cy - d / 2);
					break;
			}
		}
	}

	/** A small painted picture: the look tiles and arrangement toggles. */
	abstract static class Picture implements Icon
	{
		private final int w;
		private final int h;

		Picture(int w, int h)
		{
			this.w = w;
			this.h = h;
		}

		@Override
		public int getIconWidth()
		{
			return w;
		}

		@Override
		public int getIconHeight()
		{
			return h;
		}

		@Override
		public void paintIcon(Component c, Graphics g0, int x, int y)
		{
			Graphics2D g = (Graphics2D) g0.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.translate(x, y);
			paint(g, c.isEnabled());
			g.dispose();
		}

		abstract void paint(Graphics2D g, boolean enabled);
	}

	/** Look tile pictures, 22 px: a hitpoints orb drawn the way each look draws it. */
	static Icon lookPicture(com.superorbs.model.OrbLook look)
	{
		return new Picture(22, 22)
		{
			@Override
			void paint(Graphics2D g, boolean enabled)
			{
				Color red = enabled ? HP : DISABLED;
				Color dark = new Color(0x111111);
				switch (look)
				{
					case RINGS:
						g.setColor(dark);
						g.fillOval(2, 2, 18, 18);
						g.setColor(red);
						g.setStroke(new BasicStroke(3f));
						g.draw(new Arc2D.Double(3.5, 3.5, 15, 15, 90, -280, Arc2D.OPEN));
						break;
					case CLASSIC:
						g.setColor(new Color(0x3A2E20));
						g.fillOval(1, 1, 20, 20);
						g.setColor(new Color(0x5A0000));
						g.fillOval(4, 4, 14, 14);
						g.setColor(red);
						g.fill(new Arc2D.Double(4, 4, 14, 14, 200, 140, Arc2D.CHORD));
						break;
					case SQUARE:
						g.setColor(dark);
						g.fillRect(2, 2, 18, 18);
						g.setColor(red);
						g.setStroke(new BasicStroke(3f));
						g.drawRect(3, 3, 16, 16);
						break;
					case ROUNDED_SQUARE:
						g.setColor(dark);
						g.fill(new RoundRectangle2D.Double(2, 2, 18, 18, 8, 8));
						g.setColor(red);
						g.setStroke(new BasicStroke(3f));
						g.draw(new RoundRectangle2D.Double(3.5, 3.5, 15, 15, 7, 7));
						break;
					default:
						g.setColor(dark);
						g.fillRect(4, 1, 5, 20);
						g.fillRect(11, 1, 5, 20);
						g.setColor(red);
						g.fillRect(4, 7, 5, 14);
						g.setColor(enabled ? PRAYER : DISABLED);
						g.fillRect(11, 11, 5, 10);
						g.setColor(enabled ? RUN : DISABLED);
						g.fillRect(4, 1, 12, 3);
						break;
				}
			}
		};
	}

	/** Arrangement toggles: four dots as a row, column, 2x2 grid or arc. */
	static Icon arrangementPicture(com.superorbs.layout.Arrangement a)
	{
		return new Picture(22, 14)
		{
			@Override
			void paint(Graphics2D g, boolean enabled)
			{
				g.setColor(enabled ? Color.WHITE : DISABLED);
				int[][] dots;
				switch (a)
				{
					case COLUMN:
						dots = new int[][]{{9, 0}, {9, 4}, {9, 8}, {9, 12}};
						break;
					case GRID_2X2:
						dots = new int[][]{{6, 3}, {12, 3}, {6, 9}, {12, 9}};
						break;
					case ARC:
						dots = new int[][]{{2, 2}, {7, 6}, {12, 9}, {18, 11}};
						break;
					default:
						dots = new int[][]{{1, 6}, {7, 6}, {13, 6}, {19, 6}};
						break;
				}
				for (int[] d : dots)
				{
					g.fillRect(d[0], d[1], 3, 3);
				}
			}
		};
	}
}
