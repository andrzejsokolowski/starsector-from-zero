package fromzero.production;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.loading.HullModSpecAPI;
import com.fs.starfarer.api.loading.VariantSource;

/** 1.10.0 (FZ-140): the d-mods or built-in hull mods a rule of Rule Book - Renewed puts on ships from your Nanoforges. */
public final class Finish {

    private static final Logger LOG = Logger.getLogger(Finish.class);

    private Finish() {
    }

    public static void apply(FleetMemberAPI m, int dmods, int hullMods, Random random) {
        if (dmods <= 0 && hullMods <= 0) return;
        try {
            ShipVariantAPI v = m.getVariant().clone();
            v.setOriginalVariant(null);
            v.setSource(VariantSource.REFIT);
            m.setVariant(v, false, true);
            if (dmods > 0) {
                // A hull that comes with d-mods of its own (a pirate one) keeps them, and they count.
                int more = dmods - DModManager.getNumDMods(m.getVariant());
                if (more > 0) DModManager.addDMods(m, true, more, random);
                // Few d-mods suit a civilian ship: the rest are ones the game keeps for warships.
                int missing = dmods - DModManager.getNumDMods(m.getVariant());
                if (missing > 0) DModManager.addDMods(m.getVariant(), true, missing, null, true, random);
                if (DModManager.getNumDMods(m.getVariant()) > 0) DModManager.setDHull(m.getVariant());
            }
            for (String id : pick(m.getHullSpec(), v, hullMods, random)) m.getVariant().addPermaMod(id, false);
        } catch (RuntimeException e) {
            LOG.error("From Zero: a rule could not change a new " + m.getHullId(), e);
        }
    }

    /**
     * Random hull mods you know for this ship. Whether a hull mod fits can only be asked about a ship in a battle, so they
     * come from the game's own loadouts: of this hull first, then of ships like it. All of them have to be together in
     * one of those, so two that exclude each other never meet.
     */
    private static List<String> pick(ShipHullSpecAPI hull, ShipVariantAPI on, int count, Random random) {
        List<String> out = new ArrayList<>();
        if (count <= 0) return out;
        Set<String> known = new LinkedHashSet<>(Global.getSector().getCharacterData().getHullMods());
        known.addAll(Global.getSector().getPlayerFaction().getKnownHullMods());
        List<Collection<String>> own = new ArrayList<>();
        List<Collection<String>> like = new ArrayList<>();
        String base = base(hull);
        for (String id : Global.getSettings().getAllVariantIds()) {
            ShipVariantAPI v = Global.getSettings().getVariant(id);
            if (v == null || v.getHullSpec() == null || v.isFighter() || v.getNonBuiltInHullmods().isEmpty()) continue;
            ShipHullSpecAPI h = v.getHullSpec();
            if (base.equals(base(h))) own.add(v.getNonBuiltInHullmods());
            else if (h.getHullSize() == hull.getHullSize() && h.getShieldType() == hull.getShieldType()
                    && h.isCivilianNonCarrier() == hull.isCivilianNonCarrier() && (h.getFighterBays() > 0) == (hull.getFighterBays() > 0)) {
                like.add(v.getNonBuiltInHullmods());
            }
        }
        while (out.size() < count) {
            List<String> pool = pool(own, out, known, on, hull);
            if (pool.isEmpty()) pool = pool(like, out, known, on, hull);
            // Hull mods that go on any ship: those you know, then any of them, so the ship always gets as many as the rule says.
            if (pool.isEmpty()) pool = pool(Collections.singletonList(anyShip(out)), out, known, on, hull);
            if (pool.isEmpty()) pool = pool(Collections.singletonList(anyShip(out)), out, ANY_SHIP, on, hull);
            if (pool.isEmpty()) break;
            out.add(pool.get(random.nextInt(pool.size())));
        }
        return out;
    }

    /** Base game hull mods with no condition on the ship and none they exclude. */
    private static final Set<String> ANY_SHIP = new LinkedHashSet<>(Arrays.asList("reinforcedhull", "blast_doors", "armoredweapons",
            "turretgyros", "autorepair", "auxiliarythrusters", "fluxcoil", "fluxdistributor", "fluxbreakers"));

    private static List<String> anyShip(List<String> picked) {
        List<String> out = new ArrayList<>(ANY_SHIP);
        out.addAll(picked);
        return out;
    }

    private static String base(ShipHullSpecAPI h) {
        return h.getBaseHullId() == null ? h.getHullId() : h.getBaseHullId();
    }

    private static List<String> pool(List<Collection<String>> loadouts, List<String> picked, Set<String> known, ShipVariantAPI on,
            ShipHullSpecAPI hull) {
        Set<String> out = new LinkedHashSet<>();
        for (Collection<String> mods : loadouts) {
            if (!mods.containsAll(picked)) continue;
            for (String id : mods) {
                if (picked.contains(id) || !known.contains(id) || on.hasHullMod(id)) continue;
                HullModSpecAPI spec = Global.getSettings().getHullModSpec(id);
                if (spec == null || spec.isHidden() || spec.isHiddenEverywhere() || spec.hasTag(Tags.HULLMOD_DMOD)
                        || spec.hasTag(Tags.HULLMOD_NO_BUILD_IN) || spec.getCostFor(hull.getHullSize()) <= 0) continue;
                out.add(id);
            }
        }
        return new ArrayList<>(out);
    }
}
