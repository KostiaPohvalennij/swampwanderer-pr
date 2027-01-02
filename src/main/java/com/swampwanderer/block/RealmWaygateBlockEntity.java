package com.swampwanderer.block;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Stores bidirectional Realm Waygate destination link and optional display name.
 * Zero client imports — safe on dedicated server.
 */
public class RealmWaygateBlockEntity extends BlockEntity {
    private static final String TAG_LINKED = "Linked";
    private static final String TAG_TARGET_DIM = "TargetDim";
    private static final String TAG_TARGET_X = "TargetX";
    private static final String TAG_TARGET_Y = "TargetY";
    private static final String TAG_TARGET_Z = "TargetZ";
    private static final String TAG_PORTAL_NAME = "PortalName";
    public static final int REALM_SCALE = 8;
    public static final int REALM_PLATFORM_Y = 64;

    public static BlockPos toRealmHubPos(BlockPos worldPos) {
        return new BlockPos(
            Math.floorDiv(worldPos.getX(), REALM_SCALE),
            REALM_PLATFORM_Y,
            Math.floorDiv(worldPos.getZ(), REALM_SCALE)
        );
    }

    private boolean linked = false;
    @Nullable
    private ResourceKey<Level> targetDim;
    @Nullable
    private BlockPos targetPos;
    private String portalName = "";

    public RealmWaygateBlockEntity(BlockPos pos, BlockState state) {
        super(SwampWandererMod.REALM_WAYGATE_BE.get(), pos, state);
    }

    public boolean isLinked() {
        return linked && targetDim != null && targetPos != null;
    }

    @Nullable
    public ResourceKey<Level> getTargetDim() {
        return targetDim;
    }

    @Nullable
    public BlockPos getTargetPos() {
        return targetPos;
    }

    public String getPortalName() {
        return portalName;
    }

    public void setLink(ResourceKey<Level> dim, BlockPos pos) {
        this.linked = dim != null && pos != null;
        this.targetDim = dim;
        this.targetPos = pos != null ? pos.immutable() : null;
        syncToClients();
    }

    public void clearLink() {
        this.linked = false;
        this.targetDim = null;
        this.targetPos = null;
        syncToClients();
    }

    public void setPortalName(String name) {
        this.portalName = name == null ? "" : name.trim();
        syncToClients();
    }

    private void syncToClients() {
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean(TAG_LINKED, linked);
        if (targetDim != null) {
            tag.putString(TAG_TARGET_DIM, targetDim.location().toString());
        }
        if (targetPos != null) {
            tag.putInt(TAG_TARGET_X, targetPos.getX());
            tag.putInt(TAG_TARGET_Y, targetPos.getY());
            tag.putInt(TAG_TARGET_Z, targetPos.getZ());
        }
        if (!portalName.isEmpty()) {
            tag.putString(TAG_PORTAL_NAME, portalName);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        linked = tag.getBoolean(TAG_LINKED);
        if (tag.contains(TAG_TARGET_DIM)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_TARGET_DIM));
            targetDim = id != null ? ResourceKey.create(Registries.DIMENSION, id) : null;
        } else {
            targetDim = null;
        }
        if (tag.contains(TAG_TARGET_X)) {
            targetPos = new BlockPos(tag.getInt(TAG_TARGET_X), tag.getInt(TAG_TARGET_Y), tag.getInt(TAG_TARGET_Z));
        } else {
            targetPos = null;
        }
        portalName = tag.getString(TAG_PORTAL_NAME);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
