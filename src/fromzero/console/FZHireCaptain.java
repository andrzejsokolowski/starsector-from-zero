package fromzero.console;

import java.util.ArrayList;
import java.util.List;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.captains.CaptainDefs;
import fromzero.captains.Captains;

/** Test command (FZ-51, FZ-150): hires a captain, or all of them, for free, wherever they are. */
public class FZHireCaptain implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        String a = args.trim().toLowerCase(java.util.Locale.ROOT);
        List<String> ids = new ArrayList<>();
        for (CaptainDefs.Def d : CaptainDefs.get().all()) ids.add(d.id);
        if (a.isEmpty() || (!"all".equals(a) && !ids.contains(a))) {
            Console.showMessage("Captains: all, " + String.join(", ", ids));
            return CommandResult.BAD_SYNTAX;
        }
        int n = 0;
        for (String id : ids) if (("all".equals(a) || id.equals(a)) && Captains.hireFree(id)) n++;
        Console.showMessage("Hired " + n + " captain(s).");
        return CommandResult.SUCCESS;
    }
}
