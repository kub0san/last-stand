# Last Stand resource pack

The client-side assets pushed to every player on join. The plugin builds this folder into
`laststand-resource-pack.zip`, embeds it in the jar, and self-hosts it over HTTP.

- **Namespace:** `laststand` (font id `laststand:hud`, item models `laststand:item/<name>`).
- **Format:** `pack.mcmeta` declares `min_format [75,0]` .. `max_format [999,0]` (Paper 26.3 is
  resource format 97). Do not add `supported_formats`: it was removed in 1.21.9 and makes the strict
  26.x metadata codec reject the pack, which would kick every player because the pack is required.
- **No `pack.png` yet:** the icon is optional; add a 64x64 RGBA one when the art lands.
- **Layout:**

```
resourcepack/
  pack.mcmeta
  assets/laststand/     # font/, textures/font/, items/, models/item/, textures/item/
```

Content (HUD font atlas, item models, textures) arrives with the visual redesign. Until then this
is the infrastructure skeleton: a valid pack with metadata only.

The Java side lives in `src/main/java/dev/laststand/pack/` (`PackBootstrap` builds it from the jar,
`PackManager` serves it and sends it to joining players). `README.md` is excluded from the ZIP.

Ported from `shenanigans-core` by kub0san (GPL-3.0); this project is GPL-3.0 too.
