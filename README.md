# TrackEasy

TrackEasy is a modern, feature-rich Android application designed to help users track their expenses, manage budgets, and achieve their financial goals effortlessly. Built with Kotlin and Jetpack Compose, the app provides a beautiful, intuitive user interface backed by robust cloud synchronization and machine learning capabilities.

## 🚀 Key Features

*   **Expense & Income Tracking:** Easily log daily transactions, categorize them, and keep your wallet balance up to date.
*   **Smart Receipt Scanning (OCR):** Utilizing Google ML Kit, simply scan your bills or receipts to automatically extract text and log expenses.
*   **Comprehensive Analytics:** Visual representations of your spending habits and financial health using interactive charts (Vico Charts).
*   **Budgets & Financial Goals:** Set monthly budgets and track your progress toward specific financial goals.
*   **Recurring Transactions:** Automate your recurring incomes or expenses to save time.
*   **Smart Notifications & Reminders:** Get daily reminders, motivational notifications, and alerts when you reach your financial milestones.
*   **Secure Authentication:** Powered by Firebase Authentication, ensuring your financial data is secure and linked to your account.
*   **Cloud Sync:** All your data is securely stored and synced across devices using Firebase Firestore and Realtime Database.
*   **Dark/Light Mode:** Fully supports system themes with a polished Material 3 design.

## 🛠️ Tech Stack & Architecture

This project follows modern Android development practices, using **MVVM (Model-View-ViewModel)** architecture to ensure separation of concerns and maintainability.

*   **Language:** Kotlin
*   **UI Framework:** Jetpack Compose (Material 3)
*   **Architecture:** MVVM (Model-View-ViewModel)
*   **Asynchronous Programming:** Kotlin Coroutines & Flow
*   **Backend & Cloud:** Firebase (Auth, Firestore, Storage, Analytics)
*   **Machine Learning:** Google ML Kit Text Recognition (for OCR)
*   **Background Processing:** WorkManager & AlarmManager (for notifications and daily resets)
*   **Charts & Graphs:** Vico Charts
*   **Image Loading:** Coil
*   **Local Storage:** DataStore Preferences

## 📁 Project Structure

*   `ui/` - Contains Jetpack Compose UI elements, custom dialogs, and reusable components.
*   `viewmodel/` - Manages UI state and business logic interacting with the data layer.
*   `models/` - Data classes representing domain models (Transactions, Goals, Users).
*   `data/` - Repositories and data sources for Firebase and local storage.
*   `ocr/` - Logic for processing images and extracting text using ML Kit.
*   `notifications/` & `receivers/` - Handles local notifications, alarms, and boot receivers.
*   `workers/` - Background tasks, such as daily resets.
*   `utils/` - Helper classes, constants, and extensions.

## ⚙️ Getting Started

### Prerequisites
*   Android Studio (Latest version recommended)
*   Android SDK 26 (Android 8.0) or higher

### Installation

1.  **Clone the repository:**
    ```bash
    git clone https://github.com/yourusername/TrackEasy.git
    ```
2.  **Open in Android Studio:**
    Select `File -> Open` and navigate to the cloned directory.
3.  **Setup Firebase:**
    *   Create a project in the [Firebase Console](https://console.firebase.google.com/).
    *   Add an Android app with the package name `com.kishan.trackeasy`.
    *   Download the `google-services.json` file and place it in the `app/` directory.
    *   Enable **Authentication**, **Firestore Database**, and **Storage**.
4.  **Build and Run:**
    Sync the project with Gradle files and run the app on an emulator or physical device.
