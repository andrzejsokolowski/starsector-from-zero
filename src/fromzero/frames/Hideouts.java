package fromzero.frames;

import java.awt.Color;
import java.util.Random;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.NascentGravityWellAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.enc.AbyssalRogueStellarObjectEPEC;
import com.fs.starfarer.api.impl.campaign.ids.Conditions;
import com.fs.starfarer.api.impl.campaign.ids.Planets;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.procgen.NebulaEditor;
import com.fs.starfarer.api.impl.campaign.procgen.StarSystemGenerator.StarSystemType;
import com.fs.starfarer.api.impl.campaign.terrain.HyperspaceTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.world.GateHaulerLocation;
import com.fs.starfarer.api.util.Misc;

/**
 * 0.28.0 (FZ-106 Changes 2): the two places made for unique frames, both one planet in deep space. The Outback (the author:
 * "a new system that can only be accessed by transverse jumping in (kinda like alpha site) ... only a small purple cloud in
 * hyperspace. Make it stay in one spot, so anyone who knows it's there can go grab it without the research, too") holds the
 * Boomerang from the start of every campaign. The Reef ("deep in abyssal hyperspace somewhere") holds the Coral.
 */
public final class Hideouts {

    /** Tag of the Boomerang's system, and of the Coral's. */
    public static final String OUTBACK = "fz_outback";
    public static final String REEF = "fz_reef";

    /** The same spot in every campaign: halfway from the core worlds to the bottom right corner of the map. */
    public static final float OUTBACK_X = 38000f;
    public static final float OUTBACK_Y = -29000f;

    private static final Color OUTBACK_LIGHT = new Color(225, 200, 255, 255);
    private static final Color CLOUD = new Color(125, 50, 255);

    /** How deep in the abyss the Reef lies (the game's own depth: 1 at its edge, about 20 in the corner), and its distance to others. */
    private static final float LEAST_DEPTH = 5f;
    private static final float MOST_DEPTH = 11f;
    private static final float APART = 6000f;

    private Hideouts() {
    }

    public static StarSystemAPI find(String tag) {
        for (StarSystemAPI s : Global.getSector().getStarSystems()) if (s.hasTag(tag)) return s;
        return null;
    }

    /** The planet the frame of this place drifts around. */
    public static PlanetAPI planet(StarSystemAPI s) {
        return s == null || s.getPlanets().isEmpty() ? null : s.getPlanets().get(0);
    }

    /**
     * The Boomerang's system. Made on a new game before the random stars are, because the game keeps those away from every
     * system it finds there.
     */
    public static StarSystemAPI outback() {
        StarSystemAPI there = find(OUTBACK);
        if (there != null) return there;
        StarSystemAPI s = deepSpace("Outback", OUTBACK_X, OUTBACK_Y, OUTBACK_LIGHT);
        s.addTag(OUTBACK);
        s.addTag(Tags.THEME_UNSAFE);
        s.addTag(Tags.SYSTEM_CUT_OFF_FROM_HYPER);
        clearClouds(s.getLocation());
        PlanetAPI planet = planet(s, "fz_outback_planet", "Woomera", Planets.BARREN, 140f);
        s.generateAnchorIfNeeded();
        // No jump-point: only this well, which takes a Transverse Jump.
        NascentGravityWellAPI well = Global.getSector().createNascentGravityWell(planet, 50f);
        well.addTag(Tags.NO_ENTITY_TOOLTIP);
        well.addTag(OUTBACK);
        well.setColorOverride(CLOUD);
        Global.getSector().getHyperspace().addEntity(well);
        well.autoUpdateHyperLocationBasedOnInSystemEntityAtRadius(planet, 0f);
        return s;
    }

    /** The Coral's system, somewhere deep in the abyss and away from anything else there. */
    public static StarSystemAPI reef(Random random) {
        StarSystemAPI there = find(REEF);
        if (there != null) return there;
        Vector2f at = deep(random);
        StarSystemAPI s = deepSpace("Reef", at.x, at.y, GateHaulerLocation.ABYSS_AMBIENT_LIGHT_COLOR);
        s.addTag(REEF);
        s.addTag(Tags.SYSTEM_ABYSSAL);
        planet(s, "fz_reef_planet", Misc.genEntityCatalogId(null, -1, -1, -1, Misc.CatalogEntryType.PLANET),
                Planets.CRYOVOLCANIC, 130f);
        s.autogenerateHyperspaceJumpPoints(true, false, false);
        AbyssalRogueStellarObjectEPEC.setAbyssalDetectedRanges(s);
        return s;
    }

    private static StarSystemAPI deepSpace(String name, float x, float y, Color light) {
        StarSystemAPI s = Global.getSector().createStarSystem(name);
        // Without this its name ends in "Star System".
        s.setName(name);
        s.setType(StarSystemType.DEEP_SPACE);
        s.addTag(Tags.THEME_HIDDEN);
        s.addTag(Tags.THEME_SPECIAL);
        s.setBackgroundTextureFilename("graphics/backgrounds/background4.jpg");
        s.getLocation().set(x, y);
        SectorEntityToken center = s.initNonStarCenter();
        s.setLightColor(light);
        center.addTag(Tags.AMBIENT_LS);
        return s;
    }

    private static PlanetAPI planet(StarSystemAPI s, String id, String name, String type, float radius) {
        PlanetAPI p = s.addPlanet(id, s.getCenter(), name, type, 0f, radius, 1200f, 40f);
        p.getMarket().addCondition(Conditions.NO_ATMOSPHERE);
        p.getMarket().addCondition(Conditions.COLD);
        p.getMarket().addCondition(Conditions.DARK);
        // The usual text for a barren world mentions its star.
        if (Planets.BARREN.equals(p.getSpec().getDescriptionId())) p.setDescriptionIdOverride("barren_deep_space");
        p.setOrbit(null);
        p.setLocation(0f, 0f);
        return p;
    }

    /** No hyperspace storm over the well. */
    private static void clearClouds(Vector2f at) {
        if (Misc.getHyperspaceTerrain() == null) return;
        HyperspaceTerrainPlugin terrain = (HyperspaceTerrainPlugin) Misc.getHyperspaceTerrain().getPlugin();
        new NebulaEditor(terrain).clearArc(at.x, at.y, 0f, 200f, 0f, 360f);
    }

    private static Vector2f deep(Random random) {
        float w = Global.getSettings().getFloat("sectorWidth");
        float h = Global.getSettings().getFloat("sectorHeight");
        Vector2f best = new Vector2f(-w / 2f + 9000f, -h / 2f + 6000f);
        float bestRoom = -1f;
        for (int i = 0; i < 2000; i++) {
            Vector2f v = new Vector2f(-w / 2f + random.nextFloat() * w, -h / 2f + random.nextFloat() * h);
            float depth = Misc.getAbyssalDepth(v, true);
            if (depth < LEAST_DEPTH || depth > MOST_DEPTH) continue;
            float room = room(v);
            if (room >= APART) return v;
            if (room > bestRoom) {
                best = v;
                bestRoom = room;
            }
        }
        return best;
    }

    /** The distance to the nearest system, or to the player when nearer. */
    private static float room(Vector2f v) {
        float room = Float.MAX_VALUE;
        for (StarSystemAPI s : Global.getSector().getStarSystems()) room = Math.min(room, Misc.getDistance(v, s.getLocation()));
        SectorEntityToken fleet = Global.getSector().getPlayerFleet();
        LocationAPI at = fleet == null ? null : fleet.getContainingLocation();
        return at == null ? room : Math.min(room, Misc.getDistance(v, fleet.getLocationInHyperspace()));
    }
}
