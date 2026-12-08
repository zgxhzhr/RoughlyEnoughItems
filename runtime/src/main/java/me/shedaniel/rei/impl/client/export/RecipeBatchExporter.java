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

// Modified by MeowArchive on 2026-12-09 for recipe export, see NOTICE.md.
package me.shedaniel.rei.impl.client.export;

import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry;
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry.CategoryConfiguration;
import me.shedaniel.rei.api.client.registry.display.DisplayCategory;
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.api.client.gui.widgets.Widget;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.display.Display;
import me.shedaniel.rei.impl.client.gui.RecipeDisplayExporter;

import java.util.ArrayList;
import java.util.List;

/**
 * 批量把已注册的配方渲染成图，供导出模组消费。
 *
 * <p>和上游 {@code RecipeDisplayExporter} 的区别：那个是玩家按快捷键存一张图，
 * 这里遍历整个 {@link DisplayRegistry}，把每条配方的图与槽位矩形交给调用方，
 * 由调用方决定落盘格式（JSON/预览页/图标合成）。
 */
public final class RecipeBatchExporter {
    private RecipeBatchExporter() {
    }

    /** 一条配方的导出结果。 */
    public record Exported(CategoryIdentifier<?> categoryId, Display display,
                           RecipeDisplayExporter.RenderedRecipe rendered) {
    }

    /** 逐条导出；回调里可以立刻消费并丢弃，避免一次性持有全部图像。 */
    public interface Sink {
        void accept(Exported exported);
    }

    /**
     * @param categoryFilter 只导这个类别（null = 全部）
     * @param skipItems      true 时只画底板，物品不进入图像
     */
    private static boolean triggerChecked;

    /**
     * 无界面触发：游戏目录下放 {@code rei_dump.txt}（首行条数，次行 false 表示保留物品）。
     * 由 {@code REIRuntimeImpl} 的客户端 tick 调用——那是 REI 自己用的、确定会执行的位置。
     */
    public static void tickTrigger(net.minecraft.client.Minecraft mc) {
        if (triggerChecked || mc.level == null) {
            return;
        }
        triggerChecked = true;
        java.io.File trigger = new java.io.File(mc.gameDirectory, "rei_dump.txt");
        if (!trigger.isFile()) {
            return;
        }
        int count = 3;
        boolean skipItems = true;
        try {
            var lines = java.nio.file.Files.readAllLines(trigger.toPath());
            if (!lines.isEmpty() && !lines.get(0).isBlank()) {
                count = Integer.parseInt(lines.get(0).trim());
            }
            if (lines.size() > 1) {
                skipItems = Boolean.parseBoolean(lines.get(1).trim());
            }
        } catch (Exception ignored) {
        }
        trigger.delete();
        java.io.File dir = new java.io.File(mc.gameDirectory, "rei_exports_debug");
        dir.mkdirs();
        final boolean skip = skipItems;
        int[] n = {0};
        int exported = exportAll(null, skipItems, count, e -> {
            java.io.File out = new java.io.File(dir, (skip ? "clean_" : "full_") + n[0] + ".png");
            try {
                e.rendered().image().writeToFile(out);
                n[0]++;
            } catch (Exception ignored) {
            } finally {
                e.rendered().image().close();
            }
        });
        org.slf4j.LoggerFactory.getLogger("REIDump").info("rendered={} written={}", exported, n[0]);
    }
    public static int exportAll(CategoryIdentifier<?> categoryFilter, boolean skipItems, Sink sink) {
        return exportAll(categoryFilter, skipItems, -1, sink);
    }

    /** @param limit 最多导多少条；负数表示不限。 */
    public static int exportAll(CategoryIdentifier<?> categoryFilter, boolean skipItems, int limit, Sink sink) {
        DisplayRegistry displays = DisplayRegistry.getInstance();
        int count = 0;
        for (var entry : displays.getAll().entrySet()) {
            CategoryIdentifier<?> categoryId = entry.getKey();
            if (categoryFilter != null && !categoryFilter.equals(categoryId)) {
                continue;
            }
            CategoryConfiguration<?> configuration;
            try {
                configuration = CategoryRegistry.getInstance().get(categoryId);
            } catch (Throwable ignored) {
                continue;
            }
            if (configuration == null) {
                continue;
            }
            DisplayCategory<?> category = configuration.getCategory();
            for (Display display : entry.getValue()) {
                try {
                    if (!renderOne(category, configuration, display, skipItems, categoryId, sink)) {
                        continue;
                    }
                    count++;
                    if (limit > 0 && count >= limit) {
                        return count;
                    }
                } catch (Throwable ignored) {
                    // 单条配方渲染失败不影响其它配方
                }
            }
        }
        return count;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Display> boolean renderOne(DisplayCategory<?> rawCategory,
                                                         CategoryConfiguration<?> rawConfiguration,
                                                         Display display,
                                                         boolean skipItems,
                                                         CategoryIdentifier<?> categoryId,
                                                         Sink sink) {
        DisplayCategory<T> category = (DisplayCategory<T>) rawCategory;
        CategoryConfiguration<T> configuration = (CategoryConfiguration<T>) rawConfiguration;
        T typed = (T) display;
        int width = category.getDisplayWidth(typed);
        int height = category.getDisplayHeight();
        if (width <= 0 || height <= 0) {
            return false;
        }
        Rectangle bounds = new Rectangle(0, 0, width, height);
        List<Widget> widgets = new ArrayList<>(configuration.getView(typed).setupDisplay(typed, bounds));
        if (widgets.isEmpty()) {
            return false;
        }
        RecipeDisplayExporter.RenderedRecipe rendered =
                RecipeDisplayExporter.renderToImage(bounds, widgets, skipItems);
        sink.accept(new Exported(categoryId, typed, rendered));
        return true;
    }
}





