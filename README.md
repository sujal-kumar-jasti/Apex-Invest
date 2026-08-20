# Apex Invest

Apex Invest is an Android application for stock market tracking and portfolio management. It uses a combination of real-time market data and artificial intelligence to provide investment analysis.

## Getting Started

To set up the project locally, please refer to the [Setup Guide](SETUP.md) for instructions on configuring API keys and building the application.

## Portfolio Management

### Tracking and Performance
*   **Live Net Worth**: Real-time portfolio value tracking with automatic conversion between USD and INR.
*   **Performance Charts**: Interactive charts showing net worth changes over various time periods.
*   **Win Rate**: Analyzes your trade history to calculate the percentage of profitable investments.
*   **Impact Drivers**: Identify which specific stocks are driving your portfolio's gains or losses based on weight and return.
*   **Sector DNA**: Visual breakdown of your holdings across different industry sectors.

### Trading and Records
*   **Manual Entry**: Log buy and sell transactions with precise price, quantity, and date tracking.
*   **Trade Presets**: Configure default buy and sell quantities for one-tap trade execution.
*   **Ledger Management**: View a complete transaction history with the ability to delete or modify records.
*   **Data Export**: Download your entire portfolio and trade history as a CSV file.

## AI and Analysis Features

### Apex AI Assistant
*   **Conversational Interface**: Chat assistant that understands natural language for managing your investments.
*   **App Commands**: Ask the AI to open screens, search for stocks, or record trades directly.
*   **Visual Analysis**: Generates specialized charts for portfolio health and risk directly within the chat.
*   **Voice Mode**: Hands-free briefings that read out market moves and important notifications.

### Market Intelligence
*   **Monte Carlo Forecasts**: Simulations that run 3,000 price path scenarios to project asset growth over 12 months.
*   **Sentiment Analysis**: Scores global news articles using the FinBERT model to determine market mood.
*   **Quant Synthesis**: Automatically generated reports providing fundamental thesis and investment verdicts.
*   **Thematic Finder**: AI-powered discovery for stocks in specific themes like "AI Revolution" or "Green Energy."

## Market Data and Exploration

### Global Market Overview
*   **Market Pulse**: Real-time tracking of major indices like S&P 500, NASDAQ, and Nifty 50.
*   **Top Movers**: Auto-refreshing lists of trending stocks, top gainers, and top losers.
*   **Commodities**: Live pricing and performance for Gold, Silver, Crude Oil, and Natural Gas.

### Stock Intelligence
*   **Advanced Charts**: Support for Line and Candle charts with timeframes ranging from 1 day to 5 years.
*   **Technical Indicators**: Built-in support for RSI (14), MACD, and 50-day Moving Averages.
*   **Extended Hours**: Real-time tracking during Pre-market and Post-market sessions with high-frequency updates.
*   **Financial Scorecards**: Multi-year views of revenue, free cash flow, and debt-to-equity ratios.

## Backend Infrastructure

Apex Invest is powered by a distributed network of specialized backend services:

*   **Auth & Sync (Render)**: Secure user management, JWT authentication, and cloud database synchronization.
*   **Data Engine (Hugging Face)**: Core market data provider for indices, trending stocks, and news feeds.
*   **AI Cluster (Hugging Face)**: Separate services for price simulations, thematic ideas, and qualitative analysis.
*   **Inference (Groq)**: High-speed processing using Llama 3.1 8B for near-instant AI responses.
*   **Real-time Streams**: Live price ticks delivered via TradingView WebSockets.

## Technical Architecture

*   **UI Framework**: 100% Jetpack Compose with Material 3.
*   **Security**: Google Tink (AEAD) with AES256_GCM for local data encryption.
*   **Persistence**: Room Database for multi-layer local caching and offline support.
*   **Networking**: Retrofit for REST APIs and OkHttp for WebSocket communication.
*   **Concurrency**: Kotlin Coroutines and StateFlow for reactive data management.

## App Widgets

1.  **Portfolio Status**: Glanceable net worth and daily P&L on your home screen.
2.  **AI Analysis**: View portfolio sentiment and market mood without opening the app.
3.  **Portfolio Master**: A comprehensive 4x4 monitoring dashboard for your home screen.

## Author

J Sujal Kumar
*   GitHub: [sujal-kumar-jasti](https://github.com/sujal-kumar-jasti)
*   LinkedIn: [sujalkumarjasti](https://www.linkedin.com/in/sujalkumarjasti)
*   Email: sujalkumarjasti751@gmail.com
