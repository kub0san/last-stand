player.setPos(7.5, 100, -1.5);
var inv = player.getInventory();
inv.setSelectedSlot(0);
inv.setItem(0, new Packages.net.minecraft.world.item.ItemStack(Packages.net.minecraft.world.item.Items.OAK_PLANKS, 10));
print("pos=" + player.getX() + "," + player.getY() + "," + player.getZ());
print("count=" + inv.getItem(0).getCount());
