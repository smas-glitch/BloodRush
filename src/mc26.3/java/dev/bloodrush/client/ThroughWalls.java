package dev.bloodrush.client;

import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Optional;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Lines that are not hidden by blocks. One copy per Minecraft version, because RenderPipeline moved to another package. */
final class ThroughWalls {
    static final RenderType LINES = RenderType.create("bloodrush_lines_through_walls", RenderSetup.builder(RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("bloodrush", "pipeline/lines_through_walls"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(Optional.empty())
            .build())).createRenderSetup());

    private ThroughWalls() {}
}
