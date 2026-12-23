package fromzero.console;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import com.fs.starfarer.api.Global;

import fromzero.Settings;
import fromzero.leader.Ladder;
import fromzero.leader.Upgrade;

/**
 * Test command (0.21.0, the author: "build this ship into the game so I can mount weapons onto it and see how it behaves"):
 * puts the leader ship on any step of its line at once, free and anywhere. With no number it lists the steps. 0.22.0 (the
 * author: "rename FZLeaderStep to FZSetLeaderLevel").
 */
public class FZSetLeaderLevel implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (!Settings.shipHalf()) {
            Console.showMessage("The leader ship is turned off in LunaLib.");
            return CommandResult.ERROR;
        }
        Ladder l = Ladder.get();
        String a = args == null ? "" : args.trim();
        if (a.isEmpty()) {
            StringBuilder sb = new StringBuilder("Levels (FZSetLeaderLevel <number>):");
            for (int i = 0; i < l.steps.size(); i++) {
                String id = l.steps.get(i).hullId;
                String name = Global.getSettings().getHullSpec(id) == null ? id : Global.getSettings().getHullSpec(id).getHullName();
                sb.append("\n").append(i).append(": ").append(name).append(" (").append(l.stepName(id)).append(")");
            }
            Console.showMessage(sb.toString());
            return CommandResult.SUCCESS;
        }
        int index;
        try {
            index = Integer.parseInt(a);
        } catch (NumberFormatException e) {
            return CommandResult.BAD_SYNTAX;
        }
        String said = Upgrade.jumpTo(index);
        Console.showMessage(said);
        return said.startsWith("Your leader ship is now") ? CommandResult.SUCCESS : CommandResult.ERROR;
    }
}
