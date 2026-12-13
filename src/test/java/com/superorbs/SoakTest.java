package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.superorbs.GameToScreen.Frame;
import com.superorbs.data.Cfg;
import com.superorbs.model.Orb;
import com.superorbs.model.OrbLook;
import com.superorbs.model.RimStyle;
import com.superorbs.nativeorbs.Fake;
import com.superorbs.render.OrbState;
import com.superorbs.render.OrbShape;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Random;
import net.runelite.api.GameState;
import net.runelite.api.HitsplatID;
import net.runelite.api.Prayer;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarClientID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * R6 / I1: random game states through the real plugin, the invariants checked after every frame. Deterministic seed.
 * The suite runs 4 000 ticks in sessions with different settings (the widget fakes are Mockito mocks);
 * the full proof is {@code gradle test --tests '*SoakTest*' -Dsoak.ticks=100000} (R6, about 8 minutes).
 *
 * Invariants after every frame while logged in: (1) our number is the game's own text (GameToScreen.assertR1); (2) the
 * fill is the number (level = value / max); (3) every orb we did not draw is the game's own, visible, at home and
 * clickable (or, for the spec orb switched off on purpose, hidden for real); (4) every drawn ring has the game's
 * click circle on its centre (or the orb was handed back, which is case 3).
 */
public class SoakTest
{
	private static final int SEED = 20261206;
	private static final String[] FORCED = {"state", "paint", "refresh", "apply", "tick", "paint.fill", "paint.text", "restore"};

	@Before
	public void light()
	{
		Fake.stubOnly = true;
	}

	@After
	public void normal()
	{
		Fake.stubOnly = false;
		System.clearProperty(Failsafe.PROPERTY);
	}

	@Test
	public void randomStateChangesKeepEveryInvariant()
	{
		int total = Integer.getInteger("soak.ticks", 4_000);
		Object[][] sessions = {
			{Preset.MINIMAL},
			{Preset.PVM},
			{Preset.EVERYTHING},
			{Preset.EVERYTHING, "hideSpecWithoutSpecial", true, "hideWithSidePanel", true, "noClickThrough", true,
				"scalePercent", 150, "prayerTextMode", com.superorbs.model.PrayerTextMode.TIME_LEFT, "reminderRegions", "12850", "reminderDelayTicks", 1,
				"reminderTint", true, "regenPotionBanner", true, "lowPrayerRim", true,
				"flickTrainer", true, "metronomeTick", true, "metronomeTock", true, "tockVolume", 40, "prayerBar", true},
			{Preset.EVERYTHING, "groupOrbs", false, "rim", RimStyle.SILVER},
			{Preset.EVERYTHING, "groupOrbs", false, "rim", RimStyle.NONE, "#spots"}, // single rings dropped on each other too
			{Preset.EVERYTHING, "look", OrbLook.SQUARE, "scalePercent", 150, "rim", RimStyle.SILVER},
			{Preset.EVERYTHING, "look", OrbLook.ROUNDED_SQUARE, "scalePercent", 200,
				"groupOrbs", false, "rim", RimStyle.NONE, "#spots"},
		};
		int from = Integer.getInteger("soak.from", 0);
		int to = Integer.getInteger("soak.to", sessions.length);
		assertTrue("invalid soak session range", 0 <= from && from < to && to <= sessions.length);
		long frames = 0;
		int ticksChecked = 0;
		for (int i = from; i < to; i++)
		{
			Object[] s = sessions[i];
			Object[] kv = java.util.Arrays.copyOfRange(s, 1, s.length);
			int ticks = total / sessions.length + (i < total % sessions.length ? 1 : 0);
			frames += session((Preset) s[0], kv, ticks, new Random(SEED + i));
			ticksChecked += ticks;
		}
		assertTrue("frames checked: " + frames, frames >= ticksChecked);
		if (from <= 3 && to > 3)
		{
			assertTrue("the soak never showed a hover box", TOOLTIPS_SEEN[0] > 0);
			String[] names = {"dose ghost", "amber reminder rim", "soft regen-potion rim", "reminder tint"};
			for (int i = 0; i < names.length; i++)
			{
				assertTrue("the soak never reached the " + names[i], CUES_SEEN[i] > 0);
			}
			String[] what = {"a metronome tick", "a metronome tock", "the trainer hand", "a trainer click mark"};
			for (int i = 0; i < what.length; i++)
			{
				assertTrue("the soak never reached " + what[i], FLICK_SEEN[i] > 0);
			}
		}
		System.out.printf("SOAK sessions %d–%d: %,d ticks, %,d frames%n", from + 1, to, ticksChecked, frames);
	}

	private static long session(Preset p, Object[] kv, int ticks, Random r)
	{
		boolean spots = kv.length > 0 && "#spots".equals(kv[kv.length - 1]);
		if (spots)
		{
			kv = java.util.Arrays.copyOf(kv, kv.length - 1);
		}
		// Fable review S0: positioned from the constructor's first frames, as RuneLite's renderer does
		GameToScreen g = new GameToScreen(Cfg.preset(p, kv), game -> game.positionOverlays = spots);
		g.keep = false;
		g.cacheConfig = true;
		g.productionOrder = true;
		int[] gear = {ItemID.DRAGON_DAGGER, ItemID.ABYSSAL_WHIP, -1, ItemID.SOULREAPER, ItemID.ACB};
		Prayer[] all = {Prayer.PIETY, Prayer.PROTECT_FROM_MELEE, Prayer.RAPID_HEAL, Prayer.AUGURY, Prayer.PRESERVE};
		g.at(1_000_000).tick();
		long frames = 0;
		String forcedKind = null;
		int forcedLeft = 0;
		Orb liar = null;
		int liarLeft = 0;
		Orb pinned = null;
		int pinnedLeft = 0;
		long liarSince = -1;
		int liarFrames = 0;
		int liarStates = 0;
		int seenStates = 0;
		int stateTick = 0;
		long lieFrames = 0;
		long lieDrawn = 0;
		java.util.Set<Orb> stable = new java.util.HashSet<>();
		// Task 10: its own random source, so the other sessions' sequences (and the Task 9 cue coverage) stay as they were
		Random flick = new Random(SEED ^ 0x10);
		boolean flickTools = g.config.flickTrainer();
		long lastTickAt = g.now;
		int soundsAtTick = g.sounds.size();
		Frame lastFrame = null;
		// Task 11's mouse and box failures draw from their own numbers: the older events keep their sequence
		Random mr = new Random(ticks * 7919L + kv.length);
		boolean tipFailing = false;
		for (int t = 0; t < ticks; t++)
		{
			mutate(g, r, gear, all);
			if (g.stateChanges != seenStates)
			{
				seenStates = g.stateChanges;
				stateTick = t;
			}
			if (flickTools)
			{
				// Task 10: the 600 ms between game ticks run as client ticks (20 ms), so the metronome is polled as in
				// the game; then the window since the last tick is checked and the next tick comes exactly on time
				while (g.now + 20 <= lastTickAt + 600)
				{
					g.after(20).clientTick();
				}
				soundWindow(g, soundsAtTick, "tick " + t);
				g.at(lastTickAt + 600).tick();
				lastTickAt = g.now;
				soundsAtTick = g.sounds.size();
			}
			else
			{
				g.after(600).tick();
			}
			int fr = 1 + (r.nextInt(8) == 0 ? 1 : 0);
			for (int k = 0; k < fr; k++)
			{
				// a forced error holds for 1-4 frames (a stuck read, a failing paint): the ledger, the frame check and the
				// hand-back have to do their work over several frames, not only the one
				if (forcedLeft == 0 && r.nextInt(50) == 0)
				{
					forcedKind = FORCED[r.nextInt(FORCED.length)];
					forcedLeft = 2 + r.nextInt(4);
				}
				// another plugin pins an orb's click circle off its place for a while: the ring must not be drawn over a
				// click circle somewhere else (the verify hands the orb back)
				if (pinnedLeft == 0 && r.nextInt(120) == 0)
				{
					pinned = Orb.STATUS_ORBS.get(r.nextInt(Orb.STATUS_ORBS.size()));
					pinnedLeft = 10 + r.nextInt(40);
					g.pinButton(pinned, 9 + r.nextInt(30));
				}
				else if (pinnedLeft > 0 && --pinnedLeft == 0)
				{
					g.pinButton(pinned, null);
				}
				if (spots && r.nextInt(40) == 0)
				{
					// drop a ring anywhere in the picture (two on one spot included)
					java.util.List<net.runelite.client.ui.overlay.Overlay> ovs = g.overlays();
					net.runelite.client.ui.overlay.Overlay ov = ovs.get(r.nextInt(ovs.size()));
					ov.setPreferredLocation(new Point(r.nextInt(GameToScreen.W - 120), r.nextInt(GameToScreen.H - 120)));
				}
				if (r.nextInt(80) == 0)
				{
					// RuneLite stops calling our overlays for a few frames: the ledger alone has to bring every game orb back
					for (int n = 0; n < 4; n++)
					{
						g.frameWithoutRender();
						g.after(r.nextInt(30));
					}
					g.runQueued();
					for (Orb o : Orb.STATUS_ORBS)
					{
						boolean away = g.config.hideWithSidePanel() && g.sidePanelClosed();
						boolean onPurpose = o == Orb.SPEC && g.boxHidden(o) && g.config.hideSpecWithoutSpecial();
						assertTrue("tick " + t + ": " + o + " not back after frames without a ring: " + g.widgetsNow(),
							away || onPurpose || g.boxAtHome(o) && g.gameOrbVisibleNow(o));
					}
				}
				boolean forced = forcedLeft > 0;
				if (forced)
				{
					forcedLeft--;
					System.setProperty(Failsafe.PROPERTY, forcedKind);
					// the game keeps changing while our reading is stuck: a stale number must not be shown
					g.hp(r.nextInt(100), 99);
				}
				// the game's own text of one orb disagrees with our reading for a while (R1/R2, the watchdog): that orb is
				// handed back while the others stay placed (pinToHome keeps the given-back box at its home)
				if (liarLeft == 0 && r.nextInt(150) == 0)
				{
					liar = Orb.STATUS_ORBS.get(r.nextInt(Orb.STATUS_ORBS.size()));
					liarLeft = 30 + r.nextInt(60);
					liarSince = g.now;
					liarFrames = 0;
					liarStates = g.stateChanges;
					g.gameTextOverride.put(liar, "12345");
				}
				liarFrames += forced ? 0 : 1;
				g.checkR1 = liarLeft == 0;
				if (liarLeft > 0 && --liarLeft == 0)
				{
					g.gameTextOverride.remove(liar);
				}
				if (flickTools)
				{
					flickActions(g, flick, "tick " + t);
				}
				// Task 11: the mouse goes onto a drawn ring now and then (or away); the hover test runs every client tick
				if (lastFrame != null && mr.nextInt(10) == 0)
				{
					java.util.List<Rectangle> rings = new java.util.ArrayList<>(lastFrame.canvas.values());
					if (!rings.isEmpty() && mr.nextInt(3) != 0)
					{
						Rectangle ring = rings.get(mr.nextInt(rings.size()));
						g.mouseAt((int) Math.round(ring.getCenterX()) + mr.nextInt(9) - 4, (int) Math.round(ring.getCenterY()) + mr.nextInt(9) - 4, 0);
					}
					else
					{
						g.mouseAt(mr.nextInt(GameToScreen.W), mr.nextInt(GameToScreen.H), 0);
					}
				}
				else
				{
					g.plugin.onClientTick(new net.runelite.api.events.ClientTick());
				}
				if (mr.nextInt(25) == 0)
				{
					g.press(); // a click somewhere: a box on that ring waits until the mouse leaves it
				}
				if (mr.nextInt(3) == 0)
				{
					g.after(com.superorbs.overlay.OrbTooltips.DWELL_MS); // the mouse rests now and then, so boxes do show
				}
				tipFailing = !forced && mr.nextInt(40) == 0;
				if (tipFailing)
				{
					System.setProperty(Failsafe.PROPERTY, "tooltip");
				}
				Frame f;
				try
				{
					f = g.frame();
				}
				finally
				{
					System.clearProperty(Failsafe.PROPERTY);
				}
				g.runQueued();
				if (liar != null && liarLeft > 0 && !forced && g.now - liarSince > 1200 && liarFrames >= 12 && liarStates == g.stateChanges && t - stateTick > 15)
				{
					// the game's own text differs from ours for over a second: that orb is the game's again (a retry frame now
					// and then draws it for one frame: counted, the share must stay small)
					lieFrames++;
					lieDrawn += f.drawn(liar) ? 1 : 0;
				}
				if (forced && (forcedKind.equals("paint.text") || forcedKind.equals("paint.fill")))
				{
					// a failing number or fill step: no orb counts as drawn (R2/R4), the game's orbs carry on
					for (Orb o : Orb.STATUS_ORBS)
					{
						assertTrue("tick " + t + ": " + o + " counted as drawn with " + forcedKind + " failing", !f.drawn(o));
					}
				}
				java.util.Map<Orb, String> clicks = clickProbe(g, f, stable, "tick " + t);
				stable = new java.util.HashSet<>(f.painted);
				stable.retainAll(f.canvas.keySet());
				java.util.Map<Orb, String> now = check(g, f, liar != null && liarLeft > 0 ? liar : null, "tick " + t + (forced ? " (forced error)" : ""));
				now.putAll(clicks);
				assertTrue("frame invariant failures: " + now, now.isEmpty());
				cueChecks(g, f, "tick " + t);
				flickChecks(g, flickTools, "tick " + t);
				tooltipChecks(g, f, tipFailing, "tick " + t);
				lastFrame = f;
				frames++;
				g.after(r.nextInt(30));
			}
		}
		assertTrue("a wrong game text is shown in " + lieDrawn + " of " + lieFrames + " frames", lieFrames < 20 || lieDrawn * 4 < lieFrames);
		g.shutDown();
		return frames;
	}

	/** The live button and the surrounding ring band have different click behavior at every verified placement. */
	private static java.util.Map<Orb, String> clickProbe(GameToScreen g, Frame f, java.util.Set<Orb> stable, String when)
	{
		java.util.Map<Orb, String> bad = new java.util.EnumMap<>(Orb.class);
		com.superorbs.nativeorbs.ClickGuard guard = g.plugin.clickGuard();
		if (guard == null)
		{
			return bad;
		}
		for (Orb o : Orb.STATUS_ORBS)
		{
			Rectangle ring = f.canvas.get(o);
			if (ring == null || f.gameOrbVisible(o) || !f.painted.contains(o) || !stable.contains(o))
			{
				continue; // not drawn, or display only over a visible game orb (then the game's own click is the live one)
			}
			Point c = g.buttonCentre(o);
			if (Math.abs(c.x - Math.round(ring.getCenterX())) > 1 || Math.abs(c.y - Math.round(ring.getCenterY())) > 1)
			{
				continue;
			}
			// a hidden button (Cure, spec without a special) is no target: its middle is consumed like the rest of the ring
			if (guard.wouldReachTheWorld(c) == g.buttonVisible(o))
			{
				bad.put(o, when + ": " + o + " the click area's centre is consumed or not as its button says");
			}
			// At small scales the orb's own live button may occupy the band. Check each point against its real bounds.
			int cxp = (int) Math.round(ring.getCenterX());
			int cyp = (int) Math.round(ring.getCenterY());
			int edge = ring.width / 2 - 1;
			Point[] band = {new Point(cxp - edge - 1, cyp), new Point(cxp + edge, cyp), new Point(cxp, cyp - edge - 1),
				new Point(cxp, cyp + edge)};
			Rectangle button = g.buttonBox(o);
			for (Point point : band)
			{
				boolean otherRing = false;
				for (Orb other : Orb.STATUS_ORBS)
				{
					Rectangle bounds = f.canvas.get(other);
					otherRing |= other != o && bounds != null && bounds.contains(point);
				}
				if (!otherRing && guard.wouldReachTheWorld(point) == (g.buttonVisible(o) && button.contains(point)))
				{
					bad.put(o, when + ": " + o + " incorrect click guard at " + point + ", button " + button);
				}
			}
			OrbShape shape = OrbShape.forLook(g.config.look());
			if (shape != OrbShape.CIRCLE)
			{
				// Probe the visible corner, its immediately adjacent world pixel and a near-corner pixel common to both.
				Point[] corners = {new Point(ring.x, ring.y), new Point(ring.x - 1, ring.y), new Point(ring.x + 4, ring.y + 4)};
				boolean[] owned = {shape == OrbShape.SQUARE, false, true};
				for (int i = 0; i < corners.length; i++)
				{
					Point point = corners[i];
					boolean otherRing = false;
					for (Orb other : Orb.STATUS_ORBS)
					{
						Rectangle bounds = f.canvas.get(other);
						otherRing |= other != o && bounds != null && bounds.contains(point);
					}
					boolean onButton = g.buttonVisible(o) && button.contains(point);
					// tester 2026-12-12: the button is the face's whole box; on it but off the face is consumed
					boolean consumed = owned[i] ? !onButton : onButton;
					if (!otherRing && guard.wouldReachTheWorld(point) != consumed)
					{
						bad.put(o, when + ": " + o + " incorrect square corner guard at " + point + ", button " + button);
					}
				}
			}
		}
		return bad;
	}

	/** Task 10: prayer clicks (never consumed) and client ticks between frames. */
	private static void flickActions(GameToScreen g, Random r, String when)
	{
		if (r.nextInt(3) == 0)
		{
			int id = r.nextInt(4) == 0 ? net.runelite.api.gameval.InterfaceID.Prayerbook.PRAYER1 + r.nextInt(30)
				: net.runelite.api.gameval.InterfaceID.Orbs.PRAYERBUTTON;
			net.runelite.api.events.MenuOptionClicked e = g.click(id, net.runelite.api.MenuAction.CC_OP);
			assertTrue(when + ": the trainer consumed a prayer click", !e.isConsumed());
		}
	}

	/** Task 10: between two game ticks at most one tick and one tock sound, none at volume 0. */
	private static void soundWindow(GameToScreen g, int from, String when)
	{
		int ticks = 0;
		int tocks = 0;
		for (int i = from; i < g.sounds.size(); i++)
		{
			long id = g.sounds.get(i)[0];
			ticks += id == com.superorbs.prayer.Metronome.TICK_SOUND ? 1 : 0;
			tocks += id == com.superorbs.prayer.Metronome.TOCK_SOUND ? 1 : 0;
			assertTrue(when + ": a sound at volume 0", g.sounds.get(i)[1] > 0);
		}
		assertTrue(when + ": " + ticks + " ticks / " + tocks + " tocks in one game tick", ticks <= 1 && tocks <= 1);
		FLICK_SEEN[0] += ticks;
		FLICK_SEEN[1] += tocks;
	}

	/**
	 * Task 10 invariants: at most one tick and one tock sound per game tick, none with the metronome off; the prayer bar
	 * is registered exactly while ticked and sits in the scene layer; the trainer only marks the prayer orb.
	 */
	private static void flickChecks(GameToScreen g, boolean on, String when)
	{
		assertTrue(when + ": a sound with the metronome off", on || g.sounds.isEmpty());
		long bars = g.overlays().stream().filter(o -> o instanceof com.superorbs.overlay.PrayerBarOverlay).count();
		assertTrue(when + ": prayer bar registered " + bars + " times", bars == (g.config.prayerBar() ? 1 : 0));
		for (Orb o : Orb.STATUS_ORBS)
		{
			com.superorbs.render.OrbState s = g.lastState(o);
			if (s != null && o != Orb.PRAYER)
			{
				assertTrue(when + ": trainer on " + o, Double.isNaN(s.trainerHand));
			}
		}
		if (on)
		{
			com.superorbs.render.OrbState p = g.lastState(Orb.PRAYER);
			FLICK_SEEN[2] += p != null && !Double.isNaN(p.trainerHand) ? 1 : 0;
			FLICK_SEEN[3] += p != null && p.trainerClicks.length > 0 ? 1 : 0;
		}
	}

	/** Task 10 coverage: tick sounds, tock sounds, frames with the trainer hand, frames with click marks. */
	private static final long[] FLICK_SEEN = new long[4];

	/** Frames with a hover box over the whole soak (Task 11). */
	private static final long[] TOOLTIPS_SEEN = new long[1];

	/**
	 * Task 11 invariants after every frame, from the harness's own mouse and this frame's drawn rings (not the plugin's
	 * hover value): a box only while the mouse is inside the disc of a ring drawn in this frame whose toggle is on; never
	 * while its step fails, a menu is open or the player is in danger; never over any drawn ring or game orb on show.
	 */
	private static void tooltipChecks(GameToScreen g, Frame f, boolean failing, String when)
	{
		if (f.tooltips.isEmpty())
		{
			return;
		}
		TOOLTIPS_SEEN[0]++;
		assertTrue(when + ": a box while its step fails", !failing);
		assertTrue(when + ": a box in danger", !g.inDanger());
		assertTrue(when + ": too many boxes " + f.tooltips, f.tooltips.size() <= 2);
		Point m = g.mouse();
		Orb under = null;
		OrbShape shape = OrbShape.forLook(g.config.look());
		for (java.util.Map.Entry<Orb, Rectangle> e : f.canvas.entrySet())
		{
			Rectangle r = e.getValue();
			if (m != null && shape.containsPixel(r, m.x, m.y, r.width / 2.0))
			{
				under = e.getKey();
			}
		}
		assertTrue(when + ": a box without the mouse on a ring drawn now " + f.tooltips + " mouse " + m + " rings " + f.canvas,
			under != null);
		boolean on = under == Orb.HP ? g.config.hpTooltip() : under == Orb.PRAYER ? g.config.prayerTooltip()
			: under == Orb.RUN ? g.config.runTooltip() : g.config.specTooltip();
		assertTrue(when + ": a " + under + " box with its toggle off", on);
		TooltipsGameToScreenTest.assertCoversNoOrb(g, f, when);
	}

	/** How often each Task 9 cue showed over the whole soak: ghost, amber rim, soft rim, tint (review M6). */
	private static final long[] CUES_SEEN = new long[4];

	/**
	 * Task 9 invariants after every frame (review M6): the dose ghost shows exactly when a carried dose fits; the
	 * low-prayer rim is never replaced by a reminder; the amber reminder never shows while any prayer or the quick
	 * prayers are on or at 0 points; the tint shows exactly with the amber rim; the screen cues exist only while ticked
	 * and always sit under the interface (never over numbers or click areas).
	 */
	private static void cueChecks(GameToScreen g, Frame f, String when)
	{
		long tints = 0;
		long texts = 0;
		for (net.runelite.client.ui.overlay.Overlay o : g.overlays())
		{
			if (o instanceof com.superorbs.prayer.ScreenCue)
			{
				assertTrue(when + ": a screen cue above the interface", o.getLayer() == net.runelite.client.ui.overlay.OverlayLayer.UNDER_WIDGETS);
				tints += o instanceof com.superorbs.prayer.ReminderTintOverlay ? 1 : 0;
				texts += o instanceof com.superorbs.prayer.RegenPotionBanner ? 1 : 0;
			}
		}
		assertTrue(when + ": tint registered " + tints, tints == (g.config.reminderTint() ? 1 : 0));
		assertTrue(when + ": text registered " + texts, texts == (g.config.regenPotionBanner() ? 1 : 0));
		OrbState s = g.lastState(Orb.PRAYER);
		Object coll = fld(g.plugin, "vitals");
		if (s == null || !f.drawn(Orb.PRAYER) || !(coll instanceof com.superorbs.data.VitalsCollector))
		{
			return;
		}
		com.superorbs.data.Vitals v = ((com.superorbs.data.VitalsCollector) coll).snapshot();
		int restore = v.doseRestore;
		boolean fits = g.config.doseGhost() && restore > 0 && v.prayerMax > 0 && v.prayer >= 0 && v.prayerMax - v.prayer >= restore;
		assertTrue(when + ": ghost " + s.ghostLevel + " fits " + fits + " " + v.prayer + "/" + v.prayerMax + "+" + restore,
			s.ghostLevel.isPresent() == fits);
		if (fits)
		{
			assertEquals(when + ": ghost level", (double) (v.prayer + restore) / v.prayerMax, s.ghostLevel.getAsDouble(), 1e-9);
			CUES_SEEN[0]++;
		}
		boolean low = g.config.lowPrayerRim() && com.superorbs.data.StateBuilder.lowPrayer(v.prayer, v.prayerMax, g.config.lowPrayerAt());
		if (low)
		{
			assertTrue(when + ": low prayer rim replaced by " + s.breathing, s.breathing == OrbState.Breathing.RED);
		}
		boolean prayerOn = !g.prayers.isEmpty() || g.varbits.getOrDefault(VarbitID.QUICKPRAYER_ACTIVE, 0) == 1;
		if (s.breathing == OrbState.Breathing.AMBER)
		{
			assertTrue(when + ": reminder while a prayer is on", !prayerOn && v.prayer > 0);
			CUES_SEEN[1]++;
		}
		CUES_SEEN[2] += s.breathing == OrbState.Breathing.SOFT ? 1 : 0;
		if (g.config.reminderTint())
		{
			boolean tinted = f.img.getRGB(GameToScreen.W - 1, GameToScreen.H - 1) != 0;
			assertTrue(when + ": tint " + tinted + " rim " + s.breathing,
				tinted == (s.breathing == OrbState.Breathing.AMBER || (low && quickReminderUnderTheRedRim(g, v))));
			CUES_SEEN[3] += tinted ? 1 : 0;
		}
	}

	/** The quick-prayers reminder is due but the low-prayer red rim (R4) is shown in its place. */
	private static boolean quickReminderUnderTheRedRim(GameToScreen g, com.superorbs.data.Vitals v)
	{
		Object sb = fld(g.plugin, "builder");
		return sb instanceof com.superorbs.data.StateBuilder && ((com.superorbs.data.StateBuilder) sb).reminderTintDue();
	}

	private static Object fld(Object o, String name)
	{
		try
		{
			java.lang.reflect.Field f = o.getClass().getDeclaredField(name);
			f.setAccessible(true);
			return f.get(o);
		}
		catch (ReflectiveOperationException e)
		{
			return e.toString();
		}
	}

	private static String watchdogState(GameToScreen g, Orb o)
	{
		try
		{
			java.lang.reflect.Field fl = SuperOrbsPlugin.class.getDeclaredField("watchdog");
			fl.setAccessible(true);
			Object w = fl.get(g.plugin);
			java.lang.reflect.Field bs = w.getClass().getDeclaredField("badSamples");
			bs.setAccessible(true);
			java.lang.reflect.Field nf = SuperOrbsPlugin.class.getDeclaredField("nativeOrbs");
			nf.setAccessible(true);
			return ((com.superorbs.nativeorbs.OrbWatchdog) w).isTripped(o) + " samples " + bs.get(w) + " text " + ((com.superorbs.nativeorbs.NativeOrbs) nf.get(g.plugin)).gameText(o) + " doubt " + ((com.superorbs.nativeorbs.NativeOrbs) nf.get(g.plugin)).doubt(o) + " cfg " + g.config.hideSpecWithoutSpecial() + " weaponHasSpec " + g.hiddenOnPurposeNow() + " frameNo " + fld(g.plugin, "frameNo") + " vit " + fld(fld(g.plugin, "vitals"), "equipmentDue") + " holdOff " + fld(g.plugin, "holdOffUntil") + " distrusted " + fld(g.plugin, "distrusted") + " blocked " + fld(g.plugin, "ringBlocked") + " conflicting " + fld(g.plugin, "conflicting");
		}
		catch (ReflectiveOperationException e)
		{
			return e.toString();
		}
	}

	private static void mutate(GameToScreen g, Random r, int[] gear, Prayer[] all)
	{
		int roll = r.nextInt(100);
		if (roll < 25)
		{
			int max = 1 + r.nextInt(99);
			g.hp(r.nextInt(max + 12), max);
		}
		if (roll % 7 == 0)
		{
			g.prayer(r.nextInt(100), 1 + r.nextInt(99));
		}
		if (roll % 5 == 0)
		{
			g.energy(r.nextInt(10001), r.nextBoolean());
		}
		if (roll % 6 == 0)
		{
			g.spec(r.nextInt(101));
		}
		if (roll % 11 == 0)
		{
			java.util.List<Prayer> on = new java.util.ArrayList<>();
			for (Prayer pr : all)
			{
				if (r.nextInt(3) == 0)
				{
					on.add(pr);
				}
			}
			g.pray(on.toArray(new Prayer[0]));
		}
		if (roll % 13 == 0)
		{
			g.wear(gear[r.nextInt(gear.length)], r.nextInt(4) == 0 ? ItemID.RONDACHE : -1);
		}
		if (roll % 17 == 0)
		{
			g.varp(VarPlayerID.SOULREAPER_STACKS, r.nextInt(7));
			g.varbit(VarbitID.RONDACHE_CHARGES, r.nextInt(25));
		}
		if (roll % 19 == 0)
		{
			g.varp(VarPlayerID.POISON, new int[] {0, 6, 1_000_000, -10}[r.nextInt(4)]);
			g.varp(VarPlayerID.DISEASE, r.nextInt(3) == 0 ? 1 : 0);
		}
		if (roll % 23 == 0)
		{
			g.hitsplat(r.nextBoolean() ? HitsplatID.POISON : HitsplatID.DAMAGE_ME);
		}
		if (roll % 29 == 0)
		{
			g.varbit(VarbitID.STAMINA_ACTIVE, r.nextInt(2)).varbit(VarbitID.STAMINA_DURATION, r.nextInt(100));
		}
		if (roll % 31 == 0)
		{
			g.varbit(VarbitID.PRAYER_REGENERATION_POTION_TIMER, r.nextInt(40));
		}
		if (roll % 37 == 0)
		{
			g.varp(VarPlayerID.SA_ATTACK, r.nextInt(2));
		}
		// layout: resizable / fixed, canvas size, side panel, resize
		if (roll % 41 == 0)
		{
			g.resized = r.nextInt(4) != 0;
			g.resizeCanvas(700 + r.nextInt(1400), 500 + r.nextInt(900));
			g.varbit(VarbitID.RESIZABLE_STONE_ARRANGEMENT, r.nextInt(2));
			g.varc(VarClientID.TOPLEVEL_PANEL, r.nextInt(3) == 0 ? -1 : 161);
		}
		// game states: hop / loading / logout / death (hp 0 and everything restored)
		if (roll % 53 == 0)
		{
			GameState[] states = {GameState.LOADING, GameState.HOPPING, GameState.LOGIN_SCREEN, GameState.CONNECTION_LOST};
			g.gameState(states[r.nextInt(states.length)]);
			g.tick();
			g.frame();
			g.gameState(GameState.LOGGED_IN);
		}
		if (roll == 3)
		{
			g.hp(0, 99).prayer(0, 99).energy(10000, false).spec(100).pray();
		}
		// Task 9: quick prayers, the player's region and the carried potions change too (the reminders, the dose ghost)
		int cue = r.nextInt(40);
		if (cue == 0)
		{
			g.quickPrayers(r.nextBoolean());
		}
		else if (cue == 1)
		{
			g.standIn(r.nextBoolean() ? 12850 : 10000 + r.nextInt(100));
		}
		else if (cue == 2)
		{
			int[][] packs = {{}, {ItemID._4DOSEPRAYERRESTORE}, {ItemID._2DOSE2RESTORE, ItemID.DEAL_WRENCH_BLESSED},
				{ItemID._3DOSE1PRAYER_REGENERATION}, {ItemID.SANFEW_SALVE_1_DOSE, ItemID._1DOSE1PRAYER_REGENERATION}};
			g.carry(packs[r.nextInt(packs.length)]);
		}
	}

	private static java.util.Map<Orb, String> check(GameToScreen g, Frame f, Orb liar, String when)
	{
		java.util.Map<Orb, String> problems = new java.util.EnumMap<>(Orb.class);
		for (Orb o : Orb.STATUS_ORBS)
		{
			OrbState s = g.lastState(o);
			if (f.drawn(o))
			{
				// (2) the fill is the number
				if (s != null && o != liar)
				{
					int max = o == Orb.HP ? g.real.getOrDefault(net.runelite.api.Skill.HITPOINTS, 99)
						: o == Orb.PRAYER ? g.real.getOrDefault(net.runelite.api.Skill.PRAYER, 99) : 100;
					int value = Integer.parseInt(g.gameText(o));
					if (max > 0)
					{
						assertEquals(when + ": " + o + " fill = number", Math.min(1.0, (double) value / max), s.level, 1e-9);
					}
				}
				// (4) the click circle is on the ring's centre
				Rectangle ring = f.canvas.get(o);
				Point c = g.buttonCentre(o);
				boolean under = Math.abs(c.x - Math.round(ring.getCenterX())) <= 1 && Math.abs(c.y - Math.round(ring.getCenterY())) <= 1;
				if (!under || f.gameOrbVisible(o))
				{
					problems.put(o, when + ": " + o + " click circle " + c + " has invalid ownership at ring " + ring + " (visible "
						+ f.gameOrbVisible(o) + " home " + g.boxAtHome(o) + " hidden " + g.boxHidden(o) + " " + g.widgetsNow() + ")");
				}
			}
			boolean panelAway = g.config.hideWithSidePanel() && g.sidePanelClosed() && !g.inDanger();
			if (!f.gameOrbVisible(o) && !f.painted.contains(o) && !(o == Orb.SPEC && g.boxHidden(o)) && !panelAway)
			{
				// (5) the game's orb is out of sight only while a ring really painted for it in this frame
				problems.put(o, when + ": " + o + " game orb hidden but no ring painted for it (" + g.widgetsNow() + ")");
			}
			if (f.drawn(o))
			{
				continue;
			}
			{
				// (3) the game's own orb: visible, at home, clickable; or hidden for real on purpose
				boolean visible = f.gameOrbVisible(o) && g.boxAtHome(o);
				boolean onPurpose = o == Orb.SPEC && g.boxHidden(o) && g.config.hideSpecWithoutSpecial();
				// the side panel took the orbs away: allowed only when the player is safe (ruling I6)
				boolean panel = g.config.hideWithSidePanel() && g.sidePanelClosed();
				if (panel && !g.inDanger())
				{
					continue;
				}
				if (!(visible || onPurpose))
				{
					problems.put(o, when + ": " + o + " not drawn and the game's orb is not back (visible " + f.gameOrbVisible(o) + ", home "
						+ g.boxAtHome(o) + ", hidden " + g.boxHidden(o) + ", rings " + f.canvas.keySet() + ", resized " + g.resized + ", "
						+ g.widgetsNow() + ")");
				}
			}
		}
		return problems;
	}
}
