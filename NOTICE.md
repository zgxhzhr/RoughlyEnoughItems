# NOTICE — MeowArchive fork of Roughly Enough Items

This repository is a fork of [shedaniel/RoughlyEnoughItems](https://github.com/shedaniel/RoughlyEnoughItems),
taken from branch `16.x-1.21` (upstream commit `afd98b0`).

Upstream is licensed under the MIT License (see LICENSE). This fork keeps that
license unchanged. Files added or modified here are also MIT, except where a file
states otherwise (for example, the bundled Auto Config is Apache-2.0 upstream).

## What was changed

Recipe image export for the MeowArchive exporter mod:

- `runtime/.../impl/client/export/RecipeExportSupport.java` — new. Global switch to
  skip ingredient drawing while keeping slot plates, plus collection of slot bounds
  during a render pass.
- `runtime/.../impl/client/export/RecipeBatchExporter.java` — new. Iterates
  `DisplayRegistry`, renders every display offscreen and hands image + slot bounds
  to a sink. Also hosts the file-triggered debug dump used during development.
- `runtime/.../impl/client/gui/RecipeDisplayExporter.java` — added
  `renderToImage(...)` that returns the image instead of writing it, and threads a
  `skipEntries` flag through the existing export path. Upstream behaviour (writing
  `rei_exports/*.png`) is unchanged.
- `runtime/.../impl/client/gui/widget/EntryWidget.java` — records slot bounds and
  skips `drawCurrentEntry` when the export switch is active.
- `runtime/.../impl/client/REIRuntimeImpl.java` — calls the export trigger from the
  existing client tick hook.
- `neoforge/.../impl/client/export/RecipeExportDebugCommand.java` — new. `/reidump`
  debug command (development aid, intended to be removed later).
- `neoforge/.../forge/RoughlyEnoughItemsForge.java` — registers the debug command.
- `gradle.properties` — unchanged from upstream at HEAD (was temporarily aligned to
  MC 1.21.1 / NeoForge 21.1.80 during bring-up, then reverted).
