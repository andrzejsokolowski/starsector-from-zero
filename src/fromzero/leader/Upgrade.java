package fromzero.leader;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.combat.WeaponAPI.WeaponSize;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.loading.WeaponSlotAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.Leader;
import fromzero.req.GamePlayer;

/**
 * 0.21.0 (FZ-40): moves the leader ship one step up its line. It stays the same ship: the hull is swapped under the same
 * fleet member (ShipVariantAPI.setHullSpecAPI, as the game's own d-hull swaps do), so the officer, name, combat readiness,
 * hull mods and S-mods carry over. Weapons that do not fit the new hull's slot of the same id go to cargo first: a weapon
 * left in a slot the new hull lacks crashes the game.
 */
public final class Upgrade {

    private Upgrade() {
    }

    /** The leader ship's hull id on the line ("fz_leader_t3"), or null. */
    public static String hullId(FleetMemberAPI m) {
        if (m == null || m.getHullSpec() == null) return null;
        String id = m.getHullSpec().getBaseHullId();
        return id != null ? id : m.getHullId();
    }

    /** The leader ship's hull now: in the fleet, else the saved copy. */
    public static String currentHullId() {
        FleetMemberAPI m = Leader.inFleet();
        if (m != null) return hullId(m);
        ShipVariantAPI v = fromzero.State.get().getLeaderSnapshot();
        return v == null || v.getHullSpec() == null ? Ladder.get().steps.get(0).hullId : v.getHullSpec().getBaseHullId();
    }

    /**
     * 0.22.0: the highest step reached (the ship may now fly a lower design it picked again). A save from before 0.22.0
     * counts its current hull.
     */
    public static int top() {
        Ladder l = Ladder.get();
        if (l == null) return 0;
        return Math.max(fromzero.State.get().getLeaderTop(), Math.max(0, l.index(currentHullId())));
    }

    /** The next step: the one after the highest reached, or null at the top. */
    public static Ladder.Step next() {
        Ladder l = Ladder.get();
        if (l == null) return null;
        int i = top() + 1;
        return i < l.steps.size() ? l.steps.get(i) : null;
    }

    /** Why the leader ship cannot take this reached design now, or null when it can (docked, free). */
    public static String cannotPick(int index) {
        Ladder l = Ladder.get();
        if (l == null || index < 0 || index > top()) return "Not unlocked yet.";
        if (index == l.index(currentHullId())) return "Your leader ship has this design now.";
        if (Leader.inFleet() == null) return "Your leader ship is not in your fleet.";
        if (Leader.dock() == null) return "Requires dock.";
        return null;
    }

    /** 0.22.0: the leader ship takes a design it reached before, free; weapons that do not fit go to cargo. */
    public static String pick(int index) {
        String why = cannotPick(index);
        if (why != null) return why;
        Ladder.Step step = Ladder.get().steps.get(index);
        ShipHullSpecAPI spec = Global.getSettings().getHullSpec(step.hullId);
        if (spec == null) return "The hull " + step.hullId + " is missing.";
        FleetMemberAPI member = Leader.inFleet();
        List<String> moved = swap(member, spec);
        if (step.rename != null) member.setShipName(step.rename);
        Leader.snapshot();
        fromzero.flotilla.Workshop.refreshFleet();
        return "Your leader ship is now " + Misc.getAOrAnFor(spec.getHullName()) + " " + spec.getHullName()
                + (moved.isEmpty() ? "." : ". Weapons that no longer fit went to your cargo: " + Misc.getJoined("and", moved) + ".");
    }

    /** Why the leader ship can't be upgraded now, or null when it can. */
    public static String cannot() {
        Ladder.Step next = next();
        if (next == null) return "Your leader ship is in its final form.";
        if (Leader.inFleet() == null) return "Your leader ship is not in your fleet.";
        if (Global.getSettings().getHullSpec(next.hullId) == null) return "The next hull is missing.";
        if (Leader.dock() == null) return "Requires dock.";
        if (!next.cost.met(GamePlayer.INSTANCE)) return "You are missing something on the list.";
        return null;
    }

    public static boolean upgrade() {
        if (cannot() != null) return false;
        Ladder.Step next = next();
        FleetMemberAPI member = Leader.inFleet();
        if (!next.cost.pay(GamePlayer.INSTANCE)) return false;
        List<String> moved = swap(member, Global.getSettings().getHullSpec(next.hullId));
        if (next.rename != null) member.setShipName(next.rename);
        fromzero.State.get().setLeaderTop(Ladder.get().index(next.hullId));
        Leader.snapshot();
        fromzero.flotilla.Workshop.refreshFleet();
        if (Global.getSector().getCampaignUI() != null) {
            String name = Global.getSettings().getHullSpec(next.hullId).getHullName();
            Global.getSector().getCampaignUI().addMessage("Your leader ship is now " + Misc.getAOrAnFor(name) + " " + name
                    + " (" + Ladder.get().stepName(next.hullId) + ")" + (moved.isEmpty() ? "."
                    : ". Weapons that no longer fit went to your cargo: " + Misc.getJoined("and", moved) + "."),
                    Misc.getPositiveHighlightColor());
        }
        return true;
    }

    /**
     * Test command FZSetLeaderLevel (the author, 2026-12-20: "build this ship into the game so I can mount weapons onto it and see
     * how it behaves"): puts the leader ship on any step of the line at once, free and anywhere. Returns what happened.
     */
    public static String jumpTo(int index) {
        Ladder l = Ladder.get();
        if (l == null) return "The leader line is not loaded.";
        if (index < 0 || index >= l.steps.size()) return "Steps go from 0 to " + (l.steps.size() - 1) + ".";
        FleetMemberAPI member = Leader.inFleet();
        if (member == null) return "Your leader ship is not in your fleet.";
        Ladder.Step step = l.steps.get(index);
        ShipHullSpecAPI spec = Global.getSettings().getHullSpec(step.hullId);
        if (spec == null) return "The hull " + step.hullId + " is missing.";
        List<String> moved = swap(member, spec);
        if (step.rename != null) member.setShipName(step.rename);
        fromzero.State.get().setLeaderTop(index);
        Leader.snapshot();
        fromzero.flotilla.Workshop.refreshFleet();
        return "Your leader ship is now " + Misc.getAOrAnFor(spec.getHullName()) + " " + spec.getHullName() + " ("
                + l.stepName(step.hullId) + ")" + (moved.isEmpty() ? "." : ". To cargo: " + Misc.getJoined("and", moved) + ".");
    }

    /** Swaps the hull in place; returns the names of the weapons sent to cargo. */
    static List<String> swap(FleetMemberAPI member, ShipHullSpecAPI spec) {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        CargoAPI cargo = fleet.getCargo();
        ShipVariantAPI v = member.getVariant().clone();
        v.setSource(VariantSource.REFIT);
        List<String> moved = new ArrayList<>();
        for (String slotId : new ArrayList<>(v.getFittedWeaponSlots())) {
            boolean oldBuiltIn = v.getHullSpec().isBuiltIn(slotId);
            String weaponId = v.getWeaponId(slotId);
            WeaponSpecAPI w = v.getWeaponSpec(slotId);
            WeaponSlotAPI to = spec.getWeaponSlotAPI(slotId);
            boolean fits = to != null && w != null && !to.isBuiltIn() && !to.isDecorative() && to.weaponFits(w)
                    && sizeRank(to.getSlotSize()) >= sizeRank(w.getSize());
            if (oldBuiltIn || !fits) {
                v.clearSlot(slotId);
                if (!oldBuiltIn && weaponId != null) {
                    cargo.addWeapons(weaponId, 1);
                    moved.add(w != null ? w.getWeaponName() : weaponId);
                }
            }
        }
        // The old hull's built-in mods (era bonuses) that the new hull does not have would stay on as plain hull mods: going
        // down the line with FZSetLeaderLevel left Hex Shields and Temporal Shell on Threat I (FZ-97). Take them off.
        List<String> oldBuiltIns = new ArrayList<>(v.getHullSpec().getBuiltInMods());
        v.setHullSpecAPI(spec);
        for (String mod : oldBuiltIns) {
            if (!spec.getBuiltInMods().contains(mod)) v.removeMod(mod);
        }
        // Weapon groups: drop the cleared slots, give new weapons a group.
        v.autoGenerateWeaponGroups();
        // Over the new hull's ordnance points (never expected: every step has more): the cheapest weapons go first.
        while (v.getUnusedOP(Global.getSector().getPlayerStats()) < 0 && !v.getFittedWeaponSlots().isEmpty()) {
            String cheapest = null;
            float least = Float.MAX_VALUE;
            for (String slotId : v.getFittedWeaponSlots()) {
                if (spec.isBuiltIn(slotId)) continue;
                WeaponSpecAPI w = v.getWeaponSpec(slotId);
                float op = w == null ? 0f : w.getOrdnancePointCost(Global.getSector().getPlayerStats());
                if (op < least) {
                    least = op;
                    cheapest = slotId;
                }
            }
            if (cheapest == null) break;
            cargo.addWeapons(v.getWeaponId(cheapest), 1);
            moved.add(v.getWeaponSpec(cheapest).getWeaponName());
            v.clearSlot(cheapest);
        }
        member.setVariant(v, false, true);
        member.updateStats();
        member.getRepairTracker().setCR(Math.max(member.getRepairTracker().getCR(), member.getRepairTracker().getMaxCR()));
        member.getStatus().repairFully();
        return moved;
    }

    private static int sizeRank(WeaponSize s) {
        if (s == WeaponSize.LARGE) return 2;
        if (s == WeaponSize.MEDIUM) return 1;
        return 0;
    }
}
