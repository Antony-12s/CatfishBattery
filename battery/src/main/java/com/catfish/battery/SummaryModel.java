package com.catfish.battery;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONObject;

/**
 * The Summary tab: the home numbers in one place, read from the status snapshot and the charge history the other pages
 * already use (read only). A reading the car did not give shows "--" rather than a guess.
 */
final class SummaryModel {
    /** One tile: a label, a big value, a smaller unit after it, and a line under it. */
    static final class Tile {
        final String label, value, unit, sub;
        Tile(String label, String value, String unit, String sub) {
            this.label = label;
            this.value = value;
            this.unit = unit;
            this.sub = sub;
        }
    }

    private static final double MV_PER_V = 1000d;

    private final JSONObject status;
    private final HistoryModel history;

    SummaryModel(JSONObject status, HistoryModel history) {
        this.status = status;
        this.history = history;
    }

    List<Tile> tiles() {
        List<Tile> t = new ArrayList<>();
        Double soc = ChargingCost.num(status, "soc"), range = ChargingCost.num(status, "rangeKm");
        t.add(new Tile("State of charge", ChargingModel.fixed(soc, 0, ""), unit(soc, " %"),
                range == null ? "" : ChargingModel.fixed(range, 0, " km range")));

        JSONObject soh = status == null ? null : status.optJSONObject("soh");
        Double pct = soh == null ? null : ChargingCost.num(soh, "pct");
        t.add(new Tile("Health (SOH)", ChargingModel.fixed(pct, 1, ""), unit(pct, " %"), "BECM state of health"));

        Double max = ChargingCost.num(status, "cellMaxV"), min = ChargingCost.num(status, "cellMinV");
        Double spread = max == null || min == null ? null : (max - min) * MV_PER_V;
        t.add(new Tile("Cell spread", ChargingModel.fixed(spread, 0, ""), unit(spread, " mV"),
                max == null ? "" : "highest cell " + ChargingModel.fixed(max, 3, " V")));

        HistoryModel.Kpi month = history.kpis().get(0);
        t.add(new Tile(month.label, month.value, month.unit, month.sub));

        HistoryModel.Row trip = history.latestTrip();
        t.add(trip == null
                ? new Tile("Latest trip", UiFormat.MISSING, "", "needs two charges with the odometer")
                : new Tile("Latest trip", ChargingModel.fixed(trip.whPerKm, 0, ""), " Wh/km",
                        ChargingModel.fixed(trip.tripKm, 0, " km") + " since the charge before"));

        HistoryModel.Row last = history.newest();
        t.add(last == null
                ? new Tile("Last charge", UiFormat.MISSING, "", "")
                : new Tile("Last charge", last.kwh, "", last.when + " · " + last.cost));
        return t;
    }

    private static String unit(Double v, String unit) { return v == null ? "" : unit; }
}
