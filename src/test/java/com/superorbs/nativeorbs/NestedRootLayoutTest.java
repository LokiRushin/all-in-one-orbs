package com.superorbs.nativeorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.model.Orb;
import com.superorbs.render.OrbShape;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID.Orbs;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.game.SpriteManager;
import org.junit.Before;
import org.junit.Test;

/**
 * The world map button with the game's real boxes (sizes, modes and parents read from the running game, Resizable Modern).
 * An interface's root has no parent of its own in the client: laid out alone it takes the CANVAS as its parent, not the
 * box it is shown in. Handing it back like that left it canvas-sized and threw every right-aligned child off the screen.
 */
public class NestedRootLayoutTest
{
	private static final int W = 955;
	private static final int H = 504;

	private final Map<Integer, Box> boxes = new LinkedHashMap<>();
	private final Client client = mock(Client.class);
	private WidgetBoundsExpander expander;
	private MapOrbWidgets map;
	private Box globe;
	private Box art;
	private Box root;

	@Before
	public void game()
	{
		when(client.getCanvasWidth()).thenReturn(W);
		when(client.getCanvasHeight()).thenReturn(H);
		when(client.isResized()).thenReturn(true);
		when(client.getWidget(anyInt())).thenAnswer(i -> {
			Box b = boxes.get(i.<Integer>getArgument(0));
			return b == null ? null : b.w;
		});
		Box top = new Box(null, 164 << 16 | 66, 0, 0, 0, 0, 0, 0, 1, 1);
		Box map0 = new Box(top, 164 << 16 | 92, 0, 0, 211, 207, 2, 0, 0, 0);
		Box container = new Box(map0, 164 << 16 | 33, 0, 10, 207, 197, 0, 0, 0, 0);
		root = new Box(container, Orbs.UNIVERSE, 0, 0, 0, 0, 0, 0, 1, 1);
		globe = new Box(root, Orbs.ORB_WORLDMAP, 0, 115, 30, 30, 2, 0, 0, 0);
		new Box(root, Orbs.WIKI, 1, 0, 40, 34, 2, 2, 0, 0);
		new Box(globe, Orbs.WORLDMAP_BACKING, 0, 0, 30, 30, 1, 1, 0, 0);
		art = new Box(globe, Orbs.WORLDMAP, 0, 0, 22, 22, 1, 1, 0, 0);
		new Box(globe, Orbs.WORLDMAP_TOOLTIP, 0, 0, 22, 22, 1, 1, 0, 0);
		art.actions = new String[] {"Floating World Map"};
		expander = new WidgetBoundsExpander(client);
		map = new MapOrbWidgets(client, expander, mock(SpriteManager.class));
	}

	@Test
	public void theStandInMatchesTheGame()
	{
		assertEquals(new Rectangle(744, 10, 207, 197), root.bounds());
		assertEquals(new Rectangle(921, 125, 30, 30), globe.bounds());
		assertEquals(new Rectangle(925, 129, 22, 22), art.bounds());
		assertEquals(new Rectangle(910, 173, 40, 34), boxes.get(Orbs.WIKI).bounds());
	}

	@Test
	public void globeSitsOnItsSpotWithItsOwnSize()
	{
		map.readHomes();
		Rectangle disc = new Rectangle(860, 171, 32, 32);
		assertTrue("the world map button must reach its place in the row", map.place(Orb.WORLD_MAP, disc, OrbShape.CIRCLE));
		assertEquals(new Rectangle(861, 172, 30, 30), globe.bounds());
		assertEquals(new Rectangle(865, 176, 22, 22), art.bounds());
	}

	@Test
	public void handingBackLeavesEveryGameBoxWhereItWas()
	{
		Map<Integer, Rectangle> before = all();
		for (int pass = 0; pass < 3; pass++)
		{
			map.readHomes();
			map.place(Orb.WORLD_MAP, new Rectangle(860, 171, 32, 32), OrbShape.CIRCLE);
			map.restore();
			expander.restore();
			assertEquals("pass " + pass, before, all());
		}
		// the game's own next layout pass of the root's box still finds the root's own rules
		assertEquals(1, root.widthMode);
		assertEquals(0, root.originalWidth);
		assertEquals(1, root.heightMode);
		assertEquals(0, root.originalHeight);
	}

	private Map<Integer, Rectangle> all()
	{
		Map<Integer, Rectangle> out = new LinkedHashMap<>();
		boxes.forEach((id, b) -> out.put(id, b.bounds()));
		return out;
	}

	/** One game box with the client's layout rules: position modes 0 start, 1 centre, 2 end; size modes 0 fixed, 1 minus. */
	private final class Box
	{
		final Widget w = mock(Widget.class);
		final Box parent;
		final int id;
		final List<Box> kids = new ArrayList<>();
		final int originalX, originalY, xMode, yMode;
		int originalWidth, originalHeight, widthMode, heightMode;
		int x, y, width, height, forcedX = -1, forcedY = -1;
		boolean noClickThrough;
		String[] actions;

		Box(Box parent, int id, int ox, int oy, int ow, int oh, int xMode, int yMode, int widthMode, int heightMode)
		{
			this.parent = parent;
			this.id = id;
			originalX = ox;
			originalY = oy;
			originalWidth = ow;
			originalHeight = oh;
			this.xMode = xMode;
			this.yMode = yMode;
			this.widthMode = widthMode;
			this.heightMode = heightMode;
			boxes.put(id, this);
			if (parent != null)
				parent.kids.add(this);
			layout(parent == null ? W : parent.width, parent == null ? H : parent.height);
			when(w.getId()).thenReturn(id);
			when(w.getType()).thenReturn(WidgetType.LAYER);
			when(w.getParent()).thenAnswer(i -> parent == null ? null : parent.w);
			when(w.getParentId()).thenAnswer(i -> parent == null ? -1 : parent.id);
			when(w.getRelativeX()).thenAnswer(i -> x);
			when(w.getRelativeY()).thenAnswer(i -> y);
			when(w.getWidth()).thenAnswer(i -> width);
			when(w.getHeight()).thenAnswer(i -> height);
			when(w.getOriginalWidth()).thenAnswer(i -> originalWidth);
			when(w.getOriginalHeight()).thenAnswer(i -> originalHeight);
			when(w.getWidthMode()).thenAnswer(i -> this.widthMode);
			when(w.getHeightMode()).thenAnswer(i -> this.heightMode);
			when(w.getNoClickThrough()).thenAnswer(i -> noClickThrough);
			when(w.getActions()).thenAnswer(i -> actions);
			when(w.getStaticChildren()).thenAnswer(i -> kids(false));
			when(w.getNestedChildren()).thenAnswer(i -> kids(true));
			doAnswer(i -> { originalWidth = i.getArgument(0); return w; }).when(w).setOriginalWidth(anyInt());
			doAnswer(i -> { originalHeight = i.getArgument(0); return w; }).when(w).setOriginalHeight(anyInt());
			doAnswer(i -> { this.widthMode = i.getArgument(0); return w; }).when(w).setWidthMode(anyInt());
			doAnswer(i -> { this.heightMode = i.getArgument(0); return w; }).when(w).setHeightMode(anyInt());
			doAnswer(i -> { noClickThrough = i.getArgument(0); return null; }).when(w).setNoClickThrough(anyBoolean());
			doAnswer(i -> {
				forcedX = i.getArgument(0);
				forcedY = i.getArgument(1);
				return w;
			}).when(w).setForcedPosition(anyInt(), anyInt());
			// revalidate() lays out this one box; an interface root has no parent there, so it gets the canvas
			doAnswer(i -> {
				layout(nested() ? W : parent.width, nested() ? H : parent.height);
				return null;
			}).when(w).revalidate();
		}

		private boolean nested()
		{
			return parent == null || parent.id >>> 16 != id >>> 16;
		}

		private Widget[] kids(boolean nested)
		{
			return kids.stream().filter(k -> k.nested() == nested).map(k -> k.w).toArray(Widget[]::new);
		}

		private void layout(int pw, int ph)
		{
			width = widthMode == 1 ? pw - originalWidth : originalWidth;
			height = heightMode == 1 ? ph - originalHeight : originalHeight;
			x = xMode == 0 ? originalX : xMode == 1 ? (pw - width) / 2 + originalX : pw - width - originalX;
			y = yMode == 0 ? originalY : yMode == 1 ? (ph - height) / 2 + originalY : ph - height - originalY;
			if (forcedX != -1 || forcedY != -1)
			{
				x = forcedX;
				y = forcedY;
			}
		}

		Rectangle bounds()
		{
			int cx = 0;
			int cy = 0;
			for (Box b = this; b != null; b = b.parent)
			{
				cx += b.x;
				cy += b.y;
			}
			return new Rectangle(cx, cy, width, height);
		}
	}
}
