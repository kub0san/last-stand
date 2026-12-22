var target = null;
var it = level.entitiesForRendering().iterator();
while (it.hasNext()) {
  var e = it.next();
  if (String(e.getType()).indexOf("husk") >= 0) target = e;
}
if (target == null) {
  print("no husk");
} else {
  var ex = player.getX(), ey = player.getY() + player.getEyeHeight(), ez = player.getZ();
  var dx = target.getX() - ex, dy = (target.getY() + 0.9) - ey, dz = target.getZ() - ez;
  var yaw = Math.atan2(-dx, dz) * 180 / Math.PI;
  var pitch = -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180 / Math.PI;
  player.setYRot(Packages.java.lang.Float.parseFloat("" + yaw));
  player.setXRot(Packages.java.lang.Float.parseFloat("" + pitch));
  print("aim at husk " + yaw.toFixed(2) + "," + pitch.toFixed(2) + " dist=" + player.distanceTo(target).toFixed(2));
}
