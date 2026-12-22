var inv = player.getInventory();
var ms = inv.getClass().getMethods();
var seen = {};
for (var i = 0; i < ms.length; i++) {
  var n = ms[i].getName();
  if (/[Ss]elect|[Hh]otbar|setItem|getItem/.test(n) && !seen[n]) { seen[n] = 1; print(n); }
}
print("Items=" + typeof Packages.net.minecraft.world.item.Items);
print("ItemStack=" + typeof Packages.net.minecraft.world.item.ItemStack);
print("Hand=" + typeof Packages.net.minecraft.world.InteractionHand);
print("Dir=" + typeof Packages.net.minecraft.core.Direction);
print("BHR=" + typeof Packages.net.minecraft.world.phys.BlockHitResult);
var cs = Packages.net.minecraft.world.phys.BlockHitResult.getConstructors();
for (var j = 0; j < cs.length; j++) print("ctor: " + cs[j]);
