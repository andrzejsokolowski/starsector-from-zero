package fromzero.console;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.State;
import fromzero.flotilla.Workshop;
import fromzero.req.Requirement;
import fromzero.research.Research;
import fromzero.research.ResearchDefs;

/**
 * Test command (FZ-69, the author: "research all"): every research node done with its effects, every ring's study
 * done and its feats met, and the queue emptied.
 */
public class FZResearchAll implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        State s = State.get();
        ResearchDefs d = ResearchDefs.get();
        for (ResearchDefs.Ring r : d.rings) {
            if (r.needsStudy() && !s.studied().contains(r.id)) s.studied().add(r.id);
            for (Requirement q : r.feat.list()) {
                if (q instanceof Requirement.Feat) {
                    Requirement.Feat ft = (Requirement.Feat) q;
                    Long had = s.feats().get(ft.key);
                    if (had == null || had < ft.atLeast) s.feats().put(ft.key, ft.atLeast);
                }
            }
        }
        int n = 0;
        for (ResearchDefs.Node node : d.nodes.values()) {
            if (s.researched().contains(node.id)) continue;
            s.researched().add(node.id);
            Research.apply(node, s);
            n++;
        }
        s.researchQueue().clear();
        Workshop.refreshFleet();
        Console.showMessage("Researched " + n + " nodes; every tier is open.");
        return CommandResult.SUCCESS;
    }
}
