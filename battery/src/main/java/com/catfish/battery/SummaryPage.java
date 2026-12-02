package com.catfish.battery;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.TimeZone;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * The Summary tab, the first page: the battery and charging numbers in one grid of tiles. It reads the same status
 * snapshot, charge sessions and settings as the Status and History pages, on a background thread, every 30 s while shown.
 */
final class SummaryPage extends FrameLayout {
    private static final String TAG = "CatfishBattery";
    private static final long RELOAD_MS = 30000L;
    private static final int PER_ROW = 3;

    private final ChargingUi ui;
    private final LinearLayout grid;
    private boolean visible, loading;
    private long loadedAt;
    private final Runnable tick = this::tick;

    SummaryPage(Context context) {
        super(context);
        ui = new ChargingUi(context);
        LinearLayout card = ui.card();
        addView(card, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout head = ui.row();
        head.setMinimumHeight(ui.dp(76));
        LinearLayout titles = ui.column();
        titles.addView(ui.title("Summary"));
        TextView kicker = ui.kicker();
        ChargingUi.set(kicker, "The battery and charging at a glance");
        titles.addView(kicker);
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams headLp = ChargingUi.fillWidth();
        headLp.bottomMargin = ui.dp(20);
        card.addView(head, headLp);

        ScrollView scroll = new ScrollView(context);
        grid = ui.column();
        scroll.addView(grid, ChargingUi.fillWidth());
        card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    void refresh() {
        if (System.currentTimeMillis() - loadedAt >= RELOAD_MS) load();
    }

    void setVisibleNow(boolean visible) {
        this.visible = visible;
        removeCallbacks(tick);
        if (visible) { load(); postDelayed(tick, RELOAD_MS); }
    }

    private void tick() {
        if (!visible) return;
        refresh();
        postDelayed(tick, RELOAD_MS);
    }

    private void load() {
        if (loading) return;
        loading = true;
        ChargingUi.background(() -> {
            String status, sessions, settings;
            try { status = BatteryDataHub.dataJson(); }
            catch (RuntimeException e) { Log.e(TAG, "Battery status unavailable", e); status = null; }
            try { sessions = BatteryDataHub.sessionsJson(); }
            catch (RuntimeException e) { Log.e(TAG, "Charge sessions unavailable", e); sessions = null; }
            try { settings = BatteryDataHub.settingsJson(); }
            catch (RuntimeException e) { Log.e(TAG, "Battery settings unavailable", e); settings = null; }
            final String a = status, b = sessions, c = settings;
            post(() -> {
                loading = false;
                loadedAt = System.currentTimeMillis();
                render(a, b, c);
            });
        });
    }

    private void render(String statusText, String sessionsText, String settingsText) {
        JSONObject settingsRoot = parse(settingsText);
        JSONObject settings = settingsRoot == null ? null : settingsRoot.optJSONObject("settings");
        TimeZone tz = TimeZone.getDefault();
        HistoryModel history = new HistoryModel(parse(sessionsText), new ChargingCost(settings, tz),
                System.currentTimeMillis(), tz);
        List<SummaryModel.Tile> tiles = new SummaryModel(parse(statusText), history, System.currentTimeMillis()).tiles();

        grid.removeAllViews();
        LinearLayout row = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % PER_ROW == 0) {
                row = ui.row();
                LinearLayout.LayoutParams lp = ChargingUi.fillWidth();
                if (i > 0) lp.topMargin = ui.dp(24);
                grid.addView(row, lp);
            }
            if (i % PER_ROW > 0) row.addView(ui.space(24, 1));
            row.addView(tile(tiles.get(i)), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private static JSONObject parse(String text) {
        if (text == null) return null;
        try { return new JSONObject(text); }
        catch (JSONException e) { Log.w(TAG, "Summary input unreadable", e); return null; }
    }

    /** One tile, styled like the History KPI tiles: label, big value with its unit, and a line under it. */
    private View tile(SummaryModel.Tile t) {
        LinearLayout box = ui.column();
        ui.panel(box);
        box.setPadding(ui.dp(28), ui.dp(28), ui.dp(28), ui.dp(28));
        TextView label = ui.label(24);
        ChargingUi.set(label, t.label);
        box.addView(label);

        TextView value = ui.big(48, 54);
        value.setPadding(0, ui.dp(8), 0, 0);
        SpannableStringBuilder v = new SpannableStringBuilder(t.value);
        if (!t.unit.isEmpty()) {
            int at = v.length();
            v.append(t.unit);
            v.setSpan(new AbsoluteSizeSpan(ui.dp(22)), at, v.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setSpan(new ForegroundColorSpan(ui.muted2), at, v.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        ChargingUi.set(value, v);
        box.addView(value);

        TextView sub = ui.oneLine(ui.text(22, ui.muted, 500));
        sub.setPadding(0, ui.dp(6), 0, 0);
        ChargingUi.set(sub, t.sub);
        box.addView(sub);
        return box;
    }
}
