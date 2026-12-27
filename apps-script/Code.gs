/**
 * 20s Electric – backup receiver for Google Sheets.
 *
 * HOW TO SET UP (about 5 minutes, see README.md for pictures-in-words):
 *  1. Make a new Google Sheet (name it "20s Electric backup").
 *  2. In the sheet: Extensions > Apps Script. Delete what is there and paste this whole file.
 *  3. Change SECRET below to your own secret word (letters/numbers, no spaces).
 *  4. Press Run on the function "setup" once and allow the permissions it asks for.
 *  5. Deploy > New deployment > type "Web app".
 *       Execute as: Me          Who has access: Anyone
 *     Copy the "Web app" link it gives you.
 *  6. In the phone app: Settings > Backup link. Paste the link and the same secret word.
 *
 * The phone sends only NEW or CHANGED records. This script saves each one once (by its id),
 * so sending the same thing twice never creates duplicates.
 */

const SECRET = 'CHANGE-THIS-SECRET-WORD';

const SHEETS = {
  items: {
    name: 'Items',
    cols: ['id', 'sku', 'name', 'piecesPerCarton', 'normalSellPriceBirr', 'minStockLevel',
      'openingStockPieces', 'openingCostPerPieceBirr', 'sortOrder', 'updatedAt', 'isDeleted']
  },
  purchases: {
    name: 'Restocks',
    cols: ['id', 'itemId', 'itemName', 'dateIso', 'cartonsBought', 'loosePiecesBought',
      'piecesPerCartonSnapshot', 'totalPiecesAdded', 'totalPaidBirr', 'supplierNote', 'updatedAt', 'isDeleted']
  },
  sales: {
    name: 'Sales',
    cols: ['id', 'saleGroupId', 'itemId', 'itemName', 'dateIso', 'piecesSold', 'soldPricePerPieceBirr',
      'normalPriceSnapshotBirr', 'costPerPieceSnapshotBirr', 'totalRevenueBirr', 'grossProfitBirr',
      'paymentMethod', 'soldBy', 'updatedAt', 'isDeleted']
  }
};

// Columns that must stay as plain text (so Sheets does not turn dates/ids into other things).
const TEXT_COLS = ['id', 'sku', 'name', 'itemId', 'itemName', 'dateIso', 'supplierNote',
  'saleGroupId', 'paymentMethod', 'soldBy'];

/** Run this once from the editor to create the tabs and give permission. */
function setup() {
  Object.keys(SHEETS).forEach(function (key) { ensureSheet_(key); });
}

function doGet(e) {
  const p = (e && e.parameter) || {};
  if (p.action === 'pull') {
    if (!authorized_(p.token)) return json_({ ok: false, error: 'unauthorized' });
    return json_({
      ok: true,
      items: readAll_('items'),
      purchases: readAll_('purchases'),
      sales: readAll_('sales')
    });
  }
  return json_({ ok: true, message: '20s Electric backup is running.' });
}

function doPost(e) {
  const lock = LockService.getScriptLock();
  if (!lock.tryLock(25000)) return json_({ ok: false, error: 'busy' });
  try {
    var body;
    try {
      body = JSON.parse(e.postData.contents);
    } catch (err) {
      return json_({ ok: false, error: 'bad request' });
    }
    if (!authorized_(body.token)) return json_({ ok: false, error: 'unauthorized' });

    const synced = {};
    Object.keys(SHEETS).forEach(function (key) {
      synced[key] = upsert_(key, body[key] || []);
    });
    return json_({ ok: true, synced: synced });
  } catch (err) {
    return json_({ ok: false, error: String(err) });
  } finally {
    lock.releaseLock();
  }
}

function authorized_(token) {
  return SECRET !== 'CHANGE-THIS-SECRET-WORD' && String(token || '') === SECRET;
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

function ensureSheet_(key) {
  const def = SHEETS[key];
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  var sheet = ss.getSheetByName(def.name);
  if (!sheet) sheet = ss.insertSheet(def.name);
  if (sheet.getLastRow() === 0) {
    sheet.getRange(1, 1, 1, def.cols.length).setValues([def.cols]).setFontWeight('bold');
    sheet.setFrozenRows(1);
    def.cols.forEach(function (c, i) {
      if (TEXT_COLS.indexOf(c) >= 0) sheet.getRange(1, i + 1, sheet.getMaxRows(), 1).setNumberFormat('@');
      if (c === 'updatedAt') sheet.getRange(1, i + 1, sheet.getMaxRows(), 1).setNumberFormat('0');
    });
  }
  return sheet;
}

/** Saves records by id. A record that is older than the one already in the sheet is skipped but still confirmed. */
function upsert_(key, records) {
  const confirmed = [];
  if (!records.length) return confirmed;

  const cols = SHEETS[key].cols;
  const sheet = ensureSheet_(key);
  const uIdx = cols.indexOf('updatedAt');
  const last = sheet.getLastRow();
  const existingRows = last > 1 ? sheet.getRange(2, 1, last - 1, cols.length).getValues() : [];

  const index = {};
  existingRows.forEach(function (r, i) {
    index[String(r[0])] = { row: i + 2, updatedAt: Number(r[uIdx]) || 0 };
  });

  const toAppend = [];
  var modifiedExisting = false;
  records.forEach(function (rec) {
    const id = String(rec.id || '');
    if (!id) return;
    const incoming = Number(rec.updatedAt) || 0;
    const row = cols.map(function (c) { return rec[c] === undefined || rec[c] === null ? '' : rec[c]; });
    const found = index[id];
    if (found) {
      if (incoming > found.updatedAt) {
        if (found.row >= 2) {
          existingRows[found.row - 2] = row;
          modifiedExisting = true;
        }
        found.updatedAt = incoming;
      }
    } else {
      toAppend.push(row);
      index[id] = { row: -1, updatedAt: incoming };
    }
    confirmed.push(id);
  });

  if (modifiedExisting && existingRows.length) {
    sheet.getRange(2, 1, existingRows.length, cols.length).setValues(existingRows);
  }
  if (toAppend.length) {
    sheet.getRange(sheet.getLastRow() + 1, 1, toAppend.length, cols.length).setValues(toAppend);
  }
  return confirmed;
}

function readAll_(key) {
  const cols = SHEETS[key].cols;
  const sheet = ensureSheet_(key);
  const last = sheet.getLastRow();
  if (last < 2) return [];
  return sheet.getRange(2, 1, last - 1, cols.length).getValues()
    .filter(function (r) { return r[0] !== ''; })
    .map(function (r) {
      const o = {};
      cols.forEach(function (c, i) { o[c] = r[i]; });
      return o;
    });
}
