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
	description = "A collection log for killing every monster and NPC in the game.",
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

	@Inject
	private okhttp3.OkHttpClient okHttpClient;

	@Inject
	private com.google.gson.Gson gson;

	// Everything below is only touched on the Swing thread once the plugin is running.

	// Names from the starter list bundled with the plugin and from the wiki. Shared by all accounts, only ever grows.
	private final Set<String> knownNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// The current OSRS account's data.
	private final Map<String, Integer> killCounts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// When each monster first turned green (for the "20 most recent" sort).
	private final Map<String, Long> doneAt = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	// The highest hidden progress level this account has reached. It is never lost.
	private int rankReached = 0;
	// Card points and cards for the current account.
	private final CardBook cardBook = new CardBook();
	private final java.util.Random random = new java.util.Random();
	private CardArt cardArt;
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

	// Death's postcards (newest first) and the ids of the ones already read.
	private final java.util.List<Postcard> postcards = new java.util.ArrayList<>();
	private final Set<String> postcardsRead = new TreeSet<>();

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
		cardArt = new CardArt(okHttpClient, gson, executor, config::downloadCardArt, dataDirectory);

		knownNames.addAll(monsterListService.loadCached());

		// The starter list bundled with the plugin is added every time, so a newer one
		// reaches existing players too. It only adds; removed entries stay removed.
		knownNames.addAll(monsterListService.loadSnapshot());

		postcards.clear();
		postcards.addAll(Postcard.load(gson));
		datePostcards();
		postcardsRead.clear();
		postcardsRead.addAll(storage.loadPostcardsRead());

		panel = new MonsterLogPanel(this);
		panel.setNotesUnread(unreadPostcards());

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
		cardBook.clear();

		loggedIn = storage.hasAccount();

		if (loggedIn)
		{
			LogData data = normalized(storage.load());
			killCounts.putAll(data.kills);
			doneAt.putAll(data.doneAt);
			custom.addAll(data.custom);
			hidden.addAll(data.hidden);
			rankReached = data.rank;
			cardBook.load(data.pointed, data.cards, data.lastExchangeDay, data.exchangesToday, data.cardsTraded, data.graded,
				data.freeCards, data.starterGiven, data.randomStarterGiven);
		}

		rebuildMaster();

		if (loggedIn)
		{
			giveStarterCards();
		}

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
		cardBook.load(merged.pointed, merged.cards, merged.lastExchangeDay, merged.exchangesToday, merged.cardsTraded, merged.graded,
			merged.freeCards, merged.starterGiven, merged.randomStarterGiven);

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

		// A monster you have kills for stays on the list even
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
		out.lastExchangeDay = Math.max(0, in.lastExchangeDay);
		out.exchangesToday = Math.max(0, Math.min(CardBook.EXCHANGES_PER_DAY, in.exchangesToday));
		out.cardsTraded = Math.max(0, in.cardsTraded);
		out.freeCards = Math.max(0, Math.min(CardBook.MAX_FREE_CARDS, in.freeCards));
		out.starterGiven = in.starterGiven;
		out.randomStarterGiven = in.randomStarterGiven;

		if (in.graded != null)
		{
			for (Map.Entry<String, CardBook.Graded> entry : in.graded.entrySet())
			{
				String clean = NameUtil.normalize(entry.getKey());
				CardBook.Graded g = entry.getValue();

				if (!clean.isEmpty() && g != null && g.year >= 2000 && g.year <= 2200 && g.number >= 1)
				{
					out.graded.put(clean, g);
				}
			}
		}

		if (in.pointed != null)
		{
			for (String name : in.pointed)
			{
				String clean = NameUtil.normalize(name);

				if (!clean.isEmpty())
				{
					out.pointed.add(clean);
				}
			}
		}

		if (in.cards != null)
		{
			for (String name : in.cards)
			{
				String clean = NameUtil.normalize(name);

				if (!clean.isEmpty())
				{
					out.cards.add(clean);
				}
			}
		}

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
		data.pointed.addAll(cardBook.pointed);
		data.cards.addAll(cardBook.cards);
		data.lastExchangeDay = cardBook.lastExchangeDay;
		data.exchangesToday = cardBook.exchangesToday;
		data.cardsTraded = cardBook.cardsTraded;
		data.graded.putAll(cardBook.graded);
		data.freeCards = cardBook.freeCards;
		data.starterGiven = cardBook.starterGiven;
		data.randomStarterGiven = cardBook.randomStarterGiven;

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
		awardCardPoints();

		if (panel != null)
		{
			panel.refreshCards();
			panel.rebuild(masterList, killCounts, doneAt);
			panel.setProgress(killCounts.size(), listSize());
		}
	}

	// ---- Cards ----

	/** Gives a point to each green logged monster on the official list that hasn't earned one yet. */
	private void awardCardPoints()
	{
		if (loggedIn && cardBook.awardPoints(killCounts.keySet(), knownNames::contains) > 0)
		{
			persist();
		}
	}

	/** Card points left to spend. */
	public int cardPoints()
	{
		return cardBook.points();
	}

	/** Points earned so far, one per monster (spent or not). */
	public int cardPointsEarned()
	{
		return cardBook.pointed.size();
	}

	/** The grade of a card you own (year drawn and collector number), or null if it is not graded. */
	public CardBook.Graded cardGrade(String name)
	{
		return name == null ? null : cardBook.graded.get(name);
	}

	/** A card's collector number: its place in the A to Z list of monsters. */
	private int collectorNumber(String name)
	{
		int number = 1;

		for (String known : knownNames)
		{
			if (String.CASE_INSENSITIVE_ORDER.compare(known, name) < 0)
			{
				number++;
			}
		}

		return number;
	}

	/**
	 * The first time an account is loaded it is given the starter cards: a graded Giant rat, a Goblin and three
	 * random cards from the whole list (each with the usual 10% chance to come graded).
	 */
	private void giveStarterCards()
	{
		if (cardBook.starterGiven && cardBook.randomStarterGiven)
		{
			return;
		}

		java.util.List<String> given = cardBook.giveStarterCards();

		String graded = CardBook.STARTER_CARDS[0];

		if (given.contains(graded))
		{
			cardBook.graded.put(graded, new CardBook.Graded(java.time.LocalDate.now().getYear(), collectorNumber(graded)));
		}

		// Random ones come from every monster on the list, even with "green logged monsters only" on,
		// since a new player has none logged yet.
		for (String card : cardBook.giveRandomStarterCards(knownNames, random))
		{
			maybeGrade(card);
		}

		// Saved straight away, so the flag sticks even if nothing else changes this session.
		persist();
	}

	/** Gives a freshly drawn card its 10% chance of being graded. */
	private void maybeGrade(String card)
	{
		if (card != null && cardBook.rollsGraded(random))
		{
			cardBook.graded.put(card, new CardBook.Graded(java.time.LocalDate.now().getYear(), collectorNumber(card)));
		}
	}

	/** How many cards you have traded in, ever. */
	public int cardsTraded()
	{
		return cardBook.cardsTraded;
	}

	/** How many cards you own. */
	public int cardCount()
	{
		return cardBook.cards.size();
	}

	/** The cards you own, A to Z. */
	public java.util.List<String> cardNames()
	{
		return new java.util.ArrayList<>(cardBook.cards);
	}

	/** How many different cards exist: one for every monster in the game as far as the plugin knows. */
	public int cardDesigns()
	{
		return knownNames.size();
	}

	/**
	 * The most cards anyone can ever own, which sets how many pages the card book has: one card is
	 * earned per 5 monsters on the list. It grows as monsters are added to the game.
	 */
	/**
	 * Dates each postcard with the day this player first got it: the install day for the ones that came with the
	 * plugin, the update day for later ones. The day is saved, so it never changes. Newest first afterwards.
	 */
	private void datePostcards()
	{
		Map<String, Long> received = storage.loadPostcardsReceived();
		long today = java.time.LocalDate.now().toEpochDay();
		boolean changed = false;

		for (Postcard card : postcards)
		{
			Long day = received.get(card.id);

			if (day == null)
			{
				day = today;
				received.put(card.id, day);
				changed = true;
			}

			card.received = java.time.LocalDate.ofEpochDay(day);
		}

		if (changed)
		{
			storage.savePostcardsReceived(received);
		}

		// Postcards that arrived the same day stay in the order they were written (newest first).
		postcards.sort((a, b) -> b.sentDay().compareTo(a.sentDay()));
	}

	/** Death's postcards, newest first. */
	public java.util.List<Postcard> postcards()
	{
		return java.util.Collections.unmodifiableList(postcards);
	}

	public boolean isPostcardRead(Postcard card)
	{
		return postcardsRead.contains(card.id);
	}

	/** How many postcards haven't been read yet. */
	public int unreadPostcards()
	{
		int unread = 0;

		for (Postcard card : postcards)
		{
			if (!postcardsRead.contains(card.id))
			{
				unread++;
			}
		}

		return unread;
	}

	/** Marks a postcard as read once it has been shown, and updates the count on the panel's button. */
	public void markPostcardRead(Postcard card)
	{
		if (card != null && postcardsRead.add(card.id))
		{
			storage.savePostcardsRead(postcardsRead);

			if (panel != null)
			{
				panel.setNotesUnread(unreadPostcards());
			}
		}
	}

	public int cardTotal()
	{
		// One card per 5 monsters, plus the free starter cards (they don't use points).
		return knownNames.size() / CardBook.POINTS_PER_CARD + cardBook.freeCards;
	}

	/** Kills logged for a card's monster (0 if none). */
	public int cardKills(String name)
	{
		Integer kills = killCounts.get(name);
		return kills == null ? 0 : kills;
	}

	/** Rolling needs a real list, so a missing or broken one can't hand out cards by mistake. */
	private boolean listIsUsable()
	{
		return knownNames.size() >= Rank.MIN_LIST_FOR_RANKS;
	}

	/** The monsters a card can be drawn for: everyone on the list, or only the green logged ones if that setting is on. */
	private java.util.Collection<String> cardPool()
	{
		if (!config.drawGreenOnly())
		{
			return knownNames;
		}

		java.util.List<String> green = new java.util.ArrayList<>();

		for (String name : knownNames)
		{
			if (killCounts.containsKey(name))
			{
				green.add(name);
			}
		}

		return green;
	}

	/** Whether the "green logged monsters only" setting is on. */
	public boolean drawGreenOnly()
	{
		return config.drawGreenOnly();
	}

	/** True when there is nothing left to draw: every monster in the pool already has a card. */
	public boolean cardPoolEmpty()
	{
		return loggedIn && listIsUsable() && cardBook.pool(cardPool(), null).isEmpty();
	}

	public boolean canRollCard()
	{
		return loggedIn && listIsUsable() && cardBook.canRoll(cardPool());
	}

	/** Spends 5 points on a random card you don't own. Returns its name, or null if you can't roll. */
	public String rollCard()
	{
		if (!canRollCard())
		{
			return null;
		}

		String card = cardBook.roll(cardPool(), random);
		maybeGrade(card);

		if (card != null)
		{
			persist();
			announceCard(card);
			refreshCards();
		}

		return card;
	}

	/** Whether today's exchange is still free. */
	public CardBook.ExchangeStatus cardExchangeStatus()
	{
		if (!loggedIn || !listIsUsable())
		{
			return CardBook.ExchangeStatus.NOTHING_TO_ROLL;
		}

		return cardBook.exchangeAvailable(java.time.LocalDate.now().toEpochDay());
	}

	/** Exchanges still free today (5 a day). */
	public int cardExchangesLeft()
	{
		return cardBook.exchangesLeft(java.time.LocalDate.now().toEpochDay());
	}

	/** Gives up one card (you pick it) and rolls a different new one. Up to 5 a day. */
	public CardBook.ExchangeResult exchangeCard(String give)
	{
		if (!loggedIn || !listIsUsable())
		{
			return new CardBook.ExchangeResult(CardBook.ExchangeStatus.NOTHING_TO_ROLL, null);
		}

		CardBook.ExchangeResult result = cardBook.exchange(give, cardPool(), random, java.time.LocalDate.now().toEpochDay());

		if (result.status == CardBook.ExchangeStatus.OK)
		{
			maybeGrade(result.newCard);
			persist();
			announceCard(result.newCard);
			refreshCards();
		}

		return result;
	}

	/** The card's picture if it's ready; otherwise null while it loads (onReady runs when it arrives). */
	public BufferedImage cardPicture(String name, Runnable onReady)
	{
		return cardArt == null ? null : cardArt.get(name, onReady);
	}

	/** Whether card pictures and facts are allowed to download. */
	public boolean cardArtEnabled()
	{
		return config.downloadCardArt();
	}

	/** Whether the card draw animation is on. */
	public boolean rollAnimationEnabled()
	{
		return config.rollAnimation();
	}

	/** The facts on a card (combat level, hitpoints, max hit, examine), or null while they load. */
	public CardArt.Info cardInfo(String name)
	{
		return cardArt == null ? null : cardArt.info(name);
	}

	private void announceCard(String name)
	{
		if (!config.announceCard())
		{
			return;
		}

		String message = new ChatMessageBuilder()
			.append("Monster Log: new card - ")
			.append(name)
			.append(cardBook.graded.containsKey(name) ? " (graded GEM MT 10!)" : "")
			.build();

		clientThread.invokeLater(() -> chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage(message)
			.build()));
	}

	private void refreshCards()
	{
		if (panel != null)
		{
			panel.refreshCards();
		}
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

	/** Keeps the saved progress level (it only ever goes up). It is no longer shown anywhere. */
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
			persist();
		}
	}
}
