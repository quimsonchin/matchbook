# matchbook

A limit order book and matching engine written in Java, built to learn how exchanges match buy and sell orders.

## Features

- Limit orders that match at the best available price and rest in the book if not fully filled
- Market orders that fill against whatever liquidity is available
- Cancel resting orders by id
- Price-time priority: best price first, then oldest order first at each price
- Prices stored as integer cents to avoid floating point rounding

## How it works

Each side of the book is a sorted map of price levels. Bids are sorted high to low and asks low to high, so the best price is always the first key. Each price level holds a FIFO queue of orders, and a hash map keeps every resting order by id so cancels are fast. Trades always execute at the resting order's price.

## Run it

Requires Java 16 or newer.

```
javac -d out src/*.java
java -cp out Main
```

On Windows PowerShell use `javac -d out (Get-ChildItem src\*.java).FullName` instead.

## Roadmap

- [ ] JUnit tests for matching, partial fills and cancels
- [ ] Throughput benchmark (orders per second)
- [ ] Order book depth view