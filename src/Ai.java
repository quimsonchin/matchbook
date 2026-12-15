import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// talks to a local ai model through ollama, free and nothing leaves the computer
public class Ai {
    static final String URL = "http://localhost:11434/api/chat";
    static final String MODEL = "llama3.2";
    static final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    // the ai only explains, the numbers always come from the advisor
    static final String EXPLAIN_PROMPT =
        "You explain a report from a BTC-USD order execution tool to a beginner. "
        + "Use the report's exact wording for each number: say 'average fill price', never 'market price'. "
        + "A passive limit order has no slippage but might not fill. "
        + "The max size under the slippage budget is NOT the user's order size, always say it's the budget limit. "
        + "Rules: only use numbers that appear in the report. Never predict prices or say whether the order book "
        + "will refill. Never say if buying or selling bitcoin is a good idea. "
        + "Answer in 3 to 4 short sentences, plain English, no markdown.";

    // turns a normal sentence into one of our commands
    static final String COMMAND_PROMPT =
        "Turn the user's message into exactly one command. "
        + "The only formats are: advise buy <amount> or advise sell <amount>, where amount is BTC as a decimal number. "
        + "Reply with only the command and nothing else. "
        + "If the message isn't about buying or selling bitcoin, reply with: none";

    // what we accept back from the ai, anything else gets rejected
    static final Pattern COMMAND = Pattern.compile("advise (buy|sell) ([0-9]*\\.?[0-9]+)");
    // the reply text sits in "content":"..." in ollama's json
    static final Pattern CONTENT = Pattern.compile("\"content\":\"((?:[^\"\\\\]|\\\\.)*)\"");

    public static String explain(String report) throws Exception {
        return chat(EXPLAIN_PROMPT, report);
    }

    // returns something like "advise buy 3", or null if the ai gave back junk
    public static String toCommand(String question) throws Exception {
        Matcher m = COMMAND.matcher(chat(COMMAND_PROMPT, question).toLowerCase());
        return m.find() ? m.group() : null;
    }

    // send a system prompt + message to ollama and get the reply text
    static String chat(String system, String user) throws Exception {
        // low temperature = less creative, sticks closer to what it's given
        String body = "{\"model\":\"" + MODEL + "\",\"stream\":false,"
                + "\"options\":{\"temperature\":0.1},"
                + "\"messages\":["
                + "{\"role\":\"system\",\"content\":\"" + esc(system) + "\"},"
                + "{\"role\":\"user\",\"content\":\"" + esc(user) + "\"}]}";
        HttpRequest req = HttpRequest.newBuilder(URI.create(URL))
                .timeout(Duration.ofSeconds(180)) // first call is slow while the model loads
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new RuntimeException("ollama said " + res.statusCode() + ": " + res.body());
        }
        Matcher m = CONTENT.matcher(res.body());
        if (!m.find()) throw new RuntimeException("couldn't read ollama's reply");
        return unesc(m.group(1)).trim();
    }

    // make text safe to put inside a json string
    static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "").replace("\t", "\\t");
    }

    // undo json escapes in the reply (\n, \", \u00e9 etc)
    static String unesc(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) { out.append(c); continue; }
            char n = s.charAt(++i);
            switch (n) {
                case 'n' -> out.append('\n');
                case 't' -> out.append('\t');
                case 'u' -> { out.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; }
                default -> out.append(n); // covers \" \\ \/
            }
        }
        return out.toString();
    }
}