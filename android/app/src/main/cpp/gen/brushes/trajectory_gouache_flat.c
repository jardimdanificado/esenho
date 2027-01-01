/* Auto-generated wrapper for gouache_flat */
#define w_brush_get_info trajectory_brush_gouache_flat_get_info
#define w_brush_get_inputs trajectory_brush_gouache_flat_get_inputs
#define w_brush_init trajectory_brush_gouache_flat_init
#define w_brush_set_param trajectory_brush_gouache_flat_set_param
#define w_brush_stroke_begin trajectory_brush_gouache_flat_stroke_begin
#define w_brush_stroke_end trajectory_brush_gouache_flat_stroke_end
#define w_brush_render_dab trajectory_brush_gouache_flat_render_dab

#include "gouache_flat.c"

#include "quadro_brush_plugin.h"
void trajectory_brush_gouache_flat_seed(uint32_t seed) { w_brush_srand(seed); }
