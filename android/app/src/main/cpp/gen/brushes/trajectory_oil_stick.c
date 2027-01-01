/* Auto-generated wrapper for oil_stick */
#define w_brush_get_info trajectory_brush_oil_stick_get_info
#define w_brush_get_inputs trajectory_brush_oil_stick_get_inputs
#define w_brush_init trajectory_brush_oil_stick_init
#define w_brush_set_param trajectory_brush_oil_stick_set_param
#define w_brush_stroke_begin trajectory_brush_oil_stick_stroke_begin
#define w_brush_stroke_end trajectory_brush_oil_stick_stroke_end
#define w_brush_render_dab trajectory_brush_oil_stick_render_dab
#define w_brush_set_context trajectory_brush_oil_stick_set_context

#define MEDIA_TOOL STUDIO_OIL_STICK
#define STUDIO_BUNDLES 0
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR | W_BRUSH_INPUT_TILT)
static int media_params[] = {84, 58, 44, 46};
static const int media_lo[] = {0, 0, 0, 0};
static const int media_hi[] = {100, 100, 100, 100};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"oil_stick\",\"title\":\"Bastão de tinta oleosa\",\"category\":\"Paint\",\"spacing\":0.07,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\",\"tilt\",\"heightMap\"],\"params\":[{\"name\":\"Carga\",\"min\":0,\"max\":100,\"default\":84,\"unit\":\"%\"},{\"name\":\"Maciez\",\"min\":0,\"max\":100,\"default\":58,\"unit\":\"%\"},{\"name\":\"Espessura\",\"min\":0,\"max\":100,\"default\":44,\"unit\":\"%\"},{\"name\":\"Mistura na ponta\",\"min\":0,\"max\":100,\"default\":46,\"unit\":\"%\"}]}";
}

#include "quadro_brush_plugin.h"
void trajectory_brush_oil_stick_seed(uint32_t seed) { w_brush_srand(seed); }
