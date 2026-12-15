package azula.blockcounter.rendering;

import azula.blockcounter.config.BlockCounterModMenuConfig;
import azula.blockcounter.config.RenderType;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderPassRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTerrainRenderContext;

public interface RenderingService {

    void setRenderColors(BlockCounterModMenuConfig config);

    void prepareLineBuffer(LevelTerrainRenderContext context, BlockRenderingService.BlockCounterRenderState renderState);
    void prepareQuadBuffer(LevelTerrainRenderContext context, BlockRenderingService.BlockCounterRenderState renderState);

    void renderLineBuffer(LevelRenderPassRenderContext context);
    void renderQuadBuffer(LevelRenderPassRenderContext context);

    void endFrame(RenderType renderType);
}