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

import java.util.ArrayList;
import java.util.List;

/**
 * 配方导出期间的全局开关与槽位采集点。
 *
 * <p>导出"干净底图"只需要保留槽位底板、跳过物品与数量角标，
 * 所以开关放在 {@link me.shedaniel.rei.impl.client.gui.widget.EntryWidget#render}
 * 里，而不是靠外部截图后处理。
 *
 * <p>槽位矩形由渲染期实际绘制的 {@code EntryWidget} 上报，因此与图像天然同源；
 * 导出器据此把物品图层叠回 HTML 预览页。
 */
public final class RecipeExportSupport {
    private static boolean skippingEntries;
    private static boolean collectingSlots;
    private static final List<SlotBounds> slots = new ArrayList<>();

    private RecipeExportSupport() {
    }

    /** 一次采集到的槽位：屏幕 GUI 坐标 + 该槽位属于第几个 EntryWidget。 */
    public record SlotBounds(int index, int x, int y, int width, int height) {
    }

    public static boolean isSkippingEntries() {
        return skippingEntries;
    }

    /** 开始一帧导出渲染：跳过物品绘制，并清空上一次采集结果。 */
    public static void beginExportFrame(boolean skipEntries, boolean collect) {
        skippingEntries = skipEntries;
        collectingSlots = collect;
        slots.clear();
    }

    public static void endExportFrame() {
        skippingEntries = false;
        collectingSlots = false;
    }

    /**
     * 由 {@code EntryWidget.render} 调用：采集槽位位置。
     * 只有导出帧会记录，正常游玩零开销。
     */
    public static void recordSlot(Rectangle bounds) {
        if (!collectingSlots) {
            return;
        }
        slots.add(new SlotBounds(slots.size(), bounds.x, bounds.y, bounds.width, bounds.height));
    }

    public static List<SlotBounds> collectedSlots() {
        return List.copyOf(slots);
    }
}


