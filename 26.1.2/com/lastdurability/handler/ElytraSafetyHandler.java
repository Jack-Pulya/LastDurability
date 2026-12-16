package com.lastdurability.handler;

import com.lastdurability.config.ModConfig;
import com.lastdurability.util.ArmorTierHelper;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.*;

public final class ElytraSafetyHandler {
    private static final Map<UUID, Boolean> RESCUE_ARMED = new HashMap<>();
    private static final Map<UUID, Integer> WARNING_COOLDOWN = new HashMap<>();

    private ElytraSafetyHandler() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                tickPlayer(player);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();

            RESCUE_ARMED.remove(id);
            WARNING_COOLDOWN.remove(id);
        });

    }

    private static void sendActionBar(ServerPlayer player, String text) {
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(text)));
    }

    private static void syncInventory(ServerPlayer player) {
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
    }

    private static void tickPlayer(ServerPlayer player) {
        UUID id = player.getUUID();

        ModConfig config = ModConfig.get();
        if (!config.enabled || player.isCreative() || player.isSpectator()) {
            RESCUE_ARMED.remove(id);
            return;
        }

        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.is(Items.ELYTRA)) {
            int remaining = ArmorTierHelper.getRemainingDurability(chest);

            if (remaining <= config.elytraSwitchThreshold) {
                boolean wasInAir = player.isFallFlying() || !player.onGround();
                swapElytraForBestChestplate(player, chest);
                if (wasInAir) {
                    RESCUE_ARMED.put(id, true);
                }
            } else if (remaining <= config.elytraWarningThreshold) {
                int cd = WARNING_COOLDOWN.getOrDefault(id, 0);
                if (cd <= 0) {
                    sendActionBar(player, "Elytra will break soon! Remaining: " + remaining);
                    WARNING_COOLDOWN.put(id, 20);
                } else {
                    WARNING_COOLDOWN.put(id, cd - 1);
                }
            }
        }

        if (Boolean.TRUE.equals(RESCUE_ARMED.get(id))) {
            if (player.isInWater()) {
                player.fallDistance = 0.0F;
                RESCUE_ARMED.remove(id);
            } else if (player.onGround()) {
                RESCUE_ARMED.remove(id);
            } else {
                tryRescueLanding(player, id);
            }
        }
    }

    private static void swapElytraForBestChestplate(ServerPlayer player, ItemStack elytra) {
        Inventory inv = player.getInventory();
        int bestSlot = -1;
        ItemStack bestStack = ItemStack.EMPTY;

        for (int i = 0; i < 36; i++) {
            ItemStack candidate = inv.getItem(i);
            if (ArmorTierHelper.isBetterChestplate(candidate, bestStack)) {
                bestStack = candidate;
                bestSlot = i;
            }
        }

        if (bestSlot != -1) {
            player.setItemSlot(EquipmentSlot.CHEST, bestStack.copy());
            inv.setItem(bestSlot, elytra.copy());
            syncInventory(player);
            sendActionBar(player, "Elytra have been replaced with a chestplate");
            return;
        }

        for (int i = 0; i < 36; i++) {
            if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, elytra.copy());
                player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                syncInventory(player);
                sendActionBar(player, "Elytra have been moved to the inventory");
                return;
            }
        }

        sendActionBar(player, "There’s no room to take off the elytra!");
    }

    private static void tryRescueLanding(ServerPlayer player, UUID id) {
        ServerLevel level = player.level();
        double downSpeed = Math.max(0.0, -player.getDeltaMovement().y);
        int scanDepth = Mth.clamp((int) Math.ceil(downSpeed * 3.0) + 4, 5, 10);

        BlockPos feet = BlockPos.containing(player.getX(), player.getY(), player.getZ());
        BlockPos ground = findGroundWithin(level, feet, scanDepth);
        if (ground == null) {
            return;
        }

        BlockPos placePos = ground.above();
        boolean isNether = level.dimension() == Level.NETHER;

        if (!isNether && tryPlaceBucket(player, level, placePos, Items.WATER_BUCKET, Blocks.WATER.defaultBlockState(), id)) {
            player.fallDistance = 0.0F;
            RESCUE_ARMED.remove(id);
            return;
        }
        if (tryPlaceBucket(player, level, placePos, Items.POWDER_SNOW_BUCKET, Blocks.POWDER_SNOW.defaultBlockState(), id)) {
            player.fallDistance = 0.0F;
            RESCUE_ARMED.remove(id);
            return;
        }
        if (trySpawnBoat(player, level, placePos)) {
            player.fallDistance = 0.0F;
            RESCUE_ARMED.remove(id);
        }
    }

    private static boolean tryPlaceBucket(
            ServerPlayer player,
            ServerLevel level,
            BlockPos pos,
            Item filledBucket,
            BlockState placedState,
            UUID id
    ) {
        BlockState existing = level.getBlockState(pos);
        if (existing.hasProperty(BlockStateProperties.WATERLOGGED)) {
            return false;
        }
        if (!existing.isAir() && !existing.canBeReplaced()) {
            return false;
        }

        Inventory inv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.is(filledBucket)) {
                level.setBlock(pos, placedState, 3);
                inv.setItem(i, new ItemStack(Items.BUCKET));
                syncInventory(player);
                sendActionBar(player, "The fall protection system has triggered!");
                return true;
            }
        }
        return false;
    }



    private static boolean trySpawnBoat(ServerPlayer player, ServerLevel level, BlockPos pos) {
        Inventory inv = player.getInventory();

        for (int i = 0; i < 36; i++) {
            ItemStack stack = inv.getItem(i);

            if (!stack.is(ItemTags.BOATS)) {
                continue;
            }

            EntityType<? extends Entity> boatType = null;

            if (stack.is(Items.OAK_BOAT)) {
                boatType = EntityType.OAK_BOAT;
            } else if (stack.is(Items.SPRUCE_BOAT)) {
                boatType = EntityType.SPRUCE_BOAT;
            } else if (stack.is(Items.BIRCH_BOAT)) {
                boatType = EntityType.BIRCH_BOAT;
            } else if (stack.is(Items.JUNGLE_BOAT)) {
                boatType = EntityType.JUNGLE_BOAT;
            } else if (stack.is(Items.ACACIA_BOAT)) {
                boatType = EntityType.ACACIA_BOAT;
            } else if (stack.is(Items.DARK_OAK_BOAT)) {
                boatType = EntityType.DARK_OAK_BOAT;
            } else if (stack.is(Items.MANGROVE_BOAT)) {
                boatType = EntityType.MANGROVE_BOAT;
            } else if (stack.is(Items.CHERRY_BOAT)) {
                boatType = EntityType.CHERRY_BOAT;
            } else if (stack.is(Items.BAMBOO_RAFT)) {
                boatType = EntityType.BAMBOO_RAFT;
            }

            if (boatType == null) {
                continue;
            }

            Entity boat = boatType.create(
                    level,
                    EntitySpawnReason.SPAWN_ITEM_USE
            );

            if (boat == null) {
                continue;
            }

            boat.setPos(
                    pos.getX() + 0.5,
                    pos.getY() + 0.1,
                    pos.getZ() + 0.5
            );

            boat.setYRot(player.getYRot());

            if (!level.addFreshEntity(boat)) {
                continue;
            }

            if (stack.getCount() <= 1) {
                inv.setItem(i, ItemStack.EMPTY);
            } else {
                stack.shrink(1);
            }

            syncInventory(player);

            player.startRiding(boat, true, false);

            sendActionBar(
                    player,
                    "The boat safety backup kicked in!"
            );

            return true;
        }

        return false;
    }

    private static BlockPos findGroundWithin(ServerLevel level, BlockPos start, int maxDepth) {
        for (int dy = 1; dy <= maxDepth; dy++) {
            BlockPos check = start.below(dy);
            BlockState state = level.getBlockState(check);
            if (!state.getCollisionShape(level, check).isEmpty()) {
                return check;
            }
        }
        return null;
    }
}