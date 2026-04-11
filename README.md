<div align="center">
  <img src="https://via.placeholder.com/150/FF9800/FFFFFF?text=TrackEasy" alt="TrackEasy Logo" width="150"/>
  <h1>TrackEasy</h1>
  <p><b>A modern, AI-powered personal finance & budget tracking app for Android.</b></p>
</div>

<p align="center">
  <a href="#-key-features">Features</a> •
  <a href="#-screenshots">Screenshots</a> •
  <a href="#%EF%B8%8F-tech-stack--architecture">Tech Stack</a> •
  <a href="#-getting-started">Getting Started</a>
</p>

---

**TrackEasy** is a state-of-the-art Android application built to take the friction out of personal finance. From ML-powered receipt scanning to highly customizable home screen widgets and rich data visualizations, TrackEasy provides an unparalleled user experience designed entirely with Kotlin and Jetpack Compose.

## 🚀 Key Features

* 📱 **Production-Grade Home Screen Widgets**: Pro-level, responsive widgets (Balance, Budgets, Quick Actions) with a Samsung-style configuration panel for themes, transparency, and live previews.
* 🤖 **Smart AI Assistant**: A robust natural language query engine that can understand and categorize transactions, powered by advanced text-to-intent mappings.
* 🧾 **ML Kit Receipt Scanning (OCR)**: Snap a photo of a bill and automatically extract the total amount and category.
* 📊 **Comprehensive Analytics**: Beautiful interactive charts (powered by Vico) visualizing spending habits over time.
* 🔄 **Recurring Transactions & Background Work**: Set-and-forget automation for monthly salaries/subscriptions, handled reliably via Android WorkManager.
* 💰 **Budgets & Goals Engine**: Track limits seamlessly with dynamic visual progress indicators. 
* ☁️ **Cloud Sync & Firebase Auth**: Robust, real-time sync across devices using Firebase Firestore, backed by secure Authentication.
* 🎨 **Material 3 Design**: Supports seamless dynamic theming, deep Dark Mode integration, and AMOLED-specific optimization.

## 📸 Screenshots

*(Replace the placeholder links below with actual URLs of your screenshots once uploaded to a hosting service or repository folder.)*

<div align="center">
  <img src="https://via.placeholder.com/250x500/1C1B1F/FFFFFF?text=Dashboard" alt="Dashboard Screen"/>
  <img src="https://via.placeholder.com/250x500/1C1B1F/FFFFFF?text=Analytics" alt="Analytics Chart"/>
  <img src="https://via.placeholder.com/250x500/1C1B1F/FFFFFF?text=Home+Widgets" alt="Home Screen Widgets"/>
</div>
<div align="center">
  <img src="https://via.placeholder.com/250x500/1C1B1F/FFFFFF?text=AI+Assistant" alt="AI Chat Interface"/>
  <img src="https://via.placeholder.com/250x500/1C1B1F/FFFFFF?text=OCR+Scanning" alt="ML Kit Receipt Scan"/>
</div>

## 🛠️ Tech Stack & Architecture

TrackEasy implements modern Android architecture standards, separating concerns effectively with **MVVM (Model-View-ViewModel)**.

* **Language**: Kotlin 1.9+
* **UI**: Jetpack Compose (Material 3), Glance API (for Widgets)
* **Architecture**: MVVM + Clean Architecture principles
* **Coroutines & Flow**: Used extensively for reactive, non-blocking UI state management.
* **Backend**: Firebase (Authentication, Firestore, Realtime Database, Storage, In-App Messaging)
* **Machine Learning**: Google ML Kit (Text Recognition)
* **Background Tasks**: WorkManager (Periodic & One-Time requests)
* **Data Persistence**: DataStore Preferences
* **Charting**: Vico Compose

## 📁 Project Structure

* `widget/` - Complete implementation of the responsive, customizable Glance App Widgets and configuration panel.
* `ui/` - Jetpack Compose screens, navigation setup, and reusable components.
* `viewmodel/` - ViewModels managing state flows and interacting with the data access layer.
* `models/` - Domain objects bridging the UI and database.
* `data/` - Repositories responsible for Firestore operations and local caching mechanisms.
* `ocr/` - Image processing logic and ML Kit implementations.
* `workers/` - Background Sync, recurring transactions, and update tasks.

## ⚙️ Getting Started

### Prerequisites
* **Android Studio**: Ladybug / Latest Version recommended.
* **Android SDK**: API 26 (Min SDK) up to API 36 (Target SDK).

### Installation & Setup

1. **Clone the repository:**
   ```bash
   git clone https://github.com/yourusername/TrackEasy.git
   ```
2. **Open in Android Studio:** Choose `File -> Open` and select the project.
3. **Configure Firebase:**
   * Create a Firebase project at the [Firebase Console](https://console.firebase.google.com/).
   * Register the Android app with package name `com.kishan.trackeasy`.
   * Download the `google-services.json` file to the `app/` directory.
   * Enable **Authentication** (Email/Google), **Firestore**, and **Storage**.
4. **Build the Project:** Sync Gradle dependencies and press Run ▶️.

## 🤝 Contributing

Contributions, issues, and feature requests are welcome! Feel free to check the [issues page](https://github.com/yourusername/TrackEasy/issues).

## 📄 License

This project is open-source and available under the terms of the MIT License.
