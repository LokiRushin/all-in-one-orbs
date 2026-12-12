package com.superorbs;

import com.superorbs.data.StateBuilder;
import com.superorbs.data.Vitals;
import com.superorbs.model.Orb;
import com.superorbs.prayer.FlickClock;
import com.superorbs.render.OrbPainter;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.OptionalInt;
import javax.imageio.ImageIO;
import net.runelite.api.gameval.ItemID;

/** Headless reconstruction of the screenshot at 100% orb size. */
public final class OwnerShot2Preview
{
	private static final int HP_X = 32;
	private static final int PRAYER_X = 84;
	private static final int CY = 29;

	private OwnerShot2Preview()
	{
	}

	/** Run with either build on the classpath: output file, then optional "native-overlays". */
	public static void main(String[] args) throws Exception
	{
		Vitals vitals = Vitals.builder().loggedIn(true).hp(99, 99).prayer(11, 99).run(100, true)
			.spec(100, false).weaponKnown(true).weapon(ItemID.ABYSSAL_WHIP, false, OptionalInt.empty()).build();
		FlickClock clock = new FlickClock();
		clock.onTick(1_000);
		StateBuilder states = new StateBuilder(OwnerShot2Test.settings(), () -> vitals, clock);
		BufferedImage image = new BufferedImage(220, 56, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		try
		{
			g.setColor(new Color(0x7B6D44));
			g.fillRect(0, 0, image.getWidth(), image.getHeight());
			for (Orb orb : Orb.STATUS_ORBS)
			{
				int x = HP_X + 52 * orb.ordinal();
				OrbPainter.paint(g, states.state(orb, 1_510).orElseThrow(), x, CY, 1.0, 1_510, false,
					OrbPainter.ANYWHERE);
			}
			if (args.length == 2 && args[1].equals("native-overlays"))
			{
				paintNativeOverlays(g);
			}
		}
		finally
		{
			g.dispose();
		}
		ImageIO.write(image, "png", Path.of(args[0]).toFile());
	}

	/** Representative positions from the native-widget formulas after the buttons have been centred. */
	private static void paintNativeOverlays(Graphics2D g)
	{
		int prayerBoxX = PRAYER_X - 28;
		double phase = 0.85 * Math.PI;
		int swipeX = PRAYER_X - 16 + 24 + (int) (-Math.cos(phase) * 13) + 13;
		int swipeHeight = (int) (Math.sin(phase) * 26);
		g.setColor(Color.CYAN);
		g.fillRect(swipeX, CY - 1 - swipeHeight / 2, 1, swipeHeight);

		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
		g.setColor(new Color(0xAFAFAF));
		g.draw(new Arc2D.Double(prayerBoxX + 27, CY - 14, 26, 26, 90, -360, Arc2D.OPEN));

		int liteBarX = HP_X - 27;
		int liteBarY = CY + 13;
		g.setColor(new Color(0x171717));
		g.fillRect(liteBarX - 1, liteBarY - 1, 36, 6);
		g.setColor(new Color(0x505050));
		g.fillRect(liteBarX, liteBarY, 34, 4);
		g.setColor(Color.RED);
		g.fillRect(liteBarX, liteBarY, 12, 4);
	}
}
