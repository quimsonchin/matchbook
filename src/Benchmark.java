import java.util.Random;

public class Benchmark {
    static final int N = 1_000_000;

    public static void main(String[] args) {
        // warm up first so the JIT compiles the hot code before we time anything
        run(200_000, 1, false);
        // the real run
        run(N, 42, true);
    }

    static void run(int n, long seed, boolean print) {
        Random rng = new Random(seed); // fixed seed so every run gets the same orders

        // build all the orders up front so random numbers aren't part of the timing
        int[] type = new int[n]; // 0 = limit, 1 = market, 2 = cancel
        Side[] side = new Side[n];
        long[] price = new long[n];
        long[] qty = new long[n];
        long[] cancelId = new long[n];
        for (int i = 0; i < n; i++) {
            int r = rng.nextInt(100);
            type[i] = (r < 80) ? 0 : (r < 90) ? 1 : 2; // 80% limit, 10% market, 10% cancel
            side[i] = rng.nextBoolean() ? Side.BUY : Side.SELL;
            price[i] = 10000 + rng.nextInt(101) - 50; // within 50 cents of $100 so stuff crosses
            qty[i] = 1 + rng.nextInt(100);
            cancelId[i] = (i == 0) ? 0 : 1 + rng.nextInt(i); // cancel some earlier order
        }

        OrderBook book = new OrderBook();
        long trades = 0;

        // only this loop gets timed
        long start = System.nanoTime();
        for (int i = 0; i < n; i++) {
            long id = i + 1;
            if (type[i] == 0) {
                trades += book.addLimit(new Order(id, side[i], price[i], qty[i])).size();
            } else if (type[i] == 1) {
                trades += book.addMarket(new Order(id, side[i], 0, qty[i])).size();
            } else {
                book.cancel(cancelId[i]); // might already be filled, that's fine
            }
        }
        long elapsed = System.nanoTime() - start;

        if (!print) return;
        double secs = elapsed / 1e9;
        System.out.printf("orders:        %,d%n", n);
        System.out.printf("trades:        %,d%n", trades);
        System.out.printf("time:          %.1f ms%n", elapsed / 1e6);
        System.out.printf("throughput:    %,.0f orders/sec%n", n / secs);
        System.out.printf("avg per order: %.0f ns%n", (double) elapsed / n);
    }
}