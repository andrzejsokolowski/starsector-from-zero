package fromzero.compat;

import java.util.ArrayList;
import java.util.List;

import landlordsector.Finders;
import landlordsector.data.FinderDefs;

/**
 * 0.11.0 (FZ-65, the author: "with Landlord Sector, with its headhunters ... it lets you headhunt for captains as
 * well. So with an amazing headhunter, you will be more likely to get more good traits and less bad traits"): the
 * headhunters you have hired in Landlordsector, read from it. The only class that names Landlordsector; it is only
 * loaded while that mod is on (see {@link fromzero.captains.Headhunters}).
 */
public final class LandlordsectorHunters {

    private LandlordsectorHunters() {
    }

    /** Each hired headhunter: {id, name, search fee, search days, bad-trait factor, best (1 or 0), portrait}. */
    public static List<Object[]> hired() {
        List<Object[]> out = new ArrayList<>();
        for (Finders.State s : Finders.hired()) {
            FinderDefs.Def d = s.def();
            if (d == null) continue;
            String portrait = s.person == null ? null : s.person.getPortraitSprite();
            out.add(new Object[] {d.id, d.name(), d.search, d.days, d.badTraits, d.best ? 1 : 0, portrait});
        }
        return out;
    }
}
