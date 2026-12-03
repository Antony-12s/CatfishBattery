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
    private final long now;

    /** {@code now} decides whether the live readings are fresh; a stale or offline stream shows "--", not an old number. */
    SummaryModel(JSONObject status, HistoryModel history, long now) {
        this.status = status;
        this.history = history;
        this.now = now;
    }

    private boolean live() {
        if (status == null || !status.optBoolean("streamConnected", false)) return false;
        long updated = status.optLong("lastUpdatedMs", 0);
        return updated > 0 && now - updated < StatusFreshness.STALE_MS;
    }

    private Double reading(String key, double lo, double hi) {
        Double v = live() ? ChargingCost.num(status, key) : null;
        return v == null || v < lo || v > hi ? null : v;
    }

    List<Tile> tiles() {
        List<Tile> t = new ArrayList<>();
        Double soc = reading("soc", 0, 100), range = reading("rangeKm", 0, 1500);
        t.add(new Tile("State of charge", ChargingModel.fixed(soc, 0, ""), unit(soc, " %"),
                range == null ? "" : ChargingModel.fixed(range, 0, " km range")));

        JSONObject soh = status == null ? null : status.optJSONObject("soh");
        Double pct = soh == null ? null : ChargingCost.num(soh, "pct");
        if (pct != null && (pct <= 0 || pct > 100)) pct = null;
        String source = soh == null ? null : soh.optString("source", null);
        boolean becm = SohRecorder.BECM.equals(source);
        String sohText = pct == null ? UiFormat.MISSING : SchematicReadings.soh(pct, source);
        if (sohText.endsWith(" %")) sohText = sohText.substring(0, sohText.length() - 2);
        t.add(new Tile("Health (SOH)", sohText, unit(pct, " %"),
                pct == null ? "" : becm ? "BECM state of health" : "estimate from pack energy"));

        Double max = reading("cellMaxV", 2, 5), min = reading("cellMinV", 2, 5);
        Double spread = max == null || min == null ? null : (max - min) * MV_PER_V;
        t.add(new Tile("Cell spread", ChargingModel.fixed(spread, 0, ""), unit(spread, " mV"),
                max == null ? "" : "highest cell " + ChargingModel.fixed(max, 3, " V")));

        HistoryModel.Kpi month = history.kpis().get(0);
        t.add(new Tile(month.label, month.value, month.unit, month.sub));

        HistoryModel.MonthDrive drive = history.monthDrive();
        String counted = drive.counted + " of " + HistoryModel.plural(drive.total) + " have distance";
        t.add(new Tile("Distance this month", ChargingModel.fixed(drive.km, 0, ""), unit(drive.km, " km"),
                drive.km == null ? "needs charges with the odometer" : counted));
        t.add(new Tile("Cost per km", drive.perKmText, unit(drive.perKm, " /km"),
                drive.perKm == null ? "" : drive.moneyText + " charged over those km"));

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
