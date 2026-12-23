package fromzero.console;

import java.util.ArrayList;
import java.util.List;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.flotilla.Workshop;
import fromzero.frames.Catalog;
import fromzero.frames.Frame;
import fromzero.frames.Frames;

/**
 * Test command (FZ-69, the author: "fzchangegrade of current selected ship"): sets a grade of the frame shown on the
 * Frames or Modules page (the first frame if none was shown), through its grade steps.
 */
public class FZChangeGrade implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        String[] a = args.trim().toLowerCase(java.util.Locale.ROOT).split("\\s+");
        List<String> props = new ArrayList<>(Catalog.get().properties.keySet());
        if (a.length != 2 || !(props.contains(a[0]) || "all".equals(a[0]))) {
            Console.showMessage("fzchangegrade <" + String.join("|", props) + "|all> <grade F to S+>");
            return CommandResult.BAD_SYNTAX;
        }
        int target = -1;
        for (int g = 0; g <= Catalog.MAX_GRADE; g++) {
            if (Catalog.grade(g).equalsIgnoreCase(a[1])) target = g;
        }
        if (target < 0) {
            Console.showMessage("Grades: F, E, D, C, B, A, S, S+.");
            return CommandResult.BAD_SYNTAX;
        }
        Frame f = Frames.find(fromzero.ui.FromZeroPage.selectedFrameId());
        if (f == null && !Frames.owned().isEmpty()) f = Frames.owned().get(0);
        if (f == null) {
            Console.showMessage("You have no frames.");
            return CommandResult.ERROR;
        }
        List<String> changed = new ArrayList<>();
        for (String p : props) {
            if (!"all".equals(a[0]) && !p.equals(a[0])) continue;
            // 0.18.7 (FZ-69, "Weight ended at C": a grade held at F or S+ hides how far past it the sum is, so a step of
            // target - now fell short): one step at a time until the grade, captain included, is the target.
            int now = f.grade(p);
            for (int i = 0; i < 64 && now != target; i++) {
                f.steps().merge(p, target > now ? 1 : -1, Integer::sum);
                now = f.grade(p);
            }
            changed.add(Catalog.get().properties.get(p).name + " " + Catalog.grade(f.grade(p)));
        }
        Workshop.refreshFleet();
        Console.showMessage(f.name + ": " + String.join(", ", changed) + ".");
        return CommandResult.SUCCESS;
    }
}
