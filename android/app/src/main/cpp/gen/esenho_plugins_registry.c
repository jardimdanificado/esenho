/* Auto-generated Plugin Registry Implementation */
#include "esenho_plugins_registry.h"
#include <string.h>

// Forward declarations for brushes

extern const char* brush_aurora_borealis_get_info(void);
extern void brush_aurora_borealis_init(int32_t w, int32_t h);
extern void brush_aurora_borealis_set_param(int32_t idx, int32_t val);
extern void brush_aurora_borealis_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_aurora_borealis_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_aurora_borealis_stroke_end(void);

extern const char* brush_ballpoint_pen_get_info(void);
extern void brush_ballpoint_pen_init(int32_t w, int32_t h);
extern void brush_ballpoint_pen_set_param(int32_t idx, int32_t val);
extern void brush_ballpoint_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_ballpoint_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_ballpoint_pen_stroke_end(void);
extern void brush_ballpoint_pen_set_context(int, float, float, uint8_t *, float);

extern const char* brush_bioluminescence_jellyfish_get_info(void);
extern void brush_bioluminescence_jellyfish_init(int32_t w, int32_t h);
extern void brush_bioluminescence_jellyfish_set_param(int32_t idx, int32_t val);
extern void brush_bioluminescence_jellyfish_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_bioluminescence_jellyfish_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_bioluminescence_jellyfish_stroke_end(void);

extern const char* brush_biomimetic_gecko_setae_get_info(void);
extern void brush_biomimetic_gecko_setae_init(int32_t w, int32_t h);
extern void brush_biomimetic_gecko_setae_set_param(int32_t idx, int32_t val);
extern void brush_biomimetic_gecko_setae_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_biomimetic_gecko_setae_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_biomimetic_gecko_setae_stroke_end(void);

extern const char* brush_blending_stump_get_info(void);
extern void brush_blending_stump_init(int32_t w, int32_t h);
extern void brush_blending_stump_set_param(int32_t idx, int32_t val);
extern void brush_blending_stump_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_blending_stump_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_blending_stump_stroke_end(void);
extern void brush_blending_stump_set_context(int, float, float, uint8_t *, float);

extern const char* brush_bristle_oil_get_info(void);
extern void brush_bristle_oil_init(int32_t w, int32_t h);
extern void brush_bristle_oil_set_param(int32_t idx, int32_t val);
extern void brush_bristle_oil_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_bristle_oil_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_bristle_oil_stroke_end(void);

extern const char* brush_calligraphy_cap_get_info(void);
extern void brush_calligraphy_cap_init(int32_t w, int32_t h);
extern void brush_calligraphy_cap_set_param(int32_t idx, int32_t val);
extern void brush_calligraphy_cap_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_calligraphy_cap_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_calligraphy_cap_stroke_end(void);
extern void brush_calligraphy_cap_set_context(int, float, float, uint8_t *, float);

extern const char* brush_calligraphy_ribbon_get_info(void);
extern void brush_calligraphy_ribbon_init(int32_t w, int32_t h);
extern void brush_calligraphy_ribbon_set_param(int32_t idx, int32_t val);
extern void brush_calligraphy_ribbon_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_calligraphy_ribbon_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_calligraphy_ribbon_stroke_end(void);

extern const char* brush_caustic_water_sunlight_get_info(void);
extern void brush_caustic_water_sunlight_init(int32_t w, int32_t h);
extern void brush_caustic_water_sunlight_set_param(int32_t idx, int32_t val);
extern void brush_caustic_water_sunlight_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_caustic_water_sunlight_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_caustic_water_sunlight_stroke_end(void);

extern const char* brush_cellular_automata_brians_brain_get_info(void);
extern void brush_cellular_automata_brians_brain_init(int32_t w, int32_t h);
extern void brush_cellular_automata_brians_brain_set_param(int32_t idx, int32_t val);
extern void brush_cellular_automata_brians_brain_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_cellular_automata_brians_brain_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_cellular_automata_brians_brain_stroke_end(void);

extern const char* brush_charcoal_chalk_get_info(void);
extern void brush_charcoal_chalk_init(int32_t w, int32_t h);
extern void brush_charcoal_chalk_set_param(int32_t idx, int32_t val);
extern void brush_charcoal_chalk_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_charcoal_chalk_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_charcoal_chalk_stroke_end(void);

extern const char* brush_chisel_marker_get_info(void);
extern void brush_chisel_marker_init(int32_t w, int32_t h);
extern void brush_chisel_marker_set_param(int32_t idx, int32_t val);
extern void brush_chisel_marker_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_chisel_marker_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_chisel_marker_stroke_end(void);

extern const char* brush_chromatic_holo_warp_get_info(void);
extern void brush_chromatic_holo_warp_init(int32_t w, int32_t h);
extern void brush_chromatic_holo_warp_set_param(int32_t idx, int32_t val);
extern void brush_chromatic_holo_warp_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_chromatic_holo_warp_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_chromatic_holo_warp_stroke_end(void);

extern const char* brush_colored_pencil_get_info(void);
extern void brush_colored_pencil_init(int32_t w, int32_t h);
extern void brush_colored_pencil_set_param(int32_t idx, int32_t val);
extern void brush_colored_pencil_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_colored_pencil_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_colored_pencil_stroke_end(void);

extern const char* brush_crystal_birefringence_calcite_get_info(void);
extern void brush_crystal_birefringence_calcite_init(int32_t w, int32_t h);
extern void brush_crystal_birefringence_calcite_set_param(int32_t idx, int32_t val);
extern void brush_crystal_birefringence_calcite_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_crystal_birefringence_calcite_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_crystal_birefringence_calcite_stroke_end(void);

extern const char* brush_crystal_growth_dendrite_get_info(void);
extern void brush_crystal_growth_dendrite_init(int32_t w, int32_t h);
extern void brush_crystal_growth_dendrite_set_param(int32_t idx, int32_t val);
extern void brush_crystal_growth_dendrite_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_crystal_growth_dendrite_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_crystal_growth_dendrite_stroke_end(void);

extern const char* brush_dip_pen_get_info(void);
extern void brush_dip_pen_init(int32_t w, int32_t h);
extern void brush_dip_pen_set_param(int32_t idx, int32_t val);
extern void brush_dip_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_dip_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_dip_pen_stroke_end(void);

extern const char* brush_double_load_get_info(void);
extern void brush_double_load_init(int32_t w, int32_t h);
extern void brush_double_load_set_param(int32_t idx, int32_t val);
extern void brush_double_load_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_double_load_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_double_load_stroke_end(void);
extern void brush_double_load_set_context(int, float, float, uint8_t *, float);

extern const char* brush_dragon_scale_armor_get_info(void);
extern void brush_dragon_scale_armor_init(int32_t w, int32_t h);
extern void brush_dragon_scale_armor_set_param(int32_t idx, int32_t val);
extern void brush_dragon_scale_armor_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_dragon_scale_armor_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_dragon_scale_armor_stroke_end(void);

extern const char* brush_dry_flat_brush_get_info(void);
extern void brush_dry_flat_brush_init(int32_t w, int32_t h);
extern void brush_dry_flat_brush_set_param(int32_t idx, int32_t val);
extern void brush_dry_flat_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_dry_flat_brush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_dry_flat_brush_stroke_end(void);

extern const char* brush_dry_marker_get_info(void);
extern void brush_dry_marker_init(int32_t w, int32_t h);
extern void brush_dry_marker_set_param(int32_t idx, int32_t val);
extern void brush_dry_marker_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_dry_marker_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_dry_marker_stroke_end(void);

extern const char* brush_drying_pigment_get_info(void);
extern void brush_drying_pigment_init(int32_t w, int32_t h);
extern void brush_drying_pigment_set_param(int32_t idx, int32_t val);
extern void brush_drying_pigment_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_drying_pigment_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_drying_pigment_stroke_end(void);

extern const char* brush_electric_discharge_kirlian_get_info(void);
extern void brush_electric_discharge_kirlian_init(int32_t w, int32_t h);
extern void brush_electric_discharge_kirlian_set_param(int32_t idx, int32_t val);
extern void brush_electric_discharge_kirlian_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_electric_discharge_kirlian_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_electric_discharge_kirlian_stroke_end(void);

extern const char* brush_fat_cap_get_info(void);
extern void brush_fat_cap_init(int32_t w, int32_t h);
extern void brush_fat_cap_set_param(int32_t idx, int32_t val);
extern void brush_fat_cap_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_fat_cap_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_fat_cap_stroke_end(void);
extern void brush_fat_cap_set_context(int, float, float, uint8_t *, float);

extern const char* brush_felt_marker_get_info(void);
extern void brush_felt_marker_init(int32_t w, int32_t h);
extern void brush_felt_marker_set_param(int32_t idx, int32_t val);
extern void brush_felt_marker_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_felt_marker_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_felt_marker_stroke_end(void);

extern const char* brush_ferroelectric_domain_walls_get_info(void);
extern void brush_ferroelectric_domain_walls_init(int32_t w, int32_t h);
extern void brush_ferroelectric_domain_walls_set_param(int32_t idx, int32_t val);
extern void brush_ferroelectric_domain_walls_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_ferroelectric_domain_walls_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_ferroelectric_domain_walls_stroke_end(void);

extern const char* brush_ferrofluid_magnetic_get_info(void);
extern void brush_ferrofluid_magnetic_init(int32_t w, int32_t h);
extern void brush_ferrofluid_magnetic_set_param(int32_t idx, int32_t val);
extern void brush_ferrofluid_magnetic_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_ferrofluid_magnetic_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_ferrofluid_magnetic_stroke_end(void);

extern const char* brush_fiber_optic_strands_get_info(void);
extern void brush_fiber_optic_strands_init(int32_t w, int32_t h);
extern void brush_fiber_optic_strands_set_param(int32_t idx, int32_t val);
extern void brush_fiber_optic_strands_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_fiber_optic_strands_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_fiber_optic_strands_stroke_end(void);

extern const char* brush_fluid_smoke_swirl_get_info(void);
extern void brush_fluid_smoke_swirl_init(int32_t w, int32_t h);
extern void brush_fluid_smoke_swirl_set_param(int32_t idx, int32_t val);
extern void brush_fluid_smoke_swirl_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_fluid_smoke_swirl_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_fluid_smoke_swirl_stroke_end(void);

extern const char* brush_fountain_pen_get_info(void);
extern void brush_fountain_pen_init(int32_t w, int32_t h);
extern void brush_fountain_pen_set_param(int32_t idx, int32_t val);
extern void brush_fountain_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_fountain_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_fountain_pen_stroke_end(void);
extern void brush_fountain_pen_set_context(int, float, float, uint8_t *, float);

extern const char* brush_fractal_lightning_get_info(void);
extern void brush_fractal_lightning_init(int32_t w, int32_t h);
extern void brush_fractal_lightning_set_param(int32_t idx, int32_t val);
extern void brush_fractal_lightning_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_fractal_lightning_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_fractal_lightning_stroke_end(void);

extern const char* brush_glitch_datamosh_matrix_get_info(void);
extern void brush_glitch_datamosh_matrix_init(int32_t w, int32_t h);
extern void brush_glitch_datamosh_matrix_set_param(int32_t idx, int32_t val);
extern void brush_glitch_datamosh_matrix_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_glitch_datamosh_matrix_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_glitch_datamosh_matrix_stroke_end(void);

extern const char* brush_gouache_flat_get_info(void);
extern void brush_gouache_flat_init(int32_t w, int32_t h);
extern void brush_gouache_flat_set_param(int32_t idx, int32_t val);
extern void brush_gouache_flat_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_gouache_flat_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_gouache_flat_stroke_end(void);

extern const char* brush_graphite_grade_get_info(void);
extern void brush_graphite_grade_init(int32_t w, int32_t h);
extern void brush_graphite_grade_set_param(int32_t idx, int32_t val);
extern void brush_graphite_grade_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_graphite_grade_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_graphite_grade_stroke_end(void);
extern void brush_graphite_grade_set_context(int, float, float, uint8_t *, float);

extern const char* brush_graphite_pencil_get_info(void);
extern void brush_graphite_pencil_init(int32_t w, int32_t h);
extern void brush_graphite_pencil_set_param(int32_t idx, int32_t val);
extern void brush_graphite_pencil_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_graphite_pencil_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_graphite_pencil_stroke_end(void);

extern const char* brush_graphite_side_get_info(void);
extern void brush_graphite_side_init(int32_t w, int32_t h);
extern void brush_graphite_side_set_param(int32_t idx, int32_t val);
extern void brush_graphite_side_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_graphite_side_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_graphite_side_stroke_end(void);
extern void brush_graphite_side_set_context(int, float, float, uint8_t *, float);

extern const char* brush_gravitational_lens_einstein_get_info(void);
extern void brush_gravitational_lens_einstein_init(int32_t w, int32_t h);
extern void brush_gravitational_lens_einstein_set_param(int32_t idx, int32_t val);
extern void brush_gravitational_lens_einstein_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_gravitational_lens_einstein_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_gravitational_lens_einstein_stroke_end(void);

extern const char* brush_gravity_drip_get_info(void);
extern void brush_gravity_drip_init(int32_t w, int32_t h);
extern void brush_gravity_drip_set_param(int32_t idx, int32_t val);
extern void brush_gravity_drip_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_gravity_drip_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_gravity_drip_stroke_end(void);

extern const char* brush_height_relief_get_info(void);
extern void brush_height_relief_init(int32_t w, int32_t h);
extern void brush_height_relief_set_param(int32_t idx, int32_t val);
extern void brush_height_relief_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_height_relief_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_height_relief_stroke_end(void);

extern const char* brush_holographic_interference_get_info(void);
extern void brush_holographic_interference_init(int32_t w, int32_t h);
extern void brush_holographic_interference_set_param(int32_t idx, int32_t val);
extern void brush_holographic_interference_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_holographic_interference_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_holographic_interference_stroke_end(void);

extern const char* brush_holographic_stereogram_get_info(void);
extern void brush_holographic_stereogram_init(int32_t w, int32_t h);
extern void brush_holographic_stereogram_set_param(int32_t idx, int32_t val);
extern void brush_holographic_stereogram_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_holographic_stereogram_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_holographic_stereogram_stroke_end(void);

extern const char* brush_impasto_knife_get_info(void);
extern void brush_impasto_knife_init(int32_t w, int32_t h);
extern void brush_impasto_knife_set_param(int32_t idx, int32_t val);
extern void brush_impasto_knife_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_impasto_knife_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_impasto_knife_stroke_end(void);
extern void brush_impasto_knife_set_context(int, float, float, uint8_t *, float);

extern const char* brush_impasto_oil_get_info(void);
extern void brush_impasto_oil_init(int32_t w, int32_t h);
extern void brush_impasto_oil_set_param(int32_t idx, int32_t val);
extern void brush_impasto_oil_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_impasto_oil_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_impasto_oil_stroke_end(void);
extern void brush_impasto_oil_set_context(int, float, float, uint8_t *, float);

extern const char* brush_iridescent_soap_bubble_get_info(void);
extern void brush_iridescent_soap_bubble_init(int32_t w, int32_t h);
extern void brush_iridescent_soap_bubble_set_param(int32_t idx, int32_t val);
extern void brush_iridescent_soap_bubble_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_iridescent_soap_bubble_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_iridescent_soap_bubble_stroke_end(void);

extern const char* brush_kneaded_eraser_get_info(void);
extern void brush_kneaded_eraser_init(int32_t w, int32_t h);
extern void brush_kneaded_eraser_set_param(int32_t idx, int32_t val);
extern void brush_kneaded_eraser_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_kneaded_eraser_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_kneaded_eraser_stroke_end(void);
extern void brush_kneaded_eraser_set_context(int, float, float, uint8_t *, float);

extern const char* brush_lichen_symbiosis_get_info(void);
extern void brush_lichen_symbiosis_init(int32_t w, int32_t h);
extern void brush_lichen_symbiosis_set_param(int32_t idx, int32_t val);
extern void brush_lichen_symbiosis_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_lichen_symbiosis_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_lichen_symbiosis_stroke_end(void);

extern const char* brush_liquid_mercury_chrome_get_info(void);
extern void brush_liquid_mercury_chrome_init(int32_t w, int32_t h);
extern void brush_liquid_mercury_chrome_set_param(int32_t idx, int32_t val);
extern void brush_liquid_mercury_chrome_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_liquid_mercury_chrome_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_liquid_mercury_chrome_stroke_end(void);

extern const char* brush_liquify_warp_get_info(void);
extern void brush_liquify_warp_init(int32_t w, int32_t h);
extern void brush_liquify_warp_set_param(int32_t idx, int32_t val);
extern void brush_liquify_warp_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_liquify_warp_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_liquify_warp_stroke_end(void);

extern const char* brush_magma_crust_tectonic_get_info(void);
extern void brush_magma_crust_tectonic_init(int32_t w, int32_t h);
extern void brush_magma_crust_tectonic_set_param(int32_t idx, int32_t val);
extern void brush_magma_crust_tectonic_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_magma_crust_tectonic_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_magma_crust_tectonic_stroke_end(void);

extern const char* brush_magnetohydrodynamic_dynamo_get_info(void);
extern void brush_magnetohydrodynamic_dynamo_init(int32_t w, int32_t h);
extern void brush_magnetohydrodynamic_dynamo_set_param(int32_t idx, int32_t val);
extern void brush_magnetohydrodynamic_dynamo_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_magnetohydrodynamic_dynamo_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_magnetohydrodynamic_dynamo_stroke_end(void);

extern const char* brush_metamaterial_invisibility_get_info(void);
extern void brush_metamaterial_invisibility_init(int32_t w, int32_t h);
extern void brush_metamaterial_invisibility_set_param(int32_t idx, int32_t val);
extern void brush_metamaterial_invisibility_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_metamaterial_invisibility_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_metamaterial_invisibility_stroke_end(void);

extern const char* brush_meteor_shower_bolide_get_info(void);
extern void brush_meteor_shower_bolide_init(int32_t w, int32_t h);
extern void brush_meteor_shower_bolide_set_param(int32_t idx, int32_t val);
extern void brush_meteor_shower_bolide_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_meteor_shower_bolide_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_meteor_shower_bolide_stroke_end(void);

extern const char* brush_moire_interference_silk_get_info(void);
extern void brush_moire_interference_silk_init(int32_t w, int32_t h);
extern void brush_moire_interference_silk_set_param(int32_t idx, int32_t val);
extern void brush_moire_interference_silk_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_moire_interference_silk_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_moire_interference_silk_stroke_end(void);

extern const char* brush_mycelium_hyphae_get_info(void);
extern void brush_mycelium_hyphae_init(int32_t w, int32_t h);
extern void brush_mycelium_hyphae_set_param(int32_t idx, int32_t val);
extern void brush_mycelium_hyphae_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_mycelium_hyphae_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_mycelium_hyphae_stroke_end(void);

extern const char* brush_nebula_stellar_birth_get_info(void);
extern void brush_nebula_stellar_birth_init(int32_t w, int32_t h);
extern void brush_nebula_stellar_birth_set_param(int32_t idx, int32_t val);
extern void brush_nebula_stellar_birth_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_nebula_stellar_birth_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_nebula_stellar_birth_stroke_end(void);

extern const char* brush_neon_cyber_circuit_get_info(void);
extern void brush_neon_cyber_circuit_init(int32_t w, int32_t h);
extern void brush_neon_cyber_circuit_set_param(int32_t idx, int32_t val);
extern void brush_neon_cyber_circuit_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_neon_cyber_circuit_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_neon_cyber_circuit_stroke_end(void);

extern const char* brush_neon_glow_get_info(void);
extern void brush_neon_glow_init(int32_t w, int32_t h);
extern void brush_neon_glow_set_param(int32_t idx, int32_t val);
extern void brush_neon_glow_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_neon_glow_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_neon_glow_stroke_end(void);

extern const char* brush_origami_kaleido_get_info(void);
extern void brush_origami_kaleido_init(int32_t w, int32_t h);
extern void brush_origami_kaleido_set_param(int32_t idx, int32_t val);
extern void brush_origami_kaleido_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_origami_kaleido_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_origami_kaleido_stroke_end(void);

extern const char* brush_parametric_get_info(void);
extern void brush_parametric_render_segment(w_brush_context_t *);

extern const char* brush_particle_spray_get_info(void);
extern void brush_particle_spray_init(int32_t w, int32_t h);
extern void brush_particle_spray_set_param(int32_t idx, int32_t val);
extern void brush_particle_spray_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_particle_spray_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_particle_spray_stroke_end(void);

extern const char* brush_peacock_feather_barbules_get_info(void);
extern void brush_peacock_feather_barbules_init(int32_t w, int32_t h);
extern void brush_peacock_feather_barbules_set_param(int32_t idx, int32_t val);
extern void brush_peacock_feather_barbules_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_peacock_feather_barbules_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_peacock_feather_barbules_stroke_end(void);

extern const char* brush_pixel_dither_get_info(void);
extern void brush_pixel_dither_init(int32_t w, int32_t h);
extern void brush_pixel_dither_set_param(int32_t idx, int32_t val);
extern void brush_pixel_dither_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_pixel_dither_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_pixel_dither_stroke_end(void);

extern const char* brush_plasma_ball_arc_get_info(void);
extern void brush_plasma_ball_arc_init(int32_t w, int32_t h);
extern void brush_plasma_ball_arc_set_param(int32_t idx, int32_t val);
extern void brush_plasma_ball_arc_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_plasma_ball_arc_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_plasma_ball_arc_stroke_end(void);

extern const char* brush_poster_marker_get_info(void);
extern void brush_poster_marker_init(int32_t w, int32_t h);
extern void brush_poster_marker_set_param(int32_t idx, int32_t val);
extern void brush_poster_marker_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_poster_marker_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_poster_marker_stroke_end(void);

extern const char* brush_powder_pastel_get_info(void);
extern void brush_powder_pastel_init(int32_t w, int32_t h);
extern void brush_powder_pastel_set_param(int32_t idx, int32_t val);
extern void brush_powder_pastel_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_powder_pastel_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_powder_pastel_stroke_end(void);
extern void brush_powder_pastel_set_context(int, float, float, uint8_t *, float);

extern const char* brush_prismatic_refract_kaleidoscope_get_info(void);
extern void brush_prismatic_refract_kaleidoscope_init(int32_t w, int32_t h);
extern void brush_prismatic_refract_kaleidoscope_set_param(int32_t idx, int32_t val);
extern void brush_prismatic_refract_kaleidoscope_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_prismatic_refract_kaleidoscope_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_prismatic_refract_kaleidoscope_stroke_end(void);

extern const char* brush_quantum_chroma_tunnel_get_info(void);
extern void brush_quantum_chroma_tunnel_init(int32_t w, int32_t h);
extern void brush_quantum_chroma_tunnel_set_param(int32_t idx, int32_t val);
extern void brush_quantum_chroma_tunnel_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_quantum_chroma_tunnel_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_quantum_chroma_tunnel_stroke_end(void);

extern const char* brush_quantum_probability_cloud_get_info(void);
extern void brush_quantum_probability_cloud_init(int32_t w, int32_t h);
extern void brush_quantum_probability_cloud_set_param(int32_t idx, int32_t val);
extern void brush_quantum_probability_cloud_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_quantum_probability_cloud_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_quantum_probability_cloud_stroke_end(void);

extern const char* brush_radioactive_cloud_chamber_get_info(void);
extern void brush_radioactive_cloud_chamber_init(int32_t w, int32_t h);
extern void brush_radioactive_cloud_chamber_set_param(int32_t idx, int32_t val);
extern void brush_radioactive_cloud_chamber_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_radioactive_cloud_chamber_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_radioactive_cloud_chamber_stroke_end(void);

extern const char* brush_reaction_diffusion_get_info(void);
extern void brush_reaction_diffusion_init(int32_t w, int32_t h);
extern void brush_reaction_diffusion_set_param(int32_t idx, int32_t val);
extern void brush_reaction_diffusion_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_reaction_diffusion_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_reaction_diffusion_stroke_end(void);

extern const char* brush_rollerball_pen_get_info(void);
extern void brush_rollerball_pen_init(int32_t w, int32_t h);
extern void brush_rollerball_pen_set_param(int32_t idx, int32_t val);
extern void brush_rollerball_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_rollerball_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_rollerball_pen_stroke_end(void);
extern void brush_rollerball_pen_set_context(int, float, float, uint8_t *, float);

extern const char* brush_sand_dune_ripples_get_info(void);
extern void brush_sand_dune_ripples_init(int32_t w, int32_t h);
extern void brush_sand_dune_ripples_set_param(int32_t idx, int32_t val);
extern void brush_sand_dune_ripples_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_sand_dune_ripples_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_sand_dune_ripples_stroke_end(void);

extern const char* brush_sand_sim_get_info(void);
extern void brush_sand_sim_init(int32_t w, int32_t h);
extern void brush_sand_sim_set_param(int32_t idx, int32_t val);
extern void brush_sand_sim_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_sand_sim_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_sand_sim_stroke_end(void);

extern const char* brush_sign_painter_get_info(void);
extern void brush_sign_painter_init(int32_t w, int32_t h);
extern void brush_sign_painter_set_param(int32_t idx, int32_t val);
extern void brush_sign_painter_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_sign_painter_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_sign_painter_stroke_end(void);
extern void brush_sign_painter_set_context(int, float, float, uint8_t *, float);

extern const char* brush_skinny_cap_get_info(void);
extern void brush_skinny_cap_init(int32_t w, int32_t h);
extern void brush_skinny_cap_set_param(int32_t idx, int32_t val);
extern void brush_skinny_cap_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_skinny_cap_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_skinny_cap_stroke_end(void);
extern void brush_skinny_cap_set_context(int, float, float, uint8_t *, float);

extern const char* brush_slime_mold_physarum_get_info(void);
extern void brush_slime_mold_physarum_init(int32_t w, int32_t h);
extern void brush_slime_mold_physarum_set_param(int32_t idx, int32_t val);
extern void brush_slime_mold_physarum_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_slime_mold_physarum_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_slime_mold_physarum_stroke_end(void);

extern const char* brush_smoke_ring_vortex_get_info(void);
extern void brush_smoke_ring_vortex_init(int32_t w, int32_t h);
extern void brush_smoke_ring_vortex_set_param(int32_t idx, int32_t val);
extern void brush_smoke_ring_vortex_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_smoke_ring_vortex_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_smoke_ring_vortex_stroke_end(void);

extern const char* brush_soft_pastel_get_info(void);
extern void brush_soft_pastel_init(int32_t w, int32_t h);
extern void brush_soft_pastel_set_param(int32_t idx, int32_t val);
extern void brush_soft_pastel_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_soft_pastel_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_soft_pastel_stroke_end(void);

extern const char* brush_solar_flare_prominence_get_info(void);
extern void brush_solar_flare_prominence_init(int32_t w, int32_t h);
extern void brush_solar_flare_prominence_set_param(int32_t idx, int32_t val);
extern void brush_solar_flare_prominence_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_solar_flare_prominence_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_solar_flare_prominence_stroke_end(void);

extern const char* brush_sonoluminescence_bubble_get_info(void);
extern void brush_sonoluminescence_bubble_init(int32_t w, int32_t h);
extern void brush_sonoluminescence_bubble_set_param(int32_t idx, int32_t val);
extern void brush_sonoluminescence_bubble_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_sonoluminescence_bubble_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_sonoluminescence_bubble_stroke_end(void);

extern const char* brush_soundwave_cymatics_get_info(void);
extern void brush_soundwave_cymatics_init(int32_t w, int32_t h);
extern void brush_soundwave_cymatics_set_param(int32_t idx, int32_t val);
extern void brush_soundwave_cymatics_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_soundwave_cymatics_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_soundwave_cymatics_stroke_end(void);

extern const char* brush_studio_airbrush_get_info(void);
extern void brush_studio_airbrush_init(int32_t w, int32_t h);
extern void brush_studio_airbrush_set_param(int32_t idx, int32_t val);
extern void brush_studio_airbrush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_studio_airbrush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_studio_airbrush_stroke_end(void);
extern void brush_studio_airbrush_set_context(int, float, float, uint8_t *, float);

extern const char* brush_sumi_ink_get_info(void);
extern void brush_sumi_ink_init(int32_t w, int32_t h);
extern void brush_sumi_ink_set_param(int32_t idx, int32_t val);
extern void brush_sumi_ink_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_sumi_ink_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_sumi_ink_stroke_end(void);
extern void brush_sumi_ink_set_context(int, float, float, uint8_t *, float);

extern const char* brush_superfluid_helium_vortices_get_info(void);
extern void brush_superfluid_helium_vortices_init(int32_t w, int32_t h);
extern void brush_superfluid_helium_vortices_set_param(int32_t idx, int32_t val);
extern void brush_superfluid_helium_vortices_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_superfluid_helium_vortices_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_superfluid_helium_vortices_stroke_end(void);

extern const char* brush_supernova_shockwave_get_info(void);
extern void brush_supernova_shockwave_init(int32_t w, int32_t h);
extern void brush_supernova_shockwave_set_param(int32_t idx, int32_t val);
extern void brush_supernova_shockwave_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_supernova_shockwave_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_supernova_shockwave_stroke_end(void);

extern const char* brush_thermal_pyro_get_info(void);
extern void brush_thermal_pyro_init(int32_t w, int32_t h);
extern void brush_thermal_pyro_set_param(int32_t idx, int32_t val);
extern void brush_thermal_pyro_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_thermal_pyro_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_thermal_pyro_stroke_end(void);

extern const char* brush_topographic_contour_isolines_get_info(void);
extern void brush_topographic_contour_isolines_init(int32_t w, int32_t h);
extern void brush_topographic_contour_isolines_set_param(int32_t idx, int32_t val);
extern void brush_topographic_contour_isolines_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_topographic_contour_isolines_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_topographic_contour_isolines_stroke_end(void);

extern const char* brush_voronoi_mosaic_get_info(void);
extern void brush_voronoi_mosaic_init(int32_t w, int32_t h);
extern void brush_voronoi_mosaic_set_param(int32_t idx, int32_t val);
extern void brush_voronoi_mosaic_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_voronoi_mosaic_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_voronoi_mosaic_stroke_end(void);

extern const char* brush_watercolor_bleed_get_info(void);
extern void brush_watercolor_bleed_init(int32_t w, int32_t h);
extern void brush_watercolor_bleed_set_param(int32_t idx, int32_t val);
extern void brush_watercolor_bleed_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_watercolor_bleed_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_watercolor_bleed_stroke_end(void);

extern const char* brush_wax_crayon_get_info(void);
extern void brush_wax_crayon_init(int32_t w, int32_t h);
extern void brush_wax_crayon_set_param(int32_t idx, int32_t val);
extern void brush_wax_crayon_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_wax_crayon_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_wax_crayon_stroke_end(void);

extern const char* brush_worn_crayon_get_info(void);
extern void brush_worn_crayon_init(int32_t w, int32_t h);
extern void brush_worn_crayon_set_param(int32_t idx, int32_t val);
extern void brush_worn_crayon_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_worn_crayon_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_worn_crayon_stroke_end(void);
extern void brush_worn_crayon_set_context(int, float, float, uint8_t *, float);

extern const char* brush_xray_radiography_bone_get_info(void);
extern void brush_xray_radiography_bone_init(int32_t w, int32_t h);
extern void brush_xray_radiography_bone_set_param(int32_t idx, int32_t val);
extern void brush_xray_radiography_bone_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_xray_radiography_bone_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_xray_radiography_bone_stroke_end(void);

extern const char* brush_rigger_get_info(void);
extern void brush_rigger_init(int32_t w, int32_t h);
extern void brush_rigger_set_param(int32_t idx, int32_t val);
extern void brush_rigger_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_rigger_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_rigger_stroke_end(void);
extern void brush_rigger_set_context(int, float, float, uint8_t *, float);

extern const char* brush_filbert_get_info(void);
extern void brush_filbert_init(int32_t w, int32_t h);
extern void brush_filbert_set_param(int32_t idx, int32_t val);
extern void brush_filbert_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_filbert_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_filbert_stroke_end(void);
extern void brush_filbert_set_context(int, float, float, uint8_t *, float);

extern const char* brush_natural_fan_get_info(void);
extern void brush_natural_fan_init(int32_t w, int32_t h);
extern void brush_natural_fan_set_param(int32_t idx, int32_t val);
extern void brush_natural_fan_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_natural_fan_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_natural_fan_stroke_end(void);
extern void brush_natural_fan_set_context(int, float, float, uint8_t *, float);

extern const char* brush_worn_flat_get_info(void);
extern void brush_worn_flat_init(int32_t w, int32_t h);
extern void brush_worn_flat_set_param(int32_t idx, int32_t val);
extern void brush_worn_flat_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_worn_flat_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_worn_flat_stroke_end(void);
extern void brush_worn_flat_set_context(int, float, float, uint8_t *, float);

extern const char* brush_pinstriping_get_info(void);
extern void brush_pinstriping_init(int32_t w, int32_t h);
extern void brush_pinstriping_set_param(int32_t idx, int32_t val);
extern void brush_pinstriping_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_pinstriping_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_pinstriping_stroke_end(void);
extern void brush_pinstriping_set_context(int, float, float, uint8_t *, float);

extern const char* brush_rake_brush_get_info(void);
extern void brush_rake_brush_init(int32_t w, int32_t h);
extern void brush_rake_brush_set_param(int32_t idx, int32_t val);
extern void brush_rake_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_rake_brush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_rake_brush_stroke_end(void);
extern void brush_rake_brush_set_context(int, float, float, uint8_t *, float);

extern const char* brush_mop_brush_get_info(void);
extern void brush_mop_brush_init(int32_t w, int32_t h);
extern void brush_mop_brush_set_param(int32_t idx, int32_t val);
extern void brush_mop_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_mop_brush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_mop_brush_stroke_end(void);
extern void brush_mop_brush_set_context(int, float, float, uint8_t *, float);

extern const char* brush_splatter_brush_get_info(void);
extern void brush_splatter_brush_init(int32_t w, int32_t h);
extern void brush_splatter_brush_set_param(int32_t idx, int32_t val);
extern void brush_splatter_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_splatter_brush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_splatter_brush_stroke_end(void);
extern void brush_splatter_brush_set_context(int, float, float, uint8_t *, float);

extern const char* brush_silverpoint_get_info(void);
extern void brush_silverpoint_init(int32_t w, int32_t h);
extern void brush_silverpoint_set_param(int32_t idx, int32_t val);
extern void brush_silverpoint_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_silverpoint_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_silverpoint_stroke_end(void);
extern void brush_silverpoint_set_context(int, float, float, uint8_t *, float);

extern const char* brush_technical_pen_get_info(void);
extern void brush_technical_pen_init(int32_t w, int32_t h);
extern void brush_technical_pen_set_param(int32_t idx, int32_t val);
extern void brush_technical_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_technical_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_technical_pen_stroke_end(void);
extern void brush_technical_pen_set_context(int, float, float, uint8_t *, float);

extern const char* brush_sea_sponge_get_info(void);
extern void brush_sea_sponge_init(int32_t w, int32_t h);
extern void brush_sea_sponge_set_param(int32_t idx, int32_t val);
extern void brush_sea_sponge_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_sea_sponge_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_sea_sponge_stroke_end(void);
extern void brush_sea_sponge_set_context(int, float, float, uint8_t *, float);

extern const char* brush_screen_squeegee_get_info(void);
extern void brush_screen_squeegee_init(int32_t w, int32_t h);
extern void brush_screen_squeegee_set_param(int32_t idx, int32_t val);
extern void brush_screen_squeegee_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_screen_squeegee_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_screen_squeegee_stroke_end(void);
extern void brush_screen_squeegee_set_context(int, float, float, uint8_t *, float);

extern const char* brush_oil_stick_get_info(void);
extern void brush_oil_stick_init(int32_t w, int32_t h);
extern void brush_oil_stick_set_param(int32_t idx, int32_t val);
extern void brush_oil_stick_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_oil_stick_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_oil_stick_stroke_end(void);
extern void brush_oil_stick_set_context(int, float, float, uint8_t *, float);

extern const char* brush_pigment_putty_get_info(void);
extern void brush_pigment_putty_init(int32_t w, int32_t h);
extern void brush_pigment_putty_set_param(int32_t idx, int32_t val);
extern void brush_pigment_putty_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void brush_pigment_putty_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void brush_pigment_putty_stroke_end(void);
extern void brush_pigment_putty_set_context(int, float, float, uint8_t *, float);


// Forward declarations for filters

extern const char* filter_anamorphic_get_info(void);
extern void filter_anamorphic_apply(int32_t p1, int32_t p2);

extern const char* filter_bilateral_get_info(void);
extern void filter_bilateral_apply(int32_t p1, int32_t p2);

extern const char* filter_black_point_get_info(void);
extern void filter_black_point_apply(int32_t p1, int32_t p2);

extern const char* filter_bleach_bypass_get_info(void);
extern void filter_bleach_bypass_apply(int32_t p1, int32_t p2);

extern const char* filter_bloom_get_info(void);
extern void filter_bloom_apply(int32_t p1, int32_t p2);

extern const char* filter_blur_get_info(void);
extern void filter_blur_apply(int32_t p1, int32_t p2);

extern const char* filter_brightness_get_info(void);
extern void filter_brightness_apply(int32_t p1, int32_t p2);

extern const char* filter_brushed_metal_get_info(void);
extern void filter_brushed_metal_apply(int32_t p1, int32_t p2);

extern const char* filter_channel_mixer_get_info(void);
extern void filter_channel_mixer_apply(int32_t p1, int32_t p2);

extern const char* filter_chromatic_get_info(void);
extern void filter_chromatic_apply(int32_t p1, int32_t p2);

extern const char* filter_cmyk_print_get_info(void);
extern void filter_cmyk_print_apply(int32_t p1, int32_t p2);

extern const char* filter_color_balance_get_info(void);
extern void filter_color_balance_apply(int32_t p1, int32_t p2);

extern const char* filter_colorize_get_info(void);
extern void filter_colorize_apply(int32_t p1, int32_t p2);

extern const char* filter_contour_map_get_info(void);
extern void filter_contour_map_apply(int32_t p1, int32_t p2);

extern const char* filter_contrast_get_info(void);
extern void filter_contrast_apply(int32_t p1, int32_t p2);

extern const char* filter_crackle_get_info(void);
extern void filter_crackle_apply(int32_t p1, int32_t p2);

extern const char* filter_cross_process_get_info(void);
extern void filter_cross_process_apply(int32_t p1, int32_t p2);

extern const char* filter_crosshatch_get_info(void);
extern void filter_crosshatch_apply(int32_t p1, int32_t p2);

extern const char* filter_cyanotype_get_info(void);
extern void filter_cyanotype_apply(int32_t p1, int32_t p2);

extern const char* filter_diffraction_star_get_info(void);
extern void filter_diffraction_star_apply(int32_t p1, int32_t p2);

extern const char* filter_dither_get_info(void);
extern void filter_dither_apply(int32_t p1, int32_t p2);

extern const char* filter_duotone_get_info(void);
extern void filter_duotone_apply(int32_t p1, int32_t p2);

extern const char* filter_edge_get_info(void);
extern void filter_edge_apply(int32_t p1, int32_t p2);

extern const char* filter_emboss_get_info(void);
extern void filter_emboss_apply(int32_t p1, int32_t p2);

extern const char* filter_engraving_get_info(void);
extern void filter_engraving_apply(int32_t p1, int32_t p2);

extern const char* filter_exposure_get_info(void);
extern void filter_exposure_apply(int32_t p1, int32_t p2);

extern const char* filter_fade_get_info(void);
extern void filter_fade_apply(int32_t p1, int32_t p2);

extern const char* filter_film_grain_get_info(void);
extern void filter_film_grain_apply(int32_t p1, int32_t p2);

extern const char* filter_fisheye_get_info(void);
extern void filter_fisheye_apply(int32_t p1, int32_t p2);

extern const char* filter_fog_get_info(void);
extern void filter_fog_apply(int32_t p1, int32_t p2);

extern const char* filter_frosted_glass_get_info(void);
extern void filter_frosted_glass_apply(int32_t p1, int32_t p2);

extern const char* filter_gamma_get_info(void);
extern void filter_gamma_apply(int32_t p1, int32_t p2);

extern const char* filter_glitch_get_info(void);
extern void filter_glitch_apply(int32_t p1, int32_t p2);

extern const char* filter_grayscale_get_info(void);
extern void filter_grayscale_apply(int32_t p1, int32_t p2);

extern const char* filter_halation_get_info(void);
extern void filter_halation_apply(int32_t p1, int32_t p2);

extern const char* filter_halftone_dot_get_info(void);
extern void filter_halftone_dot_apply(int32_t p1, int32_t p2);

extern const char* filter_high_pass_get_info(void);
extern void filter_high_pass_apply(int32_t p1, int32_t p2);

extern const char* filter_highlights_get_info(void);
extern void filter_highlights_apply(int32_t p1, int32_t p2);

extern const char* filter_impasto_lighting_get_info(void);
extern void filter_impasto_lighting_apply(int32_t p1, int32_t p2);

extern const char* filter_ink_bleed_get_info(void);
extern void filter_ink_bleed_apply(int32_t p1, int32_t p2);

extern const char* filter_invert_get_info(void);
extern void filter_invert_apply(int32_t p1, int32_t p2);

extern const char* filter_iridescence_get_info(void);
extern void filter_iridescence_apply(int32_t p1, int32_t p2);

extern const char* filter_kaleidoscope_get_info(void);
extern void filter_kaleidoscope_apply(int32_t p1, int32_t p2);

extern const char* filter_kuwahara_get_info(void);
extern void filter_kuwahara_apply(int32_t p1, int32_t p2);

extern const char* filter_lens_flare_get_info(void);
extern void filter_lens_flare_apply(int32_t p1, int32_t p2);

extern const char* filter_lenticular_get_info(void);
extern void filter_lenticular_apply(int32_t p1, int32_t p2);

extern const char* filter_light_leak_get_info(void);
extern void filter_light_leak_apply(int32_t p1, int32_t p2);

extern const char* filter_lith_print_get_info(void);
extern void filter_lith_print_apply(int32_t p1, int32_t p2);

extern const char* filter_marble_get_info(void);
extern void filter_marble_apply(int32_t p1, int32_t p2);

extern const char* filter_maximum_get_info(void);
extern void filter_maximum_apply(int32_t p1, int32_t p2);

extern const char* filter_median_get_info(void);
extern void filter_median_apply(int32_t p1, int32_t p2);

extern const char* filter_minimum_get_info(void);
extern void filter_minimum_apply(int32_t p1, int32_t p2);

extern const char* filter_mirror_get_info(void);
extern void filter_mirror_apply(int32_t p1, int32_t p2);

extern const char* filter_moire_get_info(void);
extern void filter_moire_apply(int32_t p1, int32_t p2);

extern const char* filter_motion_blur_get_info(void);
extern void filter_motion_blur_apply(int32_t p1, int32_t p2);

extern const char* filter_night_vision_get_info(void);
extern void filter_night_vision_apply(int32_t p1, int32_t p2);

extern const char* filter_noise_get_info(void);
extern void filter_noise_apply(int32_t p1, int32_t p2);

extern const char* filter_oil_paint_get_info(void);
extern void filter_oil_paint_apply(int32_t p1, int32_t p2);

extern const char* filter_oxidized_copper_get_info(void);
extern void filter_oxidized_copper_apply(int32_t p1, int32_t p2);

extern const char* filter_pencil_get_info(void);
extern void filter_pencil_apply(int32_t p1, int32_t p2);

extern const char* filter_photocopy_get_info(void);
extern void filter_photocopy_apply(int32_t p1, int32_t p2);

extern const char* filter_pigment_granulation_get_info(void);
extern void filter_pigment_granulation_apply(int32_t p1, int32_t p2);

extern const char* filter_pinch_get_info(void);
extern void filter_pinch_apply(int32_t p1, int32_t p2);

extern const char* filter_pixel_sort_get_info(void);
extern void filter_pixel_sort_apply(int32_t p1, int32_t p2);

extern const char* filter_pixelate_get_info(void);
extern void filter_pixelate_apply(int32_t p1, int32_t p2);

extern const char* filter_posterize_get_info(void);
extern void filter_posterize_apply(int32_t p1, int32_t p2);

extern const char* filter_prism_get_info(void);
extern void filter_prism_apply(int32_t p1, int32_t p2);

extern const char* filter_radial_blur_get_info(void);
extern void filter_radial_blur_apply(int32_t p1, int32_t p2);

extern const char* filter_rain_glass_get_info(void);
extern void filter_rain_glass_apply(int32_t p1, int32_t p2);

extern const char* filter_ripple_get_info(void);
extern void filter_ripple_apply(int32_t p1, int32_t p2);

extern const char* filter_risograph_get_info(void);
extern void filter_risograph_apply(int32_t p1, int32_t p2);

extern const char* filter_rust_get_info(void);
extern void filter_rust_apply(int32_t p1, int32_t p2);

extern const char* filter_saturation_get_info(void);
extern void filter_saturation_apply(int32_t p1, int32_t p2);

extern const char* filter_scanline_get_info(void);
extern void filter_scanline_apply(int32_t p1, int32_t p2);

extern const char* filter_sepia_get_info(void);
extern void filter_sepia_apply(int32_t p1, int32_t p2);

extern const char* filter_shadows_get_info(void);
extern void filter_shadows_apply(int32_t p1, int32_t p2);

extern const char* filter_sharpen_get_info(void);
extern void filter_sharpen_apply(int32_t p1, int32_t p2);

extern const char* filter_slit_scan_get_info(void);
extern void filter_slit_scan_apply(int32_t p1, int32_t p2);

extern const char* filter_solarize_get_info(void);
extern void filter_solarize_apply(int32_t p1, int32_t p2);

extern const char* filter_split_tone_get_info(void);
extern void filter_split_tone_apply(int32_t p1, int32_t p2);

extern const char* filter_stained_glass_get_info(void);
extern void filter_stained_glass_apply(int32_t p1, int32_t p2);

extern const char* filter_swirl_get_info(void);
extern void filter_swirl_apply(int32_t p1, int32_t p2);

extern const char* filter_temperature_get_info(void);
extern void filter_temperature_apply(int32_t p1, int32_t p2);

extern const char* filter_thermal_get_info(void);
extern void filter_thermal_apply(int32_t p1, int32_t p2);

extern const char* filter_threshold_get_info(void);
extern void filter_threshold_apply(int32_t p1, int32_t p2);

extern const char* filter_tilt_shift_get_info(void);
extern void filter_tilt_shift_apply(int32_t p1, int32_t p2);

extern const char* filter_tint_get_info(void);
extern void filter_tint_apply(int32_t p1, int32_t p2);

extern const char* filter_underwater_get_info(void);
extern void filter_underwater_apply(int32_t p1, int32_t p2);

extern const char* filter_unsharp_mask_get_info(void);
extern void filter_unsharp_mask_apply(int32_t p1, int32_t p2);

extern const char* filter_vibrance_get_info(void);
extern void filter_vibrance_apply(int32_t p1, int32_t p2);

extern const char* filter_vignette_get_info(void);
extern void filter_vignette_apply(int32_t p1, int32_t p2);

extern const char* filter_water_foam_get_info(void);
extern void filter_water_foam_apply(int32_t p1, int32_t p2);

extern const char* filter_watercolor_paper_get_info(void);
extern void filter_watercolor_paper_apply(int32_t p1, int32_t p2);

extern const char* filter_wave_get_info(void);
extern void filter_wave_apply(int32_t p1, int32_t p2);

extern const char* filter_weave_get_info(void);
extern void filter_weave_apply(int32_t p1, int32_t p2);

extern const char* filter_white_point_get_info(void);
extern void filter_white_point_apply(int32_t p1, int32_t p2);

extern const char* filter_zoom_blur_get_info(void);
extern void filter_zoom_blur_apply(int32_t p1, int32_t p2);


static const native_brush_t s_brushes[] = {
    {
        "aurora_borealis",
        "Aurora Borealis Curtains",
        "Atmospheric",
        0.0500f,
        8.00f,
        160.00f,
        brush_aurora_borealis_get_info,
        brush_aurora_borealis_init,
        brush_aurora_borealis_set_param,
        brush_aurora_borealis_stroke_begin,
        brush_aurora_borealis_render_dab,
        brush_aurora_borealis_stroke_end
    },
    {
        "ballpoint_pen",
        "Caneta esferográfica",
        "Inking",
        0.0600f,
        0.50f,
        150.00f,
        brush_ballpoint_pen_get_info,
        brush_ballpoint_pen_init,
        brush_ballpoint_pen_set_param,
        brush_ballpoint_pen_stroke_begin,
        brush_ballpoint_pen_render_dab,
        brush_ballpoint_pen_stroke_end,
        brush_ballpoint_pen_set_context
    },
    {
        "bioluminescence_jellyfish",
        "Bioluminescent Medusa",
        "Abyssal Bio",
        0.0600f,
        6.00f,
        140.00f,
        brush_bioluminescence_jellyfish_get_info,
        brush_bioluminescence_jellyfish_init,
        brush_bioluminescence_jellyfish_set_param,
        brush_bioluminescence_jellyfish_stroke_begin,
        brush_bioluminescence_jellyfish_render_dab,
        brush_bioluminescence_jellyfish_stroke_end
    },
    {
        "biomimetic_gecko_setae",
        "Gecko Adhesion Setae",
        "Biomimetics",
        0.0500f,
        6.00f,
        140.00f,
        brush_biomimetic_gecko_setae_get_info,
        brush_biomimetic_gecko_setae_init,
        brush_biomimetic_gecko_setae_set_param,
        brush_biomimetic_gecko_setae_stroke_begin,
        brush_biomimetic_gecko_setae_render_dab,
        brush_biomimetic_gecko_setae_stroke_end
    },
    {
        "blending_stump",
        "Esfuminho",
        "Sketch",
        0.0600f,
        0.50f,
        150.00f,
        brush_blending_stump_get_info,
        brush_blending_stump_init,
        brush_blending_stump_set_param,
        brush_blending_stump_stroke_begin,
        brush_blending_stump_render_dab,
        brush_blending_stump_stroke_end,
        brush_blending_stump_set_context,
        .preview_ink = 1
    },
    {
        "bristle_oil",
        "Bristle Oil Paint",
        "Paint",
        0.0250f,
        4.00f,
        120.00f,
        brush_bristle_oil_get_info,
        brush_bristle_oil_init,
        brush_bristle_oil_set_param,
        brush_bristle_oil_stroke_begin,
        brush_bristle_oil_render_dab,
        brush_bristle_oil_stroke_end
    },
    {
        "calligraphy_cap",
        "Spray caligráfico",
        "Airbrush",
        0.0500f,
        0.50f,
        150.00f,
        brush_calligraphy_cap_get_info,
        brush_calligraphy_cap_init,
        brush_calligraphy_cap_set_param,
        brush_calligraphy_cap_stroke_begin,
        brush_calligraphy_cap_render_dab,
        brush_calligraphy_cap_stroke_end,
        brush_calligraphy_cap_set_context
    },
    {
        "calligraphy_ribbon",
        "Calligraphy Ribbon Nib",
        "Inking",
        0.0400f,
        4.00f,
        100.00f,
        brush_calligraphy_ribbon_get_info,
        brush_calligraphy_ribbon_init,
        brush_calligraphy_ribbon_set_param,
        brush_calligraphy_ribbon_stroke_begin,
        brush_calligraphy_ribbon_render_dab,
        brush_calligraphy_ribbon_stroke_end
    },
    {
        "caustic_water_sunlight",
        "Underwater Sun Caustics",
        "Aquatic",
        0.0500f,
        6.00f,
        150.00f,
        brush_caustic_water_sunlight_get_info,
        brush_caustic_water_sunlight_init,
        brush_caustic_water_sunlight_set_param,
        brush_caustic_water_sunlight_stroke_begin,
        brush_caustic_water_sunlight_render_dab,
        brush_caustic_water_sunlight_stroke_end
    },
    {
        "cellular_automata_brians_brain",
        "Brian's Brain Automaton",
        "Complexity",
        0.0500f,
        6.00f,
        140.00f,
        brush_cellular_automata_brians_brain_get_info,
        brush_cellular_automata_brians_brain_init,
        brush_cellular_automata_brians_brain_set_param,
        brush_cellular_automata_brians_brain_stroke_begin,
        brush_cellular_automata_brians_brain_render_dab,
        brush_cellular_automata_brians_brain_stroke_end
    },
    {
        "charcoal_chalk",
        "Charcoal & Rough Chalk",
        "Sketch",
        0.0500f,
        4.00f,
        120.00f,
        brush_charcoal_chalk_get_info,
        brush_charcoal_chalk_init,
        brush_charcoal_chalk_set_param,
        brush_charcoal_chalk_stroke_begin,
        brush_charcoal_chalk_render_dab,
        brush_charcoal_chalk_stroke_end
    },
    {
        "chisel_marker",
        "Marcador chanfrado a álcool",
        "Paint",
        0.0600f,
        1.00f,
        150.00f,
        brush_chisel_marker_get_info,
        brush_chisel_marker_init,
        brush_chisel_marker_set_param,
        brush_chisel_marker_stroke_begin,
        brush_chisel_marker_render_dab,
        brush_chisel_marker_stroke_end
    },
    {
        "chromatic_holo_warp",
        "Molten Mercury Holograph",
        "Optics & Liquid",
        0.0500f,
        5.00f,
        150.00f,
        brush_chromatic_holo_warp_get_info,
        brush_chromatic_holo_warp_init,
        brush_chromatic_holo_warp_set_param,
        brush_chromatic_holo_warp_stroke_begin,
        brush_chromatic_holo_warp_render_dab,
        brush_chromatic_holo_warp_stroke_end
    },
    {
        "colored_pencil",
        "Layered Colored Pencil",
        "Sketch",
        0.0700f,
        1.00f,
        80.00f,
        brush_colored_pencil_get_info,
        brush_colored_pencil_init,
        brush_colored_pencil_set_param,
        brush_colored_pencil_stroke_begin,
        brush_colored_pencil_render_dab,
        brush_colored_pencil_stroke_end
    },
    {
        "crystal_birefringence_calcite",
        "Calcite Double Refraction",
        "Mineral Optics",
        0.0500f,
        6.00f,
        140.00f,
        brush_crystal_birefringence_calcite_get_info,
        brush_crystal_birefringence_calcite_init,
        brush_crystal_birefringence_calcite_set_param,
        brush_crystal_birefringence_calcite_stroke_begin,
        brush_crystal_birefringence_calcite_render_dab,
        brush_crystal_birefringence_calcite_stroke_end
    },
    {
        "crystal_growth_dendrite",
        "Hexagonal Ice Dendrite",
        "Crystalline",
        0.0600f,
        6.00f,
        140.00f,
        brush_crystal_growth_dendrite_get_info,
        brush_crystal_growth_dendrite_init,
        brush_crystal_growth_dendrite_set_param,
        brush_crystal_growth_dendrite_stroke_begin,
        brush_crystal_growth_dendrite_render_dab,
        brush_crystal_growth_dendrite_stroke_end
    },
    {
        "dip_pen",
        "Flexible Dip Pen",
        "Inking",
        0.0400f,
        1.00f,
        80.00f,
        brush_dip_pen_get_info,
        brush_dip_pen_init,
        brush_dip_pen_set_param,
        brush_dip_pen_stroke_begin,
        brush_dip_pen_render_dab,
        brush_dip_pen_stroke_end
    },
    {
        "double_load",
        "Pincel de carga dupla",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_double_load_get_info,
        brush_double_load_init,
        brush_double_load_set_param,
        brush_double_load_stroke_begin,
        brush_double_load_render_dab,
        brush_double_load_stroke_end,
        brush_double_load_set_context
    },
    {
        "dragon_scale_armor",
        "Dragon Scale Armor",
        "Creature FX",
        0.1400f,
        8.00f,
        160.00f,
        brush_dragon_scale_armor_get_info,
        brush_dragon_scale_armor_init,
        brush_dragon_scale_armor_set_param,
        brush_dragon_scale_armor_stroke_begin,
        brush_dragon_scale_armor_render_dab,
        brush_dragon_scale_armor_stroke_end
    },
    {
        "dry_flat_brush",
        "Dry Bristle Brush",
        "Paint",
        0.0700f,
        2.00f,
        140.00f,
        brush_dry_flat_brush_get_info,
        brush_dry_flat_brush_init,
        brush_dry_flat_brush_set_param,
        brush_dry_flat_brush_stroke_begin,
        brush_dry_flat_brush_render_dab,
        brush_dry_flat_brush_stroke_end
    },
    {
        "dry_marker",
        "Marcador de feltro seco",
        "Paint",
        0.0600f,
        1.00f,
        150.00f,
        brush_dry_marker_get_info,
        brush_dry_marker_init,
        brush_dry_marker_set_param,
        brush_dry_marker_stroke_begin,
        brush_dry_marker_render_dab,
        brush_dry_marker_stroke_end
    },
    {
        "drying_pigment",
        "Drying Pigment",
        "Paint Physics",
        0.1000f,
        2.00f,
        120.00f,
        brush_drying_pigment_get_info,
        brush_drying_pigment_init,
        brush_drying_pigment_set_param,
        brush_drying_pigment_stroke_begin,
        brush_drying_pigment_render_dab,
        brush_drying_pigment_stroke_end
    },
    {
        "electric_discharge_kirlian",
        "Kirlian Corona Bio-Aura",
        "Bio-Electrical",
        0.0500f,
        6.00f,
        140.00f,
        brush_electric_discharge_kirlian_get_info,
        brush_electric_discharge_kirlian_init,
        brush_electric_discharge_kirlian_set_param,
        brush_electric_discharge_kirlian_stroke_begin,
        brush_electric_discharge_kirlian_render_dab,
        brush_electric_discharge_kirlian_stroke_end
    },
    {
        "fat_cap",
        "Spray Fat Cap",
        "Airbrush",
        0.0700f,
        0.50f,
        150.00f,
        brush_fat_cap_get_info,
        brush_fat_cap_init,
        brush_fat_cap_set_param,
        brush_fat_cap_stroke_begin,
        brush_fat_cap_render_dab,
        brush_fat_cap_stroke_end,
        brush_fat_cap_set_context
    },
    {
        "felt_marker",
        "Translucent Chisel Marker",
        "Paint",
        0.0800f,
        2.00f,
        140.00f,
        brush_felt_marker_get_info,
        brush_felt_marker_init,
        brush_felt_marker_set_param,
        brush_felt_marker_stroke_begin,
        brush_felt_marker_render_dab,
        brush_felt_marker_stroke_end
    },
    {
        "ferroelectric_domain_walls",
        "Ferroelectric Domain Walls",
        "Solid State",
        0.0500f,
        6.00f,
        140.00f,
        brush_ferroelectric_domain_walls_get_info,
        brush_ferroelectric_domain_walls_init,
        brush_ferroelectric_domain_walls_set_param,
        brush_ferroelectric_domain_walls_stroke_begin,
        brush_ferroelectric_domain_walls_render_dab,
        brush_ferroelectric_domain_walls_stroke_end
    },
    {
        "ferrofluid_magnetic",
        "Ferrofluid Magnetic Spikes",
        "Magnetic Physics",
        0.0500f,
        6.00f,
        150.00f,
        brush_ferrofluid_magnetic_get_info,
        brush_ferrofluid_magnetic_init,
        brush_ferrofluid_magnetic_set_param,
        brush_ferrofluid_magnetic_stroke_begin,
        brush_ferrofluid_magnetic_render_dab,
        brush_ferrofluid_magnetic_stroke_end
    },
    {
        "fiber_optic_strands",
        "Illuminated Fiber Optics",
        "Optics",
        0.0500f,
        6.00f,
        140.00f,
        brush_fiber_optic_strands_get_info,
        brush_fiber_optic_strands_init,
        brush_fiber_optic_strands_set_param,
        brush_fiber_optic_strands_stroke_begin,
        brush_fiber_optic_strands_render_dab,
        brush_fiber_optic_strands_stroke_end
    },
    {
        "fluid_smoke_swirl",
        "Navier-Stokes Fluid Swirl",
        "Fluid Dynamics",
        0.0500f,
        4.00f,
        140.00f,
        brush_fluid_smoke_swirl_get_info,
        brush_fluid_smoke_swirl_init,
        brush_fluid_smoke_swirl_set_param,
        brush_fluid_smoke_swirl_stroke_begin,
        brush_fluid_smoke_swirl_render_dab,
        brush_fluid_smoke_swirl_stroke_end
    },
    {
        "fountain_pen",
        "Caneta-tinteiro",
        "Inking",
        0.0500f,
        0.50f,
        150.00f,
        brush_fountain_pen_get_info,
        brush_fountain_pen_init,
        brush_fountain_pen_set_param,
        brush_fountain_pen_stroke_begin,
        brush_fountain_pen_render_dab,
        brush_fountain_pen_stroke_end,
        brush_fountain_pen_set_context
    },
    {
        "fractal_lightning",
        "Lichtenberg Lightning Bolt",
        "Physical Simulation",
        0.0800f,
        4.00f,
        120.00f,
        brush_fractal_lightning_get_info,
        brush_fractal_lightning_init,
        brush_fractal_lightning_set_param,
        brush_fractal_lightning_stroke_begin,
        brush_fractal_lightning_render_dab,
        brush_fractal_lightning_stroke_end
    },
    {
        "glitch_datamosh_matrix",
        "Datamosh Glitch Matrix",
        "Digital FX",
        0.0600f,
        8.00f,
        160.00f,
        brush_glitch_datamosh_matrix_get_info,
        brush_glitch_datamosh_matrix_init,
        brush_glitch_datamosh_matrix_set_param,
        brush_glitch_datamosh_matrix_stroke_begin,
        brush_glitch_datamosh_matrix_render_dab,
        brush_glitch_datamosh_matrix_stroke_end
    },
    {
        "gouache_flat",
        "Gouache Flat Brush",
        "Paint",
        0.0700f,
        2.00f,
        140.00f,
        brush_gouache_flat_get_info,
        brush_gouache_flat_init,
        brush_gouache_flat_set_param,
        brush_gouache_flat_stroke_begin,
        brush_gouache_flat_render_dab,
        brush_gouache_flat_stroke_end
    },
    {
        "graphite_grade",
        "Grafite 4H a 8B",
        "Sketch",
        0.0600f,
        0.50f,
        150.00f,
        brush_graphite_grade_get_info,
        brush_graphite_grade_init,
        brush_graphite_grade_set_param,
        brush_graphite_grade_stroke_begin,
        brush_graphite_grade_render_dab,
        brush_graphite_grade_stroke_end,
        brush_graphite_grade_set_context
    },
    {
        "graphite_pencil",
        "Graphite Pencil HB–6B",
        "Sketch",
        0.0700f,
        1.00f,
        80.00f,
        brush_graphite_pencil_get_info,
        brush_graphite_pencil_init,
        brush_graphite_pencil_set_param,
        brush_graphite_pencil_stroke_begin,
        brush_graphite_pencil_render_dab,
        brush_graphite_pencil_stroke_end
    },
    {
        "graphite_side",
        "Lápis deitado",
        "Sketch",
        0.0500f,
        0.50f,
        150.00f,
        brush_graphite_side_get_info,
        brush_graphite_side_init,
        brush_graphite_side_set_param,
        brush_graphite_side_stroke_begin,
        brush_graphite_side_render_dab,
        brush_graphite_side_stroke_end,
        brush_graphite_side_set_context
    },
    {
        "gravitational_lens_einstein",
        "Einstein Gravitational Lens",
        "Relativity",
        0.0500f,
        8.00f,
        160.00f,
        brush_gravitational_lens_einstein_get_info,
        brush_gravitational_lens_einstein_init,
        brush_gravitational_lens_einstein_set_param,
        brush_gravitational_lens_einstein_stroke_begin,
        brush_gravitational_lens_einstein_render_dab,
        brush_gravitational_lens_einstein_stroke_end
    },
    {
        "gravity_drip",
        "Gravity Drip Paint",
        "Paint Physics",
        0.0800f,
        3.00f,
        100.00f,
        brush_gravity_drip_get_info,
        brush_gravity_drip_init,
        brush_gravity_drip_set_param,
        brush_gravity_drip_stroke_begin,
        brush_gravity_drip_render_dab,
        brush_gravity_drip_stroke_end
    },
    {
        "height_relief",
        "Accumulating Height Relief",
        "Impasto",
        0.0600f,
        2.00f,
        120.00f,
        brush_height_relief_get_info,
        brush_height_relief_init,
        brush_height_relief_set_param,
        brush_height_relief_stroke_begin,
        brush_height_relief_render_dab,
        brush_height_relief_stroke_end
    },
    {
        "holographic_interference",
        "Diffraction Rainbow Foil",
        "Optics",
        0.0500f,
        5.00f,
        150.00f,
        brush_holographic_interference_get_info,
        brush_holographic_interference_init,
        brush_holographic_interference_set_param,
        brush_holographic_interference_stroke_begin,
        brush_holographic_interference_render_dab,
        brush_holographic_interference_stroke_end
    },
    {
        "holographic_stereogram",
        "Autostereogram Lenticular",
        "Holography",
        0.0500f,
        6.00f,
        140.00f,
        brush_holographic_stereogram_get_info,
        brush_holographic_stereogram_init,
        brush_holographic_stereogram_set_param,
        brush_holographic_stereogram_stroke_begin,
        brush_holographic_stereogram_render_dab,
        brush_holographic_stereogram_stroke_end
    },
    {
        "impasto_knife",
        "Espátula de pintura",
        "Paint",
        0.0600f,
        0.50f,
        150.00f,
        brush_impasto_knife_get_info,
        brush_impasto_knife_init,
        brush_impasto_knife_set_param,
        brush_impasto_knife_stroke_begin,
        brush_impasto_knife_render_dab,
        brush_impasto_knife_stroke_end,
        brush_impasto_knife_set_context
    },
    {
        "impasto_oil",
        "Óleo com cerdas e relevo",
        "Paint",
        0.0600f,
        0.50f,
        150.00f,
        brush_impasto_oil_get_info,
        brush_impasto_oil_init,
        brush_impasto_oil_set_param,
        brush_impasto_oil_stroke_begin,
        brush_impasto_oil_render_dab,
        brush_impasto_oil_stroke_end,
        brush_impasto_oil_set_context
    },
    {
        "iridescent_soap_bubble",
        "Iridescent Soap Bubbles",
        "Optics",
        0.0600f,
        8.00f,
        160.00f,
        brush_iridescent_soap_bubble_get_info,
        brush_iridescent_soap_bubble_init,
        brush_iridescent_soap_bubble_set_param,
        brush_iridescent_soap_bubble_stroke_begin,
        brush_iridescent_soap_bubble_render_dab,
        brush_iridescent_soap_bubble_stroke_end
    },
    {
        "kneaded_eraser",
        "Borracha limpa-tipos",
        "Sketch",
        0.0800f,
        0.50f,
        150.00f,
        brush_kneaded_eraser_get_info,
        brush_kneaded_eraser_init,
        brush_kneaded_eraser_set_param,
        brush_kneaded_eraser_stroke_begin,
        brush_kneaded_eraser_render_dab,
        brush_kneaded_eraser_stroke_end,
        brush_kneaded_eraser_set_context,
        .preview_ink = 1
    },
    {
        "lichen_symbiosis",
        "Symbiotic Lichen Colony",
        "Botanical",
        0.0500f,
        6.00f,
        150.00f,
        brush_lichen_symbiosis_get_info,
        brush_lichen_symbiosis_init,
        brush_lichen_symbiosis_set_param,
        brush_lichen_symbiosis_stroke_begin,
        brush_lichen_symbiosis_render_dab,
        brush_lichen_symbiosis_stroke_end
    },
    {
        "liquid_mercury_chrome",
        "Molten Liquid Mercury",
        "Fluid Metal",
        0.0500f,
        5.00f,
        140.00f,
        brush_liquid_mercury_chrome_get_info,
        brush_liquid_mercury_chrome_init,
        brush_liquid_mercury_chrome_set_param,
        brush_liquid_mercury_chrome_stroke_begin,
        brush_liquid_mercury_chrome_render_dab,
        brush_liquid_mercury_chrome_stroke_end
    },
    {
        "liquify_warp",
        "Liquify Warp",
        "Distort",
        0.0500f,
        6.00f,
        160.00f,
        brush_liquify_warp_get_info,
        brush_liquify_warp_init,
        brush_liquify_warp_set_param,
        brush_liquify_warp_stroke_begin,
        brush_liquify_warp_render_dab,
        brush_liquify_warp_stroke_end,
        .preview_ink = 1
    },
    {
        "magma_crust_tectonic",
        "Volcanic Magma Fissures",
        "Geology",
        0.0500f,
        6.00f,
        140.00f,
        brush_magma_crust_tectonic_get_info,
        brush_magma_crust_tectonic_init,
        brush_magma_crust_tectonic_set_param,
        brush_magma_crust_tectonic_stroke_begin,
        brush_magma_crust_tectonic_render_dab,
        brush_magma_crust_tectonic_stroke_end
    },
    {
        "magnetohydrodynamic_dynamo",
        "Planetary Geodynamo Plasma",
        "Geophysics",
        0.0500f,
        8.00f,
        160.00f,
        brush_magnetohydrodynamic_dynamo_get_info,
        brush_magnetohydrodynamic_dynamo_init,
        brush_magnetohydrodynamic_dynamo_set_param,
        brush_magnetohydrodynamic_dynamo_stroke_begin,
        brush_magnetohydrodynamic_dynamo_render_dab,
        brush_magnetohydrodynamic_dynamo_stroke_end
    },
    {
        "metamaterial_invisibility",
        "Metamaterial Invisibility Cloak",
        "Metamaterials",
        0.0500f,
        8.00f,
        160.00f,
        brush_metamaterial_invisibility_get_info,
        brush_metamaterial_invisibility_init,
        brush_metamaterial_invisibility_set_param,
        brush_metamaterial_invisibility_stroke_begin,
        brush_metamaterial_invisibility_render_dab,
        brush_metamaterial_invisibility_stroke_end
    },
    {
        "meteor_shower_bolide",
        "Hypersonic Meteor Bolide",
        "Astronomy",
        0.0500f,
        6.00f,
        140.00f,
        brush_meteor_shower_bolide_get_info,
        brush_meteor_shower_bolide_init,
        brush_meteor_shower_bolide_set_param,
        brush_meteor_shower_bolide_stroke_begin,
        brush_meteor_shower_bolide_render_dab,
        brush_meteor_shower_bolide_stroke_end
    },
    {
        "moire_interference_silk",
        "Woven Silk Moiré Waves",
        "Textiles",
        0.0500f,
        6.00f,
        150.00f,
        brush_moire_interference_silk_get_info,
        brush_moire_interference_silk_init,
        brush_moire_interference_silk_set_param,
        brush_moire_interference_silk_stroke_begin,
        brush_moire_interference_silk_render_dab,
        brush_moire_interference_silk_stroke_end
    },
    {
        "mycelium_hyphae",
        "Bioluminescent Mycelium",
        "Living Simulation",
        0.0500f,
        5.00f,
        140.00f,
        brush_mycelium_hyphae_get_info,
        brush_mycelium_hyphae_init,
        brush_mycelium_hyphae_set_param,
        brush_mycelium_hyphae_stroke_begin,
        brush_mycelium_hyphae_render_dab,
        brush_mycelium_hyphae_stroke_end
    },
    {
        "nebula_stellar_birth",
        "Cosmic Stellar Cradle",
        "Cosmic",
        0.0500f,
        8.00f,
        160.00f,
        brush_nebula_stellar_birth_get_info,
        brush_nebula_stellar_birth_init,
        brush_nebula_stellar_birth_set_param,
        brush_nebula_stellar_birth_stroke_begin,
        brush_nebula_stellar_birth_render_dab,
        brush_nebula_stellar_birth_stroke_end
    },
    {
        "neon_cyber_circuit",
        "Cybernetic PCB Traces",
        "Cyberpunk",
        0.0500f,
        6.00f,
        140.00f,
        brush_neon_cyber_circuit_get_info,
        brush_neon_cyber_circuit_init,
        brush_neon_cyber_circuit_set_param,
        brush_neon_cyber_circuit_stroke_begin,
        brush_neon_cyber_circuit_render_dab,
        brush_neon_cyber_circuit_stroke_end
    },
    {
        "neon_glow",
        "Neon Glow & Plasma",
        "Special FX",
        0.0500f,
        4.00f,
        140.00f,
        brush_neon_glow_get_info,
        brush_neon_glow_init,
        brush_neon_glow_set_param,
        brush_neon_glow_stroke_begin,
        brush_neon_glow_render_dab,
        brush_neon_glow_stroke_end
    },
    {
        "origami_kaleido",
        "Poincare Origami Kaleidoscope",
        "Sacred Geometry",
        0.0500f,
        8.00f,
        180.00f,
        brush_origami_kaleido_get_info,
        brush_origami_kaleido_init,
        brush_origami_kaleido_set_param,
        brush_origami_kaleido_stroke_begin,
        brush_origami_kaleido_render_dab,
        brush_origami_kaleido_stroke_end
    },
    {
        "parametric",
        "Paramétrico",
        "Paint",
        0.1000f,
        2.00f,
        120.00f,
        brush_parametric_get_info,
        .render_segment = brush_parametric_render_segment
    },
    {
        "particle_spray",
        "Particle Airbrush Splatter",
        "Airbrush",
        0.0500f,
        8.00f,
        150.00f,
        brush_particle_spray_get_info,
        brush_particle_spray_init,
        brush_particle_spray_set_param,
        brush_particle_spray_stroke_begin,
        brush_particle_spray_render_dab,
        brush_particle_spray_stroke_end
    },
    {
        "peacock_feather_barbules",
        "Peacock Feather Eyespot",
        "Photonic Bio",
        0.0500f,
        8.00f,
        160.00f,
        brush_peacock_feather_barbules_get_info,
        brush_peacock_feather_barbules_init,
        brush_peacock_feather_barbules_set_param,
        brush_peacock_feather_barbules_stroke_begin,
        brush_peacock_feather_barbules_render_dab,
        brush_peacock_feather_barbules_stroke_end
    },
    {
        "pixel_dither",
        "Pixel Dither Shading",
        "Pixel Art",
        0.0500f,
        2.00f,
        80.00f,
        brush_pixel_dither_get_info,
        brush_pixel_dither_init,
        brush_pixel_dither_set_param,
        brush_pixel_dither_stroke_begin,
        brush_pixel_dither_render_dab,
        brush_pixel_dither_stroke_end
    },
    {
        "plasma_ball_arc",
        "Tesla Plasma Globe",
        "Electrical",
        0.0600f,
        6.00f,
        140.00f,
        brush_plasma_ball_arc_get_info,
        brush_plasma_ball_arc_init,
        brush_plasma_ball_arc_set_param,
        brush_plasma_ball_arc_stroke_begin,
        brush_plasma_ball_arc_render_dab,
        brush_plasma_ball_arc_stroke_end
    },
    {
        "poster_marker",
        "Marcador de cartazismo",
        "Paint",
        0.0600f,
        1.00f,
        150.00f,
        brush_poster_marker_get_info,
        brush_poster_marker_init,
        brush_poster_marker_set_param,
        brush_poster_marker_stroke_begin,
        brush_poster_marker_render_dab,
        brush_poster_marker_stroke_end
    },
    {
        "powder_pastel",
        "Pastel seco em pó",
        "Sketch",
        0.0700f,
        0.50f,
        150.00f,
        brush_powder_pastel_get_info,
        brush_powder_pastel_init,
        brush_powder_pastel_set_param,
        brush_powder_pastel_stroke_begin,
        brush_powder_pastel_render_dab,
        brush_powder_pastel_stroke_end,
        brush_powder_pastel_set_context
    },
    {
        "prismatic_refract_kaleidoscope",
        "Specular Mirror Kaleidoscope",
        "Geometric Optics",
        0.0500f,
        8.00f,
        160.00f,
        brush_prismatic_refract_kaleidoscope_get_info,
        brush_prismatic_refract_kaleidoscope_init,
        brush_prismatic_refract_kaleidoscope_set_param,
        brush_prismatic_refract_kaleidoscope_stroke_begin,
        brush_prismatic_refract_kaleidoscope_render_dab,
        brush_prismatic_refract_kaleidoscope_stroke_end
    },
    {
        "quantum_chroma_tunnel",
        "Quantum Event Horizon Lensing",
        "Astrophysics VFX",
        0.0500f,
        6.00f,
        160.00f,
        brush_quantum_chroma_tunnel_get_info,
        brush_quantum_chroma_tunnel_init,
        brush_quantum_chroma_tunnel_set_param,
        brush_quantum_chroma_tunnel_stroke_begin,
        brush_quantum_chroma_tunnel_render_dab,
        brush_quantum_chroma_tunnel_stroke_end
    },
    {
        "quantum_probability_cloud",
        "Quantum Probability Orbital",
        "Quantum Physics",
        0.0500f,
        6.00f,
        150.00f,
        brush_quantum_probability_cloud_get_info,
        brush_quantum_probability_cloud_init,
        brush_quantum_probability_cloud_set_param,
        brush_quantum_probability_cloud_stroke_begin,
        brush_quantum_probability_cloud_render_dab,
        brush_quantum_probability_cloud_stroke_end
    },
    {
        "radioactive_cloud_chamber",
        "Wilson Cloud Chamber",
        "Nuclear Physics",
        0.0500f,
        8.00f,
        160.00f,
        brush_radioactive_cloud_chamber_get_info,
        brush_radioactive_cloud_chamber_init,
        brush_radioactive_cloud_chamber_set_param,
        brush_radioactive_cloud_chamber_stroke_begin,
        brush_radioactive_cloud_chamber_render_dab,
        brush_radioactive_cloud_chamber_stroke_end
    },
    {
        "reaction_diffusion",
        "Turing Reaction-Diffusion",
        "Organic Simulation",
        0.0500f,
        6.00f,
        160.00f,
        brush_reaction_diffusion_get_info,
        brush_reaction_diffusion_init,
        brush_reaction_diffusion_set_param,
        brush_reaction_diffusion_stroke_begin,
        brush_reaction_diffusion_render_dab,
        brush_reaction_diffusion_stroke_end
    },
    {
        "rollerball_pen",
        "Caneta rollerball",
        "Inking",
        0.0600f,
        0.50f,
        150.00f,
        brush_rollerball_pen_get_info,
        brush_rollerball_pen_init,
        brush_rollerball_pen_set_param,
        brush_rollerball_pen_stroke_begin,
        brush_rollerball_pen_render_dab,
        brush_rollerball_pen_stroke_end,
        brush_rollerball_pen_set_context
    },
    {
        "sand_dune_ripples",
        "Desert Sand Dune Ripples",
        "Sedimentary",
        0.0500f,
        8.00f,
        160.00f,
        brush_sand_dune_ripples_get_info,
        brush_sand_dune_ripples_init,
        brush_sand_dune_ripples_set_param,
        brush_sand_dune_ripples_stroke_begin,
        brush_sand_dune_ripples_render_dab,
        brush_sand_dune_ripples_stroke_end
    },
    {
        "sand_sim",
        "Falling Sand Physics",
        "Special FX",
        0.0500f,
        6.00f,
        100.00f,
        brush_sand_sim_get_info,
        brush_sand_sim_init,
        brush_sand_sim_set_param,
        brush_sand_sim_stroke_begin,
        brush_sand_sim_render_dab,
        brush_sand_sim_stroke_end
    },
    {
        "sign_painter",
        "Pincel de letrista",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_sign_painter_get_info,
        brush_sign_painter_init,
        brush_sign_painter_set_param,
        brush_sign_painter_stroke_begin,
        brush_sign_painter_render_dab,
        brush_sign_painter_stroke_end,
        brush_sign_painter_set_context
    },
    {
        "skinny_cap",
        "Spray Skinny Cap",
        "Airbrush",
        0.0500f,
        0.50f,
        150.00f,
        brush_skinny_cap_get_info,
        brush_skinny_cap_init,
        brush_skinny_cap_set_param,
        brush_skinny_cap_stroke_begin,
        brush_skinny_cap_render_dab,
        brush_skinny_cap_stroke_end,
        brush_skinny_cap_set_context
    },
    {
        "slime_mold_physarum",
        "Physarum Slime Bio-Network",
        "Bio-Simulation",
        0.0500f,
        6.00f,
        130.00f,
        brush_slime_mold_physarum_get_info,
        brush_slime_mold_physarum_init,
        brush_slime_mold_physarum_set_param,
        brush_slime_mold_physarum_stroke_begin,
        brush_slime_mold_physarum_render_dab,
        brush_slime_mold_physarum_stroke_end
    },
    {
        "smoke_ring_vortex",
        "Toroidal Vortex Smoke Ring",
        "Fluid Dynamics",
        0.4800f,
        8.00f,
        160.00f,
        brush_smoke_ring_vortex_get_info,
        brush_smoke_ring_vortex_init,
        brush_smoke_ring_vortex_set_param,
        brush_smoke_ring_vortex_stroke_begin,
        brush_smoke_ring_vortex_render_dab,
        brush_smoke_ring_vortex_stroke_end
    },
    {
        "soft_pastel",
        "Soft Pastel Stick",
        "Sketch",
        0.0800f,
        2.00f,
        120.00f,
        brush_soft_pastel_get_info,
        brush_soft_pastel_init,
        brush_soft_pastel_set_param,
        brush_soft_pastel_stroke_begin,
        brush_soft_pastel_render_dab,
        brush_soft_pastel_stroke_end
    },
    {
        "solar_flare_prominence",
        "Solar Coronal Prominence",
        "Heliophysics",
        0.0500f,
        8.00f,
        160.00f,
        brush_solar_flare_prominence_get_info,
        brush_solar_flare_prominence_init,
        brush_solar_flare_prominence_set_param,
        brush_solar_flare_prominence_stroke_begin,
        brush_solar_flare_prominence_render_dab,
        brush_solar_flare_prominence_stroke_end
    },
    {
        "sonoluminescence_bubble",
        "Sonoluminescence Flash",
        "Acousto-Optics",
        0.0500f,
        6.00f,
        140.00f,
        brush_sonoluminescence_bubble_get_info,
        brush_sonoluminescence_bubble_init,
        brush_sonoluminescence_bubble_set_param,
        brush_sonoluminescence_bubble_stroke_begin,
        brush_sonoluminescence_bubble_render_dab,
        brush_sonoluminescence_bubble_stroke_end
    },
    {
        "soundwave_cymatics",
        "Chladni Acoustic Cymatics",
        "Acoustics",
        0.4800f,
        6.00f,
        150.00f,
        brush_soundwave_cymatics_get_info,
        brush_soundwave_cymatics_init,
        brush_soundwave_cymatics_set_param,
        brush_soundwave_cymatics_stroke_begin,
        brush_soundwave_cymatics_render_dab,
        brush_soundwave_cymatics_stroke_end
    },
    {
        "studio_airbrush",
        "Aerógrafo profissional",
        "Airbrush",
        0.0400f,
        0.50f,
        150.00f,
        brush_studio_airbrush_get_info,
        brush_studio_airbrush_init,
        brush_studio_airbrush_set_param,
        brush_studio_airbrush_stroke_begin,
        brush_studio_airbrush_render_dab,
        brush_studio_airbrush_stroke_end,
        brush_studio_airbrush_set_context
    },
    {
        "sumi_ink",
        "Sumi-e de cerdas",
        "Inking",
        0.0400f,
        0.50f,
        150.00f,
        brush_sumi_ink_get_info,
        brush_sumi_ink_init,
        brush_sumi_ink_set_param,
        brush_sumi_ink_stroke_begin,
        brush_sumi_ink_render_dab,
        brush_sumi_ink_stroke_end,
        brush_sumi_ink_set_context
    },
    {
        "superfluid_helium_vortices",
        "Superfluid Quantum Vortices",
        "Quantum Fluid",
        0.0500f,
        6.00f,
        140.00f,
        brush_superfluid_helium_vortices_get_info,
        brush_superfluid_helium_vortices_init,
        brush_superfluid_helium_vortices_set_param,
        brush_superfluid_helium_vortices_stroke_begin,
        brush_superfluid_helium_vortices_render_dab,
        brush_superfluid_helium_vortices_stroke_end
    },
    {
        "supernova_shockwave",
        "Supernova Shockwave",
        "Astrophysics",
        0.0600f,
        8.00f,
        160.00f,
        brush_supernova_shockwave_get_info,
        brush_supernova_shockwave_init,
        brush_supernova_shockwave_set_param,
        brush_supernova_shockwave_stroke_begin,
        brush_supernova_shockwave_render_dab,
        brush_supernova_shockwave_stroke_end
    },
    {
        "thermal_pyro",
        "Blackbody Pyro Heat",
        "Thermodynamics",
        0.0500f,
        5.00f,
        150.00f,
        brush_thermal_pyro_get_info,
        brush_thermal_pyro_init,
        brush_thermal_pyro_set_param,
        brush_thermal_pyro_stroke_begin,
        brush_thermal_pyro_render_dab,
        brush_thermal_pyro_stroke_end
    },
    {
        "topographic_contour_isolines",
        "Topographic Contour Isolines",
        "Cartography",
        0.0500f,
        8.00f,
        160.00f,
        brush_topographic_contour_isolines_get_info,
        brush_topographic_contour_isolines_init,
        brush_topographic_contour_isolines_set_param,
        brush_topographic_contour_isolines_stroke_begin,
        brush_topographic_contour_isolines_render_dab,
        brush_topographic_contour_isolines_stroke_end
    },
    {
        "voronoi_mosaic",
        "Voronoi Crystal Stained Glass",
        "Cellular Geometry",
        0.0600f,
        8.00f,
        160.00f,
        brush_voronoi_mosaic_get_info,
        brush_voronoi_mosaic_init,
        brush_voronoi_mosaic_set_param,
        brush_voronoi_mosaic_stroke_begin,
        brush_voronoi_mosaic_render_dab,
        brush_voronoi_mosaic_stroke_end
    },
    {
        "watercolor_bleed",
        "Watercolor Bleed Wash",
        "Watercolor",
        0.0500f,
        6.00f,
        160.00f,
        brush_watercolor_bleed_get_info,
        brush_watercolor_bleed_init,
        brush_watercolor_bleed_set_param,
        brush_watercolor_bleed_stroke_begin,
        brush_watercolor_bleed_render_dab,
        brush_watercolor_bleed_stroke_end
    },
    {
        "wax_crayon",
        "Wax Crayon",
        "Sketch",
        0.0800f,
        2.00f,
        100.00f,
        brush_wax_crayon_get_info,
        brush_wax_crayon_init,
        brush_wax_crayon_set_param,
        brush_wax_crayon_stroke_begin,
        brush_wax_crayon_render_dab,
        brush_wax_crayon_stroke_end
    },
    {
        "worn_crayon",
        "Giz de cera com desgaste",
        "Sketch",
        0.0600f,
        0.50f,
        150.00f,
        brush_worn_crayon_get_info,
        brush_worn_crayon_init,
        brush_worn_crayon_set_param,
        brush_worn_crayon_stroke_begin,
        brush_worn_crayon_render_dab,
        brush_worn_crayon_stroke_end,
        brush_worn_crayon_set_context
    },
    {
        "xray_radiography_bone",
        "Skeletal X-Ray Radiography",
        "Medical FX",
        0.0500f,
        6.00f,
        140.00f,
        brush_xray_radiography_bone_get_info,
        brush_xray_radiography_bone_init,
        brush_xray_radiography_bone_set_param,
        brush_xray_radiography_bone_stroke_begin,
        brush_xray_radiography_bone_render_dab,
        brush_xray_radiography_bone_stroke_end
    },
    {
        "rigger",
        "Rigger · filete longo",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_rigger_get_info,
        brush_rigger_init,
        brush_rigger_set_param,
        brush_rigger_stroke_begin,
        brush_rigger_render_dab,
        brush_rigger_stroke_end,
        brush_rigger_set_context
    },
    {
        "filbert",
        "Língua de gato · Filbert",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_filbert_get_info,
        brush_filbert_init,
        brush_filbert_set_param,
        brush_filbert_stroke_begin,
        brush_filbert_render_dab,
        brush_filbert_stroke_end,
        brush_filbert_set_context
    },
    {
        "natural_fan",
        "Leque natural",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_natural_fan_get_info,
        brush_natural_fan_init,
        brush_natural_fan_set_param,
        brush_natural_fan_stroke_begin,
        brush_natural_fan_render_dab,
        brush_natural_fan_stroke_end,
        brush_natural_fan_set_context
    },
    {
        "worn_flat",
        "Trincha desgastada",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_worn_flat_get_info,
        brush_worn_flat_init,
        brush_worn_flat_set_param,
        brush_worn_flat_stroke_begin,
        brush_worn_flat_render_dab,
        brush_worn_flat_stroke_end,
        brush_worn_flat_set_context
    },
    {
        "pinstriping",
        "Pinstriping · espada",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_pinstriping_get_info,
        brush_pinstriping_init,
        brush_pinstriping_set_param,
        brush_pinstriping_stroke_begin,
        brush_pinstriping_render_dab,
        brush_pinstriping_stroke_end,
        brush_pinstriping_set_context
    },
    {
        "rake_brush",
        "Pincel pente",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_rake_brush_get_info,
        brush_rake_brush_init,
        brush_rake_brush_set_param,
        brush_rake_brush_stroke_begin,
        brush_rake_brush_render_dab,
        brush_rake_brush_stroke_end,
        brush_rake_brush_set_context
    },
    {
        "mop_brush",
        "Mop · ponta macia",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_mop_brush_get_info,
        brush_mop_brush_init,
        brush_mop_brush_set_param,
        brush_mop_brush_stroke_begin,
        brush_mop_brush_render_dab,
        brush_mop_brush_stroke_end,
        brush_mop_brush_set_context
    },
    {
        "splatter_brush",
        "Escova de respingos",
        "Paint",
        0.2400f,
        0.50f,
        150.00f,
        brush_splatter_brush_get_info,
        brush_splatter_brush_init,
        brush_splatter_brush_set_param,
        brush_splatter_brush_stroke_begin,
        brush_splatter_brush_render_dab,
        brush_splatter_brush_stroke_end,
        brush_splatter_brush_set_context
    },
    {
        "silverpoint",
        "Ponta de prata",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        brush_silverpoint_get_info,
        brush_silverpoint_init,
        brush_silverpoint_set_param,
        brush_silverpoint_stroke_begin,
        brush_silverpoint_render_dab,
        brush_silverpoint_stroke_end,
        brush_silverpoint_set_context
    },
    {
        "technical_pen",
        "Caneta técnica capilar",
        "Paint",
        0.0700f,
        0.50f,
        150.00f,
        brush_technical_pen_get_info,
        brush_technical_pen_init,
        brush_technical_pen_set_param,
        brush_technical_pen_stroke_begin,
        brush_technical_pen_render_dab,
        brush_technical_pen_stroke_end,
        brush_technical_pen_set_context
    },
    {
        "sea_sponge",
        "Esponja natural",
        "Paint",
        0.2200f,
        0.50f,
        150.00f,
        brush_sea_sponge_get_info,
        brush_sea_sponge_init,
        brush_sea_sponge_set_param,
        brush_sea_sponge_stroke_begin,
        brush_sea_sponge_render_dab,
        brush_sea_sponge_stroke_end,
        brush_sea_sponge_set_context
    },
    {
        "screen_squeegee",
        "Rodo de serigrafia",
        "Paint",
        0.0600f,
        0.50f,
        150.00f,
        brush_screen_squeegee_get_info,
        brush_screen_squeegee_init,
        brush_screen_squeegee_set_param,
        brush_screen_squeegee_stroke_begin,
        brush_screen_squeegee_render_dab,
        brush_screen_squeegee_stroke_end,
        brush_screen_squeegee_set_context
    },
    {
        "oil_stick",
        "Bastão de tinta oleosa",
        "Paint",
        0.0700f,
        0.50f,
        150.00f,
        brush_oil_stick_get_info,
        brush_oil_stick_init,
        brush_oil_stick_set_param,
        brush_oil_stick_stroke_begin,
        brush_oil_stick_render_dab,
        brush_oil_stick_stroke_end,
        brush_oil_stick_set_context
    },
    {
        "pigment_putty",
        "Massa pigmentada",
        "Paint",
        0.0800f,
        0.50f,
        150.00f,
        brush_pigment_putty_get_info,
        brush_pigment_putty_init,
        brush_pigment_putty_set_param,
        brush_pigment_putty_stroke_begin,
        brush_pigment_putty_render_dab,
        brush_pigment_putty_stroke_end,
        brush_pigment_putty_set_context
    },
};

static const native_filter_t s_filters[] = {
    {
        "anamorphic",
        "Flare anamórfico",
        filter_anamorphic_get_info,
        filter_anamorphic_apply
    },
    {
        "bilateral",
        "Suavização bilateral",
        filter_bilateral_get_info,
        filter_bilateral_apply
    },
    {
        "black_point",
        "Ponto preto",
        filter_black_point_get_info,
        filter_black_point_apply
    },
    {
        "bleach_bypass",
        "Bleach bypass",
        filter_bleach_bypass_get_info,
        filter_bleach_bypass_apply
    },
    {
        "bloom",
        "Bloom Glow",
        filter_bloom_get_info,
        filter_bloom_apply
    },
    {
        "blur",
        "Blur",
        filter_blur_get_info,
        filter_blur_apply
    },
    {
        "brightness",
        "Brightness",
        filter_brightness_get_info,
        filter_brightness_apply
    },
    {
        "brushed_metal",
        "Metal escovado",
        filter_brushed_metal_get_info,
        filter_brushed_metal_apply
    },
    {
        "channel_mixer",
        "Misturar canais",
        filter_channel_mixer_get_info,
        filter_channel_mixer_apply
    },
    {
        "chromatic",
        "Chromatic Aberration",
        filter_chromatic_get_info,
        filter_chromatic_apply
    },
    {
        "cmyk_print",
        "Impressão CMYK",
        filter_cmyk_print_get_info,
        filter_cmyk_print_apply
    },
    {
        "color_balance",
        "Balanço de cores",
        filter_color_balance_get_info,
        filter_color_balance_apply
    },
    {
        "colorize",
        "Colorizar",
        filter_colorize_get_info,
        filter_colorize_apply
    },
    {
        "contour_map",
        "Mapa de altitude",
        filter_contour_map_get_info,
        filter_contour_map_apply
    },
    {
        "contrast",
        "Contrast",
        filter_contrast_get_info,
        filter_contrast_apply
    },
    {
        "crackle",
        "Craquelado",
        filter_crackle_get_info,
        filter_crackle_apply
    },
    {
        "cross_process",
        "Processo cruzado",
        filter_cross_process_get_info,
        filter_cross_process_apply
    },
    {
        "crosshatch",
        "Hachura cruzada",
        filter_crosshatch_get_info,
        filter_crosshatch_apply
    },
    {
        "cyanotype",
        "Cianotipia",
        filter_cyanotype_get_info,
        filter_cyanotype_apply
    },
    {
        "diffraction_star",
        "Estrelas de difração",
        filter_diffraction_star_get_info,
        filter_diffraction_star_apply
    },
    {
        "dither",
        "Dither",
        filter_dither_get_info,
        filter_dither_apply
    },
    {
        "duotone",
        "Duotone Gradient",
        filter_duotone_get_info,
        filter_duotone_apply
    },
    {
        "edge",
        "Edge Detect",
        filter_edge_get_info,
        filter_edge_apply
    },
    {
        "emboss",
        "3D Emboss",
        filter_emboss_get_info,
        filter_emboss_apply
    },
    {
        "engraving",
        "Gravura",
        filter_engraving_get_info,
        filter_engraving_apply
    },
    {
        "exposure",
        "Exposição",
        filter_exposure_get_info,
        filter_exposure_apply
    },
    {
        "fade",
        "Desbotar",
        filter_fade_get_info,
        filter_fade_apply
    },
    {
        "film_grain",
        "Grão de película",
        filter_film_grain_get_info,
        filter_film_grain_apply
    },
    {
        "fisheye",
        "Fisheye Lens",
        filter_fisheye_get_info,
        filter_fisheye_apply
    },
    {
        "fog",
        "Névoa atmosférica",
        filter_fog_get_info,
        filter_fog_apply
    },
    {
        "frosted_glass",
        "Frosted Glass",
        filter_frosted_glass_get_info,
        filter_frosted_glass_apply
    },
    {
        "gamma",
        "Gama",
        filter_gamma_get_info,
        filter_gamma_apply
    },
    {
        "glitch",
        "VHS Glitch",
        filter_glitch_get_info,
        filter_glitch_apply
    },
    {
        "grayscale",
        "Grayscale",
        filter_grayscale_get_info,
        filter_grayscale_apply
    },
    {
        "halation",
        "Halation de filme",
        filter_halation_get_info,
        filter_halation_apply
    },
    {
        "halftone_dot",
        "Halftone Screen Dots",
        filter_halftone_dot_get_info,
        filter_halftone_dot_apply
    },
    {
        "high_pass",
        "Passa-altas",
        filter_high_pass_get_info,
        filter_high_pass_apply
    },
    {
        "highlights",
        "Altas luzes",
        filter_highlights_get_info,
        filter_highlights_apply
    },
    {
        "impasto_lighting",
        "Luz sobre impasto",
        filter_impasto_lighting_get_info,
        filter_impasto_lighting_apply
    },
    {
        "ink_bleed",
        "Tinta que sangra",
        filter_ink_bleed_get_info,
        filter_ink_bleed_apply
    },
    {
        "invert",
        "Invert",
        filter_invert_get_info,
        filter_invert_apply
    },
    {
        "iridescence",
        "Filme iridescente",
        filter_iridescence_get_info,
        filter_iridescence_apply
    },
    {
        "kaleidoscope",
        "Kaleidoscope Lens",
        filter_kaleidoscope_get_info,
        filter_kaleidoscope_apply
    },
    {
        "kuwahara",
        "Oil Painting (Kuwahara)",
        filter_kuwahara_get_info,
        filter_kuwahara_apply
    },
    {
        "lens_flare",
        "Flare com fantasmas",
        filter_lens_flare_get_info,
        filter_lens_flare_apply
    },
    {
        "lenticular",
        "Lente lenticular",
        filter_lenticular_get_info,
        filter_lenticular_apply
    },
    {
        "light_leak",
        "Vazamento de luz",
        filter_light_leak_get_info,
        filter_light_leak_apply
    },
    {
        "lith_print",
        "Revelação lith",
        filter_lith_print_get_info,
        filter_lith_print_apply
    },
    {
        "marble",
        "Veios de mármore",
        filter_marble_get_info,
        filter_marble_apply
    },
    {
        "maximum",
        "Máximo (clarear)",
        filter_maximum_get_info,
        filter_maximum_apply
    },
    {
        "median",
        "Mediana",
        filter_median_get_info,
        filter_median_apply
    },
    {
        "minimum",
        "Mínimo (escurecer)",
        filter_minimum_get_info,
        filter_minimum_apply
    },
    {
        "mirror",
        "Espelho simétrico",
        filter_mirror_get_info,
        filter_mirror_apply
    },
    {
        "moire",
        "Interferência moiré",
        filter_moire_get_info,
        filter_moire_apply
    },
    {
        "motion_blur",
        "Desfoque de movimento",
        filter_motion_blur_get_info,
        filter_motion_blur_apply
    },
    {
        "night_vision",
        "Visão noturna",
        filter_night_vision_get_info,
        filter_night_vision_apply
    },
    {
        "noise",
        "Noise",
        filter_noise_get_info,
        filter_noise_apply
    },
    {
        "oil_paint",
        "Pintura a óleo",
        filter_oil_paint_get_info,
        filter_oil_paint_apply
    },
    {
        "oxidized_copper",
        "Cobre oxidado",
        filter_oxidized_copper_get_info,
        filter_oxidized_copper_apply
    },
    {
        "pencil",
        "Desenho a lápis",
        filter_pencil_get_info,
        filter_pencil_apply
    },
    {
        "photocopy",
        "Fotocópia de toner",
        filter_photocopy_get_info,
        filter_photocopy_apply
    },
    {
        "pigment_granulation",
        "Granulação de pigmento",
        filter_pigment_granulation_get_info,
        filter_pigment_granulation_apply
    },
    {
        "pinch",
        "Pinçar / inflar",
        filter_pinch_get_info,
        filter_pinch_apply
    },
    {
        "pixel_sort",
        "Pixel sorting",
        filter_pixel_sort_get_info,
        filter_pixel_sort_apply
    },
    {
        "pixelate",
        "Pixelate",
        filter_pixelate_get_info,
        filter_pixelate_apply
    },
    {
        "posterize",
        "Posterizar",
        filter_posterize_get_info,
        filter_posterize_apply
    },
    {
        "prism",
        "Refração prismática",
        filter_prism_get_info,
        filter_prism_apply
    },
    {
        "radial_blur",
        "Desfoque de rotação",
        filter_radial_blur_get_info,
        filter_radial_blur_apply
    },
    {
        "rain_glass",
        "Vidro com gotas",
        filter_rain_glass_get_info,
        filter_rain_glass_apply
    },
    {
        "ripple",
        "Water Ripple Lens",
        filter_ripple_get_info,
        filter_ripple_apply
    },
    {
        "risograph",
        "Risografia de duas tintas",
        filter_risograph_get_info,
        filter_risograph_apply
    },
    {
        "rust",
        "Ferrugem",
        filter_rust_get_info,
        filter_rust_apply
    },
    {
        "saturation",
        "Saturação",
        filter_saturation_get_info,
        filter_saturation_apply
    },
    {
        "scanline",
        "CRT Scanlines",
        filter_scanline_get_info,
        filter_scanline_apply
    },
    {
        "sepia",
        "Sepia",
        filter_sepia_get_info,
        filter_sepia_apply
    },
    {
        "shadows",
        "Sombras",
        filter_shadows_get_info,
        filter_shadows_apply
    },
    {
        "sharpen",
        "Sharpen (Unsharp Mask)",
        filter_sharpen_get_info,
        filter_sharpen_apply
    },
    {
        "slit_scan",
        "Slit-scan em faixas",
        filter_slit_scan_get_info,
        filter_slit_scan_apply
    },
    {
        "solarize",
        "Solarize (Sabattier)",
        filter_solarize_get_info,
        filter_solarize_apply
    },
    {
        "split_tone",
        "Tonalização dividida",
        filter_split_tone_get_info,
        filter_split_tone_apply
    },
    {
        "stained_glass",
        "Vitral de vidro",
        filter_stained_glass_get_info,
        filter_stained_glass_apply
    },
    {
        "swirl",
        "Swirl Vortex",
        filter_swirl_get_info,
        filter_swirl_apply
    },
    {
        "temperature",
        "Temperatura",
        filter_temperature_get_info,
        filter_temperature_apply
    },
    {
        "thermal",
        "Thermal Vision",
        filter_thermal_get_info,
        filter_thermal_apply
    },
    {
        "threshold",
        "Threshold",
        filter_threshold_get_info,
        filter_threshold_apply
    },
    {
        "tilt_shift",
        "Miniatura (tilt-shift)",
        filter_tilt_shift_get_info,
        filter_tilt_shift_apply
    },
    {
        "tint",
        "Matiz verde/magenta",
        filter_tint_get_info,
        filter_tint_apply
    },
    {
        "underwater",
        "Submerso",
        filter_underwater_get_info,
        filter_underwater_apply
    },
    {
        "unsharp_mask",
        "Máscara de nitidez",
        filter_unsharp_mask_get_info,
        filter_unsharp_mask_apply
    },
    {
        "vibrance",
        "Vibração",
        filter_vibrance_get_info,
        filter_vibrance_apply
    },
    {
        "vignette",
        "Vignette Lens",
        filter_vignette_get_info,
        filter_vignette_apply
    },
    {
        "water_foam",
        "Water & Shore Foam",
        filter_water_foam_get_info,
        filter_water_foam_apply
    },
    {
        "watercolor_paper",
        "Papel aquarela",
        filter_watercolor_paper_get_info,
        filter_watercolor_paper_apply
    },
    {
        "wave",
        "Ondas XY",
        filter_wave_get_info,
        filter_wave_apply
    },
    {
        "weave",
        "Trama de tecido",
        filter_weave_get_info,
        filter_weave_apply
    },
    {
        "white_point",
        "Ponto branco",
        filter_white_point_get_info,
        filter_white_point_apply
    },
    {
        "zoom_blur",
        "Desfoque de zoom",
        filter_zoom_blur_get_info,
        filter_zoom_blur_apply
    },
};

int native_get_brush_count(void) {
    return (int)(sizeof(s_brushes) / sizeof(s_brushes[0]));
}

const native_brush_t *native_get_brush(int idx) {
    if (idx < 0 || idx >= native_get_brush_count()) return 0;
    return &s_brushes[idx];
}

const native_brush_t *native_find_brush(const char *id) {
    if (!id) return 0;
    for (int i = 0; i < native_get_brush_count(); i++) {
        if (strcmp(s_brushes[i].id, id) == 0) return &s_brushes[i];
    }
    return 0;
}

int native_get_filter_count(void) {
    return (int)(sizeof(s_filters) / sizeof(s_filters[0]));
}

const native_filter_t *native_get_filter(int idx) {
    if (idx < 0 || idx >= native_get_filter_count()) return 0;
    return &s_filters[idx];
}

const native_filter_t *native_find_filter(const char *id) {
    if (!id) return 0;
    for (int i = 0; i < native_get_filter_count(); i++) {
        if (strcmp(s_filters[i].id, id) == 0) return &s_filters[i];
    }
    return 0;
}

// Forward declarations for brushes

extern const char* trajectory_brush_aurora_borealis_get_info(void);
extern void trajectory_brush_aurora_borealis_init(int32_t w, int32_t h);
extern void trajectory_brush_aurora_borealis_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_aurora_borealis_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_aurora_borealis_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_aurora_borealis_stroke_end(void);

extern const char* trajectory_brush_ballpoint_pen_get_info(void);
extern void trajectory_brush_ballpoint_pen_init(int32_t w, int32_t h);
extern void trajectory_brush_ballpoint_pen_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_ballpoint_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_ballpoint_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_ballpoint_pen_stroke_end(void);
extern void trajectory_brush_ballpoint_pen_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_bioluminescence_jellyfish_get_info(void);
extern void trajectory_brush_bioluminescence_jellyfish_init(int32_t w, int32_t h);
extern void trajectory_brush_bioluminescence_jellyfish_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_bioluminescence_jellyfish_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_bioluminescence_jellyfish_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_bioluminescence_jellyfish_stroke_end(void);

extern const char* trajectory_brush_biomimetic_gecko_setae_get_info(void);
extern void trajectory_brush_biomimetic_gecko_setae_init(int32_t w, int32_t h);
extern void trajectory_brush_biomimetic_gecko_setae_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_biomimetic_gecko_setae_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_biomimetic_gecko_setae_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_biomimetic_gecko_setae_stroke_end(void);

extern const char* trajectory_brush_blending_stump_get_info(void);
extern void trajectory_brush_blending_stump_init(int32_t w, int32_t h);
extern void trajectory_brush_blending_stump_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_blending_stump_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_blending_stump_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_blending_stump_stroke_end(void);
extern void trajectory_brush_blending_stump_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_bristle_oil_get_info(void);
extern void trajectory_brush_bristle_oil_init(int32_t w, int32_t h);
extern void trajectory_brush_bristle_oil_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_bristle_oil_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_bristle_oil_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_bristle_oil_stroke_end(void);

extern const char* trajectory_brush_calligraphy_cap_get_info(void);
extern void trajectory_brush_calligraphy_cap_init(int32_t w, int32_t h);
extern void trajectory_brush_calligraphy_cap_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_calligraphy_cap_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_calligraphy_cap_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_calligraphy_cap_stroke_end(void);
extern void trajectory_brush_calligraphy_cap_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_calligraphy_ribbon_get_info(void);
extern void trajectory_brush_calligraphy_ribbon_init(int32_t w, int32_t h);
extern void trajectory_brush_calligraphy_ribbon_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_calligraphy_ribbon_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_calligraphy_ribbon_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_calligraphy_ribbon_stroke_end(void);

extern const char* trajectory_brush_caustic_water_sunlight_get_info(void);
extern void trajectory_brush_caustic_water_sunlight_init(int32_t w, int32_t h);
extern void trajectory_brush_caustic_water_sunlight_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_caustic_water_sunlight_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_caustic_water_sunlight_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_caustic_water_sunlight_stroke_end(void);

extern const char* trajectory_brush_cellular_automata_brians_brain_get_info(void);
extern void trajectory_brush_cellular_automata_brians_brain_init(int32_t w, int32_t h);
extern void trajectory_brush_cellular_automata_brians_brain_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_cellular_automata_brians_brain_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_cellular_automata_brians_brain_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_cellular_automata_brians_brain_stroke_end(void);

extern const char* trajectory_brush_charcoal_chalk_get_info(void);
extern void trajectory_brush_charcoal_chalk_init(int32_t w, int32_t h);
extern void trajectory_brush_charcoal_chalk_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_charcoal_chalk_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_charcoal_chalk_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_charcoal_chalk_stroke_end(void);

extern const char* trajectory_brush_chisel_marker_get_info(void);
extern void trajectory_brush_chisel_marker_init(int32_t w, int32_t h);
extern void trajectory_brush_chisel_marker_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_chisel_marker_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_chisel_marker_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_chisel_marker_stroke_end(void);

extern const char* trajectory_brush_chromatic_holo_warp_get_info(void);
extern void trajectory_brush_chromatic_holo_warp_init(int32_t w, int32_t h);
extern void trajectory_brush_chromatic_holo_warp_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_chromatic_holo_warp_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_chromatic_holo_warp_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_chromatic_holo_warp_stroke_end(void);

extern const char* trajectory_brush_colored_pencil_get_info(void);
extern void trajectory_brush_colored_pencil_init(int32_t w, int32_t h);
extern void trajectory_brush_colored_pencil_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_colored_pencil_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_colored_pencil_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_colored_pencil_stroke_end(void);

extern const char* trajectory_brush_crystal_birefringence_calcite_get_info(void);
extern void trajectory_brush_crystal_birefringence_calcite_init(int32_t w, int32_t h);
extern void trajectory_brush_crystal_birefringence_calcite_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_crystal_birefringence_calcite_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_crystal_birefringence_calcite_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_crystal_birefringence_calcite_stroke_end(void);

extern const char* trajectory_brush_crystal_growth_dendrite_get_info(void);
extern void trajectory_brush_crystal_growth_dendrite_init(int32_t w, int32_t h);
extern void trajectory_brush_crystal_growth_dendrite_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_crystal_growth_dendrite_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_crystal_growth_dendrite_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_crystal_growth_dendrite_stroke_end(void);

extern const char* trajectory_brush_dip_pen_get_info(void);
extern void trajectory_brush_dip_pen_init(int32_t w, int32_t h);
extern void trajectory_brush_dip_pen_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_dip_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_dip_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_dip_pen_stroke_end(void);

extern const char* trajectory_brush_double_load_get_info(void);
extern void trajectory_brush_double_load_init(int32_t w, int32_t h);
extern void trajectory_brush_double_load_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_double_load_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_double_load_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_double_load_stroke_end(void);
extern void trajectory_brush_double_load_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_dragon_scale_armor_get_info(void);
extern void trajectory_brush_dragon_scale_armor_init(int32_t w, int32_t h);
extern void trajectory_brush_dragon_scale_armor_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_dragon_scale_armor_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_dragon_scale_armor_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_dragon_scale_armor_stroke_end(void);

extern const char* trajectory_brush_dry_flat_brush_get_info(void);
extern void trajectory_brush_dry_flat_brush_init(int32_t w, int32_t h);
extern void trajectory_brush_dry_flat_brush_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_dry_flat_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_dry_flat_brush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_dry_flat_brush_stroke_end(void);

extern const char* trajectory_brush_dry_marker_get_info(void);
extern void trajectory_brush_dry_marker_init(int32_t w, int32_t h);
extern void trajectory_brush_dry_marker_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_dry_marker_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_dry_marker_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_dry_marker_stroke_end(void);

extern const char* trajectory_brush_drying_pigment_get_info(void);
extern void trajectory_brush_drying_pigment_init(int32_t w, int32_t h);
extern void trajectory_brush_drying_pigment_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_drying_pigment_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_drying_pigment_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_drying_pigment_stroke_end(void);

extern const char* trajectory_brush_electric_discharge_kirlian_get_info(void);
extern void trajectory_brush_electric_discharge_kirlian_init(int32_t w, int32_t h);
extern void trajectory_brush_electric_discharge_kirlian_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_electric_discharge_kirlian_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_electric_discharge_kirlian_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_electric_discharge_kirlian_stroke_end(void);

extern const char* trajectory_brush_fat_cap_get_info(void);
extern void trajectory_brush_fat_cap_init(int32_t w, int32_t h);
extern void trajectory_brush_fat_cap_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_fat_cap_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fat_cap_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fat_cap_stroke_end(void);
extern void trajectory_brush_fat_cap_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_felt_marker_get_info(void);
extern void trajectory_brush_felt_marker_init(int32_t w, int32_t h);
extern void trajectory_brush_felt_marker_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_felt_marker_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_felt_marker_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_felt_marker_stroke_end(void);

extern const char* trajectory_brush_ferroelectric_domain_walls_get_info(void);
extern void trajectory_brush_ferroelectric_domain_walls_init(int32_t w, int32_t h);
extern void trajectory_brush_ferroelectric_domain_walls_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_ferroelectric_domain_walls_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_ferroelectric_domain_walls_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_ferroelectric_domain_walls_stroke_end(void);

extern const char* trajectory_brush_ferrofluid_magnetic_get_info(void);
extern void trajectory_brush_ferrofluid_magnetic_init(int32_t w, int32_t h);
extern void trajectory_brush_ferrofluid_magnetic_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_ferrofluid_magnetic_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_ferrofluid_magnetic_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_ferrofluid_magnetic_stroke_end(void);

extern const char* trajectory_brush_fiber_optic_strands_get_info(void);
extern void trajectory_brush_fiber_optic_strands_init(int32_t w, int32_t h);
extern void trajectory_brush_fiber_optic_strands_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_fiber_optic_strands_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fiber_optic_strands_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fiber_optic_strands_stroke_end(void);

extern const char* trajectory_brush_fluid_smoke_swirl_get_info(void);
extern void trajectory_brush_fluid_smoke_swirl_init(int32_t w, int32_t h);
extern void trajectory_brush_fluid_smoke_swirl_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_fluid_smoke_swirl_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fluid_smoke_swirl_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fluid_smoke_swirl_stroke_end(void);

extern const char* trajectory_brush_fountain_pen_get_info(void);
extern void trajectory_brush_fountain_pen_init(int32_t w, int32_t h);
extern void trajectory_brush_fountain_pen_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_fountain_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fountain_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fountain_pen_stroke_end(void);
extern void trajectory_brush_fountain_pen_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_fractal_lightning_get_info(void);
extern void trajectory_brush_fractal_lightning_init(int32_t w, int32_t h);
extern void trajectory_brush_fractal_lightning_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_fractal_lightning_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fractal_lightning_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_fractal_lightning_stroke_end(void);

extern const char* trajectory_brush_glitch_datamosh_matrix_get_info(void);
extern void trajectory_brush_glitch_datamosh_matrix_init(int32_t w, int32_t h);
extern void trajectory_brush_glitch_datamosh_matrix_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_glitch_datamosh_matrix_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_glitch_datamosh_matrix_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_glitch_datamosh_matrix_stroke_end(void);

extern const char* trajectory_brush_gouache_flat_get_info(void);
extern void trajectory_brush_gouache_flat_init(int32_t w, int32_t h);
extern void trajectory_brush_gouache_flat_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_gouache_flat_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_gouache_flat_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_gouache_flat_stroke_end(void);

extern const char* trajectory_brush_graphite_grade_get_info(void);
extern void trajectory_brush_graphite_grade_init(int32_t w, int32_t h);
extern void trajectory_brush_graphite_grade_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_graphite_grade_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_graphite_grade_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_graphite_grade_stroke_end(void);
extern void trajectory_brush_graphite_grade_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_graphite_pencil_get_info(void);
extern void trajectory_brush_graphite_pencil_init(int32_t w, int32_t h);
extern void trajectory_brush_graphite_pencil_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_graphite_pencil_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_graphite_pencil_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_graphite_pencil_stroke_end(void);

extern const char* trajectory_brush_graphite_side_get_info(void);
extern void trajectory_brush_graphite_side_init(int32_t w, int32_t h);
extern void trajectory_brush_graphite_side_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_graphite_side_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_graphite_side_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_graphite_side_stroke_end(void);
extern void trajectory_brush_graphite_side_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_gravitational_lens_einstein_get_info(void);
extern void trajectory_brush_gravitational_lens_einstein_init(int32_t w, int32_t h);
extern void trajectory_brush_gravitational_lens_einstein_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_gravitational_lens_einstein_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_gravitational_lens_einstein_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_gravitational_lens_einstein_stroke_end(void);

extern const char* trajectory_brush_gravity_drip_get_info(void);
extern void trajectory_brush_gravity_drip_init(int32_t w, int32_t h);
extern void trajectory_brush_gravity_drip_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_gravity_drip_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_gravity_drip_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_gravity_drip_stroke_end(void);

extern const char* trajectory_brush_height_relief_get_info(void);
extern void trajectory_brush_height_relief_init(int32_t w, int32_t h);
extern void trajectory_brush_height_relief_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_height_relief_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_height_relief_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_height_relief_stroke_end(void);

extern const char* trajectory_brush_holographic_interference_get_info(void);
extern void trajectory_brush_holographic_interference_init(int32_t w, int32_t h);
extern void trajectory_brush_holographic_interference_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_holographic_interference_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_holographic_interference_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_holographic_interference_stroke_end(void);

extern const char* trajectory_brush_holographic_stereogram_get_info(void);
extern void trajectory_brush_holographic_stereogram_init(int32_t w, int32_t h);
extern void trajectory_brush_holographic_stereogram_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_holographic_stereogram_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_holographic_stereogram_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_holographic_stereogram_stroke_end(void);

extern const char* trajectory_brush_impasto_knife_get_info(void);
extern void trajectory_brush_impasto_knife_init(int32_t w, int32_t h);
extern void trajectory_brush_impasto_knife_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_impasto_knife_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_impasto_knife_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_impasto_knife_stroke_end(void);
extern void trajectory_brush_impasto_knife_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_impasto_oil_get_info(void);
extern void trajectory_brush_impasto_oil_init(int32_t w, int32_t h);
extern void trajectory_brush_impasto_oil_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_impasto_oil_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_impasto_oil_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_impasto_oil_stroke_end(void);
extern void trajectory_brush_impasto_oil_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_iridescent_soap_bubble_get_info(void);
extern void trajectory_brush_iridescent_soap_bubble_init(int32_t w, int32_t h);
extern void trajectory_brush_iridescent_soap_bubble_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_iridescent_soap_bubble_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_iridescent_soap_bubble_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_iridescent_soap_bubble_stroke_end(void);

extern const char* trajectory_brush_kneaded_eraser_get_info(void);
extern void trajectory_brush_kneaded_eraser_init(int32_t w, int32_t h);
extern void trajectory_brush_kneaded_eraser_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_kneaded_eraser_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_kneaded_eraser_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_kneaded_eraser_stroke_end(void);
extern void trajectory_brush_kneaded_eraser_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_lichen_symbiosis_get_info(void);
extern void trajectory_brush_lichen_symbiosis_init(int32_t w, int32_t h);
extern void trajectory_brush_lichen_symbiosis_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_lichen_symbiosis_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_lichen_symbiosis_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_lichen_symbiosis_stroke_end(void);

extern const char* trajectory_brush_liquid_mercury_chrome_get_info(void);
extern void trajectory_brush_liquid_mercury_chrome_init(int32_t w, int32_t h);
extern void trajectory_brush_liquid_mercury_chrome_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_liquid_mercury_chrome_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_liquid_mercury_chrome_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_liquid_mercury_chrome_stroke_end(void);

extern const char* trajectory_brush_liquify_warp_get_info(void);
extern void trajectory_brush_liquify_warp_init(int32_t w, int32_t h);
extern void trajectory_brush_liquify_warp_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_liquify_warp_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_liquify_warp_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_liquify_warp_stroke_end(void);

extern const char* trajectory_brush_magma_crust_tectonic_get_info(void);
extern void trajectory_brush_magma_crust_tectonic_init(int32_t w, int32_t h);
extern void trajectory_brush_magma_crust_tectonic_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_magma_crust_tectonic_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_magma_crust_tectonic_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_magma_crust_tectonic_stroke_end(void);

extern const char* trajectory_brush_magnetohydrodynamic_dynamo_get_info(void);
extern void trajectory_brush_magnetohydrodynamic_dynamo_init(int32_t w, int32_t h);
extern void trajectory_brush_magnetohydrodynamic_dynamo_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_magnetohydrodynamic_dynamo_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_magnetohydrodynamic_dynamo_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_magnetohydrodynamic_dynamo_stroke_end(void);

extern const char* trajectory_brush_metamaterial_invisibility_get_info(void);
extern void trajectory_brush_metamaterial_invisibility_init(int32_t w, int32_t h);
extern void trajectory_brush_metamaterial_invisibility_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_metamaterial_invisibility_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_metamaterial_invisibility_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_metamaterial_invisibility_stroke_end(void);

extern const char* trajectory_brush_meteor_shower_bolide_get_info(void);
extern void trajectory_brush_meteor_shower_bolide_init(int32_t w, int32_t h);
extern void trajectory_brush_meteor_shower_bolide_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_meteor_shower_bolide_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_meteor_shower_bolide_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_meteor_shower_bolide_stroke_end(void);

extern const char* trajectory_brush_moire_interference_silk_get_info(void);
extern void trajectory_brush_moire_interference_silk_init(int32_t w, int32_t h);
extern void trajectory_brush_moire_interference_silk_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_moire_interference_silk_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_moire_interference_silk_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_moire_interference_silk_stroke_end(void);

extern const char* trajectory_brush_mycelium_hyphae_get_info(void);
extern void trajectory_brush_mycelium_hyphae_init(int32_t w, int32_t h);
extern void trajectory_brush_mycelium_hyphae_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_mycelium_hyphae_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_mycelium_hyphae_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_mycelium_hyphae_stroke_end(void);

extern const char* trajectory_brush_nebula_stellar_birth_get_info(void);
extern void trajectory_brush_nebula_stellar_birth_init(int32_t w, int32_t h);
extern void trajectory_brush_nebula_stellar_birth_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_nebula_stellar_birth_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_nebula_stellar_birth_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_nebula_stellar_birth_stroke_end(void);

extern const char* trajectory_brush_neon_cyber_circuit_get_info(void);
extern void trajectory_brush_neon_cyber_circuit_init(int32_t w, int32_t h);
extern void trajectory_brush_neon_cyber_circuit_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_neon_cyber_circuit_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_neon_cyber_circuit_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_neon_cyber_circuit_stroke_end(void);

extern const char* trajectory_brush_neon_glow_get_info(void);
extern void trajectory_brush_neon_glow_init(int32_t w, int32_t h);
extern void trajectory_brush_neon_glow_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_neon_glow_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_neon_glow_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_neon_glow_stroke_end(void);

extern const char* trajectory_brush_origami_kaleido_get_info(void);
extern void trajectory_brush_origami_kaleido_init(int32_t w, int32_t h);
extern void trajectory_brush_origami_kaleido_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_origami_kaleido_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_origami_kaleido_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_origami_kaleido_stroke_end(void);

extern const char* trajectory_brush_parametric_get_info(void);
extern void trajectory_brush_parametric_render_segment(w_brush_context_t *);

extern const char* trajectory_brush_particle_spray_get_info(void);
extern void trajectory_brush_particle_spray_init(int32_t w, int32_t h);
extern void trajectory_brush_particle_spray_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_particle_spray_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_particle_spray_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_particle_spray_stroke_end(void);

extern const char* trajectory_brush_peacock_feather_barbules_get_info(void);
extern void trajectory_brush_peacock_feather_barbules_init(int32_t w, int32_t h);
extern void trajectory_brush_peacock_feather_barbules_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_peacock_feather_barbules_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_peacock_feather_barbules_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_peacock_feather_barbules_stroke_end(void);

extern const char* trajectory_brush_pixel_dither_get_info(void);
extern void trajectory_brush_pixel_dither_init(int32_t w, int32_t h);
extern void trajectory_brush_pixel_dither_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_pixel_dither_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_pixel_dither_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_pixel_dither_stroke_end(void);

extern const char* trajectory_brush_plasma_ball_arc_get_info(void);
extern void trajectory_brush_plasma_ball_arc_init(int32_t w, int32_t h);
extern void trajectory_brush_plasma_ball_arc_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_plasma_ball_arc_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_plasma_ball_arc_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_plasma_ball_arc_stroke_end(void);

extern const char* trajectory_brush_poster_marker_get_info(void);
extern void trajectory_brush_poster_marker_init(int32_t w, int32_t h);
extern void trajectory_brush_poster_marker_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_poster_marker_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_poster_marker_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_poster_marker_stroke_end(void);

extern const char* trajectory_brush_powder_pastel_get_info(void);
extern void trajectory_brush_powder_pastel_init(int32_t w, int32_t h);
extern void trajectory_brush_powder_pastel_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_powder_pastel_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_powder_pastel_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_powder_pastel_stroke_end(void);
extern void trajectory_brush_powder_pastel_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_prismatic_refract_kaleidoscope_get_info(void);
extern void trajectory_brush_prismatic_refract_kaleidoscope_init(int32_t w, int32_t h);
extern void trajectory_brush_prismatic_refract_kaleidoscope_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_prismatic_refract_kaleidoscope_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_prismatic_refract_kaleidoscope_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_prismatic_refract_kaleidoscope_stroke_end(void);

extern const char* trajectory_brush_quantum_chroma_tunnel_get_info(void);
extern void trajectory_brush_quantum_chroma_tunnel_init(int32_t w, int32_t h);
extern void trajectory_brush_quantum_chroma_tunnel_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_quantum_chroma_tunnel_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_quantum_chroma_tunnel_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_quantum_chroma_tunnel_stroke_end(void);

extern const char* trajectory_brush_quantum_probability_cloud_get_info(void);
extern void trajectory_brush_quantum_probability_cloud_init(int32_t w, int32_t h);
extern void trajectory_brush_quantum_probability_cloud_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_quantum_probability_cloud_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_quantum_probability_cloud_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_quantum_probability_cloud_stroke_end(void);

extern const char* trajectory_brush_radioactive_cloud_chamber_get_info(void);
extern void trajectory_brush_radioactive_cloud_chamber_init(int32_t w, int32_t h);
extern void trajectory_brush_radioactive_cloud_chamber_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_radioactive_cloud_chamber_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_radioactive_cloud_chamber_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_radioactive_cloud_chamber_stroke_end(void);

extern const char* trajectory_brush_reaction_diffusion_get_info(void);
extern void trajectory_brush_reaction_diffusion_init(int32_t w, int32_t h);
extern void trajectory_brush_reaction_diffusion_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_reaction_diffusion_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_reaction_diffusion_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_reaction_diffusion_stroke_end(void);

extern const char* trajectory_brush_rollerball_pen_get_info(void);
extern void trajectory_brush_rollerball_pen_init(int32_t w, int32_t h);
extern void trajectory_brush_rollerball_pen_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_rollerball_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_rollerball_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_rollerball_pen_stroke_end(void);
extern void trajectory_brush_rollerball_pen_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_sand_dune_ripples_get_info(void);
extern void trajectory_brush_sand_dune_ripples_init(int32_t w, int32_t h);
extern void trajectory_brush_sand_dune_ripples_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_sand_dune_ripples_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sand_dune_ripples_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sand_dune_ripples_stroke_end(void);

extern const char* trajectory_brush_sand_sim_get_info(void);
extern void trajectory_brush_sand_sim_init(int32_t w, int32_t h);
extern void trajectory_brush_sand_sim_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_sand_sim_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sand_sim_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sand_sim_stroke_end(void);

extern const char* trajectory_brush_sign_painter_get_info(void);
extern void trajectory_brush_sign_painter_init(int32_t w, int32_t h);
extern void trajectory_brush_sign_painter_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_sign_painter_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sign_painter_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sign_painter_stroke_end(void);
extern void trajectory_brush_sign_painter_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_skinny_cap_get_info(void);
extern void trajectory_brush_skinny_cap_init(int32_t w, int32_t h);
extern void trajectory_brush_skinny_cap_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_skinny_cap_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_skinny_cap_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_skinny_cap_stroke_end(void);
extern void trajectory_brush_skinny_cap_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_slime_mold_physarum_get_info(void);
extern void trajectory_brush_slime_mold_physarum_init(int32_t w, int32_t h);
extern void trajectory_brush_slime_mold_physarum_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_slime_mold_physarum_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_slime_mold_physarum_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_slime_mold_physarum_stroke_end(void);

extern const char* trajectory_brush_smoke_ring_vortex_get_info(void);
extern void trajectory_brush_smoke_ring_vortex_init(int32_t w, int32_t h);
extern void trajectory_brush_smoke_ring_vortex_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_smoke_ring_vortex_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_smoke_ring_vortex_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_smoke_ring_vortex_stroke_end(void);

extern const char* trajectory_brush_soft_pastel_get_info(void);
extern void trajectory_brush_soft_pastel_init(int32_t w, int32_t h);
extern void trajectory_brush_soft_pastel_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_soft_pastel_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_soft_pastel_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_soft_pastel_stroke_end(void);

extern const char* trajectory_brush_solar_flare_prominence_get_info(void);
extern void trajectory_brush_solar_flare_prominence_init(int32_t w, int32_t h);
extern void trajectory_brush_solar_flare_prominence_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_solar_flare_prominence_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_solar_flare_prominence_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_solar_flare_prominence_stroke_end(void);

extern const char* trajectory_brush_sonoluminescence_bubble_get_info(void);
extern void trajectory_brush_sonoluminescence_bubble_init(int32_t w, int32_t h);
extern void trajectory_brush_sonoluminescence_bubble_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_sonoluminescence_bubble_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sonoluminescence_bubble_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sonoluminescence_bubble_stroke_end(void);

extern const char* trajectory_brush_soundwave_cymatics_get_info(void);
extern void trajectory_brush_soundwave_cymatics_init(int32_t w, int32_t h);
extern void trajectory_brush_soundwave_cymatics_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_soundwave_cymatics_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_soundwave_cymatics_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_soundwave_cymatics_stroke_end(void);

extern const char* trajectory_brush_studio_airbrush_get_info(void);
extern void trajectory_brush_studio_airbrush_init(int32_t w, int32_t h);
extern void trajectory_brush_studio_airbrush_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_studio_airbrush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_studio_airbrush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_studio_airbrush_stroke_end(void);
extern void trajectory_brush_studio_airbrush_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_sumi_ink_get_info(void);
extern void trajectory_brush_sumi_ink_init(int32_t w, int32_t h);
extern void trajectory_brush_sumi_ink_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_sumi_ink_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sumi_ink_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sumi_ink_stroke_end(void);
extern void trajectory_brush_sumi_ink_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_superfluid_helium_vortices_get_info(void);
extern void trajectory_brush_superfluid_helium_vortices_init(int32_t w, int32_t h);
extern void trajectory_brush_superfluid_helium_vortices_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_superfluid_helium_vortices_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_superfluid_helium_vortices_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_superfluid_helium_vortices_stroke_end(void);

extern const char* trajectory_brush_supernova_shockwave_get_info(void);
extern void trajectory_brush_supernova_shockwave_init(int32_t w, int32_t h);
extern void trajectory_brush_supernova_shockwave_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_supernova_shockwave_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_supernova_shockwave_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_supernova_shockwave_stroke_end(void);

extern const char* trajectory_brush_thermal_pyro_get_info(void);
extern void trajectory_brush_thermal_pyro_init(int32_t w, int32_t h);
extern void trajectory_brush_thermal_pyro_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_thermal_pyro_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_thermal_pyro_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_thermal_pyro_stroke_end(void);

extern const char* trajectory_brush_topographic_contour_isolines_get_info(void);
extern void trajectory_brush_topographic_contour_isolines_init(int32_t w, int32_t h);
extern void trajectory_brush_topographic_contour_isolines_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_topographic_contour_isolines_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_topographic_contour_isolines_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_topographic_contour_isolines_stroke_end(void);

extern const char* trajectory_brush_voronoi_mosaic_get_info(void);
extern void trajectory_brush_voronoi_mosaic_init(int32_t w, int32_t h);
extern void trajectory_brush_voronoi_mosaic_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_voronoi_mosaic_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_voronoi_mosaic_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_voronoi_mosaic_stroke_end(void);

extern const char* trajectory_brush_watercolor_bleed_get_info(void);
extern void trajectory_brush_watercolor_bleed_init(int32_t w, int32_t h);
extern void trajectory_brush_watercolor_bleed_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_watercolor_bleed_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_watercolor_bleed_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_watercolor_bleed_stroke_end(void);

extern const char* trajectory_brush_wax_crayon_get_info(void);
extern void trajectory_brush_wax_crayon_init(int32_t w, int32_t h);
extern void trajectory_brush_wax_crayon_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_wax_crayon_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_wax_crayon_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_wax_crayon_stroke_end(void);

extern const char* trajectory_brush_worn_crayon_get_info(void);
extern void trajectory_brush_worn_crayon_init(int32_t w, int32_t h);
extern void trajectory_brush_worn_crayon_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_worn_crayon_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_worn_crayon_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_worn_crayon_stroke_end(void);
extern void trajectory_brush_worn_crayon_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_xray_radiography_bone_get_info(void);
extern void trajectory_brush_xray_radiography_bone_init(int32_t w, int32_t h);
extern void trajectory_brush_xray_radiography_bone_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_xray_radiography_bone_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_xray_radiography_bone_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_xray_radiography_bone_stroke_end(void);

extern const char* trajectory_brush_rigger_get_info(void);
extern void trajectory_brush_rigger_init(int32_t w, int32_t h);
extern void trajectory_brush_rigger_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_rigger_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_rigger_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_rigger_stroke_end(void);
extern void trajectory_brush_rigger_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_filbert_get_info(void);
extern void trajectory_brush_filbert_init(int32_t w, int32_t h);
extern void trajectory_brush_filbert_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_filbert_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_filbert_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_filbert_stroke_end(void);
extern void trajectory_brush_filbert_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_natural_fan_get_info(void);
extern void trajectory_brush_natural_fan_init(int32_t w, int32_t h);
extern void trajectory_brush_natural_fan_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_natural_fan_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_natural_fan_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_natural_fan_stroke_end(void);
extern void trajectory_brush_natural_fan_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_worn_flat_get_info(void);
extern void trajectory_brush_worn_flat_init(int32_t w, int32_t h);
extern void trajectory_brush_worn_flat_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_worn_flat_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_worn_flat_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_worn_flat_stroke_end(void);
extern void trajectory_brush_worn_flat_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_pinstriping_get_info(void);
extern void trajectory_brush_pinstriping_init(int32_t w, int32_t h);
extern void trajectory_brush_pinstriping_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_pinstriping_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_pinstriping_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_pinstriping_stroke_end(void);
extern void trajectory_brush_pinstriping_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_rake_brush_get_info(void);
extern void trajectory_brush_rake_brush_init(int32_t w, int32_t h);
extern void trajectory_brush_rake_brush_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_rake_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_rake_brush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_rake_brush_stroke_end(void);
extern void trajectory_brush_rake_brush_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_mop_brush_get_info(void);
extern void trajectory_brush_mop_brush_init(int32_t w, int32_t h);
extern void trajectory_brush_mop_brush_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_mop_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_mop_brush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_mop_brush_stroke_end(void);
extern void trajectory_brush_mop_brush_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_splatter_brush_get_info(void);
extern void trajectory_brush_splatter_brush_init(int32_t w, int32_t h);
extern void trajectory_brush_splatter_brush_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_splatter_brush_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_splatter_brush_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_splatter_brush_stroke_end(void);
extern void trajectory_brush_splatter_brush_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_silverpoint_get_info(void);
extern void trajectory_brush_silverpoint_init(int32_t w, int32_t h);
extern void trajectory_brush_silverpoint_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_silverpoint_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_silverpoint_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_silverpoint_stroke_end(void);
extern void trajectory_brush_silverpoint_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_technical_pen_get_info(void);
extern void trajectory_brush_technical_pen_init(int32_t w, int32_t h);
extern void trajectory_brush_technical_pen_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_technical_pen_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_technical_pen_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_technical_pen_stroke_end(void);
extern void trajectory_brush_technical_pen_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_sea_sponge_get_info(void);
extern void trajectory_brush_sea_sponge_init(int32_t w, int32_t h);
extern void trajectory_brush_sea_sponge_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_sea_sponge_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sea_sponge_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_sea_sponge_stroke_end(void);
extern void trajectory_brush_sea_sponge_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_screen_squeegee_get_info(void);
extern void trajectory_brush_screen_squeegee_init(int32_t w, int32_t h);
extern void trajectory_brush_screen_squeegee_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_screen_squeegee_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_screen_squeegee_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_screen_squeegee_stroke_end(void);
extern void trajectory_brush_screen_squeegee_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_oil_stick_get_info(void);
extern void trajectory_brush_oil_stick_init(int32_t w, int32_t h);
extern void trajectory_brush_oil_stick_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_oil_stick_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_oil_stick_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_oil_stick_stroke_end(void);
extern void trajectory_brush_oil_stick_set_context(int, float, float, uint8_t *, float);

extern const char* trajectory_brush_pigment_putty_get_info(void);
extern void trajectory_brush_pigment_putty_init(int32_t w, int32_t h);
extern void trajectory_brush_pigment_putty_set_param(int32_t idx, int32_t val);
extern void trajectory_brush_pigment_putty_stroke_begin(float x, float y, float pressure, float tilt_x, float tilt_y, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_pigment_putty_render_dab(uint32_t *pixels, int32_t cw, int32_t ch, float cx, float cy, float radius, float pressure, float angle_deg, float speed, uint32_t color, int32_t is_eraser);
extern void trajectory_brush_pigment_putty_stroke_end(void);
extern void trajectory_brush_pigment_putty_set_context(int, float, float, uint8_t *, float);



extern void trajectory_brush_aurora_borealis_seed(uint32_t seed);
extern void trajectory_brush_ballpoint_pen_seed(uint32_t seed);
extern void trajectory_brush_bioluminescence_jellyfish_seed(uint32_t seed);
extern void trajectory_brush_biomimetic_gecko_setae_seed(uint32_t seed);
extern void trajectory_brush_blending_stump_seed(uint32_t seed);
extern void trajectory_brush_bristle_oil_seed(uint32_t seed);
extern void trajectory_brush_calligraphy_cap_seed(uint32_t seed);
extern void trajectory_brush_calligraphy_ribbon_seed(uint32_t seed);
extern void trajectory_brush_caustic_water_sunlight_seed(uint32_t seed);
extern void trajectory_brush_cellular_automata_brians_brain_seed(uint32_t seed);
extern void trajectory_brush_charcoal_chalk_seed(uint32_t seed);
extern void trajectory_brush_chisel_marker_seed(uint32_t seed);
extern void trajectory_brush_chromatic_holo_warp_seed(uint32_t seed);
extern void trajectory_brush_colored_pencil_seed(uint32_t seed);
extern void trajectory_brush_crystal_birefringence_calcite_seed(uint32_t seed);
extern void trajectory_brush_crystal_growth_dendrite_seed(uint32_t seed);
extern void trajectory_brush_dip_pen_seed(uint32_t seed);
extern void trajectory_brush_double_load_seed(uint32_t seed);
extern void trajectory_brush_dragon_scale_armor_seed(uint32_t seed);
extern void trajectory_brush_dry_flat_brush_seed(uint32_t seed);
extern void trajectory_brush_dry_marker_seed(uint32_t seed);
extern void trajectory_brush_drying_pigment_seed(uint32_t seed);
extern void trajectory_brush_electric_discharge_kirlian_seed(uint32_t seed);
extern void trajectory_brush_fat_cap_seed(uint32_t seed);
extern void trajectory_brush_felt_marker_seed(uint32_t seed);
extern void trajectory_brush_ferroelectric_domain_walls_seed(uint32_t seed);
extern void trajectory_brush_ferrofluid_magnetic_seed(uint32_t seed);
extern void trajectory_brush_fiber_optic_strands_seed(uint32_t seed);
extern void trajectory_brush_fluid_smoke_swirl_seed(uint32_t seed);
extern void trajectory_brush_fountain_pen_seed(uint32_t seed);
extern void trajectory_brush_fractal_lightning_seed(uint32_t seed);
extern void trajectory_brush_glitch_datamosh_matrix_seed(uint32_t seed);
extern void trajectory_brush_gouache_flat_seed(uint32_t seed);
extern void trajectory_brush_graphite_grade_seed(uint32_t seed);
extern void trajectory_brush_graphite_pencil_seed(uint32_t seed);
extern void trajectory_brush_graphite_side_seed(uint32_t seed);
extern void trajectory_brush_gravitational_lens_einstein_seed(uint32_t seed);
extern void trajectory_brush_gravity_drip_seed(uint32_t seed);
extern void trajectory_brush_height_relief_seed(uint32_t seed);
extern void trajectory_brush_holographic_interference_seed(uint32_t seed);
extern void trajectory_brush_holographic_stereogram_seed(uint32_t seed);
extern void trajectory_brush_impasto_knife_seed(uint32_t seed);
extern void trajectory_brush_impasto_oil_seed(uint32_t seed);
extern void trajectory_brush_iridescent_soap_bubble_seed(uint32_t seed);
extern void trajectory_brush_kneaded_eraser_seed(uint32_t seed);
extern void trajectory_brush_lichen_symbiosis_seed(uint32_t seed);
extern void trajectory_brush_liquid_mercury_chrome_seed(uint32_t seed);
extern void trajectory_brush_liquify_warp_seed(uint32_t seed);
extern void trajectory_brush_magma_crust_tectonic_seed(uint32_t seed);
extern void trajectory_brush_magnetohydrodynamic_dynamo_seed(uint32_t seed);
extern void trajectory_brush_metamaterial_invisibility_seed(uint32_t seed);
extern void trajectory_brush_meteor_shower_bolide_seed(uint32_t seed);
extern void trajectory_brush_moire_interference_silk_seed(uint32_t seed);
extern void trajectory_brush_mycelium_hyphae_seed(uint32_t seed);
extern void trajectory_brush_nebula_stellar_birth_seed(uint32_t seed);
extern void trajectory_brush_neon_cyber_circuit_seed(uint32_t seed);
extern void trajectory_brush_neon_glow_seed(uint32_t seed);
extern void trajectory_brush_origami_kaleido_seed(uint32_t seed);
extern void trajectory_brush_parametric_seed(uint32_t seed);
extern void trajectory_brush_particle_spray_seed(uint32_t seed);
extern void trajectory_brush_peacock_feather_barbules_seed(uint32_t seed);
extern void trajectory_brush_pixel_dither_seed(uint32_t seed);
extern void trajectory_brush_plasma_ball_arc_seed(uint32_t seed);
extern void trajectory_brush_poster_marker_seed(uint32_t seed);
extern void trajectory_brush_powder_pastel_seed(uint32_t seed);
extern void trajectory_brush_prismatic_refract_kaleidoscope_seed(uint32_t seed);
extern void trajectory_brush_quantum_chroma_tunnel_seed(uint32_t seed);
extern void trajectory_brush_quantum_probability_cloud_seed(uint32_t seed);
extern void trajectory_brush_radioactive_cloud_chamber_seed(uint32_t seed);
extern void trajectory_brush_reaction_diffusion_seed(uint32_t seed);
extern void trajectory_brush_rollerball_pen_seed(uint32_t seed);
extern void trajectory_brush_sand_dune_ripples_seed(uint32_t seed);
extern void trajectory_brush_sand_sim_seed(uint32_t seed);
extern void trajectory_brush_sign_painter_seed(uint32_t seed);
extern void trajectory_brush_skinny_cap_seed(uint32_t seed);
extern void trajectory_brush_slime_mold_physarum_seed(uint32_t seed);
extern void trajectory_brush_smoke_ring_vortex_seed(uint32_t seed);
extern void trajectory_brush_soft_pastel_seed(uint32_t seed);
extern void trajectory_brush_solar_flare_prominence_seed(uint32_t seed);
extern void trajectory_brush_sonoluminescence_bubble_seed(uint32_t seed);
extern void trajectory_brush_soundwave_cymatics_seed(uint32_t seed);
extern void trajectory_brush_studio_airbrush_seed(uint32_t seed);
extern void trajectory_brush_sumi_ink_seed(uint32_t seed);
extern void trajectory_brush_superfluid_helium_vortices_seed(uint32_t seed);
extern void trajectory_brush_supernova_shockwave_seed(uint32_t seed);
extern void trajectory_brush_thermal_pyro_seed(uint32_t seed);
extern void trajectory_brush_topographic_contour_isolines_seed(uint32_t seed);
extern void trajectory_brush_voronoi_mosaic_seed(uint32_t seed);
extern void trajectory_brush_watercolor_bleed_seed(uint32_t seed);
extern void trajectory_brush_wax_crayon_seed(uint32_t seed);
extern void trajectory_brush_worn_crayon_seed(uint32_t seed);
extern void trajectory_brush_xray_radiography_bone_seed(uint32_t seed);
extern void trajectory_brush_rigger_seed(uint32_t seed);
extern void trajectory_brush_filbert_seed(uint32_t seed);
extern void trajectory_brush_natural_fan_seed(uint32_t seed);
extern void trajectory_brush_worn_flat_seed(uint32_t seed);
extern void trajectory_brush_pinstriping_seed(uint32_t seed);
extern void trajectory_brush_rake_brush_seed(uint32_t seed);
extern void trajectory_brush_mop_brush_seed(uint32_t seed);
extern void trajectory_brush_splatter_brush_seed(uint32_t seed);
extern void trajectory_brush_silverpoint_seed(uint32_t seed);
extern void trajectory_brush_technical_pen_seed(uint32_t seed);
extern void trajectory_brush_sea_sponge_seed(uint32_t seed);
extern void trajectory_brush_screen_squeegee_seed(uint32_t seed);
extern void trajectory_brush_oil_stick_seed(uint32_t seed);
extern void trajectory_brush_pigment_putty_seed(uint32_t seed);
static const native_brush_t s_trajectory_brushes[] = {
    {
        "aurora_borealis",
        "Aurora Borealis Curtains",
        "Atmospheric",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_aurora_borealis_get_info,
        trajectory_brush_aurora_borealis_init,
        trajectory_brush_aurora_borealis_set_param,
        trajectory_brush_aurora_borealis_stroke_begin,
        trajectory_brush_aurora_borealis_render_dab,
        trajectory_brush_aurora_borealis_stroke_end,
        .set_seed = trajectory_brush_aurora_borealis_seed
    },
    {
        "ballpoint_pen",
        "Caneta esferográfica",
        "Inking",
        0.0600f,
        0.50f,
        150.00f,
        trajectory_brush_ballpoint_pen_get_info,
        trajectory_brush_ballpoint_pen_init,
        trajectory_brush_ballpoint_pen_set_param,
        trajectory_brush_ballpoint_pen_stroke_begin,
        trajectory_brush_ballpoint_pen_render_dab,
        trajectory_brush_ballpoint_pen_stroke_end,
        trajectory_brush_ballpoint_pen_set_context,
        .set_seed = trajectory_brush_ballpoint_pen_seed
    },
    {
        "bioluminescence_jellyfish",
        "Bioluminescent Medusa",
        "Abyssal Bio",
        0.0600f,
        6.00f,
        140.00f,
        trajectory_brush_bioluminescence_jellyfish_get_info,
        trajectory_brush_bioluminescence_jellyfish_init,
        trajectory_brush_bioluminescence_jellyfish_set_param,
        trajectory_brush_bioluminescence_jellyfish_stroke_begin,
        trajectory_brush_bioluminescence_jellyfish_render_dab,
        trajectory_brush_bioluminescence_jellyfish_stroke_end,
        .set_seed = trajectory_brush_bioluminescence_jellyfish_seed
    },
    {
        "biomimetic_gecko_setae",
        "Gecko Adhesion Setae",
        "Biomimetics",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_biomimetic_gecko_setae_get_info,
        trajectory_brush_biomimetic_gecko_setae_init,
        trajectory_brush_biomimetic_gecko_setae_set_param,
        trajectory_brush_biomimetic_gecko_setae_stroke_begin,
        trajectory_brush_biomimetic_gecko_setae_render_dab,
        trajectory_brush_biomimetic_gecko_setae_stroke_end,
        .set_seed = trajectory_brush_biomimetic_gecko_setae_seed
    },
    {
        "blending_stump",
        "Esfuminho",
        "Sketch",
        0.0600f,
        0.50f,
        150.00f,
        trajectory_brush_blending_stump_get_info,
        trajectory_brush_blending_stump_init,
        trajectory_brush_blending_stump_set_param,
        trajectory_brush_blending_stump_stroke_begin,
        trajectory_brush_blending_stump_render_dab,
        trajectory_brush_blending_stump_stroke_end,
        trajectory_brush_blending_stump_set_context,
        .preview_ink = 1,
        .set_seed = trajectory_brush_blending_stump_seed
    },
    {
        "bristle_oil",
        "Bristle Oil Paint",
        "Paint",
        0.0250f,
        4.00f,
        120.00f,
        trajectory_brush_bristle_oil_get_info,
        trajectory_brush_bristle_oil_init,
        trajectory_brush_bristle_oil_set_param,
        trajectory_brush_bristle_oil_stroke_begin,
        trajectory_brush_bristle_oil_render_dab,
        trajectory_brush_bristle_oil_stroke_end,
        .set_seed = trajectory_brush_bristle_oil_seed
    },
    {
        "calligraphy_cap",
        "Spray caligráfico",
        "Airbrush",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_calligraphy_cap_get_info,
        trajectory_brush_calligraphy_cap_init,
        trajectory_brush_calligraphy_cap_set_param,
        trajectory_brush_calligraphy_cap_stroke_begin,
        trajectory_brush_calligraphy_cap_render_dab,
        trajectory_brush_calligraphy_cap_stroke_end,
        trajectory_brush_calligraphy_cap_set_context,
        .set_seed = trajectory_brush_calligraphy_cap_seed
    },
    {
        "calligraphy_ribbon",
        "Calligraphy Ribbon Nib",
        "Inking",
        0.0400f,
        4.00f,
        100.00f,
        trajectory_brush_calligraphy_ribbon_get_info,
        trajectory_brush_calligraphy_ribbon_init,
        trajectory_brush_calligraphy_ribbon_set_param,
        trajectory_brush_calligraphy_ribbon_stroke_begin,
        trajectory_brush_calligraphy_ribbon_render_dab,
        trajectory_brush_calligraphy_ribbon_stroke_end,
        .set_seed = trajectory_brush_calligraphy_ribbon_seed
    },
    {
        "caustic_water_sunlight",
        "Underwater Sun Caustics",
        "Aquatic",
        0.0500f,
        6.00f,
        150.00f,
        trajectory_brush_caustic_water_sunlight_get_info,
        trajectory_brush_caustic_water_sunlight_init,
        trajectory_brush_caustic_water_sunlight_set_param,
        trajectory_brush_caustic_water_sunlight_stroke_begin,
        trajectory_brush_caustic_water_sunlight_render_dab,
        trajectory_brush_caustic_water_sunlight_stroke_end,
        .set_seed = trajectory_brush_caustic_water_sunlight_seed
    },
    {
        "cellular_automata_brians_brain",
        "Brian's Brain Automaton",
        "Complexity",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_cellular_automata_brians_brain_get_info,
        trajectory_brush_cellular_automata_brians_brain_init,
        trajectory_brush_cellular_automata_brians_brain_set_param,
        trajectory_brush_cellular_automata_brians_brain_stroke_begin,
        trajectory_brush_cellular_automata_brians_brain_render_dab,
        trajectory_brush_cellular_automata_brians_brain_stroke_end,
        .set_seed = trajectory_brush_cellular_automata_brians_brain_seed
    },
    {
        "charcoal_chalk",
        "Charcoal & Rough Chalk",
        "Sketch",
        0.0500f,
        4.00f,
        120.00f,
        trajectory_brush_charcoal_chalk_get_info,
        trajectory_brush_charcoal_chalk_init,
        trajectory_brush_charcoal_chalk_set_param,
        trajectory_brush_charcoal_chalk_stroke_begin,
        trajectory_brush_charcoal_chalk_render_dab,
        trajectory_brush_charcoal_chalk_stroke_end,
        .set_seed = trajectory_brush_charcoal_chalk_seed
    },
    {
        "chisel_marker",
        "Marcador chanfrado a álcool",
        "Paint",
        0.0600f,
        1.00f,
        150.00f,
        trajectory_brush_chisel_marker_get_info,
        trajectory_brush_chisel_marker_init,
        trajectory_brush_chisel_marker_set_param,
        trajectory_brush_chisel_marker_stroke_begin,
        trajectory_brush_chisel_marker_render_dab,
        trajectory_brush_chisel_marker_stroke_end,
        .set_seed = trajectory_brush_chisel_marker_seed
    },
    {
        "chromatic_holo_warp",
        "Molten Mercury Holograph",
        "Optics & Liquid",
        0.0500f,
        5.00f,
        150.00f,
        trajectory_brush_chromatic_holo_warp_get_info,
        trajectory_brush_chromatic_holo_warp_init,
        trajectory_brush_chromatic_holo_warp_set_param,
        trajectory_brush_chromatic_holo_warp_stroke_begin,
        trajectory_brush_chromatic_holo_warp_render_dab,
        trajectory_brush_chromatic_holo_warp_stroke_end,
        .set_seed = trajectory_brush_chromatic_holo_warp_seed
    },
    {
        "colored_pencil",
        "Layered Colored Pencil",
        "Sketch",
        0.0700f,
        1.00f,
        80.00f,
        trajectory_brush_colored_pencil_get_info,
        trajectory_brush_colored_pencil_init,
        trajectory_brush_colored_pencil_set_param,
        trajectory_brush_colored_pencil_stroke_begin,
        trajectory_brush_colored_pencil_render_dab,
        trajectory_brush_colored_pencil_stroke_end,
        .set_seed = trajectory_brush_colored_pencil_seed
    },
    {
        "crystal_birefringence_calcite",
        "Calcite Double Refraction",
        "Mineral Optics",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_crystal_birefringence_calcite_get_info,
        trajectory_brush_crystal_birefringence_calcite_init,
        trajectory_brush_crystal_birefringence_calcite_set_param,
        trajectory_brush_crystal_birefringence_calcite_stroke_begin,
        trajectory_brush_crystal_birefringence_calcite_render_dab,
        trajectory_brush_crystal_birefringence_calcite_stroke_end,
        .set_seed = trajectory_brush_crystal_birefringence_calcite_seed
    },
    {
        "crystal_growth_dendrite",
        "Hexagonal Ice Dendrite",
        "Crystalline",
        0.0600f,
        6.00f,
        140.00f,
        trajectory_brush_crystal_growth_dendrite_get_info,
        trajectory_brush_crystal_growth_dendrite_init,
        trajectory_brush_crystal_growth_dendrite_set_param,
        trajectory_brush_crystal_growth_dendrite_stroke_begin,
        trajectory_brush_crystal_growth_dendrite_render_dab,
        trajectory_brush_crystal_growth_dendrite_stroke_end,
        .set_seed = trajectory_brush_crystal_growth_dendrite_seed
    },
    {
        "dip_pen",
        "Flexible Dip Pen",
        "Inking",
        0.0400f,
        1.00f,
        80.00f,
        trajectory_brush_dip_pen_get_info,
        trajectory_brush_dip_pen_init,
        trajectory_brush_dip_pen_set_param,
        trajectory_brush_dip_pen_stroke_begin,
        trajectory_brush_dip_pen_render_dab,
        trajectory_brush_dip_pen_stroke_end,
        .set_seed = trajectory_brush_dip_pen_seed
    },
    {
        "double_load",
        "Pincel de carga dupla",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_double_load_get_info,
        trajectory_brush_double_load_init,
        trajectory_brush_double_load_set_param,
        trajectory_brush_double_load_stroke_begin,
        trajectory_brush_double_load_render_dab,
        trajectory_brush_double_load_stroke_end,
        trajectory_brush_double_load_set_context,
        .set_seed = trajectory_brush_double_load_seed
    },
    {
        "dragon_scale_armor",
        "Dragon Scale Armor",
        "Creature FX",
        0.1400f,
        8.00f,
        160.00f,
        trajectory_brush_dragon_scale_armor_get_info,
        trajectory_brush_dragon_scale_armor_init,
        trajectory_brush_dragon_scale_armor_set_param,
        trajectory_brush_dragon_scale_armor_stroke_begin,
        trajectory_brush_dragon_scale_armor_render_dab,
        trajectory_brush_dragon_scale_armor_stroke_end,
        .set_seed = trajectory_brush_dragon_scale_armor_seed
    },
    {
        "dry_flat_brush",
        "Dry Bristle Brush",
        "Paint",
        0.0700f,
        2.00f,
        140.00f,
        trajectory_brush_dry_flat_brush_get_info,
        trajectory_brush_dry_flat_brush_init,
        trajectory_brush_dry_flat_brush_set_param,
        trajectory_brush_dry_flat_brush_stroke_begin,
        trajectory_brush_dry_flat_brush_render_dab,
        trajectory_brush_dry_flat_brush_stroke_end,
        .set_seed = trajectory_brush_dry_flat_brush_seed
    },
    {
        "dry_marker",
        "Marcador de feltro seco",
        "Paint",
        0.0600f,
        1.00f,
        150.00f,
        trajectory_brush_dry_marker_get_info,
        trajectory_brush_dry_marker_init,
        trajectory_brush_dry_marker_set_param,
        trajectory_brush_dry_marker_stroke_begin,
        trajectory_brush_dry_marker_render_dab,
        trajectory_brush_dry_marker_stroke_end,
        .set_seed = trajectory_brush_dry_marker_seed
    },
    {
        "drying_pigment",
        "Drying Pigment",
        "Paint Physics",
        0.1000f,
        2.00f,
        120.00f,
        trajectory_brush_drying_pigment_get_info,
        trajectory_brush_drying_pigment_init,
        trajectory_brush_drying_pigment_set_param,
        trajectory_brush_drying_pigment_stroke_begin,
        trajectory_brush_drying_pigment_render_dab,
        trajectory_brush_drying_pigment_stroke_end,
        .set_seed = trajectory_brush_drying_pigment_seed
    },
    {
        "electric_discharge_kirlian",
        "Kirlian Corona Bio-Aura",
        "Bio-Electrical",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_electric_discharge_kirlian_get_info,
        trajectory_brush_electric_discharge_kirlian_init,
        trajectory_brush_electric_discharge_kirlian_set_param,
        trajectory_brush_electric_discharge_kirlian_stroke_begin,
        trajectory_brush_electric_discharge_kirlian_render_dab,
        trajectory_brush_electric_discharge_kirlian_stroke_end,
        .set_seed = trajectory_brush_electric_discharge_kirlian_seed
    },
    {
        "fat_cap",
        "Spray Fat Cap",
        "Airbrush",
        0.0700f,
        0.50f,
        150.00f,
        trajectory_brush_fat_cap_get_info,
        trajectory_brush_fat_cap_init,
        trajectory_brush_fat_cap_set_param,
        trajectory_brush_fat_cap_stroke_begin,
        trajectory_brush_fat_cap_render_dab,
        trajectory_brush_fat_cap_stroke_end,
        trajectory_brush_fat_cap_set_context,
        .set_seed = trajectory_brush_fat_cap_seed
    },
    {
        "felt_marker",
        "Translucent Chisel Marker",
        "Paint",
        0.0800f,
        2.00f,
        140.00f,
        trajectory_brush_felt_marker_get_info,
        trajectory_brush_felt_marker_init,
        trajectory_brush_felt_marker_set_param,
        trajectory_brush_felt_marker_stroke_begin,
        trajectory_brush_felt_marker_render_dab,
        trajectory_brush_felt_marker_stroke_end,
        .set_seed = trajectory_brush_felt_marker_seed
    },
    {
        "ferroelectric_domain_walls",
        "Ferroelectric Domain Walls",
        "Solid State",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_ferroelectric_domain_walls_get_info,
        trajectory_brush_ferroelectric_domain_walls_init,
        trajectory_brush_ferroelectric_domain_walls_set_param,
        trajectory_brush_ferroelectric_domain_walls_stroke_begin,
        trajectory_brush_ferroelectric_domain_walls_render_dab,
        trajectory_brush_ferroelectric_domain_walls_stroke_end,
        .set_seed = trajectory_brush_ferroelectric_domain_walls_seed
    },
    {
        "ferrofluid_magnetic",
        "Ferrofluid Magnetic Spikes",
        "Magnetic Physics",
        0.0500f,
        6.00f,
        150.00f,
        trajectory_brush_ferrofluid_magnetic_get_info,
        trajectory_brush_ferrofluid_magnetic_init,
        trajectory_brush_ferrofluid_magnetic_set_param,
        trajectory_brush_ferrofluid_magnetic_stroke_begin,
        trajectory_brush_ferrofluid_magnetic_render_dab,
        trajectory_brush_ferrofluid_magnetic_stroke_end,
        .set_seed = trajectory_brush_ferrofluid_magnetic_seed
    },
    {
        "fiber_optic_strands",
        "Illuminated Fiber Optics",
        "Optics",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_fiber_optic_strands_get_info,
        trajectory_brush_fiber_optic_strands_init,
        trajectory_brush_fiber_optic_strands_set_param,
        trajectory_brush_fiber_optic_strands_stroke_begin,
        trajectory_brush_fiber_optic_strands_render_dab,
        trajectory_brush_fiber_optic_strands_stroke_end,
        .set_seed = trajectory_brush_fiber_optic_strands_seed
    },
    {
        "fluid_smoke_swirl",
        "Navier-Stokes Fluid Swirl",
        "Fluid Dynamics",
        0.0500f,
        4.00f,
        140.00f,
        trajectory_brush_fluid_smoke_swirl_get_info,
        trajectory_brush_fluid_smoke_swirl_init,
        trajectory_brush_fluid_smoke_swirl_set_param,
        trajectory_brush_fluid_smoke_swirl_stroke_begin,
        trajectory_brush_fluid_smoke_swirl_render_dab,
        trajectory_brush_fluid_smoke_swirl_stroke_end,
        .set_seed = trajectory_brush_fluid_smoke_swirl_seed
    },
    {
        "fountain_pen",
        "Caneta-tinteiro",
        "Inking",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_fountain_pen_get_info,
        trajectory_brush_fountain_pen_init,
        trajectory_brush_fountain_pen_set_param,
        trajectory_brush_fountain_pen_stroke_begin,
        trajectory_brush_fountain_pen_render_dab,
        trajectory_brush_fountain_pen_stroke_end,
        trajectory_brush_fountain_pen_set_context,
        .set_seed = trajectory_brush_fountain_pen_seed
    },
    {
        "fractal_lightning",
        "Lichtenberg Lightning Bolt",
        "Physical Simulation",
        0.0800f,
        4.00f,
        120.00f,
        trajectory_brush_fractal_lightning_get_info,
        trajectory_brush_fractal_lightning_init,
        trajectory_brush_fractal_lightning_set_param,
        trajectory_brush_fractal_lightning_stroke_begin,
        trajectory_brush_fractal_lightning_render_dab,
        trajectory_brush_fractal_lightning_stroke_end,
        .set_seed = trajectory_brush_fractal_lightning_seed
    },
    {
        "glitch_datamosh_matrix",
        "Datamosh Glitch Matrix",
        "Digital FX",
        0.0600f,
        8.00f,
        160.00f,
        trajectory_brush_glitch_datamosh_matrix_get_info,
        trajectory_brush_glitch_datamosh_matrix_init,
        trajectory_brush_glitch_datamosh_matrix_set_param,
        trajectory_brush_glitch_datamosh_matrix_stroke_begin,
        trajectory_brush_glitch_datamosh_matrix_render_dab,
        trajectory_brush_glitch_datamosh_matrix_stroke_end,
        .set_seed = trajectory_brush_glitch_datamosh_matrix_seed
    },
    {
        "gouache_flat",
        "Gouache Flat Brush",
        "Paint",
        0.0700f,
        2.00f,
        140.00f,
        trajectory_brush_gouache_flat_get_info,
        trajectory_brush_gouache_flat_init,
        trajectory_brush_gouache_flat_set_param,
        trajectory_brush_gouache_flat_stroke_begin,
        trajectory_brush_gouache_flat_render_dab,
        trajectory_brush_gouache_flat_stroke_end,
        .set_seed = trajectory_brush_gouache_flat_seed
    },
    {
        "graphite_grade",
        "Grafite 4H a 8B",
        "Sketch",
        0.0600f,
        0.50f,
        150.00f,
        trajectory_brush_graphite_grade_get_info,
        trajectory_brush_graphite_grade_init,
        trajectory_brush_graphite_grade_set_param,
        trajectory_brush_graphite_grade_stroke_begin,
        trajectory_brush_graphite_grade_render_dab,
        trajectory_brush_graphite_grade_stroke_end,
        trajectory_brush_graphite_grade_set_context,
        .set_seed = trajectory_brush_graphite_grade_seed
    },
    {
        "graphite_pencil",
        "Graphite Pencil HB–6B",
        "Sketch",
        0.0700f,
        1.00f,
        80.00f,
        trajectory_brush_graphite_pencil_get_info,
        trajectory_brush_graphite_pencil_init,
        trajectory_brush_graphite_pencil_set_param,
        trajectory_brush_graphite_pencil_stroke_begin,
        trajectory_brush_graphite_pencil_render_dab,
        trajectory_brush_graphite_pencil_stroke_end,
        .set_seed = trajectory_brush_graphite_pencil_seed
    },
    {
        "graphite_side",
        "Lápis deitado",
        "Sketch",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_graphite_side_get_info,
        trajectory_brush_graphite_side_init,
        trajectory_brush_graphite_side_set_param,
        trajectory_brush_graphite_side_stroke_begin,
        trajectory_brush_graphite_side_render_dab,
        trajectory_brush_graphite_side_stroke_end,
        trajectory_brush_graphite_side_set_context,
        .set_seed = trajectory_brush_graphite_side_seed
    },
    {
        "gravitational_lens_einstein",
        "Einstein Gravitational Lens",
        "Relativity",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_gravitational_lens_einstein_get_info,
        trajectory_brush_gravitational_lens_einstein_init,
        trajectory_brush_gravitational_lens_einstein_set_param,
        trajectory_brush_gravitational_lens_einstein_stroke_begin,
        trajectory_brush_gravitational_lens_einstein_render_dab,
        trajectory_brush_gravitational_lens_einstein_stroke_end,
        .set_seed = trajectory_brush_gravitational_lens_einstein_seed
    },
    {
        "gravity_drip",
        "Gravity Drip Paint",
        "Paint Physics",
        0.0800f,
        3.00f,
        100.00f,
        trajectory_brush_gravity_drip_get_info,
        trajectory_brush_gravity_drip_init,
        trajectory_brush_gravity_drip_set_param,
        trajectory_brush_gravity_drip_stroke_begin,
        trajectory_brush_gravity_drip_render_dab,
        trajectory_brush_gravity_drip_stroke_end,
        .set_seed = trajectory_brush_gravity_drip_seed
    },
    {
        "height_relief",
        "Accumulating Height Relief",
        "Impasto",
        0.0600f,
        2.00f,
        120.00f,
        trajectory_brush_height_relief_get_info,
        trajectory_brush_height_relief_init,
        trajectory_brush_height_relief_set_param,
        trajectory_brush_height_relief_stroke_begin,
        trajectory_brush_height_relief_render_dab,
        trajectory_brush_height_relief_stroke_end,
        .set_seed = trajectory_brush_height_relief_seed
    },
    {
        "holographic_interference",
        "Diffraction Rainbow Foil",
        "Optics",
        0.0500f,
        5.00f,
        150.00f,
        trajectory_brush_holographic_interference_get_info,
        trajectory_brush_holographic_interference_init,
        trajectory_brush_holographic_interference_set_param,
        trajectory_brush_holographic_interference_stroke_begin,
        trajectory_brush_holographic_interference_render_dab,
        trajectory_brush_holographic_interference_stroke_end,
        .set_seed = trajectory_brush_holographic_interference_seed
    },
    {
        "holographic_stereogram",
        "Autostereogram Lenticular",
        "Holography",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_holographic_stereogram_get_info,
        trajectory_brush_holographic_stereogram_init,
        trajectory_brush_holographic_stereogram_set_param,
        trajectory_brush_holographic_stereogram_stroke_begin,
        trajectory_brush_holographic_stereogram_render_dab,
        trajectory_brush_holographic_stereogram_stroke_end,
        .set_seed = trajectory_brush_holographic_stereogram_seed
    },
    {
        "impasto_knife",
        "Espátula de pintura",
        "Paint",
        0.0600f,
        0.50f,
        150.00f,
        trajectory_brush_impasto_knife_get_info,
        trajectory_brush_impasto_knife_init,
        trajectory_brush_impasto_knife_set_param,
        trajectory_brush_impasto_knife_stroke_begin,
        trajectory_brush_impasto_knife_render_dab,
        trajectory_brush_impasto_knife_stroke_end,
        trajectory_brush_impasto_knife_set_context,
        .set_seed = trajectory_brush_impasto_knife_seed
    },
    {
        "impasto_oil",
        "Óleo com cerdas e relevo",
        "Paint",
        0.0600f,
        0.50f,
        150.00f,
        trajectory_brush_impasto_oil_get_info,
        trajectory_brush_impasto_oil_init,
        trajectory_brush_impasto_oil_set_param,
        trajectory_brush_impasto_oil_stroke_begin,
        trajectory_brush_impasto_oil_render_dab,
        trajectory_brush_impasto_oil_stroke_end,
        trajectory_brush_impasto_oil_set_context,
        .set_seed = trajectory_brush_impasto_oil_seed
    },
    {
        "iridescent_soap_bubble",
        "Iridescent Soap Bubbles",
        "Optics",
        0.0600f,
        8.00f,
        160.00f,
        trajectory_brush_iridescent_soap_bubble_get_info,
        trajectory_brush_iridescent_soap_bubble_init,
        trajectory_brush_iridescent_soap_bubble_set_param,
        trajectory_brush_iridescent_soap_bubble_stroke_begin,
        trajectory_brush_iridescent_soap_bubble_render_dab,
        trajectory_brush_iridescent_soap_bubble_stroke_end,
        .set_seed = trajectory_brush_iridescent_soap_bubble_seed
    },
    {
        "kneaded_eraser",
        "Borracha limpa-tipos",
        "Sketch",
        0.0800f,
        0.50f,
        150.00f,
        trajectory_brush_kneaded_eraser_get_info,
        trajectory_brush_kneaded_eraser_init,
        trajectory_brush_kneaded_eraser_set_param,
        trajectory_brush_kneaded_eraser_stroke_begin,
        trajectory_brush_kneaded_eraser_render_dab,
        trajectory_brush_kneaded_eraser_stroke_end,
        trajectory_brush_kneaded_eraser_set_context,
        .preview_ink = 1,
        .set_seed = trajectory_brush_kneaded_eraser_seed
    },
    {
        "lichen_symbiosis",
        "Symbiotic Lichen Colony",
        "Botanical",
        0.0500f,
        6.00f,
        150.00f,
        trajectory_brush_lichen_symbiosis_get_info,
        trajectory_brush_lichen_symbiosis_init,
        trajectory_brush_lichen_symbiosis_set_param,
        trajectory_brush_lichen_symbiosis_stroke_begin,
        trajectory_brush_lichen_symbiosis_render_dab,
        trajectory_brush_lichen_symbiosis_stroke_end,
        .set_seed = trajectory_brush_lichen_symbiosis_seed
    },
    {
        "liquid_mercury_chrome",
        "Molten Liquid Mercury",
        "Fluid Metal",
        0.0500f,
        5.00f,
        140.00f,
        trajectory_brush_liquid_mercury_chrome_get_info,
        trajectory_brush_liquid_mercury_chrome_init,
        trajectory_brush_liquid_mercury_chrome_set_param,
        trajectory_brush_liquid_mercury_chrome_stroke_begin,
        trajectory_brush_liquid_mercury_chrome_render_dab,
        trajectory_brush_liquid_mercury_chrome_stroke_end,
        .set_seed = trajectory_brush_liquid_mercury_chrome_seed
    },
    {
        "liquify_warp",
        "Liquify Warp",
        "Distort",
        0.0500f,
        6.00f,
        160.00f,
        trajectory_brush_liquify_warp_get_info,
        trajectory_brush_liquify_warp_init,
        trajectory_brush_liquify_warp_set_param,
        trajectory_brush_liquify_warp_stroke_begin,
        trajectory_brush_liquify_warp_render_dab,
        trajectory_brush_liquify_warp_stroke_end,
        .preview_ink = 1,
        .set_seed = trajectory_brush_liquify_warp_seed
    },
    {
        "magma_crust_tectonic",
        "Volcanic Magma Fissures",
        "Geology",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_magma_crust_tectonic_get_info,
        trajectory_brush_magma_crust_tectonic_init,
        trajectory_brush_magma_crust_tectonic_set_param,
        trajectory_brush_magma_crust_tectonic_stroke_begin,
        trajectory_brush_magma_crust_tectonic_render_dab,
        trajectory_brush_magma_crust_tectonic_stroke_end,
        .set_seed = trajectory_brush_magma_crust_tectonic_seed
    },
    {
        "magnetohydrodynamic_dynamo",
        "Planetary Geodynamo Plasma",
        "Geophysics",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_magnetohydrodynamic_dynamo_get_info,
        trajectory_brush_magnetohydrodynamic_dynamo_init,
        trajectory_brush_magnetohydrodynamic_dynamo_set_param,
        trajectory_brush_magnetohydrodynamic_dynamo_stroke_begin,
        trajectory_brush_magnetohydrodynamic_dynamo_render_dab,
        trajectory_brush_magnetohydrodynamic_dynamo_stroke_end,
        .set_seed = trajectory_brush_magnetohydrodynamic_dynamo_seed
    },
    {
        "metamaterial_invisibility",
        "Metamaterial Invisibility Cloak",
        "Metamaterials",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_metamaterial_invisibility_get_info,
        trajectory_brush_metamaterial_invisibility_init,
        trajectory_brush_metamaterial_invisibility_set_param,
        trajectory_brush_metamaterial_invisibility_stroke_begin,
        trajectory_brush_metamaterial_invisibility_render_dab,
        trajectory_brush_metamaterial_invisibility_stroke_end,
        .set_seed = trajectory_brush_metamaterial_invisibility_seed
    },
    {
        "meteor_shower_bolide",
        "Hypersonic Meteor Bolide",
        "Astronomy",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_meteor_shower_bolide_get_info,
        trajectory_brush_meteor_shower_bolide_init,
        trajectory_brush_meteor_shower_bolide_set_param,
        trajectory_brush_meteor_shower_bolide_stroke_begin,
        trajectory_brush_meteor_shower_bolide_render_dab,
        trajectory_brush_meteor_shower_bolide_stroke_end,
        .set_seed = trajectory_brush_meteor_shower_bolide_seed
    },
    {
        "moire_interference_silk",
        "Woven Silk Moiré Waves",
        "Textiles",
        0.0500f,
        6.00f,
        150.00f,
        trajectory_brush_moire_interference_silk_get_info,
        trajectory_brush_moire_interference_silk_init,
        trajectory_brush_moire_interference_silk_set_param,
        trajectory_brush_moire_interference_silk_stroke_begin,
        trajectory_brush_moire_interference_silk_render_dab,
        trajectory_brush_moire_interference_silk_stroke_end,
        .set_seed = trajectory_brush_moire_interference_silk_seed
    },
    {
        "mycelium_hyphae",
        "Bioluminescent Mycelium",
        "Living Simulation",
        0.0500f,
        5.00f,
        140.00f,
        trajectory_brush_mycelium_hyphae_get_info,
        trajectory_brush_mycelium_hyphae_init,
        trajectory_brush_mycelium_hyphae_set_param,
        trajectory_brush_mycelium_hyphae_stroke_begin,
        trajectory_brush_mycelium_hyphae_render_dab,
        trajectory_brush_mycelium_hyphae_stroke_end,
        .set_seed = trajectory_brush_mycelium_hyphae_seed
    },
    {
        "nebula_stellar_birth",
        "Cosmic Stellar Cradle",
        "Cosmic",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_nebula_stellar_birth_get_info,
        trajectory_brush_nebula_stellar_birth_init,
        trajectory_brush_nebula_stellar_birth_set_param,
        trajectory_brush_nebula_stellar_birth_stroke_begin,
        trajectory_brush_nebula_stellar_birth_render_dab,
        trajectory_brush_nebula_stellar_birth_stroke_end,
        .set_seed = trajectory_brush_nebula_stellar_birth_seed
    },
    {
        "neon_cyber_circuit",
        "Cybernetic PCB Traces",
        "Cyberpunk",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_neon_cyber_circuit_get_info,
        trajectory_brush_neon_cyber_circuit_init,
        trajectory_brush_neon_cyber_circuit_set_param,
        trajectory_brush_neon_cyber_circuit_stroke_begin,
        trajectory_brush_neon_cyber_circuit_render_dab,
        trajectory_brush_neon_cyber_circuit_stroke_end,
        .set_seed = trajectory_brush_neon_cyber_circuit_seed
    },
    {
        "neon_glow",
        "Neon Glow & Plasma",
        "Special FX",
        0.0500f,
        4.00f,
        140.00f,
        trajectory_brush_neon_glow_get_info,
        trajectory_brush_neon_glow_init,
        trajectory_brush_neon_glow_set_param,
        trajectory_brush_neon_glow_stroke_begin,
        trajectory_brush_neon_glow_render_dab,
        trajectory_brush_neon_glow_stroke_end,
        .set_seed = trajectory_brush_neon_glow_seed
    },
    {
        "origami_kaleido",
        "Poincare Origami Kaleidoscope",
        "Sacred Geometry",
        0.0500f,
        8.00f,
        180.00f,
        trajectory_brush_origami_kaleido_get_info,
        trajectory_brush_origami_kaleido_init,
        trajectory_brush_origami_kaleido_set_param,
        trajectory_brush_origami_kaleido_stroke_begin,
        trajectory_brush_origami_kaleido_render_dab,
        trajectory_brush_origami_kaleido_stroke_end,
        .set_seed = trajectory_brush_origami_kaleido_seed
    },
    {
        "parametric",
        "Paramétrico",
        "Paint",
        0.1000f,
        2.00f,
        120.00f,
        trajectory_brush_parametric_get_info,
        .render_segment = trajectory_brush_parametric_render_segment,
        .set_seed = trajectory_brush_parametric_seed
    },
    {
        "particle_spray",
        "Particle Airbrush Splatter",
        "Airbrush",
        0.0500f,
        8.00f,
        150.00f,
        trajectory_brush_particle_spray_get_info,
        trajectory_brush_particle_spray_init,
        trajectory_brush_particle_spray_set_param,
        trajectory_brush_particle_spray_stroke_begin,
        trajectory_brush_particle_spray_render_dab,
        trajectory_brush_particle_spray_stroke_end,
        .set_seed = trajectory_brush_particle_spray_seed
    },
    {
        "peacock_feather_barbules",
        "Peacock Feather Eyespot",
        "Photonic Bio",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_peacock_feather_barbules_get_info,
        trajectory_brush_peacock_feather_barbules_init,
        trajectory_brush_peacock_feather_barbules_set_param,
        trajectory_brush_peacock_feather_barbules_stroke_begin,
        trajectory_brush_peacock_feather_barbules_render_dab,
        trajectory_brush_peacock_feather_barbules_stroke_end,
        .set_seed = trajectory_brush_peacock_feather_barbules_seed
    },
    {
        "pixel_dither",
        "Pixel Dither Shading",
        "Pixel Art",
        0.0500f,
        2.00f,
        80.00f,
        trajectory_brush_pixel_dither_get_info,
        trajectory_brush_pixel_dither_init,
        trajectory_brush_pixel_dither_set_param,
        trajectory_brush_pixel_dither_stroke_begin,
        trajectory_brush_pixel_dither_render_dab,
        trajectory_brush_pixel_dither_stroke_end,
        .set_seed = trajectory_brush_pixel_dither_seed
    },
    {
        "plasma_ball_arc",
        "Tesla Plasma Globe",
        "Electrical",
        0.0600f,
        6.00f,
        140.00f,
        trajectory_brush_plasma_ball_arc_get_info,
        trajectory_brush_plasma_ball_arc_init,
        trajectory_brush_plasma_ball_arc_set_param,
        trajectory_brush_plasma_ball_arc_stroke_begin,
        trajectory_brush_plasma_ball_arc_render_dab,
        trajectory_brush_plasma_ball_arc_stroke_end,
        .set_seed = trajectory_brush_plasma_ball_arc_seed
    },
    {
        "poster_marker",
        "Marcador de cartazismo",
        "Paint",
        0.0600f,
        1.00f,
        150.00f,
        trajectory_brush_poster_marker_get_info,
        trajectory_brush_poster_marker_init,
        trajectory_brush_poster_marker_set_param,
        trajectory_brush_poster_marker_stroke_begin,
        trajectory_brush_poster_marker_render_dab,
        trajectory_brush_poster_marker_stroke_end,
        .set_seed = trajectory_brush_poster_marker_seed
    },
    {
        "powder_pastel",
        "Pastel seco em pó",
        "Sketch",
        0.0700f,
        0.50f,
        150.00f,
        trajectory_brush_powder_pastel_get_info,
        trajectory_brush_powder_pastel_init,
        trajectory_brush_powder_pastel_set_param,
        trajectory_brush_powder_pastel_stroke_begin,
        trajectory_brush_powder_pastel_render_dab,
        trajectory_brush_powder_pastel_stroke_end,
        trajectory_brush_powder_pastel_set_context,
        .set_seed = trajectory_brush_powder_pastel_seed
    },
    {
        "prismatic_refract_kaleidoscope",
        "Specular Mirror Kaleidoscope",
        "Geometric Optics",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_prismatic_refract_kaleidoscope_get_info,
        trajectory_brush_prismatic_refract_kaleidoscope_init,
        trajectory_brush_prismatic_refract_kaleidoscope_set_param,
        trajectory_brush_prismatic_refract_kaleidoscope_stroke_begin,
        trajectory_brush_prismatic_refract_kaleidoscope_render_dab,
        trajectory_brush_prismatic_refract_kaleidoscope_stroke_end,
        .set_seed = trajectory_brush_prismatic_refract_kaleidoscope_seed
    },
    {
        "quantum_chroma_tunnel",
        "Quantum Event Horizon Lensing",
        "Astrophysics VFX",
        0.0500f,
        6.00f,
        160.00f,
        trajectory_brush_quantum_chroma_tunnel_get_info,
        trajectory_brush_quantum_chroma_tunnel_init,
        trajectory_brush_quantum_chroma_tunnel_set_param,
        trajectory_brush_quantum_chroma_tunnel_stroke_begin,
        trajectory_brush_quantum_chroma_tunnel_render_dab,
        trajectory_brush_quantum_chroma_tunnel_stroke_end,
        .set_seed = trajectory_brush_quantum_chroma_tunnel_seed
    },
    {
        "quantum_probability_cloud",
        "Quantum Probability Orbital",
        "Quantum Physics",
        0.0500f,
        6.00f,
        150.00f,
        trajectory_brush_quantum_probability_cloud_get_info,
        trajectory_brush_quantum_probability_cloud_init,
        trajectory_brush_quantum_probability_cloud_set_param,
        trajectory_brush_quantum_probability_cloud_stroke_begin,
        trajectory_brush_quantum_probability_cloud_render_dab,
        trajectory_brush_quantum_probability_cloud_stroke_end,
        .set_seed = trajectory_brush_quantum_probability_cloud_seed
    },
    {
        "radioactive_cloud_chamber",
        "Wilson Cloud Chamber",
        "Nuclear Physics",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_radioactive_cloud_chamber_get_info,
        trajectory_brush_radioactive_cloud_chamber_init,
        trajectory_brush_radioactive_cloud_chamber_set_param,
        trajectory_brush_radioactive_cloud_chamber_stroke_begin,
        trajectory_brush_radioactive_cloud_chamber_render_dab,
        trajectory_brush_radioactive_cloud_chamber_stroke_end,
        .set_seed = trajectory_brush_radioactive_cloud_chamber_seed
    },
    {
        "reaction_diffusion",
        "Turing Reaction-Diffusion",
        "Organic Simulation",
        0.0500f,
        6.00f,
        160.00f,
        trajectory_brush_reaction_diffusion_get_info,
        trajectory_brush_reaction_diffusion_init,
        trajectory_brush_reaction_diffusion_set_param,
        trajectory_brush_reaction_diffusion_stroke_begin,
        trajectory_brush_reaction_diffusion_render_dab,
        trajectory_brush_reaction_diffusion_stroke_end,
        .set_seed = trajectory_brush_reaction_diffusion_seed
    },
    {
        "rollerball_pen",
        "Caneta rollerball",
        "Inking",
        0.0600f,
        0.50f,
        150.00f,
        trajectory_brush_rollerball_pen_get_info,
        trajectory_brush_rollerball_pen_init,
        trajectory_brush_rollerball_pen_set_param,
        trajectory_brush_rollerball_pen_stroke_begin,
        trajectory_brush_rollerball_pen_render_dab,
        trajectory_brush_rollerball_pen_stroke_end,
        trajectory_brush_rollerball_pen_set_context,
        .set_seed = trajectory_brush_rollerball_pen_seed
    },
    {
        "sand_dune_ripples",
        "Desert Sand Dune Ripples",
        "Sedimentary",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_sand_dune_ripples_get_info,
        trajectory_brush_sand_dune_ripples_init,
        trajectory_brush_sand_dune_ripples_set_param,
        trajectory_brush_sand_dune_ripples_stroke_begin,
        trajectory_brush_sand_dune_ripples_render_dab,
        trajectory_brush_sand_dune_ripples_stroke_end,
        .set_seed = trajectory_brush_sand_dune_ripples_seed
    },
    {
        "sand_sim",
        "Falling Sand Physics",
        "Special FX",
        0.0500f,
        6.00f,
        100.00f,
        trajectory_brush_sand_sim_get_info,
        trajectory_brush_sand_sim_init,
        trajectory_brush_sand_sim_set_param,
        trajectory_brush_sand_sim_stroke_begin,
        trajectory_brush_sand_sim_render_dab,
        trajectory_brush_sand_sim_stroke_end,
        .set_seed = trajectory_brush_sand_sim_seed
    },
    {
        "sign_painter",
        "Pincel de letrista",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_sign_painter_get_info,
        trajectory_brush_sign_painter_init,
        trajectory_brush_sign_painter_set_param,
        trajectory_brush_sign_painter_stroke_begin,
        trajectory_brush_sign_painter_render_dab,
        trajectory_brush_sign_painter_stroke_end,
        trajectory_brush_sign_painter_set_context,
        .set_seed = trajectory_brush_sign_painter_seed
    },
    {
        "skinny_cap",
        "Spray Skinny Cap",
        "Airbrush",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_skinny_cap_get_info,
        trajectory_brush_skinny_cap_init,
        trajectory_brush_skinny_cap_set_param,
        trajectory_brush_skinny_cap_stroke_begin,
        trajectory_brush_skinny_cap_render_dab,
        trajectory_brush_skinny_cap_stroke_end,
        trajectory_brush_skinny_cap_set_context,
        .set_seed = trajectory_brush_skinny_cap_seed
    },
    {
        "slime_mold_physarum",
        "Physarum Slime Bio-Network",
        "Bio-Simulation",
        0.0500f,
        6.00f,
        130.00f,
        trajectory_brush_slime_mold_physarum_get_info,
        trajectory_brush_slime_mold_physarum_init,
        trajectory_brush_slime_mold_physarum_set_param,
        trajectory_brush_slime_mold_physarum_stroke_begin,
        trajectory_brush_slime_mold_physarum_render_dab,
        trajectory_brush_slime_mold_physarum_stroke_end,
        .set_seed = trajectory_brush_slime_mold_physarum_seed
    },
    {
        "smoke_ring_vortex",
        "Toroidal Vortex Smoke Ring",
        "Fluid Dynamics",
        0.4800f,
        8.00f,
        160.00f,
        trajectory_brush_smoke_ring_vortex_get_info,
        trajectory_brush_smoke_ring_vortex_init,
        trajectory_brush_smoke_ring_vortex_set_param,
        trajectory_brush_smoke_ring_vortex_stroke_begin,
        trajectory_brush_smoke_ring_vortex_render_dab,
        trajectory_brush_smoke_ring_vortex_stroke_end,
        .set_seed = trajectory_brush_smoke_ring_vortex_seed
    },
    {
        "soft_pastel",
        "Soft Pastel Stick",
        "Sketch",
        0.0800f,
        2.00f,
        120.00f,
        trajectory_brush_soft_pastel_get_info,
        trajectory_brush_soft_pastel_init,
        trajectory_brush_soft_pastel_set_param,
        trajectory_brush_soft_pastel_stroke_begin,
        trajectory_brush_soft_pastel_render_dab,
        trajectory_brush_soft_pastel_stroke_end,
        .set_seed = trajectory_brush_soft_pastel_seed
    },
    {
        "solar_flare_prominence",
        "Solar Coronal Prominence",
        "Heliophysics",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_solar_flare_prominence_get_info,
        trajectory_brush_solar_flare_prominence_init,
        trajectory_brush_solar_flare_prominence_set_param,
        trajectory_brush_solar_flare_prominence_stroke_begin,
        trajectory_brush_solar_flare_prominence_render_dab,
        trajectory_brush_solar_flare_prominence_stroke_end,
        .set_seed = trajectory_brush_solar_flare_prominence_seed
    },
    {
        "sonoluminescence_bubble",
        "Sonoluminescence Flash",
        "Acousto-Optics",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_sonoluminescence_bubble_get_info,
        trajectory_brush_sonoluminescence_bubble_init,
        trajectory_brush_sonoluminescence_bubble_set_param,
        trajectory_brush_sonoluminescence_bubble_stroke_begin,
        trajectory_brush_sonoluminescence_bubble_render_dab,
        trajectory_brush_sonoluminescence_bubble_stroke_end,
        .set_seed = trajectory_brush_sonoluminescence_bubble_seed
    },
    {
        "soundwave_cymatics",
        "Chladni Acoustic Cymatics",
        "Acoustics",
        0.4800f,
        6.00f,
        150.00f,
        trajectory_brush_soundwave_cymatics_get_info,
        trajectory_brush_soundwave_cymatics_init,
        trajectory_brush_soundwave_cymatics_set_param,
        trajectory_brush_soundwave_cymatics_stroke_begin,
        trajectory_brush_soundwave_cymatics_render_dab,
        trajectory_brush_soundwave_cymatics_stroke_end,
        .set_seed = trajectory_brush_soundwave_cymatics_seed
    },
    {
        "studio_airbrush",
        "Aerógrafo profissional",
        "Airbrush",
        0.0400f,
        0.50f,
        150.00f,
        trajectory_brush_studio_airbrush_get_info,
        trajectory_brush_studio_airbrush_init,
        trajectory_brush_studio_airbrush_set_param,
        trajectory_brush_studio_airbrush_stroke_begin,
        trajectory_brush_studio_airbrush_render_dab,
        trajectory_brush_studio_airbrush_stroke_end,
        trajectory_brush_studio_airbrush_set_context,
        .set_seed = trajectory_brush_studio_airbrush_seed
    },
    {
        "sumi_ink",
        "Sumi-e de cerdas",
        "Inking",
        0.0400f,
        0.50f,
        150.00f,
        trajectory_brush_sumi_ink_get_info,
        trajectory_brush_sumi_ink_init,
        trajectory_brush_sumi_ink_set_param,
        trajectory_brush_sumi_ink_stroke_begin,
        trajectory_brush_sumi_ink_render_dab,
        trajectory_brush_sumi_ink_stroke_end,
        trajectory_brush_sumi_ink_set_context,
        .set_seed = trajectory_brush_sumi_ink_seed
    },
    {
        "superfluid_helium_vortices",
        "Superfluid Quantum Vortices",
        "Quantum Fluid",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_superfluid_helium_vortices_get_info,
        trajectory_brush_superfluid_helium_vortices_init,
        trajectory_brush_superfluid_helium_vortices_set_param,
        trajectory_brush_superfluid_helium_vortices_stroke_begin,
        trajectory_brush_superfluid_helium_vortices_render_dab,
        trajectory_brush_superfluid_helium_vortices_stroke_end,
        .set_seed = trajectory_brush_superfluid_helium_vortices_seed
    },
    {
        "supernova_shockwave",
        "Supernova Shockwave",
        "Astrophysics",
        0.0600f,
        8.00f,
        160.00f,
        trajectory_brush_supernova_shockwave_get_info,
        trajectory_brush_supernova_shockwave_init,
        trajectory_brush_supernova_shockwave_set_param,
        trajectory_brush_supernova_shockwave_stroke_begin,
        trajectory_brush_supernova_shockwave_render_dab,
        trajectory_brush_supernova_shockwave_stroke_end,
        .set_seed = trajectory_brush_supernova_shockwave_seed
    },
    {
        "thermal_pyro",
        "Blackbody Pyro Heat",
        "Thermodynamics",
        0.0500f,
        5.00f,
        150.00f,
        trajectory_brush_thermal_pyro_get_info,
        trajectory_brush_thermal_pyro_init,
        trajectory_brush_thermal_pyro_set_param,
        trajectory_brush_thermal_pyro_stroke_begin,
        trajectory_brush_thermal_pyro_render_dab,
        trajectory_brush_thermal_pyro_stroke_end,
        .set_seed = trajectory_brush_thermal_pyro_seed
    },
    {
        "topographic_contour_isolines",
        "Topographic Contour Isolines",
        "Cartography",
        0.0500f,
        8.00f,
        160.00f,
        trajectory_brush_topographic_contour_isolines_get_info,
        trajectory_brush_topographic_contour_isolines_init,
        trajectory_brush_topographic_contour_isolines_set_param,
        trajectory_brush_topographic_contour_isolines_stroke_begin,
        trajectory_brush_topographic_contour_isolines_render_dab,
        trajectory_brush_topographic_contour_isolines_stroke_end,
        .set_seed = trajectory_brush_topographic_contour_isolines_seed
    },
    {
        "voronoi_mosaic",
        "Voronoi Crystal Stained Glass",
        "Cellular Geometry",
        0.0600f,
        8.00f,
        160.00f,
        trajectory_brush_voronoi_mosaic_get_info,
        trajectory_brush_voronoi_mosaic_init,
        trajectory_brush_voronoi_mosaic_set_param,
        trajectory_brush_voronoi_mosaic_stroke_begin,
        trajectory_brush_voronoi_mosaic_render_dab,
        trajectory_brush_voronoi_mosaic_stroke_end,
        .set_seed = trajectory_brush_voronoi_mosaic_seed
    },
    {
        "watercolor_bleed",
        "Watercolor Bleed Wash",
        "Watercolor",
        0.0500f,
        6.00f,
        160.00f,
        trajectory_brush_watercolor_bleed_get_info,
        trajectory_brush_watercolor_bleed_init,
        trajectory_brush_watercolor_bleed_set_param,
        trajectory_brush_watercolor_bleed_stroke_begin,
        trajectory_brush_watercolor_bleed_render_dab,
        trajectory_brush_watercolor_bleed_stroke_end,
        .set_seed = trajectory_brush_watercolor_bleed_seed
    },
    {
        "wax_crayon",
        "Wax Crayon",
        "Sketch",
        0.0800f,
        2.00f,
        100.00f,
        trajectory_brush_wax_crayon_get_info,
        trajectory_brush_wax_crayon_init,
        trajectory_brush_wax_crayon_set_param,
        trajectory_brush_wax_crayon_stroke_begin,
        trajectory_brush_wax_crayon_render_dab,
        trajectory_brush_wax_crayon_stroke_end,
        .set_seed = trajectory_brush_wax_crayon_seed
    },
    {
        "worn_crayon",
        "Giz de cera com desgaste",
        "Sketch",
        0.0600f,
        0.50f,
        150.00f,
        trajectory_brush_worn_crayon_get_info,
        trajectory_brush_worn_crayon_init,
        trajectory_brush_worn_crayon_set_param,
        trajectory_brush_worn_crayon_stroke_begin,
        trajectory_brush_worn_crayon_render_dab,
        trajectory_brush_worn_crayon_stroke_end,
        trajectory_brush_worn_crayon_set_context,
        .set_seed = trajectory_brush_worn_crayon_seed
    },
    {
        "xray_radiography_bone",
        "Skeletal X-Ray Radiography",
        "Medical FX",
        0.0500f,
        6.00f,
        140.00f,
        trajectory_brush_xray_radiography_bone_get_info,
        trajectory_brush_xray_radiography_bone_init,
        trajectory_brush_xray_radiography_bone_set_param,
        trajectory_brush_xray_radiography_bone_stroke_begin,
        trajectory_brush_xray_radiography_bone_render_dab,
        trajectory_brush_xray_radiography_bone_stroke_end,
        .set_seed = trajectory_brush_xray_radiography_bone_seed
    },
    {
        "rigger",
        "Rigger · filete longo",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_rigger_get_info,
        trajectory_brush_rigger_init,
        trajectory_brush_rigger_set_param,
        trajectory_brush_rigger_stroke_begin,
        trajectory_brush_rigger_render_dab,
        trajectory_brush_rigger_stroke_end,
        trajectory_brush_rigger_set_context,
        .set_seed = trajectory_brush_rigger_seed
    },
    {
        "filbert",
        "Língua de gato · Filbert",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_filbert_get_info,
        trajectory_brush_filbert_init,
        trajectory_brush_filbert_set_param,
        trajectory_brush_filbert_stroke_begin,
        trajectory_brush_filbert_render_dab,
        trajectory_brush_filbert_stroke_end,
        trajectory_brush_filbert_set_context,
        .set_seed = trajectory_brush_filbert_seed
    },
    {
        "natural_fan",
        "Leque natural",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_natural_fan_get_info,
        trajectory_brush_natural_fan_init,
        trajectory_brush_natural_fan_set_param,
        trajectory_brush_natural_fan_stroke_begin,
        trajectory_brush_natural_fan_render_dab,
        trajectory_brush_natural_fan_stroke_end,
        trajectory_brush_natural_fan_set_context,
        .set_seed = trajectory_brush_natural_fan_seed
    },
    {
        "worn_flat",
        "Trincha desgastada",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_worn_flat_get_info,
        trajectory_brush_worn_flat_init,
        trajectory_brush_worn_flat_set_param,
        trajectory_brush_worn_flat_stroke_begin,
        trajectory_brush_worn_flat_render_dab,
        trajectory_brush_worn_flat_stroke_end,
        trajectory_brush_worn_flat_set_context,
        .set_seed = trajectory_brush_worn_flat_seed
    },
    {
        "pinstriping",
        "Pinstriping · espada",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_pinstriping_get_info,
        trajectory_brush_pinstriping_init,
        trajectory_brush_pinstriping_set_param,
        trajectory_brush_pinstriping_stroke_begin,
        trajectory_brush_pinstriping_render_dab,
        trajectory_brush_pinstriping_stroke_end,
        trajectory_brush_pinstriping_set_context,
        .set_seed = trajectory_brush_pinstriping_seed
    },
    {
        "rake_brush",
        "Pincel pente",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_rake_brush_get_info,
        trajectory_brush_rake_brush_init,
        trajectory_brush_rake_brush_set_param,
        trajectory_brush_rake_brush_stroke_begin,
        trajectory_brush_rake_brush_render_dab,
        trajectory_brush_rake_brush_stroke_end,
        trajectory_brush_rake_brush_set_context,
        .set_seed = trajectory_brush_rake_brush_seed
    },
    {
        "mop_brush",
        "Mop · ponta macia",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_mop_brush_get_info,
        trajectory_brush_mop_brush_init,
        trajectory_brush_mop_brush_set_param,
        trajectory_brush_mop_brush_stroke_begin,
        trajectory_brush_mop_brush_render_dab,
        trajectory_brush_mop_brush_stroke_end,
        trajectory_brush_mop_brush_set_context,
        .set_seed = trajectory_brush_mop_brush_seed
    },
    {
        "splatter_brush",
        "Escova de respingos",
        "Paint",
        0.2400f,
        0.50f,
        150.00f,
        trajectory_brush_splatter_brush_get_info,
        trajectory_brush_splatter_brush_init,
        trajectory_brush_splatter_brush_set_param,
        trajectory_brush_splatter_brush_stroke_begin,
        trajectory_brush_splatter_brush_render_dab,
        trajectory_brush_splatter_brush_stroke_end,
        trajectory_brush_splatter_brush_set_context,
        .set_seed = trajectory_brush_splatter_brush_seed
    },
    {
        "silverpoint",
        "Ponta de prata",
        "Paint",
        0.0500f,
        0.50f,
        150.00f,
        trajectory_brush_silverpoint_get_info,
        trajectory_brush_silverpoint_init,
        trajectory_brush_silverpoint_set_param,
        trajectory_brush_silverpoint_stroke_begin,
        trajectory_brush_silverpoint_render_dab,
        trajectory_brush_silverpoint_stroke_end,
        trajectory_brush_silverpoint_set_context,
        .set_seed = trajectory_brush_silverpoint_seed
    },
    {
        "technical_pen",
        "Caneta técnica capilar",
        "Paint",
        0.0700f,
        0.50f,
        150.00f,
        trajectory_brush_technical_pen_get_info,
        trajectory_brush_technical_pen_init,
        trajectory_brush_technical_pen_set_param,
        trajectory_brush_technical_pen_stroke_begin,
        trajectory_brush_technical_pen_render_dab,
        trajectory_brush_technical_pen_stroke_end,
        trajectory_brush_technical_pen_set_context,
        .set_seed = trajectory_brush_technical_pen_seed
    },
    {
        "sea_sponge",
        "Esponja natural",
        "Paint",
        0.2200f,
        0.50f,
        150.00f,
        trajectory_brush_sea_sponge_get_info,
        trajectory_brush_sea_sponge_init,
        trajectory_brush_sea_sponge_set_param,
        trajectory_brush_sea_sponge_stroke_begin,
        trajectory_brush_sea_sponge_render_dab,
        trajectory_brush_sea_sponge_stroke_end,
        trajectory_brush_sea_sponge_set_context,
        .set_seed = trajectory_brush_sea_sponge_seed
    },
    {
        "screen_squeegee",
        "Rodo de serigrafia",
        "Paint",
        0.0600f,
        0.50f,
        150.00f,
        trajectory_brush_screen_squeegee_get_info,
        trajectory_brush_screen_squeegee_init,
        trajectory_brush_screen_squeegee_set_param,
        trajectory_brush_screen_squeegee_stroke_begin,
        trajectory_brush_screen_squeegee_render_dab,
        trajectory_brush_screen_squeegee_stroke_end,
        trajectory_brush_screen_squeegee_set_context,
        .set_seed = trajectory_brush_screen_squeegee_seed
    },
    {
        "oil_stick",
        "Bastão de tinta oleosa",
        "Paint",
        0.0700f,
        0.50f,
        150.00f,
        trajectory_brush_oil_stick_get_info,
        trajectory_brush_oil_stick_init,
        trajectory_brush_oil_stick_set_param,
        trajectory_brush_oil_stick_stroke_begin,
        trajectory_brush_oil_stick_render_dab,
        trajectory_brush_oil_stick_stroke_end,
        trajectory_brush_oil_stick_set_context,
        .set_seed = trajectory_brush_oil_stick_seed
    },
    {
        "pigment_putty",
        "Massa pigmentada",
        "Paint",
        0.0800f,
        0.50f,
        150.00f,
        trajectory_brush_pigment_putty_get_info,
        trajectory_brush_pigment_putty_init,
        trajectory_brush_pigment_putty_set_param,
        trajectory_brush_pigment_putty_stroke_begin,
        trajectory_brush_pigment_putty_render_dab,
        trajectory_brush_pigment_putty_stroke_end,
        trajectory_brush_pigment_putty_set_context,
        .set_seed = trajectory_brush_pigment_putty_seed
    },
};


const native_brush_t *native_find_trajectory_brush(const char *id) {
    if (!id) return 0;
    for (int i = 0; i < native_get_brush_count(); i++)
        if (!strcmp(s_trajectory_brushes[i].id, id)) return &s_trajectory_brushes[i];
    return 0;
}
