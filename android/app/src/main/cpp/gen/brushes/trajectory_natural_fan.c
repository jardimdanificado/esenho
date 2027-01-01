/* Auto-generated wrapper for natural_fan */
#define w_brush_get_info trajectory_brush_natural_fan_get_info
#define w_brush_get_inputs trajectory_brush_natural_fan_get_inputs
#define w_brush_init trajectory_brush_natural_fan_init
#define w_brush_set_param trajectory_brush_natural_fan_set_param
#define w_brush_stroke_begin trajectory_brush_natural_fan_stroke_begin
#define w_brush_stroke_end trajectory_brush_natural_fan_stroke_end
#define w_brush_render_dab trajectory_brush_natural_fan_render_dab
#define w_brush_set_context trajectory_brush_natural_fan_set_context

#define MEDIA_TOOL STUDIO_NATURAL_FAN
#define STUDIO_BUNDLES 1
#define MEDIA_EXTRA_INPUTS (W_BRUSH_INPUT_COLOR | W_BRUSH_INPUT_TILT)
static int media_params[] = {72, 48, 97, 63, 28, 35};
static const int media_lo[] = {0, 0, 0, 0, 2, 0};
static const int media_hi[] = {100, 100, 100, 100, 48, 100};
#include "esenho_studio.h"

W_EXPORT const char *w_brush_get_info(void) {
    return "{\"name\":\"natural_fan\",\"title\":\"Leque natural\",\"category\":\"Paint\",\"spacing\":0.05,\"minRadius\":0.5,\"maxRadius\":150,\"strokeContext\":true,\"inputs\":[\"size\",\"pressure\",\"speed\",\"angle\",\"opacity\",\"spacing\",\"params\",\"color\",\"surface\",\"tilt\",\"bristles\"],\"params\":[{\"name\":\"Carga\",\"min\":0,\"max\":100,\"default\":72,\"unit\":\"%\"},{\"name\":\"Flexibilidade\",\"min\":0,\"max\":100,\"default\":48,\"unit\":\"%\"},{\"name\":\"Abertura\",\"min\":0,\"max\":100,\"default\":97,\"unit\":\"%\"},{\"name\":\"Coesão capilar\",\"min\":0,\"max\":100,\"default\":63,\"unit\":\"%\"},{\"name\":\"Feixes de cerdas\",\"min\":2,\"max\":48,\"default\":28,\"unit\":\"\"},{\"name\":\"Mistura na ponta\",\"min\":0,\"max\":100,\"default\":35,\"unit\":\"%\"}]}";
}

#include "quadro_brush_plugin.h"
void trajectory_brush_natural_fan_seed(uint32_t seed) { w_brush_srand(seed); }
