package com.superorbs.panel;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import javax.swing.JPanel;
import javax.swing.Scrollable;

/** A column: every visible child full width at its preferred height, top to bottom. Tracks a scroll pane's width. */
class StackPanel extends JPanel implements Scrollable
{
	StackPanel(int gap)
	{
		setOpaque(false);
		setLayout(new LayoutManager()
		{
			@Override
			public void addLayoutComponent(String name, Component comp)
			{
			}

			@Override
			public void removeLayoutComponent(Component comp)
			{
			}

			@Override
			public Dimension preferredLayoutSize(Container parent)
			{
				Insets in = parent.getInsets();
				int w = 0;
				int h = 0;
				boolean first = true;
				for (Component c : parent.getComponents())
				{
					if (!c.isVisible())
					{
						continue;
					}
					Dimension d = c.getPreferredSize();
					w = Math.max(w, d.width);
					h += d.height + (first ? 0 : gap);
					first = false;
				}
				return new Dimension(w + in.left + in.right, h + in.top + in.bottom);
			}

			@Override
			public Dimension minimumLayoutSize(Container parent)
			{
				return preferredLayoutSize(parent);
			}

			@Override
			public void layoutContainer(Container parent)
			{
				Insets in = parent.getInsets();
				int width = parent.getWidth() - in.left - in.right;
				int y = in.top;
				for (Component c : parent.getComponents())
				{
					if (!c.isVisible())
					{
						continue;
					}
					int h = c.getPreferredSize().height;
					c.setBounds(in.left, y, width, h);
					y += h + gap;
				}
			}
		});
	}

	@Override
	public Dimension getPreferredScrollableViewportSize()
	{
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction)
	{
		return 16;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction)
	{
		return Math.max(16, visibleRect.height - 16);
	}

	@Override
	public boolean getScrollableTracksViewportWidth()
	{
		return true;
	}

	@Override
	public boolean getScrollableTracksViewportHeight()
	{
		return false;
	}
}
