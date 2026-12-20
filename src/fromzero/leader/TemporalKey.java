package fromzero.leader;

import java.awt.Color;

import org.lwjgl.input.Keyboard;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipwideAIFlags.AIFlags;

/**
 * 0.21.0 (FZ-41): Temporal Shell on its own key, the second part of the Omega era bonus (the author: "the Extra key (some
 * other mods use it, like Alt) should be the temporal shell"). Right click stays the shield and F the Phase Skimmer, so this
 * runs as a sub-system of its own: a key set in LunaLib (fz_temporalKey, Left Alt by default), the same states as a ship
 * system (charging up, active, fading, cooldown) and a small AI for when the player does not fly the ship. Time runs
 * faster for the ship, as with the base game's Temporal Shell; written from its documented behaviour.
 */
public class TemporalKey extends BaseHullMod {

    public static final float IN = 1f;
    public static final float ACTIVE = 8f;
    public static final float OUT = 2f;
    public static final float COOLDOWN = 12f;
    /** Time runs this many times faster for the ship at full effect. */
    public static final float TIME_MULT = 3f;
    /** Soft flux on use, a share of the ship's base flux capacity. */
    public static final float FLUX_SHARE = 0.15f;

    private static final String KEY = "fz_temporal";
    private static final Color JITTER = new Color(90, 165, 255, 55);
    private static final Color JITTER_UNDER = new Color(90, 165, 255, 155);

    enum Phase { READY, IN, ACTIVE, OUT, COOLDOWN }

    /** The key's code from LunaLib, Left Alt when unset. */
    public static int keyCode() {
        try {
            Integer k = lunalib.lunaSettings.LunaSettings.getInt("from_zero", "fz_temporalKey");
            if (k != null && k > 0) return k;
        } catch (Throwable ignored) {
        }
        return Keyboard.KEY_LMENU;
    }

    public static String keyName() {
        String n = Keyboard.getKeyName(keyCode());
        if (n == null) return "?";
        if ("LMENU".equals(n)) return "Left Alt";
        if ("RMENU".equals(n)) return "Right Alt";
        return n;
    }

    @Override
    public void advanceInCombat(ShipAPI ship, float amount) {
        CombatEngineAPI engine = Global.getCombatEngine();
        if (ship == null || engine == null) return;
        Sub s = (Sub) ship.getCustomData().get(KEY);
        if (s == null) {
            s = new Sub();
            ship.setCustomData(KEY, s);
        }
        boolean player = ship == engine.getPlayerShip();
        if (!ship.isAlive() || ship.isHulk()) {
            stop(ship, engine);
            return;
        }
        if (engine.isPaused()) return;
        // Timers run in the ship's own time, as ship systems do.
        float dt = amount * ship.getMutableStats().getTimeMult().getModifiedValue();
        boolean piloted = player && engine.isUIAutopilotOn();
        boolean down = piloted && Keyboard.isKeyDown(keyCode());
        boolean pressed = down && !s.wasDown;
        s.wasDown = down;
        if (s.phase == Phase.READY) {
            boolean want = piloted ? pressed : aiWants(ship);
            if (want && canUse(ship)) {
                ship.getFluxTracker().increaseFlux(ship.getMutableStats().getFluxCapacity().getBaseValue() * FLUX_SHARE, false);
                s.phase = Phase.IN;
                s.t = 0f;
                Global.getSoundPlayer().playSound("system_temporalshell", 1f, 1f, ship.getLocation(), ship.getVelocity());
            }
        } else {
            s.t += dt;
            if (s.phase == Phase.IN && s.t >= IN) next(s, Phase.ACTIVE);
            else if (s.phase == Phase.ACTIVE && s.t >= ACTIVE) next(s, Phase.OUT);
            else if (s.phase == Phase.OUT && s.t >= OUT) next(s, Phase.COOLDOWN);
            else if (s.phase == Phase.COOLDOWN && s.t >= COOLDOWN) next(s, Phase.READY);
        }
        float level = level(s);
        apply(ship, engine, level, player);
        if (player) {
            engine.maintainStatusForPlayerShip(KEY, "graphics/icons/hullsys/temporal_shell.png",
                    "Temporal Shell [" + keyName() + "]", status(s, ship), false);
        }
    }

    private static boolean canUse(ShipAPI ship) {
        if (ship.getFluxTracker().isOverloadedOrVenting()) return false;
        float cost = ship.getMutableStats().getFluxCapacity().getBaseValue() * FLUX_SHARE;
        return ship.getFluxTracker().getCurrFlux() + cost < ship.getFluxTracker().getMaxFlux();
    }

    /** Uses it in a fight with flux to spare. */
    private static boolean aiWants(ShipAPI ship) {
        if (ship.getFluxTracker().getFluxLevel() > 0.6f) return false;
        if (ship.getAIFlags() != null && ship.getAIFlags().hasFlag(AIFlags.PURSUING)) return true;
        ShipAPI target = ship.getShipTarget();
        return target != null && target.isAlive() && !target.isFighter()
                && com.fs.starfarer.api.util.Misc.getDistance(ship.getLocation(), target.getLocation()) < 1500f;
    }

    private static void next(Sub s, Phase p) {
        s.phase = p;
        s.t = 0f;
    }

    private static float level(Sub s) {
        switch (s.phase) {
            case IN: return Math.min(1f, s.t / IN);
            case ACTIVE: return 1f;
            case OUT: return Math.max(0f, 1f - s.t / OUT);
            default: return 0f;
        }
    }

    private static void apply(ShipAPI ship, CombatEngineAPI engine, float level, boolean player) {
        MutableShipStatsAPI stats = ship.getMutableStats();
        String id = KEY + "_" + ship.getId();
        if (level <= 0f) {
            stop(ship, engine);
            return;
        }
        float e = level * level;
        float mult = 1f + (TIME_MULT - 1f) * e;
        stats.getTimeMult().modifyMult(id, mult);
        if (player) engine.getTimeMult().modifyMult(id, 1f / mult);
        else engine.getTimeMult().unmodify(id);
        ship.getEngineController().fadeToOtherColor(KEY, new Color(90, 165, 255, 255), new Color(0, 0, 0, 0), e, 0.67f);
        ship.setJitter(KEY, JITTER, e, 3, 0f, 5f * e);
        ship.setJitterUnder(KEY, JITTER_UNDER, e, 25, 0f, 7f + 10f * e);
    }

    private static void stop(ShipAPI ship, CombatEngineAPI engine) {
        String id = KEY + "_" + ship.getId();
        ship.getMutableStats().getTimeMult().unmodify(id);
        engine.getTimeMult().unmodify(id);
    }

    private static String status(Sub s, ShipAPI ship) {
        switch (s.phase) {
            case IN: return "charging";
            case ACTIVE: return "active, " + (int) Math.ceil(ACTIVE - s.t) + "s";
            case OUT: return "fading";
            case COOLDOWN: return "ready in " + (int) Math.ceil(COOLDOWN - s.t) + "s";
            default: return canUse(ship) ? "ready" : "too much flux";
        }
    }

    @Override
    public String getDescriptionParam(int index, HullSize hullSize) {
        if (index == 0) return keyName();
        if (index == 1) return (int) TIME_MULT + " times";
        if (index == 2) return String.valueOf((int) ACTIVE);
        if (index == 3) return String.valueOf((int) COOLDOWN);
        if (index == 4) return Math.round(FLUX_SHARE * 100f) + "%";
        return null;
    }

    private static final class Sub {
        Phase phase = Phase.READY;
        float t;
        boolean wasDown;
    }
}
