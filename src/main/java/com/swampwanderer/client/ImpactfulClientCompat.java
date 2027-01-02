package com.swampwanderer.client;

import com.swampwanderer.combat.PostureCombatSystem;
import java.lang.reflect.Method;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Optional client compatibility bridge for Impactful (hitstop, screen shake, radial blur).
 * Uses reflection so the mod compiles and runs cleanly even if Impactful is not installed.
 * Automatically scales camera shake for ShoulderSurfing 3rd-person camera comfort.
 */
public final class ImpactfulClientCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger(ImpactfulClientCompat.class);
    private static boolean initialized = false;
    private static boolean available = false;
    private static boolean loggedError = false;

    private static Method camGetInstance;
    private static Method camShake;
    private static Method blurGetInstance;
    private static Method blurApply;

    private ImpactfulClientCompat() {}

    public static boolean isLoaded() {
        init();
        return available;
    }

    private static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (!ModList.get().isLoaded("impactful")) {
            return;
        }
        try {
            Class<?> camCls = Class.forName("com.nameless.impactful.client.CameraEngine");
            camGetInstance = camCls.getMethod("getInstance");
            camShake = camCls.getMethod("shakeCamera", int.class, float.class, int.class);

            Class<?> blurCls = Class.forName("com.nameless.impactful.client.RadialBlurEngine");
            blurGetInstance = blurCls.getMethod("getInstance");
            blurApply = blurCls.getMethod("applyRadialBlur", int.class, float.class, int.class);
            available = true;
        } catch (Throwable t) {
            LOGGER.warn("[ImpactfulCompat] Failed to bind optional Impactful camera/blur engines", t);
            available = false;
        }
    }

    public static void shakeCamera(int durationTicks, float strength, int decayTicks) {
        if (!isLoaded() || durationTicks <= 0 || strength <= 0.01f) {
            return;
        }
        // Over-the-shoulder 3rd-person camera amplifies angular shake; dampen cleanly when active
        float mult = ShoulderSurfingCompat.isShoulderSurfingActive() ? 0.72f : 1.0f;
        try {
            Object eng = camGetInstance.invoke(null);
            if (eng != null) {
                camShake.invoke(eng, durationTicks, strength * mult, Math.max(1, decayTicks));
            }
        } catch (Throwable t) {
            if (!loggedError) {
                loggedError = true;
                LOGGER.warn("[ImpactfulCompat] Failed to trigger Impactful camera shake", t);
            }
        }
    }

    public static void applyRadialBlur(int durationTicks, float strength, int decayTicks) {
        if (!isLoaded() || durationTicks <= 0 || strength <= 0.01f) {
            return;
        }
        try {
            Object eng = blurGetInstance.invoke(null);
            if (eng != null) {
                blurApply.invoke(eng, durationTicks, strength, Math.max(1, decayTicks));
            }
        } catch (Throwable t) {
            if (!loggedError) {
                loggedError = true;
                LOGGER.warn("[ImpactfulCompat] Failed to trigger Impactful radial blur", t);
            }
        }
    }

    /**
     * Routes SwampWanderer combat-feel impacts into Impactful's native shake & radial blur
     * so both mods never stack double camera shake. Returns true if handled by Impactful.
     */
    public static boolean triggerCombatFeel(byte kind, float fallbackShake) {
        if (!isLoaded()) {
            return false;
        }
        switch (kind) {
            case PostureCombatSystem.KIND_PERFECT_GUARD -> {
                shakeCamera(6, 1.35f, 5);
                applyRadialBlur(4, 0.45f, 3);
            }
            case PostureCombatSystem.KIND_POSTURE_BREAK -> {
                shakeCamera(10, 2.15f, 8);
                applyRadialBlur(6, 0.85f, 5);
            }
            case PostureCombatSystem.KIND_RIPOSTE -> {
                shakeCamera(9, 1.95f, 7);
                applyRadialBlur(5, 0.70f, 4);
            }
            case PostureCombatSystem.KIND_GUARD_BREAK -> {
                // Impactful already ships guard_break1/2 visual_effect shake+blur; skip duplicate shake
            }
            case PostureCombatSystem.KIND_BERSERK_HEAVY -> {
                shakeCamera(8, 1.85f, 7);
                applyRadialBlur(5, 0.55f, 4);
            }
            case PostureCombatSystem.KIND_BACKSTAB -> {
                shakeCamera(6, 1.35f, 5);
                applyRadialBlur(4, 0.35f, 3);
            }
            case PostureCombatSystem.KIND_PERFECT_DODGE -> {
                shakeCamera(4, 0.55f, 3);
                applyRadialBlur(3, 0.25f, 2);
            }
            default -> {
                if (fallbackShake > 0.05f) {
                    shakeCamera(5, fallbackShake * 1.8f, 4);
                }
            }
        }
        return true;
    }
}
