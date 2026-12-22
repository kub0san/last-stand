var inv = player.getInventory();
var n = inv.getContainerSize();
for (var i = 0; i < n; i++) {
  var s = inv.getItem(i);
  if (s != null && !s.isEmpty() && s.toString().indexOf("axe") >= 0) {
    inv.setSelectedSlot(i);
    print("axe slot " + i);
  }
}
print("break -> " + breakBlock(6, 100, 0));
