package fromzero.flotilla;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.CargoTransferHandlerAPI;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.campaign.impl.items.BaseSpecialItemPlugin;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.ui.ModuleBoard;

/**
 * 0.26.0 (FZ-104): a module as a cargo item, the way rare modules are found and derelict frames give up theirs. The item's
 * data is the module type's id. Right-click puts it in Your modules; it can also be sold. A rare module is an item of its
 * own with its own inventory icon ({@link #RARE} and the type's id in special_items.csv; the author: "their own little
 * sprite in the inventory as well as the actual sprite in the tetris section"); any other shows its grid picture on a plate.
 */
public class ModuleItem extends BaseSpecialItemPlugin {

    public static final String ID = "fz_module";
    /** A rare module's item id is this and its type's id. */
    public static final String RARE = "fz_rare_";
    /** The share of a buildable module's credits it sells for. */
    private static final float BUILT_SHARE = 0.25f;

    private String typeId;

    /** The item for a module type. */
    public static SpecialItemData item(String typeId) {
        Modules.Type t = Modules.get() == null ? null : Modules.get().type(typeId);
        return t != null && t.rare ? new SpecialItemData(RARE + typeId, null) : new SpecialItemData(ID, typeId);
    }

    /** The module type an item is, or null. */
    static String typeOf(SpecialItemData data) {
        if (data == null || data.getId() == null) return null;
        return data.getId().startsWith(RARE) ? data.getId().substring(RARE.length()) : data.getData();
    }

    @Override
    public void init(CargoStackAPI stack) {
        super.init(stack);
        typeId = typeOf(stack == null ? null : stack.getSpecialDataIfSpecial());
    }

    private Modules.Type type() {
        return typeId == null || Modules.get() == null ? null : Modules.get().type(typeId);
    }

    @Override
    public String getName() {
        Modules.Type t = type();
        return t == null ? super.getName() : t.name;
    }

    @Override
    public int getPrice(MarketAPI market, SubmarketAPI submarket) {
        Modules.Type t = type();
        if (t == null) return super.getPrice(market, submarket);
        return Math.round(t.value > 0f ? t.value : t.cost.credits() * BUILT_SHARE * fromzero.RuleHooks.worth());
    }

    @Override
    public void render(float x, float y, float w, float h, float alphaMult, float glowMult, SpecialItemRendererAPI renderer) {
        Modules.Type t = type();
        // A rare module's own icon is the item's icon, drawn by the game.
        if (t == null || t.rare) return;
        SpriteAPI s;
        try {
            s = Global.getSettings().getSprite("fz_modules", t.art);
        } catch (RuntimeException e) {
            return;
        }
        float cell = Math.min(w, h) * 0.78f / Math.max(t.w, t.h);
        float oldW = s.getWidth();
        float oldH = s.getHeight();
        s.setSize(t.w * cell, t.h * cell);
        s.setAngle(0f);
        s.setNormalBlend();
        s.setAlphaMult(alphaMult);
        s.renderAtCenter(x + w / 2f, y + h / 2f);
        if (glowMult > 0f) {
            s.setAdditiveBlend();
            s.setAlphaMult(alphaMult * glowMult * 0.5f);
            s.renderAtCenter(x + w / 2f, y + h / 2f);
            s.setNormalBlend();
        }
        // The same sprite is drawn on the From Zero pages.
        s.setAlphaMult(1f);
        s.setSize(oldW, oldH);
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded, CargoTransferHandlerAPI transferHandler,
            Object stackSource) {
        super.createTooltip(tooltip, expanded, transferHandler, stackSource);
        Modules.Type t = type();
        if (t == null) return;
        float opad = 10f;
        for (String line : ModuleBoard.itemLines(t)) tooltip.addPara(line, Misc.getHighlightColor(), 3f);
        tooltip.addPara("Weight " + t.weight + (fromzero.research.Perks.crewNeeded(t) > 0 ? ", crew " + fromzero.research.Perks.crewNeeded(t) : ""), Misc.getGrayColor(), 3f);
        addCostLabel(tooltip, opad, transferHandler, stackSource);
        if (fromzero.Settings.logisticsHalf()) {
            tooltip.addPara("Right-click to move it to Your modules", Misc.getPositiveHighlightColor(), opad);
        }
    }

    @Override
    public boolean hasRightClickAction() {
        return type() != null && fromzero.Settings.logisticsHalf();
    }

    @Override
    public boolean shouldRemoveOnRightClickAction() {
        return hasRightClickAction();
    }

    @Override
    public void performRightClickAction() {
        Modules.Type t = type();
        if (t == null || !fromzero.Settings.logisticsHalf() || Workshop.give(t.id) == null) return;
        Global.getSoundPlayer().playUISound("ui_cargo_special_industrial_drop", 1f, 1f);
        Global.getSector().getCampaignUI().getMessageDisplay().addMessage(t.name + " was moved to Your modules");
    }
}
