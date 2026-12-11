# Card-to-Cash Customer Referral & Admin Management System

Complete working suite consisting of two separate Jetpack Compose Android applications backed by one shared Firebase backend (Firebase Authentication Phone OTP, Cloud Firestore, Firestore Security Rules, and TypeScript Cloud Functions).

## Repository Layout

- [backend/](file:///d:/AMMAN/backend) — Shared Firebase Backend
  - [firestore.rules](file:///d:/AMMAN/backend/firestore.rules) — Zero-client-write security rules with role & ownership isolation
  - [firestore.indexes.json](file:///d:/AMMAN/backend/firestore.indexes.json) — Composite Firestore indexes
  - [functions/src/](file:///d:/AMMAN/backend/functions/src) — Cloud Functions (`asia-south1`), pure domain finance logic, unit tests, and Firebase Emulator end-to-end tests
- [android/](file:///d:/AMMAN/android) — Multi-module Kotlin + Jetpack Compose Android Project
  - [core-ui/](file:///d:/AMMAN/android/core-ui) — Shared Material 3 theme, English/Tamil localization, INR formatters, Phone OTP UI
  - [customer-app/](file:///d:/AMMAN/android/customer-app) — Customer Referral App (`com.cardtocash.customer`)
  - [admin-app/](file:///d:/AMMAN/android/admin-app) — Admin Management App (`com.cardtocash.admin`)
- [docs/](file:///d:/AMMAN/docs)
  - [01-FIREBASE-AND-DATABASE-GUIDE.md](file:///d:/AMMAN/docs/01-FIREBASE-AND-DATABASE-GUIDE.md)
  - [02-BUILD-DEPLOY-AND-TESTING.md](file:///d:/AMMAN/docs/02-BUILD-DEPLOY-AND-TESTING.md)
  - [03-TAMIL-OWNER-GUIDE.md](file:///d:/AMMAN/docs/03-TAMIL-OWNER-GUIDE.md)
