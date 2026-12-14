package com.monsterlog;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** One OSRS account's log: what it has killed, removed, and added by hand. Also the export file format. */
class LogData
{
	int version = 1;

	// when this copy was last saved (milliseconds since 1970). Used to tell whether the safety copy on disk is newer
	// than RuneLite's saved settings, for example after RuneLite was closed suddenly. Older logs don't have this.
	long savedAt = 0;

	// monster name -> kill count
	Map<String, Integer> kills = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// monster name -> total GE value of the loot it has dropped for you (gp, priced when it dropped). Older logs don't have this.
	Map<String, Long> loot = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// monster name -> when it first turned green (milliseconds since 1970). Older logs don't have this.
	Map<String, Long> doneAt = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// highest hidden progress level reached. It is never lost. Older logs don't have this.
	int rank = 0;

	// monsters that have already earned a card point (once each, ever). Older logs don't have this.
	Set<String> pointed = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// the trading cards the player owns. Older logs don't have this.
	Set<String> cards = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// the day (days since 1970) of the last card exchange. 0 = never.
	long lastExchangeDay = 0;

	// how many exchanges were used on that day (up to 10 are allowed per day)
	int exchangesToday = 0;

	// the graded cards (a Gem Mint 10 in a case): name -> year drawn and collector number. Older logs don't have this.
	java.util.Map<String, CardBook.Graded> graded = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// how many cards the player has traded in, ever. Older logs don't have this.
	int cardsTraded = 0;

	// how many free starter cards were given (they don't cost points), and whether they have been given yet
	int freeCards = 0;
	boolean starterGiven = false;

	// whether the three random starter cards have been given yet
	boolean randomStarterGiven = false;

	// monsters the player removed on purpose; wiki refreshes never re-add these
	Set<String> hidden = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// monsters the player added by hand
	Set<String> custom = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
}
