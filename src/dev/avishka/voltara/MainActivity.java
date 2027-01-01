package dev.avishka.voltara;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    TextView subLine, etaLine;
    TextView vAvg, vMin, vMax, vSession, vVoltage, vTemp, vHealth, vCharge;
    GaugeView gauge;
    GraphView graph;
    BatteryManager bm;
    Handler h = new Handler(Looper.getMainLooper());
    ArrayDeque<Float> history = new ArrayDeque<>();
    float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
    double sum = 0; int count = 0;
    long sessionStart = System.currentTimeMillis();
    int startLevel = -1;
    CurrentReader currentReader = new CurrentReader();

    static final int BG = 0xFF0B1220, CARD = 0xFF111C30, GREEN = 0xFF4ADE80,
            AMBER = 0xFFFBBF24, TEXT = 0xFFE2E8F0, MUTED = 0xFF8FA3BF;

    int dp(int v){ return (int)(v * getResources().getDisplayMetrics().density); }

    TextView tv(String s, float size, int color, boolean bold){
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    LinearLayout card(){
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD); bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), 0xFF1E293B);
        c.setBackground(bg);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        return c;
    }

    // label + value stat cell; returns value TextView via holder array
    LinearLayout statCell(String label, TextView[] holder){
        LinearLayout c = card();
        c.addView(tv(label, 11, MUTED, true));
        TextView v = tv("--", 19, TEXT, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(4); c.addView(v, lp);
        holder[0] = v;
        return c;
    }

    LinearLayout row(LinearLayout a, LinearLayout b){
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(0,-2,1);
        la.rightMargin = dp(6); r.addView(a, la);
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(0,-2,1);
        lb.leftMargin = dp(6); r.addView(b, lb);
        LinearLayout.LayoutParams lr = new LinearLayout.LayoutParams(-1,-2);
        lr.topMargin = dp(12); r.setLayoutParams(lr);
        return r;
    }

    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(26), dp(18), dp(26));
        scroll.addView(root);

        root.addView(tv("⚡ Voltara", 27, 0xFFFFFFFF, true));
        root.addView(tv("Live charging meter", 13, MUTED, false));

        gauge = new GaugeView(this);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, dp(280));
        gl.topMargin = dp(10); root.addView(gauge, gl);

        subLine = tv("", 16, TEXT, true);
        subLine.setGravity(Gravity.CENTER);
        root.addView(subLine);
        etaLine = tv("", 13, MUTED, false);
        etaLine.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1,-2);
        el.topMargin = dp(3); root.addView(etaLine, el);

        LinearLayout graphCard = card();
        graphCard.addView(tv("CURRENT — LAST 2 MINUTES", 11, MUTED, true));
        graph = new GraphView(this);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, dp(140));
        gp.topMargin = dp(8); graphCard.addView(graph, gp);
        LinearLayout.LayoutParams gc = new LinearLayout.LayoutParams(-1,-2);
        gc.topMargin = dp(18); root.addView(graphCard, gc);

        TextView[] h1=new TextView[1], h2=new TextView[1], h3=new TextView[1], h4=new TextView[1],
                   h5=new TextView[1], h6=new TextView[1], h7=new TextView[1], h8=new TextView[1];
        root.addView(row(statCell("AVERAGE", h1), statCell("SESSION", h2)));
        root.addView(row(statCell("MIN", h3), statCell("MAX", h4)));
        root.addView(row(statCell("VOLTAGE", h5), statCell("TEMPERATURE", h6)));
        root.addView(row(statCell("HEALTH", h7), statCell("CHARGE LEFT", h8)));
        vAvg=h1[0]; vSession=h2[0]; vMin=h3[0]; vMax=h4[0];
        vVoltage=h5[0]; vTemp=h6[0]; vHealth=h7[0]; vCharge=h8[0];

        // Menu / settings: charging notification on-off toggle
        LinearLayout menuCard = card();
        menuCard.addView(tv("MENU", 11, MUTED, true));
        LinearLayout notifRow = new LinearLayout(this);
        notifRow.setOrientation(LinearLayout.HORIZONTAL);
        notifRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout notifText = new LinearLayout(this);
        notifText.setOrientation(LinearLayout.VERTICAL);
        notifText.addView(tv("Charging notification", 16, TEXT, true));
        notifText.addView(tv("Shows live mA in the notification bar, only while charging",
                12, MUTED, false));
        notifRow.addView(notifText, new LinearLayout.LayoutParams(0, -2, 1));
        final Switch notifSwitch = new Switch(this);
        notifSwitch.setChecked(ChargeService.isEnabled(this));
        notifSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton btn, boolean on) {
                ChargeService.setEnabled(MainActivity.this, on);
                if (on) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[]{
                            "android.permission.POST_NOTIFICATIONS"}, 1);
                    }
                    ChargeService.startIfCharging(MainActivity.this);
                } else {
                    ChargeService.stop(MainActivity.this);
                }
            }
        });
        notifRow.addView(notifSwitch);
        LinearLayout.LayoutParams nr = new LinearLayout.LayoutParams(-1, -2);
        nr.topMargin = dp(8); menuCard.addView(notifRow, nr);
        TextView battHint = tv("If the notification disappears on Xiaomi/Huawei, "
                + "set Voltara battery use to Unrestricted / manual launch. Tap here to open battery settings.",
                12, MUTED, false);
        battHint.setOnClickListener(new View.OnClickListener(){
            public void onClick(View v){
                try {
                    startActivity(new Intent(
                        android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Exception e) {
                    try {
                        startActivity(new Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {}
                }
            }
        });
        LinearLayout.LayoutParams bh = new LinearLayout.LayoutParams(-1, -2);
        bh.topMargin = dp(12); menuCard.addView(battHint, bh);
        LinearLayout.LayoutParams mc = new LinearLayout.LayoutParams(-1, -2);
        mc.topMargin = dp(18); root.addView(menuCard, mc);

        Button reset = new Button(this);
        reset.setText("Reset session");
        reset.setTextColor(TEXT);
        GradientDrawable rb = new GradientDrawable();
        rb.setColor(0xFF1E293B); rb.setCornerRadius(dp(14));
        reset.setBackground(rb);
        reset.setOnClickListener(new View.OnClickListener(){
            public void onClick(View v){
                history.clear(); min = Float.MAX_VALUE; max = -Float.MAX_VALUE;
                sum = 0; count = 0; sessionStart = System.currentTimeMillis(); startLevel = -1; currentReader.reset();
            }
        });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(52));
        bl.topMargin = dp(20); root.addView(reset, bl);

        setContentView(scroll);
        ChargeService.startIfCharging(this);
        tick();
    }

    void tick(){
        update();
        h.postDelayed(new Runnable(){ public void run(){ tick(); } }, 1000);
    }

    void update(){
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int pct = scale > 0 ? level * 100 / scale : -1;
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int voltageMv = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        int tempTenths = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        int health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0);

        int ccNow = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        float mA = currentReader.readMilliAmps(bm, status, plugged);

        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        // Keep the charging notification alive while plugged in (toggle permitting)
        if (plugged != 0 && !ChargeService.running) ChargeService.startIfCharging(this);

        float watts = Math.abs(mA) / 1000f * (voltageMv / 1000f);
        if (startLevel < 0) startLevel = pct;
        history.addLast(mA);
        while (history.size() > 120) history.removeFirst();
        if (mA < min) min = mA;
        if (mA > max) max = mA;
        sum += mA; count++;
        graph.setData(new ArrayList<Float>(history));
        gauge.setValue(mA, pct, charging);

        String plug = plugged == BatteryManager.BATTERY_PLUGGED_AC ? "AC charger"
            : plugged == BatteryManager.BATTERY_PLUGGED_USB ? "USB"
            : plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS ? "Wireless" : "On battery";
        String state = status == BatteryManager.BATTERY_STATUS_FULL ? "Full"
            : charging ? "Charging" : status == BatteryManager.BATTERY_STATUS_DISCHARGING ? "Discharging" : "Not charging";
        subLine.setText(String.format(Locale.US, "%s · %s · %.2f W", state, plug, watts));

        float avg = count > 0 ? (float)(sum / count) : 0;
        String eta = "";
        if (charging && avg > 50 && ccNow > 0 && pct > 0 && pct < 100) {
            double fullUAh = ccNow * 100.0 / pct;
            double hours = (fullUAh - ccNow) / (avg * 1000.0);
            eta = String.format(Locale.US, "Est. full in %dh %02dm", (int)hours, (int)((hours % 1) * 60));
        }
        etaLine.setText(eta);

        long elapsedSec = (System.currentTimeMillis() - sessionStart) / 1000;
        vAvg.setText(String.format(Locale.US, "%.0f mA", avg));
        vSession.setText(String.format(Locale.US, "%02d:%02d:%02d (%+d%%)",
            elapsedSec/3600, (elapsedSec%3600)/60, elapsedSec%60, pct - startLevel));
        vMin.setText(String.format(Locale.US, "%.0f mA", min == Float.MAX_VALUE ? 0 : min));
        vMax.setText(String.format(Locale.US, "%.0f mA", max == -Float.MAX_VALUE ? 0 : max));
        vVoltage.setText(String.format(Locale.US, "%.3f V", voltageMv/1000f));
        vTemp.setText(String.format(Locale.US, "%.1f °C", tempTenths/10f));
        vTemp.setTextColor(tempTenths >= 450 ? 0xFFF87171 : TEXT);
        vHealth.setText(health == BatteryManager.BATTERY_HEALTH_GOOD ? "Good"
            : health == BatteryManager.BATTERY_HEALTH_OVERHEAT ? "Overheating"
            : health == BatteryManager.BATTERY_HEALTH_DEAD ? "Dead"
            : health == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE ? "Over voltage"
            : health == BatteryManager.BATTERY_HEALTH_COLD ? "Cold" : "Unknown");
        vCharge.setText(ccNow > 0 ? (ccNow/1000) + " mAh" : "n/a");
    }

    @Override protected void onDestroy(){ super.onDestroy(); h.removeCallbacksAndMessages(null); }

    static class GaugeView extends View {
        float mA = 0; int pct = 0; boolean charging = false;
        Paint arcBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint arcFg = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
        GaugeView(Context c){
            super(c);
            arcBg.setStyle(Paint.Style.STROKE); arcBg.setStrokeCap(Paint.Cap.ROUND);
            arcBg.setColor(0xFF1E293B);
            arcFg.setStyle(Paint.Style.STROKE); arcFg.setStrokeCap(Paint.Cap.ROUND);
            big.setColor(0xFFFFFFFF); big.setTextAlign(Paint.Align.CENTER);
            big.setTypeface(Typeface.DEFAULT_BOLD);
            small.setColor(MUTED); small.setTextAlign(Paint.Align.CENTER);
        }
        void setValue(float v, int p, boolean ch){ mA = v; pct = p; charging = ch; invalidate(); }
        @Override protected void onDraw(Canvas cv){
            super.onDraw(cv);
            float cx = getWidth()/2f, cy = getHeight()/2f;
            float r = Math.min(getWidth(), getHeight())/2f - 36;
            float stroke = r * 0.13f;
            arcBg.setStrokeWidth(stroke); arcFg.setStrokeWidth(stroke);
            RectF rect = new RectF(cx-r, cy-r, cx+r, cy+r);
            cv.drawArc(rect, 135, 270, false, arcBg);
            // scale: 0..3000 mA full sweep
            float frac = Math.max(0, Math.min(1, Math.abs(mA) / 3000f));
            arcFg.setColor(charging ? GREEN : AMBER);
            arcFg.setShadowLayer(24, 0, 0, charging ? GREEN : AMBER);
            cv.drawArc(rect, 135, 270 * frac, false, arcFg);
            arcFg.clearShadowLayer();
            big.setTextSize(r * 0.52f);
            cv.drawText(String.format(Locale.US, "%s%.0f", mA > 0 ? "+" : "", mA), cx, cy + r*0.08f, big);
            small.setTextSize(r * 0.20f);
            cv.drawText("mA", cx, cy + r*0.36f, small);
            small.setTextSize(r * 0.24f);
            small.setColor(TEXT);
            cv.drawText(pct + "%", cx, cy + r*0.68f, small);
            small.setColor(MUTED);
        }
    }

    static class GraphView extends View {
        List<Float> data = new ArrayList<Float>();
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint grid = new Paint();
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        GraphView(Context c){
            super(c);
            line.setColor(GREEN); line.setStrokeWidth(4); line.setStyle(Paint.Style.STROKE);
            fill.setColor(0x334ADE80); fill.setStyle(Paint.Style.FILL);
            grid.setColor(0xFF1E293B); grid.setStrokeWidth(1);
            text.setColor(0xFF64748B); text.setTextSize(26);
        }
        void setData(List<Float> d){ data = d; invalidate(); }
        @Override protected void onDraw(Canvas cv){
            super.onDraw(cv);
            int w = getWidth(), hgt = getHeight();
            for (int i = 1; i < 4; i++) cv.drawLine(0, hgt*i/4f, w, hgt*i/4f, grid);
            if (data.size() < 2) { cv.drawText("Collecting…", 8, 36, text); return; }
            float lo = Collections.min(data), hi = Collections.max(data);
            if (hi - lo < 100) { hi += 50; lo -= 50; }
            Path p = new Path();
            for (int i = 0; i < data.size(); i++){
                float x = w * i / (float)(data.size() - 1);
                float y = hgt - (data.get(i) - lo) / (hi - lo) * (hgt - 52) - 26;
                if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            Path f = new Path(p);
            f.lineTo(w, hgt); f.lineTo(0, hgt); f.close();
            cv.drawPath(f, fill);
            cv.drawPath(p, line);
            cv.drawText(String.format(Locale.US, "%.0f", hi), 8, 30, text);
            cv.drawText(String.format(Locale.US, "%.0f", lo), 8, hgt - 8, text);
        }
    }
}
