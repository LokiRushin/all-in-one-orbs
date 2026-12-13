package com.superorbs.overhead;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.util.Arrays;
import net.runelite.api.BufferProvider;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.HeadIcon;
import net.runelite.api.Player;
import net.runelite.api.SpritePixels;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Before;
import org.junit.Test;

public class OverheadIconsTest
{
	private final Client client = mock(Client.class);
	private final BufferProvider provider = mock(BufferProvider.class);
	private final Player player = mock(Player.class);
	private final int[] buf = new int[10000], pixels = new int[625];
	private OverheadIcons icons;
	private long frame;

	@Before
	public void setup()
	{
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getBufferProvider()).thenReturn(provider);
		when(provider.getWidth()).thenReturn(100);
		when(provider.getHeight()).thenReturn(100);
		when(provider.getPixels()).thenReturn(buf);
		when(client.getViewportWidth()).thenReturn(100);
		when(client.getViewportHeight()).thenReturn(100);
		when(client.getLocalPlayer()).thenReturn(player);
		when(player.getWorldView()).thenReturn(mock(WorldView.class));
		when(player.getLocalLocation()).thenReturn(new LocalPoint(500, 500));
		when(player.getOverheadIcon()).thenReturn(HeadIcon.MELEE);
		Arrays.setAll(pixels, i -> 100 + i);
		String[] rows = new String[25];
		Arrays.fill(rows, "oooooooooooo#oooooooooooo");
		OverheadMasks masks = new OverheadMasks();
		int crc = OverheadMasks.fingerprint(pixels);
		masks.masks.put(HeadIcon.MELEE, new OverheadMasks.Mask(HeadIcon.MELEE, crc, rows));
		masks.masks.put(HeadIcon.RANGED, new OverheadMasks.Mask(HeadIcon.RANGED, crc + 1, rows));
		SpritePixels sprite = mock(SpritePixels.class);
		when(sprite.getWidth()).thenReturn(25);
		when(sprite.getHeight()).thenReturn(25);
		when(sprite.getPixels()).thenReturn(pixels);
		when(client.getSprites(null, 440, 0)).thenReturn(new SpritePixels[]{sprite, sprite});
		icons = new OverheadIcons(client, () -> frame, masks);
	}

	private void draw()
	{
		icons.capture.render(null);
		for (int i = 0; i < 25; i++)
		{
			System.arraycopy(pixels, i * 25, buf, (20 + i) * 100 + 38, 25);
		}
	}

	@Test
	public void gameToScreen()
	{
		draw();
		icons.apply.render(null);
		assertEquals("Clean masks 1/15 last frame 1/1", icons.status());
		assertEquals(0, buf[2038]);
		assertEquals(0xff000001, buf[2049]);
		assertEquals(pixels[12], buf[2050]);
		verify(client, never()).getSpriteOverrides();
		verify(client.getSprites(null, 440, 0)[0], never()).setOffsetX(anyInt());
	}

	@Test
	public void staleOrStopped()
	{
		draw();
		frame++;
		int[] original = buf.clone();
		icons.apply.render(null);
		assertArrayEquals(original, buf);
		Arrays.fill(buf, 0);
		draw();
		when(provider.getWidth()).thenReturn(99);
		icons.apply.render(null);
		assertArrayEquals(original, buf);
		when(provider.getWidth()).thenReturn(100);
		Arrays.fill(buf, 0);
		draw();
		icons.stop(mock(OverlayManager.class));
		icons.apply.render(null);
		assertArrayEquals(original, buf);
	}

	@Test
	public void changedArtSkipped()
	{
		when(player.getOverheadIcon()).thenReturn(HeadIcon.RANGED);
		draw();
		int[] original = buf.clone();
		icons.apply.render(null);
		assertArrayEquals(original, buf);
		assertEquals("Clean masks 1/15 last frame 0/0", icons.status());
		when(player.getOverheadIcon()).thenReturn(HeadIcon.MELEE);
		Arrays.fill(buf, 0);
		draw();
		icons.apply.render(null);
		assertEquals(0, buf[2038]);
	}

	@Test
	public void captureAndApplyErrorsPauseThenStop()
	{
		when(client.getBufferProvider()).thenThrow(new AssertionError("capture"))
			.thenReturn(provider).thenThrow(new AssertionError("apply")).thenThrow(new AssertionError("capture"));
		for (int attempt = 0; attempt < 3; attempt++)
		{
			icons.capture.render(null);
			icons.apply.render(null);
			assertTrue(icons.status().endsWith(" paused"));
			clearInvocations(client);
			for (int i = 0; i < 300; i++)
			{
				frame++;
				icons.capture.render(null);
				icons.apply.render(null);
			}
			verify(client, never()).getBufferProvider();
			frame++;
		}
		frame += 9999;
		icons.capture.render(null);
		verify(client, never()).getBufferProvider();
		assertTrue(icons.status().endsWith(" paused"));
	}
}
