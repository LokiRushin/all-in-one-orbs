package com.superorbs.render;

import static org.junit.Assert.assertSame;

import java.awt.image.BufferedImage;
import org.junit.Test;

/** Fable review O5: two orbs of different sizes no longer reallocate the shared scratch image on every repaint. */
public class ScratchPerSizeTest
{
	@Test
	public void eachSizeKeepsItsOwnScratchImage()
	{
		BufferedImage small = OrbPainter.scratch(40);
		BufferedImage big = OrbPainter.scratch(60);
		assertSame("the small orb's image survives a big orb's repaint", small, OrbPainter.scratch(40));
		assertSame(big, OrbPainter.scratch(60));
	}
}
