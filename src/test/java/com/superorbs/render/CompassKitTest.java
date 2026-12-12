package com.superorbs.render;

import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

import org.junit.Test;

/** Fable review O7: the compass face's fonts, strokes and needle are built once per face size, not per repaint. */
public class CompassKitTest
{
	@Test
	public void aFaceSizeKeepsItsKit()
	{
		Object kit = OrbPainter.compassKit(1.0, 50);
		assertSame("a repaint at the same size reuses the kit", kit, OrbPainter.compassKit(1.0, 50));
		assertNotSame("another face size gets its own kit", kit, OrbPainter.compassKit(1.0, 64));
		assertSame("and the first size is still kept", kit, OrbPainter.compassKit(1.0, 50));
	}
}
