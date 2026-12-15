import java.util.*;

public class OrderBook {
    // bids sorted high to low, asks low to high, each price has a queue (oldest first)
    private final TreeMap<Long, ArrayDeque<Order>> bids = new TreeMap<>(Comparator.reverseOrder());
    private final TreeMap<Long, ArrayDeque<Order>> asks = new TreeMap<>();

    // add a limit order, match what we can, rest the leftover
    public List<Trade> addLimit(Order o) {
        List<Trade> trades = new ArrayList<>();
        TreeMap<Long, ArrayDeque<Order>> other = (o.side == Side.BUY) ? asks : bids;

        while (o.qty > 0 && !other.isEmpty()) {
            long best = other.firstKey();
            // stop if the best price on the other side doesnt cross ours
            boolean crosses = (o.side == Side.BUY) ? best <= o.price : best >= o.price;
            if (!crosses) break;

            ArrayDeque<Order> level = other.get(best);
            Order resting = level.peekFirst();
            long fill = Math.min(o.qty, resting.qty);

            // trade happens at the resting order's price
            long buyId = (o.side == Side.BUY) ? o.id : resting.id;
            long sellId = (o.side == Side.BUY) ? resting.id : o.id;
            trades.add(new Trade(buyId, sellId, best, fill));

            o.qty -= fill;
            resting.qty -= fill;
            if (resting.qty == 0) level.pollFirst();
            if (level.isEmpty()) other.remove(best);
        }

        // whatever didnt fill sits in the book
        if (o.qty > 0) {
            TreeMap<Long, ArrayDeque<Order>> mine = (o.side == Side.BUY) ? bids : asks;
            mine.computeIfAbsent(o.price, p -> new ArrayDeque<>()).addLast(o);
        }
        return trades;
    }

    // quick view of the top of the book
    public String top() {
        String bid = bids.isEmpty() ? "-" : bids.firstKey().toString();
        String ask = asks.isEmpty() ? "-" : asks.firstKey().toString();
        return "best bid " + bid + " | best ask " + ask;
    }
}
