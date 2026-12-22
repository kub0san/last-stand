var BP = Packages.net.minecraft.core.BlockPos;
print("floor=" + level.getBlockState(new BP(7, 99, 0)));
print("air=" + level.getBlockState(new BP(7, 100, 0)));
print("inv=" + player.getInventory().getSelectedSlot());
print("stack=" + typeof Packages.net.minecraft.world.item.ItemStack);
