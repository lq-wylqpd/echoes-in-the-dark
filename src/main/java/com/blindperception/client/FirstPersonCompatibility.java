package com.blindperception.client;

import java.lang.reflect.Method;
import net.minecraftforge.fml.ModList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

final class FirstPersonCompatibility {
    private static final FirstPersonCompatibility INSTANCE = find();
    private final Object model;
    private final Object logic;
    private final Method updateOffset, getOffset, getRendering, getPost, setRendering, setPost;
    private boolean failed;

    private FirstPersonCompatibility(Class<?> core) throws ReflectiveOperationException {
        model = core.getField("instance").get(null);
        logic = core.getMethod("getLogicHandler").invoke(model);
        updateOffset = logic.getClass().getMethod("updatePositionOffset", Entity.class, float.class);
        getOffset = logic.getClass().getMethod("getOffset");
        getRendering = core.getMethod("isRenderingPlayer");
        getPost = core.getMethod("isRenderingPlayerPost");
        setRendering = core.getMethod("setRenderingPlayer", boolean.class);
        setPost = core.getMethod("setRenderingPlayerPost", boolean.class);
    }

    static BodyPass begin(Entity player, float tickDelta) {
        return INSTANCE == null || INSTANCE.failed ? null : INSTANCE.beginRender(player, tickDelta);
    }

    private BodyPass beginRender(Entity player, float tickDelta) {
        BodyPass previous = null;
        try {
            boolean rendering = (boolean) getRendering.invoke(model);
            boolean post = (boolean) getPost.invoke(model);
            updateOffset.invoke(logic, player, tickDelta);
            previous = new BodyPass((Vec3) getOffset.invoke(logic), this, rendering, post);
            setRendering.invoke(model, true);
            setPost.invoke(model, true);
            return previous;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (previous != null) previous.close();
            failed = true;
            LoggerFactory.getLogger("blind_perception").warn("Cannot use FirstPerson's body render hooks", e);
            return null;
        }
    }

    private static FirstPersonCompatibility find() {
        if (!ModList.get().isLoaded("firstperson")) return null;
        try {
            return new FirstPersonCompatibility(Class.forName("dev.tr7zw.firstperson.FirstPersonModelCore"));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            LoggerFactory.getLogger("blind_perception").warn("Cannot find FirstPerson's body render hooks", e);
            return null;
        }
    }

    record BodyPass(Vec3 offset, FirstPersonCompatibility owner, boolean previousRendering, boolean previousPost)
            implements AutoCloseable {
        @Override
        public void close() {
            try {
                owner.setRendering.invoke(owner.model, previousRendering);
                owner.setPost.invoke(owner.model, previousPost);
            } catch (ReflectiveOperationException | RuntimeException e) {
                owner.failed = true;
                LoggerFactory.getLogger("blind_perception").warn("Cannot restore FirstPerson's rendering state", e);
            }
        }
    }
}
