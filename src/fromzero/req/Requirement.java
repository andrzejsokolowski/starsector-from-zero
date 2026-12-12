package fromzero.req;

import java.util.ArrayList;
import java.util.List;

import fromzero.Feats;

/**
 * One line of a cost or requirement list. Kinds that take something (credits, goods, items, story points) are paid
 * when the whole list is paid; the rest are only checked.
 */
public abstract class Requirement {

    /** True when the player meets it now. */
    public abstract boolean met(Player p);

    /** The line as shown, such as "Metals: 200 (you have 150)". */
    public abstract String text(Player p);

    /** True for kinds that take something when paid. */
    public boolean pays() {
        return false;
    }

    /** Takes what it costs. Only called after the whole list was checked. */
    public void pay(Player p) {
    }

    /** Gives back what {@link #pay} took (a cancelled order). */
    public void refund(Player p) {
    }

    /** The same requirement with amounts times {@code mult}, rounded. Kinds without an amount stay the same. */
    public Requirement scaled(float mult) {
        return this;
    }

    /** 15000 as "15,000", the same on every system locale. */
    public static String num(float n) {
        long v = Math.round(n);
        String digits = Long.toString(Math.abs(v));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) sb.append(',');
            sb.append(digits.charAt(i));
        }
        return (v < 0 ? "-" : "") + sb;
    }

    static String have(String have) {
        return " (you have " + have + ")";
    }

    // ---- Kinds ----

    public static final class Credits extends Requirement {
        public final float amount;

        public Credits(float amount) {
            this.amount = amount;
        }

        @Override
        public boolean met(Player p) {
            return p.credits() >= amount;
        }

        @Override
        public String text(Player p) {
            return "Credits: " + num(amount) + have(num(p.credits()));
        }

        @Override
        public boolean pays() {
            return true;
        }

        @Override
        public void pay(Player p) {
            p.addCredits(-amount);
        }

        @Override
        public void refund(Player p) {
            p.addCredits(amount);
        }

        @Override
        public Requirement scaled(float mult) {
            return new Credits(Math.round(amount * mult / 100f) * 100f);
        }
    }

    public static final class Commodity extends Requirement {
        public final String id;
        public final float amount;

        public Commodity(String id, float amount) {
            this.id = id;
            this.amount = amount;
        }

        @Override
        public boolean met(Player p) {
            return p.commodity(id) >= amount;
        }

        @Override
        public String text(Player p) {
            return p.commodityName(id) + ": " + num(amount) + have(num(p.commodity(id)));
        }

        @Override
        public boolean pays() {
            return true;
        }

        @Override
        public void pay(Player p) {
            p.addCommodity(id, -amount);
        }

        @Override
        public void refund(Player p) {
            p.addCommodity(id, amount);
        }

        @Override
        public Requirement scaled(float mult) {
            return new Commodity(id, Math.max(1f, Math.round(amount * mult)));
        }
    }

    public static final class Item extends Requirement {
        public final String id;
        public final int count;

        public Item(String id, int count) {
            this.id = id;
            this.count = count;
        }

        @Override
        public boolean met(Player p) {
            return p.items(id) >= count;
        }

        @Override
        public String text(Player p) {
            return p.itemName(id) + ": " + count + " (used up)" + have(String.valueOf(p.items(id)));
        }

        @Override
        public boolean pays() {
            return true;
        }

        @Override
        public void pay(Player p) {
            p.addItems(id, -count);
        }

        @Override
        public void refund(Player p) {
            p.addItems(id, count);
        }
    }

    public static final class StoryPoints extends Requirement {
        public final int points;

        public StoryPoints(int points) {
            this.points = points;
        }

        @Override
        public boolean met(Player p) {
            return p.storyPoints() >= points;
        }

        @Override
        public String text(Player p) {
            return "Story points: " + points + have(String.valueOf(p.storyPoints()));
        }

        @Override
        public boolean pays() {
            return true;
        }

        @Override
        public void pay(Player p) {
            p.spendStoryPoints(points, "From Zero");
        }
    }

    public static final class Feat extends Requirement {
        public final String key;
        public final long atLeast;

        public Feat(String key, long atLeast) {
            this.key = key;
            this.atLeast = atLeast;
        }

        @Override
        public boolean met(Player p) {
            return p.feat(key) >= atLeast;
        }

        @Override
        public String text(Player p) {
            return Feats.name(key) + ": " + num(atLeast) + have(num(p.feat(key)));
        }
    }

    public static final class Flag extends Requirement {
        public final String key;
        public final String label;

        public Flag(String key, String label) {
            this.key = key;
            this.label = label;
        }

        @Override
        public boolean met(Player p) {
            return p.flag(key);
        }

        @Override
        public String text(Player p) {
            return label;
        }
    }

    public static final class Level extends Requirement {
        public final int level;

        public Level(int level) {
            this.level = level;
        }

        @Override
        public boolean met(Player p) {
            return p.level() >= level;
        }

        @Override
        public String text(Player p) {
            return "Level " + level + " (you are level " + p.level() + ")";
        }
    }

    /** Any {@code need} of the lines inside, like "3 of 5". Only kinds that take nothing go in a group. */
    public static final class Group extends Requirement {
        public final int need;
        public final List<Requirement> of;

        public Group(int need, List<Requirement> of) {
            this.need = need;
            this.of = of;
        }

        public int done(Player p) {
            int n = 0;
            for (Requirement r : of) if (r.met(p)) n++;
            return n;
        }

        @Override
        public boolean met(Player p) {
            return done(p) >= need;
        }

        @Override
        public String text(Player p) {
            return "Any " + need + " of these (you have " + done(p) + "):";
        }

        public List<Requirement> parts() {
            return new ArrayList<>(of);
        }
    }
}
