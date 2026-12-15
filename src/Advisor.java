import java.util.List;

// compares ways to place an order using the live book, no price predictions
public class Advisor {
    static final long SATS = 100_000_000L;
    static final double BUDGET_BPS = 0.5; // how much slippage we're ok with (1 bp = 0.01%)

    public static String advise(OrderBook book, Side side, long size) {
        boolean buy = side == Side.BUY;
        Long bid = book.bestBid(), ask = book.bestAsk();
        if (bid == null || ask == null) return "  book is empty on one side, try refresh";
        long best = buy ? ask : bid;      // price we'd hit right now
        long passive = buy ? bid : ask;   // price we'd join if we wait

        // 1. market order right now
        List<Trade> fills = book.quote(side, size, null);
        long filled = 0;
        double notional = 0;
        for (Trade t : fills) {
            filled += t.qty();
            notional += (double) t.price() * t.qty();
        }
        if (filled == 0) return "  nothing on the book to trade against";
        double avg = notional / filled; // in cents
        double slipPerBtc = buy ? avg - best : best - avg;
        double slipBps = slipPerBtc / best * 10_000;
        double slipTotal = slipPerBtc * filled / SATS;

        // 2. biggest size we can do before slippage goes over budget
        long maxOk = maxWithinBudget(book, side, best);

        // 3. book health, top 5 levels on the side we hit vs the other side
        long hitSide = topQty(book, buy ? Side.SELL : Side.BUY, 5);
        long otherSide = topQty(book, side, 5);

        // labels spelled out so nobody (human or ai) mixes them up
        StringBuilder out = new StringBuilder();
        out.append(String.format("  market order now: avg fill price $%s (best %s $%s) | slippage $%s (%.2f bp)%n",
                dollars(avg), buy ? "ask" : "bid", dollars(best), dollars(slipTotal), slipBps));
        if (filled < size) out.append("  only " + btc(filled) + " BTC available on the book\n");
        out.append("  passive limit order: " + (buy ? "buy" : "sell") + " @ $" + dollars(passive)
                + " (best " + (buy ? "bid" : "ask") + "), no slippage but may not fill\n");
        out.append(String.format("  max size with slippage under %.1f bp: %s BTC (your order: %s BTC)%n",
                BUDGET_BPS, btc(maxOk), btc(size)));
        out.append(String.format("  book: spread $%s, top 5 %s levels hold %s BTC vs %s BTC on the %s%n",
                dollars(ask - bid), buy ? "ask" : "bid", btc(hitSide), btc(otherSide), buy ? "bids" : "asks"));

        // simple rules for the recommendation
        String rec;
        if (filled < size) {
            rec = "the book can't fill this size right now, trade less or use a limit order";
        } else if (slipBps <= BUDGET_BPS) {
            rec = "slippage is under the budget, a market order is fine right now";
        } else if (maxOk > 0) {
            rec = String.format("slippage is %.2f bp (over budget), %s %s BTC now and work the rest with a limit order, or wait for the %s to refill",
                    slipBps, buy ? "buy" : "sell", btc(maxOk), buy ? "asks" : "bids");
        } else {
            rec = "even small sizes cost more than the budget, use a limit order";
        }
        out.append("  recommendation: " + rec);
        if (hitSide < otherSide / 2) {
            out.append("\n  note: the side you're trading into is a lot thinner than the other side");
        }
        return out.toString();
    }

    // walk a big quote and stop once the average price goes past the budget
    static long maxWithinBudget(OrderBook book, Side side, long best) {
        boolean buy = side == Side.BUY;
        double limitAvg = buy ? best * (1 + BUDGET_BPS / 10_000) : best * (1 - BUDGET_BPS / 10_000);
        long qty = 0;
        double notional = 0;
        for (Trade t : book.quote(side, 1000 * SATS, null)) {
            double newNotional = notional + (double) t.price() * t.qty();
            long newQty = qty + t.qty();
            double avg = newNotional / newQty;
            if (buy ? avg > limitAvg : avg < limitAvg) {
                // only part of this order fits, solve for how much keeps the avg right at the limit
                double x = (limitAvg * qty - notional) / (t.price() - limitAvg);
                return qty + (long) Math.max(0, x);
            }
            qty = newQty;
            notional = newNotional;
        }
        return qty;
    }

    // total size sitting in the top n levels on one side
    static long topQty(OrderBook book, Side side, int n) {
        long total = 0;
        for (long[] level : book.depth(side, n)) total += level[1];
        return total;
    }

    static String dollars(double cents) {
        return String.format("%,.2f", cents / 100.0);
    }

    static String btc(long sats) {
        return String.format("%.8f", sats / (double) SATS);
    }
}