package com.superorbs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.superorbs.data.StateBuilder;
import com.superorbs.model.Orb;
import com.superorbs.overlay.OrbStateSource;
import com.superorbs.render.OrbState;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Before;
import org.junit.Test;

/** Task 8: the plugin feeds live game data to the overlays, read on the client thread. */
public class GameDataWiringTest
{
	private SuperOrbsPlugin p;
	private Client client;
	private final List<Runnable> queued = new ArrayList<>();

	private static void set(Object o, String name, Object v) throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(o, v);
	}

	private Object get(String name) throws Exception
	{
		Field f = SuperOrbsPlugin.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(p);
	}

	private Optional<OrbState> drawn(Orb o) throws Exception
	{
		return ((OrbStateSource) get("overlaySource")).state(o, 0);
	}

	@Before
	public void setUp() throws Exception
	{
		client = mock(Client.class);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.isResized()).thenReturn(true);
		when(client.getBoostedSkillLevel(any(Skill.class))).thenReturn(42);
		when(client.getRealSkillLevel(any(Skill.class))).thenReturn(99);
		when(client.getVarpValue(anyInt())).thenReturn(0);
		ClientThread ct = mock(ClientThread.class);
		org.mockito.Mockito.doAnswer(i ->
		{
			queued.add(i.getArgument(0));
			return null;
		}).when(ct).invokeLater(any(Runnable.class));
		p = new SuperOrbsPlugin();
		set(p, "config", mock(SuperOrbsConfig.class, org.mockito.Mockito.CALLS_REAL_METHODS));
		set(p, "overlayManager", mock(OverlayManager.class));
		set(p, "configManager", mock(ConfigManager.class));
		set(p, "client", client);
		set(p, "clientThread", ct);
		Injected.rest(p).startUp();
	}

	@Test
	public void startUpWiresTheStateBuilderAndReadsEquipmentOnTheClientThread() throws Exception
	{
		assertTrue(get("builder") instanceof StateBuilder);
		assertFalse("nothing read yet", drawn(Orb.HP).isPresent());
		assertEquals("nothing queued: the first frame reads the equipment", 0, queued.size());
		ItemContainer worn = mock(ItemContainer.class);
		when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx())).thenReturn(new Item(ItemID.DRAGON_DAGGER, 1));
		when(worn.getItems()).thenReturn(new Item[]{new Item(ItemID.DRAGON_DAGGER, 1)});
		when(client.getItemContainer(InventoryID.WORN)).thenReturn(worn);
		EnumComposition e = mock(EnumComposition.class);
		when(e.getIntValue(anyInt())).thenReturn(-1);
		when(e.getIntValue(ItemID.DRAGON_DAGGER)).thenReturn(250);
		when(client.getEnum(906)).thenReturn(e);
		when(client.getVarpValue(VarPlayerID.SA_ENERGY)).thenReturn(400);
		p.onBeforeRender(new BeforeRender());
		OrbState spec = drawn(Orb.SPEC).get();
		assertFalse("the dagger has a special", spec.dimmed);
		assertEquals("40", spec.text);
	}

	private com.superorbs.data.VitalsCollector collector() throws Exception
	{
		return (com.superorbs.data.VitalsCollector) get("vitals");
	}

	@Test
	public void equipmentChangesReachTheCollector() throws Exception
	{
		EnumComposition e = mock(EnumComposition.class);
		when(e.getIntValue(anyInt())).thenReturn(-1);
		when(e.getIntValue(ItemID.DRAGON_DAGGER)).thenReturn(250);
		when(client.getEnum(906)).thenReturn(e);
		ItemContainer worn = mock(ItemContainer.class);
		when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx())).thenReturn(new Item(ItemID.DRAGON_DAGGER, 1));
		when(worn.getItems()).thenReturn(new Item[]{new Item(ItemID.DRAGON_DAGGER, 1)});
		p.onBeforeRender(new BeforeRender()); // no container yet
		assertFalse(collector().snapshot().weaponHasSpecial);
		p.onItemContainerChanged(new ItemContainerChanged(InventoryID.WORN, worn));
		p.onBeforeRender(new BeforeRender());
		assertTrue(collector().snapshot().weaponHasSpecial);
	}

	@Test
	public void hitsplatsReachTheCollector() throws Exception
	{
		net.runelite.api.Player me = mock(net.runelite.api.Player.class);
		when(client.getLocalPlayer()).thenReturn(me);
		when(client.getVarpValue(VarPlayerID.POISON)).thenReturn(6);
		p.onGameTick(new GameTick());
		assertFalse(collector().snapshot().poisonExact);
		Hitsplat h = mock(Hitsplat.class);
		when(h.getHitsplatType()).thenReturn(HitsplatID.POISON);
		HitsplatApplied ev = new HitsplatApplied();
		ev.setActor(me);
		ev.setHitsplat(h);
		p.onHitsplatApplied(ev);
		p.onGameTick(new GameTick());
		assertTrue(collector().snapshot().poisonExact);
	}

	@Test
	public void deathsReachTheCollector() throws Exception
	{
		net.runelite.api.Player me = mock(net.runelite.api.Player.class);
		when(client.getLocalPlayer()).thenReturn(me);
		when(client.getVarpValue(VarPlayerID.SA_ENERGY)).thenReturn(500);
		p.onGameTick(new GameTick());
		when(client.getVarpValue(VarPlayerID.SA_ENERGY)).thenReturn(600);
		p.onGameTick(new GameTick());
		assertTrue(collector().snapshot().specRegenExact);
		p.onActorDeath(new ActorDeath(me));
		p.onBeforeRender(new BeforeRender());
		assertFalse("timers reset on our death", collector().snapshot().specRegenExact);
	}

	@Test
	public void rapidHealVarbitReachesTheCollector() throws Exception
	{
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(42);
		for (int i = 0; i < 5; i++)
		{
			p.onGameTick(new GameTick());
		}
		assertEquals(5 / 100.0, collector().snapshot().hpRegenProgress, 1e-9);
		VarbitChanged ev = new VarbitChanged();
		ev.setVarbitId(VarbitID.PRAYER_RAPIDHEAL);
		p.onVarbitChanged(ev);
		p.onBeforeRender(new BeforeRender());
		assertEquals(0.0, collector().snapshot().hpRegenProgress, 1e-9);
	}

	@Test
	public void beforeRenderPublishesAFreshReading() throws Exception
	{
		p.onBeforeRender(new BeforeRender());
		Optional<OrbState> hp = drawn(Orb.HP);
		assertTrue(hp.isPresent());
		assertEquals("42", hp.get().text);
		when(client.getBoostedSkillLevel(Skill.HITPOINTS)).thenReturn(7);
		assertEquals("the overlay reads the snapshot, not the client", "42", drawn(Orb.HP).get().text);
		p.onBeforeRender(new BeforeRender());
		assertEquals("7", drawn(Orb.HP).get().text);
	}

	@Test
	public void gameTicksDriveTheTimers() throws Exception
	{
		when(client.getVarpValue(VarPlayerID.SA_ENERGY)).thenReturn(500);
		p.onGameTick(new GameTick());
		p.onGameTick(new GameTick());
		p.onBeforeRender(new BeforeRender());
		com.superorbs.data.VitalsCollector c = (com.superorbs.data.VitalsCollector) get("vitals");
		assertEquals(2 / 50.0, c.snapshot().specRegenProgress, 1e-9);
		GameStateChanged hop = new GameStateChanged();
		hop.setGameState(GameState.HOPPING);
		p.onGameStateChanged(hop);
		p.onBeforeRender(new BeforeRender());
		assertEquals(0.0, c.snapshot().specRegenProgress, 1e-9);
	}

	@Test
	public void shutDownDropsTheSource() throws Exception
	{
		p.onBeforeRender(new BeforeRender());
		assertTrue(drawn(Orb.HP).isPresent());
		p.shutDown();
		assertFalse(drawn(Orb.HP).isPresent());
		// events after shutdown are harmless
		p.onGameTick(new GameTick());
		p.onBeforeRender(new BeforeRender());
	}

	@Test
	public void aGameTickAndAFrameGiveThePrayerOrbAFlickLine() throws Exception
	{
		set(p, "clock", (java.util.function.LongSupplier) () -> 10_000L);
		when(client.isPrayerActive(net.runelite.api.Prayer.PIETY)).thenReturn(true);
		OrbStateSource src = (OrbStateSource) get("overlaySource");
		p.onBeforeRender(new BeforeRender());
		assertTrue("no tick yet: no line", Double.isNaN(src.state(Orb.PRAYER, 10_300).get().flickLineProgress));
		p.onGameTick(new GameTick());
		p.onBeforeRender(new BeforeRender());
		OrbState s = src.state(Orb.PRAYER, 10_300).get();
		assertFalse("the missing-wiring bug: the line must be fed", Double.isNaN(s.flickLineProgress));
		assertEquals(0.5, s.flickLineProgress, 1e-9);
		assertEquals(1.0, src.state(Orb.PRAYER, 12_000).get().flickLineProgress, 1e-9);
	}

	@Test
	public void theFlickLineFinishesAtTheFirstTickWithoutPrayer() throws Exception
	{
		set(p, "clock", (java.util.function.LongSupplier) () -> 10_000L);
		when(client.isPrayerActive(net.runelite.api.Prayer.PIETY)).thenReturn(true);
		OrbStateSource src = (OrbStateSource) get("overlaySource");
		p.onGameTick(new GameTick());
		when(client.isPrayerActive(net.runelite.api.Prayer.PIETY)).thenReturn(false);
		p.onBeforeRender(new BeforeRender());
		assertFalse("the current sweep remains", Double.isNaN(src.state(Orb.PRAYER, 10_100).get().flickLineProgress));
		p.onGameTick(new GameTick());
		p.onBeforeRender(new BeforeRender());
		assertTrue("tail over", Double.isNaN(src.state(Orb.PRAYER, 10_100).get().flickLineProgress));
	}
}
