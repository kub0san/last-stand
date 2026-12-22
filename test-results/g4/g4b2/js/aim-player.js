var target = null;
for (var i = 0; i < level.players().size(); i++) {
  var p = level.players().get(i);
  if (p.getScoreboardName() == "AgentView") target = p;
}
if (target == null) {
  print("no target");
} else {
  var ex = player.getX(), ey = player.getY() + player.getEyeHeight(), ez = player.getZ();
  var dx = target.getX() - ex, dy = (target.getY() + 0.9) - ey, dz = target.getZ() - ez;
  var yaw = Math.atan2(-dx, dz) * 180 / Math.PI;
  var pitch = -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180 / Math.PI;
  player.setYRot(Packages.java.lang.Float.parseFloat("" + yaw));
  player.setXRot(Packages.java.lang.Float.parseFloat("" + pitch));
  print("aim at AgentView " + yaw.toFixed(2) + "," + pitch.toFixed(2));
}
