# Diagnostics and performance monitoring

Remote diagnostics are disabled in this application.

- The Sentry Android SDK is not included.
- No Sentry DSN is read from Gradle properties, environment variables, or GitHub Actions secrets.
- The application does not initialize a telemetry or crash-reporting service.
- No diagnostics consent prompt is displayed, and no diagnostic events are sent to a third party.

Application functionality, local logging, automated tests, APK signing, and release automation remain unchanged.
