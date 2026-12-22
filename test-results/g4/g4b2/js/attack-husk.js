var husk = null;
var it = level.entitiesForRendering().iterator();
while (it.hasNext()) {
  var e = it.next();
  if (String(e.getType()).indexOf("husk") >= 0) husk = e;
}
if (husk == null) {
  print("no husk");
} else {
  mc.gameMode.attack(player, husk);
  print("attacked husk#" + husk.getId() + " dist=" + player.distanceTo(husk).toFixed(2));
}
