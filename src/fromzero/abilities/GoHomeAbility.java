package fromzero.abilities;

import java.awt.Color;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI.JumpDestination;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.abilities.BaseDurationAbility;
import com.fs.starfarer.api.impl.campaign.ids.Pings;
import com.fs.starfarer.api.impl.campaign.tutorial.TutorialMissionIntel;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.frames.Uniques;

/**
 * 0.28.0 (FZ-106 Changes 2, the author: "Go home as often as you like, whenever, but the chargeup time is just reusing the
 * "transverse jump" animation / Cost: only fuel with reduced cost 50% to normal travel"): the Boomerang's ability. The
 * charge-up is the base game's Transverse Jump: its ping, its sound, its time, the fleet slowing down to a stop. In the
 * save with the fleet while the frame is owned: keep the field names.
 */
public class GoHomeAbility extends BaseDurationAbility {

    private boolean primed;
    private EveryFrameScript ping;

    @Override
    protected void activateImpl() {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || fleet.isInHyperspaceTransition() || why() != null) {
            deactivate();
            return;
        }
        ping = Global.getSector().addPing(fleet, Pings.TRANSVERSE_JUMP);
        primed = true;
    }

    @Override
    public void deactivate() {
        if (ping != null) {
            Global.getSector().removeScript(ping);
            ping = null;
        }
        super.deactivate();
    }

    @Override
    protected void applyEffect(float amount, float level) {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null) return;
        if (level > 0f && level < 1f && amount > 0f) {
            float seconds = getActivationDays() * Global.getSector().getClock().getSecondsPerDay();
            float speed = fleet.getVelocity().length();
            float slow = Math.min(speed, (Math.max(speed, 200f) / seconds + fleet.getAcceleration()) * amount);
            Vector2f dir = Misc.getUnitVectorAtDegreeAngle(Misc.getAngleInDegrees(fleet.getVelocity()));
            fleet.setVelocity(fleet.getVelocity().x - dir.x * slow, fleet.getVelocity().y - dir.y * slow);
            return;
        }
        if (level != 1f || !primed) return;
        primed = false;
        // The home may have gone or the fuel run out while it charged.
        if (why() != null) return;
        SectorEntityToken home = Uniques.home().getPrimaryEntity();
        fleet.getCargo().removeFuel(Uniques.homeFuel(fleet));
        Vector2f at = Misc.getPointAtRadius(home.getLocation(), home.getRadius() + 200f + fleet.getRadius());
        SectorEntityToken beside = home.getContainingLocation().createToken(at.x, at.y);
        Global.getSector().doHyperspaceTransition(fleet, fleet, new JumpDestination(beside, null));
    }

    @Override
    protected void deactivateImpl() {
        cleanupImpl();
    }

    @Override
    protected void cleanupImpl() {
        primed = false;
    }

    /** Why the fleet can't go home now, or null when it can. */
    private String why() {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || TutorialMissionIntel.isTutorialInProgress()) return "You can't use this right now.";
        if (Uniques.home() == null) return "You haven't set a home yet. Dock at a market and click Set home on the Frames page.";
        return Uniques.homeFuel(fleet) > fleet.getCargo().getFuel() ? "You don't have enough fuel." : null;
    }

    @Override
    public boolean isUsable() {
        CampaignFleetAPI fleet = getFleet();
        return super.isUsable() && fleet != null && !fleet.isInHyperspaceTransition() && why() == null;
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null) return;
        float pad = 10f;
        Color gold = Misc.getHighlightColor();
        tooltip.addTitle(spec.getName());
        MarketAPI home = Uniques.home();
        int share = Math.round(Uniques.fuelShare() * 100f);
        if (home == null) {
            tooltip.addPara("Returns your fleet to its home market for %s of the usual fuel.", pad, gold, share + "%");
        } else {
            tooltip.addPara("Returns your fleet to %s for %s of the usual fuel. The trip from here costs %s fuel.", pad, gold, home.getName(),
                    share + "%", Misc.getRoundedValueMaxOneAfterDecimal(Uniques.homeFuel(fleet)));
        }
        String no = why();
        if (no != null) tooltip.addPara(no, Misc.getNegativeHighlightColor(), pad);
    }

    @Override
    public boolean isTooltipExpandable() {
        return false;
    }

    @Override
    public void fleetLeftBattle(BattleAPI battle, boolean engagedInHostilities) {
        if (engagedInHostilities) deactivate();
    }

    @Override
    public void fleetOpenedMarket(MarketAPI market) {
        deactivate();
    }
}
