/* Auto-generated wrapper for sea_sponge */
#define w_brush_get_info trajectory_brush_sea_sponge_get_info
#define w_brush_get_inputs trajectory_brush_sea_sponge_get_inputs
#define w_brush_init trajectory_brush_sea_sponge_init
#define w_brush_set_param trajectory_brush_sea_sponge_set_param
#define w_brush_stroke_begin trajectory_brush_sea_sponge_stroke_begin
#define w_brush_stroke_end trajectory_brush_sea_sponge_stroke_end
#define w_brush_render_dab trajectory_brush_sea_sponge_render_dab
#define w_brush_set_context trajectory_brush_sea_sponge_set_context

#define MEDIA_TOOL STUDIO_SEA_SPONGE
#define STUDIO_BUNDLES 0
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR | W_BRUSH_INPUT_TILT)
static int media_params[] = {83, 66, 58, 53};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"sea_sponge\",\"title\":\"Esponja natural\",\"category\":\"Paint\",\"spacing\":0.22,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\",\"tilt\"],\"params\":[{\"name\":\"Carga\",\"min\":0,\"max\":100,\"default\":83,\"unit\":\"%\"},{\"name\":\"Porosidade\",\"min\":0,\"max\":100,\"default\":66,\"unit\":\"%\"},{\"name\":\"Compressão\",\"min\":0,\"max\":100,\"default\":58,\"unit\":\"%\"},{\"name\":\"Mistura na ponta\",\"min\":0,\"max\":100,\"default\":53,\"unit\":\"%\"}]}";
}

#include "quadro_brush_plugin.h"
void trajectory_brush_sea_sponge_seed(uint32_t seed) { w_brush_srand(seed); }
