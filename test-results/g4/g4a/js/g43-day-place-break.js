var inv = player.getInventory();
var n = inv.getContainerSize();
var slot = function (needle) {
  for (var i = 0; i < n; i++) {
    var s = inv.getItem(i);
    if (s != null && !s.isEmpty() && s.toString().indexOf(needle) >= 0) return i;
  }
  return -1;
};
var p = slot("oak_planks");
inv.setSelectedSlot(p);
print("planks slot " + p + " place=" + LS.place(6, 99, 0, "UP", 6.5, 100.0, 0.5) + " block=" + LS.block(6, 100, 0));
var a = slot("axe");
inv.setSelectedSlot(a);
print("axe slot " + a + " break=" + breakBlock(6, 100, 0));
