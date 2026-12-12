package fromzero.req;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoAPI.CargoItemType;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.campaign.SpecialItemSpecAPI;

import fromzero.Feats;

/** The real player: the fleet's cargo, credits, story points and level. */
public final class GamePlayer implements Player {

    public static final GamePlayer INSTANCE = new GamePlayer();
    /** Bonus experience for story points spent here, from data/config/settings.json. */
    private static final String BONUS_XP = "fz_upgrade";

    private GamePlayer() {
    }

    private static CargoAPI cargo() {
        return Global.getSector().getPlayerFleet().getCargo();
    }

    @Override
    public float credits() {
        return cargo().getCredits().get();
    }

    @Override
    public void addCredits(float amount) {
        if (amount >= 0) cargo().getCredits().add(amount);
        else cargo().getCredits().subtract(-amount);
    }

    @Override
    public float commodity(String id) {
        return cargo().getCommodityQuantity(id);
    }

    @Override
    public void addCommodity(String id, float amount) {
        if (amount >= 0) cargo().addCommodity(id, amount);
        else cargo().removeCommodity(id, -amount);
    }

    @Override
    public String commodityName(String id) {
        CommoditySpecAPI spec = Global.getSettings().getCommoditySpec(id);
        return spec == null ? id : spec.getName();
    }

    @Override
    public int items(String id) {
        return Math.round(cargo().getQuantity(CargoItemType.SPECIAL, new SpecialItemData(id, null)));
    }

    @Override
    public void addItems(String id, int count) {
        if (count >= 0) cargo().addSpecial(new SpecialItemData(id, null), count);
        else cargo().removeItems(CargoItemType.SPECIAL, new SpecialItemData(id, null), -count);
    }

    @Override
    public String itemName(String id) {
        SpecialItemSpecAPI spec = Global.getSettings().getSpecialItemSpec(id);
        return spec == null ? id : spec.getName();
    }

    @Override
    public int storyPoints() {
        return Global.getSector().getPlayerStats().getStoryPoints();
    }

    @Override
    public void spendStoryPoints(int points, String why) {
        float bonus = 0f;
        try {
            bonus = Global.getSettings().getBonusXP(BONUS_XP);
        } catch (RuntimeException ignored) {
            // A missing setting means no bonus experience, not a failed payment.
        }
        Global.getSector().getPlayerStats().spendStoryPoints(points, true, null, true, bonus, why);
    }

    @Override
    public long feat(String key) {
        return Feats.get(key);
    }

    @Override
    public boolean flag(String key) {
        return Global.getSector().getMemoryWithoutUpdate().getBoolean(key);
    }

    @Override
    public int level() {
        return Global.getSector().getPlayerStats().getLevel();
    }
}
