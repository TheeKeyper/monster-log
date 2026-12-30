package com.monsterlog;

import com.google.gson.JsonParseException;
import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Actor;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Hitsplat;
import net.runelite.api.HitsplatID;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.ScriptID;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.events.ServerNpcLoot;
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
	private ConfigManager configManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private MonsterLogOverlay overlay;

	@Inject
	private MonsterLogTileOverlay tileOverlay;

	@Inject
	private MonsterLogTrackerOverlay trackerOverlay;

	@Inject
	private ItemManager itemManager;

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

	// The egg a Dagannoth spawn hatches from, named like its wiki page. It can't be hit, so a spawn's first kill logs it.
	static final String DAGANNOTH_EGG = "Egg (Dagannoth)";
	private static final String DAGANNOTH_SPAWN = "Dagannoth spawn";

	// Dummies never die, so your first hit on one logs it. The ones built in a player-owned house are NPCs. The others
	// (Varrock and so on) are objects, so a hit is worked out from the click and then your swing. Client thread only.
	static final String DUMMY = "Dummy";
	private static final int DUMMY_TICKS = 50;
	private int dummyUntilTick = -1;
	private int dummySceneX;
	private int dummySceneY;

	// Names from the starter list bundled with the plugin and from the wiki. Shared by all accounts, only ever grows.
	private final Set<String> knownNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// The current OSRS account's data.
	private final Map<String, Integer> killCounts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// Total GE value of the loot each monster has dropped for you (gp, priced when it dropped).
	private final Map<String, Long> loot = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

	// When each monster first turned green (for the "20 most recent" sort).
	private final Map<String, Long> doneAt = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	// Card points and cards for the current account.
	private final CardBook cardBook = new CardBook();
	private CardArt cardArt;
	// Combat level, hitpoints and max hit from the starter list, shown on cards until (or unless) the wiki's are downloaded.
	private final Map<String, CardArt.Info> starterFacts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	// How many impling jars the player has caught and not looted yet, by impling. A bought jar looks exactly the same
	// as a caught one, so this count is what tells whose loot a jar is.
	private final Map<String, Integer> jars = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	// How many times each monster has killed the player, and the deaths that couldn't be put on a monster.
	private final Map<String, Integer> deaths = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	private int unknownDeaths;
	private final Set<String> custom = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
	private final Set<String> hidden = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// What the panel lists: wiki names plus your additions, minus what you removed.
	private final TreeSet<String> masterList = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

	// NPCs you've hit. Only these count as your kills. Client thread only.
	private final Set<NPC> damagedByMe = new HashSet<>();
	// Monsters with an unusual death that already counted, so each counts once (see diesSpecially). Client thread only.
	private final Set<NPC> specialKills = new HashSet<>();
	// What each monster was called when you last hit it, for ones that lose their name as they die.
	private final Map<NPC, String> hitNames = new HashMap<>();
	// Monsters you hit that ran out of health, but may not be dead (see mayNotBeDead).
	private final Set<NPC> maybeDead = new HashSet<>();
	// Monsters that died without a hit of yours, and when. The game can report a death just before the hit that caused it,
	// and which of the two comes first changes with game updates.
	private final Map<NPC, Integer> diedUnhit = new HashMap<>();
	// Kills that never show a hit of yours, like a healer you poisoned in Barbarian Assault.
	private final HitlessKills hitless = new HitlessKills();
	// How close a monster has to be when it disappears for that to look like a death.
	private static final int NEARBY_TILES = 12;
	// Quest bosses that always get back up once, and when each first ran out of health. Client thread only.
	private static final int SECOND_LIFE_TICKS = 500;
	private final Map<String, Integer> firstLife = new HashMap<>();
	// Tolna's three heads in each of his two fights, and the ones that are dead. Client thread only.
	private static final Set<Integer> TOLNA_HEADS = Set.of(NpcID.SOULBANE_FINAL_TOLNA1, NpcID.SOULBANE_FINAL_TOLNA2,
		NpcID.SOULBANE_FINAL_TOLNA3, NpcID.RAG3_TOLNA1, NpcID.RAG3_TOLNA2, NpcID.RAG3_TOLNA3);
	private final Set<Integer> deadHeads = new HashSet<>();
	// Growthlings you just used an axe or secateurs on, and until which tick that can be what killed them. Client thread only.
	private static final Pattern GROWTHLING_TOOL = Pattern.compile(".*\\b(axe|secateurs)\\b.*->.*", Pattern.CASE_INSENSITIVE);
	private final Map<NPC, Integer> cutGrowthlings = new HashMap<>();

	// What last hurt the player, so a death can be put on the monster that caused it. Client thread only.
	// The last hit that took hitpoints: when, whether it was poison or the like, and the monster attacking you then.
	private int lastDamageTick = -1;
	private boolean lastDamageOverTime;
	private String lastDamageBy;
	// The last monster that hit you with a normal hit, and when.
	private String lastHitBy;
	private int lastHitByTick = -1;

	// Some monsters never drop loot on the ground, so their kills and loot are worked out from the inventory:
	// - Harvest a dead sea monster, or cast Telekinetic Grab on it: its loot goes straight into the inventory.
	// - Catch an impling: a filled jar appears (a kill), or with bare hands its loot appears (a kill and loot).
	// - Loot an impling jar: the items inside appear (loot for that impling, if the player caught the jar).
	// After one of those clicks, the next new inventory items for a short while are matched to it. Client thread only.
	private static final int ACTION_TICKS = 8;
	private enum Action { HARVEST, CATCH, LOOT_JAR }
	private Action pendingAction;
	private String pendingName;
	private int pendingUntilTick;
	// Set when you click something else after Catch: from then on only that impling's own jar counts as the catch.
	private boolean pendingJarOnly;
	private final Map<Integer, Integer> pendingBefore = new java.util.HashMap<>();
	// Looting several jars quickly: how many of each impling's jars were clicked and are still in the inventory, and how
	// many have left it but whose loot hasn't arrived yet.
	private final Map<String, Integer> jarsClicked = new TreeMap<>();
	private final Map<String, Integer> jarsOpened = new TreeMap<>();

	// The game's loot list may cover a sea monster's body too, before or after its loot reaches the inventory. These make
	// sure each body counts once: how many bodies the list already covered, and the last one counted from the inventory.
	// Client thread only.
	private static final int SAME_BODY_TICKS = 5;
	// Bryophyta and Obor also have a chest, which the game lists as "Bryophyta (Chest)".
	private static final String CHEST_SUFFIX = " (chest)";
	// Every name in the game has its own entry, like "Count Draynor (hard)". These don't, because they're another part of
	// the same fight, or because it's just the game's name for something the wiki calls another.
	private static final Map<String, String> OTHER_NAMES = Map.of(
		"Augur Metzli", "Metzli, Teokan of Ranul",
		"Cuthbert, Lord of Dread", "Cuthbert",
		"Doom of Mokhaiotl (Burrowed)", "Doom of Mokhaiotl",
		"Doom of Mokhaiotl (Shielded)", "Doom of Mokhaiotl",
		"Hopeless beast", "Hopeless creature",
		"Mutant tarn", "Tarn",
		"Weakened Delrith", "Delrith",
		"Whisperer", "The Whisperer");
	// Other forms of a monster don't either: "Tekton (enraged)", "Witch's experiment (second form) (hard)", a moon while it's
	// hidden ("Enraged Blood Moon"), and "Arzinian Avatar of Magic", since you only ever meet one of the three avatars.
	private static final Pattern OTHER_FORM = Pattern.compile("^Enraged (?=\\w+ Moon$)|(?<=^Arzinian Avatar) of \\w+$"
		+ "| \\((?:enraged|\\w+ form)\\)(?=$| \\(hard\\)$)");
	// Things you can break that aren't monsters, like Zebak's jugs or Skotizo's altars. They don't go in the log.
	private static final Set<String> OBJECTS = Set.of("Abyssal portal", "Awakened Altar", "Barricade", "Boulder", "Core",
		"Cracked ice", "Crystal Whirlwind", "Earth spell", "Energy Siphon", "Energy ball", "Fire spell", "Flower",
		"Frozen weapons", "Glowing crystal", "Healing totem", "Inert Guardian", "Jug", "Mud", "Obelisk", "Portal",
		"Respiratory system", "Shadow Rift", "Soul chains", "Strange Device", "Target", "Totem", "Unstable ice",
		"Volatile earth", "Water spell", "Web", "Wind spell");
	// Pieces of a boss, or things it summons that aren't monsters, and the boss they belong to. Only the whole boss is a kill.
	private static final Map<String, String> BOSS_PIECES = Map.of(
		"Enormous Tentacle", "Kraken",
		"Great Olm (Left claw)", "Great Olm",
		"Great Olm (Right claw)", "Great Olm",
		"Hueycoatl body", "The Hueycoatl",
		"Hueycoatl tail", "The Hueycoatl",
		"Tentacle", "Head",
		"Void Augmenter", "Ocellus",
		"Void Rift", "Ocellus",
		"Void Siphon", "Ocellus",
		"Void Vine", "Ocellus");
	private final Map<String, Integer> bodiesCounted = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	private String lastBody;
	private int lastBodyTick;
	private long lastBodyValue;

	// The game sends a loot list for pickpockets too. Those aren't kills, so the tick of the last one is skipped.
	private static final Pattern PICKPOCKET = Pattern.compile("You pick .+ pocket.*", Pattern.CASE_INSENSITIVE);
	private int pickpocketTick = -1;

	// Wintertodt and Tempoross aren't fought like other monsters, so a win is counted when the game says your new count:
	// "Your subdued Wintertodt count is: 4." or "Your Tempoross kill count is: 60." The other two are in SEVERAL_SIGNS.
	// Client thread only.
	private static final Pattern WIN = Pattern.compile("Your (?:\\w+ )?(Wintertodt|Tempoross|Whisperer|Demonic Brutus)"
		+ "(?: \\(\\w+\\))?(?: (?:kill|success))? count is: ?([\\d,]+)\\.?", Pattern.CASE_INSENSITIVE);
	private static final String TEMPOROSS = "Tempoross";
	private final Map<String, String> lastWin = new HashMap<>();

	// There's more than one sign that you killed these. The first one counts, and any others this soon after are the same
	// kill. The Whisperer and Demonic Brutus get their health back once when it runs out, so for them it's the game saying
	// they're dead: with your new count, and with their loot.
	private static final Set<String> SEVERAL_SIGNS = Set.of("The Whisperer", "Demonic Brutus", HitlessKills.QUEEN,
		HitlessKills.VIYELDI);
	private static final int SAME_KILL_TICKS = 50;

	// How far Secrets of the North is once Evelot is beaten.
	private static final int EVELOT_BEATEN = 28;
	private final Map<String, Integer> lastCounted = new HashMap<>();

	// Boss chests (see BossChest). Client thread only: the chest bosses killed since their last chest, oldest first, for the
	// account they belong to; whether this visit's chest already counted; and what was in the last raid chest that did.
	private static final Set<Integer> THEATRE_CHEST_REGIONS = Set.of(12867, 14642);
	private static final String DOOM = "Doom of Mokhaiotl";
	private final Set<String> chestKills = new LinkedHashSet<>();
	// When the game last reset its own list of whom you killed.
	private static final int KILLS_RESET_TICKS = 2;
	private final Map<String, Integer> killsReset = new HashMap<>();
	private long chestAccount;
	private boolean chestCounted;
	private boolean wasInInstance;
	private BossChest lastRaidChest;
	private final Map<Integer, Integer> lastRaidLoot = new HashMap<>();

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
		// "Hide card collection" and "Hide Postcards from Death" became "Show ..." settings. Carries over what was picked.
		carryOverHideSetting("hideCards", "showCards");
		carryOverHideSetting("hidePostcards", "showPostcards");

		Filepath dataDirectory = getPluginDirectory();
		storage.init(dataDirectory);
		monsterListService.init(dataDirectory);
		cardArt = new CardArt(okHttpClient, gson, executor, config::downloadCardArt, dataDirectory);

		loadKnownNames();

		for (Map.Entry<String, int[]> entry : monsterListService.loadSnapshotFacts().entrySet())
		{
			int[] numbers = entry.getValue();
			starterFacts.put(entry.getKey(), new CardArt.Info(numbers[0], numbers[1], numbers[2], null));
		}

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
		overlayManager.add(tileOverlay);
		overlayManager.add(trackerOverlay);

		// If the plugin is turned on while already logged in, pick up the NPCs and dummies that are already around.
		clientThread.invokeLater(() ->
		{
			tileOverlay.clearNpcs();

			if (client.getGameState() == GameState.LOGGED_IN && client.getTopLevelWorldView() != null)
			{
				for (NPC npc : client.getTopLevelWorldView().npcs())
				{
					tileOverlay.npcAdded(npc);
				}

				tileOverlay.findDummies(client.getTopLevelWorldView());
			}
		});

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

		forgetMonsters();
		storage.flushBackups();
		clientToolbar.removeNavigation(navButton);
		overlayManager.remove(overlay);
		overlayManager.remove(tileOverlay);
		overlayManager.remove(trackerOverlay);
		clientThread.invoke(trackerOverlay::putMessagesBack);
		trackerOverlay.setStats(null);
		tileOverlay.setUnlogged(java.util.Collections.emptySet());
		clientThread.invokeLater(tileOverlay::clearNpcs);
		overlay.clear();

		if (panel != null)
		{
			SwingUtilities.invokeLater(panel::closeWindows);
		}

		if (cardArt != null)
		{
			SwingUtilities.invokeLater(cardArt::stop);
		}

		panel = null;
	}

	/** Forgets the monsters around you and your hits on them. */
	private void forgetMonsters()
	{
		damagedByMe.clear();
		specialKills.clear();
		hitNames.clear();
		maybeDead.clear();
		diedUnhit.clear();
		firstLife.clear();
		deadHeads.clear();
		cutGrowthlings.clear();
		hitless.clear();
	}

	/** Switching RuneLite profiles loads that profile's settings, which may still have the old Hide settings. */
	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		carryOverHideSetting("hideCards", "showCards");
		carryOverHideSetting("hidePostcards", "showPostcards");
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
			String dummy = combatDummy((NPC) event.getActor());

			if (dummy != null)
			{
				SwingUtilities.invokeLater(() -> recordFirstHit(dummy));
				return;
			}

			NPC npc = (NPC) event.getActor();
			damagedByMe.add(npc);

			if (isName(NameUtil.normalize(npc.getName())))
			{
				hitNames.put(npc, NameUtil.normalize(npc.getName()));
			}

			if (npc.getHealthRatio() > 0)
			{
				maybeDead.remove(npc);
			}

			log.debug("Monster Log: my hit on {}", npc.getName());

			// This is the hit that killed it, reported after its death.
			Integer died = diedUnhit.remove(npc);

			if (died != null && died == client.getTickCount() && !specialKills.contains(npc))
			{
				monsterDied(npc);
			}
		}
		else if (event.getActor() != null && event.getActor() == client.getLocalPlayer())
		{
			noteHitOnMe(event.getHitsplat());
		}
	}

	/**
	 * The entry for a dummy in a player-owned house's combat room, or null for any other NPC. Goes by id, because the game
	 * calls the vampyre and dragon ones "Ornate undead combat dummy" too.
	 */
	static String combatDummy(NPC npc)
	{
		String name = combatDummy(npc.getId());

		// In case the game shows it as another form of a different id.
		if (name == null)
		{
			NPCComposition shown = npc.getTransformedComposition();
			name = shown == null ? null : combatDummy(shown.getId());
		}

		return name;
	}

	private static String combatDummy(int npcId)
	{
		switch (npcId)
		{
			case NpcID.POH_COMBAT_DUMMY_NPC:
				return "Combat dummy";
			case NpcID.POH_COMBAT_DUMMY_UNDEADSLAYER_NPC:
				return "Undead combat dummy";
			case NpcID.POH_COMBAT_DUMMY_UPGRADED_NPC:
				return "Ornate combat dummy";
			case NpcID.POH_COMBAT_DUMMY_UPGRADED_UNDEADSLAYER_NPC:
				return "Ornate undead combat dummy";
			case NpcID.POH_COMBAT_DUMMY_UPGRADED_ETHER_NPC:
				return "Ornate wilderness combat dummy";
			case NpcID.POH_COMBAT_DUMMY_UPGRADED_KQ_NPC:
				return "Ornate kalphite combat dummy";
			case NpcID.POH_COMBAT_DUMMY_UPGRADED_KURASK_NPC:
				return "Ornate kurask combat dummy";
			case NpcID.POH_COMBAT_DUMMY_UPGRADED_VAMPIRE_NPC:
				return "Ornate vampyre combat dummy";
			case NpcID.POH_COMBAT_DUMMY_UPGRADED_VORKATH_NPC:
				return "Ornate dragon combat dummy";
			// Not a dummy, but it can't be killed either: hitting it charges it up.
			case NpcID.TFA_EZEKIEL_SWORD:
				return "Animated Sword";
			default:
				return null;
		}
	}

	/** Remembers a click to hit a dummy that is an object, until you click something else. */
	private void noteDummyClick(MenuOptionClicked event, String option)
	{
		MenuAction type = event.getMenuAction();

		if (type.name().startsWith("GAME_OBJECT_") && ("Attack".equalsIgnoreCase(option) || "Hit".equalsIgnoreCase(option))
			&& DUMMY.equalsIgnoreCase(NameUtil.normalize(event.getMenuTarget())))
		{
			dummyUntilTick = client.getTickCount() + DUMMY_TICKS;
			dummySceneX = event.getParam0();
			dummySceneY = event.getParam1();
		}
		else if (type != MenuAction.CANCEL && !type.name().startsWith("RUNELITE") && !"Examine".equalsIgnoreCase(option))
		{
			dummyUntilTick = -1;
		}
	}

	// A special monster's dying animation, or your swing at the dummy you clicked.
	@Subscribe
	public void onAnimationChanged(AnimationChanged event)
	{
		if (event.getActor() instanceof NPC)
		{
			NPC npc = (NPC) event.getActor();

			if (HitlessKills.trapped(client, npc))
			{
				damagedByMe.add(npc);
				specialMonsterDied(npc);
			}
			else if (diesSpecially(npc.getId()) && isDyingAnimation(npc.getAnimation()))
			{
				specialMonsterDied(npc);
			}

			return;
		}

		Player me = client.getLocalPlayer();

		if (dummyUntilTick < 0 || me == null || event.getActor() != me || me.getAnimation() == -1)
		{
			return;
		}

		if (client.getTickCount() > dummyUntilTick)
		{
			dummyUntilTick = -1;
			return;
		}

		LocalPoint spot = me.getLocalLocation();

		// Still walking there, or fighting something on the way.
		if (spot == null || me.getInteracting() != null || Math.abs(spot.getSceneX() - dummySceneX) > 2
			|| Math.abs(spot.getSceneY() - dummySceneY) > 2)
		{
			return;
		}

		dummyUntilTick = -1;
		SwingUtilities.invokeLater(() -> recordFirstHit(DUMMY));
	}

	// "There is nothing more you can learn from hitting a dummy.": what players above level 7 Attack are told.
	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		// Barbarian Assault's messages can come as a welcome message.
		if (event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM
			&& event.getType() != ChatMessageType.WELCOME)
		{
			return;
		}

		String message = NameUtil.normalize(event.getMessage());

		for (int i = hitless.healersKilled(message); i > 0; i--)
		{
			SwingUtilities.invokeLater(() -> recordKill(HitlessKills.HEALER));
		}

		Matcher win = WIN.matcher(message);

		if (win.matches())
		{
			String boss = listName(win.group(1));

			if (SEVERAL_SIGNS.contains(boss))
			{
				countOnce(boss);
			}
			// The same count shown again isn't another win.
			else if (!win.group(2).equals(lastWin.put(boss, win.group(2))))
			{
				SwingUtilities.invokeLater(() -> recordKill(boss));
			}
		}
		else if (PICKPOCKET.matcher(message).matches())
		{
			pickpocketTick = client.getTickCount();
		}
		else if (message.toLowerCase(Locale.ROOT).contains("learn from hitting a dummy"))
		{
			dummyUntilTick = -1;
			SwingUtilities.invokeLater(() -> recordFirstHit(DUMMY));
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event)
	{
		NPC npc = event.getNpc();

		Integer cutUntil = cutGrowthlings.remove(npc);

		if (cutUntil != null && client.getTickCount() <= cutUntil && isNearby(npc))
		{
			// Cut down without a hit showing.
			damagedByMe.add(npc);
			specialMonsterDied(npc);
		}
		else if (diedOutOfSight(npc) || (maybeDead.contains(npc) && isNearby(npc)))
		{
			specialMonsterDied(npc);
		}

		damagedByMe.remove(npc);
		specialKills.remove(npc);
		hitNames.remove(npc);
		maybeDead.remove(npc);
		diedUnhit.remove(npc);
		tileOverlay.npcRemoved(npc);
	}

	// The ground circles keep their own list of nearby NPCs, so they never have to look through all of them.
	@Subscribe
	public void onNpcSpawned(NpcSpawned event)
	{
		tileOverlay.npcAdded(event.getNpc());
	}

	@Subscribe
	public void onNpcChanged(NpcChanged event)
	{
		NPC npc = event.getNpc();

		// It got back up.
		maybeDead.remove(npc);

		if (isDeadForm(npc.getId()))
		{
			specialMonsterDied(npc);
		}
		else if (!diesSpecially(npc.getId()) && specialKills.remove(npc))
		{
			// For example, a zygomite back to being a fungus: the next one is a new kill.
			damagedByMe.remove(npc);
		}

		tileOverlay.npcAdded(npc);
	}

	// Dummies are objects, so their circles need the objects around the player.
	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		tileOverlay.objectAdded(event.getGameObject());
	}

	@Subscribe
	public void onGameObjectDespawned(GameObjectDespawned event)
	{
		tileOverlay.objectRemoved(event.getGameObject());
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();

		// The game drops every object without saying so when it loads a new part of the map, then adds the new ones.
		if (state == GameState.LOADING)
		{
			tileOverlay.clearDummies();

			// Into or out of a raid or the Colosseum: the next chest is a new one.
			if (client.isInInstancedRegion() != wasInInstance)
			{
				wasInInstance = !wasInInstance;
				chestCounted = false;
			}
		}

		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			lastWin.clear();
			forgetMonsters();
			forgetHitsOnMe();
			dummyUntilTick = -1;
			pendingAction = null;
			bodiesCounted.clear();
			lastBody = null;
			tileOverlay.clearNpcs();
			executor.execute(storage::flushBackups);
		}
	}

	@Subscribe
	public void onActorDeath(ActorDeath actorDeath)
	{
		Actor actor = actorDeath.getActor();

		if (actor != null && actor == client.getLocalPlayer())
		{
			// The next fight starts over.
			firstLife.clear();
			deadHeads.clear();
			onMyDeath();
			return;
		}

		if (!(actor instanceof NPC))
		{
			return;
		}

		NPC npc = (NPC) actor;

		if (HitlessKills.isQueen(npc))
		{
			countOnce(HitlessKills.QUEEN);
			return;
		}

		if (hitless.poisoned(npc))
		{
			damagedByMe.add(npc);
		}

		if (!damagedByMe.contains(npc))
		{
			diedUnhit.put(npc, client.getTickCount());
		}

		monsterDied(npc);
	}

	/** A monster ran out of health: counts it if you hit it, unless it isn't really dead. Client thread. */
	private void monsterDied(NPC npc)
	{
		// It gets back up in its next form. Your hits still count for that one.
		if (hasAnotherForm(npc.getId()))
		{
			return;
		}

		// It may only be its shield, but if it's gone without turning into anything else, it died.
		if (mayNotBeDead(npc.getId()))
		{
			maybeDead.add(npc);
			return;
		}

		// The game marks a shaman as destroyed when your potion works (see onVarbitChanged).
		if (HitlessKills.SHAMAN.equals(nameOf(npc)) && hitless.usedOnShaman(client))
		{
			return;
		}

		// The first time it gets back up. The second time it's dead.
		if (hasSecondLife(npc.getId()))
		{
			if (!damagedByMe.contains(npc))
			{
				return;
			}

			Integer first = firstLife.remove(nameOf(npc));

			if (first != null && client.getTickCount() - first <= SECOND_LIFE_TICKS)
			{
				specialMonsterDied(npc);
			}
			else
			{
				firstLife.put(nameOf(npc), client.getTickCount());
				maybeDead.add(npc);
			}

			return;
		}

		// He's dead when all three of his heads are.
		if (TOLNA_HEADS.contains(npc.getId()))
		{
			deadHeads.add(npc.getId());

			if (deadHeads.size() < 3 || !damagedByMe.contains(npc))
			{
				return;
			}

			deadHeads.clear();
		}

		// The game also says when a moon dies (see onVarbitChanged).
		if (diesSpecially(npc.getId()) || BossChest.MOONS_OF_PERIL.bosses.contains(nameOf(npc)))
		{
			specialMonsterDied(npc);
			return;
		}

		if (damagedByMe.contains(npc))
		{
			// So turning into its dead form doesn't count it again.
			specialKills.add(npc);
			countIfMine(npc);
		}
	}

	/** The game keeps track of which Barrows brothers and moons you killed, until their chest is opened. */
	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (HitlessKills.isShaman(event.getVarbitId()) && event.getValue() == 1 && hitless.usedOnShaman(client))
		{
			SwingUtilities.invokeLater(() -> recordKill(HitlessKills.SHAMAN));
			return;
		}

		String beaten = beatenInQuest(event.getVarbitId(), event.getValue());

		if (beaten != null)
		{
			saidDead(beaten);
			return;
		}

		String boss = BossChest.killedBoss(event.getVarbitId());

		if (boss == null)
		{
			return;
		}

		if (event.getValue() == 0)
		{
			killsReset.put(boss, client.getTickCount());
		}
		else if (BossChest.MOONS_OF_PERIL.bosses.contains(boss))
		{
			saidDead(boss);
		}
	}

	/** Quest bosses that give up and talk to you, in case their health bar never runs out. Null for anything else. */
	private static String beatenInQuest(int varbit, int value)
	{
		switch (varbit)
		{
			case VarbitID.MM2_TROLL_DEFEATED:
				return value == 1 ? "Kob" : null;
			case VarbitID.MM2_OGRE_DEFEATED:
				return value == 1 ? "Keef" : null;
			case VarbitID.SOTN:
				return value == EVELOT_BEATEN ? "Evelot" : null;
			default:
				return null;
		}
	}

	/** The game says a boss is dead or beaten: counts it if you hit it. Client thread. */
	private void saidDead(String boss)
	{
		for (NPC npc : new ArrayList<>(damagedByMe))
		{
			if (boss.equals(nameOf(npc)))
			{
				specialMonsterDied(npc);
			}
		}
	}

	/** A monster that died with diesSpecially: counts it once, however many signs of its death there are. Client thread. */
	private void specialMonsterDied(NPC npc)
	{
		if (damagedByMe.contains(npc) && specialKills.add(npc))
		{
			countIfMine(npc);
		}
	}

	/** Counts a dead monster if you hit it. Client thread. */
	private void countIfMine(NPC npc)
	{
		// Not one you hit: someone else's kill.
		boolean mine = damagedByMe.remove(npc);
		log.debug("Monster Log: {} died, hit by me = {}", npc.getName(), mine);

		if (!mine)
		{
			return;
		}

		String name = nameOf(npc);

		// The game's message counts Tempoross (see onChatMessage).
		if (!isName(name) || name.equalsIgnoreCase(TEMPOROSS))
		{
			return;
		}

		if (SEVERAL_SIGNS.contains(name))
		{
			countOnce(name);
			return;
		}

		if (BossChest.isChestBoss(name))
		{
			// Added at the end, so the last one killed is last.
			forgetOtherAccountsChests();
			chestKills.remove(name);
			chestKills.add(name);
		}

		// Hand off to the Swing thread so all list state lives in one place.
		SwingUtilities.invokeLater(() -> recordKill(name));
	}

	/** Counts a boss in SEVERAL_SIGNS, unless something else about this same kill already did. Client thread. */
	private void countOnce(String boss)
	{
		int now = client.getTickCount();
		Integer last = lastCounted.put(boss, now);

		if (last == null || now - last > SAME_KILL_TICKS)
		{
			SwingUtilities.invokeLater(() -> recordKill(boss));
		}
	}

	/** What a monster is called, or was when you last hit it if it lost its name as it died. */
	private String nameOf(NPC npc)
	{
		String other = nameById(npc.getId());

		if (other != null)
		{
			return other;
		}

		String name = NameUtil.normalize(npc.getName());
		return listName(isName(name) ? name : hitNames.getOrDefault(npc, ""));
	}

	/** What the list calls a monster that can only be told apart by its id. Null for any other. */
	static String nameById(int npcId)
	{
		switch (npcId)
		{
			// The guards of a player-owned house dungeon are just "Skeleton" and "Hobgoblin" in the game.
			case NpcID.POH_SKELETON:
				return "Skeleton guard";
			case NpcID.POH_HOBGOBLIN:
				return "Hobgoblin guard";
			// The shades of Mort'ton are called "Loar Shadow" and so on until they rise.
			case NpcID.SHADESHADOW_LEVEL1:
				return "Loar Shade";
			case NpcID.SHADESHADOW_LEVEL2:
				return "Phrin Shade";
			case NpcID.SHADESHADOW_LEVEL3:
				return "Riyl Shade";
			case NpcID.SHADESHADOW_LEVEL4:
				return "Asyn Shade";
			case NpcID.SHADESHADOW_LEVEL5:
				return "Fiyr Shade";
			case NpcID.SHADESHADOW_LEVEL6:
				return "Urium Shade";
			default:
				return null;
		}
	}

	private static boolean isName(String name)
	{
		return !name.isEmpty() && !name.equals("null");
	}

	/**
	 * Forms that reach 0 health and then turn into another form with the same name, like the Kalphite Queen on the ground.
	 * Only the last form is the kill, or one fight would count more than once.
	 */
	static boolean hasAnotherForm(int npcId)
	{
		switch (npcId)
		{
			case NpcID.KALPHITE_QUEEN:
			case NpcID.LEAGUE_6_KALPHITE_QUEEN:
			case NpcID.VETION:
			case NpcID.VETION_SINGLE:
			// Quest and Mage Arena fights. Koschei's third form counts: the quest ends the fight in his fourth.
			case NpcID.KOLHUMAN:
			case NpcID.KOLOGRE:
			case NpcID.KOLSPIDER:
			case NpcID.KOLETHEREAL:
			case NpcID.ZQ_MAINZOMBIE1:
			case NpcID.ZQ_MAINZOMBIE2:
			case NpcID.FD_DAMIS_NORMAL:
			case NpcID.SOULBANE_HOPE_MONST3:
			case NpcID.SOULBANE_HOPE_MONST2:
			case NpcID.LOTR_TRAN_RAZORLOR_MUTANT:
			case NpcID.VIKING_ENEMY1:
			case NpcID.VIKING_ENEMY2:
			case NpcID.MYQ5_VANSTROM_COMBAT:
			case NpcID.MYQ5_VANSTROM_COMBAT_NOOP:
			// Dessous can't die if his pot wasn't prepared the right way.
			case NpcID.BLOODDIAMOND_VAMPIREWARRIOR_UNKILLABLE:
			// Sigmund gets away in Death to the Dorgeshuun. Only beating him in Another Slice of H.A.M. counts.
			case NpcID.DTTD_SIGMUND_MELEE:
			case NpcID.DTTD_SIGMUND_RANGED:
			case NpcID.DTTD_SIGMUND_MAGIC:
			case NpcID.DTTD_SIGMUND_RANGED_VS_ZANIK:
			// The Witch's experiment dies in its fourth form.
			case NpcID.SHAPESHIFTERGLOB:
			case NpcID.SHAPESHIFTERSPIDER:
			case NpcID.SHAPESHIFTERBEAR:
			// Counted when the game says they're dead (see SEVERAL_SIGNS).
			case NpcID.WHISPERER:
			case NpcID.WHISPERER_MELEE:
			case NpcID.COWBOSS_HARDMODE:
			// The same fights in the Nightmare Zone.
			case NpcID.NZONE_ZQ_MAINZOMBIE1_NORMAL:
			case NpcID.NZONE_ZQ_MAINZOMBIE2_NORMAL:
			case NpcID.NZONE_ZQ_MAINZOMBIE1_HARD:
			case NpcID.NZONE_ZQ_MAINZOMBIE2_HARD:
			case NpcID.NZONE_FD_DAMIS_NORMAL_NORMAL:
			case NpcID.NZONE_FD_DAMIS_NORMAL_HARD:
			case NpcID.NZONE_SHAPESHIFTERGLOB_NORMAL:
			case NpcID.NZONE_SHAPESHIFTERSPIDER_NORMAL:
			case NpcID.NZONE_SHAPESHIFTERBEAR_NORMAL:
			case NpcID.NZONE_SHAPESHIFTERGLOB_HARD:
			case NpcID.NZONE_SHAPESHIFTERSPIDER_HARD:
			case NpcID.NZONE_SHAPESHIFTERBEAR_HARD:
			// Her armour breaking. She only dies while she's down.
			case NpcID.ZALCANO:
			// The Nightmares' shield breaks in every phase. The kill is when they turn into their dying form.
			case NpcID.NIGHTMARE_PHASE_01:
			case NpcID.NIGHTMARE_PHASE_02:
			case NpcID.NIGHTMARE_PHASE_03:
			case NpcID.NIGHTMARE_WEAK_PHASE_01:
			case NpcID.NIGHTMARE_WEAK_PHASE_02:
			case NpcID.NIGHTMARE_WEAK_PHASE_03:
			case NpcID.NIGHTMARE_CHALLENGE_PHASE_01:
			case NpcID.NIGHTMARE_CHALLENGE_PHASE_02:
			case NpcID.NIGHTMARE_CHALLENGE_PHASE_03:
			case NpcID.NIGHTMARE_CHALLENGE_PHASE_04:
			case NpcID.NIGHTMARE_CHALLENGE_PHASE_05:
			case NpcID.NIGHTMARE_CHALLENGE_WEAK_PHASE_01:
			case NpcID.NIGHTMARE_CHALLENGE_WEAK_PHASE_02:
			case NpcID.NIGHTMARE_CHALLENGE_WEAK_PHASE_03:
			case NpcID.NIGHTMARE_CHALLENGE_WEAK_PHASE_04:
			// Theatre of Blood: Verzik's first two phases.
			case NpcID.VERZIK_PHASE1:
			case NpcID.VERZIK_PHASE1_STORY:
			case NpcID.VERZIK_PHASE1_HARD:
			case NpcID.VERZIK_PHASE1_TO2_TRANSITION:
			case NpcID.VERZIK_PHASE1_TO2_TRANSITION_STORY:
			case NpcID.VERZIK_PHASE1_TO2_TRANSITION_HARD:
			case NpcID.VERZIK_PHASE2:
			case NpcID.VERZIK_PHASE2_STORY:
			case NpcID.VERZIK_PHASE2_HARD:
			case NpcID.VERZIK_PHASE2_TO3_TRANSITION:
			case NpcID.VERZIK_PHASE2_TO3_TRANSITION_STORY:
			case NpcID.VERZIK_PHASE2_TO3_TRANSITION_HARD:
			// Tombs of Amascut: Kephri's shield (the kill is when she turns into her dead form) and the Wardens' first two
			// phases.
			case NpcID.TOA_KEPHRI_BOSS_SHIELDED:
			case NpcID.TOA_KEPHRI_BOSS_WEAK:
			case NpcID.TOA_KEPHRI_BOSS_ENRAGE:
			case NpcID.TOA_WARDEN_ELIDINIS_PHASE1_INACTIVE:
			case NpcID.TOA_WARDEN_ELIDINIS_PHASE1:
			case NpcID.TOA_WARDEN_ELIDINIS_PHASE2_MAGE:
			case NpcID.TOA_WARDEN_ELIDINIS_PHASE2_RANGE:
			case NpcID.TOA_WARDEN_ELIDINIS_PHASE2_EXPOSED:
			case NpcID.TOA_WARDEN_TUMEKEN_PHASE1_INACTIVE:
			case NpcID.TOA_WARDEN_TUMEKEN_PHASE1:
			case NpcID.TOA_WARDEN_TUMEKEN_PHASE2_MAGE:
			case NpcID.TOA_WARDEN_TUMEKEN_PHASE2_RANGE:
			case NpcID.TOA_WARDEN_TUMEKEN_PHASE2_EXPOSED:
			// The Fractured Archive: Ocellus's first two phases. The second is his sword.
			case NpcID.TFA_OCELLUS_P1:
			case NpcID.TFA_OCELLUS_P2:
			case NpcID.TFA_OCELLUS_P2_SWORD_HITBOX:
			// Copies of Ketla that look and are named just like her.
			case NpcID.DT2_KETLA_WIGHT_COMBAT_CLONE:
			// The Nightmare's totems. Their bar starts at 0 and fills up. They count when they turn into their charged form.
			case NpcID.NIGHTMARE_TOTEM_1_READY:
			case NpcID.NIGHTMARE_TOTEM_2_READY:
			case NpcID.NIGHTMARE_TOTEM_3_READY:
			case NpcID.NIGHTMARE_TOTEM_4_READY:
				return true;
			default:
				return false;
		}
	}

	/**
	 * Monsters that can run out of health without dying. Some have a shield with its own health. Others get their health
	 * back unless you finish them off the right way, like the Black Knight Titan without Excalibur.
	 */
	private static boolean mayNotBeDead(int npcId)
	{
		switch (npcId)
		{
			case NpcID.MUSPAH_SOULSPLIT:
			case NpcID.MUSPAH_SOULSPLIT_QUEST:
			case NpcID.HUEY_HEAD:
			case NpcID.HUEY_HEAD_INVULNERABLE:
			case NpcID.HUEY_HEAD_ENRAGED:
			case NpcID.DT2_ANCIENT_GUARDIAN_SHIELD:
			case NpcID.DOM_BOSS_SHIELDED:
			case NpcID.DOM_BOSS_BURROWED:
			case NpcID.TFA_GUARDIAN:
			case NpcID.TFA_DAGONHAI_LEADER:
			case NpcID.TFA_DAGONHAI_MINION_1:
			case NpcID.TFA_DAGONHAI_MINION_2:
			case NpcID.BLACK_KNIGHT_TITAN:
			case NpcID.AGRITH_NAAR:
			case NpcID.COUNT_DRAYNOR:
			case NpcID.CHRONOZON:
			case NpcID.RD_COMBAT_NPC_ROOM_3:
			// After A Soul's Bane, hopeless creatures may still have three lives.
			case NpcID.SOULBANE_LESS_BEAST3:
			case NpcID.SOULBANE_LESS_BEAST2:
				return true;
			default:
				return false;
		}
	}

	/** Quest bosses that always get back up the first time they run out of health, without a second form to tell them by. */
	private static boolean hasSecondLife(int npcId)
	{
		switch (npcId)
		{
			case NpcID.VMQ4_CRYPT_ENNIUS_BOSS:
			case NpcID.VMQ4_CRYPT_ENNIUS_BOSS_NOOPS:
			case NpcID.WHISPERER_QUEST:
			case NpcID.WHISPERER_MELEE_QUEST:
				return true;
			default:
				return false;
		}
	}

	/**
	 * Monsters RuneLite may not report as dead: ones finished off with an item, which can die with health left, and bosses
	 * with an unusual health bar or death. They also count by their dying animation, dead form or how they disappear.
	 */
	static boolean diesSpecially(int npcId)
	{
		switch (npcId)
		{
			case NpcID.SLAYER_GARGOYLE_1:
			case NpcID.SLAYER_CAVE_GARGOYLE:
			case NpcID.SUPERIOR_GARGOYLE:
			case NpcID.GARGBOSS_DAWN_PHASE3:
			case NpcID.GARGBOSS_DUSK_PHASE4:
			case NpcID.AMOXLIATL:
			case NpcID.AMOXLIATL_QUEST:
			case NpcID.GRYPHON_BOSS:
			case NpcID.CORP_BEAST:
			// These two may run out of health more than once in a fight.
			case NpcID.DELRITH:
			case NpcID.DELRITH_WEAKENED:
			case NpcID.AKD_XAMPHUR_COMBAT:
			case NpcID.AKD_XAMPHUR_COMBAT_NOHANDS:
				return true;
			default:
				return isDeadForm(npcId) || isSmallFinishOff(npcId);
		}
	}

	/** What gargoyles turn into when they are smashed, and some bosses when they die or are beaten. */
	private static boolean isDeadForm(int npcId)
	{
		switch (npcId)
		{
			case NpcID.SLAYER_GARGOYLE_DEAD:
			case NpcID.SUPERIOR_GARGOYLE_DEAD:
			case NpcID.GARGBOSS_DAWN_DEATH:
			case NpcID.GARGBOSS_DUSK_DEATH:
			case NpcID.NIGHTMARE_DYING:
			case NpcID.NIGHTMARE_CHALLENGE_DYING:
			case NpcID.DRAKE_DEATH:
			case NpcID.SUPERIOR_DRAKE_DEATH:
			case NpcID.HYDRABOSS_FINALDEATH:
			case NpcID.ARAXXOR_DEAD:
			case NpcID.NEX_DYING:
			case NpcID.DUKE_SUCELLUS_DEAD:
			case NpcID.DUKE_SUCELLUS_DEAD_QUEST:
			case NpcID.HUEY_HEAD_DEFEATED:
			case NpcID.CRYSTAL_HUNLLEF_DEATH:
			case NpcID.CRYSTAL_HUNLLEF_DEATH_HM:
			case NpcID.TOB_MAIDEN_DYING_A:
			case NpcID.TOB_MAIDEN_DYING_B:
			case NpcID.TOB_MAIDEN_DYING_A_STORY:
			case NpcID.TOB_MAIDEN_DYING_B_STORY:
			case NpcID.TOB_MAIDEN_DYING_A_HARD:
			case NpcID.TOB_MAIDEN_DYING_B_HARD:
			case NpcID.MYQ6_MAIDEN_DYING_A:
			case NpcID.MYQ6_MAIDEN_DYING_B:
			case NpcID.XARPUS_DEATH:
			case NpcID.XARPUS_DEATH_STORY:
			case NpcID.XARPUS_DEATH_HARD:
			case NpcID.VERZIK_DEATH_BAT:
			case NpcID.VERZIK_DEATH_BAT_STORY:
			case NpcID.VERZIK_DEATH_BAT_HARD:
			case NpcID.TOA_KEPHRI_BOSS_DEAD:
			case NpcID.TOA_ZEBAK_DEAD:
			case NpcID.TFA_GUARDIAN_DEAD:
			// Quest bosses that go down beaten, in case their health bar never runs out.
			case NpcID.COUNT_DRAYNOR_DONE:
			case NpcID.BURGH_GADDERANKS_WOUNDED:
			case NpcID.GALVEK_EARTH_DEAD:
			case NpcID.JORMUNGAND_DEAD:
			case NpcID.HUNDRED_CULINAROMANCER_DEAD:
			case NpcID.MM2_TORTURED_GORILLA_LAB_DEFEATED:
			case NpcID.LOTG_GOBLIN_SKELETON_HIGH_PRIEST1_DEFEATED:
			case NpcID.LOTG_GOBLIN_SKELETON_HIGH_PRIEST2_DEFEATED:
			case NpcID.LOTG_GOBLIN_SKELETON_HIGH_PRIEST3_DEFEATED:
			case NpcID.LOTG_GOBLIN_SKELETON_HIGH_PRIEST4_DEFEATED:
			case NpcID.LOTG_GOBLIN_SKELETON_HIGH_PRIEST5_DEFEATED:
			case NpcID.BCS_NECROPOLIS_HEADGUARD_DYING:
			case NpcID.BCS_NECROPOLIS_HEADGUARD_UNCONSCIOUS:
			case NpcID.BCS_NECROPOLIS_HEADGUARD_INJURED:
			case NpcID.DT2_KASONDE_INJURED:
			case NpcID.VMQ2_KNIGHT_6_COMBAT_DONE:
			case NpcID.WGS_SUROK_UNCONSCIOUS:
			case NpcID.VMQ3_TOWER_TRIAL_4_BOSS_DONE:
			case NpcID.COA_ARRAV_POST_COMBAT:
			case NpcID.VMQ4_METZLI_BOSS_DONE:
			case NpcID.MAD_ANGEL_DEAD:
			case NpcID.MAD_ANGEL_DEAD_QUEST:
			// The Nightmare's totems don't die, they get fully charged.
			case NpcID.NIGHTMARE_TOTEM_1_CHARGED:
			case NpcID.NIGHTMARE_TOTEM_2_CHARGED:
			case NpcID.NIGHTMARE_TOTEM_3_CHARGED:
			case NpcID.NIGHTMARE_TOTEM_4_CHARGED:
				return true;
			default:
				return false;
		}
	}

	/** Rockslugs (salt), desert lizards (ice cooler), zygomites (fungicide) and Bryophyta's growthlings (axe or secateurs). */
	private static boolean isSmallFinishOff(int npcId)
	{
		switch (npcId)
		{
			case NpcID.SLAYER_ROCKSLUG:
			case NpcID.SLAYER_ROCKSLUG_BABY:
			case NpcID.SLAYER_ROCKSLUG_CRYPT_OF_TONALI:
			case NpcID.SUPERIOR_ROCKSLUG:
			case NpcID.SLAYER_LIZARD_MASSIVE:
			case NpcID.SLAYER_LIZARD_LARGE1_GREEN:
			case NpcID.SLAYER_LIZARD_LARGE1_GREEN_LOWRANGE:
			case NpcID.SLAYER_LIZARD_LARGE2_SANDY:
			case NpcID.SLAYER_LIZARD_LARGE3_SANDY:
			case NpcID.SLAYER_LIZARD_SMALL1_GREEN:
			case NpcID.SLAYER_LIZARD_SMALL1_GREEN_LOWRANGE:
			case NpcID.SLAYER_LIZARD_SMALL2_SANDY:
			case NpcID.SLAYER_MUTATED_ZYGOMITE_ADOLESCENT:
			case NpcID.SLAYER_MUTATED_ZYGOMITE_ADULT:
			case NpcID.FOSSIL_ZYGOMITE:
			case NpcID.GB_GROWTHLING:
				return true;
			default:
				return false;
		}
	}

	private static boolean isDyingAnimation(int animation)
	{
		switch (animation)
		{
			case AnimationID.GARGOYLE_DEATH:
			case AnimationID.GARGOYLE_MARBLE_DEATH:
			case AnimationID.GARGOYLE_MARBLE_DEATH_SMASH:
			case AnimationID.ROCKSLUG_DEATH:
			case AnimationID.SLAYER_LIZARD_DEATH:
			case AnimationID.ZYGOMITE_DEATH:
			case AnimationID.AMOXLIATL_DEATH:
			case AnimationID.GRYPHON_BOSS_DEATH01:
			case AnimationID.CORPBEAST_DEATH:
				return true;
			default:
				return false;
		}
	}

	/**
	 * Whether a special monster that just disappeared was dead, in case nothing else showed it: it was nearly out of health
	 * and right by you, so you didn't just walk away or teleport.
	 */
	private boolean diedOutOfSight(NPC npc)
	{
		boolean amoxliatl = npc.getId() == NpcID.AMOXLIATL || npc.getId() == NpcID.AMOXLIATL_QUEST;

		if ((!amoxliatl && !isSmallFinishOff(npc.getId()) && !isSigmund(npc.getId())) || !damagedByMe.contains(npc) || !isNearby(npc))
		{
			return false;
		}

		// Both are -1 when its health bar isn't showing.
		int health = npc.getHealthRatio();
		int full = npc.getHealthScale();

		if (health < 0 || full <= 0)
		{
			return false;
		}

		return amoxliatl ? health == 0 : health * 10 <= full * (isSigmund(npc.getId()) ? 1 : 4);
	}

	/** Sigmund in Another Slice of H.A.M.: beaten, he teleports away, maybe with a little health left. */
	private static boolean isSigmund(int npcId)
	{
		switch (npcId)
		{
			case NpcID.SLICE_SIGMUND_SHOWDOWN:
			case NpcID.SLICE_SIGMUND_MELEE:
			case NpcID.SLICE_SIGMUND_RANGED:
			case NpcID.SLICE_SIGMUND_MAGIC:
			case NpcID.SLICE_SIGMUND_NOPRAYER:
				return true;
			default:
				return false;
		}
	}

	/** Whether a monster is right by you, so it didn't disappear because you left. */
	private boolean isNearby(NPC npc)
	{
		Player me = client.getLocalPlayer();
		return me != null && client.getGameState() == GameState.LOGGED_IN
			&& me.getWorldLocation().distanceTo(npc.getWorldLocation()) <= NEARBY_TILES;
	}

	/** Remembers an axe or secateurs used on one of Bryophyta's growthlings, which can kill it without a hit showing. */
	private void noteGrowthlingClick(MenuOptionClicked event)
	{
		NPC npc = event.getMenuEntry().getNpc();

		// The target reads "Bronze axe -> Growthling".
		if (npc != null && npc.getId() == NpcID.GB_GROWTHLING && event.getMenuAction() == MenuAction.WIDGET_TARGET_ON_NPC
			&& GROWTHLING_TOOL.matcher(NameUtil.normalize(event.getMenuTarget())).matches())
		{
			cutGrowthlings.put(npc, client.getTickCount() + ACTION_TICKS);
		}
	}

	// The price of one item: its GE price, or its High Alchemy value when RuneLite has no GE price (for example
	// when the price server can't be reached). Items that can't be traded stay at 0.
	private long priceOf(int itemId)
	{
		int id = itemManager.canonicalize(itemId);
		long price = itemManager.getItemPrice(id);

		if (price > 0)
		{
			return price;
		}

		ItemComposition item = itemManager.getItemComposition(id);
		return item.isTradeable() ? Math.max(0, item.getHaPrice()) : 0;
	}

	// Loot from a monster you killed: add its GE value to that monster's total. This is the list the game itself sends for
	// each of your kills, the same one RuneLite's Loot Tracker uses, so it also has loot that never lands on the ground.
	// Prices are looked up here, on the client thread, when the loot drops.
	@Subscribe
	public void onServerNpcLoot(ServerNpcLoot event)
	{
		String listed = NameUtil.normalize(event.getComposition().getName());
		String name = listed.toLowerCase(Locale.ROOT).endsWith(CHEST_SUFFIX)
			? listed.substring(0, listed.length() - CHEST_SUFFIX.length()) : listed;

		// Implings are counted from the inventory, because loot from a bought jar doesn't count.
		if (name.isEmpty() || name.equals("null") || name.toLowerCase(Locale.ROOT).endsWith("impling")
			|| pickpocketTick == client.getTickCount())
		{
			return;
		}

		if (SEVERAL_SIGNS.contains(name))
		{
			countOnce(name);
		}

		long value = 0;

		// This body's loot was just counted when it reached the inventory. Only correct it, since the list is exact.
		if (name.equalsIgnoreCase(lastBody) && client.getTickCount() - lastBodyTick <= SAME_BODY_TICKS)
		{
			lastBody = null;
			value = -lastBodyValue;
		}
		else
		{
			bodiesCounted.merge(name, 1, Integer::sum);
		}

		for (ItemStack item : event.getItems())
		{
			value += priceOf(item.getId()) * item.getQuantity();
		}

		if (value != 0)
		{
			long gp = value;

			SwingUtilities.invokeLater(() ->
			{
				// Only monsters, in case the game sends a list for something else.
				String entry = canonical(name);

				if (killCounts.containsKey(entry) || masterList.contains(entry) || hidden.contains(entry))
				{
					recordLoot(entry, gp);
				}
			});
		}
	}

	// A boss chest was opened: its loot goes to the boss or bosses it belongs to. Read the same way as RuneLite's Loot
	// Tracker does, but it doesn't need that plugin to be on.
	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() == InterfaceID.BARBASSAULT_WAVECOMPLETE && HitlessKills.queenKilled(client))
		{
			countOnce(HitlessKills.QUEEN);
			return;
		}

		BossChest chest = BossChest.of(event.getGroupId());

		if (chest == null || (chest == BossChest.THEATRE_OF_BLOOD && !inTheatreChestRoom()))
		{
			return;
		}

		Map<Integer, Integer> items = containerCounts(chest.container);
		forgetOtherAccountsChests();

		if (items.isEmpty() || seenBefore(chest, items))
		{
			return;
		}

		// The game's own list of your kills when it has one, which also knows the ones from before RuneLite was restarted.
		List<String> killed = killedAccordingToGame(chest);
		List<String> owners = chest.owners(killed.isEmpty() ? chestKills : killed);
		chestKills.removeAll(chest.bosses);
		shareLoot(owners, valueOf(items));
	}

	// Doom of Mokhaiotl's loot pile was claimed.
	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		if (event.getScriptId() == ScriptID.DOM_LOOT_CLAIM)
		{
			shareLoot(List.of(DOOM), valueOf(containerCounts(net.runelite.api.gameval.InventoryID.DOM_LOOTPILE)));
		}
	}

	/** Whom the game says you killed for this chest, for the ones it keeps track of. Client thread. */
	private List<String> killedAccordingToGame(BossChest chest)
	{
		List<String> killed = new ArrayList<>();

		for (int i = 0; i < chest.killed.length; i++)
		{
			String boss = chest.bosses.get(i);
			Integer reset = killsReset.get(boss);

			// Opening the chest resets them, which can be just before its window shows.
			if (client.getVarbitValue(chest.killed[i]) > 0
				|| (reset != null && client.getTickCount() - reset <= KILLS_RESET_TICKS && client.getTickCount() >= reset))
			{
				killed.add(boss);
			}
		}

		return killed;
	}

	/** Whether this is a chest that already counted, opened again. Remembers it if not. Client thread. */
	private boolean seenBefore(BossChest chest, Map<Integer, Integer> items)
	{
		// These give their loot as they open.
		if (chest == BossChest.BARROWS || chest == BossChest.MOONS_OF_PERIL)
		{
			return false;
		}

		if (chestCounted)
		{
			return true;
		}

		if (chest.isRaid())
		{
			// Opened again after leaving: only what was left in it, and its boss wasn't killed again.
			boolean leftovers = chest == lastRaidChest && Collections.disjoint(chestKills, chest.bosses)
				&& items.entrySet().stream().allMatch(item -> item.getValue() <= lastRaidLoot.getOrDefault(item.getKey(), 0));

			if (leftovers)
			{
				return true;
			}

			lastRaidChest = chest;
			lastRaidLoot.clear();
			lastRaidLoot.putAll(items);
		}

		chestCounted = true;
		return false;
	}

	/** Kills and chests are only matched within one account. Client thread. */
	private void forgetOtherAccountsChests()
	{
		long account = client.getAccountHash();

		if (account != chestAccount)
		{
			chestAccount = account;
			chestKills.clear();
			lastRaidChest = null;
			lastRaidLoot.clear();
		}
	}

	private boolean inTheatreChestRoom()
	{
		Player me = client.getLocalPlayer();
		return me != null
			&& THEATRE_CHEST_REGIONS.contains(WorldPoint.fromLocalInstance(client, me.getLocalLocation()).getRegionID());
	}

	private long valueOf(Map<Integer, Integer> items)
	{
		long value = 0;

		for (Map.Entry<Integer, Integer> item : items.entrySet())
		{
			value += priceOf(item.getKey()) * item.getValue();
		}

		return value;
	}

	/** Shares a chest's value evenly. The first ones get the odd gp, so it always adds up. */
	private void shareLoot(List<String> owners, long value)
	{
		long each = value / owners.size();
		long odd = value % owners.size();

		for (String owner : owners)
		{
			long gp = odd-- > 0 ? each + 1 : each;

			if (gp > 0)
			{
				SwingUtilities.invokeLater(() -> recordLoot(owner, gp));
			}
		}
	}

	/** Whether the game's loot list already covered the body whose loot just reached the inventory. Client thread. */
	private boolean bodyAlreadyCounted(String name, long gp)
	{
		int counted = bodiesCounted.getOrDefault(name, 0);

		if (counted > 0)
		{
			bodiesCounted.put(name, counted - 1);
			return true;
		}

		lastBody = name;
		lastBodyTick = client.getTickCount();
		lastBodyValue = gp;
		return false;
	}

	// Remember a Harvest, telegrab, Catch or Loot click, and what the inventory held before anything arrives.
	@Subscribe
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		String option = NameUtil.normalize(event.getMenuOption());
		noteDummyClick(event, option);
		noteGrowthlingClick(event);
		hitless.clicked(client, event);
		Action action = null;
		String name = "";

		if ("Harvest".equalsIgnoreCase(option) || "Catch".equalsIgnoreCase(option))
		{
			// Only monsters: farming patches and other things you can harvest are not NPCs.
			NPC npc = event.getMenuEntry().getNpc();
			name = npc == null ? "" : NameUtil.normalize(npc.getName());

			if ("Harvest".equalsIgnoreCase(option))
			{
				action = Action.HARVEST;
			}
			// Catch counts only for implings, so butterflies and the like don't end up on the log.
			else if (name.toLowerCase(Locale.ROOT).endsWith("impling"))
			{
				action = Action.CATCH;
			}
		}
		else if ("Loot".equalsIgnoreCase(option) && event.getItemId() > 0)
		{
			// "Gourmet impling jar" is loot for "Gourmet impling".
			String item = NameUtil.normalize(itemManager.getItemComposition(event.getItemId()).getName());

			if (isFilledImplingJar(item))
			{
				action = Action.LOOT_JAR;
				name = implingIn(item);
			}
		}
		else if (isTelegrabOnBody(event))
		{
			// The same loot as Harvest, just from further away.
			name = NameUtil.normalize(event.getMenuEntry().getNpc().getName());
			action = Action.HARVEST;
		}

		if (action == null || name.isEmpty() || name.equals("null"))
		{
			// Clicking something else after Catch: new items are probably from that (a tree, a ground item), not the impling.
			if (pendingAction == Action.CATCH && canGiveItems(event, option))
			{
				pendingJarOnly = true;
			}

			return;
		}

		// Another jar clicked before the last one's loot arrived: wait for both, and keep what is known so far.
		if (action == Action.LOOT_JAR && pendingAction == Action.LOOT_JAR && client.getTickCount() <= pendingUntilTick)
		{
			jarsClicked.merge(name, 1, Integer::sum);
			pendingUntilTick = client.getTickCount() + ACTION_TICKS;
			return;
		}

		jarsClicked.clear();
		jarsOpened.clear();

		if (action == Action.LOOT_JAR)
		{
			jarsClicked.put(name, 1);
		}

		pendingAction = action;
		pendingJarOnly = false;
		pendingName = name;
		pendingUntilTick = client.getTickCount() + ACTION_TICKS;
		pendingBefore.clear();
		pendingBefore.putAll(inventoryCounts());
	}

	/**
	 * Whether a click casts Telekinetic Grab on a dead sea monster (something you can Harvest). Items on the ground are
	 * not NPCs, so grabbing those doesn't count: their loot was already added when it dropped.
	 */
	private static boolean isTelegrabOnBody(MenuOptionClicked event)
	{
		NPC npc = event.getMenuEntry().getNpc();

		// The target reads "Telekinetic Grab -> Bull shark".
		if (npc == null || event.getMenuAction() != MenuAction.WIDGET_TARGET_ON_NPC
			|| !NameUtil.normalize(event.getMenuTarget()).startsWith("Telekinetic Grab"))
		{
			return false;
		}

		NPCComposition shown = npc.getTransformedComposition();

		if (shown == null || shown.getActions() == null)
		{
			return false;
		}

		for (String action : shown.getActions())
		{
			if ("Harvest".equalsIgnoreCase(action))
			{
				return true;
			}
		}

		return false;
	}

	/** Whether a click could lead to new items in the inventory. Examine, Cancel, Drop and opening tabs can't. */
	private static boolean canGiveItems(MenuOptionClicked event, String option)
	{
		MenuAction type = event.getMenuAction();

		if (type == MenuAction.CANCEL || type.name().startsWith("RUNELITE")
			|| "Examine".equalsIgnoreCase(option) || "Drop".equalsIgnoreCase(option))
		{
			return false;
		}

		// Interface clicks only matter when they are on an item.
		return (type != MenuAction.CC_OP && type != MenuAction.CC_OP_LOW_PRIORITY) || event.getItemId() > 0;
	}

	/** A jar with an impling in it, like "Gourmet impling jar" (not the empty "Impling jar"). */
	private static boolean isFilledImplingJar(String itemName)
	{
		String lower = itemName.toLowerCase(Locale.ROOT);
		return lower.endsWith(" impling jar");
	}

	/** "Gourmet impling jar" holds a "Gourmet impling". */
	private static String implingIn(String jarName)
	{
		return jarName.substring(0, jarName.length() - " jar".length());
	}

	// The new items arriving in the inventory after a Harvest, telegrab, Catch or Loot click.
	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if ((event.getContainerId() == net.runelite.api.gameval.InventoryID.INV
			|| event.getContainerId() == net.runelite.api.gameval.InventoryID.WORN) && hitless.itemsChanged(client))
		{
			countOnce(HitlessKills.VIYELDI);
		}

		if (pendingAction == null || event.getContainerId() != net.runelite.api.gameval.InventoryID.INV)
		{
			return;
		}

		if (client.getTickCount() > pendingUntilTick)
		{
			pendingAction = null;
			return;
		}

		Map<Integer, Integer> now = inventoryCounts();

		if (pendingAction == Action.LOOT_JAR)
		{
			jarLootArrived(now);
			return;
		}

		long value = 0;
		int newJars = 0;
		boolean gotAnything = false;

		for (Map.Entry<Integer, Integer> entry : now.entrySet())
		{
			int added = entry.getValue() - pendingBefore.getOrDefault(entry.getKey(), 0);

			if (added <= 0)
			{
				continue;
			}

			String itemName = NameUtil.normalize(itemManager.getItemComposition(entry.getKey()).getName());

			if (pendingJarOnly && !itemName.equalsIgnoreCase(pendingName + " jar"))
			{
				continue;
			}

			// A caught impling's jar isn't loot. The empty jar some loots hand back isn't counted either.
			if (isFilledImplingJar(itemName))
			{
				if (pendingAction == Action.CATCH)
				{
					// The jar itself says which impling was caught.
					pendingName = implingIn(itemName);
					newJars = added;
					gotAnything = true;
				}

				continue;
			}

			if ("Impling jar".equalsIgnoreCase(itemName))
			{
				continue;
			}

			gotAnything = true;
			value += priceOf(entry.getKey()) * added;
		}

		// Nothing new yet (for example, food was eaten): keep waiting.
		if (!gotAnything)
		{
			pendingBefore.clear();
			pendingBefore.putAll(now);
			return;
		}

		Action action = pendingAction;
		String name = pendingName;
		long gp = value;
		int jarsCaught = newJars;
		pendingAction = null;

		// A catch is a kill: into a jar, or with bare hands (when the loot comes out at once).
		boolean kill = action == Action.CATCH;
		boolean counted = action == Action.HARVEST && bodyAlreadyCounted(name, gp);
		boolean loot = gp > 0 && jarsCaught == 0 && !counted;

		SwingUtilities.invokeLater(() ->
		{
			if (kill)
			{
				recordKill(name);
			}

			if (jarsCaught > 0)
			{
				addJars(name, jarsCaught);
			}

			if (loot)
			{
				recordLoot(name, gp);
			}
		});
	}

	/**
	 * The inventory changed after a click on Loot. Each clicked jar that left the inventory was opened, and the new items
	 * are its loot. When several jars were opened at once, their loot is shared evenly between them. Client thread.
	 */
	private void jarLootArrived(Map<Integer, Integer> now)
	{
		for (Map.Entry<Integer, Integer> entry : pendingBefore.entrySet())
		{
			int gone = entry.getValue() - now.getOrDefault(entry.getKey(), 0);

			if (gone <= 0)
			{
				continue;
			}

			String item = NameUtil.normalize(itemManager.getItemComposition(entry.getKey()).getName());
			String name = isFilledImplingJar(item) ? implingIn(item) : "";
			int clicked = jarsClicked.getOrDefault(name, 0);
			int opened = Math.min(gone, clicked);

			if (opened > 0)
			{
				jarsOpened.merge(name, opened, Integer::sum);

				if (clicked > opened)
				{
					jarsClicked.put(name, clicked - opened);
				}
				else
				{
					jarsClicked.remove(name);
				}
			}
		}

		long value = 0;
		boolean gotAnything = false;

		for (Map.Entry<Integer, Integer> entry : now.entrySet())
		{
			int added = entry.getValue() - pendingBefore.getOrDefault(entry.getKey(), 0);

			if (added <= 0)
			{
				continue;
			}

			String item = NameUtil.normalize(itemManager.getItemComposition(entry.getKey()).getName());

			// A jar isn't loot, and neither is the empty one some loots hand back.
			if (!isFilledImplingJar(item) && !"Impling jar".equalsIgnoreCase(item))
			{
				gotAnything = true;
				value += priceOf(entry.getKey()) * added;
			}
		}

		pendingBefore.clear();
		pendingBefore.putAll(now);

		// Nothing opened yet, or its loot isn't here yet (for example, food was eaten): keep waiting.
		if (jarsOpened.isEmpty() || !gotAnything)
		{
			return;
		}

		Map<String, Integer> opened = new TreeMap<>(jarsOpened);
		long gp = value;
		jarsOpened.clear();

		if (jarsClicked.isEmpty())
		{
			pendingAction = null;
		}

		SwingUtilities.invokeLater(() -> recordJarLoot(opened, gp));
	}

	/** Item id (unnoted) to how many are in the inventory. Client thread only. */
	private Map<Integer, Integer> inventoryCounts()
	{
		return containerCounts(net.runelite.api.gameval.InventoryID.INV);
	}

	/** How many of each item a container holds, such as the inventory or a boss chest. Client thread only. */
	private Map<Integer, Integer> containerCounts(int containerId)
	{
		Map<Integer, Integer> counts = new HashMap<>();
		ItemContainer container = client.getItemContainer(containerId);

		if (container != null)
		{
			for (Item item : container.getItems())
			{
				if (item.getId() > 0 && item.getQuantity() > 0)
				{
					counts.merge(itemManager.canonicalize(item.getId()), item.getQuantity(), Integer::sum);
				}
			}
		}

		return counts;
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

		if ("showCards".equals(key) || "showPostcards".equals(key) || "showDeaths".equals(key))
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null)
				{
					panel.applyHidden();
				}
			});
		}

		// Keeps the plugin's own Settings window in step with RuneLite's settings page. Saved data (kills, cards and
		// so on, kept per account) isn't a setting, so it is skipped.
		if (event.getProfile() == null)
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null)
				{
					panel.settingsChanged(key);
				}
			});
		}
	}

	/** Whether the card collection is hidden. Cards and points are still earned and stay saved. */
	boolean hideCards()
	{
		return !config.showCards();
	}

	/** Turns an old "Hide ..." setting into its "Show ..." one (the opposite), then removes the old one. */
	private void carryOverHideSetting(String oldKey, String newKey)
	{
		String hidden = configManager.getConfiguration("monsterlog", oldKey);

		if (hidden == null)
		{
			return;
		}

		if (Boolean.parseBoolean(hidden))
		{
			configManager.setConfiguration("monsterlog", newKey, false);
		}

		configManager.unsetConfiguration("monsterlog", oldKey);
	}

	/** The plugin's settings, read through RuneLite. */
	MonsterLogConfig config()
	{
		return config;
	}

	/** Saves one setting. RuneLite's settings page shows the change too. */
	void setSetting(String key, Object value)
	{
		configManager.setConfiguration("monsterlog", key, value);
	}

	/** Puts one setting back to its default. */
	void resetSetting(String key)
	{
		configManager.unsetConfiguration("monsterlog", key);
	}

	/** Whether deaths are shown. They are still counted and saved while hidden. */
	boolean showDeaths()
	{
		return config.showDeaths();
	}

	/** Whether Death's postcards are hidden. New ones are still saved. */
	boolean hidePostcards()
	{
		return !config.showPostcards();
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
		loot.clear();
		custom.clear();
		hidden.clear();
		cardBook.clear();
		jars.clear();
		deaths.clear();
		unknownDeaths = 0;

		// Only logged in once the log has really been read, so a log that couldn't be read is never saved over.
		loggedIn = false;

		if (storage.hasAccount())
		{
			LogData data = normalized(storage.load());
			killCounts.putAll(data.kills);
			doneAt.putAll(data.doneAt);
			loot.putAll(data.loot);
			custom.addAll(data.custom);
			hidden.addAll(data.hidden);
			jars.putAll(data.jars);
			deaths.putAll(data.deaths);
			unknownDeaths = data.unknownDeaths;
			cardBook.load(data.pointed, data.cards, data.graded, data.freeGrades, data.starterGiven);
			loggedIn = true;
		}

		rebuildMaster();

		// Saved straight away, so the starter cards are only ever given once.
		if (loggedIn && cardBook.giveStarterCards(thisYear(), collectorNumber(CardBook.STARTER_CARDS[0])))
		{
			persist();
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
		String other = listName(name);

		// It goes on the monster's own entry, even if the log already has one for this name from before.
		if (!other.equals(name) && !isOnList(name) && isOnList(other))
		{
			return canonical(other);
		}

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

		// Not on the list, under this name or its other one.
		return other.equals(name) ? name : canonical(other);
	}

	private boolean isOnList(String name)
	{
		return knownNames.contains(name) || custom.contains(name);
	}

	/** What the list calls a monster that the game has another name for, like "Tekton (enraged)". Otherwise the same name. */
	static String listName(String name)
	{
		return OTHER_FORM.matcher(OTHER_NAMES.getOrDefault(name, name)).replaceFirst("");
	}

	/** Logs something that can be hit but never dies. Only the first hit counts. Swing thread. */
	private void recordFirstHit(String name)
	{
		if (!loggedIn)
		{
			loadAccount();
		}

		if (loggedIn && !killCounts.containsKey(name))
		{
			recordKill(name);
		}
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

		// Unless you added it to the list yourself.
		if ((OBJECTS.contains(rawName) || BOSS_PIECES.containsKey(rawName)) && !custom.contains(rawName))
		{
			return;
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

		// Only the first time, so one fight doesn't keep adding two kills. An egg the player removed stays removed.
		if (DAGANNOTH_SPAWN.equalsIgnoreCase(name) && !killCounts.containsKey(DAGANNOTH_EGG)
			&& !hidden.contains(DAGANNOTH_EGG))
		{
			recordKill(DAGANNOTH_EGG);
		}
	}

	/** The player caught implings into jars: the loot from that many jars will count. Call on the Swing thread. */
	private void addJars(String rawName, int count)
	{
		if (loggedIn)
		{
			jars.merge(canonical(rawName), count, Integer::sum);
			persist();
		}
	}

	/**
	 * Adds the loot of jars just opened (how many of each impling's). Bought jars don't count: only as many jars as the
	 * player caught give loot, and each caught jar counts once. Call on the Swing thread.
	 */
	private void recordJarLoot(Map<String, Integer> opened, long gp)
	{
		int total = 0;

		for (int count : opened.values())
		{
			total += count;
		}

		for (Map.Entry<String, Integer> entry : opened.entrySet())
		{
			int caught = useJars(entry.getKey(), entry.getValue());
			long share = gp * caught / total;

			if (share > 0)
			{
				recordLoot(entry.getKey(), share);
			}
		}
	}

	/** Uses up jars the player caught, and returns how many there were, at most the number asked for. Swing thread. */
	private int useJars(String rawName, int count)
	{
		String name = canonical(rawName);
		int left = jars.getOrDefault(name, 0);
		int used = Math.min(left, count);

		if (used < count)
		{
			log.debug("Monster Log: {} {} jar(s) not caught by the player, so their loot doesn't count", count - used, name);
		}

		if (used == 0)
		{
			return 0;
		}

		if (left > used)
		{
			jars.put(name, left - used);
		}
		else
		{
			jars.remove(name);
		}

		persist();
		return used;
	}

	/** Adds loot value to a monster's total. Call on the Swing thread. */
	private void recordLoot(String rawName, long gp)
	{
		if (!loggedIn)
		{
			return;
		}

		String name = canonical(rawName);
		long total = loot.getOrDefault(name, 0L) + gp;

		// A correction can come right after the total was cleared by hand, so it never goes below 0.
		if (total > 0)
		{
			loot.put(name, total);
		}
		else
		{
			loot.remove(name);
		}

		persist();
		refreshPanel();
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
		loot.remove(name);
		jars.remove(name);
		hidden.add(name);

		rebuildMaster();
		persist();
		refreshPanel();
	}

	/** Sets a monster's loot value by hand (green monsters, or any that already have loot). Zero clears it. */
	public void setLoot(String name, long gp)
	{
		if (!loggedIn || (!killCounts.containsKey(name) && !loot.containsKey(name)))
		{
			return;
		}

		if (gp > 0)
		{
			loot.put(name, gp);
		}
		else
		{
			loot.remove(name);
		}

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
			// Reset kills starts the monster over, loot total included.
			killCounts.remove(name);
			doneAt.remove(name);
			loot.remove(name);
			jars.remove(name);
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
		merged.savedAt = System.currentTimeMillis();
		MonsterLogStorage.merge(merged, imported);

		killCounts.clear();
		killCounts.putAll(merged.kills);
		doneAt.clear();
		doneAt.putAll(merged.doneAt);
		loot.clear();
		loot.putAll(merged.loot);
		custom.clear();
		custom.addAll(merged.custom);
		hidden.clear();
		hidden.addAll(merged.hidden);
		jars.clear();
		jars.putAll(merged.jars);
		deaths.clear();
		deaths.putAll(merged.deaths);
		unknownDeaths = merged.unknownDeaths;
		cardBook.load(merged.pointed, merged.cards, merged.graded, merged.freeGrades, merged.starterGiven);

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

		// On the web client's own threads: the check waits for the wiki's answers, and RuneLite's shared background worker
		// has other plugins' work to do meanwhile.
		okHttpClient.dispatcher().executorService().execute(() ->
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

	/** Reads the saved monster list and the starter list. */
	private void loadKnownNames()
	{
		knownNames.addAll(monsterListService.loadCached());

		// The starter list bundled with the plugin is added every time, so a newer one
		// reaches existing players too. Removed entries stay removed.
		knownNames.addAll(monsterListService.loadSnapshot());

		// Monsters no longer in the game come off, except (in rebuildMaster) ones the player killed or added by hand.
		for (String retired : monsterListService.loadRetired())
		{
			knownNames.remove(retired);
		}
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
		out.starterGiven = in.starterGiven;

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

		if (in.freeGrades != null)
		{
			out.freeGrades = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

			for (String name : in.freeGrades)
			{
				String clean = NameUtil.normalize(name);

				if (!clean.isEmpty())
				{
					out.freeGrades.add(clean);
				}
			}
		}

		if (in.jars != null)
		{
			for (Map.Entry<String, Integer> entry : in.jars.entrySet())
			{
				String name = NameUtil.normalize(entry.getKey());

				if (!name.isEmpty() && entry.getValue() != null && entry.getValue() > 0)
				{
					out.jars.merge(name, entry.getValue(), Integer::sum);
				}
			}
		}

		if (in.deaths != null)
		{
			for (Map.Entry<String, Integer> entry : in.deaths.entrySet())
			{
				String name = NameUtil.normalize(entry.getKey());

				if (!name.isEmpty() && entry.getValue() != null && entry.getValue() > 0)
				{
					out.deaths.merge(name, entry.getValue(), Integer::sum);
				}
			}
		}

		out.unknownDeaths = Math.max(0, in.unknownDeaths);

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

		if (in.loot != null)
		{
			for (Map.Entry<String, Long> entry : in.loot.entrySet())
			{
				String name = NameUtil.normalize(entry.getKey());

				if (!name.isEmpty() && entry.getValue() != null && entry.getValue() > 0)
				{
					out.loot.merge(name, entry.getValue(), Long::sum);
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

		out.joinAvatars();
		return out;
	}

	private LogData snapshot()
	{
		LogData data = new LogData();
		data.kills.putAll(killCounts);
		data.loot.putAll(loot);
		data.pointed.addAll(cardBook.pointed);
		data.cards.addAll(cardBook.cards);
		data.graded.putAll(cardBook.graded);
		data.freeGrades = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		data.freeGrades.addAll(cardBook.freeGrades);
		data.starterGiven = cardBook.starterGiven;
		data.jars.putAll(jars);
		data.deaths.putAll(deaths);
		data.unknownDeaths = unknownDeaths;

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
		awardCards();
		updateTileMarks();
		updateTracker();

		if (panel != null)
		{
			panel.refreshCards();
			panel.setLoot(loot);
			panel.setDeaths(deaths, unknownDeaths);
			panel.rebuild(masterList, killCounts, doneAt);
			panel.setProgress(killCounts.size(), listSize());
		}
	}

	/**
	 * Tells the ground-circle overlay which monsters are still red: on the list but not green logged.
	 * Names are lower case so the game's capital letters don't matter. Nothing is circled when logged out.
	 */
	private void updateTileMarks()
	{
		Set<String> red = new HashSet<>();

		if (loggedIn)
		{
			for (String name : masterList)
			{
				if (!killCounts.containsKey(name))
				{
					red.add(name.toLowerCase(Locale.ROOT));
				}
			}
		}

		tileOverlay.setUnlogged(java.util.Collections.unmodifiableSet(red));
	}

	/** Gives the on-screen tracker its numbers: the same totals as the side panel and the Overview. */
	private void updateTracker()
	{
		if (!loggedIn)
		{
			trackerOverlay.setStats(null);
			return;
		}

		long kills = 0;

		for (Integer count : killCounts.values())
		{
			kills += count == null ? 0 : count;
		}

		long lootSum = 0;

		for (Long value : loot.values())
		{
			lootSum += value == null ? 0 : value;
		}

		long deathSum = unknownDeaths;

		for (Integer count : deaths.values())
		{
			deathSum += count == null ? 0 : count;
		}

		trackerOverlay.setStats(new MonsterLogTrackerOverlay.Stats(killCounts.size(), listSize(), kills, lootSum, deathSum));
	}

	// ---- Deaths ----

	// A death from poison, venom or another hurt-over-time effect goes to the last monster that hit you, if it hit you
	// within this many game ticks (about 2 minutes).
	private static final int OVER_TIME_TICKS = 200;
	// The hit that killed you is the last one, landing just before you die.
	private static final int KILLING_HIT_TICKS = 3;
	// Hits that keep hurting after the attack: poison, venom, disease, burn and bleed.
	private static final Set<Integer> OVER_TIME = Set.of(HitsplatID.POISON, HitsplatID.VENOM, HitsplatID.DISEASE,
		HitsplatID.BURN, HitsplatID.BLEED);
	// Hitsplats that don't take hitpoints.
	private static final Set<Integer> NOT_DAMAGE = Set.of(HitsplatID.HEAL, HitsplatID.CYAN_UP, HitsplatID.CYAN_DOWN,
		HitsplatID.PRAYER_DRAIN, HitsplatID.SANITY_DRAIN, HitsplatID.SANITY_RESTORE, HitsplatID.DISEASE_BLOCKED);

	/** Remembers what hurt you, so a death can be put on the monster that caused it. Client thread. */
	private void noteHitOnMe(Hitsplat hit)
	{
		int type = hit.getHitsplatType();

		if (hit.getAmount() <= 0 || NOT_DAMAGE.contains(type))
		{
			return;
		}

		lastDamageTick = client.getTickCount();
		lastDamageOverTime = OVER_TIME.contains(type);
		lastDamageBy = lastDamageOverTime ? null : attackerName();

		if (lastDamageBy != null)
		{
			lastHitBy = lastDamageBy;
			lastHitByTick = lastDamageTick;
		}
	}

	private void forgetHitsOnMe()
	{
		lastDamageTick = -1;
		lastDamageOverTime = false;
		lastDamageBy = null;
		lastHitBy = null;
		lastHitByTick = -1;
	}

	/**
	 * You died: works out what killed you and counts it. The game doesn't say, so this is a guess, in this order:
	 * the monster attacking you when the killing hit landed, then a monster attacking you now, then (for poison and
	 * the like) the last monster that hit you if it was recent. Anything else is Unknown. Client thread.
	 */
	private void onMyDeath()
	{
		int now = client.getTickCount();
		boolean recentHit = lastDamageTick >= 0 && now - lastDamageTick <= KILLING_HIT_TICKS;
		String killer = recentHit && !lastDamageOverTime ? lastDamageBy : null;

		if (killer == null)
		{
			killer = attackerName();
		}

		if (killer == null && lastDamageOverTime && lastHitBy != null && now - lastHitByTick <= OVER_TIME_TICKS)
		{
			killer = lastHitBy;
		}

		log.debug("Monster Log: died, killed by {}", killer == null ? "unknown" : killer);
		forgetHitsOnMe();
		String name = killer;
		SwingUtilities.invokeLater(() -> recordDeath(name));
	}

	/** The name of the monster most likely attacking you now, or null. */
	private String attackerName()
	{
		NPC npc = attacker();

		if (npc == null)
		{
			return null;
		}

		String name = NameUtil.normalize(npc.getName());
		return name == null || name.isEmpty() || name.equals("null") ? null : name;
	}

	/**
	 * The monster most likely attacking you now: the one you're fighting, if it is fighting you back, or else the
	 * nearest monster with a combat level that has you as its target. Never your own pet. Null if there is none.
	 */
	private NPC attacker()
	{
		Player me = client.getLocalPlayer();

		if (me == null)
		{
			return null;
		}

		NPC pet = client.getFollower();
		Actor target = me.getInteracting();

		if (target instanceof NPC && target != pet && target.getInteracting() == me)
		{
			return (NPC) target;
		}

		WorldView view = client.getTopLevelWorldView();

		if (view == null)
		{
			return null;
		}

		WorldPoint here = me.getWorldLocation();
		NPC nearest = null;
		int nearestDistance = Integer.MAX_VALUE;

		for (NPC npc : view.npcs())
		{
			if (npc == null || npc == pet || npc.getInteracting() != me || npc.getCombatLevel() <= 0)
			{
				continue;
			}

			WorldPoint there = npc.getWorldLocation();
			int distance = here == null || there == null ? Integer.MAX_VALUE : here.distanceTo(there);

			if (nearest == null || distance < nearestDistance)
			{
				nearest = npc;
				nearestDistance = distance;
			}
		}

		return nearest;
	}

	/** Counts a death against the monster that caused it, or as Unknown when rawName is null. Swing thread. */
	private void recordDeath(String rawName)
	{
		if (!loggedIn)
		{
			loadAccount();

			if (!loggedIn)
			{
				return;
			}
		}

		if (rawName == null)
		{
			unknownDeaths++;
		}
		else
		{
			deaths.merge(canonical(BOSS_PIECES.getOrDefault(rawName, rawName)), 1, Integer::sum);
		}

		refreshPanel();

		try
		{
			persist();
		}
		catch (RuntimeException e)
		{
			log.warn("Monster Log: could not save after a death", e);
		}
	}

	/** How many times a monster has killed you. Null gives the Unknown deaths. */
	int deathCount(String name)
	{
		if (name == null)
		{
			return unknownDeaths;
		}

		Integer count = deaths.get(name);
		return count == null ? 0 : count;
	}

	/** Sets by hand how many times a monster has killed you. Null sets the Unknown deaths. Zero clears it. */
	public void setDeathCount(String name, int count)
	{
		if (!loggedIn)
		{
			return;
		}

		if (name == null)
		{
			unknownDeaths = Math.max(0, count);
		}
		else if (count > 0)
		{
			deaths.put(name, count);
		}
		else
		{
			deaths.remove(name);
		}

		persist();
		refreshPanel();
	}

	// ---- Cards ----

	/** Gives the card and point of each green logged monster on the official list that hasn't given them yet. */
	private void awardCards()
	{
		if (loggedIn && cardBook.award(killCounts.keySet(), knownNames::contains))
		{
			persist();
		}
	}

	/**
	 * What marking a monster as done would give right now, as a sentence. Empty if that is nothing new, if the monster
	 * isn't on the official list (yet), or if the card collection is hidden.
	 */
	public String markingGives(String name)
	{
		if (!loggedIn || !config.showCards() || !knownNames.contains(name))
		{
			return "";
		}

		boolean card = !cardBook.cards.contains(name);
		boolean point = !cardBook.pointed.contains(name);
		return card && point ? "You get its card and 1 point." : card ? "You get its card." : point ? "You get 1 point." : "";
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

	/** The grade of a card you own (year graded and collector number), or null if it is not graded. */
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

	private static int thisYear()
	{
		return java.time.LocalDate.now().getYear();
	}

	/** Whether a card can be graded now: enough points, and a card that isn't graded yet. */
	public boolean canGradeCard()
	{
		return loggedIn && cardBook.canGrade();
	}

	/** Spends 5 points on grading a card you own. False if that can't be done. */
	public boolean gradeCard(String name)
	{
		if (!loggedIn || !cardBook.grade(name, thisYear(), collectorNumber(name)))
		{
			return false;
		}

		persist();
		refreshCards();
		return true;
	}

	/** Takes a card out of its case and gives the 5 points back. */
	public void ungradeCard(String name)
	{
		if (loggedIn && cardBook.ungrade(name))
		{
			persist();
			refreshCards();
		}
	}

	/** How many of your cards are graded. */
	public int cardsGraded()
	{
		return cardBook.graded.size();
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

	/** Every card there is, A to Z: one for every monster on the official list, plus any you own that isn't on it. */
	public java.util.List<String> cardAllNames()
	{
		java.util.Set<String> all = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		all.addAll(knownNames);
		all.addAll(cardBook.cards);
		return new java.util.ArrayList<>(all);
	}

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

	/** Kills logged for a card's monster (0 if none). */
	public int cardKills(String name)
	{
		Integer kills = killCounts.get(name);
		return kills == null ? 0 : kills;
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

	/** Whether the Monster Log window skips the book opening animation (the box in the window). */
	public boolean skipBookOpening()
	{
		return config.skipBookOpening();
	}

	/** Saves the window's Skip book opening box. */
	public void setSkipBookOpening(boolean skip)
	{
		configManager.setConfiguration("monsterlog", "skipBookOpening", skip);
	}

	/** Whether the card collection window skips its binder opening animation (its own Skip book opening box). */
	public boolean skipCardOpening()
	{
		return config.skipCardOpening();
	}

	/** Saves the card collection window's Skip book opening box. */
	public void setSkipCardOpening(boolean skip)
	{
		configManager.setConfiguration("monsterlog", "skipCardOpening", skip);
	}

	/** What the Monster Log window's boxes show under each name: kills, loot, deaths (its Show in boxes ticks). */
	public boolean[] boxShows()
	{
		return new boolean[]{config.boxKills(), config.boxLoot(), config.boxDeaths()};
	}

	/** Saves the window's Show in boxes ticks. */
	public void setBoxShows(boolean kills, boolean loot, boolean deaths)
	{
		configManager.setConfiguration("monsterlog", "boxKills", kills);
		configManager.setConfiguration("monsterlog", "boxLoot", loot);
		configManager.setConfiguration("monsterlog", "boxDeaths", deaths);
	}

	/** Whether the card grading animation is on. */
	public boolean gradingAnimationEnabled()
	{
		return config.rollAnimation();
	}

	/**
	 * The facts on a card (combat level, hitpoints, max hit, examine): the wiki's once downloaded, otherwise the
	 * starter list's numbers without examine text. Null if neither has any yet.
	 */
	public CardArt.Info cardInfo(String name)
	{
		CardArt.Info info = cardArt == null ? null : cardArt.info(name);
		return info != null ? info : starterFacts.get(name);
	}

	/** One of a card's numbers: 0 combat level, 1 hitpoints, 2 max hit. 0 if it has none, or if it isn't known yet. */
	public int cardStat(String name, int which)
	{
		CardArt.Info info = cardInfo(name);
		return info == null ? 0 : which == 0 ? info.combat : which == 1 ? info.hitpoints : info.maxHit;
	}

	/** Whether a card's numbers are known yet. */
	public boolean cardStatsKnown(String name)
	{
		return cardInfo(name) != null;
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
}
