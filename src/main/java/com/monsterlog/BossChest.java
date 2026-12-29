package com.monsterlog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarbitID;

/**
 * Bosses whose loot comes from a chest at the end instead of dropping when they die, and which of them the chest's loot
 * goes to. Every chest goes to someone, so all the monsters' loot adds up to the total.
 */
enum BossChest
{
	/** Shared evenly by the brothers you killed. */
	BARROWS(InterfaceID.BARROWS_REWARD, InventoryID.TRAIL_REWARDINV, Share.KILLED,
		new int[]{VarbitID.BARROWS_KILLED_AHRIM, VarbitID.BARROWS_KILLED_DHAROK, VarbitID.BARROWS_KILLED_GUTHAN,
			VarbitID.BARROWS_KILLED_KARIL, VarbitID.BARROWS_KILLED_TORAG, VarbitID.BARROWS_KILLED_VERAC},
		"Ahrim the Blighted", "Dharok the Wretched", "Guthan the Infested", "Karil the Tainted", "Torag the Corrupted",
		"Verac the Defiled"),
	/** Shared evenly by the moons you killed. */
	MOONS_OF_PERIL(InterfaceID.PMOON_REWARD, InventoryID.PMOON_REWARDINV, Share.KILLED,
		new int[]{VarbitID.PMOON_BOSS_BLOOD_DEAD, VarbitID.PMOON_BOSS_BLUE_DEAD, VarbitID.PMOON_BOSS_ECLIPSE_DEAD},
		"Blood Moon", "Blue Moon", "Eclipse Moon"),
	CHAMBERS_OF_XERIC(InterfaceID.RAIDS_REWARDS, InventoryID.RAIDS_REWARDS, Share.LAST, "Great Olm"),
	THEATRE_OF_BLOOD(InterfaceID.TOB_CHESTS, InventoryID.TOB_CHESTS, Share.LAST, "Verzik Vitur"),
	/** Either Warden can be the last one standing. */
	TOMBS_OF_AMASCUT(InterfaceID.TOA_CHESTS, InventoryID.TOA_CHESTS, Share.LAST, "Tumeken's Warden", "Elidinis' Warden"),
	FRACTURED_ARCHIVE(InterfaceID.TFA_CHESTS, InventoryID.TFA_CHESTS, Share.LAST, "Ocellus"),
	/** Always Sol Heredit's, even if you left before reaching him. */
	COLOSSEUM(InterfaceID.COLOSSEUM_REWARD_CHEST_2, InventoryID.COLOSSEUM_REWARDS, Share.LAST, "Sol Heredit");

	private enum Share
	{
		KILLED, LAST
	}

	/** The window that opens with the loot, and the container that holds it. */
	final int window;
	final int container;
	private final Share share;
	final List<String> bosses;
	/** Where the game keeps whether you killed each of the bosses, in the same order. Empty if it doesn't. */
	final int[] killed;

	BossChest(int window, int container, Share share, String... bosses)
	{
		this(window, container, share, new int[0], bosses);
	}

	BossChest(int window, int container, Share share, int[] killed, String... bosses)
	{
		this.window = window;
		this.container = container;
		this.share = share;
		this.killed = killed;
		this.bosses = Collections.unmodifiableList(Arrays.asList(bosses));
	}

	/** The chest that opens this window, or null. */
	static BossChest of(int window)
	{
		for (BossChest chest : values())
		{
			if (chest.window == window)
			{
				return chest;
			}
		}

		return null;
	}

	/** The boss whose kill the game keeps in this varbit, or null. */
	static String killedBoss(int varbit)
	{
		for (BossChest chest : values())
		{
			for (int i = 0; i < chest.killed.length; i++)
			{
				if (chest.killed[i] == varbit)
				{
					return chest.bosses.get(i);
				}
			}
		}

		return null;
	}

	static boolean isChestBoss(String name)
	{
		for (BossChest chest : values())
		{
			if (chest.bosses.contains(name))
			{
				return true;
			}
		}

		return false;
	}

	/** A raid's chest can be opened again, even after leaving. The others hand over their loot once. */
	boolean isRaid()
	{
		return this == CHAMBERS_OF_XERIC || this == THEATRE_OF_BLOOD || this == TOMBS_OF_AMASCUT || this == FRACTURED_ARCHIVE;
	}

	/**
	 * Who gets the loot.
	 *
	 * @param killed the chest bosses you killed since their last chest, oldest first
	 */
	List<String> owners(Collection<String> killed)
	{
		List<String> mine = new ArrayList<>(killed);
		mine.retainAll(bosses);

		// None that the plugin saw, for example because RuneLite was restarted before the chest was opened.
		if (mine.isEmpty())
		{
			return bosses;
		}

		return share == Share.KILLED ? mine : mine.subList(mine.size() - 1, mine.size());
	}
}
