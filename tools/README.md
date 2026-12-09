# Hosting the monster list

The plugin reads one small list file from a URL you control, so users don't
each query the wiki. It still checks the wiki itself once a week as a backup.

1. Create a public GitHub repo, e.g. `monster-log-data`, and turn on GitHub Pages.
2. Copy `generate_monster_list.py` to its root and
   `update-list.yml.example` to `.github/workflows/update-list.yml`.
   It then regenerates `monsters.json` every Monday.
3. Set `HOSTED_LIST_URL` in `MonsterListService.java` to
   `https://<you>.github.io/monster-log-data/monsters.json`.
   Until you do, the plugin skips the hosted check and uses the wiki only.
4. Before releasing, build the bundled snapshot (used on a first run with no
   connection):
   `python3 tools/generate_monster_list.py --user-agent "MonsterLogListBuilder/1.0 (you@example.com)" --out src/main/resources/com/monsterlog/monster-snapshot.json`
   The file shipped here is empty.

The plugin never accepts an empty hosted file, and the generator refuses to
write a list under 500 names, so a broken run can't wipe anyone's list.
