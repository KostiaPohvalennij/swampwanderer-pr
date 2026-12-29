package com.swampwanderer.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;

/**
 * Aligns the local player's head, body, and server-side look vector to the active camera
 * (ShoulderSurfing decoupled over-the-shoulder camera or Epic Fight lock-on camera)
 * before throwing/casting aimed weapon abilities.
 */
final class ShoulderCameraAimHelper {
    private ShoulderCameraAimHelper() {}

    static void alignPlayerToCamera(Minecraft mc) {
        if (mc == null || mc.player == null || mc.gameRenderer == null) {
            return;
        }
        if (mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT) {
            return;
        }
        Camera cam = mc.gameRenderer.getMainCamera();
        float yaw = cam.getYRot();
        float pitch = cam.getXRot();
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yHeadRot = yaw;
        mc.player.yBodyRot = yaw;
        if (mc.getConnection() != null) {
            mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, mc.player.onGround()));
        }
    }
}
