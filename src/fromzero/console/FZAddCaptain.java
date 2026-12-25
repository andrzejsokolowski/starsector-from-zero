package fromzero.console;

import java.util.Random;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.characters.PersonAPI;

import fromzero.State;
import fromzero.captains.Captain;
import fromzero.captains.CaptainDefs;
import fromzero.captains.Captains;
import fromzero.frames.Frame;
import fromzero.frames.Frames;

/**
 * Test command (FZ-69, the author: "fzaddcaptain"): a captain hired for free, with random grades and traits, or every
 * grade set to one letter. They take the frame shown on the Frames or Modules page if it has no captain.
 */
public class FZAddCaptain implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        String a = args.trim().toUpperCase(java.util.Locale.ROOT);
        CaptainDefs d = CaptainDefs.get();
        int grade = -1;
        if (!a.isEmpty()) {
            grade = d.letters().contains(a) ? d.grades.indexOf(a) : -1;
            if (grade < 0) {
                Console.showMessage("Grades: " + String.join(", ", d.letters()) + " (or nothing for random ones).");
                return CommandResult.BAD_SYNTAX;
            }
        }
        Random random = new Random();
        Captain c = Captains.make(random);
        if (grade >= 0) {
            c.piloting = grade;
            c.operations = grade;
            c.charisma = grade;
        }
        FactionAPI faction = Global.getSector().getFaction(d.faction);
        if (faction != null) {
            PersonAPI p = faction.createRandomPerson(random);
            if (p != null) {
                p.setRankId("spacer");
                p.setPostId("fz_frame_captain");
                c.person = p;
            }
        }
        c.id = State.get().newId("captain");
        Captains.hired().add(c);
        Frame f = Frames.find(fromzero.ui.FromZeroPage.selectedFrameId());
        String on = "";
        if (f != null && Captains.of(f) == null) {
            Captains.assign(c, f.id);
            on = " on " + f.name;
        }
        Console.showMessage("Hired " + c.name() + on + ": Piloting " + Captains.letter(c, CaptainDefs.PILOTING)
                + ", Operations " + Captains.letter(c, CaptainDefs.OPERATIONS) + ", Charisma "
                + Captains.letter(c, CaptainDefs.CHARISMA) + ".");
        return CommandResult.SUCCESS;
    }
}
