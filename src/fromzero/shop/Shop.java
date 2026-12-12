package fromzero.shop;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.characters.PersonAPI;

/**
 * A frame merchant on one market and the frames for sale there. In the save: keep field names.
 */
public class Shop {

    public String marketId;
    public PersonAPI person;
    /** When the listings were last rolled (campaign clock). 0 means never. */
    public long rolledAt;
    public List<Listing> listings;

    public List<Listing> listings() {
        if (listings == null) listings = new ArrayList<>();
        return listings;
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
