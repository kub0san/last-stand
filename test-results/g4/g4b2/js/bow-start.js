var hand = Packages.net.minecraft.world.InteractionHand.MAIN_HAND;
mc.gameMode.useItem(player, hand);
print("useItem sent, using=" + player.isUsingItem() + " item=" + player.getUseItem());
