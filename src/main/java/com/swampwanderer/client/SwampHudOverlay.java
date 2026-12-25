package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.combat.CombatCoreConfig;
import com.swampwanderer.item.BloodsandBastionItem;
import com.swampwanderer.item.ChimeraYamatoItem;
import com.swampwanderer.item.HiveCrookItem;
import com.swampwanderer.item.LichBlackKatanaItem;
import com.swampwanderer.item.TwinBogIronFangsItem;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * Client HUD overlay for Phase 4 & 5:
 * - Role-tailored Party HUD (#12) + Healer starter passive critical/downed highlight (#44)
 * - Proc & Cooldown Bar (#26)
 * - Contextual Weapon Key Hints (#42)
 * - Two-phase Downed HUD banner & RMB revive hold input (#15)
 * Uses strictly InventoryThemeConfig colors.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class SwampHudOverlay {
    public record PartyMemberView(
        String name, int entityId, float hp, float maxHp, float absorption,
        float mana, float maxMana, String cls, String sub,
        byte downedPhase, int downedTicks, int aggroCount,
        int buffs, int debuffs, double x, double y, double z
    ) {}

    public record ProcEntry(String id, String badge, int stacks, int ticksLeft, boolean isCooldown) {}

    private record ClientDownedInfo(byte phase, int ticksLeft, float reviveProgress, long updatedAtMs) {}

    private static final Map<Integer, ClientDownedInfo> DOWNED_ENTITIES = new ConcurrentHashMap<>();
    private static volatile List<PartyMemberView> PARTY_MEMBERS = List.of();
    private static volatile List<ProcEntry> PROC_ENTRIES = List.of();

    private static int revivingTargetId = -1;

    private SwampHudOverlay() {}

    public static void handleDownedState(ProgressionNetwork.DownedStatePayload payload) {
        if (payload.phase() == 0) {
            DOWNED_ENTITIES.remove(payload.entityId());
        } else {
            DOWNED_ENTITIES.put(
                payload.entityId(),
                new ClientDownedInfo(payload.phase(), payload.ticksLeft(), payload.reviveProgress(), System.currentTimeMillis())
            );
        }
    }

    public static void handlePartySync(CompoundTag data) {
        List<PartyMemberView> next = new ArrayList<>();
        if (data != null && data.contains("members", Tag.TAG_LIST)) {
            ListTag list = data.getList("members", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag m = list.getCompound(i);
                next.add(new PartyMemberView(
                    m.getString("name"),
                    m.getInt("id"),
                    m.getFloat("hp"),
                    Math.max(1.0f, m.getFloat("maxHp")),
                    m.getFloat("abs"),
                    m.getFloat("mana"),
                    Math.max(0.0f, m.getFloat("maxMana")),
                    m.getString("cls"),
                    m.getString("sub"),
                    m.getByte("downed"),
                    m.getInt("downTicks"),
                    m.getInt("aggro"),
                    m.getInt("buffs"),
                    m.getInt("debuffs"),
                    m.getDouble("x"),
                    m.getDouble("y"),
                    m.getDouble("z")
                ));
            }
        }
        PARTY_MEMBERS = next;
    }

    public static void handleProcSync(CompoundTag data) {
        List<ProcEntry> next = new ArrayList<>();
        if (data != null && data.contains("entries", Tag.TAG_LIST)) {
            ListTag list = data.getList("entries", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag e = list.getCompound(i);
                next.add(new ProcEntry(
                    e.getString("id"),
                    e.getString("badge"),
                    e.getInt("stacks"),
                    e.getInt("ticks"),
                    e.getBoolean("cd")
                ));
            }
        }
        PROC_ENTRIES = next;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        DOWNED_ENTITIES.clear();
        PARTY_MEMBERS = List.of();
        PROC_ENTRIES = List.of();
        revivingTargetId = -1;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            revivingTargetId = -1;
            return;
        }
        long nowMs = System.currentTimeMillis();
        DOWNED_ENTITIES.entrySet().removeIf(e -> nowMs - e.getValue().updatedAtMs() > 3500L);

        int desiredReviveTarget = -1;
        if (mc.screen == null && mc.options.keyUse.isDown() && !DOWNED_ENTITIES.containsKey(mc.player.getId())) {
            Player aimed = findAimedDownedAlly(mc);
            if (aimed != null) {
                desiredReviveTarget = aimed.getId();
            }
        }
        if (desiredReviveTarget != revivingTargetId) {
            if (revivingTargetId != -1) {
                PacketDistributor.sendToServer(new ProgressionNetwork.ReviveHoldPayload(revivingTargetId, false));
            }
            if (desiredReviveTarget != -1) {
                PacketDistributor.sendToServer(new ProgressionNetwork.ReviveHoldPayload(desiredReviveTarget, true));
            }
            revivingTargetId = desiredReviveTarget;
        }
    }

    private static Player findAimedDownedAlly(Minecraft mc) {
        if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof Player p && p != mc.player) {
            if (DOWNED_ENTITIES.containsKey(p.getId()) && mc.player.distanceToSqr(p) <= 3.8 * 3.8) {
                return p;
            }
        }
        Player closest = null;
        double best = 3.6 * 3.6;
        for (Player p : mc.level.players()) {
            if (p == mc.player || !DOWNED_ENTITIES.containsKey(p.getId())) {
                continue;
            }
            double d2 = mc.player.distanceToSqr(p);
            if (d2 <= best) {
                best = d2;
                closest = p;
            }
        }
        return closest;
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen instanceof HudLayoutEditorScreen) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        ClientHudConfig cfg = ClientHudConfig.get();
        PlayerClassData cd = ProgressionClientState.getClassData();

        if (cfg.showPartyHud && cfg.layout(ClientHudConfig.W_PARTY).enabled && !PARTY_MEMBERS.isEmpty()) {
            renderPartyHud(g, mc.font, sw, sh, cfg, cd);
        }
        if (cfg.showProcBar && cfg.layout(ClientHudConfig.W_PROCS).enabled && !PROC_ENTRIES.isEmpty()) {
            renderProcBar(g, mc.font, sw, sh, cfg);
        }
        if (cfg.showKeyHints && cfg.layout(ClientHudConfig.W_HINTS).enabled && mc.screen == null) {
            renderKeyHints(g, mc, sw, sh, cfg, cd);
        }
        renderDownedOverlay(g, mc, sw, sh);
    }

    private static void renderPartyHud(GuiGraphics g, Font font, int sw, int sh, ClientHudConfig cfg, PlayerClassData cd) {
        List<PartyMemberView> list = PARTY_MEMBERS;
        boolean isHealerOrAlch = !cfg.partyHudCompact
            && (cd.isSubclassActive(SubclassType.HEALER) || cd.isSubclassActive(SubclassType.ALCHEMIST));
        boolean isTank = !cfg.partyHudCompact && cd.isSubclassActive(SubclassType.TANK);
        boolean isHealer = cd.isSubclassActive(SubclassType.HEALER);

        int cardW = isHealerOrAlch ? 124 : (isTank ? 118 : 106);
        int cardH = isHealerOrAlch ? 34 : (isTank ? 24 : 20);
        int gap = 3;
        int totalH = list.size() * (cardH + gap) - gap;

        ClientHudConfig.WidgetLayout wl = cfg.layout(ClientHudConfig.W_PARTY);
        float scale = Mth.clamp(wl.scale, 0.6f, 1.6f);
        int scaledW = Math.round(cardW * scale);
        int scaledH = Math.round(totalH * scale);
        int[] pos = cfg.resolvePos(ClientHudConfig.W_PARTY, sw, sh, scaledW, scaledH);

        float pulse = 0.5f + 0.5f * Mth.sin((System.currentTimeMillis() % 1200L) / 1200.0f * (float) (Math.PI * 2.0));
        double critRatio = CombatCoreConfig.get().healerCriticalHpRatio;

        g.pose().pushPose();
        g.pose().translate(pos[0], pos[1], 0);
        g.pose().scale(scale, scale, 1.0f);

        int cy = 0;
        for (PartyMemberView m : list) {
            float hpFrac = Mth.clamp(m.hp() / m.maxHp(), 0.0f, 1.0f);
            boolean critical = m.downedPhase() > 0 || hpFrac <= critRatio;
            boolean highlightHealer = isHealer && critical;

            int bgTop = InventoryThemeConfig.withAlpha(
                highlightHealer ? InventoryThemeConfig.statusNegativeBg() : InventoryThemeConfig.panelTop(), 0xD8
            );
            int bgBot = InventoryThemeConfig.withAlpha(InventoryThemeConfig.panelBottom(), 0xD8);
            int borderCol;
            if (m.downedPhase() > 0) {
                borderCol = pulse > 0.5f ? InventoryThemeConfig.statusNegative() : InventoryThemeConfig.accent();
            } else if (highlightHealer) {
                borderCol = pulse > 0.5f ? InventoryThemeConfig.statusNegative() : InventoryThemeConfig.statusWarning();
            } else {
                borderCol = InventoryThemeConfig.border();
            }

            g.fillGradient(0, cy, cardW, cy + cardH, bgTop, bgBot);
            g.fill(0, cy, cardW, cy + 1, borderCol);
            g.fill(0, cy + cardH - 1, cardW, cy + cardH, borderCol);
            g.fill(0, cy, 1, cy + cardH, borderCol);
            g.fill(cardW - 1, cy, cardW, cy + cardH, borderCol);

            // Role tag + Name
            String roleTag = shortRoleTag(m.sub(), m.cls());
            int nameColor = m.downedPhase() > 0 ? InventoryThemeConfig.statusNegative()
                : (highlightHealer ? InventoryThemeConfig.statusWarning() : InventoryThemeConfig.textBright());
            String displayName = m.name().length() > 11 ? m.name().substring(0, 10) + "…" : m.name();
            g.drawString(font, "[" + roleTag + "] ", 3, cy + 3, InventoryThemeConfig.accent(), false);
            int nameX = 3 + font.width("[" + roleTag + "] ");
            g.drawString(font, displayName, nameX, cy + 3, nameColor, false);

            // Status badges on top right
            if (m.downedPhase() > 0) {
                String tag = m.downedPhase() == 2 ? "KO!" : "↓" + (m.downedTicks() / 20) + "s";
                g.drawString(font, tag, cardW - font.width(tag) - 3, cy + 3, InventoryThemeConfig.statusNegative(), false);
            } else if (isTank && m.aggroCount() > 0) {
                String tag = "!" + m.aggroCount();
                g.drawString(font, tag, cardW - font.width(tag) - 3, cy + 3, InventoryThemeConfig.statusWarning(), false);
            } else if (isHealer && critical) {
                String tag = "!";
                g.drawString(font, tag, cardW - font.width(tag) - 3, cy + 3, InventoryThemeConfig.statusNegative(), false);
            }

            // HP bar
            int barX = 3;
            int barW = cardW - 6;
            int hpY = cy + 13;
            g.fill(barX, hpY, barX + barW, hpY + 4, InventoryThemeConfig.hpBarTrack());
            int fillW = Math.round(barW * hpFrac);
            if (fillW > 0) {
                g.fillGradient(barX, hpY, barX + fillW, hpY + 4, InventoryThemeConfig.hpBarTop(), InventoryThemeConfig.hpBarBottom());
            }
            if (m.absorption() > 0.1f) {
                int absW = Math.min(barW, Math.round(barW * (m.absorption() / m.maxHp())));
                g.fill(barX, hpY, barX + absW, hpY + 1, InventoryThemeConfig.absorptionBar());
            }

            if (isHealerOrAlch) {
                // Mana bar
                int manaY = cy + 19;
                float manaFrac = m.maxMana() > 0.1f ? Mth.clamp(m.mana() / m.maxMana(), 0.0f, 1.0f) : 0.0f;
                g.fill(barX, manaY, barX + barW, manaY + 3, InventoryThemeConfig.manaBarTrack());
                if (manaFrac > 0.0f) {
                    g.fillGradient(barX, manaY, barX + Math.round(barW * manaFrac), manaY + 3, InventoryThemeConfig.manaBarTop(), InventoryThemeConfig.manaBarBottom());
                }
                // Numeric HP & Buff/Debuff counts
                String hpTxt = Math.round(m.hp()) + "/" + Math.round(m.maxHp());
                g.drawString(font, hpTxt, 3, cy + 24, InventoryThemeConfig.hpText(), false);
                String fxTxt = "+" + m.buffs() + " -" + m.debuffs();
                int fxCol = m.debuffs() > 0 ? InventoryThemeConfig.statusNegative() : InventoryThemeConfig.statusPositive();
                g.drawString(font, fxTxt, cardW - font.width(fxTxt) - 3, cy + 24, fxCol, false);
            } else if (isTank) {
                String status = m.aggroCount() > 0
                    ? Component.translatable("hud.swampwanderer.party.aggro", m.aggroCount()).getString()
                    : Math.round(m.hp()) + "/" + Math.round(m.maxHp());
                int stCol = m.aggroCount() > 0 ? InventoryThemeConfig.statusWarning() : InventoryThemeConfig.textDim();
                g.drawString(font, status, 3, cy + 16, stCol, false);
            }

            cy += cardH + gap;
        }
        g.pose().popPose();
    }

    private static String shortRoleTag(String sub, String cls) {
        if (sub != null && !sub.isEmpty()) {
            return switch (sub) {
                case "tank" -> "TN";
                case "berserk" -> "BR";
                case "assassin" -> "AS";
                case "healer" -> "HL";
                case "alchemist" -> "AL";
                case "elemental_mage" -> "EM";
                default -> sub.substring(0, Math.min(2, sub.length())).toUpperCase(Locale.ROOT);
            };
        }
        if (cls != null && !cls.isEmpty()) {
            return switch (cls) {
                case "warrior" -> "WR";
                case "mage" -> "MG";
                case "duelist" -> "DL";
                case "battle_mage" -> "BM";
                default -> cls.substring(0, Math.min(2, cls.length())).toUpperCase(Locale.ROOT);
            };
        }
        return "--";
    }

    private static void renderProcBar(GuiGraphics g, Font font, int sw, int sh, ClientHudConfig cfg) {
        List<ProcEntry> list = PROC_ENTRIES;
        int tile = 20;
        int gap = 3;
        int count = Math.min(list.size(), 10);
        int totalW = count * (tile + gap) - gap;
        int totalH = tile + 9;

        ClientHudConfig.WidgetLayout wl = cfg.layout(ClientHudConfig.W_PROCS);
        float scale = Mth.clamp(wl.scale, 0.6f, 1.6f);
        int[] pos = cfg.resolvePos(ClientHudConfig.W_PROCS, sw, sh, Math.round(totalW * scale), Math.round(totalH * scale));

        g.pose().pushPose();
        g.pose().translate(pos[0], pos[1], 0);
        g.pose().scale(scale, scale, 1.0f);

        for (int i = 0; i < count; i++) {
            ProcEntry e = list.get(i);
            int x = i * (tile + gap);
            int borderCol = e.isCooldown() ? InventoryThemeConfig.statusNegative() : InventoryThemeConfig.accent();
            int bgCol = e.isCooldown() ? InventoryThemeConfig.panelAlt() : InventoryThemeConfig.statusPositiveBg();
            g.fill(x, 0, x + tile, tile, InventoryThemeConfig.withAlpha(bgCol, 0xDF));
            g.fill(x, 0, x + tile, 1, borderCol);
            g.fill(x, tile - 1, x + tile, tile, borderCol);
            g.fill(x, 0, x + 1, tile, borderCol);
            g.fill(x + tile - 1, 0, x + tile, tile, borderCol);

            if (e.isCooldown()) {
                g.fill(x + 1, 1, x + tile - 1, tile - 1, InventoryThemeConfig.cooldownSweepDark());
            }

            int txtCol = e.isCooldown() ? InventoryThemeConfig.textDim() : InventoryThemeConfig.textBright();
            g.drawCenteredString(font, e.badge(), x + tile / 2, 6, txtCol);

            if (e.stacks() > 0) {
                String st = String.valueOf(e.stacks());
                g.drawString(font, st, x + tile - font.width(st) - 1, tile - 8, InventoryThemeConfig.accent(), false);
            }

            float secs = e.ticksLeft() / 20.0f;
            String tm = secs >= 10.0f ? Math.round(secs) + "s" : String.format(Locale.ROOT, "%.1f", secs);
            g.drawCenteredString(font, tm, x + tile / 2, tile + 1, e.isCooldown() ? InventoryThemeConfig.statusNegative() : InventoryThemeConfig.text());
        }
        g.pose().popPose();
    }

    private static void renderKeyHints(GuiGraphics g, Minecraft mc, int sw, int sh, ClientHudConfig cfg, PlayerClassData cd) {
        List<Component> lines = buildKeyHintLines(mc.player.getMainHandItem(), cd);
        if (lines.isEmpty()) {
            return;
        }
        Font font = mc.font;
        int maxW = 0;
        for (Component c : lines) {
            maxW = Math.max(maxW, font.width(c));
        }
        int pad = 4;
        int boxW = maxW + pad * 2;
        int boxH = lines.size() * 10 + pad * 2 - 2;

        ClientHudConfig.WidgetLayout wl = cfg.layout(ClientHudConfig.W_HINTS);
        float scale = Mth.clamp(wl.scale, 0.6f, 1.6f);
        int[] pos = cfg.resolvePos(ClientHudConfig.W_HINTS, sw, sh, Math.round(boxW * scale), Math.round(boxH * scale));

        g.pose().pushPose();
        g.pose().translate(pos[0], pos[1], 0);
        g.pose().scale(scale, scale, 1.0f);

        g.fillGradient(0, 0, boxW, boxH,
            InventoryThemeConfig.withAlpha(InventoryThemeConfig.panelTop(), 0xB8),
            InventoryThemeConfig.withAlpha(InventoryThemeConfig.panelBottom(), 0xB8)
        );
        int border = InventoryThemeConfig.borderSoft(0xB0);
        g.fill(0, 0, boxW, 1, border);
        g.fill(0, boxH - 1, boxW, boxH, border);
        g.fill(0, 0, 1, boxH, border);
        g.fill(boxW - 1, 0, boxW, boxH, border);

        int y = pad;
        for (Component c : lines) {
            g.drawString(font, c, pad, y, InventoryThemeConfig.textDim(), false);
            y += 10;
        }
        g.pose().popPose();
    }

    private static List<Component> buildKeyHintLines(ItemStack main, PlayerClassData cd) {
        List<Component> lines = new ArrayList<>();
        String itemPath = main.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(main.getItem()).getPath();
        if (main.getItem() instanceof LichBlackKatanaItem) {
            lines.add(Component.translatable("hud.swampwanderer.hint.lich_1"));
            lines.add(Component.translatable("hud.swampwanderer.hint.lich_2"));
        } else if (main.getItem() instanceof BloodsandBastionItem) {
            lines.add(Component.translatable("hud.swampwanderer.hint.bastion_1"));
            lines.add(Component.translatable("hud.swampwanderer.hint.bastion_2"));
        } else if (main.getItem() instanceof ChimeraYamatoItem) {
            lines.add(Component.translatable("hud.swampwanderer.hint.yamato_1"));
        } else if (main.getItem() instanceof HiveCrookItem || itemPath.contains("staff")) {
            lines.add(Component.translatable("hud.swampwanderer.hint.staff_1"));
        } else if (main.getItem() instanceof TwinBogIronFangsItem) {
            lines.add(Component.translatable("hud.swampwanderer.hint.fangs_1"));
        } else {
            lines.add(Component.translatable("hud.swampwanderer.hint.general_1"));
        }
        if (cd.isSubclassActive(SubclassType.BERSERK)) {
            lines.add(Component.translatable("hud.swampwanderer.hint.berserk"));
        }
        lines.add(Component.translatable("hud.swampwanderer.hint.settings"));
        return lines;
    }

    private static void renderDownedOverlay(GuiGraphics g, Minecraft mc, int sw, int sh) {
        ClientDownedInfo self = DOWNED_ENTITIES.get(mc.player.getId());
        if (self != null) {
            int boxW = 190;
            int boxH = 28;
            int x = (sw - boxW) / 2;
            int y = sh / 2 + 46;
            g.fillGradient(x, y, x + boxW, y + boxH,
                InventoryThemeConfig.withAlpha(InventoryThemeConfig.statusNegativeBg(), 0xE8),
                InventoryThemeConfig.withAlpha(InventoryThemeConfig.panelBottom(), 0xE8)
            );
            int border = self.phase() == 2 ? InventoryThemeConfig.statusNegative() : InventoryThemeConfig.accent();
            g.fill(x, y, x + boxW, y + 1, border);
            g.fill(x, y + boxH - 1, x + boxW, y + boxH, border);
            g.fill(x, y, x + 1, y + boxH, border);
            g.fill(x + boxW - 1, y, x + boxW, y + boxH, border);

            String key = self.phase() == 2 ? "hud.swampwanderer.downed.phase2" : "hud.swampwanderer.downed.phase1";
            Component title = Component.translatable(key, Math.max(0, self.ticksLeft() / 20));
            g.drawCenteredString(mc.font, title, sw / 2, y + 5, InventoryThemeConfig.textBright());

            int barX = x + 10;
            int barW = boxW - 20;
            int barY = y + 18;
            g.fill(barX, barY, barX + barW, barY + 4, InventoryThemeConfig.slotBg());
            float frac = self.reviveProgress() > 0.01f
                ? Mth.clamp(self.reviveProgress(), 0.0f, 1.0f)
                : Mth.clamp(self.ticksLeft() / 300.0f, 0.0f, 1.0f);
            int fillCol = self.reviveProgress() > 0.01f ? InventoryThemeConfig.statusPositive() : InventoryThemeConfig.statusNegative();
            g.fill(barX, barY, barX + Math.round(barW * frac), barY + 4, fillCol);
            return;
        }

        if (mc.screen == null) {
            Player aimed = findAimedDownedAlly(mc);
            if (aimed != null) {
                ClientDownedInfo info = DOWNED_ENTITIES.get(aimed.getId());
                if (info != null) {
                    String key = info.phase() == 2 ? "hud.swampwanderer.downed.prompt_healer" : "hud.swampwanderer.downed.prompt_ally";
                    g.drawCenteredString(mc.font, Component.translatable(key), sw / 2, sh / 2 + 18, InventoryThemeConfig.accent());
                    if (info.reviveProgress() > 0.01f) {
                        int barW = 80;
                        int bx = (sw - barW) / 2;
                        int by = sh / 2 + 30;
                        g.fill(bx, by, bx + barW, by + 4, InventoryThemeConfig.slotBg());
                        g.fill(bx, by, bx + Math.round(barW * Mth.clamp(info.reviveProgress(), 0.0f, 1.0f)), by + 4, InventoryThemeConfig.statusPositive());
                    }
                }
            }
        }
    }

    // Healer starter passive (#44): world marker diamond above critical/downed allies
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (!ProgressionClientState.getClassData().isSubclassActive(SubclassType.HEALER)) {
            return;
        }
        List<PartyMemberView> list = PARTY_MEMBERS;
        if (list.isEmpty()) {
            return;
        }
        double critRatio = CombatCoreConfig.get().healerCriticalHpRatio;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffers.getBuffer(RenderType.lines());

        boolean drew = false;
        float bob = 0.14f * Mth.sin((System.currentTimeMillis() % 1000L) / 1000.0f * (float) (Math.PI * 2.0));
        for (PartyMemberView m : list) {
            boolean critical = m.downedPhase() > 0 || (m.hp() / m.maxHp()) <= critRatio;
            if (!critical) {
                continue;
            }
            Entity live = mc.level.getEntity(m.entityId());
            double wx = live != null ? live.getX() : m.x();
            double wy = (live != null ? live.getY() + live.getBbHeight() : m.y() + 1.8) + 0.55 + bob;
            double wz = live != null ? live.getZ() : m.z();

            int col = m.downedPhase() > 0 ? InventoryThemeConfig.statusNegative() : InventoryThemeConfig.statusWarning();
            float r = ((col >> 16) & 0xFF) / 255.0f;
            float gr = ((col >> 8) & 0xFF) / 255.0f;
            float b = (col & 0xFF) / 255.0f;

            ps.pushPose();
            ps.translate(wx - cam.x, wy - cam.y, wz - cam.z);
            Matrix4f mat = ps.last().pose();
            float s = 0.28f;
            drawLine(vc, mat, 0, s, 0, s, 0, 0, r, gr, b);
            drawLine(vc, mat, s, 0, 0, 0, -s, 0, r, gr, b);
            drawLine(vc, mat, 0, -s, 0, -s, 0, 0, r, gr, b);
            drawLine(vc, mat, -s, 0, 0, 0, s, 0, r, gr, b);
            drawLine(vc, mat, 0, s, 0, 0, 0, s, r, gr, b);
            drawLine(vc, mat, 0, 0, s, 0, -s, 0, r, gr, b);
            drawLine(vc, mat, 0, -s, 0, 0, 0, -s, r, gr, b);
            drawLine(vc, mat, 0, 0, -s, 0, s, 0, r, gr, b);
            ps.popPose();
            drew = true;
        }
        if (drew) {
            buffers.endBatch(RenderType.lines());
        }
    }

    private static void drawLine(VertexConsumer vc, Matrix4f mat, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float b) {
        vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, 1.0f).setNormal(0.0f, 1.0f, 0.0f);
        vc.addVertex(mat, x2, y2, z2).setColor(r, g, b, 1.0f).setNormal(0.0f, 1.0f, 0.0f);
    }
}
