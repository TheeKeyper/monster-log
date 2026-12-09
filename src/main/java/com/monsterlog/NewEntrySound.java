package com.monsterlog;

import net.runelite.api.gameval.SoundEffectID;

/**
 * Sounds the player can pick for a new entry. These are the game's own sound
 * effects (so they follow the in-game sound effect volume).
 */
public enum NewEntrySound
{
	LOW_ALCHEMY("Low Alchemy", SoundEffectID.LOW_ALCHEMY),
	MAGIC_TREE_SHIMMER("Magic tree shimmer", SoundEffectID.MAGIC_TREE_LOOP),
	UNIQUE_DROP("Unique drop", SoundEffectID.SOTN_MUSPAH_UNIQUE_LOOT_02);

	private final String label;
	private final int id;

	NewEntrySound(String label, int id)
	{
		this.label = label;
		this.id = id;
	}

	int getId()
	{
		return id;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
