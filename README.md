# NBTXSPY

Android company-device location monitoring starter. Monitoring is user-initiated, requires Android location permission, and displays an ongoing foreground-service notification with a Stop action.

## Requirements

- Android Studio or Android SDK command-line tools
- JDK 17
- Android SDK 35
- A Firebase project with **Authentication > Anonymous** enabled and Cloud Firestore created

## Firebase setup

1. Create a Firebase project at https://console.firebase.google.com/.
2. Add an Android app with package name `com.nbtxspy`.
3. Download `google-services.json` and put it in `app/google-services.json`.
4. In Firebase Console, enable Authentication > Sign-in method > Anonymous.
5. Create Cloud Firestore.
6. Configure Firestore rules before deploying. Do not leave test mode enabled.

The app currently uses anonymous authentication as a starter. For a real company deployment, replace it with managed employee sign-in and enforce company enrollment/authorization. Anonymous IDs alone do not prove an employee is authorized.

### Starter Firestore rules

These rules let each authenticated app instance access only its own document and subcollection. They are a baseline, not a substitute for company identity management or retention controls.

```text
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /devices/{uid} {
      allow read, create, update: if request.auth != null && request.auth.uid == uid;
      match /locationUpdates/{entry} {
        allow read, create: if request.auth != null && request.auth.uid == uid;
      }
    }
  }
}
```

## Build locally

Place `google-services.json` in `app/`, then:

```bash
./gradlew assembleDebug
```

If no Gradle wrapper is present, open this project in Android Studio and let it generate/sync the wrapper, or install Gradle and run:

```bash
gradle assembleDebug
```

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

## Build from Termux

Install a JDK and Android SDK command-line tools compatible with your device, configure `ANDROID_HOME`, accept SDK licenses, and install platform 35/build-tools. Android builds on Termux can be fragile; GitHub Actions is the recommended route.

```bash
pkg update
pkg install git openjdk-17
git clone YOUR_REPOSITORY_URL
cd NBTXSPY
# Copy google-services.json into app/
gradle assembleDebug
```

## Build with GitHub Actions

Add a GitHub Actions repository secret named `GOOGLE_SERVICES_JSON` containing the full contents of your Firebase `google-services.json`. The workflow writes it to `app/google-services.json` during the build.

Push this repository to GitHub. The workflow uploads the debug APK as an artifact.

## Privacy and operational notes

- Use only on company-owned/managed devices with documented employee notice and consent.
- Location starts only after the user checks the consent box and grants Android location permission.
- The persistent Android notification includes a Stop action.
- The service is not designed to hide itself, bypass permission prompts, or survive a user stop.
- Location is sampled periodically; Android background execution and location accuracy vary by device and OS.
- Add employee authentication, device enrollment, access auditing, retention/deletion policies, and legal review before production use.
