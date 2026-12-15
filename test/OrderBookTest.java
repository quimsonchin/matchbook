import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

public class OrderBookTest {
    private OrderBook book;

    // new empty book before every test so they don't mess with each other
    @BeforeEach
    void setUp() {
        book = new OrderBook();
    }

    @Test
    void limitOrderRestsWhenBookIsEmpty() {
        // nothing on the asks, so the bid just rests
        List<Trade> trades = book.addLimit(new Order(1, Side.BUY, 10000, 10));
        assertTrue(trades.isEmpty());
        assertEquals(10000L, book.bestBid());
    }

    @Test
    void noTradeWhenSpreadIsntCrossed() {
        // bid 10050 is below the ask 10100, both should rest
        book.addLimit(new Order(1, Side.SELL, 10100, 10));
        List<Trade> trades = book.addLimit(new Order(2, Side.BUY, 10050, 10));
        assertTrue(trades.isEmpty());
        assertEquals(10050L, book.bestBid());
        assertEquals(10100L, book.bestAsk());
    }

    @Test
    void pricePriorityBestAskFillsFirst() {
        // 10050 is the better ask even though 10100 came in first
        book.addLimit(new Order(1, Side.SELL, 10100, 10));
        book.addLimit(new Order(2, Side.SELL, 10050, 10));
        List<Trade> trades = book.addLimit(new Order(3, Side.BUY, 10100, 10));
        assertEquals(1, trades.size());
        assertEquals(2, trades.get(0).sellId());
        assertEquals(10050, trades.get(0).price());
    }

    @Test
    void timePriorityOldestOrderFillsFirst() {
        // same price level, #1 got there before #2
        book.addLimit(new Order(1, Side.SELL, 10050, 10));
        book.addLimit(new Order(2, Side.SELL, 10050, 10));
        List<Trade> trades = book.addLimit(new Order(3, Side.BUY, 10050, 10));
        assertEquals(1, trades.get(0).sellId());
    }

    @Test
    void executesAtRestingOrderPrice() {
        // buyer bids 10200 but the resting ask is 10050, so it fills at 10050
        book.addLimit(new Order(1, Side.SELL, 10050, 10));
        List<Trade> trades = book.addLimit(new Order(2, Side.BUY, 10200, 10));
        assertEquals(10050, trades.get(0).price());
    }

    @Test
    void partialFillLeftoverRests() {
        // only 30 of liquidity, so 20 of the bid should rest
        book.addLimit(new Order(1, Side.SELL, 10050, 30));
        List<Trade> trades = book.addLimit(new Order(2, Side.BUY, 10050, 50));
        assertEquals(1, trades.size());
        assertEquals(30, trades.get(0).qty());
        assertEquals(10050L, book.bestBid());
        assertNull(book.bestAsk());
    }

    @Test
    void walksThroughMultiplePriceLevels() {
        // fills 30 at 10050 then the other 20 at the next level up
        book.addLimit(new Order(1, Side.SELL, 10100, 50));
        book.addLimit(new Order(2, Side.SELL, 10050, 30));
        List<Trade> trades = book.addLimit(new Order(3, Side.BUY, 10100, 50));
        assertEquals(2, trades.size());
        assertEquals(new Trade(3, 2, 10050, 30), trades.get(0));
        assertEquals(new Trade(3, 1, 10100, 20), trades.get(1));
        assertEquals(10100L, book.bestAsk()); // 30 left resting at 10100
    }

    @Test
    void sellHitsHighestBid() {
        // incoming sell should hit the best bid (10050), not 10000
        book.addLimit(new Order(1, Side.BUY, 10000, 10));
        book.addLimit(new Order(2, Side.BUY, 10050, 10));
        List<Trade> trades = book.addLimit(new Order(3, Side.SELL, 9900, 10));
        assertEquals(new Trade(2, 3, 10050, 10), trades.get(0));
    }

    @Test
    void marketOrderNeverRests() {
        // market buy for 60 vs 50 of liquidity, extra 10 is dropped
        book.addLimit(new Order(1, Side.SELL, 10100, 50));
        List<Trade> trades = book.addMarket(new Order(2, Side.BUY, 0, 60));
        assertEquals(50, trades.get(0).qty());
        assertNull(book.bestBid());
        assertNull(book.bestAsk());
    }

    @Test
    void cancelRemovesRestingOrder() {
        // cancel the best ask, next level becomes best ask
        book.addLimit(new Order(1, Side.SELL, 10100, 10));
        book.addLimit(new Order(2, Side.SELL, 10050, 10));
        assertTrue(book.cancel(2));
        assertEquals(10100L, book.bestAsk());
    }

    @Test
    void cancelFilledOrderReturnsFalse() {
        // order 1 is fully filled so it's not in the book anymore
        book.addLimit(new Order(1, Side.SELL, 10050, 10));
        book.addLimit(new Order(2, Side.BUY, 10050, 10));
        assertFalse(book.cancel(1));
    }

    @Test
    void cancelUnknownIdReturnsFalse() {
        assertFalse(book.cancel(99));
    }
        @Test
    void quoteDoesntChangeTheBook() {
        // quoting twice should give the same answer and leave the best ask alone
        book.addLimit(new Order(1, Side.SELL, 10050, 30));
        book.addLimit(new Order(2, Side.SELL, 10100, 50));
        List<Trade> first = book.quote(Side.BUY, 50, null);
        List<Trade> second = book.quote(Side.BUY, 50, null);
        assertEquals(first, second);
        assertEquals(10050L, book.bestAsk());
    }

    @Test
    void quoteMatchesARealMarketOrder() {
        // the what-if should fill the same prices and sizes as actually doing it
        book.addLimit(new Order(1, Side.SELL, 10050, 30));
        book.addLimit(new Order(2, Side.SELL, 10100, 50));
        List<Trade> quoted = book.quote(Side.BUY, 50, null);
        List<Trade> real = book.addMarket(new Order(3, Side.BUY, 0, 50));
        assertEquals(quoted.size(), real.size());
        for (int i = 0; i < real.size(); i++) {
            assertEquals(real.get(i).price(), quoted.get(i).price());
            assertEquals(real.get(i).qty(), quoted.get(i).qty());
        }
    }

    @Test
    void limitQuoteStopsAtItsPrice() {
        // limit 10050 should only take the 30 at 10050, not the 10100 level
        book.addLimit(new Order(1, Side.SELL, 10050, 30));
        book.addLimit(new Order(2, Side.SELL, 10100, 50));
        List<Trade> fills = book.quote(Side.BUY, 50, 10050L);
        assertEquals(1, fills.size());
        assertEquals(30, fills.get(0).qty());
    }

    @Test
    void depthAddsUpEachPriceLevel() {
        // two asks at 10050 should show as one level with 50 total
        book.addLimit(new Order(1, Side.SELL, 10050, 30));
        book.addLimit(new Order(2, Side.SELL, 10050, 20));
        book.addLimit(new Order(3, Side.SELL, 10100, 50));
        List<long[]> levels = book.depth(Side.SELL, 5);
        assertEquals(2, levels.size());
        assertArrayEquals(new long[] { 10050, 50 }, levels.get(0));
    }
}