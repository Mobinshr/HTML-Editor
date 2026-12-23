# Quality Assurance Standard

This repository follows the Mobin Apps QA baseline.

## Automated checks

The **Quality Gate** workflow runs for pull requests targeting `main`, every push to `main`, and manual dispatch. The check is named **Quality Gate / quality**.

- Verify that the application version and version code are valid in the Gradle build configuration. The README is maintained as a stable product overview and is not used as release metadata.
- Run the project's automated test suite.
- Compile the app and build a debug APK without using release-signing secrets.
- The release workflow independently runs its release build, APK identity checks, and permanent signing-certificate verification before publishing.

## Project-specific automated commands

- `gradle :app:testDebugUnitTest`
- `gradle :app:assembleDebug`

## Manual device checks still required

These checks cannot be fully simulated by GitHub-hosted CI:

- بازکردن/ذخیره از طریق Android Storage Access Framework
- صفحه‌کلید، تکمیل کد، پیمایش متن طولانی و پیش‌نمایش WebView
- بازیابی پیش‌نویس پس از بستن اجباری یا بازسازی Activity
- باز و ذخیره کردن فایل با مجوزهای فقط‌خواندنی و خواندن/نوشتن در Storage Access Framework
- آزمون رابط فارسی و انگلیسی، چرخش صفحه و فایل‌های بزرگ
- بررسی فایل‌های حجیم، چرخش صفحه و زبان‌های فارسی/انگلیسی

## Release rule

A release must not be published when the metadata check, unit tests, compilation, APK packaging, or release-signature verification fails. Keep only the latest two published releases, each with a single `app-release.apk` asset. Passing CI does not replace testing on physical Android devices.
