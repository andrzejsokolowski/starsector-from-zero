package fromzero;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;

import com.thoughtworks.xstream.XStream;
import com.thoughtworks.xstream.io.xml.DomDriver;

import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;
import fromzero.frames.Layout;
import fromzero.req.Player;
import fromzero.req.Requirement;
import fromzero.req.Requirements;
import fromzero.shop.Shop;
import fromzero.yard.Job;

/**
 * Headless checks on the game's own Java: the save state survives an XStream round trip, the day number moves once a
 * day, the frame catalog loads, and every requirement kind checks, pays and refunds as it should.
 */
public final class RuntimeCheck {

    private static int failures;

    public static void main(String[] args) throws Exception {
        checkCatalog();
        loadCaptains();
        checkRequirements();
        for (String bad : fromzero.req.TakenCheck.run()) fail(bad);
        checkGrades();
        checkTraitRolls();
        checkModules();
        checkRares();
        checkDerelicts();
        checkUniqueFrames();
        checkOrders();
        checkMerchantModules();
        checkCabin();
        checkResearch();
        checkFrameTexts();
        checkCaptains();
        checkUpgrades();
        checkCommerce();
        checkStores();
        checkSupport();
        checkHalves();
        checkLeaderLine();
        checkRules();
        checkStateRoundTrip();
        checkDayNumber();
        if (failures > 0) {
            System.err.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("RuntimeCheck passed");
    }

    private static void rule(Object... pairs) {
        RuleHooks.test = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) RuleHooks.test.put((String) pairs[i], ((Number) pairs[i + 1]).floatValue());
    }

    /** 1.10.0 (FZ-140): what the rules of Rule Book - Renewed change, and that nothing changes without them. */
    private static void checkRules() throws Exception {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        fromzero.research.Research.testDone = new ArrayList<>();
        Catalog.Model crate = Catalog.get().model("crate");
        fromzero.flotilla.Modules.Type refinery = mods.type("refinery");
        fromzero.flotilla.Modules.Type lab = mods.type("small_lab");
        rule();
        expect("no rules: 3 frames", 3, Frames.limit());
        expect("no rules: the module's own cost", true, refinery.cost() == refinery.cost);
        float work = refinery.work();
        int days = fromzero.yard.Yards.orderDays(crate);
        float sells = Frames.sellValue(frame("r", "crate"));
        float credits = refinery.cost.credits();
        rule("frames_add", -2);
        expect("Minimalist: 2 frames fewer", 1, Frames.limit());
        rule("frames_add", -9);
        expect("never under 1 frame", 1, Frames.limit());
        rule("frames_cap", 2);
        expect("Minimalist, golden: 2 frames", 2, Frames.limit());
        rule("frames_nolimit", 1);
        expect("Hoarder, golden: no limit", true, Frames.limit() > 1000000 && RuleHooks.noFrameLimit());

        rule("cost_mult", 2);
        expect("Dealer Markup: an order costs twice the credits", 36000f, fromzero.yard.Yards.orderCost(crate).credits());
        expect("and twice the metals", 200f, metals(fromzero.yard.Yards.orderCost(crate)));
        expect("a module costs twice the credits", credits * 2f, refinery.cost().credits());
        expect("a merchant asks twice the price", 60000f, fromzero.shop.Merchants.now(30000f));
        expect("a frame sells for the same", sells, Frames.sellValue(frame("r", "crate")));
        rule("cost_mult", 0.25);
        expect("Family Discount: a quarter of the metals", 25f, metals(fromzero.yard.Yards.orderCost(crate)));
        expect("a frame sells for a quarter too", Frames.round(sells * 0.25f), Frames.sellValue(frame("r", "crate")));

        rule("time_mult", 3);
        expect("Smoke Break: an order takes three times as long", days * 3, fromzero.yard.Yards.orderDays(crate));
        expect("and a module", work * 3f, refinery.work());
        rule("one_day", 1);
        expect("Crunch Time: an order takes a day", 1, fromzero.yard.Yards.orderDays(crate));
        expect("a module next to no work", true, refinery.work() <= 0.01f);

        rule("research_mult", 3);
        Frame labs = frame("rl", "crate");
        put(labs, "small_lab", 1, 0, 0, 0);
        expect("Eureka!: 3 research a day is 9", 9f, fromzero.research.Research.pointsPerDay(list(labs), 1f));
        fromzero.flotilla.Module one = labs.modules().get(0);
        one.core = "alpha_core";
        expect("with an Alpha Core 18", 18f, fromzero.research.Research.pointsPerDay(list(labs), 1f));
        rule("lab_no_cores", 1);
        expect("labs without AI cores: the core does nothing", 3f, fromzero.research.Research.pointsPerDay(list(labs), 1f));
        expect("and none can go in", 0, fromzero.flotilla.Cores.allowed(one).size());
        fromzero.flotilla.Cores.burn(list(labs));
        expect("the one inside doesn't wear down", 0, one.coreDays);
        rule("lab_core_days", 30);
        for (int i = 0; i < 29; i++) fromzero.flotilla.Cores.burn(list(labs));
        expect("Planned Obsolescence: day 29", "alpha_core", one.core);
        fromzero.flotilla.Cores.burn(list(labs));
        expect("day 30: burned out", null, one.core);
        one.core = "alpha_core";
        rule("lab_cores_last", 1);
        for (int i = 0; i < 400; i++) fromzero.flotilla.Cores.burn(list(labs));
        expect("Extended Warranty, golden: never", "alpha_core", one.core);
        one.core = null;

        fromzero.research.ResearchDefs defs = fromzero.research.ResearchDefs.get();
        for (fromzero.research.ResearchDefs.Node n : defs.nodes.values()) {
            rule("research_goods_mult", 0);
            expect(n.id + ": no goods", true, n.cost().list().stream().noneMatch(r -> r instanceof Requirement.Commodity
                    || r instanceof Requirement.Item || r instanceof Requirement.Credits));
            rule("research_goods_mult", 3);
            expect(n.id + ": as many lines", n.cost.list().size(), n.cost().list().size());
        }
        rule("open_tiers", 2);
        expect("Early Access: High tech is open", true, fromzero.research.Research.ringOpen(defs.rings.get(2)));
        // 1.13.2 (FZ-147): a study for a tier that is open goes, a node of that tier stays.
        fromzero.research.ResearchJob study = new fromzero.research.ResearchJob();
        study.kind = fromzero.research.ResearchJob.STUDY;
        study.id = defs.rings.get(2).id;
        study.progress = 5f;
        fromzero.research.ResearchJob nodeJob = new fromzero.research.ResearchJob();
        nodeJob.kind = fromzero.research.ResearchJob.NODE;
        nodeJob.id = "m_medhold";
        fromzero.research.Research.testQueue = new ArrayList<>(Arrays.asList(study, nodeJob));
        expect("a study of an open tier is pointless", Arrays.asList(study), fromzero.research.Research.pointless());
        fromzero.research.Research.testQueue = null;

        rule("crew_mult", 1.25);
        int own = mods.type("large_lab").crew;
        expect("Too Many Cooks: rounded up", (int) Math.ceil(own * 1.25f), fromzero.research.Perks.crewNeeded(mods.type("large_lab")));
        rule("crew_mult", 0.01);
        expect("Skeleton Crew: at least 1", 1, fromzero.research.Perks.crewNeeded(lab));
        rule("crew_mult", 0);
        expect("no crew needed", 0, fromzero.research.Perks.crewNeeded(lab));
        one.assigned = 0;
        expect("and it works at full strength", 1f, fromzero.flotilla.Flotilla.strength(labs, one));

        Frame works = frame("rw", "crate");
        put(works, "refinery", 1, 0, 0, 0);
        fromzero.flotilla.Module ref = works.modules().get(0);
        rule();
        float makes = fromzero.flotilla.Flotilla.coreMakes(works, ref);
        float uses = fromzero.flotilla.Flotilla.coreUses(works, ref);
        rule("make_mult", 1.5);
        expect("Overtime: 50% more", makes * 1.5f, fromzero.flotilla.Flotilla.coreMakes(works, ref));
        expect("from the same goods", uses, fromzero.flotilla.Flotilla.coreUses(works, ref));
        fromzero.flotilla.Modules.Extract ex = mods.extract;
        Map<String, Float> giant = new HashMap<>();
        giant.put("volatiles", 10f);
        rule("gather_mult", 3);
        expect("Rock and Stone!: three times", 30f, fromzero.flotilla.Extraction.visit(ex, giant, 1f).get("volatiles"));
        expect("a place still gives 50 at most", 50f, fromzero.flotilla.Extraction.visit(ex, giant, 70f).get("volatiles"));
        rule("gather_mult", 0.25);
        expect("Slag: takes from a full place too", 12.5f, fromzero.flotilla.Extraction.visit(ex, giant, 70f).get("volatiles"));

        Map<String, Float> none = new HashMap<>();
        rule("stability_add", -2);
        expect("Cabin Fever: 2 less", mods.stabilityBase - 2f, fromzero.flotilla.Stores.stability(0f, none));
        rule("stability_max", 3);
        expect("never above 3", 3f, fromzero.flotilla.Stores.stability(9f, none));
        rule("stability_min", 8);
        expect("Found Family, golden: never below 8", 8f, fromzero.flotilla.Stores.stability(-9f, none));

        fromzero.leader.Ladder l = fromzero.leader.Ladder.get() != null ? fromzero.leader.Ladder.get()
                : fromzero.leader.Ladder.parse(json(fromzero.leader.Ladder.PATH));
        rule("upgrade_mult", 0);
        for (fromzero.leader.Ladder.Step s : l.steps) {
            expect(s.hullId + ": no credits or goods", true, s.cost().list().stream().noneMatch(r -> r instanceof Requirement.Commodity
                    || r instanceof Requirement.Credits));
            expect(s.hullId + ": items, ships and feats stay", s.cost.list().stream().filter(r -> !(r instanceof Requirement.Commodity)
                    && !(r instanceof Requirement.Credits)).count(), (long) s.cost().list().size());
        }
        for (int tier = 1; tier <= 3; tier++) expect("Trust Fund has a tier " + tier + " frame", true, RuleWatch.models(tier).size() >= 2);
        RuleHooks.test = null;

        // The achievements name only keys the code sets, and every key has one.
        Set<String> keys = new HashSet<>(Arrays.asList(Milestones.KEYS));
        Set<String> used = new HashSet<>();
        for (String line : Files.readAllLines(Paths.get("data/config/achievements_renewed/achievements.csv"), StandardCharsets.UTF_8)) {
            int at = line.indexOf("memory:" + Milestones.PREFIX);
            if (at < 0) continue;
            String key = line.substring(at + 7 + Milestones.PREFIX.length()).split(",")[0];
            expect("achievement key " + key, true, keys.contains(key));
            used.add(key);
        }
        expect("every achievement key is used", keys.size(), used.size());
        fromzero.research.Research.testDone = null;
    }

    /**
     * 0.21.0 (FZ-40, FZ-41): the leader ship's line. 14 hulls from the Zero to Alpha Omega, names of the steps, a cost on
     * every step, and the mounts in points (small 1, medium 3, large 9; the author: "3 smalls make a medium. 3 mediums
     * make a large ... a pretty linear progression"), read from the .ship files: 666 at Shrouded II, 777 at Alpha Omega.
     */
    private static void checkLeaderLine() throws Exception {
        fromzero.leader.Ladder l = fromzero.leader.Ladder.parse(json(fromzero.leader.Ladder.PATH));
        expect("14 hulls on the line", 14, l.steps.size());
        expect("the first is the Zero", "fz_leader_t0", l.steps.get(0).hullId);
        expect("the Zero's step", "Start", l.stepName("fz_leader_t0"));
        expect("low tech has one step", "Low tech", l.stepName("fz_leader_t1"));
        expect("then Midline I", "Midline I", l.stepName("fz_leader_t2"));
        expect("and Midline II", "Midline II", l.stepName("fz_leader_t3"));
        expect("Shrouded II", "Shrouded II", l.stepName("fz_leader_t11"));
        expect("the last is Omega II", "Omega II", l.stepName("fz_leader_t13"));
        expect("Alpha Omega renames the ship", "Alpha Omega", l.steps.get(13).rename);
        expect("next after the Zero", "fz_leader_t1", l.next("fz_leader_t0").hullId);
        expect("nothing after Alpha Omega", true, l.next("fz_leader_t13") == null);
        for (int i = 1; i < l.steps.size(); i++) {
            expect(l.steps.get(i).hullId + " costs credits", true, l.steps.get(i).cost.credits() > 0f);
            // 0.21.3 (FZ-41 Changes 2): no player level anywhere; from Remnant I a special kill is always required;
            // star systems at most 40.
            boolean special = false;
            for (fromzero.req.Requirement r : l.steps.get(i).cost.list()) {
                java.util.List<fromzero.req.Requirement> parts = r instanceof fromzero.req.Requirement.Group
                        ? ((fromzero.req.Requirement.Group) r).parts() : java.util.Collections.singletonList(r);
                for (fromzero.req.Requirement p : parts) {
                    expect(l.steps.get(i).hullId + " asks no level", false, p instanceof fromzero.req.Requirement.Level);
                    if (p instanceof fromzero.req.Requirement.Feat) {
                        fromzero.req.Requirement.Feat f = (fromzero.req.Requirement.Feat) p;
                        if (fromzero.Feats.SYSTEMS.equals(f.key)) {
                            expect(l.steps.get(i).hullId + " star systems at most 40", true, f.atLeast <= 40);
                        }
                        boolean general = fromzero.Feats.SYSTEMS.equals(f.key) || fromzero.Feats.SURVEYS.equals(f.key)
                                || fromzero.Feats.BATTLES.equals(f.key) || fromzero.Feats.KILLS.equals(f.key);
                        if (!general && r == p) special = true;
                    }
                }
            }
            expect(l.steps.get(i).hullId + " has a required special kill", i >= 6, special);
        }
        expect("Threat I takes a Fragment Fabricator", true,
                l.step("fz_leader_t8").cost.list().stream().anyMatch(r -> r instanceof fromzero.req.Requirement.Item
                        && "fragment_fabricator".equals(((fromzero.req.Requirement.Item) r).id)));
        // 0.21.6 (FZ-41 Changes 5): every step names the ship, each name its own, the last one Alpha Omega.
        java.util.Set<String> shipNames = new java.util.HashSet<>();
        for (fromzero.leader.Ladder.Step st : l.steps) {
            expect(st.hullId + " has a ship name", true, st.rename != null && !st.rename.isEmpty());
            expect(st.hullId + "'s ship name is its own", true, shipNames.add(st.rename));
        }
        expect("Alpha Omega's ship name", "Alpha Omega", l.step("fz_leader_t13").rename);
        // 0.21.4 (FZ-41 Changes 3): a Radiant given up for Remnant II, At the Gates for Alpha Omega, no alpha cores.
        expect("Remnant II takes a Radiant", true,
                l.step("fz_leader_t7").cost.list().stream().anyMatch(r -> r instanceof fromzero.req.Requirement.Ship
                        && "radiant".equals(((fromzero.req.Requirement.Ship) r).hullId)));
        expect("Alpha Omega needs At the Gates", true,
                l.step("fz_leader_t13").cost.list().stream().anyMatch(r -> r instanceof fromzero.req.Requirement.Flag
                        && "$gaATG_missionCompleted".equals(((fromzero.req.Requirement.Flag) r).key)));
        // 0.21.5 (FZ-41 Changes 4, the author: "The threat needed its own item ... remove cores from threat ships"): from
        // Threat I on, no AI cores and no colony items, only the era's own items.
        java.util.Set<String> eraItems = new java.util.HashSet<>(Arrays.asList("fragment_fabricator", "threat_processing_unit",
                "shrouded_substrate"));
        for (int i = 1; i < l.steps.size(); i++) {
            for (fromzero.req.Requirement r : l.steps.get(i).cost.list()) {
                boolean core = r instanceof fromzero.req.Requirement.Commodity
                        && ((fromzero.req.Requirement.Commodity) r).id.endsWith("_core");
                expect(l.steps.get(i).hullId + " takes no alpha cores", false, r instanceof fromzero.req.Requirement.Commodity
                        && "alpha_core".equals(((fromzero.req.Requirement.Commodity) r).id));
                if (i >= 8) {
                    expect(l.steps.get(i).hullId + " takes no AI cores", false, core);
                    if (r instanceof fromzero.req.Requirement.Item) {
                        expect(l.steps.get(i).hullId + " takes only its era's items", true,
                                eraItems.contains(((fromzero.req.Requirement.Item) r).id));
                    }
                }
            }
        }
        int[] points = {1, 2, 3, 5, 6, 8, 13, 26, 48, 52, 65, 78, 85, 91};
        String csv = new String(Files.readAllBytes(Paths.get("data/hulls/ship_data.csv")), StandardCharsets.UTF_8);
        for (int i = 0; i < l.steps.size(); i++) {
            String id = l.steps.get(i).hullId;
            expect(id + " is in ship_data.csv", true, csv.contains("," + id + ","));
            java.nio.file.Path ship = Paths.get("data/hulls/" + id + ".ship");
            if (!Files.exists(ship)) {
                expect(id + ".ship exists", true, false);
                continue;
            }
            JSONObject o = json(ship.toString());
            expect(id + " sprite exists", true, Files.exists(Paths.get(o.getString("spriteName"))));
            int sum = 0;
            org.json.JSONArray slots = o.getJSONArray("weaponSlots");
            for (int k = 0; k < slots.length(); k++) {
                String size = slots.getJSONObject(k).getString("size");
                sum += "LARGE".equals(size) ? 9 : "MEDIUM".equals(size) ? 3 : 1;
            }
            expect(id + " mount points", points[i], sum);
            org.json.JSONArray mods = o.optJSONArray("builtInMods");
            expect(id + " is a leader ship", true, mods != null && mods.toString().contains("\"fz_leader\""));
        }
    }

    private static JSONObject json(String path) throws Exception {
        String text = new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
        // The game's loader takes # comments; these files have none, so plain org.json is enough.
        return new JSONObject(text);
    }

    private static void checkCatalog() throws Exception {
        Catalog c = Catalog.parse(json(Catalog.FRAMES_PATH), json(Catalog.TRAITS_PATH));
        Catalog.set(c);
        // 0.19.0 (FZ-87, FZ-91, the author: "we need 3 frames per tier ... Tier III+ is just an upgraded version of tier
        // III, unlocked by unlocking the next tier"): two frames per tier and a plus frame for tiers I to VI.
        expect("twenty frame models", 20, c.allModels().size());
        expect("six unique ones", 6, c.uniqueModels().size());
        expect("seven tiers", 7, c.tiers.size());
        for (int t = 1; t <= 7; t++) {
            int plain = 0, plus = 0;
            for (Catalog.Model m : c.modelsOfTier(t)) {
                if (m.plus) plus++;
                else plain++;
            }
            expect("two frames in tier " + t, 2, plain);
            expect("plus frames in tier " + t, t < 7 ? 1 : 0, plus);
        }
        expect("a plus frame reads III+", "III+", Catalog.tierName(c.model("galleon")));
        expect("the Spindle is tier I+", "I+", Catalog.tierName(c.model("spindle")));
        for (int t = 1; t <= 7; t++) expect("tier " + t + " orders cost credits", t <= 4, c.tier(t).credits);
        expect("AI-core markets sell tier IV", 4, c.shopAiMarketTier);
        // 1.5.0 (FZ-128): merchants have one of every frame up to their top tier, + frames too, never a unique one.
        String[] stock = {"", "", "raft crate spindle barge trellis caravel", " hulk clipper galleon", " carrack longhaul bulwark"};
        stock[3] = stock[2] + stock[3];
        stock[4] = stock[3] + stock[4];
        for (int top = 2; top <= 4; top++) {
            Shop shop = new Shop();
            fromzero.shop.Merchants.stock(shop, top, new Random(top));
            expect("for sale up to tier " + top, new java.util.TreeSet<>(Arrays.asList(stock[top].split(" "))).toString(),
                    new java.util.TreeSet<>(shop.listings().stream().map(x -> x.model)
                            .collect(java.util.stream.Collectors.toList())).toString());
            expect("one of each up to tier " + top, stock[top].split(" ").length, shop.listings().size());
        }
        // A merchant from an older save keeps what they have, and gets the rest.
        Shop older = new Shop();
        for (int i = 0; i < 3; i++) {
            Shop.Listing l = new Shop.Listing();
            l.model = "raft";
            l.price = 100f + i;
            older.listings().add(l);
        }
        expect("an older save's merchant lacks frames", false, older.everyFrame);
        fromzero.shop.Merchants.stock(older, 2, new Random(1));
        expect("three Rafts become six frames", 6, older.listings().size());
        expect("the first Raft stays", 100f, older.listings().get(0).price);
        expect("and it's done once", true, older.everyFrame);
        expect("the Bulwark is sold", true, c.sold(c.model("bulwark")));
        expect("the Ark isn't", false, c.sold(c.model("ark")));
        expect("the Stowaway isn't", false, c.sold(c.model("stowaway")));
        // 0.19.1 (FZ-91 Changes): fragments by fleet points for every Omega-type ship, modded ones too.
        expect("a Tesseract (40 points) drops 27 Fractal Fragments", 27, fromzero.frames.Fragments.amount(40f));
        expect("a Facet (20 points) drops 13", 13, fromzero.frames.Fragments.amount(20f));
        expect("a Shard (12 points) drops 8", 8, fromzero.frames.Fragments.amount(12f));
        expect("Jaydee's Penrose (240 points) drops the most, 100", 100, fromzero.frames.Fragments.amount(240f));
        // 0.27.0 (FZ-110): what an order's goods are worth is written in the file; every frame sells for much less than
        // it costs, and a tier's plus frame costs more than its plain ones.
        Map<String, Float> base = new HashMap<>();
        base.put("metals", 30f);
        base.put("rare_metals", 200f);
        base.put("heavy_machinery", 150f);
        base.put(Catalog.FRAGMENT, 2000f);
        base.put("threat_processing_unit", 15000f);
        base.put("shrouded_substrate", 5000f);
        for (int t = 1; t <= 7; t++) {
            float worth = 0f;
            for (Requirement r : c.tier(t).order.list()) {
                worth += r instanceof Requirement.Item ? base.get(((Requirement.Item) r).id) * ((Requirement.Item) r).count
                        : base.get(((Requirement.Commodity) r).id) * ((Requirement.Commodity) r).amount;
            }
            expect("tier " + t + ": orderWorth is what its goods come to", worth, c.tier(t).orderWorth);
            float dearest = 0f;
            for (Catalog.Model m : c.modelsOfTier(t)) if (!m.plus) dearest = Math.max(dearest, fromzero.frames.Frames.orderWorth(m));
            for (Catalog.Model m : c.modelsOfTier(t)) {
                float cost = fromzero.frames.Frames.orderWorth(m);
                if (m.plus) expect(m.id + " costs more than the plain ones", true, cost > dearest);
                float sells = fromzero.frames.Frames.sellValue(frame("sale", m.id));
                expect(m.id + " sells for about 22% of its cost: " + sells + " of " + cost, true,
                        sells > cost * 0.2f && sells < cost * 0.24f);
            }
        }
        expect("an Ark costs 750,000 to order", 750000f, fromzero.frames.Frames.orderWorth(c.model("ark")));
        expect("and sells for 165,000", 165000f, fromzero.frames.Frames.sellValue(frame("sale", "ark")));
        expect("never less than 1", 1, fromzero.frames.Fragments.amount(1f));
        expect("an omega-tagged hull of any faction counts", true,
                fromzero.frames.Fragments.omegaType(Arrays.asList("omega", "no_autofit"), "omegaslaught", "pirates"));
        expect("the Penrose counts by its hull id", true,
                fromzero.frames.Fragments.omegaType(Arrays.asList("auto_rec"), "jdp_penrose", "jdp"));
        expect("a pirate Lasher does not", false,
                fromzero.frames.Fragments.omegaType(Arrays.asList("lowtech"), "lasher", "pirates"));
        // 0.19.1 (the author: "Threat ships should have an A rating by default, shrouded shps a B").
        for (String id : new String[] {"ark", "reliquary"}) expect(id + " stealth A", 5, c.model(id).grade("stealth"));
        // 0.22.0 (FZ-91 Changes, the author: "The Tier V cradle ship needs a rebalance - IT's extremely down-sized ...
        // Perhaps peak efficiency, stealth and maintenance?"): S+ in all three.
        for (String p : new String[] {"fuel", "stealth", "maintenance"}) expect("cradle " + p + " S+", 7, c.model("cradle").grade(p));
        // 0.22.0 (the author: "The spindle should be stealthier. It's a needle after all"): stealth A.
        expect("spindle stealth A", 5, c.model("spindle").grade("stealth"));
        for (String id : new String[] {"leviathan", "maw", "chimera"}) expect(id + " stealth B", 4, c.model(id).grade("stealth"));
        // 0.19.2 (the author: "an omega frame should be more detectible/the same as a threat frame ... make them tradeoff that
        // stealth in another way"): Omega frames stealth B; Threat frames pay for their A in supplies, Maintenance E or F.
        for (String id : new String[] {"argosy", "trident"}) expect(id + " stealth B", 4, c.model(id).grade("stealth"));
        expect("ark maintenance E", 1, c.model("ark").grade("maintenance"));
        expect("reliquary maintenance E", 1, c.model("reliquary").grade("maintenance"));
        // The author: "Given all possible upgrades/research/captain buffs - Make it possible to attain S on everything (for
        // omega ships)". The most steps by property, from the data (best frame trait, twice as strong with Old Ione, yard
        // bonus, Light alloys, the captain research, and Old Ione's years, which alone bring every grade to A).
        Map<String, Integer> most = new HashMap<>();
        most.put("weight", 5);
        most.put("fuel", 5);
        most.put("stealth", 4);
        most.put("maintenance", 5);
        most.put("engines", 3);
        for (String id : new String[] {"argosy", "trident"}) {
            for (String p : c.properties.keySet()) {
                expect(id + " can reach S in " + p, true, c.model(id).grade(p) + most.get(p) >= 6);
            }
        }
        // One cell size on every frame (FZ-87, the author: "the placement grid is universally square").
        for (Catalog.Model m : c.allModels()) {
            for (Layout.Bay b : m.grid.bays) {
                expect(m.id + " cell width is the frame's", m.grid.cell, b.cw);
                expect(m.id + " cell height is the frame's", m.grid.cell, b.ch);
            }
        }
        // 0.5.0 (FZ-15): only the Crate can be ordered at the start; Orbital Works and Skunkworks build better.
        expect("start frame blueprints", Arrays.asList("crate"), c.startBlueprints);
        expect("Orbital Works: every grade +1", 1, c.yardBonus.get("orbitalworks").grades);
        expect("Skunkworks: two good traits", 2, c.yardBonus.get("triheavy").goodTraits);
        JSONObject graphics = json("data/config/settings.json").getJSONObject("graphics").getJSONObject("fz_frames");
        for (Catalog.Model m : c.allModels()) {
            expect("art key " + m.art + " is in settings.json", true, graphics.has(m.art));
        }
        expect("fuel use and profile fall with grade", true, c.useMult[7] < c.useMult[0]);
        expect("weight falls with grade", true, c.weightMult[7] < c.weightMult[0]);
        // 0.5.0: the cells of every model, as painted on the repainted pictures.
        // 0.19.0: the Longhaul is 4 by 16 (the author: "not long enough and ... basically loses to the hulk").
        String[] ids = {"raft", "crate", "spindle", "trellis", "barge", "caravel", "hulk", "clipper", "galleon", "longhaul",
            "carrack", "bulwark", "ark", "cradle", "reliquary", "leviathan", "maw", "chimera", "argosy", "trident"};
        // 0.21.8: the Argosy's grid follows its painted holds (core 10 by 11, top arm 4 by 7, bottom arm 4 by 6): 242.
        // 0.27.0 (FZ-110): the Trident's middle holds are 4 wide (3 before), so an XL module fits: 224.
        int[] cells = {12, 13, 19, 22, 24, 36, 54, 52, 60, 64, 66, 84, 108, 55, 140, 182, 160, 192, 242, 224};
        for (int i = 0; i < ids.length; i++) expect(ids[i] + " cells", cells[i], c.model(ids[i]).grid.cells());
        // 0.7.0 (the author: "Nerf the crate into a 4x3 ... plus 1 in the top"): one cell behind the cockpit, a 4x3 hold.
        expect("crate has 2 bays", 2, c.model("crate").grid.bays.size());
        expect("the crate's hold is 4 by 3", "4x3", c.model("crate").grid.bays.get(1).cols + "x"
                + c.model("crate").grid.bays.get(1).rows);
        expect("a bay without its own size takes the frame's", c.model("crate").grid.cell,
                c.model("crate").grid.bays.get(0).cw);
        // 0.7.0 (the author: "mostly F, E, and D tier ... maintenance being like B"): no early frame above C but its
        // maintenance, and the Cradle is no longer A in everything.
        for (Catalog.Model m : c.allModels()) {
            for (String p : c.properties.keySet()) {
                int g = m.grade(p);
                // 0.22.0: the Spindle's stealth and the Cradle are the author's exceptions (see above).
                // 1.5.0 (FZ-129): and the Raft's stealth.
                boolean exception = m.id.equals("cradle")
                        || (Arrays.asList("spindle", "raft").contains(m.id) && Catalog.STEALTH.equals(p));
                if (exception) continue;
                if (m.tier <= 2 && !Catalog.MAINTENANCE.equals(p)) expect(m.id + " " + p + " at most C", true, g <= 3);
                // 0.19.0: tiers I to IV stay at B or under.
                if (m.tier <= 4) expect(m.id + " " + p + " at most B", true, g <= 4);
                // 0.23.0 (FZ-91 Changes 2, the author: "see how the frame scores don't exactly line up linearly?"): tier V
                // reaches A and the V+ frame S, so each tier level scores above the one before it (the Cradle's S+ set it).
                if (m.tier == 5) expect(m.id + " " + p + " at most " + (m.plus ? "S" : "A"), true, g <= (m.plus ? 6 : 5));
            }
        }
        expect("engines push more with a better grade", true, c.engineMult[7] > c.engineMult[0]);
        // The Argosy, the ultimate frame: engines over weight far past every other frame.
        float best = 0f;
        for (Catalog.Model m : c.allModels()) {
            if (m.id.equals("argosy")) continue;
            best = Math.max(best, c.engineMult[m.grade("engines")] / c.weightMult[m.grade("weight")]);
        }
        expect("the Argosy's engines over weight beat every other frame's", true,
                c.engineMult[c.model("argosy").grade("engines")] / c.weightMult[c.model("argosy").grade("weight")] > best);
        JSONObject grades = json("data/config/settings.json").getJSONObject("graphics").getJSONObject("fz_grades");
        for (String p : c.properties.keySet()) {
            // 0.5.0: Weight is a number, not a badge.
            if (Catalog.WEIGHT.equals(p)) continue;
            for (String g : Catalog.GRADES) {
                String key = p + "_" + g.toLowerCase().replace("+", "plus");
                expect("grade badge " + key + " is in settings.json", true, grades.has(key));
            }
        }
        JSONObject broken = json(Catalog.FRAMES_PATH);
        broken.getJSONArray("models").getJSONObject(0).getJSONObject("grid").getJSONArray("bays").getJSONObject(0)
                .put("mask", new JSONArray("[\"#\"]"));
        expectThrows("a mask with too few lines", () -> {
            Catalog.parse(broken, json(Catalog.TRAITS_PATH));
        });
        // A group may not hold something that pays, and feats must be known.
        expectThrows("credits inside a group", () -> Requirements.parse(new JSONArray(
                "[{\"anyOf\":1,\"of\":[{\"credits\":5}]}]"), "test"));
        expectThrows("unknown feat", () -> Requirements.parse(new JSONArray(
                "[{\"feat\":\"nope\",\"atLeast\":1}]"), "test"));
        expectThrows("anyOf more than the lines", () -> Requirements.parse(new JSONArray(
                "[{\"anyOf\":3,\"of\":[{\"level\":1},{\"level\":2}]}]"), "test"));
    }

    private static void checkRequirements() throws Exception {
        Requirements r = Requirements.parse(new JSONArray("["
                + "{\"credits\": 1000},"
                + "{\"commodity\": \"metals\", \"amount\": 50},"
                + "{\"item\": \"corrupted_nanoforge\"},"
                + "{\"ship\": \"radiant\"},"
                + "{\"feat\": \"systems\", \"atLeast\": 10},"
                + "{\"flag\": \"$done\", \"text\": \"Done the thing\"},"
                + "{\"level\": 5},"
                + "{\"anyOf\": 2, \"of\": [{\"feat\": \"battles\", \"atLeast\": 3}, {\"feat\": \"kills\", \"atLeast\": 9},"
                + " {\"level\": 20}]}"
                + "]"), "test");
        FakePlayer rich = FakePlayer.rich();
        expect("rich player meets the list", true, r.met(rich));
        expect("paid", true, r.pay(rich));
        expect("credits taken", 4000f, rich.credits);
        expect("metals taken", 50f, rich.goods.get("metals"));
        expect("item taken", 0, rich.items("corrupted_nanoforge"));
        expect("ship given up", 0, rich.ships("radiant"));
        expect("feats are not taken", 20L, rich.feat("systems"));
        r.refund(rich);
        expect("credits back", 5000f, rich.credits);
        expect("metals back", 100f, rich.goods.get("metals"));
        expect("item back", 1, rich.items("corrupted_nanoforge"));
        expect("ship back", 1, rich.ships("radiant"));
        // 0.21.4 (the author: "never story points").
        expectThrows("story points are refused", () -> Requirements.parse(new JSONArray(
                "[{\"storyPoints\":1}]"), "test"));
        expectThrows("a ship inside a group", () -> Requirements.parse(new JSONArray(
                "[{\"anyOf\":1,\"of\":[{\"ship\":\"radiant\"}]}]"), "test"));

        FakePlayer poor = FakePlayer.rich();
        poor.kills = 0;
        expect("one of three in the group is not enough", false, r.met(poor));
        expect("nothing paid when not met", false, r.pay(poor));
        expect("credits untouched", 5000f, poor.credits);
        expect("metals untouched", 100f, poor.goods.get("metals"));
        poor.kills = 20;
        poor.flagSet = false;
        expect("a missing flag fails the list", false, r.met(poor));

        List<Requirements.Line> lines = r.lines(rich);
        expect("a line per requirement plus the group's three", 11, lines.size());
        expect("group lines are indented", 1, lines.get(8).depth);
        expect("credits line: have / need", "Credits: 5,000/1,000", lines.get(0).text);
        expect("scaled credits", 2000f, r.scaled(2f).credits());
        expect("number format", "1,234,567", Requirement.num(1234567f));
    }

    private static void checkGrades() {
        Catalog.Model raft = Catalog.get().model("raft");
        List<String> traits = Arrays.asList("light", "frugal");
        Map<String, Integer> steps = new HashMap<>();
        steps.put("weight", 9);
        expect("raft weight D", 2, raft.grade("weight"));
        expect("light and nine steps clamp at S+", Catalog.MAX_GRADE, Frame.grade(raft, traits, steps, "weight"));
        expect("frugal takes fuel E to D", 2, Frame.grade(raft, traits, steps, "fuel"));
        // 0.9.2 (FZ-61): weights are ten times what they were, fuel and profile per weight a tenth.
        expect("raft weight at C", 200f, Frame.weight(raft, 3));
        expect("400 weight at C burns 1 fuel per light-year", 1f, Frame.fuelUse(400f, 3));
        expect("a tier 1 frame at D is profile 69", 69f, Frame.profile(raft, 2));
        // 0.7.0 (the author: "maintenance ... would only be the base ship's maintenance without any modules").
        expect("a tier 1 frame at C uses 3 supplies a month", 3f, Frame.supplies(raft, 3));
        expect("a tier 5 frame at B uses 18 x 0.87", 18f * 0.87f, Frame.supplies(Catalog.get().model("cradle"), 4));
        expect("grade name", "S+", Catalog.grade(7));
        // 0.18.4 (FZ-81, the author: "With just 4 ships, I am able to go into +38 burn", then "Ratio-based burn"): extra
        // burn from thrust divided by weight, the same at any fleet size. 0.18.5 (the author: "the vanilla game limits the
        // burn of higher tier frreighters and stuff to 6 ... can go up to 10"): 2 for each doubling, within -2 and +2,
        // base 6.
        // 0.22.0 (FZ-81 Changes 3, the author: "1x = 0 burn. 1.20x = +1, 1.65 = +2, 2x = +3 burn ... up to ~14 with
        // skills"): +1 for each step reached, then 2.5x +4, 3x +5, 4x +6; weight over thrust down to -3.
        Catalog cat = Catalog.get();
        float[] st = cat.burnSteps;
        int loss = cat.maxBurnLoss;
        expect("six steps", 6, st.length);
        expect("thrust equal to weight: +0", 0, fromzero.flotilla.Flotilla.burnChange(900f, 900f, st, loss));
        expect("1.1 times: +0", 0, fromzero.flotilla.Flotilla.burnChange(990f, 900f, st, loss));
        expect("1.2 times: +1", 1, fromzero.flotilla.Flotilla.burnChange(1080f, 900f, st, loss));
        expect("1.65 times: +2", 2, fromzero.flotilla.Flotilla.burnChange(1485f, 900f, st, loss));
        expect("twice: +3", 3, fromzero.flotilla.Flotilla.burnChange(1800f, 900f, st, loss));
        expect("2.5 times: +4", 4, fromzero.flotilla.Flotilla.burnChange(2250f, 900f, st, loss));
        expect("3 times: +5", 5, fromzero.flotilla.Flotilla.burnChange(2700f, 900f, st, loss));
        expect("4 times: +6", 6, fromzero.flotilla.Flotilla.burnChange(3600f, 900f, st, loss));
        expect("ten times: still +6", 6, fromzero.flotilla.Flotilla.burnChange(9000f, 900f, st, loss));
        expect("the same ratio at ten times the size: +1", 1, fromzero.flotilla.Flotilla.burnChange(13500f, 9000f, st, loss));
        expect("weight 1.2 times thrust: -1", -1, fromzero.flotilla.Flotilla.burnChange(900f, 1080f, st, loss));
        expect("weight twice thrust: -3", -3, fromzero.flotilla.Flotilla.burnChange(900f, 1800f, st, loss));
        expect("weight ten times thrust: still -3", -3, fromzero.flotilla.Flotilla.burnChange(900f, 9000f, st, loss));
        expect("no thrust: -3", -3, fromzero.flotilla.Flotilla.burnChange(0f, 1800f, st, loss));
        expect("no frames: +0", 0, fromzero.flotilla.Flotilla.burnChange(600f, 0f, st, loss));
        // A burn fleet: base 6, research +1, four times the thrust: 13, skills on top.
        expect("base 7 and +6", 13f, fromzero.flotilla.Flotilla.burn(7f, 9600f, 2400f, st, loss, 20f));
        expect("never below burn 1", 1f, fromzero.flotilla.Flotilla.burn(2f, 0f, 2000f, st, loss, 20f));
        expect("never above the top", 20f, fromzero.flotilla.Flotilla.burn(19f, 5000f, 1000f, st, loss, 20f));
        // 1.3.0 (FZ-81 Changes 4, the author: "sustained burn which now does 6x2 = 12 -1 = 11 burn (instead of 10 ...)").
        com.fs.starfarer.api.combat.StatBonus fleetBurn = new com.fs.starfarer.api.combat.StatBonus();
        fleetBurn.modifyFlat(fromzero.hullmods.FleetRules.EXTRA_BURN, -1f, "Frame weight");
        expect("base 6, extra -1", 5f, fleetBurn.computeEffective(6f));
        fleetBurn.modifyPercent("sustained_burn", 100f, "Sustained burn");
        expect("base 6, extra -1, Sustained Burn: 11", 11f, fleetBurn.computeEffective(6f));
        // 1.13.1 (FZ-146, the author: "Base burn is increased by sustained burn, and that +1 from skills etc is not").
        expect("the frames' own burn is not counted twice", 0f, fromzero.hullmods.FleetRules.otherBurn(fleetBurn));
        fleetBurn.modifyFlat("navigation", 1f, "Navigation");
        expect("Navigation is extra burn", 1f, fromzero.hullmods.FleetRules.otherBurn(fleetBurn));
        expect("base 6 twice, extra -1 and +1: 12", 12f, fleetBurn.computeEffective(6f));
        expect("base burn 6", 6f, cat.baseBurn);
        Frame built = new Frame();
        built.model = "crate";
        // Engines D: 200 x 3.2 x 0.85.
        // 0.17.0 (FZ-81, the author: "nerf the engine levels per grade level by like 20%"): 200 x 3.2 x 0.68.
        expect("a Crate's own engines push 435", 435.2f, fromzero.flotilla.Flotilla.thrust(built));
        expect("tuned engines push harder", true, Frame.thrust(Catalog.get().model("crate"), 3)
                > fromzero.flotilla.Flotilla.thrust(built));
    }

    private static void checkTraitRolls() throws Exception {
        Random random = new Random(1);
        Catalog c = Catalog.get();
        int[] counts = new int[3];
        for (int i = 0; i < 2000; i++) {
            List<String> t = Frames.rollTraits(random);
            counts[t.size()]++;
            Set<String> props = new HashSet<>();
            for (String id : t) {
                Catalog.Trait tr = c.trait(id);
                for (String p : tr.touches()) {
                    if (!props.add(p)) {
                        fail("two traits on one thing: " + t);
                    }
                }
            }
        }
        // 0.9.2 (FZ-60): 20 traits, half good, each with an icon, family traits on real module families.
        expect("20 traits", 20, c.traits.size());
        int goodCount = 0;
        for (Catalog.Trait tr : c.traits.values()) {
            if (tr.good) goodCount++;
            expect(tr.id + " has an icon file", true,
                    Files.exists(Paths.get("graphics/from_zero/traits/" + tr.id + ".png")));
            expect(tr.id + " touches something", false, tr.touches().isEmpty());
            expect(tr.id + " line says less, never fewer", false, tr.desc.contains("fewer"));
        }
        expect("half the traits are good", 10, goodCount);
        JSONObject traitIcons = json("data/config/settings.json").getJSONObject("graphics").getJSONObject("fz_trait_icons");
        for (String id : c.traits.keySet()) expect(id + " icon is in settings.json", true, traitIcons.has(id));
        expect("some frames have no traits", true, counts[0] > 400);
        expect("some have two", true, counts[2] > 200);
        for (int i = 0; i < 200; i++) {
            List<String> good = Frames.rollGoodTraits(random, 2);
            expect("two good traits", 2, good.size());
            for (String id : good) if (!c.trait(id).good) fail("a bad trait among the good ones: " + good);
            Set<String> props = new HashSet<>();
            for (String id : good) for (String p : c.trait(id).shifts.keySet()) {
                if (!props.add(p)) fail("two good traits on one property: " + good);
            }
        }
    }

    /** A module at a place, whether it fits there or not. */
    private static fromzero.flotilla.Module module(String type, int bay, int x, int y, int rot) {
        fromzero.flotilla.Module m = new fromzero.flotilla.Module();
        m.id = type;
        m.type = type;
        m.bay = bay;
        m.x = x;
        m.y = y;
        m.rot = rot;
        return m;
    }

    private static Frame frame(String id, String model) {
        Frame f = new Frame();
        f.id = id;
        f.model = model;
        f.name = id;
        return f;
    }

    /** Puts a fully crewed module at a place, failing the check when it does not fit there. */
    /** A module on a frame whose place doesn't matter. */
    private static fromzero.flotilla.Module loose(Frame f, String type) {
        fromzero.flotilla.Module m = new fromzero.flotilla.Module();
        m.id = f.id + "_m" + f.modules().size();
        m.type = type;
        m.assigned = m.type().crew;
        f.modules().add(m);
        return m;
    }

    private static fromzero.flotilla.Module put(Frame f, String type, int bay, int x, int y, int rot) {
        fromzero.flotilla.Module m = new fromzero.flotilla.Module();
        m.id = f.id + "_m" + f.modules().size();
        m.type = type;
        m.bay = bay;
        m.x = x;
        m.y = y;
        m.rot = rot;
        if (!fromzero.flotilla.Grid.fits(f, m.type(), bay, x, y, rot, null)) {
            fail(type + " does not fit " + f.model + " bay " + bay + " at " + x + "," + y + " turned " + rot);
        }
        m.assigned = m.type().crew;
        f.modules().add(m);
        return m;
    }

    /** What the synergies of this module are now, by id, in file order. */
    private static String syn(Frame f, fromzero.flotilla.Module m) {
        List<String> ids = new ArrayList<>();
        for (fromzero.flotilla.Modules.Synergy y : fromzero.flotilla.Flotilla.synergies(f, m, list(f))) ids.add(y.id);
        return String.join(",", ids);
    }

    private static void research(String... ids) {
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList(ids));
    }

    /** 1.1.0 (FZ-123): every synergy has its text and number, the new rules, and the two research nodes. */
    private static void checkSynergies(fromzero.flotilla.Modules mods) {
        expect("35 synergies", 35, mods.synergies.size());
        Set<String> ids = new HashSet<>();
        Set<String> lifted = new HashSet<>();
        for (fromzero.flotilla.Modules.Synergy y : mods.synergies) {
            expect(y.id + " once", true, ids.add(y.id));
            expect(y.id + " gives something", true, y.bonus != 0f || y.flat != 0f);
            lifted.add(y.family);
        }
        for (fromzero.flotilla.Modules.Family f : mods.families.values()) {
            if (f.id.equals("rare") || f.id.equals("colonial_lab")) continue;
            expect(f.id + " has a synergy", true, lifted.contains(f.id));
        }
        // Each plain touch synergy works for every pair of small modules put side by side.
        research();
        for (fromzero.flotilla.Modules.Synergy y : mods.synergies) {
            if (y.touching == null || y.through != null) continue;
            fromzero.flotilla.Modules.Type a = smallest(mods, y.family);
            fromzero.flotilla.Modules.Type b = smallest(mods, y.touching);
            Frame f = frame(y.id, "argosy");
            fromzero.flotilla.Module m = put(f, a.id, 0, 0, 0, 0);
            fromzero.flotilla.Module o = null;
            for (int x = 0; x < 8 && o == null; x++) {
                for (int yy = 0; yy < 8 && o == null; yy++) {
                    if (!fromzero.flotilla.Grid.fits(f, b, 0, x, yy, 0, null)) continue;
                    fromzero.flotilla.Module q = put(f, b.id, 0, x, yy, 0);
                    if (fromzero.flotilla.Grid.touching(m, q)) o = q;
                    else f.modules().remove(q);
                }
            }
            expect(y.id + ": found a place side by side", true, o != null);
            expect(y.id + " works", true, ("," + syn(f, m) + ",").contains("," + y.id + ","));
            expect(y.id + ": outlined by its color", y.good(), fromzero.flotilla.Flotilla.partners(f, m).get(o));
            expect(y.id + ": outlined from the other side", y.good(), fromzero.flotilla.Flotilla.partners(f, o).get(m));
            f.modules().remove(o);
            expect(y.id + " stops alone", false, ("," + syn(f, m) + ",").contains("," + y.id + ","));
        }

        // Clear signal: nothing sharing an edge; a module at a corner is fine.
        Frame r = frame("radar", "argosy");
        fromzero.flotilla.Module radar = put(r, "radar_m", 0, 0, 0, 0);
        expect("a radar on its own", "clear_signal", syn(r, radar));
        fromzero.flotilla.Module lab = put(r, "large_lab", 0, 2, 2, 0);
        expect("a lab at its corner leaves it clear", "clear_signal", syn(r, radar));
        expect("110 + 25%", 137.5f, fromzero.flotilla.Flotilla.effect(r, radar, list(r)));
        research("m_symbiosis");
        expect("Symbiosis: also the lab at its corner", "signal_analysis,clear_signal", syn(r, radar));
        expect("Symbiosis: (25% + 10%) x 1.5", 0.525f, fromzero.flotilla.Flotilla.bonus(r, radar, list(r)));
        research();
        r.modules().remove(lab);
        put(r, "radar_s", 0, 2, 0, 0);
        expect("another radar next to it ends it", "", syn(r, radar));

        // Full chain: the refinery next to the forge has to be next to a mining drone bay.
        Frame c = frame("chain", "argosy");
        fromzero.flotilla.Module forge = put(c, "supply_forge", 0, 0, 0, 0);
        fromzero.flotilla.Module ref = put(c, "refinery", 0, 0, 2, 0);
        expect("a refinery: hot metal only", "hot_metal", syn(c, forge));
        fromzero.flotilla.Module drones = put(c, "mining_rig", 0, 0, 4, 0);
        expect("with a mining bay behind it: the full chain", "hot_metal,full_chain", syn(c, forge));
        expect("the refinery gets its ore chute", "ore_chute", syn(c, ref));
        expect("the mining bay goes straight to the smelter", "straight_to_smelter", syn(c, drones));
        expect("the forge outlines both", 2, fromzero.flotilla.Flotilla.partners(c, forge).size());
        expect("the mining bay outlines both", 2, fromzero.flotilla.Flotilla.partners(c, drones).size());
        expect("+30% supplies", 0.3f, fromzero.flotilla.Flotilla.bonus(c, forge, list(c)));
        research("m_handshake");
        expect("Handshake protocol: +45%", 0.45f, fromzero.flotilla.Flotilla.bonus(c, forge, list(c)));
        research("m_handshake", "m_symbiosis");
        expect("both nodes: +60%", 0.6f, fromzero.flotilla.Flotilla.bonus(c, forge, list(c)));
        research();
        c.modules().remove(drones);
        put(c, "mining_rig", 0, 3, 0, 0);
        expect("a mining bay next to the forge is no chain", "hot_metal", syn(c, forge));

        // Zero-G dance floor: the Gravity Ring, no other unique module.
        Frame z = frame("zero", "argosy");
        fromzero.flotilla.Module deck = put(z, "entertainment_s", 0, 0, 0, 0);
        fromzero.flotilla.Module mirror = put(z, "fractal_mirror", 0, 0, 1, 0);
        expect("the Fractal Mirror is no dance floor", "", syn(z, deck));
        z.modules().remove(mirror);
        put(z, "gravity_ring", 0, 0, 1, 0);
        expect("the Gravity Ring is", "zero_g", syn(z, deck));

        // Bad ones never reach over a corner and never get stronger; flat ones come in whole units.
        Frame q = frame("quarters", "argosy");
        fromzero.flotilla.Module home = put(q, "medium_quarters", 0, 0, 0, 0);
        put(q, "refinery", 0, 6, 6, 0);
        fromzero.flotilla.Module dig = put(q, "mining_rig", 0, 0, 2, 0);
        research("m_handshake", "m_symbiosis");
        expect("drilling next door: 1 less", -1f, fromzero.flotilla.Flotilla.flat(q, home, list(q)));
        q.modules().remove(dig);
        dig = put(q, "mining_rig", 0, 2, 2, 0);
        expect("a corner away: nothing bad, even with Symbiosis", "", syn(q, home));
        q.modules().remove(dig);
        put(q, "small_berthing", 0, 2, 0, 0);
        expect("Living decks with both nodes: +2", 2f, fromzero.flotilla.Flotilla.flat(q, home, list(q)));
        research("m_handshake");
        expect("Living decks with one: +1", 1f, fromzero.flotilla.Flotilla.flat(q, home, list(q)));
        research();

        // A Module Fab takes part now.
        Frame b = frame("fab", "argosy");
        fromzero.flotilla.Module fab = put(b, "small_fabricator", 0, 0, 0, 0);
        put(b, "small_stores", 0, 3, 0, 0);
        expect("Parts shelf: 3 crew-days +10%", 3.3f, fromzero.flotilla.Flotilla.workRate(b, fab));
    }

    private static fromzero.flotilla.Modules.Type smallest(fromzero.flotilla.Modules mods, String family) {
        fromzero.flotilla.Modules.Type best = null;
        for (fromzero.flotilla.Modules.Type t : mods.allTypes()) {
            if (t.rare || !t.family.equals(family)) continue;
            if (best == null || t.size() < best.size()) best = t;
        }
        return best;
    }

    /** 0.10.0 (FZ-36 to FZ-39): the research tree loads, unlocks what it should, and its bonuses reach the numbers. */
    private static void checkResearchSteps(fromzero.research.ResearchDefs d) {
        String[][] chains = {{"h_raft", "h_trellis", "h_hulk", "h_t4", "h_t5", "h_t6", "h_t7"}, {"h_cap0", "h_cap1", "h_cap2", "h_cap3", "h_cap4"}, {"m_coolcore1", "m_coolcore2", "m_coolcore3"},
            {"m_medhold", "m_largehold", "m_xlhold"}, {"m_medfab", "m_largefab", "m_xlfab"}, {"m_medlab", "m_largelab", "m_xllab"},
            {"m_gamma", "m_beta", "m_alpha", "m_omega"}, {"m_nanoforge", "m_nanoforge_m", "m_nanoforge_l", "m_nanoforge_xl"}};
        for (String[] c : chains) {
            for (int i = 0; i < c.length; i++) {
                expect(c[i] + " needs the step before it", i == 0 ? new ArrayList<String>() : Arrays.asList(c[i - 1]), d.node(c[i]).needs);
            }
        }
        // By name: every (M), (L), (XL) and II, III, IV with a smaller one on its row needs one of that row.
        for (fromzero.research.ResearchDefs.Node n : d.nodes.values()) {
            String base = n.name.replaceAll(" (\\((M|L|XL)\\)|I+|IV)$", "");
            for (fromzero.research.ResearchDefs.Node o : d.nodes.values()) {
                boolean earlier = o != n && o.branch.equals(n.branch) && o.line == n.line && d.ring(o.ring).index < d.ring(n.ring).index
                        && !base.equals(n.name) && o.name.replaceAll(" (\\((S|M|L|XL)\\)|I+|IV)$", "").equals(base);
                if (earlier) expect(n.id + " needs a smaller one", false, n.needs.isEmpty());
            }
            for (String need : n.needs) {
                expect(n.id + " needs one from an earlier tier", true, d.ring(d.node(need).ring).index < d.ring(n.ring).index);
                expect(n.id + " never needs one that can be missing", true, d.node(need).mod == null);
            }
            boolean addsUp = n.branch.equals("cabin") || n.branch.equals("trade");
            if (addsUp) expect(n.id + " adds up, so it needs nothing", true, n.needs.isEmpty());
        }
        // The queue: nothing starts without its step, M and L can be queued together, cancelling M takes L with it, and an older
        // save's queue with only L in it goes on.
        fromzero.research.Research.testDone = new ArrayList<>();
        List<fromzero.research.ResearchJob> q = new ArrayList<>();
        fromzero.research.Research.testQueue = q;
        expect("Holds (L) without (M)", "You have to research Holds (M) first.", fromzero.research.Research.missing(d.node("m_largehold")));
        expect("Heavy Works names both", "You have to research Refinery (S) and Supply Forge (M) first.",
                fromzero.research.Research.missing(d.node("m_heavyworks")));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_medhold"));
        expect("Holds (L) with (M)", null, fromzero.research.Research.missing(d.node("m_largehold")));
        fromzero.research.Research.testDone = new ArrayList<>();
        for (String id : new String[] {"m_medhold", "f_rota", "m_largehold", "m_xlhold"}) {
            fromzero.research.ResearchJob j = new fromzero.research.ResearchJob();
            j.kind = fromzero.research.ResearchJob.NODE;
            j.id = id;
            q.add(j);
        }
        expect("(L) with (M) in the queue", null, fromzero.research.Research.missing(d.node("m_largehold")));
        expect("cancelling (M) takes (L) and (XL)", Arrays.asList(q.get(2), q.get(3)), fromzero.research.Research.dependents(q.get(0)));
        expect("cancelling another takes nothing", new ArrayList<fromzero.research.ResearchJob>(),
                fromzero.research.Research.dependents(q.get(1)));
        q.get(2).progress = 5f;
        expect("one begun in an older save stays", false, fromzero.research.Research.dependents(q.get(0)).contains(q.get(2)));
        fromzero.research.Research.testQueue = null;
        fromzero.research.Research.testDone = null;
    }

    private static void checkResearch() throws Exception {
        fromzero.research.ResearchDefs d = fromzero.research.ResearchDefs.parse(json(fromzero.research.ResearchDefs.PATH),
                Catalog.get().models.keySet(), fromzero.flotilla.Modules.get().types.keySet());
        fromzero.research.ResearchDefs.set(d);
        checkSynergies(fromzero.flotilla.Modules.get());
        fromzero.research.Research.testDone = null;
        expect("seven rings", 7, d.rings.size());
        // 1.1.0 (FZ-124): metals open midline, transplutonics high tech; the others keep their feats.
        StringBuilder stocks = new StringBuilder();
        for (fromzero.research.ResearchDefs.Ring r : d.rings) {
            if (r.stock != null) stocks.append(r.id + " " + r.stock.amount + " " + r.stock.commodity + ";");
        }
        expect("what opens a ring besides a study", "mid 10000 metals;high 2500 rare_metals;", stocks.toString());
        // 0.14.0 (FZ-26): Trade is the fifth.
        expect("five branches", 5, d.branches.size());
        // 0.11.1 (FZ-37 Changes): every ring past the three basic ones has a hint to show while it is hidden.
        for (fromzero.research.ResearchDefs.Ring r : d.rings) {
            if (r.index >= fromzero.research.Research.BASIC_RINGS) expect(r.name + " has a hint", true, !r.hint.isEmpty());
        }
        expect("Remnant's hint", "Destroy Remnant capital ships, or study Alpha cores.", d.ring("remnant").hint);
        // 0.11.1 (FZ-66): a made name too long is cut at a word, never mid-word.
        expect("name cut at a word", "ISS The New Age of", fromzero.frames.Frames.wordCut("ISS The New Age of Innovation"));
        expect("a short name stays", "ISS Shoth", fromzero.frames.Frames.wordCut("ISS Shoth"));
        for (fromzero.research.ResearchDefs.Branch b : d.branches) {
            expect(b.name + " starts in low tech", true, !d.at("low", b.id).isEmpty());
        }
        java.util.Set<String> frames = new HashSet<>();
        java.util.Set<String> blueprints = new HashSet<>();
        int slots = 0;
        java.util.Set<Integer> tiers = new HashSet<>();
        for (fromzero.research.ResearchDefs.Node n : d.nodes.values()) {
            for (fromzero.research.ResearchDefs.Effect e : n.effects) {
                frames.addAll(e.frames);
                blueprints.addAll(e.blueprints);
                slots += e.cabinSlots;
                if (e.cabinTier > 0) tiers.add(e.cabinTier);
            }
            expect(n.id + " says less, never fewer", false, n.desc.contains("fewer"));
            if (d.ring(n.ring).index == 0) expect(n.id + " in low tech costs no items", false, n.cost.toString().contains("Item"));
        }
        for (Catalog.Model m : Catalog.get().models.values()) {
            // 0.28.0 (FZ-106): a unique frame is found; no node unlocks it.
            if (Catalog.get().startBlueprints.contains(m.id)) continue;
            expect("a node unlocks ordering " + m.id, m.unique == null, frames.contains(m.id));
        }
        for (fromzero.flotilla.Modules.Type t : fromzero.flotilla.Modules.get().allTypes()) {
            // 0.26.0 (FZ-104): a rare module is found; no node unlocks it.
            if (t.rare) {
                expect("no node unlocks " + t.id, false, blueprints.contains(t.id));
            } else if (!fromzero.flotilla.Modules.get().startBlueprints.contains(t.id)) {
                expect("a node unlocks " + t.id, true, blueprints.contains(t.id));
            }
        }
        expect("the Small Lab is a start blueprint", true, fromzero.flotilla.Modules.get().startBlueprints.contains("small_lab"));
        expect("three cabin slots from research", 3, slots);
        // 0.17.0 (FZ-79, the author: "+25%, +25%, then 50%, then another 50%, ... another +100%"): power adds up.
        // 1.7.0 (FZ-132, the author: "do I need to research hauler M to get hauler L research available? It should be"): a bigger
        // size, tier or level needs the one before. Bonuses that add up need nothing (FZ-79, his cabin example).
        checkResearchSteps(d);
        // 1.8.1 (FZ-136, the author: "Require the research"): every frame found in space has a research that unlocks it.
        Catalog found = Catalog.get();
        for (Catalog.Model m : found.uniqueModels()) {
            expect(m.id + " needs its tier's research", "Tier " + Catalog.roman(m.tier) + " frames",
                    fromzero.research.Research.frameNode(found.researchedAs(m).id).name);
        }
        for (Catalog.Model m : found.allModels()) {
            expect(m.id + " needs its own research", m, found.researchedAs(m));
            expect(m.id + " has a research", true, fromzero.research.Research.frameNode(m.id) != null);
        }
        for (fromzero.research.ResearchDefs.Node n : d.nodes.values()) {
            expect(n.id + " has lore", true, !n.lore.isEmpty());
            expect(n.id + " says what it does", true, !fromzero.research.Research.effectLines(n).isEmpty());
        }
        expect("one line of labs: S speed, M, L, XL", "2 2 2 2", d.node("m_labspeed").line + " " + d.node("m_medlab").line
                + " " + d.node("m_largelab").line + " " + d.node("m_xllab").line);

        // Labs: a scientist a point; research's own bonus on top.
        Frame crate = frame("rc", "crate");
        fromzero.flotilla.Module lab = put(crate, "small_lab", 1, 0, 0, 0);
        lab.assigned = 3;
        expect("a full Small Lab: 3 points a day", 3f, fromzero.flotilla.Flotilla.totals(list(crate)).research);
        lab.assigned = 2;
        expect("2 of 3 scientists: 2 points", 2f, fromzero.flotilla.Flotilla.totals(list(crate)).research);
        lab.assigned = 3;
        float thrust = fromzero.flotilla.Flotilla.thrust(crate);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_drive1", "f_drive2", "f_nexus", "f_rota"));
        // 0.17.0 (FZ-81, the author: "Up to midline we have +20% frame engine thrust. That's kinda insane"): +5% each.
        expect("Nexus logic: +25% research", 3.75f, fromzero.research.Research.pointsPerDay(3f));
        expect("Crew rotation: -15% pay", -0.15f, fromzero.research.Research.bonus("crewPay"));
        // 1.3.0 (FZ-81 Changes 4, the author: "One +1 base burn in midline"); the Shrouded one adds up with it.
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_burn"));
        expect("Overcharged Drive Field: base burn +1", 1f, fromzero.research.Research.bonus("burn"));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_burn", "f_abyss", "f_rota"));
        expect("with Abyssal Drive Field: +2", 2f, fromzero.research.Research.bonus("burn"));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("h_trellis", "h_light"));
        expect("Light alloys: ordered frames' Weight one grade better", 1,
                fromzero.yard.Yards.steps(null).get(Catalog.WEIGHT));
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("no research, no steps", true, fromzero.yard.Yards.steps(null).isEmpty());
        // 0.19.3 (FZ-94, the author: "threat camoflage can make tier 2 frames way stealthier than the threat ships itself"):
        // tier I and II frames +4 Stealth grades, owned frames too; tier III and up keep theirs.
        Frame barge = frame("tc", "barge");
        Catalog cat = Catalog.get();
        int bargeStealth = barge.grade(Catalog.STEALTH);
        float bargeProfile = fromzero.flotilla.Flotilla.profile(barge);
        float arkProfile = fromzero.flotilla.Flotilla.profile(frame("ta", "ark"));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_camo"));
        expect("Threat camouflage: an owned Barge E to A", bargeStealth + 4, barge.grade(Catalog.STEALTH));
        expect("the Raft to S+", Catalog.MAX_GRADE, Frame.grade(cat.model("raft"), null, null, Catalog.STEALTH));
        expect("a Hulk keeps its grade", cat.model("hulk").grade(Catalog.STEALTH),
                Frame.grade(cat.model("hulk"), null, null, Catalog.STEALTH));
        expect("the Barge's profile drops", true, fromzero.flotilla.Flotilla.profile(barge) < bargeProfile);
        expect("a Barge is far stealthier than an Ark", true, fromzero.flotilla.Flotilla.profile(barge) < arkProfile * 0.5f);
        expect("Threat camouflage says what it does", "Tier I and II frames: Stealth +4 grades, also the ones you own.",
                fromzero.research.Research.effectLines(fromzero.research.ResearchDefs.get().node("f_camo")).get(0));
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("and without it the Barge is back", bargeStealth, barge.grade(Catalog.STEALTH));
        // Shaking floor: a lab touching a fabricator does 15% less.
        Frame g = frame("rh", "hulk");
        fromzero.flotilla.Module lab2 = put(g, "small_lab", 0, 0, 0, 0);
        put(g, "small_fabricator", 0, 0, 3, 0);
        float shaken = fromzero.flotilla.Flotilla.effect(g, lab2, list(g));
        expect("a lab touching a fabricator: -15%", 2.55f, shaken);

        // 0.18.0 (FZ-82): Nanoforges: what each size builds, the XL's price, their speed, the page's research.
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        String[][] forge = {{"nanoforge_s", "0", "true"}, {"nanoforge_s", "1", "false"}, {"nanoforge_m", "1", "true"},
                {"nanoforge_m", "0", "true"}, {"nanoforge_m", "2", "false"}, {"nanoforge_l", "2", "true"},
                {"nanoforge_xl", "2", "true"}, {"small_fabricator", "0", "false"}};
        for (String[] c : forge) {
            expect(c[0] + " builds class " + c[1] + ": " + c[2], Boolean.parseBoolean(c[2]),
                    fromzero.production.Production.builds(mods.type(c[0]), Integer.parseInt(c[1])));
        }
        String ship = fromzero.production.ProdJob.SHIP;
        expect("weapons and wings need the S", "0 0", fromzero.production.Production.classOf(
                fromzero.production.ProdJob.WEAPON, 0) + " " + fromzero.production.Production.classOf(
                fromzero.production.ProdJob.WING, 3));
        expect("frigate S, destroyer and cruiser M, capital L", "0 1 1 2",
                fromzero.production.Production.classOf(ship, 0) + " " + fromzero.production.Production.classOf(ship, 1)
                        + " " + fromzero.production.Production.classOf(ship, 2) + " "
                        + fromzero.production.Production.classOf(ship, 3));
        expect("the smallest Nanoforge for a capital is the L", "L", fromzero.production.Production.smallestFor(2));
        expect("the XL builds 25% cheaper", 75000f, fromzero.production.Production.price(100000f, mods.type("nanoforge_xl")));
        expect("the S charges the base value", 100000f, fromzero.production.Production.price(100000f, mods.type("nanoforge_s")));
        expect("nothing costs less than 500", 500f, fromzero.production.Production.price(10f, null));
        expect("the XL is ten times as fast as the S", true, mods.type("nanoforge_xl").amount >= 10f * mods.type("nanoforge_s").amount);
        Frame nf = frame("nf", "hulk");
        fromzero.flotilla.Module forgeS = put(nf, "nanoforge_s", 0, 0, 0, 0);
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("a crewed Nanoforge (S): 6,000 credits' worth a day", 6000f, fromzero.production.Production.rate(nf, forgeS, list(nf)));
        forgeS.assigned = 1;
        expect("a third of its crew, a third of the work", 2000f, fromzero.production.Production.rate(nf, forgeS, list(nf)));
        forgeS.assigned = 3;
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_auto"));
        expect("Assembly drones: Nanoforges 25% faster", 7500f, fromzero.production.Production.rate(nf, forgeS, list(nf)));
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("no Production page before the research", false, fromzero.production.Production.unlocked());
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_nanoforge"));
        expect("Nanoforge (S) research opens the Production page", true, fromzero.production.Production.unlocked());
        fromzero.research.Research.testDone = new ArrayList<>();
        // 0.19.0: Shrouded is the 6th research tier and Omega the 7th, so L is Shrouded and XL Omega.
        expect("Nanoforges: S high tech, M Remnant, L Shrouded, XL Omega", "high remnant shrouded omega",
                d.node("m_nanoforge").ring + " " + d.node("m_nanoforge_m").ring + " " + d.node("m_nanoforge_l").ring + " "
                        + d.node("m_nanoforge_xl").ring);
        expect("the Nanoforges on one line", "12 12 12 12", d.node("m_nanoforge").line + " " + d.node("m_nanoforge_m").line
                + " " + d.node("m_nanoforge_l").line + " " + d.node("m_nanoforge_xl").line);
        checkPerks(d, mods);
    }

    /** 0.24.0 (FZ-100, the author's pick of 2026-12-21): the twelve rule nodes of the top three research tiers. */
    private static void checkPerks(fromzero.research.ResearchDefs d, fromzero.flotilla.Modules mods) throws Exception {
        String[][] where = {{"m_recfab", "threat"}, {"t_couriers", "threat"}, {"f_silent", "threat"},
            {"f_silentdrive", "shrouded"}, {"m_grown", "shrouded"}, {"m_abyss", "shrouded"}, {"f_rations", "shrouded"},
            {"f_blackholds", "shrouded"}, {"t_ghost", "shrouded"}, {"h_phase", "omega"}, {"m_tesseract", "omega"},
            {"m_timefold", "omega"}};
        for (String[] w : where) expect(w[0] + " in " + w[1], w[1], d.node(w[0]) == null ? null : d.node(w[0]).ring);
        // Recursive fabs: a quarter of the metals and heavy machinery back.
        fromzero.flotilla.Build b = new fromzero.flotilla.Build();
        b.paidGoods().put("metals", 400f);
        b.paidGoods().put("heavy_machinery", 100f);
        b.paidGoods().put("rare_metals", 40f);
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("no refund before Recursive fabs", true, fromzero.flotilla.Workshop.refund(b).isEmpty());
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_recfab"));
        expect("Recursive fabs: 100 metals and 25 heavy machinery back, no rare metals", "{metals=100.0, heavy_machinery=25.0}",
                fromzero.flotilla.Workshop.refund(b).toString());
        // Substrate rations: food and domestic goods at 75%, luxury goods as before.
        fromzero.research.Research.testDone = new ArrayList<>();
        Map<String, Float> before = fromzero.flotilla.Stores.needs(new ArrayList<>(), 10);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_rations"));
        Map<String, Float> after = fromzero.flotilla.Stores.needs(new ArrayList<>(), 10);
        expect("Substrate rations: food at 75%", before.get("food") * 0.75f, after.get("food"));
        expect("Substrate rations: domestic goods at 75%", before.get("domestic_goods") * 0.75f, after.get("domestic_goods"));
        expect("Substrate rations: luxury goods as before", before.get("luxury_goods"), after.get("luxury_goods"));
        // Grown modules: 1% a month, 20% at most, nothing without the node.
        fromzero.flotilla.Module grown = new fromzero.flotilla.Module();
        grown.months = 5;
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("no growth before Grown modules", 0f, fromzero.research.Perks.grown(grown));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_grown"));
        expect("Grown modules: 5 months, +5%", 0.05f, fromzero.research.Perks.grown(grown));
        grown.months = 40;
        expect("Grown modules: +20% at most", 0.2f, fromzero.research.Perks.grown(grown));
        // Black holds: every frame's cargo is shielded.
        Frame hold = frame("bh", "raft");
        put(hold, "small_hauler", 0, 0, 0, 0);
        fromzero.research.Research.testDone = new ArrayList<>();
        fromzero.flotilla.Flotilla.Totals open = fromzero.flotilla.Flotilla.totals(list(hold));
        expect("a hauler without fittings is not shielded", 0f, open.shieldedCargo);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_blackholds"));
        fromzero.flotilla.Flotilla.Totals black = fromzero.flotilla.Flotilla.totals(list(hold));
        expect("Black holds: all of it shielded", black.cargo, black.shieldedCargo);
        // Tesseract logic: each core one level up, the top one stays.
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("a gamma core is a gamma core", "gamma_core", mods.effectiveCore("gamma_core").id);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_tesseract"));
        expect("Tesseract logic: gamma works as beta", "beta_core", mods.effectiveCore("gamma_core").id);
        expect("Tesseract logic: beta works as alpha", "alpha_core", mods.effectiveCore("beta_core").id);
        String top = mods.cores.get(mods.cores.size() - 1).id;
        expect("Tesseract logic: the top core stays", top, mods.effectiveCore(top).id);
        // Time-folded workshops: orders a third of the time, Module Fabs three times the work.
        Catalog.Model raft = Catalog.get().model("raft");
        fromzero.research.Research.testDone = new ArrayList<>();
        int days = fromzero.yard.Yards.orderDays(raft);
        Frame fab = frame("tf", "hulk");
        fromzero.flotilla.Module mf = put(fab, "small_fabricator", 0, 0, 0, 0);
        float rate = fromzero.flotilla.Flotilla.workRate(fab, mf);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_timefold"));
        expect("Time-folded workshops: a Raft order a third of the days", Math.round(days / 3f),
                fromzero.yard.Yards.orderDays(raft));
        expect("Time-folded workshops: Module Fabs three times the work", rate * 3f,
                fromzero.flotilla.Flotilla.workRate(fab, mf));
        fromzero.research.Research.testDone = new ArrayList<>();
        checkMidgame(d, mods);
        checkFixes();
    }

    private static fromzero.flotilla.Build build(String type) {
        fromzero.flotilla.Build b = new fromzero.flotilla.Build();
        b.type = type;
        return b;
    }

    private static fromzero.captains.Captain captain(String id, String frame) {
        fromzero.captains.Captain c = new fromzero.captains.Captain();
        c.id = id;
        c.hired = true;
        c.frameId = frame;
        return c;
    }

    private static String where(List<fromzero.captains.Captain> all) {
        StringBuilder sb = new StringBuilder();
        for (fromzero.captains.Captain c : all) sb.append(c.id).append('=').append(c.frameId).append(' ');
        return sb.toString().trim();
    }

    /** 0.25.1 (FZ-103): the review's faults that need no running game. */
    private static void checkFixes() {
        // 9: every Module Fab gets a build before any gets a second one.
        Frame fabs = frame("fx", "hulk");
        fromzero.flotilla.Module one = put(fabs, "small_fabricator", 0, 0, 0, 0);
        fromzero.flotilla.Module two = put(fabs, "small_fabricator", 0, 3, 0, 0);
        List<fromzero.flotilla.Module> both = Arrays.asList(one, two);
        fromzero.flotilla.Build a = build("small_hauler"), b = build("small_hauler"), c = build("small_hauler");
        fromzero.flotilla.Workshop.handOut(Arrays.asList(a, b), both, 2);
        expect("Twin assembly: two builds, two Module Fabs, one each", one.id + " " + two.id, a.fab + " " + b.fab);
        fromzero.flotilla.Workshop.handOut(Arrays.asList(a, b, c), both, 2);
        expect("Twin assembly: the third is the first one's second", one.id, c.fab);
        a.done = 2f;
        fromzero.flotilla.Workshop.handOut(Arrays.asList(a, b, c), Arrays.asList(two), 2);
        expect("a Module Fab that stopped gives its builds up", two.id + " " + two.id + " null", a.fab + " " + b.fab + " " + c.fab);
        expect("and their progress stays", 2f, a.done);
        fromzero.flotilla.Workshop.handOut(Arrays.asList(a, b), both, 2);
        expect("an idle Module Fab takes the other's second build", two.id + " " + one.id, a.fab + " " + b.fab);
        fromzero.flotilla.Build x = build("small_hauler"), y = build("small_hauler");
        fromzero.flotilla.Workshop.handOut(Arrays.asList(x, y), Arrays.asList(one), 1);
        expect("without Twin assembly one build each", one.id + " null", x.fab + " " + y.fab);
        // 6: what the stores do not take.
        Map<String, Float> goods = new java.util.LinkedHashMap<>(), took = new java.util.LinkedHashMap<>();
        goods.put("metals", 100f);
        goods.put("heavy_machinery", 25f);
        took.put("metals", 30f);
        took.put("heavy_machinery", 25f);
        expect("the rest of a refund goes to the cargo", "{metals=70.0}",
                fromzero.flotilla.Workshop.overflow(goods, took).toString());
        // 11: Module Fabs follow research's module nodes and Grown modules.
        fromzero.research.Research.testDone = new ArrayList<>();
        Frame lone = frame("fxl", "hulk");
        fromzero.flotilla.Module fab = put(lone, "small_fabricator", 0, 0, 0, 0);
        float rate = fromzero.flotilla.Flotilla.workRate(lone, fab);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_dense", "m_lattice"));
        expect("Module Fabs: 15% faster from Tetris Champion and Remnant lattice", rate * 1.15f,
                fromzero.flotilla.Flotilla.workRate(lone, fab));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_grown"));
        fab.months = 10;
        expect("Module Fabs: 10% faster after 10 months of Grown modules", rate * 1.1f,
                fromzero.flotilla.Flotilla.workRate(lone, fab));
        // 12, 1.0.1 (FZ-121): a captain who takes a frame swaps with whoever commands it.
        List<fromzero.captains.Captain> all = Arrays.asList(captain("p", "f1"), captain("q", "f2"), captain("r", null));
        fromzero.captains.Captains.command(all, all.get(0), "f2");
        expect("both have a frame: the two swap", "p=f2 q=f1 r=null", where(all));
        fromzero.captains.Captains.command(all, all.get(2), "f2");
        expect("one without a frame: the other is left without one", "p=null q=f1 r=f2", where(all));
        fromzero.captains.Captains.command(all, all.get(0), "f3");
        expect("a frame with no captain: nobody else moves", "p=f3 q=f1 r=f2", where(all));
        fromzero.captains.Captains.command(all, all.get(1), null);
        expect("off a frame: nobody else moves", "p=f3 q=null r=f2", where(all));
        // 13: Cramped takes a place from the fleet, never under 0.
        fromzero.research.Research.testDone = new ArrayList<>();
        Frame cramped = frame("fxc", "raft");
        cramped.traits().add("cramped");
        expect("a Cramped frame alone: 0 housing", 0, fromzero.flotilla.Flotilla.totals(list(cramped)).housing);
        Frame quarters = frame("fxq", "raft");
        put(quarters, "small_quarters", 0, 0, 0, 0);
        int alone = fromzero.flotilla.Flotilla.totals(list(quarters)).housing;
        expect("with quarters on another frame: 1 less", alone - 1,
                fromzero.flotilla.Flotilla.totals(list(cramped, quarters)).housing);
        // 13: Autonomous decks between two alike: the one with fewer crew.
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_autodeck"));
        two.assigned = 0;
        expect("Autonomous decks: the one without crew", two, fromzero.research.Perks.autonomousIn(fabs));
        one.assigned = 0;
        two.assigned = 3;
        expect("Autonomous decks: the other way round", one, fromzero.research.Perks.autonomousIn(fabs));
        // 13: an AI core in a storage module does not stop mutinies.
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_discipline", "m_compress"));
        Frame store = frame("fxs", "raft");
        put(store, "small_hauler", 0, 0, 0, 0).core = "gamma_core";
        expect("Machine discipline: not for a core in a Hauler", false, fromzero.research.Perks.disciplined(list(store)));
        fromzero.research.Research.testDone = new ArrayList<>();
    }

    /** 0.25.0 (FZ-101, the author's midgame pick of 2026-12-21): the pure parts of the 15 nodes. */
    private static void checkMidgame(fromzero.research.ResearchDefs d, fromzero.flotilla.Modules mods) throws Exception {
        String[][] where = {{"f_fieldrefit", "high"}, {"f_drones", "high"}, {"m_overflow", "high"}, {"m_school", "high"},
            {"f_autodeck", "remnant"}, {"m_discipline", "remnant"}, {"f_corerecovery", "remnant"}, {"m_parallel", "remnant"},
            {"f_selfcal", "remnant"}, {"m_twin", "threat"}, {"m_scrap", "threat"}, {"m_harvest", "threat"},
            {"m_feedback", "threat"}, {"f_sentries", "threat"}};
        for (String[] w : where) expect(w[0] + " in " + w[1], w[1], d.node(w[0]) == null ? null : d.node(w[0]).ring);
        expect("no Picket drones (the author: \"DO NOT DO PICKET DRONES\")", true, d.node("f_picket") == null);
        // Drone-assisted crews: one crew less, never under 1.
        fromzero.flotilla.Modules.Type fabT = mods.type("small_fabricator");
        fromzero.research.Research.testDone = new ArrayList<>();
        int crew = fabT.crew;
        expect("a Module Fab (S) needs its full crew", crew, fromzero.research.Perks.crewNeeded(fabT));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_drones"));
        expect("Drone-assisted crews: one crew less", Math.max(1, crew - 1), fromzero.research.Perks.crewNeeded(fabT));
        Frame dr = frame("dr", "hulk");
        fromzero.flotilla.Module drFab = put(dr, "small_fabricator", 0, 0, 0, 0);
        drFab.assigned = Math.max(1, crew - 1);
        expect("Drone-assisted crews: full strength with one crew less", 1f, fromzero.flotilla.Flotilla.strength(drFab));
        // Autonomous decks: the frame's module that needs the most crew.
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("no autonomous module before the node", true, fromzero.research.Perks.autonomousIn(dr) == null);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_autodeck"));
        expect("Autonomous decks: the Module Fab on its frame", drFab, fromzero.research.Perks.autonomousIn(dr));
        // Overflow holds (0.27.0, FZ-110): room for what is over capacity, up to 20% of it.
        expect("Overflow holds: 100 over of 1000, 100 room", 100f, fromzero.research.Perks.overflowRoom(1100f, 1000f, 0.2f));
        expect("Overflow holds: 500 over of 1000, 200 room", 200f, fromzero.research.Perks.overflowRoom(1500f, 1000f, 0.2f));
        expect("Overflow holds: under capacity none", 0f, fromzero.research.Perks.overflowRoom(900f, 1000f, 0.2f));
        expect("Overflow holds: none without the node", 0f, fromzero.research.Perks.overflowRoom(1500f, 1000f, 0f));
        // Core recovery: alpha very rarely, beta rarely, gamma often; a capital triples the odds.
        expect("Core recovery: a roll of 0.004 is an alpha core", "alpha_core", fromzero.research.Perks.recoveredCore(0.004f, 1f));
        expect("Core recovery: a roll of 0.02 is a beta core", "beta_core", fromzero.research.Perks.recoveredCore(0.02f, 1f));
        expect("Core recovery: a roll of 0.1 is a gamma core", "gamma_core", fromzero.research.Perks.recoveredCore(0.1f, 1f));
        expect("Core recovery: a frigate's 0.5 is nothing", null, fromzero.research.Perks.recoveredCore(0.5f, 1f));
        expect("Core recovery: a capital's 0.5 is a gamma core", "gamma_core", fromzero.research.Perks.recoveredCore(0.5f, 3f));
        // Officer school (1.14.0, FZ-150): one decision for every captain, two with it.
        fromzero.flotilla.Upgrades.set(fromzero.flotilla.Upgrades.parse(json(fromzero.flotilla.Upgrades.FITTINGS_PATH),
                json(fromzero.flotilla.Upgrades.DECISIONS_PATH), fromzero.flotilla.Modules.get().families.keySet()));
        Frame school = frame("os", "crate");
        fromzero.captains.Captains.testHired = new ArrayList<>(Arrays.asList(captain(fromzero.captains.Captains.MORAVEC, "os")));
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("a captain can make one decision", 1, fromzero.flotilla.Upgrades.get().decisionSlots(school));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_school"));
        expect("Officer school: two", 2, fromzero.flotilla.Upgrades.get().decisionSlots(school));
        // The captain research: one grade better, only on a frame with a captain.
        String[][] better = {{"f_navigation", Catalog.FUEL}, {"f_engineers", Catalog.MAINTENANCE}, {"f_lightsoff", Catalog.STEALTH},
            {"h_lighter", Catalog.WEIGHT}};
        Frame alone = frame("oa", "crate");
        for (String[] b : better) {
            fromzero.research.Research.testDone = new ArrayList<>();
            int was = school.grade(b[1]);
            fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList(b[0]));
            expect(b[0] + ": one grade better with a captain", was + 1, school.grade(b[1]));
            expect(b[0] + ": nothing without a captain", was, alone.grade(b[1]));
        }
        fromzero.captains.Captains.testHired = new ArrayList<>();
        // Machine discipline: a lab with an AI core stops mutinies.
        Frame lab = frame("md", "hulk");
        fromzero.flotilla.Module l = put(lab, "small_lab", 0, 0, 0, 0);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_discipline"));
        expect("Machine discipline: no core, mutinies as before", false, fromzero.research.Perks.disciplined(list(lab)));
        l.core = "gamma_core";
        expect("Machine discipline: a lab with a core stops them", true, fromzero.research.Perks.disciplined(list(lab)));
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("Machine discipline: nothing without the node", false, fromzero.research.Perks.disciplined(list(lab)));
        // Scrap converters: a module's metals and heavy machinery.
        fromzero.flotilla.Module old = new fromzero.flotilla.Module();
        old.type = "medium_hauler";
        Map<String, Float> scrap = fromzero.flotilla.Workshop.scrapValue(old);
        expect("Scrap converters: a Hauler (M) gives metals", true, scrap.containsKey("metals") && scrap.get("metals") > 0f);
        expect("Scrap converters: only metals and heavy machinery", true,
                scrap.keySet().stream().allMatch(k -> k.equals("metals") || k.equals("heavy_machinery")));
        // 0.28.0 (FZ-116): what came back when it was finished doesn't come back again.
        float whole = scrap.get("metals");
        old.metalsBack = 0.25f;
        expect("Scrap converters: less what came back before", (float) Math.floor(whole * 0.75f),
                fromzero.flotilla.Workshop.scrapValue(old).get("metals"));
        fromzero.research.Research.testDone = new ArrayList<>();
    }

    private static fromzero.captains.CaptainDefs loadCaptains() throws Exception {
        fromzero.captains.CaptainDefs d = fromzero.captains.CaptainDefs.parse(json(fromzero.captains.CaptainDefs.PATH));
        fromzero.captains.CaptainDefs.set(d);
        return d;
    }

    /** This captain commands the frame, and nobody else is hired. */
    private static fromzero.captains.Captain command(String id, Frame f) {
        fromzero.captains.Captain c = captain(id, f == null ? null : f.id);
        fromzero.captains.Captains.testHired = new ArrayList<>(Arrays.asList(c));
        return c;
    }

    /** What an effect's text says, from its numbers in captains.json. */
    private static void says(String id, boolean fleet, String... parts) {
        fromzero.captains.CaptainDefs.Def d = fromzero.captains.CaptainDefs.get().def(id);
        for (String part : parts) expect(d.name() + "'s text says " + part, true, (fleet ? d.fleet() : d.pilot()).contains(part));
    }

    private static String pct(String id, String key) {
        return Math.round(fromzero.captains.CaptainDefs.get().def(id).n(key) * 100f) + "%";
    }

    private static String num(String id, String key) {
        return String.valueOf(Math.round(fromzero.captains.CaptainDefs.get().def(id).n(key)));
    }

    /** 1.15.0 (FZ-157): the rule that makes captains' effects weaker or stronger; f and o are Crates with 3 and 2 small tanks. */
    private static void checkCaptainPower(Frame f, Frame o, Frame shop, fromzero.flotilla.Module fab, fromzero.flotilla.Module t1,
            fromzero.flotilla.Module t2, float whole) {
        List<Frame> both = list(f, o);
        fromzero.captains.CaptainDefs d = fromzero.captains.CaptainDefs.get();
        // Every text at every strength, for reading: no word left open.
        for (float p : new float[] {0f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f}) {
            rule("captain_mult", p);
            for (fromzero.captains.CaptainDefs.Def x : d.all()) for (String t : new String[] {x.pilot(), x.fleet()}) {
                expect(x.id + " at " + p + ": " + t, true, !t.contains("{") && !t.contains("}") && !t.contains("fewer")
                        && !t.contains("-0") && !t.contains(" 0%") && t.endsWith("."));
                if (System.getenv("FZ_CAPTAIN_TEXTS") != null) System.out.println(p + " " + x.name() + ": " + t);
            }
        }
        rule("captain_mult", 0);
        for (fromzero.captains.CaptainDefs.Def x : d.all()) {
            fromzero.captains.Captain c = command(x.id, f);
            c.coin = 1;
            c.daysOn = f.id;
            c.days = 4000;
            fromzero.captains.Captains.testWon = true;
            expect(x.id + ": no effect on modules", 0f, fromzero.captains.Captains.moduleBonus(f, t1));
            expect(x.id + ": none on weight", whole * 3f, fromzero.flotilla.Flotilla.weight(f) - fromzero.flotilla.Flotilla.frameWeight(f));
            expect(x.id + ": none on grades", 0, fromzero.captains.Captains.years(f));
            expect(x.id + ": none on the rest", true, fromzero.captains.Captains.pay() == 1f && fromzero.captains.Captains.uses(f) == 1f
                    && fromzero.captains.Captains.supplies(f) == 1f && fromzero.captains.Captains.cargo(f) == 0f
                    && fromzero.captains.Captains.stability(both) == 0f && fromzero.captains.Captains.fittingSlots() == 0
                    && fromzero.captains.Captains.specLevels() == 0 && fromzero.captains.Captains.biggerBuilds(f) == 0
                    && fromzero.captains.Captains.shipProfile(both) < 0f && fromzero.captains.Captains.traits() == null
                    && !fromzero.captains.Captains.twice(0f) && fromzero.captains.Captains.extraBurn() == 0
                    && fromzero.captains.Captains.thrust(f) == 1f && fromzero.captains.Captains.crewStability() == 1f
                    && !fromzero.captains.Captains.anywhere(f) && fromzero.captains.Captains.core(f, t1) == null
                    && fromzero.captains.Captains.orderTraits() == 0 && fromzero.captains.Captains.biggest(f) == null);
            fromzero.captains.Captains.testWon = false;
        }
        String keel = fromzero.captains.Captains.KEEL;
        command(keel, f);
        rule("captain_mult", 0.5);
        expect("Keel, half as strong: two others of its kind, 5% less, half of the heaviest", Math.round(whole * 0.95f) * 2.5f,
                fromzero.flotilla.Flotilla.weight(f) - fromzero.flotilla.Flotilla.frameWeight(f));
        rule("captain_mult", 1.5);
        float each = Math.round(whole * 0.85f);
        expect("Keel, 50% stronger: half of the second heaviest", each * 1.5f,
                fromzero.flotilla.Flotilla.weight(f) - fromzero.flotilla.Flotilla.frameWeight(f));
        expect("and its card says the same", each * 0.5f, fromzero.flotilla.Flotilla.weight(f, t2));
        float cards = 0f;
        for (fromzero.flotilla.Module m : f.modules()) cards += fromzero.flotilla.Flotilla.weight(f, m);
        expect("the cards add up to the frame", each * 1.5f, cards);
        rule("captain_mult", 2);
        expect("Keel, twice as strong: 90% at most", true, Math.abs(fromzero.captains.Captains.weightMult(t1, 30) - 0.1f) < 0.001f);
        command(fromzero.captains.Captains.VASH, f);
        fromzero.captains.Captains.fuelLevel = 0.5f;
        expect("Vash, twice as strong: empty tanks at half fuel", 0f, fromzero.captains.Captains.weightMult(t1, 0));
        expect("and no fuel below 70%", true, fromzero.captains.Captains.freeFuel(f));
        fromzero.captains.Captains.fuelLevel = 1f;
        command(fromzero.captains.Captains.BRANDT, f);
        expect("Brandt, twice as strong: no pay", 0f, fromzero.captains.Captains.pay());
        command(fromzero.captains.Captains.MORAVEC, f);
        expect("Moravec, twice as strong: half the profile", fromzero.flotilla.Flotilla.profile(f) / 2f, fromzero.captains.Captains.shipProfile(both));
        expect("and 300 range is 6 points", 6f, fromzero.captains.Captains.radarResearch(300f));
        command(fromzero.captains.Captains.NYX, f);
        expect("Nyx, twice as strong: two sizes", 2, fromzero.captains.Captains.biggerBuilds(f));
        rule("captain_mult", 0.5);
        expect("Nyx, half as strong: still one", 1, fromzero.captains.Captains.biggerBuilds(f));
        command(fromzero.captains.Captains.RUSK, shop);
        expect("Rusk, half as strong: a Module Fab needs 2 of its 3 crew", 2, fromzero.flotilla.Flotilla.totals(list(shop)).needed);
        expect("and none of them is aboard", 0f, fromzero.flotilla.Flotilla.workRate(shop, fab));
        command(fromzero.captains.Captains.ANSELM, null);
        float supplies = fromzero.flotilla.Flotilla.supplies(f);
        command(fromzero.captains.Captains.ANSELM, f);
        expect("Anselm, half as strong: half the supplies", supplies / 2f, fromzero.flotilla.Flotilla.supplies(f));
        fromzero.captains.Captain ione = command(fromzero.captains.Captains.IONE, f);
        ione.daysOn = f.id;
        ione.days = 729;
        expect("Ione, half as strong: two years for a grade", 0, fromzero.captains.Captains.years(f));
        ione.days = 730;
        expect("and then one", 1, fromzero.captains.Captains.years(f));
        expect("her traits", "[1.5, 0.5]", Arrays.toString(fromzero.captains.Captains.traits()));
        RuleHooks.test = null;
    }

    /** 1.16.0 (FZ-156): the captains from United Aurora Federation, Domain Phase Lab and Sephira Conclave. */
    private static void checkModCaptains(Frame f, Frame o, fromzero.flotilla.Module t1, fromzero.flotilla.Module t2) {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        // Hana Kurose.
        String hana = fromzero.captains.Captains.HANA;
        command(hana, f);
        fromzero.captains.Captains.stabilityLevel = 5;
        expect("Hana: nothing at 5 stability", 0f, fromzero.captains.Captains.moduleBonus(f, t1));
        fromzero.captains.Captains.stabilityLevel = 3;
        expect("Hana: nothing below", 0f, fromzero.captains.Captains.moduleBonus(f, t1));
        fromzero.captains.Captains.stabilityLevel = 10;
        expect("Hana: 25% at 10", 0.25f, fromzero.captains.Captains.moduleBonus(f, t1));
        expect("Hana: only her frame", 0f, fromzero.captains.Captains.moduleBonus(o, t1));
        expect("Hana: 100 crew take 5 points", -5f, fromzero.flotilla.Stores.crewStability(100));
        rule("captain_mult", 2);
        expect("Hana, twice as strong: none", 0f, Math.abs(fromzero.flotilla.Stores.crewStability(100)));
        expect("and 50% at 10", 0.5f, fromzero.captains.Captains.moduleBonus(f, t1));
        RuleHooks.test = null;
        says(hana, false, pct(hana, "better"), "above " + num(hana, "from"));
        command(hana, null);
        expect("10 points without her", -10f, fromzero.flotilla.Stores.crewStability(100));
        fromzero.captains.Captains.stabilityLevel = 0;
        // Noa Hayami.
        String noa = fromzero.captains.Captains.NOA;
        float thrust = fromzero.flotilla.Flotilla.thrust(f);
        command(noa, f);
        expect("Noa: 50% more thrust", thrust * 1.5f, fromzero.flotilla.Flotilla.thrust(f));
        expect("Noa: only her frame", thrust, fromzero.flotilla.Flotilla.thrust(o));
        expect("Noa: extra burn", 1, fromzero.captains.Captains.extraBurn());
        says(noa, false, pct(noa, "thrust"));
        says(noa, true, "+1");
        rule("captain_mult", 0.5);
        expect("Noa, half as strong: still 1", 1, fromzero.captains.Captains.extraBurn());
        rule("captain_mult", 2);
        expect("Noa, twice as strong: 2", 2, fromzero.captains.Captains.extraBurn());
        RuleHooks.test = null;
        // Dr. Imre Castell.
        String imre = fromzero.captains.Captains.IMRE;
        Frame labs = frame("ml", "hulk");
        fromzero.flotilla.Module lab = loose(labs, "small_lab");
        command(imre, f);
        float all = fromzero.flotilla.Flotilla.weight(f), other = fromzero.flotilla.Flotilla.weight(o);
        expect("Imre: nothing in a star system", 0f, fromzero.captains.Captains.moduleBonus(labs, lab));
        fromzero.captains.Captains.testHyperspace = true;
        expect("Imre: only the frame weighs", fromzero.flotilla.Flotilla.frameWeight(f), fromzero.flotilla.Flotilla.weight(f));
        expect("Imre: another frame as before", other, fromzero.flotilla.Flotilla.weight(o));
        expect("Imre: labs 30% faster on any frame", 0.3f, fromzero.captains.Captains.moduleBonus(labs, lab));
        expect("Imre: not tanks", 0f, fromzero.captains.Captains.moduleBonus(f, t1));
        rule("captain_mult", 2);
        expect("Imre, twice as strong: never below nothing", fromzero.flotilla.Flotilla.frameWeight(f), fromzero.flotilla.Flotilla.weight(f));
        RuleHooks.test = null;
        fromzero.captains.Captains.testHyperspace = false;
        expect("Imre: back in a star system", all, fromzero.flotilla.Flotilla.weight(f));
        says(imre, true, pct(imre, "labs"));
        // Vesna Holm: a lab far away from quarters and a Module Fab.
        Frame deck = frame("mv", "hulk");
        fromzero.flotilla.Module far = put(deck, "small_lab", 0, 0, 0, 0);
        int[] at = null;
        fromzero.flotilla.Modules.Type q = mods.type("small_quarters"), fabType = mods.type("small_fabricator");
        fromzero.flotilla.Module quarters = null, fab = null;
        fromzero.frames.Layout.Bay bay = deck.model().grid.bays.get(0);
        for (int y = bay.rows - 1; y >= 0 && fab == null; y--) for (int x = bay.cols - 1; x >= 0 && fab == null; x--) {
            fromzero.flotilla.Modules.Type want = quarters == null ? q : fabType;
            if (!fromzero.flotilla.Grid.fits(deck, want, 0, x, y, 0, null)) continue;
            fromzero.flotilla.Module m = put(deck, want.id, 0, x, y, 0);
            if (!fromzero.flotilla.Grid.neighbours(deck, far).isEmpty()) {
                deck.modules().remove(m);
                continue;
            }
            if (quarters == null) quarters = m;
            else fab = m;
        }
        expect("a lab with quarters and a Module Fab out of reach", true, fab != null);
        List<Frame> one = list(deck);
        fromzero.captains.Captains.testHired = new ArrayList<>();
        expect("no synergy apart", 0, fromzero.flotilla.Flotilla.synergies(deck, far, one).size());
        String vesna = fromzero.captains.Captains.VESNA;
        command(vesna, deck);
        List<fromzero.flotilla.Modules.Synergy> got = fromzero.flotilla.Flotilla.synergies(deck, far, one);
        expect("Vesna: the good one without touching, not the bad one", "[quiet_decks]",
                got.stream().map(y -> y.id).collect(java.util.stream.Collectors.toList()).toString());
        expect("Vesna: +10%", 0.1f, fromzero.flotilla.Flotilla.bonus(deck, far, one));
        expect("Vesna: the outline links them", Boolean.TRUE, fromzero.flotilla.Flotilla.partners(deck, far).get(quarters));
        rule("captain_mult", 0.5);
        expect("Vesna, half as strong: +5%", 0.05f, fromzero.flotilla.Flotilla.bonus(deck, far, one));
        rule("captain_mult", 1.5);
        expect("Vesna, 50% stronger: +15%", true, Math.abs(0.15f - fromzero.flotilla.Flotilla.bonus(deck, far, one)) < 0.0001f);
        RuleHooks.test = null;
        // Isaura Venn.
        String isaura = fromzero.captains.Captains.ISAURA;
        fromzero.flotilla.Module forge = loose(deck, "supply_forge");
        fromzero.flotilla.Modules.Core alpha = mods.core("alpha_core");
        command(isaura, deck);
        expect("Isaura: labs", "alpha_core", fromzero.flotilla.Rares.core(deck, far));
        expect("Isaura: production", alpha.uses, fromzero.flotilla.Flotilla.coreUses(deck, forge));
        expect("Isaura: not Quarters", null, fromzero.flotilla.Rares.core(deck, quarters));
        expect("Isaura: twice the research", 2f, fromzero.flotilla.Flotilla.coreResearch(deck, far, 2f));
        far.core = "gamma_core";
        expect("Isaura: better than a Gamma Core", "alpha_core", fromzero.flotilla.Rares.core(deck, far));
        fromzero.flotilla.Cores.burn(one);
        expect("Isaura: which doesn't wear down", 0, far.coreDays);
        far.core = "alpha_core";
        fromzero.flotilla.Cores.burn(one);
        expect("Isaura: an Alpha Core in the lab doesn't wear down either", 0, far.coreDays);
        rule("captain_mult", 0.75);
        expect("Isaura, a bit weaker: that Alpha Core is better", "alpha_core", fromzero.flotilla.Rares.core(deck, far));
        fromzero.flotilla.Cores.burn(one);
        expect("and wears down", 1, far.coreDays);
        RuleHooks.test = null;
        far.core = null;
        far.coreDays = 0;
        expect("Isaura: one more good trait", 1, fromzero.captains.Captains.orderTraits());
        expect("Isaura needs the Conclave's trust", "sephira_conclave 0.33", fromzero.captains.CaptainDefs.get().def(isaura).faction + " "
                + fromzero.captains.CaptainDefs.get().def(isaura).minRel);
        rule("captain_mult", 0.5);
        expect("Isaura, weaker: a Gamma Core", "gamma_core", fromzero.flotilla.Rares.core(deck, far));
        rule("captain_mult", 0.75);
        expect("Isaura, a bit weaker: a Beta Core", "beta_core", fromzero.flotilla.Rares.core(deck, far));
        rule("captain_mult", 2);
        expect("Isaura, twice as strong: still an Alpha Core", "alpha_core", fromzero.flotilla.Rares.core(deck, far));
        expect("and two traits", 2, fromzero.captains.Captains.orderTraits());
        RuleHooks.test = null;
        command(isaura, o);
        expect("Isaura: only her frame", null, fromzero.flotilla.Rares.core(deck, far));
        // Caspian Rhode.
        String caspian = fromzero.captains.Captains.CASPIAN;
        command(caspian, deck);
        fromzero.flotilla.Module big = loose(deck, "large_hauler");
        float heavy = big.weight();
        expect("Caspian: the biggest module", 1f, fromzero.captains.Captains.moduleBonus(deck, big));
        expect("Caspian: no other", 0f, fromzero.captains.Captains.moduleBonus(deck, far));
        expect("Caspian: of two small tanks only one", 1f, sum(f, caspian, t1, t2));
        command(caspian, f);
        expect("Caspian: a large module half as heavy anywhere", (float) Math.round(heavy * 0.5f), fromzero.flotilla.Flotilla.weight(deck, big));
        expect("Caspian: a small one as heavy", far.weight(), fromzero.flotilla.Flotilla.weight(deck, far));
        says(caspian, false, pct(caspian, "better"));
        says(caspian, true, pct(caspian, "light"));
        rule("captain_mult", 2);
        expect("Caspian, twice as strong: a large module weighs nothing", 0f, fromzero.flotilla.Flotilla.weight(deck, big));
        RuleHooks.test = null;
        fromzero.captains.Captains.testHired = new ArrayList<>();
    }

    private static float sum(Frame f, String id, fromzero.flotilla.Module... ms) {
        List<fromzero.captains.Captain> was = fromzero.captains.Captains.testHired;
        command(id, f);
        float b = 0f;
        for (fromzero.flotilla.Module m : ms) b += fromzero.captains.Captains.moduleBonus(f, m);
        fromzero.captains.Captains.testHired = was;
        return b;
    }

    /** 1.14.0 (FZ-150): the thirteen captains: their files, and both effects of each. */
    private static void checkCaptains() throws Exception {
        fromzero.captains.CaptainDefs d = loadCaptains();
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("thirteen captains of From Zero's own", 13L, d.all().stream().filter(x -> x.mod == null).count());
        expect("and six from other mods", 6L, d.all().stream().filter(x -> x.mod != null).count());
        d.keepMods(id -> false);
        expect("only the thirteen without those mods", 13, d.all().size());
        d = loadCaptains();
        JSONObject portraits = json("data/config/settings.json").getJSONObject("graphics")
                .getJSONObject(fromzero.captains.Captains.PORTRAITS);
        JSONObject skills = json("data/config/settings.json").getJSONObject("graphics").getJSONObject(fromzero.captains.Captains.SKILLS);
        for (fromzero.captains.CaptainDefs.Def x : d.all()) {
            expect("portrait of " + x.id, true, portraits.has(x.id) && Files.exists(Paths.get(portraits.getString(x.id))));
            for (String s : new String[] {x.id + "_pilot", x.id + "_fleet"}) {
                expect("icon of " + s, true, skills.has(s) && Files.exists(Paths.get(skills.getString(s))));
            }
            for (String t : new String[] {x.pilot(), x.fleet(), x.note, x.pitch}) {
                expect(x.id + " says less, never fewer", false, t.contains("fewer"));
                expect(x.id + " is plain ASCII", true, t.chars().allMatch(ch -> ch >= 32 && ch < 127));
            }
            expect(x.id + " has both effects", false, x.pilot().isEmpty() || x.fleet().isEmpty() || x.pitch.isEmpty());
            expect(x.id + " costs something", true, x.hire > 0);
        }
        // The frame they command, and another one.
        Frame f = frame("cf", "crate");
        Frame o = frame("co", "crate");
        List<Frame> both = list(f, o);
        fromzero.flotilla.Module t1 = loose(f, "small_tank");
        fromzero.flotilla.Module t2 = loose(f, "small_tank");
        fromzero.flotilla.Module t3 = loose(f, "small_tank");
        fromzero.flotilla.Module ot = loose(o, "small_tank");
        command(fromzero.captains.Captains.KEEL, null);
        float whole = t1.weight();
        expect("hired without a frame: nothing", whole, fromzero.flotilla.Flotilla.weight(f, t2));

        command(fromzero.captains.Captains.KEEL, f);
        expect("Keel: the heaviest weighs nothing", 0f, fromzero.flotilla.Flotilla.weight(f, t1));
        expect("Keel: two others of its kind, 10% less", whole * 0.9f, fromzero.flotilla.Flotilla.weight(f, t2));
        expect("Keel: the frame", fromzero.flotilla.Flotilla.frameWeight(f) + whole * 1.8f, fromzero.flotilla.Flotilla.weight(f));
        expect("Keel: one alone on another frame", whole, fromzero.flotilla.Flotilla.weight(o, ot));
        loose(o, "small_tank");
        expect("Keel: two on another frame, 5% less", whole * 0.95f, fromzero.flotilla.Flotilla.weight(o, ot));
        expect("Keel: never more than half", 0.5f, fromzero.captains.Captains.weightMult(t1, 30));
        says(fromzero.captains.Captains.KEEL, true, pct(fromzero.captains.Captains.KEEL, "each"), "-" + pct(fromzero.captains.Captains.KEEL, "most"));

        command(fromzero.captains.Captains.VASH, f);
        fromzero.captains.Captains.fuelLevel = 0.5f;
        expect("Vash: half fuel, half the weight", whole * 0.5f, fromzero.flotilla.Flotilla.weight(o, ot));
        expect("Vash: at half fuel his frame uses some", true, fromzero.flotilla.Flotilla.fuelUse(f) > 0f);
        fromzero.captains.Captains.fuelLevel = 0.34f;
        expect("Vash: below 35% it uses none", 0f, fromzero.flotilla.Flotilla.fuelUse(f));
        expect("Vash: the others still do", true, fromzero.flotilla.Flotilla.fuelUse(o) > 0f);
        fromzero.captains.Captains.fuelLevel = 1f;
        says(fromzero.captains.Captains.VASH, false, pct(fromzero.captains.Captains.VASH, "below"));

        expect("without Moravec no ship hides", -1f, fromzero.captains.Captains.shipProfile(both));
        command(fromzero.captains.Captains.MORAVEC, f);
        expect("Moravec: her frame's profile", fromzero.flotilla.Flotilla.profile(f), fromzero.captains.Captains.shipProfile(both));
        expect("Moravec: 300 range is 3 points", 3f, fromzero.captains.Captains.radarResearch(300f));
        says(fromzero.captains.Captains.MORAVEC, true, num(fromzero.captains.Captains.MORAVEC, "range") + " sensor range");

        Frame shop = frame("cs", "hulk");
        fromzero.flotilla.Module fab = put(shop, "small_fabricator", 0, 0, 0, 0);
        fab.assigned = 0;
        expect("a Module Fab without crew stands still", 0f, fromzero.flotilla.Flotilla.workRate(shop, fab));
        command(fromzero.captains.Captains.RUSK, shop);
        expect("Rusk: it works as with its 3 crew", 3f, fromzero.flotilla.Flotilla.workRate(shop, fab));
        expect("Rusk: and needs none", 0, fromzero.flotilla.Flotilla.totals(list(shop)).needed);
        fromzero.flotilla.Modules.Type tank = t1.type();
        fab.rowType = tank.id;
        fab.row = 0;
        expect("Rusk: the first takes its usual time", 1f, fromzero.captains.Captains.rowSpeed(fab, tank));
        fab.row = 3;
        expect("Rusk: the fourth 30% less", 1f / 0.7f, fromzero.captains.Captains.rowSpeed(fab, tank));
        fab.row = 40;
        expect("Rusk: half at most", 2f, fromzero.captains.Captains.rowSpeed(fab, tank));
        expect("Rusk: another type starts again", 1f, fromzero.captains.Captains.rowSpeed(fab, fromzero.flotilla.Modules.get().type("small_hauler")));
        says(fromzero.captains.Captains.RUSK, true, pct(fromzero.captains.Captains.RUSK, "each"), "-" + pct(fromzero.captains.Captains.RUSK, "most"));

        command(fromzero.captains.Captains.IYER, f);
        expect("Iyer: 25% less goods", 0.75f, fromzero.captains.Captains.uses(f));
        expect("Iyer: only on his frame", 1f, fromzero.captains.Captains.uses(o));
        says(fromzero.captains.Captains.IYER, false, pct(fromzero.captains.Captains.IYER, "uses"));

        command(fromzero.captains.Captains.ANSELM, f);
        expect("Anselm: 15% better", 0.15f, fromzero.captains.Captains.moduleBonus(f, t1));
        expect("Anselm: no supplies", 0f, fromzero.flotilla.Flotilla.supplies(f));
        expect("Anselm: two frames without a core", 2f, fromzero.captains.Captains.stability(both));
        Frame e1 = frame("c1", "raft"), e2 = frame("c2", "raft"), e3 = frame("c3", "raft");
        loose(e1, "small_hauler");
        loose(e2, "small_hauler");
        expect("Anselm: 3 at most", 3f, fromzero.captains.Captains.stability(list(f, o, e1, e2)));
        expect("Anselm: an empty frame doesn't count", 2f, fromzero.captains.Captains.stability(list(f, o, e3)));
        t1.core = "gamma_core";
        expect("Anselm: a core on the frame ends it", 0f, fromzero.captains.Captains.moduleBonus(f, t2));
        expect("Anselm: and it needs supplies again", true, fromzero.flotilla.Flotilla.supplies(f) > 0f);
        t1.core = null;
        says(fromzero.captains.Captains.ANSELM, false, pct(fromzero.captains.Captains.ANSELM, "better"));
        says(fromzero.captains.Captains.ANSELM, true, "+" + num(fromzero.captains.Captains.ANSELM, "stability"), "+" + num(fromzero.captains.Captains.ANSELM, "most"));

        float cargo = fromzero.flotilla.Flotilla.totals(both).cargo;
        command(fromzero.captains.Captains.SOLVANG, f);
        int free = fromzero.flotilla.Grid.cells(f) - 3 * tank.size();
        expect("Solvang: 20 a free cell and 100 a tier", cargo + free * 20f + 2 * 100f, fromzero.flotilla.Flotilla.totals(both).cargo);
        expect("Solvang: a tier III frame", 300f, fromzero.captains.Captains.cargo(shop));
        says(fromzero.captains.Captains.SOLVANG, false, num(fromzero.captains.Captains.SOLVANG, "cell") + " cargo");
        says(fromzero.captains.Captains.SOLVANG, true, num(fromzero.captains.Captains.SOLVANG, "tier") + " more cargo");

        command(fromzero.captains.Captains.NYX, f);
        expect("Nyx: one size bigger on her frame", 1, fromzero.captains.Captains.biggerBuilds(f));
        expect("Nyx: not on the others", 0, fromzero.captains.Captains.biggerBuilds(o));
        expect("Nyx: one more slot everywhere", 1, fromzero.captains.Captains.fittingSlots());
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        fromzero.flotilla.Modules.Type smallFab = fab.type(), large = mods.type("large_hauler");
        boolean plain = fromzero.flotilla.Modules.fabricatorBuilds(smallFab, large);
        expect("a Module Fab (S) can't build large modules", false, plain);
        int need = 1;
        while (need < 4 && !fromzero.flotilla.Modules.fabricatorBuilds(smallFab, large, need)) need++;
        expect("and can with enough sizes on top", true, need <= 2);

        command(fromzero.captains.Captains.KESSLER, f);
        expect("Kessler: 50% better on a Crate", 0.5f, fromzero.captains.Captains.moduleBonus(f, t1));
        expect("Kessler: three small tanks are level 2", 2, fromzero.flotilla.Flotilla.specialization(f).level);
        command(fromzero.captains.Captains.KESSLER, shop);
        expect("Kessler: nothing on a Hulk", 0f, fromzero.captains.Captains.moduleBonus(shop, fab));
        says(fromzero.captains.Captains.KESSLER, false, pct(fromzero.captains.Captains.KESSLER, "better"));

        Frame home = frame("ch", "crate");
        fromzero.captains.Captains.testHired = new ArrayList<>();
        for (int i = 0; i < 5; i++) loose(home, "small_quarters");
        fromzero.flotilla.Module berths = loose(home, "small_berthing");
        int room = fromzero.flotilla.Flotilla.totals(list(home)).housing;
        command(fromzero.captains.Captains.BRANDT, home);
        expect("Brandt: 20% more room", true, fromzero.flotilla.Flotilla.totals(list(home)).housing > room);
        expect("Brandt: Berthing 20% better", 0.2f, fromzero.captains.Captains.moduleBonus(home, berths));
        expect("Brandt: half the pay", 0.5f, fromzero.captains.Captains.pay());
        says(fromzero.captains.Captains.BRANDT, false, pct(fromzero.captains.Captains.BRANDT, "better"));

        command(fromzero.captains.Captains.VARRO, shop);
        Frame labs = frame("cl", "crate");
        fromzero.flotilla.Module lab = loose(labs, "small_lab");
        expect("Varro: nothing before a win", 0f, fromzero.captains.Captains.moduleBonus(shop, fab));
        fromzero.captains.Captains.testWon = true;
        expect("Varro: 50% and 20% on his frame", 0.7f, fromzero.captains.Captains.moduleBonus(shop, fab));
        expect("Varro: 20% on the others", 0.2f, fromzero.captains.Captains.moduleBonus(labs, lab));
        expect("Varro: not for tanks", 0f, fromzero.captains.Captains.moduleBonus(f, t1));
        fromzero.captains.Captains.testWon = false;
        says(fromzero.captains.Captains.VARRO, false, pct(fromzero.captains.Captains.VARRO, "frame"), num(fromzero.captains.Captains.VARRO, "days") + " days");
        says(fromzero.captains.Captains.VARRO, true, pct(fromzero.captains.Captains.VARRO, "fleet"), num(fromzero.captains.Captains.VARRO, "days") + " days");

        fromzero.captains.Captain fen = command(fromzero.captains.Captains.FEN, f);
        fen.coin = 1;
        expect("Fen: a good month", 0.3f, fromzero.captains.Captains.moduleBonus(f, t1));
        fen.coin = -1;
        expect("Fen: a bad month", -0.15f, fromzero.captains.Captains.moduleBonus(f, t1));
        expect("Fen: twice at 0.19", true, fromzero.captains.Captains.twice(0.19f));
        expect("Fen: not at 0.21", false, fromzero.captains.Captains.twice(0.21f));
        says(fromzero.captains.Captains.FEN, false, pct(fromzero.captains.Captains.FEN, "good"), pct(fromzero.captains.Captains.FEN, "bad"));
        says(fromzero.captains.Captains.FEN, true, pct(fromzero.captains.Captains.FEN, "twice"));

        String goodTrait = null, badTrait = null;
        for (Catalog.Trait t : Catalog.get().traits.values()) {
            if (t.good && goodTrait == null) goodTrait = t.id;
            if (!t.good && badTrait == null) badTrait = t.id;
        }
        o.traits().addAll(Arrays.asList(goodTrait, badTrait));
        fromzero.captains.Captain ione = command(fromzero.captains.Captains.IONE, f);
        expect("Ione: good traits twice, bad ones gone", "[2.0, 0.0]", Arrays.toString(fromzero.captains.Captains.traits()));
        ione.daysOn = f.id;
        ione.days = 364;
        expect("Ione: no year yet", 0, fromzero.captains.Captains.years(f));
        int[] was = f.allGrades();
        ione.days = 730;
        expect("Ione: two years", 2, fromzero.captains.Captains.years(f));
        int up = 0;
        int[] now = f.allGrades();
        for (int i = 0; i < was.length; i++) up += now[i] - was[i];
        expect("Ione: two grades better", 2, up);
        expect("Ione: the worst first, up to A", "[5, 5, 6]", Arrays.toString(fromzero.captains.Captains.aged(new int[] {3, 4, 6}, 20)));
        expect("Ione: one year", "[2, 2, 3]", Arrays.toString(fromzero.captains.Captains.aged(new int[] {1, 2, 3}, 1)));
        expect("Ione carries over with New Game Plus", true, d.def(fromzero.captains.Captains.IONE).ngpCarry);
        checkModCaptains(f, o, t1, t2);
        checkCaptainPower(f, o, shop, fab, t1, t2, whole);
        fromzero.captains.Captains.testHired = new ArrayList<>();
        expect("gone: everything as before", whole, fromzero.flotilla.Flotilla.weight(f, t2));

        // 1.14.0 (FZ-155): AI cores in labs: 90 days, 180, 360, forever.
        int core = mods.labCoreDays;
        expect("a core lasts 90 days", 90, fromzero.flotilla.Cores.labCoreDays());
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_coolcore1"));
        expect("Core cooling I: 180", 180, fromzero.flotilla.Cores.labCoreDays());
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_coolcore1", "m_coolcore2"));
        expect("Core cooling II: 360", 360, fromzero.flotilla.Cores.labCoreDays());
        expect("still not forever", false, fromzero.flotilla.Cores.last());
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_coolcore1", "m_coolcore2", "m_coolcore3"));
        expect("Core cooling III: forever", true, fromzero.flotilla.Cores.last());
        lab.core = "alpha_core";
        for (int i = 0; i < 500; i++) fromzero.flotilla.Cores.burn(list(labs));
        expect("after 500 days it's still there", "alpha_core", lab.core);
        fromzero.research.Research.testDone = new ArrayList<>();
    }

    /** 0.13.0: frame fittings (FZ-46) and captains' decisions (FZ-64). */
    private static void checkUpgrades() throws Exception {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        fromzero.flotilla.Upgrades u = fromzero.flotilla.Upgrades.parse(json(fromzero.flotilla.Upgrades.FITTINGS_PATH),
                json(fromzero.flotilla.Upgrades.DECISIONS_PATH), mods.families.keySet());
        fromzero.flotilla.Upgrades.set(u);
        // 1.14.0 (FZ-152): six more.
        expect("twelve fittings", 12, u.fittings.size());
        expect("the Dock Hangar lets ships fit dock-only hull mods", true, u.fittings.get("dock_hangar").effect.dock);
        expect("ten decisions", 10, u.decisions.size());
        int named = 0;
        for (fromzero.research.ResearchDefs.Node n : fromzero.research.ResearchDefs.get().nodes.values()) {
            for (fromzero.research.ResearchDefs.Effect e : n.effects) {
                for (String id : e.fittings) {
                    expect("research names a real fitting: " + id, true, u.fittings.containsKey(id));
                    named++;
                }
            }
        }
        expect("six fittings come from research", 6, named);
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("Auxiliary Fuel Tanks known from the start", true, fromzero.research.Research.fittingAllowed("auxiliary_fuel_tanks"));
        expect("Shielded Cargo Holds need research", false, fromzero.research.Research.fittingAllowed("shielded_cargo_holds"));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("f_shield"));
        expect("after Shielded holds: known", true, fromzero.research.Research.fittingAllowed("shielded_cargo_holds"));
        fromzero.research.Research.testDone = new ArrayList<>();
        // Slots and costs by tier.
        Frame crate = frame("uc", "crate");
        expect("tier 1: one fitting slot", 1, u.fittingSlots(crate));
        // 0.18.1 (FZ-86, the author: "Only one fitting should be available per frame").
        expect("tier 3 (Hulk): one", 1, u.fittingSlots(frame("uh", "hulk")));
        expect("tier 5 (Ark): one", 1, u.fittingSlots(frame("ua", "ark")));
        fromzero.flotilla.Upgrades.Fitting aux = u.fittings.get("auxiliary_fuel_tanks");
        expect("tier 1 cost: 15,000 credits", 15000f, u.cost(aux, crate).credits());
        expect("tier 2 cost: 1.6 times", 24000f, u.cost(aux, frame("ub", "barge")).credits());
        // Auxiliary Fuel Tanks: fuel space 60% of the tier's weight (120 at tier 1), frame weight +15%.
        float w0 = fromzero.flotilla.Flotilla.frameWeight(crate);
        float fuel0 = fromzero.flotilla.Flotilla.totals(list(crate)).fuel;
        crate.fittings().add("auxiliary_fuel_tanks");
        expect("Auxiliary Fuel Tanks: +120 fuel", fuel0 + 120f, fromzero.flotilla.Flotilla.totals(list(crate)).fuel);
        expect("and the frame weighs 15% more", (float) Math.round(w0 * 1.15f), fromzero.flotilla.Flotilla.frameWeight(crate));
        crate.fittings().clear();
        float use0 = fromzero.flotilla.Flotilla.fuelUse(crate);
        float sup0 = fromzero.flotilla.Flotilla.supplies(crate);
        float thrust0 = fromzero.flotilla.Flotilla.thrust(crate);
        float profile0 = fromzero.flotilla.Flotilla.profile(crate);
        crate.fittings().add("efficiency_overhaul");
        expect("Efficiency Overhaul: fuel use -30%", use0 * 0.7f, fromzero.flotilla.Flotilla.fuelUse(crate));
        expect("and supplies -40%", sup0 * 0.6f, fromzero.flotilla.Flotilla.supplies(crate));
        crate.fittings().clear();
        crate.fittings().add("augmented_drive_field");
        expect("Augmented Drive Field: engines +40%", thrust0 * 1.4f, fromzero.flotilla.Flotilla.thrust(crate));
        crate.fittings().clear();
        crate.fittings().add("insulated_engine_assembly");
        expect("Insulated Engine Assembly: profile -60%", profile0 * 0.4f, fromzero.flotilla.Flotilla.profile(crate));
        crate.fittings().clear();
        // 1.14.0 (FZ-152): the new ones.
        fromzero.flotilla.Flotilla.Totals bare = fromzero.flotilla.Flotilla.totals(list(crate));
        crate.fittings().add("expanded_cargo_holds");
        expect("Expanded Cargo Holds: +120 cargo", bare.cargo + 120f, fromzero.flotilla.Flotilla.totals(list(crate)).cargo);
        crate.fittings().clear();
        crate.fittings().add("additional_berthing");
        expect("Additional Berthing: 2 more crew", bare.housing + 2, fromzero.flotilla.Flotilla.totals(list(crate)).housing);
        crate.fittings().clear();
        crate.fittings().add("high_resolution_sensors");
        expect("High Resolution Sensors: +40 range", bare.sensor + 40f, fromzero.flotilla.Flotilla.totals(list(crate)).sensor);
        crate.fittings().clear();
        // The author: "3 frames = 90% reduced CR decay. 4 frames with this fitting = 100% reduced, it's free".
        List<Frame> sun = new ArrayList<>();
        float[] left = {1f, 0.7f, 0.4f, 0.1f, 0f, 0f};
        for (int i = 0; i < left.length; i++) {
            if (Math.abs(u.solar(sun) - left[i]) > 0.001f) fail("Solar Shielding on " + i + " frames: " + u.solar(sun));
            Frame s = frame("us" + i, "raft");
            s.fittings().add("solar_shielding");
            sun.add(s);
        }
        // The author: "This frame can have 2 specialization bonuses at once".
        Frame dual = frame("udd", "crate");
        for (int i = 0; i < 3; i++) {
            loose(dual, "small_tank");
            loose(dual, "small_hauler");
        }
        expect("two kinds: no specialization", 0, fromzero.flotilla.Flotilla.specializations(dual).size());
        dual.fittings().add("dual_purpose_decks");
        expect("Dual-Purpose Decks: both", 2, fromzero.flotilla.Flotilla.specializations(dual).size());
        for (fromzero.flotilla.Module m : dual.modules()) {
            expect("each module gets its own bonus", true, fromzero.flotilla.Flotilla.specBonus(dual, m) > 0f);
        }
        Frame rush = frame("uso", "hulk");
        fromzero.flotilla.Module hot = loose(rush, "small_fabricator");
        float pace = fromzero.flotilla.Flotilla.workRate(rush, hot);
        float keep = fromzero.flotilla.Flotilla.supplies(rush);
        rush.fittings().add("safety_overrides");
        expect("Safety Overrides: 20% faster", pace * 1.2f, fromzero.flotilla.Flotilla.workRate(rush, hot));
        expect("and twice the supplies", keep * 2f, fromzero.flotilla.Flotilla.supplies(rush));
        // A second one needs Scrapjaw Nyx, and stops working without her.
        rush.fittings().add("efficiency_overhaul");
        expect("one slot: the second does nothing", keep * 2f, fromzero.flotilla.Flotilla.supplies(rush));
        command(fromzero.captains.Captains.NYX, crate);
        expect("Scrapjaw Nyx: two slots", 2, u.fittingSlots(rush));
        expect("and both work", keep * 1.6f, fromzero.flotilla.Flotilla.supplies(rush));
        fromzero.captains.Captains.testHired = new ArrayList<>();
        // 0.19.2 (FZ-93, the author: "frames that have 4000 weight have an insane amount of sensor detectability?"): profile by
        // tier, like a base game civilian hull (Atlas 300).
        expect("Argosy profile: 300 at stealth B", 300f * 0.87f, fromzero.flotilla.Flotilla.profile(frame("pa", "argosy")));
        expect("Ark profile: 300 at stealth A", 300f * 0.75f, fromzero.flotilla.Flotilla.profile(frame("pk", "ark")));
        expect("Hulk profile: 180 at its grade",
                180f * Catalog.get().useMult[Catalog.get().model("hulk").grade("stealth")],
                fromzero.flotilla.Flotilla.profile(frame("ph", "hulk")));
        List<Frame> seven = list(frame("p1", "raft"), frame("p2", "argosy"), frame("p3", "crate"), frame("p4", "hulk"),
                frame("p5", "ark"), frame("p6", "barge"), frame("p7", "carrack"));
        // 0.28.0 (FZ-115, the author: "Sensor detection = 5 biggest ships OR frames"): one list for ships and frames.
        List<Float> each = new ArrayList<>();
        for (Frame f : seven) each.add((float) Math.round(fromzero.flotilla.Flotilla.profile(f)));
        each.sort(java.util.Collections.reverseOrder());
        float five = 0f;
        for (int i = 0; i < 5; i++) five += each.get(i);
        List<fromzero.flotilla.Flotilla.Profile> hauls = fromzero.flotilla.Flotilla.profiles(seven);
        List<fromzero.flotilla.Flotilla.Profile> ships = new ArrayList<>();
        expect("seven frames have a profile", 7, hauls.size());
        expect("no ships: the five biggest frames", five,
                fromzero.flotilla.Flotilla.sum(fromzero.flotilla.Flotilla.mostVisible(ships, hauls, 5)));
        for (int i = 0; i < 3; i++) ships.add(new fromzero.flotilla.Flotilla.Profile("Frigate", 30f, false));
        expect("small ships with big frames: only the frames count", five,
                fromzero.flotilla.Flotilla.sum(fromzero.flotilla.Flotilla.mostVisible(ships, hauls, 5)));
        expect("small ships alone", 90f, fromzero.flotilla.Flotilla.sum(
                fromzero.flotilla.Flotilla.mostVisible(ships, new ArrayList<>(), 5)));
        for (int i = 0; i < 6; i++) ships.add(new fromzero.flotilla.Flotilla.Profile("Capital", 300f, false));
        List<fromzero.flotilla.Flotilla.Profile> armada = fromzero.flotilla.Flotilla.mostVisible(ships, hauls, 5);
        expect("an armada: its five biggest ships", 1500f, fromzero.flotilla.Flotilla.sum(armada));
        expect("and no frames", true, armada.stream().noneMatch(p -> p.frame));
        expect("fitting lines", "Fuel use -30%, Supplies -40%", lineText(u.fittings.get("efficiency_overhaul").effect, crate));
        expect("tank lines at tier 1", "+120 fuel space, Weight +15%", lineText(aux.effect, crate));
        // Shielded Cargo Holds: the frame's haulers count as shielded cargo.
        put(crate, "small_hauler", 1, 0, 0, 0);
        Frame other = frame("uo", "crate");
        put(other, "small_hauler", 1, 0, 0, 0);
        crate.fittings().add("shielded_cargo_holds");
        fromzero.flotilla.Flotilla.Totals tt = fromzero.flotilla.Flotilla.totals(list(crate, other));
        expect("one of two haulers shielded, and 15% bigger", tt.cargo * 1.15f / 2.15f, tt.shieldedCargo);
        crate.fittings().clear();
        expect("no fitting, nothing shielded", 0f, fromzero.flotilla.Flotilla.totals(list(crate, other)).shieldedCargo);

        // Decisions (1.14.0, FZ-150): one for every captain, one more with Officer school.
        Frame df = frame("ud", "raft");
        fromzero.flotilla.Module hydro = put(df, "hydroponics", 0, 0, 0, 0);
        df.decisions().add("double_shifts");
        df.decisions().add("luxury_allotment");
        expect("no captain: no decisions work", 0, u.activeDecisions(df).size());
        Map<String, Float> stock = new HashMap<>();
        float food0 = fromzero.flotilla.Stores.run(list(df), 0, stock, 500f, 0f, 0f, 1f).made.get("food");
        command(fromzero.captains.Captains.MORAVEC, df);
        expect("only the first decision works", 1, u.activeDecisions(df).size());
        expect("Double shifts: stability -1", -1f, u.stability(list(df)));
        stock.clear();
        expect("Double shifts: hydroponics +20%", food0 * 1.2f,
                fromzero.flotilla.Stores.run(list(df), 0, stock, 500f, 0f, 0f, 1f).made.get("food"));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_school"));
        expect("Officer school: both work", 2, u.activeDecisions(df).size());
        expect("Double shifts and Luxury allotment: stability 0", 0f, u.stability(list(df)));
        expect("Luxury allotment: 2 luxury goods a month", 2f, u.goods(list(df)).get("luxury_goods"));
        stock.clear();
        stock.put("luxury_goods", 1f);
        fromzero.flotilla.Stores.Tick t = fromzero.flotilla.Stores.run(list(df), 0, stock, 500f, 0f, 0f, 1f);
        expect("the allotment takes the stores' luxury goods", 1f, t.used.get("luxury_goods"));
        expect("and runs half short", 0.5f, t.shortages.get("luxury_goods"));
        expect("people's needs include it", 2f + 4 * mods.people.get("luxury_goods"),
                fromzero.flotilla.Stores.needs(list(df), 4).get("luxury_goods"));
        df.decisions().clear();
        float dThrust = fromzero.flotilla.Flotilla.thrust(df);
        float dUse = fromzero.flotilla.Flotilla.fuelUse(df);
        df.decisions().add("run_hot");
        expect("Run the engines hot: engines +25%", dThrust * 1.25f, fromzero.flotilla.Flotilla.thrust(df));
        expect("and fuel use +30%", dUse * 1.3f, fromzero.flotilla.Flotilla.fuelUse(df));
        expect("decision lines", "Engines +25%, Fuel use +30%", lineText(u.decisions.get("run_hot").effect, df));
        expect("goods line", "Stability +1, Uses 2 luxury_goods a month from your stores",
                lineText(u.decisions.get("luxury_allotment").effect, df));
        fromzero.research.Research.testDone = new ArrayList<>();
        fromzero.captains.Captains.testHired = new ArrayList<>();
        expect("no captain: nothing works", dThrust, fromzero.flotilla.Flotilla.thrust(df));
        df.decisions().clear();
        fromzero.captains.Captains.testHired = new ArrayList<>();
        for (fromzero.flotilla.Upgrades.Decision d : u.decisions.values()) {
            boolean up = false;
            boolean down = false;
            for (fromzero.flotilla.Upgrades.Line l : fromzero.flotilla.Upgrades.lines(d.effect, df)) {
                if (l.good) up = true;
                else down = true;
            }
            expect(d.name + " trades one thing for another", true, up && down);
        }
    }

    /** 0.14.0: Trade research and the trade log (FZ-26). 1.8.0 (FZ-135): research alone unlocks a frame tier. */
    private static void checkCommerce() throws Exception {
        // 1.8.0 (FZ-135, the author: "Remove the drive bubble thing, only make the research the one thing keeping you from
        // buying/building tier 2 frames").
        expect("no drive bubble tiers", false, json(Catalog.FRAMES_PATH).has("bubble"));
        expect("saves still have the old class", int.class, State.class.getDeclaredField("bubbleClass").getType());
        expect("roman numerals", "I II IV V X", fromzero.frames.Catalog.roman(1) + " " + fromzero.frames.Catalog.roman(2)
                + " " + fromzero.frames.Catalog.roman(4) + " " + fromzero.frames.Catalog.roman(5) + " "
                + fromzero.frames.Catalog.roman(10));
        expect("ISS comes off a ship name", "Meteor", fromzero.frames.Frames.withoutPrefix("ISS Meteor"));
        expect("a plain name stays", "Third Moon Of Mars", fromzero.frames.Frames.withoutPrefix("Third Moon Of Mars"));
        // Trade research: Trading Posts' amount, the tariff the stores pay, the sale share.
        Frame raft = frame("tr", "raft");
        put(raft, "trading_post", 0, 0, 0, 0);
        fromzero.research.Research.testDone = new ArrayList<>();
        float base = fromzero.flotilla.Flotilla.totals(list(raft)).trade;
        expect("tariff in full with no research", 1f, fromzero.flotilla.Stores.buyTariffMult());
        expect("sales at 60%", 0.6f, fromzero.flotilla.Stores.sellShare());
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("t_contacts", "t_bulk"));
        expect("Trade contacts: 50% more a month", (float) Math.round(base * 1.5f),
                fromzero.flotilla.Flotilla.totals(list(raft)).trade);
        expect("Bulk buying: half the tariff", 0.5f, fromzero.flotilla.Stores.buyTariffMult());
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("t_contacts", "t_bulk", "t_brokers",
                "t_customs", "t_network"));
        expect("and Trade network: 150% more", (float) Math.round(base * 2.5f),
                fromzero.flotilla.Flotilla.totals(list(raft)).trade);
        expect("Customs clearance: no tariff", 0f, fromzero.flotilla.Stores.buyTariffMult());
        expect("Brokers: sales at 65%", 0.65f, fromzero.flotilla.Stores.sellShare());
        expect("sales stay below hauling it yourself at a 30% tariff", true, fromzero.flotilla.Stores.sellShare() < 0.7f);
        fromzero.research.Research.testDone = new ArrayList<>();
        // The trade log: newest first, 12 kept.
        List<fromzero.flotilla.TradeEntry> log = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            fromzero.flotilla.TradeEntry e = new fromzero.flotilla.TradeEntry();
            e.market = "m" + i;
            fromzero.flotilla.Stores.log(log, e);
        }
        expect("the log keeps 12", 12, log.size());
        expect("newest first", "m14", log.get(0).market);
        expect("the oldest kept", "m3", log.get(11).market);
    }

    private static String lineText(fromzero.flotilla.Upgrades.Effect e, Frame f) {
        List<String> out = new ArrayList<>();
        for (fromzero.flotilla.Upgrades.Line l : fromzero.flotilla.Upgrades.lines(e, f)) out.add(l.text);
        return String.join(", ", out);
    }

    /**
     * 0.21.0 (FZ-96): the leader ship and the frames and logistics are two LunaLib switches, both on by default; the From
     * Zero tab shows only the pages of the halves that are on.
     */
    private static void checkHalves() throws Exception {
        expect("the leader ship is on before a game loads", true, Settings.shipHalf());
        expect("frames and logistics are on before a game loads", true, Settings.logisticsHalf());
        String csv = new String(Files.readAllBytes(Paths.get("data/config/LunaSettings.csv")), StandardCharsets.UTF_8);
        for (String key : new String[] {"fz_shipHalf", "fz_logisticsHalf"}) {
            boolean found = false;
            for (String line : csv.split("\r?\n")) {
                if (line.startsWith(key + ",")) found = line.contains(",Boolean,true,");
            }
            expect(key + " is a LunaLib switch, on by default", true, found);
        }
        List<String> all = Arrays.asList("RESEARCH", "FLEET", "FRAMES", "MODULES", "CREW", "STORES", "CAPTAINS",
                "PRODUCTION", "LEADER", "QUARTERS");
        expect("both on: every page", all, fromzero.ui.FromZeroPage.shownNames(true, true, true));
        expect("both on, no Production research yet", 9, fromzero.ui.FromZeroPage.shownNames(true, true, false).size());
        expect("leader ship off: no Leader or Cabin page", all.subList(0, 8),
                fromzero.ui.FromZeroPage.shownNames(false, true, true));
        expect("frames and logistics off: only Leader and Cabin", Arrays.asList("LEADER", "QUARTERS"),
                fromzero.ui.FromZeroPage.shownNames(true, false, true));
        expect("both off: no page", 0, fromzero.ui.FromZeroPage.shownNames(false, false, true).size());
    }

    /**
     * 0.20.0 (FZ-84, FZ-34): embarked crew cost stability, Entertainment Decks add it; the fleet support modules add up
     * within their limits and change the frames' supplies and thrust.
     */
    private static void checkSupport() {
        fromzero.research.Research.testDone = new ArrayList<>();
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        expect("each embarked crew takes 0.1 stability", 0.1f, mods.crewStability);
        expect("30 embarked crew: -3 stability", -3f, fromzero.flotilla.Stores.crewStability(30));
        expect("nobody embarked: no stability lost", 0f, fromzero.flotilla.Stores.crewStability(0));
        expect("the Small Entertainment Deck is a start blueprint", true, mods.startBlueprints.contains("entertainment_s"));
        // 0.20.1 (FZ-34 Changes): diminishing returns, no limits. In full up to supportFull, then the same slope there.
        expect("maintenance counts in full up to 25%", 25f, mods.supportFull(fromzero.flotilla.Modules.MAINTENANCE));
        expect("sensor range counts in full up to 400", 400f, mods.supportFull(fromzero.flotilla.Modules.SENSOR));
        // 0.28.0 (FZ-116): one module's bonuses, in full up to +100%.
        expect("+60% is +60%", 1.6f, fromzero.flotilla.Flotilla.lift(0.6f));
        expect("+100% is +100%", 2f, fromzero.flotilla.Flotilla.lift(1f));
        expect("+200% is +169%", 1f + 1f + (float) Math.log(2.0), fromzero.flotilla.Flotilla.lift(2f));
        expect("-30% is -30%", 0.7f, fromzero.flotilla.Flotilla.lift(-0.3f));
        expect("in full below the point", 20f, fromzero.flotilla.Modules.diminish(true, 25f, 20f));
        expect("a cut: 50 from 25 gives 43.75", 43.75f, fromzero.flotilla.Modules.diminish(true, 25f, 50f));
        expect("a bonus: twice the point gives 1 + ln 2 of it", 400f * (1f + (float) Math.log(2)),
                fromzero.flotilla.Modules.diminish(false, 400f, 800f));
        float prev = 0f, prevStep = Float.MAX_VALUE;
        boolean smooth = true;
        for (int i = 1; i <= 400; i++) {
            float cut = fromzero.flotilla.Modules.diminish(true, 25f, i);
            float step = cut - prev;
            if (step <= 0f || step > prevStep + 1e-3f || cut >= 100f) smooth = false;
            prev = cut;
            prevStep = step;
        }
        expect("a cut: every percent adds a little less, never 100", true, smooth);
        prev = 0f;
        prevStep = Float.MAX_VALUE;
        smooth = true;
        for (int i = 10; i <= 4000; i += 10) {
            float bonus = fromzero.flotilla.Modules.diminish(false, 400f, i);
            float step = bonus - prev;
            if (step <= 0f || step > prevStep + 1e-2f) smooth = false;
            prev = bonus;
            prevStep = step;
        }
        expect("a bonus: every step adds a little less, and always something", true, smooth);
        // Two XL Maintenance Bays on one Ark: a Tender at level 4 (+50%), 40.5 each, 81 in all: 100 - 75^2 / 131.
        Frame a = frame("sa", "ark");
        put(a, "maintenance_xl", 0, 0, 0, 0);
        put(a, "maintenance_xl", 0, 4, 0, 0);
        fromzero.flotilla.Flotilla.Spec spec = fromzero.flotilla.Flotilla.specialization(a);
        expect("two Maintenance Bays make a Tender", "tender", spec == null ? null : spec.spec.id);
        fromzero.flotilla.Flotilla.Totals ta = fromzero.flotilla.Flotilla.totals(list(a));
        expect("the bays add up to 81%", 81f, ta.maintenanceSum);
        expect("81% after diminishing returns", 100f - 75f * 75f / 131f, ta.maintenance);
        expect("the frames' supplies are cut by that", fromzero.flotilla.Flotilla.supplies(a) * (75f * 75f / 131f / 100f),
                ta.supplies);
        // One Entertainment Deck (L): +8 stability (one module is no set).
        Frame b = frame("sb", "ark");
        put(b, "entertainment_l", 1, 0, 0, 0);
        expect("an Entertainment Deck (L) adds 8 stability", 8f, fromzero.flotilla.Flotilla.totals(list(b)).stability);
        b.modules().get(0).assigned = 2;
        expect("half its crew: half of it", 4f, fromzero.flotilla.Flotilla.totals(list(b)).stability);
        b.modules().get(0).assigned = 4;
        // Two small Salvage Bays side by side: Salvage line +15% and a Tender at level 1 (+10%) each: 10 + 10.
        Frame c = frame("sc", "ark");
        put(c, "salvage_s", 2, 0, 0, 0);
        put(c, "salvage_s", 2, 2, 0, 0);
        expect("two Salvage Bays side by side: +20% salvage", 20f, fromzero.flotilla.Flotilla.totals(list(c)).salvage);
        // One XL Fuel Mixer: 36 summed, 25 x (1 + ln 1.44) = +34.1% on the frames' engines.
        Frame d = frame("sd", "ark");
        put(d, "mixer_xl", 0, 0, 0, 0);
        fromzero.flotilla.Flotilla.Totals td = fromzero.flotilla.Flotilla.totals(list(d));
        float richer = 25f * (1f + (float) Math.log(36f / 25f));
        expect("a Fuel Mixer (XL): +34% thrust", richer, td.mixture);
        expect("the frames' thrust is that much more", fromzero.flotilla.Flotilla.thrust(d) * (1f + richer / 100f), td.thrust);
        // All four together.
        fromzero.flotilla.Flotilla.Totals all = fromzero.flotilla.Flotilla.totals(list(a, b, c, d));
        expect("fleet: stability from decks", 8f, all.stability);
        expect("fleet: salvage", 20f, all.salvage);
        expect("fleet: no fuel recycling", 0f, all.recycle);
        // Radar: one XL Radar Array alone, 520 summed: 400 x (1 + ln 1.3) = 505. Three on two frames go past the old
        // 800 limit.
        Frame e = frame("se", "ark");
        put(e, "radar_xl", 0, 0, 0, 0);
        // 1.1.0 (FZ-123): something next to it, or Clear signal lifts it.
        put(e, "small_tank", 0, 4, 0, 0);
        fromzero.flotilla.Flotilla.Totals t1 = fromzero.flotilla.Flotilla.totals(list(e));
        expect("a Radar Array (XL) sums to +520", 520f, t1.sensorSum);
        expect("a Radar Array (XL): +505 sensor range", (float) Math.round(400f * (1f + (float) Math.log(1.3))), t1.sensor);
        Frame e2 = frame("se2", "ark");
        put(e2, "radar_xl", 0, 0, 0, 0);
        put(e2, "radar_xl", 0, 4, 0, 0);
        fromzero.flotilla.Flotilla.Totals te = fromzero.flotilla.Flotilla.totals(list(e, e2));
        expect("three Radar Arrays (XL): past the old 800 limit", true, te.sensor > 800f);
        expect("three Radar Arrays (XL): less than their sum", true, te.sensor < te.sensorSum);
    }

    /** 0.11.0 (FZ-25): people use 12 : 4 : 1, shortages, production with short inputs, supplies into the fleet's cargo. */
    private static void checkStores() {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        expect("people: 12 food to 4 domestic to 1 luxury", true,
                Math.abs(mods.people.get("food") / mods.people.get("luxury_goods") - 12f) < 0.01f
                        && Math.abs(mods.people.get("domestic_goods") / mods.people.get("luxury_goods") - 4f) < 0.01f);
        expect("a second starting frame", 1, mods.startMoreFrames.size());
        expect("it is a Raft", "raft", mods.startMoreFrames.get(0)[0]);
        // 0.21.8 (the author's start loadout): the Raft's start modules all fit where the data puts them and fill it:
        // two Small Haulers, Small Stores and two Small Fuel Tanks (12 cells); the Trading Post starts in Your modules.
        Frame startRaft = frame("srd", "raft");
        @SuppressWarnings("unchecked")
        List<fromzero.flotilla.Modules.Placed> raftStart = (List<fromzero.flotilla.Modules.Placed>) mods.startMoreFrames.get(0)[1];
        for (fromzero.flotilla.Modules.Placed pl : raftStart) put(startRaft, pl.type, pl.bay, pl.x, pl.y, pl.rot);
        int used = 0;
        for (fromzero.flotilla.Module m : startRaft.modules()) used += m.type().shape.length;
        expect("the start Raft is full", Catalog.get().model("raft").grid.cells(), used);
        expect("the Trading Post starts in Your modules", List.of("trading_post"), mods.startSpare);
        // The start: the Raft holds the Trading Post and Small Stores where the data puts them.
        Frame raft = frame("sr", "raft");
        put(raft, "trading_post", 0, 0, 0, 0);
        put(raft, "small_stores", 1, 0, 0, 0);
        List<Frame> frames = list(raft);
        expect("Small Stores: 150 room", 150f, fromzero.flotilla.Stores.capacity(frames));
        expect("a crewed Trading Post sells 150 a month", 150f, fromzero.flotilla.Flotilla.totals(frames).trade);
        // People for a month: 4 units use 12 food, 4 domestic, 1 luxury.
        Map<String, Float> stock = new HashMap<>();
        stock.put("food", 100f);
        stock.put("domestic_goods", 2f);
        fromzero.flotilla.Stores.Tick t = fromzero.flotilla.Stores.run(new ArrayList<>(), 4, stock, 100f, 0f, 0f, 1f);
        expect("food used", 12f, t.used.get("food"));
        expect("food left", 88f, stock.get("food"));
        expect("domestic goods ran short by half", 0.5f, t.shortages.get("domestic_goods"));
        expect("no luxury goods: all short", 1f, t.shortages.get("luxury_goods"));
        expect("no food shortage", false, t.shortages.containsKey("food"));
        float st = fromzero.flotilla.Stores.stability(0f, t.shortages);
        expect("stability: 5 less half of 1 (domestic) less 1 (luxury)", 3.5f, st);
        // A production module: half the input, half the output; supplies to the fleet's cargo, limited by its room.
        fromzero.flotilla.Modules.Type farm = new fromzero.flotilla.Modules.Type();
        farm.id = "test_farm";
        farm.family = "hauler";
        farm.amount = 1f;
        farm.crew = 0;
        farm.uses.put("organics", 10f);
        farm.makes.put("supplies", 20f);
        farm.shape = new int[][] {{0, 0}};
        farm.w = 1;
        farm.h = 1;
        mods.types.put(farm.id, farm);
        Frame g = frame("sg", "hulk");
        fromzero.flotilla.Module m = new fromzero.flotilla.Module();
        m.id = "sg_m";
        m.type = farm.id;
        g.modules().add(m);
        Map<String, Float> s2 = new HashMap<>();
        s2.put("organics", 5f);
        fromzero.flotilla.Stores.Tick t2 = fromzero.flotilla.Stores.run(list(g), 0, s2, 100f, 1000f, 0f, 1f);
        expect("half the organics: half the supplies", 10f, t2.supplies);
        expect("organics all used", false, s2.containsKey("organics"));
        s2.put("organics", 50f);
        fromzero.flotilla.Stores.Tick t3 = fromzero.flotilla.Stores.run(list(g), 0, s2, 100f, 4f, 0f, 1f);
        expect("a full cargo hold: only what fits", 4f, t3.supplies);
        expect("and only the organics for it", 48f, s2.get("organics"));
        // 0.27.0 (FZ-111): which kinds stand still, why, and that it is only said once.
        List<String> told = new ArrayList<>();
        s2.clear();
        fromzero.flotilla.Stores.Tick t4 = fromzero.flotilla.Stores.run(list(g), 0, s2, 100f, 1000f, 0f, 1f);
        expect("no organics: stopped", "you don't have enough organics in your stores", t4.stopped.get(farm.id));
        expect("said once", List.of(farm.id), fromzero.flotilla.Stores.newlyStopped(t4, told));
        expect("not twice", List.of(), fromzero.flotilla.Stores.newlyStopped(t4, told));
        s2.put("organics", 2f);
        t4 = fromzero.flotilla.Stores.run(list(g), 0, s2, 100f, 1000f, 0f, 1f);
        expect("a trickle is no restart", 1, told.size() + fromzero.flotilla.Stores.newlyStopped(t4, told).size());
        s2.put("organics", 50f);
        t4 = fromzero.flotilla.Stores.run(list(g), 0, s2, 100f, 0f, 0f, 1f);
        expect("a full hold stops it too", "there's no room in your cargo hold", t4.stopped.get(farm.id));
        t4 = fromzero.flotilla.Stores.run(list(g), 0, s2, 100f, 1000f, 0f, 1f);
        fromzero.flotilla.Stores.newlyStopped(t4, told);
        expect("full work: news again next time", true, t4.stopped.isEmpty() && told.isEmpty());
        expect("its inputs are counted apart from the crew's", 10f, t4.inputs.get("organics"));
        mods.types.remove(farm.id);
        // 1.9.0 (FZ-138): a refinery switched over uses transplutonic ore and makes transplutonics, and nothing else.
        g.modules().clear();
        fromzero.flotilla.Module smelter = new fromzero.flotilla.Module();
        smelter.id = "sg_r";
        smelter.type = "refinery";
        smelter.assigned = mods.type("refinery").crew;
        g.modules().add(smelter);
        s2.clear();
        s2.put("ore", 40f);
        s2.put("rare_ore", 10f);
        s2.put("heavy_machinery", 4f);
        fromzero.flotilla.Stores.Tick t5 = fromzero.flotilla.Stores.run(list(g), 0, s2, 1000f, 0f, 0f, 1f);
        expect("a refinery starts on metals", "28.0 null", t5.made.get("metals") + " " + t5.made.get("rare_metals"));
        expect("and leaves transplutonic ore alone", 10f, s2.get("rare_ore"));
        smelter.alt = true;
        s2.put("ore", 40f);
        t5 = fromzero.flotilla.Stores.run(list(g), 0, s2, 1000f, 0f, 0f, 1f);
        expect("switched: transplutonics", "6.0 null", t5.made.get("rare_metals") + " " + t5.made.get("metals"));
        expect("from transplutonic ore, not ore", "false 40.0", s2.containsKey("rare_ore") + " " + s2.get("ore"));
        // One on metals works, one on transplutonics has no ore: only that one is said to have stopped.
        fromzero.flotilla.Module smelter2 = new fromzero.flotilla.Module();
        smelter2.id = "sg_r2";
        smelter2.type = "refinery";
        smelter2.assigned = smelter.assigned;
        g.modules().add(smelter2);
        s2.put("ore", 400f);
        s2.put("heavy_machinery", 8f);
        t5 = fromzero.flotilla.Stores.run(list(g), 0, s2, 1000f, 0f, 0f, 1f);
        expect("one of two kinds stopped", 1, t5.stopped.size());
        String kind = t5.stopped.keySet().iterator().next();
        expect("the one that makes transplutonics", "[rare_metals]", fromzero.flotilla.Stores.makes(kind).keySet().toString());
        expect("its message", true, fromzero.flotilla.Stores.stopLine(kind, "x").startsWith("Your Refinery (S) stopped because"));
        for (String id : new String[] {"refinery", "large_refinery"}) {
            fromzero.flotilla.Modules.Type r = mods.type(id);
            float metal = r.makes.get("metals") * 30f - r.uses.get("ore") * 10f;
            float rare = r.altMakes.get("rare_metals") * 200f - r.altUses.get("rare_ore") * 75f;
            expect(id + " earns about the same either way", true, Math.abs(rare / metal - 1f) < 0.05f);
        }
        List<String> line = new ArrayList<>(Arrays.asList("a", "b", "c", "d"));
        fromzero.flotilla.Workshop.moveUp(line, "c", false);
        expect("one place up", Arrays.asList("a", "c", "b", "d"), line);
        fromzero.flotilla.Workshop.moveUp(line, "d", true);
        expect("to the top", Arrays.asList("d", "a", "c", "b"), line);
        checkTakeOver();
        checkProduction();
        checkGathered();
    }

    /** 1.13.0 (FZ-145): mined goods leave room for food, and what is above a maximum goes to the cargo hold. */
    private static void checkGathered() {
        Map<String, Float> min = new HashMap<>();
        min.put("food", 24f);
        min.put("domestic_goods", 8f);
        Map<String, Float> none = new HashMap<>();
        java.util.function.Function<String, Float> max = id -> none.getOrDefault(id, -1f);
        Map<String, Float> mined = new java.util.LinkedHashMap<>();
        mined.put("ore", 300f);
        mined.put("rare_ore", 50f);
        // No maximum: the stores fill up to what food and domestic goods need.
        Map<String, Float> stock = new HashMap<>(Map.of("food", 4f));
        fromzero.flotilla.Stores.Gathered g = fromzero.flotilla.Stores.gather(mined, stock, min, max, 146f, 500f);
        expect("28 units of room stay free", 118f, g.stores.get("ore"));
        expect("nothing goes to the cargo without a maximum", true, g.cargo.isEmpty());
        expect("no room for the rest", false, g.all().containsKey("rare_ore"));
        // A good's own minimum doesn't keep it out.
        g = fromzero.flotilla.Stores.gather(Map.of("food", 30f), new HashMap<>(), min, max, 30f, 0f);
        expect("food may use the room kept for food", 22f, g.stores.get("food"));
        // Maximums: the stores take ore up to 100, the cargo hold the rest.
        none.put("ore", 100f);
        none.put("rare_ore", 0f);
        stock = new HashMap<>(Map.of("food", 24f, "domestic_goods", 8f, "ore", 60f));
        g = fromzero.flotilla.Stores.gather(mined, stock, min, max, 58f, 500f);
        expect("ore up to its maximum", 40f, g.stores.get("ore"));
        expect("the rest to the cargo hold", 260f, g.cargo.get("ore"));
        expect("a maximum of 0 sends all of it", 50f, g.cargo.get("rare_ore"));
        expect("none of it in the stores", false, stock.containsKey("rare_ore"));
        // A hold with little room: the stores take what is left over, as far as they can.
        stock = new HashMap<>(Map.of("food", 24f, "domestic_goods", 8f, "ore", 60f));
        g = fromzero.flotilla.Stores.gather(mined, stock, min, max, 58f, 20.7f);
        expect("20 units fit in the hold", 20f, g.cargo.get("ore"));
        expect("and 58 in the stores", 58f, g.stores.get("ore"));
        expect("all of the ore counts once", 78f, g.all().get("ore"));
        // Each day: what is above a maximum leaves the stores.
        stock = new HashMap<>(Map.of("ore", 152.875f, "rare_ore", 26.75f));
        none.remove("rare_ore");
        Map<String, Float> moved = fromzero.flotilla.Stores.spill(stock, max, 500f);
        expect("52 ore to the cargo hold", "{ore=52.0}", moved.toString());
        expect("and out of the stores", 100.875f, stock.get("ore"));
        expect("once", true, fromzero.flotilla.Stores.spill(stock, max, 500f).isEmpty());
        stock.put("ore", 150f);
        expect("a hold that is nearly full waits", true, fromzero.flotilla.Stores.spill(stock, max, 9f).isEmpty());
        expect("one with room for some takes that", "{ore=30.0}", fromzero.flotilla.Stores.spill(stock, max, 30.5f).toString());
        stock.put("ore", 105f);
        expect("5 units fit in 9", "{ore=5.0}", fromzero.flotilla.Stores.spill(stock, max, 9f).toString());
        expect("a list", "1 ore, 2 metals and 3 food", listed("ore", 1f, "metals", 2f, "food", 3f));
    }

    private static String listed(Object... goods) {
        Map<String, Float> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < goods.length; i += 2) m.put((String) goods[i], (Float) goods[i + 1]);
        return fromzero.flotilla.Extraction.list(m);
    }

    /** 0.27.0 (FZ-111): a new frame takes over the modules of the one it replaces, Quarters first. */
    private static void checkTakeOver() {
        Frame old = frame("to", "raft");
        put(old, "small_stores", 1, 0, 0, 0);
        fromzero.flotilla.Module q = put(old, "small_quarters", 0, 0, 0, 0);
        q.months = 3;
        Frame big = frame("tb", "hulk");
        expect("everything fits a bigger frame", 0, fromzero.yard.Yards.takeOver(old, big));
        expect("two modules moved", 2, big.modules().size());
        expect("Quarters went first", "small_quarters", big.modules().get(0).type);
        expect("a module that moved starts growing again", 0, q.months);
        expect("nothing overlaps", true, fromzero.flotilla.Grid.valid(big));
        Frame small = frame("ts", "raft");
        int n = big.modules().size();
        for (int[] at; (at = fromzero.flotilla.Grid.firstFit(big, fromzero.flotilla.Modules.get().type("small_hauler"))) != null;) {
            put(big, "small_hauler", at[0], at[1], at[2], at[3]);
            n++;
        }
        int left = fromzero.yard.Yards.takeOver(big, small);
        expect("what doesn't fit a smaller one stays behind", n, left + small.modules().size());
        expect("some of it did", true, left > 0 && !small.modules().isEmpty() && fromzero.flotilla.Grid.valid(small));
    }

    /** 0.12.0: the production modules (FZ-29), AI cores in them (FZ-67), stability's work share and mutinies (FZ-27). */
    private static void checkProduction() {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        // One production module a frame: two would make it a Works frame (+10%).
        Frame raftA = frame("pr", "raft");
        put(raftA, "hydroponics", 0, 0, 0, 0);
        Frame raftB = frame("pq", "raft");
        put(raftB, "refinery", 1, 0, 0, 0);
        fromzero.flotilla.Module hydro = raftA.modules().get(0);
        fromzero.flotilla.Module ref = raftB.modules().get(0);
        Frame works = frame("pw", "raft");
        put(works, "hydroponics", 0, 0, 0, 0);
        put(works, "refinery", 1, 0, 0, 0);
        Map<String, Float> ws = new HashMap<>();
        fromzero.flotilla.Stores.Tick wt = fromzero.flotilla.Stores.run(list(works), 0, ws, 500f, 0f, 0f, 1f);
        expect("two production modules on a frame: Works +10% food", 22f, wt.made.get("food"));
        List<Frame> raft = list(raftA, raftB);
        expect("hydroponics crewed", 1, hydro.assigned);
        expect("refinery crewed", 1, ref.assigned);
        Map<String, Float> stock = new HashMap<>();
        stock.put("ore", 100f);
        stock.put("heavy_machinery", 4f);
        fromzero.flotilla.Stores.Tick t = fromzero.flotilla.Stores.run(raft, 0, stock, 500f, 0f, 0f, 1f);
        expect("hydroponics: 20 food a month", 20f, t.made.get("food"));
        expect("refinery: 28 metals from 40 ore", 28f, t.made.get("metals"));
        expect("refinery used 40 ore", 40f, t.used.get("ore"));
        expect("heavy machinery is not used up", 4f, stock.get("heavy_machinery"));
        // Without its heavy machinery a refinery stops.
        stock.put("ore", 100f);
        stock.remove("heavy_machinery");
        t = fromzero.flotilla.Stores.run(raft, 0, stock, 500f, 0f, 0f, 1f);
        expect("no heavy machinery: no metals", false, t.made.containsKey("metals"));
        stock.put("heavy_machinery", 4f);
        // Stability's share: 0 is 75%, 5 is 100%, 10 is 125%.
        expect("stability 5: full work", 1f, fromzero.flotilla.Stores.work(5f));
        expect("stability 0: 75%", 0.75f, fromzero.flotilla.Stores.work(0f));
        expect("stability 10: 125%", 1.25f, fromzero.flotilla.Stores.work(10f));
        stock.put("ore", 100f);
        t = fromzero.flotilla.Stores.run(raft, 0, stock, 500f, 0f, 0f, 1f, 0.75f);
        expect("at stability 0 the refinery makes 21 metals", 21f, t.made.get("metals"));
        expect("and uses 30 ore", 30f, t.used.get("ore"));
        // AI cores.
        expect("four cores in the file", 4, mods.cores.size());
        ref.core = "gamma_core";
        stock.put("ore", 100f);
        t = fromzero.flotilla.Stores.run(raft, 0, stock, 500f, 0f, 0f, 1f);
        expect("gamma: 15% less ore", 34f, t.used.get("ore"));
        expect("gamma: the same metals", 28f, t.made.get("metals"));
        ref.core = "alpha_core";
        stock.put("ore", 100f);
        t = fromzero.flotilla.Stores.run(raft, 0, stock, 500f, 0f, 0f, 1f);
        expect("alpha: 40% less ore", 24f, t.used.get("ore"));
        expect("alpha: 10% more metals", 30.8f, t.made.get("metals"));
        ref.core = "omega_core";
        stock.put("ore", 100f);
        t = fromzero.flotilla.Stores.run(raft, 0, stock, 500f, 0f, 0f, 1f);
        expect("omega: half the ore", 20f, t.used.get("ore"));
        expect("omega: 15% more metals", 32.2f, t.made.get("metals"));
        expect("core text: gamma", "uses 15% less goods", fromzero.flotilla.Cores.effectText(mods.type("refinery"), "gamma_core"));
        expect("core text: alpha", "uses 40% less goods, makes 10% more",
                fromzero.flotilla.Cores.effectText(mods.type("refinery"), "alpha_core"));
        expect("core text: omega", "uses half the goods, makes 15% more",
                fromzero.flotilla.Cores.effectText(mods.type("refinery"), "omega_core"));
        expect("core text: a lab", "+100% research, up to +8 a day", fromzero.flotilla.Cores.effectText(mods.type("small_lab"), "alpha_core"));
        expect("labs and production take cores", true, mods.takesCore(mods.type("small_lab"))
                && mods.takesCore(mods.type("supply_forge")) && !mods.takesCore(mods.type("small_hauler")));
        // A lab's research with each core (1.4.0, FZ-126: +25%, +50%, +100%, +500%, at most +1, +3, +8, +20 a day).
        Frame labs = frame("pl", "crate");
        put(labs, "small_lab", 1, 0, 0, 0);
        float plain = fromzero.research.Research.pointsPerDay(list(labs), 1f);
        expect("a small lab without a core: 3 a day", 3f, plain);
        fromzero.flotilla.Module one = labs.modules().get(0);
        String[] ids = {"gamma_core", "beta_core", "alpha_core", "omega_core"};
        float[] times = {1.25f, 1.5f, 2f, 6f};
        float[] most = {1f, 3f, 8f, 20f};
        for (int i = 0; i < ids.length; i++) {
            one.core = ids[i];
            expect("a small lab with a " + ids[i], plain * times[i], fromzero.research.Research.pointsPerDay(list(labs), 1f));
            expect("the most a " + ids[i] + " adds", most[i], fromzero.flotilla.Flotilla.coreResearch(labs, one, 22f));
        }
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("labs take every core without research", 4, fromzero.flotilla.Cores.allowed(one).size());
        expect("production modules need the research", 0, fromzero.flotilla.Cores.allowed(ref).size());
        // They burn out after 90 days of research, and only a lab at work uses its core up.
        expect("a new core can be taken back", false, fromzero.flotilla.Cores.used(one));
        for (int i = 0; i < 89; i++) fromzero.flotilla.Cores.burn(list(labs));
        expect("day 89: still there", "omega_core", one.core);
        expect("day 89: one day left", 1, fromzero.flotilla.Cores.daysLeft(one));
        expect("day 89: it can't be taken back", true, fromzero.flotilla.Cores.used(one));
        expect("day 90: one core burned out", 1, fromzero.flotilla.Cores.burn(list(labs)).size());
        expect("day 90: gone", null, one.core);
        expect("one message for each kind of core that burned out", 2, fromzero.flotilla.Cores.burnedTexts(
                list("alpha_core", "gamma_core", "alpha_core")).size());
        expect("day 90: plain research again", plain, fromzero.research.Research.pointsPerDay(list(labs), 1f));
        one.core = "gamma_core";
        expect("the next core starts fresh", 90, fromzero.flotilla.Cores.daysLeft(one));
        int crew = one.assigned;
        one.assigned = 0;
        fromzero.flotilla.Cores.burn(list(labs));
        expect("a lab with no crew keeps its core as it is", 0, one.coreDays);
        one.assigned = crew;
        fromzero.flotilla.Cores.burn(raft);
        expect("cores in production modules don't burn out", 0, ref.coreDays);
        ref.core = null;
        // 0.27.0 (FZ-110): the production research, colony items, and both on two refineries side by side.
        stock.put("ore", 1000f);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_shifts"));
        t = fromzero.flotilla.Stores.run(raft, 0, stock, 5000f, 0f, 0f, 1f);
        expect("Two shifts: 15% more metals", 32.2f, t.made.get("metals"));
        expect("Two shifts: from 15% more ore", 46f, t.used.get("ore"));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_loops"));
        t = fromzero.flotilla.Stores.run(raft, 0, stock, 5000f, 0f, 0f, 1f);
        expect("Closed loops: the same metals", 28f, t.made.get("metals"));
        expect("Closed loops: from 20% less ore", 32f, t.used.get("ore"));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_fractal"));
        t = fromzero.flotilla.Stores.run(raft, 0, stock, 5000f, 0f, 0f, 1f);
        expect("Fractal works: twice the metals", 56f, t.made.get("metals"));
        expect("Fractal works: with the same heavy machinery", 4f, stock.get("heavy_machinery"));
        Frame line = frame("pn", "hulk");
        for (int i = 0; i < 3; i++) put(line, "refinery", 0, 0, i * 2, 0);
        // 0.27.2 (FZ-110): one module of the whole fleet, the biggest; of two as big, one that works.
        Frame two = frame("pq", "hulk");
        put(two, "refinery", 0, 0, 0, 0);
        put(two, "large_refinery", 0, 0, 2, 0);
        expect("Fractal works: the biggest", two.modules().get(1), fromzero.research.Perks.fractal(list(line, two)));
        Frame more = frame("pr", "hulk");
        put(more, "large_refinery", 0, 0, 2, 0);
        expect("Fractal works: one for the whole fleet", two.modules().get(1),
                fromzero.research.Perks.fractal(list(line, two, more)));
        two.modules().get(1).assigned = 0;
        expect("Fractal works: of two as big, the one that works", more.modules().get(0),
                fromzero.research.Perks.fractal(list(line, two, more)));
        expect("three refineries: Works 1", "Works 1", fromzero.flotilla.Flotilla.specialization(line).spec.name + " "
                + fromzero.flotilla.Flotilla.specialization(line).level);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_lines"));
        expect("Fractal works: none without the node", true, fromzero.research.Perks.fractal(list(two)) == null);
        expect("Production lines: 1% for each of the two others", 0.02f,
                fromzero.research.Perks.works(line, line.modules().get(0)));
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_replicators"));
        expect("Replicator works: two levels higher", 3, fromzero.flotilla.Flotilla.specialization(line).level);
        fromzero.research.Research.testDone = new ArrayList<>(Arrays.asList("m_hands"));
        expect("Substrate hands: a Supply Forge (L) needs 2 of 4", 2, fromzero.research.Perks.crewNeeded(mods.type("large_forge")));
        expect("Substrate hands: a lab needs its whole crew", mods.type("large_lab").crew,
                fromzero.research.Perks.crewNeeded(mods.type("large_lab")));
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("a Refinery takes one kind of colony item", 1, fromzero.flotilla.ColonyItems.choices(mods.type("refinery")).size());
        expect("a hauler takes none", false, fromzero.flotilla.ColonyItems.takes(mods.type("small_hauler")));
        // 1.6.0 (FZ-131, the author: "i have no idea what this means"): each item, its modules and its number.
        expect("which modules an item is for", "Hydroponics and Organics Farm +50%: Soil Nanites",
                fromzero.flotilla.ColonyItems.line(mods.colonyItem("soil_nanites"), "Soil Nanites"));
        line.modules().get(0).item = "catalytic_core";
        expect("a Catalytic Core works in every refinery on the frame", 1.5f,
                fromzero.flotilla.Flotilla.coreMakes(line, line.modules().get(2)));
        line.modules().get(1).item = "catalytic_core";
        expect("a second one adds nothing", 1.5f, fromzero.flotilla.Flotilla.coreMakes(line, line.modules().get(2)));
        expect("and nothing on another frame", 1f, fromzero.flotilla.Flotilla.coreMakes(raftB, ref));
        // Supplies and fuel go to the fleet, within its room.
        Frame forge = frame("pf", "crate");
        put(forge, "supply_forge", 1, 0, 0, 0);
        Map<String, Float> s3 = new HashMap<>();
        s3.put("metals", 100f);
        s3.put("heavy_machinery", 10f);
        t = fromzero.flotilla.Stores.run(list(forge), 0, s3, 500f, 1000f, 0f, 1f);
        expect("supply forge: 16 supplies for 24 metals", 16f, t.supplies);
        expect("supply forge used 24 metals", 24f, t.used.get("metals"));
        // 0.27.2 (FZ-110): the fleet runs so many cells of production; with more they all slow down.
        expect("a Supply Forge (M) is 6 cells of production", 6, fromzero.flotilla.Stores.productionCells(list(forge)));
        expect("180 cells run at full speed", 1f, fromzero.flotilla.Stores.running(180));
        expect("twice as many at half", 0.5f, fromzero.flotilla.Stores.running(360));
        float cells = mods.productionCells;
        mods.productionCells = 3f;
        s3.put("metals", 100f);
        t = fromzero.flotilla.Stores.run(list(forge), 0, s3, 500f, 1000f, 0f, 1f);
        mods.productionCells = cells;
        expect("half the supplies", 8f, t.supplies);
        expect("for half the metals", 12f, t.used.get("metals"));
        forge.modules().get(0).assigned = 0;
        expect("without crew it does not count", 0, fromzero.flotilla.Stores.productionCells(list(forge)));
        // Mutinies.
        expect("no mutiny above 0", 0f, fromzero.flotilla.Mutiny.chance(0));
        expect("day 1 at 0: 2%", 0.02f, fromzero.flotilla.Mutiny.chance(1));
        expect("day 10 at 0: 20%", 0.2f, fromzero.flotilla.Mutiny.chance(10));
        expect("never above 60%", 0.6f, fromzero.flotilla.Mutiny.chance(100));
        expect("a mutiny kills at least one unit", 1, fromzero.flotilla.Mutiny.crewLost(4, 0.1f));
        expect("a quarter of 20", 5, fromzero.flotilla.Mutiny.crewLost(20, 0.25f));
        java.util.Random r = new java.util.Random(7);
        int wrecks = 0;
        for (int i = 0; i < 400; i++) if (fromzero.flotilla.Mutiny.roll(r, 10, list(raftA, forge), 10).wrecked != null) wrecks++;
        expect("before 30 days no frame is wrecked", 0, wrecks);
        for (int i = 0; i < 400; i++) if (fromzero.flotilla.Mutiny.roll(r, 10, list(raftA, forge), 40).wrecked != null) wrecks++;
        expect("after 30 days about a quarter of mutinies wreck a frame", true, wrecks > 60 && wrecks < 140);
    }

    private static List<Frame> list(Frame... frames) {
        return new ArrayList<>(Arrays.asList(frames));
    }

    private static void checkModules() throws Exception {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.parse(json(fromzero.flotilla.Modules.PATH),
                Catalog.get().models.keySet());
        fromzero.flotilla.Modules.set(mods);
        // 0.10.0: two labs and the Medium Fabricator.
        // 0.11.0: Small Stores and the Trading Post (a trader's crew).
        // 0.12.0: five production modules.
        // 0.16.0 (FZ-72): ten large modules; 0.16.1 (FZ-74): six XL ones; 0.17.0: Organics Farm, Mining Rig, two suction.
        // 0.18.0 (FZ-82): four Nanoforges, all crewed.
        // 0.20.0 (FZ-84, FZ-34): 4 Entertainment Decks and 18 fleet support modules, all crewed.
        // 0.26.0 (FZ-104, FZ-107, FZ-108): the Drug Lab, the Colonial Research Lab Module and fourteen rare ones.
        expect("eighty-one modules", 81, mods.types.size());
        expect("fourteen unique modules", 14, (int) mods.allTypes().stream().filter(x -> x.rare).count());
        expect("fabricators, labs, the Trading Post, production, mining, suction, Nanoforges, entertainment and fleet"
                + " support modules need crew", 54,
                (int) mods.allTypes().stream().filter(x -> x.crew > 0).count());
        // 0.17.0 (FZ-32, FZ-75): what a visit gives.
        fromzero.flotilla.Modules.Extract ex = mods.extract;
        expect("a rich planet with sparse rare ore: 100 ore", 100f, fromzero.flotilla.Extraction.planetMining(ex,
                Arrays.asList("ore_rich", "rare_ore_sparse", "hot")).get("ore"));
        expect("a rich planet with sparse rare ore: 8 rare ore", 8f, fromzero.flotilla.Extraction.planetMining(ex,
                Arrays.asList("ore_rich", "rare_ore_sparse", "hot")).get("rare_ore"));
        expect("richer planets give more ore", true, ex.ore.get("ore_ultrarich") > ex.ore.get("ore_rich")
                && ex.ore.get("ore_rich") > ex.ore.get("ore_abundant") && ex.ore.get("ore_abundant") > ex.ore.get("ore_moderate")
                && ex.ore.get("ore_moderate") > ex.ore.get("ore_sparse"));
        expect("richer planets give more rare ore", true, ex.rareOre.get("rare_ore_ultrarich") > ex.rareOre.get("rare_ore_rich")
                && ex.rareOre.get("rare_ore_rich") > ex.rareOre.get("rare_ore_sparse"));
        expect("a barren planet gives nothing", true,
                fromzero.flotilla.Extraction.planetMining(ex, Arrays.asList("no_atmosphere")).isEmpty());
        expect("a gas giant with plentiful volatiles", 50f,
                fromzero.flotilla.Extraction.gasGiantSuction(ex, Arrays.asList("volatiles_plentiful")).get("volatiles"));
        expect("a gas giant without a volatiles condition still gives a little", 5f,
                fromzero.flotilla.Extraction.gasGiantSuction(ex, Arrays.asList("dense_atmosphere")).get("volatiles"));
        // 0.27.2 (FZ-110): a visit gives the whole fleet only so much.
        Map<String, Float> giant = fromzero.flotilla.Extraction.gasGiantSuction(ex, Arrays.asList("volatiles_plentiful"));
        expect("one device at half its strength takes 25", 25f,
                fromzero.flotilla.Extraction.visit(ex, giant, 0.5f).get("volatiles"));
        expect("seventy take 50", 50f, fromzero.flotilla.Extraction.visit(ex, giant, 70f).get("volatiles"));
        Map<String, Float> rich = fromzero.flotilla.Extraction.visit(ex, fromzero.flotilla.Extraction.planetMining(ex,
                Arrays.asList("ore_rich", "rare_ore_sparse")), 10f);
        expect("ten bays take 600 ore of 1,000", 600f, rich.get("ore"));
        expect("and all 80 rare ore", 80f, rich.get("rare_ore"));
        expect("asteroid belts give ore and rare ore", true, ex.belt.get("ore") > 0f && ex.belt.get("rare_ore") > 0f);
        expect("the Omega suction device takes twice as much and works clouds", "2.0 true",
                mods.type("omega_suction").yield + " " + mods.type("omega_suction").clouds);
        expect("the plain suction device does not work clouds", false, mods.type("suction_device").clouds);
        expect("the Organics Farm grows organics from nothing", "14.0 0",
                mods.type("organics_farm").makes.get("organics") + " " + mods.type("organics_farm").uses.size());
        // 0.17.0 (FZ-80): AI cores in storage modules: Beta +25%, Omega +200 then twice.
        expect("haulers, fuel tanks and stores are storage", "true true true false", mods.isStorage(mods.type("small_hauler"))
                + " " + mods.isStorage(mods.type("small_tank")) + " " + mods.isStorage(mods.type("small_stores")) + " "
                + mods.isStorage(mods.type("small_lab")));
        expect("the Gamma core does nothing in storage", 0f, mods.core("gamma_core").storage);
        fromzero.research.Research.testDone = new ArrayList<>();
        Frame hold = frame("hold", "crate");
        put(hold, "small_hauler", 1, 0, 0, 0);
        fromzero.flotilla.Module hauler = hold.modules().get(0);
        float plain = fromzero.flotilla.Flotilla.effect(hold, hauler, list(hold));
        hauler.core = "beta_core";
        expect("a Beta core: +25% cargo", plain * 1.25f, fromzero.flotilla.Flotilla.effect(hold, hauler, list(hold)));
        fromzero.flotilla.Modules.Core omega = mods.core("omega_core");
        if (omega != null) {
            hauler.core = "omega_core";
            expect("an Omega core: +200, then twice", (plain + 200f) * 2f, fromzero.flotilla.Flotilla.effect(hold, hauler, list(hold)));
        }
        hauler.core = null;
        expect("xl is the fourth size", 3, fromzero.flotilla.Modules.sizeRank("xl"));
        expect("an unknown size has no rank", -1, fromzero.flotilla.Modules.sizeRank("huge"));
        expect("xl is written XL", "XL", fromzero.flotilla.Modules.sizeName("xl"));
        expect("large is written L", "L", fromzero.flotilla.Modules.sizeName("large"));
        // Each fabricator builds its sizes and the fabricator one size up: the first Medium Fabricator can be built.
        String[][] chain = {
                {"small_fabricator", "medium_fabricator", "true"}, {"small_fabricator", "medium_hauler", "false"},
                {"small_fabricator", "large_fabricator", "false"}, {"medium_fabricator", "large_fabricator", "true"},
                {"medium_fabricator", "large_hauler", "false"}, {"large_fabricator", "large_hauler", "true"},
                {"large_fabricator", "small_tank", "true"}, {"large_fabricator", "large_forge", "true"},
                {"large_fabricator", "xl_fabricator", "true"}, {"large_fabricator", "xl_hauler", "false"},
                {"medium_fabricator", "xl_fabricator", "false"}, {"xl_fabricator", "xl_hauler", "true"},
                {"xl_fabricator", "xl_lab", "true"}, {"xl_fabricator", "small_tank", "true"}};
        for (String[] c : chain) {
            expect(c[0] + " builds " + c[1] + ": " + c[2], Boolean.parseBoolean(c[2]),
                    fromzero.flotilla.Modules.fabricatorBuilds(mods.type(c[0]), mods.type(c[1])));
        }
        expect("small fabricator line", "Builds S modules and the Module Fab (M)",
                mods.buildsLine(mods.type("small_fabricator")));
        expect("medium fabricator line", "Builds S and M modules and the Module Fab (L)",
                mods.buildsLine(mods.type("medium_fabricator")));
        expect("large fabricator line", "Builds S, M and L modules and the Module Fab (XL)",
                mods.buildsLine(mods.type("large_fabricator")));
        expect("XL fabricator line", "Builds modules of every size", mods.buildsLine(mods.type("xl_fabricator")));
        // Every module fits in some bay of some frame, turned if need be.
        for (fromzero.flotilla.Modules.Type t : mods.allTypes()) {
            boolean fits = false;
            for (Catalog.Model model : Catalog.get().allModels()) {
                for (fromzero.frames.Layout.Bay b : model.grid.bays) {
                    for (int rot = 0; rot < 2; rot++) {
                        if (t.width(rot) <= b.cols && t.height(rot) <= b.rows) fits = true;
                    }
                }
            }
            expect(t.id + " fits on some frame", true, fits);
        }
        // Bigger modules give more per cell than the size below them.
        String[][] perCell = {{"medium_hauler", "large_hauler", "xl_hauler"}, {"medium_tank", "large_tank", "xl_tank"},
                {"medium_berthing", "large_berthing", "xl_berthing"}, {"medium_quarters", "large_quarters", "xl_quarters"},
                {"medium_lab", "large_lab", "xl_lab"},
                // 0.20.0 (FZ-84, FZ-34).
                {"entertainment_s", "entertainment_m", "entertainment_l", "entertainment_xl"},
                {"radar_s", "radar_m", "radar_l", "radar_xl"}, {"maintenance_s", "maintenance_m", "maintenance_l", "maintenance_xl"},
                {"recycler_s", "recycler_m", "recycler_l", "recycler_xl"}, {"salvage_s", "salvage_m", "salvage_l", "salvage_xl"},
                {"mixer_m", "mixer_xl"}};
        // Large production modules make more per cell than the small ones.
        expect("Large Refinery makes more metals per cell", true, mods.type("large_refinery").makes.get("metals")
                / mods.type("large_refinery").size() > mods.type("refinery").makes.get("metals") / mods.type("refinery").size());
        expect("Large Hydroponics makes more food per cell", true, mods.type("large_hydroponics").makes.get("food")
                / mods.type("large_hydroponics").size() > mods.type("hydroponics").makes.get("food")
                / mods.type("hydroponics").size());
        for (String[] row : perCell) {
            for (int i = 1; i < row.length; i++) {
                fromzero.flotilla.Modules.Type a = mods.type(row[i - 1]);
                fromzero.flotilla.Modules.Type b = mods.type(row[i]);
                expect(b.id + " gives more per cell than " + a.id, true, b.amount / b.size() > a.amount / a.size());
            }
        }
        expect("the small fabricator builds small modules", "small", mods.type("small_fabricator").builds);
        expect("small quarters are 1x2 for 2 crew", "1x2:2",
                mods.type("small_quarters").w + "x" + mods.type("small_quarters").h + ":"
                        + (int) mods.type("small_quarters").amount);
        JSONObject graphics = json("data/config/settings.json").getJSONObject("graphics").getJSONObject("fz_modules");
        for (fromzero.flotilla.Modules.Type t : mods.allTypes()) {
            expect("module art key " + t.art + " is in settings.json", true, graphics.has(t.art));
        }
        // Shapes: every one different within its category (0.11.0: the small holds of a Raft leave no new shapes for
        // the Trading Post and Small Stores, so the rule is per category), and turning works.
        Set<String> shapes = new HashSet<>();
        for (fromzero.flotilla.Modules.Type t : mods.allTypes()) {
            StringBuilder sb = new StringBuilder(mods.categoryOf(t) + ":");
            for (int[] p : sorted(t.cells(0))) sb.append(p[0]).append(',').append(p[1]).append(';');
            expect("shape of " + t.id + " is unique in its category", true, shapes.add(sb.toString()));
            expect(t.id + " turned four times is itself", key(t.cells(0)), key(t.cells(4)));
            // Every shape is its own mirror image: no mirror button is needed.
            expect(t.id + " mirrored is one of its turns", true, mirrorIsTurn(t));
        }
        fromzero.flotilla.Modules.Type corner = mods.type("small_hauler");
        expect("corner turned once", "0,0;1,0;1,1;", key(corner.cells(1)));
        expect("U turned once is 2 wide", 2, mods.type("medium_berthing").width(1));

        // The starting frame: its modules fit where modules.json puts them, the crew fills the fabricator.
        Frame start = frame("start", mods.startFrame);
        for (fromzero.flotilla.Modules.Placed pl : mods.startModules) put(start, pl.type, pl.bay, pl.x, pl.y, pl.rot);
        for (fromzero.flotilla.Module m : start.modules()) m.assigned = 0;
        expect("start crew placed in the fabricator", 3, fromzero.flotilla.Flotilla.fill(mods.startEmbarked, list(start)));
        expect("start grid valid", true, fromzero.flotilla.Grid.valid(start));
        fromzero.flotilla.Flotilla.Totals t = fromzero.flotilla.Flotilla.totals(list(start));
        expect("starting frame houses the starting crew", true, t.housing >= mods.startEmbarked);
        // 0.21.8: frames house nobody by themselves; the small quarters 2 and 1 more for touching the berthing (Living decks).
        expect("small quarters 2 plus 1", 3, t.housing);
        expect("start cargo", 100f, t.cargo);
        expect("start fuel", 60f, t.fuel);
        // The berthing touches the quarters: 50 + 15% (Living decks), rounded.
        expect("start crew space with Living decks", 58f, t.crew);
        // The Crate weighs 20 x 1.3 at F, its modules 32.
        // 0.9.2: weights x10; the Crate's D engines push 544, so the start fleet is at its slowest ship's burn.
        expect("start weight", 580f, t.weight);
        // 0.17.0 (FZ-81): weaker engines; the starting Crate alone is one burn under base.
        expect("start fuel use", 58f * 0.025f * 1.3f, t.fuelUse);
        // 0.19.2 (FZ-93): the Crate's tier 1 profile 60 at stealth F; its cargo adds none.
        expect("start profile", 60f * 1.5f, fromzero.flotilla.Flotilla.sum(
                fromzero.flotilla.Flotilla.profiles(list(start))));
        expect("start supplies: the frame's own", 3f * 0.87f, t.supplies);
        expect("start crew needed", 3, t.needed);
        expect("the start is not specialized", true, fromzero.flotilla.Flotilla.specialization(start) == null);
        fromzero.flotilla.Module quarters = start.modules().get(3);
        expect("the quarters' partner is the berthing it touches", 1,
                fromzero.flotilla.Flotilla.partners(start, quarters).size());

        // What fits: inside one bay, nothing under it.
        Frame crate = frame("crate", "crate");
        expect("a 1x4 tank does not stand up in a 3-row hold", false,
                fromzero.flotilla.Grid.fits(crate, mods.type("medium_tank"), 1, 0, 0, 0, null));
        expect("turned, it lies down", true,
                fromzero.flotilla.Grid.fits(crate, mods.type("medium_tank"), 1, 0, 0, 1, null));
        put(crate, "medium_tank", 1, 0, 0, 1);
        expect("not on top of another", false, fromzero.flotilla.Grid.fits(crate, mods.type("small_tank"), 1, 0, 0, 0, null));
        expect("not over the edge", false, fromzero.flotilla.Grid.fits(crate, mods.type("small_tank"), 1, 4, 0, 0, null));
        expect("in the cell behind the cockpit", true,
                fromzero.flotilla.Grid.fits(crate, mods.type("small_tank"), 0, 0, 0, 0, null));
        expect("nothing bigger fits behind the cockpit", false,
                fromzero.flotilla.Grid.fits(crate, mods.type("small_quarters"), 0, 0, 0, 0, null));
        // 0.5.0: a drop over modules is allowed inside the bay; what is under it is listed.
        expect("the tank is under a small tank dropped on it", 1,
                fromzero.flotilla.Grid.under(crate, mods.type("small_tank"), 1, 0, 0, 0, null).size());
        expect("inside the bay", true, fromzero.flotilla.Grid.inBay(crate, mods.type("small_tank"), 1, 0, 0, 0));
        expect("outside the bay", false, fromzero.flotilla.Grid.inBay(crate, mods.type("small_tank"), 1, 4, 0, 0));
        Frame hulk = frame("hulk", "hulk");
        for (fromzero.flotilla.Modules.Type type : mods.allTypes()) {
            expect(type.id + " fits a Hulk somewhere", true, fromzero.flotilla.Grid.firstFit(hulk, type) != null);
        }

        // Strength follows the crew: a fabricator with 1 of 3; modules without crew work fully.
        Frame half = frame("half", "hulk");
        put(half, "small_fabricator", 0, 0, 0, 0).assigned = 1;
        expect("a third of the crew, a third of the strength", 1f / 3f,
                fromzero.flotilla.Flotilla.strength(half.modules().get(0)));
        put(half, "medium_hauler", 0, 3, 0, 0).assigned = 0;
        expect("a hauler needs no crew", 1f, fromzero.flotilla.Flotilla.strength(half.modules().get(1)));
        expect("medium hauler", 350f, fromzero.flotilla.Flotilla.totals(list(half)).cargo);
        // 0.8.0 (FZ-55) set bonuses: two small haulers alone on a frame make a Freighter, level 1, +10%.
        Frame ded = frame("ded", "barge");
        put(ded, "small_hauler", 0, 0, 0, 0);
        put(ded, "small_hauler", 1, 0, 0, 0);
        expect("a Freighter", "freighter", fromzero.flotilla.Flotilla.specialization(ded).spec.id);
        expect("small modules: level 1", 1, fromzero.flotilla.Flotilla.specialization(ded).level);
        expect("freighter 1: +10%", 220f, fromzero.flotilla.Flotilla.totals(list(ded)).cargo);
        Frame tanker = frame("tanker", "barge");
        put(tanker, "small_tank", 0, 0, 0, 0);
        put(tanker, "small_tank", 1, 0, 0, 0);
        expect("tanker 1: +10%", 132f, fromzero.flotilla.Flotilla.totals(list(tanker)).fuel);
        // A medium module of the kind lifts the level: a medium tank and a small one, level 2, +20% on both.
        Frame big = frame("big", "hulk");
        put(big, "medium_tank", 0, 0, 0, 0);
        put(big, "small_tank", 0, 2, 0, 0);
        expect("a medium module: level 2", 2, fromzero.flotilla.Flotilla.specialization(big).level);
        expect("tanker 2: +20%", 432f, fromzero.flotilla.Flotilla.totals(list(big)).fuel);
        // The author's 10% rule: other kinds may take 10% of the frame's cells, rounded up (2 of a Raft's 12).
        Frame mixed = frame("mixed", "raft");
        put(mixed, "small_hauler", 0, 0, 0, 0);
        put(mixed, "small_quarters", 0, 1, 1, 0);
        put(mixed, "small_hauler", 1, 0, 0, 0);
        expect("2 cells of quarters keep the Freighter", "freighter",
                fromzero.flotilla.Flotilla.specialization(mixed).spec.id);
        put(mixed, "small_tank", 1, 1, 1, 0);
        expect("3 cells of other kinds break it", true, fromzero.flotilla.Flotilla.specialization(mixed) == null);
        Frame factory = frame("factory", "hulk");
        put(factory, "small_fabricator", 0, 0, 0, 0).assigned = 3;
        put(factory, "small_fabricator", 0, 3, 0, 0).assigned = 2;
        expect("a Factory", "factory", fromzero.flotilla.Flotilla.specialization(factory).spec.id);
        expect("a Factory 1 fabricator works 10% faster", 3.3f,
                fromzero.flotilla.Flotilla.workRate(factory, factory.modules().get(0)));
        Frame lone = frame("lone", "hulk");
        put(lone, "small_fabricator", 0, 0, 0, 0).assigned = 2;
        expect("one module is no specialization", true, fromzero.flotilla.Flotilla.specialization(lone) == null);
        expect("a crew-day a day for each crew", 2f, fromzero.flotilla.Flotilla.workRate(lone, lone.modules().get(0)));
        // Convoy and Tank farm count specialized frames (the author: "require 3 specialization tankers").
        Frame c1 = frame("c1", "raft");
        Frame c2 = frame("c2", "raft");
        Frame c3 = frame("c3", "raft");
        put(c1, "small_hauler", 0, 0, 0, 0);
        put(c2, "small_hauler", 0, 0, 0, 0);
        put(c3, "small_hauler", 0, 0, 0, 0);
        expect("one hauler a frame: no Convoy", 300f, fromzero.flotilla.Flotilla.totals(list(c1, c2, c3)).cargo);
        Frame t1 = frame("t1", "barge");
        Frame t2 = frame("t2", "barge");
        Frame t3 = frame("t3", "barge");
        for (Frame tf : list(t1, t2, t3)) {
            put(tf, "small_tank", 0, 0, 0, 0);
            put(tf, "small_tank", 1, 0, 0, 0);
        }
        // 0.15.0 (FZ-70, the author: "Synergies should be same frame only"): no Tank farm any more.
        expect("3 Tankers: +10% each, nothing fleet-wide", 396f, fromzero.flotilla.Flotilla.totals(list(t1, t2, t3)).fuel);
        for (fromzero.flotilla.Modules.Synergy y : mods.synergies) {
            expect(y.id + " works inside its frame", true, !fromzero.flotilla.Modules.FLEET.equals(y.scope));
        }
        // Living decks: berthing touching quarters +15% crew space, quarters touching berthing 1 more embarked crew; only
        // when they touch. Both alone on a frame make a Transport 1 (+10%).
        Frame living = frame("liv", "barge");
        put(living, "small_berthing", 0, 0, 0, 0);
        put(living, "small_quarters", 0, 1, 0, 0);
        fromzero.flotilla.Flotilla.Totals lt = fromzero.flotilla.Flotilla.totals(list(living));
        expect("a Transport", "transport", fromzero.flotilla.Flotilla.specialization(living).spec.id);
        expect("living decks +15% and transport +10%", 63f, lt.crew);
        expect("quarters 2 x 1.1 plus 1", 3, lt.housing);
        Frame apart = frame("apart", "barge");
        put(apart, "small_berthing", 0, 0, 0, 0);
        put(apart, "small_quarters", 1, 0, 0, 0);
        fromzero.flotilla.Flotilla.Totals at = fromzero.flotilla.Flotilla.totals(list(apart));
        expect("in another bay they do not touch: transport only", 55f, at.crew);
        expect("apart: quarters 2", 2, at.housing);
        // Fill puts spare crew where it is missing, no more than asked.
        Frame empty = frame("empty", "hulk");
        put(empty, "small_fabricator", 0, 0, 0, 0);
        put(empty, "small_fabricator", 0, 3, 0, 0);
        for (fromzero.flotilla.Module m : empty.modules()) m.assigned = 0;
        expect("fill places 2 of 6 missing", 2, fromzero.flotilla.Flotilla.fill(2, list(empty)));
        expect("spare after fill", 1, fromzero.flotilla.Flotilla.spare(3, list(empty)));
        fromzero.flotilla.Build b = new fromzero.flotilla.Build();
        b.type = "small_hauler";
        b.done = 4f;
        // 0.21.8: a Small Hauler is 25 crew-days (was 50; small modules build in half the time).
        expect("21 crew-days left at 3 a day", 7f, fromzero.flotilla.Flotilla.daysLeft(b, 3));
        expectThrows("module in a missing family", () -> fromzero.flotilla.Modules.parse(new JSONObject(
                "{\"families\":[],\"modules\":[{\"id\":\"x\",\"name\":\"X\",\"family\":\"nope\",\"shape\":[\"#\"],"
                        + "\"weight\":1,\"crew\":0,\"amount\":1,\"work\":1,\"art\":\"x\"}],\"synergies\":[],"
                        + "\"cellsPerHousing\":4,\"salaryShare\":0.5,"
                        + "\"start\":{\"frame\":\"raft\",\"modules\":[],\"embarked\":0}}"), null));
        expectThrows("a ragged shape", () -> fromzero.flotilla.Modules.parse(new JSONObject(
                "{\"families\":[{\"id\":\"h\",\"name\":\"H\",\"effect\":\"cargo\",\"desc\":\"d\"}],\"modules\":[{\"id\":"
                        + "\"x\",\"name\":\"X\",\"family\":\"h\",\"shape\":[\"##\",\"#\"],\"weight\":1,\"crew\":0,"
                        + "\"amount\":1,\"work\":1,\"art\":\"x\"}],\"synergies\":[],\"cellsPerHousing\":4,"
                        + "\"salaryShare\":0.5,\"start\":{\"frame\":\"raft\",\"modules\":[],\"embarked\":0}}"), null));
    }

    /** 0.26.0 (FZ-104, FZ-107, FZ-108): each rare module's rule, where they are found, miners' drugs, Colonial labs. */
    private static void checkRares() {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        fromzero.research.Research.testDone = new ArrayList<>();
        for (fromzero.flotilla.Modules.Type t : mods.allTypes()) {
            if (!t.rare) continue;
            expect(t.id + " is worth something", true, t.value > 0f);
            boolean found = false;
            for (fromzero.flotilla.Modules.Find f : mods.finds.values()) found |= f.modules.containsKey(t.id);
            expect(t.id + " can be found", true, found);
            // The author: "No possibility of making them yourself. They should have improved effects, efficiency or the same
            // effects but at a smaller landprint".
            expect(t.id + " is no start blueprint", false, mods.startBlueprints.contains(t.id));
            for (fromzero.flotilla.Modules.Type fab : mods.allTypes()) {
                if (fab.isFabricator()) {
                    expect(fab.id + " does not build " + t.id, false, fromzero.flotilla.Modules.fabricatorBuilds(fab, t));
                }
            }
            expect(t.id + " has a rule or is a better version of another module", true, t.rule != null || t.like != null);
            if (t.like == null) continue;
            fromzero.flotilla.Modules.Type o = mods.type(t.like);
            int n = t.likeCount;
            expect(t.id + " does the work of " + n + " " + o.id, o.output() * n, t.output());
            expect(t.id + " takes less room", true, t.shape.length < o.shape.length * n);
            expect(t.id + " weighs less", true, t.weight < o.weight * n);
            expect(t.id + " needs less crew, or none", true, t.crew < o.crew * n || t.crew == 0);
            expect(t.id + " is no bigger in size", true, fromzero.flotilla.Modules.sizeRank(t.size)
                    <= fromzero.flotilla.Modules.sizeRank(o.size));
        }
        fromzero.flotilla.Modules.Type domain = mods.type("domain_nanoforge");
        expect("the Domain Nanoforge builds capitals", true, fromzero.production.Production.builds(domain, 2));
        expect("the Domain Nanoforge builds 25% cheaper", 75000f, fromzero.production.Production.price(100000f, domain));
        expect("the Fragment Fab builds large modules", true, fromzero.flotilla.Modules.fabricatorBuilds(
                mods.type("fragment_fab"), mods.type("large_hauler")));
        expect("a Module Fab (S) names the Module Fab (M), not the Fragment Fab", "Builds S modules and the Module Fab (M)",
                mods.buildsLine(mods.type("small_fabricator")));
        Frame better = frame("better", "argosy");
        fromzero.flotilla.Module fragment = put(better, "fragment_fab", 0, 0, 0, 0);
        expect("the Fragment Fab's full crew: 10 crew-days a day", 10f, fromzero.flotilla.Flotilla.workRate(better, fragment));
        fragment.assigned = 2;
        expect("half its crew: 5", 5f, fromzero.flotilla.Flotilla.workRate(better, fragment));
        put(better, "auto_drones", 0, 3, 0, 0);
        expect("the Autonomous Drone Bay mines three times as much with no crew", 3f,
                fromzero.flotilla.Extraction.strength(list(better))[0]);
        expect("and also with no drugs", 3f, fromzero.flotilla.Extraction.strength(list(better), 0.5f)[0]);
        expect("and asks for none", null, fromzero.flotilla.Stores.needs(list(better), 5).get("drugs"));
        for (Map.Entry<String, fromzero.flotilla.Modules.Find> e : mods.finds.entrySet()) {
            expect(e.getKey() + " has a chance", true, e.getValue().chance > 0f && e.getValue().chance <= 1f);
            for (String id : e.getValue().modules.keySet()) {
                expect(e.getKey() + " gives a rare module", true, mods.type(id) != null && mods.type(id).rare);
            }
        }
        // Gravity Ring: what touches it weighs nothing, also in its middle; what does not weighs as usual.
        Frame f = frame("ring", "argosy");
        put(f, "gravity_ring", 0, 0, 0, 0);
        float base = fromzero.flotilla.Flotilla.weight(f);
        put(f, "medium_hauler", 0, 3, 0, 0);
        put(f, "pocket_lab", 0, 1, 1, 0);
        expect("Gravity Ring: a touching hauler and the lab in its middle weigh nothing", base,
                fromzero.flotilla.Flotilla.weight(f));
        put(f, "small_lab", 0, 6, 5, 0);
        expect("Gravity Ring: a lab away from it weighs 90", base + 90f, fromzero.flotilla.Flotilla.weight(f));
        // Swarm Nest: no crew for what touches it.
        f = frame("nest", "argosy");
        put(f, "swarm_nest", 0, 0, 0, 0);
        fromzero.flotilla.Module near = put(f, "small_fabricator", 0, 0, 3, 2);
        fromzero.flotilla.Module far = put(f, "small_lab", 0, 6, 6, 0);
        near.assigned = 0;
        far.assigned = 0;
        expect("Swarm Nest: the nest touches the Module Fab", true,
                fromzero.flotilla.Grid.touching(f.modules().get(0), near));
        expect("Swarm Nest: full strength with no crew", 1f, fromzero.flotilla.Flotilla.strength(f, near));
        expect("Swarm Nest: a full crew's work", 3f, fromzero.flotilla.Flotilla.workRate(f, near));
        expect("Swarm Nest: not away from it", 0f, fromzero.flotilla.Flotilla.strength(f, far));
        expect("Swarm Nest: only the other lab asks for crew", 3, fromzero.flotilla.Flotilla.totals(list(f)).needed);
        // Nexus Relay: its core works in what touches it; a better core of the module's own stays.
        f = frame("relay", "argosy");
        fromzero.flotilla.Module relay = put(f, "nexus_relay", 0, 0, 0, 0);
        near = put(f, "small_lab", 0, 0, 2, 0);
        far = put(f, "small_lab", 0, 6, 6, 0);
        expect("Nexus Relay: takes a core", true, mods.takesCore(relay.type()));
        expect("Nexus Relay: touches the lab", true, fromzero.flotilla.Grid.touching(relay, near));
        relay.core = "beta_core";
        expect("Nexus Relay: the touching lab works with its core", "beta_core", fromzero.flotilla.Rares.core(f, near));
        expect("Nexus Relay: not away from it", null, fromzero.flotilla.Rares.core(f, far));
        expect("Nexus Relay: more research", true, fromzero.flotilla.Flotilla.coreResearch(f, near, 3f) > 0f);
        fromzero.flotilla.Cores.burn(list(f));
        expect("Nexus Relay: a lab uses up its core", 1, relay.coreDays);
        expect("Nexus Relay: its core burns out next to a lab", true, fromzero.flotilla.Cores.burns(f, relay));
        near.core = "alpha_core";
        fromzero.flotilla.Cores.burn(list(f));
        expect("Nexus Relay: not while the lab's own core is better", 1, relay.coreDays);
        expect("Nexus Relay: the better core counts", "alpha_core", fromzero.flotilla.Rares.core(f, near));
        near.core = "gamma_core";
        expect("Nexus Relay: also over a worse one", "beta_core", fromzero.flotilla.Rares.core(f, near));
        // Fractal Mirror: the biggest module touching it, once.
        f = frame("mirror", "argosy");
        near = put(f, "medium_hauler", 0, 2, 0, 0);
        fromzero.flotilla.Module small = put(f, "small_tank", 0, 0, 2, 0);
        float cargo = fromzero.flotilla.Flotilla.totals(list(f)).cargo;
        float fuel = fromzero.flotilla.Flotilla.totals(list(f)).fuel;
        fromzero.flotilla.Module mirror = put(f, "fractal_mirror", 0, 0, 0, 0);
        expect("Fractal Mirror: touches the tank", true, fromzero.flotilla.Grid.touching(mirror, small));
        expect("Fractal Mirror: twice the hauler", cargo * 2f, fromzero.flotilla.Flotilla.totals(list(f)).cargo);
        expect("Fractal Mirror: the smaller tank as before", fuel, fromzero.flotilla.Flotilla.totals(list(f)).fuel);
        put(f, "fractal_mirror", 0, 4, 0, 0);
        expect("Fractal Mirror: a second one adds nothing", cargo * 2f, fromzero.flotilla.Flotilla.totals(list(f)).cargo);
        // Veil Organ, and rule modules count for no set bonus and break none.
        f = frame("veil", "argosy");
        put(f, "small_hauler", 0, 5, 0, 0);
        put(f, "small_hauler", 0, 7, 0, 0);
        expect("the frame has a profile", true, fromzero.flotilla.Flotilla.profile(f) > 0f);
        put(f, "veil_organ", 0, 0, 0, 0);
        put(f, "gravity_ring", 0, 0, 4, 0);
        put(f, "swarm_nest", 0, 4, 4, 0);
        put(f, "nexus_relay", 0, 0, 8, 0);
        put(f, "fractal_mirror", 0, 8, 8, 0);
        expect("Veil Organ: no profile", 0f, fromzero.flotilla.Flotilla.profile(f));
        fromzero.flotilla.Flotilla.Spec spec = fromzero.flotilla.Flotilla.specialization(f);
        expect("28 cells of rule modules leave the Freighter", "freighter", spec == null ? null : spec.spec.id);
        // Cryo Quarters: 10 housed, and they eat nothing.
        f = frame("cryo", "argosy");
        put(f, "cryo_quarters", 0, 0, 0, 0);
        expect("Cryo Quarters house 10", 10, fromzero.flotilla.Flotilla.totals(list(f)).housing);
        expect("Cryo Quarters: 12 embarked eat as 2", 2f * mods.people.get("food"),
                fromzero.flotilla.Stores.needs(list(f), 12).get("food"));
        expect("Cryo Quarters: 4 embarked eat nothing", 0f, fromzero.flotilla.Stores.needs(list(f), 4).get("food"));
        // Miners' drugs, and what is short.
        f = frame("mine", "argosy");
        expect("no miners, no drugs", null, fromzero.flotilla.Stores.needs(list(f), 5).get("drugs"));
        put(f, "mining_rig", 0, 0, 0, 0);
        expect("3 miners use 1.5 drugs a month", 1.5f, fromzero.flotilla.Stores.needs(list(f), 5).get("drugs"));
        Map<String, Float> shortOf = new HashMap<>();
        expect("miners with drugs work fully", 1f, fromzero.flotilla.Stores.minersWork(shortOf));
        shortOf.put("drugs", 1f);
        expect("miners without drugs do half", 0.5f, fromzero.flotilla.Stores.minersWork(shortOf));
        shortOf.put("drugs", 0.5f);
        expect("miners with half the drugs do three quarters", 0.75f, fromzero.flotilla.Stores.minersWork(shortOf));
        // Drug Lab: 18 organics to 7 drugs a month.
        f = frame("lab", "argosy");
        put(f, "drug_lab", 0, 0, 0, 0);
        Map<String, Float> stock = new HashMap<>();
        stock.put("organics", 20f);
        fromzero.flotilla.Stores.run(list(f), 0, stock, 1000f, 1000f, 1000f, 1f);
        expect("a Drug Lab's month: organics", 2f, stock.get("organics"));
        expect("a Drug Lab's month: drugs", 7f, stock.get("drugs"));
        // Colonial Research Lab Modules beside Vaults of Knowledge's own centers.
        f = frame("colonial", "argosy");
        fromzero.flotilla.Module colonial = put(f, "colonial_lab", 0, 0, 0, 0);
        expect("one Colonial Research Lab", 1f, fromzero.flotilla.Flotilla.totals(list(f)).colonial);
        colonial.assigned = 5;
        expect("half the crew, half a lab", 0.5f, fromzero.flotilla.Flotilla.totals(list(f)).colonial);
        expect("half the crew, the whole flat cost", 1, fromzero.flotilla.Flotilla.totals(list(f)).colonialModules);
        colonial.assigned = 0;
        expect("no crew, no cost", 0, fromzero.flotilla.Flotilla.totals(list(f)).colonialModules);
        colonial.assigned = 5;
        expect("one lab alone adds no speed", 0f, fromzero.flotilla.ColonialLabs.speed(0, 1f));
        expect("a second lab +10%", 0.1f, fromzero.flotilla.ColonialLabs.speed(0, 2f));
        expect("a lab beside one center +10%", 0.1f, fromzero.flotilla.ColonialLabs.speed(1, 1f));
        expect("two labs beside seven centers: 8 count", 0.1f, fromzero.flotilla.ColonialLabs.speed(7, 2f));
        expect("a lab beside eight centers adds nothing", 0f, fromzero.flotilla.ColonialLabs.speed(8, 1f));
        // Where they turn up.
        com.fs.starfarer.api.combat.ShipAPI.HullSize cruiser = com.fs.starfarer.api.combat.ShipAPI.HullSize.CRUISER;
        expect("a Remnant station", "remnant_station",
                fromzero.flotilla.RareFinds.shipSource("remnant", false, true, cruiser));
        expect("a Dweller cruiser", "dweller_cruiser",
                fromzero.flotilla.RareFinds.shipSource("dweller", false, false, cruiser));
        expect("an Omega cruiser in a Remnant fleet", "omega_cruiser",
                fromzero.flotilla.RareFinds.shipSource("remnant", true, false, cruiser));
        expect("a pirate gives none", null, fromzero.flotilla.RareFinds.shipSource("pirates", false, false, cruiser));
        expect("a research station", "research", fromzero.flotilla.RareFinds.placeSource("station_research_remnant", null));
        expect("vast ruins", "ruins_vast", fromzero.flotilla.RareFinds.placeSource(null, Arrays.asList("hot", "ruins_vast")));
        expect("no ruins, nothing", null, fromzero.flotilla.RareFinds.placeSource(null, Arrays.asList("hot")));
        java.util.Random random = new java.util.Random(1L);
        int found = 0;
        java.util.Set<String> none = new java.util.HashSet<>();
        for (int i = 0; i < 10000; i++) {
            if (fromzero.flotilla.RareFinds.roll(mods, "research", none, random) != null) found++;
        }
        expect("about 5% of research stations", true, found > 400 && found < 600);
        expect("an unknown place gives nothing", null, fromzero.flotilla.RareFinds.roll(mods, "relay", none, random));
        // 0.27.3 (the author: "can we make the special modules unique? All of them, and rarer, too").
        java.util.Set<String> out = new java.util.HashSet<>();
        for (int i = 0; i < 20000; i++) {
            for (String source : mods.finds.keySet()) {
                String id = fromzero.flotilla.RareFinds.roll(mods, source, out, random);
                if (id != null) expect(id + " turns up once", true, out.add(id));
            }
        }
        expect("all fourteen can turn up in one game", 14, out.size());
        for (String source : mods.finds.keySet()) {
            for (int i = 0; i < 1000; i++) {
                expect(source + " has nothing left", null, fromzero.flotilla.RareFinds.roll(mods, source, out, random));
            }
        }
        for (fromzero.flotilla.Modules.Type t : mods.allTypes()) {
            expect("no module is named after antimatter", false, t.name.contains("ntimatter"));
        }
    }

    /** 0.28.0 (FZ-106): the six unique frames and what their rules do. */
    private static void checkUniqueFrames() throws Exception {
        Catalog c = Catalog.get();
        fromzero.research.Research.testDone = new ArrayList<>();
        JSONObject graphics = json("data/config/settings.json").getJSONObject("graphics").getJSONObject("fz_frames");
        java.util.Set<String> rules = new java.util.HashSet<>();
        java.util.Set<String> guards = new java.util.HashSet<>();
        int tier = 1;
        for (Catalog.Model m : c.uniqueModels()) {
            expect(m.id + " is the unique frame of the next tier", ++tier, m.tier);
            expect(m.id + " has its own rule", true, rules.add(m.unique.rule));
            expect(m.id + " has its own guards", true, guards.add(m.unique.guard));
            expect(m.id + " has a picture key", true, graphics.has(m.art));
            for (Layout.Bay b : m.grid.bays) {
                expect(m.id + " cell width is the frame's", m.grid.cell, b.cw);
                expect(m.id + " cell height is the frame's", m.grid.cell, b.ch);
            }
            expect(m.id + " is not sold or found damaged", false, c.modelsOfTier(m.tier).contains(m) || c.allModels().contains(m));
            expect(m.id + " is smaller than the Argosy", true, m.grid.cells() < c.model("argosy").grid.cells());
            expect(m.id + "'s engines over weight stay under the Argosy's", true,
                    c.engineMult[m.grade("engines")] / c.weightMult[m.grade("weight")]
                            < c.engineMult[c.model("argosy").grade("engines")] / c.weightMult[c.model("argosy").grade("weight")]);
            expect(m.id + " runs again for basic goods", true, fromzero.frames.Derelicts.runCost(frame("u", m.id)).list().size() > 1
                    && fromzero.frames.Derelicts.runCost(frame("u", m.id)).list().stream().noneMatch(r -> r instanceof Requirement.Item));
            Catalog.Unique u = m.unique;
            if (u.amount > 0f) {
                String n = u.amount < 1f ? Math.round(u.amount * 100f) + "%" : String.valueOf(Math.round(u.amount));
                expect(m.id + "'s line gives its number", true, m.desc.contains(n));
            }
        }
        expect("the last one is tier VII", 7, tier);
        // Changes 2: the hidden factions stay where the base game has them, and the two far ones have a bounty.
        expect("where each one is", "[near, any, remnant, threat, reef, outback]",
                c.uniqueModels().stream().map(m -> m.unique.place).collect(java.util.stream.Collectors.toList()).toString());
        JSONObject bounties = json("data/config/modFiles/magicBounty_data.json");
        expect("two bounties", 2, bounties.length());
        for (Catalog.Model m : c.uniqueModels()) {
            boolean far = "reef".equals(m.unique.place) || "outback".equals(m.unique.place);
            JSONObject b = bounties.optJSONObject("fz_" + m.id);
            expect(m.id + " has a bounty", far, b != null);
            if (b == null) continue;
            expect(m.id + "'s bounty waits for its time", true, b.getJSONObject("trigger_memKeys_all").getBoolean("$fz_bounty_" + m.id));
            expect(m.id + "'s bounty is on its own guards", "$fz_guards_" + m.id, b.getString("existing_target_memkey"));
            expect(m.id + "'s bounty names it", true, b.getString("job_description").contains("==the " + m.name + "=="));
        }
        JSONArray abilities = csv("data/campaign/abilities.csv");
        expect("one ability", 1, abilities.length());
        expect("Go home", fromzero.frames.Uniques.GO_HOME, abilities.getJSONObject(0).getString("id"));
        expect("its class", fromzero.abilities.GoHomeAbility.class.getName(), abilities.getJSONObject(0).getString("plugin"));
        expect("the unique frames' cells", "[30, 50, 72, 120, 200, " + c.model("boomerang").grid.cells() + "]",
                c.uniqueModels().stream().map(m -> m.grid.cells()).collect(java.util.stream.Collectors.toList()).toString());

        // The Stowaway: no place in the limit.
        expect("a Raft takes a place in the limit", true, fromzero.frames.Frames.takesPlace(frame("r", "raft")));
        expect("the Stowaway takes none", false, fromzero.frames.Frames.takesPlace(frame("s", "stowaway")));

        // The Patchwork: 5% for each different type, sizes counted once.
        Frame p = frame("p", "patchwork");
        expect("an empty Patchwork gives nothing", 0f, fromzero.frames.Uniques.variety(p));
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        for (String id : new String[] {"small_hauler", "medium_hauler", "small_tank", "small_berthing"}) {
            fromzero.flotilla.Modules.Type t = mods.type(id);
            int[] at = fromzero.flotilla.Grid.firstFit(p, t);
            p.modules().add(module(id, at[0], at[1], at[2], at[3]));
        }
        expect("a Patchwork with haulers of two sizes, a tank and berths: +15%", 0.15f, fromzero.frames.Uniques.variety(p));
        expect("its modules gain it", 0.15f, fromzero.flotilla.Flotilla.traitBonus(p, p.modules().get(0)));
        Frame plain = frame("h", "hulk");
        plain.modules().addAll(p.modules());
        expect("other frames' don't", 0f, fromzero.flotilla.Flotilla.traitBonus(plain, plain.modules().get(0)));

        // The Carousel: modules far apart count as touching.
        Frame ring = frame("c", "carousel");
        fromzero.flotilla.Module a = module("small_hauler", 0, 5, 0, 0);
        fromzero.flotilla.Module b = module("small_hauler", 0, 5, 11, 0);
        expect("far apart on any other frame: not touching", false, fromzero.flotilla.Grid.touching(plain, a, b));
        expect("far apart on the Carousel: touching", true, fromzero.flotilla.Grid.touching(ring, a, b));
        expect("a module never touches itself", false, fromzero.flotilla.Grid.touching(ring, a, a));

        // The Coral: 80 cells first, 5 more a month, never more than it has; what was open stays open.
        Frame coral = frame("g", "coral");
        Layout before = fromzero.flotilla.Grid.layout(coral);
        expect("the Coral starts with 80 cells", 80, before.cells());
        coral.grown = 5;
        Layout after = fromzero.flotilla.Grid.layout(coral);
        expect("a month later 85", 85, after.cells());
        for (int i = 0; i < before.bays.size(); i++) for (int y = 0; y < before.bays.get(i).rows; y++) {
            for (int x = 0; x < before.bays.get(i).cols; x++) {
                if (before.bays.get(i).has(x, y)) expect("an open cell stays open", true, after.bays.get(i).has(x, y));
            }
        }
        coral.grown = 500;
        expect("all of them at the end", 200, fromzero.flotilla.Grid.cells(coral));
        coral.grown = 0;
        boolean xl = false;
        for (fromzero.flotilla.Modules.Type t : mods.allTypes()) xl |= "xl".equals(t.size) && fromzero.flotilla.Grid.firstFit(coral, t) != null;
        expect("an XL module fits from the start", true, xl);
    }

    /** 0.26.0 (FZ-105): what derelict frames are like and what they cost. */
    private static void checkDerelicts() {
        Catalog c = Catalog.get();
        fromzero.research.Research.testDone = new ArrayList<>();
        expect("twelve derelicts", 12, c.derelictTiers.values().stream().mapToInt(Integer::intValue).sum());
        java.util.Random random = new java.util.Random(7L);
        int aboard = 0;
        int unique = 0;
        int rolled = 0;
        java.util.Set<String> none = new java.util.HashSet<>();
        java.util.Set<String> all = new java.util.HashSet<>();
        for (fromzero.flotilla.Modules.Type t : fromzero.flotilla.Modules.get().allTypes()) if (t.rare) all.add(t.id);
        for (int tier : c.derelictTiers.keySet()) {
            boolean plus = false;
            boolean plain = false;
            for (int i = 0; i < 400; i++) {
                Frame f = fromzero.frames.Derelicts.roll(random, tier, i % 2 == 0 ? none : all);
                rolled++;
                expect("a derelict of its tier", tier, f.model().tier);
                plus |= f.model().plus;
                plain |= !f.model().plus;
                expect("a derelict is damaged", true, f.damaged());
                int maint = Frame.grade(f.model(), f.traits(), null, Catalog.MAINTENANCE);
                expect("its Maintenance is 2 or 3 grades worse, as far as it goes", true,
                        maint == 0 || f.damage().get(Catalog.MAINTENANCE) >= Math.min(2, maint));
                for (Catalog.Property p : c.properties.values()) {
                    int whole = Frame.grade(f.model(), f.traits(), null, p.id);
                    int lost = f.damage().getOrDefault(p.id, 0);
                    expect("damage shows in the grade", whole - lost, f.grade(p.id));
                    expect("damage never goes under F", true, whole - lost >= 0);
                }
                if (!f.modules().isEmpty()) aboard++;
                boolean one = !f.modules().isEmpty() && f.modules().get(0).type().rare;
                if (one) unique++;
                if (i % 2 == 1) expect("no unique module that is out already", false, one);
                expect("what is aboard fits", true, fromzero.flotilla.Grid.valid(f));
            }
            expect("tier " + tier + " derelicts: plain ones", true, plain);
            expect("tier " + tier + " derelicts: plus ones too", true, plus);
        }
        expect("about 40% with a module aboard", true, aboard > rolled * 0.34f && aboard < rolled * 0.46f);
        expect("about 1 in 80 with a unique one", true, unique > 4 && unique < rolled / 2 * 0.025f);
        Catalog.Model ark = c.model("ark");
        Requirements run = fromzero.frames.Derelicts.materials(ark, c.derelictFix, false);
        expect("an Ark runs again for 600 metals", 600f, goods(run, "metals"));
        expect("and 300 heavy machinery", 300f, goods(run, "heavy_machinery"));
        expect("and no Threat Processing Units", 0L,
                run.list().stream().filter(r -> r instanceof Requirement.Item).count());
        Requirements fix = fromzero.frames.Derelicts.materials(ark, c.derelictFix, true);
        expect("its repair takes one Threat Processing Unit", 1L, fix.list().stream()
                .filter(r -> r instanceof Requirement.Item && ((Requirement.Item) r).count == 1).count());
        expect("no credits in either", 0f, run.credits() + fix.credits());
        expect("a stripped Raft gives 10 metals", 10f,
                goods(fromzero.frames.Derelicts.materials(c.model("raft"), c.derelictStrip, false), "metals"));
        Frame f = frame("broken", "barge");
        float whole = fromzero.frames.Frames.sellValue(f);
        float supplies = fromzero.flotilla.Flotilla.supplies(f);
        f.damage().put(Catalog.ENGINES, 1);
        expect("a damaged frame sells for less", true, fromzero.frames.Frames.sellValue(f) < whole * 0.3f);
        f.damage().put(Catalog.MAINTENANCE, 1);
        expect("worse Maintenance costs more supplies, or it was at F already", true,
                fromzero.flotilla.Flotilla.supplies(f) >= supplies);
        f.damage().clear();
        expect("repaired: the old worth", whole, fromzero.frames.Frames.sellValue(f));
    }

    /** What an order takes, how long, and what a colony's yard adds. */
    private static void checkOrders() {
        Catalog.Model crate = Catalog.get().model("crate");
        Catalog.Model hulk = Catalog.get().model("hulk");
        // 0.9.2 (FZ-14): the Crate costs 30,000; a yard order 60% of that.
        expect("a Crate order: 18,000 credits", 18000f, fromzero.yard.Yards.orderCost(crate).credits());
        expect("and 100 metals", 100f, metals(fromzero.yard.Yards.orderCost(crate)));
        expect("a Hulk order: 50 transplutonics", 50f, goods(fromzero.yard.Yards.orderCost(hulk), "rare_metals"));
        expect("a Hulk in 45 days", 45, fromzero.yard.Yards.orderDays(hulk));
        // 0.19.0 (FZ-91, the author: "higher ships dont have a price to pay, they should only be built with materials"):
        Catalog.Model argosy = Catalog.get().model("argosy");
        expect("an Argosy order takes no credits", 0f, fromzero.yard.Yards.orderCost(argosy).credits());
        expect("an Argosy order takes 70 Fractal Fragments", 70f,
                goods(fromzero.yard.Yards.orderCost(argosy), Catalog.FRAGMENT));
        expect("an Ark order takes 5 Threat Processing Units", true,
                fromzero.yard.Yards.orderCost(Catalog.get().model("ark")).list().stream()
                        .anyMatch(r -> r instanceof Requirement.Item && "threat_processing_unit".equals(((Requirement.Item) r).id)
                                && ((Requirement.Item) r).count == 5));
        expect("a Reliquary order takes 7", true,
                fromzero.yard.Yards.orderCost(Catalog.get().model("reliquary")).list().stream()
                        .anyMatch(r -> r instanceof Requirement.Item && ((Requirement.Item) r).count == 7));
        Catalog.YardBonus works = Catalog.get().yardBonus.get("orbitalworks");
        expect("Orbital Works: Weight +1", 1, fromzero.yard.Yards.steps(works).get("weight"));
        expect("Orbital Works: Stealth +1", 1, fromzero.yard.Yards.steps(works).get("stealth"));
    }

    /** 1.5.0 (FZ-128): the frame research says only what is true about buying. */
    private static void checkFrameTexts() {
        String[][] says = {{"h_trellis", "You can buy them from frame merchants and build them at your colonies."},
            {"h_t4", "You can buy them from frame merchants and build them at your colonies."},
            {"h_t5", "You can build them at your colonies, and some frame merchants sell the Bulwark."},
            {"h_t7", "You can build them at your colonies."}};
        for (String[] s : says) {
            String line = fromzero.research.Research.effectLines(fromzero.research.ResearchDefs.get().node(s[0])).get(0);
            expect(s[0] + " says where its frames come from: " + line, true, line.endsWith(". " + s[1]));
        }
    }

    /** 1.2.0 (FZ-125): how many modules the merchants sell, which, and for how much. */
    private static void checkMerchantModules() throws Exception {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.get();
        fromzero.research.Research.testDone = new ArrayList<>();
        // The merchants: how many, how big, only what you have the blueprint for.
        String counts = "";
        for (int size = 4; size <= 10; size++) counts += fromzero.shop.Merchants.moduleCount(size) + " ";
        expect("modules for sale on sizes 4 to 10", "4 6 8 10 10 10 10 ", counts);
        List<String> everything = new ArrayList<>(mods.types.keySet());
        for (int size = 4; size <= 8; size++) {
            for (fromzero.flotilla.Modules.Type t : fromzero.shop.Merchants.sold(size, everything)) {
                expect(t.id + " on size " + size + ": not too big", true,
                        fromzero.flotilla.Modules.sizeRank(t.size) <= (size == 4 ? 1 : 2));
                expect(t.id + " may be sold", false, t.rare || t.nanoforge || t.id.equals("omega_suction"));
            }
        }
        expect("L modules from size 5", true, fromzero.shop.Merchants.sold(5, everything).contains(mods.type("large_hauler")));
        expect("without a blueprint, nothing", 0, fromzero.shop.Merchants.sold(8, new ArrayList<>()).size());
        expect("with one, that one", "[small_tank]", ids(fromzero.shop.Merchants.sold(8, Arrays.asList("small_tank", "nanoforge_s"))));
        java.util.Random random = new java.util.Random(5);
        for (int i = 0; i < 200; i++) {
            List<fromzero.flotilla.Modules.Type> got = fromzero.shop.Merchants.pick(
                    fromzero.shop.Merchants.sold(8, mods.startBlueprints), 10, random);
            expect("ten at the start of a game", 10, got.size());
            for (fromzero.flotilla.Modules.Type t : got) {
                expect("no more than two of a kind", true, java.util.Collections.frequency(got, t) <= 2);
            }
        }
        expect("few kinds: still four", 4, fromzero.shop.Merchants.pick(Arrays.asList(mods.type("small_tank")), 4, random).size());
        // The price: what building it costs in credits, and 25% more.
        java.util.function.Function<String, Float> base = id -> id.equals("metals") ? 30f : id.equals("heavy_machinery") ? 150f : 0f;
        for (String t : new String[] {"small_tank", "small_hauler", "medium_hauler", "large_hauler"}) {
            Requirements cost = mods.type(t).cost;
            float sum = cost.credits() + goods(cost, "metals") * 30f + goods(cost, "heavy_machinery") * 150f;
            expect(t + ": 25% above its build cost", Math.round(sum * 1.25f / 100f) * 100f,
                    fromzero.shop.Merchants.price(mods.type(t), base));
        }
        expect("a Fuel Tank (S) for 10,800", 10800f, fromzero.shop.Merchants.price(mods.type("small_tank"), base));
    }

    private static String ids(List<fromzero.flotilla.Modules.Type> types) {
        List<String> out = new ArrayList<>();
        for (fromzero.flotilla.Modules.Type t : types) out.add(t.id);
        return out.toString();
    }

    private static float metals(Requirements r) {
        return goods(r, "metals");
    }

    private static float goods(Requirements r, String id) {
        float n = 0f;
        for (fromzero.req.Requirement q : r.list()) {
            if (q instanceof fromzero.req.Requirement.Commodity && id.equals(((fromzero.req.Requirement.Commodity) q).id)) {
                n += ((fromzero.req.Requirement.Commodity) q).amount;
            }
        }
        return n;
    }

    private static List<int[]> sorted(int[][] cells) {
        List<int[]> l = new ArrayList<>(Arrays.asList(cells));
        l.sort((a, b) -> a[1] != b[1] ? Integer.compare(a[1], b[1]) : Integer.compare(a[0], b[0]));
        return l;
    }

    private static String key(int[][] cells) {
        StringBuilder sb = new StringBuilder();
        for (int[] p : sorted(cells)) sb.append(p[0]).append(',').append(p[1]).append(';');
        return sb.toString();
    }

    private static boolean mirrorIsTurn(fromzero.flotilla.Modules.Type t) {
        int[][] m = new int[t.shape.length][];
        for (int i = 0; i < m.length; i++) m[i] = new int[] {t.w - 1 - t.shape[i][0], t.shape[i][1]};
        String mk = key(m);
        for (int r = 0; r < 4; r++) if (key(t.cells(r)).equals(mk)) return true;
        return false;
    }

    private static void checkStateRoundTrip() {
        State state = new State();
        expect("first id", "frame_1", state.newId("frame"));
        state.setLeaderMemberId("member_42");
        Frame f = new Frame();
        f.id = "frame_7";
        f.model = "barge";
        f.name = "Hope";
        f.traits().add("frugal");
        f.steps().put("fuel", 2);
        // 0.26.0 (FZ-105): a derelict's damage, and that the Sector has its derelicts.
        f.damage().put("maintenance", 2);
        state.setDerelictsPlaced(true);
        state.uniques().add("maw_organ");
        // 0.13.0: fittings and decisions with when each was taken (clock timestamps are negative).
        f.fittings().add("efficiency_overhaul");
        f.decisions().add("drills");
        f.decisionTaken().put("drills", -4242L);
        state.frames().add(f);
        // 0.14.0: the trade log.
        fromzero.flotilla.TradeEntry te = new fromzero.flotilla.TradeEntry();
        te.at = -9999L;
        te.market = "Jangala";
        te.bought = "12 food";
        te.spent = 480f;
        state.tradeLog().add(te);
        state.feats().put(Feats.SYSTEMS, 12L);
        state.blueprints().add("small_tank");
        state.frameBlueprints().add("barge");
        Job j = new Job();
        j.id = "job_3";
        j.kind = Job.ORDER;
        j.model = "raft";
        j.days = 20;
        j.paidGoods().put("metals", 100f);
        state.jobs().add(j);
        Shop s = new Shop();
        s.marketId = "jangala";
        Shop.Listing l = new Shop.Listing();
        l.model = "crate";
        l.price = 15000f;
        s.listings().add(l);
        // 1.2.0 (FZ-125): a merchant from before modules were sold, and one with a module.
        expect("an older save's merchant has no modules yet", "0 null", s.modules().size() + " " + s.modules);
        s.modules = new ArrayList<>();
        Shop.ModuleListing ml = new Shop.ModuleListing();
        ml.type = "small_tank";
        ml.price = 10800f;
        s.modules.add(ml);
        state.shops().put("jangala", s);
        fromzero.flotilla.Module mod = new fromzero.flotilla.Module();
        mod.id = "module_9";
        mod.type = "small_tank";
        mod.assigned = 1;
        mod.bay = 2;
        mod.x = 1;
        mod.y = 3;
        mod.rot = 1;
        f.modules().add(mod);
        fromzero.flotilla.Module spareMod = new fromzero.flotilla.Module();
        spareMod.id = "module_10";
        spareMod.type = "medium_hauler";
        state.stock().add(spareMod);
        state.setEmbarked(6);
        fromzero.flotilla.Build build = new fromzero.flotilla.Build();
        build.id = "build_2";
        build.frameId = "frame_7";
        build.type = "small_quarters";
        build.done = 3.5f;
        build.paidGoods().put("supplies", 20f);
        // 1.12.0 (FZ-144): part of it came from a market's storage.
        build.taken = fromzero.req.TakenCheck.of("jangala", "supplies", 15f);
        state.builds().add(build);
        fromzero.research.ResearchJob paidThere = new fromzero.research.ResearchJob();
        paidThere.kind = fromzero.research.ResearchJob.NODE;
        paidThere.id = "m_sockets";
        paidThere.taken = fromzero.req.TakenCheck.of("jangala", "metals", 2500f);
        state.researchQueue().add(paidThere);
        state.setFlotillaGiven(true);
        state.cabin().addAll(Arrays.asList("fz_cot", "", "fz_ships_cat"));
        state.dockGains().put("f:hegemony", 12345L);
        state.furnitureStocked().put("jangala", -999L);
        expect("an older save reads as furniture tier 1", 1, state.cabinTier());
        state.setCabinTier(3);
        state.tariffBack().put("fz_star_chart", 120f);
        state.recoveryCargo().put("fz_trophy_shelf", -555L);
        state.setLastUndock(-777L);
        // 0.18.0 (FZ-82): a Production line part done and paid.
        fromzero.production.ProdJob pj = new fromzero.production.ProdJob();
        pj.id = "prod_5";
        pj.kind = fromzero.production.ProdJob.SHIP;
        pj.spec = "wolf";
        pj.count = 3;
        pj.done = 1250f;
        pj.paid = 30000f;
        pj.forge = "module_9";
        state.production().add(pj);

        XStream xstream = new XStream(new DomDriver());
        String xml = xstream.toXML(state);
        Object back = xstream.fromXML(xml);
        expect("state comes back as State", true, back instanceof State);
        State loaded = (State) back;
        expect("leader id survives", "member_42", loaded.getLeaderMemberId());
        expect("ids keep counting after a load", "frame_2", loaded.newId("frame"));
        expect("frame survives", "Hope", loaded.frames().get(0).name);
        expect("frame trait survives", "frugal", loaded.frames().get(0).traits().get(0));
        fromzero.flotilla.Module back0 = loaded.frames().get(0).modules().get(0);
        expect("module place survives", "2,1,3,1", back0.bay + "," + back0.x + "," + back0.y + "," + back0.rot);
        expect("stock survives", "medium_hauler", loaded.stock().get(0).type);
        expect("frame step survives", 2, loaded.frames().get(0).steps().get("fuel"));
        expect("damage survives", 2, loaded.frames().get(0).damage().get("maintenance"));
        expect("derelicts placed survives", true, loaded.derelictsPlaced());
        expect("unique modules found survive", Arrays.asList("maw_organ"), loaded.uniques());
        expect("a new game has found none", 0, new State().uniques().size());
        expect("fittings survive", Arrays.asList("efficiency_overhaul"), loaded.frames().get(0).fittings());
        expect("decisions survive", Arrays.asList("drills"), loaded.frames().get(0).decisions());
        expect("decision time survives", -4242L, loaded.frames().get(0).decisionTaken().get("drills"));
        expect("trade log survives", "12 food", loaded.tradeLog().get(0).bought);
        expect("trade time survives", -9999L, loaded.tradeLog().get(0).at);
        expect("feat survives", 12L, loaded.feats().get(Feats.SYSTEMS));
        expect("module blueprints survive", Arrays.asList("small_tank"), loaded.blueprints());
        expect("frame blueprints survive", Arrays.asList("crate", "barge"), loaded.frameBlueprints());
        expect("job survives", 100f, loaded.jobs().get(0).paidGoods().get("metals"));
        expect("listing survives", "crate", loaded.shops().get("jangala").listings().get(0).model);
        Shop.ModuleListing mlBack = loaded.shops().get("jangala").modules().get(0);
        expect("a module for sale survives", "small_tank 10800.0", mlBack.type + " " + mlBack.price);
        expect("module survives", "small_tank", loaded.frames().get(0).modules().get(0).type);
        expect("module crew survives", 1, loaded.frames().get(0).modules().get(0).assigned);
        expect("embarked crew survives", 6, loaded.getEmbarked());
        expect("build survives", 3.5f, loaded.builds().get(0).done);
        expect("build payment survives", 20f, loaded.builds().get(0).paidGoods().get("supplies"));
        expect("what a build took from storage survives", "jangala 15.0", loaded.builds().get(0).taken.marketId + " "
                + fromzero.req.TakenCheck.back(loaded.builds().get(0).taken, "supplies", 20f));
        expect("what research took from storage survives", "jangala 2500.0", loaded.researchQueue().get(0).taken.marketId + " "
                + fromzero.req.TakenCheck.back(loaded.researchQueue().get(0).taken, "metals", 9000f));
        expect("a job paid from the cargo keeps nothing", null, loaded.jobs().get(0).taken);
        expect("starting flotilla flag survives", true, loaded.isFlotillaGiven());
        expect("cabin slots survive, empty ones too", Arrays.asList("fz_cot", "", "fz_ships_cat"), loaded.cabin());
        expect("dock gains survive", 12345L, loaded.dockGains().get("f:hegemony"));
        expect("furniture stocking survives", -999L, loaded.furnitureStocked().get("jangala"));
        expect("furniture tier survives", 3, loaded.cabinTier());
        expect("tariffs given back survive", 120f, loaded.tariffBack().get("fz_star_chart"));
        expect("recovery cargo time survives", -555L, loaded.recoveryCargo().get("fz_trophy_shelf"));
        expect("last undock survives", -777L, loaded.lastUndock());
        fromzero.production.ProdJob pjBack = loaded.production().get(0);
        expect("a Production line survives", "ship wolf 3 1250.0 30000.0 module_9", pjBack.kind + " " + pjBack.spec + " "
                + pjBack.count + " " + pjBack.done + " " + pjBack.paid + " " + pjBack.forge);
        expect("no control characters in the save", true, xml.chars().noneMatch(ch -> ch < 32 && ch != 10
                && ch != 13 && ch != 9));
    }

    /** 0.9.0 (FZ-47): the cabin's files, every piece's item and shared-list rows, the lines, slots by tier. */
    private static void checkCabin() throws Exception {
        fromzero.cabin.CabinDefs d = fromzero.cabin.CabinDefs.parse(json(fromzero.cabin.CabinDefs.JSON),
                csv(fromzero.cabin.CabinDefs.CSV));
        fromzero.cabin.CabinDefs.set(d);
        // 0.9.2 (the author: three slots at base, research adds more later).
        expect("tier 0 cabin slots", 3, d.slots(0));
        expect("slots past the last tier", 13, d.slots(40));
        // 0.9.2: every kind has a spot in the cabin picture, inside the picture.
        for (String kind : d.kindNames.keySet()) {
            expect(kind + " has a spot in the picture", true, d.spots.containsKey(kind) && !d.spots.get(kind).isEmpty());
        }
        for (Map.Entry<String, List<float[]>> e : d.spots.entrySet()) {
            for (float[] s : e.getValue()) {
                expect(e.getKey() + " spot is inside the picture", true, s[0] > 0f && s[0] < 1f && s[1] > 0f && s[1] < 1f
                        && s[2] > 0f && s[2] < 0.5f);
            }
        }
        expect("pieces with cabin effects", 70, d.defs.size());
        // 1.6.0 (FZ-130, the author: "Start out each item at 100% power"): research raises it from there.
        expect("power before any research", 1.0f, d.power(1));
        expect("power past the last tier", 3.0f, d.power(9));
        JSONArray items = csv("data/campaign/special_items.csv");
        JSONArray shared = csv("data/config/oddisz_commons/furniture.csv");
        Set<String> itemIds = new HashSet<>();
        Map<String, JSONObject> rareItems = new HashMap<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject row = items.getJSONObject(i);
            // 0.26.0 (FZ-104): a module as cargo is no furniture.
            if (fromzero.flotilla.ModuleItem.ID.equals(row.getString("id"))) continue;
            if (row.getString("id").startsWith(fromzero.flotilla.ModuleItem.RARE)) {
                rareItems.put(row.getString("id").substring(fromzero.flotilla.ModuleItem.RARE.length()), row);
                continue;
            }
            itemIds.add(row.getString("id"));
            expect(row.getString("id") + " is shared furniture", "oddiszcommons.furniture.FurnitureItemPlugin",
                    row.getString("plugin"));
            expect(row.getString("id") + " is one cargo space", "1", row.getString("cargo space"));
        }
        // 0.26.0 (FZ-104): each rare module is an item of its own, with its own inventory icon.
        for (fromzero.flotilla.Modules.Type t : fromzero.flotilla.Modules.get().allTypes()) {
            JSONObject row = rareItems.remove(t.id);
            expect(t.id + ": an item only for a rare module", t.rare, row != null);
            if (row == null) continue;
            expect(t.id + ": the item's name", t.name, row.getString("name"));
            expect(t.id + ": the item's plugin", "fromzero.flotilla.ModuleItem", row.getString("plugin"));
            expect(t.id + ": its own icon", "graphics/icons/cargo/from_zero/rare_" + t.id + ".png", row.getString("icon"));
            expect(t.id + ": the icon file", true, new java.io.File(row.getString("icon")).isFile());
        }
        expect("items for unknown rare modules", 0, rareItems.size());
        Set<String> sharedIds = new HashSet<>();
        for (int i = 0; i < shared.length(); i++) {
            JSONObject row = shared.getJSONObject(i);
            sharedIds.add(row.getString("id"));
            expect(row.getString("id") + " has a kind with a name", true,
                    d.kindNames.containsKey(row.getString("kind")));
        }
        int drops = 0;
        Set<String> kindsUsed = new HashSet<>();
        Set<String> whenUsed = new HashSet<>();
        for (fromzero.cabin.CabinDefs.Def def : d.defs.values()) {
            boolean own = def.id.startsWith("fz_");
            expect(def.id + ": only From Zero's own pieces drop", own, def.drops());
            if (own) {
                drops++;
                expect(def.id + " has an item", true, itemIds.contains(def.id));
                expect(def.id + " is in the shared list", true, sharedIds.contains(def.id));
            }
            for (fromzero.cabin.CabinDefs.Effect e : def.effects) kindsUsed.add(e.kind);
            if (!def.when.isEmpty()) whenUsed.add(def.when);
            for (float power : CABIN_POWERS) {
                for (String line : linesOf(def, power)) {
                    expect(def.id + " says less, never fewer", false, line.contains("fewer"));
                    expect(def.id + " line is plain ASCII", true, line.chars().allMatch(c -> c >= 32 && c < 127));
                    // 1.6.0 (FZ-130, the author: "I want to avoid floats instead of integers").
                    expect(def.id + " line has whole numbers only", false, line.matches(".*\\d\\.\\d.*"));
                }
            }
        }
        // 0.9.1: Captain's Quarters' set: 5 pieces in each of the 10 kinds.
        Map<String, Integer> perKind = new HashMap<>();
        for (int i = 0; i < shared.length(); i++) perKind.merge(shared.getJSONObject(i).getString("kind"), 1, Integer::sum);
        expect("10 kinds", 10, perKind.size());
        for (Map.Entry<String, Integer> k : perKind.entrySet()) expect("5 pieces of kind " + k.getKey(), 5, k.getValue());
        expect("From Zero's own pieces", 50, drops);
        expect("every item has cabin effects", true, d.defs.keySet().containsAll(itemIds));
        expect("every effect kind is used", fromzero.cabin.CabinDefs.KINDS.keySet(), kindsUsed);
        Set<String> allWhen = new HashSet<>(fromzero.cabin.CabinDefs.FLEET_WHEN);
        allWhen.addAll(fromzero.cabin.CabinDefs.BATTLE_WHEN);
        expect("every occasion is used", allWhen, whenUsed);
        expect("star chart line", "Refunds 15% of tariffs at independent markets, up to 20,000 credits a month",
                linesOf(d.def("fz_star_chart"), 1f).get(0));
        expect("banner line names the faction", "Refunds 30% of tariffs at {hegemony} markets, up to 50,000 credits a month",
                linesOf(d.def("fz_hegemony_banner"), 1f).get(0));
        expect("cot line", "+4% top speed for the leader ship for the first 150 seconds of a battle",
                linesOf(d.def("fz_cot"), 1f).get(0));
        // The author's own example: "Cryo bunk" should be +3% time flow at 100%.
        for (int i = 0; i < CABIN_POWERS.length; i++) {
            float p = CABIN_POWERS[i];
            expect("cryo bunk at " + p, new int[] {3, 5, 6, 9, 12, 18}[i] + 0f, d.def("fz_cryo_bunk").effects.get(0).powered(p));
            expect("contacts at " + p, new int[] {1, 1, 2, 2, 3, 4}[i] + 0f, d.def("fz_logbook").effects.get(0).powered(p));
            expect("organics at " + p, new int[] {75, 94, 113, 150, 188, 263}[i] + 0f, d.def("lls_grow_lamps").effects.get(0).powered(p));
        }
        // 1.8.2 (FZ-137): every ship gets the crew it needs, and the same share of it when the fleet has too little.
        expect("crew for every ship", "[150.0, 280.0, 75.0, 12.0]", java.util.Arrays.toString(
                fromzero.hullmods.FleetRules.crewShares(643f, new float[] {150f, 280f, 75f, 12f})));
        expect("crew shared out", "[50.0, 10.0, 0.0]", java.util.Arrays.toString(
                fromzero.hullmods.FleetRules.crewShares(60f, new float[] {100f, 20f, 0f})));
        expect("no crew, no needs", "[0.0]", java.util.Arrays.toString(
                fromzero.hullmods.FleetRules.crewShares(0f, new float[] {0f})));
        expect("strip light is on the campaign map only", "+7% sensor range while Go Dark is on",
                linesOf(d.def("fz_strip_light"), 1f).get(0));
        expect("red lamp line", "+7% sensor range while the transponder is off", linesOf(d.def("fz_red_lamp"), 1f).get(0));
        // The month's goods never put the fleet over its capacity: what doesn't fit is named.
        Map<String, Integer> missed = new java.util.LinkedHashMap<>();
        expect("a month with room", "+50 Supplies.", fromzero.cabin.CabinWatch.monthText(Arrays.asList("+50 Supplies"), missed));
        missed.put("Fuel", 100);
        expect("a month with full tanks", "+50 Supplies. There was no room for 100 Fuel.",
                fromzero.cabin.CabinWatch.monthText(Arrays.asList("+50 Supplies"), missed));
        missed.put("Supplies", 20);
        expect("a month with no room at all", "there was no room for 100 Fuel and 20 Supplies.",
                fromzero.cabin.CabinWatch.monthText(new ArrayList<>(), missed));
        // The author's own numbers for the goods at 100%.
        Map<String, Integer> goods = new HashMap<>();
        goods.put("luxury_goods", 50); goods.put("organics", 75); goods.put("lobster", 50); goods.put("food", 100);
        goods.put("domestic_goods", 80); goods.put("supplies", 50); goods.put("fuel", 100);
        Set<String> made = new HashSet<>();
        for (fromzero.cabin.CabinDefs.Def def : d.defs.values()) {
            for (fromzero.cabin.CabinDefs.Effect e : def.effects) {
                if ("yield".equals(e.kind)) {
                    expect(def.id + " makes " + e.arg, goods.get(e.arg) + 0f, e.powered(1f));
                    made.add(e.arg);
                }
                if ("tariff".equals(e.kind)) expect(def.id + " refunds up to 20,000 or more", true, e.cap >= 20000f);
                boolean combat = e.scope() == fromzero.cabin.CabinDefs.Scope.LEADER;
                expect(def.id + ": no battle effect waits for something on the campaign map", false,
                        combat && fromzero.cabin.CabinDefs.FLEET_WHEN.contains(def.when));
            }
        }
        expect("every good on the author's list", goods.keySet(), made);
        expect("dartboard line", "+4,000 experience each month for each officer below level 3",
                linesOf(d.def("fz_dartboard"), 1f).get(0));
        expect("logbook line", "+1 to your contact limit", linesOf(d.def("fz_logbook"), 1f).get(0));
        expect("model destroyer line", "Recovered destroyers have 1 less d-mod", linesOf(d.def("fz_model_destroyer"), 1f).get(0));
        expect("model destroyer at the top", "Recovered destroyers have 4 less d-mods",
                linesOf(d.def("fz_model_destroyer"), 6f).get(0));
        expect("bonsai line", "15% of crew lost in a battle come back, up to 500, if none of your ships are destroyed",
                linesOf(d.def("fz_bonsai"), 1f).get(0));
        expect("writing desk line", "+3 relationship with your contacts at markets you dock at, once every 30 days",
                linesOf(d.def("fz_writing_desk"), 1f).get(0));
        expect("typewriter line", "+3 relationship with your trade contacts at markets you dock at, once every 15 days",
                linesOf(d.def("fz_typewriter"), 1f).get(0));
        expect("trophy shelf line", "Recovered low tech ships come with 30 [supplies], once every 30 days",
                linesOf(d.def("fz_trophy_shelf"), 1f).get(0));
        expectThrows("an amount that is no whole number", () -> fromzero.cabin.CabinDefs.parse(
                json(fromzero.cabin.CabinDefs.JSON), rows("x,,,sensor,2.7,,,,,,")));
        // 0.28.0 (FZ-116, the author: "more than 100% off"): with every node (600%) no cut reaches 100%.
        for (fromzero.cabin.CabinDefs.Def def : d.defs.values()) {
            for (fromzero.cabin.CabinDefs.Effect e : def.effects) {
                if (!fromzero.cabin.CabinDefs.CUTS.contains(e.kind)) continue;
                float strong = e.powered(6f);
                expect(def.id + " " + e.kind + " at 600% stays under 90%", true, strong > 0f && strong < 90f);
                expect(def.id + " " + e.kind + " still grows", true, strong > e.powered(1f));
            }
        }
        expect("a banner's 180% off is 86%", 86f, d.def("fz_hegemony_banner").effects.get(0).powered(6f));
        expect("tariff caps are not scaled", 20000f, d.def("fz_star_chart").effects.get(0).cap);
        expect("tier of the start hull", 0, Leader.tierOf("fz_leader_t0"));
        expect("tier 12", 12, Leader.tierOf("fz_leader_t12_b"));
        expect("no tier in the id", 0, Leader.tierOf("fz_leader"));
        expectThrows("an effect that can't have the occasion", () -> fromzero.cabin.CabinDefs.parse(
                json(fromzero.cabin.CabinDefs.JSON), rows("x,,opening,sensor,5,,,,,,")));
        expectThrows("an unknown effect", () -> fromzero.cabin.CabinDefs.parse(json(fromzero.cabin.CabinDefs.JSON),
                rows("x,,,jump,5,,,,,,")));
        expectThrows("a yield with no commodity", () -> fromzero.cabin.CabinDefs.parse(
                json(fromzero.cabin.CabinDefs.JSON), rows("x,,,yield,5,,,,,,")));
        expectThrows("a tariff with no cap", () -> fromzero.cabin.CabinDefs.parse(
                json(fromzero.cabin.CabinDefs.JSON), rows("x,,,tariff,25,,independent,,,,")));
        expectThrows("experience for no one", () -> fromzero.cabin.CabinDefs.parse(
                json(fromzero.cabin.CabinDefs.JSON), rows("x,,,xp,100,,crew,,,,")));
        expectThrows("a d-mod group that does not exist", () -> fromzero.cabin.CabinDefs.parse(
                json(fromzero.cabin.CabinDefs.JSON), rows("x,,,recovery_dmods,1,,battleship,,,,")));
    }

    /** The furniture power before any research and after each cabin node. */
    private static final float[] CABIN_POWERS = {1f, 1.5f, 2f, 3f, 4f, 6f};

    private static List<String> linesOf(fromzero.cabin.CabinDefs.Def def, float power) {
        List<String> out = new ArrayList<>();
        fromzero.cabin.CabinDefs.Names names = new fromzero.cabin.CabinDefs.Names() {
            @Override
            public String commodity(String id) {
                return "[" + id + "]";
            }

            @Override
            public String faction(String id) {
                return "{" + id + "}";
            }
        };
        for (fromzero.cabin.CabinDefs.Effect e : def.effects) {
            out.add(fromzero.cabin.CabinDefs.line(e, def.when, power, names));
        }
        return out;
    }

    private static JSONArray rows(String row) throws Exception {
        return parseCsv("id,rarity,when,effect,amount,cap,arg,effect2,amount2,cap2,arg2\n" + row + "\n");
    }

    private static JSONArray csv(String path) throws Exception {
        return parseCsv(new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8));
    }

    /** A CSV as the game reads it: a JSON object per row keyed by the header, quoted cells allowed. */
    private static JSONArray parseCsv(String text) throws Exception {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString());
                cell.setLength(0);
                if (!(row.size() == 1 && row.get(0).isEmpty())) rows.add(row);
                row = new ArrayList<>();
            } else {
                cell.append(c);
            }
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            rows.add(row);
        }
        JSONArray out = new JSONArray();
        List<String> head = rows.get(0);
        for (int r = 1; r < rows.size(); r++) {
            JSONObject o = new JSONObject();
            for (int c = 0; c < head.size(); c++) o.put(head.get(c), c < rows.get(r).size() ? rows.get(r).get(c) : "");
            out.put(o);
        }
        return out;
    }

    private static void checkDayNumber() {
        int last = Clock.dayNumber(206, 12, 31);
        int next = Clock.dayNumber(207, 1, 1);
        expect("new cycle is a new day", true, next != last);
        expect("same date, same number", Clock.dayNumber(206, 3, 15), Clock.dayNumber(206, 3, 15));
        expect("days only go up", true, Clock.dayNumber(206, 3, 16) > Clock.dayNumber(206, 3, 15));
        expect("months only go up", true, Clock.dayNumber(206, 4, 1) > Clock.dayNumber(206, 3, 31));
    }

    // ---- Helpers ----

    private interface Thrower {
        void run() throws Exception;
    }

    private static void expectThrows(String what, Thrower t) {
        try {
            t.run();
            fail(what + ": no error");
        } catch (Exception expected) {
            // Wanted.
        }
    }

    private static void fail(String what) {
        failures++;
        System.err.println("FAIL " + what);
    }

    private static void expect(String what, Object want, Object got) {
        if (want instanceof Float && got instanceof Float && Math.abs((Float) want - (Float) got) < 0.001f) return;
        if (want == null ? got != null : !want.equals(got)) {
            failures++;
            System.err.println("FAIL " + what + ": wanted " + want + ", got " + got);
        }
    }

    /** A player made of plain fields. */
    private static final class FakePlayer implements Player {
        float credits;
        final Map<String, Float> goods = new HashMap<>();
        final Map<String, Integer> itemCounts = new HashMap<>();
        final Map<String, Integer> shipCounts = new HashMap<>();
        long systems;
        long battles;
        long kills;
        boolean flagSet;
        int lvl;

        static FakePlayer rich() {
            FakePlayer p = new FakePlayer();
            p.credits = 5000f;
            p.goods.put("metals", 100f);
            p.itemCounts.put("corrupted_nanoforge", 1);
            p.shipCounts.put("radiant", 1);
            p.systems = 20;
            p.battles = 5;
            p.kills = 20;
            p.flagSet = true;
            p.lvl = 10;
            return p;
        }

        @Override
        public float credits() {
            return credits;
        }

        @Override
        public void addCredits(float amount) {
            credits += amount;
        }

        @Override
        public float commodity(String id) {
            Float f = goods.get(id);
            return f == null ? 0f : f;
        }

        @Override
        public void addCommodity(String id, float amount) {
            goods.put(id, commodity(id) + amount);
        }

        @Override
        public String commodityName(String id) {
            return id;
        }

        @Override
        public int items(String id) {
            Integer i = itemCounts.get(id);
            return i == null ? 0 : i;
        }

        @Override
        public void addItems(String id, int count) {
            itemCounts.put(id, items(id) + count);
        }

        @Override
        public String itemName(String id) {
            return id;
        }

        @Override
        public int ships(String hullId) {
            Integer i = shipCounts.get(hullId);
            return i == null ? 0 : i;
        }

        @Override
        public void giveUpShips(String hullId, int count) {
            shipCounts.put(hullId, ships(hullId) - count);
        }

        @Override
        public void addShips(String hullId, int count) {
            shipCounts.put(hullId, ships(hullId) + count);
        }

        @Override
        public String hullName(String hullId) {
            return hullId;
        }

        @Override
        public long feat(String key) {
            if (Feats.SYSTEMS.equals(key)) return systems;
            if (Feats.BATTLES.equals(key)) return battles;
            if (Feats.KILLS.equals(key)) return kills;
            return 0L;
        }

        @Override
        public boolean flag(String key) {
            return flagSet;
        }

        @Override
        public int level() {
            return lvl;
        }
    }

    @SuppressWarnings("unused")
    private static List<String> list(String... s) {
        return new ArrayList<>(Arrays.asList(s));
    }
}
