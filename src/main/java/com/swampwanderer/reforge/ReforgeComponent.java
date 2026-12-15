package com.swampwanderer.reforge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Stored on reforgable combat gear under {@code swampwanderer:reforge}.
 */
public record ReforgeComponent(
    List<String> reforgeIds,
    ItemRarity baseRarity,
    boolean recombobulated,
    int extraSlots
) {
    public static final int BASE_SLOTS = 1;
    public static final int MAX_EXTRA_SLOTS = 2;

    public static final Codec<ReforgeComponent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.listOf().optionalFieldOf("reforge_ids", List.of()).forGetter(ReforgeComponent::reforgeIds),
        ItemRarity.CODEC.optionalFieldOf("base_rarity", ItemRarity.COMMON).forGetter(ReforgeComponent::baseRarity),
        Codec.BOOL.optionalFieldOf("recombobulated", false).forGetter(ReforgeComponent::recombobulated),
        Codec.INT.optionalFieldOf("extra_slots", 0).forGetter(ReforgeComponent::extraSlots)
    ).apply(instance, ReforgeComponent::new));

    public static final StreamCodec<ByteBuf, ReforgeComponent> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()),
        ReforgeComponent::reforgeIds,
        ItemRarity.STREAM_CODEC,
        ReforgeComponent::baseRarity,
        ByteBufCodecs.BOOL,
        ReforgeComponent::recombobulated,
        ByteBufCodecs.VAR_INT,
        ReforgeComponent::extraSlots,
        ReforgeComponent::new
    );

    public ReforgeComponent {
        reforgeIds = reforgeIds == null ? List.of() : List.copyOf(reforgeIds);
        extraSlots = Math.max(0, Math.min(MAX_EXTRA_SLOTS, extraSlots));
    }

    public static ReforgeComponent ofRarity(ItemRarity baseRarity) {
        return new ReforgeComponent(List.of(), baseRarity, false, 0);
    }

    public int totalSlots() {
        return BASE_SLOTS + extraSlots;
    }

    public boolean canExpandSlots() {
        return extraSlots < MAX_EXTRA_SLOTS;
    }

    public ItemRarity effectiveRarity() {
        return ItemRarity.effective(baseRarity, recombobulated);
    }

    public boolean hasReforge() {
        for (String id : reforgeIds) {
            if (ReforgeModifier.byId(id) != null) {
                return true;
            }
        }
        return false;
    }

    public boolean hasReforgeId(String id) {
        return id != null && reforgeIds.contains(id);
    }

    public ReforgeComponent withReforge(String newReforgeId) {
        if (newReforgeId == null || newReforgeId.isEmpty()) {
            return this;
        }
        List<String> next = new ArrayList<>(reforgeIds);
        if (next.contains(newReforgeId)) {
            return this;
        }
        if (next.size() < totalSlots()) {
            next.add(newReforgeId);
        } else if (!next.isEmpty()) {
            next.set(next.size() - 1, newReforgeId);
        } else {
            next.add(newReforgeId);
        }
        return new ReforgeComponent(next, baseRarity, recombobulated, extraSlots);
    }

    public ReforgeComponent withRecombobulated() {
        return new ReforgeComponent(reforgeIds, baseRarity, true, extraSlots);
    }

    public ReforgeComponent withExpandedSlot() {
        return new ReforgeComponent(reforgeIds, baseRarity, recombobulated, Math.min(MAX_EXTRA_SLOTS, extraSlots + 1));
    }

    public ReforgeComponent withBaseRarity(ItemRarity newBase) {
        return new ReforgeComponent(reforgeIds, newBase, recombobulated, extraSlots);
    }
}
