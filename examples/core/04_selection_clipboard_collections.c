#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include "esenho_core.h"

static uint32_t rgba(uint8_t r, uint8_t g, uint8_t b, uint8_t a) {
    return (uint32_t)r | ((uint32_t)g << 8) | ((uint32_t)b << 16) | ((uint32_t)a << 24);
}

int main(void) {
    printf("=== 04: Selection, Clipboard, Groups, Palettes & Custom Presets ===\n");

    ec_init(512, 512);
    int32_t l0 = ec_layer_get_active();

    /* Selection shapes */
    ec_select_rect(40, 40, 180, 180, 0);
    ec_fill_selection(rgba(239, 68, 68, 255));

    ec_select_ellipse(300, 180, 90, 60, 0);
    ec_fill_selection(rgba(59, 130, 246, 255));

    const int32_t lasso[8] = { 120, 300, 280, 280, 340, 440, 80, 450 };
    ec_select_lasso(lasso, 4, 0);
    ec_select_feather(4);
    ec_fill_selection(rgba(34, 197, 94, 255));

    int32_t info[6] = {0};
    ec_select_get_info(info);
    printf("selection info: active=%d rect=(%d,%d,%d,%d) has_mask=%d\n",
           info[0], info[1], info[2], info[3], info[4], info[5]);

    /* Clipboard copy & paste */
    ec_select_rect(40, 40, 180, 180, 0);
    ec_clipboard_copy(l0, 1);
    int32_t cw = 0, ch = 0, ox = 0, oy = 0;
    ec_clipboard_info(&cw, &ch, &ox, &oy);
    printf("clipboard has_data=%d size=%dx%d origin=(%d,%d)\n",
           ec_clipboard_has_data(), cw, ch, ox, oy);
    ec_clipboard_paste(l0, 280, 300);
    ec_clipboard_clear();

    /* Clear selection & magic wand */
    ec_select_clear();
    int32_t wrc = ec_select_wand(l0, 80, 80, 10, 1, 0);
    printf("wand rc=%d\n", wrc);
    ec_select_clear();

    /* Layer Groups */
    ec_group_clear_all();
    int32_t gid = ec_group_create("Foreground", 0);
    ec_group_assign_layer(l0, gid);
    ec_group_set(gid, "Foreground Renamed", -1, -1, -1, -1);
    ec_group_info_t ginfo;
    ec_group_get_info(0, &ginfo);
    printf("group count=%d name=%s layer_group=%d\n",
           ec_group_count(), ginfo.name, ec_group_get_layer_group(l0));

    /* Color Palettes */
    ec_palette_clear_all();
    int32_t pid = ec_palette_create("Sunset");
    ec_palette_select(pid);
    ec_palette_add_color(pid, rgba(251, 146, 60, 255));
    ec_palette_add_color(pid, rgba(244, 63, 94, 255));
    ec_palette_add_color(pid, rgba(168, 85, 247, 255));
    ec_palette_info_t pinfo;
    ec_palette_get_info(0, &pinfo);
    uint32_t pcolors[8] = {0};
    int32_t ncolors = ec_palette_get_colors(pid, pcolors, 8);
    printf("palette active=%d name=%s colors=%d first=0x%08X\n",
           ec_palette_get_active(), pinfo.name, ncolors, pcolors[0]);

    /* Custom Brush Preset Catalog */
    ec_brush_preset_clear_all();
    int32_t pr_id = ec_brush_preset_save("Warm Marker", "Inking",
                                         "{\"brushId\":\"marker\",\"size\":18}");
    ec_brush_preset_entry_t entry;
    ec_brush_preset_find(pr_id, &entry);
    printf("custom presets=%d found id=%d name=%s cat=%s\n",
           ec_brush_preset_count(), entry.id, entry.name, entry.category);

    ec_save_composite_png("out/04_selection_clipboard.png");
    printf("saved out/04_selection_clipboard.png\n");
    return 0;
}
