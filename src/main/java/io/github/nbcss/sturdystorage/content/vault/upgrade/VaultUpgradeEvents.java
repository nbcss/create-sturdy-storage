package io.github.nbcss.sturdystorage.content.vault.upgrade;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;


public final class VaultUpgradeEvents {

    private VaultUpgradeEvents() {
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player instanceof FakePlayer || player.isSpectator() || !player.mayBuild()) {
            return;
        }
        Level level = event.getLevel();
        VaultUpgrade.Plan plan = VaultUpgrade.analyse(level, event.getPos(), event.getItemStack(), player);
        if (plan == null) {
            return;
        }
        // Applies to this vault: the click is ours either way (swings the arm on the client).
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        for (var part : plan.parts()) {
            if (!level.mayInteract(player, part)) {
                return;
            }
        }
        VaultUpgrade.Status status = plan.status(player);
        if (status != VaultUpgrade.Status.CAN_UPGRADE) {
            VaultUpgrade.deny(level, player, event.getPos(), status);
            return;
        }
        VaultUpgrade.perform(serverLevel, serverPlayer, plan);
    }
}
