package com.dharay.kharcha;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;

/** Money and date formatting. Money uses Nepali (lakh/crore) digit grouping. */
final class Fmt {
    /** Rs 1,23,456.50 — decimals shown only when non-zero. */
    static String money(long paisa) {
        return "Rs " + plain(paisa);
    }

    static String plain(long paisa) {
        boolean neg = paisa < 0;
        long abs = Math.abs(paisa);
        long whole = abs / 100, frac = abs % 100;
        String digits = Long.toString(whole);
        StringBuilder out = new StringBuilder();
        int len = digits.length();
        if (len <= 3)
            out.append(digits);
        else {
            String head = digits.substring(0, len - 3), tail = digits.substring(len - 3);
            StringBuilder h = new StringBuilder();
            int i = head.length();
            while (i > 2) {
                h.insert(0, "," + head.substring(i - 2, i));
                i -= 2;
            }
            h.insert(0, head.substring(0, i));
            out.append(h).append(',').append(tail);
        }
        if (frac != 0)
            out.append('.').append(frac < 10 ? "0" : "").append(frac);
        return (neg ? "−" : "") + out;
    }

    /** Compact axis label: 950, 12.5K, 3.2L, 1.1Cr. */
    static String compact(long paisa) {
        double r = Math.abs(paisa) / 100.0;
        String sign = paisa < 0 ? "−" : "";
        if (r < 1000)
            return sign + (long) Math.round(r);
        if (r < 100000)
            return sign + trim(r / 1000) + "K";
        if (r < 10000000)
            return sign + trim(r / 100000) + "L";
        return sign + trim(r / 10000000) + "Cr";
    }

    private static String trim(double v) {
        String s = v >= 100 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    static String decimal(long paisa) {
        return BigDecimal.valueOf(paisa, 2).toPlainString();
    }

    static String pattern(String p, long time) {
        return new SimpleDateFormat(p, Locale.ENGLISH).format(new Date(time));
    }

    static String dateTime(long time) {
        return pattern("d MMM yyyy, h:mm a", time);
    }

    static String time(long time) {
        return pattern("h:mm a", time);
    }

    static long dayStart(long time) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static String dayLabel(long time) {
        long today = dayStart(System.currentTimeMillis()), day = dayStart(time);
        if (day == today)
            return "Today";
        if (today - day <= 26 * 3600000L && today > day)
            return "Yesterday";
        Calendar now = Calendar.getInstance(), then = Calendar.getInstance();
        then.setTimeInMillis(time);
        return pattern(now.get(Calendar.YEAR) == then.get(Calendar.YEAR) ? "EEE, d MMM"
                                                                        : "EEE, d MMM yyyy",
            time);
    }

    static String ago(long time) {
        long d = System.currentTimeMillis() - time;
        if (d < 60000)
            return "just now";
        if (d < 3600000)
            return (d / 60000) + " min ago";
        if (d < 86400000)
            return (d / 3600000) + " h ago";
        if (d < 7 * 86400000L)
            return (d / 86400000) + " d ago";
        return pattern("d MMM", time);
    }

    private Fmt() {}
}
