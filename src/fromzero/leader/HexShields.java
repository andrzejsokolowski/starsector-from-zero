package fromzero.leader;

import java.awt.Color;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL11;
import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseCombatLayeredRenderingPlugin;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.BoundsAPI;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEngineLayers;
import com.fs.starfarer.api.combat.CombatEntityAPI;
import com.fs.starfarer.api.combat.DamageAPI;
import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.combat.listeners.DamageTakenModifier;
import com.fs.starfarer.api.util.Misc;

/**
 * 0.21.0 (FZ-41): Hex Shields, the Omega era bonus (the author: "an additional, self-recharging level of damage buffer. It
 * doesn't take any energy to maitain and absorbs damage for free, but it has a long recharge and recharges better on lower
 * flux levels", drawn like Halo's MJOLNIR shielding: orange glow, hexagon plates). Built from scratch after a read of how
 * Triad Shields behaves; none of its code is used.
 *
 * A skin of hexagon plates covers the hull. A hit that reaches the hull (the normal shield still takes what it blocks)
 * lands on the plate under it: the plate takes the damage, at shield rates by damage type, and the hull takes none, or
 * only what is left over when the plate breaks. A broken plate is down for {@link #DOWN} seconds. A plate recharges after
 * {@link #DELAY} seconds without hits, slowly, and faster the lower the ship's flux. No flux is used or made.
 */
public class HexShields extends BaseHullMod {

    public static final float DOWN = 15f;
    public static final float DELAY = 4f;
    /** Seconds a plate takes to recharge from empty at zero flux; five times that at full flux. */
    public static final float RECHARGE = 25f;
    public static final float FULL_FLUX_RECHARGE = 0.2f;

    private static final String KEY = "fz_hex_shields";
    private static final Color GLOW = new Color(255, 150, 40);
    private static final Color HURT = new Color(255, 60, 30);
    private static final float SQRT3 = (float) Math.sqrt(3);

    static float plateHp(HullSize size) {
        switch (size) {
            case FRIGATE: return 60f;
            case DESTROYER: return 100f;
            case CRUISER: return 160f;
            default: return 250f;
        }
    }

    static float plateSize(HullSize size) {
        switch (size) {
            case FRIGATE: return 8f;
            case DESTROYER: return 10f;
            case CRUISER: return 13f;
            default: return 16f;
        }
    }

    @Override
    public void advanceInCombat(ShipAPI ship, float amount) {
        CombatEngineAPI engine = Global.getCombatEngine();
        if (ship == null || engine == null) return;
        Skin skin = (Skin) ship.getCustomData().get(KEY);
        if (skin == null) {
            if (!ship.isAlive() || ship.getExactBounds() == null) return;
            skin = new Skin(ship);
            ship.setCustomData(KEY, skin);
            ship.addListener(skin);
            engine.addLayeredRenderingPlugin(new Render(skin));
        }
        if (!ship.isAlive() || ship.isHulk()) return;
        skin.advance(amount);
        if (ship == engine.getPlayerShip()) {
            float share = skin.share();
            engine.maintainStatusForPlayerShip(KEY, "graphics/icons/hullsys/fortress_shield.png", "Hex Shields",
                    Math.round(share * 100f) + "% strength", share < 0.4f);
        }
    }

    @Override
    public String getDescriptionParam(int index, HullSize hullSize) {
        if (index == 0) return String.valueOf((int) plateHp(hullSize));
        if (index == 1) return String.valueOf((int) DELAY);
        if (index == 2) return String.valueOf((int) RECHARGE);
        if (index == 3) return String.valueOf((int) DOWN);
        return null;
    }

    /** One hexagon plate, centred at (x, y) in the ship's own frame (x forward, y to the left). */
    static final class Plate {
        final float x, y;
        float hp, max, quiet, down, flash;

        Plate(float x, float y, float max) {
            this.x = x;
            this.y = y;
            this.max = max;
            this.hp = max;
            this.quiet = DELAY;
        }
    }

    /** The plates of one ship in one battle, its damage listener and its recharge. */
    static final class Skin implements DamageTakenModifier {
        final ShipAPI ship;
        final float r;
        final List<Plate> plates = new ArrayList<>();
        final Map<Long, Plate> byHex = new HashMap<>();
        float maxTotal;

        Skin(ShipAPI ship) {
            this.ship = ship;
            this.r = plateSize(ship.getHullSize());
            float hp = plateHp(ship.getHullSize());
            List<float[]> segs = new ArrayList<>();
            for (BoundsAPI.SegmentAPI s : ship.getExactBounds().getOrigSegments()) {
                segs.add(new float[] {s.getP1().x, s.getP1().y, s.getP2().x, s.getP2().y});
            }
            float reach = ship.getCollisionRadius() + r * 2f;
            int n = (int) Math.ceil(reach / r) + 2;
            for (int q = -n * 2; q <= n * 2; q++) {
                for (int rr = -n * 2; rr <= n * 2; rr++) {
                    float cx = r * SQRT3 * (q + rr / 2f);
                    float cy = r * 1.5f * rr;
                    if (cx * cx + cy * cy > reach * reach) continue;
                    if (!inside(segs, cx, cy) && distance(segs, cx, cy) > r * 0.6f) continue;
                    Plate p = new Plate(cx, cy, hp);
                    plates.add(p);
                    byHex.put(key(q, rr), p);
                    maxTotal += hp;
                }
            }
        }

        static long key(int q, int r) {
            return ((long) q << 32) ^ (r & 0xffffffffL);
        }

        float share() {
            float sum = 0f;
            for (Plate p : plates) if (p.down <= 0f) sum += p.hp;
            return maxTotal <= 0f ? 0f : sum / maxTotal;
        }

        void advance(float amount) {
            float flux = ship.getFluxTracker().getFluxLevel();
            float rate = (1f - (1f - FULL_FLUX_RECHARGE) * flux) / RECHARGE;
            for (Plate p : plates) {
                p.flash = Math.max(0f, p.flash - amount * 2.5f);
                if (p.down > 0f) {
                    p.down -= amount;
                    if (p.down <= 0f) {
                        p.down = 0f;
                        p.hp = 0f;
                        p.quiet = 0f;
                    }
                    continue;
                }
                p.quiet += amount;
                if (p.quiet >= DELAY && p.hp < p.max) p.hp = Math.min(p.max, p.hp + p.max * rate * amount);
            }
        }

        /** The plate under a point in the world, or null. */
        Plate at(Vector2f world) {
            Vector2f local = toLocal(world);
            float fq = (SQRT3 / 3f * local.x - local.y / 3f) / r;
            float fr = (2f / 3f * local.y) / r;
            // Cube rounding to the nearest hexagon.
            float fs = -fq - fr;
            int q = Math.round(fq), rr = Math.round(fr), s = Math.round(fs);
            float dq = Math.abs(q - fq), dr = Math.abs(rr - fr), ds = Math.abs(s - fs);
            if (dq > dr && dq > ds) q = -rr - s;
            else if (dr > ds) rr = -q - s;
            Plate p = byHex.get(key(q, rr));
            if (p != null) return p;
            Plate best = null;
            float bestD = r * r * 2.5f;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, -1}, {-1, 1}}) {
                Plate c = byHex.get(key(q + d[0], rr + d[1]));
                if (c == null) continue;
                float dx = c.x - local.x, dy = c.y - local.y;
                if (dx * dx + dy * dy < bestD) {
                    bestD = dx * dx + dy * dy;
                    best = c;
                }
            }
            return best;
        }

        Vector2f toLocal(Vector2f world) {
            float dx = world.x - ship.getLocation().x, dy = world.y - ship.getLocation().y;
            double a = Math.toRadians(-ship.getFacing());
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            return new Vector2f(dx * cos - dy * sin, dx * sin + dy * cos);
        }

        @Override
        public String modifyDamageTaken(Object param, CombatEntityAPI target, DamageAPI damage, Vector2f point,
                boolean shieldHit) {
            if (target != ship || shieldHit || point == null || !ship.isAlive()) return null;
            Plate p = at(point);
            if (p == null || p.down > 0f || p.hp <= 0f) return null;
            float dealt = damage.getDamage() * (damage.isDps() ? damage.getDpsDuration() : 1f) * typeMult(damage.getType());
            if (dealt <= 0f) return null;
            p.quiet = 0f;
            p.flash = 1f;
            sparks(point, dealt);
            if (p.hp >= dealt) {
                p.hp -= dealt;
                damage.getModifier().modifyMult(KEY, 0f);
            } else {
                float kept = p.hp / dealt;
                p.hp = 0f;
                p.down = DOWN;
                damage.getModifier().modifyMult(KEY, 1f - kept);
            }
            return KEY;
        }

        float typeMult(DamageType type) {
            float mult = ship.getMutableStats().getShieldDamageTakenMult().getModifiedValue();
            if (type == DamageType.KINETIC) return 2f * mult;
            if (type == DamageType.HIGH_EXPLOSIVE) return 0.5f * mult;
            if (type == DamageType.FRAGMENTATION) return 0.25f * mult;
            return mult;
        }

        void sparks(Vector2f point, float dealt) {
            CombatEngineAPI engine = Global.getCombatEngine();
            if (engine == null) return;
            float size = Math.min(60f, 15f + dealt * 0.08f);
            engine.addHitParticle(point, ship.getVelocity(), size, 1f, 0.15f, GLOW);
            int n = Math.min(8, 2 + (int) (dealt / 60f));
            for (int i = 0; i < n; i++) {
                Vector2f v = Misc.getUnitVectorAtDegreeAngle((float) (Math.random() * 360f));
                v.scale(60f + (float) Math.random() * 140f);
                Vector2f.add(v, ship.getVelocity(), v);
                engine.addSmoothParticle(point, v, 3f + (float) Math.random() * 3f, 1f, 0.3f + (float) Math.random() * 0.3f,
                        GLOW);
            }
        }

        private static boolean inside(List<float[]> segs, float x, float y) {
            boolean in = false;
            for (float[] s : segs) {
                if ((s[1] > y) != (s[3] > y) && x < (s[2] - s[0]) * (y - s[1]) / (s[3] - s[1]) + s[0]) in = !in;
            }
            return in;
        }

        private static float distance(List<float[]> segs, float x, float y) {
            float best = Float.MAX_VALUE;
            for (float[] s : segs) {
                float vx = s[2] - s[0], vy = s[3] - s[1];
                float len = vx * vx + vy * vy;
                float t = len <= 0f ? 0f : Math.max(0f, Math.min(1f, ((x - s[0]) * vx + (y - s[1]) * vy) / len));
                float dx = s[0] + t * vx - x, dy = s[1] + t * vy - y;
                best = Math.min(best, (float) Math.sqrt(dx * dx + dy * dy));
            }
            return best;
        }
    }

    /** Draws the plates over the ship: faint orange outlines, bright where hit, red as they weaken. */
    static final class Render extends BaseCombatLayeredRenderingPlugin {
        private final Skin skin;

        Render(Skin skin) {
            this.skin = skin;
        }

        @Override
        public EnumSet<CombatEngineLayers> getActiveLayers() {
            return EnumSet.of(CombatEngineLayers.ABOVE_SHIPS_AND_MISSILES_LAYER);
        }

        @Override
        public float getRenderRadius() {
            return skin.ship.getCollisionRadius() + 100f;
        }

        @Override
        public boolean isExpired() {
            CombatEngineAPI engine = Global.getCombatEngine();
            return engine == null || !engine.isEntityInPlay(skin.ship) || !skin.ship.isAlive();
        }

        @Override
        public void render(CombatEngineLayers layer, ViewportAPI viewport) {
            ShipAPI ship = skin.ship;
            if (!ship.isAlive() || ship.isPhased()) return;
            float alpha = viewport.getAlphaMult() * ship.getCombinedAlphaMult();
            if (alpha <= 0f) return;
            float r = skin.r * 0.94f;
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT);
            GL11.glPushMatrix();
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            GL11.glTranslatef(ship.getLocation().x, ship.getLocation().y, 0f);
            GL11.glRotatef(ship.getFacing(), 0f, 0f, 1f);
            // Fills where hit.
            for (Plate p : skin.plates) {
                if (p.down > 0f || p.flash <= 0f) continue;
                Color c = Misc.interpolateColor(HURT, GLOW, p.hp / p.max);
                GL11.glColor4f(c.getRed() / 255f, c.getGreen() / 255f, c.getBlue() / 255f, 0.45f * p.flash * alpha);
                GL11.glBegin(GL11.GL_TRIANGLE_FAN);
                GL11.glVertex2f(p.x, p.y);
                for (int i = 0; i <= 6; i++) corner(p, r, i);
                GL11.glEnd();
            }
            // Outlines.
            GL11.glLineWidth(1.5f);
            GL11.glBegin(GL11.GL_LINES);
            for (Plate p : skin.plates) {
                if (p.down > 0f) continue;
                float level = p.hp / p.max;
                Color c = Misc.interpolateColor(HURT, GLOW, level);
                float a = (0.06f + 0.16f * level + 0.7f * p.flash) * alpha;
                GL11.glColor4f(c.getRed() / 255f, c.getGreen() / 255f, c.getBlue() / 255f, Math.min(1f, a));
                for (int i = 0; i < 6; i++) {
                    corner(p, r, i);
                    corner(p, r, i + 1);
                }
            }
            GL11.glEnd();
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }

        private static void corner(Plate p, float r, int i) {
            double a = Math.toRadians(60 * i - 30);
            GL11.glVertex2f(p.x + r * (float) Math.cos(a), p.y + r * (float) Math.sin(a));
        }
    }
}
