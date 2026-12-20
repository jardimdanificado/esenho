import app.esenho.nativeengine.BrushPresetAliases;
import java.util.LinkedHashSet;
import java.util.List;

public class BrushPresetAliasesTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var favorites = new LinkedHashSet<String>();
        for (String id : List.of("preset:inker", "preset:studio_inker", "preset:airbrush",
                "preset:soft_airbrush", "preset:tech_pen", "preset:solid_vector",
                "preset:precision_liner", "preset:wet_acrylic", "preset:acrylic",
                "preset:charcoal_soft", "preset:charcoal", "brush:airbrush", "preset:custom_airbrush")) {
            favorites.add(BrushPresetAliases.canonicalToolId(id));
        }
        check(favorites.equals(new LinkedHashSet<>(List.of("preset:studio_inker",
                "preset:soft_airbrush", "preset:precision_liner", "preset:acrylic",
                "preset:charcoal", "brush:airbrush", "preset:custom_airbrush"))),
                "Legacy and current favorites must converge without merging procedural or custom brushes");
        check(BrushPresetAliases.canonicalPresetId("airbrush").equals("soft_airbrush"),
                "An old session must restore the same airbrush");
        check(BrushPresetAliases.canonicalPresetId("inker").equals("studio_inker"),
                "An old session must restore the same inker");
        check(BrushPresetAliases.canonicalPresetId("tech_pen").equals("precision_liner"),
                "An old session must restore the same precision liner");
        check(BrushPresetAliases.canonicalPresetId("solid_vector").equals("precision_liner"),
                "An old session must restore the same solid vector liner");
        check(BrushPresetAliases.canonicalPresetId("wet_acrylic").equals("acrylic"),
                "An old session must restore the same acrylic");
        check(BrushPresetAliases.canonicalPresetId("charcoal_soft").equals("charcoal"),
                "An old session must restore the same charcoal");
        for (String id : List.of("studio_inker", "soft_airbrush", "hard_airbrush",
                "precision_liner", "acrylic", "charcoal", "custom_airbrush")) {
            check(!BrushPresetAliases.isAlias(id), "Distinct presets must remain in the catalog: " + id);
            check(BrushPresetAliases.canonicalPresetId(id).equals(id), "Canonical IDs must be stable");
        }
        check(BrushPresetAliases.isAlias("inker") && BrushPresetAliases.isAlias("airbrush")
                && BrushPresetAliases.isAlias("tech_pen") && BrushPresetAliases.isAlias("solid_vector")
                && BrushPresetAliases.isAlias("wet_acrylic") && BrushPresetAliases.isAlias("charcoal_soft"),
                "Only the legacy duplicate entries are hidden");
        System.out.println("Preset aliases: unique favorites, legacy sessions and brush isolation passed.");
    }
}
