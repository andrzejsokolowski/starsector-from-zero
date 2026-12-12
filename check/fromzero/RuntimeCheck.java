package fromzero;

import com.thoughtworks.xstream.XStream;
import com.thoughtworks.xstream.io.xml.DomDriver;

/** Headless checks on the game's own Java: the save state survives an XStream round trip, the day number moves once a day. */
public final class RuntimeCheck {

    private static int failures;

    public static void main(String[] args) {
        checkStateRoundTrip();
        checkDayNumber();
        if (failures > 0) {
            System.err.println(failures + " check(s) failed");
            System.exit(1);
        }
        System.out.println("RuntimeCheck passed");
    }

    private static void checkStateRoundTrip() {
        State state = new State();
        expect("first id", "frame_1", state.newId("frame"));
        state.setLeaderMemberId("member_42");
        XStream xstream = new XStream(new DomDriver());
        String xml = xstream.toXML(state);
        Object back = xstream.fromXML(xml);
        expect("state comes back as State", true, back instanceof State);
        State loaded = (State) back;
        expect("leader id survives", "member_42", loaded.getLeaderMemberId());
        expect("ids keep counting after a load", "frame_2", loaded.newId("frame"));
    }

    private static void checkDayNumber() {
        int last = Clock.dayNumber(206, 12, 31);
        int next = Clock.dayNumber(207, 1, 1);
        expect("new cycle is a new day", true, next != last);
        expect("same date, same number", Clock.dayNumber(206, 3, 15), Clock.dayNumber(206, 3, 15));
        expect("days only go up", true, Clock.dayNumber(206, 3, 16) > Clock.dayNumber(206, 3, 15));
        expect("months only go up", true, Clock.dayNumber(206, 4, 1) > Clock.dayNumber(206, 3, 31));
    }

    private static void expect(String what, Object want, Object got) {
        if (want == null ? got != null : !want.equals(got)) {
            failures++;
            System.err.println("FAIL " + what + ": wanted " + want + ", got " + got);
        }
    }
}
