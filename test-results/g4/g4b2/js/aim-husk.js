var ex = player.getX(), ey = player.getY() + player.getEyeHeight(), ez = player.getZ();
var dx = 2.5 - ex, dy = 100.97 - ey, dz = -10 - ez;
var yaw = Math.atan2(-dx, dz) * 180 / Math.PI;
var pitch = -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180 / Math.PI;
player.setYRot(Packages.java.lang.Float.parseFloat("" + yaw));
player.setXRot(Packages.java.lang.Float.parseFloat("" + pitch));
print("aim " + player.getYRot() + "," + player.getXRot());
