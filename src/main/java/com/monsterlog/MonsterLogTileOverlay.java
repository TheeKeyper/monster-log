package com.monsterlog;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws a thin circle on the ground under each monster/NPC that is on the log but not green logged yet.
 * Green logged monsters, and anything not on the list, get nothing. Bigger monsters get a bigger circle.
 */
class MonsterLogTileOverlay extends Overlay
{
	// How many points make up each circle. Enough to look round at any zoom.
	private static final int POINTS = 32;

	// See-through amount for brightness levels 1 to 5 (0 = invisible, 255 = solid).
	private static final int[] ALPHA = {50, 90, 135, 185, 235};

	// See-through amount for the fill. Fainter than the faintest ring.
	private static final int FILL_ALPHA = 30;

	// Ring line width for thickness levels 1 to 5.
	private static final BasicStroke[] STROKES = {
		new BasicStroke(1f), new BasicStroke(1.5f), new BasicStroke(2.5f), new BasicStroke(3.5f), new BasicStroke(4.5f)
	};

	private static final String DUMMY = MonsterLogPlugin.DUMMY.toLowerCase(Locale.ROOT);

	private final Client client;
	private final MonsterLogConfig config;

	// Lower-case names of monsters still red. Replaced as a whole by the plugin, read while drawing.
	private volatile Set<String> unlogged = Collections.emptySet();

	// NPCs around the player and their lower-case names, kept up to date from spawn and despawn events
	// so nothing has to be looked up while drawing. Client thread only.
	private final Map<NPC, String> nearby = new HashMap<>();

	// The dummies around the player, which are objects and not NPCs. Client thread only.
	private final Set<GameObject> dummies = new HashSet<>();

	@Inject
	MonsterLogTileOverlay(Client client, MonsterLogConfig config)
	{
		this.client = client;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	void setUnlogged(Set<String> names)
	{
		unlogged = names;
	}

	/** The Dagannoth eggs on Waterbirth Island: closed, hatching and hatched. */
	private static boolean isDagannothEgg(int id)
	{
		return id == NpcID.DUNGEON_DAGGANOTH_EGG1 || id == NpcID.DUNGEON_DAGGANOTH_EGG2
			|| id == NpcID.DUNGEON_DAGGANOTH_EGG3;
	}

	/** An NPC appeared or changed form (its name can change). Client thread only. */
	void npcAdded(NPC npc)
	{
		String name = npc == null ? "" : NameUtil.normalize(npc.getName());

		if (name.isEmpty() || name.equals("null"))
		{
			nearby.remove(npc);
			return;
		}

		name = MonsterLogPlugin.listName(name);

		// The game calls these just "Egg", the same as the egg in the Tombs of Amascut. They have their own entry.
		if (isDagannothEgg(npc.getId()))
		{
			name = MonsterLogPlugin.DAGANNOTH_EGG;
		}
		// Some dummies in a player-owned house share a name too.
		else if (MonsterLogPlugin.combatDummy(npc) != null)
		{
			name = MonsterLogPlugin.combatDummy(npc);
		}
		else if (MonsterLogPlugin.nameById(npc.getId()) != null)
		{
			name = MonsterLogPlugin.nameById(npc.getId());
		}

		nearby.put(npc, name.toLowerCase(Locale.ROOT));
	}

	/** An NPC is gone. Client thread only. */
	void npcRemoved(NPC npc)
	{
		nearby.remove(npc);
	}

	/** Forgets every NPC and dummy, for logging out, hopping or turning the plugin off. Client thread only. */
	void clearNpcs()
	{
		nearby.clear();
		dummies.clear();
	}

	/** The dummies you can hit. The ones in Camelot, Witchaven and the Lassar Undercity are only for show. */
	private static boolean isDummy(int objectId)
	{
		switch (objectId)
		{
			case ObjectID.FAI_VARROCK_SWORD_DUMMY:
			case ObjectID.SWORDDUMMY:
			case ObjectID.BIOHAZARDDUMMY:
			case ObjectID.PRIF_SWORDDUMMY:
			case ObjectID.CLAN_SWORDDUMMY:
			case ObjectID.CIVITAS_COMBAT_DUMMY:
			case ObjectID.WARGUILD_DUMMY_ACC_UP:
			case ObjectID.WARGUILD_DUMMY_SLASH_UP:
			case ObjectID.WARGUILD_DUMMY_AGG_UP:
			case ObjectID.WARGUILD_DUMMY_CONTROL_UP:
			case ObjectID.WARGUILD_DUMMY_CRUSH_UP:
			case ObjectID.WARGUILD_DUMMY_STAB_UP:
			case ObjectID.WARGUILD_DUMMY_DEFEND_UP:
				return true;
			default:
				return false;
		}
	}

	/** An object appeared. Only dummies are kept. Client thread only. */
	void objectAdded(GameObject object)
	{
		if (object != null && isDummy(object.getId()))
		{
			dummies.add(object);
		}
	}

	/** An object is gone. Client thread only. */
	void objectRemoved(GameObject object)
	{
		dummies.remove(object);
	}

	/** Forgets every dummy, for when the game loads a new part of the map. Client thread only. */
	void clearDummies()
	{
		dummies.clear();
	}

	/** Finds the dummies already around the player, for when the plugin is turned on in game. Client thread only. */
	void findDummies(WorldView view)
	{
		if (view.getScene() == null)
		{
			return;
		}

		for (Tile[][] plane : view.getScene().getTiles())
		{
			for (Tile[] column : plane)
			{
				for (Tile tile : column)
				{
					GameObject[] objects = tile == null ? null : tile.getGameObjects();

					if (objects != null)
					{
						for (GameObject object : objects)
						{
							objectAdded(object);
						}
					}
				}
			}
		}
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		Set<String> names = unlogged;

		if (!config.markUnlogged() || names.isEmpty() || nearby.isEmpty() && dummies.isEmpty())
		{
			return null;
		}

		WorldView view = client.getTopLevelWorldView();

		if (view == null)
		{
			return null;
		}

		int level = Math.max(1, Math.min(5, config.markBrightness()));
		int thickness = Math.max(1, Math.min(5, config.markThickness()));
		Color base = config.markColor().getColor();
		Color ringColor = new Color(base.getRed(), base.getGreen(), base.getBlue(), ALPHA[level - 1]);

		// The fill, when turned on, is always very faint, fainter than brightness level 1.
		Color fillColor = config.markFill()
			? new Color(base.getRed(), base.getGreen(), base.getBlue(), FILL_ALPHA)
			: null;

		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setStroke(STROKES[thickness - 1]);

		for (Map.Entry<NPC, String> entry : nearby.entrySet())
		{
			if (names.contains(entry.getValue()))
			{
				drawRing(g, entry.getKey(), view, ringColor, fillColor);
			}
		}

		if (names.contains(DUMMY))
		{
			for (GameObject dummy : dummies)
			{
				LocalPoint center = dummy.getLocalLocation();

				// Only the floor you are on.
				if (center != null && center.getWorldView() == view.getId() && dummy.getPlane() == view.getPlane())
				{
					drawCircle(g, center, Math.max(dummy.sizeX(), dummy.sizeY()), view, ringColor, fillColor);
				}
			}
		}

		return null;
	}

	/**
	 * Duke the dog in Varrock, the four Lost City adventurers in Lumbridge Swamp, Derwen the elf shopkeeper in
	 * Prifddinas, Halla the clothes shop owner under Miscellania, Jeff the child at Musa Point, Jeff the
	 * Mahogany Homes client in Varrock, Ragnar at the Mountain Camp, Lensa in Jatizso, Thora under Miscellania,
	 * Tarik in Sophanem, Berry at the Woodcutting Guild and the maniacal monkeys you trap with Hunter.
	 */
	private static boolean isLookAlike(int id)
	{
		switch (id)
		{
			case NpcID.XMAS24_STRAYDOG_FINAL:
			case NpcID.ARCHERADVENTURERPG:
			case NpcID.WARRIORADVENTURERPG:
			case NpcID.MONKADVENTURERPG:
			case NpcID.WIZARDADVENTUTERPG:
			case NpcID.PRIF_FOODSTORE:
			case NpcID.ROYAL_CLOTHESHOP_OWNER:
			case NpcID.GUB_MUSA_CHILD_3:
			case NpcID.CON_CONTRACT_CLIENT_2:
			case NpcID.MDAUGHTER_RAGNAR:
			case NpcID.FRISD_IZSO_VIKING_WOMAN2:
			case NpcID.ROYAL_CITIZEN_WOMAN2:
			case NpcID.NTK_TARIK:
			case NpcID.NTK_TARIK_NOSPOTS:
			case NpcID.WCGUILD_GUARD:
			case NpcID.HUNTING_MONKEY:
			case NpcID.HUNTING_MONKEY_INVISIBLE:
			case NpcID.HUNTING_MONKEY_SANS_TAIL_1:
			case NpcID.HUNTING_MONKEY_SANS_TAIL_2:
			case NpcID.HUNTING_MONKEY_SANS_TAIL_3:
				return true;
			default:
				return false;
		}
	}

	private static boolean hasAttackOption(NPCComposition composition)
	{
		String[] actions = composition.getActions();

		if (actions != null)
		{
			for (String action : actions)
			{
				if ("Attack".equalsIgnoreCase(action))
				{
					return true;
				}
			}
		}

		return false;
	}

	private void drawRing(Graphics2D g, NPC npc, WorldView view, Color ringColor, Color fillColor)
	{
		LocalPoint center = npc.getLocalLocation();
		NPCComposition composition = npc.getTransformedComposition();

		// No composition means the NPC isn't shown right now. NPCs on a boat or in another world view are skipped.
		if (center == null || composition == null || center.getWorldView() != view.getId())
		{
			return;
		}

		// Friendly NPCs that only share a name with a monster on the list, unless the game makes them attackable.
		// Some change form (Jeff the child, Tarik), so the form being shown is checked too.
		if ((isLookAlike(npc.getId()) || isLookAlike(composition.getId())) && !hasAttackOption(composition))
		{
			return;
		}

		drawCircle(g, center, composition.getSize(), view, ringColor, fillColor);
	}

	/** Draws a circle on the ground around the middle of something that is this many tiles wide. */
	private void drawCircle(Graphics2D g, LocalPoint center, int size, WorldView view, Color ringColor, Color fillColor)
	{
		int plane = view.getPlane();

		// A little smaller than the monster's tiles, so neighbouring circles don't touch.
		double radius = size * Perspective.LOCAL_TILE_SIZE * 0.45;
		Polygon ring = new Polygon();

		for (int i = 0; i < POINTS; i++)
		{
			double angle = 2 * Math.PI * i / POINTS;
			int x = center.getX() + (int) Math.round(Math.cos(angle) * radius);
			int y = center.getY() + (int) Math.round(Math.sin(angle) * radius);

			// Each point sits on the ground, so the circle follows hills and steps.
			Point p = Perspective.localToCanvas(client, new LocalPoint(x, y, center.getWorldView()), plane);

			if (p == null)
			{
				return;
			}

			ring.addPoint(p.getX(), p.getY());
		}

		if (fillColor != null)
		{
			g.setColor(fillColor);
			g.fill(ring);
		}

		g.setColor(ringColor);
		g.draw(ring);
	}
}
