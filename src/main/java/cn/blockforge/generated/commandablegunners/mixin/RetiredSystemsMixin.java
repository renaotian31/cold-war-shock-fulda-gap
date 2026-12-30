package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.entity_walls.AdvisorTutorial;
import cn.blockforge.generated.entity_walls.DiplomacyManager;
import cn.blockforge.generated.entity_walls.ManagementBookData;
import cn.blockforge.generated.entity_walls.ModNetwork;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = AdvisorTutorial.class, remap = false)
abstract class RetiredSystemsMixin {
    @Inject(method = {"onRtsOpened", "onCapitalCompleted", "onAdvisorPlayerLogin", "onChapterWatched"},
            at = @At("HEAD"), cancellable = true)
    private static void cg$stopTutorial(CallbackInfo ci) {
        ci.cancel();
    }

    @Mixin(value = ManagementBookData.class, remap = false)
    abstract static class Book {
        @Inject(method = "snapshot", at = @At("HEAD"), cancellable = true)
        private static void cg$onlyDiplomacy(ServerPlayer player,
                CallbackInfoReturnable<ManagementBookData.Snapshot> cir) {
            cir.setReturnValue(player == null
                    ? new ManagementBookData.Snapshot(List.of(), List.of(), List.of(), List.of(), List.of())
                    : new ManagementBookData.Snapshot(List.of(), List.of(), DiplomacyManager.snapshotEncoded(player),
                            DiplomacyManager.snapshotLettersEncoded(player), DiplomacyManager.snapshotGiftSources(player)));
        }
    }

    @Mixin(value = ModNetwork.class, remap = false)
    abstract static class Network {
        // 保留消息编号，避免后面的建造、生产、指令消息错位。
        @Inject(method = {"handleBlacksmithUpgrade", "handleBlacksmithUpgradeCancel", "handleAltarUpgrade",
                "handleAltarUpgradeCancel", "handleBoneBurrowResearch", "handleBoneTowerTech",
                "handleBoneTowerTechCancel", "handleOpenTownChest"}, at = @At("HEAD"), cancellable = true)
        private static void cg$rejectRetiredRequests(@Coerce Object message, Supplier<NetworkEvent.Context> context,
                                                     CallbackInfo ci) {
            context.get().setPacketHandled(true);
            ci.cancel();
        }

        @Inject(method = {"sendSpecialEventNoticeTo", "sendSpecialEventOpenTo", "sendSpecialEventResultTo"},
                at = @At("HEAD"), cancellable = true)
        private static void cg$skipRetiredEventMessages(CallbackInfo ci) {
            ci.cancel();
        }
    }

    @Mixin(targets = "cn.blockforge.generated.entity_walls.FactionCommand", remap = false)
    abstract static class Commands {
        @Redirect(method = "onRegisterCommands", at = @At(value = "INVOKE",
                target = "Lcom/mojang/brigadier/CommandDispatcher;register(Lcom/mojang/brigadier/builder/LiteralArgumentBuilder;)Lcom/mojang/brigadier/tree/LiteralCommandNode;"))
        private static LiteralCommandNode<CommandSourceStack> cg$skipRetiredCommands(
                CommandDispatcher<CommandSourceStack> dispatcher, LiteralArgumentBuilder<CommandSourceStack> command) {
            return switch (command.getLiteral()) {
                case "ewtech", "ewspecial" -> command.build();
                default -> dispatcher.register(command);
            };
        }
    }
}
