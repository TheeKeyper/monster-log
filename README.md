# Monster Log

A collection-log-style checklist of every killable monster in Old School
RuneScape. Everything starts red. When you kill a monster it turns green and
shows how many you've killed. Things you can't kill (shopkeepers, quest NPCs)
aren't on the list.

## What it does
- Shows every killable monster in a side panel: red until you kill it, green
  with a kill count after.
- Pops up a banner and plays a sound the first time you kill a new monster,
  and can post a chat message.
- Gives you trophy ranks as you finish more of the list, from Cabbage up to
  Third Age.
- Keeps a separate log for each of your OSRS accounts.

## Using it
- **Overview:** click the Monster Log book icon at the top of the panel to open
  a window with your progress, rank, how many monsters are done and to do,
  your total kills and your 10 highest kill counts.
- **Search and filter:** type in the search box, pick All, Done or To do, and
  choose a sort: A to Z (in letter groups), Most, Least or Recent.
- **Right-click an entry:** Mark as done (or Reset kills), Open wiki page, Set
  kill count..., or Remove from list.
- **Add monster:** adds anything by name, for something that isn't on the list.
- **More...:** Refresh list, Export log and Import log.
- **Trophy case:** opens a window showing all 20 trophies.

## What counts as a kill
Only NPCs you hit at least once count, so other players' kills nearby don't
turn entries green.

## The list only changes when you change it
- Updates only add names. If a monster is renamed or dropped from the wiki,
  your copy keeps it until you remove it.
- Entries you removed stay removed.
- Anything you kill that isn't on the list is added automatically.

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
  so a missing or broken list can't hand out trophies by mistake.
- **Your data:** the saved rank is part of each account's log, so it is kept
  in Export log / Import log (the higher rank wins when merging) and in the
  safety copy.

![The Trophy case window next to the Monster Log panel](docs/trophy-case.png)

## Settings
- Play sound, and a Sound choice (Low Alchemy, Magic tree shimmer or Unique
  drop). These are the game's own sound effects, so they follow your in-game
  sound effect volume.
- New-entry banner on or off, and how long it stays (2-10 seconds). Hold Alt
  and drag it to move it.
- Chat message on a new kill.
- Rank banner, Rank chat message, and Show rank trophy in panel.
- **Download monster list** (off by default): once a week, checks the OSRS Wiki
  for new monsters and adds them. See Network use below.

## Network use
Nothing is sent anywhere unless you turn on **Download monster list**. With it
off, the plugin uses only the starter list that comes with it and your saved
list. With it on, the plugin contacts the OSRS Wiki
(oldschool.runescape.wiki) to look up new monster names. The wiki's server can
see your IP address. No account, character or game data is sent.

## Your data
- Each OSRS account has its own log (kills, monsters you removed, monsters you
  added). It is stored in RuneLite's per-account settings.
- A few seconds after a change, a safety copy is saved in the plugin's own
  data folder inside your RuneLite folder. If your settings are ever
  empty or unreadable, the log is restored from it.
- Export log and Import log (under More...) save and load a backup file.
  Import merges: nothing is removed, and the higher kill count and rank win.
- If you aren't logged in yet, the panel asks you to log in, since the log
  belongs to an account.

## Contributing
Building and running the plugin yourself is covered in
[CONTRIBUTING.md](CONTRIBUTING.md).
