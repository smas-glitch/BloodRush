package dev.bloodrush.client;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.Optional;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Shapes that are not hidden by blocks. One copy per Minecraft version, because RenderPipeline moved to another package. */
final class ThroughWalls {
    static final RenderType LINES = create("lines_through_walls", RenderPipelines.LINES_SNIPPET, ColorTargetState.DEFAULT, false);
    static final RenderType LINES_TRANSLUCENT = create("lines_translucent_through_walls", RenderPipelines.LINES_SNIPPET, new ColorTargetState(BlendFunction.TRANSLUCENT), false);
    /** Filled quads, see-through. Same idea as Odin's QUADS_TRANSLUCENT_ESP. */
    static final RenderType QUADS = create("quads_through_walls", RenderPipelines.DEBUG_FILLED_SNIPPET, new ColorTargetState(BlendFunction.TRANSLUCENT), true);

    private static RenderType create(String name, RenderPipeline.Snippet snippet, ColorTargetState color, boolean noCull) {
        RenderPipeline.Builder builder = RenderPipeline.builder(snippet)
            .withLocation(Identifier.fromNamespaceAndPath("bloodrush", "pipeline/" + name))
            .withColorTargetState(color)
            .withDepthStencilState(Optional.empty());
        if (noCull) builder.withCull(false);
        return RenderType.create("bloodrush_" + name, RenderSetup.builder(RenderPipelines.register(builder.build())).createRenderSetup());
    }

    private ThroughWalls() {}
}
