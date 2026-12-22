var target = null;
for (var i = 0; i < level.players().size(); i++) {
  var p = level.players().get(i);
  if (p.getScoreboardName() == "AgentView") target = p;
}
if (target == null) {
  print("no target");
} else {
  mc.gameMode.attack(player, target);
  print("attacked " + target.getScoreboardName() + " dist=" + player.distanceTo(target).toFixed(2));
}
