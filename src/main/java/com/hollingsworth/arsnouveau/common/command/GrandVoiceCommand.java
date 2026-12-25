package com.hollingsworth.arsnouveau.common.command;

import com.hollingsworth.arsnouveau.ArsNouveau;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandSpells;
import com.hollingsworth.arsnouveau.setup.config.ServerConfig;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Lets operators choose whether grand spells must be spoken. The choice is saved in the server config.
 */
@EventBusSubscriber(modid = ArsNouveau.MODID)
public final class GrandVoiceCommand {
    private GrandVoiceCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ars-grand-voice")
                .requires(source -> source.hasPermission(2))
                .executes(context -> show(context.getSource()))
                .then(Commands.literal("on").executes(context -> set(context.getSource(), true)))
                .then(Commands.literal("off").executes(context -> set(context.getSource(), false))));
    }

    private static int show(CommandSourceStack source) {
        String key = GrandSpells.isVoiceRequired() ? "grand_voice_is_on" : "grand_voice_is_off";
        source.sendSuccess(() -> Component.translatable("ars_nouveau.incantation." + key), false);
        return 1;
    }

    private static int set(CommandSourceStack source, boolean required) {
        ServerConfig.GRAND_SPELLS_REQUIRE_VOICE.set(required);
        ServerConfig.GRAND_SPELLS_REQUIRE_VOICE.save();
        String key = required ? "grand_voice_on" : "grand_voice_off";
        source.sendSuccess(() -> Component.translatable("ars_nouveau.incantation." + key), true);
        return 1;
    }
}
