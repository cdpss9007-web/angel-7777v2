package com.example.angelporcelainfly.client.renderer;

import com.example.angelporcelainfly.AngelPorcelainFlyMod;
import com.example.angelporcelainfly.network.SacredBeamTracker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 渲染神聖束縛器發射的直線白金神聖光束，以及七天使齊聚時光束末端的「3×3 光子暈開」拡散光環。
 */
@EventBusSubscriber(modid = AngelPorcelainFlyMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class SacredBeamRenderer {

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }

        List<SacredBeamTracker.BeamInstance> beams = SacredBeamTracker.getActiveBeams();
        if (beams.isEmpty()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        Vec3 camPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(AngelPorcelainFlyRenderer.HALO_RAY_TEX));

        long now = System.currentTimeMillis();

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f mat = poseStack.last().pose();

        for (SacredBeamTracker.BeamInstance beam : beams) {
            float progress = Mth.clamp((now - beam.createdAtMs) / (float) beam.durationMs, 0.0F, 1.0F);
            float fade = 1.0F - progress;
            float radius = (0.28F * fade) + 0.05F;
            int coreAlpha = Math.min(255, Math.round(235 * fade));
            int outerAlpha = Math.min(255, Math.round(140 * fade));

            Vec3 dir = beam.end.subtract(beam.start);
            double len = dir.length();
            if (len >= 0.05D) {
                Vec3 forward = dir.scale(1.0D / len);
                Vec3 upRef = Math.abs(forward.y) > 0.95D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
                Vec3 right = forward.cross(upRef).normalize();
                Vec3 up = right.cross(forward).normalize();

                // 交叉十字立體光束（白金核心 + 金色外暈）
                renderBeamRibbon(vc, mat, beam.start, beam.end, right.scale(radius * 0.48D), 255, 253, 242, coreAlpha);
                renderBeamRibbon(vc, mat, beam.start, beam.end, up.scale(radius * 0.48D), 255, 253, 242, coreAlpha);
                renderBeamRibbon(vc, mat, beam.start, beam.end, right.scale(radius * 1.25D), 248, 212, 108, outerAlpha);
                renderBeamRibbon(vc, mat, beam.start, beam.end, up.scale(radius * 1.25D), 248, 212, 108, outerAlpha);
            }

            // 七天使齊聚：在光束攻擊末端渲染 3×3 格寬（半徑擴張至 1.85 格）的光子暈開擴散光環
            if (beam.photonBloom) {
                renderEndpointPhotonBloom(poseStack, vc, beam.end, progress, fade);
            }
        }

        poseStack.popPose();
        bufferSource.endBatch(RenderType.entityTranslucentEmissive(AngelPorcelainFlyRenderer.HALO_RAY_TEX));
    }

    private static void renderEndpointPhotonBloom(PoseStack poseStack, VertexConsumer vc,
                                                  Vec3 center, float progress, float fade) {
        // 由中心迅速向外暈開至 3×3 範圍（半徑 0.25 -> 1.85 格）
        float easeOut = 1.0F - (1.0F - progress) * (1.0F - progress);
        float bloomRadius = 0.28F + easeOut * 1.57F;
        int innerAlpha = Math.min(255, Math.round(215 * fade));
        int midAlpha = Math.min(255, Math.round(145 * fade));

        // 繪製三組交叉立體放射光子花瓣盤（水平面 + 兩組 45° 斜面），營造柔和光子暈開的空間體積感
        float[][] planeAngles = new float[][]{
                {90.0F, 0.0F},
                {35.0F, 30.0F},
                {-35.0F, -30.0F}
        };

        int rayCount = 36;
        float stepDeg = 360.0F / rayCount;

        for (int p = 0; p < planeAngles.length; p++) {
            poseStack.pushPose();
            poseStack.translate(center.x, center.y + 0.06D, center.z);
            poseStack.mulPose(Axis.XP.rotationDegrees(planeAngles[p][0]));
            poseStack.mulPose(Axis.YP.rotationDegrees(planeAngles[p][1] + progress * 48.0F));

            float planeScale = (p == 0) ? 1.0F : 0.82F;
            float maxLen = bloomRadius * planeScale;

            for (int i = 0; i < rayCount; i++) {
                poseStack.pushPose();
                poseStack.mulPose(Axis.ZP.rotationDegrees(i * stepDeg + progress * 25.0F));

                float len = ((i % 2 == 0) ? maxLen : maxLen * 0.78F);
                float baseW = 0.045F * fade + 0.012F;
                float tipW = 0.145F * easeOut + 0.035F;
                int aCore = (p == 0) ? innerAlpha : midAlpha;

                Matrix4f m = poseStack.last().pose();
                addVertex(vc, m, new Vec3(-baseW, 0.03F, 0.0F), 0.0F, 0.0F, 255, 254, 245, aCore);
                addVertex(vc, m, new Vec3( baseW, 0.03F, 0.0F), 1.0F, 0.0F, 255, 254, 245, aCore);
                addVertex(vc, m, new Vec3( tipW,  len,   0.0F), 1.0F, 1.0F, 248, 214, 118, 0);
                addVertex(vc, m, new Vec3(-tipW,  len,   0.0F), 0.0F, 1.0F, 248, 214, 118, 0);

                poseStack.popPose();
            }

            poseStack.popPose();
        }
    }

    private static void renderBeamRibbon(VertexConsumer vc, Matrix4f mat,
                                         Vec3 start, Vec3 end, Vec3 offset,
                                         int r, int g, int b, int a) {
        Vec3 s1 = start.subtract(offset);
        Vec3 s2 = start.add(offset);
        Vec3 e2 = end.add(offset);
        Vec3 e1 = end.subtract(offset);

        addVertex(vc, mat, s1, 0.0F, 0.0F, r, g, b, a);
        addVertex(vc, mat, s2, 1.0F, 0.0F, r, g, b, a);
        addVertex(vc, mat, e2, 1.0F, 1.0F, r, g, b, a);
        addVertex(vc, mat, e1, 0.0F, 1.0F, r, g, b, a);

        // 雙面可見
        addVertex(vc, mat, e1, 0.0F, 1.0F, r, g, b, a);
        addVertex(vc, mat, e2, 1.0F, 1.0F, r, g, b, a);
        addVertex(vc, mat, s2, 1.0F, 0.0F, r, g, b, a);
        addVertex(vc, mat, s1, 0.0F, 0.0F, r, g, b, a);
    }

    private static void addVertex(VertexConsumer vc, Matrix4f mat, Vec3 pos,
                                  float u, float v, int r, int g, int b, int a) {
        vc.addVertex(mat, (float) pos.x, (float) pos.y, (float) pos.z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0.0F, 1.0F, 0.0F);
    }
}
