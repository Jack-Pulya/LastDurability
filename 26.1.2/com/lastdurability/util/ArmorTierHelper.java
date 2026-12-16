package com.lastdurability.util;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ArmorTierHelper {
    private ArmorTierHelper() {
    }

    public static int getChestplateTier(ItemStack stack) {
        if (stack.isEmpty()) {
            return -1;
        }
        Item item = stack.getItem(); //level of rare (0 = garbage, 6 = very valuable), and -1 = none
        if (item == Items.COPPER_CHESTPLATE) return 0;
        if (item == Items.CHAINMAIL_CHESTPLATE) return 1;
        if (item == Items.LEATHER_CHESTPLATE) return 2;
        if (item == Items.GOLDEN_CHESTPLATE) return 3;
        if (item == Items.IRON_CHESTPLATE) return 4;
        if (item == Items.DIAMOND_CHESTPLATE) return 5;
        if (item == Items.NETHERITE_CHESTPLATE) return 6;
        return -1;
    }

    public static int getRemainingDurability(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) {
            return 0;
        }
        return stack.getMaxDamage() - stack.getDamageValue();
    }

    public static boolean isBetterChestplate(ItemStack candidate, ItemStack currentBest) { // if your inventory contains pieces of armor with levels 1, 3, 0, and 6, then instead of the elytra (once their durability reaches a certain threshold - by default, 2), the chestplate with level 6 will be selected; if there are two items with the same level (e.g., 5 and 5), the one with the higher durability will be chosen.
        int candidateTier = getChestplateTier(candidate);
        if (candidateTier < 0) {
            return false;
        }
        int bestTier = getChestplateTier(currentBest);
        if (candidateTier != bestTier) {
            return candidateTier > bestTier;
        }
        return getRemainingDurability(candidate) > getRemainingDurability(currentBest);
    }
}
