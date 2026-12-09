package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Registers NeoForge player data attachments for progression state.
 */
public final class ProgressionAttachments {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, SwampWandererMod.MODID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<PlayerProgressionData>> PLAYER_PROGRESSION =
        ATTACHMENTS.register(
            "player_progression",
            () -> AttachmentType.serializable(PlayerProgressionData::new).copyOnDeath().build()
        );

    private ProgressionAttachments() {}

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }
}
