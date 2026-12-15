package azula.blockcounter.rendering;

import azula.blockcounter.config.RenderType;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderPassRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTerrainRenderContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public interface BlockRenderingService {

    void extractStandingSelection(Vec3 firstPos, BlockPos lockPos);

    void extractMouseSelection(Vec3 firstPos, BlockPos lockPos);

    void prepareSelection(RenderType renderType, LevelTerrainRenderContext context);

    void renderSelection(RenderType renderType, LevelRenderPassRenderContext context);

    void endFrame(RenderType renderType);

    record BlockCounterRenderState(List<Vec3> positions) {}
}