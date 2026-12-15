package azula.blockcounter.rendering;

import azula.blockcounter.BlockCounterClient;
import azula.blockcounter.config.BlockCounterModMenuConfig;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderPassRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTerrainRenderContext;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;


import java.awt.Color;
import java.util.Optional;

public class RenderingServiceImpl implements RenderingService {

    private Color renderColor;
    private Color edgeColor;

    private static final int BINDING_INDEX = 0;

    private static final RenderPipeline QUAD_PIPELINE = RenderPipelines.dynamicPipeline(null, "block_counter_quad", (_) -> {
        RenderPipeline.Builder builder = RenderPipeline
                .builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withVertexShader("core/position_color")
                .withFragmentShader("core/position_color")
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(Optional.empty())
                .withVertexBinding(BINDING_INDEX, DefaultVertexFormat.POSITION_COLOR)
                .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), ColorTargetState.WRITE_ALL));

        return RenderPipelines.finishDynamicPipeline(builder, "block_counter", false, null, null, "_quad");
    });

    private static final RenderPipeline LINE_PIPELINE = RenderPipelines.dynamicPipeline(null, "block_counter_line", (_) -> {
        RenderPipeline.Builder builder = RenderPipeline
                .builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withPrimitiveTopology(PrimitiveTopology.DEBUG_LINES)
                .withVertexShader("core/rendertype_lines")
                .withFragmentShader("core/rendertype_lines")
                .withDepthStencilState(Optional.empty())
                .withVertexBinding(BINDING_INDEX, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
                .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), ColorTargetState.WRITE_ALL));

        return RenderPipelines.finishDynamicPipeline(builder, "block_counter", false, null, null, "_line");
    });

    private static final RenderPassLayout RENDER_PASS_LAYOUT = RenderPassLayout.simple("block_counter_layout", GpuFormat.RGBA8_UNORM, 1);

    private static final StagedVertexBuffer QUAD_STAGED_BUFFER = new StagedVertexBuffer(() -> "Quad Buffer", RenderType.SMALL_BUFFER_SIZE);
    private static final StagedVertexBuffer LINE_STAGED_BUFFER = new StagedVertexBuffer(() -> "Line Buffer", RenderType.SMALL_BUFFER_SIZE);

    private static StagedVertexBuffer.Draw QUAD_DRAW;
    private static StagedVertexBuffer.Draw LINE_DRAW;

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

    private static boolean USING_IRIS = false;

    public RenderingServiceImpl() {
        USING_IRIS = FabricLoader.getInstance().isModLoaded("iris");
        if (USING_IRIS) {
            IrisApi.getInstance().assignPipeline(LINE_PIPELINE, IrisProgram.LINES);
            IrisApi.getInstance().assignPipeline(QUAD_PIPELINE, IrisProgram.BASIC);
        }
    }

    public void setRenderColors(BlockCounterModMenuConfig config) {
        int renderRGB = config.renderColor;
        int edgeRGB = config.edgeColor;
        int a = config.alpha;

        // Convert to rgba so we don't have to store alpha separately
        int renderRGBA = (a << 24) | (renderRGB & 0x00FFFFFF);
        int edgeRGBA = (a << 24) | (edgeRGB & 0x00FFFFFF);

        this.renderColor = new Color(renderRGBA, true);
        this.edgeColor = new Color(edgeRGBA, true);
    }

    @Override
    public void prepareQuadBuffer(LevelTerrainRenderContext context, BlockRenderingService.BlockCounterRenderState renderState) {
        VertexFormat quadFormat = QUAD_PIPELINE.getVertexFormatBinding(BINDING_INDEX);

        assert quadFormat != null;

        PrimitiveTopology primitive = QUAD_PIPELINE.getPrimitiveTopology();
        QUAD_DRAW = QUAD_STAGED_BUFFER.appendDraw(quadFormat, primitive, RenderSystem.getProjectionType().vertexSorting());

        this.renderQuads(context, renderState);

        QUAD_STAGED_BUFFER.upload();
    }

    @Override
    public void renderLineBuffer(LevelRenderPassRenderContext context) {
        StagedVertexBuffer.ExecuteInfo execution = LINE_STAGED_BUFFER.getExecuteInfo(LINE_DRAW);

        if (execution != null) {
            draw(context.renderPass(), execution, LINE_PIPELINE);
        }

        LINE_STAGED_BUFFER.endDraw();
    }

    @Override
    public void renderQuadBuffer(LevelRenderPassRenderContext context) {
        StagedVertexBuffer.ExecuteInfo execution = QUAD_STAGED_BUFFER.getExecuteInfo(QUAD_DRAW);

        if (execution != null) {
            draw(context.renderPass(), execution, QUAD_PIPELINE);
        }
    }

    @Override
    public void endFrame(azula.blockcounter.config.RenderType renderType) {
        switch (renderType) {
            case SOLID -> QUAD_STAGED_BUFFER.endFrame();
            case EDGE_ONLY -> LINE_STAGED_BUFFER.endFrame();
            case SOLID_EDGE -> {
                QUAD_STAGED_BUFFER.endFrame();
                LINE_STAGED_BUFFER.endFrame();
            }
        }
    }

    @Override
    public void prepareLineBuffer(LevelTerrainRenderContext context, BlockRenderingService.BlockCounterRenderState renderState) {
        VertexFormat lineFormat = LINE_PIPELINE.getVertexFormatBinding(BINDING_INDEX);

        assert lineFormat != null;

        PrimitiveTopology primitive = LINE_PIPELINE.getPrimitiveTopology();
        LINE_DRAW = LINE_STAGED_BUFFER.appendDraw(lineFormat, primitive, null);

        this.renderLines(context, renderState);

        LINE_STAGED_BUFFER.upload();
    }

    private void renderQuads(LevelTerrainRenderContext context, BlockRenderingService.BlockCounterRenderState renderState) {
        Vec3 camera = context.levelState().cameraRenderState.pos;

        final VertexConsumer builder = QUAD_STAGED_BUFFER.getVertexBuilder(QUAD_DRAW);

        for (Vec3 pos : renderState.positions()) {
            this.addSolidBlockToBuffer(builder, pos.subtract(camera).toVector3f());
        }
    }

    private void renderLines(LevelTerrainRenderContext context, BlockRenderingService.BlockCounterRenderState renderState) {
        Vec3 camera = context.levelState().cameraRenderState.pos;

        final VertexConsumer builder = LINE_STAGED_BUFFER.getVertexBuilder(LINE_DRAW);

        for (Vec3 pos : renderState.positions()) {
            this.addEdgedBlockToBuffer(builder, pos.subtract(camera).toVector3f());
        }
    }

    private void addSolidBlockToBuffer(VertexConsumer buffer, Vector3f pos) {
        Vector3f back_bl = new Vector3f(pos.x, pos.y, pos.z);
        Vector3f back_tl = new Vector3f(pos.x, pos.y + 1, pos.z);
        Vector3f back_tr = new Vector3f(pos.x + 1, pos.y + 1, pos.z);
        Vector3f back_br = new Vector3f(pos.x + 1, pos.y, pos.z);

        Vector3f front_bl = new Vector3f(pos.x, pos.y, pos.z + 1);
        Vector3f front_tl = new Vector3f(pos.x, pos.y + 1, pos.z + 1);
        Vector3f front_tr = new Vector3f(pos.x + 1, pos.y + 1, pos.z + 1);
        Vector3f front_br = new Vector3f(pos.x + 1, pos.y, pos.z + 1);

        // back face
        buffer.addVertex(back_br.x, back_br.y, back_br.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(back_bl.x, back_bl.y, back_bl.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(back_tl.x, back_tl.y, back_tl.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(back_tr.x, back_tr.y, back_tr.z).setColor(this.renderColor.getRGB());

        // front face
        buffer.addVertex(front_bl.x, front_bl.y, front_bl.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(front_br.x, front_br.y, front_br.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(front_tr.x, front_tr.y, front_tr.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(front_tl.x, front_tl.y, front_tl.z).setColor(this.renderColor.getRGB());

        // left face
        buffer.addVertex(back_bl.x, back_bl.y, back_bl.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(front_bl.x, front_bl.y, front_bl.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(front_tl.x, front_tl.y, front_tl.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(back_tl.x, back_tl.y, back_tl.z).setColor(this.renderColor.getRGB());

        // right face
        buffer.addVertex(front_br.x, front_br.y, front_br.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(back_br.x, back_br.y, back_br.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(back_tr.x, back_tr.y, back_tr.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(front_tr.x, front_tr.y, front_tr.z).setColor(this.renderColor.getRGB());

        // top face
        buffer.addVertex(front_tl.x, front_tl.y, front_tl.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(front_tr.x, front_tr.y, front_tr.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(back_tr.x, back_tr.y, back_tr.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(back_tl.x, back_tl.y, back_tl.z).setColor(this.renderColor.getRGB());

        // bottom face
        buffer.addVertex(back_bl.x, back_bl.y, back_bl.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(back_br.x, back_br.y, back_br.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(front_br.x, front_br.y, front_br.z).setColor(this.renderColor.getRGB());
        buffer.addVertex(front_bl.x, front_bl.y, front_bl.z).setColor(this.renderColor.getRGB());
    }

    private void addEdgedBlockToBuffer(VertexConsumer buffer, Vector3f pos) {
        Vector3f back_bl = new Vector3f(pos.x, pos.y, pos.z);
        Vector3f back_tl = new Vector3f(pos.x, pos.y + 1, pos.z);
        Vector3f back_tr = new Vector3f(pos.x + 1, pos.y + 1, pos.z);
        Vector3f back_br = new Vector3f(pos.x + 1, pos.y, pos.z);

        Vector3f front_bl = new Vector3f(pos.x, pos.y, pos.z + 1);
        Vector3f front_tl = new Vector3f(pos.x, pos.y + 1, pos.z + 1);
        Vector3f front_tr = new Vector3f(pos.x + 1, pos.y + 1, pos.z + 1);
        Vector3f front_br = new Vector3f(pos.x + 1, pos.y, pos.z + 1);

        // back bottom
        buffer.addVertex(back_br.x, back_br.y, back_br.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(back_bl.x, back_bl.y, back_bl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        // back right
        buffer.addVertex(back_bl.x, back_bl.y, back_bl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(back_tl.x, back_tl.y, back_tl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        // back top
        buffer.addVertex(back_tl.x, back_tl.y, back_tl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(back_tr.x, back_tr.y, back_tr.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        // back left
        buffer.addVertex(back_tr.x, back_tr.y, back_tr.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(back_br.x, back_br.y, back_br.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);

        // front bottom
        buffer.addVertex(front_bl.x, front_bl.y, front_bl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(front_br.x, front_br.y, front_br.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        // front right
        buffer.addVertex(front_br.x, front_br.y, front_br.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(front_tr.x, front_tr.y, front_tr.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        // front top
        buffer.addVertex(front_tr.x, front_tr.y, front_tr.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(front_tl.x, front_tl.y, front_tl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        // front left
        buffer.addVertex(front_tl.x, front_tl.y, front_tl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(front_bl.x, front_bl.y, front_bl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);

        // left bottom
        buffer.addVertex(back_bl.x, back_bl.y, back_bl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(front_bl.x, front_bl.y, front_bl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        // left top
        buffer.addVertex(back_tl.x, back_tl.y, back_tl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(front_tl.x, front_tl.y, front_tl.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);

        // right bottom
        buffer.addVertex(back_br.x, back_br.y, back_br.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(front_br.x, front_br.y, front_br.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        // right top
        buffer.addVertex(back_tr.x, back_tr.y, back_tr.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
        buffer.addVertex(front_tr.x, front_tr.y, front_tr.z).setColor(this.edgeColor.getRGB()).setNormal(1, 1, 1).setLineWidth(1.0f);
    }

    private static void draw(RenderPass renderPassActive, StagedVertexBuffer.ExecuteInfo execution, RenderPipeline pipeline) {
        if (execution == null) return;

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy(),
                COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        RenderTarget mainTarget = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTextureView colorTexture = mainTarget.getColorTextureView();

        assert colorTexture != null;

        // this is pretty hacky, probably a better way to do it but who cares *shrug*
        if (USING_IRIS) {
            if (IrisApi.getInstance().isShaderPackInUse()) {
                try (RenderPass renderPass = RenderSystem.getDevice()
                        .createCommandEncoder()
                        .createRenderPass(() -> BlockCounterClient.MOD_ID + " render pipeline rendering",
                                RENDER_PASS_LAYOUT,
                                colorTexture, Optional.empty())) {
                    useRenderPass(renderPass, pipeline, dynamicTransforms, execution);
                }

                return;
            }
        }

        useRenderPass(renderPassActive, pipeline, dynamicTransforms, execution);
    }

    private static void useRenderPass(RenderPass renderPass, RenderPipeline pipeline, GpuBufferSlice dynamicTransforms, StagedVertexBuffer.ExecuteInfo execution) {
        renderPass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, renderPass.activeSubpass()));

        RenderSystem.bindDefaultUniforms(renderPass);
        renderPass.setUniform("DynamicTransforms", dynamicTransforms);

        renderPass.setVertexBuffer(0, execution.vertexBuffer().slice());
        renderPass.setIndexBuffer(execution.indexBuffer(), execution.indexType());

        renderPass.drawIndexed(execution.indexCount(), 1, execution.firstIndex(), execution.baseVertex(), 0);
    }

    public static void close() {
        QUAD_STAGED_BUFFER.close();
        LINE_STAGED_BUFFER.close();
    }
}