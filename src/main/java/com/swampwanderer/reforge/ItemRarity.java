package com.swampwanderer.reforge;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

public enum ItemRarity implements StringRepresentable {
    COMMON(0, "common", "Common", 0xFFFFFF, ChatFormatting.WHITE, 0.50f, 2, 2, 2),
    UNCOMMON(1, "uncommon", "Uncommon", 0x55FF55, ChatFormatting.GREEN, 0.75f, 3, 3, 3),
    RARE(2, "rare", "Rare", 0x5555FF, ChatFormatting.BLUE, 1.00f, 5, 1, 4),
    EPIC(3, "epic", "Epic", 0x9933FF, ChatFormatting.DARK_PURPLE, 1.50f, 8, 2, 5),
    LEGENDARY(4, "legendary", "Legendary", 0xFFAA00, ChatFormatting.GOLD, 2.00f, 12, 1, 7),
    MYTHIC(5, "mythic", "Mythic", 0xFF3B3B, ChatFormatting.RED, 2.50f, 18, 2, 10);

    public static final Codec<ItemRarity> CODEC = StringRepresentable.fromEnum(ItemRarity::values);
    public static final StreamCodec<ByteBuf, ItemRarity> STREAM_CODEC = ByteBufCodecs.idMapper(
        idx -> values()[Math.max(0, Math.min(values().length - 1, idx))],
        ItemRarity::ordinal
    );

    private final int index;
    private final String id;
    private final String displayName;
    private final int color;
    private final ChatFormatting chatFormatting;
    private final float multiplier;
    private final int reforgeXpLevels;
    private final int reforgeMaterialCount;
    private final int repairXpLevels;

    ItemRarity(
        int index,
        String id,
        String displayName,
        int color,
        ChatFormatting chatFormatting,
        float multiplier,
        int reforgeXpLevels,
        int reforgeMaterialCount,
        int repairXpLevels
    ) {
        this.index = index;
        this.id = id;
        this.displayName = displayName;
        this.color = color;
        this.chatFormatting = chatFormatting;
        this.multiplier = multiplier;
        this.reforgeXpLevels = reforgeXpLevels;
        this.reforgeMaterialCount = reforgeMaterialCount;
        this.repairXpLevels = repairXpLevels;
    }

    public int index() { return index; }
    public String id() { return id; }
    public String displayName() { return displayName; }
    public int color() { return color; }
    public ChatFormatting chatFormatting() { return chatFormatting; }
    public float multiplier() { return multiplier; }
    public int reforgeXpLevels() { return reforgeXpLevels; }
    public int reforgeMaterialCount() { return reforgeMaterialCount; }
    public int repairXpLevels() { return repairXpLevels; }

    public ItemRarity next() {
        int nextIdx = Math.min(MYTHIC.index, this.index + 1);
        return values()[nextIdx];
    }

    public static ItemRarity max(ItemRarity a, ItemRarity b) {
        return a.index >= b.index ? a : b;
    }

    public static ItemRarity effective(ItemRarity base, boolean recombobulated) {
        if (!recombobulated) {
            return base;
        }
        return base.next();
    }

    public MutableComponent badgeComponent() {
        return Component.literal("[" + displayName + "]").withStyle(style -> style.withColor(color));
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
