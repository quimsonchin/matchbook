import java.util.*;

public class OrderBook {
    // bids sorted high to low and asks low to high, so the best bid/ask is always first
    // each price level is a queue so it's price-time priority
    private final TreeMap<Long, ArrayDeque<Order>> bids = new TreeMap<>(Comparator.reverseOrder());
    private final TreeMap<Long, ArrayDeque<Order>> asks = new TreeMap<>();
    // resting orders by id so cancels don't have to search the whole book
    private final Map<Long, Order> live = new HashMap<>();

    public List<Trade> addLimit(Order o) {
        List<Trade> trades = match(o, false);
        // anything not filled rests on the book at its limit price
        if (o.qty > 0) {
            sideOf(o.side).computeIfAbsent(o.price, p -> new ArrayDeque<>()).addLast(o);
            live.put(o.id, o);
        }
        return trades;
    }

    // market orders take liquidity at any price and never rest, unfilled qty just drops
    public List<Trade> addMarket(Order o) {
        return match(o, true);
    }

    public boolean cancel(long id) {
        Order o = live.remove(id);
        if (o == null) return false; // already filled or never existed

        TreeMap<Long, ArrayDeque<Order>> book = sideOf(o.side);
        ArrayDeque<Order> level = book.get(o.price);
        level.remove(o);
        // clean up the price level if nothing's left on it
        if (level.isEmpty()) book.remove(o.price);
        return true;
    }

    // what-if: same walk as match() but read-only, the book doesn't change
    // limit = null means a market order, otherwise stop once the price doesn't cross
    public List<Trade> quote(Side side, long qty, Long limit) {
        List<Trade> fills = new ArrayList<>();
        TreeMap<Long, ArrayDeque<Order>> other = (side == Side.BUY) ? asks : bids;
        long left = qty;

        for (Map.Entry<Long, ArrayDeque<Order>> level : other.entrySet()) {
            long price = level.getKey();
            if (limit != null) {
                boolean crosses = (side == Side.BUY) ? price <= limit : price >= limit;
                if (!crosses) break;
            }
            // oldest first at each level, same as real matching
            for (Order resting : level.getValue()) {
                long fill = Math.min(left, resting.qty);
                // id 0 = "you", since this order isn't real
                fills.add((side == Side.BUY) ? new Trade(0, resting.id, price, fill)
                                             : new Trade(resting.id, 0, price, fill));
                left -= fill;
                if (left == 0) return fills;
            }
        }
        return fills; // ran out of liquidity (or limit stopped it) before filling everything
    }

    // top n price levels on one side, as {price, total qty at that price}
    public List<long[]> depth(Side side, int n) {
        List<long[]> levels = new ArrayList<>();
        for (Map.Entry<Long, ArrayDeque<Order>> level : sideOf(side).entrySet()) {
            if (levels.size() == n) break;
            long total = 0;
            for (Order o : level.getValue()) total += o.qty;
            levels.add(new long[] { level.getKey(), total });
        }
        return levels;
    }

    private List<Trade> match(Order o, boolean market) {
        List<Trade> trades = new ArrayList<>();
        // a buy hits the asks, a sell hits the bids
        TreeMap<Long, ArrayDeque<Order>> other = (o.side == Side.BUY) ? asks : bids;

        while (o.qty > 0 && !other.isEmpty()) {
            long best = other.firstKey();
            // limit only trades if it crosses the spread, market always does
            boolean crosses = market || ((o.side == Side.BUY) ? best <= o.price : best >= o.price);
            if (!crosses) break;

            ArrayDeque<Order> level = other.get(best);
            Order resting = level.peekFirst(); // oldest order at the best price
            long fill = Math.min(o.qty, resting.qty); // could be a partial fill

            // fills at the resting order's price, not the incoming one
            long buyId = (o.side == Side.BUY) ? o.id : resting.id;
            long sellId = (o.side == Side.BUY) ? resting.id : o.id;
            trades.add(new Trade(buyId, sellId, best, fill));

            o.qty -= fill;
            resting.qty -= fill;
            if (resting.qty == 0) {
                level.pollFirst();
                live.remove(resting.id); // fully filled, can't cancel it anymore
            }
            // level's empty, move on to the next price
            if (level.isEmpty()) other.remove(best);
        }
        return trades;
    }

    private TreeMap<Long, ArrayDeque<Order>> sideOf(Side s) {
        return (s == Side.BUY) ? bids : asks;
    }

    // best bid/ask as numbers, null if that side is empty (mostly for tests)
    public Long bestBid() {
        return bids.isEmpty() ? null : bids.firstKey();
    }

    public Long bestAsk() {
        return asks.isEmpty() ? null : asks.firstKey();
    }

    // top of book, just the best bid and best ask
    public String top() {
        String bid = bids.isEmpty() ? "-" : bids.firstKey().toString();
        String ask = asks.isEmpty() ? "-" : asks.firstKey().toString();
        return "best bid " + bid + " | best ask " + ask;
    }
}