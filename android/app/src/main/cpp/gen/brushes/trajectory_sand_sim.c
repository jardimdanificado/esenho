/* Auto-generated wrapper for sand_sim */
#define w_brush_get_info trajectory_brush_sand_sim_get_info
#define w_brush_get_inputs trajectory_brush_sand_sim_get_inputs
#define w_brush_init trajectory_brush_sand_sim_init
#define w_brush_set_param trajectory_brush_sand_sim_set_param
#define w_brush_stroke_begin trajectory_brush_sand_sim_stroke_begin
#define w_brush_stroke_end trajectory_brush_sand_sim_stroke_end
#define w_brush_render_dab trajectory_brush_sand_sim_render_dab

#include "sand_sim.c"

#include "quadro_brush_plugin.h"
void trajectory_brush_sand_sim_seed(uint32_t seed) { w_brush_srand(seed); }
