package com.monsterlog;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup("monsterlog")
public interface MonsterLogConfig extends Config
{
	@ConfigItem(
		keyName = "showBanner",
		name = "Show banner",
		description = "Show a banner on screen with the monster's name the first time you log it",
		position = 1
	)
	default boolean showBanner()
	{
		return true;
	}

	@Range(min = 2, max = 10)
	@Units(Units.SECONDS)
	@ConfigItem(
		keyName = "bannerSeconds",
		name = "Banner duration",
		description = "How long each banner stays on screen",
		position = 2
	)
	default int bannerSeconds()
	{
		return 6;
	}

	@ConfigItem(
		keyName = "announceNewKill",
		name = "Chat message",
		description = "Also send a chat message the first time you kill a new type of monster",
		position = 3
	)
	default boolean announceNewKill()
	{
		return true;
	}

	@ConfigItem(
		keyName = "playSound",
		name = "Play sound",
		description = "Play a sound the first time you log a monster. Uses the game's sound effect volume.",
		position = 4
	)
	default boolean playSound()
	{
		return true;
	}

	@ConfigItem(
		keyName = "soundChoice",
		name = "Sound",
		description = "Which sound to play. Picking one plays a preview.",
		position = 5
	)
	default NewEntrySound soundChoice()
	{
		return NewEntrySound.UNIQUE_DROP;
	}

	@ConfigItem(
		keyName = "showRankBanner",
		name = "Rank banner",
		description = "Show a banner with the trophy when you earn a new rank. "
			+ "Uses the banner time and the sound settings above.",
		position = 6
	)
	default boolean showRankBanner()
	{
		return true;
	}

	@ConfigItem(
		keyName = "announceRank",
		name = "Rank chat message",
		description = "Also send a chat message when you earn a new rank",
		position = 7
	)
	default boolean announceRank()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showRankTrophy",
		name = "Show rank trophy in panel",
		description = "Show your current rank trophy in the top right of the Monster Log panel. "
			+ "Your ranks are still earned when this is off, and the Trophy case button still works.",
		position = 8
	)
	default boolean showRankTrophy()
	{
		return true;
	}

	@ConfigItem(
		keyName = "downloadList",
		name = "Download monster list",
		description = "When on, checks the OSRS Wiki (oldschool.runescape.wiki) for new monster and NPC names "
			+ "about once a week. The wiki's server can see your IP address. No account, character or game data is sent. "
			+ "When off, only the list saved on your computer and the one bundled with the plugin are used.",
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers",
		position = 9
	)
	default boolean downloadList()
	{
		return false;
	}
}
