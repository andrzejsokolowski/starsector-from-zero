package fromzero.frames;

import java.awt.Color;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

/** 0.28.0 (FZ-106): where a unique frame drifts, from a derelict's log. In the save: keep the field names. */
public class UniqueFrameIntel extends BaseIntelPlugin {

    private final String model;
    private final SectorEntityToken place;

    public UniqueFrameIntel(String model, SectorEntityToken place) {
        this.model = model;
        this.place = place;
    }

    public String model() {
        return model;
    }

    private Catalog.Model def() {
        return Catalog.get().model(model);
    }

    @Override
    protected String getName() {
        Catalog.Model m = def();
        String n = "Unique frame: " + (m == null ? model : m.name);
        return isEnding() ? n + " - Found" : n;
    }

    @Override
    protected void addBulletPoints(TooltipMakerAPI info, ListInfoMode mode, boolean isUpdate, Color tc, float initPad) {
        if (isEnding() || place == null || place.getStarSystem() == null) return;
        info.addPara(place.getStarSystem().getNameWithLowercaseType(), initPad, tc, Misc.getHighlightColor(),
                place.getStarSystem().getBaseName());
    }

    @Override
    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Catalog.Model m = def();
        if (m == null) return;
        float pad = 10f;
        try {
            info.addImage(Global.getSettings().getSpriteName("fz_frames", m.art), width, Math.min(320f, width), pad);
        } catch (RuntimeException e) {
            Global.getLogger(UniqueFrameIntel.class).warn("From Zero: no picture for " + model, e);
        }
        String tier = "tier " + Catalog.tierName(m);
        String cells = (Uniques.is(m, Uniques.GROWS) ? "up to " : "") + m.grid.cells() + " cells";
        info.addPara("A %s frame with " + cells + ".", pad, Misc.getHighlightColor(), tier);
        info.addPara(m.desc, pad);
        if (!isEnding() && place != null && place.getStarSystem() != null) {
            String where = "It's drifting in the " + place.getStarSystem().getNameWithLowercaseType();
            info.addPara(Guards.beaten(place) ? where + ". You've already destroyed its guards."
                    : where + ", guarded by " + Guards.name(m.unique.guard) + ".", pad);
            // 1.8.1 (FZ-136): the research it needs.
            String locked = Derelicts.locked(m);
            if (locked != null) info.addPara(locked, Misc.getNegativeHighlightColor(), pad);
        }
        addLogTimestamp(info, Misc.getTextColor(), pad);
    }

    @Override
    public String getIcon() {
        return "graphics/icons/derelict.png";
    }

    @Override
    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_EXPLORATION);
        return tags;
    }

    @Override
    public SectorEntityToken getMapLocation(SectorMapAPI map) {
        return isEnding() ? null : place;
    }
}
