var LS = {
  BP: Packages.net.minecraft.core.BlockPos,
  Vec3: Packages.net.minecraft.world.phys.Vec3,
  BHR: Packages.net.minecraft.world.phys.BlockHitResult,
  Dir: Packages.net.minecraft.core.Direction,
  Hand: Packages.net.minecraft.world.InteractionHand,
  Items: Packages.net.minecraft.world.item.Items,
  Stack: Packages.net.minecraft.world.item.ItemStack,

  item: function (name, count) {
    var inv = player.getInventory();
    inv.setSelectedSlot(0);
    inv.setItem(0, new LS.Stack(LS.Items[name], count));
    return inv.getItem(0);
  },
  count: function () {
    var inv = player.getInventory();
    var n = inv.getContainerSize ? inv.getContainerSize() : inv.getSize();
    var total = 0;
    for (var i = 0; i < n; i++) {
      var s = inv.getItem(i);
      if (s != null && !s.isEmpty()) total += s.getCount();
    }
    return total;
  },
  countOf: function (name) {
    var inv = player.getInventory();
    var n = inv.getContainerSize ? inv.getContainerSize() : inv.getSize();
    var total = 0;
    for (var i = 0; i < n; i++) {
      var s = inv.getItem(i);
      if (s != null && !s.isEmpty() && s.getItem() == LS.Items[name]) total += s.getCount();
    }
    return total;
  },
  clear: function () { player.getInventory().clearContent(); },
  place: function (bx, by, bz, dirName, hx, hy, hz) {
    var hit = new LS.BHR(new LS.Vec3(hx, hy, hz), LS.Dir[dirName], new LS.BP(bx, by, bz), false);
    var res = mc.gameMode.useItemOn(player, LS.Hand.MAIN_HAND, hit);
    return String(res);
  },
  block: function (x, y, z) { return String(level.getBlockState(new LS.BP(x, y, z))); },
  pos: function () { return player.getX() + "," + player.getY() + "," + player.getZ(); },
  aim: function (x, y, z) {
    var ex = player.getX(), ey = player.getY() + player.getEyeHeight(), ez = player.getZ();
    var dx = x - ex, dy = y - ey, dz = z - ez;
    var yaw = Math.atan2(-dx, dz) * 180 / Math.PI;
    var pitch = -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180 / Math.PI;
    player.setYRot(Packages.java.lang.Float.parseFloat("" + yaw)); player.setXRot(Packages.java.lang.Float.parseFloat("" + pitch));
    return yaw.toFixed(1) + "," + pitch.toFixed(1);
  }
};
print("LS ready");
