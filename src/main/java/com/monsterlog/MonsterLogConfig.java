package com.monsterlog;

import java.awt.Color;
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
		keyName = "markUnlogged",
		name = "Circle unlogged monsters",
		description = "Draw a thin circle on the ground under monsters/NPCs that are on your log but not green logged yet. "
			+ "Green logged monsters show nothing.",
		position = 6
	)
	default boolean markUnlogged()
	{
		return true;
	}

	@ConfigItem(
		keyName = "markColor",
		name = "Circle color",
		description = "The color of the circle under monsters/NPCs you haven't green logged yet.",
		position = 7
	)
	default MarkColor markColor()
	{
		return MarkColor.RED;
	}

	@Range(min = 1, max = 5)
	@ConfigItem(
		keyName = "markBrightness",
		name = "Circle brightness",
		description = "How bright the circle is, from 1 (faintest) to 5 (brightest).",
		position = 8
	)
	default int markBrightness()
	{
		return 3;
	}

	@Range(min = 1, max = 5)
	@ConfigItem(
		keyName = "markThickness",
		name = "Circle thickness",
		description = "How thick the circle's ring is, from 1 (thinnest) to 5 (thickest).",
		position = 9
	)
	default int markThickness()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "markFill",
		name = "Fill circle",
		description = "Also fill in the circle with a very faint shade of its color.",
		position = 10
	)
	default boolean markFill()
	{
		return false;
	}

	@ConfigItem(
		keyName = "downloadList",
		name = "Download monster list",
		description = "When on, checks the OSRS Wiki (oldschool.runescape.wiki) for new monster and NPC names "
			+ "about once a week. The wiki's server can see your IP address. No account, character or game data is sent. "
			+ "When off, only the list saved on your computer and the one bundled with the plugin are used.",
		position = 11
	)
	default boolean downloadList()
	{
		return true;
	}

	@ConfigItem(
		keyName = "downloadCardArt",
		name = "Download card pictures",
		description = "When on, a card's monster picture is downloaded once from the OSRS Wiki (oldschool.runescape.wiki) "
			+ "and saved on your computer. The wiki's server can see your IP address. No account, character or game data is sent. "
			+ "When off, cards show a plain placeholder instead of a picture.",
		position = 12
	)
	default boolean downloadCardArt()
	{
		return true;
	}

	@ConfigItem(
		keyName = "announceCard",
		name = "Card chat message",
		description = "Post a chat message when you get a new card.",
		position = 13
	)
	default boolean announceCard()
	{
		return true;
	}

	@ConfigItem(
		keyName = "rollAnimation",
		name = "Card draw animation",
		description = "Play a short flip animation when you get a new card.",
		position = 14
	)
	default boolean rollAnimation()
	{
		return true;
	}

	@ConfigItem(
		keyName = "drawGreenOnly",
		name = "Draw green logged monsters only",
		description = "Only draw and trade for cards of green logged monsters. Cards you already own stay yours. You can switch this on or off any time.",
		position = 15
	)
	default boolean drawGreenOnly()
	{
		return false;
	}

	/** The colors for the circle under monsters you haven't green logged yet. */
	enum MarkColor
	{
		RED("Red", new Color(220, 45, 45)),
		PURPLE("Purple", new Color(110, 40, 170)),
		BLUE("Blue", new Color(50, 110, 235)),
		GREEN("Green", new Color(50, 185, 70)),
		YELLOW("Yellow", new Color(240, 205, 35)),
		WHITE("White", new Color(240, 240, 240)),
		BLACK("Black", new Color(10, 10, 10));

		private final String label;
		private final Color color;

		MarkColor(String label, Color color)
		{
			this.label = label;
			this.color = color;
		}

		Color getColor()
		{
			return color;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}
}
