import java.util.List;

// loads the real btc-usd book from coinbase into matchbook and sends a market buy into it
public class LiveDemo {
    public static void main(String[] args) throws Exception {
        String json = MarketData.fetchBook("BTC-USD");

        // bids get ids starting at 1, asks starting at 1001 so they don't clash
        List<Order> bids = MarketData.parseSide(json, "bids", Side.BUY, 1);
        List<Order> asks = MarketData.parseSide(json, "asks", Side.SELL, 1001);

        OrderBook book = new OrderBook();
        for (Order o : bids) book.addLimit(o);
        for (Order o : asks) book.addLimit(o);

        System.out.println("loaded " + bids.size() + " bid levels and " + asks.size() + " ask levels");
        System.out.println("best bid $" + dollars(book.bestBid()) + " | best ask $" + dollars(book.bestAsk()));
        System.out.println("spread $" + dollars(book.bestAsk() - book.bestBid()));

        // market buy 2 btc, should walk up a few ask levels
        long size = 2 * 100_000_000L;
        System.out.println("\nmarket buy 2 BTC:");
        long cost = 0;
        for (Trade t : book.addMarket(new Order(9999, Side.BUY, 0, size))) {
            System.out.println("  " + btc(t.qty()) + " BTC @ $" + dollars(t.price()));
            cost += t.price() * t.qty() / 100_000_000L; // cents for this fill
        }
        System.out.println("total cost $" + dollars(cost));
        System.out.println("best ask after: $" + dollars(book.bestAsk()));
    }

    // cents to a dollar string
    static String dollars(long cents) {
        return String.format("%,.2f", cents / 100.0);
    }

    // sats to a btc string
    static String btc(long sats) {
        return String.format("%.8f", sats / 100_000_000.0);
    }
}