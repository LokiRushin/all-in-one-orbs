package com.superorbs.overhead;

import com.superorbs.Failsafe;
import com.superorbs.overhead.OverheadCleaner.Lane;
import com.superorbs.overhead.OverheadMasks.Mask;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.function.LongSupplier;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.HeadIcon;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.SpritePixels;
import net.runelite.api.WorldEntity;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OverheadIcons
{
	private static final Logger log = LoggerFactory.getLogger(OverheadIcons.class);
	private final Client client;
	private final LongSupplier frames;
	private final Lane[] lanes = new Lane[OverheadCleaner.MAX_ICONS];
	private final int[] prefix = new int[OverheadCleaner.LANE_UP + OverheadCleaner.LANE_DOWN + 1];
	private OverheadMasks masks;
	private EnumMap<HeadIcon, int[]> sprites;
	private int[] scratch = new int[0], buffer;
	private int width, height, count, last, found, errors;
	private long frame, retry, pausedUntil;
	public final Overlay capture = new Pass(true);
	public final Overlay apply = new Pass(false);

	public OverheadIcons(Client client, LongSupplier frames)
	{
		this(client, frames, OverheadMasks.load());
	}

	OverheadIcons(Client client, LongSupplier frames, OverheadMasks masks)
	{
		this.masks = masks;
		this.client = client;
		this.frames = frames;
	}

	public synchronized String status()
	{
		return "Clean masks " + (sprites == null ? 0 : sprites.size()) + "/15 last frame " + found + "/" + last
			+ (frames.getAsLong() < pausedUntil ? " paused" : "");
	}

	public void stop(OverlayManager manager)
	{
		Failsafe.quietly(() -> manager.remove(capture));
		Failsafe.quietly(() -> manager.remove(apply));
		synchronized (this)
		{
			clear();
			masks = null;
			sprites = null;
			scratch = null;
		}
	}

	private void clear()
	{
		Arrays.fill(lanes, 0, count, null);
		count = 0;
		buffer = null;
	}

	private final class Pass extends Overlay
	{
		private final boolean before;

		Pass(boolean before)
		{
			this.before = before;
			setLayer(before ? OverlayLayer.ABOVE_SCENE : OverlayLayer.UNDER_WIDGETS);
			setPosition(OverlayPosition.DYNAMIC);
			setPriority(before ? PRIORITY_HIGHEST : 0.01f);
		}

		@Override
		public Dimension render(Graphics2D graphics)
		{
			renderPass(before);
			return null;
		}
	}

	private synchronized void renderPass(boolean before)
	{
		long now = frames.getAsLong();
		if (masks == null || now < pausedUntil)
		{
			return;
		}
		try
		{
			if (before)
			{
				clear();
				frame = now;
				collect();
				if (count == 0)
				{
					last = found = 0;
					clear();
				}
			}
			else if (count > 0)
			{
				if (now == frame)
				{
					applyMatches();
				}
				clear();
			}
		}
		catch (Throwable t)
		{
			clear();
			pausedUntil = ++errors >= 3 ? Long.MAX_VALUE : now + 301;
			Failsafe.report(log, "the overhead icons", t);
		}
	}

	private void collect()
	{
		if (client.getGameState() != GameState.LOGGED_IN || masks.masks.isEmpty())
		{
			return;
		}
		BufferProvider provider = client.getBufferProvider();
		if (provider == null || (width = provider.getWidth()) <= 0 || (height = provider.getHeight()) <= 0
			|| (buffer = provider.getPixels()) == null || buffer.length < (long) width * height)
		{
			return;
		}
		if (sprites == null && (frame < retry || !loadSprites()))
		{
			return;
		}
		Player local = client.getLocalPlayer();
		WorldView root = client.getTopLevelWorldView();
		if (local != null)
		{
			add(local, local.getWorldView());
		}
		if (root != null)
		{
			players(root, local);
			for (WorldEntity entity : root.worldEntities())
			{
				if (count == lanes.length)
				{
					break;
				}
				if (entity != null && entity.getWorldView() != null)
				{
					players(entity.getWorldView(), local);
				}
			}
		}
	}

	private boolean loadSprites()
	{
		SpritePixels[] art = client.getSprites(client.getIndexSprites(), SpriteID.HEADICONS_PRAYER, 0);
		if (art == null)
		{
			retry = frame + 100;
			return false;
		}
		EnumMap<HeadIcon, int[]> loaded = new EnumMap<>(HeadIcon.class);
		for (Mask mask : masks.masks.values())
		{
			SpritePixels s = mask.frame < art.length ? art[mask.frame] : null;
			if (s != null && s.getOffsetX() == 0 && s.getOffsetY() == 0
				&& mask.fits(s.getPixels(), s.getWidth(), s.getHeight()))
			{
				loaded.put(mask.icon, Arrays.stream(s.getPixels()).map(OverheadMasks::normalize).toArray());
			}
		}
		sprites = loaded;
		EnumSet<HeadIcon> missing = EnumSet.allOf(HeadIcon.class);
		missing.removeAll(loaded.keySet());
		if (!missing.isEmpty())
		{
			log.info("Keeping game overheads for {}", missing);
		}
		return true;
	}

	private void players(WorldView view, Player local)
	{
		for (Player player : view.players())
		{
			if (count == lanes.length)
			{
				break;
			}
			if (player != null && player != local)
			{
				add(player, view);
			}
		}
	}

	private void add(Player player, WorldView view)
	{
		HeadIcon icon = player.getOverheadIcon();
		if (view == null || icon == null || !sprites.containsKey(icon))
		{
			return;
		}
		LocalPoint location = player.getLocalLocation();
		if (location == null)
		{
			return;
		}
		Point anchor = Perspective.localToCanvas(client, location, view.getPlane(), player.getLogicalHeight() + 15);
		if (anchor == null)
		{
			return;
		}
		int offset = count * OverheadCleaner.CAPACITY;
		if (offset == scratch.length)
		{
			scratch = Arrays.copyOf(scratch, Math.max(OverheadCleaner.CAPACITY, offset * 2));
		}
		Lane lane = OverheadCleaner.capture(buffer, width, height, anchor.getX(), anchor.getY(), scratch, offset);
		if (lane != null)
		{
			lane.mask = masks.masks.get(icon);
			lane.sprite = sprites.get(icon);
			lanes[count++] = lane;
		}
	}

	private void applyMatches()
	{
		BufferProvider provider = client.getBufferProvider();
		if (provider == null || buffer != provider.getPixels() || width != provider.getWidth() || height != provider.getHeight())
		{
			return;
		}
		last = count;
		found = 0;
		// Resolve every match before any lane changes an overlapping lane.
		for (int i = 0; i < count; i++)
		{
			if (lanes[i].find(buffer, scratch, prefix))
			{
				found++;
			}
		}
		for (int i = 0; i < count; i++)
		{
			if (lanes[i].best > 0)
			{
				lanes[i].erase(buffer, scratch);
				lanes[i].outline(buffer, scratch);
			}
		}
		errors = 0;
	}
}
