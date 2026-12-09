package com.monsterlog;

import com.google.gson.JsonParseException;
import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.NpcDespawned;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.ImageUtil;

@Slf4j
@PluginDescriptor(
	name = "Monster Log",
	internalName = "monster-log",
	description = "Checklist of every monster and NPC in the game - turns green as you kill each one",
	tags = {"kill", "count", "collection", "log", "npc", "monster", "boss", "bestiary"}
)
public class MonsterLogPlugin extends Plugin
{
	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private MonsterLogConfig config;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private MonsterLogOverlay overlay;

	@Inject
	private MonsterListService monsterListService;

	@Inject
	private MonsterLogStorage storage;

	@Inject
	private ScheduledExecutorService executor;

	// Everything below is only touched on the Swing thread once the plugin is running.

	// Names from the starter list bundled with the plugin and from the wiki. Shared by all accounts, only ever grows.
	private final Set<String> knownNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// The current OSRS account's data.
	private final Map<String, Integer> killCounts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// When each monster first turned green (for the "20 most recent" sort).
	private final Map<String, Long> doneAt = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	// The highest trophy rank this account has reached. A rank is never lost.
	private int rankReached = 0;
	// Set when the last refresh earned a new rank; only kills and hand-marked monsters announce it.
	private int rankJustEarned = -1;
	private final Set<String> custom = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
	private final Set<String> hidden = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// What the panel lists: wiki names plus your additions, minus what you removed.
	private final TreeSet<String> masterList = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// NPCs you've hit. Only these count as your kills. Client thread only.
	private final Set<NPC> damagedByMe = new HashSet<>();

	private ScheduledFuture<?> dueCheckFuture;

	private boolean loggedIn = false;
	private volatile boolean refreshInProgress = false;

	private MonsterLogPanel panel;
	private NavigationButton navButton;

	@Provides
	MonsterLogConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(MonsterLogConfig.class);
	}

	@Override
	protected void startUp() throws IOException
	{
		Filepath dataDirectory = getPluginDirectory();
		storage.init(dataDirectory);
		monsterListService.init(dataDirectory);

		knownNames.addAll(monsterListService.loadCached());

		// The starter list bundled with the plugin is added every time, so a newer one
		// reaches existing players too. It only adds; removed entries stay removed.
		knownNames.addAll(monsterListService.loadSnapshot());

		panel = new MonsterLogPanel(this);
		panel.setRankVisible(config.showRankTrophy());

		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "monsterlog_icon.png");

		navButton = NavigationButton.builder()
			.tooltip("Monster Log")
			.icon(icon)
			.priority(6)
			.panel(panel)
			.build();

		clientToolbar.addNavigation(navButton);
		overlayManager.add(overlay);

		loadAccount();

		if (knownNames.isEmpty() || monsterListService.isRefreshDue())
		{
			refreshMasterList(false);
		}

		// If RuneLite stays open for days, keep checking whether a refresh is due.
		dueCheckFuture = executor.scheduleWithFixedDelay(() ->
		{
			if (monsterListService.isRefreshDue())
			{
				SwingUtilities.invokeLater(() -> refreshMasterList(false));
			}
		}, 6, 6, TimeUnit.HOURS);
	}

	@Override
	protected void shutDown()
	{
		if (dueCheckFuture != null)
		{
			dueCheckFuture.cancel(false);
		}

		damagedByMe.clear();
		storage.flushBackups();
		clientToolbar.removeNavigation(navButton);
		overlayManager.remove(overlay);
		overlay.clear();

		if (panel != null)
		{
			SwingUtilities.invokeLater(panel::closeWindows);
		}

		panel = null;
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		SwingUtilities.invokeLater(this::loadAccount);
	}

	// A monster only counts as your kill if you hit it at least once, so
	// other players' kills in view don't turn entries green.
	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		if (event.getActor() instanceof NPC && event.getHitsplat().isMine())
		{
			damagedByMe.add((NPC) event.getActor());
			log.debug("Monster Log: my hit on {}", ((NPC) event.getActor()).getName());
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		damagedByMe.remove(event.getNpc());
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();

		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			damagedByMe.clear();
			executor.execute(storage::flushBackups);
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath actorDeath)
	{
		Actor actor = actorDeath.getActor();

		if (!(actor instanceof NPC))
		{
			return;
		}

		NPC npc = (NPC) actor;

		// Not one you hit: someone else's kill.
		boolean mine = damagedByMe.remove(npc);
		log.debug("Monster Log: {} died, hit by me = {}", npc.getName(), mine);

		if (!mine)
		{
			return;
		}

		String name = NameUtil.normalize(npc.getName());

		if (name == null || name.isEmpty() || name.equals("null"))
		{
			return;
		}

		// Hand off to the Swing thread so all list state lives in one place.
		SwingUtilities.invokeLater(() -> recordKill(name));
	}

	// Picking a sound in the settings plays a preview of it.
	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!"monsterlog".equals(event.getGroup()))
		{
			return;
		}

		String key = event.getKey();

		if (config.playSound() && "soundChoice".equals(key))
		{
			playNewEntrySound();
		}

		if ("showRankTrophy".equals(key))
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null)
				{
					panel.setRankVisible(config.showRankTrophy());
				}
			});
		}

		if ("downloadList".equals(key))
		{
			SwingUtilities.invokeLater(() -> refreshMasterList(false));
		}
	}

	private void playNewEntrySound()
	{
		int id = config.soundChoice().getId();

		clientThread.invokeLater(() -> client.playSoundEffect(id));
	}

	/** Switches the panel to whichever OSRS account is logged in. */
	private void loadAccount()
	{
		killCounts.clear();
		doneAt.clear();
		custom.clear();
		hidden.clear();
		rankReached = 0;

		loggedIn = storage.hasAccount();

		if (loggedIn)
		{
			LogData data = normalized(storage.load());
			killCounts.putAll(data.kills);
			doneAt.putAll(data.doneAt);
			custom.addAll(data.custom);
			hidden.addAll(data.hidden);
			rankReached = data.rank;
		}

		rebuildMaster();

		if (panel != null)
		{
			panel.setLoggedIn(loggedIn);
		}

		refreshPanel();
	}

	/**
	 * The game and the wiki can spell a name with different capital letters
	 * ("Giant spider" vs "Giant Spider"). Use the spelling already in the list
	 * so the kill lands on the right entry.
	 */
	private String canonical(String name)
	{
		if (killCounts.containsKey(name))
		{
			return name;
		}

		// masterList ignores capitals, so ceiling() returns the stored spelling.
		String stored = masterList.ceiling(name);

		if (stored != null && stored.equalsIgnoreCase(name))
		{
			return stored;
		}

		for (String existing : killCounts.keySet())
		{
			if (existing.equalsIgnoreCase(name))
			{
				return existing;
			}
		}

		// A removed monster is not in masterList, but its spelling is still known.
		for (String existing : knownNames)
		{
			if (existing.equalsIgnoreCase(name))
			{
				return existing;
			}
		}

		for (String existing : custom)
		{
			if (existing.equalsIgnoreCase(name))
			{
				return existing;
			}
		}

		return name;
	}

	private void recordKill(String rawName)
	{
		if (!loggedIn)
		{
			loadAccount();

			if (!loggedIn)
			{
				return;
			}
		}

		String name = canonical(rawName);
		boolean isNewEntry = !killCounts.containsKey(name);
		killCounts.merge(name, 1, Integer::sum);
		rankJustEarned = -1;

		if (isNewEntry)
		{
			doneAt.put(name, System.currentTimeMillis());
		}

		log.debug("Monster Log: recorded {} - count is now {}", name, killCounts.get(name));

		// Killing something you'd removed brings it back.
		unhide(name);
		rebuildMaster();

		// Redraw first so a problem while saving can never leave the list stale.
		refreshPanel();

		try
		{
			persist();
		}
		catch (RuntimeException e)
		{
			log.warn("Monster Log: could not save after a kill", e);
		}

		if (isNewEntry && config.showBanner())
		{
			overlay.show(name);
		}

		if (isNewEntry && config.playSound())
		{
			playNewEntrySound();
		}

		if (isNewEntry && config.announceNewKill())
		{
			String message = new ChatMessageBuilder()
				.append("Monster Log: new entry added - ")
				.append(name)
				.build();

			clientThread.invokeLater(() -> chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(message)
				.build()));
		}

		announceRankUp();
	}

	// ---- Manual edits (called from the panel on the Swing thread) ----

	/** Adds a monster or NPC by hand, or restores one you removed earlier. */
	public void addMonster(String name)
	{
		name = NameUtil.normalize(name);

		if (name.isEmpty() || !loggedIn)
		{
			return;
		}

		unhide(name);
		custom.add(name);

		rebuildMaster();
		persist();
		refreshPanel();
	}

	/** True when you added this monster by hand (it is not on the starter list or the wiki list). */
	public boolean isCustom(String name)
	{
		return custom.contains(name);
	}

	/** Removes a monster (and its kills) for good. Refreshes won't bring it back. */
	public void removeMonster(String name)
	{
		if (!loggedIn)
		{
			return;
		}

		custom.remove(name);
		killCounts.remove(name);
		doneAt.remove(name);
		hidden.add(name);

		rebuildMaster();
		persist();
		refreshPanel();
	}

	/** Sets a kill count by hand. Zero or less marks it as not done. */
	public void setKillCount(String name, int count)
	{
		if (!loggedIn)
		{
			return;
		}

		boolean wasGreen = killCounts.containsKey(name);
		boolean nowGreen = count > 0;

		if (nowGreen)
		{
			killCounts.put(name, count);

			if (!wasGreen)
			{
				doneAt.put(name, System.currentTimeMillis());
			}
		}
		else
		{
			killCounts.remove(name);
			doneAt.remove(name);
		}

		rankJustEarned = -1;

		// Turned from red to green by hand: the normal banner and sound, like a new kill.
		if (!wasGreen && nowGreen)
		{
			if (config.showBanner())
			{
				overlay.show(name);
			}

			if (config.playSound())
			{
				playNewEntrySound();
			}
		}

		persist();
		refreshPanel();

		// A rank earned by marking a monster done gets the same banner as one earned by a kill.
		if (!wasGreen && nowGreen)
		{
			announceRankUp();
		}
	}

	/** Writes the current account's log to a file the player chose. */
	public void exportLog(Filepath file) throws IOException
	{
		storage.export(file, snapshot());
	}

	/** Merges a log file into the current account. Nothing is removed; higher kill counts win. */
	public void importLog(Filepath file) throws IOException, JsonParseException
	{
		if (!loggedIn)
		{
			return;
		}

		LogData imported = normalized(storage.readExport(file));
		LogData merged = snapshot();
		MonsterLogStorage.merge(merged, imported);

		killCounts.clear();
		killCounts.putAll(merged.kills);
		doneAt.clear();
		doneAt.putAll(merged.doneAt);
		custom.clear();
		custom.addAll(merged.custom);
		hidden.clear();
		hidden.addAll(merged.hidden);
		rankReached = merged.rank;

		rebuildMaster();
		persist();
		refreshPanel();
	}

	/** The Refresh list and Retry buttons: checks every source now. */
	public void refreshMasterList()
	{
		refreshMasterList(true);
	}

	/**
	 * Checks the wiki in the background and MERGES any
	 * new names into the saved list. Nothing is ever removed by a refresh.
	 * With force false, only sources that are due are checked.
	 */
	private void refreshMasterList(boolean force)
	{
		if (refreshInProgress)
		{
			return;
		}

		// The player can turn all downloads off in the settings.
		if (!config.downloadList())
		{
			if (panel != null)
			{
				panel.setDownloadsOff(true);
			}

			return;
		}

		if (panel != null)
		{
			panel.setDownloadsOff(false);
		}

		refreshInProgress = true;

		if (panel != null)
		{
			panel.setRefreshing(true);
		}

		Set<String> known = new LinkedHashSet<>(knownNames);

		executor.execute(() ->
		{
			MonsterListService.RefreshOutcome outcome;

			try
			{
				outcome = monsterListService.refresh(known, force);
			}
			catch (RuntimeException e)
			{
				log.warn("Monster Log: refresh failed", e);
				outcome = new MonsterListService.RefreshOutcome(known, true, false);
			}

			MonsterListService.RefreshOutcome result = outcome;

			SwingUtilities.invokeLater(() ->
			{
				if (result.succeeded)
				{
					knownNames.addAll(result.names);
					rebuildMaster();
				}

				refreshInProgress = false;

				if (panel != null)
				{
					panel.setRefreshing(false);
					panel.setListProblem(result.attempted && !result.succeeded, knownNames.isEmpty());
				}

				refreshPanel();
			});
		});
	}

	private void rebuildMaster()
	{
		// Removed monsters stay removed whatever a refresh brings in, and
		// whatever capital letters a source uses for the name.
		Set<String> removed = new HashSet<>();

		for (String name : hidden)
		{
			removed.add(name.toLowerCase(Locale.ROOT));
		}

		masterList.clear();

		for (String name : knownNames)
		{
			if (!removed.contains(name.toLowerCase(Locale.ROOT)))
			{
				masterList.add(name);
			}
		}

		for (String name : custom)
		{
			if (!removed.contains(name.toLowerCase(Locale.ROOT)))
			{
				masterList.add(name);
			}
		}

		// A monster you have kills for is a trophy: it stays on the list even
		// if a later update leaves it off (for example, the game removed it).
		for (String name : killCounts.keySet())
		{
			if (!removed.contains(name.toLowerCase(Locale.ROOT)))
			{
				masterList.add(name);
			}
		}
	}

	/** Takes a name off the removed list, ignoring capital letters. */
	private void unhide(String name)
	{
		hidden.removeIf(existing -> existing.equalsIgnoreCase(name));
	}

	/** Cleans up the names in a log, merging entries that only differed by tags, spaces or quote style. */
	private static LogData normalized(LogData in)
	{
		LogData out = new LogData();
		out.rank = Rank.clamp(in.rank);

		if (in.doneAt != null)
		{
			for (Map.Entry<String, Long> entry : in.doneAt.entrySet())
			{
				String name = NameUtil.normalize(entry.getKey());

				if (!name.isEmpty() && entry.getValue() != null && entry.getValue() > 0)
				{
					out.doneAt.merge(name, entry.getValue(), Math::min);
				}
			}
		}

		if (in.kills != null)
		{
			for (Map.Entry<String, Integer> entry : in.kills.entrySet())
			{
				String name = NameUtil.normalize(entry.getKey());

				if (!name.isEmpty() && entry.getValue() != null && entry.getValue() > 0)
				{
					out.kills.merge(name, entry.getValue(), Integer::sum);
				}
			}
		}

		if (in.custom != null)
		{
			for (String name : in.custom)
			{
				String clean = NameUtil.normalize(name);

				if (!clean.isEmpty())
				{
					out.custom.add(clean);
				}
			}
		}

		if (in.hidden != null)
		{
			for (String name : in.hidden)
			{
				String clean = NameUtil.normalize(name);

				if (!clean.isEmpty())
				{
					out.hidden.add(clean);
				}
			}
		}

		return out;
	}

	private LogData snapshot()
	{
		LogData data = new LogData();
		data.kills.putAll(killCounts);
		data.rank = rankReached;

		// Only keep dates for monsters that are still green.
		for (Map.Entry<String, Long> entry : doneAt.entrySet())
		{
			if (killCounts.containsKey(entry.getKey()))
			{
				data.doneAt.put(entry.getKey(), entry.getValue());
			}
		}

		data.custom.addAll(custom);
		data.hidden.addAll(hidden);
		return data;
	}

	private void persist()
	{
		if (loggedIn)
		{
			storage.save(snapshot());
		}
	}

	private void refreshPanel()
	{
		updateRank();

		if (panel != null)
		{
			panel.rebuild(masterList, killCounts, doneAt);
			panel.setRank(rankReached, killCounts.size(), listSize());
		}
	}

	/** Sends the rank back to Cabbage, then gives the rank the current progress earns. Called from the Trophy case. */
	public void resetRank()
	{
		if (!loggedIn)
		{
			return;
		}

		rankReached = 0;
		persist();
		refreshPanel();
	}

	/** How many monsters are on the list, counting kills that aren't on it (new content). */
	private int listSize()
	{
		int total = masterList.size();

		for (String name : killCounts.keySet())
		{
			if (!masterList.contains(name))
			{
				total++;
			}
		}

		return total;
	}

	/** Earns any new trophy rank. The saved rank only ever goes up, even if the list grows or you remove entries. */
	private void updateRank()
	{
		if (!loggedIn)
		{
			return;
		}

		int total = listSize();

		if (total < Rank.MIN_LIST_FOR_RANKS)
		{
			return;
		}

		int earned = Rank.forProgress(killCounts.size(), total);

		if (earned > rankReached)
		{
			rankReached = earned;
			rankJustEarned = earned;
			persist();
		}
	}

	/** Banner, sound and chat message for a rank earned by the last kill. Call after the monster's own banner. */
	private void announceRankUp()
	{
		int rank = rankJustEarned;
		rankJustEarned = -1;

		if (rank < 0)
		{
			return;
		}

		String name = Rank.NAMES[rank];

		if (config.showRankBanner())
		{
			overlay.showRank(rank, () ->
			{
				if (config.playSound())
				{
					playNewEntrySound();
				}
			});
		}

		if (config.announceRank())
		{
			String message = new ChatMessageBuilder()
				.append("Monster Log: new rank earned - ")
				.append(name)
				.build();

			clientThread.invokeLater(() -> chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(message)
				.build()));
		}
	}
}
