# matchbook

I wanted to understand how a stock exchange actually matches buyers and sellers, so I built my own order book in Java.

## What it does

- Limit orders: buy or sell at a set price. If nothing matches, the order waits in the book.
- Market orders: buy or sell right away at whatever price is available.
- Cancel an order that's still waiting.
- Best price gets filled first. If two orders have the same price, the one that came in first wins.

Prices are stored in cents (so $100.50 is 10050) to avoid decimal rounding problems.

## How it works

Each side of the book (buyers and sellers) is a TreeMap that keeps prices sorted, so the best price is always at the top. Every price has a queue of orders in the order they arrived. There's also a HashMap of order ids so cancelling doesn't have to search the whole book.

When a trade happens, it goes through at the price of the order that was already waiting.

## Search (pre-trade quotes)

`Cli` is an interactive tool over the live BTC-USD book. It simulates orders without changing the book, so you can see what a trade would cost before placing it.

```
java -cp out Cli
```

```
refresh                       pull a new snapshot from coinbase
depth 10                      top 10 levels each side
quote buy 2                   cost and slippage of a 2 BTC market buy
quote sell 0.5                what a 0.5 BTC market sell gets
quote limit buy 1 45540.10    what fills now and what would rest
```
## Advisor

`advise` compares different ways to place an order using the live book. It doesn't predict prices, it just shows what each option would cost right now.

```
advise buy 5
```

It shows:
- the average fill price and slippage of a market order right now
- a passive limit order at the best price (no slippage, but it might not fill)
- the biggest size you can trade with slippage under 0.5 bp
- how much size is near the top of each side of the book
- a recommendation based on those numbers

## AI (optional)

matchbook can use a local AI model through [Ollama](https://ollama.com) to explain the advisor's report in plain English and to understand normal questions. It's free and runs on your own computer, no account or API key.

Setup:

```
ollama pull llama3.2
```

Then make sure Ollama is running and use:

```
explain buy 1
ask how much would it cost me to sell half a bitcoin right now
```

`ask` turns your question into an `advise` command. Anything that isn't about buying or selling BTC gets rejected.

Heads up: llama3.2 is a small model and sometimes mixes up the numbers in its explanation. The report printed above the AI summary is always the source of truth, since all the math is done in Java, not by the AI.

## Running it

You need Java 16 or newer.

```
javac -d out src/*.java
java -cp out Main
```

On Windows PowerShell:

```
javac -d out (Get-ChildItem src\*.java).FullName
java -cp out Main
```

## Tests

12 JUnit 5 tests cover price priority, time priority, partial fills, market orders and cancels.

Download the JUnit jar into `lib/` first:

```
Invoke-WebRequest "https://repo1.maven.org/maven2/org/junit/platform/junit-platform-console-standalone/1.11.4/junit-platform-console-standalone-1.11.4.jar" -OutFile lib\junit.jar
```

Then compile and run:

```
javac -d out -cp lib\junit.jar (Get-ChildItem src\*.java, test\*.java).FullName
java -jar lib\junit.jar execute --class-path out --scan-class-path
```