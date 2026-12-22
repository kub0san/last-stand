print(typeof Java);
print(typeof Packages);
try {
  typeof Packages || null;
} catch (e) {}
try {
  print("BlockPos=" + typeof Packages.net.minecraft.core.BlockPos);
} catch (e) {
  print("pkg err " + e);
}
print("inv.setItem=" + typeof player.getInventory().setItem);
print("selected=" + player.getInventory().selected);
print("mainHand=" + typeof player.getMainHandItem);
print("yaw=" + player.getYRot());
print("pos=" + player.getX() + "," + player.getY() + "," + player.getZ());
