package de.anchortrainer;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class AnchorTrainer implements ClientModInitializer {
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("anchortrainer.txt");
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "anchor-trainer-timer");
        t.setDaemon(true);
        return t;
    });

    private static double delayMs = 50;
    private static boolean enabled = true;

    @Override
    public void onInitializeClient() {
        load();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                literal("anchor")
                        .then(delayCommand("delay"))
                        .then(delayCommand("Delay"))
                        .then(literal("on").executes(c -> toggle(c.getSource(), true)))
                        .then(literal("off").executes(c -> toggle(c.getSource(), false)))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> delayCommand(String name) {
        return literal(name).then(argument("ms", StringArgumentType.greedyString())
                .executes(c -> setDelay(c.getSource(), StringArgumentType.getString(c, "ms"))));
    }

    private static int setDelay(FabricClientCommandSource source, String text) {
        try {
            // Accept both "0.3" and "0,3", with or without "ms"
            double value = Double.parseDouble(text.toLowerCase().replace("ms", "").replace(',', '.').trim());
            if (!(value >= 0 && value <= 5000)) throw new NumberFormatException();
            delayMs = value;
            save();
            source.sendFeedback(Component.literal("Anchor delay: " + value + " ms"));
            return 1;
        } catch (NumberFormatException e) {
            source.sendError(Component.literal("Please enter a number from 0 to 5000"));
            return 0;
        }
    }

    private static int toggle(FabricClientCommandSource source, boolean on) {
        enabled = on;
        source.sendFeedback(Component.literal("Anchor Trainer " + (on ? "on" : "off")));
        return 1;
    }

    /** Training tool: only active in your own singleplayer world. */
    private static boolean allowed() {
        return enabled && Minecraft.getInstance().hasSingleplayerServer();
    }

    public static void onAnchorPlaced(BlockPos pos, BlockHitResult hit) {
        if (allowed()) later(() -> charge(pos, hit));
    }

    private static void later(Runnable action) {
        Minecraft mc = Minecraft.getInstance();
        TIMER.schedule(() -> mc.execute(action), Math.round(delayMs * 1000), TimeUnit.MICROSECONDS);
    }

    private static void charge(BlockPos pos, BlockHitResult hit) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!allowed() || player == null || mc.gameMode == null || mc.screen != null) return;
        // While sneaking, the glowstone would be placed as a block instead
        if (player.isSecondaryUseActive()) return;

        BlockState state = player.level().getBlockState(pos);
        // Only charge an empty anchor, so exactly one glowstone is used
        if (!state.is(Blocks.RESPAWN_ANCHOR) || state.getValue(RespawnAnchorBlock.CHARGE) != 0) return;
        if (!select(player, Items.GLOWSTONE)) return;

        BlockHitResult onAnchor = new BlockHitResult(Vec3.atCenterOf(pos), hit.getDirection(), pos, false);
        if (mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, onAnchor).consumesAction()) {
            player.swing(InteractionHand.MAIN_HAND);
            later(() -> {
                if (allowed() && mc.player != null) select(mc.player, Items.TOTEM_OF_UNDYING);
            });
        }
    }

    /** Selects the item in the hotbar. Returns false if it is not there. */
    private static boolean select(LocalPlayer player, Item item) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getItem(slot).is(item)) {
                player.getInventory().setSelectedSlot(slot);
                return true;
            }
        }
        return false;
    }

    private static void load() {
        try {
            if (Files.exists(CONFIG)) delayMs = Double.parseDouble(Files.readString(CONFIG).trim());
        } catch (IOException | NumberFormatException ignored) {
            delayMs = 50;
        }
    }

    private static void save() {
        try {
            Files.writeString(CONFIG, Double.toString(delayMs));
        } catch (IOException e) {
            System.err.println("Could not save anchor delay: " + e.getMessage());
        }
    }
}
