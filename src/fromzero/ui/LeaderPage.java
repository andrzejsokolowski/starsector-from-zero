package fromzero.ui;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.Leader;
import fromzero.State;
import oddiszcommons.manage.ManagePage;

/** The From Zero tab on the Manage (Y) screen. For now its one page is the leader ship. */
public final class LeaderPage implements ManagePage {

    public static final String TAB_NAME = "From Zero";

    @Override
    public CustomPanelAPI createPanel(float width, float height) {
        Panel canvas = new Panel(width, height);
        CustomPanelAPI root = Global.getSettings().createCustom(width, height, canvas);
        try {
            canvas.attach(root);
        } catch (RuntimeException e) {
            Global.getLogger(LeaderPage.class).error("From Zero: the leader page could not be drawn", e);
        }
        return root;
    }

    private static final class Panel extends Canvas {
        private static final String BRING_BACK = "bring_back";

        Panel(float width, float height) {
            super(width, height);
        }

        @Override
        protected void build() {
            title("Leader ship", 20f, 14f, 400f);
            float cardW = Math.min(width - 40f, 620f);
            box(20f, 52f, cardW, 220f);

            FleetMemberAPI member = Leader.inFleet();
            State state = State.get();
            ShipVariantAPI variant = member != null ? member.getVariant() : state.getLeaderSnapshot();
            if (variant == null) variant = Global.getSettings().getVariant(Leader.START_VARIANT);
            ShipHullSpecAPI hull = variant.getHullSpec();
            String name = member != null ? member.getShipName() : state.getLeaderName();

            // The ship, shown at its own shape, up to 180 tall.
            String sprite = hull.getSpriteName();
            SpriteAPI s = Global.getSettings().getSprite(sprite);
            float ratio = s == null || s.getHeight() <= 0f ? 0.65f : s.getWidth() / s.getHeight();
            float picH = 180f;
            float picW = Math.min(150f, picH * ratio);
            picH = picW / ratio;
            picture(sprite, 40f + (150f - picW) / 2f, 72f + (180f - picH) / 2f, picW, picH);

            float x = 210f;
            float w = cardW - (x - 20f) - 20f;
            label(name == null ? hull.getHullName() : name, GOLD, x, 70f, w, 24f, Alignment.LMID, Fonts.INSIGNIA_LARGE);
            text(hull.getHullName() + ", tier " + tier(hull), Misc.getTextColor(), x, 100f, w);

            Leader.Where where = Leader.where();
            if (where == Leader.Where.FLEET) {
                text("In your fleet", Misc.getPositiveHighlightColor(), x, 128f, w);
            } else if (where == Leader.Where.STORAGE) {
                MarketAPI at = Leader.inStorage();
                text("In storage at " + (at == null ? "a market" : at.getName()), Misc.getTextColor(), x, 128f, w);
            } else {
                text("Not in your fleet", Misc.getNegativeHighlightColor(), x, 128f, w);
                float fee = Leader.fee();
                MarketAPI dock = Leader.dock();
                boolean rich = Leader.credits() >= fee;
                boolean can = dock != null && rich;
                button(BRING_BACK, "Bring it back: " + Misc.getDGSCredits(fee), x, 164f, 260f, 32f, can);
                if (dock == null) {
                    tip(x, 164f, 260f, 32f, "Dock at a market with a spaceport or station.");
                } else if (!rich) {
                    tip(x, 164f, 260f, 32f, "You have " + Misc.getDGSCredits(Leader.credits()) + ".");
                }
            }
        }

        /** The number after "_t" in the hull id, such as 0 for fz_leader_t0. */
        private static String tier(ShipHullSpecAPI hull) {
            String id = hull.getBaseHullId() != null ? hull.getBaseHullId() : hull.getHullId();
            int at = id.lastIndexOf("_t");
            return at < 0 ? "0" : id.substring(at + 2);
        }

        @Override
        protected void onAction(Object action) {
            if (BRING_BACK.equals(action)) Leader.bringBack();
            rebuild();
        }
    }
}
