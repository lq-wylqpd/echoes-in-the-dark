package com.blindperception.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class CaneScan {
    private static final double GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));
    private static final double PROBE_EPSILON = 0.008;
    private static final RandomSource RANDOM = RandomSource.create();

    record BlockSource(BlockPos position, BlockState state) {}

    record Mark(Vec3 position, int rgb, CanePatch patch, BlockSource block) {
        boolean isCreature() {
            return block == null;
        }
    }

    private record Ray(double distanceSquared, Mark mark) {}

    private record Target(LivingEntity entity, AABB bounds) {
        Direction faceAt(Vec3 position) {
            Vec3 delta = position.subtract(bounds.getCenter());
            return Direction.getNearest(delta.x / bounds.getXsize(), delta.y / bounds.getYsize(),
                    delta.z / bounds.getZsize());
        }
    }

    private final Vec3 origin;
    private final double range;
    private final int rayCount;
    private final Vec3 direction;      // null = 全球面
    private final double halfAngleCos;
    private final Vec3 coneRight;
    private final Vec3 coneUp;
    private final double rotation = RANDOM.nextDouble() * Math.PI * 2;
    private final ScanColors colors;
    private final List<Target> targets;
    private final List<Mark> hits = new ArrayList<>();
    private final List<Mark> erased = new ArrayList<>();
    private List<Mark> probes;
    private int nextProbe;
    private int nextRay;

    CaneScan(Minecraft client, LocalPlayer player, Vec3 origin, double range, int rayCount,
             Map<ResourceLocation, int[]> texturePalettes) {
        this(client, player, origin, range, rayCount, null, 0, texturePalettes);
    }

    /** 朝某个方向打一个锥形点云（法器用）；direction 为 null 时是全球面扫描。 */
    CaneScan(Minecraft client, LocalPlayer player, Vec3 origin, double range, int rayCount,
             Vec3 direction, double halfAngleDegrees, Map<ResourceLocation, int[]> texturePalettes) {
        this.origin = origin;
        this.range = range;
        this.rayCount = rayCount;
        this.direction = direction;
        double halfAngle = Math.toRadians(halfAngleDegrees);
        this.halfAngleCos = Math.cos(halfAngle);
        if (direction != null) {
            Vec3 up = Math.abs(direction.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 right = direction.cross(up).normalize();
            double spread = Math.tan(halfAngle);
            coneRight = right.scale(spread);
            coneUp = right.cross(direction).scale(spread);
        } else {
            coneRight = coneUp = Vec3.ZERO;
        }
        colors = new ScanColors(client, texturePalettes);
        targets = player.level().getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(range),
                        entity -> entity != player && entity.isAlive() && !entity.isSpectator())
                .stream().map(entity -> new Target(entity, entity.getBoundingBox()))
                .filter(target -> !target.bounds().contains(origin)).toList();
    }

    /** 锥形扫描时点按时间均匀出现，而不是按距离成波。 */
    boolean uniformTiming() {
        return direction != null;
    }

    int advance(LocalPlayer player, int budget) {
        int checked = Math.min(budget, probes.size() - nextProbe);
        for (int i = 0; i < checked; i++, nextProbe++) {
            probe(player, probes.get(nextProbe));
        }
        int count = Math.min(budget - checked, rayCount - nextRay);
        for (int i = 0; i < count; i++, nextRay++) {
            Vec3 dir;
            if (direction != null) {
                // 在锥内均匀取样：先用黄金角螺旋生成围绕方向的随机偏移
                double t = (nextRay + 0.5) / rayCount;
                double r = Math.sqrt(t);
                double ang = nextRay * GOLDEN_ANGLE + rotation;
                double x = Math.cos(ang) * r;
                double y = Math.sin(ang) * r;
                dir = direction.add(coneRight.x * x + coneUp.x * y,
                        coneRight.y * x + coneUp.y * y, coneRight.z * x + coneUp.z * y).normalize();
            } else {
                double y = 1 - 2 * (nextRay + 0.5) / rayCount;
                double radial = Math.sqrt(1 - y * y);
                double angle = nextRay * GOLDEN_ANGLE + rotation;
                dir = new Vec3(Math.cos(angle) * radial, y, Math.sin(angle) * radial);
            }
            Ray ray = trace(player, origin.add(dir.scale(range)));
            if (ray.mark() != null) {
                hits.add(ray.mark());
            }
        }
        return checked + count;
    }

    private void probe(LocalPlayer player, Mark old) {
        Vec3 delta = old.position().subtract(origin);
        double distance = delta.length();
        Vec3 end = origin.add(delta.scale((distance + PROBE_EPSILON * 2) / distance));
        Ray ray = trace(player, end);
        if (ray.distanceSquared() < (distance - PROBE_EPSILON) * (distance - PROBE_EPSILON)) {
            return; // A nearer surface hid the old mark from this scan.
        }
        Mark seen = ray.mark();
        if (seen == null || !seen.patch().equals(old.patch())) {
            erased.add(old);
        }
        if (seen != null && ray.distanceSquared() <= (distance + PROBE_EPSILON) * (distance + PROBE_EPSILON)) {
            hits.add(seen);
        }
    }

    private Ray trace(LocalPlayer player, Vec3 end) {
        var block = player.level().clip(new ClipContext(origin, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        Vec3 position = block.getLocation();
        double distanceSquared = origin.distanceToSqr(position);
        Target nearest = null;
        for (Target target : targets) {
            Vec3 hit = target.bounds().clip(origin, block.getLocation()).orElse(null);
            if (hit == null) {
                continue;
            }
            double hitDistance = origin.distanceToSqr(hit);
            if (hitDistance < distanceSquared) {
                distanceSquared = hitDistance;
                position = hit;
                nearest = target;
            }
        }
        Mark mark = null;
        if (nearest != null) {
            CanePatch patch = CanePatch.at(position, nearest.faceAt(position), nearest.bounds());
            mark = new Mark(position, colors.entity(nearest.entity(), nextRay + nextProbe), patch, null);
        } else if (block.getType() == HitResult.Type.BLOCK && !block.isInside()) {
            ScanColors.BlockInk ink = colors.block(block);
            if (ink != null) {
                mark = new Mark(position, ink.rgb(), ink.patch(),
                        new BlockSource(block.getBlockPos().immutable(), ink.state()));
            }
        }
        return new Ray(distanceSquared, mark);
    }

    boolean needsProbes() {
        return probes == null;
    }

    void setProbes(List<Mark> marks) {
        probes = marks;
    }

    boolean canProbe(Vec3 position) {
        double distanceSquared = origin.distanceToSqr(position);
        double max = range - PROBE_EPSILON * 2;
        if (distanceSquared <= PROBE_EPSILON * PROBE_EPSILON || distanceSquared > max * max) {
            return false;
        }
        if (direction == null) {
            return true;
        }
        double forward = (position.x - origin.x) * direction.x
                + (position.y - origin.y) * direction.y + (position.z - origin.z) * direction.z;
        return forward > 0 && forward * forward >= distanceSquared * halfAngleCos * halfAngleCos;
    }

    double relativeDistance(Vec3 position) {
        return origin.distanceTo(position) / range;
    }

    boolean isComplete() {
        return nextRay == rayCount;
    }

    List<Mark> hits() {
        return hits;
    }

    List<Mark> erased() {
        return erased;
    }
}
