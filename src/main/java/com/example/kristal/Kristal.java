package com.example.kristal;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.apache.commons.lang3.ArrayUtils;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Kristal implements ClientModInitializer {
    private record Placed(ServerWorld world, ServerPlayerEntity player, BlockPos pos) {}

    private final List<Placed> queue = new ArrayList<>();
    private static boolean enabled = true;
    private static boolean keyRegistered = false;

    private static final KeyBinding TOGGLE_KEY = new KeyBinding(
            "key.kristal.toggle",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            "category.kristal"
    );

    // Tum sunucularda (tek oyunculu, LAN ve cok oyunculu) aktif.
    private static boolean allowServer(MinecraftServer server) {
        return server != null;
    }

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.options == null) return;

            if (!keyRegistered) {
                if (!Arrays.asList(client.options.allKeys).contains(TOGGLE_KEY)) {
                    client.options.allKeys = ArrayUtils.add(client.options.allKeys, TOGGLE_KEY);
                }
                keyRegistered = true;
            }

            while (TOGGLE_KEY.wasPressed()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.sendMessage(
                            Text.literal("Kristal: " + (enabled ? "AÇIK" : "KAPALI")),
                            true
                    );
                }
            }
        });

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!enabled) return ActionResult.PASS;

            if (world instanceof ServerWorld sw && player instanceof ServerPlayerEntity sp
                    && allowServer(sw.getServer())
                    && player.getStackInHand(hand).isOf(Items.END_CRYSTAL)) {
                BlockPos base = hit.getBlockPos();
                if (sw.getBlockState(base).isOf(Blocks.OBSIDIAN) || sw.getBlockState(base).isOf(Blocks.BEDROCK)) {
                    BlockPos above = base.up();
                    // Onceden orada kristal varsa dokunma.
                    if (sw.getEntitiesByClass(EndCrystalEntity.class, new Box(above), e -> true).isEmpty()) {
                        queue.add(new Placed(sw, sp, above));
                    }
                }
            }
            return ActionResult.PASS;
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!enabled) {
                queue.clear();
                return;
            }
            for (Placed p : queue) {
                if (p.world().getServer() != server || !allowServer(server)) continue;
                for (EndCrystalEntity c : p.world().getEntitiesByClass(EndCrystalEntity.class, new Box(p.pos()), e -> true)) {
                    c.damage(p.world(), p.world().getDamageSources().playerAttack(p.player()), 1.0F);
                }
            }
            queue.clear();
        });
    }
}