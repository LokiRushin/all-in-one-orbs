package com.superorbs.render;

import com.superorbs.GameToScreen;
import net.runelite.api.HitsplatID;
import net.runelite.api.Prayer;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import com.superorbs.model.Orb;
import com.superorbs.model.Palette;
import com.superorbs.render.OrbState.Breathing;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import javax.imageio.ImageIO;

/** Renders the look-v2 orbs to a PNG (headless): 1x, 2x nearest as seen in a Stretched client, and a 6x zoom. */
public final class ContactSheet
{
	private static final Color BG = new Color(0x3B372F);
	private static final int CELL = 40;

	private static final class Cell
	{
		final String label;
		final BufferedImage img;

		Cell(String label, BufferedImage img)
		{
			this.label = label;
			this.img = img;
		}
	}

	private static Cell cell(String label, Orb o, double scale, com.superorbs.Preset p, java.util.function.Consumer<GameToScreen> run,
		Object... cfg)
	{
		Object[] kv = java.util.Arrays.copyOf(cfg, cfg.length + 2);
		kv[cfg.length] = "scalePercent";
		kv[cfg.length + 1] = (int) Math.round(scale * 100);
		GameToScreen g = new GameToScreen(com.superorbs.data.Cfg.preset(p, kv));
		g.checkR1 = false;
		run.accept(g);
		GameToScreen.Frame f = g.frames.get(g.frames.size() - 1);
		BufferedImage img = f.drawn(o) ? f.orbImage(o, 6) : new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
		g.shutDown();
		return new Cell(label, img);
	}

	private static Cell cell(String label, Orb o, java.util.function.Consumer<GameToScreen> run, Object... cfg)
	{
		return cell(label, o, 1.0, com.superorbs.Preset.MINIMAL, run, cfg);
	}

	static List<Cell> cells()
	{
		com.superorbs.Preset pvm = com.superorbs.Preset.PVM;
		com.superorbs.Preset all = com.superorbs.Preset.EVERYTHING;
		int dagger = net.runelite.api.gameval.ItemID.DRAGON_DAGGER;
		List<Cell> c = new ArrayList<>();
		c.add(cell("HP 99 full ring", Orb.HP, g -> g.hp(99, 99).frame()));
		c.add(cell("HP 60 regen 50%", Orb.HP, g -> g.hp(60, 99).at(100_000).tick().ticks(50)));
		c.add(cell("HP 15 flash normal", Orb.HP, g -> { g.hp(15, 99).at(100_000).frame(); g.after(200).frame(); }));
		c.add(cell("HP 0", Orb.HP, g -> g.hp(0, 99).frame()));
		c.add(cell("prayer 40 on, draining", Orb.PRAYER, g -> g.prayer(41, 99).pray(Prayer.PIETY).at(100_000).tick().ticks(3).prayer(40, 99).ticks(5)));
		c.add(cell("prayer 40 off", Orb.PRAYER, g -> g.prayer(40, 99).frame()));
		c.add(cell("run 100", Orb.RUN, g -> g.energy(10000, true).frame()));
		c.add(cell("run 55 on", Orb.RUN, g -> g.energy(5500, true).frame()));
		c.add(cell("run 55 walking", Orb.RUN, g -> g.energy(5500, false).frame()));
		c.add(cell("stamina 80", Orb.RUN, g -> g.energy(8000, true).varbit(VarbitID.STAMINA_ACTIVE, 1).varbit(VarbitID.STAMINA_DURATION, 20).at(100_000).tick().ticks(3)));
		c.add(cell("spec 50", Orb.SPEC, g -> g.wear(dagger, -1).spec(50).at(100_000).tick().ticks(15)));
		c.add(cell("spec 100", Orb.SPEC, g -> g.wear(dagger, -1).spec(100).frame()));
		c.add(cell("HP poisoned + hit line", Orb.HP, g -> g.hp(69, 99).varp(VarPlayerID.POISON, 6).at(100_000).tick().hitsplat(HitsplatID.POISON).ticks(12)));
		c.add(cell("HP overheal 115", Orb.HP, g -> g.hp(115, 99).frame()));
		c.add(cell("prayer flick line", Orb.PRAYER, g -> g.prayer(69, 99).pray(Prayer.PIETY).at(100_000).tick().after(300).frame()));
		c.add(cell("flick dot (pvm)", Orb.PRAYER, 1.0, pvm, g -> g.prayer(69, 99).pray(Prayer.PIETY).at(100_000).tick().after(50).frame()));
		c.add(cell("spec armed", Orb.SPEC, g -> g.wear(dagger, -1).spec(100).varp(VarPlayerID.SA_ATTACK, 1).frame()));
		c.add(cell("soul stacks 3", Orb.SPEC, g -> g.wear(net.runelite.api.gameval.ItemID.SOULREAPER, -1).varp(VarPlayerID.SOULREAPER_STACKS, 3).frame()));
		c.add(cell("rondache 14", Orb.SPEC, g -> g.wear(net.runelite.api.gameval.ItemID.ABYSSAL_WHIP, net.runelite.api.gameval.ItemID.RONDACHE).varbit(VarbitID.RONDACHE_CHARGES, 14).frame()));
		c.add(cell("level colours 69", Orb.PRAYER, 1.0, all, g -> g.prayer(69, 99).frame()));
		c.add(cell("scale 0.6", Orb.HP, 0.6, com.superorbs.Preset.MINIMAL, g -> g.hp(60, 99).frame()));
		c.add(cell("scale 1.5", Orb.HP, 1.5, com.superorbs.Preset.MINIMAL, g -> g.hp(60, 99).frame()));
		c.add(cell("scale 2.0", Orb.HP, 2.0, com.superorbs.Preset.MINIMAL, g -> g.hp(60, 99).frame()));
		c.add(cell("HP 15 flash bright", Orb.HP, g -> g.hp(15, 99).at(100_000).frame()));
		c.add(cell("run 10 flash red", Orb.RUN, g -> g.energy(1000, true).at(100_000).frame()));
		c.add(cell("prayer 5 flash bright", Orb.PRAYER, g -> g.prayer(5, 99).at(100_000).frame()));
		c.add(cell("spec 50, cost mark", Orb.SPEC, 1.0, pvm, g -> g.wear(dagger, -1).spec(50).frame()));
		c.add(cell("HP 15 pulse rim on", Orb.HP, g -> g.hp(15, 99).frame(), "lowHpRim", true));
		c.add(cell("no special (dimmed)", Orb.SPEC, g -> g.wear(net.runelite.api.gameval.ItemID.ABYSSAL_WHIP, -1).spec(60).frame()));
		c.add(cell("prayer time + points (150%)", Orb.PRAYER, 1.5, all, g -> g.prayer(44, 99).pray(Prayer.PIETY).at(100_000).tick().ticks(3).prayer(43, 99).ticks(3)));
		return c;
	}

	private static BufferedImage up(BufferedImage s, int k)
	{
		BufferedImage o = new BufferedImage(s.getWidth() * k, s.getHeight() * k, BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < o.getHeight(); y++)
		{
			for (int x = 0; x < o.getWidth(); x++)
			{
				o.setRGB(x, y, s.getRGB(x / k, y / k));
			}
		}
		return o;
	}

	public static void main(String[] args) throws Exception
	{
		List<Cell> cells = cells();
		int perRow = 12;
		int rows = (cells.size() + perRow - 1) / perRow;
		int cell = 64;
		BufferedImage px = new BufferedImage(perRow * cell, rows * cell, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = px.createGraphics();
		g.setColor(BG);
		g.fillRect(0, 0, px.getWidth(), px.getHeight());
		for (int i = 0; i < cells.size(); i++)
		{
			Cell ce = cells.get(i);
			g.drawImage(ce.img, (i % perRow) * cell + (cell - ce.img.getWidth()) / 2, (i / perRow) * cell + (cell - ce.img.getHeight()) / 2, null);
		}
		g.dispose();
		BufferedImage x2 = up(px, 2);
		// 6x zoom of the first six orbs
		int zoomN = 6;
		BufferedImage zoomSrc = px.getSubimage(0, 0, zoomN * cell, cell);
		BufferedImage z6 = up(zoomSrc, 4);

		int W = Math.max(x2.getWidth(), z6.getWidth()) + 40;
		int H = 30 + px.getHeight() + 40 + x2.getHeight() + 40 + z6.getHeight() + 30 + 20 * ((cells.size() + 5) / 6);
		BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
		Graphics2D o = out.createGraphics();
		o.setColor(new Color(0x23211D));
		o.fillRect(0, 0, W, H);
		o.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		o.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
		o.setColor(Color.WHITE);
		int y = 20;
		o.drawString("1x pixels", 20, y);
		o.drawImage(px, 20, y + 6, null);
		y += px.getHeight() + 40;
		o.drawString("the same pixels as seen in a Stretched Mode client (2x, nearest)", 20, y);
		o.drawImage(x2, 20, y + 6, null);
		y += x2.getHeight() + 40;
		o.drawString("zoom 4x of the first six orbs (same 1x pixels)", 20, y);
		o.drawImage(z6, 20, y + 6, null);
		y += z6.getHeight() + 30;
		o.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
		StringBuilder line = new StringBuilder();
		for (int i = 0; i < cells.size(); i++)
		{
			line.append(i + 1).append(" ").append(cells.get(i).label).append("   ");
			if (i % 6 == 5 || i == cells.size() - 1)
			{
				o.drawString(line.toString(), 20, y);
				y += 20;
				line.setLength(0);
			}
		}
		o.dispose();
		File f = new File(args[0]);
		f.getParentFile().mkdirs();
		ImageIO.write(out, "png", f);
		System.out.println("wrote " + f);
	}
}
