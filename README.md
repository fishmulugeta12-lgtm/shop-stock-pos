# 20s Electric – Shop Stock & POS

A simple Android app for the shop: sell, keep stock, see the money, and back everything up to a Google Sheet.
Works fully **offline**. Backup happens by itself when there is internet.

## What the helper sees (4 tabs)

| Tab | What it is for |
|---|---|
| **Sell** | Tap a product to add it, tap **Review sale**, choose Cash / Mobile money / Bank, **Complete sale**. A bar appears with **Undo** for a few seconds. The price can be changed per item (discounts are recorded). |
| **Stock** | See how many pieces are left. Orange = running low, red = out. Search, filter, tap a product for details. |
| **Money** | Sales for Today / 7 days / This month / All time, how customers paid, best sellers, the sales list, and the end-of-day **cash check**. |
| **Settings** | Backup status and **Back up now**. Owner-only: names of sellers, PIN, backup link, restore. |

## What only the owner can do (lock icon, top right)

The first time you tap the lock the app asks you to **create your own PIN** (there is no default PIN).
Owner mode is needed to: see profit, add stock (restock), add/change/remove products, remove a sale,
sell **below cost**, and change settings. It locks again when you leave the app, after 10 minutes,
and five wrong PIN tries block the pad for one minute.

**Forgot the PIN?** Reinstall the app and use *Settings → Restore from backup*. (This is why backup matters.)

## One-time backup setup (Google Sheet)

1. Create a new Google Sheet, e.g. "20s Electric backup".
2. In the sheet: **Extensions → Apps Script**. Delete the code there, paste everything from `apps-script/Code.gs`.
3. At the top change `CHANGE-THIS-SECRET-WORD` to your own secret word.
4. Choose the function **setup** and press **Run**. Allow the permissions.
5. **Deploy → New deployment → Web app**. *Execute as:* Me. *Who has access:* Anyone. Copy the link.
6. In the app (owner mode): **Settings → Backup link**. Paste the link and the same secret word, **Save link**, then **Back up now**.

The sheet gets three tabs: *Items*, *Restocks*, *Sales* – you can read them like any spreadsheet.
Only the phone changes data; do not edit the sheet by hand.

**New or replaced phone:** install the app, set the same link and secret word, then
*Settings → Restore from backup*.

## Getting the APK

Every push to GitHub builds an APK (Actions tab → latest run → **app-debug-apk**).
Install it on the phone (allow "install unknown apps").

For a properly **signed** release APK add these four repository secrets
(Settings → Secrets and variables → Actions): `KEYSTORE_BASE64` (your keystore file, base64),
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. The run then also produces **app-release-apk**.
Keep the same keystore forever, otherwise phones cannot update the app.

## Upgrading from the first version

Your existing data is kept (database migration 1 → 2). Old sales appear as one-line receipts paid by cash.
The old default PIN `1234` is **not** carried over: you will be asked to create a PIN.
If you had set your own PIN it is converted to a safe form.

## For developers

* Kotlin, Jetpack Compose, Room (offline SQLite), OkHttp. `minSdk 24`, `targetSdk 34`.
* Database changes: bump `version` in `AppDatabase`, add a `Migration`, never use destructive migration – this is real shop data.
  Schemas are exported to `app/schemas/`.
* Money is stored as `Double` ETB; every sale line keeps a snapshot of the price, normal price and cost at the time of sale.
* Sync: records are sent with a `token`; the script replies with the ids it saved; only those are marked synced,
  and only if they were not edited meanwhile. Restore merges by `updatedAt` (newer wins).
* Unit tests: `gradle testDebugUnitTest`.
