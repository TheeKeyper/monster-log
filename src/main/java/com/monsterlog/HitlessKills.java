package com.monsterlog;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import net.runelite.api.Client;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.NPC;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;

/**
 * Monsters you can kill without a hit of yours showing: most of the Penance in Barbarian Assault, and two that only die to
 * a quest item. Works out which of those kills are yours. Client thread only.
 */
class HitlessKills
{
	static final String QUEEN = "Penance Queen";
	static final String HEALER = "Penance Healer";
	static final String SHAMAN = "Ogre shaman";
	static final String VIYELDI = "Viyeldi";

	// "Poisoned worms -> Penance Healer"
	private static final Pattern FEED = Pattern.compile("Poisoned \\w+ -> " + HEALER + ".*", Pattern.CASE_INSENSITIVE);
	private static final Pattern HEALERS_DEAD = Pattern.compile("All of the Penance .*Healers.* have been killed!");
	private static final String NEW_WAVE = "---- Wave:";
	// The same text RuneLite's own Barbarian Assault plugin looks for: it's only there when the queen was killed.
	private static final String QUEEN_REWARD = "<br>5";
	// How long an item can take to do its work, for one you still have to walk up with.
	private static final int ITEM_TICKS = 50;

	// The healers your food reached, and the one it's on its way to. By index, which stays the same when one walks out of
	// view and comes back.
	private final Set<Integer> fed = new HashSet<>();
	private int feeding = -1;
	private int foodLeft;
	// Until when an ogre shaman that's destroyed is yours.
	private int shamanUntil = -1;
	// Until when a glowing dagger can be the dark one you just had.
	private int daggerUntil = -1;
	private boolean hadGlowingDagger;

	/** Forgets it all, for logging out or turning the plugin off. */
	void clear()
	{
		forgetHealers();
		shamanUntil = -1;
		daggerUntil = -1;
		hadGlowingDagger = false;
	}

	private void forgetHealers()
	{
		fed.clear();
		feeding = -1;
	}

	/** Remembers an item you use on a healer or a shaman. */
	void clicked(Client client, MenuOptionClicked event)
	{
		NPC npc = event.getMenuEntry().getNpc();

		if (npc == null || event.getMenuAction() != MenuAction.WIDGET_TARGET_ON_NPC)
		{
			return;
		}

		String target = NameUtil.normalize(event.getMenuTarget());

		if (isHealer(npc) && FEED.matcher(target).matches())
		{
			feeding = npc.getIndex();
			foodLeft = foodCarried(client);
		}
		else if (target.contains("-> " + SHAMAN))
		{
			shamanUntil = client.getTickCount() + ITEM_TICKS;
		}
	}

	/** Your inventory or what you wear changed. Returns whether that means you killed Viyeldi. */
	boolean itemsChanged(Client client)
	{
		if (feeding >= 0)
		{
			int left = foodCarried(client);

			// It ate your food. A click alone isn't enough, since you can still walk away.
			if (left < foodLeft)
			{
				fed.add(feeding);
				feeding = -1;
			}

			foodLeft = left;
		}

		int now = client.getTickCount();

		if (carries(client, ItemID.DEATHDAGGER))
		{
			daggerUntil = Integer.MAX_VALUE;
		}
		else if (daggerUntil == Integer.MAX_VALUE)
		{
			daggerUntil = now + ITEM_TICKS;
		}

		// The dark dagger only turns into the glowing one when it kills him.
		boolean glowing = carries(client, ItemID.DEATHDAGGERDONE);
		boolean killed = glowing && !hadGlowingDagger && now <= daggerUntil;
		hadGlowingDagger = glowing;
		return killed;
	}

	/** How many of the healers you fed are dead according to a game message, without the ones you saw die. */
	int healersKilled(String message)
	{
		if (message.startsWith(NEW_WAVE))
		{
			forgetHealers();
			return 0;
		}

		if (fed.isEmpty() || !HEALERS_DEAD.matcher(message).matches())
		{
			return 0;
		}

		int killed = fed.size();
		forgetHealers();
		return killed;
	}

	/** Whether this healer died from your food. Forgets it, because the next one can get the same index. */
	boolean poisoned(NPC npc)
	{
		return isHealer(npc) && fed.remove(npc.getIndex());
	}

	/** The whole team makes the eggs that kill the queen, and only the team can see her die. */
	static boolean isQueen(NPC npc)
	{
		return npc.getId() == NpcID.BARBASSAULT_PEN_QUEEN_NEW;
	}

	/** Whether the window at the end of a wave says you killed the queen, in case you were too far away to see it. */
	static boolean queenKilled(Client client)
	{
		Widget reward = client.getWidget(InterfaceID.BarbassaultWavecomplete.BARBASSAULT_COMPL_QUEENREWARDS);
		return reward != null && reward.getText() != null && reward.getText().contains(QUEEN_REWARD);
	}

	/** Whether a runner is dying while you're the Defender, whose traps kill them. Their health bar doesn't run out. */
	static boolean trapped(Client client, NPC npc)
	{
		if (npc.getId() < NpcID.BARBASSAULT_PEN_RUNNER_LV1 || npc.getId() > NpcID.BARBASSAULT_PEN_RUNNER_LV9
			|| npc.getAnimation() != AnimationID.BARBASSAULT_PENANCE_RUNNER_DEATH)
		{
			return false;
		}

		Widget defender = client.getWidget(InterfaceID.BarbassaultOverDef.UNIVERSE);
		return defender != null && !defender.isHidden();
	}

	/** Whether you just used something on an ogre shaman. If it dies, the game marks it as destroyed (see isShaman). */
	boolean usedOnShaman(Client client)
	{
		return client.getTickCount() <= shamanUntil;
	}

	/** Whether this is the game's mark for one of the six ogre shamans. */
	static boolean isShaman(int varbit)
	{
		switch (varbit)
		{
			case VarbitID.WATCHTOWER_SHAMAN_1:
			case VarbitID.WATCHTOWER_SHAMAN_2:
			case VarbitID.WATCHTOWER_SHAMAN_3:
			case VarbitID.WATCHTOWER_SHAMAN_4:
			case VarbitID.WATCHTOWER_SHAMAN_5:
			case VarbitID.WATCHTOWER_SHAMAN_6:
				return true;
			default:
				return false;
		}
	}

	private static boolean isHealer(NPC npc)
	{
		return npc.getId() >= NpcID.BARBASSAULT_PEN_HEALER_LV1 && npc.getId() <= NpcID.BARBASSAULT_PEN_HEALER_LV9;
	}

	private static int foodCarried(Client client)
	{
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		return inventory == null ? 0 : inventory.count(ItemID.BARBASSAULT_POISION_01)
			+ inventory.count(ItemID.BARBASSAULT_POISION_02) + inventory.count(ItemID.BARBASSAULT_POISION_03);
	}

	private static boolean carries(Client client, int itemId)
	{
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		ItemContainer worn = client.getItemContainer(InventoryID.WORN);
		return (inventory != null && inventory.contains(itemId)) || (worn != null && worn.contains(itemId));
	}
}
