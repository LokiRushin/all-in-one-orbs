package com.superorbs.nativeorbs;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.runelite.api.Client;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetSizeMode;
import org.junit.Test;
import org.mockito.InOrder;

public class WidgetBoundsExpanderTest
{
	@Test
	public void expanderRestoresEverything()
	{
		Client client = mock(Client.class);
		when(client.getCanvasWidth()).thenReturn(1000);
		when(client.getCanvasHeight()).thenReturn(800);
		Fake root = new Fake(null, 0, 0, 1000, 800);
		Fake outer = new Fake(root, 700, 10, 300, 300);
		Fake inner = new Fake(outer, 750, 20, 160, 160);
		Fake box = new Fake(inner, 760, 30, 57, 34);
		outer.children = new Widget[] {inner.w};
		inner.children = new Widget[] {box.w};
		outer.widthMode = WidgetSizeMode.MINUS;
		outer.noClickThrough = true;
		inner.noClickThrough = true;

		WidgetBoundsExpander e = new WidgetBoundsExpander(client);
		e.allowCanvasPosition(box.w);

		// real geometry: both ancestors now start 64 px above and left of the canvas and cover it (so a box whose
		// ring sits at the window edge never needs a negative position); every child kept its spot
		assertEquals(-64, outer.canvasX());
		assertEquals(-64, outer.canvasY());
		assertEquals(1128, outer.width);
		assertEquals(928, outer.height);
		assertEquals(-64, inner.canvasX());
		assertEquals(-64, inner.canvasY());
		assertEquals(760, box.canvasX());
		assertEquals(30, box.canvasY());
		assertEquals(false, outer.noClickThrough);
		verify(root.w, never()).setForcedPosition(anyInt(), anyInt());

		e.restore();
		assertEquals(700, outer.canvasX());
		assertEquals(300, outer.width);
		assertEquals(WidgetSizeMode.MINUS, outer.widthMode);
		assertEquals(true, outer.noClickThrough);
		assertEquals(750, inner.canvasX());
		assertEquals(160, inner.width);
		assertEquals(true, inner.noClickThrough);
		assertEquals(760, box.canvasX());
		assertEquals(57, box.width);
	}

	@Test
	public void i1RestoreParentsFirst()
	{
		Client client = mock(Client.class);
		when(client.getCanvasWidth()).thenReturn(1000);
		when(client.getCanvasHeight()).thenReturn(800);
		Fake root = new Fake(null, 0, 0, 1000, 800);
		Fake outer = new Fake(root, 700, 10, 300, 300);
		Fake inner = new Fake(outer, 750, 20, 160, 160);
		Fake box = new Fake(inner, 760, 30, 57, 34);
		outer.children = new Widget[] {inner.w};
		inner.children = new Widget[] {box.w};
		WidgetBoundsExpander e = new WidgetBoundsExpander(client);
		e.allowCanvasPosition(box.w);
		org.mockito.Mockito.clearInvocations(outer.w, inner.w, box.w);
		e.restore();
		InOrder order = inOrder(outer.w, inner.w, box.w);
		order.verify(outer.w).revalidate();
		order.verify(inner.w).revalidate();
		order.verify(box.w).revalidate();
	}

	@Test
	public void m2GrownBlockingParentHandsClickThroughBlockToLayerChildrenAndRestoreTakesItBack()
	{
		Client client = mock(Client.class);
		when(client.getCanvasWidth()).thenReturn(1000);
		when(client.getCanvasHeight()).thenReturn(800);
		Fake root = new Fake(null, 0, 0, 1000, 800);
		Fake outer = new Fake(root, 700, 10, 300, 300);
		Fake box = new Fake(outer, 760, 30, 57, 34);
		outer.children = new Widget[] {box.w};
		outer.noClickThrough = true;
		// type 0 is WidgetType.LAYER; the box does not block clicks by itself
		WidgetBoundsExpander e = new WidgetBoundsExpander(client);
		e.allowCanvasPosition(box.w);
		assertEquals(false, outer.noClickThrough);
		assertEquals(true, box.noClickThrough);
		e.restore();
		assertEquals(true, outer.noClickThrough);
		assertEquals(false, box.noClickThrough);
	}
}
