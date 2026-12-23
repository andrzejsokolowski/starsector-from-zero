package fromzero.frames;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEngineLayers;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import com.fs.starfarer.api.impl.campaign.GenericCampaignEntitySprite;
import com.fs.starfarer.api.util.Misc;

/**
 * 0.26.0 (FZ-105): a derelict frame adrift in a system, drawn as the base game draws derelict ships (its picture under the
 * wreck overlay, turning slowly). This class and its frame are in the save: keep the field names.
 */
public class DerelictEntity extends BaseCustomEntityPlugin {

    private Frame frame;
    private float spin;
    private transient GenericCampaignEntitySprite sprite;
    private transient boolean failed;

    @Override
    public void init(SectorEntityToken entity, Object params) {
        super.init(entity, params);
        if (params instanceof Frame) frame = (Frame) params;
        entity.setFacing((float) Math.random() * 360f);
        spin = (2f + 4f * (float) Math.random()) * (Math.random() < 0.5 ? -1f : 1f);
    }

    public Frame frame() {
        return frame;
    }

    /** Its length on the campaign map, by tier. */
    static float length(Frame f) {
        Catalog.Model m = f == null ? null : f.model();
        return 38f + 7f * (m == null ? 1 : m.tier);
    }

    @Override
    public void advance(float amount) {
        if (entity.isInCurrentLocation()) entity.setFacing(Misc.normalizeAngle(entity.getFacing() + spin * amount));
    }

    @Override
    public float getRenderRange() {
        return entity.getRadius() + 100f;
    }

    @Override
    public void render(CampaignEngineLayers layer, ViewportAPI viewport) {
        float alpha = viewport.getAlphaMult() * entity.getSensorFaderBrightness() * entity.getSensorContactFaderBrightness();
        if (alpha <= 0f || !make()) return;
        sprite.render(0f, 0f, entity.getFacing(), alpha);
    }

    private boolean make() {
        if (sprite != null) return true;
        Catalog.Model m = frame == null ? null : frame.model();
        if (m == null || failed) return false;
        try {
            String path = Global.getSettings().getSpriteName("fz_frames", m.art);
            SpriteAPI art = Global.getSettings().getSprite(path);
            float scale = length(frame) / Math.max(1f, Math.max(art.getWidth(), art.getHeight()));
            sprite = new GenericCampaignEntitySprite(entity, path, scale);
            SpriteAPI overlay = Global.getSettings().getSprite("misc", "campaignDerelictOverlay");
            float size = Math.max(art.getWidth(), art.getHeight()) * 3f * scale;
            overlay.setSize(size, size);
            sprite.setOverlay(overlay);
        } catch (RuntimeException e) {
            failed = true;
            Global.getLogger(DerelictEntity.class).error("From Zero: no picture for a derelict " + frame.model, e);
            return false;
        }
        return true;
    }
}
