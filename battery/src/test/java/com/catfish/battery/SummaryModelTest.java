package com.catfish.battery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.json.JSONObject;
import org.junit.Test;

public class SummaryModelTest {
    static final long WED = HistoryModelTest.WED, DAY = HistoryModelTest.DAY;

    static HistoryModel history(String sessions) throws Exception {
        return new HistoryModel(new JSONObject("{\"sessions\":[" + sessions + "],\"live\":null}"),
                ChargingCostTest.cost(), WED, ChargingCostTest.BKK);
    }

    static SummaryModel.Tile tile(SummaryModel model, String label) {
        for (SummaryModel.Tile t : model.tiles()) if (t.label.equals(label)) return t;
        throw new AssertionError("no tile " + label);
    }

    static final String OLDER = "{\"start\":" + (WED - DAY) + ",\"end\":" + (WED - DAY + 3900000L)
            + ",\"socStart\":40,\"socEnd\":80,\"kwhIn\":19,\"kwhAdded\":20,\"peakKw\":7.1,\"type\":\"ac\",\"parked\":false,"
            + "\"charger\":null,\"odoStart\":1000,\"odoEnd\":1010,\"tripKm\":190,\"whPerKm\":147.368}";
    static final String NEWER = "{\"start\":" + WED + ",\"end\":" + (WED + 3900000L)
            + ",\"socStart\":40,\"socEnd\":80,\"kwhIn\":13,\"kwhAdded\":12,\"peakKw\":50,\"type\":\"dc\",\"parked\":false,"
            + "\"charger\":null,\"odoStart\":1010,\"odoEnd\":1105,\"tripKm\":95,\"whPerKm\":126.316}";

    @Test
    public void tilesShowTheStatusReadingsAndTheSummaryOfCharges() throws Exception {
        JSONObject status = new JSONObject("{\"soc\":80.9,\"rangeKm\":310.4,\"soh\":{\"pct\":92.5},"
                + "\"cellMaxV\":4.123,\"cellMinV\":4.101}");
        SummaryModel model = new SummaryModel(status, history(OLDER + "," + NEWER));
        assertEquals(6, model.tiles().size());
        SummaryModel.Tile soc = tile(model, "State of charge");
        assertEquals("81", soc.value);
        assertEquals(" %", soc.unit);
        assertEquals("310 km range", soc.sub);
        SummaryModel.Tile soh = tile(model, "Health (SOH)");
        assertEquals("92.5", soh.value);
        SummaryModel.Tile spread = tile(model, "Cell spread");
        assertEquals("22", spread.value);
        assertEquals(" mV", spread.unit);
        assertEquals("highest cell 4.123 V", spread.sub);
    }

    @Test
    public void latestTripComesFromTheNewestChargeThatHasOne() throws Exception {
        SummaryModel model = new SummaryModel(new JSONObject("{}"), history(OLDER + "," + NEWER));
        SummaryModel.Tile trip = tile(model, "Latest trip");
        assertEquals("126", trip.value);
        assertEquals(" Wh/km", trip.unit);
        assertEquals("95 km since the charge before", trip.sub);
        SummaryModel.Tile last = tile(model, "Last charge");
        assertEquals("+12.0 kWh", last.value);
    }

    @Test
    public void missingReadingsShowADashAndNoGuess() throws Exception {
        SummaryModel model = new SummaryModel(new JSONObject("{}"), history(""));
        assertEquals("--", tile(model, "State of charge").value);
        assertEquals("", tile(model, "State of charge").unit);
        assertEquals("--", tile(model, "Health (SOH)").value);
        assertEquals("--", tile(model, "Cell spread").value);
        SummaryModel.Tile trip = tile(model, "Latest trip");
        assertEquals("--", trip.value);
        assertEquals("needs two charges with the odometer", trip.sub);
        assertEquals("--", tile(model, "Last charge").value);
    }

    @Test
    public void aNullStatusIsTheSameAsNoReadings() throws Exception {
        SummaryModel model = new SummaryModel(null, history(NEWER));
        assertNotNull(model.tiles());
        assertEquals("--", tile(model, "State of charge").value);
        assertEquals("--", tile(model, "Cell spread").value);
    }
}
