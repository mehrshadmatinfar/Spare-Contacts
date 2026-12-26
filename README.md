<div align="center">
  <img src="app/src/main/res/drawable-nodpi/spare_logo.webp" width="104" alt="Spare Contacts logo">
  <h1>Spare Contacts</h1>
  <p>A separate Android address book for the numbers you want to keep out of your phone’s contacts.</p>
  <p><strong>1.0.3</strong> · Android 8.0+ · Kotlin · Jetpack Compose · Material 3</p>
  <p><a href="#get-started">Get started</a> · <a href="#birthdays-and-widgets">Birthdays</a> · <a href="#directory">Directory</a> · <a href="#bring-your-contacts">Import</a> · <a href="#build-and-test">Build</a> · <a href="https://github.com/mehrshadmatinfar/Spare-Contacts/issues">Report a bug</a></p>
</div>

## About the project

Save a barber, a repair shop or a delivery driver, find their number later and call with one tap. Spare Contacts keeps its own address book on your device. Saving a number here does not create an Android contact for Telegram, WhatsApp or other apps to discover.

You can use the local address book without signing in or granting contact access. The interface follows your system theme, with **Light** and **Dark** overrides in Settings.

| Tab | What you can do |
| --- | --- |
| Spare | Search private contacts and add numbers, nicknames and jobs |
| Phone | Link or disconnect your read-only Android address book |
| Birthdays | Compare upcoming Jalali and Miladi anniversaries |
| Directory | Search work contacts, download supported address books and call directly or save in Company contacts |
| Settings | Choose a theme, set reminders, back up contacts and check connection errors |

## Updating to 1.0.3

For the 1.0.2 test installation, back up your contacts and install the matching 1.0.3 APK over it. Keep the existing installation. Android requires the same package and signing certificate. Earlier saves stay in Spare because 1.0.2 did not track their source. To move one, open its profile and select **Edit → Address book → Company → Save**. You can also move it back.

### Moving from 1.0.1

If your test APK is labeled **Spare Contacts 1.0.3**, it uses a separate package so you can keep both versions installed. First use **Settings → Back up contacts** in the old app. Open **Settings → Import or restore → Open file** in 1.0.3 and review your backup. Verify the count, photos and birthdays before removing any older installation. Link Phone again and add the new widgets. Enable reminders in only one installation to avoid repeated alerts.

## Get started

1. In **Spare**, tap **Add contact**, enter a name and add one or more phone numbers. Include the country code, such as +98, for messaging links.
2. Choose an existing category or type a new one. Add a nickname, job, photo, email, birthday, Instagram or Telegram username, favorite star and private notes as needed.
3. Search by name, nickname, job, number, username or category. Numbers can include spacing, parentheses, hyphens and Persian or Arabic digits. Tap the phone icon to open the dialer, or tap a row for the complete profile.
4. Use **Share** to send just a phone number, a vCard, or a full contact as JSON. JSON includes the photo and notes. vCard omits those two fields.

Opening an external app gives it the selected address or number. Calls and texts may appear in system history. Messaging links depend on the recipient’s account and privacy settings. Existing copies in your phone or online accounts remain visible wherever they were already saved.

## Phone contacts

Open **Phone → Link phone contacts** to grant read access. The Phone tab shows your Android contacts, including their photos, numbers, email addresses and birthdays. Change them in your phone’s Contacts app. Spare Contacts refreshes the linked list on changes and when you return. **Disconnect** removes the linked view and excludes these birthdays from future reminders and widget updates.

**Numbers & birthdays** is the default Phone filter. Choose **All contacts** to include email-only and photo-only entries. Name-only placeholders are skipped. The phone list combines compatible records with the same name and matching phone, email or birthday when possible. It prefers a photo-bearing record. Phone records and existing private copies remain unchanged.

**Spare** holds your private entries. **Birthdays** combines Spare, Company and linked phone contacts. Backups include both local address books and exclude linked phone entries. If you imported phone contacts with 1.0.0, those copies remain private records. Review them before deleting any duplicates.

## Birthdays and widgets

The birthday list and each profile show the Persian animal year and month sign, for example **سال مار 🐍 · برج عقرب ♏**. The app uses the original Solar Hijri birth date, with the animal changing at Nowruz. A yearless Jalali birthday still shows the month sign. Add the year to a Miladi date to determine its Jalali equivalent.

Birthdays are grouped by the month and year of their next occurrence in the selected calendar. When a birth year is known, each row shows the current age and the age at the next birthday. On the birthday, the app shows the age reached today.

Enter a birthday in **Jalali** or **Miladi** (Gregorian) using YYYY-MM-DD. Switching calendars converts the full date in the editor. If the year is unknown, enter MM-DD. Both views then follow the original calendar.

The two calendars can place the same anniversary on different days. For someone born on **1 Farvardin 1403 / March 20, 2024**, the next anniversaries are March 20, 2025 in Miladi and March 21, 2025 in Jalali. Open the profile to compare both dates. On a shorter year, the app observes February 29 on February 28 and Esfand 30 on Esfand 29.

* **Home screen** — Long-press an empty area, select Widgets and find Spare Contacts. Add the Jalali widget, the Miladi widget or both. Each sorts birthdays independently.
* **1 × 1 and 2 × 1** — See the next birthday or the next two birthdays. Tap a photo or name to open the profile.
* **4 × 1** — Four rows show a photo or fallback avatar, month/day, name, days remaining and the age the person will turn if the year is known. Today’s birthdays appear larger with a confetti background. Make it taller to see up to eight people. The available space depends on your launcher.
* **Widget appearance** — In **Settings → Home screen widgets**, switch the 4 × 1 layout from List to Portraits for four side-by-side photos. Choose Faces or Initials for missing pictures in all sizes.
* **Reminders** — Choose a calendar in Settings and enable birthday reminders. Android 13+ asks for notification permission. The app checks after 8 AM local time. Android may defer background work. Each alert uses the person’s photo or initials.

## Directory

Version 1.0.3 focuses on contact data. It has no inbox or mail-reading permissions. Choose a method approved by your organization. The app only connects when you press the action button and never adds an Android account.

| Method | Search | Download |
| --- | --- | --- |
| Android account directory | Email, number or name lookup through an installed provider | Individual results only when the provider permits copying |
| ActiveSync | Global Address List, up to 100 matches | Default personal Contacts folder |
| Exchange Web Services (EWS) | ResolveNames, up to 100 matches | Default personal Contacts folder |
| Microsoft Graph | Organization name or email prefix | Personal contacts or permitted organization names and email addresses |
| CardDAV | Filter results after retrieval | Address book at the provided HTTPS collection URL |

1. Open **Directory** and select a method. If an account is already connected on Android, try **Android account directory** first. Grant contact read permission and choose the provider. Some accounts offer no directory or allow viewing only. For an Exchange work server, paste the HTTPS webmail URL or the endpoint supplied by IT. Check the displayed destination before entering any credentials. ActiveSync defaults to 14.1 and also offers 12.1 and 16.1. Use the version supported by your provider.
2. Select **Directory** for an Exchange lookup and enter at least two characters. Select **Personal contacts** to read the default folder. Personal contacts are separate from the company directory. A lookup does not enumerate every employee.
3. For Microsoft Graph, use the [public client setup guide](docs/ARCHITECTURE.md#microsoft-personal-accounts-outlook-and-exchange-online). Select **Organization** only when authorized to download the directory.
4. Tap **Call** beside any available number to open the dialer without saving. To keep someone offline, type or select a company category. Choose **Save** for one person or filter the results and confirm **Save new contacts**. You can limit saved fields to names and emails. Existing entries with a matching email or, for entries without an email, a matching name and numbers are skipped within that category.
5. Find saved contacts under **Directory → Company contacts** using the category chips. A private entry with the same email is independent. **Directory** also provides a shortcut to your most recently saved category. These are local copies.

### Remember a work account

For **ActiveSync**, **Exchange Web Services** or **CardDAV** in Directory, confirm the HTTPS destination and select **Remember this account on this device** before connecting. On success the app encrypts the server, login, password, work email and protocol on the device. One account per method can be saved. Anyone using the unlocked app can search with that account. Only enable this if your organization permits it.

Reopen the same method to search again. Select **Forget account** to remove the login or change servers. Saved company contacts remain available. No passwords or tokens are included in backups or logs. Microsoft Graph uses a separate sign-in flow.

### Troubleshooting

If a directory lookup works, use that method for coworkers. The default personal folder may be empty. An empty HTTP 200 after sync initialization now finishes the import. Other unexpected responses show the stage, HTTP status, content type category and byte count when available.

Select **Copy connection log** or **Settings → Connection log → Copy**. Entries include the app version, time, method, operation and outcome. New directory attempts also include elapsed time. Inspect the text before sharing. Do not send passwords, raw web requests, cookies or tokens.

On HTTP 401, check the sign-in methods reported in the log before trying again. A working browser or managed mail app does not guarantee third-party access. The on-premises connectors use Basic authentication over verified HTTPS. They do not support NTLM, integrated Windows authentication, device enrollment or form-based web login. Ask IT for approved access if required. There is no automatic login retry across methods.

## Bring your contacts

Open **Settings → Import or restore**. Review the list before saving. Likely duplicates start unchecked. Choose **Names and email addresses only** to leave numbers and other fields out of an import.

| Source | How to import |
| --- | --- |
| Android contacts | Open the read-only **Phone** tab to include phone birthdays and photos. |
| Gmail / Google Contacts | Sign in through the browser, export vCard or Google CSV and choose **Open file**. Use desktop view if the export menu is hidden. |
| Outlook / Exchange Online | Use a registered Microsoft public client ID and approve Contacts.Read in the browser. See the [setup guide](docs/ARCHITECTURE.md#microsoft-personal-accounts-outlook-and-exchange-online). A CSV export also works. |
| CardDAV | Use the final HTTPS address book URL, username and app password. The server must support address book queries. |
| Other providers | Open a UTF-8 vCard or supported CSV export. For on-premises Exchange use the Directory tab described above. |

Reviewed imports create one-time copies. Changes stay in Spare Contacts. For connection failures, **Settings → Connection log** shows a short diagnostic you can share or clear. Never post credentials or address books in a bug report.

## Back up and restore

Use **Settings → Back up contacts** and choose a destination. Encryption is selected by default. Store the password safely. There is no password recovery. Plain JSON is readable by anyone who has the file.

Restore with **Import or restore → Open file**. Review the entries and select **Import**. Backups include the address book of each contact, photos, nicknames, jobs, categories, favorites and notes. Linked phone entries and mail are excluded. Device settings and logs stay separate. Files are limited to 16 MiB. Back up before uninstalling, clearing app storage or changing signing certificates.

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

Add the Gradle flag `-PparallelInstall=true` to produce a separate test installation with the .parallel package suffix. The installable test build is at `app/build/outputs/apk/debug/app-debug.apk`. To distribute your own release, use Android Studio’s **Generate Signed Bundle / APK** with a private signing key you retain for future updates. Do not commit keystores or passwords.

## Support and credits

Developed by **Mehrshad Matinfar**. Report bugs on [GitHub Issues](https://github.com/mehrshadmatinfar/Spare-Contacts/issues) or Telegram [@mehrshadmatinfar](https://t.me/mehrshadmatinfar). Include the Android version, app version and steps to reproduce. Remove personal details from screenshots.

Calendar behavior was checked against the [Persian Calendar project](https://github.com/persian-calendar/persian-calendar) and its [calendar module](https://github.com/persian-calendar/calendar). Spare Contacts is released under the [MIT license](LICENSE).
