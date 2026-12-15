// one order in the book, price is in cents so no rounding issues
public class Order {
    final long id;
    final Side side;
    final long price;
    long qty; // how much is left to fill

    public Order(long id, Side side, long price, long qty) {
        this.id = id;
        this.side = side;
        this.price = price;
        this.qty = qty;
    }
}
