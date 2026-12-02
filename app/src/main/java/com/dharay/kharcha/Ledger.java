package com.dharay.kharcha;

/** Report arithmetic shared by the UI and host regression tests. Values are paisa. */
public final class Ledger {
    public static long balanceMovement(String kind, long amount) {
        return kind.equals("expense") ? -amount : amount;
    }
    public static long income(String kind, long amount, boolean transfer, boolean duplicate) {
        return !transfer && !duplicate && kind.equals("income") ? amount : 0;
    }
    public static long spending(String kind, long amount, boolean transfer, boolean duplicate) {
        if (transfer || duplicate)
            return 0;
        return kind.equals("expense") ? amount : kind.equals("refund") ? -amount : 0;
    }
}
