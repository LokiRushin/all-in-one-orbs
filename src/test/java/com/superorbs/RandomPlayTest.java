package com.superorbs;

import static org.junit.Assert.*;

import com.superorbs.model.Orb;
import com.superorbs.nativeorbs.LiveWidget;
import com.superorbs.overlay.OrbBounds;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;
import net.runelite.api.GameState;
import net.runelite.api.gameval.InterfaceID.*;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Test;

/** Random player actions over the realistic widgets; after each one every orb is drawn and clickable, or the game's own. */
public class RandomPlayTest extends LiveGame
{
	private static final int[] BUTTON = {Orbs.HEALTHBUTTON, Orbs.PRAYERBUTTON, Orbs.RUNBUTTON, Orbs.SPECBUTTON};
	private static final String[] TICKS = {"groupOrbs", "hideMinimap", "hideWorldMap", "orbEnabled_HP", "orbEnabled_PRAYER", "orbEnabled_RUN", "orbEnabled_SPEC", "orbEnabled_COMPASS"};
	private static final String[] CHOICES = "look RINGS,look BARS,barDirection_HP LYING,barDirection_RUN STANDING,look CLASSIC,look SQUARE,arrangement ROW,arrangement COLUMN,arrangement ARC,scalePercent 70,scalePercent 130,gap 0,gap 20,hideWhenIdle FULL,hideWhenIdle OUT_OF_COMBAT".split(",");
	private LiveWidget bank;
	private boolean groupByHand;
	private String played = "";

	@Override
	void widgets()
	{
		super.widgets();
		add(Orbs.XP_DROPS, universe, "", 0, 7, 26, 26).actions = new String[] {"Hide"};
		bank = new LiveWidget(() -> new Dimension(cw, ch), add(ToplevelPreEoc.MAINMODAL, container.parent, "", 120, 70, 512, 334), "m", 0, 0, 0, 0);
		bank.hidden = true;
		container.parent.gameLayout();
	}

	private boolean ticked(String key) { return Boolean.parseBoolean(store.getOrDefault("superorbs." + key, "" + !key.startsWith("hide"))); }
	private Map<Orb, Rectangle> faces() throws Exception { return (Map<Orb, Rectangle>) field("appliedRings"); }

	private void act(String step) throws Exception
	{
		var s = step.split(" ");
		var to = s.length == 3 && s[1].matches("\\d+") ? new Point(Integer.parseInt(s[1]) % (cw - 152), Integer.parseInt(s[2]) % (ch - 152)) : new Point();
		switch (s[0])
		{
		case "window": cw = Integer.parseInt(s[1]); ch = Integer.parseInt(s[2]); gameLayout(); break;
		case "tick": put("superorbs", s[1], "" + !ticked(s[1])); break;
		case "plugin": if (on) { on = false; p.shutDown(); } else startUp(); break;
		case "hop": state(GameState.HOPPING); widgets(); state(GameState.LOADING); state(GameState.LOGGED_IN); gameLayout(); break;
		case "bank": bank.hidden = !bank.hidden; if (on && bank.hidden) closeAnInterface(); break;
		case "map": if (on && !mask.w.isHidden()) dragMinimapTo(to.x, to.y); break;
		case "drag": case "reset":
			if (!on || faces().isEmpty()) break;
			if (ticked("groupOrbs")) // RuneLite's own drag of the group's box, or its reset
			{
				groupByHand = s[0].equals("drag");
				group().setPreferredLocation(groupByHand ? to : null);
				p.overlayManager.saveOverlay(group());
				break;
			}
			var face = new ArrayList<>(faces().values()).get((to.x + to.y) % faces().size());
			altMouse(new Point((int) face.getCenterX(), (int) face.getCenterY()), to, s[0].equals("drag") ? 1 : 3);
			break;
		case "script": gameLayout(); break;
		default: put("superorbs", s[0], s[1]);
		}
	}

	private String shape()
	{
		return byId.values().stream().map(l -> l.w + " " + l.bounds() + l.hidden + l.w.getOpacity() + l.w.getNoClickThrough()).sorted().collect(Collectors.joining("\n"));
	}

	/** The first broken rule, or null. */
	private String broken() throws Exception
	{
		if (Failsafe.recentWarnings().toString().contains("error") || managed.stream().map(Overlay::getName).distinct().count() != managed.size())
			return "errors " + Failsafe.recentWarnings() + " or an overlay twice " + managed;
		if (!on)
		{
			var game = new RandomPlayTest();
			game.widgets(cw, ch);
			return managed.size() == 1 && shape().equals(game.shape()) ? null : "left behind " + managed + shape() + "\nthe game has\n" + game.shape();
		}
		var faces = faces();
		var canvas = new Rectangle(cw, ch);
		for (Orb o : Orb.values())
		{
			var f = faces.get(o);
			if (f != null && (!canvas.contains(f) || managed.stream().noneMatch(v -> v instanceof OrbBounds && f.equals(((OrbBounds) v).lastBounds().get(o)))))
				return o + " off the canvas or not painted " + f;
			for (Orb n : faces.keySet())
				if (f != null && n != o && f.intersects(faces.get(n)) && (f.width != f.height || Math.hypot(faces.get(n).getCenterX() - f.getCenterX(), faces.get(n).getCenterY() - f.getCenterY()) < f.width - 1))
					return o + " on " + n + faces;
			if (o.isMapControl()) continue;
			var box = boxes.get(o).w;
			// nothing to tell, and under an open bank: neither ours nor the game's
			if (f == null && box.isHidden() && ((Set<?>) field("idle")).contains(o) && ((Set<?>) field("coveredNow")).contains(o)) continue;
			boolean mayBeAway = !ticked("orbEnabled_" + o) || !bank.hidden || groupByHand && ticked("groupOrbs");
			if (f != null ? box.getOpacity() != 255 || !byId.get(BUTTON[o.ordinal()]).bounds().contains(f.getCenterX(), f.getCenterY())
				: !mayBeAway || box.isHidden() || box.getOpacity() != 0 || !canvas.contains(box.getBounds()))
				return o + " missing, twice or not clickable " + faces + box.getBounds() + Failsafe.recentWarnings();
		}
		return null;
	}

	private static RandomPlayTest play(List<String> steps) throws Exception
	{
		var g = new RandomPlayTest();
		g.start();
		g.frames();
		for (String step : steps)
			g.then(step);
		return g;
	}

	private void then(String step) throws Exception
	{
		played += step + ", ";
		act(step);
		// a refused orb gets a second or two to come back
		for (int i = 0; i < 150 && (i < 6 || broken() != null); i++)
			frame();
		assertNull(played, broken());
	}

	@Test
	public void casesRandomPlayFound() throws Exception
	{
		// the row lay on the game's own compass: the run orb was refused in every frame
		play(List.of("tick orbEnabled_SPEC", "tick hideWorldMap", "tick orbEnabled_COMPASS", "tick hideXpOrb"));
		// switched to separate orbs under an open bank: they jumped to the game's places
		assertEquals(play(List.of("drag 300 340")).faces().toString(), play(List.of("drag 300 340", "bank", "tick groupOrbs", "bank")).faces().toString());
	}

	@Test
	public void randomPlay() throws Exception
	{
		var acts = "tick tick choose choose window plugin hop bank map drag drag reset script".split(" ");
		for (int seed = 0; seed < 12; seed++)
		{
			var r = new Random(seed);
			var steps = new ArrayList<String>();
			while (steps.size() < 25)
			{
				var a = acts[r.nextInt(acts.length)];
				steps.add(a.equals("tick") ? a + " " + TICKS[r.nextInt(TICKS.length)] : a.equals("choose") ? CHOICES[r.nextInt(CHOICES.length)] : a + " " + (765 + r.nextInt(1000)) + " " + (503 + r.nextInt(600)));
			}
			play(steps);
		}
	}
}
