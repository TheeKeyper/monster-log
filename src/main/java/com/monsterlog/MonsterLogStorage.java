package com.monsterlog;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.Filepath;

/**
 * Saves each OSRS account's log in RuneLite's per-account settings (so it
 * follows RuneLite's profile sync), plus a safety copy on disk that is
 * rewritten after every change. If the settings are ever empty or damaged,
 * the log is restored from that copy.
 */
@Slf4j
@Singleton
public class MonsterLogStorage
{
	private static final String GROUP = "monsterlog";
	private static final String KEY_KILLS = "kills";
	private static final String KEY_HIDDEN = "hidden";
	private static final String KEY_CUSTOM = "custom";
	private static final String KEY_DONE_AT = "doneAt";
	private static final String KEY_RANK = "rank";

	private static final Type KILLS_TYPE = new TypeToken<Map<String, Integer>>()
	{
	}.getType();
	private static final Type TIMES_TYPE = new TypeToken<Map<String, Long>>()
	{
	}.getType();
	private static final Type SET_TYPE = new TypeToken<Set<String>>()
	{
	}.getType();

	private final ConfigManager configManager;
	private final ScheduledExecutorService executor;
	private final Gson gson;
	private Filepath backupDir;
	private final Map<Filepath, String> pendingBackups = new HashMap<>();
	private boolean flushScheduled = false;

	@Inject
	public MonsterLogStorage(ConfigManager configManager, ScheduledExecutorService executor, Gson gson)
	{
		this.configManager = configManager;
		this.executor = executor;
		this.gson = gson;
	}

	/** Sets the plugin's data folder (from Plugin#getPluginDirectory). Call once at startup. */
	void init(Filepath pluginDirectory)
	{
		this.backupDir = pluginDirectory.joinSegment("backups");
	}

	/** True once RuneLite knows which OSRS account is logged in. */
	boolean hasAccount()
	{
		return configManager.getRSProfileKey() != null;
	}

	/** Loads the current account's log, restoring from the safety copy if needed. */
	LogData load()
	{
		LogData data = new LogData();

		String killsJson = get(KEY_KILLS);
		String hiddenJson = get(KEY_HIDDEN);
		String customJson = get(KEY_CUSTOM);

		boolean empty = killsJson == null && hiddenJson == null && customJson == null;
		boolean damaged = false;

		if (killsJson != null)
		{
			try
			{
				Map<String, Integer> loaded = gson.fromJson(killsJson, KILLS_TYPE);
				if (loaded != null)
				{
					for (Map.Entry<String, Integer> entry : loaded.entrySet())
					{
						if (entry.getValue() != null && entry.getValue() > 0)
						{
							data.kills.put(entry.getKey(), entry.getValue());
						}
					}
				}
			}
			catch (JsonParseException e)
			{
				damaged = true;
				stash(KEY_KILLS, killsJson);
			}
		}

		// The first-done dates are a nice extra: if they can't be read, the rest still loads.
		String doneAtJson = get(KEY_DONE_AT);

		if (doneAtJson != null)
		{
			try
			{
				Map<String, Long> loaded = gson.fromJson(doneAtJson, TIMES_TYPE);

				if (loaded != null)
				{
					for (Map.Entry<String, Long> entry : loaded.entrySet())
					{
						if (entry.getValue() != null && entry.getValue() > 0)
						{
							data.doneAt.put(entry.getKey(), entry.getValue());
						}
					}
				}
			}
			catch (JsonParseException e)
			{
				stash(KEY_DONE_AT, doneAtJson);
			}
		}

		// The highest trophy rank. A missing or unreadable value just means the starting rank.
		String rankText = get(KEY_RANK);

		if (rankText != null)
		{
			try
			{
				data.rank = Rank.clamp(Integer.parseInt(rankText.trim()));
			}
			catch (NumberFormatException e)
			{
				stash(KEY_RANK, rankText);
			}
		}

		damaged |= readSet(KEY_HIDDEN, hiddenJson, data.hidden);
		damaged |= readSet(KEY_CUSTOM, customJson, data.custom);

		if (empty || damaged)
		{
			Filepath file = backupFile();
			LogData backup = SafeFiles.readJson(gson, file, LogData.class);

			if (backup != null)
			{
				log.info("Monster Log: restoring from safety copy");
				merge(data, backup);
				save(data);
			}
		}

		return data;
	}

	/** Saves to the account's settings and refreshes the safety copy. */
	void save(LogData data)
	{
		if (!hasAccount())
		{
			return;
		}

		set(KEY_KILLS, gson.toJson(data.kills));
		set(KEY_DONE_AT, gson.toJson(data.doneAt));
		set(KEY_RANK, String.valueOf(Rank.clamp(data.rank)));
		set(KEY_HIDDEN, gson.toJson(data.hidden));
		set(KEY_CUSTOM, gson.toJson(data.custom));

		// The safety copy is written a few seconds later, so a burst of kills
		// causes one disk write instead of many. The path is captured now, so a
		// later account switch can't send it to the wrong file.
		Filepath file = backupFile();
		String json = gson.toJson(data);

		if (file == null)
		{
			return;
		}

		synchronized (pendingBackups)
		{
			pendingBackups.put(file, json);

			if (!flushScheduled)
			{
				flushScheduled = true;
				executor.schedule(() ->
				{
					synchronized (pendingBackups)
					{
						flushScheduled = false;
					}

					flushBackups();
				}, 5, TimeUnit.SECONDS);
			}
		}
	}

	/** Writes any safety copies still waiting. Also called on logout and shutdown. */
	void flushBackups()
	{
		Map<Filepath, String> toWrite;

		synchronized (pendingBackups)
		{
			toWrite = new HashMap<>(pendingBackups);
			pendingBackups.clear();
		}

		for (Map.Entry<Filepath, String> entry : toWrite.entrySet())
		{
			try
			{
				SafeFiles.writeAtomically(gson, entry.getKey(), entry.getValue());
			}
			catch (IOException e)
			{
				log.warn("Monster Log: could not write safety copy", e);
			}
		}
	}

	void export(Filepath file, LogData data) throws IOException
	{
		file.write(gson.toJson(data));
	}

	LogData readExport(Filepath file) throws IOException
	{
		LogData data;

		try (Reader reader = file.openBufferedReader())
		{
			data = gson.fromJson(reader, LogData.class);
		}

		if (data == null)
		{
			throw new JsonParseException("The file is empty");
		}

		return data;
	}

	/** Merges "from" into "into": higher kill count wins, additions are kept, nothing is removed. */
	static void merge(LogData into, LogData from)
	{
		if (from.kills != null)
		{
			for (Map.Entry<String, Integer> entry : from.kills.entrySet())
			{
				if (entry.getValue() != null && entry.getValue() > 0)
				{
					into.kills.merge(entry.getKey(), entry.getValue(), Math::max);
				}
			}
		}

		// A trophy rank is never lost: the higher one wins.
		into.rank = Rank.clamp(Math.max(into.rank, from.rank));

		// The earlier date wins.
		if (from.doneAt != null)
		{
			for (Map.Entry<String, Long> entry : from.doneAt.entrySet())
			{
				if (entry.getValue() != null && entry.getValue() > 0)
				{
					into.doneAt.merge(entry.getKey(), entry.getValue(), Math::min);
				}
			}
		}

		if (from.custom != null)
		{
			into.custom.addAll(from.custom);
		}

		if (from.hidden != null)
		{
			for (String name : from.hidden)
			{
				if (!into.kills.containsKey(name) && !into.custom.contains(name))
				{
					into.hidden.add(name);
				}
			}
		}
	}

	private boolean readSet(String key, String json, Set<String> into)
	{
		if (json == null)
		{
			return false;
		}

		try
		{
			Set<String> loaded = gson.fromJson(json, SET_TYPE);
			if (loaded != null)
			{
				into.addAll(loaded);
			}
			return false;
		}
		catch (JsonParseException e)
		{
			stash(key, json);
			return true;
		}
	}

	/** Keeps a copy of unreadable settings so nothing is silently thrown away. */
	private void stash(String key, String raw)
	{
		log.warn("Monster Log: setting '{}' was unreadable; kept a copy", key);
		set(key + ".unreadable", raw);
	}

	private Filepath backupFile()
	{
		String key = configManager.getRSProfileKey();

		if (key == null || backupDir == null)
		{
			return null;
		}

		try
		{
			return backupDir.joinSegment(key.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
		}
		catch (IllegalArgumentException e)
		{
			// Filepath refuses some names (e.g. Windows reserved ones).
			log.warn("Monster Log: could not name a safety copy for this account", e);
			return null;
		}
	}

	private String get(String key)
	{
		return configManager.getRSProfileConfiguration(GROUP, key);
	}

	private void set(String key, String value)
	{
		configManager.setRSProfileConfiguration(GROUP, key, value);
	}
}
