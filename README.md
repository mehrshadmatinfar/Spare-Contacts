<div align="center">
  <img src="app/src/main/res/drawable-nodpi/spare_logo.webp" width="104" alt="Spare Contacts logo">
  <h1>Spare Contacts</h1>
  <p>A separate Android address book for the numbers you want to keep out of your phone’s contacts.</p>
  <p><strong>1.0.0</strong> · Android 8.0+ · Kotlin · Jetpack Compose · Material 3</p>
  <p><a href="#get-started">Get started</a> · <a href="#birthdays-and-widgets">Birthdays</a> · <a href="#bring-your-contacts">Import</a> · <a href="#build-and-test">Build</a> · <a href="https://github.com/mehrshadmatinfar/Spare-Contacts/issues">Report a bug</a></p>
</div>

## About the project

Save a barber, a repair shop or a delivery driver, find their number later and call with one tap. Spare Contacts keeps its own address book on your device. Saving a number here does not create an Android contact for Telegram, WhatsApp or other apps to discover.

You can use the local address book without signing in or granting contact access. The interface follows your system theme, with **Light** and **Dark** overrides in Settings.

<p align="center">
  <img src="docs/contacts.png" width="285" alt="Light theme showing the contact list, search and categories">
  <img src="docs/birthdays.png" width="285" alt="Dark theme showing birthdays ordered by the next anniversary">
</p>
<p align="center"><em>Light and dark themes rendered from the app with sample contacts.</em></p>

## Get started

1. Tap **Add contact**, enter a name and add one or more phone numbers. Include the country code, such as +98, for messaging links.
2. Choose an existing category or type a new one. Add a photo, email, birthday, Instagram or Telegram username, favorite star and private notes as needed.
3. Search by name, number, username or category. Tap the phone icon to open the dialer, or tap a row for the complete profile.
4. Use **Share** to send just a phone number, a vCard, or a full contact as JSON. JSON includes the photo and notes. vCard omits those two fields.

Opening an external app gives it the selected address or number. Calls and texts may appear in system history. Messaging links depend on the recipient’s account and privacy settings. Existing copies in your phone or online accounts remain visible wherever they were already saved.

## Birthdays and widgets

Enter a birthday in **Jalali** or **Miladi** (Gregorian) using YYYY-MM-DD. Switching calendars converts the full date in the editor. If the year is unknown, enter MM-DD. Both views then follow the original calendar.

The two calendars can place the same anniversary on different days. For someone born on **1 Farvardin 1403 / March 20, 2024**, the next anniversaries are March 20, 2025 in Miladi and March 21, 2025 in Jalali. Open the profile to compare both dates. On a shorter year, the app observes February 29 on February 28 and Esfand 30 on Esfand 29.

* **Home screen** — Long-press an empty area, select Widgets and find Spare Contacts. Add the Jalali widget, the Miladi widget or both. Each sorts birthdays independently.
* **4 × 1** — The default layout shows up to four names with circular photos or initials and a date. Tap a person to open their profile. Narrow it for two or three columns, or make it taller for a second row. Launcher dimensions vary.
* **Reminders** — Choose a calendar in Settings and enable birthday reminders. Android 13+ asks for notification permission. The app checks after 8 AM local time. Android may defer background work. Each alert uses the person’s photo or initials.

## Bring your contacts

Open **Settings → Import or restore**. Review the list before saving. Likely duplicates start unchecked. Choose **Names and email addresses only** to leave numbers and other fields out of an import.

| Source | How to import |
| --- | --- |
| Android contacts | Grant read access when prompted. Select which numbers, birthdays and email addresses to copy. |
| Gmail / Google Contacts | Sign in through the browser, export vCard or Google CSV and choose **Open file**. Use desktop view if the export menu is hidden. |
| Outlook / Exchange Online | Use a registered Microsoft public client ID and approve Contacts.Read in the browser. See the [setup guide](docs/ARCHITECTURE.md#microsoft-personal-accounts-outlook-and-exchange-online). A CSV export also works. |
| CardDAV | Use the final HTTPS address book URL, username and app password. The server must support address book queries. |
| Other providers | Open a UTF-8 vCard or supported CSV export. On-premises Exchange has no direct connector. |

Imports are one-time copies. The app does not register system accounts, read inboxes or sync changes back to providers. For connection failures, **Settings → Connection log** shows a short diagnostic you can share or clear. Never post credentials or address books in a bug report.

## Back up and restore

Use **Settings → Back up contacts** and choose a destination. Encryption is selected by default. Store the password safely. There is no password recovery. Plain JSON is readable by anyone who has the file.

Restore with **Import or restore → Open file**. Review the entries and select **Import**. Backups include contact photos, categories, favorites and notes. Device settings and logs stay separate. Files are limited to 16 MiB. Back up before uninstalling, clearing app storage or changing signing certificates.

Read [Architecture and privacy](docs/ARCHITECTURE.md) for permission boundaries, file formats, provider setup and calendar behavior.

## Build and test

Use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Open the project root in Android Studio or run the included Gradle wrapper. First build and Robolectric tests require internet access to fetch dependencies.

**Windows PowerShell**

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

**Linux or macOS**

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The installable test build is at `app/build/outputs/apk/debug/app-debug.apk`. To distribute your own release, use Android Studio’s **Generate Signed Bundle / APK** with a private signing key you retain for future updates. Do not commit keystores or passwords.

## Support and credits

Developed by **Mehrshad Matinfar**. Report bugs on [GitHub Issues](https://github.com/mehrshadmatinfar/Spare-Contacts/issues) or Telegram [@mehrshadmatinfar](https://t.me/mehrshadmatinfar). Include the Android version, app version and steps to reproduce. Remove personal details from screenshots.

Calendar behavior was checked against the [Persian Calendar project](https://github.com/persian-calendar/persian-calendar) and its [calendar module](https://github.com/persian-calendar/calendar). Spare Contacts is released under the [MIT license](LICENSE).
