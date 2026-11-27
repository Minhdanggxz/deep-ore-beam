package com.example.deeporebeam;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.List;

public final class BeamRenderer {
    private BeamRenderer() {}

    private static boolean shown(OreSim.OreBlock ob, Config cfg) {
        return ob.type == OreSim.Type.COAL ? cfg.showCoal : cfg.showEmerald;
    }

    public static void render(WorldRenderContext ctx) {
        Config cfg = Config.get();
        if (!cfg.enabled) return;
        List<OreSim.OreBlock> list = DeepOreBeamClient.renderList;
        boolean hasTest = DeepOreBeamClient.testPos != null && System.currentTimeMillis() < DeepOreBeamClient.testUntil;
        if (list.isEmpty() && !hasTest) return;

        boolean any = false;
        for (OreSim.OreBlock ob : list) {
            if (shown(ob, cfg)) {
                any = true;
                break;
            }
        }
        if (!any && !hasTest) return;

        MatrixStack matrices = ctx.matrixStack();
        if (matrices == null) return;
        Vec3d cam = ctx.camera().getPos();
        Matrix4f mat = matrices.peek().getPositionMatrix();

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();

        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        double rangeSq = (double) cfg.beamRange * cfg.beamRange;
        float height = Math.max(1, cfg.beamHeight);

        for (OreSim.OreBlock ob : list) {
            if (!shown(ob, cfg)) continue;

            float r, g, b;
            if (ob.type == OreSim.Type.COAL) {
                r = 0.78f; g = 0.78f; b = 0.85f;
            } else {
                r = 0.10f; g = 0.95f; b = 0.30f;
            }

            float x = (float) (ob.pos.getX() - cam.x);
            float y = (float) (ob.pos.getY() - cam.y);
            float z = (float) (ob.pos.getZ() - cam.z);

            box(buf, mat, x - 0.01f, y - 0.01f, z - 0.01f, x + 1.01f, y + 1.01f, z + 1.01f, r, g, b, 0.35f);

            double dx = x + 0.5, dy = y + 0.5, dz = z + 0.5;
            if (dx * dx + dy * dy + dz * dz <= rangeSq) {
                float w = 0.08f;
                box(buf, mat, x + 0.5f - w, y + 0.5f, z + 0.5f - w, x + 0.5f + w, y + 0.5f + height, z + 0.5f + w,
                        r, g, b, 0.6f);
            }
        }

        if (hasTest) {
            float tx = (float) (DeepOreBeamClient.testPos.getX() - cam.x);
            float ty = (float) (DeepOreBeamClient.testPos.getY() - cam.y);
            float tz = (float) (DeepOreBeamClient.testPos.getZ() - cam.z);
            box(buf, mat, tx, ty, tz, tx + 1f, ty + 1f, tz + 1f, 0.2f, 0.8f, 1.0f, 0.4f);
            box(buf, mat, tx + 0.42f, ty + 0.5f, tz + 0.42f, tx + 0.58f, ty + 0.5f + height, tz + 0.58f, 0.2f, 0.8f, 1.0f, 0.6f);
        }

        BufferRenderer.drawWithGlobalProgram(buf.end());

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void box(BufferBuilder b, Matrix4f m,
                            float x1, float y1, float z1, float x2, float y2, float z2,
                            float r, float g, float bl, float a) {
        quad(b, m, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, r, g, bl, a);
        quad(b, m, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1, r, g, bl, a);
        quad(b, m, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1, r, g, bl, a);
        quad(b, m, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, r, g, bl, a);
        quad(b, m, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, r, g, bl, a);
        quad(b, m, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, r, g, bl, a);
    }

    private static void quad(BufferBuilder b, Matrix4f m,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float r, float g, float bl, float a) {
        b.vertex(m, ax, ay, az).color(r, g, bl, a);
        b.vertex(m, bx, by, bz).color(r, g, bl, a);
        b.vertex(m, cx, cy, cz).color(r, g, bl, a);
        b.vertex(m, dx, dy, dz).color(r, g, bl, a);
    }
}
