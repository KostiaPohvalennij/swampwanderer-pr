package com.swampwanderer.client;

import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

public final class ShoulderSurfingCompat {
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
        } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
        }
    }
}
