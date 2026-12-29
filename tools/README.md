# Updating the monster list

The plugin comes with a starter list of every monster/NPC in the game that can be killed:
`src/main/resources/com/monsterlog/monster-snapshot.json`. It is read every time the
plugin starts and adds its names, so a newer list reaches players with the next
plugin update. In between, the plugin looks for new names on the OSRS Wiki itself about
once a week (players can turn that off). Nothing is hosted anywhere else.

`generate_monster_list.py` builds that file from the OSRS Wiki. It needs Python 3 and
nothing else.

## Making a new list

1. Double-click `generate_monster_list.py`, or run `python3 tools/generate_monster_list.py`.
   It takes a few minutes and saves `monsters-test.json` next to the script. The plugin
   doesn't use that file, so nothing changes yet.
2. Check the number of names it says it wrote. It should be about the same as the list the
   plugin has now, or a little more.
3. Copy `monsters-test.json` over `src/main/resources/com/monsterlog/monster-snapshot.json`
   (keep the name `monster-snapshot.json`), then build and test the plugin.

To skip the copying, write straight to the plugin's list:
`python3 tools/generate_monster_list.py --out src/main/resources/com/monsterlog/monster-snapshot.json`

The script refuses to write a list with fewer than 500 names, so a broken run can't ruin it.

## What goes on the list

- Every wiki page with the Monster or NPC infobox that shows hitpoints, except test world and Leagues ones.
- Plus every name under `include` in `overrides.json`, even without hitpoints.
- Minus every name under `exclude` in `overrides.json`. The plugin also takes these off the lists of players who already
  have them, unless they killed one or added it by hand. Use it for names that can't be killed in the normal game.

## What is in the file

- `names`: the list.
- `excluded`: names left off on purpose, so the plugin's weekly wiki check doesn't add them back.
- `retired`: the names under `exclude` in `overrides.json`.
- `combat`, `hitpoints` and `maxHit`: each monster's highest numbers, in the same order as `names`
  (0 if it has none). The card collection uses them to count and sort cards whose own details
  haven't loaded yet.
