// small demo to check the matching works
public class Main {
    public static void main(String[] args) {
        OrderBook book = new OrderBook();

        // two sellers rest in the book
        book.addLimit(new Order(1, Side.SELL, 10100, 50));
        book.addLimit(new Order(2, Side.SELL, 10050, 30));
        System.out.println(book.top());

        // buyer crosses both levels, should fill 30 @ 10050 then 20 @ 10100
        for (Trade t : book.addLimit(new Order(3, Side.BUY, 10100, 50))) {
            System.out.println(t);
        }
        System.out.println(book.top());
    }
}
