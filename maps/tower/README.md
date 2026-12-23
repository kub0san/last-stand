# Tower map

A forested watchtower arena: the watchtower at about `(5, -35, 49)` is the shop, and zombies
approach from four sides and have to climb the tower to reach the core in the lookout room.

## Foundation

The world is the **Watchtower PvP Arena** build by Redstone Labs (from `C:\Users\marcus panget\Videos\ASSETS`,
"Watchtower PvP Arena-Redstone Labs.zip"). Install its `watchtower/` world folder as the server's `world`
(Paper 26.3). The arena floor is around `y=-54`; the island is roughly 280 blocks across.

## Edits made to the world

- Four ground-floor entrances cut through the tower shaft rings
  (`x 4..6 / z 44..46 and 52..54`, `x 0..2 and 8..10 at z 48..50`, `y -54..-52`).
- 19-step spruce spiral staircase inside the shaft (5x5 perimeter), with the lookout floor
  opened above the last three steps.
- Organic clearing around the tower: noisy blob outline (average radius 15), flat top at surface
  `y=-54`, irregular terraces down to the natural hills, mixed grass/moss/podzol, ferns, flowers,
  boulders and eight lantern posts.
- Weathering vines, hanging lanterns and a few base props on the tower itself.

## Setup

1. Put the watchtower world in place (server `world` folder).
2. Copy `config.yml` from this folder to `plugins/LastStand/config.yml`.
3. `laststand subwaymap`-style presets do not apply to this map - the world is the map.
4. Keep the world file out of git: only this config and the notes are tracked.

## Verified

- Walkers from all four spawns path to the tower, climb the spiral and damage the top core
  (shop health drops within ~40 s of the night starting).
- Climbers cross placed walls; placed `wall` blocks are broken only when a zombie claws them.
- In-game screenshots (AgentView) and renders live outside the repo.
