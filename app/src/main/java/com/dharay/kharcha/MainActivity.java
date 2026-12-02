package com.dharay.kharcha;

import static com.dharay.kharcha.Db.n;
import static com.dharay.kharcha.Db.s;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Kit {
    static final String VERSION = "1.1.0";
    static final String[] INSTITUTIONS = {
        "NIC Asia", "Machhapuchchhre", "Global IME", "eSewa", "Khalti", "Cash", "Other"};
    static final String[] KINDS = {"expense", "income", "refund", "borrowed"};
    static final String[] KIND_LABELS = {"Expense", "Income", "Refund", "Borrowed"};

    Db db;
    SharedPreferences prefs;
    Cats cats;
    String tab = "Home", filter = "All", query = "", page = null;
    Calendar month = Calendar.getInstance();
    String exportText = "";
    boolean receiverRegistered = false;
    ScrollView scroll;
    LinearLayout body;
    String renderedKey = "";
    final Map<Long, ContentValues> accounts = new LinkedHashMap<>();

    final BroadcastReceiver refresh = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            render();
        }
    };

    // ───────────────────────────── lifecycle ─────────────────────────────

    public void onCreate(Bundle b) {
        super.onCreate(b);
        T.apply(this);
        db = new Db(this);
        prefs = getSharedPreferences("settings", 0);
        if (getIntent().getBooleanExtra("open_review", false))
            tab = "Review";
        if (b != null) {
            tab = b.getString("tab", "Home");
            page = b.getString("page", null);
            month.setTimeInMillis(b.getLong("month", System.currentTimeMillis()));
        }
        try {
            Watchdog.schedule(this);
        } catch (RuntimeException ignored) {
        }
        KeepAliveService.start(this);
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked_notifications", false)
            && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("asked_notifications", true).apply();
            requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 202);
        }
        render();
    }

    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("open_review", false)) {
            tab = "Review";
            page = null;
            render();
        }
    }

    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("tab", tab);
        b.putString("page", page);
        b.putLong("month", month.getTimeInMillis());
    }

    protected void onResume() {
        super.onResume();
        CaptureService.ensureConnection(this, false);
        KeepAliveService.start(this);
        if (!receiverRegistered) {
            if (Build.VERSION.SDK_INT >= 33)
                registerReceiver(refresh, new IntentFilter("com.dharay.kharcha.REFRESH"),
                    Context.RECEIVER_NOT_EXPORTED);
            else
                registerReceiver(refresh, new IntentFilter("com.dharay.kharcha.REFRESH"));
            receiverRegistered = true;
        }
        render();
    }

    protected void onPause() {
        if (receiverRegistered) {
            unregisterReceiver(refresh);
            receiverRegistered = false;
        }
        super.onPause();
    }

    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (page != null) {
            page = null;
            render();
        } else if (!tab.equals("Home")) {
            tab = "Home";
            render();
        } else
            super.onBackPressed();
    }

    // ───────────────────────────── data helpers ─────────────────────────────

    void loadAccounts() {
        accounts.clear();
        for (ContentValues a : db.rows("SELECT * FROM accounts ORDER BY name COLLATE NOCASE"))
            accounts.put(n(a, "id"), a);
    }

    String account(long id) {
        ContentValues a = accounts.get(id);
        return a == null ? "No account" : s(a, "name");
    }

    long balance(long accountId) {
        ContentValues a = accounts.get(accountId);
        long b = a == null ? 0 : n(a, "opening");
        for (ContentValues e : db.rows(
                 "SELECT kind, amount FROM entries WHERE account=? AND duplicate_of=0", "" + accountId))
            b += Ledger.balanceMovement(s(e, "kind"), n(e, "amount"));
        return b;
    }

    static String instIcon(String inst) {
        switch (inst) {
            case "NIC Asia":
            case "Machhapuchchhre":
            case "Global IME": return "bank";
            case "eSewa":
            case "Khalti": return "wallet";
            case "Cash": return "cash";
            case "": return "question";
            default: return "card";
        }
    }

    static int instColor(String inst) {
        switch (inst) {
            case "NIC Asia": return 0xffF97316;
            case "Machhapuchchhre": return 0xff3B82F6;
            case "Global IME": return 0xffEF4444;
            case "eSewa": return 0xff22C55E;
            case "Khalti": return 0xffA855F7;
            case "Cash": return 0xff84CC16;
            default: return 0xff64748B;
        }
    }

    long monthStart(Calendar m) {
        Calendar c = (Calendar) m.clone();
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    long monthEnd(Calendar m) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(monthStart(m));
        c.add(Calendar.MONTH, 1);
        return c.getTimeInMillis();
    }

    long start() {
        return monthStart(month);
    }

    long end() {
        return monthEnd(month);
    }

    List<ContentValues> between(long a, long b) {
        return db.rows(
            "SELECT * FROM entries WHERE duplicate_of=0 AND time>=? AND time<? ORDER BY time DESC",
            "" + a, "" + b);
    }

    List<ContentValues> monthly() {
        return between(start(), end());
    }

    /** income, net spending, unverified amount */
    long[] totals(List<ContentValues> entries) {
        long income = 0, expense = 0, review = 0;
        for (ContentValues e : entries) {
            long a = n(e, "amount");
            if (n(e, "verified") == 0)
                review += a;
            income += Ledger.income(s(e, "kind"), a, n(e, "link") > 0, n(e, "duplicate_of") > 0);
            expense += Ledger.spending(s(e, "kind"), a, n(e, "link") > 0, n(e, "duplicate_of") > 0);
        }
        return new long[] {income, expense, review};
    }

    int pendingCount() {
        return db.rows("SELECT id FROM entries WHERE verified=0 AND duplicate_of=0 AND "
                       + "(link=0 OR id=link)")
                   .size()
            + db.rows("SELECT id FROM evidence WHERE entry_id=0").size();
    }

    boolean captureEnabled() {
        String enabled =
            Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return enabled != null && enabled.contains(getPackageName() + "/");
    }

    Set<String> sources() {
        return prefs.getStringSet("sources", Collections.emptySet());
    }

    boolean isCurrentMonth() {
        Calendar now = Calendar.getInstance();
        return now.get(Calendar.YEAR) == month.get(Calendar.YEAR)
            && now.get(Calendar.MONTH) == month.get(Calendar.MONTH);
    }

    boolean batteryUnrestricted() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    static boolean xiaomi() {
        return Build.MANUFACTURER.equalsIgnoreCase("xiaomi") || Build.BRAND.equalsIgnoreCase("redmi")
            || Build.BRAND.equalsIgnoreCase("poco");
    }

    /**
     * MIUI's Autostart switch (app-op 10008). Without it MIUI refuses to re-bind the notification
     * listener after Kharcha's process dies. Returns 1 allowed, 0 blocked, -1 unknown.
     */
    int autostart() {
        if (!xiaomi())
            return -1;
        try {
            AppOpsManager ops = getSystemService(AppOpsManager.class);
            java.lang.reflect.Method m = AppOpsManager.class.getMethod(
                "checkOpNoThrow", int.class, int.class, String.class);
            int mode = (Integer) m.invoke(ops, 10008, android.os.Process.myUid(), getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED ? 1 : 0;
        } catch (Throwable t) {
            return -1;
        }
    }

    boolean notificationsAllowed() {
        return Build.VERSION.SDK_INT < 33
            || checkSelfPermission("android.permission.POST_NOTIFICATIONS")
            == PackageManager.PERMISSION_GRANTED;
    }

    // ───────────────────────────── frame ─────────────────────────────

    @SuppressWarnings("deprecation")
    void render() {
        String key = tab + "|" + page;
        int y = scroll != null && key.equals(renderedKey) ? scroll.getScrollY() : 0;
        cats = Cats.load(db);
        loadAccounts();
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(T.BG);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars =
                    insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        LinearLayout shell = col();
        root.addView(shell, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout area = new FrameLayout(this);
        shell.addView(area, new LinearLayout.LayoutParams(-1, 0, 1));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        area.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        body = col();
        body.setPadding(dp(16), dp(10), dp(16), dp(96));
        scroll.addView(body);
        if (page != null)
            settingsPage();
        else
            switch (tab) {
                case "Home": home(); break;
                case "Activity": activity(); break;
                case "Review": review(); break;
                case "Reports": reports(); break;
                default: settings();
            }
        if (page == null && (tab.equals("Home") || tab.equals("Activity"))) {
            FrameLayout fab = new FrameLayout(this);
            fab.setBackground(round(T.PRIMARY, 20));
            fab.setElevation(dp(6));
            View plus = icon("plus", T.ON_PRIMARY, 26);
            fab.addView(plus, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
            fab.setContentDescription("Add transaction");
            tap(fab, 20, () -> addEntry("expense"));
            FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM | Gravity.END);
            lp.setMargins(0, 0, dp(18), dp(18));
            area.addView(fab, lp);
        }
        shell.addView(nav());
        setContentView(root);
        root.requestApplyInsets();
        final int restore = y;
        scroll.post(() -> scroll.scrollTo(0, restore));
        renderedKey = key;
    }

    LinearLayout nav() {
        LinearLayout nav = row();
        nav.setBackgroundColor(T.SURFACE);
        nav.setElevation(dp(8));
        nav.setPadding(dp(4), dp(8), dp(4), dp(8));
        String[][] items = {{"Home", "home"}, {"Activity", "list"}, {"Review", "review"},
            {"Reports", "chart"}, {"Settings", "settings"}};
        int pending = pendingCount();
        for (String[] item : items) {
            boolean on = tab.equals(item[0]);
            LinearLayout v = col();
            v.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout pill = new FrameLayout(this);
            if (on)
                pill.setBackground(round(T.PRIMARY_SOFT, 16));
            pill.addView(icon(item[1], on ? T.PRIMARY : T.MUTED, 22),
                new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
            if (item[0].equals("Review") && pending > 0) {
                TextView badge = bold(pending > 99 ? "99+" : "" + pending, 9.5f, 0xffFFFFFF);
                badge.setGravity(Gravity.CENTER);
                badge.setBackground(round(T.RED, 9));
                badge.setPadding(dp(4), 0, dp(4), 0);
                badge.setMinWidth(dp(17));
                pill.addView(badge, new FrameLayout.LayoutParams(-2, dp(17), Gravity.TOP | Gravity.END));
            }
            v.addView(pill, new LinearLayout.LayoutParams(dp(60), dp(32)));
            TextView label = medium(item[0], 11.5f, on ? T.INK : T.MUTED);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, dp(3), 0, 0);
            v.addView(label);
            tap(v, 16, () -> {
                tab = item[0];
                page = null;
                render();
            });
            nav.addView(v, weight(1));
        }
        return nav;
    }

    void header(String title, String subtitle, View right) {
        LinearLayout r = row();
        r.setPadding(dp(4), dp(8), 0, dp(14));
        LinearLayout t = col();
        t.addView(bold(title, 28, T.INK));
        if (subtitle != null)
            t.addView(text(subtitle, 13.5f, T.MUTED));
        r.addView(t, weight(1));
        if (right != null)
            r.addView(right);
        body.addView(r);
    }

    View iconButton(String kind, int color, Runnable action) {
        FrameLayout f = new FrameLayout(this);
        f.addView(icon(kind, color, 22), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        tap(f, 20, action);
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        return f;
    }

    void monthSwitcher() {
        LinearLayout r = row();
        r.setBackground(round(T.SURFACE, 18));
        r.setPadding(dp(4), dp(2), dp(4), dp(2));
        r.addView(iconButton("left", T.INK, () -> {
            month.add(Calendar.MONTH, -1);
            render();
        }));
        LinearLayout mid = col();
        mid.setGravity(Gravity.CENTER);
        mid.addView(medium(Fmt.pattern("MMMM yyyy", month.getTimeInMillis()), 15.5f, T.INK));
        if (!isCurrentMonth()) {
            mid.addView(text("Tap to jump to this month", 11, T.PRIMARY));
            tap(mid, 12, () -> {
                month = Calendar.getInstance();
                render();
            });
        }
        r.addView(mid, weight(1));
        View next = iconButton("right", T.INK, () -> {
            if (isCurrentMonth())
                return;
            month.add(Calendar.MONTH, 1);
            render();
        });
        next.setAlpha(isCurrentMonth() ? 0.25f : 1f);
        r.addView(next);
        LinearLayout.LayoutParams lp = fill();
        lp.bottomMargin = dp(14);
        body.addView(r, lp);
    }

    // ───────────────────────────── home ─────────────────────────────

    View captureChip() {
        boolean ok = captureEnabled() && CaptureService.connected && !sources().isEmpty()
            && autostart() != 0;
        LinearLayout c = row();
        c.setPadding(dp(10), dp(7), dp(12), dp(7));
        c.setBackground(round(ok ? T.GREEN_SOFT : T.AMBER_SOFT, 16));
        View dot = new View(this);
        dot.setBackground(round(ok ? T.GREEN : T.AMBER, 5));
        c.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        c.addView(gap(6));
        c.addView(medium(ok ? "Capture on"
                : CaptureService.connected && captureEnabled() ? "Needs setup" : "Capture off",
            12, ok ? T.GREEN : T.AMBER));
        tap(c, 16, () -> {
            tab = "Settings";
            page = ok ? "capture" : "background";
            render();
        });
        return c;
    }

    String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h < 5 ? "Good night" : h < 12 ? "Good morning" : h < 17 ? "Good afternoon"
                                                                 : "Good evening";
    }

    void home() {
        header(greeting(), "Here’s where your money is going", captureChip());
        monthSwitcher();
        List<ContentValues> entries = monthly();
        long[] total = totals(entries);
        long spent = total[1], income = total[0];
        int days = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        int today = isCurrentMonth() ? Calendar.getInstance().get(Calendar.DAY_OF_MONTH) - 1
                                     : days - 1;
        long[] daily = dailySpending(entries, days);
        long[] cumulative = new long[days];
        long run = 0;
        for (int i = 0; i < days; i++) {
            run += daily[i];
            cumulative[i] = Math.max(0, run);
        }
        long budget = prefs.getLong("budget", 0);

        // Hero
        LinearLayout hero = col();
        hero.setBackground(gradient(T.HERO1, T.HERO2, 28));
        hero.setPadding(dp(20), dp(18), dp(20), dp(18));
        hero.setElevation(dp(3));
        LinearLayout top = row();
        top.addView(medium("Spent in " + Fmt.pattern("MMMM", month.getTimeInMillis()), 13.5f,
                        T.HERO_MUTED),
            weight(1));
        long previous = previousComparable();
        if (previous > 0) {
            long pct = Math.round(100.0 * (spent - previous) / previous);
            String arrow = pct > 0 ? "▲ " : pct < 0 ? "▼ " : "";
            top.addView(pill(arrow + Math.abs(pct) + "% vs last month", 0xffFFFFFF, 0x33FFFFFF));
        }
        hero.addView(top);
        TextView big = bold(Fmt.money(spent), 36, T.HERO_INK);
        big.setPadding(0, dp(2), 0, dp(4));
        hero.addView(big);
        if (budget > 0) {
            float f = spent / (float) budget;
            hero.addView(new Charts.Meter(this, f, f > 1 ? 0xffFFB4A8 : 0xffFFFFFF, 0x33FFFFFF),
                new LinearLayout.LayoutParams(-1, dp(7)));
            hero.addView(text(spent > budget ? "Over budget by " + Fmt.money(spent - budget)
                                             : Fmt.money(budget - spent) + " left of "
                        + Fmt.money(budget) + " budget",
                12.5f, T.HERO_MUTED));
        }
        if (spent > 0)
            hero.addView(new Charts.Spark(this, cumulative, today, budget),
                new LinearLayout.LayoutParams(-1, dp(58)));
        else
            hero.addView(text(isCurrentMonth() ? "No spending recorded yet this month."
                                               : "No spending recorded this month.",
                12.5f, T.HERO_MUTED));
        space(hero, 14);
        LinearLayout stats = row();
        stats.addView(heroStat("Income", Fmt.money(income), 0xff86EFAC), weight(1));
        long net = income - spent;
        stats.addView(heroStat(net >= 0 ? "Saved" : "Overspent", Fmt.money(Math.abs(net)),
                          net >= 0 ? 0xffA7F3D0 : 0xffFFB4A8),
            weight(1));
        stats.addView(heroStat("Per day", Fmt.money(spent / Math.max(1, today + 1)), 0xffFDE68A),
            weight(1));
        hero.addView(stats);
        LinearLayout.LayoutParams hl = fill();
        hl.bottomMargin = dp(14);
        body.addView(hero, hl);

        // Quick actions
        LinearLayout quick = row();
        quickAction(quick, "out", "Expense", T.RED, () -> addEntry("expense"));
        quickAction(quick, "in", "Income", T.GREEN, () -> addEntry("income"));
        quickAction(quick, "swap", "Transfer", 0xff3B82F6, this::manualTransfer);
        quickAction(quick, "clipboard", "Paste alert", 0xffA855F7, this::pasteAlert);
        LinearLayout.LayoutParams ql = fill();
        ql.bottomMargin = dp(12);
        body.addView(quick, ql);

        if (!captureEnabled() || sources().isEmpty() || accounts.isEmpty()) {
            LinearLayout c = card(body);
            c.setBackground(round(T.AMBER_SOFT, 22));
            LinearLayout r = row();
            r.addView(avatar("bolt", T.AMBER, 42));
            r.addView(gap(12));
            LinearLayout t = col();
            t.addView(medium("Finish setting up automatic capture", 15, T.INK));
            t.addView(text(accounts.isEmpty() ? "Add your bank & wallet accounts first."
                    : sources().isEmpty()     ? "Choose which bank, wallet and SMS apps to read."
                                              : "Turn on notification access for Kharcha.",
                13, T.MUTED));
            r.addView(t, weight(1));
            c.addView(r);
            addButton(c, button("Set up now", true, () -> {
                tab = "Settings";
                page = accounts.isEmpty() ? "accounts" : sources().isEmpty() ? null : "background";
                if (sources().isEmpty() && !accounts.isEmpty())
                    pickSources();
                render();
            }));
        }

        int pending = pendingCount();
        if (pending > 0) {
            LinearLayout g = group(body);
            listRow(g, "review", T.AMBER, pending + (pending == 1 ? " item needs" : " items need")
                    + " a look",
                "Verify captured entries to keep totals accurate", null, () -> {
                    tab = "Review";
                    render();
                });
            space(body, 4);
        }

        // Top categories
        LinkedHashMap<String, Long> byCat = spendingByCategory(entries);
        if (!byCat.isEmpty()) {
            sectionTitle("Top spending", "Reports", () -> {
                tab = "Reports";
                render();
            });
            LinearLayout g = card(body);
            int shown = 0;
            long max = 1;
            for (long v : byCat.values()) max = Math.max(max, v);
            for (Map.Entry<String, Long> c : byCat.entrySet()) {
                if (c.getValue() <= 0 || shown++ == 5)
                    break;
                categoryBar(g, c.getKey(), c.getValue(), max, spent);
            }
        }

        // Recent
        sectionTitle("Recent activity", "See all", () -> {
            tab = "Activity";
            render();
        });
        LinearLayout g = group(body);
        int shown = 0;
        for (ContentValues e : entries) {
            if (n(e, "link") > 0 && n(e, "id") != n(e, "link"))
                continue;
            txRow(g, e, true);
            if (++shown == 6)
                break;
        }
        if (shown == 0)
            emptyState(g, "sprout", "A fresh start",
                "Transactions appear here as alerts arrive. Tap + to add one yourself.");
        else
            groupDividers(g, 66);
    }

    LinearLayout heroStat(String label, String value, int dotColor) {
        LinearLayout c = col();
        LinearLayout r = row();
        View dot = new View(this);
        dot.setBackground(round(dotColor, 4));
        r.addView(dot, new LinearLayout.LayoutParams(dp(7), dp(7)));
        r.addView(gap(5));
        r.addView(text(label, 12, T.HERO_MUTED));
        c.addView(r);
        c.addView(single(medium(value, 14, T.HERO_INK)));
        return c;
    }

    void quickAction(LinearLayout parent, String emoji, String label, int color, Runnable action) {
        LinearLayout c = col();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(0, dp(12), 0, dp(10));
        c.setBackground(round(T.SURFACE, 20));
        c.setElevation(T.dark ? 0 : dp(0.6f));
        c.addView(avatar(emoji, color, 42));
        TextView t = medium(label, 12, T.INK);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(6), 0, 0);
        c.addView(t);
        tap(c, 20, action);
        LinearLayout.LayoutParams lp = weight(1);
        lp.leftMargin = dp(parent.getChildCount() == 0 ? 0 : 5);
        lp.rightMargin = dp(0);
        if (parent.getChildCount() > 0)
            ((LinearLayout.LayoutParams) parent.getChildAt(parent.getChildCount() - 1)
                    .getLayoutParams())
                .rightMargin = dp(5);
        parent.addView(c, lp);
    }

    void sectionTitle(String title, String action, Runnable onTap) {
        LinearLayout r = row();
        r.setPadding(dp(4), dp(10), dp(4), dp(8));
        r.addView(medium(title, 17, T.INK), weight(1));
        if (action != null) {
            TextView a = medium(action, 13, T.PRIMARY);
            a.setPadding(dp(8), dp(4), dp(8), dp(4));
            if (onTap != null)
                tap(a, 10, onTap);
            r.addView(a);
        }
        body.addView(r);
    }

    void emptyState(LinearLayout parent, String emoji, String title, String detail) {
        LinearLayout c = col();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(24), dp(28), dp(24), dp(28));
        c.addView(avatar(emoji, T.PRIMARY, 60));
        space(c, 12);
        TextView t = medium(title, 16, T.INK);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        TextView d = text(detail, 13, T.MUTED);
        d.setGravity(Gravity.CENTER);
        c.addView(d);
        parent.addView(c, fill());
    }

    void categoryBar(LinearLayout parent, String name, long value, long max, long total) {
        Cats.Cat c = cats.get(name);
        LinearLayout r = row();
        r.setPadding(0, dp(6), 0, dp(6));
        r.addView(avatar(c.icon, c.color, 38));
        r.addView(gap(12));
        LinearLayout mid = col();
        LinearLayout line = row();
        line.addView(single(medium(c.name, 14, T.INK)), weight(1));
        line.addView(medium(Fmt.money(value), 14, T.INK));
        mid.addView(line);
        space(mid, 6);
        LinearLayout bar = row();
        bar.addView(new Charts.Meter(this, value / (float) max, c.color, T.SURFACE2),
            new LinearLayout.LayoutParams(0, dp(6), 1));
        bar.addView(gap(8));
        TextView pct = text(total > 0 ? Math.round(100.0 * value / total) + "%" : "", 11, T.MUTED);
        pct.setMinWidth(dp(30));
        pct.setGravity(Gravity.END);
        bar.addView(pct);
        mid.addView(bar);
        r.addView(mid, weight(1));
        tap(r, 12, () -> {
            tab = "Activity";
            filter = "All";
            query = c.name;
            render();
        });
        parent.addView(r, fill());
    }

    long previousComparable() {
        Calendar prev = (Calendar) month.clone();
        prev.add(Calendar.MONTH, -1);
        long from = monthStart(prev), to = monthEnd(prev);
        if (isCurrentMonth()) {
            // Compare like for like: the same number of days into last month.
            long into = System.currentTimeMillis() - start();
            to = Math.min(to, from + into);
        }
        return totals(between(from, to))[1];
    }

    long[] dailySpending(List<ContentValues> entries, int days) {
        long[] daily = new long[days];
        Calendar c = Calendar.getInstance();
        for (ContentValues e : entries) {
            if (n(e, "link") > 0)
                continue;
            c.setTimeInMillis(n(e, "time"));
            int d = c.get(Calendar.DAY_OF_MONTH) - 1;
            if (d >= 0 && d < days)
                daily[d] += Ledger.spending(s(e, "kind"), n(e, "amount"), false, false);
        }
        return daily;
    }

    LinkedHashMap<String, Long> spendingByCategory(List<ContentValues> entries) {
        Map<String, Long> map = new HashMap<>();
        for (ContentValues e : entries) {
            if (n(e, "link") > 0)
                continue;
            long v = Ledger.spending(s(e, "kind"), n(e, "amount"), false, false);
            if (v == 0)
                continue;
            String cat = s(e, "category");
            map.put(cat, map.getOrDefault(cat, 0L) + v);
        }
        return sorted(map);
    }

    static LinkedHashMap<String, Long> sorted(Map<String, Long> map) {
        List<Map.Entry<String, Long>> list = new ArrayList<>(map.entrySet());
        list.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        LinkedHashMap<String, Long> out = new LinkedHashMap<>();
        for (Map.Entry<String, Long> e : list) out.put(e.getKey(), e.getValue());
        return out;
    }

    // ───────────────────────────── transaction row ─────────────────────────────

    String entryTitle(ContentValues e) {
        if (n(e, "link") > 0) {
            List<ContentValues> pair =
                db.rows("SELECT account, kind FROM entries WHERE link=? ORDER BY kind", "" + n(e, "link"));
            if (pair.size() == 2)
                return account(n(pair.get(0), "account")) + " → " + account(n(pair.get(1), "account"));
            return "Transfer";
        }
        String t = s(e, "merchant");
        if (t.isEmpty())
            t = s(e, "category").equals("Uncategorized") ? "Captured transaction" : s(e, "category");
        return t;
    }

    void txRow(LinearLayout parent, ContentValues e, boolean withDate) {
        boolean transfer = n(e, "link") > 0;
        String kind = s(e, "kind");
        Cats.Cat c = cats.get(s(e, "category"));
        LinearLayout r = row();
        r.setPadding(dp(14), dp(12), dp(14), dp(12));
        r.addView(transfer ? avatar("swap", 0xff3B82F6, 40) : avatar(c.icon, c.color, 40));
        r.addView(gap(12));
        LinearLayout mid = col();
        mid.addView(single(medium(entryTitle(e), 15, T.INK)));
        String sub = transfer ? "Own-account transfer"
                              : c.name + " · " + account(n(e, "account"));
        sub += " · " + (withDate ? Fmt.dayLabel(n(e, "time")) + ", " : "") + Fmt.time(n(e, "time"));
        mid.addView(single(text(sub, 12.5f, T.MUTED)));
        r.addView(mid, weight(1));
        LinearLayout right = col();
        right.setGravity(Gravity.END);
        String sign = transfer ? "" : kind.equals("expense") ? "−" : "+";
        int color = transfer ? T.MUTED : kind.equals("expense") ? T.INK
            : kind.equals("borrowed")                       ? T.AMBER
                                                            : T.GREEN;
        right.addView(medium(sign + Fmt.money(n(e, "amount")), 15, color));
        if (n(e, "verified") == 0)
            right.addView(pill("Review", T.AMBER, T.AMBER_SOFT));
        else if (kind.equals("refund") && !transfer)
            right.addView(pill("Refund", T.GREEN, T.GREEN_SOFT));
        r.addView(right);
        long id = n(e, "id");
        tap(r, 0, () -> detail(id));
        parent.addView(r, fill());
    }

    // ───────────────────────────── activity ─────────────────────────────

    void activity() {
        header("Activity", null, null);
        monthSwitcher();
        LinearLayout search = row();
        search.setBackground(round(T.SURFACE, 16));
        search.setPadding(dp(14), 0, dp(8), 0);
        search.addView(icon("search", T.MUTED, 20));
        EditText box = input("Search merchant, category, note…", query, TEXT);
        box.setBackground(null);
        box.setSingleLine(true);
        box.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.addView(box, weight(1));
        if (!query.isEmpty()) {
            View clear = icon("x", T.MUTED, 38);
            clear.setPadding(dp(10), dp(10), dp(10), dp(10));
            tap(clear, 14, () -> {
                query = "";
                render();
            });
            search.addView(clear);
        }
        LinearLayout.LayoutParams sl = fill();
        sl.bottomMargin = dp(10);
        body.addView(search, sl);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = row();
        for (String f : new String[] {"All", "Expenses", "Income", "Transfers", "Refunds",
                 "Borrowed", "Needs review", "Hidden duplicates"}) {
            TextView ch = chip(f, filter.equals(f), () -> {
                filter = f;
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(8);
            chips.addView(ch, lp);
        }
        hs.addView(chips);
        body.addView(hs);
        space(body, 8);
        LinearLayout list = col();
        body.addView(list, fill());
        Runnable populate = () -> {
            list.removeAllViews();
            List<ContentValues> rows = filter.equals("Hidden duplicates")
                ? db.rows("SELECT * FROM entries WHERE duplicate_of>0 AND time>=? AND time<? "
                          + "ORDER BY time DESC",
                      "" + start(), "" + end())
                : monthly();
            List<ContentValues> shown = new ArrayList<>();
            long out = 0, in = 0;
            for (ContentValues e : rows) {
                boolean tr = n(e, "link") > 0;
                if (tr && n(e, "id") != n(e, "link"))
                    continue;
                String k = s(e, "kind");
                if (filter.equals("Transfers") && !tr
                    || filter.equals("Expenses") && (tr || !k.equals("expense"))
                    || filter.equals("Income") && (tr || !k.equals("income"))
                    || filter.equals("Refunds") && !k.equals("refund")
                    || filter.equals("Borrowed") && !k.equals("borrowed")
                    || filter.equals("Needs review") && n(e, "verified") == 1)
                    continue;
                String hay = (s(e, "merchant") + " " + s(e, "category") + " " + s(e, "note") + " "
                    + account(n(e, "account")) + " " + s(e, "ref") + " " + Fmt.money(n(e, "amount")))
                                 .toLowerCase(Locale.ROOT);
                if (!hay.contains(query.trim().toLowerCase(Locale.ROOT)))
                    continue;
                shown.add(e);
                if (!tr) {
                    out += Ledger.spending(k, n(e, "amount"), false, false);
                    in += Ledger.income(k, n(e, "amount"), false, false);
                }
            }
            if (shown.isEmpty()) {
                LinearLayout g = group(list);
                emptyState(g, "search", "Nothing here",
                    query.isEmpty() ? "No transactions match this filter for the month."
                                    : "No results for “" + query + "”.");
                return;
            }
            TextView summary = text(shown.size() + (shown.size() == 1 ? " transaction" : " transactions")
                    + "  ·  Out " + Fmt.money(out) + "  ·  In " + Fmt.money(in),
                12.5f, T.MUTED);
            summary.setPadding(dp(4), dp(4), 0, dp(4));
            list.addView(summary);
            long currentDay = -1;
            LinearLayout g = null;
            for (int i = 0; i < shown.size(); i++) {
                ContentValues e = shown.get(i);
                long day = Fmt.dayStart(n(e, "time"));
                if (day != currentDay) {
                    if (g != null)
                        groupDividers(g, 66);
                    currentDay = day;
                    long dayOut = 0;
                    for (ContentValues x : shown)
                        if (Fmt.dayStart(n(x, "time")) == day && n(x, "link") == 0)
                            dayOut += Ledger.spending(s(x, "kind"), n(x, "amount"), false, false);
                    LinearLayout h = row();
                    h.setPadding(dp(6), dp(14), dp(6), dp(6));
                    h.addView(medium(Fmt.dayLabel(day), 13, T.MUTED), weight(1));
                    if (dayOut != 0)
                        h.addView(text("−" + Fmt.money(dayOut), 12.5f, T.MUTED));
                    list.addView(h);
                    g = group(list);
                }
                txRow(g, e, false);
            }
            if (g != null)
                groupDividers(g, 66);
        };
        box.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int before, int count) {
                query = s.toString();
                populate.run();
            }
            public void afterTextChanged(Editable e) {}
        });
        populate.run();
    }

    // ───────────────────────────── review ─────────────────────────────

    boolean ready(ContentValues e) {
        return n(e, "link") > 0 || (n(e, "account") > 0 && !s(e, "category").equals("Uncategorized"));
    }

    void review() {
        List<ContentValues> pending =
            db.rows("SELECT * FROM entries WHERE verified=0 AND duplicate_of=0 AND (link=0 OR "
                + "id=link) ORDER BY time DESC");
        List<ContentValues> raw = db.rows("SELECT * FROM evidence WHERE entry_id=0 ORDER BY time DESC");
        int total = pending.size() + raw.size();
        header("Review", total == 0 ? "Everything is verified" : total + " waiting for you", null);
        LinearLayout actions = row();
        TextView paste = button("clipboard", "Paste alert", false, this::pasteAlert);
        actions.addView(paste, weight(1));
        List<ContentValues> readyList = new ArrayList<>();
        for (ContentValues e : pending)
            if (ready(e))
                readyList.add(e);
        if (readyList.size() > 1) {
            actions.addView(gap(10));
            actions.addView(button("check", "Verify " + readyList.size() + " ready", true,
                                () -> confirm("Verify " + readyList.size() + " entries?",
                                    "These entries already have an account and category. Mark "
                                        + "them all as checked against your bank?",
                                    "Verify all", false, () -> {
                                        for (ContentValues e : readyList) markVerified(e);
                                        render();
                                    })),
                weight(1));
        }
        LinearLayout.LayoutParams al = fill();
        al.bottomMargin = dp(8);
        body.addView(actions, al);
        if (total == 0) {
            LinearLayout g = group(body);
            emptyState(g, "check-circle", "You’re all caught up",
                "New or uncertain transactions land here automatically. Verified entries make "
                    + "your reports exact.");
            return;
        }
        if (!pending.isEmpty())
            sectionTitle("Captured entries", pending.size() + "", null);
        for (ContentValues e : pending) {
            LinearLayout c = card(body);
            c.setPadding(0, dp(4), 0, dp(12));
            txRow(c, e, true);
            String reason = s(e, "reason");
            if (!reason.isEmpty()) {
                TextView rs = withIcon(text(reason, 12.5f, T.AMBER), "alert", 14);
                rs.setPadding(dp(14), 0, dp(14), dp(6));
                c.addView(rs);
            }
            LinearLayout btns = row();
            btns.setPadding(dp(14), dp(4), dp(14), 0);
            long id = n(e, "id");
            if (ready(e)) {
                btns.addView(button("Verify", true, () -> {
                    markVerified(e);
                    render();
                }), weight(1));
                btns.addView(gap(8));
            }
            if (n(e, "link") == 0)
                btns.addView(button(ready(e) ? "Edit" : "Add details", !ready(e), () -> edit(e)),
                    weight(1));
            else
                btns.addView(button("Details", false, () -> detail(id)), weight(1));
            c.addView(btns);
        }
        if (!raw.isEmpty()) {
            sectionTitle("Alerts to interpret", raw.size() + "", null);
            for (ContentValues e : raw) {
                LinearLayout c = card(body);
                LinearLayout top = row();
                top.addView(pill(sourceLabel(s(e, "source")), T.PRIMARY, T.PRIMARY_SOFT));
                top.addView(gap(8));
                top.addView(text(Fmt.dayLabel(n(e, "time")) + ", " + Fmt.time(n(e, "time")), 12,
                    T.MUTED));
                c.addView(top);
                space(c, 8);
                TextView alert = text(s(e, "text"), 14, T.INK);
                alert.setTextIsSelectable(true);
                alert.setBackground(round(T.SURFACE2, 14));
                alert.setPadding(dp(12), dp(10), dp(12), dp(10));
                c.addView(alert, fill());
                LinearLayout btns = row();
                btns.setPadding(0, dp(2), 0, 0);
                btns.addView(button("Create entry", true, () -> editFromEvidence(e)), weight(1));
                btns.addView(gap(8));
                btns.addView(button("Dismiss", false,
                                 () -> confirm("Dismiss this alert?",
                                     "It will be removed from Review. It won’t affect any totals.",
                                     "Dismiss", true, () -> {
                                         db.getWritableDatabase().delete(
                                             "evidence", "id=?", new String[] {"" + n(e, "id")});
                                         render();
                                     })),
                    weight(1));
                addButtonRow(c, btns);
            }
        }
    }

    void addButtonRow(LinearLayout parent, LinearLayout row) {
        LinearLayout.LayoutParams lp = fill();
        lp.topMargin = dp(8);
        parent.addView(row, lp);
    }

    String sourceLabel(String pkg) {
        if (pkg.startsWith("pasted:"))
            return "Pasted · " + pkg.substring(7);
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    void markVerified(ContentValues e) {
        ContentValues v = new ContentValues();
        v.put("verified", 1);
        if (n(e, "link") > 0)
            db.getWritableDatabase().update("entries", v, "link=?", new String[] {"" + n(e, "link")});
        else {
            v.put("reason", "Verified by you");
            db.update(n(e, "id"), v);
        }
    }

    // ───────────────────────────── detail ─────────────────────────────

    void detail(long id) {
        List<ContentValues> rows = db.rows("SELECT * FROM entries WHERE id=?", "" + id);
        if (rows.isEmpty())
            return;
        ContentValues e = rows.get(0);
        boolean transfer = n(e, "link") > 0;
        String kind = s(e, "kind");
        Sheet sh = new Sheet(entryTitle(e), Fmt.dateTime(n(e, "time")));
        LinearLayout f = sh.content;
        Cats.Cat c = cats.get(s(e, "category"));
        LinearLayout top = row();
        top.addView(transfer ? avatar("swap", 0xff3B82F6, 52) : avatar(c.icon, c.color, 52));
        top.addView(gap(14));
        LinearLayout t = col();
        t.addView(bold((transfer ? "" : kind.equals("expense") ? "−" : "+") + Fmt.money(n(e, "amount")),
            28, transfer ? T.INK : kind.equals("expense") ? T.INK : T.GREEN));
        LinearLayout pills = row();
        pills.addView(pill(transfer ? "Transfer" : KIND_LABELS[Math.max(0, Arrays.asList(KINDS).indexOf(kind))],
            T.PRIMARY, T.PRIMARY_SOFT));
        pills.addView(gap(6));
        pills.addView(n(e, "verified") == 1 ? pill("check", "Verified", T.GREEN, T.GREEN_SOFT)
                                            : pill("Needs review", T.AMBER, T.AMBER_SOFT));
        t.addView(pills);
        top.addView(t, weight(1));
        f.addView(top);
        space(f, 14);
        LinearLayout info = col();
        info.setBackground(round(T.SURFACE2, 16));
        info.setPadding(dp(14), dp(6), dp(14), dp(6));
        if (!transfer) {
            infoLine(info, "Category", c.name);
            infoLine(info, "Account", account(n(e, "account")));
        }
        if (!s(e, "merchant").isEmpty())
            infoLine(info, transfer ? "Label" : "Merchant", s(e, "merchant"));
        if (!s(e, "note").isEmpty())
            infoLine(info, "Note", s(e, "note"));
        if (!s(e, "ref").isEmpty())
            infoLine(info, "Reference", s(e, "ref"));
        if (!s(e, "reason").isEmpty() && n(e, "verified") == 0)
            infoLine(info, "Why review", s(e, "reason"));
        f.addView(info, fill());
        space(f, 14);

        LinearLayout acts = col();
        acts.setBackground(round(T.SURFACE2, 16));
        acts.setClipToOutline(true);
        if (n(e, "duplicate_of") > 0) {
            f.addView(text("Hidden as a duplicate of entry #" + n(e, "duplicate_of"), 13, T.AMBER));
            listRow(acts, "undo", T.PRIMARY, "Restore as separate transaction",
                "Undo the duplicate merge", null, () -> {
                    ContentValues v = new ContentValues();
                    v.put("duplicate_of", 0);
                    v.put("verified", 0);
                    db.update(id, v);
                    sh.dismiss();
                    render();
                });
        } else if (!transfer) {
            listRow(acts, "edit", T.PRIMARY, "Edit", "Amount, category, account, note", null, () -> {
                sh.dismiss();
                edit(e);
            });
            if (n(e, "verified") == 0)
                listRow(acts, "check", T.GREEN, "Verify", "Matches my bank", null, () -> {
                    if (!ready(e)) {
                        sh.fail("Choose an account and category first (Edit).");
                        return;
                    }
                    markVerified(e);
                    sh.dismiss();
                    render();
                });
            listRow(acts, "swap", 0xff3B82F6, "Match as transfer",
                "Link with the other side of an own-account move", null, () -> {
                    sh.dismiss();
                    chooseMatch(e, true);
                });
            listRow(acts, "copy", 0xffA855F7, "Mark as duplicate…", "Hide it; undo any time", null,
                () -> {
                    sh.dismiss();
                    chooseMatch(e, false);
                });
        } else {
            if (n(e, "verified") == 0)
                listRow(acts, "check", T.GREEN, "Verify transfer", null, null, () -> {
                    markVerified(e);
                    sh.dismiss();
                    render();
                });
            listRow(acts, "unlink", T.AMBER, "Unlink transfer", "Split back into two entries", null, () -> {
                ContentValues v = new ContentValues();
                v.put("link", 0);
                v.put("verified", 0);
                v.put("reason", "Transfer unlinked; check each entry");
                db.getWritableDatabase().update(
                    "entries", v, "link=?", new String[] {"" + n(e, "link")});
                sh.dismiss();
                render();
            });
        }
        if (!transfer && db.rows("SELECT id FROM entries WHERE duplicate_of=?", "" + id).isEmpty())
            listRow(acts, "trash", T.RED, "Delete", "Removes the entry and its alerts", null,
                () -> confirm("Delete this entry?",
                    "This removes the entry and its original alerts. It cannot be undone.",
                    "Delete", true, () -> {
                        android.database.sqlite.SQLiteDatabase sql = db.getWritableDatabase();
                        sql.beginTransaction();
                        try {
                            sql.delete("evidence", "entry_id=?", new String[] {"" + id});
                            sql.delete("entries", "id=?", new String[] {"" + id});
                            sql.setTransactionSuccessful();
                        } finally {
                            sql.endTransaction();
                        }
                        sh.dismiss();
                        render();
                    }));
        groupDividers(acts, 66);
        f.addView(acts, fill());
        if (transfer)
            f.addView(text("To change a transfer, unlink it, edit both sides, then match again. "
                    + "Record any bank fee as a separate expense.",
                12, T.MUTED));

        List<ContentValues> evidence = transfer
            ? db.rows("SELECT evidence.* FROM evidence JOIN entries ON "
                      + "entries.id=evidence.entry_id WHERE entries.link=?",
                  "" + n(e, "link"))
            : db.rows("SELECT * FROM evidence WHERE entry_id=?", "" + id);
        space(f, 16);
        f.addView(medium(evidence.size() > 1 ? "Original alerts (" + evidence.size() + ")"
                                             : "Original alert",
            14, T.MUTED));
        space(f, 6);
        if (evidence.isEmpty())
            f.addView(text("Entered manually.", 13, T.MUTED));
        for (ContentValues ev : evidence) {
            LinearLayout box = col();
            box.setBackground(round(T.SURFACE2, 14));
            box.setPadding(dp(12), dp(10), dp(12), dp(10));
            TextView original = text(s(ev, "text"), 13.5f, T.INK);
            original.setTextIsSelectable(true);
            box.addView(original);
            box.addView(text(sourceLabel(s(ev, "source")) + " · " + Fmt.dateTime(n(ev, "time")),
                11.5f, T.MUTED));
            if (evidence.size() > 1 && !transfer && n(e, "duplicate_of") == 0) {
                TextView sep = medium("Separate into its own entry", 13, T.PRIMARY);
                sep.setPadding(0, dp(8), 0, dp(2));
                tap(sep, 8, () -> confirm("Separate this alert?",
                    "Create a separate transaction from this alert? This reverses automatic "
                        + "deduplication and will change your totals.",
                    "Separate", false, () -> {
                        android.database.sqlite.SQLiteDatabase sql = db.getWritableDatabase();
                        sql.beginTransaction();
                        try {
                            ContentValues copy = new ContentValues(e);
                            copy.remove("id");
                            copy.put("verified", 0);
                            copy.put("reason",
                                "Separated from merged alert; verify this is a different transaction");
                            long newId = db.insert("entries", copy);
                            ContentValues change = new ContentValues();
                            change.put("entry_id", newId);
                            sql.update("evidence", change, "id=?", new String[] {"" + n(ev, "id")});
                            sql.setTransactionSuccessful();
                        } finally {
                            sql.endTransaction();
                        }
                        sh.dismiss();
                        render();
                    }));
                box.addView(sep);
            }
            LinearLayout.LayoutParams lp = fill();
            lp.bottomMargin = dp(8);
            f.addView(box, lp);
        }
        sh.show();
    }

    void infoLine(LinearLayout parent, String label, String value) {
        LinearLayout r = row();
        r.setPadding(0, dp(8), 0, dp(8));
        TextView l = text(label, 13, T.MUTED);
        l.setMinWidth(dp(96));
        r.addView(l);
        TextView v = medium(value, 14, T.INK);
        v.setTextIsSelectable(true);
        r.addView(v, weight(1));
        parent.addView(r);
    }

    void chooseMatch(ContentValues e, boolean transfer) {
        List<ContentValues> choices = new ArrayList<>();
        long id = n(e, "id");
        for (ContentValues x : db.rows("SELECT * FROM entries WHERE id!=? AND link=0 AND "
                     + "duplicate_of=0 ORDER BY time DESC",
                 "" + id)) {
            boolean ok = transfer
                ? Engine.transferCandidate(n(e, "amount"), s(e, "kind"), n(e, "account"),
                      n(e, "time"), n(x, "amount"), s(x, "kind"), n(x, "account"), n(x, "time"))
                : n(e, "amount") == n(x, "amount") && n(e, "account") > 0
                    && n(e, "account") == n(x, "account") && s(e, "kind").equals(s(x, "kind"))
                    && Math.abs(n(e, "time") - n(x, "time")) < 86400000L;
            if (ok)
                choices.add(x);
        }
        if (choices.isEmpty()) {
            toast(transfer
                    ? "No equal opposite entry within 30 minutes. Set both accounts first, or add "
                        + "the missing side manually."
                    : "No same-account entry with the same amount and direction within 24 hours.");
            return;
        }
        Sheet sh = new Sheet(transfer ? "Match transfer" : "Choose the entry to keep",
            transfer ? "Both movements stay in account balances but leave spending & income."
                     : "This entry will be hidden. Its evidence stays under Hidden duplicates.");
        LinearLayout g = group(sh.content);
        for (ContentValues x : choices) {
            listRow(g, instIcon(accounts.containsKey(n(x, "account"))
                                ? s(accounts.get(n(x, "account")), "institution") : ""),
                0xff3B82F6, account(n(x, "account")) + " · " + Fmt.money(n(x, "amount")),
                Fmt.dateTime(n(x, "time")) + (s(x, "merchant").isEmpty() ? "" : " · " + s(x, "merchant")),
                null, () -> {
                    try {
                        if (transfer)
                            db.link(id, n(x, "id"));
                        else {
                            if (!db.rows("SELECT id FROM entries WHERE duplicate_of=?", "" + id).isEmpty())
                                throw new IllegalArgumentException(
                                    "Restore this entry’s hidden duplicates first.");
                            ContentValues v = new ContentValues();
                            v.put("duplicate_of", n(x, "id"));
                            db.update(id, v);
                        }
                        sh.dismiss();
                        render();
                        toast(transfer ? "Linked as one transfer." : "Hidden as duplicate.");
                    } catch (Exception ex) {
                        sh.fail(String.valueOf(ex.getMessage()));
                    }
                });
        }
        groupDividers(g, 66);
        sh.show();
    }

    // ───────────────────────────── add / edit ─────────────────────────────

    void addEntry(String kind) {
        ContentValues v = new ContentValues();
        v.put("kind", kind);
        v.put("verified", 1);
        editInternal(v, 0);
    }

    void edit(ContentValues existing) {
        editInternal(existing, 0);
    }

    void editFromEvidence(ContentValues evidence) {
        ContentValues v = new ContentValues();
        v.put("time", n(evidence, "time"));
        Engine.Parsed p = Engine.parse(s(evidence, "text"), "Unknown source");
        if (p != null) {
            v.put("amount", p.amount);
            v.put("kind", p.direction);
            v.put("merchant", p.merchant);
            v.put("category", p.category);
            v.put("ref", p.reference);
        }
        editInternal(v, n(evidence, "id"));
    }

    void editInternal(ContentValues existing, long evidenceId) {
        ContentValues e = existing == null ? new ContentValues() : existing;
        boolean isNew = n(e, "id") == 0;
        Sheet sh = new Sheet(isNew ? "New transaction" : "Edit transaction", null);
        LinearLayout f = sh.content;
        int ki = Math.max(0, Arrays.asList(KINDS).indexOf(s(e, "kind")));

        EditText amount = new EditText(this);
        int[] kind = segmented(f, KIND_LABELS, ki, null);
        space(f, 14);
        LinearLayout amountRow = row();
        amountRow.setGravity(Gravity.CENTER);
        amountRow.setBackground(round(T.SURFACE2, 20));
        amountRow.setPadding(dp(16), dp(6), dp(16), dp(6));
        amountRow.addView(medium("Rs", 24, T.MUTED));
        amount.setText(n(e, "amount") == 0 ? "" : Fmt.decimal(n(e, "amount")));
        amount.setHint("0");
        amount.setInputType(MONEY);
        amount.setTextSize(34);
        amount.setTypeface(BOLD);
        amount.setTextColor(T.INK);
        amount.setHintTextColor(T.FAINT);
        amount.setBackground(null);
        amount.setGravity(Gravity.CENTER_VERTICAL);
        amount.setPadding(dp(10), dp(6), dp(4), dp(6));
        amountRow.addView(amount, weight(1));
        f.addView(amountRow, fill());
        if (isNew)
            amount.requestFocus();
        space(f, 18);

        // Category picker with free-text "new category"
        f.addView(fieldLabel("Category"));
        String[] cat = {s(e, "category").isEmpty() ? "Uncategorized" : s(e, "category")};
        Flow catFlow = new Flow(this, dp(8), dp(8));
        f.addView(catFlow, fill());
        LinearLayout newCat = col();
        newCat.setVisibility(View.GONE);
        newCat.setBackground(round(T.SURFACE2, 16));
        newCat.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams nl = fill();
        nl.topMargin = dp(10);
        f.addView(newCat, nl);
        Runnable[] buildCats = new Runnable[1];
        buildCats[0] = () -> {
            catFlow.removeAllViews();
            boolean found = false;
            for (Cats.Cat c : cats.choosable()) {
                boolean on = c.name.equalsIgnoreCase(cat[0]);
                found |= on;
                catFlow.addView(catChip(c, on, () -> {
                    cat[0] = c.name;
                    buildCats[0].run();
                }));
            }
            if (!found && !cat[0].equals("Uncategorized"))
                catFlow.addView(catChip(cats.get(cat[0]), true, () -> {}), 0);
            TextView add = chip("Type your own", false, () -> {
                boolean show = newCat.getVisibility() != View.VISIBLE;
                newCat.setVisibility(show ? View.VISIBLE : View.GONE);
                if (show)
                    keyboard(newCat.getChildAt(0));
            });
            add.setTextColor(T.PRIMARY);
            withIcon(add, "plus", 16);
            add.setBackground(outline(T.PRIMARY_SOFT, T.alpha(T.PRIMARY, 0x55), 20));
            catFlow.addView(add);
        };
        buildCats[0].run();
        categoryEditor(newCat, null, name -> {
            cat[0] = name;
            newCat.setVisibility(View.GONE);
            buildCats[0].run();
        });
        space(f, 18);

        // Account picker
        f.addView(fieldLabel("Account"));
        long[] acc = {n(e, "account")};
        Flow accFlow = new Flow(this, dp(8), dp(8));
        Runnable[] buildAcc = new Runnable[1];
        buildAcc[0] = () -> {
            accFlow.removeAllViews();
            accFlow.addView(chip("None", acc[0] == 0, () -> {
                acc[0] = 0;
                buildAcc[0].run();
            }));
            for (ContentValues a : accounts.values()) {
                long aid = n(a, "id");
                accFlow.addView(chip(instIcon(s(a, "institution")), s(a, "name"),
                    acc[0] == aid, () -> {
                        acc[0] = aid;
                        buildAcc[0].run();
                    }));
            }
            if (accounts.isEmpty())
                accFlow.addView(text("Add accounts in Settings → Accounts", 12.5f, T.MUTED));
        };
        buildAcc[0].run();
        f.addView(accFlow, fill());
        space(f, 18);

        EditText merchant = field(f, "Merchant / source", "e.g. Bhatbhateni, Daraz, Salary",
            s(e, "merchant"), TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText note = field(f, "Note", "Optional", s(e, "note"),
            TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        Calendar when = Calendar.getInstance();
        if (n(e, "time") > 0)
            when.setTimeInMillis(n(e, "time"));
        f.addView(fieldLabel("Date & time"));
        f.addView(dateChip(when), new LinearLayout.LayoutParams(-2, -2));
        space(f, 14);

        LinearLayout toggles = col();
        toggles.setBackground(round(T.SURFACE2, 16));
        Switch verified = toggle(n(e, "verified") == 1);
        listRow(toggles, null, 0, "Verified", "I checked this against my bank or receipt", verified, null);
        Switch rule = toggle(false);
        listRow(toggles, null, 0, "Remember for this merchant",
            "Auto-apply this category to future alerts", rule, null);
        groupDividers(toggles, 14);
        f.addView(toggles, fill());

        sh.primary(isNew ? "Save transaction" : "Save changes", () -> {
            long value = Engine.money(amount.getText().toString().isEmpty() ? "0" : amount.getText().toString());
            if (value <= 0 || value > 999999999999L)
                throw new IllegalArgumentException("Enter an amount above zero.");
            String category = cat[0];
            boolean complete = acc[0] != 0 && !category.equals("Uncategorized");
            boolean isVerified = verified.isChecked() && complete;
            ContentValues x = new ContentValues();
            x.put("amount", value);
            x.put("kind", KINDS[kind[0]]);
            x.put("account", acc[0]);
            x.put("category", category);
            x.put("merchant", merchant.getText().toString().trim());
            x.put("note", note.getText().toString().trim());
            x.put("time", when.getTimeInMillis());
            x.put("verified", isVerified ? 1 : 0);
            x.put("reason", isVerified ? "Verified by you"
                    : complete      ? "Review account, purpose and category"
                                    : "Choose an account and category");
            if (isNew && !s(e, "ref").isEmpty())
                x.put("ref", s(e, "ref"));
            if (rule.isChecked()
                && (merchant.getText().toString().trim().isEmpty() || category.equals("Uncategorized")))
                throw new IllegalArgumentException("A merchant rule needs a merchant and a category.");
            android.database.sqlite.SQLiteDatabase sql = db.getWritableDatabase();
            sql.beginTransaction();
            try {
                long id = isNew ? db.insert("entries", x) : n(e, "id");
                if (!isNew)
                    db.update(id, x);
                if (evidenceId > 0) {
                    ContentValues ev = new ContentValues();
                    ev.put("entry_id", id);
                    sql.update("evidence", ev, "id=?", new String[] {"" + evidenceId});
                }
                if (rule.isChecked()) {
                    ContentValues rv = new ContentValues();
                    rv.put("merchant", merchant.getText().toString().trim());
                    rv.put("category", category);
                    sql.insertWithOnConflict("rules", null, rv,
                        android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);
                }
                sql.setTransactionSuccessful();
            } finally {
                sql.endTransaction();
            }
            sh.dismiss();
            render();
            KeepAliveService.update(this);
            if (verified.isChecked() && !complete)
                toast("Saved. Pick an account and category to mark it verified.");
        });
        if (isNew)
            sh.dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        sh.show();
    }

    void keyboard(View field) {
        field.requestFocus();
        field.postDelayed(() -> {
            android.view.inputmethod.InputMethodManager imm =
                getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (imm != null)
                imm.showSoftInput(field, 0);
        }, 150);
    }

    TextView catChip(Cats.Cat c, boolean on, Runnable action) {
        TextView chip = chip(c.name, on, action);
        if (on) {
            chip.setBackground(round(c.color, 20));
            chip.setTextColor(0xffFFFFFF);
        }
        chip.setCompoundDrawablesRelative(
            new Glyphs.Drawable(c.icon, on ? 0xffFFFFFF : c.color, dp(16)), null, null, null);
        chip.setCompoundDrawablePadding(dp(7));
        return chip;
    }

    interface NameCallback {
        void done(String name);
    }

    /** Inline "write a category" editor: name + emoji choice. Edits when {@code existing} set. */
    void categoryEditor(LinearLayout box, Cats.Cat existing, NameCallback done) {
        box.removeAllViews();
        EditText name = input("Type a category, e.g. Rent, Momo, Gym", existing == null ? "" : existing.name,
            TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        box.addView(name, fill());
        space(box, 10);
        box.addView(fieldLabel("Pick an icon"));
        String[] emoji = {existing == null ? "tag" : existing.icon};
        Flow flow = new Flow(this, dp(6), dp(6));
        Runnable[] paint = new Runnable[1];
        paint[0] = () -> {
            flow.removeAllViews();
            for (String em : Glyphs.PICKER) {
                boolean on = em.equals(emoji[0]);
                Glyphs.View t = new Glyphs.View(this, em, on ? T.ON_PRIMARY : T.INK,
                    on ? T.PRIMARY : T.alpha(T.INK, 0x10));
                t.scale = 0.52f;
                t.setLayoutParams(new ViewGroup.LayoutParams(dp(44), dp(44)));
                tap(t, 12, () -> {
                    emoji[0] = em;
                    paint[0].run();
                });
                flow.addView(t);
            }
        };
        paint[0].run();
        box.addView(flow, fill());
        space(box, 10);
        TextView err = text("", 12.5f, T.RED);
        err.setVisibility(View.GONE);
        box.addView(err);
        box.addView(button(existing == null ? "Add category" : "Save category", true, () -> {
            String n = name.getText().toString().trim().replaceAll("\\s+", " ");
            try {
                if (existing == null && cats.exists(n)) {
                    done.done(cats.get(n).name);
                    return;
                }
                if (existing != null) {
                    if (!n.equalsIgnoreCase(existing.name) && cats.exists(n))
                        throw new IllegalArgumentException("That category already exists.");
                    Cats.rename(db, existing.name, n, emoji[0], existing.color);
                } else
                    Cats.add(db, n, emoji[0], Cats.nextColor(cats));
                cats = Cats.load(db);
                done.done(n);
            } catch (Exception ex) {
                err.setText(ex.getMessage());
                err.setVisibility(View.VISIBLE);
            }
        }), fill());
    }

    TextView dateChip(Calendar when) {
        TextView chip = chip("calendar", Fmt.dateTime(when.getTimeInMillis()), false, () -> {});
        chip.setOnClickListener(v
            -> new DatePickerDialog(this,
                (picker, y, m, d) -> {
                    when.set(y, m, d);
                    chip.setText(Fmt.dateTime(when.getTimeInMillis()));
                    new TimePickerDialog(this, (tp, h, min) -> {
                        when.set(Calendar.HOUR_OF_DAY, h);
                        when.set(Calendar.MINUTE, min);
                        chip.setText(Fmt.dateTime(when.getTimeInMillis()));
                    }, when.get(Calendar.HOUR_OF_DAY), when.get(Calendar.MINUTE), false).show();
                },
                when.get(Calendar.YEAR), when.get(Calendar.MONTH), when.get(Calendar.DAY_OF_MONTH))
                   .show());
        return chip;
    }

    Flow accountChips(long[] selected, boolean allowNone) {
        Flow flow = new Flow(this, dp(8), dp(8));
        Runnable[] build = new Runnable[1];
        build[0] = () -> {
            flow.removeAllViews();
            for (ContentValues a : accounts.values()) {
                long aid = n(a, "id");
                flow.addView(chip(instIcon(s(a, "institution")), s(a, "name"),
                    selected[0] == aid, () -> {
                        selected[0] = aid;
                        build[0].run();
                    }));
            }
        };
        build[0].run();
        return flow;
    }

    void manualTransfer() {
        if (accounts.size() < 2) {
            toast("Add at least two of your accounts first (Settings → Accounts).");
            return;
        }
        List<Long> ids = new ArrayList<>(accounts.keySet());
        long[] from = {ids.get(0)}, to = {ids.get(1)};
        Sheet sh = new Sheet("Move money", "Between your own accounts. Not counted as spending.");
        LinearLayout f = sh.content;
        f.addView(fieldLabel("From"));
        f.addView(accountChips(from, false), fill());
        space(f, 14);
        f.addView(fieldLabel("To"));
        f.addView(accountChips(to, false), fill());
        space(f, 14);
        EditText amount = field(f, "Amount", "0", "", MONEY);
        EditText fee = field(f, "Fee charged (optional)", "0", "", MONEY);
        EditText note = field(f, "Note", "Optional", "", TEXT);
        Calendar when = Calendar.getInstance();
        f.addView(fieldLabel("Date & time"));
        f.addView(dateChip(when), new LinearLayout.LayoutParams(-2, -2));
        sh.primary("Save transfer", () -> {
            long a = Engine.money(amount.getText().toString().isEmpty() ? "0" : amount.getText().toString()),
                 charge = Engine.money(fee.getText().toString().trim().isEmpty() ? "0" : fee.getText().toString());
            if (a <= 0 || charge < 0)
                throw new IllegalArgumentException("Enter a positive amount.");
            if (from[0] == to[0])
                throw new IllegalArgumentException("Choose two different accounts.");
            android.database.sqlite.SQLiteDatabase sql = db.getWritableDatabase();
            sql.beginTransaction();
            try {
                long[] legs = new long[2];
                for (int i = 0; i < 2; i++) {
                    ContentValues x = new ContentValues();
                    x.put("amount", a);
                    x.put("kind", i == 0 ? "expense" : "income");
                    x.put("account", i == 0 ? from[0] : to[0]);
                    x.put("category", "Other");
                    x.put("merchant", "Own-account transfer");
                    x.put("note", note.getText().toString());
                    x.put("verified", 1);
                    x.put("time", when.getTimeInMillis());
                    legs[i] = db.insert("entries", x);
                }
                db.link(legs[0], legs[1]);
                if (charge > 0) {
                    ContentValues x = new ContentValues();
                    x.put("amount", charge);
                    x.put("kind", "expense");
                    x.put("account", from[0]);
                    x.put("category", "Fees");
                    x.put("merchant", "Transfer fee");
                    x.put("note", ("Fee for transfer #" + legs[0] + ". " + note.getText()).trim());
                    x.put("verified", 1);
                    x.put("time", when.getTimeInMillis());
                    db.insert("entries", x);
                }
                sql.setTransactionSuccessful();
            } finally {
                sql.endTransaction();
            }
            sh.dismiss();
            render();
        });
        sh.show();
    }

    void pasteAlert() {
        Sheet sh = new Sheet("Paste a missed alert",
            "Copy the bank / wallet SMS and paste it here. Never paste OTPs.");
        LinearLayout f = sh.content;
        f.addView(fieldLabel("Issued by"));
        String[] inst = {"NIC Asia", "Machhapuchchhre", "Global IME", "eSewa", "Khalti"};
        String[] chosen = {inst[0]};
        Flow flow = new Flow(this, dp(8), dp(8));
        Runnable[] build = new Runnable[1];
        build[0] = () -> {
            flow.removeAllViews();
            for (String i : inst)
                flow.addView(chip(instIcon(i), i, chosen[0].equals(i), () -> {
                    chosen[0] = i;
                    build[0].run();
                }));
        };
        build[0].run();
        f.addView(flow, fill());
        space(f, 14);
        EditText raw = field(f, "Alert text", "Paste here…", "", TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        raw.setMinLines(4);
        raw.setGravity(Gravity.TOP);
        android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
            CharSequence clip = cm.getPrimaryClip().getItemAt(0).getText();
            if (clip != null && Engine.financialAlert(clip.toString())) {
                TextView use = chip("clipboard", "Use copied text", false, () -> raw.setText(clip));
                f.addView(use, new LinearLayout.LayoutParams(-2, -2));
                space(f, 14);
            }
        }
        Calendar when = Calendar.getInstance();
        f.addView(fieldLabel("When did it happen?"));
        f.addView(dateChip(when), new LinearLayout.LayoutParams(-2, -2));
        sh.primary("Import", () -> {
            String t = raw.getText().toString();
            if (t.trim().isEmpty())
                throw new IllegalArgumentException("Paste the alert text first.");
            Engine.Parsed p = Engine.parse(t, chosen[0]);
            if (p == null)
                throw new IllegalArgumentException("This doesn’t look like a completed transaction. "
                    + "Add it manually instead (and never paste OTPs).");
            db.capture("pasted:" + chosen[0], "manual:" + t.hashCode(), t, when.getTimeInMillis(),
                chosen[0]);
            sh.dismiss();
            tab = "Review";
            render();
            toast("Imported. Check it in Review.");
        });
        sh.show();
    }

    // ───────────────────────────── reports ─────────────────────────────

    LinearLayout tile(LinearLayout parent, String emoji, int color, String label, String value,
        String sub, int subColor) {
        LinearLayout c = col();
        c.setBackground(round(T.SURFACE, 20));
        c.setElevation(T.dark ? 0 : dp(0.6f));
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout r = row();
        r.addView(avatar(emoji, color, 30));
        r.addView(gap(8));
        r.addView(single(text(label, 12.5f, T.MUTED)), weight(1));
        c.addView(r);
        space(c, 8);
        c.addView(single(bold(value, 18, T.INK)));
        if (sub != null)
            c.addView(single(text(sub, 11.5f, subColor)));
        LinearLayout.LayoutParams lp = weight(1);
        if (parent.getChildCount() > 0)
            lp.leftMargin = dp(10);
        parent.addView(c, lp);
        return c;
    }

    String change(long now, long before, boolean upIsBad) {
        if (before <= 0)
            return null;
        long pct = Math.round(100.0 * (now - before) / before);
        return (pct > 0 ? "▲ " : pct < 0 ? "▼ " : "") + Math.abs(pct) + "% vs last month";
    }

    int changeColor(long now, long before, boolean upIsBad) {
        if (before <= 0 || now == before)
            return T.MUTED;
        return (now > before) == upIsBad ? T.RED : T.GREEN;
    }

    void reports() {
        header("Reports", "Provisional · includes unverified entries", null);
        monthSwitcher();
        List<ContentValues> entries = monthly();
        long[] t = totals(entries);
        long spent = t[1], income = t[0];
        Calendar prevMonth = (Calendar) month.clone();
        prevMonth.add(Calendar.MONTH, -1);
        long[] prev = totals(between(monthStart(prevMonth), monthEnd(prevMonth)));
        int days = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        int elapsed = isCurrentMonth() ? Calendar.getInstance().get(Calendar.DAY_OF_MONTH) : days;
        long[] daily = dailySpending(entries, days);
        int maxDay = 0;
        for (int i = 1; i < days; i++)
            if (daily[i] > daily[maxDay])
                maxDay = i;

        if (entries.isEmpty()) {
            LinearLayout g = group(body);
            emptyState(g, "chart", "No data for this month",
                "Reports fill in automatically as transactions are captured or added.");
            trendCard();
            return;
        }

        // KPI tiles
        LinearLayout r1 = row();
        String spentChange = change(spent, prev[1], true);
        tile(r1, "out", T.RED, "Spent", Fmt.money(spent),
            spentChange == null ? "No data last month" : spentChange,
            changeColor(spent, prev[1], true));
        String incomeChange = change(income, prev[0], false);
        tile(r1, "in", T.GREEN, "Income", Fmt.money(income),
            incomeChange == null ? "No data last month" : incomeChange,
            changeColor(income, prev[0], false));
        body.addView(r1, fill());
        space(body, 10);
        LinearLayout r2 = row();
        long net = income - spent;
        tile(r2, net >= 0 ? "shield" : "alert", net >= 0 ? 0xff3B82F6 : T.AMBER,
            net >= 0 ? "Saved" : "Overspent", Fmt.money(Math.abs(net)),
            net < 0 ? "Spending exceeded income"
                : income > 0 ? "Savings rate " + Math.round(100.0 * net / income) + "%"
                             : "No income yet",
            net >= 0 ? T.GREEN : T.RED);
        tile(r2, "calendar", 0xffA855F7, "Daily average", Fmt.money(spent / Math.max(1, elapsed)),
            daily[maxDay] > 0 ? "Peak " + (maxDay + 1) + " " + Fmt.pattern("MMM", month.getTimeInMillis())
                                    + " · " + Fmt.compact(daily[maxDay])
                              : "No spending yet",
            T.MUTED);
        body.addView(r2, fill());
        space(body, 12);

        // Category donut
        LinkedHashMap<String, Long> byCat = spendingByCategory(entries);
        List<String> names = new ArrayList<>();
        List<Long> vals = new ArrayList<>();
        long others = 0, positive = 0;
        for (Map.Entry<String, Long> c : byCat.entrySet()) {
            if (c.getValue() <= 0)
                continue;
            positive += c.getValue();
            if (names.size() < 6) {
                names.add(c.getKey());
                vals.add(c.getValue());
            } else
                others += c.getValue();
        }
        if (others > 0) {
            names.add("Others");
            vals.add(others);
        }
        if (!names.isEmpty()) {
            LinearLayout c = section(body, "Where your money went", names.size() + " categories");
            long[] v = new long[vals.size()];
            int[] colors = new int[vals.size()];
            String[] labels = new String[vals.size()];
            for (int i = 0; i < v.length; i++) {
                v[i] = vals.get(i);
                labels[i] = names.get(i);
                colors[i] = names.get(i).equals("Others") ? 0xff94A3B8 : cats.get(names.get(i)).color;
            }
            c.addView(new Charts.Donut(this, v, colors, labels, "Total spent", Fmt.money(positive)),
                fill());
            space(c, 12);
            for (int i = 0; i < v.length; i++) {
                String name = labels[i];
                Cats.Cat cat = name.equals("Others") ? null : cats.get(name);
                LinearLayout row = row();
                row.setPadding(0, dp(8), 0, dp(8));
                View dot = new View(this);
                dot.setBackground(round(colors[i], 5));
                row.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));
                row.addView(gap(10));
                TextView legend = single(medium(name, 14, T.INK));
                if (cat != null) {
                    legend.setCompoundDrawablesRelative(
                        new Glyphs.Drawable(cat.icon, cat.color, dp(16)), null, null, null);
                    legend.setCompoundDrawablePadding(dp(8));
                }
                row.addView(legend,
                    weight(1));
                row.addView(text(Math.round(100.0 * v[i] / positive) + "%", 12.5f, T.MUTED));
                TextView amt = medium(Fmt.money(v[i]), 14, T.INK);
                amt.setMinWidth(dp(96));
                amt.setGravity(Gravity.END);
                row.addView(amt);
                if (cat != null)
                    tap(row, 10, () -> {
                        tab = "Activity";
                        filter = "All";
                        query = cat.name;
                        render();
                    });
                c.addView(row, fill());
            }
            c.addView(text("Tap the ring or a category to explore.", 11.5f, T.FAINT));
        }

        // Daily bars
        LinearLayout d = section(body, "Daily spending",
            Fmt.pattern("MMM yyyy", month.getTimeInMillis()));
        String[] dl = new String[days], df = new String[days];
        Calendar dc = (Calendar) month.clone();
        for (int i = 0; i < days; i++) {
            dc.set(Calendar.DAY_OF_MONTH, i + 1);
            dl[i] = "" + (i + 1);
            df[i] = Fmt.pattern("EEE, d MMM", dc.getTimeInMillis());
        }
        d.addView(new Charts.Bars(this, daily, dl, df, T.PRIMARY, T.RED, 5, true), fill());

        trendCard();

        // Weekday pattern
        long[] week = new long[7];
        Calendar wc = Calendar.getInstance();
        for (ContentValues e : entries) {
            if (n(e, "link") > 0)
                continue;
            wc.setTimeInMillis(n(e, "time"));
            week[wc.get(Calendar.DAY_OF_WEEK) - 1] +=
                Ledger.spending(s(e, "kind"), n(e, "amount"), false, false);
        }
        String[] wl = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
        String[] wf = {"Sundays", "Mondays", "Tuesdays", "Wednesdays", "Thursdays", "Fridays",
            "Saturdays"};
        int topDay = 0;
        for (int i = 1; i < 7; i++)
            if (week[i] > week[topDay])
                topDay = i;
        LinearLayout w = section(body, "Spending by weekday",
            week[topDay] > 0 ? "Most on " + wf[topDay] : null);
        w.addView(new Charts.Bars(this, week, wl, wf, 0xffA855F7, 0xffEC4899, 1, false), fill());

        // Vs last month per category
        LinkedHashMap<String, Long> prevCat =
            spendingByCategory(between(monthStart(prevMonth), monthEnd(prevMonth)));
        if (!prevCat.isEmpty()) {
            Set<String> keys = new LinkedHashSet<>(byCat.keySet());
            keys.addAll(prevCat.keySet());
            List<String> changed = new ArrayList<>(keys);
            changed.sort((a, b) -> Long.compare(
                Math.abs(byCat.getOrDefault(b, 0L) - prevCat.getOrDefault(b, 0L)),
                Math.abs(byCat.getOrDefault(a, 0L) - prevCat.getOrDefault(a, 0L))));
            LinearLayout c = section(body, "Compared with " + Fmt.pattern("MMMM", prevMonth.getTimeInMillis()),
                null);
            int shown = 0;
            for (String k : changed) {
                long now = byCat.getOrDefault(k, 0L), before = prevCat.getOrDefault(k, 0L);
                if (now == before)
                    continue;
                if (shown++ == 5)
                    break;
                Cats.Cat cat = cats.get(k);
                LinearLayout row = row();
                row.setPadding(0, dp(6), 0, dp(6));
                row.addView(avatar(cat.icon, cat.color, 36));
                row.addView(gap(12));
                LinearLayout mid = col();
                mid.addView(single(medium(cat.name, 14, T.INK)));
                mid.addView(text(Fmt.money(before) + "  →  " + Fmt.money(now), 12, T.MUTED));
                row.addView(mid, weight(1));
                long diff = now - before;
                row.addView(pill((diff > 0 ? "▲ " : "▼ ") + Fmt.money(Math.abs(diff)),
                    diff > 0 ? T.RED : T.GREEN, diff > 0 ? T.RED_SOFT : T.GREEN_SOFT));
                c.addView(row, fill());
            }
            if (shown == 0)
                c.addView(text("Same as last month.", 13, T.MUTED));
        }

        // Top merchants
        Map<String, long[]> merchants = new HashMap<>();
        long unnamed = 0;
        for (ContentValues e : entries) {
            if (n(e, "link") > 0 || !s(e, "kind").equals("expense"))
                continue;
            if (s(e, "merchant").isEmpty()) {
                unnamed += n(e, "amount");
                continue;
            }
            String m = s(e, "merchant");
            long[] v = merchants.computeIfAbsent(m, k -> new long[2]);
            v[0] += n(e, "amount");
            v[1]++;
        }
        if (!merchants.isEmpty()) {
            List<Map.Entry<String, long[]>> top = new ArrayList<>(merchants.entrySet());
            top.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
            LinearLayout c = section(body, "Top merchants", null);
            long max = top.get(0).getValue()[0];
            for (int i = 0; i < Math.min(6, top.size()); i++) {
                Map.Entry<String, long[]> m = top.get(i);
                LinearLayout row = row();
                row.setPadding(0, dp(6), 0, dp(6));
                TextView rank = medium("" + (i + 1), 13, T.MUTED);
                rank.setGravity(Gravity.CENTER);
                rank.setBackground(round(T.SURFACE2, 10));
                row.addView(rank, new LinearLayout.LayoutParams(dp(28), dp(28)));
                row.addView(gap(12));
                LinearLayout mid = col();
                LinearLayout line = row();
                line.addView(single(medium(m.getKey(), 14, T.INK)), weight(1));
                line.addView(medium(Fmt.money(m.getValue()[0]), 14, T.INK));
                mid.addView(line);
                space(mid, 5);
                LinearLayout bar = row();
                bar.addView(new Charts.Meter(this, m.getValue()[0] / (float) max, T.PRIMARY,
                                T.SURFACE2),
                    new LinearLayout.LayoutParams(0, dp(5), 1));
                bar.addView(gap(8));
                bar.addView(text(m.getValue()[1] + "×", 11, T.MUTED));
                mid.addView(bar);
                row.addView(mid, weight(1));
                String key = m.getKey();
                tap(row, 10, () -> {
                    tab = "Activity";
                    filter = "All";
                    query = key;
                    render();
                });
                c.addView(row, fill());
            }
            if (unnamed > 0)
                c.addView(text("+ " + Fmt.money(unnamed) + " spent without a merchant name. Add "
                        + "names when you review to see them here.",
                    12, T.FAINT));
        }

        // Income sources
        Map<String, Long> incomeCats = new HashMap<>();
        for (ContentValues e : entries) {
            long v = Ledger.income(s(e, "kind"), n(e, "amount"), n(e, "link") > 0, false);
            if (v > 0)
                incomeCats.put(s(e, "category"), incomeCats.getOrDefault(s(e, "category"), 0L) + v);
        }
        if (!incomeCats.isEmpty()) {
            LinearLayout c = section(body, "Income sources", Fmt.money(income));
            LinkedHashMap<String, Long> sortedIncome = sorted(incomeCats);
            long max = sortedIncome.values().iterator().next();
            for (Map.Entry<String, Long> x : sortedIncome.entrySet())
                categoryBar(c, x.getKey(), x.getValue(), max, income);
        }

        // By account
        Map<Long, long[]> byAccount = new LinkedHashMap<>();
        for (ContentValues e : entries) {
            if (n(e, "link") > 0)
                continue;
            long[] v = byAccount.computeIfAbsent(n(e, "account"), k -> new long[2]);
            v[0] += Ledger.spending(s(e, "kind"), n(e, "amount"), false, false);
            v[1] += Ledger.income(s(e, "kind"), n(e, "amount"), false, false);
        }
        if (!byAccount.isEmpty()) {
            LinearLayout c = section(body, "By account", null);
            for (Map.Entry<Long, long[]> a : byAccount.entrySet()) {
                ContentValues acc = accounts.get(a.getKey());
                String inst = acc == null ? "" : s(acc, "institution");
                LinearLayout row = row();
                row.setPadding(0, dp(6), 0, dp(6));
                row.addView(avatar(acc == null ? "question" : instIcon(inst), instColor(inst), 36));
                row.addView(gap(12));
                row.addView(single(medium(account(a.getKey()), 14, T.INK)), weight(1));
                LinearLayout right = col();
                right.setGravity(Gravity.END);
                if (a.getValue()[0] != 0 || a.getValue()[1] == 0)
                    right.addView(medium("−" + Fmt.money(a.getValue()[0]), 13.5f, T.INK));
                if (a.getValue()[1] > 0)
                    right.addView(text("+" + Fmt.money(a.getValue()[1]), 12, T.GREEN));
                row.addView(right);
                c.addView(row, fill());
            }
        }

        LinearLayout note = card(body);
        note.setBackground(round(T.SURFACE2, 20));
        note.addView(text("Transfers between your accounts and borrowed money are excluded from "
                + "income and spending. Refunds reduce spending in the month received. "
                + "Unverified entries are included, so totals are provisional.",
            12.5f, T.MUTED));
        addButton(note, button("download", "Export " + Fmt.pattern("MMMM", month.getTimeInMillis()) + " as CSV",
                            false,
                            () -> exportFile("text/csv",
                                "kharcha-" + new SimpleDateFormat("yyyy-MM", Locale.ROOT).format(month.getTime())
                                    + ".csv",
                                csv(entries))));
    }

    void trendCard() {
        int months = 6;
        long[] in = new long[months], out = new long[months];
        String[] labels = new String[months], full = new String[months];
        for (int i = 0; i < months; i++) {
            Calendar m = (Calendar) month.clone();
            m.add(Calendar.MONTH, i - (months - 1));
            long[] t = totals(between(monthStart(m), monthEnd(m)));
            in[i] = Math.max(0, t[0]);
            out[i] = Math.max(0, t[1]);
            labels[i] = Fmt.pattern("MMM", m.getTimeInMillis());
            full[i] = Fmt.pattern("MMMM yyyy", m.getTimeInMillis());
        }
        LinearLayout c = section(body, "6-month trend", null);
        LinearLayout legend = row();
        legendDot(legend, T.GREEN, "Income");
        legend.addView(gap(16));
        legendDot(legend, T.RED, "Spending");
        c.addView(legend);
        space(c, 6);
        Charts.Trend chart = new Charts.Trend(this, in, out, labels, T.GREEN, T.RED);
        c.addView(chart, fill());
        TextView detail = text("", 13, T.INK);
        detail.setPadding(dp(12), dp(10), dp(12), dp(10));
        detail.setBackground(round(T.SURFACE2, 14));
        Runnable show = () -> {
            int i = chart.selected;
            long net = in[i] - out[i];
            detail.setText(full[i] + "\nIn " + Fmt.money(in[i]) + "   ·   Out " + Fmt.money(out[i])
                + "   ·   " + (net >= 0 ? "Saved " : "Overspent ") + Fmt.money(Math.abs(net)));
        };
        chart.onSelect = show;
        show.run();
        space(c, 8);
        c.addView(detail, fill());
    }

    void legendDot(LinearLayout parent, int color, String label) {
        View dot = new View(this);
        dot.setBackground(round(color, 5));
        parent.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));
        parent.addView(gap(6));
        parent.addView(text(label, 12.5f, T.MUTED));
    }

    // ───────────────────────────── settings ─────────────────────────────

    void settings() {
        header("Settings", "Private · offline · no internet access", null);
        boolean access = captureEnabled(), connected = CaptureService.connected;
        Set<String> selected = sources();
        boolean autostartOff = autostart() == 0;
        boolean healthy = access && connected && !selected.isEmpty() && !autostartOff;
        LinearLayout status = card(body);
        status.setBackground(gradient(healthy ? T.HERO1 : 0xff5A3A06, healthy ? T.HERO2 : 0xffB7791F, 22));
        LinearLayout sr = row();
        sr.addView(avatar(healthy ? "check" : "alert", 0xffFFFFFF, 46));
        sr.addView(gap(14));
        LinearLayout st = col();
        st.addView(medium(healthy ? "Automatic capture is on" : "Capture needs attention", 16, 0xffFFFFFF));
        long seen = prefs.getLong("capture_last_seen", 0);
        st.addView(text(!access        ? "Notification access is off"
                : selected.isEmpty()  ? "No bank / SMS apps selected yet"
                : !connected          ? "Android hasn’t connected the listener yet"
                : autostartOff        ? "Autostart is off — capture stops if Kharcha is closed"
                                      : "Listening to " + selected.size() + " apps"
                        + (seen > 0 ? " · last alert " + Fmt.ago(seen) : ""),
            13, 0xddFFFFFF));
        sr.addView(st, weight(1));
        sr.addView(icon("right", 0xccFFFFFF, 20));
        status.addView(sr);
        tap(status, 22, () -> {
            page = healthy ? "capture" : "background";
            render();
        });

        heading(body, "Money");
        LinearLayout money = group(body);
        long totalBalance = 0;
        for (long id : accounts.keySet()) totalBalance += balance(id);
        listRow(money, "bank", 0xff3B82F6, "Accounts",
            accounts.isEmpty() ? "Add your banks, wallets & cash"
                               : accounts.size() + " accounts · " + Fmt.money(totalBalance),
            null, () -> openPage("accounts"));
        listRow(money, "tag", 0xffEC4899, "Categories",
            cats.custom().isEmpty() ? "Create your own categories"
                                    : cats.custom().size() + " custom · " + cats.choosable().size() + " total",
            null, () -> openPage("categories"));
        int rules = db.rows("SELECT merchant FROM rules").size();
        listRow(money, "sparkle", 0xffA855F7, "Merchant rules",
            rules == 0 ? "Auto-categorise repeat merchants" : rules + " rules", null,
            () -> openPage("rules"));
        long budget = prefs.getLong("budget", 0);
        listRow(money, "target", 0xffF97316, "Monthly budget",
            budget > 0 ? Fmt.money(budget) + " per month" : "Not set", null, this::budgetSheet);
        groupDividers(money, 66);

        heading(body, "Automatic capture");
        LinearLayout cap = group(body);
        listRow(cap, "phone", 0xff22C55E, "Bank, wallet & SMS apps",
            selected.isEmpty() ? "None selected" : selected.size() + " apps selected", null,
            this::pickSources);
        boolean protectedOk = KeepAliveService.enabled(this) && batteryUnrestricted() && access
            && autostart() != 0;
        listRow(cap, "shield", 0xff14B8A6, "Keep capture running",
            protectedOk ? "Protected against background kills" : "Recommended on Xiaomi / Redmi",
            protectedOk ? null : pill("Fix", T.AMBER, T.AMBER_SOFT), () -> openPage("background"));
        listRow(cap, "pulse", 0xff06B6D4, "Diagnostics", "Test the listener, see last alert", null,
            () -> openPage("capture"));
        groupDividers(cap, 66);

        heading(body, "Notifications");
        LinearLayout notif = group(body);
        Switch confirmSwitch = toggle(prefs.getBoolean("notify_capture", true));
        confirmSwitch.setOnCheckedChangeListener((v, on) -> {
            prefs.edit().putBoolean("notify_capture", on).apply();
            if (on && !notificationsAllowed())
                requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 202);
        });
        listRow(notif, "bell", 0xffEAB308, "Capture alerts", "Notify me when a transaction is recorded",
            confirmSwitch, null);
        Switch reminders = toggle(prefs.getBoolean("reminders", false));
        reminders.setOnCheckedChangeListener((v, on) -> {
            prefs.edit().putBoolean("reminders", on).apply();
            if (on && !notificationsAllowed())
                requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 201);
            ReviewReminder.schedule(this, on);
        });
        listRow(notif, "clock", 0xff6366F1, "Daily review reminder", "Once a day, if items are waiting",
            reminders, null);
        groupDividers(notif, 66);

        heading(body, "Data");
        LinearLayout data = group(body);
        listRow(data, "download", 0xff10B981, "Back up", "Save everything as a JSON file", null, () -> {
            try {
                exportFile("application/json",
                    "kharcha-backup-" + new SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(new Date())
                        + ".json",
                    db.backup());
            } catch (Exception e) {
                toast("Could not prepare backup.");
            }
        });
        listRow(data, "refresh", 0xffF59E0B, "Restore", "Replace this ledger from a backup", null,
            () -> confirm("Restore a backup?",
                "Restoring replaces every account, entry and rule. Save a backup first if you want "
                    + "to keep the current data.",
                "Choose file", true, () -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                   .setType("*/*")
                                   .addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(i, 102);
                }));
        listRow(data, "file", 0xff64748B, "Export this month (CSV)", "For spreadsheets", null,
            () -> exportFile("text/csv",
                "kharcha-" + new SimpleDateFormat("yyyy-MM", Locale.ROOT).format(month.getTime()) + ".csv",
                csv(monthly())));
        groupDividers(data, 66);

        heading(body, "About");
        LinearLayout about = group(body);
        listRow(about, "info", 0xff94A3B8, "About Kharcha", "Version " + VERSION + " · privacy & limits",
            null, () -> openPage("about"));
    }

    void openPage(String p) {
        page = p;
        render();
    }

    void pageHeader(String title, String subtitle) {
        LinearLayout r = row();
        r.setPadding(0, dp(4), 0, dp(10));
        r.addView(iconButton("back", T.INK, () -> {
            page = null;
            render();
        }));
        r.addView(gap(4));
        LinearLayout t = col();
        t.addView(bold(title, 22, T.INK));
        if (subtitle != null)
            t.addView(text(subtitle, 13, T.MUTED));
        r.addView(t, weight(1));
        body.addView(r);
    }

    void settingsPage() {
        switch (page) {
            case "accounts": accountsPage(); break;
            case "categories": categoriesPage(); break;
            case "rules": rulesPage(); break;
            case "background": backgroundPage(); break;
            case "capture": capturePage(); break;
            default: aboutPage();
        }
    }

    TextView status(boolean ok, String good, String bad) {
        return ok ? pill("check", good, T.GREEN, T.GREEN_SOFT) : pill(bad, T.AMBER, T.AMBER_SOFT);
    }

    void backgroundPage() {
        pageHeader("Keep capture running", "So alerts are recorded even after you clear the app");
        LinearLayout intro = card(body);
        intro.setBackground(round(T.PRIMARY_SOFT, 20));
        intro.addView(text("Xiaomi / Redmi (MIUI & HyperOS) stops apps when you clear them from "
                + "Recents. Kharcha now runs a small background service and restarts itself, "
                + "but MIUI also needs these settings. Do each step once.",
            13.5f, T.INK));

        boolean access = captureEnabled();
        boolean keep = KeepAliveService.enabled(this);
        boolean battery = batteryUnrestricted();
        boolean notif = notificationsAllowed();

        heading(body, "Required");
        LinearLayout g = group(body);
        listRow(g, "#1", T.PRIMARY, "Notification access",
            "Lets Kharcha read bank & SMS alerts", status(access, "On", "Turn on"),
            this::openNotificationAccess);
        Switch keepSwitch = toggle(keep);
        keepSwitch.setOnCheckedChangeListener((v, on) -> {
            prefs.edit().putBoolean("keep_alive", on).apply();
            if (on)
                KeepAliveService.start(this);
            else
                KeepAliveService.stop(this);
            render();
        });
        listRow(g, "#2", T.PRIMARY, "Background service",
            "Silent notification that keeps capture alive. You can minimise it in notification "
                + "settings.",
            keepSwitch, null);
        listRow(g, "#3", T.PRIMARY, "Battery: No restrictions",
            "Stops Android from pausing Kharcha", status(battery, "Done", "Fix"),
            this::requestBatteryExemption);
        int auto = autostart();
        listRow(g, "#4", T.PRIMARY, "Autostart (Xiaomi)",
            auto == 0 ? "OFF — MIUI blocks capture from restarting. Find Kharcha and switch it on."
                      : "Lets Android reconnect capture if Kharcha is closed",
            auto == -1 ? pill("Open", T.PRIMARY, T.PRIMARY_SOFT) : status(auto == 1, "On", "Turn on"),
            this::openAutostart);
        listRow(g, "#5", T.PRIMARY, "Lock Kharcha in Recents",
            "Open Recents, long-press the Kharcha card and tap the lock. Locked apps survive “Clear all”.",
            pill("Manual", T.MUTED, T.SURFACE2), () -> toast(
                "Open Recents (square button / swipe up & hold), long-press Kharcha, tap the lock."));
        if (Build.VERSION.SDK_INT >= 33)
            listRow(g, "#6", T.PRIMARY, "Allow notifications",
                "Needed to show the service & capture alerts", status(notif, "Allowed", "Allow"),
                () -> {
                    if (!notif)
                        requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 202);
                    else
                        openAppSettings();
                });
        groupDividers(g, 66);

        heading(body, "Status");
        LinearLayout s = group(body);
        listRow(s, "dot", CaptureService.connected ? T.GREEN : T.AMBER, "Listener",
            CaptureService.connected ? "Connected to Android" : "Not connected — tap to reconnect",
            null, this::reconnect);
        listRow(s, "dot", KeepAliveService.running ? T.GREEN : T.FAINT, "Background service",
            KeepAliveService.running ? "Running" : keep ? "Starting…" : "Off", null, null);
        listRow(s, "pulse", T.PRIMARY, "Run a test", "Read-only check of active notifications", null,
            this::probe);
        groupDividers(s, 66);
        TextView tip = text("Tip: after finishing, clear Kharcha from Recents, then send yourself a "
                + "small transfer. The ‘Capture alerts’ notification confirms it was recorded.",
            12.5f, T.MUTED);
        tip.setPadding(dp(4), dp(8), dp(4), 0);
        body.addView(tip);
    }

    void capturePage() {
        pageHeader("Diagnostics", "What the capture listener is doing");
        boolean access = captureEnabled();
        Set<String> selected = sources();
        LinearLayout g = group(body);
        listRow(g, "dot", access ? T.GREEN : T.RED, "Notification access", access ? "Granted" : "Off",
            null, this::openNotificationAccess);
        listRow(g, "dot", CaptureService.connected ? T.GREEN : T.AMBER, "Listener",
            CaptureService.connected ? "Connected" : "Waiting for Android — tap to reconnect", null,
            this::reconnect);
        String lifecycle = prefs.getString("listener_lifecycle", "");
        if (!lifecycle.isEmpty())
            listRow(g, "clock", T.PRIMARY, "Last service event",
                lifecycle + " · " + Fmt.ago(prefs.getLong("listener_lifecycle_at", 0)), null, null);
        listRow(g, "dot", KeepAliveService.running ? T.GREEN : T.FAINT, "Background service",
            KeepAliveService.running ? "Running" : "Not running", null, () -> openPage("background"));
        groupDividers(g, 66);

        String sms = android.provider.Telephony.Sms.getDefaultSmsPackage(this);
        if (sms != null && !selected.contains(sms)) {
            LinearLayout warn = card(body);
            warn.setBackground(round(T.AMBER_SOFT, 20));
            warn.addView(medium("SMS capture is off", 15, T.INK));
            warn.addView(text("Your Messages app isn’t selected, so bank SMS are ignored.", 13, T.MUTED));
            addButton(warn, button("Enable SMS capture", true, () -> {
                Set<String> updated = new HashSet<>(sources());
                updated.add(sms);
                prefs.edit().putStringSet("sources", updated).putString("hint_" + sms, "").apply();
                render();
                toast("SMS capture enabled for future notifications.");
            }));
        }

        heading(body, "Last alert");
        LinearLayout last = card(body);
        long seen = prefs.getLong("capture_last_seen", 0);
        if (seen > 0) {
            last.addView(medium(sourceLabel(prefs.getString("capture_last_source", "")) + " · "
                    + Fmt.ago(seen),
                14, T.INK));
            last.addView(text(prefs.getString("capture_last_result", ""), 13, T.MUTED));
        } else
            last.addView(text("No alert from a selected app has been seen yet.", 13, T.MUTED));
        long saved = prefs.getLong("last_capture", 0);
        last.addView(text(saved == 0 ? "No financial alert saved yet."
                                     : "Last saved transaction: " + Fmt.dateTime(saved),
            12.5f, T.MUTED));
        String err = prefs.getString("capture_error", "");
        if (!err.isEmpty())
            last.addView(text(err, 13, T.RED));

        heading(body, "Sources (" + selected.size() + ")");
        LinearLayout src = group(body);
        for (String pkg : new TreeSet<>(selected))
            listRow(src, null, 0, sourceLabel(pkg),
                "Reads as: " + (prefs.getString("hint_" + pkg, "").isEmpty()
                                    ? "SMS / detect sender" : prefs.getString("hint_" + pkg, "")),
                null, null);
        listRow(src, "plus", T.PRIMARY, "Change apps", null, null, this::pickSources);
        groupDividers(src, 14);

        heading(body, "Tools");
        LinearLayout tools = group(body);
        listRow(tools, "pulse", T.PRIMARY, "Test notification access", "Read-only. Nothing is imported.",
            null, this::probe);
        listRow(tools, "refresh", T.PRIMARY, "Reconnect listener", null, null, this::reconnect);
        listRow(tools, "settings", T.PRIMARY, "Open notification access settings", null, null,
            this::openNotificationAccess);
        listRow(tools, "clipboard", T.PRIMARY, "Paste a missed alert", null, null, this::pasteAlert);
        groupDividers(tools, 66);
        TextView info = text("Kharcha reads new notification text only — not your SMS inbox — and "
                + "can’t recover alerts that were dismissed before it was listening.",
            12.5f, T.MUTED);
        info.setPadding(dp(4), dp(8), dp(4), 0);
        body.addView(info);
    }

    void accountsPage() {
        pageHeader("Accounts", "Balances are estimates: opening balance + recorded movements");
        if (accounts.isEmpty()) {
            LinearLayout g = group(body);
            emptyState(g, "bank", "No accounts yet",
                "Add each bank account and wallet you own so alerts can be matched to them.");
        } else {
            LinearLayout g = group(body);
            for (ContentValues a : accounts.values()) {
                String inst = s(a, "institution");
                long b = balance(n(a, "id"));
                listRow(g, instIcon(inst), instColor(inst), s(a, "name"),
                    inst + (s(a, "suffix").isEmpty() ? "" : " ·· " + s(a, "suffix")),
                    medium(Fmt.money(b), 14.5f, b < 0 ? T.RED : T.INK), () -> accountEditor(a));
            }
            groupDividers(g, 66);
        }
        addButton(body, button("plus", "Add account", true, () -> accountEditor(null)));
    }

    void categoriesPage() {
        pageHeader("Categories", "Write your own and pick an icon");
        LinearLayout box = card(body);
        box.addView(medium("New category", 15, T.INK));
        space(box, 8);
        LinearLayout editor = col();
        box.addView(editor, fill());
        categoryEditor(editor, null, name -> {
            toast("Added “" + name + "”.");
            render();
        });
        List<Cats.Cat> custom = cats.custom();
        if (!custom.isEmpty()) {
            heading(body, "Yours");
            LinearLayout g = group(body);
            for (Cats.Cat c : custom) {
                int used = db.rows("SELECT id FROM entries WHERE category=?", c.name).size();
                listRow(g, c.icon, c.color, c.name, used + (used == 1 ? " entry" : " entries"), null,
                    () -> editCategory(c));
            }
            groupDividers(g, 66);
        }
        heading(body, "Built in");
        Flow flow = new Flow(this, dp(8), dp(8));
        for (Cats.Cat c : cats.choosable())
            if (!c.custom)
                flow.addView(catChip(c, false, () -> {}));
        body.addView(flow, fill());
    }

    void editCategory(Cats.Cat c) {
        Sheet sh = new Sheet("Edit category", "Renaming updates all its entries and rules.");
        LinearLayout box = col();
        sh.content.addView(box, fill());
        categoryEditor(box, c, name -> {
            sh.dismiss();
            render();
        });
        space(sh.content, 12);
        sh.content.addView(danger("Delete category", () -> confirm("Delete “" + c.name + "”?",
            "Its entries become Uncategorized and return to Review. Merchant rules for it are removed.",
            "Delete", true, () -> {
                Cats.delete(db, c.name);
                sh.dismiss();
                render();
            })), fill());
        sh.show();
    }

    void rulesPage() {
        pageHeader("Merchant rules", "Future alerts from these merchants get the category automatically");
        List<ContentValues> rules = db.rows("SELECT * FROM rules ORDER BY merchant COLLATE NOCASE");
        LinearLayout g = group(body);
        if (rules.isEmpty())
            emptyState(g, "sparkle", "No rules yet",
                "When editing a transaction, turn on “Remember for this merchant”.");
        for (ContentValues rule : rules) {
            Cats.Cat c = cats.get(s(rule, "category"));
            listRow(g, c.icon, c.color, s(rule, "merchant"), "→ " + c.name,
                icon("x", T.MUTED, 18), () -> confirm("Remove rule?",
                    "Future alerts from " + s(rule, "merchant") + " will no longer be categorised "
                        + "automatically. Existing entries keep their category.",
                    "Remove", true, () -> {
                        db.getWritableDatabase().delete(
                            "rules", "merchant=?", new String[] {s(rule, "merchant")});
                        render();
                    }));
        }
        if (!rules.isEmpty())
            groupDividers(g, 66);
    }

    void aboutPage() {
        pageHeader("About Kharcha", "Version " + VERSION);
        LinearLayout c = card(body);
        c.addView(medium("Private by design", 15, T.INK));
        c.addView(text("No internet permission, ads or analytics. Your ledger stays in Android’s "
                + "private app storage and automatic cloud backup is disabled. Backups you export "
                + "are not encrypted, so keep them somewhere safe.",
            13.5f, T.MUTED));
        LinearLayout d = card(body);
        d.addView(medium("How capture works", 15, T.INK));
        d.addView(text("Kharcha reads new notifications from the apps you choose and turns "
                + "completed transaction alerts into entries. OTPs, failed payments and promotions "
                + "are ignored. Alerts it can’t fully read land in Review. It cannot recover "
                + "notifications that Android never delivered.",
            13.5f, T.MUTED));
        LinearLayout l = card(body);
        l.addView(medium("Limits", 15, T.INK));
        l.addView(text("Bank formats start from generic English templates and Nepali numerals; "
                + "unusual wording may need manual review. Balances are estimates. Verify totals "
                + "against your bank statements. NPR · Gregorian calendar.",
            13.5f, T.MUTED));
    }

    void budgetSheet() {
        Sheet sh = new Sheet("Monthly budget", "Shown on Home with how much is left this month.");
        long b = prefs.getLong("budget", 0);
        EditText amount = field(sh.content, "Budget per month", "e.g. 40000", b > 0 ? Fmt.decimal(b) : "", MONEY);
        sh.content.addView(text("Leave empty to turn the budget off.", 12.5f, T.MUTED));
        sh.primary("Save budget", () -> {
            String v = amount.getText().toString().trim();
            long value = v.isEmpty() ? 0 : Engine.money(v);
            if (value < 0)
                throw new IllegalArgumentException("Enter a positive amount.");
            prefs.edit().putLong("budget", value).apply();
            sh.dismiss();
            render();
        });
        sh.show();
    }

    // ───────────────────────────── capture actions ─────────────────────────────

    void probe() {
        new AlertDialog.Builder(this)
            .setTitle("Notification test")
            .setMessage(CaptureService.probe(this))
            .setPositiveButton("Close", null)
            .show();
    }

    void reconnect() {
        if (!captureEnabled()) {
            toast("Turn on notification access for Kharcha first.");
            openNotificationAccess();
            return;
        }
        CaptureService.ensureConnection(this, true);
        KeepAliveService.start(this);
        toast("Reconnecting… this page refreshes when Android connects.");
    }

    void openNotificationAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Exception ex) {
            toast("Open Android Settings → Notification access.");
        }
    }

    void openAppSettings() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:" + getPackageName())));
    }

    @SuppressWarnings("BatteryLife")
    void requestBatteryExemption() {
        if (batteryUnrestricted()) {
            toast("Already unrestricted. On Xiaomi also check App info → Battery saver → No "
                + "restrictions.");
            openAppSettings();
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:" + getPackageName())));
        } catch (Exception ex) {
            openAppSettings();
        }
    }

    void openAutostart() {
        Intent[] tries = {
            new Intent().setComponent(new ComponentName("com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            new Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
            new Intent().setComponent(new ComponentName("com.miui.securitycenter",
                "com.miui.powercenter.PowerSettings"))};
        for (Intent i : tries) {
            try {
                startActivity(i);
                toast("Find Kharcha and switch Autostart on.");
                return;
            } catch (Exception ignored) {
            }
        }
        openAppSettings();
        toast("Look for Autostart / background start in app info.");
    }

    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        if (request == 201 && !granted) {
            prefs.edit().putBoolean("reminders", false).apply();
            ReviewReminder.schedule(this, false);
            toast("Reminder notifications are off. Transaction capture uses separate notification "
                + "access.");
        }
        if (granted)
            KeepAliveService.update(this);
        render();
    }

    // ───────────────────────────── account editor ─────────────────────────────

    void accountEditor(ContentValues existing) {
        ContentValues a = existing == null ? new ContentValues() : existing;
        Sheet sh = new Sheet(existing == null ? "Add account" : "Edit account",
            "Only add accounts you own.");
        LinearLayout f = sh.content;
        f.addView(fieldLabel("Institution"));
        String[] inst = {s(a, "institution").isEmpty() ? "NIC Asia" : s(a, "institution")};
        Flow flow = new Flow(this, dp(8), dp(8));
        Runnable[] build = new Runnable[1];
        build[0] = () -> {
            flow.removeAllViews();
            for (String i : INSTITUTIONS)
                flow.addView(chip(instIcon(i), i, inst[0].equals(i), () -> {
                    inst[0] = i;
                    build[0].run();
                }));
        };
        build[0].run();
        f.addView(flow, fill());
        space(f, 14);
        EditText name = field(f, "Nickname", "e.g. NIC salary account", s(a, "name"),
            TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText suffix = field(f, "Last 4 digits (bank accounts)", "1234", s(a, "suffix"),
            InputType.TYPE_CLASS_NUMBER);
        EditText opening = field(f, "Opening balance", "0",
            n(a, "opening") == 0 ? "" : Fmt.decimal(n(a, "opening")),
            MONEY | InputType.TYPE_NUMBER_FLAG_SIGNED);
        f.addView(text("Use the balance from BEFORE the first transaction you record here. If you "
                + "add older transactions later, adjust it.",
            12.5f, T.MUTED));
        if (existing != null
            && db.rows("SELECT id FROM entries WHERE account=?", "" + n(a, "id")).isEmpty()) {
            space(f, 14);
            f.addView(danger("Delete account", () -> {
                db.getWritableDatabase().delete("accounts", "id=?", new String[] {"" + n(a, "id")});
                sh.dismiss();
                render();
            }), fill());
        }
        sh.primary("Save account", () -> {
            String nick = name.getText().toString().trim(), digits = suffix.getText().toString().trim();
            if (nick.isEmpty())
                throw new IllegalArgumentException("Enter a nickname.");
            if (!digits.isEmpty() && !digits.matches("[0-9]{4}"))
                throw new IllegalArgumentException("Use exactly four ending digits, or leave blank.");
            for (ContentValues other : db.rows("SELECT * FROM accounts WHERE institution=?", inst[0]))
                if (n(other, "id") != n(a, "id") && s(other, "suffix").equals(digits)
                    && !inst[0].equals("Other") && !inst[0].equals("Cash"))
                    throw new IllegalArgumentException(
                        "That institution and account number already exist.");
            ContentValues x = new ContentValues();
            x.put("name", nick);
            x.put("institution", inst[0]);
            x.put("suffix", digits);
            String o = opening.getText().toString().trim();
            x.put("opening", o.isEmpty() ? 0 : Engine.money(o));
            if (existing == null)
                db.insert("accounts", x);
            else
                db.getWritableDatabase().update("accounts", x, "id=?", new String[] {"" + n(a, "id")});
            sh.dismiss();
            render();
        });
        sh.show();
    }

    // ───────────────────────────── sources ─────────────────────────────

    void pickSources() {
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = getPackageManager().queryIntentActivities(launcher, 0);
        TreeMap<String, String> packages = new TreeMap<>();
        for (ResolveInfo r : apps)
            if (!r.activityInfo.packageName.equals(getPackageName()))
                packages.put(r.activityInfo.packageName, r.loadLabel(getPackageManager()).toString());
        String sms = android.provider.Telephony.Sms.getDefaultSmsPackage(this);
        if (sms != null)
            packages.putIfAbsent(sms, "SMS app");
        List<String> keys = new ArrayList<>(packages.keySet());
        Set<String> saved = sources();
        // Selected and likely-financial apps first, then alphabetical.
        keys.sort((x, y) -> {
            int sx = rankSource(x, packages.get(x), saved, sms), sy = rankSource(y, packages.get(y), saved, sms);
            return sx != sy ? Integer.compare(sx, sy) : packages.get(x).compareToIgnoreCase(packages.get(y));
        });
        Set<String> chosen = new HashSet<>(saved);
        Sheet sh = new Sheet("Choose apps to read",
            "Pick only your bank, wallet and SMS apps. Kharcha ignores everything else.");
        EditText search = input("Search apps", "", TEXT);
        sh.content.addView(search, fill());
        space(sh.content, 10);
        LinearLayout list = group(sh.content);
        Runnable populate = () -> {
            list.removeAllViews();
            String q = search.getText().toString().toLowerCase(Locale.ROOT);
            for (String pkg : keys) {
                String label = packages.get(pkg);
                if (!q.isEmpty() && !label.toLowerCase(Locale.ROOT).contains(q) && !pkg.contains(q))
                    continue;
                CheckBox cb = new CheckBox(this);
                cb.setChecked(chosen.contains(pkg));
                cb.setButtonTintList(android.content.res.ColorStateList.valueOf(T.PRIMARY));
                cb.setClickable(false);
                String hint = Engine.institution(label);
                String sub = pkg.equals(sms) ? "Your SMS app — recommended"
                                             : !hint.isEmpty() ? "Looks like " + hint : pkg;
                LinearLayout r = listRow(list, null, 0, label, sub, cb, null);
                tap(r, 0, () -> {
                    if (!chosen.remove(pkg))
                        chosen.add(pkg);
                    cb.setChecked(chosen.contains(pkg));
                });
            }
            groupDividers(list, 14);
        };
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {
                populate.run();
            }
            public void afterTextChanged(Editable e) {}
        });
        populate.run();
        sh.primary("Continue", () -> {
            List<String> picked = new ArrayList<>(chosen);
            Collections.sort(picked);
            prefs.edit().putStringSet("sources", new HashSet<>(picked)).apply();
            sh.dismiss();
            mapSource(picked, packages, 0);
        });
        sh.show();
    }

    static int rankSource(String pkg, String label, Set<String> saved, String sms) {
        if (saved.contains(pkg))
            return 0;
        if (pkg.equals(sms) || !Engine.institution(label).isEmpty()
            || label.toLowerCase(Locale.ROOT).matches(".*(bank|pay|wallet|messag|sms).*"))
            return 1;
        return 2;
    }

    void mapSource(List<String> chosen, Map<String, String> labels, int index) {
        if (index >= chosen.size()) {
            render();
            return;
        }
        String pkg = chosen.get(index);
        String[] options = {"SMS / detect sender", "NIC Asia", "Machhapuchchhre", "Global IME", "eSewa", "Khalti"};
        String previous = prefs.getString("hint_" + pkg, Engine.institution(labels.get(pkg)));
        String[] sel = {options[0]};
        for (int i = 1; i < options.length; i++)
            if (options[i].equals(previous))
                sel[0] = options[i];
        Sheet sh = new Sheet(labels.get(pkg),
            "What does this app send? (" + (index + 1) + " of " + chosen.size() + ")");
        Flow flow = new Flow(this, dp(8), dp(8));
        Runnable[] build = new Runnable[1];
        build[0] = () -> {
            flow.removeAllViews();
            for (String o : options)
                flow.addView(chip(o.startsWith("SMS") ? "chat" : instIcon(o), o, sel[0].equals(o), () -> {
                    sel[0] = o;
                    build[0].run();
                }));
        };
        build[0].run();
        sh.content.addView(flow, fill());
        space(sh.content, 10);
        sh.content.addView(text("Choose “SMS / detect sender” for your Messages app so each bank is "
                + "recognised from the sender name.",
            12.5f, T.MUTED));
        sh.dialog.setCancelable(false);
        sh.primary(index + 1 < chosen.size() ? "Next" : "Done", () -> {
            prefs.edit().putString("hint_" + pkg, sel[0].startsWith("SMS") ? "" : sel[0]).apply();
            sh.dismiss();
            mapSource(chosen, labels, index + 1);
        });
        sh.show();
    }

    // ───────────────────────────── files ─────────────────────────────

    void exportFile(String mime, String name, String content) {
        exportText = content;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                       .addCategory(Intent.CATEGORY_OPENABLE)
                       .setType(mime)
                       .putExtra(Intent.EXTRA_TITLE, name);
        try {
            startActivityForResult(i, 101);
        } catch (Exception e) {
            toast("No document provider available.");
        }
    }

    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null)
            return;
        try {
            if (request == 101) {
                if (exportText.isEmpty())
                    throw new IOException("Export interrupted. Please try again.");
                try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                    if (out == null)
                        throw new IOException();
                    out.write(exportText.getBytes(StandardCharsets.UTF_8));
                }
                exportText = "";
                toast("File saved.");
            } else if (request == 102) {
                String content;
                try (InputStream in = getContentResolver().openInputStream(data.getData());
                     ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] bytes = new byte[8192];
                    int size;
                    while ((size = in.read(bytes)) != -1) {
                        out.write(bytes, 0, size);
                        if (out.size() > 20 * 1024 * 1024)
                            throw new IOException("Backup exceeds 20 MB limit.");
                    }
                    content = out.toString("UTF-8");
                }
                final String backup = content;
                confirm("Replace current ledger?",
                    "The selected backup will replace all current accounts, entries and rules. This "
                        + "cannot be undone without another backup.",
                    "Restore", true, () -> {
                        try {
                            db.restore(backup);
                            render();
                            toast("Backup restored.");
                        } catch (Exception e) {
                            toast("Restore failed; current data is unchanged. " + e.getMessage());
                        }
                    });
            }
        } catch (Exception e) {
            toast("File operation failed. " + e.getMessage());
        }
    }

    String cell(String s) {
        String safe = s;
        if (s.matches("^[=+@-].*"))
            safe = "'" + s;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    String csv(List<ContentValues> entries) {
        StringBuilder b = new StringBuilder("id,date,type,account,to_account,amount_npr,category,"
            + "merchant,note,verified,reference\r\n");
        for (ContentValues e : entries) {
            long link = n(e, "link");
            if (link > 0 && n(e, "id") != link)
                continue;
            String from = account(n(e, "account")), to = "";
            if (link > 0) {
                List<ContentValues> pair =
                    db.rows("SELECT * FROM entries WHERE link=? ORDER BY kind", "" + link);
                if (pair.size() == 2) {
                    from = account(n(pair.get(0), "account"));
                    to = account(n(pair.get(1), "account"));
                }
            }
            String[] cells = {"" + n(e, "id"),
                new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).format(new Date(n(e, "time"))),
                link > 0 ? "transfer" : s(e, "kind"), from, to, Fmt.decimal(n(e, "amount")),
                link > 0 ? "Transfer" : s(e, "category"), s(e, "merchant"), s(e, "note"),
                "" + (n(e, "verified") == 1), s(e, "ref")};
            for (int i = 0; i < cells.length; i++) {
                if (i > 0)
                    b.append(',');
                b.append(cell(cells[i]));
            }
            b.append("\r\n");
        }
        return b.toString();
    }
}
