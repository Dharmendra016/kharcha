package com.dharay.kharcha;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.regex.*;

/** Pure Java transaction interpretation: no Android, network, or floating point money. */
public final class Engine {
    public static final String[] CATEGORIES = {"Uncategorized", "Food & dining", "Groceries",
        "Transport", "Shopping", "Bills", "Health", "Education", "Entertainment", "Fees", "Salary",
        "Business", "Interest", "Gifts", "Other"};
    public static class Parsed {
        public long amount;
        public String direction, institution = "", suffix = "", reference = "", merchant = "",
                                 category = "Uncategorized", reason = "";
    }
    static String match(String text, String pattern) {
        Matcher m = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(text);
        return m.find() ? m.group(1).trim() : "";
    }
    public static String institution(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        if (t.contains("nic asia") || t.contains("nic_asia") || t.contains("nicasi")
            || t.contains("nic bank"))
            return "NIC Asia";
        if (t.contains("machhap") || t.contains("machhapu") || t.contains("machhep")
            || t.contains("mbl bank"))
            return "Machhapuchchhre";
        if (t.contains("global ime") || t.contains("globalime") || t.contains("global smart"))
            return "Global IME";
        if (t.contains("esewa"))
            return "eSewa";
        if (t.contains("khalti"))
            return "Khalti";
        return "";
    }
    // Unknown SMS senders must not be discarded or mistaken for a wallet named as recipient.
    public static String captureHint(String configured, String title) {
        String hint = institution(configured);
        if (hint.isEmpty())
            hint = institution(title);
        return hint.isEmpty() ? "Unknown source" : hint;
    }
    public static boolean financialAlert(String text) {
        return Pattern.compile("(?i)(?:\\b(?:NPR|NRs|Rs)\\.?|रु\\.?)").matcher(text).find()
            && Pattern
                   .compile("(?iu)\\b(?:debit(?:ed)?|credit(?:ed)?|paid|payment|received|sent|"
                            + "withdrawn|deposited|refund(?:ed)?|reversed|purchase|spent|"
                            + "transferred)\\b|जम्मा|भुक्तानी")
                   .matcher(text)
                   .find();
    }
    public static boolean captureEligible(String text, String hint) {
        return !ignored(text)
            && (financialAlert(text)
                || (!institution(hint).isEmpty()
                    && Pattern.compile("(?i)\\b(?:NPR|NRs|Rs)\\.?").matcher(text).find()));
    }
    public static long money(String input) {
        String normalized = input.trim().replace(",", "");
        for (int i = 0; i < 10; i++)
            normalized = normalized.replace((char) ('\u0966' + i), (char) ('0' + i));
        return new BigDecimal(normalized)
            .setScale(2, RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .longValueExact();
    }
    public static boolean ignored(String text) {
        return Pattern
                   .compile("(?i)\\b(otp|verification code|one.time password|verification "
                       + "pin|failed|declined|unsuccessful|pending|request to pay|payment "
                       + "request|earn cashback|up to|limited time|offer ends)\\b")
                   .matcher(text)
                   .find()
            || Pattern.compile("(?i)\\b(get|win|earn)\\b.*\\b(cashback|reward|bonus)\\b")
                   .matcher(text)
                   .find();
    }
    public static Parsed parse(String original, String sourceHint) {
        if (ignored(original))
            return null;
        String t = original;
        for (int i = 0; i < 10; i++) t = t.replace((char) ('\u0966' + i), (char) ('0' + i));
        if (Pattern.compile("(?i)\\b(otp|verification code|one.time password|verification pin)\\b")
                .matcher(t)
                .find())
            return null;
        if (Pattern
                .compile("(?i)\\b(failed|declined|unsuccessful|pending|request to pay|payment "
                    + "request)\\b")
                .matcher(t)
                .find())
            return null;
        String debit = "(?i)\\b(debited|debit|paid|payment "
            + "of|sent|withdrawn|purchase|spent|transferred to)\\b";
        String credit = "(?i)\\b(credited|credit|received|deposited|refund(?:ed)?|reversed)\\b";
        boolean d = Pattern.compile(debit).matcher(t).find(),
                c = Pattern.compile(credit).matcher(t).find();
        if (!d && !c)
            return null;
        // Discard balance tail before amount extraction; never mistake a remaining balance for
        // payment.
        String body = t.split("(?i)(?:available|avl|remaining|closing|current)\\s*(?:bal(?:ance)?"
                + "\\.?)?\\s*[:=]?|\\bbalance\\s*[:=]",
            2)[0];
        String amount = match(
            body, "(?:NPR|NRs\\.?|Rs\\.?)\\s*[:.]?\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)(?![0-9.])");
        if (amount.isEmpty())
            amount = match(body, "([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(?:NPR|NRs|Rs)\\b");
        if (amount.isEmpty())
            return null;
        Parsed p = new Parsed();
        try {
            p.amount = money(amount);
            if (p.amount <= 0)
                return null;
        } catch (Exception e) {
            return null;
        }
        // Ambiguous debit/credit wording is never silently classified.
        p.direction = c && !d ? "income" : "expense";
        p.reason = d && c ? "Both debit and credit wording: check direction"
                          : "Confirm purpose and category";
        if (Pattern.compile("(?i)\\b(refund(?:ed)?|reversed)\\b").matcher(t).find()
            || (t.toLowerCase(Locale.ROOT).contains("cashback") && c && !d)) {
            p.direction = "refund";
            p.reason = "Confirm refund category and original purchase";
        }
        p.institution = institution(sourceHint);
        if (p.institution.isEmpty() && !sourceHint.equals("Unknown source"))
            p.institution = institution(t);
        p.suffix = match(t,
            "(?:a/"
                + "c|acct|account)(?:\\s*(?:no\\.?|ending|number))?\\s*[:#.-]?\\s*[xX*]*([0-9]{3,"
                  + "20})");
        if (p.suffix.length() > 4)
            p.suffix = p.suffix.substring(p.suffix.length() - 4);
        p.reference = match(t,
            "(?:txn\\s*(?:id|ref)|transaction\\s*(?:id|reference)|ref(?:erence)?(?:\\s*(?:no|id))?)"
                + "\\s*[:#.-]?\\s*([A-Za-z0-9][A-Za-z0-9_-]{3,})");
        p.merchant = match(t,
            "(?:\\bto|\\bat|\\bfrom)\\s+([A-Za-z][A-Za-z0-9 "
                + "&._-]{1,55}?)(?=\\s+(?:on|via|ref|using|with|a/c|account|txn)\\b|[,.!;\\n]|$)");
        // "debited from your a/c" names the owner, not a merchant.
        if (p.merchant.matches("(?i)(?:your|you|my|our|self|own)(?:\\s.*)?"))
            p.merchant = "";
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.contains("salary"))
            p.category = "Salary";
        else if (lower.contains("electricity") || lower.contains("internet")
            || lower.contains("water bill"))
            p.category = "Bills";
        else if (lower.contains("restaurant") || lower.contains("cafe"))
            p.category = "Food & dining";
        else if (lower.contains("grocery") || lower.contains("supermarket"))
            p.category = "Groceries";
        else if (lower.contains("taxi") || lower.contains("petrol"))
            p.category = "Transport";
        if (lower.contains("transfer") || lower.contains("load") || lower.contains("topup")
            || lower.contains("top-up") || lower.contains("withdraw"))
            p.reason += "; Possible transfer or cash withdrawal: review";
        return p;
    }
    public static boolean strongDuplicate(long a, String directionA, long accountA, String refA,
        long b, String directionB, long accountB, String refB) {
        return a == b && directionA.equals(directionB) && accountA > 0 && accountA == accountB
            && !refA.isEmpty() && refA.equalsIgnoreCase(refB);
    }
    public static boolean transferCandidate(long amountA, String directionA, long accountA,
        long timeA, long amountB, String directionB, long accountB, long timeB) {
        return amountA == amountB && accountA > 0 && accountB > 0 && accountA != accountB
            && Math.abs(timeA - timeB) <= 30 * 60 * 1000L
            && ((directionA.equals("expense") && directionB.equals("income"))
                || (directionA.equals("income") && directionB.equals("expense")));
    }
}
