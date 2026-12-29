# Palmstay

A local front desk app for quoting stays and managing hotel reservations in Sri Lankan rupees.

## Android

Install the signed Palmstay APK on Android 9 or later with an up-to-date Android System WebView. The app runs offline and requests no Android permissions. Bookings live in the app's private WebView storage. Clearing app data or uninstalling the app removes them.

Use **Settings → Download backup** to save a private JSON copy through the system file picker. Use **Restore backup** to import a file from another installation or the browser version. Restoring replaces the current records. Keep the same package name and signing key for in-place updates. See [Android builds and verification](android/README.md) for developer instructions.

## Starting from the GitHub source

Install Node.js 24, then run `npm ci`, `npm run build` and `npm start`. Open **http://127.0.0.1:4321/**. The Git repository contains source and tests. Build outputs and signing keys stay outside version control.

## Upgrading the browser app

Export a backup under **Settings** before upgrading. Stop the old server, close any open Palmstay tabs and launch the new version at the same address in the same browser profile. The database format has not changed. If the browser still displays the original design, close all Palmstay tabs after the first visit so the new service worker can activate, then reopen the app.

## Start the packaged app

1. Install [Node.js 24](https://nodejs.org/) if needed. Extract the entire ZIP.
2. Open a terminal in the extracted `palmstay` folder and run `node start.mjs`.
3. Open **http://127.0.0.1:4321/** in a regular browser window. Use the same address and browser profile each time. Opening the HTML file directly will not work.
4. Press Ctrl+C in the terminal to stop the server. Start it again with the same command. The app can also load offline in a supported browser after the first complete visit.

The archive includes the built app and source code. Startup uses only Node's built-in modules. The local server accepts requests only on this computer. Other devices have separate storage.

## Set up the hotel before quoting

- In **Settings**, enter the hotel name, room counts and age cutoffs. The defaults are five rooms in each category. Ages 0–4 are free, 5–11 have a child charge, and 12+ count toward the adult limit. Confirm the rule at age five with the hotel.
- Open **Rate chart → Edit rates**. Verify all 45 amounts and save. All initial prices are examples, including the double room with breakfast figures from the voice note. Photos illustrate categories.
- **BB** includes breakfast. **HB** includes breakfast and dinner. **FB** includes breakfast, lunch and dinner.
- Each reservation covers one room and one meal plan for 1–365 nights. Choose 1–3 adults and up to three children. At most three guests can be priced as adults. The room rate covers the billed adult count. Add one charge per paying child and one optional extra bed per night. Multiply the sum by the number of nights. Enter whole LKR rates inclusive of any required taxes and fees.
- The calculator uses the device's calendar date. Set the front desk device to the hotel's local time zone.

## Use the front desk

Tap a room thumbnail, use the arrows or swipe the photo. The selected room and each meal plan show the nightly room price for the billed adults. Select the stay dates, guest counts, child ages and any extra bed. The total includes the child and bed charges for the whole stay. Tap the total to open the itemized breakdown. Copy or print the quote, or use **Create booking**. A guest name is required. The calculator resets after confirmation. Unsaved quotes are temporary.

In **Bookings**, search by name, phone, room or reference. Filter by status or date. Date filters include departures. Open a booking to edit, print, check in, check out, cancel or delete. Cancelled bookings can be reinstated if capacity permits. Checked-out and cancelled bookings release inventory. The departure date is available for another stay.

Rates are saved with the booking. Updating contact details or status keeps the booked total. Changing stay details uses current rates. Inventory is pooled by category. There are no individual room assignments, online payments or channel integrations.

## Protect guest data

Records stay in this browser's IndexedDB storage. Closing a tab preserves them. Clearing site data, using private browsing, losing the device or browser storage eviction can remove records. **Settings → Download backup** saves rates, bookings and settings in a JSON file. Save regular backups in a secure, private location. To move devices, use **Restore backup** and review the property and booking count. Restoring replaces all current data. Export the current records first.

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
