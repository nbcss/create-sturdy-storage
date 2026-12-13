package io.github.nbcss.sturdystorage.client;

import com.simibubi.create.content.equipment.blueprint.BlueprintOverlayRenderer;
import io.github.nbcss.sturdystorage.content.vault.upgrade.VaultUpgrade;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.ClientTickEvent;


public final class VaultUpgradeClientHandler {

    private static final String OUTLINE_SLOT = "createsturdystorage_vault_upgrade";
    private static final int COLOR_OK = 0x95CD41;
    private static final int COLOR_BAD = 0xEA5C2B;

    private VaultUpgradeClientHandler() {
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null || player.isSpectator() || !player.mayBuild()) {
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        VaultUpgrade.Plan plan = null;
        for (InteractionHand hand : InteractionHand.values()) {
            plan = VaultUpgrade.analyse(mc.level, hit.getBlockPos(), player.getItemInHand(hand), player);
            if (plan != null) {
                break;
            }
        }
        if (plan == null) {
            return;
        }

        VaultUpgrade.Status status = plan.status(player);
        if (plan.cost() > 0) {
            boolean enough = VaultUpgrade.countItems(player, plan.upgradeItem()) >= plan.cost();
            BlueprintOverlayRenderer.displayChainRequirements(plan.upgradeItem(), plan.cost(), enough);
        }
        Outliner.getInstance().showAABB(OUTLINE_SLOT, plan.bounds())
                .colored(status == VaultUpgrade.Status.CAN_UPGRADE ? COLOR_OK : COLOR_BAD)
                .lineWidth(1 / 16f);
        player.displayClientMessage(status.message(), true);
    }
}
