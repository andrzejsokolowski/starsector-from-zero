package fromzero.ui;

import java.awt.Color;
import java.util.List;
import java.util.Map;

import org.lwjgl.input.Keyboard;

import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.util.Misc;

import fromzero.State;
import fromzero.flotilla.Crew;
import fromzero.flotilla.Flotilla;
import fromzero.flotilla.Modules;
import fromzero.flotilla.Stores;
import fromzero.frames.Frames;

/**
 * 0.11.0 (FZ-25): the Stores page. Left: stability, what people use, the room in the stores and the Trading Posts. Right:
 * every good with its stock, what is used and made a month, and its minimum and maximum.
 */
final class StoresBoard {

    private static final float M = 20f;
    private static final float LEFT_W = 300f;
    private static final float ROW_H = 30f;

    private final FromZeroPage.Panel p;
    private int skip;

    StoresBoard(FromZeroPage.Panel p) {
        this.p = p;
    }

    void build(float top) {
        float width = p.width();
        float height = p.height() - 60f;
        State s = State.get();
        Map<String, Float> stock = s.stores();
        Modules mods = Modules.get();

        // ---- Left: stability, people, room ----
        float x = M;
        float w = LEFT_W;
        float y = top + 4f;
        p.section("Stability", x, y, w);
        y += Canvas.SECTION_H;
        p.panelBox(x, y, w, height - y);
        float ix = x + 8f;
        float iw = w - 16f;
        y += 8f;
        float stability = Stores.stability();
        Color sc = stability >= mods.stabilityBase ? Misc.getPositiveHighlightColor()
                : stability >= mods.stabilityBase - 2f ? Misc.getHighlightColor() : Misc.getNegativeHighlightColor();
        // 0.11.1 (FZ-25 Changes): one label, so the number and "of 10" share a line.
        String now = FrameCard.num(stability);
        com.fs.starfarer.api.ui.LabelAPI st = p.label(now + " of " + FrameCard.num(mods.stabilityMax),
                Misc.getGrayColor(), ix, y, iw, 36f, Alignment.LMID, Fonts.INSIGNIA_LARGE);
        st.setHighlight(now);
        st.setHighlightColor(sc);
        p.tip(ix, y, iw, 36f, stabilityLines());
        y += 40f;
        // 0.12.0 (FZ-27): what it does now, and the mutiny risk while it is at 0.
        int work = Math.round(Stores.work(stability) * 100f);
        float wy = y;
        p.marked("Production and research speed: " + (work > 100 ? Canvas.green(work + "%") : work < 100 ? Canvas.red(work + "%")
                : work + "%"), Misc.getTextColor(), ix, y, iw);
        y += 20f;
        int zero = s.stabilityZeroDays();
        float mutinyAt = fromzero.RuleHooks.mutinyAt();
        String low = mutinyAt > 0f ? FrameCard.num(mutinyAt) + " stability or lower" : "0 stability";
        if (stability <= mutinyAt + 0.0001f && Crew.embarked() > 0) {
            int risk = Math.round(fromzero.flotilla.Mutiny.chance(zero + 1) * 100f);
            p.marked("Mutiny risk: " + Canvas.red(risk + "% a day") + (zero > 0 ? " (" + zero + (zero == 1 ? " day" : " days")
                    + " at " + low + ")" : ""),
                    Misc.getTextColor(), ix, y, iw);
            y += 20f;
        }
        p.tip(ix, wy, iw, y - wy, "Production and research: +" + Math.round(mods.stabilityStep * 100f)
                + "% for every point of stability above " + FrameCard.num(mods.stabilityBase) + ", -"
                + Math.round(mods.stabilityStep * 100f) + "% for every point below.", "At " + low + " your crew can mutiny, and it gets more"
                + " likely every day. Mutinies kill crew, and after " + mods.mutinyFrameAfterDays
                + " days they can also wreck a frame.");
        // 0.27.2 (FZ-110): how much of its production the fleet can run.
        int cells = Stores.productionCells(Frames.owned());
        if (cells > 0) {
            String most = FrameCard.num(mods.productionCells);
            float running = Stores.running(cells);
            p.marked("Production: " + (running < 1f ? Canvas.red(String.valueOf(cells)) : String.valueOf(cells)) + " / "
                    + most + " cells" + (running < 1f ? ", " + Canvas.red(Math.round(running * 100f) + "% speed") : ""),
                    Misc.getTextColor(), ix, y, iw);
            p.tip(ix, y, iw, 20f, "Your fleet can run " + most + " cells of production modules at full speed. If you have more,"
                    + " all of them slow down.", "Modules without crew don't count.");
            y += 20f;
        }
        y += 4f;

        p.section("Usage/month", ix, y, iw);
        y += Canvas.SECTION_H + 6f;
        Map<String, Float> people = Stores.peopleUse();
        for (Map.Entry<String, Float> e : people.entrySet()) {
            float have = get(stock, e.getKey());
            float months = e.getValue() > 0f ? have / e.getValue() : 0f;
            boolean shortNow = s.shortages().containsKey(e.getKey());
            String line = FrameCard.one(e.getValue()) + " " + Stores.name(e.getKey());
            String left = e.getValue() <= 0f ? "" : shortNow ? Canvas.red(", short!")
                    : ", " + (months < 1f ? Canvas.red(FrameCard.one(months) + " months left")
                            : FrameCard.one(months) + " months left");
            p.picture(FrameCard.commodityIcon(e.getKey()), ix, y, 20f, 20f);
            p.marked(line + left, Misc.getTextColor(), ix + 26f, y + 1f, iw - 26f);
            y += 22f;
        }
        java.util.List<String> useTip = new java.util.ArrayList<>();
        useTip.add("Your " + Crew.embarked() + " embarked crew use these goods from your stores.");
        // 0.26.0 (FZ-107): the miners' drugs, and what a shortage costs.
        java.util.List<fromzero.frames.Frame> owned = fromzero.frames.Frames.owned();
        int miners = Stores.miners(owned);
        if (miners > 0) for (Map.Entry<String, Float> e : mods.minerGoods.entrySet()) {
            useTip.add("The crew in your Mining Drone Bays use " + FrameCard.one(e.getValue() * miners) + " "
                    + Stores.name(e.getKey()) + ". They mine " + Math.round(mods.minerShort * 100f) + "% less without them.");
        }
        int fed = fromzero.flotilla.Rares.fed(owned);
        if (fed > 0) useTip.add("The " + fed + " crew living in Cryo Quarters don't use anything.");
        // 0.13.0 (FZ-64): decisions such as Extra rations use goods too.
        for (Map.Entry<String, Float> e : Stores.decisionGoods(fromzero.frames.Frames.owned()).entrySet()) {
            useTip.add(FrameCard.one(e.getValue()) + " " + Stores.name(e.getKey()) + " of that goes to your captains' decisions.");
        }
        useTip.add("If you run out of something, stability goes down.");
        p.tip(ix, y - 22f * people.size(), iw, 22f * people.size(), useTip.toArray(new String[0]));
        y += 8f;

        p.section("Stores", ix, y, iw);
        y += Canvas.SECTION_H + 6f;
        float cap = Stores.capacity();
        float used = Stores.used(stock);
        p.marked((used > cap ? Canvas.red(FrameCard.num(used)) : FrameCard.num(used)) + " / " + FrameCard.num(cap)
                + " in your stores", Misc.getTextColor(), ix, y, iw);
        // 1.13.0 (FZ-145): the room mining and suction leave free.
        Map<String, Float> missing = Stores.missing(stock, s.stockMin());
        List<String> roomTip = new java.util.ArrayList<>();
        roomTip.add("Your Stores modules hold the goods your frames use. They're separate from your fleet's cargo.");
        roomTip.add("Mining and suction leave room for goods below your minimum"
                + (missing.isEmpty() ? "." : ": " + fromzero.flotilla.Extraction.list(missing) + "."));
        p.tip(ix, y, iw, 20f, roomTip.toArray(new String[0]));
        y += 22f;
        p.box(ix, y, iw, 6f, new Color(0, 0, 0, 255), Canvas.CARD_EDGE);
        if (cap > 0f) {
            p.box(ix + 1f, y + 1f, (iw - 2f) * Math.min(1f, used / cap), 4f,
                    used >= cap ? Misc.getNegativeHighlightColor() : Misc.getPositiveHighlightColor(), null);
        }
        y += 16f;
        float trade = Flotilla.totals(Frames.owned()).trade;
        if (trade > 0f) {
            p.marked("Your Trading Posts can sell " + Canvas.yellow(FrameCard.num(Stores.sellLeft()))
                    + " more goods this month (out of " + FrameCard.num(trade) + ").", Misc.getTextColor(), ix, y, iw);
        } else {
            int idle = posts();
            p.text(idle == 0 ? "You need a Trading Post to sell goods."
                    : idle == 1 ? "Your Trading Post has no crew, so it can't sell anything."
                    : "Your Trading Posts have no crew, so they can't sell anything.",
                    idle == 0 ? Misc.getGrayColor() : Misc.getNegativeHighlightColor(), ix, y, iw);
        }
        float tradeH = 36f;
        p.tip(ix, y, iw, tradeH, "While you're docked, your Trading Posts sell everything above the maximum you set, for "
                + Math.round(Stores.sellShare() * 100f) + "% of the market's price.",
                trade > 0f ? "Together they can sell up to " + FrameCard.num(trade) + " goods a month." : NO_POST,
                "Your stores also buy goods that are below your minimum. You pay the market's price plus "
                        + Math.round(Stores.buyTariffMult() * 100f) + "% of its tariff.");
        y += tradeH + 8f;

        // 0.14.0 (FZ-26): the last trades, newest first, as many as fit.
        p.section("Trade log", ix, y, iw);
        y += Canvas.SECTION_H + 6f;
        java.util.List<fromzero.flotilla.TradeEntry> log = s.tradeLog();
        if (log.isEmpty()) {
            p.text("You haven't traded anything yet.", Misc.getGrayColor(), ix, y, iw);
        }
        float logBottom = height - 8f;
        for (fromzero.flotilla.TradeEntry e : log) {
            if (y + 40f > logBottom) break;
            com.fs.starfarer.api.campaign.CampaignClockAPI when = com.fs.starfarer.api.Global.getSector().getClock()
                    .createClock(e.at);
            String date = when.getShortMonthString() + " " + when.getDay();
            StringBuilder line = new StringBuilder(date + ", " + e.market + ":");
            if (e.bought != null && !e.bought.isEmpty()) {
                line.append(" bought ").append(e.bought).append(" for ")
                        .append(Canvas.red(Misc.getDGSCredits(e.spent)));
            }
            if (e.sold != null && !e.sold.isEmpty()) {
                if (e.bought != null && !e.bought.isEmpty()) line.append(";");
                line.append(" sold ").append(e.sold).append(" for ").append(Canvas.green(Misc.getDGSCredits(e.earned)));
            }
            line.append(".");
            y += Math.max(18f, p.marked(line.toString(), Misc.getTextColor(), ix, y, iw).autoSizeToWidth(iw)
                    .getHeight()) + 6f;
        }

        // ---- Right: goods ----
        float rx = M + LEFT_W + 20f;
        float rw = width - rx - M;
        float ry = top + 4f;
        p.section("Goods", rx, ry, rw);
        ry += Canvas.SECTION_H;
        p.panelBox(rx, ry, rw, height - ry);
        ry += 6f;
        float cName = rx + 36f;
        float cStock = rx + 190f;
        float cUsed = cStock + 80f;
        float cMade = cUsed + 100f;
        float cTrend = cMade + 100f;
        float cMin = cTrend + 80f;
        float cMax = cMin + 160f;
        Color head = Canvas.GOLD;
        p.text("In stock", head, cStock, ry, 80f);
        p.text("Used a month", head, cUsed, ry, 100f);
        p.text("Made a month", head, cMade, ry, 100f);
        p.text("Trend", head, cTrend, ry, 70f);
        p.tip(cTrend, ry, 70f, 18f, "How much you make each month minus how much you use.");
        p.label("Minimum", head, cMin, ry, 150f, 18f, Alignment.MID, Fonts.DEFAULT_SMALL);
        p.label("Maximum", head, cMax, ry, 150f, 18f, Alignment.MID, Fonts.DEFAULT_SMALL);
        String keys = "Click the number to type a new one. + and - change it by 10, or by 1 with Ctrl and 100 with Shift.";
        p.tip(cMin, ry, 150f, 18f, "If you have less than this, your stores buy more at any market you dock at. Your own colonies"
                + " don't charge a tariff.",
                "Builds, orders and research can also use goods from your stores, but they always leave you this much.", keys);
        p.tip(cMax, ry, 150f, 18f, "If you have more than this, your Trading Posts sell the rest while you're docked.", NO_POST, keys);
        ry += 24f;

        // 0.27.0 (FZ-111): one maximum for every good.
        p.text("Maximum for all other goods", Misc.getGrayColor(), cName, ry + 4f, cMin - cName);
        limit(Stores.ALL, "max", Stores.max(Stores.ALL), cMax, ry);
        ry += ROW_H + 2f;

        // 0.27.0 (FZ-111): what is really used and made with the goods and room there are.
        Map<String, Float>[] rates = Stores.productionRates();
        Stores.Tick real = Stores.rateNow();
        List<String> goods = Stores.goods();
        int fit = Math.max(1, (int) ((height - ry - 34f) / ROW_H));
        skip = Math.max(0, Math.min(skip, goods.size() - fit));
        for (int i = skip; i < goods.size() && i < skip + fit; i++) {
            String id = goods.get(i);
            float gy = ry + (i - skip) * ROW_H;
            p.box(rx + 6f, gy, rw - 12f, ROW_H - 3f, Canvas.ROW, null);
            p.picture(FrameCard.commodityIcon(id), rx + 10f, gy + 2f, 22f, 22f);
            p.text(cap(Stores.name(id)), Misc.getTextColor(), cName, gy + 4f, 150f);
            float have = get(stock, id);
            boolean below = have < Stores.min(id) - 0.5f;
            // 0.12.0: supplies and fuel made go straight to the fleet's cargo and tanks, never into the stores.
            boolean toFleet = "supplies".equals(id) || "fuel".equals(id);
            if (toFleet) {
                p.text("to fleet", Misc.getGrayColor(), cStock, gy + 4f, 80f);
                p.tip(cStock, gy, 80f, ROW_H - 3f, "The " + Stores.name(id) + " your modules make " + ("fuel".equals(id) ? "goes" : "go") + " into your fleet's "
                        + ("fuel".equals(id) ? "fuel tanks" : "cargo") + ", as long as there's room.");
            } else {
                p.text(FrameCard.num(have), below ? Misc.getNegativeHighlightColor() : Misc.getTextColor(), cStock,
                        gy + 4f, 80f);
            }
            float useRate = get(people, id) + get(real.inputs, id);
            float makeRate = get(real.made, id);
            float full = get(rates[1], id);
            boolean held = makeRate < full * 0.99f;
            p.text(useRate > 0f ? FrameCard.one(useRate) : "-", Misc.getGrayColor(), cUsed, gy + 4f, 90f);
            p.text(full > 0f ? FrameCard.one(makeRate) : "-", full <= 0f ? Misc.getGrayColor()
                    : held ? Misc.getNegativeHighlightColor() : Misc.getPositiveHighlightColor(), cMade, gy + 4f, 90f);
            if (held) p.tip(cMade, gy, 90f, ROW_H - 3f, heldLines(id, full, real));
            float trend = makeRate - useRate;
            boolean flat = Math.abs(trend) < 0.05f;
            p.text(flat ? "-" : (trend > 0f ? "+" : "") + FrameCard.one(trend), flat ? Misc.getGrayColor()
                    : trend > 0f ? Misc.getPositiveHighlightColor() : Misc.getNegativeHighlightColor(), cTrend, gy + 4f,
                    70f);
            if (!toFleet) {
                limit(id, "min", Stores.min(id), cMin, gy);
                limit(id, "max", Stores.max(id), cMax, gy);
            }
        }
        if (goods.size() > fit) {
            p.button("st_up", "Up", rx + 8f, height - 30f, 80f, 24f, skip > 0);
            p.button("st_down", "Down", rx + 92f, height - 30f, 80f, 24f, skip + fit < goods.size());
        }
    }

    /**
     * [-] value [+] for a good's minimum or maximum (a maximum of -1 reads "none"). 0.11.1: the value is a box to type
     * a number into (Enter keeps it, Escape or a click elsewhere drops it).
     */
    private void limit(String id, String which, float v, float x, float y) {
        p.button("st_" + which + "_dn:" + id, "-", x, y + 2f, 26f, 22f, "max".equals(which) ? v >= 0f : v > 0f);
        String key = TYPE + which + ":" + id;
        boolean typing = p.typingLine(key);
        p.button(key, "", x + 30f, y + 2f, 90f, 22f, true);
        String text = typing ? p.typedNow() + "_" : v < 0f ? "none" : FrameCard.num(v);
        // 0.27.0 (FZ-111): the maximum for every good is gray on a good that has none of its own.
        boolean shared = "max".equals(which) && !Stores.ownMax(id);
        p.label(text, !typing && (v < 0f || shared) ? Misc.getGrayColor() : Misc.getTextColor(), x + 30f, y + 2f, 90f, 22f,
                Alignment.MID, Fonts.DEFAULT_SMALL);
        p.button("st_" + which + "_up:" + id, "+", x + 124f, y + 2f, 26f, 22f, true);
    }

    /** 0.27.0 (FZ-111): why less of a good is made than its modules can: the modules that stand still and what they lack. */
    private static String[] heldLines(String id, float full, Stores.Tick now) {
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("At full speed, your modules make " + FrameCard.one(full) + " a month.");
        for (Map.Entry<String, String> e : now.stopped.entrySet()) {
            if (Stores.makes(e.getKey()).containsKey(id)) out.add(Canvas.red(Stores.stopLine(e.getKey(), e.getValue())));
        }
        return out.toArray(new String[0]);
    }

    static final String TYPE = "st_type:";

    private static final String NO_POST = "Without a crewed Trading Post, goods above the maximum go to your cargo hold, as long"
            + " as there's room.";

    /** 1.13.0 (FZ-145): the Trading Posts on your frames. */
    private static int posts() {
        int n = 0;
        for (fromzero.frames.Frame f : Frames.owned()) {
            for (fromzero.flotilla.Module m : f.modules()) if (m.type() != null && "commerce".equals(m.type().family)) n++;
        }
        return n;
    }

    /** Enter on a typed minimum or maximum: digits only; an empty maximum is "none". */
    void typed(String key, String text) {
        String rest = key.substring(TYPE.length());
        int colon = rest.indexOf(':');
        if (colon < 0) return;
        String which = rest.substring(0, colon);
        String id = rest.substring(colon + 1);
        String digits = text == null ? "" : text.replaceAll("[^0-9]", "");
        if (digits.length() > 7) digits = digits.substring(0, 7);
        if ("max".equals(which)) {
            if (digits.isEmpty()) Stores.setMax(id, -1f);
            else Stores.setMax(id, Float.parseFloat(digits));
        } else if (!digits.isEmpty()) {
            Stores.setMin(id, Float.parseFloat(digits));
        }
    }

    static String[] stabilityLines() {
        Modules mods = Modules.get();
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add("Stability " + FrameCard.num(Stores.stability()) + " of " + FrameCard.num(mods.stabilityMax) + ":");
        out.add("    Base: " + FrameCard.num(mods.stabilityBase));
        float ch = Stores.captains();
        if (ch > 0f) {
            out.add("    " + fromzero.captains.CaptainDefs.get().def(fromzero.captains.Captains.ANSELM).name() + ": "
                    + Canvas.green("+" + FrameCard.short1(ch)));
        }
        // 0.22.0 (FZ-84 Changes): research upgrades.
        float res = fromzero.research.Research.bonus("stability");
        if (res != 0f) out.add("    Research: " + Canvas.green("+" + FrameCard.short1(res)));
        // 0.13.0 (FZ-64): the frames' decisions.
        float dec = Stores.decisions();
        if (dec != 0f) {
            out.add("    Decisions: " + (dec > 0 ? Canvas.green("+" + FrameCard.one(dec)) : Canvas.red(FrameCard.one(dec))));
        }
        // 0.20.0 (FZ-84): Entertainment Decks up, embarked crew down.
        float fun = Stores.entertainment();
        if (fun > 0f) out.add("    Entertainment Decks: " + Canvas.green("+" + FrameCard.short1(fun)));
        int embarked = fromzero.flotilla.Crew.embarked();
        float crew = Stores.crewStability(embarked);
        if (crew < 0f) out.add("    Embarked crew (" + embarked + "): " + Canvas.red(FrameCard.short1(crew)));
        for (Map.Entry<String, Float> e : State.get().shortages().entrySet()) {
            Float wgt = mods.shortStability.get(e.getKey());
            if (wgt == null) continue;
            out.add("    Not enough " + Stores.name(e.getKey()) + ": " + Canvas.red("-" + FrameCard.one(wgt * Math.min(1f,
                    e.getValue()))));
        }
        // 1.10.0 (FZ-140): the rules of Rule Book - Renewed.
        float rule = fromzero.RuleHooks.stabilityAdd();
        if (rule != 0f) out.add("    Your rules: " + (rule > 0 ? Canvas.green("+" + FrameCard.num(rule)) : Canvas.red(FrameCard.num(rule))));
        if (fromzero.RuleHooks.stabilityMax() > 0f) out.add("    Your rules: never above " + Canvas.red(FrameCard.num(fromzero.RuleHooks.stabilityMax())));
        if (fromzero.RuleHooks.stabilityMin() > 0f) out.add("    Your rules: never below " + Canvas.green(FrameCard.num(fromzero.RuleHooks.stabilityMin())));
        // 0.22.0 (the author's words for it).
        out.add("Can be raised by Entertainment Decks, Brother Anselm and research.");
        return out.toArray(new String[0]);
    }

    private static float get(Map<String, Float> m, String k) {
        Float v = m.get(k);
        return v == null ? 0f : v;
    }

    private static String cap(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** This page's actions. False when the action is not one of them. */
    boolean act(String a) {
        if (!a.startsWith("st_")) return false;
        boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        boolean ctrl = Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
        float step = shift ? 100f : ctrl ? 1f : 10f;
        if (a.startsWith(TYPE)) {
            float v = a.startsWith(TYPE + "max:") ? Stores.max(a.substring(TYPE.length() + 4))
                    : Stores.min(a.substring(TYPE.length() + 4));
            p.startLine(a, v < 0f ? "" : String.valueOf(Math.round(v)));
        } else if ("st_up".equals(a)) {
            skip = Math.max(0, skip - 1);
        } else if ("st_down".equals(a)) {
            skip++;
        } else if (a.startsWith("st_min_up:")) {
            String id = a.substring(10);
            Stores.setMin(id, Stores.min(id) + step);
        } else if (a.startsWith("st_min_dn:")) {
            String id = a.substring(10);
            Stores.setMin(id, Math.max(0f, Stores.min(id) - step));
        } else if (a.startsWith("st_max_up:")) {
            String id = a.substring(10);
            float mx = Stores.max(id);
            Stores.setMax(id, mx < 0f ? Math.max(step, Stores.min(id)) : mx + step);
        } else if (a.startsWith("st_max_dn:")) {
            String id = a.substring(10);
            float mx = Stores.max(id);
            // Below the minimum (or 0) the maximum goes back to none.
            Stores.setMax(id, mx - step < Math.max(0f, Stores.min(id)) ? -1f : mx - step);
        } else {
            return false;
        }
        return true;
    }
}
