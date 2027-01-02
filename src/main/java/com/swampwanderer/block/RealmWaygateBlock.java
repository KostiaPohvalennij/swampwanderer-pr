package com.swampwanderer.block;

import com.mojang.serialization.MapCodec;
import com.swampwanderer.SwampWandererMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Realm Waygate — 2-block-tall portal arch using Iron's Spellbooks' portal_frame silhouette.
 * Placing a Waygate in the Overworld (or any non-hub world) automatically mirrors it onto
 * the Realm Between Realms platform at 1:8 Nether-style coordinate scale (y = 64).
 * Walking through teleports between the world and the Realm Between Realms hub.
 */
public class RealmWaygateBlock extends BaseEntityBlock {
    public static final MapCodec<RealmWaygateBlock> CODEC = simpleCodec(RealmWaygateBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    public static final ResourceKey<Level> REALM_BETWEEN_REALMS = ResourceKey.create(
        Registries.DIMENSION,
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "realm_between_realms")
    );
    public static final int REALM_SCALE = 8;
    public static final int REALM_PLATFORM_Y = 64;
    private static final String TAG_TELEPORT_CD = "sw_waygate_cd_until";
    private static final long TELEPORT_COOLDOWN_TICKS = 35L;
    private static final ThreadLocal<Boolean> SUPPRESS_MIRROR_SYNC = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final VoxelShape NORTH_SHAPE = Block.box(0, 0, 12, 16, 16, 16);
    private static final VoxelShape SOUTH_SHAPE = Block.box(0, 0, 0, 16, 16, 4);
    private static final VoxelShape WEST_SHAPE = Block.box(12, 0, 0, 16, 16, 16);
    private static final VoxelShape EAST_SHAPE = Block.box(0, 0, 0, 4, 16, 16);

    public RealmWaygateBlock() {
        this(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_BLACK)
            .strength(3.0f, 1200.0f)
            .sound(SoundType.DEEPSLATE_BRICKS)
            .lightLevel(s -> 11)
            .noOcclusion());
    }

    public RealmWaygateBlock(BlockBehaviour.Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any()
            .setValue(FACING, Direction.NORTH)
            .setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** Pure 1:8 coordinate mapping from Overworld/external world into the Realm Between Realms hub. */
    public static BlockPos toRealmHubPos(BlockPos worldPos) {
        return RealmWaygateBlockEntity.toRealmHubPos(worldPos);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? RenderShape.MODEL : RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH_SHAPE;
            case WEST -> WEST_SHAPE;
            case EAST -> EAST_SHAPE;
            default -> NORTH_SHAPE;
        };
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        // Walkable portal interior so players step right inside the arch
        return Shapes.empty();
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new RealmWaygateBlockEntity(pos, state) : null;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        Level level = ctx.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(ctx)) {
            return null;
        }
        return defaultBlockState()
            .setValue(FACING, ctx.getHorizontalDirection().getOpposite())
            .setValue(HALF, DoubleBlockHalf.LOWER);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), 3);
        if (level.isClientSide || !(level instanceof ServerLevel sl) || Boolean.TRUE.equals(SUPPRESS_MIRROR_SYNC.get())) {
            return;
        }
        String customName = stack.has(DataComponents.CUSTOM_NAME) ? stack.getHoverName().getString() : "";
        if (sl.dimension().equals(REALM_BETWEEN_REALMS)) {
            if (!customName.isEmpty() && sl.getBlockEntity(pos) instanceof RealmWaygateBlockEntity be) {
                be.setPortalName(customName);
            }
            return;
        }
        ensureMirrorPortalInRealm(sl, pos, state.getValue(FACING), customName, placer instanceof ServerPlayer sp ? sp : null);
    }

    private static void ensureMirrorPortalInRealm(
        ServerLevel worldLevel, BlockPos worldPos, Direction facing, String name, @Nullable ServerPlayer notifier
    ) {
        MinecraftServer server = worldLevel.getServer();
        ServerLevel hubLevel = server.getLevel(REALM_BETWEEN_REALMS);
        if (hubLevel == null) {
            if (notifier != null) {
                notifier.displayClientMessage(
                    Component.translatable("message.swampwanderer.waygate.no_dimension").withStyle(ChatFormatting.RED),
                    true
                );
            }
            return;
        }
        BlockPos desired = toRealmHubPos(worldPos);
        BlockPos hubPos = findFreeHubPos(hubLevel, desired);
        buildHubPad(hubLevel, hubPos);

        SUPPRESS_MIRROR_SYNC.set(Boolean.TRUE);
        try {
            BlockState base = SwampWandererMod.REALM_WAYGATE.get().defaultBlockState().setValue(FACING, facing);
            hubLevel.setBlock(hubPos, base.setValue(HALF, DoubleBlockHalf.LOWER), 3);
            hubLevel.setBlock(hubPos.above(), base.setValue(HALF, DoubleBlockHalf.UPPER), 3);
        } finally {
            SUPPRESS_MIRROR_SYNC.set(Boolean.FALSE);
        }

        if (worldLevel.getBlockEntity(worldPos) instanceof RealmWaygateBlockEntity worldBe) {
            worldBe.setLink(REALM_BETWEEN_REALMS, hubPos);
            if (!name.isEmpty()) worldBe.setPortalName(name);
        }
        if (hubLevel.getBlockEntity(hubPos) instanceof RealmWaygateBlockEntity hubBe) {
            hubBe.setLink(worldLevel.dimension(), worldPos);
            if (!name.isEmpty()) hubBe.setPortalName(name);
        }
        if (notifier != null) {
            notifier.displayClientMessage(
                Component.translatable("message.swampwanderer.waygate.linked", hubPos.getX(), hubPos.getY(), hubPos.getZ())
                    .withStyle(ChatFormatting.LIGHT_PURPLE),
                true
            );
        }
    }

    private static BlockPos findFreeHubPos(ServerLevel hubLevel, BlockPos desired) {
        if (!hubLevel.getBlockState(desired).is(SwampWandererMod.REALM_WAYGATE.get())) {
            return desired;
        }
        for (int r = 2; r <= 24; r += 2) {
            for (int dx = -r; dx <= r; dx += 2) {
                for (int dz = -r; dz <= r; dz += 2) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    BlockPos cand = desired.offset(dx, 0, dz);
                    if (!hubLevel.getBlockState(cand).is(SwampWandererMod.REALM_WAYGATE.get())) {
                        return cand;
                    }
                }
            }
        }
        return desired;
    }

    private static void buildHubPad(ServerLevel hubLevel, BlockPos center) {
        int floorY = center.getY() - 1;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos floorPos = new BlockPos(center.getX() + dx, floorY, center.getZ() + dz);
                Block floorBlock;
                if (dx == 0 && dz == 0) {
                    floorBlock = Blocks.SEA_LANTERN;
                } else if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                    floorBlock = Blocks.CRYING_OBSIDIAN;
                } else if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    floorBlock = Blocks.POLISHED_DEEPSLATE;
                } else {
                    floorBlock = Blocks.DEEPSLATE_TILES;
                }
                hubLevel.setBlock(floorPos, floorBlock.defaultBlockState(), 3);
                for (int dy = 0; dy <= 3; dy++) {
                    BlockPos airPos = new BlockPos(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!hubLevel.getBlockState(airPos).is(SwampWandererMod.REALM_WAYGATE.get())) {
                        hubLevel.setBlock(airPos, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            DoubleBlockHalf half = state.getValue(HALF);
            BlockPos otherHalf = half == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
            if (level.getBlockState(otherHalf).is(this)) {
                level.removeBlock(otherHalf, false);
            }
            if (!level.isClientSide && level instanceof ServerLevel sl
                    && half == DoubleBlockHalf.LOWER
                    && !Boolean.TRUE.equals(SUPPRESS_MIRROR_SYNC.get())
                    && sl.getBlockEntity(pos) instanceof RealmWaygateBlockEntity be
                    && be.isLinked()) {
                ServerLevel targetLevel = sl.getServer().getLevel(be.getTargetDim());
                BlockPos targetPos = be.getTargetPos();
                if (targetLevel != null && targetPos != null && targetLevel.getBlockState(targetPos).is(this)) {
                    SUPPRESS_MIRROR_SYNC.set(Boolean.TRUE);
                    try {
                        targetLevel.removeBlock(targetPos.above(), false);
                        targetLevel.removeBlock(targetPos, false);
                    } finally {
                        SUPPRESS_MIRROR_SYNC.set(Boolean.FALSE);
                    }
                }
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected ItemInteractionResult useItemOn(
        ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit
    ) {
        if (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME)) {
            if (!level.isClientSide && level instanceof ServerLevel sl) {
                BlockPos basePos = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
                String newName = stack.getHoverName().getString();
                if (sl.getBlockEntity(basePos) instanceof RealmWaygateBlockEntity be) {
                    be.setPortalName(newName);
                    if (be.isLinked()) {
                        ServerLevel targetLevel = sl.getServer().getLevel(be.getTargetDim());
                        if (targetLevel != null && targetLevel.getBlockEntity(be.getTargetPos()) instanceof RealmWaygateBlockEntity tBe) {
                            tBe.setPortalName(newName);
                        }
                    }
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    player.displayClientMessage(
                        Component.translatable("message.swampwanderer.waygate.renamed", newName).withStyle(ChatFormatting.GOLD),
                        true
                    );
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level instanceof ServerLevel sl) {
            BlockPos basePos = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
            if (sl.getBlockEntity(basePos) instanceof RealmWaygateBlockEntity be && be.isLinked()) {
                BlockPos tp = be.getTargetPos();
                String label = be.getPortalName().isEmpty()
                    ? String.format("%d, %d, %d", tp.getX(), tp.getY(), tp.getZ())
                    : be.getPortalName() + String.format(" (%d, %d, %d)", tp.getX(), tp.getY(), tp.getZ());
                player.displayClientMessage(
                    Component.translatable("message.swampwanderer.waygate.info", label).withStyle(ChatFormatting.AQUA),
                    true
                );
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide || !(level instanceof ServerLevel sl) || !(entity instanceof ServerPlayer sp)) {
            return;
        }
        long now = sl.getGameTime();
        if (now < sp.getPersistentData().getLong(TAG_TELEPORT_CD)) {
            return;
        }
        BlockPos basePos = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        if (!(sl.getBlockEntity(basePos) instanceof RealmWaygateBlockEntity be)) {
            return;
        }
        // Lazy self-heal if placed via command/WorldEdit outside the hub
        if (!be.isLinked() && !sl.dimension().equals(REALM_BETWEEN_REALMS)) {
            ensureMirrorPortalInRealm(sl, basePos, state.getValue(FACING), be.getPortalName(), sp);
        }
        if (!be.isLinked()) {
            return;
        }
        ServerLevel targetLevel = sl.getServer().getLevel(be.getTargetDim());
        BlockPos targetPos = be.getTargetPos();
        if (targetLevel == null || targetPos == null) {
            return;
        }
        BlockState dstState = targetLevel.getBlockState(targetPos);
        Direction outDir = dstState.is(this) ? dstState.getValue(FACING) : state.getValue(FACING);
        double tx = targetPos.getX() + 0.5 + outDir.getStepX() * 1.25;
        double ty = targetPos.getY() + 0.05;
        double tz = targetPos.getZ() + 0.5 + outDir.getStepZ() * 1.25;
        // Fallback inside arch if front block is obstructed
        BlockPos frontPos = targetPos.relative(outDir);
        if (!targetLevel.getBlockState(frontPos).getCollisionShape(targetLevel, frontPos).isEmpty()
                || !targetLevel.getBlockState(frontPos.above()).getCollisionShape(targetLevel, frontPos.above()).isEmpty()) {
            tx = targetPos.getX() + 0.5;
            tz = targetPos.getZ() + 0.5;
        }
        float outYaw = outDir.toYRot();

        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, sp.getX(), sp.getY() + 1.0, sp.getZ(), 24, 0.4, 0.7, 0.4, 0.08);
        sl.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7f, 0.85f);

        sp.getPersistentData().putLong(TAG_TELEPORT_CD, targetLevel.getGameTime() + TELEPORT_COOLDOWN_TICKS);
        sp.teleportTo(targetLevel, tx, ty, tz, outYaw, sp.getXRot());
        sp.setDeltaMovement(0, 0, 0);
        sp.hurtMarked = true;

        targetLevel.sendParticles(ParticleTypes.PORTAL, tx, ty + 1.0, tz, 28, 0.45, 0.8, 0.45, 0.12);
        targetLevel.playSound(null, tx, ty, tz, SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.45f, 1.35f);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource rng) {
        if (state.getValue(HALF) != DoubleBlockHalf.LOWER) {
            return;
        }
        double cx = pos.getX() + 0.5 + (rng.nextDouble() - 0.5) * 0.65;
        double cy = pos.getY() + 0.25 + rng.nextDouble() * 1.5;
        double cz = pos.getZ() + 0.5 + (rng.nextDouble() - 0.5) * 0.65;
        level.addParticle(ParticleTypes.PORTAL, cx, cy, cz, (rng.nextDouble() - 0.5) * 0.12, 0.05, (rng.nextDouble() - 0.5) * 0.12);
        if (rng.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.END_ROD, cx, cy, cz, 0.0, 0.02, 0.0);
        }
    }
}
