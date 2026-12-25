package com.hollingsworth.arsnouveau.common.network;

import com.hollingsworth.arsnouveau.ArsNouveau;
import com.hollingsworth.arsnouveau.api.registry.SpellCasterRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import com.hollingsworth.arsnouveau.api.util.StackUtil;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandExhaustion;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandSpells;
import com.hollingsworth.arsnouveau.common.spell.incantation.IncantationText;
import com.hollingsworth.arsnouveau.common.util.PortUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/**
 * Casts a grand spell after its incantation was spoken. The server checks the length of what was heard itself.
 */
public class PacketSpeakIncantation extends PacketQuickCast {
    public static final Type<PacketSpeakIncantation> TYPE = new Type<>(ArsNouveau.prefix("speak_incantation"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PacketSpeakIncantation> CODEC = StreamCodec.ofMember(PacketSpeakIncantation::toBytes, PacketSpeakIncantation::new);

    private final String transcript;

    public PacketSpeakIncantation(int slot, String transcript) {
        super(slot);
        this.transcript = transcript;
    }

    public PacketSpeakIncantation(RegistryFriendlyByteBuf buf) {
        super(buf);
        this.transcript = buf.readUtf();
    }

    @Override
    public void toBytes(RegistryFriendlyByteBuf buf) {
        super.toBytes(buf);
        buf.writeUtf(transcript);
    }

    @Override
    public void onServerReceived(MinecraftServer minecraftServer, ServerPlayer player) {
        InteractionHand hand = StackUtil.getQuickCaster(player);
        AbstractCaster<?> caster = hand == null ? null : SpellCasterRegistry.from(player.getItemInHand(hand));
        if (caster == null || !GrandSpells.isEnabled()) {
            return;
        }
        int requiredWords = GrandSpells.requiredWords(caster.getSpell(slot).unsafeList(), caster.getBonusGlyphSlots());
        if (!IncantationText.isLongEnough(transcript, requiredWords)) {
            PortUtil.sendMessageNoSpam(player, Component.translatable("ars_nouveau.incantation.too_short", requiredWords));
            return;
        }
        if (GrandExhaustion.isExhausted(player) && !player.isCreative()) {
            PortUtil.sendMessageNoSpam(player, GrandExhaustion.waitMessage(player));
            return;
        }
        GrandSpells.chant(() -> super.onServerReceived(minecraftServer, player));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
