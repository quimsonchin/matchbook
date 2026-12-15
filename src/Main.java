// quick run to check cancels and market orders
public class Main {
    public static void main(String[] args) {
        OrderBook book = new OrderBook();

        // two asks resting on the book
        book.addLimit(new Order(1, Side.SELL, 10100, 50));
        book.addLimit(new Order(2, Side.SELL, 10050, 30));
        System.out.println(book.top());

        // cancel the best ask, the next level (10100) becomes best ask
        System.out.println("cancel 2: " + book.cancel(2));
        System.out.println(book.top());

        // market buy for 60 but only 50 of liquidity, so 50 fills and 10 drops
        for (Trade t : book.addMarket(new Order(3, Side.BUY, 0, 60))) {
            System.out.println(t);
        }
        System.out.println(book.top());

        // id that isn't in the book, should be false
        System.out.println("cancel 99: " + book.cancel(99));
    }
}