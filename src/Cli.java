import java.util.*;

// interactive search over the live coinbase book, nothing here changes the book
public class Cli {
    static final long SATS = 100_000_000L; // 1 btc in sats
    static OrderBook book;

    public static void main(String[] args) {
        refresh();
        System.out.println("type help for commands");
        Scanner in = new Scanner(System.in);

        while (true) {
            System.out.print("\nmatchbook> ");
            if (!in.hasNextLine()) break;
            String line = in.nextLine().trim().toLowerCase();
            String[] p = line.split("\\s+");
            try {
                switch (p[0]) {
                    case "refresh" -> refresh();
                    case "depth" -> depth(p.length > 1 ? Integer.parseInt(p[1]) : 5);
                    case "quote" -> quote(p);
                    case "advise" -> advise(p);
                    case "explain" -> explain(parseSide(p[1]), MarketData.toSats(p[2]));
                    case "ask" -> ask(line.substring(3).trim());
                    case "help" -> help();
                    case "quit", "exit" -> { return; }
                    case "" -> { }
                    default -> System.out.println("unknown command, type help");
                }
            } catch (Exception e) {
                // bad numbers, missing words, etc
                System.out.println("couldn't read that, type help for examples");
            }
        }
    }

    // pull a fresh snapshot from coinbase and load it into a new book
    static void refresh() {
        try {
            String json = MarketData.fetchBook("BTC-USD");
            List<Order> bids = MarketData.parseSide(json, "bids", Side.BUY, 1);
            List<Order> asks = MarketData.parseSide(json, "asks", Side.SELL, 1_000_000);
            book = new OrderBook();
            for (Order o : bids) book.addLimit(o);
            for (Order o : asks) book.addLimit(o);
            System.out.printf("loaded BTC-USD: %,d bid levels, %,d ask levels%n", bids.size(), asks.size());
            System.out.println("best bid $" + dollars(book.bestBid()) + " | best ask $" + dollars(book.bestAsk()));
        } catch (Exception e) {
            System.out.println("couldn't reach coinbase: " + e.getMessage());
        }
    }

    // show the top n levels on each side next to each other
    static void depth(int n) {
        if (book == null) { System.out.println("no data yet, try refresh"); return; }
        List<long[]> bids = book.depth(Side.BUY, n);
        List<long[]> asks = book.depth(Side.SELL, n);
        System.out.printf("%24s   %s%n", "BIDS", "ASKS");
        for (int i = 0; i < n; i++) {
            String b = i < bids.size() ? btc(bids.get(i)[1]) + " @ " + dollars(bids.get(i)[0]) : "";
            String a = i < asks.size() ? btc(asks.get(i)[1]) + " @ " + dollars(asks.get(i)[0]) : "";
            System.out.printf("%24s | %s%n", b, a);
        }
    }

    // quote buy 2 / quote sell 1.5 / quote limit buy 1 45540.10
    static void quote(String[] p) {
        if (book == null) { System.out.println("no data yet, try refresh"); return; }
        boolean limit = p[1].equals("limit");
        int i = limit ? 2 : 1;
        Side side = parseSide(p[i]);
        long size = MarketData.toSats(p[i + 1]);
        Long price = limit ? MarketData.toCents(p[i + 2]) : null;
        boolean buy = side == Side.BUY;

        List<Trade> fills = book.quote(side, size, price);

        // add up the fills: total size, notional (cents x sats) and how many levels it touched
        long filled = 0, notional = 0;
        Set<Long> levels = new HashSet<>();
        for (Trade t : fills) {
            filled += t.qty();
            notional += t.price() * t.qty();
            levels.add(t.price());
        }

        if (filled == 0) {
            System.out.println("  nothing fills right now");
        } else {
            long best = fills.get(0).price(); // first fill is always the best price
            long avg = notional / filled;
            // slippage = how much worse than if everything filled at the best price
            long slip = (buy ? notional - best * filled : best * filled - notional) / SATS;
            System.out.println("  fills " + btc(filled) + " BTC across " + levels.size() + " levels");
            System.out.println("  avg price $" + dollars(avg) + " | total $" + dollars(notional / SATS));
            System.out.println("  slippage $" + dollars(slip) + " vs best " + (buy ? "ask" : "bid"));
        }

        long left = size - filled;
        if (left > 0) {
            if (limit) {
                // leftover would rest, check if it'd be the new best on its side
                Long sameSide = buy ? book.bestBid() : book.bestAsk();
                boolean newBest = sameSide == null || (buy ? price > sameSide : price < sameSide);
                System.out.println("  " + btc(left) + " BTC would rest as a " + (buy ? "bid" : "ask")
                        + " at $" + dollars(price) + (newBest ? " (new best " + (buy ? "bid" : "ask") + ")" : ""));
            } else {
                System.out.println("  " + btc(left) + " BTC can't fill, not enough liquidity");
            }
        }
    }

    // advise buy 5 / advise sell 1.5
    static void advise(String[] p) {
        if (book == null) { System.out.println("no data yet, try refresh"); return; }
        System.out.println(Advisor.advise(book, parseSide(p[1]), MarketData.toSats(p[2])));
    }

    // advisor report + the ai explaining it in plain english
    static void explain(Side side, long size) {
        if (book == null) { System.out.println("no data yet, try refresh"); return; }
        String report = Advisor.advise(book, side, size);
        System.out.println(report);
        System.out.println("\n  thinking...");
        try {
            System.out.println(wrap(Ai.explain(report)));
        } catch (Exception e) {
            System.out.println("  AI isn't available, is Ollama running? (" + e.getClass().getSimpleName() + ")");
        }
    }

    // ask how much would it cost to buy 3 bitcoin
    static void ask(String question) {
        if (question.isEmpty()) { System.out.println("ask something like: ask how much to buy 2 btc"); return; }
        try {
            String cmd = Ai.toCommand(question);
            if (cmd == null) {
                System.out.println("  couldn't turn that into an order, try: ask how much to buy 2 btc");
                return;
            }
            String[] p = cmd.split(" ");
            long size = MarketData.toSats(p[2]);
            // don't trust the ai blindly, sanity check the size
            if (size <= 0 || size > 1000 * SATS) {
                System.out.println("  that size doesn't look right (" + p[2] + " BTC)");
                return;
            }
            System.out.println("  -> " + cmd);
            explain(parseSide(p[1]), size);
        } catch (Exception e) {
            System.out.println("  AI isn't available, is Ollama running? (" + e.getClass().getSimpleName() + ")");
        }
    }

    // "buy" or "sell" to a Side, anything else counts as bad input
    static Side parseSide(String s) {
        return switch (s) {
            case "buy" -> Side.BUY;
            case "sell" -> Side.SELL;
            default -> throw new IllegalArgumentException();
        };
    }

    // break long ai answers into lines so they're readable in the terminal
    static String wrap(String text) {
        StringBuilder out = new StringBuilder("  ");
        int col = 2;
        for (String word : text.split("\\s+")) {
            if (col + word.length() > 90) {
                out.append("\n  ");
                col = 2;
            }
            out.append(word).append(' ');
            col += word.length() + 1;
        }
        return out.toString();
    }

    static void help() {
        System.out.println("  refresh                        pull a new snapshot from coinbase");
        System.out.println("  depth 10                       top 10 levels each side");
        System.out.println("  quote buy 2                    cost of a 2 BTC market buy right now");
        System.out.println("  quote sell 0.5                 what a 0.5 BTC market sell gets you");
        System.out.println("  quote limit buy 1 45540.10     what fills now and what would rest");
        System.out.println("  advise buy 5                   compare ways to place the order");
        System.out.println("  explain buy 5                  advisor + AI explanation (needs Ollama)");
        System.out.println("  ask <question>                 ask in plain english (needs Ollama)");
        System.out.println("  quit");
    }

    // cents to a dollar string
    static String dollars(long cents) {
        return String.format("%,.2f", cents / 100.0);
    }

    // sats to a btc string, 8 decimals since that's as small as btc goes
    static String btc(long sats) {
        return String.format("%.8f", sats / (double) SATS);
    }
}