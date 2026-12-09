package com.monsterlog;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** One OSRS account's log: what it has killed, removed, and added by hand. Also the export file format. */
class LogData
{
	int version = 1;

	// monster name -> kill count
	Map<String, Integer> kills = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// monster name -> when it first turned green (milliseconds since 1970). Older logs don't have this.
	Map<String, Long> doneAt = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// highest trophy rank reached (0 = Cabbage). A rank is never lost. Older logs don't have this.
	int rank = 0;

	// monsters the player removed on purpose; wiki refreshes never re-add these
	Set<String> hidden = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// monsters the player added by hand
	Set<String> custom = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
}
