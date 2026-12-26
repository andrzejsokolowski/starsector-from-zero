package fromzero.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.combat.ShieldAPI.ShieldType;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.combat.WeaponAPI.WeaponSize;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.loading.WeaponSlotAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.Leader;
import fromzero.State;
import fromzero.leader.Ladder;
import fromzero.leader.TemporalKey;
import fromzero.leader.Upgrade;
import fromzero.req.GamePlayer;

/**
 * 0.21.0 (FZ-41): the Leader page. Left: the leader ship as it is now (and Bring it back), with what it has. Right: the
 * next step up the line, what it gives and what it costs, and the Upgrade button. Along the bottom: the hulls reached so
 * far (0.21.6: later ones are hidden).
 */
final class LeaderBoard {

    private static final Color GOLD = new Color(240, 200, 90);

    private LeaderBoard() {
    }

    static void build(FromZeroPage.Panel p, float top, float m, float width, float height) {
        Ladder ladder = Ladder.get();
        FleetMemberAPI member = Leader.inFleet();
        State state = State.get();
        ShipVariantAPI variant = member != null ? member.getVariant() : state.getLeaderSnapshot();
        if (variant == null) variant = Global.getSettings().getVariant(Leader.START_VARIANT);
        ShipHullSpecAPI hull = variant.getHullSpec();
        String hullId = hull.getBaseHullId() != null ? hull.getBaseHullId() : hull.getHullId();
        String name = member != null ? member.getShipName() : state.getLeaderName();
        float bottom = height - 60f;
        float lineH = 150f;
        float lineY = bottom - lineH;

        // ---- Now ----
        float leftW = Math.min(620f, (width - 2f * m) * 0.47f);
        float y = top + 4f;
        p.panelBox(m - 8f, y - 8f, leftW + 16f, lineY - 16f - y + 8f);
        p.section("Your leader ship", m, y, leftW);
        y += Canvas.SECTION_H + 8f;
        SpriteAPI s = sprite(hull);
        p.picture(s, m + 6f, y, 150f, 170f);
        float x = m + 172f;
        float w = leftW - 172f;
        p.label(name == null ? hull.getHullName() : name, GOLD, x, y, w, 24f, Alignment.LMID, Fonts.INSIGNIA_LARGE);
        p.text(hull.getHullName() + ", " + ladder.stepName(hullId), x, y + 28f, w);
        Leader.Where where = Leader.where();
        if (where == Leader.Where.FLEET) {
            p.text("In your fleet", Misc.getPositiveHighlightColor(), x, y + 50f, w);
        } else if (where == Leader.Where.STORAGE) {
            MarketAPI at = Leader.inStorage();
            p.text("In storage at " + (at == null ? "a market" : at.getName()), x, y + 50f, w);
        } else {
            p.text("Not in your fleet", Misc.getNegativeHighlightColor(), x, y + 50f, w);
            float fee = Leader.fee();
            MarketAPI dock = Leader.dock();
            boolean rich = Leader.credits() >= fee;
            p.button("bring_back", "Bring it back: " + Misc.getDGSCredits(fee), x, y + 76f, Math.min(260f, w), 30f,
                    dock != null && rich);
            if (dock == null) p.tip(x, y + 76f, Math.min(260f, w), 30f, "You need to dock at a market with a spaceport or station.");
            else if (!rich) p.tip(x, y + 76f, Math.min(260f, w), 30f, "You only have " + Misc.getDGSCredits(Leader.credits()) + ".");
            else p.tip(x, y + 76f, Math.min(260f, w), 30f,
                    "You get your ship back with its hull mods and S-mods, but without its weapons, its fighters and any hull"
                            + " mods that use up an item.");
        }
        float ly = y + (where == Leader.Where.GONE ? 116f : 80f);
        for (String line : facts(hull)) {
            p.marked(line, Misc.getTextColor(), x, ly, w);
            ly += 20f;
        }
        y = Math.max(y + 178f, ly + 6f);
        List<String> bonuses = bonuses(hull, null);
        if (!bonuses.isEmpty() && y + 40f < lineY - 16f) {
            p.section("What it has", m, y, leftW);
            y += Canvas.SECTION_H + 6f;
            for (String b : bonuses) {
                if (y + 18f > lineY - 16f) break;
                com.fs.starfarer.api.ui.LabelAPI l = p.marked(b, Misc.getTextColor(), m, y, leftW);
                y += Math.max(18f, l.autoSizeToWidth(leftW).getHeight()) + 4f;
            }
        }

        // ---- Next ----
        float rx = m + leftW + 30f;
        float rw = width - m - rx;
        float ry = top + 4f;
        p.panelBox(rx - 8f, ry - 8f, rw + 16f, lineY - 16f - ry + 8f);
        // 0.22.0: the step after the highest reached (the ship may fly a lower design it picked again).
        Ladder.Step next = Upgrade.next();
        if (next == null) {
            p.section("Fully upgraded", rx, ry, rw);
            p.text("Your leader ship is in its final form.", Misc.getGrayColor(), rx, ry + Canvas.SECTION_H + 10f, rw);
        } else {
            ShipHullSpecAPI to = Global.getSettings().getHullSpec(next.hullId);
            p.section("Next: " + to.getHullName() + " (" + ladder.stepName(next.hullId) + ")", rx, ry, rw);
            ry += Canvas.SECTION_H + 8f;
            p.picture(sprite(to), rx + 6f, ry, 170f, 190f);
            float nx = rx + 190f;
            float nw = rw - 190f;
            // 0.21.7 (the author, on the Next panel: "replace wth real name", "REMOVE this line, replace name by default"):
            // the next ship's own name in gold on top, as the left panel shows yours; no "takes the name" line.
            String nextName = next.rename != null ? next.rename : name;
            p.label(nextName == null ? to.getHullName() : nextName, GOLD, nx, ry, nw, 24f, Alignment.LMID, Fonts.INSIGNIA_LARGE);
            float ny = ry + 34f;
            for (String line : facts(to)) {
                p.marked(line, Misc.getTextColor(), nx, ny, nw);
                ny += 20f;
            }
            List<String> added = bonuses(to, hull);
            for (String b : added) {
                com.fs.starfarer.api.ui.LabelAPI l = p.marked(Canvas.green("New: ") + b, Misc.getTextColor(), nx, ny, nw);
                ny += Math.max(18f, l.autoSizeToWidth(nw).getHeight()) + 4f;
            }
            // The button under the next hull's facts, so a long cost list never pushes it onto the line below
            // (it did at 1920x1080 with five feats).
            ny += 8f;
            String why = Upgrade.cannot();
            float bw = Math.min(320f, nw);
            p.button("ld_up", "Upgrade to " + to.getHullName(), nx, ny, bw, 30f, why == null);
            p.tip(nx, ny, bw, 30f, why != null ? why : "Requires dock.",
                    "Your ship keeps its officer, hull mods and S-mods, and takes the name above. Weapons that no longer fit go to your cargo.");
            ny += 30f;
            ry = Math.max(ry + 200f, ny + 8f);
            FrameCard.costIcons(p, next.cost(), GamePlayer.INSTANCE, rx, ry, rw);
        }

        // ---- The line ----
        float lw = width - 2f * m;
        p.panelBox(m - 8f, lineY - 8f, lw + 16f, bottom - lineY + 8f);
        // 0.21.6 (the author: "is 'the line' at the bottom visible without unlocking the next tier? It shouldn't be."):
        // only the hulls already reached; the next one shows in the Next panel above, the rest stay hidden.
        p.section("Your ship's designs so far", m, lineY, lw);
        float cy = lineY + Canvas.SECTION_H + 6f;
        float ch = bottom - cy - 4f;
        int n = ladder.steps.size();
        float cw = lw / n;
        int at = Math.max(0, ladder.index(hullId));
        // 0.22.0 (the author: "Allow to pick your current ship design from any of the previously unlocked ones"): every
        // hull up to the highest reached; click one to take that design (docked, free).
        int reached = Upgrade.top();
        for (int i = 0; i <= reached && i < n; i++) {
            Ladder.Step st = ladder.steps.get(i);
            ShipHullSpecAPI h = Global.getSettings().getHullSpec(st.hullId);
            float bx = m + i * cw;
            if (i != at) p.toggle("ld_pick:" + i, "", bx + 1f, cy, cw - 2f, ch, false);
            p.picture(sprite(h), bx + 4f, cy + 2f, cw - 8f, ch - 4f, null);
            if (i == at) p.box(bx + 1f, cy, cw - 2f, ch, new Color(0, 0, 0, 0), GOLD);
            List<String> tip = new ArrayList<>();
            tip.add(h.getHullName() + " (" + ladder.stepName(st.hullId) + ")");
            tip.add(h.getDesignation() + ". " + mounts(h) + ".");
            if (st.rename != null) tip.add("Ship name: " + st.rename + ".");
            if (i == at) {
                tip.add("Your leader ship uses this design now.");
            } else {
                String why = Upgrade.cannotPick(i);
                tip.add(why == null ? Canvas.green("Click to use this design.") : Canvas.red(why));
            }
            p.tip(bx, cy, cw, ch, tip.toArray(new String[0]));
        }
    }

    /** The Leader page's own buttons; false for any other action. */
    static boolean act(FromZeroPage.Panel p, String a) {
        if (a.startsWith("ld_pick:")) {
            String said = Upgrade.pick(Integer.parseInt(a.substring(8)));
            p.say(said, said.startsWith("Your leader ship is now") ? Misc.getPositiveHighlightColor()
                    : Misc.getNegativeHighlightColor());
            return true;
        }
        if (!"ld_up".equals(a)) return false;
        String why = Upgrade.cannot();
        if (why != null) {
            p.say(why, Misc.getNegativeHighlightColor());
        } else if (Upgrade.upgrade()) {
            p.say("Your leader ship is now " + Leader.inFleet().getHullSpec().getHullName() + ".",
                    Misc.getPositiveHighlightColor());
        }
        return true;
    }

    private static SpriteAPI sprite(ShipHullSpecAPI h) {
        String path = h.getSpriteName();
        try {
            Global.getSettings().loadTexture(path);
        } catch (Exception ignored) {
            // Already loaded, or not there: the picture stays blank.
        }
        return Global.getSettings().getSprite(path);
    }

    /** Size and mounts, defense, system, ordnance points and the main numbers. */
    static List<String> facts(ShipHullSpecAPI h) {
        List<String> out = new ArrayList<>();
        out.add(h.getDesignation() + ": " + mounts(h));
        ShieldType st = h.getShieldType();
        String shield = st == null || st == ShieldType.NONE ? "no shield"
                : (st == ShieldType.OMNI ? "omni shield, " : "front shield, ") + (int) h.getShieldSpec().getArc() + " degrees";
        String sys = h.getShipSystemId() == null || h.getShipSystemId().isEmpty() ? "no ship system"
                : Global.getSettings().getShipSystemSpec(h.getShipSystemId()).getName();
        out.add(cap(shield) + ", " + sys);
        out.add("Ordnance points " + Canvas.yellow(Misc.getWithDGS(h.getOrdnancePoints(null))) + ", hull "
                + Canvas.yellow(Misc.getWithDGS(h.getHitpoints())) + ", armor " + Canvas.yellow(Misc.getWithDGS(h.getArmorRating())));
        out.add("Flux " + Canvas.yellow(Misc.getWithDGS(h.getFluxCapacity())) + ", dissipation "
                + Canvas.yellow(Misc.getWithDGS(h.getFluxDissipation())) + ", top speed "
                + Canvas.yellow(Misc.getWithDGS(h.getEngineSpec().getMaxSpeed())));
        return out;
    }

    /** "1 large, 4 medium and 5 small mounts (energy, synergy)". */
    static String mounts(ShipHullSpecAPI h) {
        int large = 0, medium = 0, small = 0;
        Set<String> types = new LinkedHashSet<>();
        for (WeaponSlotAPI slot : h.getAllWeaponSlotsCopy()) {
            if (!slot.isWeaponSlot() || slot.isBuiltIn() || slot.isDecorative() || slot.isSystemSlot()) continue;
            if (slot.getSlotSize() == WeaponSize.LARGE) large++;
            else if (slot.getSlotSize() == WeaponSize.MEDIUM) medium++;
            else small++;
            types.add(slot.getWeaponType().name().toLowerCase());
        }
        List<String> parts = new ArrayList<>();
        if (large > 0) parts.add(large + " large");
        if (medium > 0) parts.add(medium + " medium");
        if (small > 0) parts.add(small + " small");
        if (parts.isEmpty()) return "no mounts";
        return Misc.getJoined("and", parts) + ((small > 0 ? small : medium > 0 ? medium : large) == 1 ? " mount" : " mounts") + " ("
                + String.join(", ", types) + ")";
    }

    /** The era bonuses built into a hull; with {@code than}, only those that hull lacks. */
    private static List<String> bonuses(ShipHullSpecAPI h, ShipHullSpecAPI than) {
        List<String> out = new ArrayList<>();
        String sys = h.getShipSystemId();
        if ("fz_phase_skimmer".equals(sys) && (than == null || !sys.equals(than.getShipSystemId()))) {
            out.add(Canvas.yellow("Phase Skimmer") + " (F): teleports the ship up to 500 units, with five charges.");
        }
        for (String mod : h.getBuiltInMods()) {
            if (than != null && than.getBuiltInMods().contains(mod)) continue;
            if ("fz_era_threat".equals(mod)) {
                out.add(Canvas.yellow("Self-Repairing Plating") + ": repairs the hull and armor during battle.");
            } else if ("fz_era_shrouded".equals(mod)) {
                out.add(Canvas.yellow("Shroud Drive") + ": +25% top speed and +50% handling.");
            } else if (fromzero.leader.Ladder.TRIAD_SHIELDS.equals(mod)) {
                // 0.22.0 (the author: "Dump the hex shields. Replace them with Triad shields hullmod"): the mod's own.
                out.add(Canvas.yellow("Triad Shields") + ": an extra shield over the hull that takes hits first.");
            } else if ("fz_temporal".equals(mod)) {
                out.add(Canvas.yellow("Temporal Shell") + " (" + TemporalKey.keyName() + "): makes time run three times faster for the ship.");
            }
        }
        return out;
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
