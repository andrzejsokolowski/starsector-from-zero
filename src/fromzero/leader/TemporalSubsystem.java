package fromzero.leader;

import java.awt.Color;

import org.lwjgl.input.Keyboard;
import org.magiclib.subsystems.MagicSubsystem;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipwideAIFlags.AIFlags;
import com.fs.starfarer.api.util.Misc;

/**
 * 0.21.1 (FZ-41 Changes, the author: "the tempioral shell system is displaying on the left instead of to the right bottom of
 * the weapon selection. Check how exotica tech does it. Display it like that."): Temporal Shell as a MagicLib subsystem, the
 * framework Exotica Technologies uses for its extra systems. MagicLib runs its states and charge timers, reads the key, and
 * draws it with the other subsystems by the weapon groups. The key stays ours: LunaLib fz_temporalKey (Left Alt by default),
 * set as the subsystem's own key, so MagicLib gives other subsystems on the ship the next free keys.
 */
public class TemporalSubsystem extends MagicSubsystem {

    private static final String ID = "fz_temporal";
    private static final Color JITTER = new Color(90, 165, 255, 55);
    private static final Color JITTER_UNDER = new Color(90, 165, 255, 155);
    private static final Color HUD = new Color(90, 165, 255, 255);

    public TemporalSubsystem(ShipAPI ship) {
        super(ship);
        String name = Keyboard.getKeyName(TemporalKey.keyCode());
        if (name != null) setKey(name);
    }

    @Override
    public int getOrder() {
        return ORDER_SHIP_UNIQUE;
    }

    @Override
    public float getBaseInDuration() {
        return TemporalKey.IN;
    }

    @Override
    public float getBaseActiveDuration() {
        return TemporalKey.ACTIVE;
    }

    @Override
    public float getBaseOutDuration() {
        return TemporalKey.OUT;
    }

    @Override
    public float getBaseCooldownDuration() {
        return TemporalKey.COOLDOWN;
    }

    @Override
    public float getFluxCostPercentOnActivation() {
        return TemporalKey.FLUX_SHARE;
    }

    @Override
    public boolean isHardFluxForActivation() {
        return false;
    }

    @Override
    public boolean canActivate() {
        float cost = ship.getHullSpec().getFluxCapacity() * TemporalKey.FLUX_SHARE;
        return ship.getFluxTracker().getCurrFlux() + cost < ship.getFluxTracker().getMaxFlux();
    }

    /** Uses it in a fight with flux to spare. */
    @Override
    public boolean shouldActivateAI(float amount) {
        if (ship.getFluxTracker().getFluxLevel() > 0.6f) return false;
        if (ship.getAIFlags() != null && ship.getAIFlags().hasFlag(AIFlags.PURSUING)) return true;
        ShipAPI target = ship.getShipTarget();
        return target != null && target.isAlive() && !target.isFighter()
                && Misc.getDistance(ship.getLocation(), target.getLocation()) < 1500f;
    }

    @Override
    public void onActivate() {
        Global.getSoundPlayer().playSound("system_temporalshell", 1f, 1f, ship.getLocation(), ship.getVelocity());
    }

    @Override
    public void advance(float amount, boolean isPaused) {
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null) return;
        if (!ship.isAlive() || ship.isHulk()) {
            stop(engine);
            return;
        }
        float level = isOn() ? getEffectLevel() : 0f;
        if (level <= 0f) {
            stop(engine);
            return;
        }
        MutableShipStatsAPI stats = ship.getMutableStats();
        float e = level * level;
        float mult = 1f + (TemporalKey.TIME_MULT - 1f) * e;
        stats.getTimeMult().modifyMult(statId(), mult);
        if (ship == engine.getPlayerShip()) engine.getTimeMult().modifyMult(statId(), 1f / mult);
        else engine.getTimeMult().unmodify(statId());
        ship.getEngineController().fadeToOtherColor(ID, HUD, new Color(0, 0, 0, 0), e, 0.67f);
        ship.setJitter(ID, JITTER, e, 3, 0f, 5f * e);
        ship.setJitterUnder(ID, JITTER_UNDER, e, 25, 0f, 7f + 10f * e);
    }

    @Override
    public void onFinished() {
        stop(Global.getCombatEngine());
    }

    @Override
    public void onShipDeath() {
        stop(Global.getCombatEngine());
    }

    private String statId() {
        return ID + "_" + ship.getId();
    }

    private void stop(CombatEngineAPI engine) {
        ship.getMutableStats().getTimeMult().unmodify(statId());
        if (engine != null) engine.getTimeMult().unmodify(statId());
    }

    @Override
    public String getDisplayText() {
        return "Temporal Shell";
    }

    @Override
    public String getBriefText() {
        // 0.22.0 (the author: "we dont need a "brief:" description of temporal shell"): null, so MagicLib draws none.
        return null;
    }
}
