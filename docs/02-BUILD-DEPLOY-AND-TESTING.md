# Build, Deployment, and Testing Instructions

## 1. Backend Deployment (Firestore Rules, Indexes & Cloud Functions)

1. Update `backend/.firebaserc` with your actual Firebase Project ID:
   ```json
   {
     "projects": {
       "default": "your-firebase-project-id"
     }
   }
   ```
2. Log in to Firebase CLI and deploy:
   ```powershell
   cd d:\AMMAN\backend
   firebase login
   cd functions
   npm.cmd install
   npm.cmd run build
   cd ..
   firebase deploy --only firestore:rules,firestore:indexes,functions
   ```
3. **Initialize the First Main Admin**:
   - **Option A (From Admin App)**: Log in with the owner's mobile OTP in the Admin App and tap **Initialize as Main Admin** on the First-Time Setup screen (automatically locks forever once 1 admin exists).
   - **Option B (From CLI)**:
     ```powershell
     cd d:\AMMAN\backend\functions
     node lib/scripts/seedMainAdmin.js "+919876543210" "Business Owner"
     ```

---

## 2. Building the Android APKs

Before building production APKs for your live Firebase project:
1. Replace `android/customer-app/google-services.json` with your downloaded Customer App `google-services.json`.
2. Replace `android/admin-app/google-services.json` with your downloaded Admin App `google-services.json`.
3. Build both debug APKs:
   ```powershell
   cd d:\AMMAN\android
   .\gradlew.bat :customer-app:assembleDebug :admin-app:assembleDebug
   ```
   Output APKs:
   - Customer App: `android/customer-app/build/outputs/apk/debug/customer-app-debug.apk`
   - Admin App: `android/admin-app/build/outputs/apk/debug/admin-app-debug.apk`

For Play Store / signed release APKs, create a release keystore, configure `signingConfigs` in `build.gradle.kts`, add its SHA-1/SHA-256 to Firebase Console, and run `:customer-app:assembleRelease :admin-app:assembleRelease`.

---

## 3. Running Automated Tests

### A. Backend Unit Tests (Pure Finance Domain Logic)
```powershell
cd d:\AMMAN\backend\functions
npm.cmd run test:unit
```

### B. Backend End-to-End Integration Tests (Firebase Auth + Firestore Emulators)
Tests registration, single-level A→B→C referral isolation, individual commission rates, rate changes applying only to future transactions, transaction approval/rejection, duplicate prevention, partial & full cash withdrawals, payout receipt generation, admin vs staff permissions, and Firestore security rules:
```powershell
cd d:\AMMAN\backend
firebase emulators:exec --only auth,firestore "npm.cmd --prefix functions run test:emulator"
```

### C. Android Unit Tests
```powershell
cd d:\AMMAN\android
.\gradlew.bat testDebugUnitTest
```
