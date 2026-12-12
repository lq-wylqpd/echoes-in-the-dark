package com.blindperception.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One cell of the surface that was hit. Rays into the same cell share a mark. */
record CanePatch(Direction.Axis axis, double plane, double minU, double minV, double maxU, double maxV) {
    private static final double SURFACE_OFFSET = 0.001;

    static CanePatch at(Vec3 hit, Direction face, AABB bounds) {
        Direction.Axis axis = face.getAxis();
        int step = face.getAxisDirection().getStep();
        double boundary = step > 0 ? bounds.max(axis) : bounds.min(axis);
        double plane = Math.abs(hit.get(axis) - boundary) <= SURFACE_OFFSET ? boundary : hit.get(axis);
        double size = BlindClient.CONFIG.canePatchSize;
        Direction.Axis uAxis = axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        Direction.Axis vAxis = axis == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
        double u = cellStart(hit.get(uAxis), bounds.min(uAxis), bounds.max(uAxis), size);
        double v = cellStart(hit.get(vAxis), bounds.min(vAxis), bounds.max(vAxis), size);
        return new CanePatch(axis, plane + step * SURFACE_OFFSET, u, v, Math.min(u + size, bounds.max(uAxis)),
                Math.min(v + size, bounds.max(vAxis)));
    }

    private static double cellStart(double hit, double min, double max, double size) {
        double offset = Math.min(Math.max(hit - min, 0), Math.nextDown(max - min));
        return min + Math.floor(offset / size) * size;
    }

    void write(BufferBuilder vertices, Vec3 origin, int red, int green, int blue, int alpha) {
        vertex(vertices, origin, minU, minV, red, green, blue, alpha);
        vertex(vertices, origin, maxU, minV, red, green, blue, alpha);
        vertex(vertices, origin, maxU, maxV, red, green, blue, alpha);
        vertex(vertices, origin, minU, maxV, red, green, blue, alpha);
    }

    private void vertex(BufferBuilder vertices, Vec3 origin, double u, double v, int red, int green, int blue, int alpha) {
        switch (axis) {
            case X -> vertices.vertex(plane - origin.x, v - origin.y, u - origin.z);
            case Y -> vertices.vertex(u - origin.x, plane - origin.y, v - origin.z);
            case Z -> vertices.vertex(u - origin.x, v - origin.y, plane - origin.z);
        }
        vertices.color(red, green, blue, alpha).endVertex();
    }
}
