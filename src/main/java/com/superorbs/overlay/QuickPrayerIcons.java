/*
 * Copyright (c) 2020, Hydrox6 <ikada@protonmail.ch>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 * Adapted for All-in-One Orbs from Quick Prayer Preview's Prayer enum and QuickPrayerPreviewPlugin (BSD-2): the bit of
 * each prayer in the game's quick-prayer selection, its game sprite, the Deadeye / Mystic Vigour / Zeal swaps and the
 * 32 x 32 icon frame.
 */
package com.superorbs.overlay;

import com.superorbs.render.GameSprites;
import java.awt.image.BufferedImage;
import java.util.*;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarbitID;
import static net.runelite.api.gameval.SpriteID.*;

/** The quick prayers the player has chosen, as the game's own prayer icons (for the prayer orb's hover box). */
public final class QuickPrayerIcons {
	/** Game sprite of each bit of the quick-prayer selection (standard prayer book); -1 = no prayer on that bit. */
	private static final int[] SPRITE_OF_BIT=new int[29];
	static {
		java.util.Arrays.fill(SPRITE_OF_BIT,-1);
		SPRITE_OF_BIT[0]=Prayeron.THICK_SKIN;
		SPRITE_OF_BIT[1]=Prayeron.BURST_OF_STRENGTH;
		SPRITE_OF_BIT[2]=Prayeron.CLARITY_OF_THOUGHT;
		SPRITE_OF_BIT[3]=Prayeron.ROCK_SKIN;
		SPRITE_OF_BIT[4]=Prayeron.SUPERHUMAN_STRENGTH;
		SPRITE_OF_BIT[5]=Prayeron.IMPROVED_REFLEXES;
		SPRITE_OF_BIT[6]=Prayeron.RAPID_RESTORE;
		SPRITE_OF_BIT[7]=Prayeron.RAPID_HEAL;
		SPRITE_OF_BIT[8]=Prayeron.PROTECT_ITEM;
		SPRITE_OF_BIT[9]=Prayeron.STEEL_SKIN;
		SPRITE_OF_BIT[10]=Prayeron.ULTIMATE_STRENGTH;
		SPRITE_OF_BIT[11]=Prayeron.INCREDIBLE_REFLEXES;
		SPRITE_OF_BIT[12]=Prayeron.PROTECT_FROM_MAGIC;
		SPRITE_OF_BIT[13]=Prayeron.PROTECT_FROM_MISSILES;
		SPRITE_OF_BIT[14]=Prayeron.PROTECT_FROM_MELEE;
		SPRITE_OF_BIT[15]=Prayeron.RETRIBUTION;
		SPRITE_OF_BIT[16]=Prayeron.REDEMPTION;
		SPRITE_OF_BIT[17]=Prayeron.SMITE;
		SPRITE_OF_BIT[18]=Prayeron.SHARP_EYE;
		SPRITE_OF_BIT[19]=Prayeron.MYSTIC_WILL;
		SPRITE_OF_BIT[20]=Prayeron.HAWK_EYE;
		SPRITE_OF_BIT[21]=Prayeron.MYSTIC_LORE;
		SPRITE_OF_BIT[22]=Prayeron.EAGLE_EYE;
		SPRITE_OF_BIT[23]=Prayeron.MYSTIC_MIGHT;
		SPRITE_OF_BIT[24]=Prayeron.RIGOUR;
		SPRITE_OF_BIT[25]=Prayeron.CHIVALRY;
		SPRITE_OF_BIT[26]=Prayeron.PIETY;
		SPRITE_OF_BIT[27]=Prayeron.AUGURY;
		SPRITE_OF_BIT[28]=Prayeron.PRESERVE;
	}

	/** Bits whose prayer an unlock replaces (it shares the bit): Eagle Eye, Mystic Might, Piety. */
	private static final int EAGLE_EYE_BIT=22;
	private static final int MYSTIC_MIGHT_BIT=23;
	private static final int PIETY_BIT=26;
	static final int ICON=32;
	private static final int RUINOUS_BOOK=1;
	private final GameSprites sprites;
	/** Framed icons with the art they were framed from: a resource pack swapping the art frames it again. */
	private final Map<Integer,BufferedImage[]> cache=new HashMap<>();
	public QuickPrayerIcons(GameSprites sprites) { this.sprites=sprites; }

	/** Sprite ids of the chosen quick prayers in the game's bit order; unknown bits are left out. */
	static int[] spriteIds(int bits,boolean deadeye,boolean mysticVigour,boolean zeal) {
		int n=0;
		var out=new int[Integer.bitCount(bits)];
		for(int bit=0; bit < SPRITE_OF_BIT.length; bit++) {
			if((bits & (1 << bit))==0 || SPRITE_OF_BIT[bit] < 0) continue;
			int id=SPRITE_OF_BIT[bit];
			if(bit==EAGLE_EYE_BIT && deadeye) { id=Prayeron.DEADEYE; } else if(bit==MYSTIC_MIGHT_BIT && mysticVigour) { id=Prayeron.MYSTIC_VIGOUR; } else if(bit==PIETY_BIT && zeal) id=Prayeron.ZEAL;
			out[n++]=id;
		}
		return java.util.Arrays.copyOf(out,n);
	}

	/**
	 * The chosen quick prayers' sprite ids, read from the game now (client thread). Empty on the Ruinous Powers book
	 * (prayer book 1, as core RuneLite's PrayerReorder reads it): its selection lives elsewhere and is never shown as
	 * standard prayers.
	 */
	/** True on the Ruinous Powers book, whose quick prayers are not shown. */
	public static boolean ruinous(Client client) { return client.getVarbitValue(VarbitID.PRAYERBOOK)==RUINOUS_BOOK; }

	public static int[] chosen(Client client) {
		if(ruinous(client)) return new int[0];
		return spriteIds(client.getVarbitValue(VarbitID.QUICKPRAYER_SELECTED),
			client.getVarbitValue(VarbitID.PRAYER_DEADEYE_UNLOCKED)==1,
			client.getVarbitValue(VarbitID.PRAYER_MYSTIC_VIGOUR_UNLOCKED)==1,
			client.getVarbitValue(VarbitID.PRAYER_ZEAL_UNLOCKED)==1);
	}

	/** The game's icon for this sprite in a 32 x 32 frame, or null while the game has not loaded it (client thread). */
	public BufferedImage icon(int spriteId) {
		var img=sprites==null ? null : sprites.get(spriteId);
		if(img==null) return null;
		var done=cache.get(spriteId);
		if(done!=null && done[0]==img) return done[1];
		var framed=new BufferedImage(ICON,ICON,BufferedImage.TYPE_INT_ARGB);
		var g=framed.createGraphics();
		try { g.drawImage(img,ICON/2-img.getWidth()/2,ICON/2-img.getHeight()/2,null); } finally { g.dispose(); }
		cache.put(spriteId,new BufferedImage[] {img,framed});
		return framed;
	}
}
