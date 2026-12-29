# Palmstay

Palmstay 3 is a single-device hotel booking desk. Android and the browser edition share the React interface, rates and booking rules. The signed APK includes the app, room photos and fonts. It works offline from the first launch on Android 9 or later with a recent Android System WebView. The APK requests no network permission.

## Update an existing Android installation

1. Save a private JSON export outside the app first. In version 1 use **Settings → Download backup**. In version 2 use **Settings → Export backup**.
2. Install the signed APK over the existing app. Keep the old app installed and its storage intact. If Android rejects the update, check the package and signing key before proceeding.
3. Check the hotel name, room counts, rates and a few bookings. The app opens version 2's private JSON or SQLite recovery copies. If neither is present, it imports the original Android WebView's IndexedDB records when available. A separate browser profile requires a manual export.
4. When both generations of data exist, the app uses version 2. Under **Settings → Recovery options → Original app data** you can review and restore version 1 records. Restoring replaces the current set and does not merge records. Save a separate export before switching.

All new quotes use whole LKR. Existing version 2 USD reservations retain their original currency and cent amounts after a contact, room number or status edit. A change to the stay, occupancy, category, meal plan or extra bed uses current LKR rates. The review form flags the currency change. Version 3 omits the old USD rate table. Keep the version 2 export if you need those rates.

## Android storage and recovery

The app writes a temporary file, syncs it and atomically replaces the private **files/palmstay.json**. A local SQLite database keeps the latest and previous snapshots. On startup the app tries those copies if the main file is missing or invalid. **Settings → Recovery options → Previous save** lets you review and roll back one saved change. Deleted records can persist in older copies.

**Settings → Download backup** exports a plain-text JSON file. Keep regular exports somewhere private outside the phone. Clearing storage, uninstalling or losing the phone can remove all internal copies. **Restore backup** accepts versions 1, 2 and 3 and replaces the active records after confirmation. Use version 3 to restore a version 3 backup.

See [Android build and test instructions](android/README.md).

## Browser edition

Install Node.js 24 and run `npm ci`, `npm run build` and `npm start`. Open **http://127.0.0.1:4321/** in a regular browser window. The production app caches its assets for offline use after a successful first load in a supported browser. Reopen the same URL and browser profile. Browser storage is separate from the APK. Back up before updating and keep the same address to retain records.

## Set up the hotel before quoting

- In **Settings**, enter the hotel name, room counts and age cutoffs. The defaults are five rooms in each category. Ages 0–4 are free, 5–11 have a child charge, and 12+ count toward the adult limit. Confirm the rule at age five with the hotel.
- Open **Rate chart → Edit rates**. Verify all 45 amounts and save. All initial prices are examples, including the double room with breakfast figures from the voice note. Photos illustrate categories.
- **BB** includes breakfast. **HB** includes breakfast and dinner. **FB** includes breakfast, lunch and dinner.
- Each reservation covers one room and one meal plan for 1–365 nights. Choose 1–3 adults and up to three children. At most three guests can be priced as adults. The room rate covers the billed adult count. Add one charge per paying child and one optional extra bed per night. Multiply the sum by the number of nights. Enter whole LKR rates inclusive of any required taxes and fees.
- Home uses the device's calendar date. Set the front desk device to the hotel's local time zone.

## Use the front desk

Tap a room thumbnail, use the arrows or swipe the photo. The selected room and each meal plan show the nightly room price for the billed adults. Select the stay dates, guest counts, child ages and any extra bed. The total includes the child and bed charges for the whole stay. Tap the total to open the itemized breakdown. Copy or print the quote, or use **Create booking**. A guest name is required. Home resets after confirmation. Unsaved quotes are temporary.

In **Bookings**, the calendar marks nights with confirmed or checked-in guests. Each dot means at least one booking for the matching room type. A red date has no availability. The counts below the calendar show rooms free out of the total. The checkout day is free for a new stay.

- Tap a day to see stays that night. Use the dropdown for arrivals, departures or a status. Tap a category to narrow the list. **All dates** clears the day and category.
- **New booking** starts with the selected date and room type. For past dates the action changes to **Book today**.
- Enter an optional room number on the guest form. Concurrent active stays cannot share a number, even across categories. Available counts are by category. Palmstay does not keep a directory of individual room numbers.
- Search by guest name, phone, room number, category or reference. Open a card to edit, print, check guests in or out, cancel or delete. Cancelled and checked-out stays release inventory. Reinstatement checks availability again.

## Protect guest data

The browser edition stores records in IndexedDB. Closing a tab preserves them. Clearing site data, using private browsing, losing the device or browser storage eviction can remove records. **Settings → Download backup** saves rates, bookings and settings in a JSON file. Save regular backups in a secure, private location. To move devices, use **Restore backup** and review the property and booking count. Restoring replaces all current data. Export the current records first.

Use a protected device and browser profile with disk encryption and a screen lock. The app has no user sign-in or application-level encryption. Other users of the same profile can see the records. Backup files are plain text. Never enter payment card details or identity documents. Keep the local address dedicated to Palmstay. Data does not sync between devices. Simultaneous writes from outdated tabs are rejected. Reload the stale tab before continuing.

The local limit is 10,000 bookings and 32 MiB per backup. A future shared deployment needs authentication, authorization, transactional server-side capacity checks and a data retention policy. The storage operations are in `src/model.ts`.

## Developer setup

Use Node 24 and run `npm ci` in the project directory. Run `npx playwright install chromium` if Chromium is unavailable. The tests use temporary browser profiles.

| Command | Purpose |
| --- | --- |
| `npm run dev` | Run Vite during development with separate local data |
| `npm test` | Pricing, dates, capacity, backup and IndexedDB tests |
| `npm run e2e` | Type-check, build and test the packaged app with Chromium |
| `npm run build` | Build the offline app in dist |
| `npm start` | Serve dist locally on port 4321 |
| `npm audit` | Check the installed dependency tree for known issues |

After updating the build, close all old tabs and reopen the app to activate the latest cached version. Back up data before upgrading.

## Design references

The supplied mobile reference guided the layout, rounded controls, blue selections and photographic room switcher. Type is set in Manrope. The interface respects the device's reduced motion setting. All images and fonts are served locally.

Earlier design research included [Casa Momo](https://www.awwwards.com/sites/casa-momo), [Tengile Malamala Collection](https://www.awwwards.com/sites/tengile-malamala-collection) and [Terreno Hotel](https://www.awwwards.com/sites/https-www-terrenohotel-com). See NOTICE.txt for photo sources and dependency licenses.
