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

	// monsters that have already earned a card point (once each, ever). Older logs don't have this.
	Set<String> pointed = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// the cards the player owns. Older logs don't have this.
	Set<String> cards = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// the graded cards (a Gem Mint 10 in a case): name -> year graded and collector number. Older logs don't have this.
	Map<String, CardBook.Graded> graded = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// cards that were graded for free. Null in logs from before points paid for grading: all their grades were free.
	Set<String> freeGrades = null;

	// whether the starter cards have been given yet
	boolean starterGiven = false;

	// impling name -> how many jars with one inside the player has caught and not looted yet. Older logs don't have this.
	Map<String, Integer> jars = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// monster name -> how many times it has killed the player. Older logs don't have this.
	Map<String, Integer> deaths = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// deaths that couldn't be put on a monster (shown as Unknown). Older logs don't have this.
	int unknownDeaths = 0;

	// monsters the player removed on purpose; wiki refreshes never re-add these
	Set<String> hidden = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// monsters the player added by hand
	Set<String> custom = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
}
