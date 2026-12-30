package fromzero.compat;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoAPI.CargoItemType;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.comm.CommMessageAPI.MessageClickAction;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.impl.campaign.intel.MessageIntel;
import com.fs.starfarer.api.util.Misc;

import data.kaysaar.aotd.vok.campaign.econ.listeners.AoTDListenerUtilis;
import data.kaysaar.aotd.vok.scripts.research.AoTDFactionResearchManager;
import data.kaysaar.aotd.vok.scripts.research.AoTDMainResearchManager;
import data.kaysaar.aotd.vok.scripts.research.models.ResearchOption;

import fromzero.flotilla.ColonialLabs;

/**
 * 0.26.0 (FZ-108): Colonial Research Lab Modules in Vaults of Knowledge's research. The only class that names that mod;
 * loaded only while it is on (see {@link ColonialLabs}).
 */
public final class VokResearch {

    private static final String SPEED = "fz_colonial";

    /**
     * Technologies shown as paid because the databanks for them are in the fleet's cargo: Vaults of Knowledge only counts
     * what lies in a Research Facility's storage, and a lab in a fleet has none. The databanks are taken when one of them is
     * started; the others are put back to unpaid when the databanks are gone, and before every save.
     */
    private static final Set<ResearchOption> offered = new HashSet<>();

    private VokResearch() {
    }

    public static void clear() {
        offered.clear();
    }

    private static AoTDFactionResearchManager manager() {
        AoTDMainResearchManager all = AoTDMainResearchManager.getInstance();
        return all == null ? null : all.getManagerForPlayer();
    }

    /** {@code labs} working modules for {@code days} days. */
    public static void work(float labs, float days) {
        AoTDFactionResearchManager m = manager();
        if (m == null) return;
        int colonies = m.getAmountOfResearchFacilities();
        float speed = ColonialLabs.speed(colonies, labs);
        if (speed > 0f) m.getResearchSpeedBonus().modifyFlat(SPEED, speed);
        else m.getResearchSpeedBonus().unmodifyFlat(SPEED);
        charge(m);
        offer(m, labs > 0f);
        // With a Research Facility on a colony Vaults of Knowledge does the research itself.
        if (labs <= 0f || colonies > 0 || days <= 0f) return;
        ResearchOption o = m.getCurrentFocus();
        if (o == null || !m.canResearch(o.Id, false)) return;
        o.daysSpentOnResearching += days * Math.min(1f, labs);
        if (o.getPercentageProgress() < 100) return;
        // As that mod finishes one.
        o.daysSpentOnResearching = 0f;
        o.setResearched(true);
        AoTDListenerUtilis.finishedResearch(o.Id, m.getFaction());
        m.currentFocusId = null;
        MessageIntel intel = new MessageIntel("Researched technology - " + o.Name, Misc.getBasePlayerColor());
        intel.setIcon(Global.getSector().getPlayerFaction().getCrest());
        intel.setSound(BaseIntelPlugin.getSoundMajorPosting());
        Global.getSector().getCampaignUI().addMessage(intel, MessageClickAction.COLONY_INFO);
        Global.getSoundPlayer().playUISound("aotd_research_complete", 1f, 1f);
    }

    /** Before a save: what was started is paid, everything else is unpaid again. */
    public static void settle() {
        AoTDFactionResearchManager m = manager();
        if (m == null) return;
        charge(m);
        for (ResearchOption o : offered) o.havePaidForResearch = false;
        offered.clear();
    }

    /** Takes the databanks of an offered technology that was started. */
    private static void charge(AoTDFactionResearchManager m) {
        ResearchOption o = m.getCurrentFocus();
        if (o == null || !offered.remove(o)) return;
        if (!inCargo(o)) {
            o.havePaidForResearch = false;
            return;
        }
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        for (Map.Entry<String, Integer> e : o.ReqItemsToResearchFirst.entrySet()) {
            if (e.getValue() <= 0) continue;
            if (commodity(e.getKey())) cargo.removeCommodity(e.getKey(), e.getValue());
            else cargo.removeItems(CargoItemType.SPECIAL, new SpecialItemData(e.getKey(), null), e.getValue());
        }
    }

    private static void offer(AoTDFactionResearchManager m, boolean labs) {
        for (ResearchOption o : new HashSet<>(offered)) {
            if (labs && !o.isResearched() && inCargo(o)) continue;
            o.havePaidForResearch = false;
            offered.remove(o);
        }
        if (!labs) return;
        for (ResearchOption o : m.getResearchRepoOfFaction()) {
            if (o.isResearched() || o.havePaidForResearch || offered.contains(o)) continue;
            if (o.ReqItemsToResearchFirst == null || o.ReqItemsToResearchFirst.isEmpty()) continue;
            // A Research Facility's storage pays first. The cargo is asked first: it is one look, the storages are many.
            if (!inCargo(o) || m.haveMetReqForItems(o.Id)) continue;
            o.havePaidForResearch = true;
            offered.add(o);
        }
    }

    private static boolean commodity(String id) {
        return Global.getSettings().getCommoditySpec(id) != null;
    }

    private static boolean inCargo(ResearchOption o) {
        if (Global.getSector().getPlayerFleet() == null) return false;
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        for (Map.Entry<String, Integer> e : o.ReqItemsToResearchFirst.entrySet()) {
            if (e.getValue() <= 0) continue;
            float have = commodity(e.getKey()) ? cargo.getCommodityQuantity(e.getKey())
                    : cargo.getQuantity(CargoItemType.SPECIAL, new SpecialItemData(e.getKey(), null));
            if (have < e.getValue()) return false;
        }
        return true;
    }
}
