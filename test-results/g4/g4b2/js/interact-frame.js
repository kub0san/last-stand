var frame = null;
var it = level.entitiesForRendering().iterator();
while (it.hasNext()) {
  var e = it.next();
  if (String(e.getType()).indexOf("item_frame") >= 0) frame = e;
}
if (frame == null) {
  print("no frame");
} else {
  var v = new Packages.net.minecraft.world.phys.Vec3(frame.getX(), frame.getY(), frame.getZ());
  var hit = new Packages.net.minecraft.world.phys.EntityHitResult(frame, v);
  mc.gameMode.interact(player, frame, hit, Packages.net.minecraft.world.InteractionHand.MAIN_HAND);
  print("interact frame#" + frame.getId() + " dist=" + player.distanceTo(frame).toFixed(2));
}
