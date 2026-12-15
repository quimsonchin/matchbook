import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// pulls a real level 2 order book snapshot from coinbase's free public api
public class MarketData {
    // each level in the json looks like ["97123.45","0.5321",3] = price, size, number of orders
    private static final Pattern LEVEL = Pattern.compile("\\[\"([0-9.]+)\",\"([0-9.]+)\",(\\d+)\\]");

    // get the raw json for a product like BTC-USD
    public static String fetchBook(String product) throws Exception {
        String url = "https://api.exchange.coinbase.com/products/" + product + "/book?level=2";
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "matchbook") // coinbase wants a user agent
                .GET()
                .build();
        HttpResponse<String> res = HttpClient.newHttpClient().send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new RuntimeException("coinbase said " + res.statusCode() + ": " + res.body());
        }
        return res.body();
    }

    // turn one side of the book ("bids" or "asks") into resting orders
    public static List<Order> parseSide(String json, String key, Side side, long firstId) {
        // grab just the part of the json for this side
        int start = json.indexOf("\"" + key + "\":[");
        int end = json.indexOf("]]", start) + 2;
        String section = json.substring(start, end);

        List<Order> orders = new ArrayList<>();
        Matcher m = LEVEL.matcher(section);
        long id = firstId;
        while (m.find()) {
            long price = toCents(m.group(1));
            long qty = toSats(m.group(2));
            orders.add(new Order(id++, side, price, qty));
        }
        return orders;
    }

    // "97123.45" -> 9712345 cents, BigDecimal so there's no rounding
    static long toCents(String s) {
        return new BigDecimal(s).movePointRight(2).longValue();
    }

    // "0.5321" btc -> 53210000 sats (1 btc = 100,000,000 sats)
    static long toSats(String s) {
        return new BigDecimal(s).movePointRight(8).longValue();
    }
}