package fromzero.shop;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.characters.PersonAPI;

/**
 * A frame merchant on one market, and the frames and (1.2.0) modules for sale there. In the save: keep field names.
 */
public class Shop {

    public String marketId;
    public PersonAPI person;
    /** When the listings were last rolled (campaign clock). 0 means never. */
    public long rolledAt;
    public List<Listing> listings;
    /** 1.5.0 (FZ-128): the listings hold one of every frame; false in older saves, whose merchants get the missing ones. */
    public boolean everyFrame;

    public List<Listing> listings() {
        if (listings == null) listings = new ArrayList<>();
        return listings;
    }

    /** 1.2.0 (FZ-125): the modules for sale; null in older saves until they are first rolled. */
    public List<ModuleListing> modules;

    public List<ModuleListing> modules() {
        return modules == null ? new ArrayList<>() : modules;
    }

    /** 1.2.0 (FZ-125): one module for sale. */
    public static class ModuleListing {
        /** Module type id in modules.json. */
        public String type;
        public float price;

        public fromzero.flotilla.Modules.Type type() {
            return fromzero.flotilla.Modules.get().type(type);
        }
    }

    /** One frame for sale. */
    public static class Listing {
        public String model;
        public List<String> traits;
        /** The price in credits, the model's price moved by its traits. */
        public float price;

        public List<String> traits() {
            if (traits == null) traits = new ArrayList<>();
            return traits;
        }
    }
}
