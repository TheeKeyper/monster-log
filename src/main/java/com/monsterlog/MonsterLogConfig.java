package com.monsterlog;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

@ConfigGroup("monsterlog")
public interface MonsterLogConfig extends Config
{
	@ConfigItem(
		keyName = "downloadList",
		name = "Download updated monster list",
		description = "When on, checks the OSRS Wiki (oldschool.runescape.wiki) for new monster and NPC names "
			+ "about once a week. The wiki's server can see your IP address. No account, character or game data is sent. "
			+ "When off, only the list saved on your computer and the one bundled with the plugin are used.",
		position = 1
	)
	default boolean downloadList()
	{
		return true;
	}

	@ConfigSection(
		name = "Notifications",
		description = "The banner, chat message and sound for a new entry",
		position = 2
	)
	String notificationsSection = "notifications";

	@ConfigItem(
		keyName = "showBanner",
		name = "Show banner",
		description = "Show a banner on screen with the monster's name the first time you log it",
		position = 1,
		section = notificationsSection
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
		position = 2,
		section = notificationsSection
	)
	default int bannerSeconds()
	{
		return 6;
	}

	@ConfigItem(
		keyName = "announceNewKill",
		name = "Chat message",
		description = "Also send a chat message the first time you kill a new type of monster",
		position = 3,
		section = notificationsSection
	)
	default boolean announceNewKill()
	{
		return true;
	}

	@ConfigItem(
		keyName = "playSound",
		name = "Play sound",
		description = "Play a sound the first time you log a monster. Uses the game's sound effect volume.",
		position = 4,
		section = notificationsSection
	)
	default boolean playSound()
	{
		return true;
	}

	@ConfigItem(
		keyName = "soundChoice",
		name = "Sound",
		description = "Which sound to play. Picking one plays a preview.",
		position = 5,
		section = notificationsSection
	)
	default NewEntrySound soundChoice()
	{
		return NewEntrySound.UNIQUE_DROP;
	}

	@ConfigSection(
		name = "Ground markers",
		description = "The circles under monsters/NPCs you haven't green logged yet",
		position = 3
	)
	String groundMarkersSection = "groundMarkers";

	@ConfigItem(
		keyName = "markUnlogged",
		name = "Circle unlogged monsters",
		description = "Draw a thin circle on the ground under monsters/NPCs that are on your log but not green logged yet. "
			+ "Green logged monsters show nothing.",
		position = 1,
		section = groundMarkersSection
	)
	default boolean markUnlogged()
	{
		return true;
	}

	@ConfigItem(
		keyName = "markColor",
		name = "Circle color",
		description = "The color of the circle under monsters/NPCs you haven't green logged yet.",
		position = 2,
		section = groundMarkersSection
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
		position = 3,
		section = groundMarkersSection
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
		position = 4,
		section = groundMarkersSection
	)
	default int markThickness()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "markFill",
		name = "Fill circle",
		description = "Also fill in the circle with a very faint shade of its color.",
		position = 5,
		section = groundMarkersSection
	)
	default boolean markFill()
	{
		return false;
	}

	@ConfigSection(
		name = "Card collection",
		description = "Your cards and Death's Card Collection",
		position = 4
	)
	String tradingCardsSection = "tradingCards";

	@ConfigItem(
		keyName = "showCards",
		name = "Show card collection",
		description = "Shows the Cards button, the card book and other card info. "
			+ "When off, you still earn cards and points, and they stay saved.",
		position = 1,
		section = tradingCardsSection
	)
	default boolean showCards()
	{
		return true;
	}

	@ConfigItem(
		keyName = "downloadCardArt",
		name = "Download card pictures",
		description = "When on, a card's monster picture is downloaded once from the OSRS Wiki (oldschool.runescape.wiki) "
			+ "and saved on your computer. The same picture shows in Death's Monster Log once you have logged that monster. "
			+ "The wiki's server can see your IP address. No account, character or game data is sent. "
			+ "When off, cards show a plain placeholder instead of a picture.",
		position = 2,
		section = tradingCardsSection
	)
	default boolean downloadCardArt()
	{
		return true;
	}

	@ConfigItem(
		keyName = "rollAnimation",
		name = "Card grading animation",
		description = "Play a short animation when you grade a card.",
		position = 3,
		section = tradingCardsSection
	)
	default boolean rollAnimation()
	{
		return true;
	}

	@ConfigSection(
		name = "Postcards from Death",
		description = "Death's postcards",
		position = 5
	)
	String postcardsSection = "postcards";

	@ConfigItem(
		keyName = "showPostcards",
		name = "Show Postcards from Death",
		description = "Shows Death's Postcards in the More... menu. When off, new postcards are still saved for you.",
		position = 1,
		section = postcardsSection
	)
	default boolean showPostcards()
	{
		return true;
	}

	@ConfigSection(
		name = "Deaths",
		description = "How many times you've died, and what killed you",
		position = 6
	)
	String deathsSection = "deaths";

	@ConfigItem(
		keyName = "showDeaths",
		name = "Show deaths",
		description = "Shows your deaths, and what killed you, in the side panel, the Overview, Death's Monster Log and the tracker. "
			+ "Deaths are still counted while this is off.",
		position = 1,
		section = deathsSection
	)
	default boolean showDeaths()
	{
		return true;
	}

	@ConfigSection(
		name = "On-screen tracker",
		description = "The line on the game screen with your progress, kills, loot and deaths",
		position = 7
	)
	String trackerSection = "tracker";

	@ConfigItem(
		keyName = "showTracker",
		name = "Show on-screen tracker",
		description = "Shows a line above the chat box with your progress, total kills, loot value and deaths. "
			+ "Hold Alt and drag it to move it.",
		position = 1,
		section = trackerSection
	)
	default boolean showTracker()
	{
		return true;
	}

	@ConfigItem(
		keyName = "skipBookOpening",
		name = "Skip Monster Log book opening",
		description = "Set by the Skip book opening box in Death's Monster Log.",
		hidden = true
	)
	default boolean skipBookOpening()
	{
		return false;
	}

	@ConfigItem(
		keyName = "skipCardOpening",
		name = "Skip Card Collection book opening",
		description = "Set by the Skip book opening box in Death's Card Collection.",
		hidden = true
	)
	default boolean skipCardOpening()
	{
		return false;
	}

	@ConfigItem(
		keyName = "boxKills",
		name = "Show kills in boxes",
		description = "Set by the Show in boxes tick boxes in Death's Monster Log.",
		hidden = true
	)
	default boolean boxKills()
	{
		return true;
	}

	@ConfigItem(
		keyName = "boxLoot",
		name = "Show loot in boxes",
		description = "Set by the Show in boxes tick boxes in Death's Monster Log.",
		hidden = true
	)
	default boolean boxLoot()
	{
		return true;
	}

	@ConfigItem(
		keyName = "boxDeaths",
		name = "Show deaths in boxes",
		description = "Set by the Show in boxes tick boxes in Death's Monster Log.",
		hidden = true
	)
	default boolean boxDeaths()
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
