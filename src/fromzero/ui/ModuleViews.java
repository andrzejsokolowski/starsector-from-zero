package fromzero.ui;

import java.awt.Color;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.util.Misc;

import fromzero.Leader;
import fromzero.Settings;
import fromzero.State;
import fromzero.flotilla.Build;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Flotilla;
import fromzero.flotilla.Module;
import fromzero.flotilla.Modules;
import fromzero.flotilla.Workshop;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.req.GamePlayer;

/** The Modules column of the Frames page and the Crew page of the From Zero tab (0.3.0). */
final class ModuleViews {

    private static final float ROW_H = 58f;

    private ModuleViews() {
    }

    static SpriteAPI art(Modules.Type t) {
        try {
            return Global.getSettings().getSprite("fz_modules", t.art);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String num(float v) {
        return FrameCard.num(v);
    }

    /** "+110 cargo" or "houses 5 crew". */
    static String effectLine(Modules.Type t, float amount) {
        Modules.Family fam = Modules.get().family(t.family);
        String e = fam == null ? "" : fam.effect;
        if (Modules.CARGO.equals(e)) return "+" + num(amount) + " cargo";
        if (Modules.FUEL.equals(e)) return "+" + num(amount) + " fuel";
        if (Modules.CREW.equals(e)) return "+" + num(amount) + " crew space";
        return "houses " + num((float) Math.floor(amount)) + " embarked crew";
    }

    // ---- The Modules column on the Frames page ----

    static void column(FromZeroPage.Panel p, Frame f, float x, float y, float w, float bottom) {
        int cap = Flotilla.capacity(f);
        int used = Flotilla.usedWeight(f, State.get().builds());
        p.heading("Modules", x, y, 120f);
        p.text("Capacity used: " + used + " of " + cap + ". Houses " + Flotilla.frameHousing(f)
                + " embarked crew.", Misc.getGrayColor(), x, y + 26f, w);
        y += 50f;
        if (p.picking) {
            picker(p, f, x, y, w, bottom);
            return;
        }
        p.button("mod_pick", "Build a module", x, y, 180f, 26f, true);
        p.tip(x, y, 180f, 26f, "Your spare embarked crew builds it. Starting a build needs a dock.");
        y += 34f;

        List<Frame> all = Frames.owned();
        int rows = Math.max(1, (int) ((bottom - y) / (ROW_H + 4f)));
        List<Module> mods = f.modules();
        int total = mods.size() + buildsOn(f).size();
        p.modulesFirst = Math.max(0, Math.min(p.modulesFirst, Math.max(0, total - rows)));
        int i = 0;
        boolean docked = Leader.dock() != null;
        for (Module m : mods) {
            if (i++ < p.modulesFirst) continue;
            if (y + ROW_H > bottom) break;
            Modules.Type t = m.type();
            if (t == null) continue;
            p.box(x, y, w, ROW_H, Canvas.ROW, Canvas.CARD_EDGE);
            p.picture(art(t), x + 6f, y + 6f, 46f, 46f);
            float tx = x + 60f;
            float tw = w - 60f - 150f;
            float strength = Flotilla.strength(m);
            p.text(t.name, Canvas.GOLD, tx, y + 4f, tw);
            String line = effectLine(t, Flotilla.effect(f, m, all));
            float bonus = Flotilla.bonus(f, m, all);
            if (bonus > 0) line += " (+" + Math.round(bonus * 100f) + "%)";
            p.text(line, Misc.getTextColor(), tx, y + 21f, tw);
            List<Modules.Synergy> syn = Flotilla.synergies(f, m, all);
            if (!syn.isEmpty()) {
                String[] lines = new String[syn.size()];
                for (int k = 0; k < lines.length; k++) lines[k] = syn.get(k).name + ": " + syn.get(k).desc;
                p.tip(tx, y + 21f, tw, 18f, lines);
            }
            if (t.crew > 0) {
                Color c = strength >= 1f ? Misc.getTextColor() : Misc.getNegativeHighlightColor();
                p.text("Crew " + m.assigned + " of " + t.crew + " (" + Math.round(strength * 100f) + "%)", c, tx,
                        y + 38f, tw);
                p.button("mod_minus:" + m.id, "-", x + w - 144f, y + 30f, 26f, 22f, m.assigned > 0);
                p.button("mod_plus:" + m.id, "+", x + w - 114f, y + 30f, 26f, 22f,
                        m.assigned < t.crew && Crew.spare() > 0);
                p.tip(x + w - 114f, y + 30f, 26f, 22f, "Spare embarked crew: " + Crew.spare() + ".");
            } else {
                p.text("Needs no crew", Misc.getGrayColor(), tx, y + 38f, tw);
            }
            String rm = ("mod_remove:" + m.id).equals(p.armed) ? "Sure?" : "Remove";
            p.button("mod_remove:" + m.id, rm, x + w - 80f, y + 6f, 72f, 22f, docked);
            p.tip(x + w - 80f, y + 6f, 72f, 22f, docked
                    ? "Take it out for " + Misc.getDGSCredits(Workshop.refund(t)) + ". Its crew becomes spare."
                    : "Dock at a market with a spaceport or station to take modules out.");
            y += ROW_H + 4f;
        }
        for (Build b : buildsOn(f)) {
            if (i++ < p.modulesFirst) continue;
            if (y + ROW_H > bottom) break;
            buildRow(p, b, x, y, w, true);
            y += ROW_H + 4f;
        }
        if (mods.isEmpty() && buildsOn(f).isEmpty()) {
            p.text("No modules yet.", Misc.getGrayColor(), x, y, w);
        }
    }

    private static List<Build> buildsOn(Frame f) {
        List<Build> out = new java.util.ArrayList<>();
        for (Build b : State.get().builds()) if (f.id.equals(b.frameId)) out.add(b);
        return out;
    }

    /** One build in progress, with Cancel while nobody has worked on it. */
    static void buildRow(FromZeroPage.Panel p, Build b, float x, float y, float w, boolean onFrame) {
        Modules.Type t = b.type();
        if (t == null) return;
        p.box(x, y, w, ROW_H, Canvas.CARD, Canvas.GOLD);
        p.picture(art(t), x + 6f, y + 6f, 46f, 46f);
        float tx = x + 60f;
        float tw = w - 60f - 90f;
        Frame f = Frames.find(b.frameId);
        String head = "Building: " + t.name + (onFrame || f == null ? "" : " on " + f.name);
        p.text(head, Canvas.GOLD, tx, y + 4f, tw);
        boolean first = !State.get().builds().isEmpty() && State.get().builds().get(0) == b;
        int spare = Crew.spare();
        String status;
        if (!first) status = "Waits for the build before it";
        else if (spare <= 0) status = "Waits for spare embarked crew";
        else status = "About " + (int) Math.ceil(Flotilla.daysLeft(b, spare)) + " days, " + spare + " crew building";
        p.text(num(b.done) + " of " + num(t.work) + " crew-days. " + status, Misc.getGrayColor(), tx, y + 24f, tw);
        if (b.done <= 0f) {
            p.button("mod_cancel:" + b.id, "Cancel", x + w - 84f, y + 16f, 76f, 24f, true);
            p.tip(x + w - 84f, y + 16f, 76f, 24f, "Nobody has worked on it yet: you get back everything you paid.");
        }
    }

    /** The list of modules to build, the chosen one's cost and Build. */
    private static void picker(FromZeroPage.Panel p, Frame f, float x, float y, float w, float bottom) {
        p.button("mod_pick_back", "Back", x, y, 100f, 26f, true);
        y += 34f;
        List<Modules.Type> types = Modules.get().allTypes();
        Modules.Type sel = p.pickType == null ? null : Modules.get().type(p.pickType);
        if (sel == null) sel = types.get(0);
        p.pickType = sel.id;
        for (Modules.Type t : types) {
            p.toggle("mod_type:" + t.id, "", x, y, w, 30f, t == sel);
            p.picture(art(t), x + 4f, y + 2f, 26f, 26f);
            p.text(t.name + ": " + effectLine(t, t.amount), Misc.getTextColor(), x + 36f, y + 6f, w - 40f);
            y += 32f;
        }
        y += 6f;
        Modules.Family fam = Modules.get().family(sel.family);
        p.text((fam == null ? "" : fam.desc) + " Weight " + sel.weight + ", crew " + sel.crew + ".",
                Misc.getGrayColor(), x, y, w);
        y += 20f;
        p.text("Takes " + num(sel.work) + " crew-days: each spare embarked crew does one a day.",
                Misc.getGrayColor(), x, y, w);
        y += 24f;
        String why = Workshop.cannotBuild(f, sel);
        p.button("mod_build", "Build it on " + f.name, x, y, 260f, 28f, why == null);
        if (why != null) p.tip(x, y, 260f, 28f, why);
        y += 34f;
        FrameCard.requirements(p, sel.cost, GamePlayer.INSTANCE, x, y, w);
    }

    // ---- The Crew page ----

    static void crewPage(FromZeroPage.Panel p, float top) {
        float x = 20f;
        float w = Math.min(640f, p.width() - 40f);
        Flotilla.Totals t = Crew.totals();
        int unit = Settings.crewUnit();
        int embarked = Crew.embarked();
        int spare = Crew.spare();
        float y = top;
        p.heading("Embarked crew", x, y, w);
        y += 28f;
        p.text("Aboard: " + embarked + " (" + num(embarked * unit) + " people). Room for " + t.housing + ".", x, y, w);
        y += 20f;
        p.text("Working in modules: " + t.working + ". Spare, building modules: " + spare + ".", x, y, w);
        y += 20f;
        p.text("Pay: " + Misc.getDGSCredits(Crew.monthlySalary()) + " a month, half of what combat crew gets.",
                x, y, w);
        y += 20f;
        p.text("One embarked crew is " + unit + " crew from your cargo (LunaLib setting).", Misc.getGrayColor(), x, y,
                w);
        y += 28f;
        int can = Crew.canEmbark();
        int crewInCargo = Global.getSector().getPlayerFleet().getCargo().getCrew();
        String inTip = "Crew in your cargo: " + num(crewInCargo) + ". Room aboard: " + Crew.room() + ".";
        p.button("crew_in:1", "Embark 1", x, y, 110f, 28f, can >= 1);
        p.tip(x, y, 110f, 28f, inTip);
        p.button("crew_in:10", "Embark 10", x + 116f, y, 110f, 28f, can >= 10);
        p.tip(x + 116f, y, 110f, 28f, inTip);
        String outTip = "Only spare crew can leave. Spare: " + spare + ".";
        p.button("crew_out:1", "Disembark 1", x + 250f, y, 120f, 28f, spare >= 1);
        p.tip(x + 250f, y, 120f, 28f, outTip);
        p.button("crew_out:10", "Disembark 10", x + 376f, y, 120f, 28f, spare >= 10);
        p.tip(x + 376f, y, 120f, 28f, outTip);
        y += 36f;
        p.button("crew_fill", "Fill every module", x, y, 180f, 28f, spare > 0 && lacking() > 0);
        p.tip(x, y, 180f, 28f, "Puts spare crew into modules that lack crew.");
        y += 44f;

        p.heading("Your fleet", x, y, w);
        y += 28f;
        FleetMemberAPI carrier = carrier();
        p.text("The flotilla adds " + num(t.cargo) + " cargo, " + num(t.fuel) + " fuel and " + num(t.crew)
                + " crew space" + (carrier == null ? "." : ", carried by " + carrier.getShipName() + "."), x, y, w);
        y += 20f;
        if (Settings.civilianOff()) {
            p.text("Your civilian ships carry no cargo or fuel, and no spare crew.", Misc.getGrayColor(), x, y, w);
            y += 20f;
        }
        if (Settings.combatHalf()) {
            p.text("Your combat ships carry half their cargo and fuel.", Misc.getGrayColor(), x, y, w);
            y += 20f;
        }
        if (Settings.logisticsModsOff()) {
            p.text("Logistics hull mods do nothing on your ships outside combat.", Misc.getGrayColor(), x, y, w);
            y += 20f;
        }
        p.text("All three can be turned off in From Zero's LunaLib settings.", Misc.getGrayColor(), x, y, w);

        // The building queue, on the right.
        float qx = x + w + 30f;
        float qw = p.width() - qx - 20f;
        if (qw < 300f) return;
        p.heading("Modules being built", qx, top, qw);
        float qy = top + 28f;
        List<Build> builds = State.get().builds();
        if (builds.isEmpty()) {
            p.text("Nothing. Start a build from a frame on the Frames page.", Misc.getGrayColor(), qx, qy, qw);
            return;
        }
        for (Build b : builds) {
            if (qy + ROW_H > p.height() - 70f) break;
            buildRow(p, b, qx, qy, qw, false);
            qy += ROW_H + 4f;
        }
    }

    /** Crew units the modules still lack. */
    private static int lacking() {
        int n = 0;
        for (Frame f : Frames.owned()) {
            for (Module m : f.modules()) {
                Modules.Type t = m.type();
                if (t != null && t.crew > m.assigned) n += t.crew - m.assigned;
            }
        }
        return n;
    }

    private static FleetMemberAPI carrier() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return null;
        FleetMemberAPI leader = Leader.inFleet();
        if (leader != null) return leader;
        return fleet.getFlagship();
    }

    // ---- Actions ----

    /** Handles the "mod" and "crew" actions. False when the action is not one of them. */
    static boolean act(FromZeroPage.Panel p, String a) {
        Frame f = p.selectedFrameOrNull();
        if ("mod_pick".equals(a)) {
            p.picking = true;
        } else if ("mod_pick_back".equals(a)) {
            p.picking = false;
        } else if (a.startsWith("mod_type:")) {
            p.pickType = a.substring(9);
        } else if ("mod_build".equals(a)) {
            Modules.Type t = Modules.get().type(p.pickType);
            if (f != null && t != null) {
                Build b = Workshop.build(f, t);
                if (b == null) p.say("The build could not be started.", Misc.getNegativeHighlightColor());
                else {
                    p.say("Started: " + t.name + " on " + f.name + ".", Misc.getPositiveHighlightColor());
                    p.picking = false;
                }
            }
        } else if (a.startsWith("mod_cancel:")) {
            String id = a.substring(11);
            for (Build b : State.get().builds()) {
                if (b.id.equals(id)) {
                    if (Workshop.cancel(b)) p.say("Cancelled. Everything paid is back.", Misc.getPositiveHighlightColor());
                    break;
                }
            }
        } else if (a.startsWith("mod_minus:") || a.startsWith("mod_plus:") || a.startsWith("mod_remove:")) {
            String id = a.substring(a.indexOf(':') + 1);
            Module m = null;
            Frame owner = null;
            for (Frame g : Frames.owned()) {
                for (Module x : g.modules()) {
                    if (x.id.equals(id)) {
                        m = x;
                        owner = g;
                    }
                }
            }
            if (m == null) return true;
            if (a.startsWith("mod_minus:")) Workshop.assign(m, -1);
            else if (a.startsWith("mod_plus:")) Workshop.assign(m, 1);
            else if (!a.equals(p.armed)) {
                p.armed = a;
                return true;
            } else if (Workshop.remove(owner, m)) {
                p.say("Took the " + m.type().name + " out of " + owner.name + ".", Misc.getPositiveHighlightColor());
            }
        } else if (a.startsWith("crew_in:")) {
            int n = Integer.parseInt(a.substring(8));
            if (Crew.embark(n)) p.say("Embarked " + n + ".", Misc.getPositiveHighlightColor());
        } else if (a.startsWith("crew_out:")) {
            int n = Integer.parseInt(a.substring(9));
            if (Crew.disembark(n)) p.say("Disembarked " + n + ".", Misc.getPositiveHighlightColor());
        } else if ("crew_fill".equals(a)) {
            int n = Workshop.fillAll();
            p.say("Put " + n + " crew into modules.", Misc.getPositiveHighlightColor());
        } else {
            return false;
        }
        return true;
    }
}
