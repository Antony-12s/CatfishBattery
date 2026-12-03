package com.catfish.battery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.json.JSONObject;
import org.junit.Test;

public class SummaryModelTest {
    static final long WED = HistoryModelTest.WED, DAY = HistoryModelTest.DAY;
    static final long NOW = WED + 10 * DAY;
    static final String FRESH = "\"streamConnected\":true,\"lastUpdatedMs\":" + (NOW - 1000) + ",";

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
        JSONObject status = new JSONObject("{" + FRESH + "\"soc\":80.9,\"rangeKm\":310.4,\"soh\":{\"pct\":92.5,\"source\":\"canspi\"},"
                + "\"cellMaxV\":4.123,\"cellMinV\":4.101}");
        SummaryModel model = new SummaryModel(status, history(OLDER + "," + NEWER), NOW);
        assertEquals(8, model.tiles().size());
        SummaryModel.Tile soc = tile(model, "State of charge");
        assertEquals("81", soc.value);
        assertEquals(" %", soc.unit);
        assertEquals("310 km range", soc.sub);
        SummaryModel.Tile soh = tile(model, "Health (SOH)");
        assertEquals("92.5", soh.value);
        assertEquals("estimate from pack energy", soh.sub);
        SummaryModel.Tile spread = tile(model, "Cell spread");
        assertEquals("22", spread.value);
        assertEquals(" mV", spread.unit);
        assertEquals("highest cell 4.123 V", spread.sub);
    }

    @Test
    public void monthDistanceAndCostPerKmUseTheChargesThatHaveDistance() throws Exception {
        // home ac on-peak 20 kWh: 20/0.9*6 = 133.33; volta dc 12 kWh: 12/0.95*7.5 = 94.74; 285 km together
        SummaryModel model = new SummaryModel(new JSONObject("{}"), history(OLDER + "," + NEWER), NOW);
        SummaryModel.Tile km = tile(model, "Distance this month");
        assertEquals("285", km.value);
        assertEquals(" km", km.unit);
        assertEquals("2 of 2 charges have distance", km.sub);
        SummaryModel.Tile perKm = tile(model, "Cost per km");
        assertEquals("฿0.80", perKm.value);
        assertEquals(" /km", perKm.unit);
        assertEquals("฿228 charged over those km", perKm.sub);
    }

    @Test
    public void chargesWithoutDistanceAreLeftOutOfBothSides() throws Exception {
        String noOdometer = "{\"start\":" + (WED - 2 * DAY) + ",\"end\":" + (WED - 2 * DAY + 3900000L)
                + ",\"socStart\":40,\"socEnd\":80,\"kwhIn\":19,\"kwhAdded\":20,\"peakKw\":50,\"type\":\"dc\",\"parked\":false,\"charger\":null}";
        SummaryModel model = new SummaryModel(new JSONObject("{}"), history(noOdometer + "," + NEWER), NOW);
        assertEquals("95", tile(model, "Distance this month").value);
        assertEquals("1 of 2 charges have distance", tile(model, "Distance this month").sub);
        // only the 94.74 charge over 95 km, not the 157.89 one that has no distance
        assertEquals("฿1.00", tile(model, "Cost per km").value);
    }

    @Test
    public void noDistanceMeansDashesNotZero() throws Exception {
        SummaryModel model = new SummaryModel(new JSONObject("{}"), history(""), NOW);
        assertEquals("--", tile(model, "Distance this month").value);
        assertEquals("", tile(model, "Distance this month").unit);
        assertEquals("--", tile(model, "Cost per km").value);
        assertEquals("", tile(model, "Cost per km").unit);
    }

    @Test
    public void becmHealthKeepsTwoDecimalsAndSaysBecm() throws Exception {
        JSONObject status = new JSONObject("{\"soh\":{\"pct\":96.44,\"source\":\"becm\"}}");
        SummaryModel.Tile soh = tile(new SummaryModel(status, history(""), NOW), "Health (SOH)");
        assertEquals("96.44", soh.value);
        assertEquals(" %", soh.unit);
        assertEquals("BECM state of health", soh.sub);
    }

    @Test
    public void staleOrOfflineStreamShowsNoLiveNumbers() throws Exception {
        String readings = "\"soc\":80,\"rangeKm\":300,\"cellMaxV\":4.1,\"cellMinV\":4.0}";
        JSONObject stale = new JSONObject("{\"streamConnected\":true,\"lastUpdatedMs\":" + (NOW - 7000) + "," + readings);
        JSONObject offline = new JSONObject("{\"streamConnected\":false,\"lastUpdatedMs\":" + (NOW - 100) + "," + readings);
        for (JSONObject status : new JSONObject[] {stale, offline}) {
            SummaryModel model = new SummaryModel(status, history(""), NOW);
            assertEquals("--", tile(model, "State of charge").value);
            assertEquals("", tile(model, "State of charge").sub);
            assertEquals("--", tile(model, "Cell spread").value);
        }
    }

    @Test
    public void outOfRangeReadingsAreNotShown() throws Exception {
        JSONObject status = new JSONObject("{" + FRESH + "\"soc\":250,\"rangeKm\":9000,\"soh\":{\"pct\":0}}");
        SummaryModel model = new SummaryModel(status, history(""), NOW);
        assertEquals("--", tile(model, "State of charge").value);
        assertEquals("--", tile(model, "Health (SOH)").value);
    }

    @Test
    public void latestTripComesFromTheNewestChargeThatHasOne() throws Exception {
        SummaryModel model = new SummaryModel(new JSONObject("{}"), history(OLDER + "," + NEWER), NOW);
        SummaryModel.Tile trip = tile(model, "Latest trip");
        assertEquals("126", trip.value);
        assertEquals(" Wh/km", trip.unit);
        assertEquals("95 km since the charge before", trip.sub);
        SummaryModel.Tile last = tile(model, "Last charge");
        assertEquals("+12.0 kWh", last.value);
    }

    @Test
    public void missingReadingsShowADashAndNoGuess() throws Exception {
        SummaryModel model = new SummaryModel(new JSONObject("{}"), history(""), NOW);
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
        SummaryModel model = new SummaryModel(null, history(NEWER), NOW);
        assertNotNull(model.tiles());
        assertEquals("--", tile(model, "State of charge").value);
        assertEquals("--", tile(model, "Cell spread").value);
    }
}
