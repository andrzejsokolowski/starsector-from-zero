package fromzero.console;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.Feats;
import fromzero.Settings;
import fromzero.leader.Ladder;
import fromzero.leader.Upgrade;
import fromzero.req.Requirement;

/**
 * Test command (0.21.3, the author: "can you give me debug options to fulfil these conditions ingame with
 * FZFulfilNextShipFeats command?"): raises every feat the leader ship's next step asks for to what it asks, the ones in
 * "any N of these" groups included. Materials and credits are not given.
 */
public class FZFulfilNextShipFeats implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("Campaign only.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (!Settings.shipHalf()) {
            Console.showMessage("The leader ship is off in LunaLib.");
            return CommandResult.ERROR;
        }
        Ladder.Step next = Upgrade.next();
        if (next == null) {
            Console.showMessage("Your leader ship is in its final form.");
            return CommandResult.SUCCESS;
        }
        StringBuilder done = new StringBuilder();
        for (Requirement r : next.cost.list()) {
            if (r instanceof Requirement.Group) {
                for (Requirement part : ((Requirement.Group) r).parts()) fulfil(part, done);
            } else {
                fulfil(r, done);
            }
        }
        String list = done.length() == 0 ? " none asked." : done.toString();
        Console.showMessage("Feats for " + Ladder.get().stepName(next.hullId) + " met:" + list);
        return CommandResult.SUCCESS;
    }

    private static void fulfil(Requirement r, StringBuilder done) {
        if (!(r instanceof Requirement.Feat)) return;
        Requirement.Feat f = (Requirement.Feat) r;
        Feats.atLeast(f.key, f.atLeast);
        done.append("\n  ").append(Feats.name(f.key)).append(": ").append(Feats.get(f.key));
    }
}
