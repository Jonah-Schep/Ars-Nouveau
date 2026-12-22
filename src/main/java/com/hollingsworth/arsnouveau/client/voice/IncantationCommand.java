package com.hollingsworth.arsnouveau.client.voice;

import com.hollingsworth.arsnouveau.ArsNouveau;
import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import com.hollingsworth.arsnouveau.common.spell.incantation.IncantationText;
import com.hollingsworth.arsnouveau.setup.config.ServerConfig;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

import java.io.IOException;
import java.util.List;

/**
 * Client-side commands for managing incantations. Slots are numbered from 1 here to match the quick cast keys.
 */
@EventBusSubscriber(modid = ArsNouveau.MODID, value = Dist.CLIENT)
public final class IncantationCommand {
    private IncantationCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("incantation")
                .then(Commands.literal("download").executes(IncantationCommand::download))
                .then(Commands.literal("list").executes(IncantationCommand::list))
                .then(Commands.literal("reload").executes(IncantationCommand::reload))
                .then(Commands.literal("bind")
                        .then(Commands.argument("slot", IntegerArgumentType.integer(1))
                                .then(Commands.argument("phrase", StringArgumentType.greedyString())
                                        .executes(IncantationCommand::bind))))
                .then(Commands.literal("unbind")
                        .then(Commands.argument("phrase", StringArgumentType.greedyString())
                                .executes(IncantationCommand::unbind))));
    }

    private static int download(CommandContext<CommandSourceStack> context) {
        if (WhisperModel.isInstalled()) {
            return succeed(context, "already_downloaded");
        }
        if (!VoiceCasting.downloadModel()) {
            return fail(context, "busy");
        }
        return succeed(context, "downloading", WhisperModel.SIZE_MB);
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        AbstractCaster<?> caster = heldCaster();
        if (caster == null) {
            return fail(context, "no_caster");
        }
        List<Incantation> incantations = IncantationBook.available(caster);
        int found = incantations.size();
        for (int slot = 0; slot < caster.getMaxSlots(); slot++) {
            Incantation grand = GrandIncantations.forSlot(caster, slot);
            if (grand != null) {
                found++;
                succeed(context, "entry_grand", slot + 1, caster.getSpellName(slot), IncantationText.countWords(grand.phrase()));
            }
        }
        if (found == 0) {
            return fail(context, "none_available");
        }
        for (Incantation incantation : incantations) {
            succeed(context, "entry", incantation.phrase(), incantation.slot() + 1, caster.getSpellName(incantation.slot()));
        }
        return found;
    }

    private static int reload(CommandContext<CommandSourceStack> context) {
        try {
            IncantationBook.load();
            GrandIncantations.load();
            return succeed(context, "reloaded");
        } catch (IOException e) {
            return fail(context, "load_failed", e.getMessage());
        }
    }

    private static int bind(CommandContext<CommandSourceStack> context) {
        AbstractCaster<?> caster = heldCaster();
        if (caster == null) {
            return fail(context, "no_caster");
        }
        String phrase = StringArgumentType.getString(context, "phrase").trim();
        if (!ServerConfig.ALLOW_PLAYER_INCANTATIONS.get() || !IncantationBook.isAllowed(phrase)) {
            return fail(context, "not_allowed", phrase);
        }
        int slot = IntegerArgumentType.getInteger(context, "slot");
        if (slot > caster.getMaxSlots() || caster.getSpell(slot - 1).isEmpty()) {
            return fail(context, "empty_slot", slot);
        }
        if (GrandIncantations.forSlot(caster, slot - 1) != null) {
            return fail(context, "bind_grand", slot);
        }
        String spellName = caster.getSpellName(slot - 1);
        if (IncantationText.normalize(spellName).isEmpty()) {
            return fail(context, "unnamed_spell", slot);
        }
        try {
            IncantationBook.bind(phrase, spellName);
            return succeed(context, "bound", phrase, spellName);
        } catch (IOException e) {
            return fail(context, "save_failed", e.getMessage());
        }
    }

    private static int unbind(CommandContext<CommandSourceStack> context) {
        String phrase = StringArgumentType.getString(context, "phrase").trim();
        try {
            return IncantationBook.unbind(phrase) ? succeed(context, "unbound", phrase) : fail(context, "not_bound", phrase);
        } catch (IOException e) {
            return fail(context, "save_failed", e.getMessage());
        }
    }

    private static AbstractCaster<?> heldCaster() {
        return VoiceCasting.heldCaster(Minecraft.getInstance().player);
    }

    private static int succeed(CommandContext<CommandSourceStack> context, String key, Object... args) {
        context.getSource().sendSuccess(() -> Component.translatable("ars_nouveau.incantation." + key, args), false);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> context, String key, Object... args) {
        context.getSource().sendFailure(Component.translatable("ars_nouveau.incantation." + key, args));
        return 0;
    }
}
