package com.dharay.kharcha;

public final class EngineTest {
    static int checks = 0;
    static void ok(boolean condition, String msg) {
        checks++;
        if (!condition)
            throw new AssertionError(msg);
    }
    static Engine.Parsed parse(String s, String bank) {
        Engine.Parsed p = Engine.parse(s, bank);
        ok(p != null, "Parses: " + s);
        return p;
    }
    public static void main(String[] args) {
        Engine.Parsed p =
            parse("NIC ASIA: Your a/c XX1234 debited by NPR 1,250.50 at ABC Restaurant on "
                    + "2026-11-25. Ref: TXN12345. Available balance NPR 9,000.00",
                "NIC Asia");
        ok(p.amount == 125050, "Payment amount, not balance");
        ok(p.suffix.equals("1234"), "Account suffix");
        ok(p.reference.equals("TXN12345"), "Reference");
        ok(p.direction.equals("expense"), "Debit direction");
        ok(p.category.equals("Food & dining"), "Restaurant category");
        ok(p.merchant.equals("ABC Restaurant"), "Merchant extraction");
        ok(parse("Rs 1,700 debited from your a/c XX4321 on 30 Nov", "Machhapuchchhre")
                .merchant.isEmpty(),
            "Owner pronoun is not a merchant");
        ok(parse("NPR 300 paid to The Coffee House via eSewa", "eSewa").merchant.equals(
               "The Coffee House"),
            "Merchant starting with 'The' kept");
        p = parse("Account 123456789 credited NPR 50,000.00 from ACME on 25 Nov. Ref SAL00001",
            "Global IME");
        ok(p.amount == 5000000, "Credit amount");
        ok(p.direction.equals("income"), "Credit direction");
        ok(p.suffix.equals("6789"), "Last four account digits");
        ok(p.merchant.equals("ACME"), "Income source");
        p = parse("Rs. ५००.५० paid to Grocery Store via eSewa", "eSewa");
        ok(p.amount == 50050, "Nepali numerals");
        ok(p.institution.equals("eSewa"), "Wallet identity");
        p = parse("You received 500 NPR from Hari on 25 Nov", "Khalti");
        ok(p.amount == 50000, "Suffix currency");
        p = parse("Refunded NPR 125.00 from Shop", "Khalti");
        ok(p.direction.equals("refund"), "Refund is not income");
        p = parse("Cashback Rs. 20 received", "eSewa");
        ok(p.direction.equals("refund"), "Cashback reduces spending");
        p = parse("NPR 500 debited; credit adjustment applied", "NIC Asia");
        ok(p.reason.startsWith("Both"), "Ambiguous direction flagged");
        p = parse("Transferred to eSewa NPR 5,000.00", "NIC Asia");
        ok(p.institution.equals("NIC Asia"), "Source bank takes precedence over destination");
        ok(p.reason.contains("Possible transfer"), "Transfer hint flagged");
        ok(Engine.parse("Your OTP is 123456 for payment of NPR 500", "NIC Asia") == null,
            "Never parse OTP");
        ok(Engine.parse("Verification code 424242 for Rs 500 paid", "Khalti") == null,
            "Never parse verification code");
        ok(Engine.parse("Payment of NPR 500 failed", "eSewa") == null, "Failed payment");
        ok(Engine.parse("NPR 500 payment pending", "Khalti") == null, "Pending payment");
        ok(Engine.parse("Payment request NPR 500 received", "Khalti") == null,
            "Payment request is not money received");
        ok(Engine.parse("Available balance NPR 500", "NIC Asia") == null, "Balance-only alert");
        ok(Engine.parse("Your card was debited. Available balance NPR 500", "NIC Asia") == null,
            "Missing transaction amount does not use balance");
        ok(Engine.parse("Get Rs 100 cashback when you shop!", "eSewa") == null,
            "Marketing cashback must not be captured");
        ok(Engine.parse("Rs 100 cashback on groceries this weekend", "eSewa") == null,
            "Cashback offer without receipt ignored");
        p = parse("Paid NPR 500 with cashback offer", "eSewa");
        ok(p.direction.equals("expense"), "Cashback mention does not turn purchase into refund");
        ok(Engine.parse("Paid NPR 0", "eSewa") == null, "Zero rejected");
        ok(Engine.money("1,200.05") == 120005, "Exact paisa arithmetic");
        try {
            Engine.money("1.001");
            throw new AssertionError("Fractional paisa must fail");
        } catch (ArithmeticException expected) {
            checks++;
        }
        ok(Engine.strongDuplicate(50000, "expense", 1, "ABC123", 50000, "expense", 1, "abc123"),
            "Reference duplicate across sources");
        ok(!Engine.strongDuplicate(50000, "expense", 1, "", 50000, "expense", 1, ""),
            "Same amount alone never merges");
        ok(!Engine.strongDuplicate(50000, "expense", 1, "REF1", 50000, "expense", 1, "REF2"),
            "Two purchases remain separate");
        ok(!Engine.strongDuplicate(50000, "expense", 1, "REF1", 50000, "income", 2, "REF1"),
            "Transfer sides are not duplicates");
        ok(!Engine.strongDuplicate(50000, "expense", 0, "REF1", 50000, "expense", 0, "REF1"),
            "Unknown account cannot strongly deduplicate");
        ok(Engine.transferCandidate(50000, "expense", 1, 100000, 50000, "income", 2, 120000),
            "Opposite owned accounts candidate");
        ok(!Engine.transferCandidate(50000, "expense", 1, 100000, 50000, "income", 1, 120000),
            "Same account is not internal transfer");
        ok(!Engine.transferCandidate(50000, "expense", 1, 100000, 50000, "income", 0, 120000),
            "Unknown ownership not transfer");
        ok(!Engine.transferCandidate(50000, "expense", 1, 100000, 49000, "income", 2, 120000),
            "Fee difference must not be silently swallowed");
        ok(!Engine.transferCandidate(50000, "expense", 1, 100000, 50000, "income", 2, 2000000),
            "Outside transfer window");
        ok(!Engine.transferCandidate(50000, "expense", 1, 100000, 50000, "refund", 2, 120000),
            "Refund not matched as transfer");
        ok(Ledger.income("income", 500000, true, false) == 0,
            "Transfer credit excluded from income");
        ok(Ledger.spending("expense", 500000, true, false) == 0,
            "Transfer debit excluded from spending");
        ok(Ledger.balanceMovement("expense", 500000) + Ledger.balanceMovement("income", 500000)
                == 0,
            "Transfer preserves total funds");
        ok(Ledger.spending("expense", 1000, false, false) == 1000, "Fee counts as expense");
        ok(Ledger.spending("expense", 1000, false, true) == 0, "Duplicate excluded");
        ok(Ledger.spending("refund", 20000, false, false) == -20000, "Refund reduces expense");
        ok(Ledger.income("refund", 20000, false, false) == 0, "Refund not income");
        ok(Ledger.income("borrowed", 20000, false, false) == 0, "Loan not earned income");
        ok(Ledger.balanceMovement("borrowed", 20000) == 20000, "Loan affects account balance");
        ok(Ledger.income("income", 500000, false, false)
                    - Ledger.spending("expense", 100000, false, false)
                == 400000,
            "Net cashflow");
        String unknownHint = Engine.captureHint("", "BANK-ALERT");
        ok(unknownHint.equals("Unknown source"), "Unknown SMS title does not block capture");
        ok(Engine.captureEligible("BANK-ALERT\nYour account was debited by Rs 500", unknownHint),
            "Plain Rs debit from unrecognized sender eligible");
        ok(Engine.captureEligible("Account credited NPR 1,000.00", unknownHint),
            "Unknown sender credit eligible");
        p = parse("Your account debited Rs 500 to eSewa", unknownHint);
        ok(p.institution.isEmpty(), "Recipient wallet never mistaken for unknown issuing bank");
        ok(p.amount == 50000, "Unknown source still records correct amount");
        ok(Engine.captureHint("NIC Asia", "Transaction alert").equals("NIC Asia"),
            "Configured bank used with generic title");
        ok(Engine.captureHint("", "NICASIA").equals("NIC Asia"),
            "Recognized SMS sender still resolved");
        ok(!Engine.captureEligible("Alice\nHey, are you coming?", unknownHint),
            "Unrelated messages are not retained");
        ok(!Engine.captureEligible("OTP 123456 for Rs 500 debit", unknownHint),
            "OTP remains excluded for unknown sender");
        ok(!Engine.captureEligible("Payment of Rs 500 failed", unknownHint),
            "Failed payment remains excluded");
        ok(!Engine.captureEligible("Get Rs 100 cashback", unknownHint),
            "Promotion remains excluded");
        ok(Engine.captureEligible("Payment completed for Rs 500", unknownHint),
            "Unparsed financial format retained for review");
        ok(Engine.parse("Payment completed for Rs 500", unknownHint) == null,
            "Uncertain direction not invented for retained alert");
        System.out.println("PASS: " + checks + " regression checks");
    }
}
