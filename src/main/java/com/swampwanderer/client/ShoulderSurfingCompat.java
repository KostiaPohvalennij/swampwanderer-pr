package com.swampwanderer.client;

import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ShoulderSurfingCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger(ShoulderSurfingCompat.class);
    private static final Set<String> LOGGED_ERRORS = ConcurrentHashMap.newKeySet();

    private static void logOnce(String key, String message, Throwable t) {
        if (LOGGED_ERRORS.add(key)) {
            LOGGER.warn(message, t);
        }
    }
    private static boolean initialized = false;
    private static boolean available = false;
    private static Method getInstanceMethod;
    private static Method isShoulderSurfingMethod;
    private static Method getCameraMethod;
    private static Method getXRotMethod;
    private static Method getYRotMethod;
    private static Method lookAtCrosshairTargetMethod;

    private ShoulderSurfingCompat() {}

    private static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        if (!ModList.get().isLoaded("shouldersurfing")) {
            return;
        }
        try {
            Class<?> apiClass = Class.forName("com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing");
            Class<?> iSsClass = Class.forName("com.github.exopandora.shouldersurfing.api.client.IShoulderSurfing");
            Class<?> iCamClass = Class.forName("com.github.exopandora.shouldersurfing.api.client.IShoulderSurfingCamera");
            getInstanceMethod = apiClass.getMethod("getInstance");
            isShoulderSurfingMethod = iSsClass.getMethod("isShoulderSurfing");
            getCameraMethod = iSsClass.getMethod("getCamera");
            getXRotMethod = iCamClass.getMethod("getXRot");
            getYRotMethod = iCamClass.getMethod("getYRot");
            Class<?> implClass = Class.forName("com.github.exopandora.shouldersurfing.client.ShoulderSurfing");
            lookAtCrosshairTargetMethod = implClass.getMethod("lookAtCrosshairTarget");
            available = true;
        } catch (Throwable t) {
            // Expected if an incompatible version of the optional Shoulder Surfing mod is installed
            LOGGER.warn("[ShoulderSurfingCompat] Failed to initialize optional Shoulder Surfing reflection hooks", t);
            available = false;
        }
    }

    public static boolean isShoulderSurfingActive() {
        init();
        if (!available) {
            return false;
        }
        try {
            Object inst = getInstanceMethod.invoke(null);
            return inst != null && Boolean.TRUE.equals(isShoulderSurfingMethod.invoke(inst));
        } catch (Throwable t) {
            // Optional Shoulder Surfing reflection fallback; log once
            logOnce("isActive", "[ShoulderSurfingCompat] Failed to query optional Shoulder Surfing active state", t);
            return false;
        }
    }

    public static float getCameraYaw(float fallback) {
        init();
        if (!available) {
            return fallback;
        }
        try {
            Object inst = getInstanceMethod.invoke(null);
            if (inst != null && Boolean.TRUE.equals(isShoulderSurfingMethod.invoke(inst))) {
                Object cam = getCameraMethod.invoke(inst);
                if (cam != null) {
                    return ((Number) getYRotMethod.invoke(cam)).floatValue();
                }
            }
        } catch (Throwable t) {
            // Optional Shoulder Surfing reflection fallback; log once
            logOnce("cameraYaw", "[ShoulderSurfingCompat] Failed to read optional Shoulder Surfing camera yaw", t);
        }
        return fallback;
    }

    public static float getCameraPitch(float fallback) {
        init();
        if (!available) {
            return fallback;
        }
        try {
            Object inst = getInstanceMethod.invoke(null);
            if (inst != null && Boolean.TRUE.equals(isShoulderSurfingMethod.invoke(inst))) {
                Object cam = getCameraMethod.invoke(inst);
                if (cam != null) {
                    return ((Number) getXRotMethod.invoke(cam)).floatValue();
                }
            }
        } catch (Throwable t) {
            // Optional Shoulder Surfing reflection fallback; log once
            logOnce("cameraPitch", "[ShoulderSurfingCompat] Failed to read optional Shoulder Surfing camera pitch", t);
        }
        return fallback;
    }

    public static void lockToCrosshair() {
        init();
        if (!available || lookAtCrosshairTargetMethod == null) {
            return;
        }
        try {
            Object inst = getInstanceMethod.invoke(null);
            if (inst != null && Boolean.TRUE.equals(isShoulderSurfingMethod.invoke(inst))
                    && lookAtCrosshairTargetMethod.getDeclaringClass().isInstance(inst)) {
                lookAtCrosshairTargetMethod.invoke(inst);
            }
        } catch (Throwable t) {
            // Optional Shoulder Surfing reflection fallback; log once
            logOnce("lockCrosshair", "[ShoulderSurfingCompat] Failed to lock optional Shoulder Surfing camera to crosshair", t);
        }
    }
}
