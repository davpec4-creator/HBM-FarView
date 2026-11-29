package com.hbmfarview.client;

import net.minecraft.world.entity.Entity;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Reads the shape of an NTM mushroom cloud: it is made of many round puffs ("cloudlets"), each with a position,
 * and a radius in blocks.
 * Each puff has a type: RING is the rolling vortex ring in the cap, STANDARD the stem and the rest of the body,
 * CONDENSATION the white condensation cloud and SHOCK the dust ring on the ground. Only the ring (head) and the
 * body (stem) are passed on; they decide where the mushroom cloud is and how big it is.
 * NTM is not a compile dependency of this mod, so the fields are read by reflection. If NTM changes them, this
 * class stops working quietly and the callers fall back to a simple circle.
 */
final class TorexShape {
    interface Sink {
        void puff(double x, double y, double z, float radius);
    }

    private static boolean ready;
    private static boolean failed;
    private static Field cloudlets;
    private static Field posX;
    private static Field posY;
    private static Field posZ;
    private static Field prevPosX;
    private static Field prevPosY;
    private static Field prevPosZ;
    private static Field isDead;
    private static Field type;
    private static Method getScale;

    private TorexShape() {
    }

    /**
     * Calls the sink for at most maxPuffs puffs of the head and the body (evenly picked when there are more).
     * Returns how many were passed on, or -1 when the shape cannot be read.
     */
    static int count(Entity torex, float partialTick, int maxPuffs, Sink sink) {
        if (!setUp(torex)) {
            return -1;
        }
        try {
            List<?> list = (List<?>) cloudlets.get(torex);
            int size = list.size();
            if (size == 0) {
                return 0;
            }
            int passed = 0;
            int step = Math.max(1, size / maxPuffs);
            for (int i = 0; i < size; i += step) {
                Object puff = list.get(i);
                if (puff == null || isDead.getBoolean(puff)) {
                    continue;
                }
                String kind = ((Enum<?>) type.get(puff)).name();
                if (kind.equals("SHOCK") || kind.equals("CONDENSATION")) {
                    continue;
                }
                double x = lerp(partialTick, prevPosX.getDouble(puff), posX.getDouble(puff));
                double y = lerp(partialTick, prevPosY.getDouble(puff), posY.getDouble(puff));
                double z = lerp(partialTick, prevPosZ.getDouble(puff), posZ.getDouble(puff));
                float radius = (Float) getScale.invoke(puff);
                sink.puff(x, y, z, radius);
                passed++;
            }
            return passed;
        } catch (ReflectiveOperationException | ClassCastException | IndexOutOfBoundsException e) {
            failed = true;
            return -1;
        }
    }

    private static double lerp(float t, double from, double to) {
        return from + (to - from) * t;
    }

    private static boolean setUp(Entity torex) {
        if (ready || failed) {
            return ready;
        }
        try {
            cloudlets = torex.getClass().getField("cloudlets");
            Class<?> puff = Class.forName(torex.getClass().getName() + "$Cloudlet", false, torex.getClass().getClassLoader());
            posX = puff.getField("posX");
            posY = puff.getField("posY");
            posZ = puff.getField("posZ");
            prevPosX = puff.getField("prevPosX");
            prevPosY = puff.getField("prevPosY");
            prevPosZ = puff.getField("prevPosZ");
            isDead = puff.getField("isDead");
            type = puff.getField("type");
            getScale = puff.getMethod("getScale");
            ready = true;
        } catch (ReflectiveOperationException e) {
            failed = true;
        }
        return ready;
    }
}
