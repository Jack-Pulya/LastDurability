package com.lastdurability.handler;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import com.lastdurability.config.ModConfig;
import com.lastdurability.util.ArmorTierHelper;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ToolProtectionHandler {
    private static final List<TagKey<Item>> TOOL_TAGS = List.of( //item list
            ItemTags.PICKAXES,
            ItemTags.AXES,
            ItemTags.SHOVELS,
            ItemTags.HOES,
            ItemTags.SWORDS
    );

    private static final Map<UUID, Integer> LAST_ACTION_TICK = new HashMap<>();

    private ToolProtectionHandler() {
    }

    public static void register() {
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
                checkAndProtect(player, hand)
        );
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
                checkAndProtect(player, hand)
        );
        UseItemCallback.EVENT.register((player, world, hand) ->
                checkAndProtect(player, hand)
        );
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) ->
                checkAndProtect(player, hand)
        );
    }


    private static void sendActionBar(ServerPlayer player, String text) {
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(text)));
    }

    private static InteractionResult checkAndProtect(Player player, InteractionHand hand) {
        ModConfig config = ModConfig.get();
        if (!config.enabled || player.isCreative() || player.isSpectator() || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }


        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        ItemStack held = serverPlayer.getMainHandItem();
        if (!isProtectedTool(held)) {
            return InteractionResult.PASS;
        }

        int remaining = ArmorTierHelper.getRemainingDurability(held);
        if (remaining > config.toolThreshold) {
            return InteractionResult.PASS;
        }

        UUID id = serverPlayer.getUUID();
        int currentTick = serverPlayer.tickCount;
        Integer lastTick = LAST_ACTION_TICK.get(id);
        if (lastTick != null && currentTick - lastTick < 4) {
            return InteractionResult.FAIL;
        }
        LAST_ACTION_TICK.put(id, currentTick);

        Inventory inv = serverPlayer.getInventory();
        int selectedSlot = inv.getSelectedSlot();

        int bestSlot = -1;
        ItemStack bestCandidate = ItemStack.EMPTY;
        for (int i = 0; i < 36; i++) {
            if (i == selectedSlot) {
                continue;
            }
            ItemStack candidate = inv.getItem(i);
            if (isSameToolType(held, candidate)
                    && ArmorTierHelper.getRemainingDurability(candidate) > config.toolThreshold
                    && isBetterTool(candidate, bestCandidate)) {
                bestCandidate = candidate;
                bestSlot = i;
            }
        }

        if (bestSlot != -1) {
            inv.setItem(selectedSlot, bestCandidate.copy());
            inv.setItem(bestSlot, held.copy());
            serverPlayer.inventoryMenu.broadcastChanges();
            serverPlayer.containerMenu.broadcastChanges();
            sendActionBar(serverPlayer, "The tool has been replaced with a spare one.");
            return InteractionResult.FAIL;
        }

        for (int i = 0; i < 36; i++) {
            if (i == selectedSlot) {
                continue;
            }
            if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, held.copy());
                inv.setItem(selectedSlot, ItemStack.EMPTY);
                serverPlayer.inventoryMenu.broadcastChanges();
                serverPlayer.containerMenu.broadcastChanges();
                sendActionBar(serverPlayer, "The tool has been placed in the inventory.");
                return InteractionResult.FAIL;
            }
        }

        sendActionBar(serverPlayer, "The tool is almost broken!");
        return InteractionResult.FAIL;
    }

    private static boolean isProtectedTool(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem()) {
            return false;
        }

        for (TagKey<Item> tag : TOOL_TAGS) {
            if (stack.is(tag)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isSameToolType(ItemStack first, ItemStack second) {
        if (second.isEmpty() || !second.isDamageableItem()) {
            return false;
        }
        for (TagKey<Item> tag : TOOL_TAGS) {
            if (first.is(tag)) {
                return second.is(tag);
            }
        }
        return first.is(second.getItem());
    }

    private static int getToolTier(ItemStack stack) { //a list of instrument types to return
        String id = stack.getItem().toString();
        if (id.contains("netherite_")) return 6;
        if (id.contains("diamond_")) return 5;
        if (id.contains("iron_")) return 4;
        if (id.contains("golden_")) return 3;
        if (id.contains("stone_") || id.contains("copper_")) return 2;
        if (id.contains("wooden_")) return 1;
        return 0;
    }

    private static boolean isBetterTool(ItemStack candidate, ItemStack currentBest) { //Here, the best available tool type is selected as a replacement; for example, if you’re using a netherite axe, and it’s about to break, the system will choose the best possible tool to replace it. Oh, and I forgot about the copper tools, I’ll add it in a future update; that’s my mistake. But then again, who actually uses copper tools anyway?!
        if (currentBest.isEmpty()) {
            return true;
        }
        int candidateTier = getToolTier(candidate);
        int bestTier = getToolTier(currentBest);
        if (candidateTier != bestTier) {
            return candidateTier > bestTier;
        }
        return ArmorTierHelper.getRemainingDurability(candidate) > ArmorTierHelper.getRemainingDurability(currentBest);
    }
}
