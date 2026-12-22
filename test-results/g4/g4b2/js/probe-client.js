var out = [];
for (var i = 0; i < level.players().size(); i++) {
  var p = level.players().get(i);
  out.push(p.getScoreboardName() + "@" + p.getX().toFixed(1) + "," + p.getY().toFixed(1) + "," + p.getZ().toFixed(1));
}
print("players: " + out.join(" | "));
print("crosshairPickEntity=" + mc.crosshairPickEntity);
print("hitResult=" + mc.hitResult);
