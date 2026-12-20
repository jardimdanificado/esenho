package app.esenho.nativeengine;

/** Legacy preset IDs that refer to the same shipped brush. */
public final class BrushPresetAliases {
    private BrushPresetAliases() {}

    public static String canonicalPresetId(String id) {
        if ("inker".equals(id)) return "studio_inker";
        if ("airbrush".equals(id)) return "soft_airbrush";
        if ("tech_pen".equals(id) || "solid_vector".equals(id)) return "precision_liner";
        if ("wet_acrylic".equals(id)) return "acrylic";
        if ("charcoal_soft".equals(id)) return "charcoal";
        return id;
    }

    public static boolean isAlias(String id) {
        return id != null && !id.equals(canonicalPresetId(id));
    }

    public static String canonicalToolId(String id) {
        if (id != null && id.startsWith("preset:")) {
            return "preset:" + canonicalPresetId(id.substring("preset:".length()));
        }
        return id;
    }
}
