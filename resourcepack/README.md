# Last Stand resource pack

The client-side assets pushed to every player on join. The plugin builds this folder into
`laststand-resource-pack.zip`, embeds it in the jar, and self-hosts it over HTTP.

- **Namespace:** `laststand` (font id `laststand:hud`, item models `laststand:item/<name>`,
  post effects `laststand:<name>`, shaders `laststand:<path under shaders/>`).
- **Format:** `pack.mcmeta` declares `min_format [75,0]` .. `max_format [999,0]` (Paper 26.3 is
  resource format 97). Do not add `supported_formats`: it was removed in 1.21.9 and makes the strict
  26.x metadata codec reject the pack, which would kick every player because the pack is required.
- **No `pack.png` yet:** the icon is optional; add a 64x64 RGBA one when the art lands.
- **Layout:**

```
resourcepack/
  pack.mcmeta
  assets/laststand/     # font/, textures/font/, items/, models/item/, textures/item/
                       # post_effect/fog.json, shaders/post/fog.fsh
```

Content (HUD font atlas, item models, textures, and the Thick Fog post-effect) is bundled in the
pack. The Thick Fog effect is a depth-aware haze: `post_effect/fog.json` samples the main color
target and the main depth target, then blends a neutral grey over distant pixels while keeping
nearby geometry readable. The plugin activates it per player with the native Java 26.3
`/posteffect add <player> laststand:fog` / `/posteffect remove <player> laststand:fog` commands
only after that player has successfully loaded the pack, and removes it on sunrise, match
end/stop, departure, bleed-out, and when a player goes OUT. It runs before the HUD, so the HUD is
never covered. The shader assumes the default 12-chunk render distance (camera far plane 768
blocks) for its depth linearization; tune `FogStart`, `FogEnd`, `FogColor` and `Density` in
`post_effect/fog.json` and rebuild the pack to change the look. Do not use Bedrock's
`fogs/*.json` format for this; it is not interchangeable with Java post-processing shaders.

The Java side lives in `src/main/java/dev/laststand/pack/` (`PackBootstrap` builds it from the jar,
`PackManager` serves it and sends it to joining players) and
`src/main/java/dev/laststand/game/FogVisuals.java` (per-player activation/removal).
`README.md` is excluded from the ZIP.

Ported from `shenanigans-core` by kub0san (GPL-3.0); this project is GPL-3.0 too.
