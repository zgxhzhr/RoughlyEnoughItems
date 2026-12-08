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

import me.shedaniel.rei.impl.client.gui.RecipeDisplayExporter;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.minecraft.commands.Commands;

import java.io.File;

/**
 * 调试命令：{@code /reidump <数量> [skipItems]}。
 *
 * <p>只用于在接入导出模组之前单独验证 REI 侧的渲染是否成立——把前 N 条配方
 * 渲染成 PNG 落到 {@code rei_exports_debug/}，玩家肉眼比对游戏内界面。
 * 不作为正式功能入口，接入完成后可以移除。
 */
public final class RecipeExportDebugCommand {
    private RecipeExportDebugCommand() {
    }

    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("reidump")
                        .then(Commands.argument("count",
                                        com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 500))
                                .executes(ctx -> dump(com.mojang.brigadier.arguments.IntegerArgumentType
                                        .getInteger(ctx, "count"), true))
                                .then(Commands.argument("skipItems",
                                                com.mojang.brigadier.arguments.BoolArgumentType.bool())
                                        .executes(ctx -> dump(com.mojang.brigadier.arguments.IntegerArgumentType
                                                        .getInteger(ctx, "count"),
                                                com.mojang.brigadier.arguments.BoolArgumentType
                                                        .getBool(ctx, "skipItems"))))));
    }

    private static boolean ticked;

    /**
     * 无界面触发：游戏目录下放 {@code rei_dump.txt}（内容为条数，可选第二行 false 表示保留物品），
     * 进入世界后读取一次并删除，避免依赖键盘输入（自动化环境里窗口焦点不可靠）。
     */
    public static void tick() {
        if (ticked) {
            return;
        }
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        java.io.File trigger = new java.io.File(mc.gameDirectory, "rei_dump.txt");
        if (!trigger.isFile()) {
            return;
        }
        ticked = true;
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
        dump(count, skipItems);
    }
    private static int dump(int count, boolean skipItems) {
        File dir = new File(Minecraft.getInstance().gameDirectory, "rei_exports_debug");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        int[] written = {0};
        int exported = RecipeBatchExporter.exportAll(null, skipItems, count, exported1 -> {
            RecipeDisplayExporter.RenderedRecipe rendered = exported1.rendered();
            File out = new File(dir, (skipItems ? "clean_" : "full_") + written[0] + ".png");
            try {
                rendered.image().writeToFile(out);
                written[0]++;
            } catch (Exception ignored) {
            } finally {
                rendered.image().close();
            }
        });
        String msg = "REI dump: 渲染 " + exported + " 条，写出 " + written[0] + " 张（skipItems=" + skipItems + "）";
        Minecraft.getInstance().gui.getChat().addMessage(Component.literal(msg));
        return exported;
    }
}




