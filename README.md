# Monster Log (RuneLite plugin)

A collection-log-style checklist of every monster and NPC in OSRS. Everything
starts red; when you kill one it turns green and shows a kill count. NPCs you
can't kill (shopkeepers, quest NPCs) are marked green by hand.

## Where the list comes from
Two sources, merged into one saved list (nothing is ever removed by a
refresh):
1. **A starter list bundled in the plugin** (`monster-snapshot.json`). It is
   read every time the plugin starts and only ever adds names, so a newer
   starter list reaches existing players too. It is updated by hand (see
   `tools/README.md`).
2. **The OSRS Wiki directly**, checked weekly if the player turned downloads
   on (pages using the Monster or NPC infobox). Only brand-new names are
   looked at: the plugin opens each new page and adds the name only if its
   hitpoints are a number above zero or an infinity sign. Names the starter
   list marks as "excluded" are skipped without a lookup. At most 500 new
   names are looked up per check, in batches of 50 pages.

Downloads are **off by default**, as the Plugin Hub requires for anything
that contacts a third-party server. With them off, the plugin uses only the
starter list and the player's saved list.

### What stays off the list
Monsters and NPCs with no hitpoints value on the wiki are left off, because
they can't be killed. Two lists you control sit in `tools/overrides.json`:
`include` (keep a name even without hitpoints, e.g. chinchompas) and
`exclude` (always leave a name off). The wiki's own "removed content" tags are
deliberately not used. Existing players' lists never lose entries on their
own; this only changes what gets added.

The saved list is cached in the plugin's data folder
(`~/.runelite/plugin-data/monster_log/master-list.json`). It's
only a cache, so losing it is harmless. If a download fails, the panel shows
a message and a Retry button, and keeps your saved list.

The wiki requests were written from the documented API and are untested end
to end (my sandbox couldn't reach the wiki). Run it once in the dev client
and confirm a few thousand names appear. If not, check the template names in
`MonsterListService.java` and `tools/generate_monster_list.py`.

## What counts as a kill
Only NPCs you hit at least once count, so other players' kills in view don't
turn entries green. It uses RuneLite's hitsplat event to tell your hits.

## Filters
Search box, a status dropdown (All, Done, To do), a sort box beside it (A to
Z in letter groups, Most kills, Least kills, or the 20 most recent), and a
summary like "412 / 5,300 done (7.8%)". The list is virtualized, so it stays
fast with thousands of entries.

## New-entry sound
Settings: Play sound, and a Sound dropdown with three choices: Low Alchemy,
Magic tree shimmer, and Unique drop (the default). Picking one plays a
preview. These are the game's own sound effects, so they follow your in-game
sound effect volume. IDs (98, 3134, 6765) are from the OSRS Wiki's "List of
sound IDs".

## Network use
The plugin only talks to the OSRS Wiki (oldschool.runescape.wiki), to download
monster and NPC names. The wiki's server can see the player's IP address; no
account, character or game data is sent. The **Download monster list**
setting is off by default, and it carries the Plugin Hub's required
IP-address warning.

## Names
Names from the wiki, the starter list, the game and imported files are
cleaned the same way (`NameUtil.java`): color tags removed, non-breaking
spaces, curly apostrophes and fancy dashes made plain, extra spaces
collapsed. This stops entries missing a match over invisible differences.

## Your data
- Each OSRS account has its own log (kills, monsters you removed, monsters
  you added). It's stored in RuneLite's per-account settings, so it follows
  RuneLite's profile sync.
- A few seconds after a change, a safety copy is written to
  `~/.runelite/plugin-data/monster_log/backups/<account>.json` (the plugin's
  own data folder), using a temp file and an atomic swap, with the previous good
  version kept as `.bak`.
- If your settings are ever empty or unreadable, the log is restored from
  that safety copy. Unreadable settings are kept under a `.unreadable` key
  instead of being thrown away.
- Export log / Import log save and load a backup file. Import merges: nothing
  is removed and the higher kill count wins.
- Not logged in yet? The panel asks you to log in, since the log belongs to
  an account.

## New-monster banner
The first time you log a monster, a banner styled like the in-game
collection log popup appears at the top of the game screen: a stone frame
with corner plates, "Monster log" in the title bar, "New Entry:" in orange,
and the monster's name in white. It fades in and out, and if several
monsters are logged in a row they show one after another. In the plugin's
settings you can turn it off and set how long it stays (2-10 seconds). Hold
Alt and drag to move it. It's a RuneLite overlay drawn to look like the
popup, not the game's own popup, which plugins can't create. It also fires,
with the sound, when you turn a red entry green by hand (Mark as done).

The drawing code is in `BannerPainter.java`, which has no RuneLite
dependencies, so you can tweak colors and sizes and test-render it on its own.

## Ranks and trophies
Your progress earns trophy ranks, from Cabbage up to Third Age. A rank is
earned when the share of the list you have done reaches its percent. **A rank,
once earned, is never lost**: the highest one reached is saved for each
account, even if the list later grows or you remove monsters. "(t)" means gold
trim.

| Rank | Percent | | Rank | Percent |
|---|---|---|---|---|
| Cabbage | 0% | | Rune (t) | 66% |
| Wood | 1% | | Dragon | 74% |
| Bronze | 2% | | Dragon (t) | 82% |
| Bronze (t) | 3% | | Gilded | 90% |
| Iron | 5% | | Third Age | 100% |
| Iron (t) | 8% | | | |
| Steel | 11% | | | |
| Steel (t) | 15% | | | |
| Black | 19% | | | |
| Black (t) | 24% | | | |
| Mithril | 30% | | | |
| Mithril (t) | 36% | | | |
| Adamant | 43% | | | |
| Adamant (t) | 50% | | | |
| Rune | 58% | | | |

- **Panel:** your current rank's trophy and ribbon sit in the top right of the
  panel, with the word "Rank" under it. Clicking it opens the Trophy case.
- **Trophy case:** the Trophy case button opens a separate window (it doesn't
  block the game) showing all 20 trophies. Earned ones are in color, your
  current one has a gold border, and the rest are greyed out with the percent
  and number of monsters they need. The top shows your progress and how many
  more monsters the next trophy needs.
- **New rank:** when a kill (or marking a monster done) earns a rank, a banner
  with the trophy appears, plus a chat message and the same sound as a new
  entry. It never fires on login, import, a list refresh or Reset ranks.
- **Reset ranks:** a button in the Trophy case window. It sends your rank back
  to Cabbage and then gives you the rank your current progress earns.
- **Settings:** Rank banner, Rank chat message, and Show rank trophy in panel
  (turn it off to hide the corner trophy; ranks are still earned and the
  Trophy case button still works).
- **Safeguard:** ranks are only awarded once the list has at least 500 names,
  so an empty or broken list can't hand out trophies that can't be taken back.
- **Your data:** the saved rank is part of each account's log, so it is kept
  in Export log / Import log (the higher rank wins when merging) and in the
  safety copy.

![The Trophy case window next to the Monster Log panel](docs/trophy-case.png)

## Editing while you play
Right-click any entry: Mark as done (or Reset kills for that one entry), Set
kill count..., Remove from list. "Add monster" adds anything by name. There
is deliberately no reset-all button.

## The list only changes when you change it
- A wiki refresh only adds names. If something is renamed or dropped from the
  wiki, your copy keeps it until you remove it.
- Entries you removed stay removed, whatever a refresh from the wiki or the
  starter list returns, and whatever capital letters it uses.
  Only monsters that were never on your list can be added by a refresh. Add a
  removed one again, or kill it, to restore it.
- Anything you kill that isn't on the list gets added automatically.

## Running it locally
1. Install JDK 11 and IntelliJ IDEA Community.
2. Clone or download `https://github.com/runelite/example-plugin`, and open it
   in IntelliJ as a Gradle project.
3. Delete its `src/main/java/com/example` and `src/test/java/com/example`
   folders, then copy this project's files over it: `src/`, `build.gradle`,
   `settings.gradle`, `runelite-plugin.properties`, `icon.png`, `LICENSE`,
   `README.md`, `.gitignore`. (Keep the template's `gradlew`, `gradlew.bat` and
   `gradle/` folder.)
4. Run `MonsterLogPluginTest` (in `src/test/java/com/monsterlog`), or run
   `./gradlew run` from the project folder.
5. Log in with the steps at
   https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts

## Before you submit to the Plugin Hub
- Build and run it in the RuneLite dev client. It hasn't been compiled
  against RuneLite yet.
- Replace the placeholders: `author` in `runelite-plugin.properties`, the
  name in `LICENSE` and the User-Agent in
  `MonsterListService.java`.
- Generate the bundled snapshot (see `tools/README.md`).
- Start from RuneLite's `example-plugin` template for the repo layout, and
  check `pluginMainClass` in its `build.gradle`.
- File access uses RuneLite's `Filepath` and `Filepath.Chooser`, and Gson comes
  from injection, as the Plugin Hub's guidelines require.
- When you open the pull request on runelite/plugin-hub, end its description
  with `Generated-by: Claude Code`.
