# Apex Invest

Apex Invest is an Android application for stock market tracking and portfolio management. It uses a combination of real-time market data and artificial intelligence to provide investment analysis.

## Portfolio Management

### Tracking and Performance
*   Real-time net worth tracking with automatic conversion between USD and INR.
*   Performance charts showing net worth changes over different time periods.
*   Win rate calculation showing the percentage of profitable trades in your history.
*   Impact drivers analysis to see which stocks are contributing most to your gains or losses.
*   Sector distribution charts to view how your money is spread across different industries.

### Trading and Records
*   Manual trade entry for buy and sell transactions with price and date tracking.
*   Trade presets that allow you to save default buy and sell quantities for faster execution.
*   Transaction history ledger with support for deleting specific records.
*   CSV export feature to download your entire portfolio and trade history.

## AI and Analysis Features

### Apex AI Assistant
*   Chat interface that understands natural language commands.
*   Function calling to perform app actions like opening screens or executing trades.
*   In-chat charts for portfolio health, risk analysis, and asset allocation.
*   Voice support for hands-free market updates and reading notifications.

### Market Predictions
*   Monte Carlo simulations that run 3,000 price path scenarios for the next 12 months.
*   Bull Case, Bear Case, and Mean Case price targets for risk assessment.
*   Sentiment analysis of recent news articles using the FinBERT model.
*   AI Quant Synthesis that generates fundamental reports and investment verdicts.

### Investment Ideas
*   Thematic stock finder to search for companies in specific sectors like AI or Energy.
*   Portfolio auditing to get personalized suggestions based on your current holdings.

## Market Data and Exploration

### Global Market Overview
*   Real-time tracking of major indices including S&P 500, NASDAQ, and Nifty 50.
*   Trending stocks section showing top gainers and losers with automatic refreshes.
*   Commodity tracking for Gold, Silver, Oil, and Natural Gas.

### Stock Details and Technicals
*   Interactive charts with 1D, 5D, 1M, 1Y, 5Y, and MAX timeframes.
*   Technical indicators including RSI (14), MACD, and 50-day Moving Average.
*   Extended hours support for tracking price movements during Pre-market and Post-market sessions.
*   Historical financials showing revenue, cash flow, and debt levels over multiple years.

## Notifications and Alerts

*   Price alerts for significant movements in your watchlist or portfolio.
*   Volume spike notifications when a stock's trading volume is much higher than average.
*   AI alerts for changes in fundamental health scores or forecast targets.
*   Optimization hub to help configure background permissions for reliable alerts on various devices.

## App Widgets

1.  Portfolio Status: Shows net worth and daily performance on the home screen.
2.  AI Analysis: Shows portfolio sentiment and market mood.
3.  Portfolio Master: A large 4x4 widget for comprehensive monitoring.

## Backend and Technology

### Backend Services
*   Ktor (Render): Manages user accounts, JWT authentication, and TiDB cloud database sync.
*   Analytics Engine (Hugging Face): Python services for sentiment analysis and price simulations.
*   Groq: High-speed inference for Llama 3.1 8B to power the AI assistant and ideas.

### Android Tech Stack
*   UI: Jetpack Compose with Material 3.
*   Security: Google Tink (AEAD) for encrypting tokens and sensitive data on the device.
*   Local Storage: Room database for offline data access and caching.
*   Networking: Retrofit for APIs and WebSockets for real-time price updates.

## Author

J Sujal Kumar
*   GitHub: [sujal-kumar-jasti](https://github.com/sujal-kumar-jasti)
*   LinkedIn: [sujalkumarjasti](https://www.linkedin.com/in/sujalkumarjasti)
*   Email: sujalkumarjasti751@gmail.com
