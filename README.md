# Monster Log

A collection-log-style checklist of every killable monster and NPC in Old School
RuneScape. Every name on the list starts out red. When you kill a monster/NPC, the name turns green and
tracks how many of each you've killed. Things you can't kill (shopkeepers, some quest NPCs, etc.)
aren't on the list. It's called **Monster Log** when you search for it in RuneLite, and **Death's Monster Log** in game.

![The Monster Log side panel](docs/side-panel.png)


## What it does

* Shows every killable monster/NPC in a side panel: names on the list are red until you kill that monster/NPC, then turn green
with a kill count after.
* Pops up a banner, like the collection log, and plays a sound the first time you kill a new monster. It can also post a chat message.
* Adds up the Grand Exchange value of the loot each monster drops for you, with a total for
your whole log, including loot from Harvesting sea monsters and from looting impling jars you caught. Values
are priced when the loot drops (with the High Alchemy value if there is no Grand Exchange price) and start counting from the update that added them. Click
**click to switch** above the side panel list to show loot values instead of kill counts.
* Catching an impling (in a jar or with bare hands) counts as a kill of that impling. The loot from a jar only counts if you
caught the impling yourself (see What counts as a kill).
* Counts how many times you die and works out which monster killed you (see Deaths).
* Draws a thin colored circle on the ground under monsters/NPCs you haven't green logged yet, so you can spot new ones in game. Green logged monsters show nothing.
* Shows a tracker above the chat box while you play, with how much of your log is done, your total kills, loot value and deaths. You can turn it off or move it (see Settings).
* Gives you the card of every new monster/NPC you log, and points to have your cards graded (see Card collection).
* Brings you postcards from Death with lore, updates and news about the Monster Log.
* Keeps a separate log for each of your OSRS accounts.

![The new entry banner](docs/new-entry-banner.png)

![Red circles under monsters you haven't logged yet](docs/ground-circles.png)

![The on-screen tracker above the chat box](docs/tracker.png)


## Using it

* **Overview:** click the **Overview** button, the book logo or the title at the top of the panel to open
a window with your progress, how many monsters are done and to do, your
total kills, your deaths, the points and cards you have earned, how many of your
cards are graded, your total loot value, and your top 10 monsters, sorted
by Most kills, Most loot or Most deaths, or the 10 you logged most recently (Most recent). The top 10 are in boxes like
Death's Monster Log, two across, each with the monster's picture and its place (#1 to #10) in the corner.

![The Overview window](docs/overview.png)

* **Search and filter:** type in the search box, pick All, Done or To do, and
choose a sort: A to Z (in letter groups), Most, Least or Recent.
* **Right-click an entry:** Mark as done (or Reset kills), Open wiki page, View
card (a preview of that monster's card, even if you don't own it),
Edit kill count..., Edit loot value... (for green monsters, and any monster that already has loot; you can type amounts like 500k or 1.2m), Edit death count..., or Remove from list. Mark as done always asks first, since the card and point it gives are yours for good. Reset kills also clears that monster's loot total.
* **Your progress:** under the title, a bar shows how many monsters/NPCs you have logged, with the percent on the left
and the count on the right. Under it are your total loot value and your deaths in two boxes (very big loot totals are
written short, like 10.5M gp; hover for the full amount). Under the Death's Monster Log button, the smaller buttons each
have an icon over a short name: **Overview**, **Cards** and **Refresh**, then **Expand all**, **Settings** and **More...**
* **Death's Monster Log:** the big button at the top opens a bigger window in the style of the game's
collection log. Each time it opens, the purple book with Death's note on the cover swings open and its pages fade into
the log (2 seconds; click to skip it, or tick **Skip book opening** at the bottom of the window to always skip it). Tabs across the top pick what you see: **A to Z** (everything), **Done**, **To do**, and four ranked lists across all
letters: **Most kills**, **Most loot**, **Most deaths** (the monsters/NPCs that have killed you the most) and **Most recent**, each
showing your top 100. Type in the search box at the top right to find a name. The letters
run down the left as "Monsters: A" to "Monsters: #", under "Monsters: All" at the top, each with how many are done:
white when none are, yellow when some are and green when all are. Click a letter, or All for every letter at once, to
see its monsters/NPCs in a grid of boxes, 4 across, under a line with its logged count, kills, loot and deaths; scroll with the mouse wheel or the scroll bar. A logged
box shows the name in white, a green check and as much of the monster's picture from the OSRS Wiki as fits well (see
**Download card pictures** under Settings); the rest show a grey name and "0 kills". Right-click a box for the same
menu as the panel. Use the **Show in boxes** ticks over the grid to pick which numbers each box shows under the name:
kills, loot value and deaths (kills and loot to start with). Hover a box to see its full name. Along the bottom are the overall progress bar, your total loot value and deaths, Refresh list and
Add monster.

![Death's Monster Log, open on the A to Z tab with monster pictures](docs/log-book-open.png)

![Death's Monster Log up close: logged monsters show their picture, kills and loot](docs/log-book-boxes.png)

* **Postcards from Death:** **Death's Postcards** under **More...** opens Death's postcards, numbered #1, #2 and so on, oldest first. The window opens on the oldest postcard. When some are unread, it says how many, like "Death's Postcards (1)", and the unread ones are marked New. Pick a postcard on the left to
read it, and click the card or press **Turn over** to see the picture on the
front. New postcards come with plugin updates, so nothing is downloaded. Each
postcard is dated the day you got it: the day you installed the plugin, or the
day an update brought it.

![Postcards from Death](docs/postcards.png)

* **Cards:** the button next to Overview opens Death's Card Collection (see
Card collection).
* **Expand all / Collapse all** (in the panel): one button that opens or closes
every letter group. It says Collapse all when every group is open, and Expand
all otherwise.
* **Refresh:** checks for new monsters now (see Network use).
* **Settings:** opens every Monster Log setting in one window, and says where the same settings are in RuneLite.
* **More...:** Death's Postcards (see Postcards from Death), Quick Guide and Tips (a short how-to that opens as a message), Add
monster (adds anything by name, for something that isn't on the list), Export log and Import log.

The Quick Guide and Tips also remind you: every new monster/NPC logged gives you its card and 1 point, and 5 points pay
to grade a card.

## What counts as a kill

A kill only counts if you hit the NPC at least once before it dies, so other players' kills nearby don't
turn entries green.

Catching an impling counts as a kill. Looting an impling jar only adds its loot if you caught the impling yourself. Jars you
caught and jars you bought are exactly the same item, so the plugin keeps count: every impling it sees you catch in a jar
lets the loot of one jar of that kind count. Any more than that were bought. Jars you already had before this was
added don't count either (you can add their loot yourself with Edit loot value...).

## Deaths

Every time you die, the Monster Log counts it against the monster that killed you. The game doesn't say what killed you,
so the plugin makes its best guess, in this order:

1. The monster attacking you when the hit that killed you landed.
2. A monster attacking you when you died: the one you were fighting, if it was fighting back, or else the nearest one
attacking you (never your pet).
3. If poison, venom, burn, bleed or disease killed you, the last monster that hit you, if that was in the last 2 minutes.

Anything else counts as Unknown. Your deaths show in red in the side panel, in the Overview and in Death's Monster Log,
where the Most deaths tab ranks the monsters that have killed you the most. In the Overview, pick **Sort: Most deaths** to see your top 10
killers, with Unknown in its own spot under them. If a count is wrong, right-click the monster and pick
**Edit death count...** (for Unknown, right-click it in the Overview).

## The list only changes when you change it

* Updates only add names. If a monster is renamed or dropped from the wiki,
your copy keeps it until you remove it.
* Entries you removed stay removed until you manually add them back to the list or kill them in game.
* Anything you kill that isn't on the list is added automatically.

## Card collection

Every new monster/NPC you log gives you **its card and 1 point**, once ever. Monsters that are already green in your log,
and ones you mark as done, count too.
Resetting or removing a monster never takes its card or point away, and logging it again never gives them a second time.
A name you add yourself gives its card and point only once that name appears on the
official list.

* **Starter cards:** every new player starts with five free cards: a graded Gem Mint 10
Giant rat, a Goblin, a Man, a Woman and a Chicken. Logging one of them later
still earns its point, but you don't get a second card.
* **Grading:** 5 points pay to have any of your cards **graded**. Press **Grade a card**, click the card, then press **Grade it**.
It comes back as a Gem Mint 10 in a clear protective case, with a grading label across
the top (the year you graded it, a collector number, the card's name and color,
a barcode, a certificate number and four subgrades, all 10). The card inside
keeps its own color.
* **Ungrading:** changed your mind? Click a graded card and press **Ungrade (receive 5 points back)**. The card comes out of its
case and stays yours, you get all 5 points back, and you can grade it again later.

![A graded Gem Mint 10 card](docs/graded-card.png)

* Press **Cards** in the panel to see **Death's Card Collection**, in the same frame as Death's Monster Log.
Every time it opens, the binder's cover (stamped "Property of Death", with a note asking for it back) swings open first.
Click to skip it, or tick **Skip book opening** at the bottom to open straight to the cards.
* Tabs across the top show **All** cards, only the ones you have (**Collected**), the ones you don't have yet (**Not collected**)
or your **Graded** cards, or one tier at a time, each with its combat levels: **Bronze 0-49**, **Amethyst 50-99**, **Ruby 100-199**,
**Gold 200-350** and **Rainbow 351+** (hover a tier tab to see how many of that tier you have). The search box at the top right finds a card by name.
* The letters down the left (Cards: All, Cards: A and so on) show how many of each letter's cards you have: white for
none, yellow for some and green for all. Pick one to see its cards.
* In the middle is the card binder: nine cards on each parchment page, three across and three down, with two pages side
by side (one page if the window is very small). Cards you have are in full color; cards you don't have yet sit in their
slots greyed out, marked "Not killed yet". There is a card for every monster/NPC on the list, and more are added as the
game grows. Turn pages with **Back** and **Next**, the arrow keys or the mouse wheel. Hover a card to see its full name.
Click a card to enlarge it (a card you don't have yet shows as a preview). Use **Sort** to order the cards by name,
combat level, kills, hitpoints or max hit, or to see your graded cards first.
* The heading shows how many of the letter's cards you have and how many are graded. Along the bottom are a bar for your
whole collection, your points (hover them to see how many cards they can grade), your graded cards and **Grade a card**.
Press **Quick Guide and Tips** at the top left for the rules.

![Death's Card Collection, open, with a graded card enlarged](docs/card-binder-open.png)

* Each card shows the monster's name, picture and hitpoints, its combat level and
max hit (the highest if it has several forms), its examine text, and your
kill count. A monster with no combat level shows "Combat level N/A".

![A Goblin card](docs/trading-card.png)

* Card frames are colored by combat level, with gold stars out of five: bronze (0-49) has one star, amethyst (50-99) two, ruby
(100-199) three and gold (200-350) four. Empty star outlines show the missing ones. Gold cards have a
gold foil shine. Cards above combat level 350 are rainbow holo cards with all five stars.
* The plugin's side panel, windows, menus and pop-ups use a stone-and-parchment look inspired by the game's own interface,
drawn in code with no game artwork.
* **Coming from an older version?** You keep all your cards, graded ones too, you get the card of every monster you had green logged, and the
points you spent on draws come back for you to spend on grading. Cards are no longer drawn or traded in.
* Cards live only on your computer. There is no trading with other players at this time.

## Settings

Click **Settings** in the side panel to change them in Monster Log's own window. They are also in RuneLite's settings
(the wrench icon, then search for Monster Log). A change in one place shows in the other.

The settings are in six sections, with one setting above them:

* **Download updated monster list** (on by default): once a week, checks the OSRS Wiki
for new monsters and adds them. You can turn it off. See Network use below.

**Notifications**

* New-entry banner on or off, and how long it stays (2-10 seconds). Hold Alt
and drag it to move it.
* Chat message on a new kill.
* Play sound, and a Sound choice (Low Alchemy, Magic tree shimmer or Unique
drop). These are the game's own sound effects, so they follow your in-game
sound effect volume.

**Ground markers**

* **Circle unlogged monsters** (on by default): a thin circle under monsters/NPCs
that aren't green logged yet. Pick the **Circle color** (Red, Purple, Blue, Green, Yellow,
White or Black) and the
**Circle brightness** (1 faintest to 5 brightest) and **Circle thickness**
(1 thinnest to 5 thickest), and turn on **Fill circle** for a very faint fill.
A few friendly NPCs that only share a monster's name (Duke the dog in Varrock and the Lost City adventurers in
Lumbridge Swamp) don't get a circle.

**Card collection**

* **Show card collection** (on by default): shows the Cards button,
the card book and other card info. When off, you still earn cards and points, and they stay saved.
* **Download card pictures** (on by default, and you can turn it off). The same pictures show in Death's Monster Log.
* **Card grading animation** (on by default): a short animation when you grade a card.

**Postcards from Death**

* **Show Postcards from Death** (on by default): shows Death's Postcards in the More... menu.
When off, new postcards are still saved for you.

**Deaths**

* **Show deaths** (on by default): shows your deaths in the side panel, the Overview, Death's Monster Log and the tracker. Deaths are
still counted while it's off.

**On-screen tracker**

* **Show on-screen tracker** (on by default): a line of words right above the chat box with how much of your log is done,
your total kills, loot value and deaths. It follows the chat box when you resize the window or close the chat. Hold Alt
and drag it to move it, or hold Alt and right-click it to put it back. Deaths are left out while **Show deaths** is off.

**Windows** (only in Monster Log's own Settings window)

* **Skip Monster Log book opening** and **Skip Card Collection book opening** (off by default): the same as the tick boxes at the bottom of Death's
Monster Log and Death's Card Collection.

![Monster Log's Settings window](docs/settings.png)


## Network use

The plugin makes two kinds of requests, both only to the OSRS Wiki
(oldschool.runescape.wiki), and each has its own setting you can turn off.
**Download updated monster list** is on by default: about once a week the plugin looks up
new monster/NPC names. With it off, the plugin uses only the starter list that comes
with it and your saved list. The wiki's server can see your IP address. No
account, character or game data is sent.

**Download card pictures** is also on by default. It can be turned off. When on, the
plugin fetches a card's picture, combat level, hitpoints, max hit and examine text from the OSRS Wiki the first time it is shown and
saves them on your computer, so each is downloaded once and only checked
again after about 60 days, in case the wiki has changed (the saved copy shows
in the meantime). Turn it off and
cards use a plain placeholder picture, with the combat level, hitpoints and max hit from the list that comes
with the plugin (no examine text). Death's Monster Log uses the same pictures, only for monsters/NPCs you have
logged, and only for the ones on screen. With the setting off it shows only pictures already saved.

## Your data

* Each OSRS account has its own log (kills, loot totals, deaths, cards and points, monsters you removed,
monsters you added). It is stored in RuneLite's per-account settings.
* A few seconds after a change, a safety copy is saved in the plugin's own
data folder inside your RuneLite folder. If your settings are ever empty,
unreadable or older than that copy (for example after RuneLite crashed or was
closed suddenly), the log is restored from it. Nothing is removed, and the
higher kill count wins.
* Which postcards you have read is saved in RuneLite's settings, for all your
accounts together.
* Export log and Import log (under More...) save and load a backup file.
Import merges: nothing is removed, and the higher kill count wins.
* If you aren't logged in yet, the panel asks you to log in, since the log
belongs to an account.

## Contributing

Building and running the plugin yourself is covered in
[CONTRIBUTING.md](CONTRIBUTING.md).

