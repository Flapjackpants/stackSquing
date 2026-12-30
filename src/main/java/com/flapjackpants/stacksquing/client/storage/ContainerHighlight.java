package com.flapjackpants.stacksquing.client.storage;

import com.flapjackpants.stacksquing.client.StackSquingClient;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import fi.dy.masa.malilib.interfaces.IRenderer;
import fi.dy.masa.malilib.render.MaLiLibPipelines;
import fi.dy.masa.malilib.render.RenderContext;
import fi.dy.masa.malilib.render.RenderUtils;
import fi.dy.masa.malilib.util.data.Color4f;
import java.util.List;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Outlines, visible through walls, around containers that hold needed items. */
final class ContainerHighlight implements IRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger("stacksquing");

    @Override
    public void onRenderWorldLast(RenderTarget target, CameraRenderState cameraState, Frustum frustum,
            RenderBuffers buffers, GpuBufferSlice fog, Vector4f fogColor, ProfilerFiller profiler) {
        List<BlockPos> blocks = StorageTracker.highlighted();
        if (blocks.isEmpty()) {
            return;
        }
        Color4f color = Color4f.fromColor(StackSquingClient.config().highlightColor);
        Vec3 camera = RenderUtils.camPos();
        // One buffer for all of them: malilib's single-block helper makes a draw call per block.
        try (RenderContext context = new RenderContext(() -> "stacksquing:containers",
                MaLiLibPipelines.FAKE_LINES_TRANSLUCENT_NO_DEPTH, 0)) {
            BufferBuilder buffer = context.getBuilder();
            for (BlockPos pos : blocks) {
                RenderUtils.drawBlockBoundingBoxOutlinesBatchedFakeLines(pos, camera, color, 0.002, 3f, buffer);
            }
            try (MeshData mesh = buffer.build()) {
                if (mesh != null) {
                    context.draw(mesh, false, true);
                }
            }
        } catch (Exception e) {
            LOGGER.error("Failed to draw container highlights", e);
        }
    }
}
