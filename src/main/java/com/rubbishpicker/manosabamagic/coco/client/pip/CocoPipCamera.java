package com.rubbishpicker.manosabamagic.coco.client.pip;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

public class CocoPipCamera extends Camera {
    public void cocoSetRotation(float yaw, float pitch, float roll) {
        super.setRotation(yaw, pitch, roll);
    }

    public void cocoSetPosition(Vec3 pos) {
        super.setPosition(pos);
    }
}
