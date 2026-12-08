/*
 * This file is licensed under the MIT License, part of Roughly Enough Items.
 * Copyright (c) 2018, 2019, 2020, 2021, 2022, 2023 shedaniel
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package me.shedaniel.rei.impl.client.gui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.gui.widgets.Widget;
import me.shedaniel.rei.impl.client.gui.toast.ExportRecipeIdentifierToast;
import me.shedaniel.rei.impl.display.DisplaySpec;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.List;

@ApiStatus.Internal
public final class RecipeDisplayExporter {
    private RecipeDisplayExporter() {}
    
    public static void exportRecipeDisplay(Rectangle rectangle, DisplaySpec display, List<Widget> widgets, boolean toast) {
        exportRecipe(rectangle, display, widgets, false);
        if (toast) {
            ExportRecipeIdentifierToast.addToast(I18n.get("msg.rei.exported_recipe"), I18n.get("msg.rei.exported_recipe.desc"));
        }
    }
    
    private static File getExportFilename(DisplaySpec display, File directory) {
        Collection<ResourceLocation> locations = display.provideInternalDisplayIds();
        String string = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date());
        if (!locations.isEmpty()) {
            string = locations.iterator().next().toString().replace('/', '_').replace(':', '_');
        }
        int i = 1;
        
        while (true) {
            File file = new File(directory, string + (i == 1 ? "" : "_" + i) + ".png");
            if (!file.exists()) {
                return file;
            }
            
            ++i;
        }
    }
    
    private static void exportRecipe(Rectangle rectangle, DisplaySpec display, List<Widget> widgets, boolean skipEntries) {
        Minecraft client = Minecraft.getInstance();
        Window window = client.getWindow();
        RenderTarget renderTarget = new TextureTarget(window.getWidth(), window.getHeight(), true, false);
        renderTarget.bindWrite(true);
        RenderSystem.clear(256, Minecraft.ON_OSX);
        Matrix4f matrix4f = new Matrix4f().setOrtho(0.0F, (float) ((double) window.getWidth() / window.getGuiScale()), (float) ((double) window.getHeight() / window.getGuiScale()), 0.0F, 1000.0F, 3000.0F);
        RenderSystem.setProjectionMatrix(matrix4f, VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack poseStack = RenderSystem.getModelViewStack();
        poseStack.pushMatrix();
        poseStack.identity();
        poseStack.translate(0.0F, 0.0F, -2000.0F);
        RenderSystem.applyModelViewMatrix();
        Lighting.setupFor3DItems();
        GuiGraphics graphics = new GuiGraphics(client, client.renderBuffers().bufferSource());
        // Modified by MeowArchive: route through the export support so the entry
        // widgets know whether to draw items and whether to collect slot bounds.
        me.shedaniel.rei.impl.client.export.RecipeExportSupport.beginExportFrame(skipEntries, true);
        try {
            for (Widget widget : widgets) {
                widget.render(graphics, -1, -1, 0);
            }
        } finally {
            me.shedaniel.rei.impl.client.export.RecipeExportSupport.endExportFrame();
        }
        
        NativeImage nativeImage = new NativeImage(renderTarget.width, renderTarget.height, false);
        RenderSystem.bindTexture(renderTarget.getColorTextureId());
        nativeImage.downloadTexture(0, false);
        nativeImage.flipY();
        int outWidth = (int) (rectangle.width * window.getGuiScale());
        int outHeight = (int) (rectangle.height * window.getGuiScale());
        NativeImage strippedImage = new NativeImage(outWidth, outHeight, false);
        for (int y = 0; y < outHeight; ++y) {
            for (int x = 0; x < outWidth; ++x) {
                strippedImage.setPixelRGBA(x, y, nativeImage.getPixelRGBA(x + (int) (rectangle.x * window.getGuiScale()), y + (int) (rectangle.y * window.getGuiScale())));
            }
        }
        Util.ioPool().execute(() -> {
            try {
                File export = new File(Minecraft.getInstance().gameDirectory, "rei_exports/" + display.provideInternalDisplay().getCategoryIdentifier().toString().replace('/', '_').replace(':', '_'));
                export.mkdirs();
                strippedImage.writeToFile(getExportFilename(display, export));
            } catch (IOException e) {
                e.printStackTrace();
            } finally {
                nativeImage.close();
                strippedImage.close();
            }
        });
        
        renderTarget.destroyBuffers();
        Minecraft.getInstance().levelRenderer.graphicsChanged();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        poseStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    /** 一块配方图 + 该图内各槽位的像素矩形（相对图像左上角）。 */
    public record RenderedRecipe(int width, int height, NativeImage image,
                                 java.util.List<me.shedaniel.rei.impl.client.export.RecipeExportSupport.SlotBounds> slots) {
    }

    /**
     * Modified by MeowArchive: render one display offscreen and return the image
     * instead of writing it to disk, so the exporter mod can consume it directly.
     *
     * @param skipEntries true 时只画底板与边框，物品与数量角标不绘制（"干净底图"）
     */
    public static RenderedRecipe renderToImage(Rectangle rectangle, List<Widget> widgets,
                                               boolean skipEntries) {
        Minecraft client = Minecraft.getInstance();
        Window window = client.getWindow();
        int scale = (int) window.getGuiScale();
        RenderTarget renderTarget = new TextureTarget(window.getWidth(), window.getHeight(), true, false);
        renderTarget.bindWrite(true);
        RenderSystem.clear(256, Minecraft.ON_OSX);
        Matrix4f ortho = new Matrix4f().setOrtho(0.0F,
                (float) ((double) window.getWidth() / window.getGuiScale()),
                (float) ((double) window.getHeight() / window.getGuiScale()),
                0.0F, 1000.0F, 3000.0F);
        RenderSystem.setProjectionMatrix(ortho, VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack poseStack = RenderSystem.getModelViewStack();
        poseStack.pushMatrix();
        poseStack.identity();
        poseStack.translate(0.0F, 0.0F, -2000.0F);
        RenderSystem.applyModelViewMatrix();
        Lighting.setupFor3DItems();
        GuiGraphics graphics = new GuiGraphics(client, client.renderBuffers().bufferSource());

        me.shedaniel.rei.impl.client.export.RecipeExportSupport.beginExportFrame(skipEntries, true);
        try {
            for (Widget widget : widgets) {
                widget.render(graphics, -1, -1, 0);
            }
        } finally {
            me.shedaniel.rei.impl.client.export.RecipeExportSupport.endExportFrame();
        }
        java.util.List<me.shedaniel.rei.impl.client.export.RecipeExportSupport.SlotBounds> rawSlots =
                me.shedaniel.rei.impl.client.export.RecipeExportSupport.collectedSlots();

        NativeImage downloaded = new NativeImage(renderTarget.width, renderTarget.height, false);
        RenderSystem.bindTexture(renderTarget.getColorTextureId());
        downloaded.downloadTexture(0, false);
        downloaded.flipY();

        int outWidth = (int) (rectangle.width * scale);
        int outHeight = (int) (rectangle.height * scale);
        NativeImage cropped = new NativeImage(outWidth, outHeight, false);
        int baseX = (int) (rectangle.x * scale);
        int baseY = (int) (rectangle.y * scale);
        for (int y = 0; y < outHeight; ++y) {
            for (int x = 0; x < outWidth; ++x) {
                cropped.setPixelRGBA(x, y, downloaded.getPixelRGBA(x + baseX, y + baseY));
            }
        }

        // 槽位换算成相对图像的像素坐标，与图像同源
        java.util.List<me.shedaniel.rei.impl.client.export.RecipeExportSupport.SlotBounds> slots =
                new java.util.ArrayList<>(rawSlots.size());
        for (var slot : rawSlots) {
            int sx = (slot.x() - rectangle.x) * scale;
            int sy = (slot.y() - rectangle.y) * scale;
            if (sx >= 0 && sy >= 0 && sx < outWidth && sy < outHeight) {
                slots.add(new me.shedaniel.rei.impl.client.export.RecipeExportSupport.SlotBounds(
                        slot.index(), sx, sy, slot.width() * scale, slot.height() * scale));
            }
        }

        renderTarget.destroyBuffers();
        Minecraft.getInstance().levelRenderer.graphicsChanged();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        poseStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        return new RenderedRecipe(outWidth, outHeight, cropped, slots);
    }
}

