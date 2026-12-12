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
        checkRequirements();
        checkGrades();
        checkTraitRolls();
        checkModules();
        checkStateRoundTrip();
        checkDayNumber();
        if (failures > 0) {
            System.err.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("RuntimeCheck passed");
    }

    private static JSONObject json(String path) throws Exception {
        String text = new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
        // The game's loader takes # comments; these files have none, so plain org.json is enough.
        return new JSONObject(text);
    }

    private static void checkCatalog() throws Exception {
        Catalog c = Catalog.parse(json(Catalog.FRAMES_PATH), json(Catalog.TRAITS_PATH));
        Catalog.set(c);
        expect("ten frame models", 10, c.models.size());
        expect("five tiers", 5, c.tiers.size());
        for (int t = 1; t <= 5; t++) expect("two models in tier " + t, 2, c.modelsOfTier(t).size());
        JSONObject graphics = json("data/config/settings.json").getJSONObject("graphics").getJSONObject("fz_frames");
        for (Catalog.Model m : c.allModels()) {
            expect("art key " + m.art + " is in settings.json", true, graphics.has(m.art));
        }
        expect("capacity grows with grade", true, c.capacityMult[7] > c.capacityMult[0]);
        expect("weight falls with grade", true, c.weightMult[7] < c.weightMult[0]);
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
                + "{\"storyPoints\": 1},"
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
        expect("story point spent", 1, rich.story);
        expect("feats are not taken", 20L, rich.feat("systems"));
        r.refund(rich);
        expect("credits back", 5000f, rich.credits);
        expect("metals back", 100f, rich.goods.get("metals"));
        expect("item back", 1, rich.items("corrupted_nanoforge"));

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
        expect("credits line", "Credits: 1,000 (you have 5,000)", lines.get(0).text);
        expect("scaled credits", 2000f, r.scaled(2f).credits());
        expect("number format", "1,234,567", Requirement.num(1234567f));
    }

    private static void checkGrades() {
        Catalog.Model raft = Catalog.get().model("raft");
        List<String> traits = Arrays.asList("light", "cramped");
        Map<String, Integer> steps = new HashMap<>();
        steps.put("weight", 9);
        expect("raft weight B", 4, raft.grade("weight"));
        expect("light and nine steps clamp at S+", Catalog.MAX_GRADE, Frame.grade(raft, traits, steps, "weight"));
        expect("cramped takes capacity D to E", 1, Frame.grade(raft, traits, steps, "capacity"));
        expect("raft capacity at C", 40f, Frame.value(raft, Catalog.CAPACITY, 3));
        expect("grade name", "S+", Catalog.grade(7));
    }

    private static void checkTraitRolls() {
        Random random = new Random(1);
        Catalog c = Catalog.get();
        int[] counts = new int[3];
        for (int i = 0; i < 2000; i++) {
            List<String> t = Frames.rollTraits(random);
            counts[t.size()]++;
            Set<String> props = new HashSet<>();
            int plain = 0;
            for (String id : t) {
                Catalog.Trait tr = c.trait(id);
                if (tr.shifts.isEmpty()) plain++;
                for (String p : tr.shifts.keySet()) {
                    if (!props.add(p)) {
                        fail("two traits on one property: " + t);
                    }
                }
            }
            if (plain > 1) fail("two price traits: " + t);
        }
        expect("some frames have no traits", true, counts[0] > 400);
        expect("some have two", true, counts[2] > 200);
    }

    private static Frame frame(String id, String model, String... types) {
        Frame f = new Frame();
        f.id = id;
        f.model = model;
        f.name = id;
        for (int i = 0; i < types.length; i++) {
            fromzero.flotilla.Module m = new fromzero.flotilla.Module();
            m.id = id + "_m" + i;
            m.type = types[i];
            m.assigned = fromzero.flotilla.Modules.get().type(types[i]).crew;
            f.modules().add(m);
        }
        return f;
    }

    private static void checkModules() throws Exception {
        fromzero.flotilla.Modules mods = fromzero.flotilla.Modules.parse(json(fromzero.flotilla.Modules.PATH),
                Catalog.get().models.keySet());
        fromzero.flotilla.Modules.set(mods);
        expect("eight modules", 8, mods.types.size());
        JSONObject graphics = json("data/config/settings.json").getJSONObject("graphics").getJSONObject("fz_modules");
        for (fromzero.flotilla.Modules.Type t : mods.allTypes()) {
            expect("module art key " + t.art + " is in settings.json", true, graphics.has(t.art));
        }
        // The starting frame fits its modules and houses its crew.
        Frame start = frame("start", mods.startFrame, mods.startModules.toArray(new String[0]));
        int used = fromzero.flotilla.Flotilla.usedWeight(start, null);
        expect("starting modules fit the starting frame", true, used <= fromzero.flotilla.Flotilla.capacity(start));
        List<Frame> one = new ArrayList<>();
        one.add(start);
        fromzero.flotilla.Flotilla.Totals t = fromzero.flotilla.Flotilla.totals(one);
        expect("starting frame houses the starting crew", true, t.housing >= mods.startEmbarked);
        expect("starting crew fills every module", true, t.working <= mods.startEmbarked);
        // Two haulers beside a fuel tank: 100 each plus 10% (Fuel-fed loaders).
        expect("start cargo with Fuel-fed loaders", 220f, t.cargo);
        expect("start fuel", 100f, t.fuel);
        expect("start crew space", 50f, t.crew);

        // Strength follows the crew.
        Frame half = frame("half", "barge", "large_hauler");
        half.modules().get(0).assigned = 1;
        expect("half crew, half strength", 0.5f, fromzero.flotilla.Flotilla.strength(half.modules().get(0)));
        List<Frame> two = new ArrayList<>();
        two.add(half);
        // A frame of one kind (one module is not enough for Dedicated): 350 x 0.5.
        expect("half-crewed large hauler", 175f, fromzero.flotilla.Flotilla.totals(two).cargo);
        // Dedicated: two haulers alone on a frame, +20%.
        Frame ded = frame("ded", "barge", "small_hauler", "small_hauler");
        List<Frame> d = new ArrayList<>();
        d.add(ded);
        expect("dedicated frame +20%", 240f, fromzero.flotilla.Flotilla.totals(d).cargo);
        // Convoy: haulers on 3 frames, +10% each (and Dedicated on the two-hauler frames).
        List<Frame> convoy = new ArrayList<>();
        convoy.add(frame("c1", "raft", "small_hauler"));
        convoy.add(frame("c2", "raft", "small_hauler"));
        convoy.add(frame("c3", "raft", "small_hauler"));
        expect("convoy +10% on three frames", 330f, fromzero.flotilla.Flotilla.totals(convoy).cargo);
        // Living decks: berthing beside quarters +15%; quarters house 5 more.
        Frame living = frame("liv", "barge", "small_berthing", "small_quarters");
        List<Frame> l = new ArrayList<>();
        l.add(living);
        fromzero.flotilla.Flotilla.Totals lt = fromzero.flotilla.Flotilla.totals(l);
        expect("living decks +15%", 58f, lt.crew);
        expect("barge 11 plus quarters 5", 16, lt.housing);
        // Fill puts spare crew where it is missing, no more than asked.
        Frame empty = frame("empty", "barge", "large_hauler", "small_tank");
        for (fromzero.flotilla.Module m : empty.modules()) m.assigned = 0;
        List<Frame> e = new ArrayList<>();
        e.add(empty);
        expect("fill places 2 of 3 missing", 2, fromzero.flotilla.Flotilla.fill(2, e));
        expect("spare after fill", 1, fromzero.flotilla.Flotilla.spare(3, e));
        fromzero.flotilla.Build b = new fromzero.flotilla.Build();
        b.type = "small_hauler";
        b.done = 5f;
        expect("15 crew-days left at 3 a day", 5f, fromzero.flotilla.Flotilla.daysLeft(b, 3));
        expectThrows("module in a missing family", () -> fromzero.flotilla.Modules.parse(new JSONObject(
                "{\"families\":[],\"modules\":[{\"id\":\"x\",\"name\":\"X\",\"family\":\"nope\",\"weight\":1,"
                        + "\"crew\":0,\"amount\":1,\"work\":1,\"art\":\"x\"}],\"synergies\":[],"
                        + "\"housingPerCapacity\":8,\"salaryShare\":0.5,\"removeRefund\":0.25,"
                        + "\"start\":{\"frame\":\"raft\",\"modules\":[],\"embarked\":0}}"), null));
    }

    private static void checkStateRoundTrip() {
        State state = new State();
        expect("first id", "frame_1", state.newId("frame"));
        state.setLeaderMemberId("member_42");
        Frame f = new Frame();
        f.id = "frame_7";
        f.model = "barge";
        f.name = "Hope";
        f.traits().add("roomy");
        f.steps().put("fuel", 2);
        state.frames().add(f);
        state.feats().put(Feats.SYSTEMS, 12L);
        state.setCrews(2);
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
        state.shops().put("jangala", s);
        fromzero.flotilla.Module mod = new fromzero.flotilla.Module();
        mod.id = "module_9";
        mod.type = "small_tank";
        mod.assigned = 1;
        f.modules().add(mod);
        state.setEmbarked(6);
        fromzero.flotilla.Build build = new fromzero.flotilla.Build();
        build.id = "build_2";
        build.frameId = "frame_7";
        build.type = "small_quarters";
        build.done = 3.5f;
        build.paidGoods().put("supplies", 20f);
        state.builds().add(build);
        state.setFlotillaGiven(true);

        XStream xstream = new XStream(new DomDriver());
        String xml = xstream.toXML(state);
        Object back = xstream.fromXML(xml);
        expect("state comes back as State", true, back instanceof State);
        State loaded = (State) back;
        expect("leader id survives", "member_42", loaded.getLeaderMemberId());
        expect("ids keep counting after a load", "frame_2", loaded.newId("frame"));
        expect("frame survives", "Hope", loaded.frames().get(0).name);
        expect("frame trait survives", "roomy", loaded.frames().get(0).traits().get(0));
        expect("frame step survives", 2, loaded.frames().get(0).steps().get("fuel"));
        expect("feat survives", 12L, loaded.feats().get(Feats.SYSTEMS));
        expect("crews survive", 2, loaded.getCrews());
        expect("job survives", 100f, loaded.jobs().get(0).paidGoods().get("metals"));
        expect("listing survives", "crate", loaded.shops().get("jangala").listings().get(0).model);
        expect("module survives", "small_tank", loaded.frames().get(0).modules().get(0).type);
        expect("module crew survives", 1, loaded.frames().get(0).modules().get(0).assigned);
        expect("embarked crew survives", 6, loaded.getEmbarked());
        expect("build survives", 3.5f, loaded.builds().get(0).done);
        expect("build payment survives", 20f, loaded.builds().get(0).paidGoods().get("supplies"));
        expect("starting flotilla flag survives", true, loaded.isFlotillaGiven());
        expect("no control characters in the save", true, xml.chars().noneMatch(ch -> ch < 32 && ch != 10
                && ch != 13 && ch != 9));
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
        int story;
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
            p.story = 2;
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
        public int storyPoints() {
            return story;
        }

        @Override
        public void spendStoryPoints(int points, String why) {
            story -= points;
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
