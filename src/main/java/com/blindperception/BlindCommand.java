package com.blindperception;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** /blind cure|afflict|status — controls innate blindness state. */
public final class BlindCommand {

    private BlindCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("blind")
                .then(Commands.literal("cure")
                        .executes(ctx -> apply(ctx, self(ctx), false))
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> apply(ctx, EntityArgument.getPlayer(ctx, "target"), false))))
                .then(Commands.literal("afflict")
                        .executes(ctx -> apply(ctx, self(ctx), true))
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> apply(ctx, EntityArgument.getPlayer(ctx, "target"), true))))
                .then(Commands.literal("status")
                        .executes(ctx -> status(ctx, self(ctx)))
                        .then(Commands.argument("target", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> status(ctx, EntityArgument.getPlayer(ctx, "target"))))));
    }

    private static ServerPlayer self(CommandContext<CommandSourceStack> ctx)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return ctx.getSource().getPlayerOrException();
    }

    private static int apply(CommandContext<CommandSourceStack> ctx, ServerPlayer target, boolean blind) {
        if (blind) {
            Blindness.setInnate(target, true);
            target.displayClientMessage(Component.translatable("message.blind_perception.blinded"), false);
        } else {
            BlindRecovery.restoreSight(target);
        }
        String name = target.getName().getString();
        ctx.getSource().sendSuccess(() -> Component.translatable(
                blind ? "command.blind_perception.afflicted" : "command.blind_perception.cured", name), true);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> ctx, ServerPlayer target) {
        boolean innate = Blindness.isInnate(target);
        boolean active = Blindness.isBlind(target);
        ctx.getSource().sendSuccess(() -> Component.translatable(
                "command.blind_perception.status",
                target.getName().getString(),
                Component.translatable(innate ? "command.blind_perception.yes" : "command.blind_perception.no"),
                Component.translatable(active ? "command.blind_perception.yes" : "command.blind_perception.no")), false);
        return 1;
    }
}
